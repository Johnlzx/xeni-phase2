package com.cosxai.legalcase.service;

import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.enums.CaseMemberRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Service for extracting security context information from ContextUtils All security
 * context is populated by MemberContextInterceptor at request start Provides user
 * identity, workspace context and member role for RLS enforcement
 */
@Slf4j
@Service
public class SecurityContextService {

    // Context keys - should match those in MemberContextInterceptor
    private static final String CONTEXT_USER_ID = "user_id";

    private static final String CONTEXT_WORKSPACE_ID = "workspace_id";

    private static final String CONTEXT_MEMBER_ID = "member_id";

    private static final String CONTEXT_MEMBER_ROLE = "member_role";

    private static final String CONTEXT_MEMBER_ACTIVE = "member_active";

    /**
     * Get current user ID from context
     * @return User ID or empty if not authenticated
     */
    public Optional<String> getCurrentUserId() {
        return Optional.ofNullable(ContextUtils.get(CONTEXT_USER_ID, String.class));
    }

    /**
     * Get current workspace ID from context
     * @return Workspace ID or empty if not in context
     */
    public Optional<String> getCurrentWorkspaceId() {
        // Try standard key first
        String workspaceId = ContextUtils.get(CONTEXT_WORKSPACE_ID, String.class);
        if (workspaceId != null) {
            return Optional.of(workspaceId);
        }
        // Fallback to legacy key for compatibility
        return Optional.ofNullable(ContextUtils.getWorkspaceId());
    }

    /**
     * Get current member ID from context This is the workspace member ID, not the user ID
     * @return Member ID or empty if not in context
     */
    public Optional<String> getCurrentMemberId() {
        return Optional.ofNullable(ContextUtils.get(CONTEXT_MEMBER_ID, String.class));
    }

    /**
     * Get current user's role in the workspace
     * @return Role or empty if not in context
     */
    public Optional<CaseMemberRole> getCurrentRole() {
        String roleCode = ContextUtils.get(CONTEXT_MEMBER_ROLE, String.class);
        if (roleCode != null) {
            return Optional.ofNullable(CaseMemberRole.fromCode(roleCode));
        }
        return Optional.empty();
    }

    /**
     * Check if member is active
     * @return true if member is active, false otherwise
     */
    public boolean isMemberActive() {
        Boolean active = ContextUtils.get(CONTEXT_MEMBER_ACTIVE, Boolean.class);
        return active != null && active;
    }

    /**
     * Check if current user has admin role
     * @return true if user is admin, false otherwise
     */
    public boolean isAdmin() {
        return getCurrentRole().map(role -> role == CaseMemberRole.ADMIN).orElse(false);
    }

    /**
     * Check if current user has advisor role
     * @return true if user is advisor, false otherwise
     */
    public boolean isAdvisor() {
        return getCurrentRole().map(role -> role == CaseMemberRole.ADVISOR).orElse(false);
    }

    /**
     * Check if current user has assistant role
     * @return true if user is assistant, false otherwise
     */
    public boolean isAssistant() {
        return getCurrentRole().map(role -> role == CaseMemberRole.ASSISTANT).orElse(false);
    }

    /**
     * Get required user ID from context
     * @throws SecurityException if user is not authenticated
     */
    public String requireUserId() {
        return getCurrentUserId().orElseThrow(() -> new SecurityException("User not authenticated"));
    }

    /**
     * Get required workspace ID from context
     * @throws SecurityException if workspace context is missing
     */
    public String requireWorkspaceId() {
        return getCurrentWorkspaceId().orElseThrow(() -> new SecurityException("Workspace context required"));
    }

    /**
     * Get required member ID from context
     * @throws SecurityException if member context is missing
     */
    public String requireMemberId() {
        return getCurrentMemberId().orElseThrow(() -> new SecurityException("Member context required"));
    }

    /**
     * Get required role from context
     * @throws SecurityException if role is missing
     */
    public CaseMemberRole requireRole() {
        return getCurrentRole().orElseThrow(() -> new SecurityException("Role context required"));
    }

    /**
     * Require active member status
     * @throws SecurityException if member is not active
     */
    public void requireActiveMember() {
        if (!isMemberActive()) {
            throw new SecurityException("Member is not active");
        }
    }

    /**
     * Log current security context for debugging
     */
    public void logSecurityContext() {
        if (log.isDebugEnabled()) {
            log.debug("Security Context - UserId: {}, WorkspaceId: {}, MemberId: {}, Role: {}, Active: {}",
                    getCurrentUserId().orElse("none"), getCurrentWorkspaceId().orElse("none"),
                    getCurrentMemberId().orElse("none"), getCurrentRole().map(CaseMemberRole::getCode).orElse("none"),
                    isMemberActive());
        }
    }

}