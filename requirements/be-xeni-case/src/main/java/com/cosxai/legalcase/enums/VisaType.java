package com.cosxai.legalcase.enums;

/**
 * Visa type enumeration
 */
public enum VisaType {

    // Main visa types used in Legal Rule management
    SKILLED_WORKER("Skilled Worker Visa"), VISITOR_VISA("Visitor Visa"),
    // Disabled for now: STUDENT_VISA, BUSINESS_VISA, WORK_PERMIT, PERMANENT_RESIDENCE,
    // TEMPORARY_RESIDENCE
    NATURALISATION("Naturalisation"), PARTNER_OUTSIDE_UK_VISA("Partner/Spouse Visa (outside the UK)"),
    PARTNER_IN_UK_VISA("Partner/Spouse Visa (inside the UK)"),

    // Legacy values for backward compatibility
    // Disabled for now: STUDENT, BUSINESS
    OTHER("Other");

    private final String displayName;

    VisaType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    /**
     * Check if this is a work-related visa type
     */
    public boolean isWorkRelated() {
        return this == SKILLED_WORKER;
    }

    /**
     * Check if this is a study-related visa type
     */
    public boolean isStudyRelated() {
        return false;
    }

    /**
     * Check if this is a family-related visa type
     */
    public boolean isFamilyRelated() {
        return this == PARTNER_OUTSIDE_UK_VISA || this == PARTNER_IN_UK_VISA;
    }

    /**
     * Check if this is a temporary visa type
     */
    public boolean isTemporary() {
        return this == VISITOR_VISA;
    }

    /**
     * Check if this is a permanent visa type
     */
    public boolean isPermanent() {
        return false;
    }

    /**
     * Check if this is a citizenship-related visa type
     */
    public boolean isCitizenshipRelated() {
        return this == NATURALISATION;
    }

    /**
     * Get visa type by display name (case-insensitive)
     */
    public static VisaType fromDisplayName(String displayName) {
        if (displayName == null) {
            return null;
        }

        for (VisaType visaType : values()) {
            if (visaType.getDisplayName().equalsIgnoreCase(displayName)) {
                return visaType;
            }
        }
        return null;
    }

    /**
     * Get main visa types used in Legal Rule management
     */
    public static VisaType[] getMainTypes() {
        return new VisaType[] { SKILLED_WORKER, VISITOR_VISA, NATURALISATION, PARTNER_OUTSIDE_UK_VISA,
                PARTNER_IN_UK_VISA };
    }

    /**
     * Get the schema directory name for this visa type. Maps enum values to their
     * corresponding directory names in schemas/visaForms/.
     * @return The directory name for loading schema files (e.g., "visitor",
     * "partnerOutsideUK")
     */
    public String getSchemaDirectory() {
        return switch (this) {
            case VISITOR_VISA -> "visitor";
            case PARTNER_OUTSIDE_UK_VISA -> "partnerOutsideUK";
            case PARTNER_IN_UK_VISA -> "partnerOutsideUK";
            case NATURALISATION -> "naturalisation";
            default -> name().toLowerCase().replace("_", "");
        };
    }

}
