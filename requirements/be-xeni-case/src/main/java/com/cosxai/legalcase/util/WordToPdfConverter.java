package com.cosxai.legalcase.util;

import lombok.extern.slf4j.Slf4j;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.usermodel.*;
import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Utility class for converting Word documents to PDF or images.
 *
 * Conversion strategy: 1. DOCX: Use docx4j to convert to PDF, fallback to Apache POI for
 * image rendering 2. DOC (legacy): Use Apache POI to extract text and render as paginated
 * images
 */
@Slf4j
public class WordToPdfConverter {

    // Optimized for clarity AND content density
    private static final int DEFAULT_DPI = 200;

    private static final int DEFAULT_PAGE_WIDTH = 1700;

    private static final int DEFAULT_PAGE_HEIGHT = 2400; // Taller page for more content

    private static final int MARGIN = 60;

    private static final int LINE_HEIGHT = 28; // Compact line spacing

    private static final int HEADER_HEIGHT = 80;

    private static final int FOOTER_HEIGHT = 50;

    private static final int CHARS_PER_LINE = 120; // More chars per line

    private static final int BASE_FONT_SIZE = 18; // Smaller but clear font

    // CJK font paths for different operating systems
    private static final String[] CJK_FONT_PATHS = {
            // macOS fonts
            "/System/Library/Fonts/PingFang.ttc", "/System/Library/Fonts/STHeiti Light.ttc",
            "/Library/Fonts/Arial Unicode.ttf",
            // Windows fonts
            "C:/Windows/Fonts/msyh.ttc", "C:/Windows/Fonts/simsun.ttc",
            // Linux fonts
            "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/google-noto-cjk/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc", "/usr/share/fonts/noto/NotoSansSC-Regular.otf" };

    /**
     * Convert any Word document to PDF bytes. Tries docx4j first for DOCX, falls back to
     * POI-based rendering.
     * @param wordBytes Word document content
     * @param fileType MIME type of the file
     * @param filename Original filename for format detection
     * @return PDF bytes, or null if all methods fail
     */
    public static byte[] convertToPdf(byte[] wordBytes, String fileType, String filename) {
        if (wordBytes == null || wordBytes.length == 0) {
            log.warn("Empty or null Word content provided");
            return null;
        }

        boolean isDocx = isDocxFormat(fileType, filename);

        // Try docx4j for DOCX files
        if (isDocx) {
            byte[] pdfBytes = convertDocxToPdf(wordBytes);
            if (pdfBytes != null && pdfBytes.length > 0) {
                return pdfBytes;
            }
            log.warn("docx4j conversion failed, falling back to POI");
        }

        // Fallback: Use POI (returns null as POI produces images, not PDF)
        log.info("Word document will be processed via Apache POI text extraction");
        return null;
    }

    /**
     * Convert Word document to image bytes using Apache POI. Extracts paragraphs and
     * renders them as paginated images.
     *
     * <p>
     * Memory optimization: Uses streaming PDF extraction to avoid Base64 encode/decode
     * roundtrip for large documents.
     * @param wordBytes Word document content
     * @param fileType MIME type of the file
     * @param filename Original filename
     * @param dpi Target DPI for rendering
     * @return List of image byte arrays (one per page), empty list if conversion fails
     */
    public static List<byte[]> convertToImages(byte[] wordBytes, String fileType, String filename, int dpi) {
        if (wordBytes == null || wordBytes.length == 0) {
            return List.of();
        }

        boolean isDocx = isDocxFormat(fileType, filename);
        int effectiveDpi = dpi > 0 ? dpi : DEFAULT_DPI;

        // Try docx4j -> PDF -> images for DOCX first
        if (isDocx) {
            byte[] pdfBytes = convertDocxToPdf(wordBytes);
            if (pdfBytes != null && pdfBytes.length > 0) {
                // Use memory-efficient streaming extraction (bypasses Base64 roundtrip)
                List<byte[]> imageBytes = extractPdfPagesAsBytes(pdfBytes, effectiveDpi);
                if (!imageBytes.isEmpty()) {
                    log.info("Converted DOCX via docx4j -> PDF -> {} images (streaming)", imageBytes.size());
                    return imageBytes;
                }
            }
            log.warn("docx4j failed, using Apache POI for DOCX");
        }

        // Use Apache POI to extract paragraphs and render as images
        return convertViaPoi(wordBytes, fileType, effectiveDpi);
    }

    /**
     * Extract PDF pages directly as byte arrays using streaming mode. Avoids the
     * memory-wasteful Base64 encode/decode roundtrip.
     * @param pdfBytes PDF content
     * @param dpi Target DPI
     * @return List of PNG image byte arrays
     */
    private static List<byte[]> extractPdfPagesAsBytes(byte[] pdfBytes, int dpi) {
        List<byte[]> pageImages = new ArrayList<>();

        try (org.apache.pdfbox.pdmodel.PDDocument document = org.apache.pdfbox.pdmodel.PDDocument
            .load(new ByteArrayInputStream(pdfBytes))) {

            org.apache.pdfbox.rendering.PDFRenderer renderer = new org.apache.pdfbox.rendering.PDFRenderer(document);
            renderer.setSubsamplingAllowed(true);

            int pageCount = document.getNumberOfPages();

            for (int i = 0; i < pageCount; i++) {
                try {
                    // Render page directly to BufferedImage
                    BufferedImage image = renderer.renderImageWithDPI(i, dpi,
                            org.apache.pdfbox.rendering.ImageType.RGB);

                    // Convert directly to PNG bytes (no Base64 intermediate)
                    byte[] imageBytes = convertImageToBytes(image);
                    pageImages.add(imageBytes);

                    // Release image memory immediately
                    image.flush();

                    // Hint GC periodically
                    if ((i + 1) % 5 == 0) {
                        System.gc();
                    }
                }
                catch (Exception e) {
                    log.warn("Failed to extract PDF page {}: {}", i + 1, e.getMessage());
                }
            }

        }
        catch (Exception e) {
            log.error("Failed to extract PDF pages as bytes: {}", e.getMessage());
        }

        return pageImages;
    }

    /**
     * Convert Word document to images using Apache POI paragraph extraction. Supports
     * both DOCX and DOC formats with proper CJK character rendering.
     */
    private static List<byte[]> convertViaPoi(byte[] wordBytes, String fileType, int dpi) {
        try {
            // Extract paragraphs using Apache POI
            List<String> paragraphs = extractParagraphs(wordBytes, fileType);

            if (paragraphs.isEmpty()) {
                log.warn("No paragraphs extracted from Word document");
                return List.of();
            }

            // Render paragraphs to paginated images
            return renderParagraphsToImages(paragraphs, dpi, fileType);

        }
        catch (Exception e) {
            log.error("Apache POI conversion failed: {}", e.getMessage(), e);
            return List.of();
        }
    }

    /**
     * Extract paragraphs from Word document using Apache POI. Supports both DOCX
     * (XWPFDocument) and DOC (HWPFDocument) formats.
     */
    private static List<String> extractParagraphs(byte[] wordBytes, String fileType) {
        List<String> paragraphs = new ArrayList<>();

        boolean isDocx = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            .equalsIgnoreCase(fileType);

        try {
            if (isDocx) {
                // DOCX format - use XWPFDocument
                try (XWPFDocument docx = new XWPFDocument(new ByteArrayInputStream(wordBytes))) {
                    for (IBodyElement element : docx.getBodyElements()) {
                        if (element instanceof XWPFParagraph para) {
                            String text = para.getText();
                            if (text != null && !text.trim().isEmpty()) {
                                paragraphs.add(text);
                            }
                        }
                        else if (element instanceof XWPFTable table) {
                            paragraphs.addAll(extractTableText(table));
                        }
                    }
                }
            }
            else {
                // DOC format - use HWPFDocument
                try (HWPFDocument doc = new HWPFDocument(new ByteArrayInputStream(wordBytes));
                        WordExtractor extractor = new WordExtractor(doc)) {
                    for (String para : extractor.getParagraphText()) {
                        if (para != null && !para.trim().isEmpty()) {
                            paragraphs.add(para.trim());
                        }
                    }
                }
            }

            log.info("Extracted {} paragraphs from Word document (format: {})", paragraphs.size(),
                    isDocx ? "DOCX" : "DOC");

        }
        catch (Exception e) {
            log.error("Failed to extract paragraphs: {}", e.getMessage(), e);
        }

        return paragraphs;
    }

    // Marker to identify table rows for visual rendering
    private static final String TABLE_ROW_MARKER = "\u0001TABLE\u0001";

    private static final String TABLE_CELL_DELIMITER = "\t";

    /**
     * Extract text from a Word table, formatting each row as a string. Uses
     * TABLE_ROW_MARKER prefix for visual table rendering.
     */
    private static List<String> extractTableText(XWPFTable table) {
        List<String> rows = new ArrayList<>();
        for (XWPFTableRow row : table.getRows()) {
            StringBuilder rowText = new StringBuilder(TABLE_ROW_MARKER);
            boolean firstCell = true;
            for (XWPFTableCell cell : row.getTableCells()) {
                if (!firstCell) {
                    rowText.append(TABLE_CELL_DELIMITER);
                }
                firstCell = false;
                String cellText = cell.getText();
                rowText.append(cellText != null ? cellText.trim() : "");
            }
            if (rowText.length() > TABLE_ROW_MARKER.length()) {
                rows.add(rowText.toString());
            }
        }
        return rows;
    }

    /**
     * Render paragraphs to paginated images with proper CJK support and visual table
     * rendering.
     */
    private static List<byte[]> renderParagraphsToImages(List<String> paragraphs, int dpi, String fileType) {
        // Calculate scaling based on DPI
        double scale = dpi / 150.0;
        int pageWidth = (int) (DEFAULT_PAGE_WIDTH * scale);
        int pageHeight = (int) (DEFAULT_PAGE_HEIGHT * scale);
        int lineHeight = (int) (LINE_HEIGHT * scale);
        int tableRowHeight = (int) (LINE_HEIGHT * scale * 1.4); // Taller rows for tables
        int margin = (int) (MARGIN * scale);
        int headerHeight = (int) (HEADER_HEIGHT * scale);
        int footerHeight = (int) (FOOTER_HEIGHT * scale);
        int fontSize = Math.max(12, (int) (BASE_FONT_SIZE * scale));
        int tableFontSize = Math.max(11, (int) (BASE_FONT_SIZE * scale * 0.9));
        int contentWidth = pageWidth - 2 * margin;

        log.info("Rendering {} paragraphs with visual table support ({}x{}, DPI: {})", paragraphs.size(), pageWidth,
                pageHeight, dpi);

        List<byte[]> pageImages = new ArrayList<>();
        String docTypeName = getDocumentTypeName(fileType);

        // Load fonts
        Font contentFont = loadCjkFont(Font.PLAIN, fontSize);
        Font tableFont = loadCjkFont(Font.PLAIN, tableFontSize);
        Font tableBoldFont = loadCjkFont(Font.BOLD, tableFontSize);
        Font headerFont = loadCjkFont(Font.BOLD, Math.max(10, fontSize - 4));
        Font footerFont = loadCjkFont(Font.ITALIC, Math.max(9, fontSize - 6));

        // Process paragraphs into pages
        int pageNum = 0;
        int paragraphIndex = 0;

        while (paragraphIndex < paragraphs.size()) {
            BufferedImage image = new BufferedImage(pageWidth, pageHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = image.createGraphics();

            // Enable high-quality rendering
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

            // White background
            g2d.setColor(Color.WHITE);
            g2d.fillRect(0, 0, pageWidth, pageHeight);

            // Draw header
            int currentY = margin + 20;
            g2d.setColor(new Color(51, 102, 153));
            g2d.setFont(headerFont);
            g2d.drawString(String.format("Word Document - %s", docTypeName), margin, currentY);

            // Separator line
            currentY += 15;
            g2d.setColor(new Color(200, 200, 200));
            g2d.drawLine(margin, currentY, pageWidth - margin, currentY);
            currentY += 25;

            int maxY = pageHeight - footerHeight - margin;

            // Render content
            while (paragraphIndex < paragraphs.size() && currentY < maxY) {
                String paragraph = paragraphs.get(paragraphIndex);

                if (paragraph == null || paragraph.trim().isEmpty()) {
                    paragraphIndex++;
                    continue;
                }

                // Check if this is a table row
                if (paragraph.startsWith(TABLE_ROW_MARKER)) {
                    // Render table row with visual grid
                    String tableContent = paragraph.substring(TABLE_ROW_MARKER.length());
                    String[] cells = tableContent.split(TABLE_CELL_DELIMITER, -1);

                    if (currentY + tableRowHeight > maxY) {
                        break; // Start new page
                    }

                    // Draw table row with cells
                    g2d.setFont(tableFont);
                    FontMetrics fm = g2d.getFontMetrics();

                    // Calculate cell widths (distribute evenly)
                    int cellWidth = contentWidth / Math.max(1, cells.length);

                    // Draw cell borders and content
                    int cellX = margin;
                    for (int i = 0; i < cells.length; i++) {
                        // Draw cell border
                        g2d.setColor(new Color(180, 180, 180));
                        g2d.drawRect(cellX, currentY, cellWidth, tableRowHeight);

                        // Light gray background for first column (labels)
                        if (i == 0) {
                            g2d.setColor(new Color(245, 245, 245));
                            g2d.fillRect(cellX + 1, currentY + 1, cellWidth - 2, tableRowHeight - 2);
                            g2d.setFont(tableBoldFont);
                        }
                        else {
                            g2d.setFont(tableFont);
                        }

                        // Draw cell text with padding
                        g2d.setColor(Color.BLACK);
                        String cellText = sanitizeForRendering(cells[i].trim());
                        // Truncate if too long
                        while (fm.stringWidth(cellText) > cellWidth - 10 && cellText.length() > 3) {
                            cellText = cellText.substring(0, cellText.length() - 4) + "...";
                        }
                        int textY = currentY + (tableRowHeight + fm.getAscent() - fm.getDescent()) / 2;
                        g2d.drawString(cellText, cellX + 5, textY);

                        cellX += cellWidth;
                    }

                    currentY += tableRowHeight;
                    paragraphIndex++;
                }
                else {
                    // Regular paragraph - wrap and render
                    g2d.setColor(Color.BLACK);
                    g2d.setFont(contentFont);

                    List<String> wrappedLines = wrapLine(paragraph, CHARS_PER_LINE);
                    boolean allLinesRendered = true;

                    for (String line : wrappedLines) {
                        if (currentY + lineHeight > maxY) {
                            allLinesRendered = false;
                            break; // Start new page
                        }
                        String displayLine = sanitizeForRendering(line);
                        g2d.drawString(displayLine, margin, currentY);
                        currentY += lineHeight;
                    }

                    if (allLinesRendered) {
                        paragraphIndex++;
                    }
                    else {
                        break; // Continue this paragraph on next page
                    }
                }
            }

            // Draw footer with page number
            pageNum++;
            g2d.setColor(Color.GRAY);
            g2d.setFont(footerFont);
            FontMetrics fm = g2d.getFontMetrics();
            String footerText = String.format("Page %d", pageNum);
            int footerX = (pageWidth - fm.stringWidth(footerText)) / 2;
            g2d.drawString(footerText, Math.max(margin, footerX), pageHeight - margin);

            g2d.dispose();

            try {
                byte[] imageBytes = convertImageToBytes(image);
                pageImages.add(imageBytes);
            }
            catch (Exception e) {
                log.error("Failed to create page {}: {}", pageNum, e.getMessage(), e);
            }
        }

        log.info("Rendered {} pages from Word document", pageImages.size());
        return pageImages;
    }

    /**
     * Load a font that supports CJK characters. Tries system fonts first, falls back to
     * SansSerif.
     */
    private static Font loadCjkFont(int style, int size) {
        // Try to load system CJK font
        for (String fontPath : CJK_FONT_PATHS) {
            File fontFile = new File(fontPath);
            if (fontFile.exists()) {
                try {
                    Font baseFont = Font.createFont(Font.TRUETYPE_FONT, fontFile);
                    log.debug("Loaded CJK font: {}", fontPath);
                    return baseFont.deriveFont(style, (float) size);
                }
                catch (Exception e) {
                    log.debug("Failed to load font {}: {}", fontPath, e.getMessage());
                }
            }
        }

        // Fallback to SansSerif (has decent Unicode support)
        log.debug("Using SansSerif fallback font");
        return new Font("SansSerif", style, size);
    }

    /**
     * Wrap a long line into multiple lines for better formatting.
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
     * Sanitize text for rendering by handling problematic characters.
     */
    private static String sanitizeForRendering(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);

            if (c >= 0x20 && c <= 0x7E) {
                // Standard printable ASCII
                sb.append(c);
            }
            else if (c == '\t') {
                sb.append("    ");
            }
            else if (Character.isWhitespace(c)) {
                sb.append(' ');
            }
            else if (Character.isLetterOrDigit(c) || Character.isIdeographic(c)) {
                // Keep letters, digits, and CJK characters
                sb.append(c);
            }
            else if (c >= 0x00A0 && c <= 0x00FF) {
                // Latin-1 Supplement
                sb.append(c);
            }
            else if (c >= 0x0100 && c <= 0x024F) {
                // Latin Extended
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
                // Fullwidth Forms
                sb.append(c);
            }
            else if (Character.isDefined(c) && !Character.isISOControl(c)) {
                sb.append(c);
            }
        }

        return sb.toString();
    }

    /**
     * Convert BufferedImage to PNG byte array.
     */
    private static byte[] convertImageToBytes(BufferedImage image) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(image, "PNG", baos);
            return baos.toByteArray();
        }
    }

    /**
     * Get human-readable document type name.
     */
    private static String getDocumentTypeName(String mimeType) {
        return switch (mimeType != null ? mimeType.toLowerCase() : "") {
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "DOCX";
            case "application/msword" -> "DOC";
            default -> "Word";
        };
    }

    // FOP configuration property key
    private static final String FOP_CONFIG_PROPERTY = "docx4j.convert.out.fo.apachefop.config";

    // Flag to track if FOP has been initialized
    private static volatile boolean fopInitialized = false;

    /**
     * Convert a DOCX document to PDF format using docx4j. Pre-processes tables to add
     * explicit cell borders (fixes FOP border rendering issue).
     * @param docxBytes Word document content as byte array
     * @return PDF content as byte array, or null if conversion fails
     */
    public static byte[] convertDocxToPdf(byte[] docxBytes) {
        if (docxBytes == null || docxBytes.length == 0) {
            log.warn("Empty or null DOCX content provided");
            return null;
        }

        log.info("Starting DOCX to PDF conversion, input size: {} bytes", docxBytes.length);
        long startTime = System.currentTimeMillis();

        try (ByteArrayInputStream docxInput = new ByteArrayInputStream(docxBytes);
                ByteArrayOutputStream pdfOutput = new ByteArrayOutputStream()) {

            // Initialize FOP configuration once (avoids NPE in FORendererApacheFOP)
            initializeFopConfiguration();

            WordprocessingMLPackage wordMLPackage = WordprocessingMLPackage.load(docxInput);

            // Configure font substitutions for missing fonts (e.g., Aptos -> Liberation
            // Sans)
            configureFontSubstitutions(wordMLPackage);

            // Pre-process: Add explicit cell borders to all tables
            // This fixes FOP's issue with "inside borders" not rendering
            addExplicitTableBorders(wordMLPackage);

            FOSettings foSettings = Docx4J.createFOSettings();
            foSettings.setOpcPackage(wordMLPackage);
            foSettings.setApacheFopMime("application/pdf");

            try {
                // Use XSL export for better table border support
                Docx4J.toFO(foSettings, pdfOutput, Docx4J.FLAG_EXPORT_PREFER_XSL);
            }
            catch (Exception e) {
                if (isFontCleanupException(e)) {
                    byte[] partialBytes = pdfOutput.toByteArray();
                    if (partialBytes.length > 0) {
                        log.warn(
                                "Font temp file cleanup failed, but PDF bytes were produced. Returning partial output.");
                        return partialBytes;
                    }
                    log.warn("Font temp file cleanup failed and no PDF bytes were produced: {}", e.getMessage());
                }
                else if (isXslTransformException(e)) {
                    // XSL transformation failed (common with complex paragraph
                    // properties)
                    // Try non-XSL export path as fallback
                    log.warn("XSL transformation failed, trying non-XSL export path: {}", getRootCauseMessage(e));
                    try {
                        pdfOutput.reset();
                        Docx4J.toFO(foSettings, pdfOutput, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
                        byte[] fallbackBytes = pdfOutput.toByteArray();
                        if (fallbackBytes.length > 0) {
                            log.info("Non-XSL export succeeded: {} bytes", fallbackBytes.length);
                            return fallbackBytes;
                        }
                    }
                    catch (Exception fallbackEx) {
                        log.warn("Non-XSL export also failed, will use POI fallback: {}",
                                getRootCauseMessage(fallbackEx));
                    }
                }
                else {
                    log.error("Failed to convert DOCX to PDF: {}", e.getMessage(), e);
                }
                return null;
            }

            byte[] pdfBytes = pdfOutput.toByteArray();
            long duration = System.currentTimeMillis() - startTime;

            log.info("DOCX to PDF conversion completed: {} bytes -> {} bytes in {}ms", docxBytes.length,
                    pdfBytes.length, duration);

            return pdfBytes;

        }
        catch (Exception e) {
            log.error("Failed to convert DOCX to PDF: {}", e.getMessage(), e);
            return null;
        }
    }

    private static boolean isFontCleanupException(Throwable error) {
        Throwable current = error;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.contains("deleteEmbeddedFontTempFiles")) {
                return true;
            }
            for (StackTraceElement element : current.getStackTrace()) {
                if ("deleteEmbeddedFontTempFiles".equals(element.getMethodName())
                        && ("org.docx4j.openpackaging.parts.WordprocessingML.ObfuscatedFontPart"
                            .equals(element.getClassName())
                                || "org.docx4j.openpackaging.parts.WordprocessingML.FontTablePart"
                                    .equals(element.getClassName()))) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    /**
     * Check if the exception is an XSL transformation error. These occur when docx4j's
     * XSLT-based FO conversion encounters paragraph properties (PPr) that produce null
     * DocumentFragment. Common with complex Word documents using certain styles.
     */
    private static boolean isXslTransformException(Throwable error) {
        Throwable current = error;
        while (current != null) {
            // Check for TransformerException with null DocumentFragment
            String message = current.getMessage();
            if (message != null) {
                if (message.contains("\"df\" is null") || message.contains("DocumentFragment")
                        || message.contains("createBlockForPPr") || message.contains("createBlockForRPr")) {
                    return true;
                }
            }
            // Check for the specific XsltFOFunctions class in stack trace
            for (StackTraceElement element : current.getStackTrace()) {
                String className = element.getClassName();
                if (className != null && className.contains("XsltFOFunctions")) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    /**
     * Get the root cause message for an exception chain. Returns the deepest cause's
     * message or the original message.
     */
    private static String getRootCauseMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        if (message == null || message.isBlank()) {
            message = root.getClass().getSimpleName();
        }
        // Truncate very long messages
        if (message.length() > 200) {
            message = message.substring(0, 200) + "...";
        }
        return message;
    }

    /**
     * Configure font substitutions for common missing fonts. Maps modern fonts (like
     * Aptos) to available alternatives.
     *
     * NOTE: BestMatchingMapper may log ERROR messages for fonts not found in the system
     * (e.g., "Font 等线 not found in font table!"). These errors are benign and suppressed
     * via logback configuration (see logback-spring.xml). Documents will convert
     * successfully using the font substitutions defined below.
     */
    private static void configureFontSubstitutions(WordprocessingMLPackage wordMLPackage) {
        try {
            // Use BestMatchingMapper instead of IdentityPlusMapper
            // BestMatchingMapper doesn't show "works best on Windows" warning
            // and provides better font substitution on Linux
            org.docx4j.fonts.Mapper fontMapper = new org.docx4j.fonts.BestMatchingMapper();
            wordMLPackage.setFontMapper(fontMapper);

            // Define substitutions for common missing fonts
            // Aptos is Microsoft's new default font (Office 2023+), map to Liberation
            // Sans
            // Chinese fonts (等线, 宋体, etc.) map to Noto Sans
            String[][] substitutions = {
                    // Western fonts
                    { "Aptos", "Liberation Sans" }, { "Aptos Display", "Liberation Sans" },
                    { "Calibri", "Liberation Sans" }, { "Cambria", "Liberation Serif" }, { "Arial", "Liberation Sans" },
                    { "Times New Roman", "Liberation Serif" }, { "Courier New", "Liberation Mono" },
                    // Chinese fonts
                    { "等线", "Noto Sans" }, { "等线 Light", "Noto Sans" }, { "宋体", "Noto Sans" }, { "黑体", "Noto Sans" },
                    { "微软雅黑", "Noto Sans" }, { "SimSun", "Noto Sans" }, { "SimHei", "Noto Sans" },
                    { "Microsoft YaHei", "Noto Sans" }, { "DengXian", "Noto Sans" } };

            for (String[] sub : substitutions) {
                String missingFont = sub[0];
                String substituteFont = sub[1];
                try {
                    org.docx4j.fonts.PhysicalFont physicalFont = org.docx4j.fonts.PhysicalFonts.get(substituteFont);
                    if (physicalFont != null) {
                        fontMapper.put(missingFont, physicalFont);
                        log.debug("Mapped font '{}' -> '{}'", missingFont, substituteFont);
                    }
                }
                catch (Exception e) {
                    log.debug("Could not map font '{}': {}", missingFont, e.getMessage());
                }
            }
        }
        catch (Exception e) {
            log.warn("Failed to configure font substitutions: {}", e.getMessage());
        }
    }

    /**
     * Add explicit cell borders to all tables in the document. FOP doesn't properly
     * render Word's "inside borders" with zero cell spacing, so we need to explicitly set
     * borders on each cell.
     */
    private static void addExplicitTableBorders(WordprocessingMLPackage wordMLPackage) {
        try {
            org.docx4j.wml.ObjectFactory factory = new org.docx4j.wml.ObjectFactory();

            // Find all tables in the document
            List<Object> tables = getAllElementsFromObject(wordMLPackage.getMainDocumentPart(),
                    org.docx4j.wml.Tbl.class);

            int tablesProcessed = 0;
            for (Object obj : tables) {
                if (obj instanceof org.docx4j.wml.Tbl tbl) {
                    // Process each row and cell
                    for (Object rowObj : tbl.getContent()) {
                        if (rowObj instanceof org.docx4j.wml.Tr row) {
                            for (Object cellObj : row.getContent()) {
                                if (cellObj instanceof org.docx4j.wml.Tc cell) {
                                    ensureCellBorders(cell, factory);
                                }
                            }
                        }
                    }
                    tablesProcessed++;
                }
            }

            if (tablesProcessed > 0) {
                log.info("Added explicit borders to {} tables for FOP compatibility", tablesProcessed);
            }
        }
        catch (Exception e) {
            log.warn("Failed to add explicit table borders: {}", e.getMessage());
        }
    }

    /**
     * Ensure a table cell has explicit borders defined.
     */
    private static void ensureCellBorders(org.docx4j.wml.Tc cell, org.docx4j.wml.ObjectFactory factory) {
        // Get or create cell properties
        org.docx4j.wml.TcPr tcPr = cell.getTcPr();
        if (tcPr == null) {
            tcPr = factory.createTcPr();
            cell.setTcPr(tcPr);
        }

        // Get or create cell borders
        org.docx4j.wml.TcPrInner.TcBorders tcBorders = tcPr.getTcBorders();
        if (tcBorders == null) {
            tcBorders = factory.createTcPrInnerTcBorders();
            tcPr.setTcBorders(tcBorders);
        }

        // Add borders if not present
        if (tcBorders.getTop() == null) {
            tcBorders.setTop(createBorder(factory));
        }
        if (tcBorders.getBottom() == null) {
            tcBorders.setBottom(createBorder(factory));
        }
        if (tcBorders.getLeft() == null) {
            tcBorders.setLeft(createBorder(factory));
        }
        if (tcBorders.getRight() == null) {
            tcBorders.setRight(createBorder(factory));
        }
    }

    /**
     * Create a simple single-line border.
     */
    private static org.docx4j.wml.CTBorder createBorder(org.docx4j.wml.ObjectFactory factory) {
        org.docx4j.wml.CTBorder border = factory.createCTBorder();
        border.setVal(org.docx4j.wml.STBorder.SINGLE);
        border.setSz(java.math.BigInteger.valueOf(4)); // 0.5pt border
        border.setSpace(java.math.BigInteger.ZERO);
        border.setColor("000000"); // Black
        return border;
    }

    /**
     * Get all elements of a specific type from a docx4j object.
     */
    private static List<Object> getAllElementsFromObject(Object obj, Class<?> toSearch) {
        List<Object> result = new ArrayList<>();
        if (obj instanceof jakarta.xml.bind.JAXBElement<?> jaxbElement) {
            obj = jaxbElement.getValue();
        }
        if (obj.getClass().equals(toSearch)) {
            result.add(obj);
        }
        else if (obj instanceof org.docx4j.wml.ContentAccessor contentAccessor) {
            for (Object child : contentAccessor.getContent()) {
                result.addAll(getAllElementsFromObject(child, toSearch));
            }
        }
        return result;
    }

    /**
     * Initialize Apache FOP configuration to avoid NPE in FORendererApacheFOP. Sets
     * minimal configuration via Docx4jProperties if not already set. Also disables
     * embedded font extraction to avoid temp file cleanup issues.
     */
    private static synchronized void initializeFopConfiguration() {
        if (fopInitialized) {
            return;
        }

        // Disable embedded font extraction to avoid temp file cleanup NPE
        // This is a known issue with docx4j in containerized environments
        Docx4jProperties.setProperty("docx4j.fonts.fop.util.FopConfigUtil.extractEmbeddedFonts", "false");

        String existingConfig = Docx4jProperties.getProperty(FOP_CONFIG_PROPERTY);
        if (existingConfig == null || existingConfig.isBlank()) {
            String minimalConfig = getMinimalFopConfiguration();
            Docx4jProperties.setProperty(FOP_CONFIG_PROPERTY, minimalConfig);
            log.info("Initialized FOP configuration for DOCX to PDF conversion (embedded fonts disabled)");
        }

        fopInitialized = true;
    }

    /**
     * Get Apache FOP configuration optimized for text clarity. Uses wider page (250mm) to
     * avoid tables being cut off.
     */
    private static String getMinimalFopConfiguration() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <fop version="1.0">
                  <strict-configuration>false</strict-configuration>
                  <strict-validation>false</strict-validation>
                  <base>.</base>
                  <source-resolution>300</source-resolution>
                  <target-resolution>300</target-resolution>
                  <default-page-settings height="297mm" width="250mm"/>
                  <renderers>
                    <renderer mime="application/pdf">
                      <version>1.5</version>
                      <filterList>
                        <value>flate</value>
                      </filterList>
                      <fonts>
                        <auto-detect/>
                      </fonts>
                    </renderer>
                  </renderers>
                </fop>
                """;
    }

    /**
     * Check if the file is DOCX format based on MIME type or filename.
     */
    public static boolean isDocxFormat(String fileType, String filename) {
        String lowerName = filename != null ? filename.toLowerCase() : "";
        String lowerType = fileType != null ? fileType.toLowerCase() : "";

        return lowerName.endsWith(".docx") || lowerType.contains("wordprocessingml");
    }

    /**
     * Check if the given bytes represent a valid DOCX document. DOCX files are ZIP
     * archives starting with PK signature.
     */
    public static boolean isValidDocx(byte[] bytes) {
        if (bytes == null || bytes.length < 4) {
            return false;
        }
        return bytes[0] == 0x50 && bytes[1] == 0x4B && bytes[2] == 0x03 && bytes[3] == 0x04;
    }

}
