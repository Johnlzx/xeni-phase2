package com.cosxai.legalcase.enums;

/**
 * Enum for Profile field status tracking
 */
public enum FieldStatus {

    /**
     * Empty field, not yet populated
     */
    EMPTY("Empty - not yet populated"),

    /**
     * Data automatically extracted and cleaned by LLM
     */
    LLM_EXTRACTED("Extracted and cleaned by LLM"),

    /**
     * Manually entered data
     */
    MANUALLY_ENTERED("Manually entered by user"),

    /**
     * Virtual/test data for development
     */
    DUMMY_DATA("Dummy/test data for development"),

    /**
     * Data verified by human reviewer
     */
    HUMAN_VERIFIED("Verified by human reviewer"),

    /**
     * Conflicted data requiring manual review
     */
    CONFLICTED("Conflicted data requiring manual review"),

    /**
     * System preset default value
     */
    SYSTEM_DEFAULT("System default value"),

    /**
     * Value derived from other fields
     */
    DERIVED("Derived from other fields"),

    /**
     * Data marked as invalid
     */
    INVALID("Marked as invalid data");

    private final String description;

    FieldStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    /**
     * Check if this is a trusted data status
     */
    public boolean isTrusted() {
        return this == MANUALLY_ENTERED || this == HUMAN_VERIFIED || this == LLM_EXTRACTED;
    }

    /**
     * Check if this status requires manual review
     */
    public boolean requiresReview() {
        return this == CONFLICTED || this == DUMMY_DATA || this == INVALID;
    }

    /**
     * Check if this is automatically generated data
     */
    public boolean isAutomated() {
        return this == LLM_EXTRACTED || this == SYSTEM_DEFAULT || this == DERIVED || this == DUMMY_DATA;
    }

}