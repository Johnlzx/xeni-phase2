package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Request DTO for starting auto-fill workflow
 */
@Data
@Schema(description = "Request to start auto-fill workflow")
public class StartAutoFillRequest {

    @NotBlank(message = "Workflow ID is required")
    @Schema(description = "The workflow ID to execute for auto-filling", example = "workflow_123", required = true)
    private String workflowId;

    @Schema(description = "Optional user ID who initiated the auto-fill", example = "user_456")
    private String userId;

    @Schema(description = "Optional additional context or parameters for the workflow")
    private String context;

}