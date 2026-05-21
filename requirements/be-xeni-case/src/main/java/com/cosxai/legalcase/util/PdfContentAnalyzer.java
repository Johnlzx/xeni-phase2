package com.cosxai.legalcase.util;

import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.PDFTextStripperByArea;

import java.awt.geom.Rectangle2D;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Analyzes PDF content to determine optimal processing strategy. Distinguishes between: -
 * Pure scanned PDFs (image-based, no extractable text) - Pure electronic PDFs (all
 * content is extractable text) - Mixed PDFs (combination of text and images with
 * potential text content)
 */
@Slf4j
public class PdfContentAnalyzer {

    // Thresholds for content analysis
    private static final double SCANNED_TEXT_THRESHOLD = 0.05; // <5% text = likely
                                                               // scanned

    private static final double PURE_TEXT_THRESHOLD = 0.90; // >90% text coverage = pure
                                                            // electronic

    private static final double IMAGE_AREA_THRESHOLD = 0.30; // >30% image area =
                                                             // significant images

    private static final int MIN_CHARS_PER_PAGE = 100; // Minimum expected chars for text
                                                       // page

    private static final double LARGE_IMAGE_THRESHOLD = 0.50; // Image covering >50% page
                                                              // = full-page scan

    /**
     * PDF content type classification
     */
    public enum PdfType {

        /** Pure scanned document - entire pages are images */
        SCANNED,
        /** Pure electronic document - all content is extractable text */
        ELECTRONIC,
        /** Mixed content - contains both extractable text and significant images */
        MIXED,
        /** Unable to determine - analysis failed or edge case */
        UNKNOWN

    }

    /**
     * Recommended processing strategy
     */
    public enum ProcessingStrategy {

        /**
         * Use vision model to analyze images (for scanned/mixed with important images)
         */
        VISION_REQUIRED,
        /** Direct text extraction is sufficient and preferred */
        TEXT_EXTRACTION,
        /** Hybrid approach - extract text but also process images for completeness */
        HYBRID

    }

    /**
     * Comprehensive analysis result for a PDF document
     */
    @Data
    @Builder
    public static class PdfAnalysisResult {

        private PdfType pdfType;

        private ProcessingStrategy recommendedStrategy;

        private int totalPages;

        private int analyzedPages;

        // Text analysis
        private String extractedText;

        private int totalCharacters;

        private double avgCharsPerPage;

        private double textCoverageRatio;

        // Image analysis
        private int totalImages;

        private int largeImages; // Images covering significant page area

        private double avgImageCoveragePerPage;

        private boolean hasFullPageImages;

        // Quality indicators
        private double confidence; // 0.0-1.0 confidence in the analysis

        private String analysisNotes;

        /**
         * Check if text extraction alone is sufficient
         */
        public boolean isTextExtractionSufficient() {
            return recommendedStrategy == ProcessingStrategy.TEXT_EXTRACTION;
        }

        /**
         * Check if vision processing is needed
         */
        public boolean needsVisionProcessing() {
            return recommendedStrategy == ProcessingStrategy.VISION_REQUIRED
                    || recommendedStrategy == ProcessingStrategy.HYBRID;
        }

    }

    /**
     * Per-page analysis details
     */
    @Data
    @Builder
    public static class PageAnalysis {

        private int pageNumber;

        private int characterCount;

        private int imageCount;

        private double imageCoverageRatio;

        private boolean isFullPageImage;

        private boolean hasExtractableText;

    }

    /**
     * Analyze PDF content to determine optimal processing strategy.
     * @param pdfBytes PDF file content
     * @return Analysis result with recommendations
     */
    public static PdfAnalysisResult analyze(byte[] pdfBytes) {
        return analyze(pdfBytes, 10); // Default: analyze first 10 pages
    }

    /**
     * Analyze PDF content with specified page limit.
     * @param pdfBytes PDF file content
     * @param maxPages Maximum pages to analyze
     * @return Analysis result with recommendations
     */
    public static PdfAnalysisResult analyze(byte[] pdfBytes, int maxPages) {
        PdfAnalysisResult.PdfAnalysisResultBuilder resultBuilder = PdfAnalysisResult.builder();
        List<PageAnalysis> pageAnalyses = new ArrayList<>();
        StringBuilder extractedTextBuilder = new StringBuilder();
        StringBuilder notesBuilder = new StringBuilder();

        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdfBytes))) {
            int totalPages = document.getNumberOfPages();
            int pagesToAnalyze = Math.min(totalPages, maxPages);

            resultBuilder.totalPages(totalPages);
            resultBuilder.analyzedPages(pagesToAnalyze);

            // Extract text from entire document
            PDFTextStripper textStripper = new PDFTextStripper();
            textStripper.setStartPage(1);
            textStripper.setEndPage(pagesToAnalyze);
            String fullText = textStripper.getText(document);
            extractedTextBuilder.append(fullText);

            int totalImages = 0;
            int largeImages = 0;
            double totalImageCoverage = 0;
            boolean hasFullPageImages = false;

            // Analyze each page
            for (int i = 0; i < pagesToAnalyze; i++) {
                PDPage page = document.getPage(i);
                PageAnalysis pageAnalysis = analyzePage(document, page, i + 1);
                pageAnalyses.add(pageAnalysis);

                totalImages += pageAnalysis.getImageCount();
                totalImageCoverage += pageAnalysis.getImageCoverageRatio();

                if (pageAnalysis.isFullPageImage()) {
                    largeImages++;
                    hasFullPageImages = true;
                }
            }

            // Calculate aggregated metrics
            int totalChars = fullText.length();
            double avgCharsPerPage = pagesToAnalyze > 0 ? (double) totalChars / pagesToAnalyze : 0;
            double avgImageCoverage = pagesToAnalyze > 0 ? totalImageCoverage / pagesToAnalyze : 0;

            // Determine text coverage ratio
            // Estimate expected chars based on page count (rough heuristic)
            double expectedCharsPerPage = 2000; // Average for a text-heavy page
            double textCoverageRatio = Math.min(1.0, avgCharsPerPage / expectedCharsPerPage);

            resultBuilder.extractedText(fullText)
                .totalCharacters(totalChars)
                .avgCharsPerPage(avgCharsPerPage)
                .textCoverageRatio(textCoverageRatio)
                .totalImages(totalImages)
                .largeImages(largeImages)
                .avgImageCoveragePerPage(avgImageCoverage)
                .hasFullPageImages(hasFullPageImages);

            // Determine PDF type and strategy
            PdfType pdfType = determinePdfType(totalChars, avgCharsPerPage, avgImageCoverage, hasFullPageImages,
                    pagesToAnalyze, notesBuilder);

            ProcessingStrategy strategy = determineStrategy(pdfType, avgCharsPerPage, avgImageCoverage,
                    hasFullPageImages, notesBuilder);

            // Calculate confidence
            double confidence = calculateConfidence(pdfType, textCoverageRatio, avgImageCoverage, pagesToAnalyze);

            resultBuilder.pdfType(pdfType)
                .recommendedStrategy(strategy)
                .confidence(confidence)
                .analysisNotes(notesBuilder.toString());

            log.info("PDF analysis complete: type={}, strategy={}, pages={}, chars={}, images={}, confidence={:.2f}",
                    pdfType, strategy, pagesToAnalyze, totalChars, totalImages, confidence);

        }
        catch (Exception e) {
            log.error("PDF analysis failed: {}", e.getMessage(), e);
            resultBuilder.pdfType(PdfType.UNKNOWN)
                .recommendedStrategy(ProcessingStrategy.VISION_REQUIRED)
                .confidence(0.0)
                .analysisNotes("Analysis failed: " + e.getMessage());
        }

        return resultBuilder.build();
    }

    /**
     * Analyze a single page for content characteristics
     */
    private static PageAnalysis analyzePage(PDDocument document, PDPage page, int pageNumber) {
        PageAnalysis.PageAnalysisBuilder builder = PageAnalysis.builder();
        builder.pageNumber(pageNumber);

        try {
            // Get page dimensions
            float pageWidth = page.getMediaBox().getWidth();
            float pageHeight = page.getMediaBox().getHeight();
            double pageArea = pageWidth * pageHeight;

            // Extract text for this specific page
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(pageNumber);
            stripper.setEndPage(pageNumber);
            String pageText = stripper.getText(document);
            int charCount = pageText.trim().length();
            builder.characterCount(charCount);
            builder.hasExtractableText(charCount > MIN_CHARS_PER_PAGE);

            // Analyze images on this page
            PDResources resources = page.getResources();
            int imageCount = 0;
            double totalImageArea = 0;
            boolean hasFullPageImage = false;

            if (resources != null) {
                for (COSName name : resources.getXObjectNames()) {
                    PDXObject xObject = resources.getXObject(name);
                    if (xObject instanceof PDImageXObject) {
                        imageCount++;
                        PDImageXObject image = (PDImageXObject) xObject;

                        // Estimate image area (simplified - actual placement requires
                        // content stream parsing)
                        double imageArea = image.getWidth() * image.getHeight();

                        // Scale to page dimensions (rough estimate)
                        double scaledArea = Math.min(imageArea, pageArea);
                        totalImageArea += scaledArea;

                        // Check if image is likely full-page
                        double imageRatio = scaledArea / pageArea;
                        if (imageRatio > LARGE_IMAGE_THRESHOLD) {
                            hasFullPageImage = true;
                        }
                    }
                }
            }

            double imageCoverageRatio = pageArea > 0 ? Math.min(1.0, totalImageArea / pageArea) : 0;

            builder.imageCount(imageCount);
            builder.imageCoverageRatio(imageCoverageRatio);
            builder
                .isFullPageImage(hasFullPageImage || (imageCount == 1 && imageCoverageRatio > LARGE_IMAGE_THRESHOLD));

        }
        catch (Exception e) {
            log.warn("Page {} analysis failed: {}", pageNumber, e.getMessage());
            builder.characterCount(0);
            builder.imageCount(0);
            builder.imageCoverageRatio(0);
            builder.isFullPageImage(false);
            builder.hasExtractableText(false);
        }

        return builder.build();
    }

    /**
     * Determine PDF type based on analysis metrics
     */
    private static PdfType determinePdfType(int totalChars, double avgCharsPerPage, double avgImageCoverage,
            boolean hasFullPageImages, int pageCount, StringBuilder notes) {

        // Case 1: Very little text + full page images = Scanned
        if (avgCharsPerPage < MIN_CHARS_PER_PAGE && hasFullPageImages) {
            notes.append("Classified as SCANNED: minimal text (")
                .append((int) avgCharsPerPage)
                .append(" chars/page) with full-page images. ");
            return PdfType.SCANNED;
        }

        // Case 2: Abundant text + no significant images = Electronic
        if (avgCharsPerPage > MIN_CHARS_PER_PAGE * 3 && avgImageCoverage < IMAGE_AREA_THRESHOLD) {
            notes.append("Classified as ELECTRONIC: rich text (")
                .append((int) avgCharsPerPage)
                .append(" chars/page) with minimal images. ");
            return PdfType.ELECTRONIC;
        }

        // Case 3: Some text but also significant images = Mixed
        if (avgCharsPerPage > MIN_CHARS_PER_PAGE && avgImageCoverage > IMAGE_AREA_THRESHOLD) {
            notes.append("Classified as MIXED: has text (")
                .append((int) avgCharsPerPage)
                .append(" chars/page) but significant image coverage (")
                .append(String.format("%.1f%%", avgImageCoverage * 100))
                .append("). ");
            return PdfType.MIXED;
        }

        // Case 4: Very little text, no full-page images but has images
        if (avgCharsPerPage < MIN_CHARS_PER_PAGE && avgImageCoverage > 0) {
            notes.append("Classified as SCANNED: minimal extractable text with image content. ");
            return PdfType.SCANNED;
        }

        // Case 5: Decent text, minimal images = Electronic
        if (avgCharsPerPage >= MIN_CHARS_PER_PAGE) {
            notes.append("Classified as ELECTRONIC: sufficient text content (")
                .append((int) avgCharsPerPage)
                .append(" chars/page). ");
            return PdfType.ELECTRONIC;
        }

        // Default: Unknown
        notes.append("Unable to confidently classify PDF content. ");
        return PdfType.UNKNOWN;
    }

    /**
     * Determine optimal processing strategy based on PDF type and metrics
     */
    private static ProcessingStrategy determineStrategy(PdfType pdfType, double avgCharsPerPage,
            double avgImageCoverage, boolean hasFullPageImages, StringBuilder notes) {

        switch (pdfType) {
            case SCANNED:
                notes.append("Strategy: VISION_REQUIRED - scanned content needs OCR via vision model. ");
                return ProcessingStrategy.VISION_REQUIRED;

            case ELECTRONIC:
                // Pure electronic - text extraction is preferred
                notes.append("Strategy: TEXT_EXTRACTION - electronic PDF, direct text extraction is optimal. ");
                return ProcessingStrategy.TEXT_EXTRACTION;

            case MIXED:
                // Mixed content - need to decide based on image significance
                if (hasFullPageImages) {
                    // Full-page images likely contain critical content
                    notes.append("Strategy: VISION_REQUIRED - mixed PDF with full-page images that may contain text. ");
                    return ProcessingStrategy.VISION_REQUIRED;
                }
                else if (avgImageCoverage > 0.5) {
                    // Images cover more than half - probably need vision
                    notes.append("Strategy: HYBRID - mixed PDF with significant image coverage. ");
                    return ProcessingStrategy.HYBRID;
                }
                else {
                    // Images are decorative, text is primary content
                    notes.append("Strategy: TEXT_EXTRACTION - mixed PDF but images appear decorative. ");
                    return ProcessingStrategy.TEXT_EXTRACTION;
                }

            case UNKNOWN:
            default:
                // When in doubt, use vision to avoid missing content
                notes.append("Strategy: VISION_REQUIRED - uncertain content type, using vision for safety. ");
                return ProcessingStrategy.VISION_REQUIRED;
        }
    }

    /**
     * Calculate confidence score for the analysis
     */
    private static double calculateConfidence(PdfType pdfType, double textCoverageRatio, double avgImageCoverage,
            int pageCount) {

        double confidence = 0.5; // Base confidence

        // Higher confidence for clear-cut cases
        if (pdfType == PdfType.SCANNED && textCoverageRatio < 0.1) {
            confidence = 0.9; // Very clear scanned document
        }
        else if (pdfType == PdfType.ELECTRONIC && textCoverageRatio > 0.7 && avgImageCoverage < 0.1) {
            confidence = 0.95; // Very clear electronic document
        }
        else if (pdfType == PdfType.MIXED) {
            confidence = 0.7; // Mixed is inherently less certain
        }
        else if (pdfType == PdfType.UNKNOWN) {
            confidence = 0.3; // Low confidence for unknown
        }

        // Adjust based on sample size
        if (pageCount >= 5) {
            confidence += 0.05; // More pages = more confident
        }

        return Math.min(1.0, confidence);
    }

    /**
     * Quick check if PDF is likely a scanned document. Faster than full analysis,
     * suitable for initial filtering.
     * @param pdfBytes PDF content
     * @return true if PDF appears to be scanned
     */
    public static boolean isLikelyScanned(byte[] pdfBytes) {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdfBytes))) {
            // Quick text extraction
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(Math.min(3, document.getNumberOfPages())); // Check first
                                                                           // 3 pages
            String text = stripper.getText(document);

            int charCount = text.trim().length();
            int pageCount = Math.min(3, document.getNumberOfPages());
            double avgChars = pageCount > 0 ? (double) charCount / pageCount : 0;

            // If average chars per page is very low, likely scanned
            return avgChars < MIN_CHARS_PER_PAGE;

        }
        catch (Exception e) {
            log.warn("Quick scan check failed: {}", e.getMessage());
            return true; // Default to scanned (safer - will use vision)
        }
    }

    /**
     * Extract text from PDF with basic layout preservation. Attempts to maintain
     * paragraph structure and spacing.
     * @param pdfBytes PDF content
     * @return Extracted text with layout hints
     */
    public static String extractTextWithLayout(byte[] pdfBytes) {
        return extractTextWithLayout(pdfBytes, 10);
    }

    /**
     * Extract text from PDF with basic layout preservation.
     * @param pdfBytes PDF content
     * @param maxPages Maximum pages to extract
     * @return Extracted text with layout hints
     */
    public static String extractTextWithLayout(byte[] pdfBytes, int maxPages) {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdfBytes))) {
            PDFTextStripper stripper = new PDFTextStripper();

            // Configure for better layout preservation
            stripper.setSortByPosition(true); // Maintain reading order
            stripper.setAddMoreFormatting(true); // Add paragraph breaks
            stripper.setStartPage(1);
            stripper.setEndPage(Math.min(maxPages, document.getNumberOfPages()));

            String text = stripper.getText(document);

            // Post-process to clean up excessive whitespace while preserving structure
            text = text.replaceAll("[ \\t]+", " "); // Collapse horizontal whitespace
            text = text.replaceAll("\\n{3,}", "\\n\\n"); // Max 2 newlines
            text = text.trim();

            log.debug("Extracted {} characters with layout from {} pages", text.length(),
                    Math.min(maxPages, document.getNumberOfPages()));

            return text;

        }
        catch (Exception e) {
            log.error("Text extraction with layout failed: {}", e.getMessage(), e);
            return "";
        }
    }

}
