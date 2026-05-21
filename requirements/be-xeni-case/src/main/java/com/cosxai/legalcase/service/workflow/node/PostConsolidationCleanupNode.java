package com.cosxai.legalcase.service.workflow.node;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.dto.ProfileConsolidationResult;
import com.cosxai.legalcase.util.JsonParsingUtils;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Post-consolidation cleanup node that safely deactivates old document versions after
 * successful profile consolidation.
 *
 * EXECUTION ORDER: 5 (after ProfileConsolidationNode)
 *
 * BUSINESS LOGIC: - Only runs AFTER successful profile consolidation - Deactivates old
 * versions of documents only when their data has been safely merged - Preserves
 * DocumentType.OTHER documents (always active) - Provides data safety by ensuring
 * consolidation success before cleanup
 *
 * KEY IMPROVEMENTS OVER PRE-VALIDATION DEDUPLICATION: 1. Data Safety: Old documents
 * remain active until consolidation succeeds 2. Error Recovery: If consolidation fails,
 * all documents remain available 3. Logical Flow: Deactivate only after data is safely
 * merged into profile 4. Audit Trail: Clear tracking of superseded documents
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Transactional
public class PostConsolidationCleanupNode extends AbstractWorkflowNode {

    private final EntityManager entityManager;

    @Override
    public void process(DocumentContext context) {
        // Check if consolidation was successful
        if (!isConsolidationSuccessful(context)) {
            log.info("Skipping post-consolidation cleanup - consolidation not successful or not performed");
            return;
        }

        // Use complete management template for consistency
        processWithCompleteManagement(context,
                ProcessingConfiguration.builder().eventType("POST_CONSOLIDATION_CLEANUP").build());
    }

    @Override
    protected void doProcess(DocumentContext context) {
        String caseId = context.getCaseId();
        log.info("Starting post-consolidation cleanup for case: {}", caseId);

        // Perform safe deduplication
        performBatchCleanup(context, caseId);
    }

    @Override
    public boolean canHandle(DocumentContext context) {
        // Only handle if consolidation has been performed
        return context.getCaseId() != null && isConsolidationSuccessful(context);
    }

    @Override
    public int getOrder() {
        return 6; // After ProfileConsolidationNode (order 5)
    }

    /**
     * Check if consolidation was successful by examining metadata
     */
    private boolean isConsolidationSuccessful(DocumentContext context) {
        // Check for consolidation result in metadata
        ProfileConsolidationResult result = (ProfileConsolidationResult) getMetadata(context, "consolidation_result",
                ProfileConsolidationResult.class, null);

        if (result != null && result.isSuccess()) {
            return true;
        }

        // Alternative check: completion metadata
        Boolean completed = (Boolean) getMetadata(context, "completion_success", Boolean.class, false);
        String processingScope = (String) getMetadata(context, "processing_scope", String.class, null);

        return completed && "profile_consolidation".equals(processingScope);
    }

    /**
     * Perform cleanup for batch processing
     */
    private void performBatchCleanup(DocumentContext context, String caseId) {
        // Get successfully consolidated documents
        @SuppressWarnings("unchecked")
        List<String> batchDocumentIds = (List<String>) getMetadata(context, "batch_document_ids_for_status_update",
                List.class, null);

        if (batchDocumentIds == null || batchDocumentIds.isEmpty()) {
            log.warn("No batch document IDs found for cleanup");
            return;
        }

        // Fetch all documents in the batch
        List<CaseDocument> batchDocuments = caseDocumentRepository.findAllById(batchDocumentIds);

        // Only process COMPLETED documents (successfully consolidated)
        List<CaseDocument> completedDocuments = batchDocuments.stream()
            .filter(doc -> doc.getStatus() == CaseDocument.DocumentStatus.COMPLETED)
            .collect(Collectors.toList());

        if (completedDocuments.isEmpty()) {
            log.info("No completed documents found for cleanup in batch");
            return;
        }

        // Group by document type
        Map<DocumentType, List<CaseDocument>> documentsByType = completedDocuments.stream()
            .filter(doc -> doc.getDocumentType() != null)
            .collect(Collectors.groupingBy(CaseDocument::getDocumentType));

        int totalDeactivated = performDeduplicationByType(context, caseId, documentsByType);

        log.info("Batch post-consolidation cleanup completed: {} documents deactivated", totalDeactivated);
    }

    /**
     * Perform deduplication for grouped documents by type
     */
    private int performDeduplicationByType(DocumentContext context, String caseId,
            Map<DocumentType, List<CaseDocument>> documentsByType) {

        int totalDeactivated = 0;
        Map<String, Integer> deactivationByType = new HashMap<>();

        for (Map.Entry<DocumentType, List<CaseDocument>> entry : documentsByType.entrySet()) {
            DocumentType type = entry.getKey();
            List<CaseDocument> documents = entry.getValue();

            // Skip OTHER type documents
            if (type == DocumentType.ADDITIONAL_DOCUMENT) {
                log.debug("Preserving all {} OTHER type documents as active", documents.size());
                continue;
            }

            // Find the newest document
            CaseDocument newestDocument = documents.stream()
                .max(Comparator.comparing(CaseDocument::getCreatedAt))
                .orElse(null);

            if (newestDocument != null) {
                // Deactivate all older documents of this type in the entire case
                int typeDeactivated = deactivateOldDocumentsOfType(caseId, type, newestDocument.getId());
                totalDeactivated += typeDeactivated;
                deactivationByType.put(type.name(), typeDeactivated);

                log.debug("Deactivated {} old documents of type {}, keeping {} as active", typeDeactivated, type,
                        newestDocument.getId());
            }
        }

        // Store cleanup metadata
        setMetadata(context, Map.of("cleanup_performed", true, "total_documents_deactivated", totalDeactivated,
                "deactivation_by_type", deactivationByType, "cleanup_type", "batch"));

        return totalDeactivated;
    }

    /**
     * Deactivate old documents of a specific type, keeping only the specified active
     * document
     */
    private int deactivateOldDocumentsOfType(String caseId, DocumentType documentType, String activeDocumentId) {
        try {
            // Force flush before update
            entityManager.flush();

            // Get all documents of this type in the case
            List<CaseDocument> allDocumentsOfType = caseDocumentRepository.findByCaseIdAndDocumentType(caseId,
                    documentType);

            int deactivatedCount = 0;
            LocalDateTime now = LocalDateTime.now();

            for (CaseDocument doc : allDocumentsOfType) {
                if (doc.getId().equals(activeDocumentId) || !doc.getIsActive()) {
                    continue;
                }

                // Deactivate the document
                boolean hasOCRed = !JsonParsingUtils.isExtractedDataEmpty(doc.getMetadataJson());
                if (hasOCRed) {
                    doc.setStatus(CaseDocument.DocumentStatus.OCR_COMPLETED);
                }
                else {
                    doc.setStatus(CaseDocument.DocumentStatus.SUBMITTED);
                }
                doc.setIsActive(false);
                doc.setUpdatedAt(now);

                // Add descriptive reason
                String description = doc.getDescription();
                if (description == null) {
                    description = "";
                }
                if (!description.contains("Superseded")) {
                    doc.setDescription(description + " (Superseded after successful consolidation)");
                }

                caseDocumentRepository.save(doc);
                deactivatedCount++;

                log.debug("Deactivated document {} of type {} - superseded by {}", doc.getId(), documentType,
                        activeDocumentId);
            }

            // Force flush after updates
            entityManager.flush();

            if (deactivatedCount > 0) {
                log.info("Deactivated {} documents of type {} in case {}, active document: {}", deactivatedCount,
                        documentType, caseId, activeDocumentId);
            }

            return deactivatedCount;

        }
        catch (Exception e) {
            log.error("Failed to deactivate old documents of type {} in case {}: {}", documentType, caseId,
                    e.getMessage(), e);
            // Let exception propagate to maintain transaction integrity
            throw new RuntimeException("Failed to perform post-consolidation cleanup", e);
        }
    }

    /**
     * Get current document status for logging
     */
    protected CaseDocument.DocumentStatus getCurrentDocumentStatus(String documentId) {
        if (documentId == null) {
            return null;
        }

        return caseDocumentRepository.findById(documentId).map(CaseDocument::getStatus).orElse(null);
    }

}