package com.cosxai.legalcase.domain;

import com.cosxai.legalcase.schema.SchemaMatchResult;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a contiguous segment of pages within a document that share the same
 * classification.
 *
 * When a multi-page document contains different document types (e.g., pages 1-2 are
 * passport, pages 3-8 are bank statements), each contiguous group of same-type pages
 * forms a segment.
 *
 * This enables: - Per-segment schema resolution (each segment uses its own typed schema)
 * - Optimized chunking decisions (schema size + page count per segment) - Accurate OCR
 * extraction with document-type-specific prompts
 *
 * Example: - 15-page PDF upload - Segment 1: pages [0,1] → PASSPORT → passport_schema -
 * Segment 2: pages [2,3,4,5,6,7] → BANK_STATEMENT → bank_statement_schema - Segment 3:
 * pages [8,9,10,11,12,13,14] → EMPLOYER_LETTER → employer_letter_schema
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentSegment {

    /**
     * Zero-based page indices belonging to this segment. Must be contiguous and sorted
     * ascending.
     */
    @Builder.Default
    private List<Integer> pageIndices = new ArrayList<>();

    /**
     * Classified document type for this segment.
     */
    private DocumentType documentType;

    /**
     * Classification confidence for this segment (0.0 - 1.0).
     */
    private double confidence;

    /**
     * Reasoning provided by the classifier for this segment.
     */
    private String reasoning;

    /**
     * Matched schema IDs for this segment (when type is OTHER or confidence < 0.7).
     */
    @Builder.Default
    private List<SchemaMatchResult> matchedSchemas = new ArrayList<>();

    /**
     * Get the number of pages in this segment.
     */
    public int getPageCount() {
        return pageIndices != null ? pageIndices.size() : 0;
    }

    /**
     * Get the first page index (zero-based).
     */
    public int getFirstPageIndex() {
        return pageIndices != null && !pageIndices.isEmpty() ? pageIndices.get(0) : -1;
    }

    /**
     * Get the last page index (zero-based).
     */
    public int getLastPageIndex() {
        return pageIndices != null && !pageIndices.isEmpty() ? pageIndices.get(pageIndices.size() - 1) : -1;
    }

    /**
     * Check if this segment has matched schemas.
     */
    public boolean hasMatchedSchemas() {
        return matchedSchemas != null && !matchedSchemas.isEmpty();
    }

    /**
     * Create a single-page segment.
     */
    public static DocumentSegment singlePage(int pageIndex, DocumentType type, double confidence, String reasoning) {
        return DocumentSegment.builder()
            .pageIndices(List.of(pageIndex))
            .documentType(type)
            .confidence(confidence)
            .reasoning(reasoning)
            .build();
    }

    /**
     * Create a segment covering all pages (for single-type documents).
     */
    public static DocumentSegment allPages(int totalPages, DocumentType type, double confidence, String reasoning) {
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < totalPages; i++) {
            indices.add(i);
        }
        return DocumentSegment.builder()
            .pageIndices(indices)
            .documentType(type)
            .confidence(confidence)
            .reasoning(reasoning)
            .build();
    }

    @Override
    public String toString() {
        return String.format("DocumentSegment{pages=%s, type=%s, confidence=%.2f}", pageIndices, documentType,
                confidence);
    }

}