package com.cosxai.legalcase.service.ai.client;

import com.cosxai.legalcase.domain.prompt.PromptTemplate.AIModel;
import com.cosxai.legalcase.service.ai.policy.WorkspaceAiPolicyService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Resolves the appropriate ChatClient for a given AI model.
 *
 * <p>
 * Architecture (Gateway Mode):
 * </p>
 * <ul>
 * <li>All requests route through the unified AI Gateway (LiteLLM)</li>
 * <li>Gateway handles load balancing, rate limiting, and failover</li>
 * <li>Model routing is determined by model name in the request</li>
 * </ul>
 *
 * <p>
 * Note: Multi-key load balancing has been removed as LiteLLM handles this functionality.
 * </p>
 *
 * @author COSX AI Team
 * @since 2.3.0
 */
@Component
@Slf4j
public class ChatClientResolver {

    private final WorkspaceAiPolicyService policyService;

    private final ChatClient defaultClient;

    private final ChatClient openRouterClient;

    private final ChatClient azureClient;

    private final boolean gatewayEnabled;

    @Autowired
    public ChatClientResolver(WorkspaceAiPolicyService policyService, @Qualifier("chatClient") ChatClient defaultClient,
            @Qualifier("openRouterChatClient") ChatClient openRouterClient,
            @Autowired(required = false) @Qualifier("azureChatClient") ChatClient azureClient,
            @Value("${app.ai.gateway.enabled:false}") boolean gatewayEnabled) {
        this.policyService = policyService;
        this.defaultClient = defaultClient;
        this.openRouterClient = openRouterClient;
        this.azureClient = azureClient;
        this.gatewayEnabled = gatewayEnabled;

        if (gatewayEnabled) {
            log.info("ChatClientResolver initialized: AI Gateway mode ENABLED - all requests route through gateway");
        }
        else {
            log.info("ChatClientResolver initialized: Direct provider mode, azureClient={}",
                    azureClient != null ? "configured" : "NULL");
        }
    }

    /**
     * Resolve the appropriate ChatClient for the given model. Applies workspace AI policy
     * (model restrictions) before resolving.
     * @param model The AI model to use
     * @return ChatClientContext with client and model metadata
     */
    public ChatClientContext resolve(AIModel model) {
        // Step 1: Apply workspace AI policy (may change the model)
        AIModel effectiveModel = applyWorkspacePolicy(model);

        // AI Gateway mode: All requests go through the unified gateway client
        // Gateway handles routing based on model name in the request
        if (gatewayEnabled) {
            log.debug("AI Gateway mode: routing {} to gateway (model: {})", effectiveModel,
                    effectiveModel.getModelName());
            return ChatClientContext.gateway(defaultClient, effectiveModel.getModelName());
        }

        // Direct provider mode (fallback when gateway is disabled)
        log.info("Direct mode: resolving client for model={}, provider={}", effectiveModel,
                effectiveModel.getProvider());

        ChatClient client = getSingleKeyClient(effectiveModel);
        return ChatClientContext.direct(client);
    }

    /**
     * Apply workspace AI policy to determine the effective model. If the requested model
     * is not allowed, falls back to workspace's default model.
     * @param requestedModel the model requested by the user
     * @return the effective model to use (may be different if policy restricts)
     */
    private AIModel applyWorkspacePolicy(AIModel requestedModel) {
        AIModel resolved = policyService.resolveModel(requestedModel);
        if (resolved != requestedModel) {
            log.info("Workspace AI policy applied: {} -> {}", requestedModel, resolved);
        }
        return resolved;
    }

    /**
     * Check if failover is supported. In gateway mode, failover is handled by LiteLLM
     * internally.
     * @param model The AI model to check failover support for
     * @return true if gateway mode is enabled (gateway handles failover)
     */
    public boolean supportsFailover(AIModel model) {
        return gatewayEnabled;
    }

    /**
     * Get single-key client for the given model (direct provider mode).
     */
    private ChatClient getSingleKeyClient(AIModel model) {
        return switch (model.getProvider()) {
            case AZURE_OPENAI -> getAzureClient();
            case OPENROUTER -> {
                log.debug("Using OpenRouter client for model: {}", model);
                yield openRouterClient;
            }
            case OPENAI -> {
                log.debug("Using standard OpenAI client for model: {}", model);
                yield defaultClient;
            }
        };
    }

    /**
     * Get Azure client with fallback to OpenAI.
     */
    private ChatClient getAzureClient() {
        if (azureClient == null) {
            log.warn("Azure OpenAI client requested but not configured. Falling back to OpenAI client.");
            return defaultClient;
        }
        log.debug("Using Azure OpenAI client");
        return azureClient;
    }

}
