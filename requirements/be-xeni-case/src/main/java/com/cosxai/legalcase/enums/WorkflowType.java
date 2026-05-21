package com.cosxai.legalcase.enums;

import com.cosxai.legalcase.domain.DocumentType;

/**
 * Workflow types for document processing Distinguishes between different processing
 * scenarios
 */
public enum WorkflowType {

    /**
     * Standard document processing for profile data collection New documents → OCR →
     * Classification → Profile consolidation
     */
    PROFILE_COLLECTION("profile_collection", "Profile data collection", null),

    /**
     * Issue resolution workflow for fixing validation problems Target specific documents
     * → Isolated processing → Issue resolution
     */
    ISSUE_RESOLUTION("issue_resolution", "Issue resolution", null),

    /**
     * Batch processing workflow for multiple documents Multiple documents → Coordinated
     * processing → Batch validation
     */
    BATCH_PROCESSING("batch_processing", "Batch processing", null),

    /**
     * Direct passport workflow using typed OCR plus code-level consolidation (no LLM).
     */
    PASSPORT_DIRECT("passport_direct", "Passport direct consolidation", DocumentType.PASSPORT),

    /**
     * Direct case note workflow for case foundation documents. Uses typed OCR to extract
     * data, then direct profile consolidation (no LLM prompts).
     */
    CASE_NOTE_DIRECT("case_note_direct", "Case note direct consolidation", DocumentType.CASE_NOTE);

    private final String code;

    private final String description;

    private final DocumentType documentType;

    WorkflowType(String code, String description, DocumentType documentType) {
        this.code = code;
        this.description = description;
        this.documentType = documentType;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    /**
     * Get the associated DocumentType for this workflow.
     * @return DocumentType if this is a typed direct workflow, null otherwise
     */
    public DocumentType getDocumentType() {
        return documentType;
    }

    /**
     * Check if this is a direct workflow (single document, typed processing).
     */
    public boolean isDirectWorkflow() {
        return documentType != null;
    }

    /**
     * Find a direct workflow for the given DocumentType.
     * @param type the document type
     * @return the matching direct WorkflowType, or null if none exists
     */
    public static WorkflowType forDocumentType(DocumentType type) {
        if (type == null) {
            return null;
        }
        for (WorkflowType wf : values()) {
            if (type.equals(wf.documentType)) {
                return wf;
            }
        }
        return null;
    }

    /**
     * Check if this workflow affects profile data
     */
    public boolean affectsProfile() {
        return this == PROFILE_COLLECTION || this == BATCH_PROCESSING || this == PASSPORT_DIRECT
                || this == CASE_NOTE_DIRECT;
    }

    /**
     * Check if this workflow is document-focused
     */
    public boolean isDocumentFocused() {
        return this == ISSUE_RESOLUTION;
    }

    /**
     * Get workflow type by code
     */
    public static WorkflowType fromCode(String code) {
        for (WorkflowType type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown workflow type code: " + code);
    }

}
