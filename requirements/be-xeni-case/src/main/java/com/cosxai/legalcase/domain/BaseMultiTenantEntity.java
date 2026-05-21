package com.cosxai.legalcase.domain;

import com.cosxai.core.common.utils.ContextUtils;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Base entity class for multi-tenant support. All entities that need tenant isolation
 * should extend this class.
 *
 * Features: - Automatic workspace_id injection on persist - Multi-tenant isolation via
 * Hibernate filters - Inherits auditing from BaseAuditableEntity
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public abstract class BaseMultiTenantEntity extends BaseLogicalDeleteEntity {

    @Column(name = "workspace_id", nullable = false, length = 36)
    private String workspaceId;

    /**
     * Set workspace ID from current context if not already set. This ensures that new
     * entities are automatically associated with the current tenant.
     */
    @PrePersist
    protected void setWorkspaceIdFromContext() {
        if (workspaceId != null) {
            return;
        }

        String contextWorkspaceId = ContextUtils.getWorkspaceId();
        if (contextWorkspaceId == null) {
            throw new IllegalStateException("Workspace ID is required");
        }

        this.workspaceId = contextWorkspaceId;
    }

    /**
     * Validate that the workspace ID matches the current context before updates. This
     * prevents accidental cross-tenant data modification.
     */
    @PreUpdate
    protected void validateWorkspaceContext() {
        String currentWorkspaceId = ContextUtils.getWorkspaceId();
        if (currentWorkspaceId != null) {
            if (workspaceId != null && !workspaceId.equals(currentWorkspaceId)) {
                throw new SecurityException("Attempt to modify entity from different workspace. " + "Entity workspace: "
                        + workspaceId + ", Current workspace: " + currentWorkspaceId);
            }
        }
    }

    /**
     * Check if this entity belongs to the current workspace context
     */
    public boolean belongsToCurrentWorkspace() {
        String currentWorkspaceId = ContextUtils.getWorkspaceId();
        if (currentWorkspaceId == null) {
            return true; // No context means no restriction
        }
        return currentWorkspaceId.equals(workspaceId);
    }

    /**
     * Check if this entity belongs to the specified workspace
     */
    public boolean belongsToWorkspace(String targetWorkspaceId) {
        return workspaceId != null && workspaceId.equals(targetWorkspaceId);
    }

}
