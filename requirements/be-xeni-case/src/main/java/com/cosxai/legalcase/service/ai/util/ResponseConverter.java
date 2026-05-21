package com.cosxai.legalcase.service.ai.util;

import com.cosxai.legalcase.domain.prompt.PromptTemplate.AIModel;
import com.cosxai.legalcase.service.ai.model.AIResponse;
import org.springframework.ai.chat.model.ChatResponse;

/**
 * Utility class for converting Spring AI ChatResponse to our standardized AIResponse.
 * Extracts content, model info, and token usage.
 *
 * @author COSX AI Team
 * @since 2.0.0
 */
public class ResponseConverter {

    private ResponseConverter() {
        // Utility class
    }

    /**
     * Convert Spring AI ChatResponse to standardized AIResponse
     * @param response Spring AI chat response
     * @param model AI model used
     * @return Standardized AI response
     */
    public static AIResponse toAIResponse(ChatResponse response, AIModel model) {
        AIResponse.AIResponseBuilder builder = AIResponse.builder()
            .content(response.getResult().getOutput().getText())
            .model(model.name());

        // Extract token usage if available
        if (response.getMetadata() != null && response.getMetadata().getUsage() != null) {
            var usage = response.getMetadata().getUsage();

            if (usage.getPromptTokens() != null) {
                builder.promptTokens(usage.getPromptTokens().intValue());
            }

            if (usage.getTotalTokens() != null) {
                builder.totalTokens(usage.getTotalTokens().intValue());

                // Calculate completion tokens if not provided directly
                if (usage.getPromptTokens() != null) {
                    int completionTokens = usage.getTotalTokens().intValue() - usage.getPromptTokens().intValue();
                    builder.completionTokens(completionTokens);
                }
            }
        }

        return builder.build();
    }

    /**
     * Create AIResponse with just content and model
     * @param content Response content
     * @param model AI model used
     * @return Standardized AI response
     */
    public static AIResponse fromContent(String content, AIModel model) {
        return AIResponse.builder().content(content).model(model.name()).build();
    }

}
