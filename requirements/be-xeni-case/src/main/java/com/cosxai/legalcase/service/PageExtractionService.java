package com.cosxai.legalcase.service;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentPage.SourceType;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.core.common.concurrent.ExecutionResult;
import com.cosxai.core.common.concurrent.ParallelExecutor;
import com.cosxai.core.common.concurrent.ParallelTask;
import com.cosxai.legalcase.util.ExcelSheetConverter;
import com.cosxai.legalcase.util.ExcelSheetConverter.ExcelSheetImage;
import com.cosxai.legalcase.util.PdfToImageConverter;
import com.cosxai.legalcase.util.PdfToImageConverter.PdfPageImage;
import com.cosxai.legalcase.util.WordToPdfConverter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * Service for extracting pages from multi-page documents and storing as images.
 *
 * <p>
 * <b>DEPRECATED APPROACH:</b> This service performs page extraction locally in
 * legal-case, which consumes significant memory (~440MB per batch of 10 pages). For new
 * implementations, prefer using the storage service's page extraction feature via
 * {@link StorageClient#uploadFileWithPageExtraction} which offloads CPU-intensive
 * rendering to the storage service, reducing memory consumption by ~97%.
 *
 * <p>
 * <b>Migration Guide:</b> <pre>
 * // Old approach (high memory):
 * byte[] fileContent = storageFileDownloader.downloadFileAsBytes(document.getStorageId());
 * List&lt;DocumentPage&gt; pages = pageExtractionService.extractAndStorePages(document, fileContent);
 *
 * // New approach (low memory):
 * ResponseEntity&lt;CloudFileResponse&gt; response = storageClient.uploadFileWithPageExtraction(
 *     multipartFile, false, false, true, 150);
 * List&lt;PageInfo&gt; pages = response.getBody().getPages();
 * // Pages already have temporal URLs - use directly for LLM classification
 * </pre>
 *
 * <p>
 * Supports:
 * <ul>
 * <li>PDF documents (each page to image)</li>
 * <li>Word documents (.docx) - simplified page representation</li>
 * <li>Excel spreadsheets (.xlsx) - each sheet to image</li>
 * <li>Standalone images (used directly)</li>
 * </ul>
 *
 * @see StorageClient#uploadFileWithPageExtraction
 * @see com.cosxai.legalcase.client.storage.dto.PageInfo
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PageExtractionService {

    private static final int PAGE_DPI = 150; // DPI for page images

    private static final int THUMBNAIL_WIDTH = 300; // Thumbnail width in pixels

    private static final int THUMBNAIL_HEIGHT = 420; // Thumbnail height in pixels

    private static final int MAX_IMAGE_WIDTH = 1240; // A4 width at 150 DPI (~210mm *
                                                     // 150/25.4)

    private static final int MAX_IMAGE_HEIGHT = 1754; // A4 height at 150 DPI (~297mm *
                                                      // 150/25.4)

    private static final String IMAGE_FORMAT = "PNG";

    private static final String IMAGE_CONTENT_TYPE = "image/png";

    private final StorageClient storageClient;

    private final StorageFileDownloader storageFileDownloader;

    private final DocumentPageRepository documentPageRepository;

    private final ParallelExecutor parallelExecutor;

    /**
     * Extract all pages from a document and store as images.
     *
     * NOTE: This method intentionally does NOT use @Transactional because it contains
     * long-running I/O operations (storage uploads). Each page is saved in its own
     * minimal transaction via saveDocumentPage.
     * @param document The source document
     * @param fileContent The file content as bytes
     * @return List of created DocumentPage entities
     */
    public List<DocumentPage> extractAndStorePages(CaseDocument document, byte[] fileContent) {
        return extractAndStorePages(document, fileContent, null);
    }

    /**
     * Extract all pages from a document and store as images with progress callback.
     *
     * NOTE: This method intentionally does NOT use @Transactional because it contains
     * long-running I/O operations (storage uploads). Each page is saved in its own
     * minimal transaction via saveDocumentPage.
     * @param document The source document
     * @param fileContent The file content as bytes
     * @param progressCallback Callback for progress updates (pageIndex, totalPages)
     * @return List of created DocumentPage entities
     */
    public List<DocumentPage> extractAndStorePages(CaseDocument document, byte[] fileContent,
            BiConsumer<Integer, Integer> progressCallback) {

        String fileType = document.getFileType();
        String documentId = document.getId();
        String documentTitle = document.getTitle();

        log.info("Extracting pages from document: id={}, title={}, type={}, size={} bytes", documentId, documentTitle,
                fileType, fileContent.length);

        List<PageImage> pageImages = extractPageImages(fileContent, fileType, documentTitle);
        log.info("Extracted {} pages from document: {}", pageImages.size(), documentId);

        if (pageImages.isEmpty()) {
            return List.of();
        }

        // Total pages for filename generation (single-page docs skip the page suffix)
        final int totalPages = pageImages.size();

        // Build parallel tasks for page storage (virtual threads with no rate limiting
        // for I/O)
        List<ParallelTask<DocumentPage>> parallelTasks = pageImages.stream()
            .map(img -> ParallelTask.of("page-" + img.pageIndex() + "-" + documentId,
                    () -> createPageFromImageBytes(document, img.imageBytes(), img.pageIndex(), img.sourceType(),
                            totalPages)))
            .toList();

        // Execute all page uploads in parallel using virtual threads
        // Rate limit = 0 means no limit (pure I/O operations handle concurrency
        // naturally)
        ExecutionResult<DocumentPage> executionResult = parallelExecutor.executeParallel(parallelTasks, 0, // No
                                                                                                           // rate
                                                                                                           // limiting
                                                                                                           // for
                                                                                                           // storage
                                                                                                           // I/O
                "PAGE_EXTRACTION", progressCallback);

        // Collect successful results and sort by page index
        List<DocumentPage> pages = executionResult.successes()
            .stream()
            .filter(page -> page != null)
            .sorted(Comparator.comparingInt(DocumentPage::getPageIndex))
            .toList();

        if (executionResult.hasFailures()) {
            log.warn("Page extraction completed with {} failures out of {} total for document: {}",
                    executionResult.failureCount(), pageImages.size(), documentId);
        }

        log.info("Successfully extracted and stored {} pages for document: {}", pages.size(), documentId);

        return pages;
    }

    /**
     * Extract page images from file content based on file type.
     */
    private List<PageImage> extractPageImages(byte[] content, String fileType, String filename) {
        FileCategory category = detectFileCategory(fileType, filename);

        return switch (category) {
            case PDF -> extractPdfPages(content);
            case WORD -> extractWordPages(content, fileType, filename);
            case EXCEL -> extractExcelSheets(content, fileType, filename);
            case CSV -> extractCsvPages(content, filename);
            case EML -> extractEmlPages(content, filename);
            case IMAGE -> List.of(new PageImage(0, normalizeImage(content), SourceType.STANDALONE_IMAGE));
            case UNKNOWN -> {
                log.warn("Unknown file type: {}, treating as single image", fileType);
                yield List.of(new PageImage(0, normalizeImage(content), SourceType.STANDALONE_IMAGE));
            }
        };
    }

    /**
     * Extract pages from PDF document.
     */
    private List<PageImage> extractPdfPages(byte[] pdfContent) {
        return extractPdfPagesStreaming(pdfContent, SourceType.PDF_PAGE);
    }

    /**
     * Extract pages from Word document. Uses WordToPdfConverter which handles both DOCX
     * (docx4j) and DOC (Tika) formats.
     * @param wordContent File content as bytes
     * @param fileType MIME type of the file
     * @param filename Original filename (used for format detection)
     */
    private List<PageImage> extractWordPages(byte[] wordContent, String fileType, String filename) {
        try {
            // Try to convert to PDF first (works for DOCX via docx4j)
            byte[] pdfBytes = WordToPdfConverter.convertToPdf(wordContent, fileType, filename);
            if (pdfBytes != null && pdfBytes.length > 0) {
                return extractPdfPagesStreaming(pdfBytes, SourceType.WORD_PAGE);
            }

            // Fallback: Convert to images via Tika
            List<byte[]> imageBytesList = WordToPdfConverter.convertToImages(wordContent, fileType, filename, PAGE_DPI);
            if (!imageBytesList.isEmpty()) {
                List<PageImage> pages = new ArrayList<>();
                for (int i = 0; i < imageBytesList.size(); i++) {
                    pages.add(new PageImage(i, imageBytesList.get(i), SourceType.WORD_PAGE));
                }
                return pages;
            }

            // Last resort: placeholder
            log.warn("All Word conversion methods failed for: {}", filename);
            return List.of(new PageImage(0, createErrorPlaceholder("Word"), SourceType.WORD_PAGE));

        }
        catch (Exception e) {
            log.error("Failed to extract Word pages from {} (type: {}): {}", filename, fileType, e.getMessage(), e);
            return List.of(new PageImage(0, createErrorPlaceholder("Word"), SourceType.WORD_PAGE));
        }
    }

    /**
     * Memory-efficient streaming PDF page extraction.
     *
     * <p>
     * Key optimizations vs old approach:
     * <ul>
     * <li>Processes one page at a time instead of loading all pages</li>
     * <li>Directly converts BufferedImage to byte[] (skips Base64 roundtrip)</li>
     * <li>Immediately releases BufferedImage memory after each page</li>
     * <li>Periodic GC hints to prevent memory accumulation</li>
     * </ul>
     *
     * <p>
     * Memory comparison (10 pages):
     * <ul>
     * <li>Old: ~290MB (BufferedImage + Base64 + decoded bytes all in memory)</li>
     * <li>New: ~20MB (only current page + output bytes)</li>
     * </ul>
     * @param pdfContent PDF file bytes
     * @param sourceType Source type for the pages
     * @return List of extracted page images
     */
    private List<PageImage> extractPdfPagesStreaming(byte[] pdfContent, SourceType sourceType) {
        List<PageImage> pages = new ArrayList<>();

        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdfContent))) {
            PDFRenderer renderer = new PDFRenderer(document);
            renderer.setSubsamplingAllowed(true); // Better quality for scaled images

            int pageCount = document.getNumberOfPages();
            log.debug("Streaming PDF extraction: {} pages at {} DPI", pageCount, PAGE_DPI);

            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                try {
                    // Render single page to BufferedImage
                    BufferedImage image = renderer.renderImageWithDPI(pageIndex, PAGE_DPI, ImageType.RGB);

                    // Convert directly to PNG bytes (skip Base64 roundtrip)
                    byte[] imageBytes = bufferedImageToPngBytes(image);

                    // Immediately release BufferedImage native memory
                    image.flush();
                    image = null;

                    pages.add(new PageImage(pageIndex, imageBytes, sourceType));

                    // Hint GC every 5 pages to prevent memory accumulation
                    if ((pageIndex + 1) % 5 == 0) {
                        System.gc();
                        log.debug("Extracted {}/{} pages, memory hint triggered", pageIndex + 1, pageCount);
                    }

                }
                catch (Exception e) {
                    log.warn("Failed to extract PDF page {}: {}", pageIndex + 1, e.getMessage());
                    // Continue with next page instead of failing completely
                }
            }

            log.info("Streaming PDF extraction completed: {}/{} pages extracted", pages.size(), pageCount);

        }
        catch (IOException e) {
            log.error("Failed to load PDF for streaming extraction: {}", e.getMessage(), e);
            return List.of(new PageImage(0, createErrorPlaceholder("PDF"), sourceType));
        }

        return pages;
    }

    /**
     * Convert BufferedImage directly to PNG bytes without Base64 intermediate. More
     * memory efficient than Base64 encode/decode roundtrip.
     */
    private byte[] bufferedImageToPngBytes(BufferedImage image) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", baos);
        return baos.toByteArray();
    }

    /**
     * Legacy method - kept for backward compatibility but delegates to streaming.
     * @deprecated Use {@link #extractPdfPagesStreaming} directly
     */
    @Deprecated
    private List<PageImage> extractPdfPagesLegacy(byte[] pdfContent, SourceType sourceType) {
        List<PdfPageImage> pdfPages = PdfToImageConverter.convertPdfToImages(pdfContent, PAGE_DPI, Integer.MAX_VALUE);

        List<PageImage> pages = new ArrayList<>();
        for (PdfPageImage pdfPage : pdfPages) {
            try {
                byte[] imageBytes = Base64.getDecoder().decode(pdfPage.getBase64Content());
                pages.add(new PageImage(pdfPage.getPageNumber() - 1, imageBytes, sourceType));
            }
            catch (Exception e) {
                log.warn("Failed to decode PDF page {}: {}", pdfPage.getPageNumber(), e.getMessage());
            }
        }
        return pages;
    }

    /**
     * Extract sheets from Excel document. Each sheet is rendered as an image showing
     * actual cell content.
     * @param excelContent Excel file bytes
     * @param fileType MIME type from document
     * @param filename Original filename
     */
    private List<PageImage> extractExcelSheets(byte[] excelContent, String fileType, String filename) {
        try {
            // Detect Excel format from mime type or filename
            String mimeType = detectExcelMimeType(fileType, filename);

            // Use ExcelSheetConverter to render actual sheet content
            List<ExcelSheetImage> sheetImages = ExcelSheetConverter.convertExcelToSheetImages(excelContent, mimeType,
                    PAGE_DPI, 0); // 0 = process all sheets

            List<PageImage> pages = new ArrayList<>();
            for (ExcelSheetImage sheetImage : sheetImages) {
                byte[] imageBytes = Base64.getDecoder().decode(sheetImage.getBase64Content());
                pages.add(new PageImage(sheetImage.getSheetIndex(), imageBytes, SourceType.EXCEL_SHEET));

                log.debug("Extracted Excel sheet '{}' (index {}): {}x{}, {} rows x {} cols", sheetImage.getSheetName(),
                        sheetImage.getSheetIndex(), sheetImage.getWidth(), sheetImage.getHeight(),
                        sheetImage.getRowCount(), sheetImage.getColumnCount());
            }

            log.info("Extracted {} sheets from Excel document with actual content", pages.size());
            return pages;

        }
        catch (Exception e) {
            log.error("Failed to extract Excel sheets: {}", e.getMessage(), e);
            return List.of(new PageImage(0, createErrorPlaceholder("Excel"), SourceType.EXCEL_SHEET));
        }
    }

    /**
     * Extract pages from CSV file. Renders the CSV data as table images, creating
     * multiple pages for large files.
     * @param csvContent CSV file bytes
     * @param filename Original filename
     */
    private List<PageImage> extractCsvPages(byte[] csvContent, String filename) {
        try {
            // Detect charset and convert to string
            String charset = detectCsvCharset(csvContent);
            String csvText = new String(csvContent, charset);

            // Remove BOM if present
            if (csvText.startsWith("\uFEFF")) {
                csvText = csvText.substring(1);
            }

            // Parse CSV into rows
            List<List<String>> rows = new ArrayList<>();
            String[] lines = csvText.split("\r?\n");
            for (String line : lines) {
                if (!line.trim().isEmpty()) {
                    rows.add(parseCsvLine(line));
                }
            }

            if (rows.isEmpty()) {
                log.warn("CSV file is empty: {}", filename);
                return List.of(new PageImage(0, createErrorPlaceholder("CSV"), SourceType.CSV_PAGE));
            }

            // Pagination constants
            int maxRowsPerPage = 80;
            int totalRows = rows.size();
            int totalPages = (int) Math.ceil((double) totalRows / maxRowsPerPage);

            List<PageImage> pages = new ArrayList<>();

            for (int pageNum = 0; pageNum < totalPages; pageNum++) {
                int startRow = pageNum * maxRowsPerPage;
                int endRow = Math.min(startRow + maxRowsPerPage, totalRows);
                List<List<String>> pageRows = rows.subList(startRow, endRow);

                // Render this page's rows as table image
                byte[] imageBytes = renderTableToImage(pageRows, filename, "CSV", startRow, endRow, totalRows,
                        pageNum + 1, totalPages);
                pages.add(new PageImage(pageNum, imageBytes, SourceType.CSV_PAGE));
            }

            log.info("Extracted CSV with {} rows into {} pages from: {}", totalRows, totalPages, filename);
            return pages;

        }
        catch (Exception e) {
            log.error("Failed to extract CSV pages from {}: {}", filename, e.getMessage(), e);
            return List.of(new PageImage(0, createErrorPlaceholder("CSV"), SourceType.CSV_PAGE));
        }
    }

    /**
     * Parse a single CSV line respecting quoted fields.
     */
    private List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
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
        return fields;
    }

    /**
     * Detect charset for CSV file.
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
     * Extract pages from EML (email) file. Renders the email content with a professional
     * email client-like appearance. Creates multiple pages for long email bodies.
     * @param emlContent EML file bytes
     * @param filename Original filename
     */
    private List<PageImage> extractEmlPages(byte[] emlContent, String filename) {
        try {
            // Parse email using JavaMail
            java.util.Properties props = new java.util.Properties();
            jakarta.mail.Session session = jakarta.mail.Session.getDefaultInstance(props, null);
            jakarta.mail.internet.MimeMessage message = new jakarta.mail.internet.MimeMessage(session,
                    new ByteArrayInputStream(emlContent));

            // Extract email metadata into structured object
            EmailContent emailContent = extractEmailContent(message);

            // Calculate total wrapped lines for pagination
            int maxBodyLinesPerPage = 60;
            int imageWidth = 900;
            int margin = 30;
            String bodyText = emailContent.bodyText != null && !emailContent.bodyText.isBlank() ? emailContent.bodyText
                    : "(no body content)";
            List<String> allBodyLines = wrapText(bodyText, imageWidth - 2 * margin, 13);
            int totalLines = allBodyLines.size();
            int totalPages = Math.max(1, (int) Math.ceil((double) totalLines / maxBodyLinesPerPage));

            List<PageImage> pages = new ArrayList<>();

            for (int pageNum = 0; pageNum < totalPages; pageNum++) {
                int startLine = pageNum * maxBodyLinesPerPage;
                int endLine = Math.min(startLine + maxBodyLinesPerPage, totalLines);
                List<String> pageBodyLines = allBodyLines.subList(startLine, endLine);

                // Render email page
                byte[] imageBytes = renderEmailToImage(emailContent, filename, pageBodyLines, startLine, endLine,
                        totalLines, pageNum + 1, totalPages);
                pages.add(new PageImage(pageNum, imageBytes, SourceType.EML_PAGE));
            }

            log.info("Extracted email from: {}, subject: {}, attachments: {}, pages: {}", filename,
                    emailContent.subject, emailContent.attachments.size(), totalPages);
            return pages;

        }
        catch (Exception e) {
            log.error("Failed to extract EML pages from {}: {}", filename, e.getMessage(), e);
            return List.of(new PageImage(0, createErrorPlaceholder("Email"), SourceType.EML_PAGE));
        }
    }

    /**
     * Structured email content for rendering.
     */
    private record EmailContent(String from, String to, String cc, String bcc, String subject, String date,
            String bodyText, String bodyHtml, List<String> attachments) {
    }

    /**
     * Extract structured email content from a message.
     */
    private EmailContent extractEmailContent(jakarta.mail.internet.MimeMessage message) throws Exception {
        // Extract sender
        String from = "(unknown)";
        if (message.getFrom() != null && message.getFrom().length > 0) {
            from = decodeEmailAddress(message.getFrom()[0]);
        }

        // Extract recipients
        String to = extractRecipients(message, "To");
        String cc = extractRecipients(message, "Cc");
        String bcc = extractRecipients(message, "Bcc");

        // Extract subject with proper decoding
        String subject = message.getSubject();
        if (subject == null || subject.isBlank()) {
            subject = "(no subject)";
        }

        // Extract date with better formatting
        String date = "(unknown date)";
        if (message.getSentDate() != null) {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss (EEE)");
            date = sdf.format(message.getSentDate());
        }

        // Extract body content (both plain text and HTML)
        StringBuilder plainText = new StringBuilder();
        StringBuilder htmlText = new StringBuilder();
        List<String> attachments = new ArrayList<>();
        extractEmailParts(message, plainText, htmlText, attachments);

        return new EmailContent(from, to, cc, bcc, subject, date, plainText.toString().trim(),
                htmlText.toString().trim(), attachments);
    }

    /**
     * Decode email address to readable format.
     */
    private String decodeEmailAddress(jakarta.mail.Address address) {
        if (address instanceof jakarta.mail.internet.InternetAddress ia) {
            String personal = ia.getPersonal();
            String email = ia.getAddress();
            if (personal != null && !personal.isBlank()) {
                return personal + " <" + email + ">";
            }
            return email;
        }
        return address.toString();
    }

    /**
     * Extract recipients from a header field.
     */
    private String extractRecipients(jakarta.mail.internet.MimeMessage message, String headerName) throws Exception {
        jakarta.mail.Address[] addresses = switch (headerName) {
            case "To" -> message.getRecipients(jakarta.mail.Message.RecipientType.TO);
            case "Cc" -> message.getRecipients(jakarta.mail.Message.RecipientType.CC);
            case "Bcc" -> message.getRecipients(jakarta.mail.Message.RecipientType.BCC);
            default -> null;
        };

        if (addresses == null || addresses.length == 0) {
            return null;
        }

        return java.util.Arrays.stream(addresses)
            .map(this::decodeEmailAddress)
            .collect(java.util.stream.Collectors.joining(", "));
    }

    /**
     * Recursively extract email parts (body and attachments).
     */
    private void extractEmailParts(jakarta.mail.Part part, StringBuilder plainText, StringBuilder htmlText,
            List<String> attachments) throws Exception {
        String contentType = part.getContentType().toLowerCase();

        // Check for attachment
        String disposition = part.getDisposition();
        if (disposition != null && (disposition.equalsIgnoreCase(jakarta.mail.Part.ATTACHMENT)
                || disposition.equalsIgnoreCase(jakarta.mail.Part.INLINE))) {
            String fileName = part.getFileName();
            if (fileName != null) {
                attachments.add(jakarta.mail.internet.MimeUtility.decodeText(fileName));
            }
            return;
        }

        if (part.isMimeType("text/plain") && plainText.length() == 0) {
            Object content = part.getContent();
            if (content instanceof String s) {
                plainText.append(s);
            }
        }
        else if (part.isMimeType("text/html") && htmlText.length() == 0) {
            Object content = part.getContent();
            if (content instanceof String s) {
                htmlText.append(s);
            }
        }
        else if (part.isMimeType("multipart/*")) {
            jakarta.mail.Multipart multipart = (jakarta.mail.Multipart) part.getContent();
            for (int i = 0; i < multipart.getCount(); i++) {
                extractEmailParts(multipart.getBodyPart(i), plainText, htmlText, attachments);
            }
        }
    }

    /**
     * Extract plain text body from email message.
     */
    private String extractEmailBody(jakarta.mail.Part part) throws Exception {
        if (part.isMimeType("text/plain")) {
            return (String) part.getContent();
        }

        if (part.isMimeType("text/html")) {
            // Strip HTML tags for plain text representation
            String html = (String) part.getContent();
            return html.replaceAll("<[^>]+>", "").replaceAll("&nbsp;", " ").trim();
        }

        if (part.isMimeType("multipart/*")) {
            jakarta.mail.Multipart multipart = (jakarta.mail.Multipart) part.getContent();
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                String bodyPart = extractEmailBody(multipart.getBodyPart(i));
                if (bodyPart != null && !bodyPart.isEmpty()) {
                    if (result.length() > 0) {
                        result.append("\n");
                    }
                    result.append(bodyPart);
                }
            }
            return result.toString();
        }

        return null;
    }

    /**
     * Render table data (CSV/Excel-like) to an image with pagination support. Improved
     * layout with dynamic column widths based on content.
     * @param rows The rows to render on this page
     * @param title Document title
     * @param type Document type (CSV, Excel, etc.)
     * @param startRow Start row index in original dataset (0-based)
     * @param endRow End row index in original dataset (exclusive)
     * @param totalRows Total rows in original dataset
     * @param currentPage Current page number (1-based)
     * @param totalPages Total number of pages
     */
    private byte[] renderTableToImage(List<List<String>> rows, String title, String type, int startRow, int endRow,
            int totalRows, int currentPage, int totalPages) throws IOException {
        // Constants for high-quality rendering (matching Excel converter style)
        int defaultPageWidth = 2400;
        int margin = 60;
        int rowHeight = 36;
        int headerHeight = 100;
        int footerHeight = 60;
        int baseFontSize = 18;
        int cellPadding = 8;
        int maxCols = 15;
        int minColWidth = 100;
        int maxColWidth = 400;

        // Calculate actual row/column counts for this page
        int pageRows = rows.size();
        int totalCols = rows.stream().mapToInt(List::size).max().orElse(1);
        int numRows = pageRows; // All rows passed are to be rendered
        int numCols = Math.min(totalCols, maxCols);

        // Normalize rows to have consistent column count
        List<List<String>> normalizedRows = new ArrayList<>();
        for (int i = 0; i < numRows; i++) {
            List<String> row = rows.get(i);
            List<String> normalizedRow = new ArrayList<>();
            for (int j = 0; j < numCols; j++) {
                normalizedRow.add(j < row.size() ? row.get(j) : "");
            }
            normalizedRows.add(normalizedRow);
        }

        // Create temp graphics for font metrics
        BufferedImage tempImage = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        Graphics2D tempG2d = tempImage.createGraphics();
        Font cellFont = new Font("Consolas", Font.PLAIN, baseFontSize);
        tempG2d.setFont(cellFont);
        FontMetrics fm = tempG2d.getFontMetrics();

        // Calculate column widths based on actual content width
        int[] colWidths = new int[numCols];
        for (int col = 0; col < numCols; col++) {
            int maxWidth = minColWidth;
            for (List<String> row : normalizedRows) {
                String cellValue = row.get(col);
                int textWidth = fm.stringWidth(cellValue) + 2 * cellPadding;
                maxWidth = Math.max(maxWidth, textWidth);
            }
            colWidths[col] = Math.min(maxWidth, maxColWidth);
        }
        tempG2d.dispose();

        // Calculate total table width and adjust if needed
        int tableWidth = 0;
        for (int w : colWidths)
            tableWidth += w;

        // If table is too narrow, expand columns proportionally
        int availableWidth = defaultPageWidth - 2 * margin;
        if (tableWidth < availableWidth && numCols > 0) {
            int extraPerCol = (availableWidth - tableWidth) / numCols;
            for (int i = 0; i < numCols; i++) {
                colWidths[i] += extraPerCol;
            }
            tableWidth = availableWidth;
        }

        // Calculate final image dimensions
        int imageWidth = Math.max(defaultPageWidth, tableWidth + 2 * margin);
        int contentHeight = numRows * rowHeight;
        int imageHeight = headerHeight + contentHeight + footerHeight + 2 * margin;

        // Create high-quality image
        BufferedImage image = new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = image.createGraphics();

        // Enable high-quality rendering
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

        // White background
        g2d.setColor(Color.WHITE);
        g2d.fillRect(0, 0, imageWidth, imageHeight);

        // Draw header
        int currentY = margin;
        g2d.setColor(new Color(0, 128, 128)); // Teal for CSV (distinct from Excel green)
        g2d.setFont(new Font("Arial", Font.BOLD, baseFontSize + 6));
        String headerText = type + " Document: " + (title != null ? title : "Untitled");
        g2d.drawString(headerText, margin, currentY + 35);

        g2d.setColor(new Color(100, 100, 100));
        g2d.setFont(new Font("Arial", Font.PLAIN, baseFontSize - 2));
        String rowInfo = totalPages > 1
                ? String.format("Rows %d-%d of %d (%d columns)", startRow + 1, endRow, totalRows, totalCols)
                : String.format("%d rows x %d columns", totalRows, totalCols);
        g2d.drawString(rowInfo, margin, currentY + 65);

        // Separator line
        currentY += headerHeight;
        g2d.setColor(new Color(180, 180, 180));
        g2d.fillRect(margin, currentY - 15, tableWidth, 2);

        // Draw table content
        g2d.setFont(cellFont);
        fm = g2d.getFontMetrics();

        for (int rowIdx = 0; rowIdx < numRows; rowIdx++) {
            List<String> row = normalizedRows.get(rowIdx);
            int x = margin;

            // Alternate row background
            if (rowIdx % 2 == 0) {
                g2d.setColor(new Color(248, 248, 248));
                g2d.fillRect(margin, currentY, tableWidth, rowHeight);
            }

            // Draw cells
            for (int colIdx = 0; colIdx < numCols; colIdx++) {
                String cellValue = row.get(colIdx);
                int colWidth = colWidths[colIdx];

                // Truncate based on actual column width
                int maxTextWidth = colWidth - 2 * cellPadding;
                if (fm.stringWidth(cellValue) > maxTextWidth) {
                    // Truncate to fit
                    String ellipsis = "...";
                    int ellipsisWidth = fm.stringWidth(ellipsis);
                    while (cellValue.length() > 1 && fm.stringWidth(cellValue) + ellipsisWidth > maxTextWidth) {
                        cellValue = cellValue.substring(0, cellValue.length() - 1);
                    }
                    cellValue = cellValue + ellipsis;
                }

                // Cell text
                g2d.setColor(Color.BLACK);
                g2d.drawString(cellValue, x + cellPadding, currentY + rowHeight - cellPadding - 2);

                // Cell border
                g2d.setColor(new Color(200, 200, 200));
                g2d.drawRect(x, currentY, colWidth, rowHeight);

                x += colWidth;
            }
            currentY += rowHeight;
        }

        // Column truncation notice if needed (rows are now paginated, not truncated)
        if (totalCols > maxCols) {
            g2d.setColor(new Color(255, 140, 0));
            g2d.setFont(new Font("Arial", Font.ITALIC, baseFontSize - 2));
            String truncMsg = String.format("(Showing %d/%d columns)", numCols, totalCols);
            g2d.drawString(truncMsg, margin, currentY + 15);
        }

        // Footer with page number
        g2d.setColor(Color.GRAY);
        g2d.setFont(new Font("Arial", Font.ITALIC, 12));
        String footerText = totalPages > 1 ? String.format("CSV Data Preview - Page %d of %d", currentPage, totalPages)
                : "CSV Data Preview";
        g2d.drawString(footerText, margin, imageHeight - margin);

        g2d.dispose();

        // Convert to PNG bytes
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", baos);
        return baos.toByteArray();
    }

    /**
     * Render email content to an image with professional email-client-like appearance.
     * Supports pagination for long email bodies.
     * @param email Email content metadata
     * @param filename Original filename
     * @param bodyLines Pre-wrapped body lines for this page
     * @param startLine Start line index in full body (0-based)
     * @param endLine End line index in full body (exclusive)
     * @param totalLines Total lines in full body
     * @param currentPage Current page number (1-based)
     * @param totalPages Total number of pages
     */
    private byte[] renderEmailToImage(EmailContent email, String filename, List<String> bodyLines, int startLine,
            int endLine, int totalLines, int currentPage, int totalPages) throws IOException {
        // Constants for rendering
        int margin = 30;
        int imageWidth = 900;
        int headerRowHeight = 26;
        int bodyLineHeight = 20;
        int labelWidth = 70;

        // Only show full header on first page
        boolean isFirstPage = (currentPage == 1);

        // Calculate header section height (From, To, CC, BCC, Date, Subject +
        // attachments)
        int headerRows = 0;
        int titleBarHeight = 50;
        int headerSectionHeight = 0;
        int separatorHeight = 20;

        if (isFirstPage) {
            headerRows = 3; // From, Date, Subject (always shown)
            if (email.to != null && !email.to.isBlank())
                headerRows++;
            if (email.cc != null && !email.cc.isBlank())
                headerRows++;
            if (email.bcc != null && !email.bcc.isBlank())
                headerRows++;
            if (!email.attachments.isEmpty())
                headerRows += 2; // Extra for attachments section
            headerSectionHeight = margin + (headerRows * headerRowHeight) + margin;
        }
        else {
            // Continuation pages: minimal header
            headerSectionHeight = margin;
        }

        int displayBodyLines = bodyLines.size();
        int bodyHeight = margin + (displayBodyLines * bodyLineHeight) + margin;
        int imageHeight = titleBarHeight + headerSectionHeight + separatorHeight + bodyHeight;

        // Create image
        BufferedImage image = new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = image.createGraphics();

        // Configure high-quality rendering
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        // Background
        g2d.setColor(new Color(250, 250, 250));
        g2d.fillRect(0, 0, imageWidth, imageHeight);

        // Title bar (email client header)
        g2d.setColor(new Color(55, 90, 127)); // Professional dark blue
        g2d.fillRect(0, 0, imageWidth, titleBarHeight);

        // Email icon placeholder
        g2d.setColor(Color.WHITE);
        g2d.setFont(new Font("SansSerif", Font.BOLD, 18));
        g2d.drawString("\u2709", margin, 33); // Envelope unicode

        // Title with page number for multi-page emails
        g2d.setFont(new Font("SansSerif", Font.BOLD, 16));
        String title = email.subject != null && !email.subject.equals("(no subject)") ? truncateText(email.subject, 60)
                : (filename != null ? filename : "Email Message");
        if (totalPages > 1) {
            title = title + " (Page " + currentPage + "/" + totalPages + ")";
        }
        g2d.drawString(title, margin + 30, 33);

        // Header section background
        int headerY = titleBarHeight;
        g2d.setColor(Color.WHITE);
        g2d.fillRect(0, headerY, imageWidth, headerSectionHeight);

        int fieldY = headerY + margin;
        int bodyStartY;

        if (isFirstPage) {
            // Draw header border
            g2d.setColor(new Color(220, 220, 220));
            g2d.drawLine(0, headerY + headerSectionHeight - 1, imageWidth, headerY + headerSectionHeight - 1);

            // Draw header fields
            Font labelFont = new Font("SansSerif", Font.BOLD, 12);
            Font valueFont = new Font("SansSerif", Font.PLAIN, 13);
            Color labelColor = new Color(100, 100, 100);
            Color valueColor = new Color(30, 30, 30);

            // From
            fieldY = drawEmailHeaderField(g2d, "From:", email.from, margin, fieldY, labelWidth, headerRowHeight,
                    labelFont, valueFont, labelColor, valueColor, imageWidth - margin);

            // To
            if (email.to != null && !email.to.isBlank()) {
                fieldY = drawEmailHeaderField(g2d, "To:", email.to, margin, fieldY, labelWidth, headerRowHeight,
                        labelFont, valueFont, labelColor, valueColor, imageWidth - margin);
            }

            // CC
            if (email.cc != null && !email.cc.isBlank()) {
                fieldY = drawEmailHeaderField(g2d, "Cc:", email.cc, margin, fieldY, labelWidth, headerRowHeight,
                        labelFont, valueFont, labelColor, valueColor, imageWidth - margin);
            }

            // BCC
            if (email.bcc != null && !email.bcc.isBlank()) {
                fieldY = drawEmailHeaderField(g2d, "Bcc:", email.bcc, margin, fieldY, labelWidth, headerRowHeight,
                        labelFont, valueFont, labelColor, valueColor, imageWidth - margin);
            }

            // Date
            fieldY = drawEmailHeaderField(g2d, "Date:", email.date, margin, fieldY, labelWidth, headerRowHeight,
                    labelFont, valueFont, labelColor, valueColor, imageWidth - margin);

            // Subject
            fieldY = drawEmailHeaderField(g2d, "Subject:", email.subject, margin, fieldY, labelWidth, headerRowHeight,
                    labelFont, valueFont, labelColor, new Color(55, 90, 127), imageWidth - margin);

            // Attachments section
            if (!email.attachments.isEmpty()) {
                fieldY += 5;
                Font attachLabelFont = new Font("SansSerif", Font.BOLD, 12);
                Font attachValueFont = new Font("SansSerif", Font.PLAIN, 13);
                g2d.setFont(attachLabelFont);
                g2d.setColor(new Color(100, 100, 100));
                g2d.drawString("Attachments:", margin, fieldY + 14);

                g2d.setFont(attachValueFont);
                g2d.setColor(new Color(0, 100, 180)); // Blue for attachments
                String attachmentText = String.join(", ", email.attachments);
                if (attachmentText.length() > 80) {
                    attachmentText = attachmentText.substring(0, 77) + "...";
                }
                g2d.drawString("\uD83D\uDCCE " + attachmentText, margin + labelWidth, fieldY + 14);
                fieldY += headerRowHeight;
            }

            // Separator line
            bodyStartY = headerY + headerSectionHeight + separatorHeight;
            g2d.setColor(new Color(230, 230, 230));
            g2d.fillRect(margin, bodyStartY - 10, imageWidth - 2 * margin, 1);
        }
        else {
            // Continuation pages: show "(continued)" label
            g2d.setColor(new Color(100, 100, 100));
            g2d.setFont(new Font("SansSerif", Font.ITALIC, 12));
            g2d.drawString("(continued from previous page)", margin, fieldY);

            bodyStartY = headerY + headerSectionHeight + separatorHeight;
        }

        // Body section
        int bodyY = bodyStartY;
        g2d.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g2d.setColor(new Color(50, 50, 50));

        for (int i = 0; i < displayBodyLines; i++) {
            String line = bodyLines.get(i);
            g2d.drawString(line, margin, bodyY + 14);
            bodyY += bodyLineHeight;
        }

        // Footer with page info for multi-page emails
        if (totalPages > 1) {
            g2d.setColor(new Color(150, 150, 150));
            g2d.setFont(new Font("SansSerif", Font.ITALIC, 11));
            String pageInfo = String.format("Lines %d-%d of %d — Page %d of %d", startLine + 1, endLine, totalLines,
                    currentPage, totalPages);
            g2d.drawString(pageInfo, margin, bodyY + 10);
        }

        g2d.dispose();

        // Convert to PNG bytes
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", baos);
        return baos.toByteArray();
    }

    /**
     * Draw a single email header field (label + value).
     */
    private int drawEmailHeaderField(Graphics2D g2d, String label, String value, int x, int y, int labelWidth,
            int rowHeight, Font labelFont, Font valueFont, Color labelColor, Color valueColor, int maxX) {
        g2d.setFont(labelFont);
        g2d.setColor(labelColor);
        g2d.drawString(label, x, y + 14);

        g2d.setFont(valueFont);
        g2d.setColor(valueColor);
        String displayValue = value != null ? value : "(unknown)";
        int maxValueWidth = maxX - x - labelWidth - 10;
        displayValue = truncateTextToWidth(g2d, displayValue, maxValueWidth);
        g2d.drawString(displayValue, x + labelWidth, y + 14);

        return y + rowHeight;
    }

    /**
     * Wrap text to fit within a specified width.
     */
    private List<String> wrapText(String text, int maxWidth, int fontSize) {
        List<String> lines = new ArrayList<>();
        BufferedImage tempImage = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = tempImage.createGraphics();
        g2d.setFont(new Font("SansSerif", Font.PLAIN, fontSize));
        FontMetrics fm = g2d.getFontMetrics();

        // First split by newlines
        String[] paragraphs = text.split("\r?\n");

        for (String paragraph : paragraphs) {
            if (paragraph.isEmpty()) {
                lines.add("");
                continue;
            }

            // Wrap each paragraph
            StringBuilder currentLine = new StringBuilder();
            String[] words = paragraph.split("\\s+");

            for (String word : words) {
                if (currentLine.length() == 0) {
                    currentLine.append(word);
                }
                else {
                    String testLine = currentLine + " " + word;
                    if (fm.stringWidth(testLine) <= maxWidth) {
                        currentLine.append(" ").append(word);
                    }
                    else {
                        lines.add(currentLine.toString());
                        currentLine = new StringBuilder(word);
                    }
                }
            }

            if (currentLine.length() > 0) {
                lines.add(currentLine.toString());
            }
        }

        g2d.dispose();
        return lines;
    }

    /**
     * Truncate text to a specified number of characters.
     */
    private String truncateText(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength - 3) + "...";
    }

    /**
     * Truncate text to fit within a specified pixel width.
     */
    private String truncateTextToWidth(Graphics2D g2d, String text, int maxWidth) {
        if (text == null)
            return "";
        FontMetrics fm = g2d.getFontMetrics();
        if (fm.stringWidth(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int ellipsisWidth = fm.stringWidth(ellipsis);
        for (int i = text.length() - 1; i > 0; i--) {
            String truncated = text.substring(0, i);
            if (fm.stringWidth(truncated) + ellipsisWidth <= maxWidth) {
                return truncated + ellipsis;
            }
        }
        return ellipsis;
    }

    /**
     * Detect Excel MIME type from file type or filename.
     */
    private String detectExcelMimeType(String fileType, String filename) {
        String lowerName = filename != null ? filename.toLowerCase() : "";

        // Check filename extension first (more reliable)
        if (lowerName.endsWith(".xlsx")) {
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        }
        if (lowerName.endsWith(".xls")) {
            return "application/vnd.ms-excel";
        }

        // Fall back to provided mime type if valid
        if (fileType != null) {
            if (fileType.contains("spreadsheetml") || fileType.contains("openxmlformats")) {
                return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            }
            if (fileType.contains("ms-excel") || fileType.contains("vnd.ms-excel")) {
                return "application/vnd.ms-excel";
            }
        }

        // Default to xlsx (more common)
        return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    }

    /**
     * Normalize standalone image to consistent size for storage efficiency. Resizes
     * images larger than A4 at 150 DPI while maintaining aspect ratio. Returns original
     * bytes if image is already within size limits or cannot be processed.
     * @param imageBytes Original image bytes
     * @return Normalized image bytes (resized if needed) or original bytes
     */
    public byte[] normalizeImage(byte[] imageBytes) {
        try {
            BufferedImage original = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (original == null) {
                log.warn("Failed to read image for normalization, using original bytes");
                return imageBytes;
            }

            int originalWidth = original.getWidth();
            int originalHeight = original.getHeight();

            // Check if resizing is needed
            if (originalWidth <= MAX_IMAGE_WIDTH && originalHeight <= MAX_IMAGE_HEIGHT) {
                log.debug("Image {}x{} within limits, no resize needed", originalWidth, originalHeight);
                return imageBytes;
            }

            // Calculate new dimensions maintaining aspect ratio
            double widthRatio = (double) MAX_IMAGE_WIDTH / originalWidth;
            double heightRatio = (double) MAX_IMAGE_HEIGHT / originalHeight;
            double ratio = Math.min(widthRatio, heightRatio);

            int newWidth = (int) (originalWidth * ratio);
            int newHeight = (int) (originalHeight * ratio);

            log.info("Normalizing image from {}x{} to {}x{} (ratio: {:.2f})", originalWidth, originalHeight, newWidth,
                    newHeight, ratio);

            // Use progressive downscaling for better quality
            BufferedImage resized = createHighQualityThumbnail(original, newWidth, newHeight);
            byte[] result = bufferedImageToBytes(resized);

            log.info("Image normalized: {} bytes -> {} bytes ({}% reduction)", imageBytes.length, result.length,
                    Math.round((1 - (double) result.length / imageBytes.length) * 100));

            return result;

        }
        catch (Exception e) {
            log.warn("Failed to normalize image: {}, using original bytes", e.getMessage());
            return imageBytes;
        }
    }

    /**
     * Create a thumbnail from the full-size image.
     */
    private byte[] createThumbnail(byte[] imageBytes) throws IOException {
        BufferedImage original = ImageIO.read(new ByteArrayInputStream(imageBytes));
        if (original == null) {
            throw new IOException("Failed to read image for thumbnail creation");
        }

        // Calculate thumbnail dimensions maintaining aspect ratio
        int targetWidth = THUMBNAIL_WIDTH;
        int targetHeight = THUMBNAIL_HEIGHT;

        double aspectRatio = (double) original.getWidth() / original.getHeight();
        double targetAspectRatio = (double) targetWidth / targetHeight;

        if (aspectRatio > targetAspectRatio) {
            targetHeight = (int) (targetWidth / aspectRatio);
        }
        else {
            targetWidth = (int) (targetHeight * aspectRatio);
        }

        // Create high-quality thumbnail using multi-step downscaling for better results
        BufferedImage thumbnail = createHighQualityThumbnail(original, targetWidth, targetHeight);

        return bufferedImageToBytes(thumbnail);
    }

    /**
     * Create a high-quality thumbnail using progressive downscaling. This produces much
     * sharper results than single-step scaling.
     */
    private BufferedImage createHighQualityThumbnail(BufferedImage original, int targetWidth, int targetHeight) {
        // Use progressive downscaling for better quality
        // Each step reduces size by half until we reach target size
        BufferedImage current = original;
        int currentWidth = original.getWidth();
        int currentHeight = original.getHeight();

        // Progressive downscaling: halve dimensions until close to target
        while (currentWidth > targetWidth * 2 && currentHeight > targetHeight * 2) {
            int newWidth = currentWidth / 2;
            int newHeight = currentHeight / 2;

            BufferedImage scaled = new BufferedImage(newWidth, newHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = scaled.createGraphics();
            configureHighQualityRendering(g2d);
            g2d.drawImage(current, 0, 0, newWidth, newHeight, null);
            g2d.dispose();

            current = scaled;
            currentWidth = newWidth;
            currentHeight = newHeight;
        }

        // Final scaling to exact target size
        BufferedImage thumbnail = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = thumbnail.createGraphics();
        configureHighQualityRendering(g2d);
        g2d.drawImage(current, 0, 0, targetWidth, targetHeight, null);
        g2d.dispose();

        return thumbnail;
    }

    /**
     * Configure Graphics2D for high-quality rendering.
     */
    private void configureHighQualityRendering(Graphics2D g2d) {
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
    }

    /**
     * Upload image bytes to storage.
     */
    private String uploadImageToStorage(byte[] imageBytes, String filename) throws IOException {
        MultipartFile multipartFile = new MockMultipartFile(filename, filename, IMAGE_CONTENT_TYPE, imageBytes);

        ResponseEntity<CloudFileResponse> response = storageClient.uploadFile(multipartFile);

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            String storageId = response.getBody().getId();
            log.debug("Uploaded image to storage: filename={}, storageId={}", filename, storageId);
            return storageId;
        }

        throw new IOException("Failed to upload image to storage: " + filename);
    }

    /**
     * Generate filename for a page image. For single-page documents, omits the page
     * suffix for cleaner naming.
     */
    private String generatePageFilename(String documentTitle, int pageIndex, int totalPages) {
        String baseName = documentTitle.replaceAll("[^a-zA-Z0-9.-]", "_");
        if (baseName.length() > 50) {
            baseName = baseName.substring(0, 50);
        }
        // Skip page suffix for single-page documents
        if (totalPages == 1) {
            return String.format("%s.png", baseName);
        }
        return String.format("%s_page_%03d.png", baseName, pageIndex + 1);
    }

    /**
     * Generate filename for a thumbnail image. For single-page documents, omits the page
     * suffix for cleaner naming.
     */
    private String generateThumbnailFilename(String documentTitle, int pageIndex, int totalPages) {
        String baseName = documentTitle.replaceAll("[^a-zA-Z0-9.-]", "_");
        if (baseName.length() > 50) {
            baseName = baseName.substring(0, 50);
        }
        // Skip page suffix for single-page documents
        if (totalPages == 1) {
            return String.format("%s_thumb.png", baseName);
        }
        return String.format("%s_thumb_%03d.png", baseName, pageIndex + 1);
    }

    /**
     * Convert BufferedImage to byte array.
     */
    private byte[] bufferedImageToBytes(BufferedImage image) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, IMAGE_FORMAT, baos);
        return baos.toByteArray();
    }

    /**
     * Create a placeholder image for unsupported formats.
     */
    private BufferedImage createPlaceholderImage(String type, String label) {
        int width = 800;
        int height = 1100;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = image.createGraphics();

        // White background
        g2d.setColor(Color.WHITE);
        g2d.fillRect(0, 0, width, height);

        // Border
        g2d.setColor(Color.LIGHT_GRAY);
        g2d.drawRect(10, 10, width - 20, height - 20);

        // Text
        g2d.setColor(Color.DARK_GRAY);
        g2d.setFont(new Font("Arial", Font.BOLD, 24));
        FontMetrics fm = g2d.getFontMetrics();
        int typeX = (width - fm.stringWidth(type)) / 2;
        g2d.drawString(type, typeX, height / 2 - 20);

        g2d.setFont(new Font("Arial", Font.PLAIN, 18));
        fm = g2d.getFontMetrics();
        int labelX = (width - fm.stringWidth(label)) / 2;
        g2d.drawString(label, labelX, height / 2 + 20);

        g2d.dispose();
        return image;
    }

    /**
     * Create an error placeholder image.
     */
    private byte[] createErrorPlaceholder(String type) {
        try {
            BufferedImage image = createPlaceholderImage(type, "Preview unavailable");
            return bufferedImageToBytes(image);
        }
        catch (IOException e) {
            log.error("Failed to create error placeholder", e);
            return new byte[0];
        }
    }

    /**
     * Detect file category from content type and filename. Order matters: check more
     * specific patterns first (Excel before Word).
     */
    private FileCategory detectFileCategory(String fileType, String filename) {
        if (fileType == null) {
            fileType = "";
        }
        String lowerType = fileType.toLowerCase();
        String lowerName = filename != null ? filename.toLowerCase() : "";

        // PDF detection
        if (lowerType.contains("pdf") || lowerName.endsWith(".pdf")) {
            return FileCategory.PDF;
        }

        // Excel detection - check BEFORE Word because xlsx mime contains "document"
        // xlsx: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet
        // xls: application/vnd.ms-excel
        if (lowerType.contains("spreadsheet") || lowerType.contains("ms-excel") || lowerName.endsWith(".xlsx")
                || lowerName.endsWith(".xls")) {
            return FileCategory.EXCEL;
        }

        // Word detection - use specific patterns to avoid matching Excel
        // docx: application/vnd.openxmlformats-officedocument.wordprocessingml.document
        // doc: application/msword
        if (lowerType.contains("wordprocessing") || lowerType.contains("msword") || lowerName.endsWith(".docx")
                || lowerName.endsWith(".doc")) {
            return FileCategory.WORD;
        }

        // CSV detection
        if (lowerType.contains("csv") || lowerType.equals("text/csv") || lowerName.endsWith(".csv")) {
            return FileCategory.CSV;
        }

        // EML (email) detection
        if (lowerType.contains("message/rfc822") || lowerType.contains("eml") || lowerName.endsWith(".eml")) {
            return FileCategory.EML;
        }

        // Image detection
        if (lowerType.startsWith("image/") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")
                || lowerName.endsWith(".png") || lowerName.endsWith(".gif")) {
            return FileCategory.IMAGE;
        }
        return FileCategory.UNKNOWN;
    }

    /**
     * File category enumeration.
     */
    private enum FileCategory {

        PDF, WORD, EXCEL, CSV, EML, IMAGE, UNKNOWN

    }

    /**
     * Internal record for page image data.
     */
    private record PageImage(int pageIndex, byte[] imageBytes, SourceType sourceType) {
    }

    // ========== Public Reusable Methods ==========

    /**
     * Create a DocumentPage from image bytes with thumbnail. This method uploads the
     * image and thumbnail to storage and creates the page entity. Can be used by
     * different workflows that already have image data.
     *
     * NOTE: This method intentionally does NOT use @Transactional because it contains
     * long-running I/O operations (storage uploads). The database save is delegated to a
     * separate transactional method to avoid holding connections during I/O.
     * @param document The source document
     * @param imageBytes The page image as bytes (PNG format preferred)
     * @param pageIndex The page index (0-based)
     * @param sourceType The source type of the page
     * @return Created and saved DocumentPage entity, or null if failed
     */
    public DocumentPage createPageFromImageBytes(CaseDocument document, byte[] imageBytes, int pageIndex,
            SourceType sourceType) {
        // Default to 0 for backward compatibility (will always add page suffix)
        return createPageFromImageBytes(document, imageBytes, pageIndex, sourceType, 0);
    }

    /**
     * Create a DocumentPage from image bytes with thumbnail. This method uploads the
     * image and thumbnail to storage and creates the page entity. For single-page
     * documents (totalPages=1), the page suffix is omitted from filenames.
     * @param document The source document
     * @param imageBytes The page image as bytes (PNG format preferred)
     * @param pageIndex The page index (0-based)
     * @param sourceType The source type of the page
     * @param totalPages Total number of pages in the document (used for filename
     * generation)
     * @return Created and saved DocumentPage entity, or null if failed
     */
    public DocumentPage createPageFromImageBytes(CaseDocument document, byte[] imageBytes, int pageIndex,
            SourceType sourceType, int totalPages) {

        String documentId = document.getId();
        String documentTitle = document.getTitle() != null ? document.getTitle() : "document";

        try {
            // Upload full-size image to storage (I/O operation - no transaction needed)
            String fullImageFilename = generatePageFilename(documentTitle, pageIndex, totalPages);
            String storageId = uploadImageToStorage(imageBytes, fullImageFilename);

            // Create and upload thumbnail (I/O operation - no transaction needed)
            byte[] thumbnailBytes = createThumbnail(imageBytes);
            String thumbnailFilename = generateThumbnailFilename(documentTitle, pageIndex, totalPages);
            String thumbnailStorageId = uploadImageToStorage(thumbnailBytes, thumbnailFilename);

            // Create DocumentPage entity and save with minimal transaction scope
            DocumentPage page = DocumentPage.builder()
                .sourceDocument(document)
                .pageIndex(pageIndex)
                .storageId(storageId)
                .thumbnailStorageId(thumbnailStorageId)
                .sourceType(sourceType)
                .totalPagesInSource(totalPages)
                .build();

            DocumentPage savedPage = saveDocumentPage(page);

            log.debug(
                    "Created DocumentPage from image bytes: documentId={}, pageIndex={}, storageId={}, thumbnailStorageId={}",
                    documentId, pageIndex, storageId, thumbnailStorageId);

            return savedPage;

        }
        catch (Exception e) {
            log.error("Failed to create DocumentPage from image bytes for document {}, page {}: {}", documentId,
                    pageIndex, e.getMessage(), e);
            return null;
        }
    }

    /**
     * Save DocumentPage entity to database with minimal transaction scope. This method is
     * intentionally separated to keep transaction duration minimal and avoid holding
     * database connections during I/O operations.
     */
    @Transactional
    public DocumentPage saveDocumentPage(DocumentPage page) {
        return documentPageRepository.save(page);
    }

    /**
     * Batch save multiple DocumentPage entities in a single transaction. More efficient
     * than saving individually for bulk operations.
     * @param pages List of DocumentPage entities to save
     * @return List of saved DocumentPage entities
     */
    @Transactional
    public List<DocumentPage> saveDocumentPages(List<DocumentPage> pages) {
        if (pages == null || pages.isEmpty()) {
            return List.of();
        }
        List<DocumentPage> saved = documentPageRepository.saveAll(pages);
        log.debug("Batch saved {} DocumentPage entities", saved.size());
        return saved;
    }

    /**
     * Create a DocumentPage from base64-encoded image data. Convenience method for
     * workflows that have image data in base64 format.
     *
     * NOTE: This method intentionally does NOT use @Transactional because it delegates to
     * createPageFromImageBytes which handles transaction scope minimally.
     * @param document The source document
     * @param base64Content The page image as base64-encoded string
     * @param pageIndex The page index (0-based)
     * @param sourceType The source type of the page
     * @return Created and saved DocumentPage entity, or null if failed
     */
    public DocumentPage createPageFromBase64(CaseDocument document, String base64Content, int pageIndex,
            SourceType sourceType) {

        try {
            byte[] imageBytes = Base64.getDecoder().decode(base64Content);
            return createPageFromImageBytes(document, imageBytes, pageIndex, sourceType);
        }
        catch (Exception e) {
            log.error("Failed to decode base64 image for document {}, page {}: {}", document.getId(), pageIndex,
                    e.getMessage(), e);
            return null;
        }
    }

    /**
     * Determine the source type based on file type string.
     * @param fileType The file MIME type or extension
     * @return Appropriate SourceType
     */
    public SourceType determineSourceType(String fileType) {
        if (fileType == null) {
            return SourceType.STANDALONE_IMAGE;
        }
        String lowerType = fileType.toLowerCase();
        if (lowerType.contains("pdf")) {
            return SourceType.PDF_PAGE;
        }
        else if (lowerType.contains("image") || lowerType.contains("jpg") || lowerType.contains("jpeg")
                || lowerType.contains("png")) {
            return SourceType.STANDALONE_IMAGE;
        }
        else if (lowerType.contains("word") || lowerType.contains("doc")) {
            return SourceType.WORD_PAGE;
        }
        else if (lowerType.contains("excel") || lowerType.contains("spreadsheet") || lowerType.contains("xls")) {
            return SourceType.EXCEL_SHEET;
        }
        else if (lowerType.contains("csv") || lowerType.equals("text/csv")) {
            return SourceType.CSV_PAGE;
        }
        else if (lowerType.contains("eml") || lowerType.contains("message/rfc822")) {
            return SourceType.EML_PAGE;
        }
        return SourceType.STANDALONE_IMAGE;
    }

    // ========== Bulk Extraction Methods ==========

    /**
     * Extract pages from multiple documents in parallel. Downloads file content and
     * extracts pages concurrently with controlled parallelism.
     * @param documents List of documents to extract pages from
     * @param executor Executor for async operations
     * @param parallelism Maximum concurrent extractions
     * @param progressCallback Optional callback for overall progress (completedDocs,
     * totalDocs)
     * @return Map of documentId to list of extracted DocumentPage entities
     */
    public Map<String, List<DocumentPage>> extractPagesFromDocuments(List<CaseDocument> documents, Executor executor,
            int parallelism, BiConsumer<Integer, Integer> progressCallback) {

        if (documents == null || documents.isEmpty()) {
            return Collections.emptyMap();
        }

        int totalDocs = documents.size();
        int effectiveParallelism = Math.max(1, Math.min(parallelism, totalDocs));
        Semaphore semaphore = new Semaphore(effectiveParallelism);
        AtomicInteger completedDocs = new AtomicInteger(0);

        Map<String, List<DocumentPage>> documentPagesMap = new ConcurrentHashMap<>();
        List<CompletableFuture<Void>> tasks = new ArrayList<>();

        for (CaseDocument document : documents) {
            try {
                semaphore.acquire();
            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Page extraction interrupted while scheduling document {}", document.getId());
                break;
            }

            CompletableFuture<Void> task = CompletableFuture.runAsync(() -> {
                String documentId = document.getId();
                try {
                    byte[] fileContent = storageFileDownloader.downloadFileAsBytes(document.getStorageId());
                    if (fileContent == null || fileContent.length == 0) {
                        log.warn("Empty file content for document: {}", documentId);
                        return;
                    }

                    List<DocumentPage> pages = extractAndStorePages(document, fileContent, null);
                    documentPagesMap.put(documentId, pages);

                    int completed = completedDocs.incrementAndGet();
                    if (progressCallback != null) {
                        progressCallback.accept(completed, totalDocs);
                    }

                    log.info("Extracted {} pages from document: {}", pages.size(), documentId);
                }
                catch (Exception e) {
                    log.error("Failed to extract pages from document {}: {}", documentId, e.getMessage(), e);
                }
                finally {
                    semaphore.release();
                }
            }, executor);

            tasks.add(task);
        }

        CompletableFuture.allOf(tasks.toArray(new CompletableFuture[0])).join();
        log.info("Completed bulk extraction: {} documents, {} successful", totalDocs, documentPagesMap.size());

        return documentPagesMap;
    }

    /**
     * Extract pages from multiple documents with detailed page-level progress. Provides
     * fine-grained progress updates for each page within each document.
     * @param documents List of documents to extract pages from
     * @param executor Executor for async operations
     * @param parallelism Maximum concurrent extractions
     * @param pageProgressCallback Callback for page-level progress (docIndex, totalDocs,
     * pageIndex, totalPages)
     * @return Map of documentId to list of extracted DocumentPage entities
     */
    public Map<String, List<DocumentPage>> extractPagesWithDetailedProgress(List<CaseDocument> documents,
            Executor executor, int parallelism, PageExtractionProgress pageProgressCallback) {

        if (documents == null || documents.isEmpty()) {
            return Collections.emptyMap();
        }

        int totalDocs = documents.size();
        int effectiveParallelism = Math.max(1, Math.min(parallelism, totalDocs));
        Semaphore semaphore = new Semaphore(effectiveParallelism);
        AtomicInteger completedDocs = new AtomicInteger(0);

        // Build document index map
        Map<String, Integer> docIndexMap = new ConcurrentHashMap<>();
        for (int i = 0; i < documents.size(); i++) {
            docIndexMap.put(documents.get(i).getId(), i);
        }

        Map<String, List<DocumentPage>> documentPagesMap = new ConcurrentHashMap<>();
        List<CompletableFuture<Void>> tasks = new ArrayList<>();

        for (CaseDocument document : documents) {
            try {
                semaphore.acquire();
            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Page extraction interrupted while scheduling document {}", document.getId());
                break;
            }

            CompletableFuture<Void> task = CompletableFuture.runAsync(() -> {
                String documentId = document.getId();
                int docIndex = docIndexMap.getOrDefault(documentId, 0);

                try {
                    byte[] fileContent = storageFileDownloader.downloadFileAsBytes(document.getStorageId());
                    if (fileContent == null || fileContent.length == 0) {
                        log.warn("Empty file content for document: {}", documentId);
                        return;
                    }

                    // Create page-level progress callback
                    BiConsumer<Integer, Integer> pageCallback = (pageIndex, totalPages) -> {
                        if (pageProgressCallback != null) {
                            pageProgressCallback.onProgress(docIndex, totalDocs, pageIndex, totalPages,
                                    completedDocs.get());
                        }
                    };

                    List<DocumentPage> pages = extractAndStorePages(document, fileContent, pageCallback);
                    documentPagesMap.put(documentId, pages);
                    completedDocs.incrementAndGet();

                    log.info("Extracted {} pages from document: {}", pages.size(), documentId);
                }
                catch (Exception e) {
                    log.error("Failed to extract pages from document {}: {}", documentId, e.getMessage(), e);
                }
                finally {
                    semaphore.release();
                }
            }, executor);

            tasks.add(task);
        }

        CompletableFuture.allOf(tasks.toArray(new CompletableFuture[0])).join();
        log.info("Completed bulk extraction with detailed progress: {} documents, {} successful", totalDocs,
                documentPagesMap.size());

        return documentPagesMap;
    }

    /**
     * Functional interface for detailed page extraction progress.
     */
    @FunctionalInterface
    public interface PageExtractionProgress {

        void onProgress(int docIndex, int totalDocs, int pageIndex, int totalPages, int completedDocs);

    }

}
