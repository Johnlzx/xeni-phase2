package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Response DTO for validation issues
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Validation issue details")
public class ValidationIssueResponse {

    @Schema(description = "Unique identifier of the validation issue", example = "issue-123-uuid")
    private String id;

    @Schema(description = "Field path that was validated", example = "passport.expiryDate")
    private String fieldPath;

    @Schema(description = "Validation status", example = "FAILED")
    private String status;

    @Schema(description = "Issue severity level", example = "CRITICAL")
    private String severity;

    @Schema(description = "Validation rule category", example = "DOCUMENT_VALIDITY")
    private String category;

    @Schema(description = "User-friendly validation message",
            example = "Passport expiry date is too close to travel date")
    private String message;

    @Schema(description = "Detailed explanation of the validation issue")
    private String detailedExplanation;

    @Schema(description = "Confidence score of the validation (0.0 to 1.0)", example = "0.95")
    private BigDecimal confidenceScore;

    @Schema(description = "Recommended actions to resolve the issue")
    private List<String> recommendedActions;

    @Schema(description = "Current validation value that caused the issue")
    private Object validatedValue;

    @Schema(description = "Whether this issue has been acknowledged", example = "false")
    private Boolean isAcknowledged;

    @Schema(description = "Whether this issue has been resolved", example = "false")
    private Boolean isResolved;

    @Schema(description = "Whether this issue has been ignored", example = "false")
    private Boolean isIgnored;

    @Schema(description = "How this issue was resolved", example = "ignored")
    private String resolutionMethod;

    @Schema(description = "Reason for ignoring (if ignored)")
    private String ignoreReason;

    @Schema(description = "User who ignored this issue")
    private String ignoredBy;

    @Schema(description = "When this issue was ignored")
    private LocalDateTime ignoredAt;

    @Schema(description = "When this issue was acknowledged")
    private LocalDateTime acknowledgedAt;

    @Schema(description = "User who acknowledged this issue")
    private String acknowledgedBy;

    @Schema(description = "When this issue was resolved")
    private LocalDateTime resolvedAt;

    @Schema(description = "When this validation was performed")
    private LocalDateTime validatedAt;

    @Schema(description = "Whether this issue is blocking further processing", example = "true")
    private Boolean isBlocking;

    @Schema(description = "Whether this issue requires user attention", example = "true")
    private Boolean requiresAttention;

    @Schema(description = "Whether this issue can be ignored by user", example = "true")
    private Boolean canBeIgnored;

    @Schema(description = "Legal rule information")
    private LegalRuleInfo legalRule;

    @Schema(description = "Additional metadata")
    private Map<String, Object> metadata;

    /**
     * Legal rule information embedded in the response
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Legal rule information")
    public static class LegalRuleInfo {

        @Schema(description = "Rule ID", example = "rule-123-uuid")
        private String id;

        @Schema(description = "Rule title", example = "Passport validity requirement")
        private String title;

        @Schema(description = "Rule description")
        private String description;

        @Schema(description = "Rule category", example = "DOCUMENT_VALIDITY")
        private String category;

        @Schema(description = "Rule severity", example = "CRITICAL")
        private String severity;

        @Schema(description = "Source authority", example = "Immigration Office")
        private String sourceAuthority;

    }

    /**
     * Check if this issue can be ignored based on severity and other factors
     */
    public boolean isIgnorable() {
        // Critical issues from certain categories might not be ignorable
        if ("CRITICAL".equals(severity)) {
            // Only allow ignoring critical issues from specific categories
            return "PASSPORT_VALIDATION".equals(category) || "NATIONAL_ID_VALIDATION".equals(category)
                    || "TB_CERTIFICATE_VALIDATION".equals(category);
        }

        // Warning and info level issues can generally be ignored
        return "WARNING".equals(severity) || "INFO".equals(severity) || "RECOMMENDATION".equals(severity);
    }

    /**
     * Get display status that combines resolution and ignore states
     */
    public String getDisplayStatus() {
        if (Boolean.TRUE.equals(isIgnored)) {
            return "IGNORED";
        }
        else if (Boolean.TRUE.equals(isResolved)) {
            return "RESOLVED";
        }
        else if (Boolean.TRUE.equals(isAcknowledged)) {
            return "ACKNOWLEDGED";
        }
        else {
            return status;
        }
    }

}