package com.cosxai.legalcase.service.prompt.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.config.StructuredOutputsProperties;
import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.domain.prompt.PromptTemplate;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.dto.CaseTokenUsageRow;
import com.cosxai.legalcase.repository.PromptExecutionRepository;
import com.cosxai.legalcase.service.ai.usage.CaseTokenUsageService;
import com.cosxai.legalcase.service.ai.AIExecutionService;
import com.cosxai.legalcase.service.ai.model.AIRequest;
import com.cosxai.legalcase.service.prompt.PromptExecutionErrorRecorder;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.cosxai.legalcase.service.prompt.PromptTemplateService;
import com.cosxai.legalcase.util.HashUtils;
import com.cosxai.legalcase.util.JsonParsingUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.github.jknack.handlebars.EscapingStrategy;
import com.github.jknack.handlebars.Handlebars;
import com.github.jknack.handlebars.Helper;
import com.github.jknack.handlebars.Template;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Implementation of PromptExecutionService using Spring AI framework Handles template
 * rendering, parameter injection, and AI model calls
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PromptExecutionServiceImpl implements PromptExecutionService {

    private final PromptTemplateService promptTemplateService;

    private final PromptExecutionRepository promptExecutionRepository;

    private final AIExecutionService aiExecutionService;

    private final PromptExecutionErrorRecorder errorRecorder;

    private final ObjectMapper objectMapper;

    private final StructuredOutputsProperties structuredOutputsProps;

    private final CaseTokenUsageService caseTokenUsageService;

    // NOTE: Application-level caching has been removed.
    // LiteLLM AI Gateway now handles caching via Redis with semantic similarity matching.
    // See: be-ai-gateway/litellm_config.yaml for cache configuration.

    /**
     * Maximum JSON schema size (in characters) to store in execution metadata. Schemas
     * larger than this threshold will only store hash and summary metadata. Default:
     * 100000 (~100KB)
     */
    @Value("${spring.ai.execution.max-schema-size:100000}")
    private int maxSchemaSize;

    /**
     * Enable retry mechanism for LLM failures and malformed responses.
     */
    @Value("${spring.ai.structured-outputs.retry.enabled:true}")
    private boolean retryEnabled;

    /**
     * Maximum number of retry attempts for failed LLM calls.
     */
    @Value("${spring.ai.structured-outputs.retry.max-attempts:3}")
    private int maxRetryAttempts;

    /**
     * Enable automatic JSON repair for malformed responses.
     */
    @Value("${spring.ai.structured-outputs.retry.auto-repair:true}")
    private boolean autoRepairJson;

    /**
     * Singleton Handlebars instance to avoid repeated class generation. Handlebars
     * compileInline() uses ASM bytecode generation which creates classes in Metaspace -
     * reusing the instance prevents Metaspace leaks.
     */
    private Handlebars handlebars;

    /**
     * Cache for compiled Handlebars templates to avoid repeated bytecode generation. Each
     * compileInline() call generates new classes in Metaspace that are never GC'd.
     */
    private final ConcurrentHashMap<String, Template> templateCache = new ConcurrentHashMap<>();

    @PostConstruct
    void init() {
        // Initialize Handlebars singleton with no-escape strategy for AI prompts
        // This prevents Metaspace leaks from repeated instance creation
        handlebars = new Handlebars();
        handlebars.with(new EscapingStrategy() {
            @Override
            public String escape(CharSequence value) {
                return value != null ? value.toString() : "";
            }
        });

        // Register 'json' helper for serializing objects to JSON in templates
        // Used in templates like: {{{json case_context.profileData}}}
        handlebars.registerHelper("json", (Helper<Object>) (context, options) -> {
            if (context == null) {
                return "null";
            }
            try {
                return objectMapper.writeValueAsString(context);
            }
            catch (Exception e) {
                log.warn("Failed to serialize object to JSON in template: {}", e.getMessage());
                return context.toString();
            }
        });

        log.info("Handlebars template engine initialized with json helper");
    }

    @Override
    public PromptExecution executePrompt(String templateName, Map<String, Object> parameters) {
        return executePrompt(templateName, parameters, null);
    }

    @Override
    public PromptExecution executePrompt(String templateName, Map<String, Object> parameters,
            PromptTemplate.AIModel modelOverride) {
        log.info("Executing prompt template: {} with {} parameters", templateName, parameters.size());

        // Get template
        PromptTemplate template = promptTemplateService.getTemplateByName(templateName)
            .orElseThrow(() -> new IllegalArgumentException("Template not found: " + templateName));

        // Validate parameters
        List<String> validationErrors = validateParameters(templateName, parameters);
        if (!validationErrors.isEmpty()) {
            throw new IllegalArgumentException("Parameter validation failed: " + String.join(", ", validationErrors));
        }

        PromptTemplate.AIModel finalModel = modelOverride != null ? modelOverride : template.getModel();

        // NOTE: Application-level caching removed - LiteLLM handles caching
        Map<String, Object> executionMetadata = new HashMap<>();

        String referenceId = parameters != null && parameters.containsKey("caseId")
                ? String.valueOf(parameters.get("caseId")) : null;
        String documentId = parameters != null && parameters.containsKey("documentId")
                ? String.valueOf(parameters.get("documentId")) : null;

        PromptExecution execution = PromptExecution.builder()
            .templateId(template.getId())
            .templateName(templateName)
            .inputParameters(parameters)
            .aiModel(finalModel.getModelName())
            .aiProvider(finalModel.getProvider().name())
            .executionSource(PromptExecution.ExecutionSource.API)
            .status(PromptExecution.ExecutionStatus.PENDING)
            .metadata(executionMetadata)
            .referenceId(referenceId)
            .documentId(documentId)
            .build();

        try {
            // Mark execution as started (no need to save immediately)
            execution.markStarted();

            // Execute based on prompt structure
            // Note: renderedPrompt is no longer stored - use traceId to look up in
            // Langfuse
            com.cosxai.legalcase.service.ai.model.AIResponse aiResponse;
            if (template.isSplitPrompt()) {
                // Split structure: render system and user prompts separately
                String renderedSystemPrompt = renderTemplate(template.getSystemPrompt(), parameters);
                String renderedUserPrompt = renderTemplate(template.getUserPrompt(), parameters);

                execution = promptExecutionRepository.save(execution);

                // Call with separate system and user messages
                AIRequest request = AIRequest.builder()
                    .model(finalModel)
                    .systemMessage(renderedSystemPrompt)
                    .userPrompt(renderedUserPrompt)
                    .modelConfig(template.getModelConfig())
                    .build();
                aiResponse = aiExecutionService.execute(request);
            }
            else {
                // Unified structure: render single content as user message
                String renderedPrompt = renderTemplate(template.getContent(), parameters);

                execution = promptExecutionRepository.save(execution);

                // Backward compatible call (null system message)
                AIRequest request = AIRequest.builder()
                    .model(finalModel)
                    .userPrompt(renderedPrompt)
                    .modelConfig(template.getModelConfig())
                    .build();
                aiResponse = aiExecutionService.execute(request);
            }

            // Mark execution as completed with trace ID for Langfuse lookup
            // Content is stored in transient field for immediate use by callers
            String responseContent = aiResponse.getContent();
            execution.markCompleted(aiResponse.getRequestId(), responseContent);

            // Update token usage with real data
            updateExecutionMetricsFromResponse(execution, aiResponse);
            caseTokenUsageService.record(execution);

            log.info("Successfully executed prompt template: {}", templateName);
            // Save final execution state only once
            // Note: responseContent is @Transient, so we need to re-attach it after save
            execution = promptExecutionRepository.save(execution);
            execution.setResponseContent(responseContent);
            return execution;

        }
        catch (Exception e) {
            log.error("Failed to execute prompt template: {}", templateName, e);

            execution.markFailed(e.getMessage());

            // Save final execution state only once
            return promptExecutionRepository.save(execution);
        }
    }

    @Override
    public PromptExecution executePrompt(String templateName, Map<String, Object> parameters,
            PromptTemplate.AIModel modelOverride, List<FileAttachmentDTO> attachments) {
        log.info("Executing prompt template: {} with {} parameters and {} attachments", templateName, parameters.size(),
                attachments != null ? attachments.size() : 0);

        // Get template
        PromptTemplate template = promptTemplateService.getTemplateByName(templateName)
            .orElseThrow(() -> new IllegalArgumentException("Template not found: " + templateName));

        // Validate parameters
        List<String> validationErrors = validateParameters(templateName, parameters);
        if (!validationErrors.isEmpty()) {
            throw new IllegalArgumentException("Parameter validation failed: " + String.join(", ", validationErrors));
        }

        PromptTemplate.AIModel finalModel = modelOverride != null ? modelOverride : template.getModel();

        // NOTE: Application-level caching removed - LiteLLM handles caching
        Map<String, Object> executionMetadata = new HashMap<>();

        String referenceId = parameters != null && parameters.containsKey("caseId")
                ? String.valueOf(parameters.get("caseId")) : null;
        String documentId = parameters != null && parameters.containsKey("documentId")
                ? String.valueOf(parameters.get("documentId")) : null;

        PromptExecution execution = PromptExecution.builder()
            .templateId(template.getId())
            .templateName(templateName)
            .inputParameters(parameters)
            .aiModel(finalModel.getModelName())
            .aiProvider(finalModel.getProvider().name())
            .executionSource(PromptExecution.ExecutionSource.API)
            .status(PromptExecution.ExecutionStatus.PENDING)
            .metadata(executionMetadata)
            .referenceId(referenceId)
            .documentId(documentId)
            .build();

        // Create initial execution record to get ID

        try {
            // Mark execution as started (no need to save immediately)
            execution.markStarted();

            // Execute based on prompt structure
            // Note: renderedPrompt is no longer stored - use traceId to look up in
            // Langfuse
            com.cosxai.legalcase.service.ai.model.AIResponse aiResponse;
            if (template.isSplitPrompt()) {
                // Split structure: render system and user prompts separately
                String renderedSystemPrompt = renderTemplate(template.getSystemPrompt(), parameters);
                String renderedUserPrompt = renderTemplate(template.getUserPrompt(), parameters);

                execution = promptExecutionRepository.save(execution);

                // Call with separate system and user messages plus attachments
                AIRequest request = AIRequest.builder()
                    .model(finalModel)
                    .systemMessage(renderedSystemPrompt)
                    .userPrompt(renderedUserPrompt)
                    .modelConfig(template.getModelConfig())
                    .attachments(attachments)
                    .build();
                aiResponse = aiExecutionService.execute(request);
            }
            else {
                // Unified structure: render single content as user message
                String renderedPrompt = renderTemplate(template.getContent(), parameters);

                execution = promptExecutionRepository.save(execution);

                // Backward compatible call with attachments
                AIRequest request = AIRequest.builder()
                    .model(finalModel)
                    .userPrompt(renderedPrompt)
                    .modelConfig(template.getModelConfig())
                    .attachments(attachments)
                    .build();
                aiResponse = aiExecutionService.execute(request);
            }

            // Mark execution as completed with trace ID for Langfuse lookup
            // Content is stored in transient field for immediate use by callers
            String responseContent = aiResponse.getContent();
            execution.markCompleted(aiResponse.getRequestId(), responseContent);

            // Update token usage with real data
            updateExecutionMetricsFromResponse(execution, aiResponse);
            caseTokenUsageService.record(execution);

            log.info("Successfully executed prompt template: {} with {} attachments", templateName, attachments.size());
            // Save final execution state only once
            // Note: responseContent is @Transient, so we need to re-attach it after save
            execution = promptExecutionRepository.save(execution);
            execution.setResponseContent(responseContent);
            return execution;

        }
        catch (Exception e) {
            log.error("Failed to execute prompt template: {} with attachments", templateName, e);

            execution.markFailed(e.getMessage());

            // Save final execution state only once
            return promptExecutionRepository.save(execution);
        }
    }

    @Override
    public String renderTemplate(String templateContent, Map<String, Object> parameters) {
        if (templateContent == null || templateContent.trim().isEmpty()) {
            return "";
        }

        try {
            // Use cached compiled template to prevent Metaspace leak
            // Each compileInline() generates bytecode that stays in Metaspace forever
            Template template = templateCache.computeIfAbsent(templateContent, content -> {
                try {
                    return handlebars.compileInline(content);
                }
                catch (IOException e) {
                    throw new UncheckedIOException("Failed to compile Handlebars template", e);
                }
            });
            return template.apply(parameters);
        }
        catch (Exception e) {
            log.warn("Handlebars template rendering failed: {}, falling back to simple substitution", e.getMessage());

            // Fallback to simple parameter substitution using {{parameter}} syntax
            String rendered = templateContent;
            for (Map.Entry<String, Object> entry : parameters.entrySet()) {
                String paramName = entry.getKey();
                String paramValue = entry.getValue() != null ? entry.getValue().toString() : "";

                String placeholder = "{{" + paramName + "}}";
                rendered = rendered.replace(placeholder, paramValue);
            }
            return rendered;
        }
    }

    @Override
    public List<String> validateParameters(String templateName, Map<String, Object> parameters) {
        List<String> errors = new ArrayList<>();

        Optional<PromptTemplate> templateOpt = promptTemplateService.getTemplateByName(templateName);
        if (templateOpt.isEmpty()) {
            errors.add("Template not found: " + templateName);
            return errors;
        }

        return errors;
    }

    @Override
    public List<PromptExecution> getExecutionsForTemplate(String templateName, int limit) {
        return promptExecutionRepository.findRecentExecutions(templateName, PageRequest.of(0, limit));
    }

    @Override
    public List<PromptExecution> getRecentFailedExecutions(int limit) {
        return promptExecutionRepository.findFailedExecutions(PageRequest.of(0, limit));
    }

    @Override
    public Map<String, Object> getExecutionStatistics() {
        Map<String, Object> stats = new HashMap<>();

        LocalDateTime weekAgo = LocalDateTime.now().minusWeeks(1);
        List<Object[]> weeklyStats = promptExecutionRepository.getExecutionStatistics(weekAgo);

        stats.put("totalExecutions", promptExecutionRepository.count());
        stats.put("weeklyStats", weeklyStats);
        stats.put("recentFailures", promptExecutionRepository.findFailedExecutions(PageRequest.of(0, 10)));

        return stats;
    }

    @Override
    public Map<String, Object> getDashboardMetrics() {
        Map<String, Object> metrics = new HashMap<>();

        try {
            // Calculate time ranges
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime weekAgo = now.minusWeeks(4);
            LocalDateTime dayAgo = now.minusDays(1);

            // Total executions
            long totalExecutions = promptExecutionRepository.count();
            metrics.put("totalExecutions", totalExecutions);

            // Success rate calculation
            List<Object[]> statusCounts = promptExecutionRepository.countExecutionsByStatus(weekAgo, now);
            long totalWeeklyExecutions = statusCounts != null
                    ? statusCounts.stream().mapToLong(obj -> ((Number) obj[1]).longValue()).sum() : 0L;
            long successfulExecutions = statusCounts != null ? statusCounts.stream()
                .filter(obj -> "COMPLETED".equals(obj[0].toString()))
                .mapToLong(obj -> ((Number) obj[1]).longValue())
                .sum() : 0L;

            double successRate = totalWeeklyExecutions > 0 ? (double) successfulExecutions / totalWeeklyExecutions * 100
                    : 0.0;
            metrics.put("successRate", Math.round(successRate * 10.0) / 10.0);

            // Average duration calculation
            List<PromptExecution> weeklyExecutions = promptExecutionRepository.findByDateRange(weekAgo, now);
            Double avgDuration = weeklyExecutions != null && !weeklyExecutions.isEmpty() ? weeklyExecutions.stream()
                .filter(execution -> execution.getStatus() == PromptExecution.ExecutionStatus.COMPLETED)
                .filter(execution -> execution.getDurationMs() != null)
                .mapToLong(PromptExecution::getDurationMs)
                .average()
                .orElse(0.0) : 0.0;
            metrics.put("avgDuration", Math.round(avgDuration));

            // Token usage metrics
            // NOTE: Cache statistics removed - LiteLLM handles caching via Langfuse
            long totalTokens = promptExecutionRepository.getTotalTokens(weekAgo, now).orElse(0L);
            metrics.put("totalTokens", totalTokens);

            // Additional metrics for detailed dashboard
            metrics.put("weeklyExecutions", totalWeeklyExecutions);

            List<PromptExecution> dailyExecutions = promptExecutionRepository.findByDateRange(dayAgo, now);
            metrics.put("dailyExecutions", dailyExecutions != null ? dailyExecutions.size() : 0);

            metrics.put("period", "Last 7 days");

            log.debug(
                    "Dashboard metrics calculated: totalExecutions={}, successRate={}%, avgDuration={}ms, totalTokens={}",
                    totalExecutions, successRate, avgDuration, totalTokens);

            return metrics;

        }
        catch (Exception e) {
            log.warn("Error calculating dashboard metrics, returning default values: {}", e.getMessage());

            // Return safe default values
            metrics.put("totalExecutions", 0L);
            metrics.put("successRate", 0.0);
            metrics.put("avgDuration", 0L);
            metrics.put("totalTokens", 0L);
            metrics.put("weeklyExecutions", 0L);
            metrics.put("dailyExecutions", 0L);
            metrics.put("period", "No data available");

            return metrics;
        }
    }

    @Override
    public Map<String, Object> getDashboardMetrics(int days) {
        Map<String, Object> metrics = new HashMap<>();

        try {
            // Calculate time ranges based on days parameter
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime startTime = now.minusDays(days);

            // Total executions
            long totalExecutions = promptExecutionRepository.count();
            metrics.put("totalExecutions", totalExecutions);

            // Success rate calculation for the specified period
            List<Object[]> statusCounts = promptExecutionRepository.countExecutionsByStatus(startTime, now);
            long totalPeriodExecutions = statusCounts != null
                    ? statusCounts.stream().mapToLong(obj -> ((Number) obj[1]).longValue()).sum() : 0L;
            long successfulExecutions = statusCounts != null ? statusCounts.stream()
                .filter(obj -> "COMPLETED".equals(obj[0].toString()))
                .mapToLong(obj -> ((Number) obj[1]).longValue())
                .sum() : 0L;

            double successRate = totalPeriodExecutions > 0 ? (double) successfulExecutions / totalPeriodExecutions * 100
                    : 0.0;
            metrics.put("successRate", Math.round(successRate * 10.0) / 10.0);

            // Average duration calculation for the specified period
            List<PromptExecution> periodExecutions = promptExecutionRepository.findByDateRange(startTime, now);
            Double avgDuration = periodExecutions != null && !periodExecutions.isEmpty() ? periodExecutions.stream()
                .filter(execution -> execution.getStatus() == PromptExecution.ExecutionStatus.COMPLETED)
                .filter(execution -> execution.getDurationMs() != null)
                .mapToLong(PromptExecution::getDurationMs)
                .average()
                .orElse(0.0) : 0.0;
            metrics.put("avgDuration", Math.round(avgDuration));

            // Token usage metrics
            // NOTE: Cache statistics removed - LiteLLM handles caching via Langfuse
            long totalTokens = promptExecutionRepository.getTotalTokens(startTime, now).orElse(0L);
            metrics.put("totalTokens", totalTokens);

            // Additional metrics for the specified period
            metrics.put("weeklyExecutions", totalPeriodExecutions);

            // Daily executions (last 24 hours regardless of the period)
            LocalDateTime dayAgo = now.minusDays(1);
            List<PromptExecution> dailyExecutions = promptExecutionRepository.findByDateRange(dayAgo, now);
            metrics.put("dailyExecutions", dailyExecutions != null ? dailyExecutions.size() : 0);

            // Set period description based on days
            String periodDescription = getPeriodDescription(days);
            metrics.put("period", periodDescription);

            log.debug(
                    "Dashboard metrics calculated for {} days: totalExecutions={}, successRate={}%, avgDuration={}ms, totalTokens={}",
                    days, totalExecutions, successRate, avgDuration, totalTokens);

            return metrics;

        }
        catch (Exception e) {
            log.warn("Error calculating dashboard metrics for {} days, returning default values: {}", days,
                    e.getMessage());

            // Return safe default values
            metrics.put("totalExecutions", 0L);
            metrics.put("successRate", 0.0);
            metrics.put("avgDuration", 0L);
            metrics.put("totalTokens", 0L);
            metrics.put("weeklyExecutions", 0L);
            metrics.put("dailyExecutions", 0L);
            metrics.put("period", getPeriodDescription(days));

            return metrics;
        }
    }

    @Override
    public List<CaseTokenUsageRow> getDailyTokenUsageReport(int days) {
        int effectiveDays = Math.max(1, days);
        java.time.LocalDate startDate = java.time.LocalDate.now().minusDays(effectiveDays - 1L);
        return caseTokenUsageService.getDailyUsage(startDate);
    }

    @Override
    public List<CaseTokenUsageRow> getCaseTokenUsage(String caseId) {
        return caseTokenUsageService.getUsageByCase(caseId);
    }

    @Override
    public List<CaseTokenUsageRow> getAggregatedCaseTokenUsage(int days) {
        int effectiveDays = Math.max(1, days);
        java.time.LocalDate startDate = java.time.LocalDate.now().minusDays(effectiveDays - 1L);
        return caseTokenUsageService.getAggregatedByCase(startDate);
    }

    private String getPeriodDescription(int days) {
        return switch (days) {
            case 1 -> "Last 24 hours";
            case 3 -> "Last 3 days";
            case 7 -> "Last 7 days";
            case 30 -> "Last 30 days";
            case 90 -> "Last 90 days";
            default -> "Last " + days + " days";
        };
    }

    // Private helper methods

    /**
     * Process AI response - extracts valid JSON from potentially malformed LLM output.
     * Handles markdown code blocks, text before/after JSON, and validates JSON structure.
     */
    private String processAIResponse(String rawResponse, String outputSchema) {
        if (rawResponse == null || rawResponse.trim().isEmpty()) {
            return rawResponse;
        }

        String processed = JsonParsingUtils.extractJsonFromResponse(rawResponse);

        if (processed.length() != rawResponse.length()) {
            log.debug("Cleaned AI response: {} chars -> {} chars", rawResponse.length(), processed.length());
        }

        return processed;
    }

    /**
     * Update execution metrics from Spring AI response
     */
    private void updateExecutionMetricsFromResponse(PromptExecution execution,
            com.cosxai.legalcase.service.ai.model.AIResponse response) {
        execution.getTokenUsage().setPromptTokens(response.getPromptTokens());
        execution.getTokenUsage().setCompletionTokens(response.getCompletionTokens());
    }

    /**
     * Estimate token usage for streaming responses (since exact counts aren't available
     * during streaming)
     */
    private void estimateTokenUsageForStreaming(PromptExecution execution, String systemMessage, String userMessage,
            String response, PromptTemplate.AIModel model) {
        // Simple token estimation: ~4 characters per token (rough average for English
        // text)
        int promptTokens = estimateTokenCount(systemMessage) + estimateTokenCount(userMessage);
        int completionTokens = estimateTokenCount(response);
        int totalTokens = promptTokens + completionTokens;

        // Create token usage object (totalTokens is computed automatically)
        PromptExecution.TokenUsage tokenUsage = PromptExecution.TokenUsage.builder()
            .promptTokens(promptTokens)
            .completionTokens(completionTokens)
            .build();

        execution.setTokenUsage(tokenUsage);
    }

    /**
     * Simple token count estimation for text
     */
    private int estimateTokenCount(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        // Rough estimate: ~4 characters per token for English text
        // This is a simplified estimation; actual tokenization is more complex
        return Math.max(1, text.length() / 4);
    }

    /**
     * Validate parameter type
     */
    private boolean validateParameterType(Object value, PromptTemplate.ParameterType expectedType) {
        if (value == null)
            return true;

        return switch (expectedType) {
            case STRING -> true;
            case INTEGER -> value instanceof Integer || value instanceof Long;
            case DECIMAL -> value instanceof Number;
            case BOOLEAN -> value instanceof Boolean;
            case JSON -> value instanceof Map || value instanceof List || value instanceof String;
            case FILE_URL -> value instanceof String && value.toString().startsWith("http");
            case DATE -> value instanceof String;
            case ENUM -> value instanceof String;
        };
    }

    /**
     * Safely extract a long value from various data types returned by database queries
     * Handles Number, Object[], null, and other unexpected types gracefully
     */
    private long extractLongValue(Object value, String fieldName) {
        if (value == null) {
            log.debug("Database returned null for {}, using 0", fieldName);
            return 0L;
        }

        // Direct Number conversion
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }

        // Handle nested Object[] case (PostgreSQL sometimes returns nested arrays)
        if (value instanceof Object[]) {
            Object[] array = (Object[]) value;
            if (array.length > 0 && array[0] instanceof Number) {
                log.debug("Extracting {} from nested array, using first element: {}", fieldName, array[0]);
                return ((Number) array[0]).longValue();
            }
            else if (array.length > 0) {
                log.warn("Nested array for {} contains non-numeric value: {} (type: {})", fieldName, array[0],
                        array[0] != null ? array[0].getClass().getName() : "null");
            }
            else {
                log.warn("Empty array returned for {}", fieldName);
            }
            return 0L;
        }

        // Try to parse string representations
        if (value instanceof String) {
            try {
                return Long.parseLong((String) value);
            }
            catch (NumberFormatException e) {
                log.warn("Cannot parse string '{}' as long for {}", value, fieldName);
                return 0L;
            }
        }

        // Unexpected type
        log.warn("Unexpected data type for {}: {} (value: {})", fieldName, value.getClass().getName(), value);
        return 0L;
    }

    private java.time.LocalDate extractLocalDate(Object value, String fieldName) {
        if (value == null) {
            throw new IllegalArgumentException("Database returned null for " + fieldName);
        }
        if (value instanceof java.time.LocalDate localDate) {
            return localDate;
        }
        if (value instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        if (value instanceof java.util.Date utilDate) {
            return utilDate.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        }
        throw new IllegalArgumentException("Unexpected data type for " + fieldName + ": " + value.getClass().getName()
                + " (value: " + value + ")");
    }

    // ==========================================================================
    // NOTE: Application-level caching methods have been REMOVED.
    // LiteLLM AI Gateway now handles all caching functionality:
    // - Semantic caching with Redis
    // - Cache invalidation based on model/prompt similarity
    // - Token usage tracking via Langfuse
    // See: be-ai-gateway/litellm_config.yaml for cache configuration.
    // ==========================================================================

    @Override
    public String executePromptWithStreaming(String templateName, Map<String, Object> parameters,
            Consumer<String> chunkCallback) {
        // For backward compatibility, delegate to the new method with null userMessage
        return executePromptWithStreaming(templateName, parameters, (String) null, chunkCallback);
    }

    @Override
    public String executePromptWithStreaming(String templateName, Map<String, Object> parameters,
            PromptTemplate.AIModel model, Consumer<String> chunkCallback) {
        // For backward compatibility, delegate to the new method with null userMessage
        return executePromptWithStreaming(templateName, parameters, null, model, chunkCallback);
    }

    @Override
    public String executePromptWithStreaming(String templateName, Map<String, Object> parameters, String userMessage,
            Consumer<String> chunkCallback) {
        // Delegate to the main implementation with null model override (uses template's
        // default model)
        return executePromptWithStreaming(templateName, parameters, userMessage, null, chunkCallback);
    }

    @Override
    public String executePromptWithStreaming(String templateName, Map<String, Object> parameters, String userMessage,
            PromptTemplate.AIModel model, Consumer<String> chunkCallback) {
        log.info("Executing prompt template with streaming: {} with {} parameters, userMessage: {}, model override",
                templateName, parameters.size(), userMessage != null);

        // Get template
        PromptTemplate template = promptTemplateService.getTemplateByName(templateName)
            .orElseThrow(() -> new IllegalArgumentException("Template not found: " + templateName));

        // Validate parameters
        List<String> validationErrors = validateParameters(templateName, parameters);
        if (!validationErrors.isEmpty()) {
            throw new IllegalArgumentException("Parameter validation failed: " + String.join(", ", validationErrors));
        }

        PromptTemplate.AIModel finalModel = model != null ? model : template.getModel();
        // Create execution record for tracking
        Map<String, Object> executionMetadata = new HashMap<>();
        executionMetadata.put("streaming", true);

        String referenceId = parameters != null && parameters.containsKey("caseId")
                ? String.valueOf(parameters.get("caseId")) : null;
        String documentId = parameters != null && parameters.containsKey("documentId")
                ? String.valueOf(parameters.get("documentId")) : null;

        PromptExecution execution = PromptExecution.builder()
            .templateId(template.getId())
            .templateName(templateName)
            .inputParameters(parameters)
            .aiModel(finalModel.getModelName())
            .aiProvider(finalModel.getProvider().name())
            .executionSource(PromptExecution.ExecutionSource.API)
            .status(PromptExecution.ExecutionStatus.PENDING)
            .metadata(executionMetadata)
            .referenceId(referenceId)
            .documentId(documentId)
            .build();

        try {
            // Mark execution as started
            execution.markStarted();

            // Render prompts based on structure type
            // Note: renderedPrompt is no longer stored - use traceId to look up in
            // Langfuse
            String systemMessage;
            String renderedUserMessage = userMessage;

            if (template.isSplitPrompt()) {
                // Split structure: render system and user prompts separately
                systemMessage = renderTemplate(template.getSystemPrompt(), parameters);
                if (template.getUserPrompt() != null && !template.getUserPrompt().trim().isEmpty()) {
                    // If template has a user prompt, render it and combine with
                    // additional userMessage
                    String templateUserPrompt = renderTemplate(template.getUserPrompt(), parameters);
                    renderedUserMessage = userMessage != null ? templateUserPrompt + "\n\n" + userMessage
                            : templateUserPrompt;
                }
            }
            else {
                // Unified structure: render single content as system message
                systemMessage = renderTemplate(template.getContent(), parameters);
                // For unified structure, if no userMessage provided, use a default prompt
                // to satisfy AIRequest validation (system message alone is not enough)
                if (renderedUserMessage == null || renderedUserMessage.trim().isEmpty()) {
                    renderedUserMessage = "Please proceed with the task as described in the system instructions.";
                }
            }

            // Save initial execution record
            execution = promptExecutionRepository.save(execution);

            log.debug("Rendered system message ({} chars) for streaming execution with model override",
                    systemMessage.length());
            log.debug("User message ({} chars) for streaming execution",
                    renderedUserMessage != null ? renderedUserMessage.length() : 0);

            // Execute AI model call with streaming using SpringAI service with proper
            // message separation
            AIRequest request = AIRequest.builder()
                .model(finalModel)
                .systemMessage(systemMessage)
                .userPrompt(renderedUserMessage)
                .modelConfig(template.getModelConfig())
                .streamingCallback(chunkCallback)
                .build();
            com.cosxai.legalcase.service.ai.model.AIResponse streamResponse = aiExecutionService.execute(request);
            String finalResponse = streamResponse.getContent();

            // Mark execution as completed with trace ID for Langfuse lookup
            // Content is stored in transient field for immediate use by callers
            execution.markCompleted(streamResponse.getRequestId(), finalResponse);

            // Estimate token usage for streaming (since we don't get exact counts from
            // streaming).
            estimateTokenUsageForStreaming(execution, systemMessage, userMessage, finalResponse, finalModel);

            log.info("Successfully executed streaming prompt template: {} with model override", templateName);

            // Save final execution state
            // Note: responseContent is @Transient, so we need to re-attach it after save
            execution = promptExecutionRepository.save(execution);
            execution.setResponseContent(finalResponse);

            return finalResponse;

        }
        catch (Exception e) {
            log.error("Failed to execute streaming prompt template: {} with model override", templateName, e);

            // Mark execution as failed
            execution.markFailed(e.getMessage());

            // Save failed execution state
            promptExecutionRepository.save(execution);

            throw new RuntimeException("Streaming prompt execution failed: " + e.getMessage(), e);
        }
    }

    @Override
    public String executeCustomPromptWithStreaming(String templateName, String promptContent,
            Map<String, Object> parameters, PromptTemplate.AIModel model, Consumer<String> chunkCallback) {
        log.info("Executing custom prompt with streaming: {}", templateName);

        try {
            // Render custom system message with parameters
            String systemMessage = renderTemplate(promptContent, parameters);
            log.debug("Rendered custom system message ({} chars) for streaming execution", systemMessage.length());

            // For custom prompts, userMessage might be in parameters - extract it if
            // needed
            String userMessage = null;
            if (parameters != null && parameters.containsKey("userMessage")) {
                userMessage = (String) parameters.get("userMessage");
            }
            log.debug("User message ({} chars) for streaming execution",
                    userMessage != null ? userMessage.length() : 0);

            // Execute AI model call with streaming using SpringAI service with proper
            // message separation
            AIRequest request = AIRequest.builder()
                .model(model)
                .systemMessage(systemMessage)
                .userPrompt(userMessage)
                .modelConfig(new HashMap<>())
                .streamingCallback(chunkCallback)
                .build();
            com.cosxai.legalcase.service.ai.model.AIResponse streamResponse = aiExecutionService.execute(request);
            String finalResponse = streamResponse.getContent();

            log.info("Successfully executed streaming custom prompt: {}", templateName);
            return finalResponse;

        }
        catch (Exception e) {
            log.error("Failed to execute streaming custom prompt: {}", templateName, e);
            throw new RuntimeException("Streaming custom prompt execution failed: " + e.getMessage(), e);
        }
    }

    @Override
    public String executePromptWithStreamingAndAttachments(String templateName, Map<String, Object> parameters,
            PromptTemplate.AIModel model, List<FileAttachmentDTO> attachments, Consumer<String> chunkCallback) {
        // TODO: Implement streaming with attachments support in SpringAIService
        // For now, fall back to regular execution with attachments as streaming with
        // attachments requires additional implementation
        log.warn("Streaming with attachments not yet implemented, falling back to regular execution for template: {}",
                templateName);
        PromptExecution execution = executePrompt(templateName, parameters, model, attachments);

        // Simulate streaming by sending the complete result at once
        String result = execution.getContent();
        chunkCallback.accept(result);

        return result;
    }

    /**
     * Internal unified method for executing prompts with Structured Outputs. Supports
     * optional attachments for vision models and includes retry mechanism.
     * @param templateName Template name
     * @param parameters Input parameters
     * @param jsonSchema JSON schema for structured outputs
     * @param attachments Optional file attachments (null for non-vision calls)
     * @param forceNativeMode Optional per-request native mode override (null = use global
     * config)
     * @return PromptExecution result
     */
    public PromptExecution executePromptWithStructuredOutputs(String templateName, Map<String, Object> parameters,
            Map<String, Object> jsonSchema, List<FileAttachmentDTO> attachments, Boolean forceNativeMode) {

        boolean hasAttachments = (attachments != null && !attachments.isEmpty());

        log.info("🔧 Executing prompt with Structured Outputs{}: {} (schema properties: {}, attachments: {})",
                hasAttachments ? " + Attachments" : "", templateName,
                jsonSchema.get("properties") != null ? ((Map<?, ?>) jsonSchema.get("properties")).size() : 0,
                hasAttachments ? attachments.size() : 0);

        // Get template
        PromptTemplate template = promptTemplateService.getTemplateByName(templateName)
            .orElseThrow(() -> new IllegalArgumentException("Template not found: " + templateName));

        // Validate parameters
        List<String> validationErrors = validateParameters(templateName, parameters);
        if (!validationErrors.isEmpty()) {
            throw new IllegalArgumentException("Parameter validation failed: " + String.join(", ", validationErrors));
        }

        // Determine model - must support both Structured Outputs (and vision if
        // attachments present)
        PromptTemplate.AIModel finalModel = template.getModel();

        // NOTE: Application-level caching removed - LiteLLM handles caching

        // Create execution record with metadata
        Map<String, Object> executionMetadata = new HashMap<>();
        executionMetadata.put("structured_outputs_enabled", true);
        executionMetadata.put("has_attachments", hasAttachments);
        if (hasAttachments) {
            executionMetadata.put("attachment_count", attachments.size());
        }
        executionMetadata.put("schema_complexity", calculateSchemaComplexity(jsonSchema));

        // Store JSON Schema information for traceability
        try {
            // Calculate schema hash for cache invalidation
            String schemaJson = objectMapper.writeValueAsString(jsonSchema);
            String schemaHash = HashUtils.generateContentHash(schemaJson);
            executionMetadata.put("jsonSchemaHash", schemaHash);

            // Store schema metadata (not full schema to avoid large storage)
            Map<String, Object> schemaMetadata = new HashMap<>();
            schemaMetadata.put("propertyCount",
                    jsonSchema.containsKey("properties") ? ((Map<?, ?>) jsonSchema.get("properties")).size() : 0);
            schemaMetadata.put("hasDefinitions", jsonSchema.containsKey("definitions"));
            schemaMetadata.put("schemaType", jsonSchema.get("$schema"));
            executionMetadata.put("jsonSchemaMetadata", schemaMetadata);

            // Optionally store full schema if it's not too large
            if (schemaJson.length() < maxSchemaSize) {
                executionMetadata.put("jsonSchema", jsonSchema);
                log.debug("Stored full JSON Schema in execution metadata ({} chars, limit: {})", schemaJson.length(),
                        maxSchemaSize);
            }
            else {
                log.debug("JSON Schema too large ({} chars, limit: {}), storing only hash and metadata",
                        schemaJson.length(), maxSchemaSize);
            }
        }
        catch (Exception e) {
            log.warn("Failed to store JSON Schema information in metadata: {}", e.getMessage());
        }

        // Store attachment metadata (not content) for debugging
        if (hasAttachments) {
            List<Map<String, Object>> attachmentMetadata = attachments.stream().map(att -> {
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("name", att.getName() != null ? att.getName() : "unknown");
                metadata.put("type", att.getType() != null ? att.getType() : "unknown");
                metadata.put("size", att.getSize() != null ? att.getSize() : 0L);
                metadata.put("contentHash", att.getContentBase64() != null
                        ? HashUtils.generateContentHash(att.getContentBase64()) : "no-content");
                return metadata;
            }).collect(Collectors.toList());
            executionMetadata.put("attachments", attachmentMetadata);
        }

        String referenceId = parameters != null && parameters.containsKey("caseId")
                ? String.valueOf(parameters.get("caseId")) : null;
        String documentId = parameters != null && parameters.containsKey("documentId")
                ? String.valueOf(parameters.get("documentId")) : null;

        PromptExecution execution = PromptExecution.builder()
            .templateId(template.getId())
            .templateName(templateName)
            .inputParameters(parameters)
            .aiModel(finalModel.getModelName())
            .aiProvider(finalModel.getProvider().name())
            .executionSource(PromptExecution.ExecutionSource.API)
            .status(PromptExecution.ExecutionStatus.PENDING)
            .metadata(executionMetadata)
            .referenceId(referenceId)
            .documentId(documentId)
            .build();

        // Get retry configuration
        StructuredOutputsProperties.RetryConfig retryConfig = structuredOutputsProps.getRetry();
        int maxAttempts = retryConfig.isEnabled() ? Math.max(1, retryConfig.getMaxAttempts()) : 1;

        com.cosxai.legalcase.service.ai.exception.JsonValidationException lastValidationException = null;
        String lastRawResponse = null;

        try {
            // Mark execution as started
            execution.markStarted();

            // Render prompts based on structure type
            // Note: renderedPrompt is no longer stored - use traceId to look up in
            // Langfuse
            String systemMessage = null;
            String userPrompt;

            if (template.isSplitPrompt()) {
                // Split structure: render system and user prompts separately
                systemMessage = renderTemplate(template.getSystemPrompt(), parameters);
                userPrompt = renderTemplate(template.getUserPrompt(), parameters);
            }
            else {
                // Unified structure: render single content as user prompt
                userPrompt = renderTemplate(template.getContent(), parameters);
            }

            // Save execution before API call (for tracking)
            execution = promptExecutionRepository.save(execution);

            // Retry loop for AI calls with JSON validation
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                try {
                    if (attempt > 1) {
                        log.info("🔄 Retry attempt {}/{} for template: {}", attempt, maxAttempts, templateName);
                    }

                    // Execute with Structured Outputs via SpringAIService
                    log.debug("Calling AI with Structured Outputs{} schema enforcement (attempt {}/{})",
                            hasAttachments ? " + Attachments" : "", attempt, maxAttempts);

                    AIRequest.AIRequestBuilder requestBuilder = AIRequest.builder()
                        .model(finalModel)
                        .systemMessage(systemMessage)
                        .userPrompt(userPrompt)
                        .modelConfig(template.getModelConfig())
                        .jsonSchema(jsonSchema)
                        .forceNativeMode(forceNativeMode);

                    // Conditionally add attachments for vision support
                    if (hasAttachments) {
                        requestBuilder.attachments(attachments);
                    }

                    AIRequest request = requestBuilder.build();
                    com.cosxai.legalcase.service.ai.model.AIResponse soResponse = aiExecutionService.execute(request);
                    String aiResponse = soResponse.getContent();

                    // Process response - clean up markdown JSON blocks if present
                    String cleanedResponse = processAIResponse(aiResponse, null);

                    // Mark execution as completed with trace ID for Langfuse lookup
                    // Content is stored in transient field for immediate use by callers
                    execution.markCompleted(soResponse.getRequestId(), cleanedResponse);

                    // Resolve actual model used (important for AUTO_SELECT)
                    PromptTemplate.AIModel actualModel = finalModel;
                    if (finalModel.isAutoSelect() && soResponse.getModelEnum() != null) {
                        try {
                            actualModel = PromptTemplate.AIModel.valueOf(soResponse.getModelEnum());
                            log.debug("Resolved AUTO_SELECT to actual model: {}", actualModel);
                        }
                        catch (IllegalArgumentException e) {
                            log.warn("Failed to resolve model enum '{}', using fallback model for usage tracking",
                                    soResponse.getModelEnum());
                            actualModel = PromptTemplate.AIModel.AZURE_GPT5; // Safe
                                                                             // fallback
                        }
                    }
                    execution.setAiProvider(actualModel.getProvider().name());

                    // Estimate token usage (SpringAI may not return usage for Structured
                    // Outputs)
                    String combinedPrompt = systemMessage != null ? systemMessage + "\n" + userPrompt : userPrompt;
                    estimateTokenUsageForStructuredOutputs(execution, combinedPrompt, aiResponse, actualModel);

                    // Save final execution state
                    // Note: cleanedResponse is @Transient, so we need to re-attach it
                    // after save
                    execution = promptExecutionRepository.save(execution);
                    execution.setResponseContent(cleanedResponse);
                    caseTokenUsageService.record(execution);

                    String retryInfo = attempt > 1
                            ? String.format(" (succeeded on attempt %d/%d)", attempt, maxAttempts) : "";
                    log.info("✅ Structured Outputs execution completed: {} in {}ms{}", templateName,
                            execution.getDurationMs(), retryInfo);

                    return execution;
                }
                catch (com.cosxai.legalcase.service.ai.exception.JsonValidationException e) {
                    lastValidationException = e;
                    lastRawResponse = e.getRawResponse();

                    if (attempt < maxAttempts) {
                        // Not the last attempt, retry
                        log.warn("⚠️ JSON validation failed on attempt {}/{} for {}: {}. Retrying...", attempt,
                                maxAttempts, templateName, e.getMessage());
                        // Loop will continue to next attempt
                    }
                    else {
                        // Last attempt failed, will handle below
                        log.error("❌ JSON validation failed on final attempt {}/{} for {}: {}", attempt, maxAttempts,
                                templateName, e.getMessage());
                        throw e; // Re-throw to be caught by outer catch block
                    }
                }
            }

            // Should never reach here, but just in case
            throw new RuntimeException("Unexpected state: retry loop completed without success or exception");

        }
        catch (com.cosxai.legalcase.service.ai.exception.JsonValidationException e) {
            // All retry attempts exhausted, save the last failed attempt
            log.error("❌ JSON validation failed for {} after {} attempts: {}", templateName, maxAttempts,
                    e.getMessage(), e);

            // Safely update and save failed execution (handles detached entity)
            execution = safeUpdateFailedExecution(execution, e.getMessage(), e.getRawResponse());

            throw new RuntimeException(
                    String.format("JSON validation failed after %d attempts: %s", maxAttempts, e.getMessage()), e);
        }
        catch (Exception e) {
            log.error("❌ Structured Outputs execution failed for {}: {}", templateName, e.getMessage(), e);

            // Try to extract rawResponse from wrapped JsonValidationException
            String extractedRawResponse = extractRawResponseFromException(e);

            // Safely update and save failed execution (handles detached entity)
            execution = safeUpdateFailedExecution(execution, e.getMessage(), extractedRawResponse);

            throw new RuntimeException("Structured Outputs execution failed: " + e.getMessage(), e);
        }
    }

    /**
     * Estimate token usage for Structured Outputs (since exact counts may not be
     * available)
     */
    private void estimateTokenUsageForStructuredOutputs(PromptExecution execution, String prompt, String response,
            PromptTemplate.AIModel model) {
        int promptTokens = estimateTokenCount(prompt);
        int completionTokens = estimateTokenCount(response);
        int totalTokens = promptTokens + completionTokens;

        // Create token usage object (totalTokens is computed automatically)
        PromptExecution.TokenUsage tokenUsage = PromptExecution.TokenUsage.builder()
            .promptTokens(promptTokens)
            .completionTokens(completionTokens)
            .build();

        execution.setTokenUsage(tokenUsage);
        log.debug("Estimated token usage for Structured Outputs: {} prompt + {} completion = {} total tokens",
                promptTokens, completionTokens, totalTokens);
    }

    /**
     * Safely update and save a failed PromptExecution in a separate transaction.
     *
     * <p>
     * This method delegates to {@link PromptExecutionErrorRecorder} which runs in a
     * REQUIRES_NEW transaction. This ensures the error is persisted even when the parent
     * transaction rolls back due to exceptions (e.g., rate limits, AI failures).
     * @param execution The execution to update (may be detached)
     * @param errorMessage Error message to set
     * @param rawResponse Optional raw response to preserve
     * @return The updated and saved execution
     */
    private PromptExecution safeUpdateFailedExecution(PromptExecution execution, String errorMessage,
            String rawResponse) {
        // Delegate to dedicated error recorder service with REQUIRES_NEW transaction
        return errorRecorder.recordFailedExecution(execution, errorMessage, rawResponse);
    }

    /**
     * Extract rawResponse from wrapped JsonValidationException if present. Traverses the
     * exception cause chain to find JsonValidationException.
     * @param e The exception to inspect
     * @return The raw response if found, null otherwise
     */
    private String extractRawResponseFromException(Throwable e) {
        Throwable current = e;
        int depth = 0;
        final int maxDepth = 10; // Prevent infinite loops

        while (current != null && depth < maxDepth) {
            if (current instanceof com.cosxai.legalcase.service.ai.exception.JsonValidationException jve) {
                String rawResponse = jve.getRawResponse();
                if (rawResponse != null && !rawResponse.isEmpty()) {
                    log.debug("Extracted rawResponse from wrapped JsonValidationException at depth {}", depth);
                    return rawResponse;
                }
            }
            current = current.getCause();
            depth++;
        }

        return null;
    }

    /**
     * Calculate schema complexity for monitoring
     */
    @SuppressWarnings("unchecked")
    private int calculateSchemaComplexity(Map<String, Object> schema) {
        int complexity = 0;

        if (schema.containsKey("properties")) {
            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
            complexity += properties.size();
        }

        if (schema.containsKey("definitions")) {
            Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
            complexity += definitions.size() * 2; // Definitions add more complexity
        }

        return complexity;
    }

}
