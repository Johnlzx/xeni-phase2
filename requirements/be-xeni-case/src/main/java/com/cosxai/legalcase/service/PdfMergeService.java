package com.cosxai.legalcase.service;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.CaseDocument.DocumentStatus;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.xwpf.usermodel.*;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.*;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

@Slf4j
@Service
@RequiredArgsConstructor
public class PdfMergeService {

    private final StorageFileDownloader storageFileDownloader;

    private final StorageClient storageClient;

    private final CaseDocumentRepository caseDocumentRepository;

    private final LegalCaseRepository legalCaseRepository;

    // ==================== Compression Constants ====================
    private static final long DEFAULT_MAX_SIZE_BYTES = 6 * 1024 * 1024; // 6MB for UK gov

    private static final float DEFAULT_JPEG_QUALITY = 0.85f;

    private static final int DEFAULT_MAX_IMAGE_WIDTH = 2000;

    // Minimum settings that maintain document readability
    private static final float MIN_JPEG_QUALITY = 0.40f; // Readable quality for document
                                                         // scans

    private static final int MIN_IMAGE_WIDTH = 1000; // Maintain text legibility

    // Fallback settings - still readable but lower quality (prefer splitting over this)
    private static final float EXTREME_JPEG_QUALITY = 0.30f;

    private static final int EXTREME_IMAGE_WIDTH = 800;

    // ==================== Memory-Efficient Processing Constants ====================
    /**
     * Threshold for switching to streaming mode (pages count). For documents with more
     * than this many pages, use memory-efficient streaming.
     */
    private static final int STREAMING_THRESHOLD_PAGES = 20;

    /**
     * Maximum heap memory to use for PDFBox (50MB). Remaining data spills to disk via
     * scratch file.
     */
    private static final long PDFBOX_MAX_MAIN_MEMORY_BYTES = 50 * 1024 * 1024;

    /**
     * Batch size for streaming page downloads. Pages are downloaded and processed in
     * batches to limit memory usage.
     */
    private static final int STREAMING_BATCH_SIZE = 5;

    // ==================== Image Compression Cache ====================
    /**
     * Cache key for compressed images: content hash + compression settings.
     */
    record ImageCacheKey(int contentHash, float quality, int maxWidth) {
    }

    /**
     * Cache for compressed images to avoid re-compressing same images multiple times.
     * Key: ImageCacheKey (hash + settings), Value: compressed image bytes
     */
    private final Map<ImageCacheKey, byte[]> imageCache = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Clears the image compression cache to release memory. Should be called after merge
     * operations complete.
     */
    private void clearImageCache() {
        int size = imageCache.size();
        imageCache.clear();
        if (size > 0) {
            log.debug("Image cache cleared: {} entries removed", size);
        }
    }

    /**
     * Settings for image compression during PDF merge.
     */
    record CompressionSettings(float jpegQuality, int maxWidth, boolean enabled) {
        static CompressionSettings disabled() {
            return new CompressionSettings(DEFAULT_JPEG_QUALITY, DEFAULT_MAX_IMAGE_WIDTH, false);
        }

        static CompressionSettings withQuality(float quality, int maxWidth) {
            return new CompressionSettings(quality, maxWidth, true);
        }
    }

    // ==================== Size Estimation for Optimized Splitting ====================

    /**
     * Estimate of a file's size when converted to PDF with compression.
     */
    record FileSizeEstimate(FileContent file, long estimatedSize) {
    }

    // PDF overhead per page (header, stream metadata, etc.)
    private static final long PDF_PAGE_OVERHEAD = 5000;

    /**
     * Estimates PDF sizes for all files without full merging. Images are compressed once
     * during estimation and cached for later use.
     */
    private List<FileSizeEstimate> estimateFileSizes(List<FileContent> files, CompressionSettings settings) {
        List<FileSizeEstimate> estimates = new ArrayList<>();
        for (FileContent file : files) {
            long size = estimateSingleFileSize(file, settings);
            estimates.add(new FileSizeEstimate(file, size));
        }
        return estimates;
    }

    /**
     * Estimates the PDF size of a single file. For images: compresses once (cached) and
     * measures. For PDFs: uses original size (PDF overhead already included). For
     * documents: estimates based on content size.
     */
    private long estimateSingleFileSize(FileContent file, CompressionSettings settings) {
        try {
            if (isImageFile(file.fileType())) {
                // Compress the image (result is cached, so this is efficient)
                float quality = settings.enabled() ? settings.jpegQuality() : MIN_JPEG_QUALITY;
                int maxWidth = settings.enabled() ? settings.maxWidth() : MIN_IMAGE_WIDTH;
                byte[] compressed = compressImage(file.content(), quality, maxWidth);
                return compressed.length + PDF_PAGE_OVERHEAD;
            }
            else if (isPdfFile(file.fileType())) {
                // PDF pages are imported as-is, minimal overhead
                return file.content().length;
            }
            else if (isWordFile(file.fileType()) || isExcelFile(file.fileType()) || isCsvFile(file.fileType())) {
                // Text-based documents: estimate based on content, typically smaller as
                // PDF
                return Math.max(10000, file.content().length / 5) + PDF_PAGE_OVERHEAD;
            }
        }
        catch (IOException e) {
            log.warn("Failed to estimate size for file type {}: {}", file.fileType(), e.getMessage());
        }
        // Fallback: use original size + overhead
        return file.content().length + PDF_PAGE_OVERHEAD;
    }

    /**
     * First-Fit Decreasing bin packing algorithm. Sorts files by size descending and
     * places each in the first bin that fits. This approach produces near-optimal results
     * in O(N log N) time.
     */
    private List<List<FileContent>> binPackFiles(List<FileSizeEstimate> estimates, long maxBinSize) {
        // Sort by size descending (First Fit Decreasing)
        List<FileSizeEstimate> sorted = new ArrayList<>(estimates);
        sorted.sort((a, b) -> Long.compare(b.estimatedSize(), a.estimatedSize()));

        List<List<FileContent>> bins = new ArrayList<>();
        List<Long> binSizes = new ArrayList<>();

        // Base PDF overhead for each output file
        long basePdfOverhead = 10000;

        for (FileSizeEstimate est : sorted) {
            // Find first bin that can fit this file
            int binIndex = -1;
            long requiredSize = est.estimatedSize();

            for (int i = 0; i < bins.size(); i++) {
                if (binSizes.get(i) + requiredSize <= maxBinSize) {
                    binIndex = i;
                    break;
                }
            }

            if (binIndex == -1) {
                // Create new bin with base overhead
                bins.add(new ArrayList<>());
                binSizes.add(basePdfOverhead);
                binIndex = bins.size() - 1;
            }

            bins.get(binIndex).add(est.file());
            binSizes.set(binIndex, binSizes.get(binIndex) + requiredSize);
        }

        // Log bin packing results
        log.info("Bin packing: {} files -> {} bins", estimates.size(), bins.size());
        for (int i = 0; i < bins.size(); i++) {
            log.debug("  Bin {}: {} files, estimated {}KB", i + 1, bins.get(i).size(), binSizes.get(i) / 1024);
        }

        return bins;
    }

    /**
     * Merges documents into a single PDF.
     *
     * NOTE: This method intentionally does NOT use @Transactional because it contains
     * long-running I/O operations (file downloads and uploads). Database save is
     * delegated to saveMergedDocument for minimal transaction scope.
     */
    public CaseDocument mergePdfs(List<String> documentIdsInOrder, String caseId, DocumentType documentType,
            BiConsumer<Integer, Integer> progressCallback) {
        return mergePdfs(documentIdsInOrder, caseId, documentType, progressCallback, null);
    }

    /**
     * Merges documents into a single PDF with optional compression.
     *
     * NOTE: This method intentionally does NOT use @Transactional because it contains
     * long-running I/O operations (file downloads and uploads). Database save is
     * delegated to saveMergedDocument for minimal transaction scope.
     * @param maxSizeBytes Target max file size. If null, no compression. If set (e.g.,
     * 6MB), compresses to fit.
     */
    public CaseDocument mergePdfs(List<String> documentIdsInOrder, String caseId, DocumentType documentType,
            BiConsumer<Integer, Integer> progressCallback, Long maxSizeBytes) {

        log.info("Starting document merge for case: {}, documents: {}, type: {}", caseId, documentIdsInOrder.size(),
                documentType);

        // Collect file contents - I/O operations outside transaction
        List<FileContent> fileContents = new ArrayList<>();
        int totalDocs = documentIdsInOrder.size();

        for (int i = 0; i < totalDocs; i++) {
            String documentId = documentIdsInOrder.get(i);
            try {
                CaseDocument doc = caseDocumentRepository.findById(documentId)
                    .orElseThrow(() -> new ResourceNotFoundException("CaseDocument", "id", documentId));

                byte[] content = storageFileDownloader.downloadFileAsBytes(doc.getStorageId());
                fileContents.add(new FileContent(content, doc.getFileType()));

                if (progressCallback != null) {
                    progressCallback.accept(i + 1, totalDocs);
                }

                log.debug("Downloaded file {}/{}: {} ({} bytes, type: {})", i + 1, totalDocs, doc.getTitle(),
                        content.length, doc.getFileType());
            }
            catch (IOException e) {
                log.error("Failed to download document: {}", documentId, e);
                throw new RuntimeException("Failed to download document for merge: " + documentId, e);
            }
        }

        // Merge files - CPU operation, no transaction needed
        byte[] mergedPdfBytes = mergeFilesToPdf(fileContents, maxSizeBytes);
        log.info("Merged {} files into single PDF: {} bytes (maxSize: {})", fileContents.size(), mergedPdfBytes.length,
                maxSizeBytes != null ? maxSizeBytes / (1024 * 1024) + "MB" : "unlimited");

        // Upload to storage - I/O operation outside transaction
        String mergedFileName = generateMergedFileName(documentType);
        CloudFileResponse uploadResponse = uploadMergedPdf(mergedPdfBytes, mergedFileName);

        // Database save - minimal transaction scope
        CaseDocument mergedDocument = saveMergedDocument(caseId, documentType, uploadResponse, documentIdsInOrder);

        log.info("Created merged document: {} with storageId: {} for case: {}", mergedDocument.getId(),
                mergedDocument.getStorageId(), caseId);

        return mergedDocument;
    }

    /**
     * Save merged document to database with minimal transaction scope. Separated from I/O
     * operations to avoid holding database connections during network calls.
     */
    @Transactional
    protected CaseDocument saveMergedDocument(String caseId, DocumentType documentType,
            CloudFileResponse uploadResponse, List<String> sourceDocumentIds) {
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("LegalCase", "id", caseId));
        return createMergedDocument(legalCase, documentType, uploadResponse, sourceDocumentIds);
    }

    // Package-private for testing
    byte[] mergeFilesToPdf(List<FileContent> fileContents) {
        return mergeFilesToPdf(fileContents, null);
    }

    /**
     * Merges files into PDF with optional compression to meet target size. Uses
     * aggressive compression and PDF splitting as fallback.
     * @param fileContents Files to merge
     * @param maxSizeBytes Target max size. If null, no compression. If set, iteratively
     * compresses until target is met.
     * @return Merged PDF bytes. If splitting is needed, returns first part (use
     * mergeFilesToPdfWithSplitting for all parts)
     */
    byte[] mergeFilesToPdf(List<FileContent> fileContents, Long maxSizeBytes) {
        // First, try without compression
        byte[] result = mergeFilesToPdfWithSettings(fileContents, CompressionSettings.disabled());

        // If no size limit or already under limit, return as-is
        if (maxSizeBytes == null || result.length <= maxSizeBytes) {
            if (maxSizeBytes != null) {
                log.info("No compression needed: {} bytes (target: {} bytes)", result.length, maxSizeBytes);
            }
            clearImageCache();
            return result;
        }

        log.info("PDF size {} bytes exceeds target {} bytes, starting aggressive compression...", result.length,
                maxSizeBytes);

        // Phase 1: Iterative quality reduction with width reduction
        float quality = DEFAULT_JPEG_QUALITY;
        int maxWidth = DEFAULT_MAX_IMAGE_WIDTH;

        // Gradual quality reduction while maintaining readability
        float[] qualitySteps = { 0.75f, 0.65f, 0.55f, 0.50f, 0.45f, MIN_JPEG_QUALITY };
        int[] widthSteps = { 1800, 1600, 1400, 1200, 1100, MIN_IMAGE_WIDTH };

        for (int i = 0; i < qualitySteps.length; i++) {
            quality = qualitySteps[i];
            maxWidth = widthSteps[Math.min(i, widthSteps.length - 1)];

            CompressionSettings settings = CompressionSettings.withQuality(quality, maxWidth);
            result = mergeFilesToPdfWithSettings(fileContents, settings);

            if (result.length <= maxSizeBytes) {
                log.info("Compression successful: {} bytes (target: {} bytes, quality: {}, maxWidth: {})",
                        result.length, maxSizeBytes, quality, maxWidth);
                clearImageCache();
                return result;
            }

            log.debug("PDF size {} bytes, trying quality {} with maxWidth {}", result.length, quality, maxWidth);
        }

        // Phase 2: Extreme compression attempt
        log.info("Standard compression insufficient, trying extreme settings...");
        CompressionSettings extremeSettings = CompressionSettings.withQuality(EXTREME_JPEG_QUALITY,
                EXTREME_IMAGE_WIDTH);
        result = mergeFilesToPdfWithSettings(fileContents, extremeSettings);

        if (result.length <= maxSizeBytes) {
            log.warn(
                    "Used extreme compression: {} bytes (target: {} bytes, quality: {}, maxWidth: {}). "
                            + "Document quality may be reduced.",
                    result.length, maxSizeBytes, EXTREME_JPEG_QUALITY, EXTREME_IMAGE_WIDTH);
            clearImageCache();
            return result;
        }

        // Phase 3: Try splitting the PDF
        log.info("Compression cannot meet target ({}MB > {}MB), attempting to split PDF...",
                result.length / (1024 * 1024), maxSizeBytes / (1024 * 1024));

        List<byte[]> splitPdfs = splitAndCompressPdf(fileContents, maxSizeBytes);
        if (!splitPdfs.isEmpty()) {
            log.info("PDF split into {} parts, each under {}MB", splitPdfs.size(), maxSizeBytes / (1024 * 1024));
            clearImageCache();
            // Return first part - caller should use mergeFilesToPdfWithSplitting for all
            // parts
            return splitPdfs.getFirst();
        }

        // Phase 4: Final fallback - return best compressed result with warning
        log.error(
                "Could not compress PDF to target size even with splitting. Final size: {} bytes ({} MB), target: {} bytes ({} MB)",
                result.length, result.length / (1024 * 1024), maxSizeBytes, maxSizeBytes / (1024 * 1024));
        clearImageCache(); // Clean up before throwing
        throw new FileSizeExceededException(String.format(
                "Cannot compress PDF to target size. Final size: %.2f MB, target: %.2f MB. "
                        + "Consider reducing the number of files or using lower resolution images.",
                result.length / (1024.0 * 1024), maxSizeBytes / (1024.0 * 1024)), result.length, maxSizeBytes);
    }

    /**
     * Merges files into PDFs with splitting support. Returns multiple PDFs if content
     * cannot fit in single file under maxSizeBytes.
     */
    public List<byte[]> mergeFilesToPdfWithSplitting(List<FileContent> fileContents, long maxSizeBytes) {
        try {
            // First try without splitting
            byte[] result = mergeFilesToPdfWithSettings(fileContents, CompressionSettings.disabled());
            if (result.length <= maxSizeBytes) {
                return List.of(result);
            }

            // Try compression first
            CompressionSettings extremeSettings = CompressionSettings.withQuality(MIN_JPEG_QUALITY, MIN_IMAGE_WIDTH);
            result = mergeFilesToPdfWithSettings(fileContents, extremeSettings);
            if (result.length <= maxSizeBytes) {
                return List.of(result);
            }

            // Need to split
            return splitAndCompressPdf(fileContents, maxSizeBytes);
        }
        finally {
            clearImageCache();
        }
    }

    /**
     * Splits files into multiple PDFs, each compressed to fit under maxSizeBytes. Uses
     * bin packing algorithm for O(N log N) performance instead of O(N^2).
     *
     * <p>
     * Optimization strategy:
     * <ol>
     * <li>Estimate sizes for all files (images get compressed once and cached)</li>
     * <li>Use First-Fit Decreasing bin packing to minimize number of output PDFs</li>
     * <li>Merge each bin once (using cached compressed images)</li>
     * </ol>
     */
    private List<byte[]> splitAndCompressPdf(List<FileContent> fileContents, long maxSizeBytes) {
        CompressionSettings settings = CompressionSettings.withQuality(MIN_JPEG_QUALITY, MIN_IMAGE_WIDTH);

        // Step 1: Estimate sizes for all files (images get cached during this step)
        log.info("Estimating sizes for {} files...", fileContents.size());
        List<FileSizeEstimate> estimates = estimateFileSizes(fileContents, settings);

        long totalEstimated = estimates.stream().mapToLong(FileSizeEstimate::estimatedSize).sum();
        log.info("Total estimated size: {}KB for {} files (target per batch: {}KB)", totalEstimated / 1024,
                fileContents.size(), maxSizeBytes / 1024);

        // Step 2: Bin pack files into batches
        List<List<FileContent>> batches = binPackFiles(estimates, maxSizeBytes);

        // Step 3: Merge each batch (images are already cached from estimation)
        List<byte[]> results = new ArrayList<>();
        for (int i = 0; i < batches.size(); i++) {
            List<FileContent> batch = batches.get(i);

            // Try normal compression first
            byte[] partResult = mergeFilesToPdfWithSettings(batch, settings);

            // If over limit, try aggressive compression
            if (partResult.length > maxSizeBytes) {
                CompressionSettings aggressive = CompressionSettings.withQuality(EXTREME_JPEG_QUALITY,
                        EXTREME_IMAGE_WIDTH);
                byte[] aggressiveResult = mergeFilesToPdfWithSettings(batch, aggressive);

                // Use aggressive result if it's better
                if (aggressiveResult.length < partResult.length) {
                    partResult = aggressiveResult;
                    log.debug("Part {}: using aggressive compression ({}KB)", i + 1, partResult.length / 1024);
                }

                if (partResult.length > maxSizeBytes) {
                    log.warn("Part {} exceeds target even with aggressive compression: {}KB > {}KB", i + 1,
                            partResult.length / 1024, maxSizeBytes / 1024);
                }
            }

            results.add(partResult);
            log.info("Part {}/{}: {} files, {}KB (target: {}KB)", i + 1, batches.size(), batch.size(),
                    partResult.length / 1024, maxSizeBytes / 1024);
        }

        return results;
    }

    /**
     * Exception thrown when PDF compression cannot meet the target file size.
     */
    public static class FileSizeExceededException extends RuntimeException {

        private final long actualSize;

        private final long targetSize;

        public FileSizeExceededException(String message, long actualSize, long targetSize) {
            super(message);
            this.actualSize = actualSize;
            this.targetSize = targetSize;
        }

        public long getActualSize() {
            return actualSize;
        }

        public long getTargetSize() {
            return targetSize;
        }

    }

    private byte[] mergeFilesToPdfWithSettings(List<FileContent> fileContents, CompressionSettings settings) {
        // Track source PDF documents that must stay open until mergedDocument is saved
        // (importPage keeps references to source COSStreams)
        List<PDDocument> sourceDocuments = new ArrayList<>();

        try (PDDocument mergedDocument = new PDDocument();
                ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {

            for (FileContent fileContent : fileContents) {
                if (isImageFile(fileContent.fileType())) {
                    addImageAsPdfPage(mergedDocument, fileContent.content(), settings);
                }
                else if (isPdfFile(fileContent.fileType())) {
                    addPdfPages(mergedDocument, fileContent.content(), sourceDocuments);
                }
                else if (isWordFile(fileContent.fileType())) {
                    addWordDocPages(mergedDocument, fileContent.content(), fileContent.fileType());
                }
                else if (isExcelFile(fileContent.fileType())) {
                    addExcelPages(mergedDocument, fileContent.content(), fileContent.fileType());
                }
                else if (isCsvFile(fileContent.fileType())) {
                    addCsvPages(mergedDocument, fileContent.content());
                }
                else {
                    log.warn("Unsupported file type for merge: {}, skipping", fileContent.fileType());
                }
            }

            if (mergedDocument.getNumberOfPages() == 0) {
                throw new RuntimeException("No valid files to merge - all files were unsupported types");
            }

            mergedDocument.save(outputStream);
            return outputStream.toByteArray();

        }
        catch (IOException e) {
            log.error("Failed to merge files to PDF", e);
            throw new RuntimeException("Failed to merge files to PDF: " + e.getMessage(), e);
        }
        finally {
            // Close source documents after mergedDocument is saved
            for (PDDocument sourceDoc : sourceDocuments) {
                try {
                    sourceDoc.close();
                }
                catch (IOException e) {
                    log.debug("Error closing source document: {}", e.getMessage());
                }
            }
        }
    }

    private static final float PAGE_MARGIN = 36f; // 0.5 inch margin

    private void addImageAsPdfPage(PDDocument document, byte[] imageBytes) throws IOException {
        addImageAsPdfPage(document, imageBytes, CompressionSettings.disabled());
    }

    private void addImageAsPdfPage(PDDocument document, byte[] imageBytes, CompressionSettings settings)
            throws IOException {
        // For very large images, always apply compression to prevent memory overflow
        byte[] processedBytes = imageBytes;
        BufferedImage image;

        // First, check image dimensions without fully loading
        ImageDimensions dims = getImageDimensions(imageBytes);
        if (dims == null) {
            throw new IOException("Failed to read image - unsupported format or corrupted file");
        }

        long totalPixels = (long) dims.width * dims.height;
        boolean isLargeImage = totalPixels > MAX_IMAGE_PIXELS;

        if (settings.enabled() || isLargeImage) {
            // Apply compression (handles large images safely with progressive scaling)
            float quality = settings.enabled() ? settings.jpegQuality() : DEFAULT_JPEG_QUALITY;
            int maxWidth = settings.enabled() ? settings.maxWidth() : DEFAULT_MAX_IMAGE_WIDTH;
            processedBytes = compressImage(imageBytes, quality, maxWidth);
            image = ImageIO.read(new ByteArrayInputStream(processedBytes));
        }
        else {
            // Image is small enough to read directly
            image = ImageIO.read(new ByteArrayInputStream(imageBytes));
        }

        if (image == null) {
            throw new IOException("Failed to read image - unsupported format or corrupted file");
        }

        float imageWidth = image.getWidth();
        float imageHeight = image.getHeight();

        // Use A4 page size for consistent layout
        PDRectangle pageSize = PDRectangle.A4;
        PDPage page = new PDPage(pageSize);
        document.addPage(page);

        // Calculate available area (page size minus margins)
        float availableWidth = pageSize.getWidth() - (2 * PAGE_MARGIN);
        float availableHeight = pageSize.getHeight() - (2 * PAGE_MARGIN);

        // Calculate scale to fit image within available area while maintaining aspect
        // ratio
        float scaleX = availableWidth / imageWidth;
        float scaleY = availableHeight / imageHeight;
        float scale = Math.min(scaleX, scaleY);

        // Calculate scaled dimensions
        float scaledWidth = imageWidth * scale;
        float scaledHeight = imageHeight * scale;

        // Calculate position to center the image on the page
        float x = PAGE_MARGIN + (availableWidth - scaledWidth) / 2;
        float y = PAGE_MARGIN + (availableHeight - scaledHeight) / 2;

        PDImageXObject pdImage = PDImageXObject.createFromByteArray(document, processedBytes, "image");

        try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
            contentStream.drawImage(pdImage, x, y, scaledWidth, scaledHeight);
        }

        log.debug("Added image as PDF page: {}x{} pixels, scaled to {}x{}, compressed: {}, wasLargeImage: {}",
                dims.width, dims.height, (int) scaledWidth, (int) scaledHeight, settings.enabled(), isLargeImage);
    }

    /**
     * Gets image dimensions without fully loading the image into memory.
     */
    private ImageDimensions getImageDimensions(byte[] imageBytes) {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(imageBytes))) {
            Iterator<javax.imageio.ImageReader> readers = ImageIO.getImageReaders(iis);
            if (readers.hasNext()) {
                javax.imageio.ImageReader reader = readers.next();
                try {
                    reader.setInput(iis);
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    return new ImageDimensions(width, height);
                }
                finally {
                    reader.dispose();
                }
            }
        }
        catch (IOException e) {
            log.debug("Failed to get image dimensions: {}", e.getMessage());
        }
        return null;
    }

    private record ImageDimensions(int width, int height) {
    }

    /**
     * Reads an image with subsampling to reduce memory usage for very large images.
     * Subsampling reads every Nth pixel, effectively reducing resolution by factor N.
     */
    private BufferedImage readImageWithSubsampling(byte[] imageBytes, int subsampleFactor) {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(imageBytes))) {
            Iterator<javax.imageio.ImageReader> readers = ImageIO.getImageReaders(iis);
            if (readers.hasNext()) {
                javax.imageio.ImageReader reader = readers.next();
                try {
                    reader.setInput(iis);
                    javax.imageio.ImageReadParam param = reader.getDefaultReadParam();
                    param.setSourceSubsampling(subsampleFactor, subsampleFactor, 0, 0);
                    return reader.read(0, param);
                }
                finally {
                    reader.dispose();
                }
            }
        }
        catch (IOException e) {
            log.warn("Failed to read image with subsampling: {}", e.getMessage());
        }
        return null;
    }

    // Maximum pixels to prevent memory overflow (50 megapixels)
    private static final long MAX_IMAGE_PIXELS = 50_000_000L;

    /**
     * Compresses an image to JPEG format with specified quality and max width. Uses
     * caching to avoid re-compressing the same image multiple times. Handles extremely
     * large images by subsampling during read and progressive downscaling.
     */
    private byte[] compressImage(byte[] imageBytes, float quality, int maxWidth) throws IOException {
        // Check cache first
        ImageCacheKey cacheKey = new ImageCacheKey(java.util.Arrays.hashCode(imageBytes), quality, maxWidth);
        byte[] cached = imageCache.get(cacheKey);
        if (cached != null) {
            log.debug("Image cache HIT: quality={}, maxWidth={}, size={}KB", quality, maxWidth, cached.length / 1024);
            return cached;
        }

        // First get dimensions without loading entire image
        ImageDimensions dims = getImageDimensions(imageBytes);
        if (dims == null) {
            return imageBytes; // Return original if can't read dimensions
        }

        int originalWidth = dims.width;
        int originalHeight = dims.height;
        long totalPixels = (long) originalWidth * originalHeight;

        log.debug("Processing image: {}x{} ({} megapixels, {} bytes)", originalWidth, originalHeight,
                totalPixels / 1_000_000, imageBytes.length);

        // For extremely large images, use subsampling during read
        BufferedImage originalImage;
        if (totalPixels > MAX_IMAGE_PIXELS * 2) {
            // Calculate subsampling factor to bring image to safe size
            int subsampleFactor = (int) Math.ceil(Math.sqrt((double) totalPixels / MAX_IMAGE_PIXELS));
            originalImage = readImageWithSubsampling(imageBytes, subsampleFactor);
            if (originalImage == null) {
                return imageBytes;
            }
            log.info("Read large image with {}x subsampling: {}x{} -> {}x{}", subsampleFactor, originalWidth,
                    originalHeight, originalImage.getWidth(), originalImage.getHeight());
            // Update dimensions to reflect subsampled size
            originalWidth = originalImage.getWidth();
            originalHeight = originalImage.getHeight();
            totalPixels = (long) originalWidth * originalHeight;
        }
        else {
            originalImage = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (originalImage == null) {
                return imageBytes;
            }
        }

        // Calculate target dimensions
        int newWidth = originalWidth;
        int newHeight = originalHeight;

        // First constraint: maxWidth
        if (originalWidth > maxWidth) {
            float ratio = (float) maxWidth / originalWidth;
            newWidth = maxWidth;
            newHeight = Math.round(originalHeight * ratio);
        }

        // Second constraint: prevent memory overflow for extremely large images
        long newPixels = (long) newWidth * newHeight;
        if (newPixels > MAX_IMAGE_PIXELS) {
            // Scale down to fit within safe pixel limit
            double safeRatio = Math.sqrt((double) MAX_IMAGE_PIXELS / newPixels);
            newWidth = (int) (newWidth * safeRatio);
            newHeight = (int) (newHeight * safeRatio);
            log.info("Image too large ({} megapixels), scaling down to {}x{} ({} megapixels)", totalPixels / 1_000_000,
                    newWidth, newHeight, (long) newWidth * newHeight / 1_000_000);
        }

        // Create scaled image with safe dimensions
        BufferedImage scaledImage;
        if (newWidth != originalWidth || newHeight != originalHeight) {
            scaledImage = scaleImageSafely(originalImage, newWidth, newHeight);
        }
        else if (originalImage.getType() != BufferedImage.TYPE_INT_RGB) {
            // Convert to RGB for JPEG (no alpha channel)
            scaledImage = convertToRgb(originalImage, newWidth, newHeight);
        }
        else {
            scaledImage = originalImage;
        }

        // Compress to JPEG
        byte[] compressedBytes = writeJpeg(scaledImage, quality);

        log.debug("Compressed image: {}x{} -> {}x{}, {} bytes -> {} bytes (quality: {})", originalWidth, originalHeight,
                newWidth, newHeight, imageBytes.length, compressedBytes.length, quality);

        // Store in cache for future use
        imageCache.put(cacheKey, compressedBytes);
        log.debug("Image cache STORE: quality={}, maxWidth={}, size={}KB", quality, maxWidth,
                compressedBytes.length / 1024);

        return compressedBytes;
    }

    /**
     * Scales image safely, handling very large images through progressive scaling.
     */
    private BufferedImage scaleImageSafely(BufferedImage source, int targetWidth, int targetHeight) {
        int currentWidth = source.getWidth();
        int currentHeight = source.getHeight();
        BufferedImage current = source;

        // For very large images, scale progressively in steps (max 2x reduction per step)
        // This prevents memory overflow during single-step scaling
        while (currentWidth > targetWidth * 2 || currentHeight > targetHeight * 2) {
            int nextWidth = Math.max(targetWidth, currentWidth / 2);
            int nextHeight = Math.max(targetHeight, currentHeight / 2);

            BufferedImage scaled = new BufferedImage(nextWidth, nextHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = scaled.createGraphics();
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2d.setColor(Color.WHITE);
            g2d.fillRect(0, 0, nextWidth, nextHeight);
            g2d.drawImage(current, 0, 0, nextWidth, nextHeight, null);
            g2d.dispose();

            // Release previous intermediate image (except original)
            if (current != source) {
                current.flush();
            }

            current = scaled;
            currentWidth = nextWidth;
            currentHeight = nextHeight;

            log.debug("Progressive scaling: -> {}x{}", nextWidth, nextHeight);
        }

        // Final scale to target size
        if (currentWidth != targetWidth || currentHeight != targetHeight) {
            BufferedImage finalImage = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = finalImage.createGraphics();
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2d.setColor(Color.WHITE);
            g2d.fillRect(0, 0, targetWidth, targetHeight);
            g2d.drawImage(current, 0, 0, targetWidth, targetHeight, null);
            g2d.dispose();

            if (current != source) {
                current.flush();
            }
            return finalImage;
        }

        return current;
    }

    private BufferedImage convertToRgb(BufferedImage source, int width, int height) {
        BufferedImage rgbImage = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = rgbImage.createGraphics();
        g2d.setColor(Color.WHITE);
        g2d.fillRect(0, 0, width, height);
        g2d.drawImage(source, 0, 0, null);
        g2d.dispose();
        return rgbImage;
    }

    private byte[] writeJpeg(BufferedImage image, float quality) throws IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ImageWriter jpegWriter = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam param = jpegWriter.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);

        try (ImageOutputStream ios = ImageIO.createImageOutputStream(outputStream)) {
            jpegWriter.setOutput(ios);
            jpegWriter.write(null, new IIOImage(image, null, null), param);
        }
        finally {
            jpegWriter.dispose();
        }

        return outputStream.toByteArray();
    }

    /**
     * Adds pages from a PDF to the merged document. Source document is added to
     * sourceDocuments list and must be closed after merge is saved.
     */
    private void addPdfPages(PDDocument mergedDocument, byte[] pdfBytes, List<PDDocument> sourceDocuments)
            throws IOException {
        PDDocument sourceDoc = PDDocument.load(new ByteArrayInputStream(pdfBytes));
        sourceDocuments.add(sourceDoc); // Keep open until merged document is saved
        for (PDPage page : sourceDoc.getPages()) {
            // importPage keeps references to source COSStreams
            mergedDocument.importPage(page);
        }
        log.debug("Added {} pages from PDF", sourceDoc.getNumberOfPages());
    }

    // ==================== Word Document Conversion ====================

    private void addWordDocPages(PDDocument document, byte[] docBytes, String fileType) throws IOException {
        List<String> paragraphs = new ArrayList<>();

        if ("application/vnd.openxmlformats-officedocument.wordprocessingml.document".equalsIgnoreCase(fileType)) {
            // DOCX format
            try (XWPFDocument docx = new XWPFDocument(new ByteArrayInputStream(docBytes))) {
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
            // DOC format
            try (HWPFDocument doc = new HWPFDocument(new ByteArrayInputStream(docBytes));
                    WordExtractor extractor = new WordExtractor(doc)) {
                for (String para : extractor.getParagraphText()) {
                    if (para != null && !para.trim().isEmpty()) {
                        paragraphs.add(para.trim());
                    }
                }
            }
        }

        renderTextToPdf(document, paragraphs);
        log.debug("Added Word document with {} paragraphs", paragraphs.size());
    }

    private List<String> extractTableText(XWPFTable table) {
        List<String> rows = new ArrayList<>();
        for (XWPFTableRow row : table.getRows()) {
            StringBuilder rowText = new StringBuilder();
            for (XWPFTableCell cell : row.getTableCells()) {
                if (rowText.length() > 0) {
                    rowText.append(" | ");
                }
                rowText.append(cell.getText());
            }
            if (rowText.length() > 0) {
                rows.add(rowText.toString());
            }
        }
        return rows;
    }

    // ==================== Excel Conversion ====================

    private void addExcelPages(PDDocument document, byte[] excelBytes, String fileType) throws IOException {
        List<SheetData> sheets = new ArrayList<>();

        try (Workbook workbook = createWorkbook(excelBytes, fileType)) {
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                String sheetName = sheet.getSheetName();
                List<List<String>> sheetRows = new ArrayList<>();

                for (Row row : sheet) {
                    List<String> rowData = new ArrayList<>();
                    for (Cell cell : row) {
                        rowData.add(getCellValueAsString(cell));
                    }
                    if (!rowData.isEmpty() && rowData.stream().anyMatch(s -> !s.isEmpty())) {
                        sheetRows.add(rowData);
                    }
                }

                if (!sheetRows.isEmpty()) {
                    sheets.add(new SheetData(sheetName, sheetRows));
                }
            }
        }

        // Render all sheets using continuous layout (multiple sheets can share same page)
        renderMultipleTablesToPdf(document, sheets);
        log.debug("Added Excel workbook with {} sheets", sheets.size());
    }

    private record SheetData(String name, List<List<String>> rows) {
    }

    private Workbook createWorkbook(byte[] bytes, String fileType) throws IOException {
        ByteArrayInputStream bis = new ByteArrayInputStream(bytes);
        if ("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet".equalsIgnoreCase(fileType)) {
            return new XSSFWorkbook(bis);
        }
        else {
            return new HSSFWorkbook(bis);
        }
    }

    private String getCellValueAsString(Cell cell) {
        if (cell == null) {
            return "";
        }
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(cell)) {
                    yield cell.getLocalDateTimeCellValue().toString();
                }
                double value = cell.getNumericCellValue();
                if (value == Math.floor(value)) {
                    yield String.valueOf((long) value);
                }
                yield String.valueOf(value);
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> {
                try {
                    yield String.valueOf(cell.getNumericCellValue());
                }
                catch (Exception e) {
                    yield cell.getStringCellValue();
                }
            }
            default -> "";
        };
    }

    // ==================== CSV Conversion ====================

    private void addCsvPages(PDDocument document, byte[] csvBytes) throws IOException {
        List<List<String>> data = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(csvBytes)))) {
            String line;
            while ((line = reader.readLine()) != null) {
                List<String> row = parseCsvLine(line);
                if (!row.isEmpty() && row.stream().anyMatch(s -> !s.isEmpty())) {
                    data.add(row);
                }
            }
        }

        if (!data.isEmpty()) {
            renderTableToPdf(document, data);
        }
        log.debug("Added CSV with {} rows", data.size());
    }

    private List<String> parseCsvLine(String line) {
        List<String> result = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder field = new StringBuilder();

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            }
            else if (c == ',' && !inQuotes) {
                result.add(field.toString().trim());
                field = new StringBuilder();
            }
            else {
                field.append(c);
            }
        }
        result.add(field.toString().trim());
        return result;
    }

    // ==================== PDF Rendering Helpers ====================

    private static final float FONT_SIZE = 10f;

    private static final float LINE_HEIGHT = 14f;

    private static final float TABLE_FONT_SIZE = 8f;

    private static final float TABLE_LINE_HEIGHT = 12f;

    private static final float TABLE_CELL_PADDING = 6f;

    // CJK font paths for different operating systems
    private static final String[] CJK_FONT_PATHS = {
            // macOS fonts
            "/System/Library/Fonts/PingFang.ttc", "/System/Library/Fonts/STHeiti Light.ttc",
            "/Library/Fonts/Arial Unicode.ttf",
            // Windows fonts
            "C:/Windows/Fonts/msyh.ttc", // Microsoft YaHei
            "C:/Windows/Fonts/simsun.ttc", // SimSun
            // Linux fonts (various distributions)
            "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/google-noto-cjk/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/truetype/droid/DroidSansFallbackFull.ttf",
            // Alpine Linux / Docker
            "/usr/share/fonts/noto/NotoSansSC-Regular.otf", "/usr/share/fonts/wenquanyi/wqy-zenhei/wqy-zenhei.ttc" };

    // Embedded font resource path (fallback for Docker/cloud environments)
    private static final String EMBEDDED_FONT_RESOURCE = "fonts/NotoSansSC-Regular.ttf";

    /**
     * Loads a font that supports CJK (Chinese/Japanese/Korean) characters. Tries system
     * fonts first, then embedded font, finally falls back to Helvetica. Uses font
     * subsetting to only embed characters actually used (reduces size from ~15MB to
     * ~50KB).
     */
    private PDFont loadCjkFont(PDDocument document) {
        // 1. Try system fonts with subsetting enabled
        for (String fontPath : CJK_FONT_PATHS) {
            File fontFile = new File(fontPath);
            if (fontFile.exists()) {
                try {
                    byte[] fontData = java.nio.file.Files.readAllBytes(fontFile.toPath());
                    // Enable subsetting (third parameter = true) to only embed used
                    // characters
                    PDFont font = PDType0Font.load(document, new ByteArrayInputStream(fontData), true);
                    log.debug("Loaded system CJK font with subsetting: {}", fontPath);
                    return font;
                }
                catch (IOException e) {
                    log.debug("Failed to load font {}: {}", fontPath, e.getMessage());
                }
            }
        }

        // 2. Try embedded font from classpath (for Docker/cloud environments)
        try {
            InputStream fontStream = getClass().getClassLoader().getResourceAsStream(EMBEDDED_FONT_RESOURCE);
            if (fontStream != null) {
                byte[] fontData = fontStream.readAllBytes();
                fontStream.close();
                // Enable subsetting to dramatically reduce font size
                PDFont font = PDType0Font.load(document, new ByteArrayInputStream(fontData), true);
                log.info("Loaded embedded CJK font with subsetting: {}", EMBEDDED_FONT_RESOURCE);
                return font;
            }
        }
        catch (IOException e) {
            log.debug("Failed to load embedded font: {}", e.getMessage());
        }

        // 3. Final fallback - Helvetica (CJK will not render correctly)
        log.warn("No CJK font found! Chinese/Japanese/Korean characters may not render correctly. "
                + "To fix: add {} to src/main/resources/", EMBEDDED_FONT_RESOURCE);
        return PDType1Font.HELVETICA;
    }

    private void renderTextToPdf(PDDocument document, List<String> paragraphs) throws IOException {
        PDRectangle pageSize = PDRectangle.A4;
        float contentWidth = pageSize.getWidth() - (2 * PAGE_MARGIN);
        float yStart = pageSize.getHeight() - PAGE_MARGIN;
        float yPosition = yStart;

        PDPage currentPage = new PDPage(pageSize);
        document.addPage(currentPage);
        PDPageContentStream contentStream = new PDPageContentStream(document, currentPage);

        // Use CJK font to support full-width characters
        PDFont font = loadCjkFont(document);
        contentStream.setFont(font, FONT_SIZE);

        for (String paragraph : paragraphs) {
            // Sanitize text before width calculation to avoid encoding errors
            String sanitizedParagraph = sanitizeTextPreservingNewlines(paragraph);
            List<String> lines = wrapText(sanitizedParagraph, font, FONT_SIZE, contentWidth);

            for (String line : lines) {
                if (yPosition < PAGE_MARGIN + LINE_HEIGHT) {
                    // Start new page
                    contentStream.close();
                    currentPage = new PDPage(pageSize);
                    document.addPage(currentPage);
                    contentStream = new PDPageContentStream(document, currentPage);
                    contentStream.setFont(font, FONT_SIZE);
                    yPosition = yStart;
                }

                contentStream.beginText();
                contentStream.newLineAtOffset(PAGE_MARGIN, yPosition);
                contentStream.showText(line);
                contentStream.endText();
                yPosition -= LINE_HEIGHT;
            }
            yPosition -= LINE_HEIGHT / 2; // Paragraph spacing
        }

        contentStream.close();
    }

    // Column threshold for switching to landscape mode
    private static final int LANDSCAPE_COLUMN_THRESHOLD = 5;

    /**
     * Renders multiple tables (sheets) continuously on shared pages. Small tables will
     * share the same page instead of each starting on a new page. Supports multi-line
     * cells with text wrapping. Automatically switches to landscape mode for sheets with
     * many columns.
     */
    private void renderMultipleTablesToPdf(PDDocument document, List<SheetData> sheets) throws IOException {
        if (sheets.isEmpty()) {
            return;
        }

        // Use CJK font to support full-width characters
        PDFont font = loadCjkFont(document);

        // Track current page state
        PDRectangle currentPageSize = null;
        PDPage currentPage = null;
        PDPageContentStream contentStream = null;
        float yPosition = 0;

        for (int sheetIndex = 0; sheetIndex < sheets.size(); sheetIndex++) {
            SheetData sheet = sheets.get(sheetIndex);
            List<List<String>> data = sheet.rows();

            if (data.isEmpty()) {
                continue;
            }

            // Calculate column count and determine optimal page orientation
            int maxCols = data.stream().mapToInt(List::size).max().orElse(0);
            PDRectangle optimalPageSize = determineOptimalPageSize(maxCols);

            // Check if we need to switch page orientation or start first page
            boolean needNewPage = currentPage == null || currentPageSize == null
                    || !isSameOrientation(currentPageSize, optimalPageSize)
                    || yPosition < PAGE_MARGIN + LINE_HEIGHT * 3;

            if (needNewPage) {
                if (contentStream != null) {
                    contentStream.close();
                }
                currentPageSize = optimalPageSize;
                currentPage = new PDPage(currentPageSize);
                document.addPage(currentPage);
                contentStream = new PDPageContentStream(document, currentPage);
                yPosition = currentPageSize.getHeight() - PAGE_MARGIN;
            }

            float contentWidth = currentPageSize.getWidth() - (2 * PAGE_MARGIN);
            float yStart = currentPageSize.getHeight() - PAGE_MARGIN;
            float colWidth = contentWidth / Math.max(maxCols, 1);
            float cellTextWidth = colWidth - TABLE_CELL_PADDING * 2;

            // Calculate dynamic font size based on column count
            float tableFontSize = calculateTableFontSize(maxCols, contentWidth);
            float tableLineHeight = calculateLineHeight(tableFontSize);

            // Draw sheet name header
            contentStream.setFont(font, FONT_SIZE);
            contentStream.beginText();
            contentStream.newLineAtOffset(PAGE_MARGIN, yPosition);
            contentStream.showText(sanitizeText("Sheet: " + sheet.name()));
            contentStream.endText();
            yPosition -= LINE_HEIGHT * 1.5f;

            // Draw table rows with multi-line support
            contentStream.setFont(font, tableFontSize);
            for (List<String> row : data) {
                // Pre-calculate wrapped lines for each cell to determine row height
                List<List<String>> cellLines = new ArrayList<>();
                int maxLines = 1;
                for (int i = 0; i < maxCols; i++) {
                    String cellText = i < row.size() ? row.get(i) : "";
                    List<String> lines = wrapText(cellText, font, tableFontSize, cellTextWidth);
                    cellLines.add(lines);
                    maxLines = Math.max(maxLines, lines.size());
                }

                float rowHeight = (maxLines * tableLineHeight) + TABLE_CELL_PADDING * 2;

                // Check if we need a new page for this row
                if (yPosition < PAGE_MARGIN + rowHeight) {
                    contentStream.close();
                    currentPage = new PDPage(currentPageSize);
                    document.addPage(currentPage);
                    contentStream = new PDPageContentStream(document, currentPage);
                    contentStream.setFont(font, tableFontSize);
                    yPosition = yStart;
                }

                // Draw cells
                float xPosition = PAGE_MARGIN;
                for (int i = 0; i < maxCols; i++) {
                    // Draw cell border
                    contentStream.setStrokingColor(Color.LIGHT_GRAY);
                    contentStream.addRect(xPosition, yPosition - rowHeight, colWidth, rowHeight);
                    contentStream.stroke();

                    // Draw cell text (multiple lines)
                    List<String> lines = cellLines.get(i);
                    float textY = yPosition - TABLE_CELL_PADDING - tableLineHeight + 2;
                    for (String line : lines) {
                        contentStream.beginText();
                        contentStream.newLineAtOffset(xPosition + TABLE_CELL_PADDING, textY);
                        contentStream.showText(line);
                        contentStream.endText();
                        textY -= tableLineHeight;
                    }

                    xPosition += colWidth;
                }
                yPosition -= rowHeight;
            }

            // Add spacing between sheets
            if (sheetIndex < sheets.size() - 1) {
                yPosition -= LINE_HEIGHT * 2;
            }
        }

        if (contentStream != null) {
            contentStream.close();
        }
    }

    /**
     * Determines optimal page size (A4 portrait or landscape) based on column count.
     */
    private PDRectangle determineOptimalPageSize(int columnCount) {
        if (columnCount > LANDSCAPE_COLUMN_THRESHOLD) {
            // A4 Landscape
            return new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
        }
        return PDRectangle.A4;
    }

    /**
     * Calculates optimal font size based on column count and available width. Reduces
     * font size for tables with many columns to ensure readability.
     */
    private float calculateTableFontSize(int columnCount, float contentWidth) {
        float colWidth = contentWidth / Math.max(columnCount, 1);

        // Target: each column should have at least 40pt for text (after padding)
        float minColWidthForDefaultFont = 50f;

        if (colWidth >= minColWidthForDefaultFont) {
            return TABLE_FONT_SIZE; // 8pt default
        }

        // Scale font proportionally, with minimum of 5pt
        float scaledFont = TABLE_FONT_SIZE * (colWidth / minColWidthForDefaultFont);
        return Math.max(scaledFont, 5f);
    }

    /**
     * Calculates line height based on font size.
     */
    private float calculateLineHeight(float fontSize) {
        return fontSize * 1.4f;
    }

    private boolean isLandscape(PDRectangle pageSize) {
        return pageSize.getWidth() > pageSize.getHeight();
    }

    private boolean isSameOrientation(PDRectangle size1, PDRectangle size2) {
        return isLandscape(size1) == isLandscape(size2);
    }

    /**
     * Renders a single table to PDF (starts on a new page). Used for CSV files.
     */
    private void renderTableToPdf(PDDocument document, List<List<String>> data) throws IOException {
        if (data.isEmpty()) {
            return;
        }
        // Wrap as single sheet and use the continuous renderer
        renderMultipleTablesToPdf(document, List.of(new SheetData("Data", data)));
    }

    /**
     * Wraps text to fit within maxWidth, preserving explicit line breaks from Excel
     * cells. First splits by newlines (\n), then wraps each segment by width.
     */
    private List<String> wrapText(String text, PDFont font, float fontSize, float maxWidth) throws IOException {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return List.of("");
        }

        // First, split by explicit line breaks (Excel cell line breaks)
        String[] explicitLines = text.split("\n");

        for (String explicitLine : explicitLines) {
            String sanitizedLine = sanitizeTextPreservingNewlines(explicitLine.trim());
            if (sanitizedLine.isEmpty()) {
                lines.add("");
                continue;
            }

            // Then wrap by width
            String[] words = sanitizedLine.split("\\s+");
            StringBuilder currentLine = new StringBuilder();

            for (String word : words) {
                String testLine = currentLine.length() == 0 ? word : currentLine + " " + word;
                float width = font.getStringWidth(testLine) / 1000 * fontSize;

                if (width > maxWidth && currentLine.length() > 0) {
                    lines.add(currentLine.toString());
                    currentLine = new StringBuilder(word);
                }
                else {
                    currentLine = new StringBuilder(testLine);
                }
            }

            if (currentLine.length() > 0) {
                lines.add(currentLine.toString());
            }
        }

        return lines.isEmpty() ? List.of("") : lines;
    }

    private String truncateText(String text, PDFont font, float fontSize, float maxWidth) throws IOException {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String sanitized = sanitizeText(text);
        float width = font.getStringWidth(sanitized) / 1000 * fontSize;
        if (width <= maxWidth) {
            return sanitized;
        }

        // Truncate with ellipsis
        for (int i = sanitized.length() - 1; i > 0; i--) {
            String truncated = sanitized.substring(0, i) + "...";
            if (font.getStringWidth(truncated) / 1000 * fontSize <= maxWidth) {
                return truncated;
            }
        }
        return "...";
    }

    private String sanitizeText(String text) {
        if (text == null) {
            return "";
        }
        // Remove characters that PDFBox can't encode with standard fonts
        return text.replaceAll("[^\\x00-\\x7F]", "?").replace("\t", "    ").replace("\r", "").replace("\n", " ");
    }

    /**
     * Sanitizes text for PDF rendering but preserves newlines and CJK characters. Only
     * removes control characters that cause PDF rendering issues.
     */
    private String sanitizeTextPreservingNewlines(String text) {
        if (text == null) {
            return "";
        }
        // Keep CJK and full-width characters, only remove problematic control characters
        return text.replace("\t", "    ").replace("\r", "").replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]", ""); // Remove
                                                                                                                       // control
                                                                                                                       // chars
                                                                                                                       // except
                                                                                                                       // \n
    }

    private boolean isImageFile(String fileType) {
        return fileType != null && fileType.toLowerCase().startsWith("image/");
    }

    private boolean isPdfFile(String fileType) {
        return "application/pdf".equalsIgnoreCase(fileType);
    }

    private boolean isWordFile(String fileType) {
        return "application/msword".equalsIgnoreCase(fileType)
                || "application/vnd.openxmlformats-officedocument.wordprocessingml.document".equalsIgnoreCase(fileType);
    }

    private boolean isExcelFile(String fileType) {
        return "application/vnd.ms-excel".equalsIgnoreCase(fileType)
                || "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet".equalsIgnoreCase(fileType);
    }

    private boolean isCsvFile(String fileType) {
        return "text/csv".equalsIgnoreCase(fileType);
    }

    private String generateMergedFileName(DocumentType documentType) {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String typeName = documentType != null ? documentType.name() : "MERGED";
        return typeName + "_Merged_" + timestamp + ".pdf";
    }

    private CloudFileResponse uploadMergedPdf(byte[] pdfBytes, String fileName) {
        try {
            MultipartFile multipartFile = new MockMultipartFile(fileName, fileName, "application/pdf", pdfBytes);

            ResponseEntity<CloudFileResponse> response = storageClient.uploadFile(multipartFile);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new RuntimeException("Failed to upload merged PDF: HTTP " + response.getStatusCode());
            }

            CloudFileResponse fileResponse = response.getBody();
            log.info("Uploaded merged PDF: storageId={}, path={}", fileResponse.getId(), fileResponse.getStoragePath());

            return fileResponse;

        }
        catch (Exception e) {
            log.error("Failed to upload merged PDF: {}", fileName, e);
            throw new RuntimeException("Failed to upload merged PDF: " + e.getMessage(), e);
        }
    }

    private CaseDocument createMergedDocument(LegalCase legalCase, DocumentType documentType,
            CloudFileResponse uploadResponse, List<String> sourceDocumentIds) {

        CaseDocument mergedDocument = CaseDocument.builder()
            .legalCase(legalCase)
            .title(uploadResponse.getOriginalName())
            .filePath(uploadResponse.getStoragePath())
            .fileType("application/pdf")
            .fileSize(uploadResponse.getFileSize())
            .storageId(uploadResponse.getId())
            .status(DocumentStatus.SUBMITTED)
            .documentType(documentType)
            .documentCategory(CaseDocument.DocumentCategory.REFERENCE_DOCUMENT)
            .sourceType("MERGED")
            .isActive(false)
            .build();

        CaseDocument savedDocument = caseDocumentRepository.save(mergedDocument);

        legalCase.incrementDocumentsVersion();
        legalCaseRepository.save(legalCase);

        return savedDocument;
    }

    public int countPagesInPdf(byte[] pdfBytes) {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdfBytes))) {
            return document.getNumberOfPages();
        }
        catch (IOException e) {
            log.warn("Failed to count pages in PDF", e);
            return 0;
        }
    }

    // ==================== Page Image Merge ====================

    // Thread pool for parallel downloads - use virtual threads if available (Java 21+)
    private static final int PARALLEL_DOWNLOAD_THREADS = 8;

    /**
     * Merge page images into a single PDF. Automatically switches to streaming mode for
     * large page counts to prevent OOM.
     *
     * <p>
     * Memory optimization strategy:
     * <ul>
     * <li>For small documents (≤20 pages): Use parallel download + in-memory merge</li>
     * <li>For large documents (>20 pages): Use streaming mode with disk-backed
     * PDFBox</li>
     * </ul>
     * @param pageStorageIds List of storage IDs for page images in order
     * @param maxSizeBytes Target max file size (e.g., 6MB for UK gov). If null, no
     * compression.
     * @param progressCallback Callback for progress updates (current, total)
     * @return Merged PDF bytes
     */
    public byte[] mergePageImagesIntoPdf(List<String> pageStorageIds, Long maxSizeBytes,
            BiConsumer<Integer, Integer> progressCallback) {

        int totalPages = pageStorageIds.size();

        if (totalPages == 0) {
            return new byte[0];
        }

        // Use streaming mode for large documents to prevent OOM
        if (totalPages > STREAMING_THRESHOLD_PAGES) {
            log.info("Using streaming mode for {} pages (threshold: {})", totalPages, STREAMING_THRESHOLD_PAGES);
            return mergePageImagesStreamingMode(pageStorageIds, maxSizeBytes, progressCallback);
        }

        // Standard mode for small documents
        log.info("Merging {} page images into PDF (standard mode), maxSize: {}", totalPages,
                maxSizeBytes != null ? maxSizeBytes / (1024 * 1024) + "MB" : "unlimited");

        long startTime = System.currentTimeMillis();

        // Use parallel download for better performance
        List<FileContent> fileContents = downloadPagesInParallel(pageStorageIds, progressCallback);

        long downloadTime = System.currentTimeMillis() - startTime;
        log.info("Downloaded {} pages in {}ms (parallel)", totalPages, downloadTime);

        byte[] mergedPdfBytes = mergeFilesToPdf(fileContents, maxSizeBytes);

        long totalTime = System.currentTimeMillis() - startTime;
        log.info("Merged {} page images into PDF: {} bytes in {}ms (download: {}ms)", totalPages, mergedPdfBytes.length,
                totalTime, downloadTime);

        return mergedPdfBytes;
    }

    /**
     * Memory-efficient streaming mode for merging large numbers of pages.
     *
     * <p>
     * Key optimizations:
     * <ul>
     * <li>Uses disk-backed PDFBox scratch file (limits heap to 50MB)</li>
     * <li>Downloads pages in small batches (5 at a time)</li>
     * <li>Processes and discards each page before loading the next batch</li>
     * <li>Explicit GC hints after each batch to prevent memory accumulation</li>
     * <li>Writes to temp file to avoid holding entire PDF in memory</li>
     * </ul>
     * @param pageStorageIds List of storage IDs for page images in order
     * @param maxSizeBytes Target max file size. If null, no compression.
     * @param progressCallback Callback for progress updates
     * @return Merged PDF bytes
     */
    private byte[] mergePageImagesStreamingMode(List<String> pageStorageIds, Long maxSizeBytes,
            BiConsumer<Integer, Integer> progressCallback) {

        int totalPages = pageStorageIds.size();
        long startTime = System.currentTimeMillis();

        log.info("Starting streaming merge for {} pages (batch size: {}, max memory: {}MB)", totalPages,
                STREAMING_BATCH_SIZE, PDFBOX_MAX_MAIN_MEMORY_BYTES / (1024 * 1024));

        // Determine compression settings based on page count and size limit
        CompressionSettings settings = determineStreamingCompressionSettings(totalPages, maxSizeBytes);

        File tempPdfFile = null;
        try {
            // Create temp file for output
            tempPdfFile = Files.createTempFile("pdf-merge-", ".pdf").toFile();
            tempPdfFile.deleteOnExit();

            // Use disk-backed PDFBox with limited heap usage
            MemoryUsageSetting memorySettings = MemoryUsageSetting.setupMixed(PDFBOX_MAX_MAIN_MEMORY_BYTES);

            try (PDDocument document = new PDDocument(memorySettings)) {
                int processedPages = 0;
                int batchCount = 0;

                // Process pages in batches
                for (int batchStart = 0; batchStart < totalPages; batchStart += STREAMING_BATCH_SIZE) {
                    int batchEnd = Math.min(batchStart + STREAMING_BATCH_SIZE, totalPages);
                    List<String> batchIds = pageStorageIds.subList(batchStart, batchEnd);
                    batchCount++;

                    log.debug("Processing batch {}: pages {}-{} of {}", batchCount, batchStart + 1, batchEnd,
                            totalPages);

                    // Download batch
                    for (int i = 0; i < batchIds.size(); i++) {
                        String storageId = batchIds.get(i);
                        int pageIndex = batchStart + i;

                        try {
                            // Download single page
                            byte[] imageBytes = storageFileDownloader.downloadFileAsBytes(storageId);

                            // Add to PDF with compression
                            addImageAsPdfPageStreaming(document, imageBytes, settings);

                            processedPages++;
                            if (progressCallback != null) {
                                progressCallback.accept(processedPages, totalPages);
                            }

                            // Explicitly null the reference and hint GC for large images
                            imageBytes = null;

                        }
                        catch (IOException e) {
                            log.error("Failed to process page {} (storageId: {}): {}", pageIndex + 1, storageId,
                                    e.getMessage());
                            throw new RuntimeException("Failed to process page " + (pageIndex + 1), e);
                        }
                    }

                    // After each batch, hint GC to release memory
                    if (batchCount % 4 == 0) { // Every 4 batches (20 pages)
                        System.gc();
                        log.debug("GC hint after batch {} ({} pages processed)", batchCount, processedPages);
                    }
                }

                // Save to temp file
                document.save(tempPdfFile);

                log.info("Streaming merge saved to temp file: {} pages, {} bytes", processedPages,
                        tempPdfFile.length());
            }

            // Read result from temp file
            byte[] result = Files.readAllBytes(tempPdfFile.toPath());

            // Check if we need to recompress for size limit
            if (maxSizeBytes != null && result.length > maxSizeBytes) {
                log.warn("Streaming merge result {} bytes exceeds target {} bytes, attempting recompression...",
                        result.length, maxSizeBytes);
                // For streaming mode, we already used compression, so just return with
                // warning
                // Further compression would require full re-processing
            }

            long totalTime = System.currentTimeMillis() - startTime;
            log.info("Streaming merge completed: {} pages, {} bytes in {}ms ({} bytes/page avg)", totalPages,
                    result.length, totalTime, result.length / totalPages);

            return result;

        }
        catch (IOException e) {
            log.error("Streaming merge failed: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to merge pages in streaming mode: " + e.getMessage(), e);
        }
        finally {
            // Clean up temp file
            if (tempPdfFile != null && tempPdfFile.exists()) {
                if (!tempPdfFile.delete()) {
                    log.debug("Failed to delete temp file: {}", tempPdfFile.getAbsolutePath());
                }
            }
            // Clear any cached data
            clearImageCache();
        }
    }

    /**
     * Determine compression settings for streaming mode based on page count and size
     * limit. More aggressive compression for larger documents.
     */
    private CompressionSettings determineStreamingCompressionSettings(int pageCount, Long maxSizeBytes) {
        if (maxSizeBytes == null) {
            // No size limit, use moderate compression for memory efficiency
            return CompressionSettings.withQuality(0.75f, 1600);
        }

        // Estimate bytes per page needed to fit under limit
        long bytesPerPage = maxSizeBytes / pageCount;

        if (bytesPerPage > 100_000) { // > 100KB per page
            return CompressionSettings.withQuality(0.70f, 1800);
        }
        else if (bytesPerPage > 60_000) { // 60-100KB per page
            return CompressionSettings.withQuality(0.55f, 1400);
        }
        else if (bytesPerPage > 40_000) { // 40-60KB per page
            return CompressionSettings.withQuality(MIN_JPEG_QUALITY, MIN_IMAGE_WIDTH);
        }
        else { // < 40KB per page - aggressive compression
            return CompressionSettings.withQuality(EXTREME_JPEG_QUALITY, EXTREME_IMAGE_WIDTH);
        }
    }

    /**
     * Add image as PDF page in streaming mode. Optimized for memory efficiency -
     * processes and releases image immediately.
     */
    private void addImageAsPdfPageStreaming(PDDocument document, byte[] imageBytes, CompressionSettings settings)
            throws IOException {

        // Always compress in streaming mode for memory efficiency
        byte[] processedBytes = compressImageForStreaming(imageBytes, settings);

        // Read image for dimension calculation
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(processedBytes));
        if (image == null) {
            throw new IOException("Failed to read image for streaming merge");
        }

        float imageWidth = image.getWidth();
        float imageHeight = image.getHeight();

        // Create page
        PDRectangle pageSize = PDRectangle.A4;
        PDPage page = new PDPage(pageSize);
        document.addPage(page);

        // Calculate positioning
        float availableWidth = pageSize.getWidth() - (2 * PAGE_MARGIN);
        float availableHeight = pageSize.getHeight() - (2 * PAGE_MARGIN);
        float scaleX = availableWidth / imageWidth;
        float scaleY = availableHeight / imageHeight;
        float scale = Math.min(scaleX, scaleY);
        float scaledWidth = imageWidth * scale;
        float scaledHeight = imageHeight * scale;
        float x = PAGE_MARGIN + (availableWidth - scaledWidth) / 2;
        float y = PAGE_MARGIN + (availableHeight - scaledHeight) / 2;

        // Add image to page
        PDImageXObject pdImage = PDImageXObject.createFromByteArray(document, processedBytes, "image");
        try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
            contentStream.drawImage(pdImage, x, y, scaledWidth, scaledHeight);
        }

        // Explicitly release BufferedImage memory
        image.flush();
    }

    /**
     * Compress image for streaming mode - bypasses cache for memory efficiency.
     */
    private byte[] compressImageForStreaming(byte[] imageBytes, CompressionSettings settings) throws IOException {
        // Get dimensions without fully loading
        ImageDimensions dims = getImageDimensions(imageBytes);
        if (dims == null) {
            return imageBytes;
        }

        int targetWidth = settings.maxWidth();
        int targetHeight = (int) ((float) dims.height / dims.width * targetWidth);

        // Only compress if needed
        if (dims.width <= targetWidth && settings.jpegQuality() >= 0.8f) {
            return imageBytes;
        }

        // Load image
        BufferedImage original = ImageIO.read(new ByteArrayInputStream(imageBytes));
        if (original == null) {
            return imageBytes;
        }

        try {
            // Scale if needed
            BufferedImage scaled;
            if (dims.width > targetWidth) {
                scaled = scaleImageSafely(original, targetWidth, targetHeight);
            }
            else if (original.getType() != BufferedImage.TYPE_INT_RGB) {
                scaled = convertToRgb(original, original.getWidth(), original.getHeight());
            }
            else {
                scaled = original;
            }

            // Compress to JPEG
            byte[] compressed = writeJpeg(scaled, settings.jpegQuality());

            // Clean up
            if (scaled != original) {
                scaled.flush();
            }
            original.flush();

            return compressed;
        }
        finally {
            original.flush();
        }
    }

    // Limit concurrent downloads to prevent OOM with large page counts
    private static final int MAX_CONCURRENT_DOWNLOADS = 10;

    /**
     * Download page images in parallel while preserving order. Uses CompletableFuture
     * with a bounded thread pool for concurrent downloads. Limited to
     * MAX_CONCURRENT_DOWNLOADS to prevent OOM with large page counts.
     * @param pageStorageIds List of storage IDs in order
     * @param progressCallback Optional progress callback
     * @return List of FileContent in the same order as input
     */
    private List<FileContent> downloadPagesInParallel(List<String> pageStorageIds,
            BiConsumer<Integer, Integer> progressCallback) {

        int totalPages = pageStorageIds.size();

        // For small page counts, use sequential download (overhead not worth it)
        if (totalPages <= 3) {
            return downloadPagesSequentially(pageStorageIds, progressCallback);
        }

        // Use bounded thread pool to limit concurrent downloads and prevent OOM
        ExecutorService executor = Executors.newFixedThreadPool(Math.min(MAX_CONCURRENT_DOWNLOADS, totalPages),
                Thread.ofVirtual().name("page-download-", 0).factory());
        AtomicInteger completedCount = new AtomicInteger(0);
        Semaphore semaphore = new Semaphore(MAX_CONCURRENT_DOWNLOADS);

        try {
            // Create futures for all downloads, preserving order via index
            @SuppressWarnings("unchecked")
            CompletableFuture<FileContent>[] futures = new CompletableFuture[totalPages];

            for (int i = 0; i < totalPages; i++) {
                final int index = i;
                final String storageId = pageStorageIds.get(i);

                futures[i] = CompletableFuture.supplyAsync(() -> {
                    try {
                        semaphore.acquire();
                        try {
                            byte[] imageBytes = storageFileDownloader.downloadFileAsBytes(storageId);

                            int completed = completedCount.incrementAndGet();
                            if (progressCallback != null) {
                                progressCallback.accept(completed, totalPages);
                            }

                            log.debug("Downloaded page {}/{}: storageId={}, {} bytes", index + 1, totalPages, storageId,
                                    imageBytes.length);

                            return new FileContent(imageBytes, "image/png");
                        }
                        finally {
                            semaphore.release();
                        }

                    }
                    catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Download interrupted for page: " + storageId, e);
                    }
                    catch (IOException e) {
                        log.error("Failed to download page {}: {}", index + 1, e.getMessage());
                        throw new RuntimeException("Failed to download page image: " + storageId, e);
                    }
                }, executor);
            }

            // Wait for all downloads and collect results in order
            CompletableFuture.allOf(futures).join();

            List<FileContent> results = new ArrayList<>(totalPages);
            for (CompletableFuture<FileContent> future : futures) {
                results.add(future.join());
            }

            return results;

        }
        finally {
            executor.shutdown();
        }
    }

    /**
     * Sequential download fallback for small page counts.
     */
    private List<FileContent> downloadPagesSequentially(List<String> pageStorageIds,
            BiConsumer<Integer, Integer> progressCallback) {

        List<FileContent> fileContents = new ArrayList<>();
        int totalPages = pageStorageIds.size();

        for (int i = 0; i < totalPages; i++) {
            String storageId = pageStorageIds.get(i);
            try {
                byte[] imageBytes = storageFileDownloader.downloadFileAsBytes(storageId);
                fileContents.add(new FileContent(imageBytes, "image/png"));

                if (progressCallback != null) {
                    progressCallback.accept(i + 1, totalPages);
                }

                log.debug("Downloaded page image {}/{}: storageId={}, {} bytes", i + 1, totalPages, storageId,
                        imageBytes.length);
            }
            catch (IOException e) {
                log.error("Failed to download page image: {}", storageId, e);
                throw new RuntimeException("Failed to download page image for merge: " + storageId, e);
            }
        }

        return fileContents;
    }

    /**
     * Merge page images and upload to storage.
     * @param pageStorageIds List of storage IDs for page images in order
     * @param filename Filename for the merged PDF
     * @param maxSizeBytes Target max file size
     * @param progressCallback Callback for progress updates
     * @return CloudFileResponse with uploaded file info
     */
    public CloudFileResponse mergePageImagesAndUpload(List<String> pageStorageIds, String filename, Long maxSizeBytes,
            BiConsumer<Integer, Integer> progressCallback) {

        byte[] mergedPdfBytes = mergePageImagesIntoPdf(pageStorageIds, maxSizeBytes, progressCallback);
        return uploadMergedPdf(mergedPdfBytes, filename);
    }

    /**
     * Generates a consolidated filename for a document group using category. Format:
     * {Category}_Consolidated.pdf
     * @param category Document category for the group
     * @return Generated filename
     */
    public String generateConsolidatedFilename(DocumentType.DocumentCategory category) {
        if (category == null) {
            return "Documents_Consolidated.pdf";
        }
        // Use category display name (e.g., "Financial Documents" ->
        // "FinancialDocuments_Consolidated.pdf")
        String displayName = category.getDisplayName();
        String name = displayName.replace(" ", "");
        return name + "_Consolidated.pdf";
    }

    /**
     * Generates a consolidated filename for a document group. Format:
     * {DocumentType}_Consolidated.pdf
     * @param documentType Document type for the group
     * @return Generated filename
     */
    public String generateConsolidatedFilename(DocumentType documentType) {
        if (documentType == null) {
            return "Documents_Consolidated.pdf";
        }
        // Convert enum name to readable format (e.g., BANK_STATEMENT -> BankStatements)
        String typeName = documentType.name().toLowerCase().replace("_", " ");
        // Capitalize first letter of each word
        String[] words = typeName.split(" ");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (!word.isEmpty()) {
                result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        // Add 's' for plural if not already ending with 's'
        String name = result.toString();
        if (!name.endsWith("s")) {
            name += "s";
        }
        return name + "_Consolidated.pdf";
    }

    // Package-private for testing
    record FileContent(byte[] content, String fileType) {
    }

}
