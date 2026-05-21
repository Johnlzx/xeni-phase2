package com.cosxai.legalcase.domain;

import com.cosxai.legalcase.schema.SchemaMatchResult;

import java.util.List;

/**
 * Classification result for a single page within a multi-page document.
 *
 * This record captures the LLM's classification decision for an individual page, which is
 * then used to group consecutive same-type pages into DocumentSegments.
 *
 * @param pageIndex Zero-based page index within the document
 * @param documentType Classified document type for this page
 * @param confidence Classification confidence (0.0 - 1.0)
 * @param reasoning Brief explanation of classification decision
 * @param matchedSchemas Schema matches when type=OTHER or confidence < 0.7
 */
public record PageClassification(int pageIndex, DocumentType documentType, double confidence, String reasoning,
        List<SchemaMatchResult> matchedSchemas) {
    /**
     * Create a simple page classification without schema matching.
     */
    public static PageClassification of(int pageIndex, DocumentType type, double confidence, String reasoning) {
        return new PageClassification(pageIndex, type, confidence, reasoning, List.of());
    }

    /**
     * Check if this page classification has matched schemas.
     */
    public boolean hasMatchedSchemas() {
        return matchedSchemas != null && !matchedSchemas.isEmpty();
    }

    /**
     * Check if schema matching should be triggered based on type or confidence.
     */
    public boolean shouldTriggerSchemaMatching() {
        return documentType == DocumentType.ADDITIONAL_DOCUMENT || confidence < 0.7;
    }
}
