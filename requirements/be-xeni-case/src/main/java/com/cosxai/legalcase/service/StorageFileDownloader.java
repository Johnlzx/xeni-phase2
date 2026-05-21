package com.cosxai.legalcase.service;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.domain.CaseDocument;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;

/**
 * Service for downloading files from storage service Provides reusable file download
 * functionality for document processing
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorageFileDownloader {

    private final StorageClient storageClient;

    private final RestTemplate restTemplate;

    /**
     * Download file from storage service using CaseDocument
     * @param document the document to download
     * @return MultipartFile containing the downloaded content
     * @throws IOException if download fails
     */
    public MultipartFile downloadFile(CaseDocument document) throws IOException {
        return downloadFileById(document.getStorageId(), document.getTitle(), document.getFileType());
    }

    /**
     * Download file from storage service by storage ID
     * @param storageId the storage file ID
     * @param filename the filename to use
     * @param contentType the content type
     * @return MultipartFile containing the downloaded content
     * @throws IOException if download fails
     */
    public MultipartFile downloadFileById(String storageId, String filename, String contentType) throws IOException {
        log.info("Downloading file from storage: storageId={}, filename={}", storageId, filename);

        try {
            // Generate a presigned URL for the file
            ResponseEntity<URL> presignedUrlResponse = storageClient.generatePresignedUrlById(storageId);

            if (!presignedUrlResponse.getStatusCode().is2xxSuccessful() || presignedUrlResponse.getBody() == null) {
                throw new IOException("Failed to generate presigned URL for file: " + storageId);
            }

            URL presignedUrl = presignedUrlResponse.getBody();

            // Use RestTemplate to download the file from the presigned URL
            ResponseEntity<byte[]> response = restTemplate.getForEntity(presignedUrl.toURI(), byte[].class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                byte[] fileContent = response.getBody();

                if (fileContent == null || fileContent.length == 0) {
                    throw new IOException("Downloaded file is empty: " + storageId);
                }

                log.info("Successfully downloaded file from storage: storageId={}, size={} bytes", storageId,
                        fileContent.length);

                // Create MultipartFile from downloaded content
                return new StorageDownloadedFile(filename, filename, contentType, fileContent);
            }
            else {
                throw new IOException("Failed to download file from storage: HTTP status " + response.getStatusCode());
            }

        }
        catch (IOException | URISyntaxException e) {
            log.error("Failed to download file from storage: storageId={}, filename={}", storageId, filename, e);
            throw new IOException("Failed to download file from storage: " + e.getMessage(), e);
        }
    }

    /**
     * Download file content as byte array
     * @param storageId the storage file ID
     * @return byte array containing the file content
     * @throws IOException if download fails
     */
    public byte[] downloadFileAsBytes(String storageId) throws IOException {
        log.debug("Downloading file content from storage: storageId={}", storageId);

        try {
            ResponseEntity<URL> presignedUrlResponse = storageClient.generatePresignedUrlById(storageId);

            if (!presignedUrlResponse.getStatusCode().is2xxSuccessful() || presignedUrlResponse.getBody() == null) {
                throw new IOException("Failed to generate presigned URL for file: " + storageId);
            }

            URL presignedUrl = presignedUrlResponse.getBody();
            ResponseEntity<byte[]> response = restTemplate.getForEntity(presignedUrl.toURI(), byte[].class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                byte[] fileContent = response.getBody();

                if (fileContent == null || fileContent.length == 0) {
                    throw new IOException("Downloaded file is empty: " + storageId);
                }

                log.debug("Successfully downloaded file content: storageId={}, size={} bytes", storageId,
                        fileContent.length);
                return fileContent;
            }
            else {
                throw new IOException("Failed to download file: HTTP status " + response.getStatusCode());
            }

        }
        catch (IOException | URISyntaxException e) {
            log.error("Failed to download file content: storageId={}", storageId, e);
            throw new IOException("Failed to download file: " + e.getMessage(), e);
        }
    }

    /**
     * MultipartFile implementation for files downloaded from storage
     */
    private static class StorageDownloadedFile implements MultipartFile {

        private final String name;

        private final String originalFilename;

        private final String contentType;

        private final byte[] content;

        public StorageDownloadedFile(String name, String originalFilename, String contentType, byte[] content) {
            this.name = name;
            this.originalFilename = originalFilename;
            this.contentType = contentType;
            this.content = content;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getOriginalFilename() {
            return originalFilename;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public boolean isEmpty() {
            return content == null || content.length == 0;
        }

        @Override
        public long getSize() {
            return content != null ? content.length : 0;
        }

        @Override
        public byte[] getBytes() throws IOException {
            return content;
        }

        @Override
        public InputStream getInputStream() throws IOException {
            return new ByteArrayInputStream(content);
        }

        @Override
        public void transferTo(File dest) throws IOException, IllegalStateException {
            try (var fos = new java.io.FileOutputStream(dest)) {
                fos.write(content);
            }
        }

    }

}
