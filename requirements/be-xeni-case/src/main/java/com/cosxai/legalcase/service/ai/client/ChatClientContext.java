package com.cosxai.legalcase.service.ai.client;

import org.springframework.ai.chat.client.ChatClient;

/**
 * Context containing a ChatClient with routing metadata.
 *
 * <p>
 * In AI Gateway mode (standard), all requests route through LiteLLM which handles load
 * balancing, key rotation, and failover. The modelName is passed to the gateway for
 * routing decisions.
 * </p>
 *
 * @param client The ChatClient instance to use for AI requests
 * @param modelName The model name for gateway routing (e.g., "gpt-4o", "claude-3-opus")
 * @param gatewayMode Whether using AI Gateway mode (true) or direct provider mode (false)
 * @author COSX AI Team
 * @since 2.5.0
 */
public record ChatClientContext(ChatClient client, String modelName, boolean gatewayMode) {
    /**
     * Create a context for direct provider mode (fallback when gateway is disabled).
     */
    public static ChatClientContext direct(ChatClient client) {
        return new ChatClientContext(client, null, false);
    }

    /**
     * Create a context for AI Gateway mode. Gateway handles routing based on model name
     * in the request.
     * @param client The gateway-configured ChatClient
     * @param modelName The model name to be passed to the gateway for routing
     */
    public static ChatClientContext gateway(ChatClient client, String modelName) {
        return new ChatClientContext(client, modelName, true);
    }

    /**
     * Check if this context is using AI Gateway mode.
     */
    public boolean isGatewayMode() {
        return gatewayMode;
    }
}
