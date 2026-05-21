package com.cosxai.legalcase.service.ai;

import com.cosxai.legalcase.service.ai.client.ChatClientContext;
import com.cosxai.legalcase.service.ai.client.ChatClientResolver;
import com.cosxai.legalcase.service.ai.executor.UnifiedAIExecutor;
import com.cosxai.legalcase.service.ai.model.AIRequest;
import com.cosxai.legalcase.service.ai.model.AIResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Orchestration service for AI request execution. Handles client resolution and delegates
 * to the pipeline executor.
 *
 * <p>
 * Note: Rate limiting, failover, and key rotation are now handled by the AI Gateway
 * (LiteLLM). This service is a thin wrapper that resolves the appropriate client and
 * delegates execution.
 * </p>
 *
 * @author COSX AI Team
 * @since 2.3.0
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AIExecutionService {

    private final UnifiedAIExecutor pipelineExecutor;

    private final ChatClientResolver clientResolver;

    /**
     * Execute an AI request.
     * @param request The AI request to execute
     * @return AI response
     */
    public AIResponse execute(AIRequest request) {
        log.debug("AIExecutionService: executing request for model {}", request.getModel());

        // Resolve client (gateway mode returns unified gateway client)
        ChatClientContext ctx = clientResolver.resolve(request.getModel());

        // Execute through pipeline
        return pipelineExecutor.execute(request, ctx);
    }

}
