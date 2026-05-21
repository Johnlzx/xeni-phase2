package com.cosxai.legalcase.util;

import com.cosxai.legalcase.domain.DocumentSegment;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.PageClassification;
import com.cosxai.legalcase.schema.SchemaMatchResult;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Utility for converting page classifications into DocumentSegments.
 *
 * Each page is treated as its own independent segment to ensure no pages are missed
 * during OCR analysis. This approach guarantees that every page is processed
 * individually, avoiding potential data loss when documents contain multiple pages with
 * similar types.
 *
 * The results from individual page segments are merged later in TypedOcrProcessingNode
 * using DeepUnionMergeUtils.
 */
@Slf4j
public final class SegmentMerger {

    private SegmentMerger() {
        // Utility class
    }

    /**
     * Convert page-level classifications into individual page segments.
     *
     * IMPORTANT: Each page is now treated as its own segment to ensure no pages are
     * missed during OCR analysis. Pages are NO LONGER merged by documentType to avoid
     * potential data loss when processing multi-page documents.
     * @param pageClassifications List of per-page classification results
     * @return List of single-page segments, sorted by page index
     */
    public static List<DocumentSegment> mergeIntoSegments(List<PageClassification> pageClassifications) {
        if (pageClassifications == null || pageClassifications.isEmpty()) {
            return List.of();
        }

        // Sort by page index
        List<PageClassification> sorted = pageClassifications.stream()
            .sorted(Comparator.comparingInt(PageClassification::pageIndex))
            .toList();

        // Create one segment per page - no merging to ensure all pages are processed
        List<DocumentSegment> segments = sorted.stream().map(SegmentMerger::createSinglePageSegment).toList();

        log.info("Created {} single-page segments from {} page classifications: {}", segments.size(),
                pageClassifications.size(),
                segments.stream()
                    .map(s -> String.format("%s[page=%d]", s.getDocumentType(), s.getFirstPageIndex()))
                    .collect(Collectors.joining(", ")));

        return segments;
    }

    /**
     * Create a single-page segment from a PageClassification.
     */
    private static DocumentSegment createSinglePageSegment(PageClassification page) {
        List<Integer> pageIndices = new ArrayList<>();
        pageIndices.add(page.pageIndex());

        return DocumentSegment.builder()
            .pageIndices(pageIndices)
            .documentType(page.documentType())
            .confidence(page.confidence())
            .reasoning(page.reasoning())
            .matchedSchemas(page.matchedSchemas() != null ? new ArrayList<>(page.matchedSchemas()) : new ArrayList<>())
            .build();
    }

    /**
     * Create a single segment covering all pages (legacy compatibility). Used when
     * classification returns document-level result instead of page-level.
     */
    public static DocumentSegment createSingleSegment(int totalPages, DocumentType type, double confidence,
            String reasoning, List<SchemaMatchResult> matchedSchemas) {
        List<Integer> allPages = new ArrayList<>();
        for (int i = 0; i < totalPages; i++) {
            allPages.add(i);
        }

        return DocumentSegment.builder()
            .pageIndices(allPages)
            .documentType(type)
            .confidence(confidence)
            .reasoning(reasoning)
            .matchedSchemas(matchedSchemas != null ? matchedSchemas : List.of())
            .build();
    }

}
