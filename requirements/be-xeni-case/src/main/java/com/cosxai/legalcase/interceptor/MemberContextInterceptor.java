package com.cosxai.legalcase.interceptor;

import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.client.workspace.WorkspaceClient;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceMemberDetailsResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;

/**
 * Interceptor to fetch and store member context information Retrieves member details
 * including role and stores in ContextUtils for the request lifecycle
 */
@Slf4j
@Component
public class MemberContextInterceptor implements HandlerInterceptor {

    private final WorkspaceClient workspaceMemberClient;

    // Use @Lazy to break circular dependency
    public MemberContextInterceptor(@Lazy WorkspaceClient workspaceMemberClient) {
        this.workspaceMemberClient = workspaceMemberClient;
    }

    // Context keys - should match those in SecurityContextService
    private static final String CONTEXT_USER_ID = "user_id";

    private static final String CONTEXT_WORKSPACE_ID = "workspace_id";

    private static final String CONTEXT_MEMBER_ID = "member_id";

    private static final String CONTEXT_MEMBER_ROLE = "member_role";

    private static final String CONTEXT_MEMBER_ACTIVE = "member_active";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

            if (authentication != null && authentication.getPrincipal() instanceof Jwt) {
                // Extract user ID and workspace ID from JWT
                String userId = ContextUtils.getUserId();
                String workspaceId = ContextUtils.getWorkspaceId();

                if (userId != null && workspaceId != null) {
                    try {
                        // Fetch member details from workspace service
                        WorkspaceMemberDetailsResponse memberDetails = workspaceMemberClient
                            .getWorkspaceMemberByUserId(workspaceId, userId);

                        if (memberDetails != null) {
                            // Store member information in context
                            ContextUtils.set(CONTEXT_MEMBER_ID, memberDetails.getId());
                            ContextUtils.set(CONTEXT_MEMBER_ROLE, memberDetails.getRole());
                            ContextUtils.set(CONTEXT_MEMBER_ACTIVE, memberDetails.getIsActive());

                            log.debug(
                                    "Context loaded - UserId: {}, WorkspaceId: {}, MemberId: {}, Role: {}, Active: {}",
                                    userId, workspaceId, memberDetails.getId(), memberDetails.getRole(),
                                    memberDetails.getIsActive());
                        }
                    }
                    catch (Exception e) {
                        log.warn("Failed to fetch member details for user {} in workspace {}: {}", userId, workspaceId,
                                e.getMessage());
                        // Continue processing even if member fetch fails
                        // Some endpoints may not require member info
                    }
                }
            }
        }
        catch (Exception e) {
            log.error("Error in member context interceptor", e);
            // Don't block the request, just log the error
        }

        return true;
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler,
            ModelAndView modelAndView) {
        // No post-processing needed
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
            Exception ex) {
        // Clean up context after request completion
        // Note: ContextUtils uses ThreadLocal which is automatically cleaned up
        // We don't need to manually remove items as they're cleared per request
    }

}