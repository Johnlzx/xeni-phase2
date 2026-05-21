package com.cosxai.legalcase.enums;

/**
 * Visa category enumeration
 */
public enum VisaCategory {

    WORK_VISA("Work Visas", "Work Visa"), STUDY_VISA("Study Visas", "Study Visa"),
    FAMILY_VISA("Family Visas", "Family Visa"), BUSINESS_VISA("Business Visas", "Business Visa"),
    VISIT_VISA("Visit Visas", "Visit Visa"), SETTLEMENT_VISA("Settlement Visas", "Settlement Visa"),
    OTHER("Other", "Other");

    private final String displayName;

    private final String chineseName;

    VisaCategory(String displayName, String chineseName) {
        this.displayName = displayName;
        this.chineseName = chineseName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getChineseName() {
        return chineseName;
    }

    @Override
    public String toString() {
        return displayName;
    }

}