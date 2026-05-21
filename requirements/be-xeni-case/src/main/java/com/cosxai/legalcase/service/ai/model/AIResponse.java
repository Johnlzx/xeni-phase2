package com.cosxai.legalcase.service.ai.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Standardized AI response structure containing model output and metadata. Includes token
 * usage information for analytics.
 *
 * @author COSX AI Team
 * @since 2.0.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AIResponse {

    /**
     * Response content from the AI model
     */
    private String content;

    /**
     * Model name that generated the response (e.g., "gpt-5", "gemini-2.5-flash")
     */
    private String model;

    /**
     * Actual model enum that was used (for AUTO_SELECT resolution tracking) Example:
     * "AZURE_GPT5", "GEMINI_FLASH"
     */
    private String modelEnum;

    /**
     * Actual provider that was used (for AUTO_SELECT resolution tracking) Example:
     * "AZURE_OPENAI", "OPENROUTER", "OPENAI"
     */
    private String provider;

    /**
     * Number of tokens in the prompt
     */
    @Builder.Default
    private int promptTokens = 0;

    /**
     * Number of tokens in the completion
     */
    @Builder.Default
    private int completionTokens = 0;

    /**
     * Total tokens used (prompt + completion)
     */
    @Builder.Default
    private int totalTokens = 0;

    /**
     * Indicates if this response was generated using fallback mode (PromptInjection)
     * instead of native structured output due to schema validation errors.
     */
    @Builder.Default
    private boolean fallbackMode = false;

    /**
     * Request ID from LiteLLM/OpenAI for looking up full request/response in Langfuse.
     * Format: "chatcmpl-xxx" (e.g., "chatcmpl-D5ZbuVmCxtZxF0fbcON6bQ43yGbOw") This is
     * extracted from ChatResponse.metadata.id and can be used to find detailed
     * prompt/completion logs in Langfuse.
     */
    private String requestId;

    /**
     * Check if response has token usage information
     */
    public boolean hasTokenUsage() {
        return totalTokens > 0;
    }

    /**
     * Check if response has trace information for observability lookup
     */
    public boolean hasTraceInfo() {
        return requestId != null && !requestId.isEmpty();
    }

}
