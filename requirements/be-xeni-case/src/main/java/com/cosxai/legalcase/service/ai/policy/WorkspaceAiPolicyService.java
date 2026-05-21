package com.cosxai.legalcase.service.ai.policy;

import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.client.workspace.WorkspaceClient;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceAiPolicyResponse;
import com.cosxai.legalcase.domain.prompt.PromptTemplate.AIModel;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RMapCache;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Service for managing workspace AI policies with Redis caching.
 * <p>
 * Fetches AI model access policies from the workspace service and caches them to reduce
 * cross-service calls. Provides model resolution with automatic fallback when requested
 * models are not allowed.
 * </p>
 *
 * @author COSX AI Team
 * @since 2.4.0
 */
@Slf4j
@Service
public class WorkspaceAiPolicyService {

    private static final String CACHE_NAME = "workspace:ai-policy";

    /**
     * Sentinel value cached when workspace has no AI policy (404 from workspace service).
     * Avoids repeated cross-service Feign calls for workspaces without a policy.
     */
    private static final WorkspaceAiPolicyResponse NO_POLICY_SENTINEL = WorkspaceAiPolicyResponse.builder()
        .id("__NO_POLICY__")
        .enabled(false)
        .build();

    /**
     * Baseline models always allowed for every workspace, regardless of policy. Must
     * match the BASELINE_MODELS in be-core-workspace WorkspaceAiPolicyService.
     */
    private static final Set<String> BASELINE_MODELS = Set.of("AZURE_GPT5_1", // gpt-5.1
            "AZURE_GPT5_1_CHAT" // gpt-5.1-chat
    );

    private final WorkspaceClient workspaceClient;

    private final RMapCache<String, WorkspaceAiPolicyResponse> policyCache;

    @Value("${app.ai.policy.cache-ttl-seconds:300}")
    private int cacheTtlSeconds;

    @Value("${app.ai.policy.enabled:true}")
    private boolean policyEnabled;

    public WorkspaceAiPolicyService(WorkspaceClient workspaceClient, RedissonClient redissonClient) {
        this.workspaceClient = workspaceClient;
        this.policyCache = redissonClient.getMapCache(CACHE_NAME);
    }

    /**
     * Get AI policy for the current workspace context.
     * @return the policy if exists, empty if no policy or no workspace context
     */
    public Optional<WorkspaceAiPolicyResponse> getPolicyForCurrentWorkspace() {
        String workspaceId = ContextUtils.getWorkspaceId();
        if (workspaceId == null) {
            log.debug("No workspace context, skipping AI policy check");
            return Optional.empty();
        }
        return getPolicy(workspaceId);
    }

    /**
     * Get AI policy for a specific workspace with caching.
     * @param workspaceId the workspace ID
     * @return the policy if exists
     */
    public Optional<WorkspaceAiPolicyResponse> getPolicy(String workspaceId) {
        if (!policyEnabled) {
            log.debug("AI policy enforcement is disabled");
            return Optional.empty();
        }

        // Check cache first (may contain sentinel for "no policy")
        WorkspaceAiPolicyResponse cached = policyCache.get(workspaceId);
        if (cached != null) {
            if (isNoPolicySentinel(cached)) {
                log.debug("AI policy negative cache hit for workspace {}", workspaceId);
                return Optional.empty();
            }
            log.debug("AI policy cache hit for workspace {}", workspaceId);
            return Optional.of(cached);
        }

        // Fetch from workspace service
        try {
            WorkspaceAiPolicyResponse policy = workspaceClient.getAiPolicy(workspaceId);
            if (policy != null) {
                policyCache.put(workspaceId, policy, cacheTtlSeconds, TimeUnit.SECONDS);
                log.debug("Fetched and cached AI policy for workspace {}: allowed={}, default={}", workspaceId,
                        policy.getAllowedModels(), policy.getDefaultModel());
                return Optional.of(policy);
            }
            // 204 No Content - no policy configured, cache negative result
            policyCache.put(workspaceId, NO_POLICY_SENTINEL, cacheTtlSeconds, TimeUnit.SECONDS);
            log.debug("No AI policy configured for workspace {}, cached negative result", workspaceId);
        }
        catch (FeignException.NotFound e) {
            // 404 Not Found - cache the "no policy" state to avoid repeated calls
            policyCache.put(workspaceId, NO_POLICY_SENTINEL, cacheTtlSeconds, TimeUnit.SECONDS);
            log.debug("No AI policy found for workspace {}, cached negative result", workspaceId);
        }
        catch (Exception e) {
            log.warn("Failed to fetch AI policy for workspace {}: {}", workspaceId, e.getMessage());
        }

        return Optional.empty();
    }

    /**
     * Check if a model is allowed for the current workspace.
     * @param model the AI model to check
     * @return true if allowed (or no policy exists)
     */
    public boolean isModelAllowed(AIModel model) {
        if (BASELINE_MODELS.contains(model.name())) {
            return true;
        }
        return getPolicyForCurrentWorkspace().map(policy -> policy.isModelAllowed(model.name())).orElse(true);
    }

    /**
     * Check if a model is allowed for a specific workspace. Baseline models are always
     * allowed regardless of policy.
     * @param workspaceId the workspace ID
     * @param model the AI model to check
     * @return true if allowed (or no policy exists, or model is baseline)
     */
    public boolean isModelAllowed(String workspaceId, AIModel model) {
        if (BASELINE_MODELS.contains(model.name())) {
            return true;
        }
        return getPolicy(workspaceId).map(policy -> policy.isModelAllowed(model.name())).orElse(true);
    }

    /**
     * Resolve the effective model to use for the current workspace. Returns the requested
     * model if allowed, otherwise returns the fallback.
     * @param requestedModel the model requested by the user
     * @return the model to actually use
     */
    public AIModel resolveModel(AIModel requestedModel) {
        if (BASELINE_MODELS.contains(requestedModel.name())) {
            return requestedModel;
        }
        String workspaceId = ContextUtils.getWorkspaceId();
        if (workspaceId == null) {
            return requestedModel;
        }
        return resolveModel(workspaceId, requestedModel);
    }

    /**
     * Resolve the effective model to use for a specific workspace. Baseline models are
     * always allowed regardless of policy.
     * @param workspaceId the workspace ID
     * @param requestedModel the model requested by the user
     * @return the model to actually use
     */
    public AIModel resolveModel(String workspaceId, AIModel requestedModel) {
        if (BASELINE_MODELS.contains(requestedModel.name())) {
            return requestedModel;
        }
        if (!policyEnabled) {
            return requestedModel;
        }

        Optional<WorkspaceAiPolicyResponse> policyOpt = getPolicy(workspaceId);
        if (policyOpt.isEmpty()) {
            return requestedModel;
        }

        WorkspaceAiPolicyResponse policy = policyOpt.get();
        if (!policy.getEnabled()) {
            return requestedModel;
        }

        if (policy.getAllowedModels().contains(requestedModel.name())) {
            return requestedModel;
        }

        // Fallback to default model
        String fallbackModelName = policy.getDefaultModel();
        try {
            AIModel fallbackModel = AIModel.valueOf(fallbackModelName);
            log.info("Model fallback for workspace {}: {} -> {} (not in allowed list: {})", workspaceId, requestedModel,
                    fallbackModel, policy.getAllowedModels());
            return fallbackModel;
        }
        catch (IllegalArgumentException e) {
            log.error("Invalid fallback model '{}' in policy for workspace {}, using requested model",
                    fallbackModelName, workspaceId);
            return requestedModel;
        }
    }

    private static boolean isNoPolicySentinel(WorkspaceAiPolicyResponse response) {
        return "__NO_POLICY__".equals(response.getId());
    }

    /**
     * Evict cached policy for a workspace. Call this when policy is updated via admin
     * API.
     * @param workspaceId the workspace ID
     */
    public void evictCache(String workspaceId) {
        policyCache.remove(workspaceId);
        log.debug("Evicted AI policy cache for workspace {}", workspaceId);
    }

    /**
     * Clear all cached policies.
     */
    public void clearCache() {
        policyCache.clear();
        log.info("Cleared all AI policy cache");
    }

}
