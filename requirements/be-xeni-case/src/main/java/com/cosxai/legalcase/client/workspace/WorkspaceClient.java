package com.cosxai.legalcase.client.workspace;

import com.cosxai.core.common.config.FeignConfig;
import com.cosxai.core.common.dto.RestPage;
import com.cosxai.legalcase.client.workspace.dto.ModelResolutionResponse;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceAiPolicyResponse;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceMemberDetailsResponse;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Workspace Member Feign Client For fetching workspace member information from workspace
 * service
 */
@FeignClient(name = "be-core-workspace", configuration = FeignConfig.class)
public interface WorkspaceClient {

    /**
     * Get workspace by ID
     * @param workspaceId Workspace ID
     * @return Workspace details including domain
     */
    @GetMapping("/internal/workspaces/{workspaceId}")
    WorkspaceResponse getWorkspace(@PathVariable("workspaceId") String workspaceId);

    /**
     * Get workspace member by member ID
     * @param workspaceId Workspace ID
     * @param memberId Member ID
     * @return Workspace member details
     */
    @GetMapping("/internal/workspaces/{workspaceId}/members/{memberId}")
    WorkspaceMemberDetailsResponse getWorkspaceMember(@PathVariable("workspaceId") String workspaceId,
            @PathVariable("memberId") String memberId);

    /**
     * Get workspace member by user ID
     * @param workspaceId Workspace ID
     * @param userId User ID
     * @return Workspace member details
     */
    @GetMapping("/internal/workspaces/{workspaceId}/members")
    WorkspaceMemberDetailsResponse getWorkspaceMemberByUserId(@PathVariable("workspaceId") String workspaceId,
            @RequestParam("userId") String userId);

    /**
     * Get workspace member list with pagination and filtering
     * @param workspaceId Workspace ID
     * @param role Optional role filter (e.g., "ADMIN", "MEMBER")
     * @param isActive Optional active status filter
     * @param page Page number (0-based)
     * @param size Page size
     * @param sort Sort field
     * @param direction Sort direction
     * @return Paginated workspace member details
     */
    @GetMapping("/internal/workspaces/{workspaceId}/members/page")
    RestPage<WorkspaceMemberDetailsResponse> getWorkspaceMemberList(@PathVariable("workspaceId") String workspaceId,
            @RequestParam(value = "role", required = false) String role,
            @RequestParam(value = "isActive", required = false) Boolean isActive,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size,
            @RequestParam(value = "sort", defaultValue = "createdAt") String sort,
            @RequestParam(value = "direction", defaultValue = "desc") String direction);

    // ==================== AI Policy ====================

    /**
     * Get AI policy for a workspace.
     * @param workspaceId Workspace ID
     * @return AI policy details, or null if no policy exists
     */
    @GetMapping("/internal/workspaces/{workspaceId}/ai-policy")
    WorkspaceAiPolicyResponse getAiPolicy(@PathVariable("workspaceId") String workspaceId);

    /**
     * Resolve the effective model to use for a workspace. Returns the requested model if
     * allowed, otherwise returns the default model.
     * @param workspaceId Workspace ID
     * @param requestedModel The model requested by the user
     * @return Model resolution result with effective model to use
     */
    @GetMapping("/internal/workspaces/{workspaceId}/ai-policy/resolve")
    ModelResolutionResponse resolveModel(@PathVariable("workspaceId") String workspaceId,
            @RequestParam("requestedModel") String requestedModel);

}
