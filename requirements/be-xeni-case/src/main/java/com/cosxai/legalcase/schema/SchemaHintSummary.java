package com.cosxai.legalcase.schema;

/**
 * Summary of schema hint information for LLM-based schema matching. Used when document
 * type is OTHER or classification confidence is low.
 *
 * @param schemaId Unique identifier for the schema (e.g., "partnerOutsideUK/Family")
 * @param title Human-readable title (e.g., "Family Information Schema")
 * @param hint The x-llmHint content describing what documents this schema matches
 */
public record SchemaHintSummary(String schemaId, String title, String hint) {
    /**
     * Create a summary with validation.
     */
    public SchemaHintSummary {
        if (schemaId == null || schemaId.isBlank()) {
            throw new IllegalArgumentException("schemaId cannot be null or blank");
        }
        if (hint == null) {
            hint = "";
        }
    }
}
