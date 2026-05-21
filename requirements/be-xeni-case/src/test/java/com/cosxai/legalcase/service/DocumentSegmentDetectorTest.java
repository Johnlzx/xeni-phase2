package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.dto.preclassify.PageClassificationResult;
import com.cosxai.legalcase.dto.preclassify.PageSegment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentSegmentDetectorTest {

    private DocumentSegmentDetector segmentDetector;

    private static final String DOC_ID = "doc-123";

    @BeforeEach
    void setUp() {
        segmentDetector = new DocumentSegmentDetector();
    }

    @Nested
    @DisplayName("detectSegments")
    class DetectSegmentsTests {

        @Test
        @DisplayName("should return empty list for null input")
        void shouldReturnEmptyForNullInput() {
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, null);
            assertThat(segments).isEmpty();
        }

        @Test
        @DisplayName("should return empty list for empty input")
        void shouldReturnEmptyForEmptyInput() {
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, List.of());
            assertThat(segments).isEmpty();
        }

        @Test
        @DisplayName("should create single segment for same-type pages")
        void shouldCreateSingleSegmentForSameTypePages() {
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.9),
                    createResult("p2", 1, DocumentType.PASSPORT, 0.85),
                    createResult("p3", 2, DocumentType.PASSPORT, 0.92));

            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            assertThat(segments).hasSize(1);
            PageSegment segment = segments.get(0);
            assertThat(segment.getDocumentType()).isEqualTo(DocumentType.PASSPORT);
            assertThat(segment.getPageIds()).containsExactly("p1", "p2", "p3");
            assertThat(segment.getPageIndices()).containsExactly(0, 1, 2);
            assertThat(segment.getAverageConfidence()).isCloseTo(0.89, org.assertj.core.data.Offset.offset(0.01));
        }

        @Test
        @DisplayName("should split on document type change")
        void shouldSplitOnDocumentTypeChange() {
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.9),
                    createResult("p2", 1, DocumentType.PASSPORT, 0.85),
                    createResult("p3", 2, DocumentType.BANK_STATEMENT, 0.88),
                    createResult("p4", 3, DocumentType.BANK_STATEMENT, 0.9));

            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            assertThat(segments).hasSize(2);

            // First segment: Passport
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.PASSPORT);
            assertThat(segments.get(0).getPageIds()).containsExactly("p1", "p2");

            // Second segment: Bank Statement
            assertThat(segments.get(1).getDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
            assertThat(segments.get(1).getPageIds()).containsExactly("p3", "p4");
        }

        @Test
        @DisplayName("should split on document boundary flag")
        void shouldSplitOnDocumentBoundary() {
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.9, false),
                    createResult("p2", 1, DocumentType.PASSPORT, 0.85, false),
                    createResult("p3", 2, DocumentType.PASSPORT, 0.88, true), // Boundary!
                    createResult("p4", 3, DocumentType.PASSPORT, 0.9, false));

            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            assertThat(segments).hasSize(2);

            // First segment: pages 0-1
            assertThat(segments.get(0).getPageIds()).containsExactly("p1", "p2");

            // Second segment: pages 2-3 (starting at boundary)
            assertThat(segments.get(1).getPageIds()).containsExactly("p3", "p4");
        }

        @Test
        @DisplayName("should never merge OTHER pages")
        void shouldNeverMergeOtherPages() {
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.ADDITIONAL_DOCUMENT, 0.3),
                    createResult("p2", 1, DocumentType.ADDITIONAL_DOCUMENT, 0.4),
                    createResult("p3", 2, DocumentType.ADDITIONAL_DOCUMENT, 0.35));

            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Each OTHER page becomes its own segment
            assertThat(segments).hasSize(3);
            for (int i = 0; i < 3; i++) {
                assertThat(segments.get(i).getDocumentType()).isEqualTo(DocumentType.ADDITIONAL_DOCUMENT);
                assertThat(segments.get(i).getPageCount()).isEqualTo(1);
            }
        }

        @Test
        @DisplayName("should handle complex multi-type PDF")
        void shouldHandleComplexMultiTypePdf() {
            // Simulate: Passport (2 pages) + Bank Statements (4 pages) + Another Passport
            // (2 pages)
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.95),
                    createResult("p2", 1, DocumentType.PASSPORT, 0.93),
                    createResult("p3", 2, DocumentType.BANK_STATEMENT, 0.88),
                    createResult("p4", 3, DocumentType.BANK_STATEMENT, 0.9),
                    createResult("p5", 4, DocumentType.BANK_STATEMENT, 0.87),
                    createResult("p6", 5, DocumentType.BANK_STATEMENT, 0.91),
                    createResult("p7", 6, DocumentType.PASSPORT, 0.94, true), // Marked as
                                                                              // boundary
                    createResult("p8", 7, DocumentType.PASSPORT, 0.92));

            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            assertThat(segments).hasSize(3);

            // Segment 1: First Passport
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.PASSPORT);
            assertThat(segments.get(0).getPageCount()).isEqualTo(2);
            assertThat(segments.get(0).getStartPageIndex()).isEqualTo(0);
            assertThat(segments.get(0).getEndPageIndex()).isEqualTo(1);

            // Segment 2: Bank Statements
            assertThat(segments.get(1).getDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
            assertThat(segments.get(1).getPageCount()).isEqualTo(4);

            // Segment 3: Second Passport
            assertThat(segments.get(2).getDocumentType()).isEqualTo(DocumentType.PASSPORT);
            assertThat(segments.get(2).getPageCount()).isEqualTo(2);
        }

        @Test
        @DisplayName("should preserve detected date from pages")
        void shouldPreserveDetectedDate() {
            List<PageClassificationResult> pages = List.of(
                    createResultWithDate("p1", 0, DocumentType.BANK_STATEMENT, 0.9, "2025-01"),
                    createResultWithDate("p2", 1, DocumentType.BANK_STATEMENT, 0.88, "2025-02"),
                    createResultWithDate("p3", 2, DocumentType.BANK_STATEMENT, 0.9, "2025-03"));

            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            assertThat(segments).hasSize(1);
            // Should use earliest date
            assertThat(segments.get(0).getDetectedDate()).isEqualTo("2025-01");
        }

    }

    @Nested
    @DisplayName("mergeAdjacentSegments")
    class MergeAdjacentSegmentsTests {

        @Test
        @DisplayName("should return input unchanged when single segment")
        void shouldReturnUnchangedWhenSingleSegment() {
            PageSegment segment = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1", "p2"))
                .pageIndices(List.of(0, 1))
                .documentType(DocumentType.PASSPORT)
                .averageConfidence(0.9)
                .build();

            List<PageSegment> result = segmentDetector.mergeAdjacentSegments(List.of(segment), 0.7);

            assertThat(result).hasSize(1);
            assertThat(result.get(0)).isEqualTo(segment);
        }

        @Test
        @DisplayName("should merge adjacent same-type high-confidence segments")
        void shouldMergeAdjacentSameTypeSegments() {
            PageSegment seg1 = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1", "p2"))
                .pageIndices(List.of(0, 1))
                .documentType(DocumentType.BANK_STATEMENT)
                .averageConfidence(0.85)
                .build();

            PageSegment seg2 = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p3", "p4"))
                .pageIndices(List.of(2, 3))
                .documentType(DocumentType.BANK_STATEMENT)
                .averageConfidence(0.9)
                .build();

            List<PageSegment> result = segmentDetector.mergeAdjacentSegments(List.of(seg1, seg2), 0.7);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getPageIds()).containsExactly("p1", "p2", "p3", "p4");
            assertThat(result.get(0).getDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
        }

        @Test
        @DisplayName("should not merge segments with different document types")
        void shouldNotMergeDifferentTypes() {
            PageSegment seg1 = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1"))
                .pageIndices(List.of(0))
                .documentType(DocumentType.PASSPORT)
                .averageConfidence(0.9)
                .build();

            PageSegment seg2 = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p2"))
                .pageIndices(List.of(1))
                .documentType(DocumentType.BANK_STATEMENT)
                .averageConfidence(0.9)
                .build();

            List<PageSegment> result = segmentDetector.mergeAdjacentSegments(List.of(seg1, seg2), 0.7);

            assertThat(result).hasSize(2);
        }

        @Test
        @DisplayName("should not merge OTHER segments")
        void shouldNotMergeOtherSegments() {
            PageSegment seg1 = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1"))
                .pageIndices(List.of(0))
                .documentType(DocumentType.ADDITIONAL_DOCUMENT)
                .averageConfidence(0.9)
                .build();

            PageSegment seg2 = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p2"))
                .pageIndices(List.of(1))
                .documentType(DocumentType.ADDITIONAL_DOCUMENT)
                .averageConfidence(0.9)
                .build();

            List<PageSegment> result = segmentDetector.mergeAdjacentSegments(List.of(seg1, seg2), 0.7);

            assertThat(result).hasSize(2);
        }

        @Test
        @DisplayName("should not merge low-confidence segments")
        void shouldNotMergeLowConfidenceSegments() {
            PageSegment seg1 = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1"))
                .pageIndices(List.of(0))
                .documentType(DocumentType.BANK_STATEMENT)
                .averageConfidence(0.5) // Below threshold
                .build();

            PageSegment seg2 = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p2"))
                .pageIndices(List.of(1))
                .documentType(DocumentType.BANK_STATEMENT)
                .averageConfidence(0.9)
                .build();

            List<PageSegment> result = segmentDetector.mergeAdjacentSegments(List.of(seg1, seg2), 0.7);

            assertThat(result).hasSize(2);
        }

    }

    // Helper methods

    private PageClassificationResult createResult(String pageId, int pageIndex, DocumentType type, double confidence) {
        return createResult(pageId, pageIndex, type, confidence, false);
    }

    private PageClassificationResult createResult(String pageId, int pageIndex, DocumentType type, double confidence,
            boolean isBoundary) {
        return PageClassificationResult.builder()
            .pageId(pageId)
            .pageIndex(pageIndex)
            .documentType(type)
            .confidence(confidence)
            .isDocumentBoundary(isBoundary)
            .reasoning("Test classification")
            .build();
    }

    private PageClassificationResult createResultWithDate(String pageId, int pageIndex, DocumentType type,
            double confidence, String date) {
        return PageClassificationResult.builder()
            .pageId(pageId)
            .pageIndex(pageIndex)
            .documentType(type)
            .confidence(confidence)
            .isDocumentBoundary(false)
            .detectedDate(date)
            .reasoning("Test classification")
            .build();
    }

}
