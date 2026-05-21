package com.cosxai.legalcase.service.ai.policy;

import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.client.workspace.WorkspaceClient;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceAiPolicyResponse;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.AIModel;
import feign.FeignException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RMapCache;
import org.redisson.api.RedissonClient;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * Unit tests for WorkspaceAiPolicyService.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("WorkspaceAiPolicyService Tests")
class WorkspaceAiPolicyServiceTest {

    @Mock
    private WorkspaceClient workspaceClient;

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RMapCache<String, WorkspaceAiPolicyResponse> policyCache;

    private WorkspaceAiPolicyService service;

    private static final String WORKSPACE_ID = "workspace-123";

    @BeforeEach
    void setUp() {
        when(redissonClient.<String, WorkspaceAiPolicyResponse>getMapCache(any())).thenReturn(policyCache);
        service = new WorkspaceAiPolicyService(workspaceClient, redissonClient);
        ReflectionTestUtils.setField(service, "cacheTtlSeconds", 300);
        ReflectionTestUtils.setField(service, "policyEnabled", true);
    }

    @Nested
    @DisplayName("getPolicy")
    class GetPolicyTests {

        @Test
        @DisplayName("Should return cached policy when available")
        void shouldReturnCachedPolicyWhenAvailable() {
            // Given
            WorkspaceAiPolicyResponse cachedPolicy = createPolicy();
            when(policyCache.get(WORKSPACE_ID)).thenReturn(cachedPolicy);

            // When
            Optional<WorkspaceAiPolicyResponse> result = service.getPolicy(WORKSPACE_ID);

            // Then
            assertThat(result).isPresent();
            assertThat(result.get().getAllowedModels()).containsExactlyInAnyOrder("AZURE_GPT5_MINI", "GEMINI_FLASH");
            verify(workspaceClient, never()).getAiPolicy(any());
        }

        @Test
        @DisplayName("Should fetch and cache policy on cache miss")
        void shouldFetchAndCachePolicyOnCacheMiss() {
            // Given
            when(policyCache.get(WORKSPACE_ID)).thenReturn(null);
            WorkspaceAiPolicyResponse fetchedPolicy = createPolicy();
            when(workspaceClient.getAiPolicy(WORKSPACE_ID)).thenReturn(fetchedPolicy);

            // When
            Optional<WorkspaceAiPolicyResponse> result = service.getPolicy(WORKSPACE_ID);

            // Then
            assertThat(result).isPresent();
            verify(workspaceClient).getAiPolicy(WORKSPACE_ID);
            verify(policyCache).put(eq(WORKSPACE_ID), any(), anyLong(), any());
        }

        @Test
        @DisplayName("Should return empty and cache sentinel when policy not found (404)")
        void shouldReturnEmptyAndCacheSentinelWhenPolicyNotFound() {
            // Given
            when(policyCache.get(WORKSPACE_ID)).thenReturn(null);
            when(workspaceClient.getAiPolicy(WORKSPACE_ID)).thenThrow(FeignException.NotFound.class);

            // When
            Optional<WorkspaceAiPolicyResponse> result = service.getPolicy(WORKSPACE_ID);

            // Then
            assertThat(result).isEmpty();
            // Verify sentinel was cached
            verify(policyCache).put(eq(WORKSPACE_ID), argThat(resp -> "__NO_POLICY__".equals(resp.getId())), anyLong(),
                    any());
        }

        @Test
        @DisplayName("Should return empty on negative cache hit without calling workspace service")
        void shouldReturnEmptyOnNegativeCacheHit() {
            // Given - sentinel cached from previous 404
            WorkspaceAiPolicyResponse sentinel = WorkspaceAiPolicyResponse.builder()
                .id("__NO_POLICY__")
                .enabled(false)
                .build();
            when(policyCache.get(WORKSPACE_ID)).thenReturn(sentinel);

            // When
            Optional<WorkspaceAiPolicyResponse> result = service.getPolicy(WORKSPACE_ID);

            // Then
            assertThat(result).isEmpty();
            verify(workspaceClient, never()).getAiPolicy(any());
        }

        @Test
        @DisplayName("Should return empty when policy enforcement disabled")
        void shouldReturnEmptyWhenPolicyDisabled() {
            // Given
            ReflectionTestUtils.setField(service, "policyEnabled", false);

            // When
            Optional<WorkspaceAiPolicyResponse> result = service.getPolicy(WORKSPACE_ID);

            // Then
            assertThat(result).isEmpty();
            verifyNoInteractions(policyCache);
            verifyNoInteractions(workspaceClient);
        }

    }

    @Nested
    @DisplayName("isModelAllowed")
    class IsModelAllowedTests {

        @Test
        @DisplayName("Should return true when model is in allowed list")
        void shouldReturnTrueWhenModelIsAllowed() {
            // Given
            WorkspaceAiPolicyResponse policy = createPolicy();
            when(policyCache.get(WORKSPACE_ID)).thenReturn(policy);

            // When
            boolean result = service.isModelAllowed(WORKSPACE_ID, AIModel.AZURE_GPT5_MINI);

            // Then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("Should return false when model not in allowed list")
        void shouldReturnFalseWhenModelNotAllowed() {
            // Given
            WorkspaceAiPolicyResponse policy = createPolicy();
            when(policyCache.get(WORKSPACE_ID)).thenReturn(policy);

            // When
            boolean result = service.isModelAllowed(WORKSPACE_ID, AIModel.AZURE_GPT5);

            // Then
            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("Should return true when no policy exists")
        void shouldReturnTrueWhenNoPolicyExists() {
            // Given
            when(policyCache.get(WORKSPACE_ID)).thenReturn(null);
            when(workspaceClient.getAiPolicy(WORKSPACE_ID)).thenThrow(FeignException.NotFound.class);

            // When
            boolean result = service.isModelAllowed(WORKSPACE_ID, AIModel.AZURE_GPT5);

            // Then
            assertThat(result).isTrue();
        }

    }

    @Nested
    @DisplayName("resolveModel")
    class ResolveModelTests {

        @Test
        @DisplayName("Should return requested model when allowed")
        void shouldReturnRequestedModelWhenAllowed() {
            // Given
            WorkspaceAiPolicyResponse policy = createPolicy();
            when(policyCache.get(WORKSPACE_ID)).thenReturn(policy);

            // When
            AIModel result = service.resolveModel(WORKSPACE_ID, AIModel.AZURE_GPT5_MINI);

            // Then
            assertThat(result).isEqualTo(AIModel.AZURE_GPT5_MINI);
        }

        @Test
        @DisplayName("Should return default model when requested not allowed")
        void shouldReturnDefaultModelWhenRequestedNotAllowed() {
            // Given
            WorkspaceAiPolicyResponse policy = createPolicy();
            when(policyCache.get(WORKSPACE_ID)).thenReturn(policy);

            // When
            AIModel result = service.resolveModel(WORKSPACE_ID, AIModel.AZURE_GPT5);

            // Then
            assertThat(result).isEqualTo(AIModel.AZURE_GPT5_MINI); // Falls back to
                                                                   // default
        }

        @Test
        @DisplayName("Should return requested model when no policy exists")
        void shouldReturnRequestedModelWhenNoPolicyExists() {
            // Given
            when(policyCache.get(WORKSPACE_ID)).thenReturn(null);
            when(workspaceClient.getAiPolicy(WORKSPACE_ID)).thenThrow(FeignException.NotFound.class);

            // When
            AIModel result = service.resolveModel(WORKSPACE_ID, AIModel.AZURE_GPT5);

            // Then
            assertThat(result).isEqualTo(AIModel.AZURE_GPT5);
        }

        @Test
        @DisplayName("Should return requested model when policy disabled")
        void shouldReturnRequestedModelWhenPolicyDisabled() {
            // Given
            WorkspaceAiPolicyResponse policy = createPolicy();
            policy.setEnabled(false);
            when(policyCache.get(WORKSPACE_ID)).thenReturn(policy);

            // When
            AIModel result = service.resolveModel(WORKSPACE_ID, AIModel.AZURE_GPT5);

            // Then
            assertThat(result).isEqualTo(AIModel.AZURE_GPT5);
        }

    }

    @Nested
    @DisplayName("resolveModel with context")
    class ResolveModelWithContextTests {

        @Test
        @DisplayName("Should use workspace from context when available")
        void shouldUseWorkspaceFromContextWhenAvailable() {
            try (MockedStatic<ContextUtils> contextMock = mockStatic(ContextUtils.class)) {
                // Given
                contextMock.when(ContextUtils::getWorkspaceId).thenReturn(WORKSPACE_ID);
                WorkspaceAiPolicyResponse policy = createPolicy();
                when(policyCache.get(WORKSPACE_ID)).thenReturn(policy);

                // When
                AIModel result = service.resolveModel(AIModel.AZURE_GPT5);

                // Then - should fallback because AZURE_GPT5 is not in allowed list
                assertThat(result).isEqualTo(AIModel.AZURE_GPT5_MINI);
            }
        }

        @Test
        @DisplayName("Should return requested model when no workspace context")
        void shouldReturnRequestedModelWhenNoWorkspaceContext() {
            try (MockedStatic<ContextUtils> contextMock = mockStatic(ContextUtils.class)) {
                // Given
                contextMock.when(ContextUtils::getWorkspaceId).thenReturn(null);

                // When
                AIModel result = service.resolveModel(AIModel.AZURE_GPT5);

                // Then
                assertThat(result).isEqualTo(AIModel.AZURE_GPT5);
                verifyNoInteractions(policyCache);
            }
        }

    }

    @Nested
    @DisplayName("Cache Management")
    class CacheManagementTests {

        @Test
        @DisplayName("Should evict cache for workspace")
        void shouldEvictCacheForWorkspace() {
            // When
            service.evictCache(WORKSPACE_ID);

            // Then
            verify(policyCache).remove(WORKSPACE_ID);
        }

        @Test
        @DisplayName("Should clear all cache")
        void shouldClearAllCache() {
            // When
            service.clearCache();

            // Then
            verify(policyCache).clear();
        }

    }

    private WorkspaceAiPolicyResponse createPolicy() {
        return WorkspaceAiPolicyResponse.builder()
            .id("policy-456")
            .workspaceId(WORKSPACE_ID)
            .allowedModels(Set.of("AZURE_GPT5_MINI", "GEMINI_FLASH"))
            .defaultModel("AZURE_GPT5_MINI")
            .enabled(true)
            .build();
    }

}
