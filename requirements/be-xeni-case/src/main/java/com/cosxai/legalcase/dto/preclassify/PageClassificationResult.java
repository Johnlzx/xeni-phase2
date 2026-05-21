package com.cosxai.legalcase.dto.preclassify;

import com.cosxai.legalcase.domain.DocumentType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Result of page-level classification from AI analysis. Each page in a document is
 * classified independently to support multi-type PDF splitting (e.g., passport + bank
 * statement in one PDF).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageClassificationResult {

    /**
     * Page ID from DocumentPage entity
     */
    private String pageId;

    /**
     * 0-indexed position in the source document
     */
    private int pageIndex;

    /**
     * Detected document type for this page
     */
    private DocumentType documentType;

    /**
     * Classification confidence (0.0 - 1.0)
     */
    private double confidence;

    /**
     * AI reasoning for the classification decision
     */
    private String reasoning;

    /**
     * Whether this page represents a document boundary. True when AI detects this page
     * begins a new document within a multi-document PDF.
     */
    private boolean isDocumentBoundary;

    /**
     * Detected date/period from page content. Format examples: "2025-01", "January 2025",
     * "2025-01-15"
     */
    private String detectedDate;

    /**
     * Brief summary for LLM-based sorting. Example: "Barclays Bank Statement, January
     * 2025, page 1 of 3"
     */
    private String briefSummary;

    /**
     * Person identity extracted from IDENTITY category documents. Used for grouping
     * documents by person to ensure different persons' identity documents are not mixed
     * in the same DocumentGroup. Only populated for DocumentCategory.IDENTITY documents.
     */
    private PersonIdentity personIdentity;

    /**
     * Financial metadata extracted from BANK_STATEMENT documents. Contains:
     * account_holder_name, account_number, bank_name. Used for fine-grained grouping of
     * bank statements. Only populated for bank statement document type.
     */
    private Map<String, String> financialMetadata;

    /**
     * Employment metadata extracted from PAYSLIP documents. Contains: employer_name,
     * employee_name. Used for fine-grained grouping of payslips. Only populated for
     * payslip document type.
     */
    private Map<String, String> employmentMetadata;

    /**
     * Role of the document owner (applicant, sponsor, dependant, adviser). Determined by
     * AI analysis of file path and document content matching against Case Context profile
     * information. Valid values: "applicant", "sponsor", "dependant", "adviser", or null
     */
    private String who;

    /**
     * Check if this is a high-confidence classification (>= 0.7).
     */
    public boolean isHighConfidence() {
        return confidence >= 0.7;
    }

    /**
     * Check if this page could not be classified reliably.
     */
    public boolean isUnclassified() {
        return documentType == DocumentType.ADDITIONAL_DOCUMENT && confidence < 0.5;
    }

}
