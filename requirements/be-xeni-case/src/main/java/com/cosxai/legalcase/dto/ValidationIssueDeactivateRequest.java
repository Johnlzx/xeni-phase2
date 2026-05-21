package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request payload for deactivating validation issues associated with a document.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to deactivate validation issues for a document")
public class ValidationIssueDeactivateRequest {

    @NotEmpty(message = "Issue IDs cannot be empty")
    @Schema(description = "List of validation issue IDs whose snapshots should be deactivated",
            example = "[\"issue-123\", \"issue-456\"]", required = true)
    private List<String> issueIds;

    @Schema(description = "Optional user-supplied reason for the deactivation",
            example = "Uploading refreshed passport copy")
    private String reason;

}
