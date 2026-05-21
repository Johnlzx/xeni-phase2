package com.cosxai.legalcase.schema;

/**
 * Result of LLM-based schema matching for a document. Returned when document
 * classification triggers schema hint matching.
 *
 * @param schemaId The matched schema identifier (e.g., "partnerOutsideUK/Family")
 * @param confidence Confidence score (0.0 - 1.0) for this match
 * @param reason Brief explanation of why this schema was matched
 */
public record SchemaMatchResult(String schemaId, double confidence, String reason) {
    /**
     * Create a match result with validation.
     */
    public SchemaMatchResult {
        if (schemaId == null || schemaId.isBlank()) {
            throw new IllegalArgumentException("schemaId cannot be null or blank");
        }
        if (confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be between 0.0 and 1.0");
        }
        if (reason == null) {
            reason = "";
        }
    }

    /**
     * Check if this match meets the minimum confidence threshold.
     */
    public boolean meetsThreshold(double threshold) {
        return confidence >= threshold;
    }
}
