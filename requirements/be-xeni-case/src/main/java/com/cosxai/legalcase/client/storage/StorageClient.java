package com.cosxai.legalcase.client.storage;

import com.cosxai.core.common.config.FeignConfig;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.client.storage.dto.DocumentDetailsRequest;
import com.cosxai.legalcase.client.storage.dto.PdfSplitInfoResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URL;
import java.util.List;

@FeignClient(name = "be-core-storage", configuration = FeignConfig.class)
public interface StorageClient {

    /**
     * Get basic file details by IDs.
     *
     * <p>
     * For document details with pages and temporal URLs, use {@link #getDocumentDetails}
     * instead.
     * @param fileIds List of file IDs to retrieve (max 100)
     * @return List of CloudFileResponse with basic file metadata
     */
    @GetMapping("/v1/files")
    ResponseEntity<List<CloudFileResponse>> getFileDetails(@RequestParam List<String> fileIds);

    /**
     * Generate a time-limited pre-signed URL for temporary access to private files
     * @return Pre-signed URL for file access
     */
    @GetMapping("/v1/files/{fileName}/presigned-url")
    ResponseEntity<URL> generatePresignedUrl(@PathVariable("fileName") String fileName);

    @GetMapping("/v1/files/{fileId}/presigned-url-by-id")
    ResponseEntity<URL> generatePresignedUrlById(@PathVariable("fileId") String fileId);

    @PostMapping("/{fileId}")
    void downloadFile(@PathVariable String fileId, HttpServletResponse response);

    /**
     * Upload file to storage service
     * @param file Multipart file to upload
     * @return Cloud file response with storage ID
     */
    @PostMapping(value = "/v1/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<CloudFileResponse> uploadFile(@RequestPart("file") MultipartFile file);

    /**
     * Upload a document with optimized page extraction for AI classification.
     *
     * <p>
     * This is the preferred method for uploading documents that need page extraction. It
     * uses memory-efficient streaming and avoids re-downloading from storage.
     *
     * <p>
     * <strong>Key optimizations:</strong>
     * <ul>
     * <li>Memory: O(1) constant - processes one page at a time instead of loading all
     * pages</li>
     * <li>Bandwidth: 50% reduction - processes from temp file without re-downloading</li>
     * <li>Streaming: Pages are uploaded immediately after rendering</li>
     * </ul>
     *
     * <p>
     * Supported formats: PDF, Word (.docx, .doc), Excel (.xlsx, .xls), CSV, EML, Images
     *
     * <p>
     * Response includes:
     * <ul>
     * <li>File metadata (id, storagePath, fileType, fileSize, etc.)</li>
     * <li>Extracted pages with temporal URLs (valid for 1 hour)</li>
     * <li>Processing metadata (dpi, processingTimeMs, compressed)</li>
     * </ul>
     * @param file Document file to upload (max 50MB)
     * @param dpi DPI for page rendering (72-300, default: 150)
     * @param enableCompression Whether to compress large files before upload
     * @return Cloud file response with extracted pages and temporal URLs
     */
    @PostMapping(value = "/v1/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<CloudFileResponse> uploadDocument(@RequestPart("file") MultipartFile file,
            @RequestParam(value = "dpi", defaultValue = "150") int dpi,
            @RequestParam(value = "enableCompression", defaultValue = "false") boolean enableCompression);

    /**
     * Get document details with extracted pages and temporal URLs.
     *
     * <p>
     * This endpoint uses POST with request body to support large numbers of document IDs
     * (up to 500) without URL length limitations.
     *
     * <p>
     * This endpoint is optimized for AI classification workflows:
     * <ul>
     * <li>Returns pre-extracted page images with temporal URLs</li>
     * <li>Each page URL is valid for the specified duration (default: 1 hour)</li>
     * <li>URLs can be used directly by LLM for image analysis</li>
     * </ul>
     * @param request Request containing document IDs and options (max 500 IDs)
     * @return List of document responses with pages and temporal URLs
     */
    @PostMapping("/v1/documents/details")
    ResponseEntity<List<CloudFileResponse>> getDocumentDetails(@RequestBody DocumentDetailsRequest request);

    /**
     * Download a document with optional split support for large PDFs.
     *
     * <p>
     * For PDF files larger than the configured threshold (default 5MB), split download is
     * required. Use {@link #getDocumentSplitInfo} to get part information before
     * downloading.
     * @param documentId Document ID to download
     * @param response HTTP response for streaming
     * @param split Enable split download mode (auto-enabled for large PDFs)
     * @param part Part number to download (1-indexed, required when split=true)
     * @param maxSizeBytes Maximum size per part in bytes
     */
    @PostMapping("/v1/documents/{documentId}/download")
    void downloadDocument(@PathVariable("documentId") String documentId, HttpServletResponse response,
            @RequestParam(value = "split", defaultValue = "false") boolean split,
            @RequestParam(value = "part", required = false) Integer part,
            @RequestParam(value = "maxSizeBytes", required = false) Long maxSizeBytes);

    /**
     * Get PDF split information for a document.
     *
     * <p>
     * Returns metadata about how the PDF would be split based on the specified size
     * limit. Use this before downloading large PDFs.
     * @param documentId Document ID
     * @param maxSizeBytes Maximum size per part in bytes
     * @return Split information including page ranges for each part
     */
    @GetMapping("/v1/documents/{documentId}/split-info")
    ResponseEntity<PdfSplitInfoResponse> getDocumentSplitInfo(@PathVariable("documentId") String documentId,
            @RequestParam(value = "maxSizeBytes", required = false) Long maxSizeBytes);

    /**
     * Delete a document and its extracted pages from storage.
     * @param documentId Document ID to delete
     * @return 204 No Content on success
     */
    @DeleteMapping("/v1/documents/{documentId}")
    ResponseEntity<Void> deleteDocument(@PathVariable("documentId") String documentId);

    /**
     * Delete multiple documents and their extracted pages from storage.
     * @param documentIds List of document IDs to delete (max 50)
     * @return 204 No Content on success
     */
    @DeleteMapping("/v1/documents")
    ResponseEntity<Void> deleteDocuments(@RequestParam List<String> documentIds);

    // ============================================================================
    // File Storage Endpoints (basic operations without document processing)
    // ============================================================================

    /**
     * Delete a file from storage by its ID
     * @param fileId Storage file ID to delete
     * @return Response indicating success or failure
     */
    @DeleteMapping("/v2/files/{fileId}")
    ResponseEntity<Void> deleteFile(@PathVariable("fileId") String fileId);

    /**
     * Delete multiple files from storage by their IDs
     * @param fileIds List of storage file IDs to delete
     * @return Response indicating success or failure
     */
    @DeleteMapping("/v1/files")
    ResponseEntity<Void> deleteFiles(@RequestParam List<String> fileIds);

}
