package com.cosxai.legalcase.service.ai.model;

import com.cosxai.legalcase.domain.prompt.PromptTemplate.AIModel;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import lombok.Builder;
import lombok.Data;
import org.springframework.ai.chat.messages.Message;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Immutable AI request configuration containing all parameters for unified execution.
 * Supports text, vision, streaming, structured output, and conversation use cases.
 *
 * @author COSX AI Team
 * @since 2.0.0
 */
@Data
@Builder
public class AIRequest {

    /**
     * AI model to use for the request (required)
     */
    private final AIModel model;

    /**
     * System message defining role and instructions (optional)
     */
    private final String systemMessage;

    /**
     * User prompt/query (optional if messages provided)
     */
    private final String userPrompt;

    /**
     * Model configuration parameters (temperature, maxTokens, etc.)
     */
    @Builder.Default
    private final Map<String, Object> modelConfig = Map.of();

    /**
     * File attachments for multimodal requests (images, documents)
     */
    private final List<FileAttachmentDTO> attachments;

    /**
     * Conversation history for multi-turn dialogues
     */
    private final List<Message> messages;

    /**
     * Tools for function calling
     */
    private final Object[] tools;

    /**
     * JSON schema for structured output validation
     */
    private final Map<String, Object> jsonSchema;

    /**
     * Callback for streaming responses
     */
    private final Consumer<String> streamingCallback;

    /**
     * Force native structured outputs mode for this request. null = use global config,
     * true = force native, false = force prompt injection
     */
    private final Boolean forceNativeMode;

    /**
     * Check if request has system message
     */
    public boolean hasSystemMessage() {
        return systemMessage != null && !systemMessage.trim().isEmpty();
    }

    /**
     * Check if request has user prompt
     */
    public boolean hasUserPrompt() {
        return userPrompt != null && !userPrompt.trim().isEmpty();
    }

    /**
     * Check if request has attachments
     */
    public boolean hasAttachments() {
        return attachments != null && !attachments.isEmpty();
    }

    /**
     * Check if request has image attachments
     */
    public boolean hasImageAttachments() {
        if (!hasAttachments()) {
            return false;
        }
        return attachments.stream().anyMatch(att -> att.getType() != null && att.getType().startsWith("image/"));
    }

    /**
     * Get count of image attachments
     */
    public int getImageCount() {
        if (!hasAttachments()) {
            return 0;
        }
        return (int) attachments.stream()
            .filter(att -> att.getType() != null && att.getType().startsWith("image/"))
            .count();
    }

    /**
     * Check if request has tools
     */
    public boolean hasTools() {
        return tools != null && tools.length > 0;
    }

    /**
     * Check if request has conversation messages
     */
    public boolean hasMessages() {
        return messages != null && !messages.isEmpty();
    }

    /**
     * Check if request has structured output schema
     */
    public boolean hasStructuredOutput() {
        return jsonSchema != null && !jsonSchema.isEmpty();
    }

    /**
     * Check if request has streaming callback
     */
    public boolean hasStreamingCallback() {
        return streamingCallback != null;
    }

    /**
     * Get the force native mode override for this request.
     * @return null if using global config, true/false for per-request override
     */
    public Boolean getForceNativeMode() {
        return forceNativeMode;
    }

    /**
     * Check if native mode should be used for this request.
     * @param globalNativeMode the global native mode setting from config
     * @return true if native structured outputs should be used
     */
    public boolean shouldUseNativeMode(boolean globalNativeMode) {
        if (forceNativeMode != null) {
            return forceNativeMode;
        }
        return globalNativeMode;
    }

    /**
     * Validate request has required fields
     * @throws IllegalArgumentException if validation fails
     */
    public void validate() {
        if (model == null) {
            throw new IllegalArgumentException("Model must be specified");
        }
        if (!hasUserPrompt() && !hasMessages()) {
            throw new IllegalArgumentException("Either userPrompt or messages must be provided");
        }
    }

}
