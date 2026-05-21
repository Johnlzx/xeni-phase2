package com.cosxai.legalcase.service.ai.client;

import com.cosxai.legalcase.domain.prompt.PromptTemplate.AIModel;
import com.cosxai.legalcase.service.ai.policy.WorkspaceAiPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

/**
 * Unit tests for ChatClientResolver.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ChatClientResolver Tests")
class ChatClientResolverTest {

    @Mock
    private WorkspaceAiPolicyService policyService;

    @Mock
    private ChatClient defaultClient;

    @Mock
    private ChatClient openRouterClient;

    @Mock
    private ChatClient azureClient;

    private ChatClientResolver resolver;

    @BeforeEach
    void setUp() {
        // Policy service returns the requested model by default (no restrictions)
        lenient().when(policyService.resolveModel(any(AIModel.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Nested
    @DisplayName("Gateway Mode (AI Gateway Enabled)")
    class GatewayMode {

        @BeforeEach
        void setup() {
            resolver = new ChatClientResolver(policyService, defaultClient, openRouterClient, azureClient, true);
        }

        @Test
        @DisplayName("Should return gateway client for any model")
        void shouldReturnGatewayClientForAnyModel() {
            // When
            ChatClientContext ctx = resolver.resolve(AIModel.AZURE_GPT5);

            // Then
            assertThat(ctx.client()).isEqualTo(defaultClient);
            assertThat(ctx.gatewayMode()).isTrue();
            assertThat(ctx.modelName()).isEqualTo(AIModel.AZURE_GPT5.getModelName());
        }

        @Test
        @DisplayName("Should return gateway client for OpenRouter model")
        void shouldReturnGatewayClientForOpenRouterModel() {
            // When
            ChatClientContext ctx = resolver.resolve(AIModel.GEMINI_FLASH);

            // Then
            assertThat(ctx.client()).isEqualTo(defaultClient);
            assertThat(ctx.gatewayMode()).isTrue();
            assertThat(ctx.modelName()).isEqualTo(AIModel.GEMINI_FLASH.getModelName());
        }

        @Test
        @DisplayName("Should return gateway client for OpenAI model")
        void shouldReturnGatewayClientForOpenAIModel() {
            // When
            ChatClientContext ctx = resolver.resolve(AIModel.OPENAI_GPT5);

            // Then
            assertThat(ctx.client()).isEqualTo(defaultClient);
            assertThat(ctx.gatewayMode()).isTrue();
        }

        @Test
        @DisplayName("Should support failover in gateway mode")
        void shouldSupportFailoverInGatewayMode() {
            // Then - gateway handles failover internally
            assertThat(resolver.supportsFailover(AIModel.AZURE_GPT5)).isTrue();
            assertThat(resolver.supportsFailover(AIModel.GEMINI_FLASH)).isTrue();
        }

    }

    @Nested
    @DisplayName("Direct Provider Mode (Gateway Disabled)")
    class DirectMode {

        @BeforeEach
        void setup() {
            resolver = new ChatClientResolver(policyService, defaultClient, openRouterClient, azureClient, false);
        }

        @Test
        @DisplayName("Should return Azure client for Azure OpenAI model")
        void shouldReturnAzureClientForAzureOpenAIModel() {
            // When
            ChatClientContext ctx = resolver.resolve(AIModel.AZURE_GPT5);

            // Then
            assertThat(ctx.client()).isEqualTo(azureClient);
            assertThat(ctx.gatewayMode()).isFalse();
        }

        @Test
        @DisplayName("Should fallback to default client when Azure not configured")
        void shouldFallbackToDefaultClientWhenAzureNotConfigured() {
            // Given - Azure client is null
            resolver = new ChatClientResolver(policyService, defaultClient, openRouterClient, null, false);

            // When
            ChatClientContext ctx = resolver.resolve(AIModel.AZURE_GPT5);

            // Then
            assertThat(ctx.client()).isEqualTo(defaultClient);
        }

        @Test
        @DisplayName("Should return OpenRouter client for OpenRouter model")
        void shouldReturnOpenRouterClientForOpenRouterModel() {
            // When
            ChatClientContext ctx = resolver.resolve(AIModel.GEMINI_FLASH);

            // Then
            assertThat(ctx.client()).isEqualTo(openRouterClient);
            assertThat(ctx.gatewayMode()).isFalse();
        }

        @Test
        @DisplayName("Should return default client for OpenAI model")
        void shouldReturnDefaultClientForOpenAIModel() {
            // When
            ChatClientContext ctx = resolver.resolve(AIModel.OPENAI_GPT5);

            // Then
            assertThat(ctx.client()).isEqualTo(defaultClient);
            assertThat(ctx.gatewayMode()).isFalse();
        }

        @Test
        @DisplayName("Should not support failover in direct mode")
        void shouldNotSupportFailoverInDirectMode() {
            // Then - no failover without gateway
            assertThat(resolver.supportsFailover(AIModel.AZURE_GPT5)).isFalse();
        }

    }

}
