package com.cosxai.legalcase.service.workflow.node;

import com.cosxai.legalcase.domain.DocumentSegment;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.PageClassification;
import com.cosxai.legalcase.schema.SchemaMatchResult;
import com.cosxai.legalcase.util.SegmentMerger;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Parses classification responses from the LLM.
 *
 * Handles the unified format with document-level classification and page-level schema
 * matching.
 *
 * Converts page classifications into DocumentSegments for segment-aware OCR processing.
 */
@Slf4j
public class PageClassificationParser {

    /**
     * Result of parsing a classification response.
     */
    public record ParseResult(boolean multiDocumentDetected, List<DocumentSegment> segments,
            DocumentType primaryDocumentType, double primaryConfidence, String primaryReasoning,
            List<SchemaMatchResult> matchedSchemas) {
        /**
         * Check if this is a multi-segment result.
         */
        public boolean isMultiSegment() {
            return segments != null && segments.size() > 1;
        }

        /**
         * Get the document type (for backward compatibility).
         */
        public DocumentType getDocumentType() {
            if (primaryDocumentType != null) {
                return primaryDocumentType;
            }
            if (segments != null && !segments.isEmpty()) {
                return segments.get(0).getDocumentType();
            }
            return null;
        }
    }

    /**
     * Parse classification response with document-level type and page-level schema
     * matching.
     *
     * Expected format: { "document_type": "PASSPORT", "confidence": 0.95, "reasoning":
     * "...", "total_pages": 3, "page_classifications": [ { "page_index": 0,
     * "matched_schemas": [...] }, { "page_index": 1, "matched_schemas": [...] } ] }
     * @param result The parsed JSON response from LLM
     * @param totalPages Total number of pages in the document
     * @return ParseResult with segments and metadata
     */
    @SuppressWarnings("unchecked")
    public static ParseResult parsePageLevelResponse(Map<String, Object> result, int totalPages) {
        try {
            // Parse document-level classification
            Object typeObj = result.get("document_type");
            String typeStr = typeObj != null ? typeObj.toString() : null;
            DocumentType docType = parseDocumentType(typeStr);

            Object confObj = result.get("confidence");
            double confidence = parseConfidence(confObj);

            String reasoning = result.get("reasoning") != null ? result.get("reasoning").toString() : null;

            // Parse page-level schema matching
            List<Map<String, Object>> pageClassifications = (List<Map<String, Object>>) result
                .get("page_classifications");

            if (pageClassifications == null || pageClassifications.isEmpty()) {
                log.warn("No page_classifications in response, creating single segment");
                return createSingleSegmentResult(docType, confidence, reasoning, totalPages, List.of());
            }

            // Convert to PageClassification records (all pages share the same document
            // type)
            List<PageClassification> classifications = new ArrayList<>();
            for (Map<String, Object> pageMap : pageClassifications) {
                PageClassification pc = parsePageClassification(pageMap, docType);
                if (pc != null) {
                    classifications.add(pc);
                }
            }

            if (classifications.isEmpty()) {
                log.warn("Failed to parse any page classifications");
                return createSingleSegmentResult(docType, confidence, reasoning, totalPages, List.of());
            }

            // Merge into segments based on matched_schemas
            List<DocumentSegment> segments = SegmentMerger.mergeIntoSegments(classifications);

            log.info("Parsed classification: type={}, {} pages → {} segments", docType, classifications.size(),
                    segments.size());

            return new ParseResult(false, // multi_document_detected is always false now
                    segments, docType, confidence, reasoning, collectSchemaMatches(segments));

        }
        catch (Exception e) {
            log.error("Failed to parse classification response: {}", e.getMessage(), e);
            return parseLegacyResponse(result, totalPages);
        }
    }

    /**
     * Create a single-segment result for simple cases.
     */
    private static ParseResult createSingleSegmentResult(DocumentType docType, double confidence, String reasoning,
            int totalPages, List<SchemaMatchResult> schemaMatches) {

        DocumentSegment singleSegment = SegmentMerger.createSingleSegment(totalPages, docType, confidence, reasoning,
                schemaMatches);

        return new ParseResult(false, List.of(singleSegment), docType, confidence, reasoning, schemaMatches);
    }

    /**
     * Parse a single page classification from the response. Uses the document-level
     * docType for all pages.
     */
    @SuppressWarnings("unchecked")
    private static PageClassification parsePageClassification(Map<String, Object> pageMap, DocumentType docType) {
        try {
            Object indexObj = pageMap.get("page_index");
            int pageIndex = indexObj instanceof Number ? ((Number) indexObj).intValue() : 0;

            // Use document-level confidence if not specified per-page
            Object confObj = pageMap.get("confidence");
            double confidence = confObj instanceof Number ? ((Number) confObj).doubleValue() : 0.8;

            String reasoning = (String) pageMap.get("reasoning");

            // Parse matched_schemas
            List<SchemaMatchResult> matchedSchemas = parseMatchedSchemas(pageMap);

            return new PageClassification(pageIndex, docType, confidence, reasoning, matchedSchemas);

        }
        catch (Exception e) {
            log.warn("Failed to parse page classification: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Parse matched_schemas from a page classification.
     */
    @SuppressWarnings("unchecked")
    private static List<SchemaMatchResult> parseMatchedSchemas(Map<String, Object> pageMap) {
        List<Map<String, Object>> matchedSchemas = (List<Map<String, Object>>) pageMap.get("matched_schemas");

        if (matchedSchemas == null || matchedSchemas.isEmpty()) {
            return List.of();
        }

        List<SchemaMatchResult> results = new ArrayList<>();
        for (Map<String, Object> match : matchedSchemas) {
            String schemaId = (String) match.get("schema_id");
            if (schemaId == null || schemaId.isBlank())
                continue;

            Object confObj = match.get("confidence");
            double conf = confObj instanceof Number ? ((Number) confObj).doubleValue() : 0.5;

            String reason = (String) match.get("reason");

            if (conf >= 0.5) {
                results.add(new SchemaMatchResult(schemaId, conf, reason != null ? reason : ""));
            }
        }
        return results;
    }

    /**
     * Parse legacy document-level classification response. Creates a single segment
     * covering all pages.
     */
    @SuppressWarnings("unchecked")
    public static ParseResult parseLegacyResponse(Map<String, Object> result, int totalPages) {
        // Support two shapes: { document_classification: {...} } or top-level fields
        Map<String, Object> cls = (Map<String, Object>) result.get("document_classification");
        String type = null;
        double confidence = 0.0;
        String reasoning = null;

        if (cls != null) {
            Object t = cls.get("document_type");
            Object c = cls.get("confidence");
            Object r = cls.get("classification_reasoning");
            type = t != null ? t.toString() : null;
            confidence = parseConfidence(c);
            reasoning = r != null ? r.toString() : null;
        }
        else {
            Object t = result.get("document_type");
            Object c = result.get("confidence");
            Object r = result.get("reasoning");
            type = t != null ? t.toString() : null;
            confidence = parseConfidence(c);
            reasoning = r != null ? r.toString() : null;
        }

        DocumentType docType = parseDocumentType(type);
        List<SchemaMatchResult> schemaMatches = parseSchemaMatches(result);

        // Create single segment covering all pages
        DocumentSegment singleSegment = SegmentMerger.createSingleSegment(totalPages, docType, confidence, reasoning,
                schemaMatches);

        return new ParseResult(false, List.of(singleSegment), docType, confidence, reasoning, schemaMatches);
    }

    /**
     * Parse document type string to enum.
     */
    private static DocumentType parseDocumentType(String typeStr) {
        if (typeStr == null || typeStr.isBlank()) {
            return DocumentType.ADDITIONAL_DOCUMENT;
        }
        try {
            return DocumentType.valueOf(typeStr.toUpperCase().trim());
        }
        catch (IllegalArgumentException e) {
            log.warn("Unknown document type: {}, defaulting to OTHER", typeStr);
            return DocumentType.ADDITIONAL_DOCUMENT;
        }
    }

    /**
     * Parse confidence value from various formats.
     */
    private static double parseConfidence(Object confObj) {
        if (confObj == null)
            return 0.5;
        if (confObj instanceof Number) {
            return ((Number) confObj).doubleValue();
        }
        try {
            String str = confObj.toString().replace("%", "").trim();
            double val = Double.parseDouble(str);
            return val > 1 ? val / 100.0 : val;
        }
        catch (Exception e) {
            return 0.5;
        }
    }

    /**
     * Parse schema matching results from legacy response format.
     */
    @SuppressWarnings("unchecked")
    private static List<SchemaMatchResult> parseSchemaMatches(Map<String, Object> result) {
        Map<String, Object> schemaMatching = (Map<String, Object>) result.get("schema_matching");
        if (schemaMatching == null) {
            return List.of();
        }

        Boolean triggered = (Boolean) schemaMatching.get("triggered");
        if (!Boolean.TRUE.equals(triggered)) {
            return List.of();
        }

        List<Map<String, Object>> matchedSchemas = (List<Map<String, Object>>) schemaMatching.get("matched_schemas");
        if (matchedSchemas == null || matchedSchemas.isEmpty()) {
            return List.of();
        }

        List<SchemaMatchResult> results = new ArrayList<>();
        for (Map<String, Object> match : matchedSchemas) {
            String schemaId = (String) match.get("schema_id");
            if (schemaId == null || schemaId.isBlank())
                continue;

            Object confObj = match.get("confidence");
            double conf = confObj instanceof Number ? ((Number) confObj).doubleValue() : 0.5;

            String reason = (String) match.get("reason");

            if (conf >= 0.5) {
                results.add(new SchemaMatchResult(schemaId, conf, reason != null ? reason : ""));
            }
        }
        return results;
    }

    /**
     * Collect all schema matches from all segments.
     */
    private static List<SchemaMatchResult> collectSchemaMatches(List<DocumentSegment> segments) {
        List<SchemaMatchResult> all = new ArrayList<>();
        for (DocumentSegment segment : segments) {
            if (segment.hasMatchedSchemas()) {
                all.addAll(segment.getMatchedSchemas());
            }
        }
        return all;
    }

}
