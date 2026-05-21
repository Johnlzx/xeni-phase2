package com.cosxai.legalcase.domain;

/**
 * File/document analysis workflow status. Main case lifecycle lives in CaseStatus
 * (PRE_CREATED, PENDING_ACTIVATION, READY_TO_FILL).
 *
 * <p>
 * States:
 * <ul>
 * <li>{@link #CLASSIFYING} - Pre-classification running (PreClassifyStreamHandler)</li>
 * <li>{@link #DOCUMENTATION_IN_PROGRESS} - Group processing running
 * (ConfirmProcessStreamHandler)</li>
 * <li>{@link #DOCUMENTATION_COMPLETE} - Idle, no processing</li>
 * </ul>
 */
public enum CaseDocumentationStatus {

    /**
     * Pre-classification is running. Documents are being extracted and classified by AI.
     * During this state, manual page operations should be disabled.
     */
    CLASSIFYING("Classifying Documents"),

    /**
     * Group processing is running (OCR, validation, profile consolidation). Triggered by
     * ConfirmProcessStreamHandler.
     */
    DOCUMENTATION_IN_PROGRESS("Processing Documents"),

    /**
     * Idle state - no processing happening. Documents are ready for review or submission.
     */
    DOCUMENTATION_COMPLETE("Documentation Complete");

    private final String displayName;

    CaseDocumentationStatus(String displayName) {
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
     * Check if this status represents an active processing state. Used to prevent
     * concurrent operations on the same case.
     * @return true if processing is active (CLASSIFYING or DOCUMENTATION_IN_PROGRESS)
     */
    public boolean isProcessing() {
        return this == CLASSIFYING || this == DOCUMENTATION_IN_PROGRESS;
    }

}
