package com.cosxai.legalcase.enums;

import lombok.Getter;

/**
 * Validation issue status enumeration Provides clear status definitions with associated
 * UI styling
 */
@Getter
public enum IssueStatus {

    /**
     * Issue is pending resolution - requires user action
     */
    PENDING("Pending", "warning"),

    /**
     * Issue has been acknowledged but not yet resolved
     */
    ACKNOWLEDGED("Acknowledged", "info"),

    /**
     * Issue has been resolved through user action or system correction
     */
    RESOLVED("Resolved", "success"),

    /**
     * Issue has been ignored by user decision
     */
    IGNORED("Ignored", "secondary"),

    /**
     * Issue snapshot is archived after document deactivation
     */
    DEACTIVATED("Deactivated", "muted");

    private final String label;

    private final String style;

    IssueStatus(String label, String style) {
        this.label = label;
        this.style = style;
    }

    /**
     * Convert from legacy status strings
     */
    public static IssueStatus fromLegacyStatus(String status, boolean isIgnored, boolean isResolved,
            boolean isAcknowledged) {
        if (isIgnored) {
            return IGNORED;
        }
        if (isResolved) {
            return RESOLVED;
        }
        if (isAcknowledged) {
            return ACKNOWLEDGED;
        }
        return PENDING;
    }

}
