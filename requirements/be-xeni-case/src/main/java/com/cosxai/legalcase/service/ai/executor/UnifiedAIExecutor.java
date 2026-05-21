package com.cosxai.legalcase.service.ai.executor;

import com.cosxai.legalcase.config.StructuredOutputsProperties;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.AIModel;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.service.ai.client.ChatClientContext;
import com.cosxai.legalcase.service.ai.exception.AIExecutionException;
import com.cosxai.legalcase.service.ai.exception.JsonValidationException;
import com.cosxai.legalcase.service.ai.model.AIRequest;
import com.cosxai.legalcase.service.ai.model.AIResponse;
import com.cosxai.legalcase.service.ai.util.ConfigUtils;
import com.cosxai.legalcase.util.StructuredOutputSchemaAdapter;
import dev.toonformat.jtoon.JToon;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.azure.openai.AzureOpenAiChatOptions;
import org.springframework.ai.azure.openai.AzureOpenAiResponseFormat;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.content.Media;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.ResponseFormat;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;

import java.net.URI;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Unified AI Executor - Pipeline Architecture
 *
 * Design Principles: 1. Pipeline Processing: Options → Messages → Execution →
 * Post-processing 2. Capability Detection: Automatically apply processors based on
 * AIRequest features 3. Composability: Each stage is independent and non-interfering
 *
 * Supported Capability Combinations: ✅ Vision + Structured Outputs ✅ Streaming +
 * Structured Outputs ✅ Streaming + Vision ✅ Vision + Streaming + Structured Outputs
 *
 * @author COSX AI Team
 * @since 2.1.0
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UnifiedAIExecutor {

    private final StructuredOutputsProperties structuredOutputsProps;

    private final ObjectMapper objectMapper;

    /**
     * Execute AI request with pre-resolved ChatClientContext. This is the preferred entry
     * point when using AIExecutionService.
     * @param request The AI request to execute
     * @param ctx Pre-resolved ChatClient context with optional load balancing metadata
     * @return AI response
     */
    public AIResponse execute(AIRequest request, ChatClientContext ctx) {
        log.info("🚀 Executing AI request: model={}, capabilities=[{}], gatewayMode={}", request.getModel(),
                detectCapabilities(request), ctx.gatewayMode());

        request.validate();

        AIModel model = request.getModel();

        // Build execution context with provided client
        ExecutionContext context = ExecutionContext.builder()
            .request(request)
            .client(ctx.client())
            .actualModel(model)
            .build();

        // Execute pipeline (rate limiting handled by AIExecutionService)
        return executePipeline(context);
    }

    /**
     * Pipeline execution flow
     */
    private AIResponse executePipeline(ExecutionContext context) {
        try {
            // Step 1: Build Options (includes responseFormat for structured outputs)
            ChatOptions options = buildOptions(context);
            context.setOptions(options);

            // Step 2: Build Messages (includes vision media, schema injection, etc.)
            List<Message> messages = buildMessages(context);
            context.setMessages(messages);

            // Step 3: Execute (choose execution mode based on streaming capability)
            AIResponse response = executeWithAppropriateMode(context);

            // Step 4: Post-processing (validation, logging, etc.)
            postProcess(context, response);

            return response;

        }
        catch (JsonValidationException e) {
            // JSON validation failures should propagate with rawResponse preserved
            // Do NOT wrap - let caller handle rawResponse persistence
            log.error("❌ AI execution failed (JSON validation): {}", e.getMessage(), e);
            throw e;
        }
        catch (Exception e) {
            // Check if this is a schema-related 400 error and we can fallback
            if (isSchemaValidationError(e) && shouldUseNativeStructuredOutputs(context.getRequest())) {
                log.error("❌ Native Structured Output failed with schema error, falling back to PromptInjection mode");
                return retryWithPromptInjection(context);
            }

            log.error("❌ AI execution failed: {}", e.getMessage(), e);
            throw new AIExecutionException("Failed to execute AI request", e);
        }
    }

    /**
     * Check if the exception is a schema validation error (400 status with schema-related
     * message).
     */
    private boolean isSchemaValidationError(Exception e) {
        String message = e.getMessage();
        if (message == null) {
            // Check cause
            Throwable cause = e.getCause();
            if (cause != null) {
                message = cause.getMessage();
            }
        }

        if (message == null) {
            return false;
        }

        // Check for common schema validation error patterns
        return (message.contains("400") || message.contains("invalid_request_error"))
                && (message.contains("Invalid schema") || message.contains("response_format")
                        || message.contains("must have a 'type' key") || message.contains("json_schema"));
    }

    /**
     * Retry execution using PromptInjection mode instead of Native Structured Output.
     * This is a fallback when the schema is too complex for OpenAI's native structured
     * output.
     */
    private AIResponse retryWithPromptInjection(ExecutionContext context) {
        log.info("🔄 Retrying with PromptInjection mode (schema injected into prompt)");

        try {
            AIRequest request = context.getRequest();
            AIModel model = context.getActualModel();

            // Rebuild options WITHOUT native structured output
            ChatOptions options = switch (model.getProvider()) {
                case AZURE_OPENAI -> buildAzureOptionsWithoutStructuredOutput(context);
                case OPENAI, OPENROUTER -> buildOpenAiOptionsWithoutStructuredOutput(context);
            };
            context.setOptions(options);

            // Rebuild messages WITH schema injection
            List<Message> messages = buildMessagesWithSchemaInjection(context);
            context.setMessages(messages);

            // Execute
            AIResponse response = executeWithAppropriateMode(context);

            // Mark response as using fallback mode
            response.setFallbackMode(true);
            log.info("✅ PromptInjection fallback succeeded");

            // Post-processing
            postProcess(context, response);

            return response;

        }
        catch (Exception e) {
            log.error("❌ PromptInjection fallback also failed: {}", e.getMessage(), e);
            throw new AIExecutionException("Failed to execute AI request (both native and fallback modes)", e);
        }
    }

    /**
     * Build OpenAI options without structured output (for PromptInjection fallback).
     */
    private OpenAiChatOptions buildOpenAiOptionsWithoutStructuredOutput(ExecutionContext context) {
        AIRequest request = context.getRequest();
        AIModel model = context.getActualModel();

        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder().model(model.getModelName());
        applyBasicConfig(builder, request, model);
        // Note: NOT calling applyOpenAiStructuredOutputs

        return builder.build();
    }

    /**
     * Build Azure options without structured output (for PromptInjection fallback).
     */
    private AzureOpenAiChatOptions buildAzureOptionsWithoutStructuredOutput(ExecutionContext context) {
        AIRequest request = context.getRequest();
        AIModel model = context.getActualModel();

        AzureOpenAiChatOptions.Builder builder = AzureOpenAiChatOptions.builder().deploymentName(model.getModelName());
        applyAzureBasicConfig(builder, request, model);
        // Note: NOT calling applyAzureStructuredOutputs

        return builder.build();
    }

    /**
     * Build messages with schema injection (for PromptInjection fallback). Uses same
     * SYSTEM/USER split pattern as normal flow.
     */
    private List<Message> buildMessagesWithSchemaInjection(ExecutionContext context) {
        AIRequest request = context.getRequest();
        List<Message> messages = new ArrayList<>();

        // === SYSTEM Message: Base prompt + schema compliance instruction ===
        StringBuilder systemContent = new StringBuilder();
        if (request.hasSystemMessage()) {
            systemContent.append(request.getSystemMessage());
        }
        // Add schema compliance instruction (behavioral constraint)
        systemContent.append("\n\n## Output Format Constraint\n\n");
        systemContent.append(
                "Your response MUST be a valid JSON object that strictly conforms to the JSON Schema provided in the user message. ");
        systemContent.append(
                "Output ONLY the JSON object - no markdown code blocks, no explanatory text, no comments before or after the JSON.");

        messages.add(new SystemMessage(systemContent.toString()));

        // === USER Message: Task input + schema content ===
        UserMessage userMessage = buildUserMessageWithSchemaInjection(context);
        if (userMessage != null) {
            messages.add(userMessage);
        }

        return messages;
    }

    /**
     * Build user message with schema injection (for PromptInjection fallback).
     */
    private UserMessage buildUserMessageWithSchemaInjection(ExecutionContext context) {
        AIRequest request = context.getRequest();

        // Build text content WITH schema injection (regardless of native mode setting)
        String textContent = buildTextContentWithSchemaInjection(context);

        // If has vision capability, build multimodal message
        if (request.hasImageAttachments()) {
            List<Media> mediaList = buildMediaList(request.getAttachments());
            return UserMessage.builder().text(textContent).media(mediaList).build();
        }

        // Pure text message
        if (textContent != null && !textContent.isEmpty()) {
            return new UserMessage(textContent);
        }

        return null;
    }

    /**
     * Build text content with schema injection (forced, for fallback mode).
     */
    private String buildTextContentWithSchemaInjection(ExecutionContext context) {
        AIRequest request = context.getRequest();
        StringBuilder content = new StringBuilder();

        // Basic user prompt
        if (request.hasUserPrompt()) {
            content.append(request.getUserPrompt());
        }

        // Force schema injection (this is the fallback mechanism)
        if (request.hasStructuredOutput()) {
            try {
                String schemaJson = objectMapper.writeValueAsString(request.getJsonSchema());
                int schemaSize = schemaJson.length();

                // Smart encoding selection based on schema size
                boolean useToon = structuredOutputsProps.getToon().shouldUseToon(schemaSize);

                if (useToon) {
                    content.append("\n\nIMPORTANT: Response must conform to this JSON Schema (TOON encoded):\n");
                    try {
                        String schemaToon = JToon.encodeJson(schemaJson);
                        content.append(schemaToon);
                        log.info("📝 [Fallback] Applied TOON encoding: {} -> {} bytes", schemaSize,
                                schemaToon.length());
                    }
                    catch (Exception toonError) {
                        content.append(schemaJson);
                        log.warn("⚠️ [Fallback] TOON encoding failed, using plain JSON: {}", toonError.getMessage());
                    }
                }
                else {
                    content.append("\n\nIMPORTANT: Response must conform to this JSON Schema:\n");
                    content.append(schemaJson);
                    log.debug("📝 [Fallback] Using plain JSON schema ({} bytes)", schemaSize);
                }
            }
            catch (Exception e) {
                log.warn("[Fallback] Failed to serialize schema for prompt injection: {}", e.getMessage());
            }
        }

        // Non-image attachments text description
        if (request.hasAttachments()) {
            for (FileAttachmentDTO attachment : request.getAttachments()) {
                if (attachment.getType() != null && !attachment.getType().startsWith("image/")) {
                    content.append("\n\nAttachment: ").append(attachment.getName());
                    if (attachment.getExtractedText() != null) {
                        content.append("\nContent: ").append(attachment.getExtractedText());
                    }
                }
            }
        }

        return content.toString();
    }

    // ================================================================
    // Phase 1: Options Building
    // ================================================================

    /**
     * Build ChatOptions - Apply different configurations based on request capabilities
     * Returns correct ChatOptions type based on model provider (Azure vs OpenAI) Uses
     * actualModel from context (resolved from AUTO_SELECT if applicable)
     */
    private ChatOptions buildOptions(ExecutionContext context) {
        AIModel model = context.getActualModel();

        // Route to correct builder based on provider
        return switch (model.getProvider()) {
            case AZURE_OPENAI -> buildAzureOptions(context);
            case OPENAI, OPENROUTER -> buildOpenAiOptions(context);
        };
    }

    private OpenAiChatOptions buildOpenAiOptions(ExecutionContext context) {
        AIRequest request = context.getRequest();
        AIModel model = context.getActualModel();

        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder().model(model.getModelName());

        // Apply basic configuration
        applyBasicConfig(builder, request, model);

        // Optional: Apply Structured Outputs (Native mode)
        if (shouldUseNativeStructuredOutputs(request)) {
            applyOpenAiStructuredOutputs(builder, request);
        }

        return builder.build();
    }

    private AzureOpenAiChatOptions buildAzureOptions(ExecutionContext context) {
        AIRequest request = context.getRequest();
        AIModel model = context.getActualModel();

        // Azure uses deploymentName instead of model
        AzureOpenAiChatOptions.Builder builder = AzureOpenAiChatOptions.builder().deploymentName(model.getModelName());

        // Apply basic configuration for Azure
        applyAzureBasicConfig(builder, request, model);

        // Optional: Apply Structured Outputs (Native mode)
        if (shouldUseNativeStructuredOutputs(request)) {
            applyAzureStructuredOutputs(builder, request);
        }

        return builder.build();
    }

    private void applyBasicConfig(OpenAiChatOptions.Builder builder, AIRequest request, AIModel model) {
        Map<String, Object> config = request.getModelConfig();

        // Temperature (consider model constraints)
        double defaultTemp = model.requiresDefaultTemperature() ? 1.0 : 0.7;
        double temperature = ConfigUtils.getDouble(config, "temperature", defaultTemp);
        if (model.requiresDefaultTemperature() && temperature != 1.0) {
            log.warn("Model {} requires temperature=1, overriding {}", model, temperature);
            temperature = 1.0;
        }
        builder.temperature(temperature);

        // Tokens (GPT-5 uses maxCompletionTokens)
        int maxTokens = ConfigUtils.getInt(config, "maxTokens", 40000);
        if (model.getModelName().contains("gpt-5") || model.getModelName().contains("o1")
                || model.getModelName().contains("o3")) {
            builder.maxCompletionTokens(maxTokens);
        }
        else {
            builder.maxTokens(maxTokens);
        }

        // Penalties
        builder.topP(ConfigUtils.getDouble(config, "topP", 1.0))
            .frequencyPenalty(ConfigUtils.getDouble(config, "frequencyPenalty", 0.0))
            .presencePenalty(ConfigUtils.getDouble(config, "presencePenalty", 0.0));

        // Reasoning (o1, o3 models)
        if (model.supportsReasoning()) {
            String reasoningEffort = ConfigUtils.getString(config, "reasoningEffort", "low");
            builder.reasoningEffort(reasoningEffort);
        }
    }

    private void applyOpenAiStructuredOutputs(OpenAiChatOptions.Builder builder, AIRequest request) {
        log.debug("🔧 Applying OpenAI Native Structured Outputs (response_format)");

        // Adapt schema for Structured Outputs API requirements
        Map<String, Object> adaptedSchema = StructuredOutputSchemaAdapter
            .adaptForStructuredOutputs(request.getJsonSchema());

        ResponseFormat responseFormat = ResponseFormat.builder()
            .type(ResponseFormat.Type.JSON_SCHEMA)
            .jsonSchema(ResponseFormat.JsonSchema.builder()
                .name("structured_output_schema")
                .schema(adaptedSchema)
                .strict(structuredOutputsProps.isStrict())
                .build())
            .build();

        builder.responseFormat(responseFormat);
    }

    private void applyAzureBasicConfig(AzureOpenAiChatOptions.Builder builder, AIRequest request, AIModel model) {
        Map<String, Object> config = request.getModelConfig();

        // Temperature (consider model constraints)
        double defaultTemp = model.requiresDefaultTemperature() ? 1.0 : 0.7;
        double temperature = ConfigUtils.getDouble(config, "temperature", defaultTemp);
        if (model.requiresDefaultTemperature() && temperature != 1.0) {
            log.warn("Model {} requires temperature=1, overriding {}", model, temperature);
            temperature = 1.0;
        }
        builder.temperature(temperature);

        // Tokens - Azure GPT-5 requires maxCompletionTokens but Spring AI 1.0.0 doesn't
        // support it yet
        // Workaround: Skip maxTokens for GPT-5 models (let Azure use default)
        boolean isGpt5OrNewer = model.getModelName().contains("gpt-5") || model.getModelName().contains("o1")
                || model.getModelName().contains("o3");

        int maxTokens = ConfigUtils.getInt(config, "maxTokens", 40000);
        if (!isGpt5OrNewer) {
            builder.maxTokens(maxTokens);
        }
        else {
            builder.maxCompletionTokens(maxTokens);
        }

        // Penalties
        builder.topP(ConfigUtils.getDouble(config, "topP", 1.0))
            .frequencyPenalty(ConfigUtils.getDouble(config, "frequencyPenalty", 0.0))
            .presencePenalty(ConfigUtils.getDouble(config, "presencePenalty", 0.0));

        // Reasoning (o1, o3 models)
        if (model.supportsReasoning()) {
            String reasoningEffort = ConfigUtils.getString(config, "reasoningEffort", "low");
            builder.reasoningEffort(reasoningEffort);
        }
    }

    private void applyAzureStructuredOutputs(AzureOpenAiChatOptions.Builder builder, AIRequest request) {
        log.debug("🔧 Applying Azure Native Structured Outputs (response_format)");

        // Adapt schema for Structured Outputs API requirements
        Map<String, Object> adaptedSchema = StructuredOutputSchemaAdapter
            .adaptForStructuredOutputs(request.getJsonSchema());

        AzureOpenAiResponseFormat responseFormat = AzureOpenAiResponseFormat.builder()
            .type(AzureOpenAiResponseFormat.Type.JSON_SCHEMA)
            .jsonSchema(AzureOpenAiResponseFormat.JsonSchema.builder()
                .name("structured_output_schema")
                .schema(adaptedSchema)
                .strict(structuredOutputsProps.isStrict())
                .build())
            .build();

        builder.responseFormat(responseFormat);
    }

    // ================================================================
    // Phase 2: Messages Building
    // ================================================================

    /**
     * Build Messages - Compose different types of messages based on request capabilities
     *
     * Architecture: - SYSTEM: Static behavior + schema compliance instruction (if
     * structured output) - USER: Task input + actual schema content (dynamic per request)
     */
    private List<Message> buildMessages(ExecutionContext context) {
        AIRequest request = context.getRequest();
        List<Message> messages = new ArrayList<>();

        // === SYSTEM Message: Static behavior + schema compliance instruction ===
        String systemMessage = buildSystemMessage(context);
        if (systemMessage != null && !systemMessage.isEmpty()) {
            messages.add(new SystemMessage(systemMessage));
        }

        // === USER Message: Task input + actual schema content ===
        UserMessage userMessage = buildUserMessage(context);
        if (userMessage != null) {
            messages.add(userMessage);
        }

        return messages;
    }

    /**
     * Build System Message - Includes base system prompt and schema compliance
     * instruction
     */
    private String buildSystemMessage(ExecutionContext context) {
        AIRequest request = context.getRequest();
        StringBuilder systemContent = new StringBuilder();

        // Base system message from prompt template
        if (request.hasSystemMessage()) {
            systemContent.append(request.getSystemMessage());
        }

        // Add schema compliance instruction to SYSTEM (behavioral constraint)
        // This instruction tells the model HOW to behave, while actual schema goes in
        // USER
        if (shouldUsePromptInjection(request)) {
            if (!systemContent.isEmpty()) {
                systemContent.append("\n\n");
            }
            systemContent.append("## Output Format Constraint\n\n");
            systemContent.append(
                    "Your response MUST be a valid JSON object that strictly conforms to the JSON Schema provided in the user message. ");
            systemContent.append(
                    "Output ONLY the JSON object - no markdown code blocks, no explanatory text, no comments before or after the JSON.");
        }

        return systemContent.toString();
    }

    /**
     * Build User Message - Handle vision and schema injection
     */
    private UserMessage buildUserMessage(ExecutionContext context) {
        AIRequest request = context.getRequest();

        // Build text content (may need schema injection)
        String textContent = buildTextContent(context);

        // If has vision capability, build multimodal message
        if (request.hasImageAttachments()) {
            List<Media> mediaList = buildMediaList(request.getAttachments());

            return UserMessage.builder().text(textContent).media(mediaList).build();
        }

        // Pure text message
        if (textContent != null && !textContent.isEmpty()) {
            return new UserMessage(textContent);
        }

        return null;
    }

    /**
     * Build text content - May inject schema (Prompt Injection mode)
     */
    private String buildTextContent(ExecutionContext context) {
        AIRequest request = context.getRequest();
        StringBuilder content = new StringBuilder();

        // Basic user prompt
        if (request.hasUserPrompt()) {
            content.append(request.getUserPrompt());
        }

        // Optional: Schema Injection (non-Native mode)
        // Note: Compliance instruction is in SYSTEM message, only schema data goes in
        // USER
        if (shouldUsePromptInjection(request)) {
            try {
                String schemaJson = objectMapper.writeValueAsString(request.getJsonSchema());
                int schemaSize = schemaJson.length();

                // Smart encoding selection based on schema size
                boolean useToon = structuredOutputsProps.getToon().shouldUseToon(schemaSize);

                if (useToon) {
                    // Large schema - Use TOON encoding to save tokens
                    content.append("\n\n---\n## JSON Schema (TOON encoded)\n");
                    try {
                        String schemaToon = JToon.encodeJson(schemaJson);
                        content.append(schemaToon);

                        int savedBytes = schemaSize - schemaToon.length();
                        double compressionRatio = (1.0 - (double) schemaToon.length() / schemaSize) * 100;

                        log.info("📝 Applied TOON encoding: {} -> {} bytes ({:.1f}% compression)", schemaSize,
                                schemaToon.length(), compressionRatio);
                    }
                    catch (Exception toonError) {
                        // TOON encoding failed, fallback to plain JSON
                        content.append(schemaJson);
                        log.warn("⚠️ TOON encoding failed, using plain JSON: {}", toonError.getMessage());
                    }
                }
                else {
                    // Small schema - Use plain JSON (simple and reliable)
                    content.append("\n\n---\n## JSON Schema\n");
                    content.append(schemaJson);
                    log.debug("📝 Using plain JSON schema ({} bytes)", schemaSize);
                }
            }
            catch (Exception e) {
                log.warn("Failed to serialize schema for prompt injection: {}", e.getMessage());
            }
        }

        // Non-image attachments text description
        if (request.hasAttachments()) {
            for (FileAttachmentDTO attachment : request.getAttachments()) {
                if (attachment.getType() != null && !attachment.getType().startsWith("image/")) {
                    content.append("\n\nAttachment: ").append(attachment.getName());
                    if (attachment.getExtractedText() != null) {
                        content.append("\nContent: ").append(attachment.getExtractedText());
                    }
                }
            }
        }

        return content.toString();
    }

    private List<Media> buildMediaList(List<FileAttachmentDTO> attachments) {
        List<Media> mediaList = new ArrayList<>();

        for (FileAttachmentDTO attachment : attachments) {
            if (attachment.getType() != null && attachment.getType().startsWith("image/")) {
                try {
                    Media media = null;

                    // Priority 1: URL-based image (temporal URL from storage service)
                    // Use URI directly to pass URL to LLM API without downloading
                    // This is memory-efficient as it avoids loading image bytes into JVM
                    // heap
                    if (attachment.getUrl() != null && !attachment.getUrl().isEmpty()) {
                        try {
                            // Use Media(MimeType, URI) constructor - passes URL directly
                            // to LLM API
                            // DO NOT use UrlResource which downloads the content
                            URI imageUri = URI.create(attachment.getUrl());
                            media = new Media(MimeTypeUtils.parseMimeType(attachment.getType()), imageUri);
                            log.info("Using direct URL for image {}: {}...", attachment.getName(),
                                    attachment.getUrl().substring(0, Math.min(80, attachment.getUrl().length())));
                        }
                        catch (Exception urlEx) {
                            log.warn("Failed to create URI for {}, falling back to base64: {}", attachment.getName(),
                                    urlEx.getMessage());
                        }
                    }

                    // Priority 2: Base64-encoded image (legacy approach - high memory
                    // usage)
                    if (media == null && attachment.getContentBase64() != null) {
                        byte[] imageBytes = Base64.getDecoder().decode(attachment.getContentBase64());
                        ByteArrayResource imageResource = new ByteArrayResource(imageBytes);
                        media = new Media(MimeTypeUtils.parseMimeType(attachment.getType()), imageResource);
                        log.debug("Using base64 image for {}: {} bytes (high memory mode)", attachment.getName(),
                                imageBytes.length);
                    }

                    if (media != null) {
                        mediaList.add(media);
                    }
                    else {
                        log.warn("No image content available for attachment: {}", attachment.getName());
                    }
                }
                catch (Exception e) {
                    log.warn("Failed to process image {}: {}", attachment.getName(), e.getMessage());
                }
            }
        }

        return mediaList;
    }

    // ================================================================
    // Phase 3: Execution
    // ================================================================

    /**
     * Choose execution mode based on streaming capability
     */
    private AIResponse executeWithAppropriateMode(ExecutionContext context) {
        AIRequest request = context.getRequest();

        if (request.hasStreamingCallback()) {
            // Streaming mode
            return executeStreaming(context);
        }
        else {
            // Standard mode
            return executeStandard(context);
        }
    }

    /**
     * Standard execution mode
     */
    private AIResponse executeStandard(ExecutionContext context) {
        log.debug("💬 Executing in STANDARD mode");

        // Build prompt
        var promptBuilder = context.getClient().prompt().messages(context.getMessages()).options(context.getOptions());

        // Optional: Add tools
        if (context.getRequest().hasTools()) {
            promptBuilder = promptBuilder.tools(context.getRequest().getTools());
        }

        // Execute
        ChatResponse chatResponse = promptBuilder.call().chatResponse();
        String rawContent = chatResponse.getResult().getOutput().getText();

        // Debug: Log raw content details before cleaning
        if (log.isDebugEnabled() && rawContent != null) {
            log.debug("📥 Raw AI response: length={}, ends_with=[{}]", rawContent.length(),
                    rawContent.length() > 20 ? rawContent.substring(rawContent.length() - 20) : rawContent);
        }

        // Clean response (remove markdown code blocks)
        String cleanedContent = cleanJsonResponse(rawContent);

        // Debug: Verify cleaning didn't truncate
        if (log.isDebugEnabled() && cleanedContent != null && rawContent != null
                && cleanedContent.length() != rawContent.length()) {
            log.debug("🔧 Content cleaned: {} -> {} chars (diff: {})", rawContent.length(), cleanedContent.length(),
                    rawContent.length() - cleanedContent.length());
        }

        // Capture request ID from LiteLLM response for Langfuse lookup
        String requestId = extractResponseId(chatResponse);

        // Use actualModel for response metadata (resolved from AUTO_SELECT if applicable)
        AIModel actualModel = context.getActualModel();
        String modelName = actualModel.getModelName();

        return AIResponse.builder()
            .content(cleanedContent)
            .model(modelName)
            .modelEnum(actualModel.name()) // Enum name for traceability
            .provider(actualModel.getProvider().name()) // Provider for tracking
            .promptTokens(extractTokenUsage(chatResponse, "prompt"))
            .completionTokens(extractTokenUsage(chatResponse, "completion"))
            .totalTokens(extractTokenUsage(chatResponse, "total"))
            .requestId(requestId) // For Langfuse lookup
            .build();
    }

    /**
     * Streaming execution mode
     */
    private AIResponse executeStreaming(ExecutionContext context) {
        log.debug("🌊 Executing in STREAMING mode");

        StringBuilder fullResponse = new StringBuilder();
        Consumer<String> callback = context.getRequest().getStreamingCallback();

        // Build prompt
        var promptBuilder = context.getClient().prompt().messages(context.getMessages()).options(context.getOptions());

        // Optional: Add tools
        if (context.getRequest().hasTools()) {
            promptBuilder = promptBuilder.tools(context.getRequest().getTools());
        }

        // Execute with streaming
        promptBuilder.stream().content().doOnNext(chunk -> {
            callback.accept(chunk);
            fullResponse.append(chunk);
        })
            .doOnComplete(() -> log.debug("Streaming completed"))
            .doOnError(error -> log.error("Streaming error", error))
            .blockLast();

        // Clean response (remove markdown code blocks)
        String rawContent = fullResponse.toString();
        String cleanedContent = cleanJsonResponse(rawContent);

        // Capture request ID (not available in streaming mode)
        String requestId = extractResponseId(null);

        // Use actualModel for response metadata (resolved from AUTO_SELECT if applicable)
        AIModel actualModel = context.getActualModel();
        String modelName = actualModel.getModelName();

        return AIResponse.builder()
            .content(cleanedContent)
            .model(modelName)
            .modelEnum(actualModel.name()) // Enum name for traceability
            .provider(actualModel.getProvider().name()) // Provider for tracking
            .requestId(requestId) // For Langfuse lookup
            .build();
    }

    // ================================================================
    // Phase 4: Post-processing
    // ================================================================

    /**
     * Response post-processing - validation, repair, logging, etc.
     */
    private void postProcess(ExecutionContext context, AIResponse response) {
        AIRequest request = context.getRequest();

        // Optional: Structured Outputs validation with auto-repair
        if (request.hasStructuredOutput() && structuredOutputsProps.isValidateResponse()) {
            String repairedContent = validateAndRepairStructuredOutput(response.getContent());
            if (repairedContent != null && !repairedContent.equals(response.getContent())) {
                // Update response with repaired content
                response.setContent(repairedContent);
                log.info("📝 Response content updated with repaired JSON");
            }
        }

        // Logging
        log.debug("✅ Execution completed: {} chars, {} tokens", response.getContent().length(),
                response.getTotalTokens());
    }

    /**
     * Validate structured output JSON with auto-repair capability. Attempts auto-repair
     * for truncated JSON (Azure SDK bug workaround).
     * @param content the JSON content to validate
     * @return the validated (possibly repaired) content, or throws exception if invalid
     * @throws JsonValidationException if JSON is invalid after repair attempt
     */
    private String validateAndRepairStructuredOutput(String content) {
        try {
            objectMapper.readTree(content);
            log.debug("✅ Structured output validation passed");
            return content;
        }
        catch (Exception e) {
            // Check if this is a truncation issue (missing closing brackets)
            if (e.getMessage() != null && e.getMessage().contains("expected close marker")) {
                log.warn("⚠️ Detected truncated JSON, attempting auto-repair (Azure SDK bug workaround)");

                String repaired = attemptJsonRepair(content);
                if (repaired != null) {
                    try {
                        objectMapper.readTree(repaired);
                        log.info("✅ JSON auto-repair successful: added {} missing bracket(s)",
                                repaired.length() - content.length());
                        return repaired; // Return repaired content
                    }
                    catch (Exception e2) {
                        log.warn("❌ JSON auto-repair failed: {}", e2.getMessage());
                    }
                }
            }

            String errorMsg = "Response is not valid JSON: " + e.getMessage();
            log.error("❌ Structured output validation failed: {}", errorMsg);

            // Enhanced diagnostics
            int contentLength = content != null ? content.length() : 0;
            String lastChars = contentLength > 50 ? content.substring(contentLength - 50) : content;
            log.error("📊 Content diagnostics: length={}, last_50_chars=[{}]", contentLength, lastChars);
            log.debug("Invalid JSON content (first 500 chars): {}",
                    content != null ? content.substring(0, Math.min(500, contentLength)) : "null");

            // Throw custom exception that preserves the raw response for retry mechanism
            throw new JsonValidationException(errorMsg, content, e);
        }
    }

    /**
     * Attempt to repair truncated JSON by adding missing closing brackets. This is a
     * workaround for Azure SDK bug that truncates the last character(s).
     * @param content the potentially truncated JSON content
     * @return repaired JSON string, or null if repair is not possible
     */
    private String attemptJsonRepair(String content) {
        if (content == null || content.isEmpty()) {
            return null;
        }

        // Count open/close brackets to determine what's missing
        int openBraces = 0, closeBraces = 0;
        int openBrackets = 0, closeBrackets = 0;
        boolean inString = false;
        boolean escaped = false;

        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);

            if (escaped) {
                escaped = false;
                continue;
            }

            if (c == '\\') {
                escaped = true;
                continue;
            }

            if (c == '"') {
                inString = !inString;
                continue;
            }

            if (!inString) {
                switch (c) {
                    case '{' -> openBraces++;
                    case '}' -> closeBraces++;
                    case '[' -> openBrackets++;
                    case ']' -> closeBrackets++;
                }
            }
        }

        // Calculate missing brackets
        int missingBraces = openBraces - closeBraces;
        int missingBrackets = openBrackets - closeBrackets;

        // Only repair if missing 1-3 brackets (reasonable truncation)
        if (missingBraces < 0 || missingBraces > 3 || missingBrackets < 0 || missingBrackets > 3) {
            log.debug("JSON repair: bracket imbalance too large (braces: {}, brackets: {}), skipping", missingBraces,
                    missingBrackets);
            return null;
        }

        if (missingBraces == 0 && missingBrackets == 0) {
            return null; // No missing brackets, issue is elsewhere
        }

        // Build repaired content
        StringBuilder repaired = new StringBuilder(content);
        for (int i = 0; i < missingBrackets; i++) {
            repaired.append(']');
        }
        for (int i = 0; i < missingBraces; i++) {
            repaired.append('}');
        }

        log.debug("JSON repair: adding {} ']' and {} '}' to fix truncation", missingBrackets, missingBraces);

        return repaired.toString();
    }

    // ================================================================
    // Helper Methods
    // ================================================================

    private boolean shouldUseNativeStructuredOutputs(AIRequest request) {
        if (!request.hasStructuredOutput()) {
            return false;
        }
        // Per-request override takes precedence over global config
        return request.shouldUseNativeMode(structuredOutputsProps.isNativeMode());
    }

    private boolean shouldUsePromptInjection(AIRequest request) {
        if (!request.hasStructuredOutput()) {
            return false;
        }
        // Per-request override takes precedence over global config
        return !request.shouldUseNativeMode(structuredOutputsProps.isNativeMode());
    }

    private String detectCapabilities(AIRequest request) {
        List<String> capabilities = new ArrayList<>();
        if (request.hasImageAttachments())
            capabilities.add("Vision");
        if (request.hasStructuredOutput())
            capabilities.add("StructuredOutputs");
        if (request.hasStreamingCallback())
            capabilities.add("Streaming");
        if (request.hasTools())
            capabilities.add("Tools");
        return String.join(", ", capabilities);
    }

    private int extractTokenUsage(ChatResponse response, String type) {
        try {
            var usage = response.getMetadata().getUsage();
            return switch (type) {
                case "prompt" -> usage.getPromptTokens();
                case "completion" -> usage.getCompletionTokens();
                case "total" -> usage.getTotalTokens();
                default -> 0;
            };
        }
        catch (Exception e) {
            return 0;
        }
    }

    /**
     * Extract the response ID from ChatResponse metadata for Langfuse/LiteLLM lookup. The
     * ID (e.g., "chatcmpl-D5ZbuVmCxtZxF0fbcON6bQ43yGbOw") can be used to look up full
     * request/response details in LiteLLM logs or Langfuse.
     * @param chatResponse ChatResponse containing metadata with the response ID
     * @return response ID string (e.g., "chatcmpl-xxx"), or null if not available
     */
    private String extractResponseId(ChatResponse chatResponse) {
        try {
            if (chatResponse != null && chatResponse.getMetadata() != null) {
                String responseId = chatResponse.getMetadata().getId();
                if (responseId != null && !responseId.isEmpty()) {
                    log.debug("Captured response ID from ChatResponse: {}", responseId);
                    return responseId;
                }
            }
            return null;
        }
        catch (Exception e) {
            log.debug("Could not extract response ID: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Execution context - Carries all state during execution
     */
    @Data
    @Builder
    private static class ExecutionContext {

        private AIRequest request;

        private ChatClient client;

        private ChatOptions options; // Changed to ChatOptions to support both Azure and
                                     // OpenAI

        private List<Message> messages;

        private AIModel actualModel; // Resolved actual model (for AUTO_SELECT tracking)

    }

    /**
     * Clean JSON response - remove markdown code blocks.
     *
     * IMPORTANT: This method should ONLY remove markdown formatting, never truncate
     * content. If JSON content contains ``` within string values, we must not break it.
     */
    private String cleanJsonResponse(String content) {
        if (content == null || content.trim().isEmpty()) {
            return content;
        }

        String cleaned = content.trim();

        // Only process if content starts with markdown code block
        // This prevents accidental matching of ``` inside JSON string values
        if (!cleaned.startsWith("```")) {
            // No markdown wrapper, return as-is
            return cleaned;
        }

        // Pattern to match markdown code blocks with optional language specification
        // Matches: ```json\n content \n``` or ```\n content \n```
        // Using GREEDY mode (.*) instead of non-greedy (.*?) to capture full content
        String pattern = "^```(?:\\w+)?\\s*\\n(.*)\\n?```\\s*$";
        java.util.regex.Pattern codeBlockPattern = java.util.regex.Pattern.compile(pattern,
                java.util.regex.Pattern.DOTALL);
        java.util.regex.Matcher matcher = codeBlockPattern.matcher(cleaned);

        if (matcher.find()) {
            String extracted = matcher.group(1).trim();
            log.debug("📋 Extracted content from markdown code block: {} -> {} chars", cleaned.length(),
                    extracted.length());
            return extracted;
        }

        // Fallback: If starts with ``` but pattern didn't match fully,
        // try simple extraction (first line and last line removal)
        if (cleaned.startsWith("```")) {
            int firstNewline = cleaned.indexOf('\n');
            int lastBackticks = cleaned.lastIndexOf("```");

            if (firstNewline > 0 && lastBackticks > firstNewline) {
                String extracted = cleaned.substring(firstNewline + 1, lastBackticks).trim();
                log.debug("📋 Fallback extraction from markdown: {} -> {} chars", cleaned.length(), extracted.length());
                return extracted;
            }
        }

        return cleaned;
    }

}
