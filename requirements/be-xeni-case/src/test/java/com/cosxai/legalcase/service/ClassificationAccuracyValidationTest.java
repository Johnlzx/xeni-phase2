package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.dto.preclassify.PageClassificationResult;
import com.cosxai.legalcase.dto.preclassify.PageSegment;
import org.junit.jupiter.api.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Classification accuracy validation tests.
 *
 * Validates that the classification system correctly handles: 1. Multi-page PDF with same
 * document type → should classify to same group 2. Multi-type multi-page PDF → should
 * classify to correct groups 3. Multi-page DOC files (simulated as image sequences) 4.
 * Multi-sheet Excel files (simulated as image sequences)
 *
 * These tests validate the DocumentSegmentDetector's ability to correctly group pages
 * based on classification results from the AI.
 */
@DisplayName("Classification Accuracy Validation")
class ClassificationAccuracyValidationTest {

    private DocumentSegmentDetector segmentDetector;

    private static final String DOC_ID = "test-doc";

    @BeforeEach
    void setUp() {
        segmentDetector = new DocumentSegmentDetector();
    }

    // ========================================================================
    // Scenario 1: Multi-page PDF with same document type
    // ========================================================================

    @Nested
    @DisplayName("Multi-Page Same-Type PDF Classification")
    class MultiPageSameTypePdfTests {

        @Test
        @DisplayName("10-page passport scan should classify as single PASSPORT group")
        void tenPagePassportShouldBeOneGroup() {
            // Given: 10-page passport scan (front + back + additional pages)
            List<PageClassificationResult> pages = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                pages.add(createResult("page-" + i, i, DocumentType.PASSPORT, 0.92 + (i * 0.005)));
            }

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: Single segment containing all 10 pages
            assertThat(segments).hasSize(1);
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.PASSPORT);
            assertThat(segments.get(0).getPageCount()).isEqualTo(10);
            assertThat(segments.get(0).getPageIds()).hasSize(10);
            assertThat(segments.get(0).isHighConfidence()).isTrue();
        }

        @Test
        @DisplayName("12-page bank statement PDF should classify as single BANK_STATEMENT group")
        void twelvePageBankStatementShouldBeOneGroup() {
            // Given: 12 monthly bank statement pages
            List<PageClassificationResult> pages = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                String month = String.format("2025-%02d", (i % 12) + 1);
                pages.add(createResultWithDate("page-" + i, i, DocumentType.BANK_STATEMENT, 0.88, month));
            }

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: Single segment containing all 12 pages
            assertThat(segments).hasSize(1);
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
            assertThat(segments.get(0).getPageCount()).isEqualTo(12);
            // Should use earliest date (January)
            assertThat(segments.get(0).getDetectedDate()).isEqualTo("2025-01");
        }

        @Test
        @DisplayName("6-page payslip PDF should classify as single PAYSLIP group")
        void sixPagePayslipShouldBeOneGroup() {
            // Given: 6 months of payslips in one PDF
            List<PageClassificationResult> pages = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                pages.add(createResult("page-" + i, i, DocumentType.PAYSLIP, 0.85));
            }

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then
            assertThat(segments).hasSize(1);
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.PAYSLIP);
            assertThat(segments.get(0).getPageCount()).isEqualTo(6);
        }

        @Test
        @DisplayName("Multi-page utility bill should classify as single UTILITY_BILL group")
        void multiPageUtilityBillShouldBeOneGroup() {
            // Given: 3-page utility bill with summary, details, and payment history
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.UTILITY_BILL, 0.91),
                    createResult("p2", 1, DocumentType.UTILITY_BILL, 0.88),
                    createResult("p3", 2, DocumentType.UTILITY_BILL, 0.85));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then
            assertThat(segments).hasSize(1);
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.UTILITY_BILL);
            assertThat(segments.get(0).getPageCount()).isEqualTo(3);
        }

    }

    // ========================================================================
    // Scenario 2: Multi-type multi-page PDF classification
    // ========================================================================

    @Nested
    @DisplayName("Multi-Type Multi-Page PDF Classification")
    class MultiTypeMultiPagePdfTests {

        @Test
        @DisplayName("PDF with Passport + Bank Statement should split into 2 groups")
        void passportPlusBankStatementShouldBeTwoGroups() {
            // Given: PDF containing passport (2 pages) + bank statement (4 pages)
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.95),
                    createResult("p2", 1, DocumentType.PASSPORT, 0.93),
                    createResult("p3", 2, DocumentType.BANK_STATEMENT, 0.88),
                    createResult("p4", 3, DocumentType.BANK_STATEMENT, 0.90),
                    createResult("p5", 4, DocumentType.BANK_STATEMENT, 0.87),
                    createResult("p6", 5, DocumentType.BANK_STATEMENT, 0.91));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: 2 segments
            assertThat(segments).hasSize(2);

            // Segment 1: Passport
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.PASSPORT);
            assertThat(segments.get(0).getPageCount()).isEqualTo(2);
            assertThat(segments.get(0).getStartPageIndex()).isEqualTo(0);
            assertThat(segments.get(0).getEndPageIndex()).isEqualTo(1);

            // Segment 2: Bank Statement
            assertThat(segments.get(1).getDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
            assertThat(segments.get(1).getPageCount()).isEqualTo(4);
            assertThat(segments.get(1).getStartPageIndex()).isEqualTo(2);
            assertThat(segments.get(1).getEndPageIndex()).isEqualTo(5);
        }

        @Test
        @DisplayName("PDF with Passport + Bank Statement + Another Passport should split into 3 groups")
        void passportBankPassportShouldBeThreeGroups() {
            // Given: PDF with Passport A (2) + Bank Statement (3) + Passport B (2)
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.95),
                    createResult("p2", 1, DocumentType.PASSPORT, 0.93),
                    createResult("p3", 2, DocumentType.BANK_STATEMENT, 0.88),
                    createResult("p4", 3, DocumentType.BANK_STATEMENT, 0.90),
                    createResult("p5", 4, DocumentType.BANK_STATEMENT, 0.87),
                    createResult("p6", 5, DocumentType.PASSPORT, 0.94, true), // Document
                                                                              // boundary
                    createResult("p7", 6, DocumentType.PASSPORT, 0.92));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: 3 segments (2 passports + 1 bank statement)
            assertThat(segments).hasSize(3);

            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.PASSPORT);
            assertThat(segments.get(0).getPageCount()).isEqualTo(2);

            assertThat(segments.get(1).getDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
            assertThat(segments.get(1).getPageCount()).isEqualTo(3);

            assertThat(segments.get(2).getDocumentType()).isEqualTo(DocumentType.PASSPORT);
            assertThat(segments.get(2).getPageCount()).isEqualTo(2);
        }

        @Test
        @DisplayName("Complex 20-page PDF with 5 different document types should split correctly")
        void complexMultiTypePdfShouldSplitCorrectly() {
            // Given: Complex PDF with multiple document types
            // Passport (3) + Utility Bill (2) + Bank Statement (6) + Payslip (4) + P60
            // (2) + Passport (3)
            List<PageClassificationResult> pages = new ArrayList<>();

            // Passport (pages 0-2)
            for (int i = 0; i < 3; i++) {
                pages.add(createResult("p" + i, i, DocumentType.PASSPORT, 0.92));
            }

            // Utility Bill (pages 3-4)
            for (int i = 3; i < 5; i++) {
                pages.add(createResult("p" + i, i, DocumentType.UTILITY_BILL, 0.88));
            }

            // Bank Statement (pages 5-10)
            for (int i = 5; i < 11; i++) {
                pages.add(createResult("p" + i, i, DocumentType.BANK_STATEMENT, 0.90));
            }

            // Payslip (pages 11-14)
            for (int i = 11; i < 15; i++) {
                pages.add(createResult("p" + i, i, DocumentType.PAYSLIP, 0.87));
            }

            // P60 (pages 15-16)
            for (int i = 15; i < 17; i++) {
                pages.add(createResult("p" + i, i, DocumentType.P60_FORM, 0.93));
            }

            // Another Passport (pages 17-19) with boundary marker
            pages.add(createResult("p17", 17, DocumentType.PASSPORT, 0.91, true));
            pages.add(createResult("p18", 18, DocumentType.PASSPORT, 0.90));
            pages.add(createResult("p19", 19, DocumentType.PASSPORT, 0.89));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: 6 segments
            assertThat(segments).hasSize(6);

            // Verify each segment
            Map<DocumentType, Integer> segmentCounts = segments.stream()
                .collect(Collectors.groupingBy(PageSegment::getDocumentType,
                        Collectors.summingInt(PageSegment::getPageCount)));

            assertThat(segmentCounts.get(DocumentType.PASSPORT)).isEqualTo(6); // 3 + 3
            assertThat(segmentCounts.get(DocumentType.UTILITY_BILL)).isEqualTo(2);
            assertThat(segmentCounts.get(DocumentType.BANK_STATEMENT)).isEqualTo(6);
            assertThat(segmentCounts.get(DocumentType.PAYSLIP)).isEqualTo(4);
            assertThat(segmentCounts.get(DocumentType.P60_FORM)).isEqualTo(2);
        }

        @Test
        @DisplayName("PDF with interleaved document types should split at each type change")
        void interleavedTypesShouldSplitAtEachChange() {
            // Given: Interleaved pattern - A, B, A, B, A
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.9),
                    createResult("p2", 1, DocumentType.BANK_STATEMENT, 0.9),
                    createResult("p3", 2, DocumentType.PASSPORT, 0.9),
                    createResult("p4", 3, DocumentType.BANK_STATEMENT, 0.9),
                    createResult("p5", 4, DocumentType.PASSPORT, 0.9));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: 5 segments (each page is different type from adjacent)
            assertThat(segments).hasSize(5);
            for (PageSegment segment : segments) {
                assertThat(segment.getPageCount()).isEqualTo(1);
            }
        }

    }

    // ========================================================================
    // Scenario 3: Multi-page DOC files (simulated)
    // ========================================================================

    @Nested
    @DisplayName("Multi-Page DOC File Classification (Simulated)")
    class MultiPageDocTests {

        @Test
        @DisplayName("5-page employment letter DOC should classify as single EMPLOYMENT_LETTER group")
        void fivePageEmploymentLetterDocShouldBeOneGroup() {
            // Given: 5-page employment letter document (converted to images)
            List<PageClassificationResult> pages = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                pages.add(createResult("doc-page-" + i, i, DocumentType.EMPLOYMENT_LETTER, 0.88 + (i * 0.01)));
            }

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then
            assertThat(segments).hasSize(1);
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.EMPLOYMENT_LETTER);
            assertThat(segments.get(0).getPageCount()).isEqualTo(5);
        }

        @Test
        @DisplayName("10-page tenancy agreement DOC should classify as single TENANCY_AGREEMENT group")
        void tenPageTenancyAgreementDocShouldBeOneGroup() {
            // Given: 10-page tenancy agreement
            List<PageClassificationResult> pages = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                pages.add(createResult("doc-page-" + i, i, DocumentType.TENANCY_AGREEMENT, 0.85));
            }

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then
            assertThat(segments).hasSize(1);
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.TENANCY_AGREEMENT);
            assertThat(segments.get(0).getPageCount()).isEqualTo(10);
        }

        @Test
        @DisplayName("DOC with multiple employment documents should split correctly")
        void multipleEmploymentDocsInOneShouldSplit() {
            // Given: DOC containing employment letter (3) + payslips (6) + P60 (2)
            List<PageClassificationResult> pages = new ArrayList<>();

            // Employment Letter
            for (int i = 0; i < 3; i++) {
                pages.add(createResult("p" + i, i, DocumentType.EMPLOYMENT_LETTER, 0.88));
            }

            // Payslips
            for (int i = 3; i < 9; i++) {
                pages.add(createResult("p" + i, i, DocumentType.PAYSLIP, 0.85));
            }

            // P60
            for (int i = 9; i < 11; i++) {
                pages.add(createResult("p" + i, i, DocumentType.P60_FORM, 0.90));
            }

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: 3 segments
            assertThat(segments).hasSize(3);
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.EMPLOYMENT_LETTER);
            assertThat(segments.get(0).getPageCount()).isEqualTo(3);
            assertThat(segments.get(1).getDocumentType()).isEqualTo(DocumentType.PAYSLIP);
            assertThat(segments.get(1).getPageCount()).isEqualTo(6);
            assertThat(segments.get(2).getDocumentType()).isEqualTo(DocumentType.P60_FORM);
            assertThat(segments.get(2).getPageCount()).isEqualTo(2);
        }

    }

    // ========================================================================
    // Scenario 4: Multi-sheet Excel files (simulated)
    // ========================================================================

    @Nested
    @DisplayName("Multi-Sheet Excel File Classification (Simulated)")
    class MultiSheetExcelTests {

        @Test
        @DisplayName("Excel with 4 bank statement sheets should classify as single BANK_STATEMENT group")
        void fourSheetBankStatementExcelShouldBeOneGroup() {
            // Given: Excel file with 4 sheets of bank statements (each sheet = 1 page
            // when converted)
            List<PageClassificationResult> pages = List.of(
                    createResultWithDate("sheet-1", 0, DocumentType.BANK_STATEMENT, 0.88, "2025-01"),
                    createResultWithDate("sheet-2", 1, DocumentType.BANK_STATEMENT, 0.87, "2025-02"),
                    createResultWithDate("sheet-3", 2, DocumentType.BANK_STATEMENT, 0.89, "2025-03"),
                    createResultWithDate("sheet-4", 3, DocumentType.BANK_STATEMENT, 0.86, "2025-04"));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then
            assertThat(segments).hasSize(1);
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
            assertThat(segments.get(0).getPageCount()).isEqualTo(4);
            assertThat(segments.get(0).getDetectedDate()).isEqualTo("2025-01");
        }

        @Test
        @DisplayName("Excel with mixed financial document sheets should split correctly")
        void mixedFinancialExcelShouldSplit() {
            // Given: Excel with Bank Statement (2 sheets) + P60 (1 sheet) + Payslip (3
            // sheets)
            List<PageClassificationResult> pages = List.of(
                    createResult("sheet-1", 0, DocumentType.BANK_STATEMENT, 0.88),
                    createResult("sheet-2", 1, DocumentType.BANK_STATEMENT, 0.87),
                    createResult("sheet-3", 2, DocumentType.P60_FORM, 0.92),
                    createResult("sheet-4", 3, DocumentType.PAYSLIP, 0.85),
                    createResult("sheet-5", 4, DocumentType.PAYSLIP, 0.86),
                    createResult("sheet-6", 5, DocumentType.PAYSLIP, 0.84));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: 3 segments
            assertThat(segments).hasSize(3);
            assertThat(segments.get(0).getDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
            assertThat(segments.get(0).getPageCount()).isEqualTo(2);
            assertThat(segments.get(1).getDocumentType()).isEqualTo(DocumentType.P60_FORM);
            assertThat(segments.get(1).getPageCount()).isEqualTo(1);
            assertThat(segments.get(2).getDocumentType()).isEqualTo(DocumentType.PAYSLIP);
            assertThat(segments.get(2).getPageCount()).isEqualTo(3);
        }

        @Test
        @DisplayName("Excel with alternating sheet types should create separate segments")
        void alternatingSheetTypesShouldSplit() {
            // Given: Excel with alternating types
            List<PageClassificationResult> pages = List.of(
                    createResult("sheet-1", 0, DocumentType.BANK_STATEMENT, 0.88),
                    createResult("sheet-2", 1, DocumentType.PAYSLIP, 0.85),
                    createResult("sheet-3", 2, DocumentType.BANK_STATEMENT, 0.87),
                    createResult("sheet-4", 3, DocumentType.PAYSLIP, 0.84));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: 4 segments (each sheet is separate)
            assertThat(segments).hasSize(4);
        }

    }

    // ========================================================================
    // Edge Cases and Error Handling
    // ========================================================================

    @Nested
    @DisplayName("Edge Cases and Error Handling")
    class EdgeCaseTests {

        @Test
        @DisplayName("Single page PDF should create single segment")
        void singlePagePdfShouldBeSingleSegment() {
            // Given
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.95));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then
            assertThat(segments).hasSize(1);
            assertThat(segments.get(0).getPageCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("Low confidence pages should be marked correctly")
        void lowConfidencePagesShouldBeHandled() {
            // Given: Mix of high and low confidence classifications
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.95),
                    createResult("p2", 1, DocumentType.ADDITIONAL_DOCUMENT, 0.3), // Low
                                                                                  // confidence
                    createResult("p3", 2, DocumentType.PASSPORT, 0.92));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: 3 segments (OTHER pages are never merged)
            assertThat(segments).hasSize(3);
            assertThat(segments.get(1).getDocumentType()).isEqualTo(DocumentType.ADDITIONAL_DOCUMENT);
            assertThat(segments.get(1).isUnclassified()).isTrue();
        }

        @Test
        @DisplayName("Pages marked as document boundary should start new segment")
        void documentBoundaryShouldStartNewSegment() {
            // Given: Same type but with document boundary markers
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.95, false),
                    createResult("p2", 1, DocumentType.PASSPORT, 0.93, false),
                    createResult("p3", 2, DocumentType.PASSPORT, 0.91, true), // New
                                                                              // document
                    createResult("p4", 3, DocumentType.PASSPORT, 0.90, false));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: 2 segments (split at boundary)
            assertThat(segments).hasSize(2);
            assertThat(segments.get(0).getPageCount()).isEqualTo(2);
            assertThat(segments.get(1).getPageCount()).isEqualTo(2);
        }

        @Test
        @DisplayName("Unsorted pages should be handled correctly")
        void unsortedPagesShouldBeSorted() {
            // Given: Pages in wrong order
            List<PageClassificationResult> pages = List.of(createResult("p3", 2, DocumentType.PASSPORT, 0.91),
                    createResult("p1", 0, DocumentType.PASSPORT, 0.95),
                    createResult("p2", 1, DocumentType.PASSPORT, 0.93));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: Single segment with pages in correct order
            assertThat(segments).hasSize(1);
            assertThat(segments.get(0).getPageIndices()).containsExactly(0, 1, 2);
        }

        @Test
        @DisplayName("Multiple OTHER pages should each be separate segment")
        void multipleOtherPagesShouldBeSeparate() {
            // Given: Multiple unclassified pages
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.ADDITIONAL_DOCUMENT, 0.4),
                    createResult("p2", 1, DocumentType.ADDITIONAL_DOCUMENT, 0.35),
                    createResult("p3", 2, DocumentType.ADDITIONAL_DOCUMENT, 0.45));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: 3 separate segments (OTHER never merges)
            assertThat(segments).hasSize(3);
            for (PageSegment segment : segments) {
                assertThat(segment.getDocumentType()).isEqualTo(DocumentType.ADDITIONAL_DOCUMENT);
                assertThat(segment.getPageCount()).isEqualTo(1);
            }
        }

    }

    // ========================================================================
    // Segment Grouping for DocumentGroup Creation
    // ========================================================================

    @Nested
    @DisplayName("Segment to DocumentGroup Mapping")
    class SegmentToGroupMappingTests {

        @Test
        @DisplayName("Segments of same type from different PDFs should be separate groups")
        void sameTypeFromDifferentPdfsShouldBeSeparate() {
            // Given: Two separate PDFs, each with passports
            List<PageSegment> segment1 = segmentDetector.detectSegments("doc-1",
                    List.of(createResult("d1-p1", 0, DocumentType.PASSPORT, 0.95),
                            createResult("d1-p2", 1, DocumentType.PASSPORT, 0.93)));

            List<PageSegment> segment2 = segmentDetector.detectSegments("doc-2",
                    List.of(createResult("d2-p1", 0, DocumentType.PASSPORT, 0.94),
                            createResult("d2-p2", 1, DocumentType.PASSPORT, 0.92)));

            // Then: Each PDF produces its own segment
            assertThat(segment1).hasSize(1);
            assertThat(segment2).hasSize(1);
            assertThat(segment1.get(0).getSourceDocumentId()).isEqualTo("doc-1");
            assertThat(segment2.get(0).getSourceDocumentId()).isEqualTo("doc-2");
        }

        @Test
        @DisplayName("Total page count across segments should equal input page count")
        void totalPageCountShouldMatchInput() {
            // Given: Complex multi-type PDF with 15 pages
            List<PageClassificationResult> pages = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                pages.add(createResult("p" + i, i, DocumentType.PASSPORT, 0.9));
            }
            for (int i = 5; i < 10; i++) {
                pages.add(createResult("p" + i, i, DocumentType.BANK_STATEMENT, 0.85));
            }
            for (int i = 10; i < 15; i++) {
                pages.add(createResult("p" + i, i, DocumentType.PAYSLIP, 0.88));
            }

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: Total pages across segments = 15
            int totalPages = segments.stream().mapToInt(PageSegment::getPageCount).sum();
            assertThat(totalPages).isEqualTo(15);
            assertThat(segments).hasSize(3);
        }

        @Test
        @DisplayName("Average confidence should be calculated correctly per segment")
        void averageConfidenceShouldBeCorrect() {
            // Given: Pages with known confidences
            List<PageClassificationResult> pages = List.of(createResult("p1", 0, DocumentType.PASSPORT, 0.80),
                    createResult("p2", 1, DocumentType.PASSPORT, 0.90),
                    createResult("p3", 2, DocumentType.PASSPORT, 1.0));

            // When
            List<PageSegment> segments = segmentDetector.detectSegments(DOC_ID, pages);

            // Then: Average = (0.80 + 0.90 + 1.0) / 3 = 0.9
            assertThat(segments).hasSize(1);
            assertThat(segments.get(0).getAverageConfidence()).isCloseTo(0.9,
                    org.assertj.core.data.Offset.offset(0.001));
        }

    }

    // ========================================================================
    // Helper Methods
    // ========================================================================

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
            .reasoning("Test classification for " + type.name())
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
            .reasoning("Test classification for " + type.name())
            .build();
    }

}
