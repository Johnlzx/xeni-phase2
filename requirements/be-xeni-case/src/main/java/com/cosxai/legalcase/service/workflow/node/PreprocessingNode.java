package com.cosxai.legalcase.service.workflow.node;

import com.cosxai.legalcase.client.storage.CachingStorageService;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.client.storage.dto.DocumentDetailsRequest;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.ProcessingError;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.service.PageExtractionService;
import com.cosxai.legalcase.util.EmailMimeParser;
import com.cosxai.legalcase.util.PdfContentAnalyzer;
import com.cosxai.legalcase.util.PdfContentAnalyzer.PdfAnalysisResult;
import com.cosxai.legalcase.util.PdfContentAnalyzer.ProcessingStrategy;
import com.cosxai.legalcase.util.PdfToImageConverter;
import com.cosxai.legalcase.util.TextChunker;
import com.cosxai.legalcase.util.TikaOfficeConverter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Simplified document preprocessing node using AbstractWorkflowNode templates Reduced
 * from ~390 lines to ~200 lines while maintaining full functionality Converts PDF files
 * to images and prepares other file types for processing
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PreprocessingNode extends AbstractWorkflowNode {

    @Value("${app.document.pdf.convert-to-images:true}")
    private boolean convertPdfToImages;

    @Value("${app.document.pdf.image-dpi:150}")
    private int imageDpi;

    @Value("${app.document.pdf.max-pages:10}")
    private int maxPages;

    @Value("${app.document.pdf.export-images:false}")
    private boolean exportImages;

    @Value("${app.document.pdf.export-dir:./pdf-images-export}")
    private String exportDir;

    @Value("${app.document.pdf.use-temporal-urls:true}")
    private boolean useTemporalUrls;

    @Value("${app.document.pdf.temporal-url-expiration-seconds:3600}")
    private int temporalUrlExpirationSeconds;

    @Value("${app.document.office.excel-date-format:yyyy-mm-dd}")
    private String excelDateFormat;

    @Value("${app.document.office.excel-date-format-enabled:true}")
    private boolean excelDateFormatEnabled;

    @Value("${app.document.text-chunking.enabled:true}")
    private boolean textChunkingEnabled;

    @Value("${app.document.text-chunking.max-text-length:10000}")
    private int maxTextLength;

    @Value("${app.document.text-chunking.chunk-size:5000}")
    private int chunkSize;

    @Value("${app.document.text-chunking.overlap:200}")
    private int chunkOverlap;

    private final EmailMimeParser emailMimeParser;

    private final PageExtractionService pageExtractionService;

    private final StorageClient storageClient;

    private final CachingStorageService cachingStorageService;

    @Override
    public void process(DocumentContext context) {
        // Use complete management template with automatic status and event handling
        processWithCompleteManagement(context,
                ProcessingConfiguration.builder()
                    .startStatus(CaseDocument.DocumentStatus.SUBMITTED)
                    .failureStatus(CaseDocument.DocumentStatus.REJECTED)
                    .eventType("PREPROCESSING")
                    .build());
    }

    @Override
    protected void doProcess(DocumentContext context) {
        MultipartFile file = context.getUploadedFile();

        // Check if we can use temporal URL directly (skip download path for images)
        if (file == null && context.getStorageId() != null && useTemporalUrls) {
            processFromStorageReference(context);
            return;
        }

        if (file == null || file.isEmpty()) {
            context.addError(new ProcessingError("DOCUMENT_PREPROCESSING_ERROR", "No file provided for preprocessing"));
            return;
        }

        String fileType = getFileType(file);
        String fileName = file.getOriginalFilename();

        log.debug("Starting document preprocessing for file: {} (type: {})", fileName, fileType);

        // Store file information for event publishing
        setMetadata(context, Map.of("file_name", fileName, "file_type", fileType, "file_size", file.getSize()));

        // Process file based on type
        log.debug("File type detected: {}, isOfficeDocument: {}", fileType, isOfficeDocument(fileType));

        if (isEmailFile(fileType, fileName)) {

            processEmailFile(context, file);
        }
        else if ("application/pdf".equals(fileType) && convertPdfToImages) {

            processPdfFile(context, file);
        }
        else if (isOfficeDocument(fileType)) {

            processOfficeFile(context, file);
        }
        else {

            processStandardFile(context, file);
        }

        log.debug("Document preprocessing completed for file: {} with {} processed attachments", fileName,
                context.getProcessedAttachments().size());
    }

    /**
     * Process document directly from storage reference using temporal URL. This path is
     * used when file download is skipped (e.g., for image files). Fetches temporal URL
     * from storage service without downloading the actual file.
     */
    private void processFromStorageReference(DocumentContext context) {
        String storageId = context.getStorageId();
        String fileType = context.getFileType();
        String documentId = context.getDocumentId();

        log.info("Processing from storage reference (no download): storageId={}, fileType={}", storageId, fileType);

        // Fetch temporal URL from storage service (with caching)
        try {
            Map<String, CloudFileResponse> cached = cachingStorageService
                .getDocumentDetailsWithCache(List.of(storageId), temporalUrlExpirationSeconds);

            CloudFileResponse cloudFile = cached.get(storageId);
            if (cloudFile == null) {
                log.warn("Failed to get temporal URL for storageId={}", storageId);
                context.addError(
                        new ProcessingError("TEMPORAL_URL_ERROR", "Failed to get temporal URL from storage service"));
                return;
            }

            String temporalUrl = cloudFile.getTemporalUrl();

            if (temporalUrl == null || temporalUrl.isEmpty()) {
                log.warn("No temporal URL returned for storageId={}", storageId);
                context
                    .addError(new ProcessingError("TEMPORAL_URL_EMPTY", "Storage service returned empty temporal URL"));
                return;
            }

            // Build attachment with temporal URL
            String fileName = cloudFile.getOriginalName() != null ? cloudFile.getOriginalName()
                    : "document_" + documentId;
            Long fileSize = cloudFile.getFileSize() != null ? cloudFile.getFileSize() : context.getFileSize();

            FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                .name(fileName)
                .type(fileType)
                .url(temporalUrl)
                .size(fileSize)
                .pageIndex(0)
                .build();

            context.addProcessedAttachment(attachment);

            // Set metadata
            setMetadata(context,
                    Map.of("file_name", fileName, "file_type", fileType, "file_size", fileSize, "is_image_file", true,
                            "supports_vision_analysis", true, "used_temporal_url", true, "skip_download", true,
                            "storage_reference_mode", true));

            log.info("Processed from storage reference with temporal URL: storageId={}, fileName={}", storageId,
                    fileName);

        }
        catch (Exception e) {
            log.error("Failed to process from storage reference: storageId={}, error={}", storageId, e.getMessage(), e);
            context.addError(new ProcessingError("STORAGE_REFERENCE_ERROR",
                    "Failed to process from storage reference: " + e.getMessage()));
        }
    }

    @Override
    public boolean canHandle(DocumentContext context) {
        // Can handle if either:
        // 1. uploadedFile exists (traditional download path)
        // 2. storageId exists with temporal URLs enabled (skip-download path for images)
        boolean hasFile = context.getUploadedFile() != null;
        boolean hasStorageRef = context.getStorageId() != null && useTemporalUrls;

        if (!hasFile && !hasStorageRef) {
            return false;
        }

        if (context.hasProcessedAttachments() || context.hasErrors()) {
            return false;
        }

        if (context.getDocumentId() != null) {
            CaseDocument.DocumentStatus currentStatus = getCurrentDocumentStatus(context.getDocumentId());
            // Documents start in SUBMITTED status (upload handled by storage service)
            boolean statusReady = (currentStatus == CaseDocument.DocumentStatus.SUBMITTED);

            if (!statusReady) {
                log.debug("PreProcessingNode cannot handle - current status: {}", currentStatus);
                return false;
            }
        }

        return true;
    }

    @Override
    public int getOrder() {
        return 1; // Run after file upload but before document type recognition
    }

    /**
     * Process PDF file with intelligent strategy selection. Analyzes PDF content to
     * determine optimal processing approach: - Pure electronic PDFs: Direct text
     * extraction (faster, more accurate, lower cost) - Scanned PDFs: Convert to images
     * for vision model OCR - Mixed PDFs: Use vision for documents with significant image
     * content
     */
    private void processPdfFile(DocumentContext context, MultipartFile file) {
        try {
            byte[] fileBytes = file.getBytes();
            String fileName = file.getOriginalFilename();
            String documentId = context.getDocumentId();

            // Analyze PDF content to determine optimal processing strategy
            log.debug("Analyzing PDF content for: {}", fileName);
            PdfAnalysisResult analysis = PdfContentAnalyzer.analyze(fileBytes, maxPages);

            log.info("PDF analysis result for {}: type={}, strategy={}, chars={}, images={}, confidence={:.2f}",
                    fileName, analysis.getPdfType(), analysis.getRecommendedStrategy(), analysis.getTotalCharacters(),
                    analysis.getTotalImages(), analysis.getConfidence());

            // Store analysis metadata
            setMetadata(context, Map.of("pdf_type", analysis.getPdfType().name(), "pdf_analysis_confidence",
                    analysis.getConfidence(), "pdf_total_characters", analysis.getTotalCharacters(), "pdf_total_images",
                    analysis.getTotalImages(), "pdf_has_full_page_images", analysis.isHasFullPageImages()));

            // Process based on recommended strategy
            ProcessingStrategy strategy = analysis.getRecommendedStrategy();

            if (strategy == ProcessingStrategy.TEXT_EXTRACTION && analysis.isTextExtractionSufficient()) {
                // Use direct text extraction for electronic PDFs
                processElectronicPdf(context, fileBytes, fileName, analysis);
            }
            else {
                // Use vision-based processing for scanned/mixed PDFs
                processScannedPdf(context, fileBytes, fileName, documentId, analysis);
            }

        }
        catch (Exception e) {
            log.error("Failed to process PDF file: {}", e.getMessage(), e);
            context.addError(new ProcessingError("PDF_CONVERSION_ERROR", "Failed to process PDF: " + e.getMessage()));
        }
    }

    /**
     * Process electronic PDF with direct text extraction. More accurate for pure text
     * PDFs, lower API cost, faster processing. Supports automatic chunking for large
     * documents.
     */
    private void processElectronicPdf(DocumentContext context, byte[] fileBytes, String fileName,
            PdfAnalysisResult analysis) {
        log.info("Processing electronic PDF with text extraction: {} ({} characters)", fileName,
                analysis.getTotalCharacters());

        String extractedText = analysis.getExtractedText();
        if (extractedText == null || extractedText.trim().isEmpty()) {
            // Fallback: try extraction with layout preservation
            extractedText = PdfContentAnalyzer.extractTextWithLayout(fileBytes, maxPages);
        }

        if (extractedText == null || extractedText.trim().isEmpty()) {
            log.warn("Text extraction failed for electronic PDF, falling back to vision processing");
            processScannedPdf(context, fileBytes, fileName, context.getDocumentId(), analysis);
            return;
        }

        // Check if text chunking is needed
        if (textChunkingEnabled && extractedText.length() > maxTextLength) {
            processElectronicPdfWithChunking(context, extractedText, fileName, analysis);
        }
        else {
            createSingleTextAttachment(context, extractedText, fileName, analysis);
        }
    }

    /**
     * Process electronic PDF with text chunking for large documents. Splits text into
     * manageable chunks to avoid LLM context limits.
     */
    private void processElectronicPdfWithChunking(DocumentContext context, String extractedText, String fileName,
            PdfAnalysisResult analysis) {
        List<String> textChunks = TextChunker.splitText(extractedText, chunkSize, chunkOverlap);

        log.info("Chunking electronic PDF text: {} characters → {} chunks", extractedText.length(), textChunks.size());

        for (int i = 0; i < textChunks.size(); i++) {
            String chunkText = textChunks.get(i);
            String attachmentName = String.format("%s_text_chunk_%d.txt", getBaseFileName(fileName), i + 1);

            FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                .name(attachmentName)
                .type("text/plain")
                .extractedText(chunkText)
                .size((long) chunkText.length())
                .pageIndex(i) // Use chunk index as pseudo-page index for text chunks
                .build();

            context.addProcessedAttachment(attachment);
        }

        // Set metadata
        setMetadata(context,
                Map.of("pdf_processing_method", "text_extraction_chunked", "pdf_text_extracted", true,
                        "text_chunk_count", textChunks.size(), "extracted_text_length", extractedText.length(),
                        "ocr_preparsed", true, "supports_text_analysis", true, "supports_vision_analysis", false,
                        "pdf_analysis_notes", analysis.getAnalysisNotes() != null ? analysis.getAnalysisNotes() : ""));

        log.info("Electronic PDF chunked text extraction completed: {} chunks from {}", textChunks.size(), fileName);
    }

    /**
     * Create single text attachment for electronic PDF (original behavior). Used when
     * text is below chunking threshold.
     */
    private void createSingleTextAttachment(DocumentContext context, String extractedText, String fileName,
            PdfAnalysisResult analysis) {
        String attachmentName = String.format("%s_extracted_text.txt", getBaseFileName(fileName));

        FileAttachmentDTO attachment = FileAttachmentDTO.builder()
            .name(attachmentName)
            .type("text/plain")
            .extractedText(extractedText)
            .size((long) extractedText.length())
            .pageIndex(0) // Single text attachment represents entire document
            .build();

        context.addProcessedAttachment(attachment);

        // Set extracted data for downstream processing
        Map<String, Object> extractedData = new java.util.HashMap<>();
        extractedData.put("document.extractedText", extractedText);
        extractedData.put("document.fileName", fileName);
        extractedData.put("document.mimeType", "application/pdf");
        context.setExtractedData(extractedData);
        context.setExtractionConfidence(String.format("%.0f%%", analysis.getConfidence() * 100));

        // Set metadata indicating text extraction path
        setMetadata(context,
                Map.of("pdf_processing_method", "text_extraction", "pdf_text_extracted", true, "extracted_text_length",
                        extractedText.length(), "ocr_preparsed", true, "supports_text_analysis", true,
                        "supports_vision_analysis", false, "pdf_analysis_notes",
                        analysis.getAnalysisNotes() != null ? analysis.getAnalysisNotes() : ""));

        log.info("Electronic PDF text extraction completed: {} characters from {}", extractedText.length(), fileName);
    }

    /**
     * Process scanned or mixed PDF by converting to images for vision model OCR. Supports
     * both temporal URL mode (memory-efficient) and base64 mode (legacy).
     */
    private void processScannedPdf(DocumentContext context, byte[] fileBytes, String fileName, String documentId,
            PdfAnalysisResult analysis) {
        log.info("Processing PDF with vision (scanned/mixed): {} (type={}, images={}, useTemporalUrls={})", fileName,
                analysis.getPdfType(), analysis.getTotalImages(), useTemporalUrls);

        List<PdfToImageConverter.PdfPageImage> images = PdfToImageConverter.convertPdfToImages(fileBytes, imageDpi,
                maxPages, exportImages, exportDir, documentId);

        if (images.isEmpty()) {
            context.addError(new ProcessingError("PDF_CONVERSION_ERROR", "No pages extracted from PDF"));
            return;
        }

        boolean usedTemporalUrls = false;
        if (useTemporalUrls) {
            usedTemporalUrls = processScannedPdfWithTemporalUrls(context, images, fileName);
        }

        // Fall back to base64 if temporal URLs not enabled or failed
        if (!usedTemporalUrls) {
            processScannedPdfWithBase64(context, images, fileName);
        }

        // Set PDF processing metadata
        setMetadata(context,
                Map.of("pdf_processing_method", usedTemporalUrls ? "vision_ocr_temporal_url" : "vision_ocr_base64",
                        "pdf_converted_to_images", true, "pdf_pages_processed", images.size(), "pdf_conversion_dpi",
                        imageDpi, "supports_vision_analysis", true, "used_temporal_urls", usedTemporalUrls,
                        "pdf_analysis_notes", analysis.getAnalysisNotes() != null ? analysis.getAnalysisNotes() : ""));

        log.info("PDF vision processing completed: {} pages converted at {}dpi (temporal URLs: {})", images.size(),
                imageDpi, usedTemporalUrls);
    }

    /**
     * Process scanned PDF with temporal URLs for memory-efficient LLM calls. Uploads page
     * images to storage and fetches temporal URLs.
     * @return true if successful, false if failed (should fall back to base64)
     */
    private boolean processScannedPdfWithTemporalUrls(DocumentContext context,
            List<PdfToImageConverter.PdfPageImage> images, String fileName) {
        try {
            log.debug("Uploading {} page images to storage for temporal URL access", images.size());

            List<String> uploadedStorageIds = new ArrayList<>();

            // Upload each page image to storage
            for (PdfToImageConverter.PdfPageImage pageImage : images) {
                String pageName = String.format("%s_page_%d.png", getBaseFileName(fileName), pageImage.getPageNumber());
                byte[] imageBytes = Base64.getDecoder().decode(pageImage.getBase64Content());

                // Create a MultipartFile from the image bytes
                MultipartFile pageFile = new MockMultipartFile(pageName, pageName, pageImage.getMimeType(), imageBytes);

                // Upload to storage
                ResponseEntity<CloudFileResponse> uploadResponse = storageClient.uploadFile(pageFile);
                if (uploadResponse.getBody() == null || uploadResponse.getBody().getId() == null) {
                    log.warn("Failed to upload page {} to storage, falling back to base64", pageName);
                    return false;
                }

                uploadedStorageIds.add(uploadResponse.getBody().getId());
                log.debug("Uploaded page {} to storage: {}", pageName, uploadResponse.getBody().getId());
            }

            // Fetch temporal URLs for all uploaded images
            DocumentDetailsRequest detailsRequest = DocumentDetailsRequest.builder()
                .documentIds(uploadedStorageIds)
                .includePages(false)
                .includeTemporalToken(true)
                .tokenExpirationSeconds(temporalUrlExpirationSeconds)
                .build();
            ResponseEntity<List<CloudFileResponse>> temporalResponse = storageClient.getDocumentDetails(detailsRequest);

            if (temporalResponse.getBody() == null || temporalResponse.getBody().isEmpty()) {
                log.warn("Failed to get temporal URLs from storage, falling back to base64");
                return false;
            }

            List<CloudFileResponse> cloudFiles = temporalResponse.getBody();
            log.info("Fetched {} temporal URLs for page images", cloudFiles.size());

            // Create attachments with temporal URLs
            for (int i = 0; i < images.size() && i < cloudFiles.size(); i++) {
                PdfToImageConverter.PdfPageImage pageImage = images.get(i);
                CloudFileResponse cloudFile = cloudFiles.get(i);

                String temporalUrl = cloudFile.getTemporalUrl();
                if (temporalUrl == null || temporalUrl.isEmpty()) {
                    log.warn("No temporal URL for page {}, falling back to base64", i + 1);
                    return false;
                }

                String pageName = String.format("%s_page_%d.png", getBaseFileName(fileName), pageImage.getPageNumber());

                FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                    .name(pageName)
                    .type(pageImage.getMimeType())
                    .url(temporalUrl) // Use temporal URL instead of base64
                    .size(cloudFile.getFileSize() != null ? cloudFile.getFileSize() : 0L)
                    .pageIndex(pageImage.getPageNumber() - 1)
                    .build();

                context.addProcessedAttachment(attachment);
            }

            log.info("Built {} attachments with temporal URLs (memory-efficient mode)", images.size());
            return true;

        }
        catch (Exception e) {
            log.warn("Failed to process with temporal URLs, falling back to base64: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Process scanned PDF with base64 encoding (legacy mode). Used as fallback when
     * temporal URLs are not available.
     */
    private void processScannedPdfWithBase64(DocumentContext context, List<PdfToImageConverter.PdfPageImage> images,
            String fileName) {
        log.debug("Processing {} pages with base64 encoding (legacy mode)", images.size());

        for (PdfToImageConverter.PdfPageImage pageImage : images) {
            FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                .name(String.format("%s_page_%d.png", getBaseFileName(fileName), pageImage.getPageNumber()))
                .type(pageImage.getMimeType())
                .contentBase64(pageImage.getBase64Content())
                .size((long) pageImage.getBase64Content().length())
                .pageIndex(pageImage.getPageNumber() - 1)
                .build();

            context.addProcessedAttachment(attachment);
        }

        log.info("Built {} attachments with base64 encoding (legacy mode)", images.size());
    }

    /**
     * Process Office file by extracting text using Tika. Supports automatic chunking for
     * large documents.
     */
    private void processOfficeFile(DocumentContext context, MultipartFile file) {
        try {
            String fileType = getFileType(file);
            log.debug("Extracting text from Office document: {} (type: {})", file.getOriginalFilename(), fileType);
            byte[] fileBytes = file.getBytes();

            // Use Tika to extract text directly
            if (TikaOfficeConverter.isTikaSupported(fileType)) {

                // Extract the text content from Tika
                String extractedText = extractTextFromTikaResult(fileBytes, fileType);

                if (extractedText != null && !extractedText.trim().isEmpty()) {
                    // Check if text chunking is needed
                    if (textChunkingEnabled && extractedText.length() > maxTextLength) {
                        processOfficeFileWithChunking(context, extractedText, file.getOriginalFilename(), fileType);
                    }
                    else {
                        createSingleOfficeTextAttachment(context, extractedText, file.getOriginalFilename(), fileType);
                    }
                }
                else {
                    log.warn("No text content extracted from Office document");
                    context.addError(
                            new ProcessingError("OFFICE_EXTRACTION_ERROR", "No text extracted from Office document"));
                }
            }
            else {
                log.warn("Tika does not support this Office document type: {}", fileType);
                context.addError(new ProcessingError("OFFICE_EXTRACTION_ERROR",
                        "Unsupported Office document type: " + fileType));
            }

        }
        catch (Exception e) {
            log.error("Failed to extract text from Office file: {}", e.getMessage(), e);
            context.addError(new ProcessingError("OFFICE_EXTRACTION_ERROR",
                    "Failed to extract text from Office document: " + e.getMessage()));
        }
    }

    /**
     * Process Office file with text chunking for large documents. Splits text into
     * manageable chunks to avoid LLM context limits.
     */
    private void processOfficeFileWithChunking(DocumentContext context, String extractedText, String fileName,
            String fileType) {
        List<String> textChunks = TextChunker.splitText(extractedText, chunkSize, chunkOverlap);

        log.info("Chunking Office text: {} characters → {} chunks", extractedText.length(), textChunks.size());

        for (int i = 0; i < textChunks.size(); i++) {
            String chunkText = textChunks.get(i);
            String attachmentName = String.format("%s_text_chunk_%d.txt", getBaseFileName(fileName), i + 1);

            FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                .name(attachmentName)
                .type("text/plain")
                .extractedText(chunkText)
                .size((long) chunkText.length())
                .pageIndex(i) // Use chunk index as pseudo-page index for text chunks
                .build();

            context.addProcessedAttachment(attachment);
        }

        setMetadata(context,
                Map.of("office_text_extracted", true, "text_chunk_count", textChunks.size(), "extracted_text_length",
                        extractedText.length(), "extraction_method", "tika_chunked", "office_document_type",
                        getOfficeDocumentTypeName(fileType), "supports_text_analysis", true, "ocr_preparsed", true));

        log.info("Office chunked text extraction completed: {} chunks from {}", textChunks.size(), fileName);
    }

    /**
     * Create single text attachment for Office document (original behavior). Used when
     * text is below chunking threshold.
     */
    private void createSingleOfficeTextAttachment(DocumentContext context, String extractedText, String fileName,
            String fileType) {
        String attachmentName = String.format("%s_extracted_text.txt", getBaseFileName(fileName));

        FileAttachmentDTO attachment = FileAttachmentDTO.builder()
            .name(attachmentName)
            .type("text/plain")
            .extractedText(extractedText)
            .size((long) extractedText.length())
            .pageIndex(0) // Single text attachment represents entire document
            .build();

        context.addProcessedAttachment(attachment);

        setMetadata(context,
                Map.of("office_text_extracted", true, "extracted_text_length", extractedText.length(),
                        "extraction_method", "tika", "office_document_type", getOfficeDocumentTypeName(fileType),
                        "supports_text_analysis", true, "ocr_preparsed", true));

        Map<String, Object> extractedData = new java.util.HashMap<>();
        extractedData.put("document.extractedText", extractedText);
        extractedData.put("document.fileName", fileName);
        extractedData.put("document.mimeType", fileType);
        context.setExtractedData(extractedData);
        context.setExtractionConfidence("90%");
        context.setClassificationConfidence("80%");

        log.debug("Office text extraction completed: {} characters extracted from {}", extractedText.length(),
                fileName);
    }

    private void processEmailFile(DocumentContext context, MultipartFile file) {
        try {
            byte[] fileBytes = file.getBytes();
            EmailMimeParser.EmailParseResult result = emailMimeParser.parse(fileBytes);

            context.setDocumentType(DocumentType.ADDITIONAL_DOCUMENT);

            String bodyText = result.plainText();
            if ((bodyText == null || bodyText.isBlank()) && result.htmlText() != null) {
                bodyText = stripHtmlTags(result.htmlText());
            }

            StringBuilder composed = new StringBuilder();
            if (result.subject() != null) {
                composed.append("Subject: ").append(result.subject()).append(System.lineSeparator());
            }
            if (result.from() != null) {
                composed.append("From: ").append(result.from()).append(System.lineSeparator());
            }
            if (!result.to().isEmpty()) {
                composed.append("To: ").append(String.join(", ", result.to())).append(System.lineSeparator());
            }
            if (!result.cc().isEmpty()) {
                composed.append("Cc: ").append(String.join(", ", result.cc())).append(System.lineSeparator());
            }
            composed.append(System.lineSeparator());
            if (bodyText != null) {
                composed.append(bodyText.trim());
            }

            String aggregatedContent = composed.toString().trim();

            String bodyToStore = aggregatedContent.isEmpty() ? "" : aggregatedContent;

            FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                .name(String.format("%s_content.txt", getBaseFileName(file.getOriginalFilename())))
                .type("text/plain")
                .extractedText(bodyToStore)
                .size((long) bodyToStore.length())
                .pageIndex(0) // Email content as single page
                .build();
            context.addProcessedAttachment(attachment);

            Map<String, Object> extractedData = new java.util.HashMap<>();
            extractedData.put("email.subject", result.subject());
            extractedData.put("email.from", result.from());
            extractedData.put("email.to", result.to());
            extractedData.put("email.cc", result.cc());
            extractedData.put("email.body", bodyToStore);
            context.setExtractedData(extractedData);
            context.setExtractionConfidence("100%");
            context.setClassificationConfidence("100%");

            if (bodyToStore.isEmpty()) {
                context.addError(new ProcessingError("EMAIL_PREPROCESSING_EMPTY_BODY",
                        "No textual content available in uploaded email"));
            }

            Map<String, Object> emailMetadata = new java.util.HashMap<>();
            emailMetadata.put("subject", result.subject());
            emailMetadata.put("from", result.from());
            emailMetadata.put("to", result.to());
            emailMetadata.put("cc", result.cc());
            List<Map<String, Object>> attachmentsMetadata = result.attachments().stream().map(parsedAttachment -> {
                Map<String, Object> map = new java.util.HashMap<>();
                map.put("fileName", parsedAttachment.fileName());
                map.put("contentType", parsedAttachment.contentType());
                map.put("size", parsedAttachment.size());
                return map;
            }).toList();
            emailMetadata.put("attachments", attachmentsMetadata);
            emailMetadata.put("headers", result.headers());

            Map<String, Object> metadataPayload = new java.util.HashMap<>();
            metadataPayload.put("email_metadata", emailMetadata);
            metadataPayload.put("email_import", true);
            metadataPayload.put("ocr_preparsed", true);
            metadataPayload.put("supports_text_analysis", true);

            setMetadata(context, metadataPayload);

            log.debug("Email preprocessing completed: subject='{}', attachments={} for document {}", result.subject(),
                    result.attachments().size(), context.getDocumentId());
        }
        catch (Exception e) {
            log.error("Failed to preprocess email document: {}", e.getMessage(), e);
            context.addError(new ProcessingError("EMAIL_PREPROCESSING_ERROR",
                    "Failed to parse email content: " + e.getMessage()));
        }
    }

    private boolean isEmailFile(String fileType, String filename) {
        if (fileType != null && fileType.equalsIgnoreCase("message/rfc822")) {
            return true;
        }
        if (filename == null) {
            return false;
        }
        return filename.toLowerCase().endsWith(".eml");
    }

    private String stripHtmlTags(String html) {
        return html.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
    }

    /**
     * Extract raw text using Tika with configurable Excel date formatting.
     *
     * When enabled, Excel dates will be formatted according to excelDateFormat property.
     * The format uses Excel format syntax (e.g., "yyyy-mm-dd", "dd/mm/yyyy"), not Java
     * SimpleDateFormat.
     */
    private String extractTextFromTikaResult(byte[] fileBytes, String mimeType) {
        try {
            // Create ParseContext for advanced Tika configuration
            org.apache.tika.parser.ParseContext context = new org.apache.tika.parser.ParseContext();

            // Configure Office parser with date format override if enabled
            if (excelDateFormatEnabled && excelDateFormat != null && !excelDateFormat.trim().isEmpty()) {
                org.apache.tika.parser.microsoft.OfficeParserConfig officeConfig = new org.apache.tika.parser.microsoft.OfficeParserConfig();
                officeConfig.setDateOverrideFormat(excelDateFormat);
                context.set(org.apache.tika.parser.microsoft.OfficeParserConfig.class, officeConfig);

                log.debug("Excel date format override enabled: {}", excelDateFormat);
            }

            // Use AutoDetectParser with context for format-aware extraction
            org.apache.tika.parser.AutoDetectParser parser = new org.apache.tika.parser.AutoDetectParser();
            org.apache.tika.sax.BodyContentHandler handler = new org.apache.tika.sax.BodyContentHandler(-1); // -1
                                                                                                             // =
                                                                                                             // unlimited
            org.apache.tika.metadata.Metadata metadata = new org.apache.tika.metadata.Metadata();

            parser.parse(new java.io.ByteArrayInputStream(fileBytes), handler, metadata, context);

            String extractedText = handler.toString();
            log.debug("Tika extraction completed: {} characters (date format: {})", extractedText.length(),
                    excelDateFormatEnabled ? excelDateFormat : "default");
            return extractedText;

        }
        catch (Exception e) {
            log.error("Failed Tika text extraction: {}", e.getMessage(), e);
            return "Error extracting text: " + e.getMessage();
        }
    }

    /**
     * Process standard file (non-PDF, non-Office) - simplified attachment creation For
     * image files, normalizes to A4 size at 150 DPI for consistent storage. Supports
     * temporal URLs for image files when enabled.
     */
    private void processStandardFile(DocumentContext context, MultipartFile file) {
        try {
            String fileType = getFileType(file);
            String fileName = file.getOriginalFilename();
            boolean isImageFile = fileType.startsWith("image/");

            log.debug("Processing standard file: {} (type: {}, image: {}, useTemporalUrls: {})", fileName, fileType,
                    isImageFile, useTemporalUrls);

            byte[] fileBytes = file.getBytes();
            long originalSize = file.getSize();
            boolean imageNormalized = false;

            // Normalize image files to A4 at 150 DPI for consistent storage
            if (isImageFile) {
                fileBytes = pageExtractionService.normalizeImage(fileBytes);
                if (fileBytes.length != originalSize) {
                    log.info("Image {} normalized: {} bytes -> {} bytes", fileName, originalSize, fileBytes.length);
                    imageNormalized = true;
                }
            }

            boolean usedTemporalUrl = false;
            if (isImageFile && useTemporalUrls) {
                usedTemporalUrl = processImageFileWithTemporalUrl(context, fileBytes, fileName, fileType);
            }

            // Fall back to base64 if temporal URLs not enabled or failed
            if (!usedTemporalUrl) {
                String base64Data = Base64.getEncoder().encodeToString(fileBytes);

                FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                    .name(fileName)
                    .type(fileType)
                    .contentBase64(base64Data)
                    .size((long) fileBytes.length)
                    .pageIndex(0)
                    .build();

                context.addProcessedAttachment(attachment);
            }

            // Set standard file metadata
            setMetadata(context,
                    Map.of("is_image_file", isImageFile, "supports_vision_analysis", isImageFile,
                            "original_file_processed", true, "image_normalized", imageNormalized, "used_temporal_url",
                            usedTemporalUrl));

            log.debug("Standard file processing completed for: {} (temporal URL: {})", fileName, usedTemporalUrl);
        }
        catch (Exception e) {
            log.error("Failed to process standard file: {}", e.getMessage(), e);
            context.addError(new ProcessingError("FILE_PROCESSING_ERROR", "Failed to process file: " + e.getMessage()));
        }
    }

    /**
     * Process image file with temporal URL for memory-efficient LLM calls.
     * @return true if successful, false if failed (should fall back to base64)
     */
    private boolean processImageFileWithTemporalUrl(DocumentContext context, byte[] imageBytes, String fileName,
            String fileType) {
        try {
            // Create a MultipartFile from the image bytes
            MultipartFile imageFile = new MockMultipartFile(fileName, fileName, fileType, imageBytes);

            // Upload to storage
            ResponseEntity<CloudFileResponse> uploadResponse = storageClient.uploadFile(imageFile);
            if (uploadResponse.getBody() == null || uploadResponse.getBody().getId() == null) {
                log.warn("Failed to upload image {} to storage, falling back to base64", fileName);
                return false;
            }

            String storageId = uploadResponse.getBody().getId();
            log.debug("Uploaded image {} to storage: {}", fileName, storageId);

            // Fetch temporal URL
            DocumentDetailsRequest detailsRequest = DocumentDetailsRequest.builder()
                .documentIds(List.of(storageId))
                .includePages(false)
                .includeTemporalToken(true)
                .tokenExpirationSeconds(temporalUrlExpirationSeconds)
                .build();
            ResponseEntity<List<CloudFileResponse>> temporalResponse = storageClient.getDocumentDetails(detailsRequest);

            if (temporalResponse.getBody() == null || temporalResponse.getBody().isEmpty()) {
                log.warn("Failed to get temporal URL for image {}, falling back to base64", fileName);
                return false;
            }

            CloudFileResponse cloudFile = temporalResponse.getBody().get(0);
            String temporalUrl = cloudFile.getTemporalUrl();

            if (temporalUrl == null || temporalUrl.isEmpty()) {
                log.warn("No temporal URL returned for image {}, falling back to base64", fileName);
                return false;
            }

            FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                .name(fileName)
                .type(fileType)
                .url(temporalUrl)
                .size(cloudFile.getFileSize() != null ? cloudFile.getFileSize() : (long) imageBytes.length)
                .pageIndex(0)
                .build();

            context.addProcessedAttachment(attachment);
            log.info("Built attachment with temporal URL for image: {}", fileName);
            return true;

        }
        catch (Exception e) {
            log.warn("Failed to process image with temporal URL, falling back to base64: {}", e.getMessage());
            return false;
        }
    }

    // ========== UTILITY METHODS ==========

    /**
     * Get file type with fallback - simplified and safe
     */
    private String getFileType(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType != null && !contentType.trim().isEmpty()) {
            return contentType.toLowerCase();
        }

        // Fallback based on file extension
        String fileName = file.getOriginalFilename();
        if (fileName != null && fileName.contains(".")) {
            String extension = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase();
            return switch (extension) {
                case "pdf" -> "application/pdf";
                case "jpg", "jpeg" -> "image/jpeg";
                case "png" -> "image/png";
                case "gif" -> "image/gif";
                case "bmp" -> "image/bmp";
                case "tiff", "tif" -> "image/tiff";
                case "doc" -> "application/msword";
                case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                case "xls" -> "application/vnd.ms-excel";
                case "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
                case "csv" -> "text/csv";
                case "ppt" -> "application/vnd.ms-powerpoint";
                case "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation";
                default -> "application/octet-stream";
            };
        }

        return "application/octet-stream";
    }

    /**
     * Check if file type is an Office document or CSV that can be converted to images
     */
    private boolean isOfficeDocument(String fileType) {
        return fileType.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                || fileType.equals("application/msword")
                || fileType.equals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                || fileType.equals("application/vnd.ms-excel") || fileType.equals("text/csv")
                || fileType.equals("application/vnd.openxmlformats-officedocument.presentationml.presentation")
                || fileType.equals("application/vnd.ms-powerpoint");
    }

    /**
     * Get human-readable Office document type name
     */
    private String getOfficeDocumentTypeName(String mimeType) {
        return switch (mimeType) {
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "Word Document (DOCX)";
            case "application/msword" -> "Word Document (DOC)";
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "Excel Spreadsheet (XLSX)";
            case "application/vnd.ms-excel" -> "Excel Spreadsheet (XLS)";
            case "text/csv" -> "CSV Spreadsheet";
            case "application/vnd.openxmlformats-officedocument.presentationml.presentation" ->
                "PowerPoint Presentation (PPTX)";
            case "application/vnd.ms-powerpoint" -> "PowerPoint Presentation (PPT)";
            default -> "Office Document";
        };
    }

    /**
     * Extract base filename without extension
     */
    private String getBaseFileName(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return "document";
        }

        String baseName = fileName.trim();
        int lastDot = baseName.lastIndexOf('.');
        return lastDot > 0 ? baseName.substring(0, lastDot) : baseName;
    }

}
