package com.cosxai.legalcase.service.ai;

import com.cosxai.legalcase.service.ai.builder.AIRequestBuilder;
import com.cosxai.legalcase.service.ai.model.AIRequest;
import com.cosxai.legalcase.service.ai.model.AIResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Facade service for AI integration using Spring AI framework. Delegates to
 * AIExecutionService for orchestration with rate limiting and load balancing.
 *
 * <p>
 * <b>Recommended usage:</b> Use {@link #newRequest()} for new code. Legacy methods
 * preserved for backward compatibility.
 *
 * @author COSX AI Team
 * @since 2.0.0
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SpringAIService {

    private final AIExecutionService executor;

    // ==================== MODERN FLUENT API ====================

    /**
     * Create a new AI request builder for fluent API usage.
     *
     * <p>
     * This is the recommended way to call AI models. Examples: <pre>{@code
     * // Simple text-to-text
     * AIResponse response = springAIService.newRequest()
     *     .forModel(AIModel.OPENAI_GPT4O_MINI)
     *     .userPrompt("Analyze this contract")
     *     .build();
     *
     * AIResponse result = executor.execute(response);
     *
     * // With structured output and attachments
     * AIRequest request = springAIService.newRequest()
     *     .forModel(AIModel.AZURE_GPT5)
     *     .systemMessage("You are an OCR expert")
     *     .userPrompt("Extract all form fields")
     *     .attachments(scannedDocuments)
     *     .structuredOutput(formSchema)
     *     .build();
     *
     * // Streaming
     * AIRequest streamRequest = springAIService.newRequest()
     *     .forModel(AIModel.OPENAI_GPT4O_MINI)
     *     .userPrompt("Search for relevant cases")
     *     .streaming(chunk -> System.out.print(chunk))
     *     .build();
     * }</pre>
     * @return A new AIRequestBuilder instance for fluent configuration
     */
    public AIRequestBuilder newRequest() {
        return AIRequestBuilder.forModel(null);
    }

    /**
     * Execute an AI request using the appropriate strategy.
     * @param request Configured AI request
     * @return AI response with content and metadata
     */
    public AIResponse execute(AIRequest request) {
        return executor.execute(request);
    }

}
