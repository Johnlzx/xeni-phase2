package com.cosxai.legalcase.util;

import lombok.extern.slf4j.Slf4j;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.usermodel.*;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.xml.sax.SAXException;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Apache Tika-based Office document converter
 *
 * 简化版本：将Tika提取的全部内容融合成一张完整图片
 *
 * Advantages: - 简单直接，所有内容在一张图中 - 强大的文本提取能力 - 无分页复杂性 - 适合AI处理
 */
@Slf4j
public class TikaOfficeConverter {

    private static final Tika tika = new Tika();

    private static final AutoDetectParser parser = new AutoDetectParser();

    // Increased dimensions for better text clarity (2x base resolution)
    private static final int DEFAULT_PAGE_WIDTH = 1700;

    private static final int DEFAULT_PAGE_HEIGHT = 2200; // A4 aspect ratio

    private static final int MARGIN = 100;

    private static final int LINE_HEIGHT = 36;

    private static final int CHARS_PER_LINE = 90;

    private static final int HEADER_HEIGHT = 120;

    private static final int FOOTER_HEIGHT = 80;

    private static final int BASE_FONT_SIZE = 22;

    /**
     * Convert Office document to paginated images using Tika text extraction. Splits
     * content across multiple A4-sized pages for better readability.
     */
    public static List<TikaPageImage> convertOfficeToImages(byte[] documentBytes, String mimeType, int dpi,
            int maxPages) {
        try {
            log.info("Starting Tika-based Office conversion: {} bytes, type: {}, DPI: {}", documentBytes.length,
                    mimeType, dpi);

            // Extract text using Tika
            TikaExtractionResult extraction = extractContentWithTika(documentBytes, mimeType);

            if (extraction.getText() == null || extraction.getText().trim().isEmpty()) {
                log.warn("No text content extracted from Office document");
                return createErrorImage("No text content found in document", dpi);
            }

            // Convert content to paginated images
            List<TikaPageImage> pages = convertContentToPaginatedImages(extraction, dpi, mimeType, maxPages);

            log.info("Tika conversion completed: {} pages with {} characters total", pages.size(),
                    extraction.getText().length());
            return pages;

        }
        catch (Exception e) {
            log.error("Failed to convert Office document using Tika: {}", e.getMessage(), e);
            return createErrorImage("Conversion failed: " + e.getMessage(), dpi);
        }
    }

    /**
     * Convert extracted content to paginated images (A4-sized pages). Splits content
     * across multiple pages for better readability.
     */
    private static List<TikaPageImage> convertContentToPaginatedImages(TikaExtractionResult extraction, int dpi,
            String originalMimeType, int maxPages) {
        String text = extraction.getText();

        // Calculate scaling factors based on DPI
        double scale = dpi / 150.0;
        int pageWidth = (int) (DEFAULT_PAGE_WIDTH * scale);
        int pageHeight = (int) (DEFAULT_PAGE_HEIGHT * scale);
        int lineHeight = (int) (LINE_HEIGHT * scale);
        int margin = (int) (MARGIN * scale);
        int headerHeight = (int) (HEADER_HEIGHT * scale);
        int footerHeight = (int) (FOOTER_HEIGHT * scale);
        int fontSize = Math.max(14, (int) (BASE_FONT_SIZE * scale));

        // Calculate available content height per page
        int contentAreaHeight = pageHeight - headerHeight - footerHeight - 2 * margin;
        int linesPerPage = contentAreaHeight / lineHeight;

        // Pre-process: split and wrap all lines
        String[] originalLines = text.split("\n");
        List<String> allDisplayLines = new ArrayList<>();
        for (String line : originalLines) {
            if (line.length() > CHARS_PER_LINE) {
                allDisplayLines.addAll(wrapLine(line, CHARS_PER_LINE));
            }
            else {
                allDisplayLines.add(line);
            }
        }

        // Calculate total pages needed
        int totalLines = allDisplayLines.size();
        int totalPages = Math.max(1, (int) Math.ceil((double) totalLines / linesPerPage));

        // Limit pages if maxPages is specified
        if (maxPages > 0 && totalPages > maxPages) {
            totalPages = maxPages;
        }

        log.info("Creating {} paginated images: {}x{}, {} lines total, {} lines/page", totalPages, pageWidth,
                pageHeight, totalLines, linesPerPage);

        List<TikaPageImage> pages = new ArrayList<>();
        String docTypeName = getDocumentTypeName(originalMimeType);

        // Prepare fonts with better quality
        Font contentFont = new Font("Arial", Font.PLAIN, fontSize);
        Font headerFont = new Font("Arial", Font.BOLD, Math.max(14, fontSize - 2));
        Font footerFont = new Font("Arial", Font.ITALIC, Math.max(12, fontSize - 4));

        for (int pageNum = 0; pageNum < totalPages; pageNum++) {
            int startLine = pageNum * linesPerPage;
            int endLine = Math.min(startLine + linesPerPage, totalLines);

            try {
                BufferedImage image = new BufferedImage(pageWidth, pageHeight, BufferedImage.TYPE_INT_RGB);
                Graphics2D g2d = image.createGraphics();

                // Enable high-quality rendering
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
                g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g2d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

                // White background
                g2d.setColor(Color.WHITE);
                g2d.fillRect(0, 0, pageWidth, pageHeight);

                // Draw header
                int currentY = margin + 20;
                g2d.setColor(Color.GRAY);
                g2d.setFont(headerFont);
                String headerText = String.format("Extracted by Apache Tika - %s", docTypeName);
                g2d.drawString(headerText, margin, currentY);

                // Separator line
                currentY += 15;
                g2d.drawLine(margin, currentY, pageWidth - margin, currentY);
                currentY += 25;

                // Draw content lines for this page
                g2d.setColor(Color.BLACK);
                g2d.setFont(contentFont);

                for (int i = startLine; i < endLine; i++) {
                    String displayLine = sanitizeForRendering(allDisplayLines.get(i));
                    g2d.drawString(displayLine, margin, currentY);
                    currentY += lineHeight;
                }

                // Draw footer with page number
                g2d.setColor(Color.GRAY);
                g2d.setFont(footerFont);
                FontMetrics fm = g2d.getFontMetrics();
                String footerText = String.format("Page %d of %d", pageNum + 1, totalPages);
                int footerX = (pageWidth - fm.stringWidth(footerText)) / 2;
                g2d.drawString(footerText, Math.max(margin, footerX), pageHeight - margin);

                g2d.dispose();

                // Convert to TikaPageImage
                String base64Content = convertImageToBase64(image);

                TikaPageImage pageImage = new TikaPageImage();
                pageImage.setPageNumber(pageNum + 1);
                pageImage.setBase64Content(base64Content);
                pageImage.setMimeType("image/png");
                pageImage.setWidth(image.getWidth());
                pageImage.setHeight(image.getHeight());
                pageImage.setDpi(dpi);
                pageImage.setOriginalDocumentType(docTypeName);
                pageImage.setExtractedTextLength(text.length());
                pageImage.setTotalPages(totalPages);

                pages.add(pageImage);

            }
            catch (Exception e) {
                log.error("Failed to create page {}: {}", pageNum + 1, e.getMessage(), e);
            }
        }

        return pages;
    }

    /**
     * Extract text and metadata using Apache Tika
     */
    private static TikaExtractionResult extractContentWithTika(byte[] documentBytes, String mimeType)
            throws IOException, TikaException, SAXException {
        log.info("Extracting content using Apache Tika for MIME type: {}", mimeType);

        Metadata metadata = new Metadata();
        ParseContext parseContext = new ParseContext();
        BodyContentHandler handler = new BodyContentHandler(-1); // No limit on content
                                                                 // length

        try (InputStream inputStream = new ByteArrayInputStream(documentBytes)) {
            // Parse document
            parser.parse(inputStream, handler, metadata, parseContext);

            String extractedText = handler.toString();
            log.debug("Tika extracted {} characters of text", extractedText.length());

            // Log some metadata for debugging
            logDocumentMetadata(metadata);

            return new TikaExtractionResult(extractedText, metadata, mimeType);

        }
        catch (Exception e) {
            log.error("Tika parsing failed: {}", e.getMessage(), e);
            throw e;
        }
    }

    /**
     * Convert BufferedImage to base64 string
     */
    private static String convertImageToBase64(BufferedImage image) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(image, "PNG", baos);
            byte[] imageBytes = baos.toByteArray();
            return Base64.getEncoder().encodeToString(imageBytes);
        }
    }

    /**
     * Sanitize text for rendering by replacing problematic characters. Removes or
     * replaces characters that may not render properly in the selected font.
     */
    private static String sanitizeForRendering(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);

            // Keep printable ASCII, common Unicode letters/symbols, and CJK characters
            if (c >= 0x20 && c <= 0x7E) {
                // Standard printable ASCII
                sb.append(c);
            }
            else if (c == '\t') {
                // Replace tab with spaces
                sb.append("    ");
            }
            else if (Character.isWhitespace(c)) {
                // Replace other whitespace with space
                sb.append(' ');
            }
            else if (Character.isLetterOrDigit(c) || Character.isIdeographic(c)) {
                // Keep letters, digits, and ideographic characters (CJK)
                sb.append(c);
            }
            else if (c >= 0x00A0 && c <= 0x00FF) {
                // Latin-1 Supplement (accented characters, etc.)
                sb.append(c);
            }
            else if (c >= 0x0100 && c <= 0x024F) {
                // Latin Extended-A and B
                sb.append(c);
            }
            else if (c >= 0x4E00 && c <= 0x9FFF) {
                // CJK Unified Ideographs
                sb.append(c);
            }
            else if (c >= 0x3000 && c <= 0x303F) {
                // CJK Symbols and Punctuation
                sb.append(c);
            }
            else if (c >= 0xFF00 && c <= 0xFFEF) {
                // Halfwidth and Fullwidth Forms
                sb.append(c);
            }
            else if (c >= 0x2000 && c <= 0x206F) {
                // General Punctuation - replace with ASCII equivalents
                sb.append(' ');
            }
            else if (Character.isDefined(c) && !Character.isISOControl(c)) {
                // Other defined, non-control characters - try to keep
                sb.append(c);
            }
            // Skip undefined or control characters
        }

        return sb.toString();
    }

    /**
     * Wrap a long line into multiple lines for better formatting
     */
    private static List<String> wrapLine(String line, int maxChars) {
        List<String> wrappedLines = new ArrayList<>();
        int start = 0;

        while (start < line.length()) {
            int end = Math.min(start + maxChars, line.length());

            // Try to break at word boundary
            if (end < line.length()) {
                int lastSpace = line.lastIndexOf(' ', end);
                if (lastSpace > start + maxChars / 2) {
                    end = lastSpace;
                }
            }

            wrappedLines.add(line.substring(start, end));
            start = end;

            // Skip leading space on continuation lines
            while (start < line.length() && line.charAt(start) == ' ') {
                start++;
            }
        }

        return wrappedLines;
    }

    /**
     * Create an error image when conversion fails
     */
    private static List<TikaPageImage> createErrorImage(String errorMessage, int dpi) {
        try {
            int pageWidth = (int) (DEFAULT_PAGE_WIDTH * dpi / 150.0);
            int pageHeight = 400; // Fixed height for error

            BufferedImage image = new BufferedImage(pageWidth, pageHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = image.createGraphics();

            g2d.setColor(Color.WHITE);
            g2d.fillRect(0, 0, pageWidth, pageHeight);

            g2d.setColor(Color.RED);
            g2d.setFont(new Font("SansSerif", Font.BOLD, 16));
            g2d.drawString("Tika Conversion Error:", 50, 100);

            g2d.setFont(new Font("SansSerif", Font.PLAIN, 12));
            g2d.drawString(errorMessage, 50, 130);

            g2d.dispose();

            String base64Content = convertImageToBase64(image);

            TikaPageImage errorImage = new TikaPageImage();
            errorImage.setPageNumber(1);
            errorImage.setBase64Content(base64Content);
            errorImage.setMimeType("image/png");
            errorImage.setWidth(image.getWidth());
            errorImage.setHeight(image.getHeight());
            errorImage.setDpi(dpi);
            errorImage.setOriginalDocumentType("Error");
            errorImage.setExtractedTextLength(0);
            errorImage.setTotalPages(1);

            List<TikaPageImage> result = new ArrayList<>();
            result.add(errorImage);
            return result;

        }
        catch (Exception e) {
            log.error("Failed to create error image: {}", e.getMessage(), e);
            return new ArrayList<>();
        }
    }

    /**
     * Log document metadata for debugging
     */
    private static void logDocumentMetadata(Metadata metadata) {
        log.debug("Document metadata:");
        for (String name : metadata.names()) {
            log.debug("  {}: {}", name, metadata.get(name));
        }
    }

    /**
     * Get human-readable document type name from MIME type
     */
    private static String getDocumentTypeName(String mimeType) {
        return switch (mimeType) {
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "Word Document (DOCX)";
            case "application/msword" -> "Word Document (DOC)";
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "Excel Spreadsheet (XLSX)";
            case "application/vnd.ms-excel" -> "Excel Spreadsheet (XLS)";
            case "text/csv" -> "CSV Spreadsheet";
            case "application/vnd.openxmlformats-officedocument.presentationml.presentation" ->
                "PowerPoint Presentation (PPTX)";
            case "application/vnd.ms-powerpoint" -> "PowerPoint Presentation (PPT)";
            case "application/pdf" -> "PDF Document";
            case "text/plain" -> "Text Document";
            default -> "Office Document";
        };
    }

    /**
     * Check if MIME type is supported by Tika
     */
    public static boolean isTikaSupported(String mimeType) {
        try {
            return tika.getParser()
                .getSupportedTypes(new ParseContext())
                .stream()
                .anyMatch(type -> type.toString().equals(mimeType));
        }
        catch (Exception e) {
            log.warn("Failed to check Tika support for MIME type {}: {}", mimeType, e.getMessage());
            return false;
        }
    }

    /**
     * Data class to hold Tika extraction results
     */
    public static class TikaExtractionResult {

        private final String text;

        private final Metadata metadata;

        private final String mimeType;

        private int totalPages = 0;

        public TikaExtractionResult(String text, Metadata metadata, String mimeType) {
            this.text = text;
            this.metadata = metadata;
            this.mimeType = mimeType;
        }

        public String getText() {
            return text;
        }

        public Metadata getMetadata() {
            return metadata;
        }

        public String getMimeType() {
            return mimeType;
        }

        public int getTotalPages() {
            return totalPages;
        }

        public void setTotalPages(int totalPages) {
            this.totalPages = totalPages;
        }

    }

    /**
     * Data class to hold Tika page image information
     */
    public static class TikaPageImage {

        private int pageNumber;

        private String base64Content;

        private String mimeType;

        private int width;

        private int height;

        private int dpi;

        private String originalDocumentType;

        private int extractedTextLength;

        private int totalPages;

        // Getters and setters
        public int getPageNumber() {
            return pageNumber;
        }

        public void setPageNumber(int pageNumber) {
            this.pageNumber = pageNumber;
        }

        public String getBase64Content() {
            return base64Content;
        }

        public void setBase64Content(String base64Content) {
            this.base64Content = base64Content;
        }

        public String getMimeType() {
            return mimeType;
        }

        public void setMimeType(String mimeType) {
            this.mimeType = mimeType;
        }

        public int getWidth() {
            return width;
        }

        public void setWidth(int width) {
            this.width = width;
        }

        public int getHeight() {
            return height;
        }

        public void setHeight(int height) {
            this.height = height;
        }

        public int getDpi() {
            return dpi;
        }

        public void setDpi(int dpi) {
            this.dpi = dpi;
        }

        public String getOriginalDocumentType() {
            return originalDocumentType;
        }

        public void setOriginalDocumentType(String originalDocumentType) {
            this.originalDocumentType = originalDocumentType;
        }

        public int getExtractedTextLength() {
            return extractedTextLength;
        }

        public void setExtractedTextLength(int extractedTextLength) {
            this.extractedTextLength = extractedTextLength;
        }

        public int getTotalPages() {
            return totalPages;
        }

        public void setTotalPages(int totalPages) {
            this.totalPages = totalPages;
        }

    }

}