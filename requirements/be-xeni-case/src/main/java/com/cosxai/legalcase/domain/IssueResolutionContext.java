package com.cosxai.legalcase.domain;

import com.cosxai.legalcase.enums.ResolutionMethod;
import com.cosxai.legalcase.enums.WorkflowType;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Specialized context for issue resolution workflow Extends DocumentContext with issue
 * resolution specific capabilities
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class IssueResolutionContext extends DocumentContext {

    // ========== Issue Resolution Specific Fields ==========

    /**
     * Resolution method being used to fix the issue
     */
    private ResolutionMethod resolutionMethod;

    /**
     * Target document ID that needs issue resolution This document's metadata_json will
     * be modified
     */
    private String targetDocumentId;

    /**
     * Target document object (cached for convenience)
     */
    private CaseDocument targetDocument;

    /**
     * Specific field path being corrected (for FIELD_CORRECTION method) Example:
     * "passport.passport_number"
     */
    private String targetFieldPath;

    /**
     * Field corrections provided through chat interface Key: field path, Value: corrected
     * value
     */
    private Map<String, Object> fieldCorrections = new HashMap<>();

    /**
     * Original issues that triggered this resolution workflow Used to track resolution
     * progress and verify fixes
     */
    private Map<String, Object> originalIssues = new HashMap<>();

    /**
     * Resolution metadata and tracking information
     */
    private Map<String, Object> resolutionMetadata = new HashMap<>();

    /**
     * Flag to indicate if document type consistency check is required True for
     * FILE_PROCESSING to prevent issue spread
     */
    private boolean requiresTypeConsistencyCheck = false;

    // ========== Issue Details (for basic issue tracking) ==========
    private String errorMessage;

    private LocalDateTime issueReportedAt;

    // ========== Constructors ==========

    public IssueResolutionContext() {
        super();
        this.setWorkflowType(WorkflowType.ISSUE_RESOLUTION);
    }

    /**
     * Create context from conversation message requesting issue resolution
     */
    public static IssueResolutionContext fromConversationMessage(String caseId, String documentId,
            String issueDescription) {
        IssueResolutionContext context = new IssueResolutionContext();
        context.setCaseId(caseId);
        context.setDocumentId(documentId);
        context.setErrorMessage(issueDescription);
        context.setIssueReportedAt(LocalDateTime.now());

        return context;
    }

    /**
     * Create issue resolution context for field correction
     */
    public static IssueResolutionContext forFieldCorrection(String caseId, String targetDocumentId, String fieldPath,
            Object correctedValue) {
        IssueResolutionContext context = new IssueResolutionContext();
        context.setCaseId(caseId);
        context.setDocumentId(targetDocumentId);
        context.setResolutionMethod(ResolutionMethod.FIELD_CORRECTION);
        context.setTargetDocumentId(targetDocumentId);
        context.setTargetFieldPath(fieldPath);
        context.getFieldCorrections().put(fieldPath, correctedValue);
        context.setRequiresTypeConsistencyCheck(false);
        return context;
    }

    /**
     * Create issue resolution context for file reprocessing
     */
    public static IssueResolutionContext forFileReprocessing(String caseId, String targetDocumentId) {
        IssueResolutionContext context = new IssueResolutionContext();
        context.setCaseId(caseId);
        context.setDocumentId(targetDocumentId);
        context.setResolutionMethod(ResolutionMethod.FILE_PROCESSING);
        context.setTargetDocumentId(targetDocumentId);
        context.setRequiresTypeConsistencyCheck(true);
        return context;
    }

    // ========== Helper Methods ==========

    /**
     * Check if this context has a target document for resolution
     */
    public boolean hasTargetDocument() {
        return targetDocumentId != null && !targetDocumentId.trim().isEmpty();
    }

    /**
     * Check if this is a field correction resolution
     */
    public boolean isFieldCorrection() {
        return resolutionMethod == ResolutionMethod.FIELD_CORRECTION;
    }

    /**
     * Check if this is a file reprocessing resolution
     */
    public boolean isFileReprocessing() {
        return resolutionMethod == ResolutionMethod.FILE_PROCESSING;
    }

    /**
     * Add a field correction
     */
    public void addFieldCorrection(String fieldPath, Object value) {
        this.fieldCorrections.put(fieldPath, value);
    }

    /**
     * Add resolution metadata
     */
    public void addResolutionMetadata(String key, Object value) {
        this.resolutionMetadata.put(key, value);
    }

    /**
     * Get the category that should be validated after resolution Based on target document
     * type
     */
    public String getValidationCategory() {
        if (targetDocument != null && targetDocument.getDocumentType() != null) {
            return targetDocument.getDocumentType().getValidationCategory().name();
        }
        return null;
    }

}