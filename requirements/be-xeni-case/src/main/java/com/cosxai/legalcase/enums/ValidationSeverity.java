package com.cosxai.legalcase.enums;

/**
 * Validation severity levels for legal rule validation results Used to categorize the
 * importance and impact of validation findings
 */
public enum ValidationSeverity {

    CRITICAL("Critical", "Must be resolved before application submission", 5),
    HIGH("High", "High priority issue that should be resolved", 4),
    MEDIUM("Medium", "Medium priority issue that may impact application", 3),
    LOW("Low", "Low priority issue or minor concern", 2), INFO("Information", "Informational notice for awareness", 1),

    // Legacy values for backward compatibility
    WARNING("Warning", "Should be addressed but may not block application", 3),
    RECOMMENDATION("Recommendation", "Suggested improvement or optimization", 1);

    private final String displayName;

    private final String description;

    private final int priority;

    ValidationSeverity(String displayName, String description, int priority) {
        this.displayName = displayName;
        this.description = description;
        this.priority = priority;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public int getPriority() {
        return priority;
    }

    /**
     * Check if this severity level is blocking (requires resolution)
     */
    public boolean isBlocking() {
        return this == CRITICAL;
    }

    /**
     * Check if this severity level requires attention
     */
    public boolean requiresAttention() {
        return this == CRITICAL || this == HIGH || this == WARNING;
    }

    /**
     * Check if this severity level is high priority
     */
    public boolean isHighPriority() {
        return this == CRITICAL || this == HIGH;
    }

    /**
     * Check if this severity level is informational only
     */
    public boolean isInformational() {
        return this == INFO || this == RECOMMENDATION;
    }

    /**
     * Get severity level by priority value
     */
    public static ValidationSeverity fromPriority(int priority) {
        for (ValidationSeverity severity : values()) {
            if (severity.getPriority() == priority) {
                return severity;
            }
        }
        return INFO; // Default to INFO if not found
    }

    /**
     * Get the highest priority severity from a collection
     */
    public static ValidationSeverity getHighestPriority(ValidationSeverity... severities) {
        ValidationSeverity highest = INFO;
        for (ValidationSeverity severity : severities) {
            if (severity.getPriority() > highest.getPriority()) {
                highest = severity;
            }
        }
        return highest;
    }

}