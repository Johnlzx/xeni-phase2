package com.cosxai.legalcase.service;

import com.cosxai.core.common.exception.CosxaiRunTimeException;
import com.cosxai.core.common.exception.enums.CustomErrorEnum;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

/**
 * Service for managing case documents
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CaseDocumentService {

    private final LegalCaseRepository legalCaseRepository;

    private final CaseDocumentRepository caseDocumentRepository;

    private final StorageClient storageClient;

    private final FileDuplicationService fileDuplicationService;

    private final DocumentPageService documentPageService;

    /**
     * Get a document by ID
     * @param documentId document ID
     * @return optional containing the document if found
     */
    public Optional<CaseDocument> getDocument(String documentId) {
        return caseDocumentRepository.findByIdWithLegalCase(documentId);
    }

    /**
     * Get all documents for a case (including inactive ones)
     * @param caseId case ID
     * @return list of all documents
     */
    public List<CaseDocument> getDocumentsByCaseId(String caseId) {
        return caseDocumentRepository.findAllByCaseId(caseId);
    }

    /**
     * Get only active documents for a case
     * @param caseId case ID
     * @return list of active documents only
     */
    public List<CaseDocument> getActiveDocumentsByCaseId(String caseId) {
        return caseDocumentRepository.findActiveByCaseId(caseId);
    }

    /**
     * Get all documents for a case with pagination, ordered by active status and date
     * @param caseId case ID
     * @param pageable pagination parameters
     * @return page of all documents (active first, then inactive)
     */
    public Page<CaseDocument> getAllDocumentsByCaseIdWithPagination(String caseId, Pageable pageable) {
        return caseDocumentRepository.findAllByCaseIdOrderByActiveAndDate(caseId, pageable);
    }

    /**
     * Delete a document
     * @param documentId document ID to delete
     * @param deleteFromStorage whether to delete from storage as well
     */
    @Transactional
    public void deleteDocument(String documentId, boolean deleteFromStorage) {
        log.info("Deleting document: {}", documentId);

        // Get the document with legal case
        CaseDocument document = caseDocumentRepository.findByIdWithLegalCase(documentId)
            .orElseThrow(() -> new ResourceNotFoundException("Document", "id", documentId));

        // Delete associated pages and their storage files first
        int deletedPages = documentPageService.deletePagesByDocument(documentId);
        if (deletedPages > 0) {
            log.info("Deleted {} pages for document {}", deletedPages, documentId);
        }

        // Delete document's own storage file
        if (deleteFromStorage && document.getStorageId() != null) {
            try {
                storageClient.deleteFile(document.getStorageId());
                log.info("Deleted storage file {} for document {}", document.getStorageId(), documentId);
            }
            catch (Exception e) {
                // Log error but don't fail - storage cleanup is best-effort
                log.error("Failed to delete storage file {} for document {}: {}", document.getStorageId(), documentId,
                        e.getMessage());
            }
        }

        // Delete from database
        caseDocumentRepository.delete(document);
        log.info("Document {} deleted from database", documentId);

        // Explicitly increment case version - more reliable than Entity Listener
        LegalCase legalCase = document.getLegalCase();
        legalCase.incrementDocumentsVersion();
        legalCaseRepository.save(legalCase);
    }

    /**
     * Update document type
     * @param documentId document ID
     * @param newDocumentType new document type
     * @param updatedBy who updated the document type
     * @return updated document
     */
    @Transactional
    public CaseDocument updateDocumentType(String documentId, DocumentType newDocumentType, String updatedBy) {
        log.info("Updating document type for document: {} to {}", documentId, newDocumentType);

        // Get the document with legal case
        CaseDocument document = caseDocumentRepository.findByIdWithLegalCase(documentId)
            .orElseThrow(() -> new ResourceNotFoundException("Document", "id", documentId));

        DocumentType oldDocumentType = document.getDocumentType();

        // Update document type
        document.setDocumentType(newDocumentType);

        // Update metadata to track the change
        Map<String, Object> metadata = new HashMap<>();
        if (document.getMetadataJson() != null && !document.getMetadataJson().isEmpty()) {
            try {
                metadata = new ObjectMapper().readValue(document.getMetadataJson(), Map.class);
            }
            catch (Exception e) {
                log.warn("Failed to parse existing metadata for document: {}", documentId, e);
            }
        }

        metadata.put("document_type_updated", true);
        metadata.put("old_document_type", oldDocumentType != null ? oldDocumentType.name() : null);
        metadata.put("new_document_type", newDocumentType.name());
        metadata.put("updated_by", updatedBy);
        metadata.put("updated_at", java.time.LocalDateTime.now().toString());

        document.setMetadataJson(convertMapToJson(metadata));

        // Save the document
        CaseDocument savedDocument = caseDocumentRepository.save(document);
        log.info("Document type updated successfully for document: {}", documentId);

        return savedDocument;
    }

    /**
     * @deprecated File upload is now managed by the storage service. Use
     * {@link #createDocumentsFromStorageIds(String, List)} instead.
     */
    @Deprecated(since = "2.0.0", forRemoval = true)
    @Transactional
    public CaseDocument createUploadingDocument(String caseId, MultipartFile file, CloudFileResponse fileResponse) {
        log.warn("DEPRECATED: createUploadingDocument() called. File upload should be handled by storage service.");
        log.info("Creating document record for: {} (size: {} bytes) for case: {}", file.getOriginalFilename(),
                file.getSize(), caseId);

        try {
            // Get the legal case
            LegalCase legalCase = legalCaseRepository.findById(caseId)
                .orElseThrow(() -> new ResourceNotFoundException("Legal case", "id", caseId));

            // Determine inferred metadata based on the uploaded file
            boolean emailFile = isEmailFile(file);
            String contentType = Optional.ofNullable(file.getContentType())
                .filter(type -> !type.isBlank())
                .orElseGet(() -> emailFile ? "message/rfc822" : null);

            // Create document record with SUBMITTED status (upload phase removed)
            CaseDocument document = CaseDocument.builder()
                .title(file.getOriginalFilename())
                .legalCase(legalCase)
                .status(CaseDocument.DocumentStatus.SUBMITTED)
                .fileType(contentType)
                .fileSize(file.getSize())
                .documentType(DocumentType.UNCLASSIFIED)
                .documentCategory(CaseDocument.DocumentCategory.fromDocumentType(DocumentType.UNCLASSIFIED))
                .isActive(false)
                .storageId(fileResponse.getId())
                .filePath(fileResponse.getStoragePath())
                .build();

            // Save document record
            CaseDocument savedDocument = caseDocumentRepository.save(document);
            log.info("Document record created: documentId={}, filename={}", savedDocument.getId(),
                    savedDocument.getTitle());

            return savedDocument;
        }
        catch (Exception e) {
            log.error("Error creating document record: {}", file.getOriginalFilename(), e);
            throw new RuntimeException("Failed to create document record", e);
        }
    }

    /**
     * Save document record to database
     * @param document document to save
     * @return saved document
     */
    @Transactional
    public CaseDocument saveDocument(CaseDocument document) {
        log.debug("Saving document: {}", document.getId());
        return caseDocumentRepository.save(document);
    }

    /**
     * @deprecated File upload is now managed by the storage service. Use
     * {@link #createDocumentsFromStorageIds(String, List)} instead.
     */
    @Transactional
    public CaseDocument uploadFileSync(String caseId, MultipartFile file) {
        log.info("Processing file {}", file.getOriginalFilename());

        try {
            // Get the legal case first
            LegalCase legalCase = legalCaseRepository.findById(caseId)
                .orElseThrow(() -> new ResourceNotFoundException("Legal case", "id", caseId));

            // Upload file directly using storage client
            log.info("Uploading file to storage service: {} (size: {} bytes)", file.getOriginalFilename(),
                    file.getSize());
            ResponseEntity<CloudFileResponse> response = storageClient.uploadFile(file);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                // Upload successful - update document with storage information
                CloudFileResponse fileResponse = response.getBody();

                // Create document record
                CaseDocument document = createUploadingDocument(caseId, file, fileResponse);

                document.setStorageId(fileResponse.getId());
                document.setFilePath(fileResponse.getStoragePath());
                document.setFileSize(fileResponse.getFileSize());
                document.setFileType(fileResponse.getFileType());

                // Explicitly increment case version - more reliable than Entity Listener
                legalCase.incrementDocumentsVersion();
                legalCaseRepository.save(legalCase);

                log.info("Upload completed successfully for document: {}, storageId: {}, case version: {}",
                        document.getId(), fileResponse.getId(), legalCase.getDocumentsVersion());
                return document;
            }
            else {
                // Upload failed - mark as rejected
                String errorMessage = "Failed to upload file to storage service: HTTP " + response.getStatusCode();
                log.error("Upload failed for document {}: {}", file.getOriginalFilename(), errorMessage);
                throw new CosxaiRunTimeException(CustomErrorEnum.valueOf(errorMessage));
            }

        }
        catch (Exception e) {
            log.error("Error during upload for document: {}", file.getOriginalFilename(), e);
            throw new RuntimeException("Failed to upload file", e);
        }
    }

    private boolean isEmailFile(MultipartFile file) {
        if (file == null) {
            return false;
        }

        String contentType = file.getContentType();
        if (contentType != null && contentType.equalsIgnoreCase("message/rfc822")) {
            return true;
        }

        String filename = file.getOriginalFilename();
        return filename != null && filename.toLowerCase().endsWith(".eml");
    }

    /**
     * Convert a map to JSON
     * @param map map to convert
     * @return JSON string
     */
    private String convertMapToJson(Map<String, Object> map) {
        if (map == null || map.isEmpty()) {
            return "{}";
        }

        try {
            return new ObjectMapper().writeValueAsString(map);
        }
        catch (Exception e) {
            log.error("Error converting map to JSON", e);
            return "{}";
        }
    }

    /**
     * Get missing documents for a legal case, following the same logic as
     * CaseService.buildDocumentChecklist
     */
    public List<String> getMissingDocumentsForCase(LegalCase legalCase) {
        List<CaseDocument> documents = caseDocumentRepository.findActiveByCaseId(legalCase.getId());
        List<String> missingDocuments = new ArrayList<>();

        if (legalCase.getVisaType() == null) {
            return missingDocuments;
        }

        // Get required documents for the visa type
        Set<DocumentType> requiredDocuments = DocumentType.getRequiredDocumentsForVisa(legalCase.getVisaType());

        // Create a map of document types to actual documents
        // Note: findByIdWithDocuments already filters for active documents only
        Map<DocumentType, CaseDocument> documentMap = new HashMap<>();
        for (CaseDocument doc : documents) {
            if (doc.getDocumentType() != null & doc.getIsActive()) {
                documentMap.put(doc.getDocumentType(), doc);
            }
        }

        // Check which required documents are missing
        for (DocumentType docType : requiredDocuments) {
            CaseDocument document = documentMap.get(docType);
            if (document == null) {
                // Document is missing
                missingDocuments.add(docType.getDisplayName());
            }
        }

        return missingDocuments;
    }

    /**
     * Create CaseDocument records from storage IDs. This method is called when files have
     * been uploaded through the separate file upload service and we need to create
     * corresponding CaseDocument records for processing.
     *
     * NOTE: This method intentionally does NOT use @Transactional at the top level
     * because it contains remote I/O operations (storageClient.getFileDetails). Database
     * operations are delegated to saveDocumentsInTransaction for minimal transaction
     * scope.
     * @param caseId The ID of the legal case
     * @param storageIds List of storage IDs from the file upload service
     * @return List of created document IDs
     */
    public List<String> createDocumentsFromStorageIds(String caseId, List<String> storageIds) {
        log.info("Creating CaseDocument records for case: {} from {} storage IDs", caseId, storageIds.size());

        try {
            // Remote I/O operation - done outside transaction
            ResponseEntity<List<CloudFileResponse>> response = storageClient.getFileDetails(storageIds);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new RuntimeException("Failed to get file details from storage service");
            }

            List<CloudFileResponse> fileResponses = response.getBody();

            // Database operations - done in minimal transaction scope
            return saveDocumentsFromFileResponses(caseId, fileResponses);

        }
        catch (Exception e) {
            log.error("Error creating CaseDocuments from storage IDs for case: {}", caseId, e);
            throw new RuntimeException("Failed to create documents from storage IDs: " + e.getMessage(), e);
        }
    }

    /**
     * Save CaseDocument records from file responses with minimal transaction scope.
     * Separated from remote I/O to avoid holding database connections during network
     * calls.
     */
    @Transactional
    protected List<String> saveDocumentsFromFileResponses(String caseId, List<CloudFileResponse> fileResponses) {
        List<String> createdDocumentIds = new ArrayList<>();

        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new RuntimeException("Legal case not found: " + caseId));

        int successCount = 0;
        for (CloudFileResponse fileResponse : fileResponses) {
            try {
                CaseDocument document = CaseDocument.builder()
                    .legalCase(legalCase)
                    .title(fileResponse.getOriginalName())
                    .filePath(fileResponse.getStoragePath())
                    .fileType(fileResponse.getFileType())
                    .fileSize(fileResponse.getFileSize())
                    .storageId(fileResponse.getId())
                    .status(CaseDocument.DocumentStatus.SUBMITTED)
                    .documentType(DocumentType.UNCLASSIFIED)
                    .documentCategory(CaseDocument.DocumentCategory.fromDocumentType(DocumentType.UNCLASSIFIED))
                    .isActive(false)
                    .build();

                CaseDocument savedDocument = caseDocumentRepository.save(document);
                createdDocumentIds.add(savedDocument.getId());
                successCount++;

                log.info("Created CaseDocument: {} for storage ID: {} (file: {})", savedDocument.getId(),
                        fileResponse.getId(), fileResponse.getOriginalName());

            }
            catch (Exception e) {
                log.error("Failed to create CaseDocument for storage ID: {}", fileResponse.getId(), e);
            }
        }

        if (successCount > 0) {
            for (int i = 0; i < successCount; i++) {
                legalCase.incrementDocumentsVersion();
            }
            legalCaseRepository.save(legalCase);
            log.info("Incremented case documentsVersion by {} to {}: caseId={}", successCount,
                    legalCase.getDocumentsVersion(), caseId);
        }

        log.info("Successfully created {} CaseDocument records from {} file responses", createdDocumentIds.size(),
                fileResponses.size());

        return createdDocumentIds;
    }

}
