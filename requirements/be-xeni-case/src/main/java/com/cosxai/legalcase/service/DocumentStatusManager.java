package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Document status manager for long-running operations Uses auto-commit mode (no explicit
 * transactions) for immediate visibility and to avoid connection pool exhaustion during
 * long-running LLM calls
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentStatusManager {

    private final CaseDocumentRepository caseDocumentRepository;

    /**
     * Update document status - uses auto-commit for immediate visibility No transaction
     * needed as only one save() operation is performed
     */
    public boolean updateStatus(String documentId, CaseDocument.DocumentStatus status) {
        return updateStatus(documentId, status, null);
    }

    /**
     * Update document status with error message - uses auto-commit for immediate
     * visibility
     */
    public boolean updateStatus(String documentId, CaseDocument.DocumentStatus status, String errorMessage) {
        if (documentId == null || status == null) {
            log.warn("Cannot update status - missing documentId or status");
            return false;
        }

        try {
            return caseDocumentRepository.findById(documentId).map(document -> {
                CaseDocument.DocumentStatus currentStatus = document.getStatus();
                document.setStatus(status);

                // Store error message if provided
                if (errorMessage != null && !errorMessage.trim().isEmpty()) {
                    updateDocumentError(document, errorMessage);
                }

                caseDocumentRepository.save(document);

                log.info("Document status updated (auto-commit): {} -> {} for document {}", currentStatus, status,
                        documentId);
                return true;
            }).orElseGet(() -> {
                log.warn("Document not found for status update: {}", documentId);
                return false;
            });

        }
        catch (Exception e) {
            log.error("Failed to update document status for document {}: {}", documentId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * Get current status - read-only transaction
     */
    public CaseDocument.DocumentStatus getCurrentStatus(String documentId) {
        return caseDocumentRepository.findById(documentId).map(CaseDocument::getStatus).orElse(null);
    }

    // ========== Convenience Methods for Common Operations ==========

    /**
     * Update document error information
     */
    private void updateDocumentError(CaseDocument document, String errorMessage) {
        try {
            // Store error in description field
            String currentDesc = document.getDescription() != null ? document.getDescription() : "";
            if (!currentDesc.contains("Error:")) {
                document.setDescription(currentDesc + " | Error: " + errorMessage);
            }
        }
        catch (Exception e) {
            log.warn("Failed to update error info: {}", e.getMessage());
        }
    }

}