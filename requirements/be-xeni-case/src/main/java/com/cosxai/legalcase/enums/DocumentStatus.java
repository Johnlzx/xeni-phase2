package com.cosxai.legalcase.enums;

import com.cosxai.legalcase.dto.IssueStatistics;
import lombok.Getter;

/**
 * Document validation status enumeration Determines overall document status based on
 * validation issues
 */
@Getter
public enum DocumentStatus {

    /**
     * Document has no validation issues or all issues are resolved/ignored
     */
    VALID("Valid", "success"),

    /**
     * Document has non-critical issues (warnings/info)
     */
    HAS_WARNINGS("Has Warnings", "warning"),

    /**
     * Document has unresolved critical issues
     */
    HAS_CRITICAL_ISSUES("Critical Issues", "error"),

    /**
     * Document issues have been archived via deactivation
     */
    DEACTIVATED("Deactivated", "secondary");

    private final String label;

    private final String style;

    DocumentStatus(String label, String style) {
        this.label = label;
        this.style = style;
    }

    /**
     * Determine document status directly from a single issue status (fallback when
     * aggregate statistics are unavailable).
     */
    public static DocumentStatus fromIssueStatus(IssueStatus issueStatus) {
        if (issueStatus == null) {
            return VALID;
        }

        return switch (issueStatus) {
            case RESOLVED, IGNORED -> VALID;
            case PENDING, ACKNOWLEDGED -> HAS_CRITICAL_ISSUES;
            case DEACTIVATED -> DEACTIVATED;
        };
    }

}
