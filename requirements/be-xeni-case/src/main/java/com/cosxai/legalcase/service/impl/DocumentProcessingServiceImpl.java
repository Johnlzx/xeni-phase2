package com.cosxai.legalcase.service.impl;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.ProcessingResult;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.dto.DocumentProcessingResponse;
import com.cosxai.legalcase.dto.ProcessingTaskStatus;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.service.DocumentProcessingService;
import com.cosxai.legalcase.service.ProgressCallback;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.StorageFileDownloader;
import com.cosxai.legalcase.service.workflow.DocumentContextManager;
import com.cosxai.legalcase.service.workflow.DocumentWorkflow;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Simplified asynchronous document processing service that uses CaseDocument status
 * directly instead of maintaining separate task tracking
 */
@Slf4j
@Service
public class DocumentProcessingServiceImpl implements DocumentProcessingService {

    private final DocumentContextManager documentContextManager;

    private final CaseDocumentRepository caseDocumentRepository;

    private final DocumentWorkflow documentProcessingPipeline;

    private final DocumentWorkflow passportDirectWorkflow;

    private final DocumentWorkflow caseNoteDirectWorkflow;

    private final StorageFileDownloader storageFileDownloader;

    private final ProgressManager progressManager;

    @Value("${app.document.pdf.use-temporal-urls:true}")
    private boolean useTemporalUrls;

    public DocumentProcessingServiceImpl(DocumentContextManager documentContextManager,
            CaseDocumentRepository caseDocumentRepository,
            @Qualifier("documentProcessingWorkflow") DocumentWorkflow documentProcessingPipeline,
            @Qualifier("passportDirectWorkflow") DocumentWorkflow passportDirectWorkflow,
            @Qualifier("caseNoteDirectWorkflow") DocumentWorkflow caseNoteDirectWorkflow,
            StorageFileDownloader storageFileDownloader, ProgressManager progressManager) {
        this.documentContextManager = documentContextManager;
        this.caseDocumentRepository = caseDocumentRepository;
        this.documentProcessingPipeline = documentProcessingPipeline;
        this.passportDirectWorkflow = passportDirectWorkflow;
        this.caseNoteDirectWorkflow = caseNoteDirectWorkflow;
        this.storageFileDownloader = storageFileDownloader;
        this.progressManager = progressManager;
    }

    @Override
    public DocumentProcessingResponse processDocumentWithStreaming(String caseId, String profileId, String documentId,
            String description, DocumentContext batchContext, ProgressCallback progressCallback) {
        log.debug("Starting unified document processing with streaming: documentId={}, caseId={}, batchId={}",
                documentId, caseId, batchContext.getBatchId());

        try {
            // Step 1: Unified validation and document preparation
            progressCallback.onProgress("validation", documentId, caseId, "Validating document", Map.of());

            CaseDocument document = caseDocumentRepository.findByIdWithLegalCase(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found: " + documentId));

            if (!document.getLegalCase().getId().equals(caseId)) {
                return DocumentProcessingResponse.error("DOCUMENT_CASE_MISMATCH",
                        "Document does not belong to the specified case", documentId, document.getTitle());
            }

            // Verify document has storage ID
            if (document.getStorageId() == null || document.getStorageId().trim().isEmpty()) {
                return DocumentProcessingResponse.error("NO_STORAGE_ID", "Document has no storage ID", documentId,
                        document.getTitle());
            }

            // Step 2: Update description if provided
            if (description != null && !description.trim().isEmpty()) {
                document.setDescription(description.trim());
                caseDocumentRepository.save(document);
                log.debug("Updated document description for document: {}", documentId);
            }

            // Step 3: Report processing start
            progressCallback.onStarted(documentId, caseId, "Starting document processing for " + document.getTitle());

            // Step 4: Determine if we need to download the file or can use temporal URLs
            // directly
            String fileType = document.getFileType();
            boolean isImageFile = fileType != null && fileType.startsWith("image/");
            boolean skipDownload = useTemporalUrls && isImageFile;

            MultipartFile realFile = null;
            if (skipDownload) {
                // For image files with temporal URLs enabled, skip download -
                // PreprocessingNode
                // will fetch temporal URL directly from storage using storageId
                log.info("Skipping download for image file, will use temporal URL: documentId={}, storageId={}",
                        documentId, document.getStorageId());
                progressCallback.onProgress("temporalUrlMode", documentId, caseId,
                        "Using temporal URL mode (no download required)", Map.of("storageId", document.getStorageId()));
            }
            else {
                // For PDFs and other files, download is required for content analysis
                progressCallback.onProgress("downloading", documentId, caseId,
                        "Downloading file from storage: " + document.getTitle(), Map.of());

                try {
                    realFile = storageFileDownloader.downloadFile(document);
                    progressCallback.onProgress("downloadComplete", documentId, caseId,
                            "File downloaded successfully: " + document.getTitle(),
                            Map.of("fileSize", realFile.getSize()));
                }
                catch (IOException e) {
                    log.error("Failed to download file from storage for document: {}", documentId, e);
                    progressCallback.onError(documentId, caseId, "Download failed", e.getMessage());
                    return DocumentProcessingResponse.error("DOWNLOAD_FAILED", "Failed to download file from storage",
                            e.getMessage(), documentId);
                }
            }

            // Step 5: Setup processing context and execute pipeline
            progressCallback.onProgress("pipelineStart", documentId, caseId, "Starting processing pipeline", Map.of());

            // Setup shared context
            batchContext.setDocumentId(documentId);
            batchContext.setStorageId(document.getStorageId());
            if (realFile != null) {
                batchContext.setUploadedFile(realFile);
                batchContext.setFileType(realFile.getContentType());
                batchContext.setFileSize(realFile.getSize());
            }
            else {
                // Set file info from CaseDocument when not downloading
                batchContext.setFileType(document.getFileType());
                batchContext.setFileSize(document.getFileSize());
            }

            // Use ProgressManager to create enhanced callback that handles both direct
            // callbacks and SSE
            ProgressCallback enhancedCallback = progressManager.createEnhancedCallback(caseId, documentId,
                    progressCallback);
            batchContext.setProgressCallback(enhancedCallback);

            // Step 6: Execute processing pipeline
            try {
                log.debug("Starting document processing pipeline for documentId: {}", documentId);
                progressCallback.onProgress("pipeline_executing", documentId, caseId,
                        "Executing document processing pipeline", Map.of("stage", "starting"));

                ensureDocumentType(batchContext);
                ProcessingResult pipelineResult = selectWorkflow(batchContext).process(batchContext);

                log.debug("Pipeline processing completed for documentId: {}, success: {}", documentId,
                        pipelineResult != null && pipelineResult.isSuccess());

                // Step 7: Report completion based on pipeline result
                if (pipelineResult != null && pipelineResult.isSuccess()) {
                    progressCallback.onProgress("pipelineCompleted", documentId, caseId,
                            "Pipeline processing completed successfully", Map.of("stage", "completed"));

                    progressCallback.onCompleted(documentId, caseId, "Document processing completed successfully",
                            Map.of("filename", document.getTitle(), "result", "success"));

                    log.debug("Document processing completed successfully: documentId={}, file={}, batchId={}",
                            documentId, document.getTitle(), batchContext.getBatchId());
                }
                else {
                    // Pipeline failed or returned unsuccessful result
                    String errorMsg = "Pipeline processing failed or returned unsuccessful result";
                    progressCallback.onError(documentId, caseId, "Pipeline failed", errorMsg);
                    return DocumentProcessingResponse.error("PIPELINE_FAILED", errorMsg,
                            "Pipeline processing was not successful", documentId);
                }

            }
            catch (Exception e) {
                log.error("Error in document processing pipeline for documentId: {}", documentId, e);
                progressCallback.onError(documentId, caseId, "Processing failed", e.getMessage());
                updateDocumentStatusToFailed(documentId, "Processing error: " + e.getMessage());

                return DocumentProcessingResponse.error("PIPELINE_ERROR", "Pipeline processing failed", e.getMessage(),
                        documentId);
            }
            finally {
                try {
                    documentContextManager.cleanupAfterProcessing();
                    progressCallback.onProgress("cleanup_completed", documentId, caseId, "Processing cleanup completed",
                            Map.of("stage", "cleanup"));
                }
                catch (Exception cleanupEx) {
                    log.warn("Error during cleanup for documentId: {}", documentId, cleanupEx);
                }
            }

            // Step 8: Return success response
            return DocumentProcessingResponse.builder()
                .documentId(documentId)
                .caseId(caseId)
                .filename(document.getTitle())
                .fileSize(document.getFileSize())
                .fileType(document.getFileType())
                .description(description)
                .message("Document processing completed successfully with streaming progress")
                .success(true)
                .build();

        }
        catch (Exception e) {
            log.error("Error in unified document processing for documentId: {}, exception: {}", documentId,
                    e.getMessage(), e);

            // Always report error via callback first
            if (progressCallback != null) {
                try {
                    progressCallback.onError(documentId, caseId, "Processing initialization failed", e.getMessage());
                }
                catch (Exception callbackEx) {
                    log.error("Error reporting progress callback error for documentId: {}", documentId, callbackEx);
                }
            }

            // Update document status to failed
            try {
                caseDocumentRepository.findById(documentId).ifPresent(doc -> {
                    doc.setStatus(CaseDocument.DocumentStatus.REJECTED);
                    caseDocumentRepository.save(doc);
                });
            }
            catch (Exception statusEx) {
                log.error("Error updating document status for documentId: {}", documentId, statusEx);
            }

            return DocumentProcessingResponse.error("PROCESSING_ERROR", "Unified document processing failed",
                    e.getMessage(), documentId);
        }
        finally {
            try {
                DocumentContext.clearThreadLocal();
            }
            catch (Exception cleanupEx) {
                log.warn("Error clearing ThreadLocal for documentId: {}", documentId, cleanupEx);
            }
        }
    }

    @Override
    public List<ProcessingTaskStatus> getActiveTasksForCase(String caseId) {
        return caseDocumentRepository.findByCaseIdAndStatusIsProcessing(caseId)
            .stream()
            .map(this::convertDocumentToTaskStatus)
            .collect(Collectors.toList());
    }

    /**
     * Convert CaseDocument to ProcessingTaskStatus for API compatibility
     */
    private ProcessingTaskStatus convertDocumentToTaskStatus(CaseDocument document) {
        return ProcessingTaskStatus.builder()
            .taskId(document.getId())
            .caseId(document.getLegalCase() != null ? document.getLegalCase().getId() : null)
            .status(mapDocumentStatusToTaskStatus(document.getStatus()))
            .filename(document.getTitle())
            .currentStep(document.getStatus().getDisplayName())
            .progress(calculateProgress(document.getStatus()))
            .message(document.getStatus().getDescription())
            .documentId(document.getId())
            .documentTitle(document.getTitle())
            .documentType(document.getDocumentType() != null ? document.getDocumentType().name() : null)
            .documentStatus(document.getStatus().name())
            .documentCategory(document.getDocumentCategory().name())
            .storageId(document.getStorageId())
            .startedAt(document.getCreatedAt())
            .completedAt(document.getStatus().isCompleted() ? document.getUpdatedAt() : null)
            .build();
    }

    /**
     * Map document status to task status
     */
    private ProcessingTaskStatus.Status mapDocumentStatusToTaskStatus(CaseDocument.DocumentStatus documentStatus) {
        if (documentStatus.isProcessing()) {
            return ProcessingTaskStatus.Status.PROCESSING;
        }
        else if (documentStatus.isSuccessful()) {
            return ProcessingTaskStatus.Status.COMPLETED;
        }
        else if (documentStatus.isFailed()) {
            return ProcessingTaskStatus.Status.FAILED;
        }
        else {
            return ProcessingTaskStatus.Status.PENDING;
        }
    }

    /**
     * Calculate progress percentage based on document status Upload phase removed -
     * documents start at SUBMITTED status
     */
    private int calculateProgress(CaseDocument.DocumentStatus status) {
        return switch (status) {
            case SUBMITTED -> 10;
            case OCR_PROCESSING -> 25;
            case OCR_COMPLETED -> 40;
            case VALIDATING -> 50;
            case VALIDATION_COMPLETED -> 70;
            case PROFILE_CONSOLIDATING -> 85;
            case COMPLETED -> 100;
            default -> 0;
        };
    }

    /**
     * Update document status to REJECTED (upload phase removed)
     */
    private void updateDocumentStatusToFailed(String documentId, String errorMessage) {
        try {
            CaseDocument document = caseDocumentRepository.findById(documentId).orElse(null);
            if (document != null) {
                document.setStatus(CaseDocument.DocumentStatus.REJECTED);
                document.setDescription(errorMessage);
                caseDocumentRepository.save(document);
                log.info("Document {} marked as rejected: {}", documentId, errorMessage);
            }
        }
        catch (Exception e) {
            log.error("Error updating document status to rejected: {}", documentId, e);
        }
    }

    private DocumentWorkflow selectWorkflow(DocumentContext context) {
        if (context != null) {
            if (context.getWorkflowType() == WorkflowType.PASSPORT_DIRECT) {
                return passportDirectWorkflow;
            }
            if (context.getWorkflowType() == WorkflowType.CASE_NOTE_DIRECT) {
                return caseNoteDirectWorkflow;
            }
        }
        return documentProcessingPipeline;
    }

    private void ensureDocumentType(DocumentContext context) {
        if (context == null) {
            return;
        }
        if (context.getWorkflowType() == WorkflowType.PASSPORT_DIRECT) {
            context.setDocumentType(DocumentType.PASSPORT);
        }
        else if (context.getWorkflowType() == WorkflowType.CASE_NOTE_DIRECT) {
            context.setDocumentType(DocumentType.CASE_NOTE);
        }
    }

}
