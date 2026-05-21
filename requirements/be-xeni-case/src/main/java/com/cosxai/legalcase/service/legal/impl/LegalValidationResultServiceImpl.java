package com.cosxai.legalcase.service.legal.impl;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.LegalValidationResult;
import com.cosxai.legalcase.repository.LegalValidationResultRepository;
import com.cosxai.legalcase.service.legal.LegalValidationResultService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.List;

/**
 * Implementation of LegalValidationResultService with proper transaction management This
 * service handles short-lived database transactions for validation result operations
 * Separated from validation engine to avoid long-running transactions during LLM calls
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LegalValidationResultServiceImpl implements LegalValidationResultService {

    private final LegalValidationResultRepository validationResultRepository;

    /**
     * Save validation results with cleanup in a short transaction This method is
     * separated from the main validation logic to avoid long-running transactions when
     * calling LLM services
     */
    @Override
    @Transactional
    public void saveValidationResultsWithCleanup(List<LegalValidationResult> results, CaseDocument document,
            LegalCase legalCase, DocumentType documentType) {

        // Find validation results associated with this document type category
        // Since validation results are Profile-scoped, we need to clean based on the
        // document type's validation category
        var validationCategory = documentType.getValidationCategory();

        // Mark previous validation results as non-current for this category, excluding
        // current document
        // This ensures that when re-uploading documents, old validation results are
        // properly cleared
        // but the newly generated ones for the same document are preserved
        int cleanedCount = validationResultRepository.markAsNonCurrentForCategoryByDocumentId(validationCategory,
                legalCase.getProfileId(), document.getId());
        log.info(
                "Cleaned {} validation results for document type {} (category: {}) in profile: {}, excluding current document: {}",
                cleanedCount, documentType, validationCategory, legalCase.getProfileId(), document.getId());

        // Save new validation results
        if (!CollectionUtils.isEmpty(results)) {
            List<LegalValidationResult> savedResults = validationResultRepository.saveAll(results);
            log.debug("Persisted {} validation results in transaction", savedResults.size());
        }
    }

    /**
     * Clean validation results for a specific document only (document-scoped cleanup)
     * HOTFIX: This method only cleans the validation results for the specific document,
     * which is appropriate for OTHER type documents that should have independent
     * validation results
     */
    @Override
    @Transactional
    public void cleanValidationResultsForDocument(CaseDocument document) {
        try {
            int cleanedCount = validationResultRepository.markAsNonCurrentForDocument(document.getId());
            log.info("Cleaned {} validation results for document: {} (document-scoped cleanup)", cleanedCount,
                    document.getId());
        }
        catch (Exception e) {
            log.error("Failed to clean validation results for document {}: {}", document.getId(), e.getMessage(), e);
            throw e;
        }
    }

    /**
     * Clean and save validation results for a specific document (document-scoped
     * operation) This method cleans old results for the document and saves new validation
     * results Suitable for OTHER type documents to avoid affecting other documents of the
     * same type HOTFIX: Added to properly save validation failures for OTHER document
     * types
     */
    @Override
    @Transactional
    public void cleanAndSaveValidationResultsForDocument(List<LegalValidationResult> results, CaseDocument document) {
        try {
            // First clean old validation results for this specific document
            int cleanedCount = validationResultRepository.markAsNonCurrentForDocument(document.getId());
            log.info("Cleaned {} validation results for document: {} (document-scoped cleanup)", cleanedCount,
                    document.getId());

            // Save new validation results
            if (!CollectionUtils.isEmpty(results)) {
                List<LegalValidationResult> savedResults = validationResultRepository.saveAll(results);
                log.debug("Saved {} new validation results for document: {}", savedResults.size(), document.getId());
            }
        }
        catch (Exception e) {
            log.error("Failed to clean and save validation results for document {}: {}", document.getId(),
                    e.getMessage(), e);
            throw e;
        }
    }

}
