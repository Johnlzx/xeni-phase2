package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request DTO for ignoring validation issues
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to ignore validation issues")
public class ValidationIssueIgnoreRequest {

    @NotEmpty(message = "Issue IDs cannot be empty")
    @Schema(description = "List of conversation message issue IDs to ignore",
            example = "[\"snapshot-123-uuid\", \"snapshot-456-uuid\"]", required = true)
    private List<String> issueIds;

    @Size(max = 1000, message = "Ignore reason cannot exceed 1000 characters")
    @Schema(description = "Reason for ignoring these validation issues",
            example = "These are minor formatting issues that don't affect the legal validity", required = false)
    private String reason;

    // @NotBlank(message = "User ID is required")
    // @Size(max = 100, message = "User ID cannot exceed 100 characters")
    // @Schema(description = "ID of the user who is ignoring the issues", example =
    // "user-123", required = true)
    // private String ignoredBy;

    @Schema(description = "Whether to ignore similar issues automatically in the future", example = "false",
            defaultValue = "false")
    @Builder.Default
    private Boolean ignoreSimilarIssues = false;

    @Schema(description = "Category of issues to ignore if ignoreSimilarIssues is true", example = "DOCUMENT_VALIDITY")
    private String categoryToIgnore;

    @Schema(description = "Severity level to ignore if ignoreSimilarIssues is true", example = "WARNING")
    private String severityToIgnore;

    @Schema(description = "Optional conversation message ID whose snapshot should be updated",
            example = "d4f8d7e9-4d2b-4f5f-965e-123456789abc")
    @Size(max = 36, message = "Message ID cannot exceed 36 characters")
    private String messageId;

}
