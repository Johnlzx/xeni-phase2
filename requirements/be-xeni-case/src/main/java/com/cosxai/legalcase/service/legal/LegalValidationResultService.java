package com.cosxai.legalcase.service.legal;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.LegalValidationResult;

import java.util.List;

/**
 * Service for managing legal validation results with proper transaction boundaries
 * Separated from LegalValidationEngine to avoid long-running transactions during LLM
 * calls
 */
public interface LegalValidationResultService {

    /**
     * Save validation results with cleanup in a short transaction This method handles
     * both cleanup of old results and saving of new results in a single transaction to
     * ensure consistency
     */
    void saveValidationResultsWithCleanup(List<LegalValidationResult> results, CaseDocument document,
            LegalCase legalCase, DocumentType documentType);

    /**
     * Clean validation results for a specific document only (not affecting other
     * documents) This method is suitable for OTHER type documents where each document
     * should have independent validation results HOTFIX: Added to properly handle OTHER
     * document type validation result cleanup
     */
    void cleanValidationResultsForDocument(CaseDocument document);

    /**
     * Clean and save validation results for a specific document (document-scoped
     * operation) This method cleans old results for the document and saves new validation
     * results Suitable for OTHER type documents to avoid affecting other documents of the
     * same type HOTFIX: Added to properly save validation failures for OTHER document
     * types
     */
    void cleanAndSaveValidationResultsForDocument(List<LegalValidationResult> results, CaseDocument document);

}