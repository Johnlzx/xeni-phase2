package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Response DTO for validation issue ignore operations
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Response for validation issue ignore operation")
public class ValidationIssueIgnoreResponse {

    @Schema(description = "Whether the ignore operation was successful", example = "true")
    private Boolean success;

    @Schema(description = "Operation result message", example = "Successfully ignored 3 validation issues")
    private String message;

    @Schema(description = "List of successfully ignored issue IDs",
            example = "[\"issue-123-uuid\", \"issue-456-uuid\"]")
    private List<String> ignoredIssueIds;

    @Schema(description = "List of issue IDs that failed to be ignored", example = "[\"issue-789-uuid\"]")
    private List<String> failedIssueIds;

    @Schema(description = "Detailed error messages for failed operations")
    private Map<String, String> errors;

    @Schema(description = "Total number of issues processed", example = "3")
    private Integer totalProcessed;

    @Schema(description = "Number of issues successfully ignored", example = "2")
    private Integer successfullyIgnored;

    @Schema(description = "Number of issues that failed to be ignored", example = "1")
    private Integer failedToIgnore;

    @Schema(description = "Whether this operation cleared all critical issues", example = "true")
    private Boolean allCriticalIssuesResolved;

    @Schema(description = "Case ID this operation was performed on", example = "case-123-uuid")
    private String caseId;

    @Schema(description = "Profile ID this operation was performed on", example = "profile-123-uuid")
    private String profileId;

    @Schema(description = "User who performed the ignore operation", example = "user-123")
    private String ignoredBy;

    @Schema(description = "Reason provided for ignoring",
            example = "Minor formatting issues that don't affect legal validity")
    private String reason;

    @Schema(description = "When the ignore operation was performed", example = "2024-01-01T10:00:00")
    private LocalDateTime ignoredAt;

    @Schema(description = "Additional metadata about the operation")
    private Map<String, Object> metadata;

    @Schema(description = "Case details")
    private LegalCaseResponse caseDetails;

    /**
     * Create a success response
     */
    public static ValidationIssueIgnoreResponse success(List<String> ignoredIssueIds, String caseId, String profileId,
            String reason, String ignoredBy) {
        return ValidationIssueIgnoreResponse.builder()
            .success(true)
            .message(String.format("Successfully ignored %d issues", ignoredIssueIds.size()))
            .ignoredIssueIds(ignoredIssueIds)
            .totalProcessed(ignoredIssueIds.size())
            .successfullyIgnored(ignoredIssueIds.size())
            .failedToIgnore(0)
            .caseId(caseId)
            .profileId(profileId)
            .reason(reason)
            .ignoredBy(ignoredBy)
            .ignoredAt(LocalDateTime.now())
            .build();
    }

    /**
     * Create a partial success response
     */
    public static ValidationIssueIgnoreResponse partialSuccess(List<String> ignoredIssueIds,
            List<String> failedIssueIds, Map<String, String> errors, String caseId, String profileId, String reason,
            String ignoredBy) {
        return ValidationIssueIgnoreResponse.builder()
            .success(false)
            .message(String.format("Partially successful: %d ignored, %d failed", ignoredIssueIds.size(),
                    failedIssueIds.size()))
            .ignoredIssueIds(ignoredIssueIds)
            .failedIssueIds(failedIssueIds)
            .errors(errors)
            .totalProcessed(ignoredIssueIds.size() + failedIssueIds.size())
            .successfullyIgnored(ignoredIssueIds.size())
            .failedToIgnore(failedIssueIds.size())
            .caseId(caseId)
            .profileId(profileId)
            .reason(reason)
            .ignoredBy(ignoredBy)
            .ignoredAt(LocalDateTime.now())
            .build();
    }

    /**
     * Create an error response
     */
    public static ValidationIssueIgnoreResponse error(String message, String caseId) {
        return ValidationIssueIgnoreResponse.builder()
            .success(false)
            .message(message)
            .totalProcessed(0)
            .successfullyIgnored(0)
            .failedToIgnore(0)
            .caseId(caseId)
            .ignoredAt(LocalDateTime.now())
            .build();
    }

}
