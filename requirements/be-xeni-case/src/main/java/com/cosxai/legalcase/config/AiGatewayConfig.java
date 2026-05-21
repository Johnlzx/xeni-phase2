package com.cosxai.legalcase.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * AI Gateway Configuration for LiteLLM integration.
 *
 * <p>
 * When AI Gateway is enabled ({@code app.ai.gateway.enabled=true}), all AI calls are
 * routed through the centralized LiteLLM proxy instead of direct provider APIs.
 *
 * <p>
 * Benefits:
 * <ul>
 * <li>Unified API - All providers accessible via OpenAI-compatible API</li>
 * <li>Centralized load balancing - Gateway handles key rotation</li>
 * <li>Unified rate limiting - Gateway manages rate limits across all keys</li>
 * <li>Cost tracking - Gateway tracks token usage per model/key</li>
 * <li>Simplified configuration - Single endpoint for all providers</li>
 * <li>Response ID tracking - ChatResponse.metadata.id for Langfuse lookup</li>
 * </ul>
 *
 * <p>
 * When enabled, this configuration overrides the default ChatClient beans and routes all
 * requests to the AI Gateway.
 *
 * @author COSX AI Team
 * @since 2.4.0
 */
@Configuration
@ConditionalOnProperty(name = "app.ai.gateway.enabled", havingValue = "true")
@Slf4j
public class AiGatewayConfig {

    // Note: Do NOT include /v1 suffix - Spring AI's OpenAiApi adds it automatically
    @Value("${app.ai.gateway.base-url:http://localhost:4000}")
    private String gatewayBaseUrl;

    @Value("${app.ai.gateway.api-key:sk-litellm-master-key}")
    private String gatewayApiKey;

    /**
     * Creates the OpenAI API client configured to use the AI Gateway. All requests will
     * be routed through LiteLLM proxy. Response IDs (e.g., chatcmpl-xxx) are captured for
     * Langfuse lookup.
     */
    @Bean
    @Primary
    public OpenAiApi gatewayOpenAiApi() {
        log.info("Configuring AI Gateway OpenAI API: baseUrl={}", gatewayBaseUrl);
        return OpenAiApi.builder().baseUrl(gatewayBaseUrl).apiKey(gatewayApiKey).build();
    }

    /**
     * Creates the OpenAI Chat Model using the gateway-configured API. This model will
     * route all requests through LiteLLM.
     */
    @Bean
    @Primary
    public OpenAiChatModel gatewayOpenAiChatModel(OpenAiApi gatewayOpenAiApi) {
        log.info("Creating AI Gateway OpenAiChatModel");

        OpenAiChatOptions options = OpenAiChatOptions.builder().build();

        return OpenAiChatModel.builder().openAiApi(gatewayOpenAiApi).defaultOptions(options).build();
    }

    /**
     * Primary ChatClient bean that routes through AI Gateway. When AI Gateway is enabled,
     * this bean takes precedence over the default ChatClient. Named "chatClient" to
     * satisfy @Qualifier("chatClient") injections.
     */
    @Bean("chatClient")
    @Primary
    public ChatClient gatewayChatClient(OpenAiChatModel gatewayOpenAiChatModel) {
        log.info("Creating AI Gateway ChatClient (primary) - all AI calls will route through: {}", gatewayBaseUrl);
        return ChatClient.builder(gatewayOpenAiChatModel).build();
    }

    /**
     * OpenRouter ChatClient - also routes through AI Gateway. The gateway handles model
     * routing based on model name (e.g., google/gemini-2.5-flash).
     */
    @Bean("openRouterChatClient")
    public ChatClient gatewayOpenRouterChatClient(OpenAiChatModel gatewayOpenAiChatModel) {
        log.info("Creating AI Gateway OpenRouter ChatClient - OpenRouter models accessible via gateway");
        return ChatClient.builder(gatewayOpenAiChatModel).build();
    }

    /**
     * Azure ChatClient - also routes through AI Gateway. The gateway handles Azure model
     * routing based on model name (e.g., gpt-5.2-chat).
     */
    @Bean("azureChatClient")
    public ChatClient gatewayAzureChatClient(OpenAiChatModel gatewayOpenAiChatModel) {
        log.info("Creating AI Gateway Azure ChatClient - Azure models accessible via gateway");
        return ChatClient.builder(gatewayOpenAiChatModel).build();
    }

}
