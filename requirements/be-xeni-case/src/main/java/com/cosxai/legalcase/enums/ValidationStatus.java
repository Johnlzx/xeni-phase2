package com.cosxai.legalcase.enums;

/**
 * Validation status for legal rule validation results Indicates the outcome of a specific
 * validation check
 */
public enum ValidationStatus {

    PASSED("Passed", "Validation check passed successfully"),
    FAILED("Failed", "Validation check failed - action required"),
    WARNING("Warning", "Validation check identified potential issues"),
    SKIPPED("Skipped", "Validation check was skipped due to conditions"),
    ERROR("Error", "Validation check could not be completed due to error");

    private final String displayName;

    private final String description;

    ValidationStatus(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    /**
     * Check if this status indicates a successful validation
     */
    public boolean isSuccess() {
        return this == PASSED;
    }

    /**
     * Check if this status indicates a failed validation
     */
    public boolean isFailure() {
        return this == FAILED || this == ERROR;
    }

    /**
     * Check if this status requires attention
     */
    public boolean requiresAttention() {
        return this == FAILED || this == WARNING || this == ERROR;
    }

}