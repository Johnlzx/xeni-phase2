package com.cosxai.legalcase.config;

import com.azure.ai.openai.OpenAIClientBuilder;
import com.azure.core.credential.AzureKeyCredential;
import com.azure.core.http.netty.NettyAsyncHttpClientBuilder;
import com.azure.core.http.policy.HttpLogDetailLevel;
import com.azure.core.http.policy.HttpLogOptions;
import io.netty.channel.nio.NioEventLoopGroup;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.azure.openai.AzureOpenAiChatModel;
import org.springframework.ai.azure.openai.AzureOpenAiChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

import java.time.Duration;

/**
 * Configuration for Spring AI Chat Client integration Provides multi-provider support for
 * OpenAI, Azure OpenAI, and OpenRouter.
 *
 * <p>
 * This configuration is DISABLED when AI Gateway is enabled
 * (app.ai.gateway.enabled=true). In Gateway mode, AiGatewayConfig provides all ChatClient
 * beans instead.
 */
@Configuration
@ConditionalOnExpression("'${app.ai.gateway.enabled:false}' == 'false'")
@Slf4j
public class ChatConfig {

    // OpenAI Configuration
    @Value("${spring.ai.openai.api-key:}")
    private String openaiApiKey;

    @Value("${spring.ai.openai.base-url:https://api.openai.com/v1}")
    private String openaiBaseUrl;

    // Azure OpenAI Configuration (for validation logging only)
    @Value("${spring.ai.azure.openai.endpoint:}")
    private String azureEndpoint;

    @Value("${spring.ai.azure.openai.api-key:}")
    private String azureApiKey;

    @Value("${spring.ai.azure.openai.chat.options.deployment-name:gpt-5.1-chat}")
    private String azureDeploymentName;

    @Value("${spring.ai.logging.log-base64-content:false}")
    private boolean logBase64Content;

    /**
     * Enable complete HTTP request/response logging for Azure OpenAI. WARNING: This
     * breaks streaming responses! Only enable for debugging non-streaming calls. Default:
     * false (disabled to preserve streaming functionality)
     */
    @Value("${spring.ai.logging.complete-request-logging:false}")
    private boolean completeRequestLogging;

    /**
     * Primary ChatClient bean using the auto-configured OpenAiChatModel For standard
     * OpenAI API
     */
    @Bean
    public ChatClient chatClient(OpenAiChatModel openAiChatModel) {
        validateOpenAIConfiguration();
        return ChatClient.builder(openAiChatModel).build();
    }

    /**
     * ChatClient for OpenRouter - uses OpenAI-compatible API Configure in
     * application.yaml with openrouter base URL
     */
    @Bean("openRouterChatClient")
    public ChatClient openRouterChatClient(OpenAiChatModel openAiChatModel) {
        // This will use the configured base URL for OpenRouter
        return ChatClient.builder(openAiChatModel).build();
    }

    /**
     * Shared Netty event loop group for Azure OpenAI HTTP client. This prevents event
     * loop lifecycle issues in async contexts.
     */
    @Bean(destroyMethod = "shutdownGracefully")
    @ConditionalOnExpression("!'${spring.ai.azure.openai.endpoint:}'.isEmpty() && !'${spring.ai.azure.openai.api-key:}'.isEmpty()")
    public NioEventLoopGroup azureHttpClientEventLoopGroup() {
        // Create event loop group with 4 threads (suitable for IO-bound operations)
        NioEventLoopGroup eventLoopGroup = new NioEventLoopGroup(4);
        log.info("✅ Created shared NioEventLoopGroup for Azure OpenAI HTTP client (4 threads)");
        return eventLoopGroup;
    }

    /**
     * Azure OpenAI Chat Model - manually configured Only created when both endpoint and
     * api-key are provided
     */
    @Bean
    @ConditionalOnExpression("!'${spring.ai.azure.openai.endpoint:}'.isEmpty() && !'${spring.ai.azure.openai.api-key:}'.isEmpty()")
    public AzureOpenAiChatModel azureOpenAiChatModel(NioEventLoopGroup azureHttpClientEventLoopGroup) {
        validateAzureConfiguration();

        log.info("Creating AzureOpenAiChatModel with endpoint: {}, complete-request-logging: {}", azureEndpoint,
                completeRequestLogging);

        // Configure Reactor Netty HTTP client with proper event loop lifecycle
        ConnectionProvider connectionProvider = ConnectionProvider.builder("azure-openai")
            .maxConnections(50)
            .maxIdleTime(Duration.ofSeconds(60))
            .maxLifeTime(Duration.ofMinutes(10))
            .pendingAcquireTimeout(Duration.ofSeconds(60))
            .evictInBackground(Duration.ofSeconds(120))
            .build();

        HttpClient reactorHttpClient = HttpClient.create(connectionProvider)
            .responseTimeout(Duration.ofSeconds(300))
            .runOn(azureHttpClientEventLoopGroup);

        // Create Azure HTTP client with Netty backend
        NettyAsyncHttpClientBuilder httpClientBuilder = new NettyAsyncHttpClientBuilder(reactorHttpClient)
            .responseTimeout(Duration.ofSeconds(300));

        // Create Azure OpenAI client builder with custom HTTP client
        OpenAIClientBuilder openAIClientBuilder = new OpenAIClientBuilder().endpoint(azureEndpoint)
            .credential(new AzureKeyCredential(azureApiKey))
            .httpClient(httpClientBuilder.build());

        // Only add complete request logging policy when explicitly enabled
        // WARNING: This policy breaks streaming responses by buffering the response body
        if (completeRequestLogging) {
            log.warn("⚠️ Complete request logging is ENABLED - this will break streaming responses!");
            openAIClientBuilder.addPolicy(new CompleteRequestLoggingPolicy(logBase64Content))
                .httpLogOptions(new HttpLogOptions().setLogLevel(HttpLogDetailLevel.BODY_AND_HEADERS));
        }

        // Configure default options with deployment name
        AzureOpenAiChatOptions options = AzureOpenAiChatOptions.builder()
            .deploymentName(azureDeploymentName)
            .reasoningEffort("low")
            .build();

        log.info("✅ Azure HTTP client configured with shared event loop group and connection pooling");

        // Build the chat model using builder pattern
        return AzureOpenAiChatModel.builder().openAIClientBuilder(openAIClientBuilder).defaultOptions(options).build();
    }

    /**
     * ChatClient for Azure OpenAI Only created when AzureOpenAiChatModel bean exists
     */
    @Bean("azureChatClient")
    @ConditionalOnExpression("!'${spring.ai.azure.openai.endpoint:}'.isEmpty() && !'${spring.ai.azure.openai.api-key:}'.isEmpty()")
    public ChatClient azureChatClient(AzureOpenAiChatModel azureOpenAiChatModel) {
        log.info("Creating Azure ChatClient");
        return ChatClient.builder(azureOpenAiChatModel).build();
    }

    private void validateOpenAIConfiguration() {
        if (openaiApiKey == null || openaiApiKey.trim().isEmpty()) {
            log.warn("OpenAI API key is not configured. Set OPENAI_API_KEY env var.");
        }
        else {
            log.info("OpenAI configured: baseUrl={}, keyLength={}", openaiBaseUrl, openaiApiKey.length());
        }
    }

    private void validateAzureConfiguration() {
        log.info("Azure OpenAI configured: endpoint={}, deployment={}, keyLength={}", azureEndpoint,
                azureDeploymentName, azureApiKey != null ? azureApiKey.length() : 0);
    }

}