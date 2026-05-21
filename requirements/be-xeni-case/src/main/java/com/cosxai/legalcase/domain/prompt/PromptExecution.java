package com.cosxai.legalcase.domain.prompt;

import com.cosxai.legalcase.domain.BaseAuditableEntity;
import com.cosxai.legalcase.util.MapToJsonConverter;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Entity to track prompt execution history and results Provides audit trail and analytics
 * for prompt-oriented programming
 */
@Entity
@Table(name = "prompt_executions")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PromptExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    /**
     * Template ID reference (no JPA relationship to reduce session overhead)
     */
    @Column(name = "template_id", nullable = true) // Allow null for custom executions
    private String templateId;

    /**
     * Template name at execution time (for historical reference)
     */
    @Column(name = "template_name", nullable = false, length = 100)
    private String templateName;

    /**
     * Execution status
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private ExecutionStatus status = ExecutionStatus.PENDING;

    /**
     * AI model name used for execution (e.g., "gpt-4o", "claude-3-opus")
     */
    @Column(name = "ai_model")
    private String aiModel;

    /**
     * Provider used for the request (e.g., "OPENAI", "AZURE_OPENAI", "OPENROUTER")
     */
    @Column(name = "ai_provider", length = 50)
    private String aiProvider;

    /**
     * Input parameters provided for execution
     */
    @Column(name = "input_parameters", columnDefinition = "TEXT")
    @Convert(converter = MapToJsonConverter.class)
    @Builder.Default
    private Map<String, Object> inputParameters = new HashMap<>();

    /**
     * Request ID (response ID from LiteLLM/OpenAI) for Langfuse lookup. Format:
     * "chatcmpl-xxx" (e.g., "chatcmpl-D5ZbuVmCxtZxF0fbcON6bQ43yGbOw") Use this ID to look
     * up full prompt/completion details in Langfuse.
     */
    @Column(name = "request_id", length = 64)
    private String requestId;

    /**
     * @deprecated No longer populated. Use requestId to look up in Langfuse. Column kept
     * for backward compatibility with historical data.
     */
    @Deprecated(forRemoval = true)
    @Column(name = "rendered_prompt", columnDefinition = "TEXT", insertable = false, updatable = false)
    private String renderedPrompt;

    /**
     * @deprecated No longer populated. Use requestId to look up in Langfuse. Column kept
     * for backward compatibility with historical data.
     */
    @Deprecated(forRemoval = true)
    @Column(name = "raw_response", columnDefinition = "TEXT", insertable = false, updatable = false)
    private String rawResponse;

    /**
     * Transient field to hold response content in memory for immediate use. Not persisted
     * to database - use requestId to look up in Langfuse for historical data. This allows
     * callers to access the AI response content without database storage.
     */
    @Transient
    private String responseContent;

    /**
     * Error message if execution failed
     */
    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    /**
     * Execution start time
     */
    @Column(name = "started_at")
    private LocalDateTime startedAt;

    /**
     * Execution completion time
     */
    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    /**
     * Execution duration in milliseconds
     */
    @Column(name = "duration_ms")
    private Long durationMs;

    /**
     * Token usage statistics
     */
    @Embedded
    @Builder.Default
    private TokenUsage tokenUsage = new TokenUsage();

    /**
     * @deprecated No longer populated. LiteLLM handles caching. Column kept for backward
     * compatibility with historical data.
     */
    @Deprecated(forRemoval = true)
    @Column(name = "from_cache", insertable = false, updatable = false)
    private Boolean fromCache;

    /**
     * @deprecated No longer populated. LiteLLM handles caching. Column kept for backward
     * compatibility with historical data.
     */
    @Deprecated(forRemoval = true)
    @Column(name = "original_execution_id", insertable = false, updatable = false)
    private String originalExecutionId;

    /**
     * Additional execution metadata
     */
    @Column(name = "metadata", columnDefinition = "TEXT")
    @Convert(converter = MapToJsonConverter.class)
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();

    /**
     * External business reference ID (e.g., profileId, caseId)
     */
    @Column(name = "reference_id")
    private String referenceId;

    /**
     * Document ID that triggered this prompt execution. Links AI processing to specific
     * documents for traceability.
     */
    @Column(name = "document_id")
    private String documentId;

    /**
     * Execution source (API, UI, SYSTEM)
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "execution_source")
    @Builder.Default
    private ExecutionSource executionSource = ExecutionSource.API;

    /**
     * Execution status enumeration
     */
    public enum ExecutionStatus {

        PENDING, RUNNING, COMPLETED, FAILED, CANCELLED, TIMEOUT

    }

    /**
     * Execution source enumeration
     */
    public enum ExecutionSource {

        API, UI, SYSTEM, SCHEDULED, WEBHOOK

    }

    /**
     * Token usage statistics
     */
    @Embeddable
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TokenUsage {

        @Column(name = "prompt_tokens")
        @Builder.Default
        private Integer promptTokens = 0;

        @Column(name = "completion_tokens")
        @Builder.Default
        private Integer completionTokens = 0;

    }

    /**
     * Mark execution as started
     */
    public void markStarted() {
        this.status = ExecutionStatus.RUNNING;
        this.startedAt = LocalDateTime.now();
    }

    /**
     * Mark execution as completed successfully with request ID for Langfuse lookup.
     * @param requestId Response ID from LiteLLM for looking up full details in Langfuse
     */
    public void markCompleted(String requestId) {
        this.status = ExecutionStatus.COMPLETED;
        this.completedAt = LocalDateTime.now();
        this.requestId = requestId;
        calculateDuration();
    }

    /**
     * Mark execution as completed with both request ID and response content. The content
     * is stored in a transient field for immediate use by callers, while requestId allows
     * lookup of full details in Langfuse.
     * @param requestId Response ID from LiteLLM for looking up full details in Langfuse
     * @param content AI response content (stored in memory only, not persisted)
     */
    public void markCompleted(String requestId, String content) {
        this.status = ExecutionStatus.COMPLETED;
        this.completedAt = LocalDateTime.now();
        this.requestId = requestId;
        this.responseContent = content;
        calculateDuration();
    }

    /**
     * Get the AI response content. For new executions (v2.5.0+), this returns the
     * transient responseContent. For historical executions, this falls back to the
     * deprecated rawResponse.
     * @return the AI response content, or null if not available
     */
    public String getContent() {
        // Prefer transient content (new executions)
        if (responseContent != null) {
            return responseContent;
        }
        // Fallback to deprecated rawResponse (historical executions)
        return rawResponse;
    }

    /**
     * Mark execution as failed
     */
    public void markFailed(String errorMessage) {
        this.status = ExecutionStatus.FAILED;
        this.completedAt = LocalDateTime.now();
        this.errorMessage = errorMessage;
        calculateDuration();
    }

    /**
     * Mark execution as failed with request ID for debugging in Langfuse.
     */
    public void markFailed(String errorMessage, String requestId) {
        this.status = ExecutionStatus.FAILED;
        this.completedAt = LocalDateTime.now();
        this.errorMessage = errorMessage;
        this.requestId = requestId;
        calculateDuration();
    }

    /**
     * Calculate execution duration
     */
    private void calculateDuration() {
        if (startedAt != null && completedAt != null) {
            this.durationMs = java.time.Duration.between(startedAt, completedAt).toMillis();
        }
    }

    /**
     * Check if execution was successful
     */
    public boolean isSuccessful() {
        return status == ExecutionStatus.COMPLETED && errorMessage == null;
    }

    /**
     * Get execution summary for logging
     */
    public String getExecutionSummary() {
        String modelInfo = aiProvider != null ? String.format("%s (%s)", aiModel, aiProvider) : String.valueOf(aiModel);
        return String.format("Execution[%s] Template[%s] Model[%s] Status[%s] Duration[%dms]", getId(), templateName,
                modelInfo, status, durationMs != null ? durationMs : 0);
    }

}
