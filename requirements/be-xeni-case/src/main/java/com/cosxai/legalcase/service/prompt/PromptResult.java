package com.cosxai.legalcase.service.prompt;

import com.cosxai.legalcase.domain.prompt.PromptExecution;

/**
 * Result wrapper for prompt execution.
 */
public record PromptResult(PromptExecution execution, String finalResponse) {

    public static PromptResult completed(PromptExecution execution, String finalResponse) {
        return new PromptResult(execution, finalResponse);
    }
}
