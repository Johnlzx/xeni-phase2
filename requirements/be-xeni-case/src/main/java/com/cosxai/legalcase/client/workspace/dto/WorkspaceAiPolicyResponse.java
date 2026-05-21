package com.cosxai.legalcase.client.workspace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * DTO for workspace AI policy response from workspace service. Mirrors the response from
 * be-core-workspace's InternalWorkspaceAiPolicyController.
 *
 * @author COSX AI Team
 * @since 2.4.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkspaceAiPolicyResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String workspaceId;

    private Set<String> allowedModels;

    private String defaultModel;

    private Boolean enabled;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * Check if a specific model is allowed by this policy.
     */
    public boolean isModelAllowed(String modelName) {
        if (enabled == null || !enabled) {
            return true; // Policy disabled, all models allowed
        }
        return allowedModels != null && allowedModels.contains(modelName);
    }

    /**
     * Resolve the effective model to use.
     */
    public String resolveModel(String requestedModel) {
        if (enabled == null || !enabled) {
            return requestedModel;
        }
        if (allowedModels != null && allowedModels.contains(requestedModel)) {
            return requestedModel;
        }
        return defaultModel;
    }

}
