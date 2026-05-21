package com.cosxai.legalcase.enums;

import lombok.Getter;

/**
 * Available actions for validation issues Defines what actions users can take on specific
 * validation issues
 */
@Getter
public enum IssueAction {

    /**
     * Ignore the validation issue
     */
    IGNORE("Ignore Issue", "IGNORE_ISSUE", "warning", true, "Are you sure you want to ignore this validation issue?"),

    /**
     * Resolve the issue through conversation/manual correction
     */
    START_RESOLUTION("🔧 Resolve Issue", "START_RESOLUTION_THREAD", "info", false, null),

    /**
     * Re-upload the document to fix the issue
     */
    REUPLOAD("Re-upload Document", "REUPLOAD_DOCUMENT", "primary", true,
            "Upload a new document to replace the current one? This will trigger re-processing."),

    /**
     * Reactivate a previously ignored issue
     */
    REACTIVATE("Reactivate Issue", "REACTIVATE_ISSUE", "secondary", true,
            "Reactivate this ignored issue for further review?"),

    /**
     * View resolution details for resolved issues
     */
    VIEW_RESOLUTION("View Resolution", "VIEW_RESOLUTION_DETAILS", "info", false, null);

    private final String label;

    private final String actionType;

    private final String style;

    private final boolean requiresConfirmation;

    private final String confirmationMessage;

    IssueAction(String label, String actionType, String style, boolean requiresConfirmation,
            String confirmationMessage) {
        this.label = label;
        this.actionType = actionType;
        this.style = style;
        this.requiresConfirmation = requiresConfirmation;
        this.confirmationMessage = confirmationMessage;
    }

}
