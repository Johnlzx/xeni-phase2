package com.cosxai.legalcase.dto.preclassify;

import com.cosxai.legalcase.domain.DocumentType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Result of pre-classification analysis. Contains grouped documents with classification
 * suggestions, merge recommendations, and any unclassified documents.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreClassifyResult {

    /**
     * Groups of documents classified by type with merge suggestions
     */
    private List<DocumentGroupSuggestion> groups;

    /**
     * Documents that could not be classified
     */
    private List<UnclassifiedDocument> unclassified;

    /**
     * Total number of documents analyzed
     */
    private int totalDocuments;

    /**
     * Number of documents successfully classified
     */
    private int classifiedCount;

    /**
     * Number of documents that could not be classified
     */
    private int unclassifiedCount;

    /**
     * A suggested group of documents with the same type
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DocumentGroupSuggestion {

        /**
         * Suggested display name for the group (e.g., "Bank Statements")
         */
        private String suggestedGroupName;

        /**
         * Suggested document type for the group
         */
        private DocumentType suggestedType;

        /**
         * Classification confidence (0.0 - 1.0)
         */
        private Double confidence;

        /**
         * AI reasoning for the classification
         */
        private String reasoning;

        /**
         * Whether AI recommends merging documents in this group
         */
        private Boolean mergeRecommended;

        /**
         * AI reasoning for merge recommendation
         */
        private String mergeReasoning;

        /**
         * Whether this group contains evidence-only documents
         */
        private Boolean isEvidenceOnly;

        /**
         * Documents in this group with suggested merge order
         */
        private List<DocumentOrderSuggestion> documents;

    }

    /**
     * A document with its suggested position in merge order
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DocumentOrderSuggestion {

        /**
         * Document ID
         */
        private String documentId;

        /**
         * Original filename
         */
        private String filename;

        /**
         * Suggested position in merge order (1-based)
         */
        private Integer position;

        /**
         * Reasoning for this position (e.g., "January 2025 statement")
         */
        private String reasoning;

        /**
         * Extracted date from document content (e.g., "2025-01")
         */
        private String extractedDate;

    }

    /**
     * A document that could not be classified
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UnclassifiedDocument {

        /**
         * Document ID
         */
        private String documentId;

        /**
         * Original filename
         */
        private String filename;

        /**
         * Reason why classification failed
         */
        private String reason;

    }

}
