package com.cosxai.legalcase.domain;

public enum CaseStatus {

    // New case creation flow (A/B/C states)
    PRE_CREATED("Pre-Created"),

    PENDING_ACTIVATION("Pending Activation"),

    READY_TO_FILL("Ready to Fill"),

    CLOSED("Closed");

    private final String displayName;

    CaseStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

}
