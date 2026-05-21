package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.util.PdfToImageConverter;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.List;

/**
 * Service for processing different file types and extracting content Supports
 * PDF-to-image conversion for enhanced AI vision processing
 */
@Service
@Slf4j
public class FileProcessingService {

    private final Tika tika = new Tika();

    @Value("${app.document.pdf.convert-to-images:false}")
    private boolean convertPdfToImages;

    @Value("${app.document.pdf.image-dpi:150}")
    private int imageDpi;

    @Value("${app.document.pdf.max-pages:10}")
    private int maxPages;

    @Value("${app.document.pdf.text-fallback:true}")
    private boolean textFallback;

    @Value("${app.document.pdf.export-images:false}")
    private boolean exportImages;

    @Value("${app.document.pdf.export-dir:./pdf-images-export}")
    private String exportDir;

    /**
     * Extract text content directly from MultipartFile (more efficient)
     */
    public String extractTextContentFromMultipart(MultipartFile file) throws IOException {
        String mimeType = file.getContentType();
        byte[] fileBytes = file.getBytes();
        String filename = file.getOriginalFilename();

        log.debug("Extracting content from MultipartFile: {} (type: {}, size: {} bytes)", filename, mimeType,
                fileBytes.length);

        try {
            String extractedContent = switch (mimeType) {
                case "application/pdf" -> extractPdfContent(fileBytes);
                case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ->
                    extractWordContent(fileBytes, true);
                case "application/msword" -> extractWordContent(fileBytes, false);
                case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ->
                    extractExcelContent(fileBytes, true);
                case "application/vnd.ms-excel" -> extractExcelContent(fileBytes, false);
                case "text/csv" -> extractCsvContent(fileBytes);
                case "image/png", "image/jpeg", "image/jpg", "image/gif" -> extractImageContentFromMultipart(file);
                default -> extractGenericContent(fileBytes);
            };

            // Add detailed logging for debugging
            log.debug("Content extraction result for {}: {} characters extracted", filename,
                    extractedContent != null ? extractedContent.length() : 0);

            if (extractedContent == null || extractedContent.trim().isEmpty()) {
                log.warn("No content extracted from file: {}, trying fallback method", filename);
                return extractGenericContent(fileBytes);
            }

            return extractedContent;
        }
        catch (Exception e) {
            log.error("Failed to extract content from MultipartFile: {}", filename, e);
            return "Error extracting file content: " + e.getMessage();
        }
    }

    /**
     * Extract text content from file based on its type
     */
    public String extractTextContent(FileAttachmentDTO file) {
        if (file.getContentBase64() == null || file.getContentBase64().isEmpty()) {
            return "No file content available";
        }

        try {
            byte[] fileBytes = Base64.getDecoder().decode(file.getContentBase64());
            String mimeType = file.getType();

            log.debug("Extracting content from file: {} (type: {}, size: {} bytes)", file.getName(), mimeType,
                    fileBytes.length);

            return switch (mimeType) {
                case "application/pdf" -> extractPdfContent(fileBytes);
                case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ->
                    extractWordContent(fileBytes, true);
                case "application/msword" -> extractWordContent(fileBytes, false);
                case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ->
                    extractExcelContent(fileBytes, true);
                case "application/vnd.ms-excel" -> extractExcelContent(fileBytes, false);
                case "text/csv" -> extractCsvContent(fileBytes);
                case "image/png", "image/jpeg", "image/jpg", "image/gif" -> extractImageContent(file);
                default -> extractGenericContent(fileBytes);
            };

        }
        catch (Exception e) {
            log.error("Failed to extract content from file: {}", file.getName(), e);
            return "Error extracting file content: " + e.getMessage();
        }
    }

    /**
     * Extract content from PDF files Supports both traditional text extraction and
     * PDF-to-image conversion for AI vision processing
     */
    private String extractPdfContent(byte[] fileBytes) throws IOException {
        if (convertPdfToImages) {
            log.debug("PDF-to-image conversion is enabled, converting PDF to images for AI vision processing");
            return extractPdfAsImages(fileBytes);
        }
        else {
            log.debug("Using traditional PDF text extraction");
            return extractPdfTextContent(fileBytes);
        }
    }

    /**
     * Extract text content from PDF using traditional text extraction
     */
    private String extractPdfTextContent(byte[] fileBytes) throws IOException {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(fileBytes))) {
            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(document);

            log.debug("Extracted {} characters from PDF using text extraction", text.length());
            return text.trim();
        }
    }

    /**
     * Convert PDF to images and return description for AI vision processing
     */
    private String extractPdfAsImages(byte[] fileBytes) {
        return extractPdfAsImages(fileBytes, null);
    }

    /**
     * Convert PDF to images with optional document ID for export naming
     */
    private String extractPdfAsImages(byte[] fileBytes, String documentId) {
        try {
            // Convert PDF to images with optional export
            List<PdfToImageConverter.PdfPageImage> images = PdfToImageConverter.convertPdfToImages(fileBytes, imageDpi,
                    maxPages, exportImages, exportDir, documentId);

            if (images.isEmpty()) {
                log.warn("PDF-to-image conversion resulted in no images, falling back to text extraction");
                return handlePdfConversionFallback(fileBytes);
            }

            // Generate description for AI processing
            String description = PdfToImageConverter.generatePdfImageDescription(fileBytes, images);

            log.debug("Successfully converted PDF to {} images for AI vision processing", images.size());

            // Add conversion metadata
            StringBuilder result = new StringBuilder(description);
            result.append("\n\n=== CONVERSION METADATA ===\n");
            result.append(String.format("Conversion Settings: %d DPI, max %d pages\n", imageDpi, maxPages));
            result.append(String.format("Total Images: %d\n", images.size()));

            double totalSizeMB = images.stream()
                .mapToDouble(PdfToImageConverter.PdfPageImage::getEstimatedSizeMB)
                .sum();
            result.append(String.format("Estimated Total Image Size: %.2f MB\n", totalSizeMB));

            result.append("\nImage data is encoded in base64 format and ready for AI vision analysis.\n");
            result.append("This approach provides better results for scanned documents, forms, and complex layouts.");

            return result.toString();

        }
        catch (Exception e) {
            log.error("Failed to convert PDF to images: {}", e.getMessage(), e);
            return handlePdfConversionFallback(fileBytes);
        }
    }

    /**
     * Handle fallback when PDF-to-image conversion fails
     */
    private String handlePdfConversionFallback(byte[] fileBytes) {
        if (textFallback) {
            log.debug("Using text extraction fallback for PDF processing");
            try {
                String textContent = extractPdfTextContent(fileBytes);
                return "=== PDF TEXT EXTRACTION (FALLBACK) ===\n"
                        + "PDF-to-image conversion failed or produced no results.\n"
                        + "Falling back to traditional text extraction.\n\n" + textContent;
            }
            catch (IOException e) {
                log.error("Text extraction fallback also failed: {}", e.getMessage(), e);
                return "Error: Both PDF-to-image conversion and text extraction failed: " + e.getMessage();
            }
        }
        else {
            return "Error: PDF-to-image conversion failed and text fallback is disabled: "
                    + "Please enable text fallback or check PDF conversion settings.";
        }
    }

    /**
     * Extract text from Word documents
     */
    private String extractWordContent(byte[] fileBytes, boolean isDocx) throws IOException {
        log.debug("Extracting Word content, isDocx: {}, fileSize: {} bytes", isDocx, fileBytes.length);

        if (isDocx) {
            // Handle .docx files
            try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(fileBytes))) {
                StringBuilder text = new StringBuilder();

                // Extract from paragraphs
                for (XWPFParagraph paragraph : document.getParagraphs()) {
                    String paragraphText = paragraph.getText();
                    if (paragraphText != null && !paragraphText.trim().isEmpty()) {
                        text.append(paragraphText).append("\n");
                    }
                }

                // Extract from tables
                document.getTables().forEach(table -> {
                    table.getRows().forEach(row -> {
                        row.getTableCells().forEach(cell -> {
                            String cellText = cell.getText();
                            if (cellText != null && !cellText.trim().isEmpty()) {
                                text.append(cellText).append("\t");
                            }
                        });
                        text.append("\n");
                    });
                });

                String result = text.toString().trim();
                log.debug("Extracted {} characters from DOCX", result.length());

                if (result.isEmpty()) {
                    log.warn("DOCX document appears to be empty or contains only formatting");
                }

                return result;
            }
            catch (Exception e) {
                log.error("Failed to extract DOCX content using POI", e);
                throw new IOException("Failed to process DOCX file: " + e.getMessage(), e);
            }
        }
        else {
            // Handle .doc files
            try (HWPFDocument document = new HWPFDocument(new ByteArrayInputStream(fileBytes))) {
                WordExtractor extractor = new WordExtractor(document);
                String text = extractor.getText();

                log.debug("Extracted {} characters from DOC", text != null ? text.length() : 0);
                return text != null ? text.trim() : "";

            }
            catch (Exception e) {
                log.error("Failed to extract DOC content using POI", e);
                throw new IOException("Failed to process DOC file: " + e.getMessage(), e);
            }
        }
    }

    /**
     * Extract data from Excel files
     */
    private String extractExcelContent(byte[] fileBytes, boolean isXlsx) throws IOException {
        Workbook workbook = null;

        try {
            if (isXlsx) {
                workbook = new XSSFWorkbook(new ByteArrayInputStream(fileBytes));
            }
            else {
                workbook = new HSSFWorkbook(new ByteArrayInputStream(fileBytes));
            }

            StringBuilder content = new StringBuilder();

            for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                Sheet sheet = workbook.getSheetAt(sheetIndex);
                content.append("Sheet: ").append(sheet.getSheetName()).append("\n");

                for (Row row : sheet) {
                    StringBuilder rowContent = new StringBuilder();
                    for (Cell cell : row) {
                        String cellValue = getCellValueAsString(cell);
                        if (!cellValue.isEmpty()) {
                            rowContent.append(cellValue).append("\t");
                        }
                    }
                    if (rowContent.length() > 0) {
                        content.append(rowContent.toString().trim()).append("\n");
                    }
                }
                content.append("\n");
            }

            log.debug("Extracted {} characters from Excel", content.length());
            return content.toString().trim();

        }
        finally {
            if (workbook != null) {
                workbook.close();
            }
        }
    }

    /**
     * Extract data from CSV files
     */
    private String extractCsvContent(byte[] fileBytes) throws IOException {
        StringBuilder content = new StringBuilder();

        // Try to detect encoding (UTF-8, UTF-8 BOM, or system default)
        String charset = detectCsvCharset(fileBytes);
        String csvText = new String(fileBytes, charset);

        // Remove BOM if present
        if (csvText.startsWith("\uFEFF")) {
            csvText = csvText.substring(1);
        }

        String[] lines = csvText.split("\r?\n");
        for (String line : lines) {
            if (!line.trim().isEmpty()) {
                // Parse CSV line respecting quoted fields
                String[] fields = parseCsvLine(line);
                content.append(String.join("\t", fields)).append("\n");
            }
        }

        log.debug("Extracted {} characters from CSV ({} lines)", content.length(), lines.length);
        return content.toString().trim();
    }

    /**
     * Detect charset for CSV file
     */
    private String detectCsvCharset(byte[] fileBytes) {
        // Check for UTF-8 BOM
        if (fileBytes.length >= 3 && fileBytes[0] == (byte) 0xEF && fileBytes[1] == (byte) 0xBB
                && fileBytes[2] == (byte) 0xBF) {
            return "UTF-8";
        }

        // Check for UTF-16 BOM
        if (fileBytes.length >= 2) {
            if (fileBytes[0] == (byte) 0xFE && fileBytes[1] == (byte) 0xFF) {
                return "UTF-16BE";
            }
            if (fileBytes[0] == (byte) 0xFF && fileBytes[1] == (byte) 0xFE) {
                return "UTF-16LE";
            }
        }

        // Default to UTF-8
        return "UTF-8";
    }

    /**
     * Parse a single CSV line respecting quoted fields
     */
    private String[] parseCsvLine(String line) {
        java.util.List<String> fields = new java.util.ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);

            if (inQuotes) {
                if (c == '"') {
                    // Check for escaped quote
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        field.append('"');
                        i++; // Skip next quote
                    }
                    else {
                        inQuotes = false;
                    }
                }
                else {
                    field.append(c);
                }
            }
            else {
                if (c == '"') {
                    inQuotes = true;
                }
                else if (c == ',') {
                    fields.add(field.toString().trim());
                    field = new StringBuilder();
                }
                else {
                    field.append(c);
                }
            }
        }

        // Add last field
        fields.add(field.toString().trim());

        return fields.toArray(new String[0]);
    }

    /**
     * Handle image files from MultipartFile (return description for AI processing)
     */
    private String extractImageContentFromMultipart(MultipartFile file) {
        try {
            // Get basic file information
            String filename = file.getOriginalFilename();
            String contentType = file.getContentType();
            long fileSize = file.getSize();

            // Try to get image dimensions and metadata
            String imageInfo = extractImageMetadata(file.getBytes());

            return String.format(
                    "=== IMAGE FILE ANALYSIS ===\n" + "File Name: %s\n" + "Content Type: %s\n"
                            + "File Size: %.2f MB (%d bytes)\n" + "%s\n" + "=== CONTENT DESCRIPTION ===\n"
                            + "This is an image file containing visual content for AI analysis.\n"
                            + "The image data is available for AI vision models to analyze and extract information.\n"
                            + "AI models can identify objects, text, people, documents, and other visual elements.\n"
                            + "=== PROCESSING NOTES ===\n" + "- Image data is encoded in base64 format\n"
                            + "- Supports OCR text extraction if document image\n"
                            + "- Compatible with vision-enabled AI models\n"
                            + "- Can be analyzed for document classification and data extraction",
                    filename, contentType, fileSize / (1024.0 * 1024.0), fileSize, imageInfo);
        }
        catch (Exception e) {
            log.warn("Failed to extract detailed image information from {}: {}", file.getOriginalFilename(),
                    e.getMessage());
            return String.format(
                    "Image file: %s\n" + "Type: %s\n" + "Size: %.2f MB\n"
                            + "This is an image file that contains visual content for analysis.\n"
                            + "The image data is available for AI vision models.",
                    file.getOriginalFilename(), file.getContentType(), file.getSize() / (1024.0 * 1024.0));
        }
    }

    /**
     * Handle image files (return description for AI processing)
     */
    private String extractImageContent(FileAttachmentDTO file) {
        try {
            // Get basic file information
            String filename = file.getName();
            String contentType = file.getType();
            String formattedSize = file.getFormattedSize();

            // Try to extract image metadata if base64 data is available
            String imageInfo = "";
            if (file.getContentBase64() != null && !file.getContentBase64().isEmpty()) {
                try {
                    byte[] imageBytes = Base64.getDecoder().decode(file.getContentBase64());
                    imageInfo = extractImageMetadata(imageBytes);
                }
                catch (Exception e) {
                    log.warn("Failed to decode base64 image data for {}: {}", filename, e.getMessage());
                    imageInfo = "Image metadata extraction failed: " + e.getMessage();
                }
            }
            else {
                imageInfo = "Base64 image data not available for detailed analysis";
            }

            return String.format("=== IMAGE FILE ANALYSIS ===\n" + "File Name: %s\n" + "Content Type: %s\n"
                    + "File Size: %s\n" + "%s\n" + "=== CONTENT DESCRIPTION ===\n"
                    + "This is an image file containing visual content for AI analysis.\n"
                    + "The image data is available in base64 format for AI vision models.\n"
                    + "AI models can identify objects, text, people, documents, and other visual elements.\n"
                    + "=== PROCESSING NOTES ===\n" + "- Image data is encoded in base64 format\n"
                    + "- Base64 data length: %d characters\n" + "- Supports OCR text extraction if document image\n"
                    + "- Compatible with vision-enabled AI models\n"
                    + "- Can be analyzed for document classification and data extraction", filename, contentType,
                    formattedSize, imageInfo, file.getContentBase64() != null ? file.getContentBase64().length() : 0);
        }
        catch (Exception e) {
            log.warn("Failed to extract detailed image information from {}: {}", file.getName(), e.getMessage());
            return String.format(
                    "Image file: %s\n" + "Type: %s\n" + "Size: %s\n"
                            + "This is an image file that contains visual content for analysis.\n"
                            + "The image data is available in base64 format for AI vision models.",
                    file.getName(), file.getType(), file.getFormattedSize());
        }
    }

    /**
     * Extract image metadata including dimensions and other properties
     */
    private String extractImageMetadata(byte[] imageBytes) {
        try {
            // Use ImageIO to read image and get basic information
            java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(new ByteArrayInputStream(imageBytes));

            if (image != null) {
                int width = image.getWidth();
                int height = image.getHeight();
                int colorModel = image.getColorModel().getPixelSize();
                String colorSpace = image.getColorModel().getColorSpace().getClass().getSimpleName();

                return String.format(
                        "Image Dimensions: %d x %d pixels\n" + "Color Depth: %d bits\n" + "Color Space: %s\n"
                                + "Aspect Ratio: %.2f\n" + "Total Pixels: %,d",
                        width, height, colorModel, colorSpace, (double) width / height, width * height);
            }
            else {
                return "Unable to read image metadata - possibly corrupted or unsupported format";
            }
        }
        catch (Exception e) {
            log.debug("Failed to extract image metadata: {}", e.getMessage());
            return "Image metadata extraction failed: " + e.getMessage();
        }
    }

    /**
     * Use Apache Tika for generic content extraction
     */
    private String extractGenericContent(byte[] fileBytes) throws IOException {
        try {
            String content = tika.parseToString(new ByteArrayInputStream(fileBytes));
            log.debug("Extracted {} characters using Tika", content.length());
            return content.trim();
        }
        catch (TikaException e) {
            log.warn("Tika failed to parse content, returning fallback message", e);
            return "Content could not be extracted using Tika: " + e.getMessage();
        }
    }

    /**
     * Convert Excel cell value to string
     */
    private String getCellValueAsString(Cell cell) {
        if (cell == null) {
            return "";
        }

        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(cell)) {
                    yield cell.getDateCellValue().toString();
                }
                else {
                    yield String.valueOf(cell.getNumericCellValue());
                }
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> cell.getCellFormula();
            default -> "";
        };
    }

    /**
     * Check if file type supports vision analysis (for AI models with vision
     * capabilities)
     */
    public boolean supportsVisionAnalysis(String mimeType) {
        return mimeType != null && mimeType.startsWith("image/");
    }

    /**
     * Get processing summary for file
     */
    public String getProcessingSummary(FileAttachmentDTO file, String extractedContent) {
        StringBuilder summary = new StringBuilder();
        summary.append("File Processing Summary:\n");
        summary.append("- Name: ").append(file.getName()).append("\n");
        summary.append("- Type: ").append(file.getType()).append("\n");
        summary.append("- Size: ").append(file.getFormattedSize()).append("\n");
        summary.append("- Content Length: ").append(extractedContent.length()).append(" characters\n");
        summary.append("- Supports Vision Analysis: ").append(supportsVisionAnalysis(file.getType())).append("\n");
        summary.append("\nExtracted Content:\n");
        summary.append("---\n");
        summary.append(extractedContent);
        summary.append("\n---\n");

        return summary.toString();
    }

}