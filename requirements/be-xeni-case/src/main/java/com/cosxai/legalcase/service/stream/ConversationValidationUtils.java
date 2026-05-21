package com.cosxai.legalcase.service.stream;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.CaseStatus;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.CaseService;
import lombok.extern.slf4j.Slf4j;

import static com.cosxai.legalcase.service.stream.ConversationConstants.ERROR_DOCUMENT_IDS_REQUIRED;
import static com.cosxai.legalcase.service.stream.ConversationConstants.ERROR_WORKFLOW_ID_REQUIRED;

/**
 * Validation utilities for conversation controller
 */
@Slf4j
public final class ConversationValidationUtils {

    private ConversationValidationUtils() {
        // Utility class
    }

    /**
     * Custom exception for case processing validation
     */
    public static class CaseProcessingException extends RuntimeException {

        public CaseProcessingException(String message) {
            super(message);
        }

        public CaseProcessingException(String message, Throwable cause) {
            super(message, cause);
        }

    }

    /**
     * Custom exception for validation failures
     */
    public static class ValidationException extends RuntimeException {

        public ValidationException(String message) {
            super(message);
        }

    }

    /**
     * Validate case is not in processing state
     */
    public static void validateCaseNotInProcessing(String caseId, CaseService caseService) {
        try {
            LegalCase legalCase = caseService.findLegalCaseById(caseId);
            if (legalCase.getDocStatus().isProcessing()) {
                String statusMessage = legalCase.getDocStatus() == CaseDocumentationStatus.CLASSIFYING
                        ? "Cannot process messages while documents are being classified. Please wait for classification to complete."
                        : "Cannot process messages while documents are being processed. Please wait for document processing to complete.";
                throw new CaseProcessingException(statusMessage);
            }
        }
        catch (CaseProcessingException e) {
            throw e; // Re-throw validation errors
        }
        catch (Exception e) {
            log.error("Error validating case processing status: {}", caseId, e);
            throw new CaseProcessingException("Failed to validate case processing status", e);
        }
    }

    /**
     * Validate case is not in document processing state (DOCUMENTATION_IN_PROGRESS only).
     * Allows PRE_CLASSIFY to run concurrently with other PRE_CLASSIFY operations during
     * CLASSIFYING state.
     */
    public static void validateCaseNotInDocumentProcessing(String caseId, CaseService caseService) {
        try {
            LegalCase legalCase = caseService.findLegalCaseById(caseId);
            CaseDocumentationStatus storedStatus = legalCase.getDocStatus();
            CaseDocumentationStatus computedStatus = caseService.computeDocStatusFromGroups(caseId);
            CaseDocumentationStatus effectiveStatus = computedStatus != null ? computedStatus : storedStatus;

            if (storedStatus == CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS
                    && effectiveStatus != CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS) {
                log.warn("Case {} has stale docStatus during PRE_CLASSIFY validation: stored={}, computed={}", caseId,
                        storedStatus, effectiveStatus);
                caseService.updateCaseStatus(caseId, effectiveStatus);
            }

            if (effectiveStatus == CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS
                    && legalCase.getStatus() == CaseStatus.READY_TO_FILL) {
                throw new CaseProcessingException(
                        "Cannot classify documents while document processing is in progress. Please wait for processing to complete.");
            }
        }
        catch (CaseProcessingException e) {
            throw e; // Re-throw validation errors
        }
        catch (Exception e) {
            log.error("Error validating case document processing status: {}", caseId, e);
            throw new CaseProcessingException("Failed to validate case processing status", e);
        }
    }

    /**
     * Validate case status for processing
     */
    public static void validateCaseStatusForProcessing(String caseId, CaseService caseService) {
        try {
            LegalCase legalCase = caseService.findLegalCaseById(caseId);
            if (legalCase.getDocStatus().isProcessing()) {
                String statusMessage = legalCase.getDocStatus() == CaseDocumentationStatus.CLASSIFYING
                        ? "Case is currently classifying documents. Please wait for classification to complete."
                        : "Case is currently processing documents. Please wait for current processing to complete.";
                throw new CaseProcessingException(statusMessage);
            }
        }
        catch (CaseProcessingException e) {
            throw e; // Re-throw validation errors
        }
        catch (Exception e) {
            log.error("Error validating case status for processing: {}", caseId, e);
            throw new CaseProcessingException("Failed to validate case processing status", e);
        }
    }

    /**
     * Validate auto-fill request
     */
    public static void validateAutoFillRequest(StreamConversationRequest request) {
        if (request.getWorkflowId() == null || request.getWorkflowId().trim().isEmpty()) {
            throw new ValidationException(ERROR_WORKFLOW_ID_REQUIRED);
        }
    }

    /**
     * Validate file processing request
     */
    public static void validateFileProcessingRequest(StreamConversationRequest request) {
        if (request.getDocumentIds() == null || request.getDocumentIds().isEmpty()) {
            throw new ValidationException(ERROR_DOCUMENT_IDS_REQUIRED);
        }
    }

}
