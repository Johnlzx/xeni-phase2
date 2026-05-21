package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Response payload for validation issue deactivation operations.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Response for validation issue deactivation operation")
public class ValidationIssueDeactivateResponse {

    @Schema(description = "Whether the deactivation succeeded", example = "true")
    private Boolean success;

    @Schema(description = "Result message", example = "Deactivated 3 validation issue snapshots")
    private String message;

    @Schema(description = "Case identifier", example = "case-123-uuid")
    private String caseId;

    @Schema(description = "Document identifier", example = "doc-123-uuid")
    private String documentId;

    @Schema(description = "Number of snapshots that were marked inactive", example = "3")
    private Integer deactivatedCount;

    @Schema(description = "Whether all active issues for the case are resolved after the operation", example = "false")
    private Boolean allIssuesResolved;

    @Schema(description = "Optional reason that triggered the deactivation", example = "Uploading refreshed document")
    private String reason;

    @Schema(description = "Timestamp of the operation", example = "2024-04-05T14:30:00")
    private LocalDateTime deactivatedAt;

    @Schema(description = "Case details")
    private LegalCaseResponse caseDetails;

    public static ValidationIssueDeactivateResponse success(String caseId, String documentId, int count,
            boolean allIssuesResolved, String reason) {
        return ValidationIssueDeactivateResponse.builder()
            .success(true)
            .message(String.format("Deactivated %d validation issue snapshots", count))
            .caseId(caseId)
            .documentId(documentId)
            .deactivatedCount(count)
            .allIssuesResolved(allIssuesResolved)
            .reason(reason)
            .deactivatedAt(LocalDateTime.now())
            .build();
    }

    public static ValidationIssueDeactivateResponse nothingToDeactivate(String caseId, String documentId,
            boolean allIssuesResolved, String reason) {
        return ValidationIssueDeactivateResponse.builder()
            .success(true)
            .message("No active validation issues found for document")
            .caseId(caseId)
            .documentId(documentId)
            .deactivatedCount(0)
            .allIssuesResolved(allIssuesResolved)
            .reason(reason)
            .deactivatedAt(LocalDateTime.now())
            .build();
    }

    public static ValidationIssueDeactivateResponse error(String message, String caseId, String documentId) {
        return ValidationIssueDeactivateResponse.builder()
            .success(false)
            .message(message)
            .caseId(caseId)
            .documentId(documentId)
            .deactivatedCount(0)
            .allIssuesResolved(false)
            .deactivatedAt(LocalDateTime.now())
            .build();
    }

}
