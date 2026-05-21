package com.cosxai.legalcase.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.cosxai.legalcase.domain.LegalValidationResult;
import com.cosxai.legalcase.enums.ConversationType;
import com.cosxai.legalcase.enums.DocumentStatus;
import com.cosxai.legalcase.enums.IssueAction;
import com.cosxai.legalcase.enums.IssueStatus;
import com.cosxai.legalcase.enums.ValidationSeverity;
import jakarta.persistence.Transient;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * DTO for conversation messages in the chat interface
 */
@Data
@Builder(toBuilder = true)
public class ConversationMessageDto {

    /**
     * Message ID for tracking and updates
     */
    private String id;

    /**
     * Event ID linking to domain events
     */
    private String eventId;

    /**
     * Thread ID for message grouping
     */
    private String threadId;

    /**
     * User ID who created this message
     */
    private String userId;

    /**
     * Message title/subject
     */
    private String title;

    /**
     * Message content/body
     */
    private String content;

    /**
     * Icon for the message (e.g., "upload", "analysis", "error")
     */
    private String icon;

    /**
     * Message type for categorization (SYSTEM, ASSISTANT, USER, NOTIFICATION)
     */
    private String messageType;

    private ConversationType conversationType;

    /**
     * Additional metadata for the message
     */
    private Map<String, Object> metadata;

    /**
     * Available actions user can take (if any)
     */
    private List<ConversationAction> actions;

    /**
     * Message status (e.g., "success", "error", "in_progress")
     */
    private String status;

    /**
     * Progress percentage (0-100) for long-running operations
     */
    private Integer progress;

    /**
     * Parent message ID for sub-conversation support
     */
    private String parentMessageId;

    /**
     * Issue resolution context (for issue-specific sub-conversations)
     */
    private IssueResolutionContext issueResolutionContext;

    /**
     * Number of child messages (for UI to show if conversation has replies)
     */
    @Builder.Default
    private Integer childMessageCount = 0;

    /**
     * Whether this message has child messages
     */
    private Boolean hasChildMessages;

    /**
     * Whether message has been read
     */
    private Boolean isRead;

    /**
     * Creation timestamp
     */
    private LocalDateTime createdAt;

    /**
     * Last update timestamp
     */
    private LocalDateTime updatedAt;

    /**
     * Real-time validation issues grouped by document (preferred approach)
     */
    private List<DocumentValidationGroup> documentIssues;

    /**
     * Raw validation results for internal processing
     */
    @JsonIgnore
    @Transient
    private List<LegalValidationResult> validationResults;

    // /**
    // * Validation issues summary for specialized validation messages
    // */
    // private ValidationSummary validationSummary;

    /**
     * List of validation issues to display
     */
    // private List<ValidationIssue> issues;

    /**
     * Action that user can perform in response to this message
     */
    @Data
    @Builder
    public static class ConversationAction {

        private String label;

        private String action;

        private String url;

        private Map<String, Object> parameters;

        private String style; // "primary", "secondary", "danger", etc.

        /**
         * Whether this action requires confirmation
         */
        @Builder.Default
        private boolean requiresConfirmation = false;

        /**
         * Confirmation message to show
         */
        private String confirmationMessage;

    }

    /**
     * Validation summary information for quick overview
     */
    @Data
    @Builder
    public static class ValidationSummary {

        /**
         * Total number of validation issues
         */
        private Integer totalIssues;

        /**
         * Number of resolved issues
         */
        private Integer resolvedIssues;

        /**
         * Number of ignored issues
         */
        private Integer ignoredIssues;

        /**
         * Number of pending issues
         */
        private Integer pendingIssues;

        /**
         * Number of critical issues
         */
        private Integer criticalIssues;

        /**
         * Whether all critical issues are resolved
         */
        @Builder.Default
        private Boolean allCriticalResolved = false;

        /**
         * Overall validation status
         */
        private String overallStatus; // "PASSED", "FAILED", "PARTIAL", "PENDING"

        /**
         * Completion percentage
         */
        private Integer completionPercentage;

        /**
         * Brief status description
         */
        private String statusDescription;

    }

    /**
     * Individual validation issue for display (optimized structure)
     */
    @Data
    @Builder
    public static class ValidationIssue implements IssueStatistics.HasIssueProperties {

        /**
         * Issue ID for reference
         */
        private String id;

        /**
         * Field path that has the issue
         */
        private String fieldPath;

        /**
         * Brief issue description
         */
        private String message;

        /**
         * Additional context or explanation
         */
        private String context;

        /**
         * Issue severity (CRITICAL, WARNING, INFO)
         */
        private ValidationSeverity severity;

        /**
         * Current issue status with unified management
         */
        private IssueStatus status;

        private List<ConversationAction> actions;

        /**
         * Get status label for display
         */
        public String getStatusLabel() {
            return status != null ? status.getLabel() : "Unknown";
        }

        /**
         * Get status style for UI
         */
        public String getStatusStyle() {
            return status != null ? status.getStyle() : "secondary";
        }

        /**
         * Get severity name for backward compatibility
         */
        public String getSeverityName() {
            return severity != null ? severity.name() : "INFO";
        }

        /**
         * Check if this issue can be ignored
         */
        public Boolean getCanIgnore() {
            return actions != null && actions.contains(IssueAction.IGNORE);
        }

        /**
         * Check if this issue requires user action
         */
        public Boolean getRequiresAction() {
            return status == IssueStatus.PENDING || status == IssueStatus.ACKNOWLEDGED;
        }

    }

    /**
     * Factory method to create a validation summary message
     */
    public static ConversationMessageDto createValidationSummaryMessage(String caseId, ValidationSummary summary,
            List<ValidationIssue> issues) {
        // Determine overall status and styling
        String messageStatus;
        String icon;
        String title;

        if (summary.getAllCriticalResolved() && summary.getPendingIssues() == 0) {
            messageStatus = "success";
            icon = "check-circle";
            title = "✅ Validation Complete";
        }
        else if (summary.getCriticalIssues() > 0) {
            messageStatus = "error";
            icon = "exclamation-triangle";
            title = "❌ Critical Issues Found";
        }
        else if (summary.getPendingIssues() > 0) {
            messageStatus = "warning";
            icon = "clock";
            title = "⚠️ Validation Issues Pending";
        }
        else {
            messageStatus = "info";
            icon = "info-circle";
            title = "ℹ️ Validation Summary";
        }

        // Generate content description
        String content = generateValidationContent(summary, issues);

        // Generate actions
        List<ConversationAction> actions = generateValidationActions(caseId, summary, issues);

        return ConversationMessageDto.builder()
            .title(title)
            .content(content)
            .icon(icon)
            .status(messageStatus)
            .messageType("VALIDATION_SUMMARY")
            // .issues(issues)
            .actions(actions)
            .build();
    }

    /**
     * Generate validation content description
     */
    private static String generateValidationContent(ValidationSummary summary, List<ValidationIssue> issues) {
        StringBuilder content = new StringBuilder();

        // Summary stats
        content.append(String.format("Validation completed with %d total issues: ", summary.getTotalIssues()));
        content.append(String.format("%d resolved, %d ignored, %d pending.", summary.getResolvedIssues(),
                summary.getIgnoredIssues(), summary.getPendingIssues()));

        // Critical issues status
        if (summary.getCriticalIssues() > 0) {
            if (summary.getAllCriticalResolved()) {
                content.append(" ✅ All critical issues have been resolved.");
            }
            else {
                content.append(String.format(" ⚠️ %d critical issues require attention.", summary.getCriticalIssues()));
            }
        }

        // Add specific issue highlights
        long unresolvedCritical = issues.stream()
            .filter(issue -> "CRITICAL".equals(issue.getSeverity()))
            .filter(issue -> !"RESOLVED".equals(issue.getStatus()) && !"IGNORED".equals(issue.getStatus()))
            .count();

        if (unresolvedCritical > 0) {
            content.append("\n\n**Critical Issues Requiring Action:**");
            issues.stream()
                .filter(issue -> "CRITICAL".equals(issue.getSeverity()))
                .filter(issue -> !"RESOLVED".equals(issue.getStatus()) && !"IGNORED".equals(issue.getStatus()))
                .limit(3) // Show max 3 critical issues
                .forEach(issue -> content.append(String.format("\n• %s", issue.getMessage())));
        }

        return content.toString();
    }

    /**
     * Generate validation actions based on current state
     */
    private static List<ConversationAction> generateValidationActions(String caseId, ValidationSummary summary,
            List<ValidationIssue> issues) {
        List<ConversationAction> actions = new java.util.ArrayList<>();

        // Always provide "View Details" action
        actions.add(ConversationAction.builder()
            .label("View All Issues")
            .action("VIEW_VALIDATION_DETAILS")
            .url(String.format("/cases/%s/validation-issues", caseId))
            .style("secondary")
            .build());

        // If there are ignorable issues, provide ignore action
        long ignorableCount = issues.stream()
            .filter(ValidationIssue::getCanIgnore)
            .filter(issue -> !"RESOLVED".equals(issue.getStatus()) && !"IGNORED".equals(issue.getStatus()))
            .count();

        if (ignorableCount > 0) {
            actions.add(ConversationAction.builder()
                .label(String.format("Ignore %d Issues", ignorableCount))
                .action("BULK_IGNORE_ISSUES")
                .style("warning")
                .requiresConfirmation(true)
                .confirmationMessage(
                        String.format("Are you sure you want to ignore %d validation issues?", ignorableCount))
                .parameters(Map.of("caseId", caseId, "type", "ignorable"))
                .build());
        }

        // If validation is complete, provide proceed action
        if (summary.getAllCriticalResolved()) {
            actions.add(ConversationAction.builder()
                .label("Continue Processing")
                .action("PROCEED_TO_SUMMARY")
                .style("primary")
                .parameters(Map.of("caseId", caseId))
                .build());
        }

        return actions;
    }

    /**
     * Document validation group for displaying validation issues grouped by document
     * (optimized)
     */
    @Data
    @Builder
    public static class DocumentValidationGroup {

        /**
         * Conversation message issue ID (for ignore operations)
         */
        private String issueId;

        /**
         * Document identifier
         */
        private String documentId;

        /**
         * Document name or filename
         */
        private String documentName;

        /**
         * Document type (passport, visa, etc.)
         */
        private String documentType;

        /**
         * Profile ID this document belongs to
         */
        private String profileId;

        /**
         * Thread ID for querying sub-messages of this document issue group
         */
        private String threadId;

        /**
         * Summary description of issues in this document Generated from issue messages
         */
        private String description;

        /**
         * Unified statistics for all issues in this document
         */
        private IssueStatistics statistics;

        /**
         * Document validation status
         */
        private DocumentStatus status;

        /**
         * List of validation issues for this document
         */
        private List<ValidationIssue> issues;

        @Transient
        private List<LegalValidationResult> results;

        /**
         * Whether this document group can be collapsed/expanded
         */
        @Builder.Default
        private Boolean collapsible = true;

        /**
         * Whether this document group is expanded by default
         */
        @Builder.Default
        private Boolean expanded = false;

        /**
         * Available batch actions for this document group Allows UI to perform batch
         * operations on all issues in this group
         */
        private List<ConversationAction> actions;

        // Computed properties for backward compatibility

        /**
         * Get total issues count
         */
        public Integer getTotalIssues() {
            return statistics != null ? statistics.getTotal() : 0;
        }

        /**
         * Get critical issues count
         */
        public Integer getCriticalIssues() {
            return statistics != null ? statistics.getCritical() : 0;
        }

        /**
         * Get resolved issues count
         */
        public Integer getResolvedIssues() {
            return statistics != null ? statistics.getResolved() : 0;
        }

        /**
         * Get ignored issues count
         */
        public Integer getIgnoredIssues() {
            return statistics != null ? statistics.getIgnored() : 0;
        }

        /**
         * Get status label for display
         */
        public String getStatusLabel() {
            return status != null ? status.getLabel() : "Unknown";
        }

        /**
         * Get status style for UI
         */
        public String getStatusStyle() {
            return status != null ? status.getStyle() : "secondary";
        }

    }

    /**
     * Issue resolution context for issue-specific sub-conversations
     */
    @Data
    @Builder
    public static class IssueResolutionContext {

        /**
         * Related validation issue ID
         */
        private String issueId;

        /**
         * Issue type (CONFLICT, MISSING_DATA, VALIDATION_ERROR, etc.)
         */
        private String issueType;

        /**
         * Issue severity (CRITICAL, WARNING, INFO)
         */
        private String severity;

        /**
         * Affected field path
         */
        private String fieldPath;

        /**
         * Current value causing the issue
         */
        private String currentValue;

        /**
         * Recommended/expected value
         */
        private String recommendedValue;

        /**
         * Resolution status (PENDING, IN_PROGRESS, RESOLVED, DISMISSED)
         */
        @Builder.Default
        private ResolutionStatus resolutionStatus = ResolutionStatus.PENDING;

        /**
         * Available resolution options
         */
        private List<ResolutionOption> resolutionOptions;

        /**
         * Related document ID
         */
        private String documentId;

        /**
         * Related document validation group (for UI correlation)
         */
        private String validationGroupId;

    }

    /**
     * Resolution option for issues
     */
    @Data
    @Builder
    public static class ResolutionOption {

        /**
         * Option ID
         */
        private String id;

        /**
         * Option label for UI
         */
        private String label;

        /**
         * Option description
         */
        private String description;

        /**
         * Recommended option
         */
        @Builder.Default
        private Boolean recommended = false;

        /**
         * Action to perform when selected
         */
        private ConversationAction action;

        /**
         * Impact/consequences of this option
         */
        private String impact;

    }

    /**
     * Resolution status for issue resolution sub-conversations
     */
    public enum ResolutionStatus {

        PENDING, IN_PROGRESS, RESOLVED, DISMISSED

    }

}