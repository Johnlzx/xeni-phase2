package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.dto.*;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.service.*;
import com.cosxai.legalcase.service.stream.ConversationStreamHandler;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static com.cosxai.legalcase.service.CaseMessageFactory.SYS_RESP_001_TEMPLATE;
import static com.cosxai.legalcase.service.CaseMessageFactory.SYS_RESP_002_TEMPLATE;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CONVERSATION_MESSAGE;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_ERROR;

@Component
@Order(5)
@RequiredArgsConstructor
@Slf4j
public class FileProcessingStreamHandler implements ConversationStreamHandler {

    private final DocumentProcessingService documentProcessingService;

    private final ProfileService profileService;

    private final CaseDocumentService caseDocumentService;

    private final DocumentGroupRepository documentGroupRepository;

    private final AssessmentService assessmentService;

    private final BatchDocumentContextManager batchContextManager;

    private final ProgressManager progressManager;

    private final CaseService caseService;

    private final CaseMessageFactory caseMessageFactory;

    private final ConversationStreamSupport support;

    @Override
    public boolean supports(String messageType) {
        return ConversationMessageType.FILE_PROCESSING.getValue().equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        log.debug("Starting stream file processing for case: {}, storageIds: {}, documentIds: {}", caseId,
                request.getStorageIds(), request.getDocumentIds());

        support.runAsync(() -> processFileStream(sink, caseId, request));
    }

    private void processFileStream(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        CaseDocumentationStatus originalStatus = null;
        boolean statusLocked = false;
        LegalCase caseSnapshot = null;

        try {
            caseSnapshot = caseService.findLegalCaseById(caseId);
            originalStatus = caseSnapshot.getDocStatus();

            support.validateCaseStatusForProcessing(caseId);
            support.updateCaseStatus(caseId, caseSnapshot.getWorkspaceId(),
                    CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS);
            statusLocked = true;

            List<String> idsToProcess = resolveDocumentIds(caseId, request);

            ConversationMessageDto requestProcessingMessage = buildRequestProcessingMessage(caseId, idsToProcess,
                    request.getMessage(), request.getIsCreateCase());
            sink.next(progressManager.createSseEvent(EVENT_CONVERSATION_MESSAGE, requestProcessingMessage));

            Profile profile = profileService.getOrCreateProfile(caseId);
            DocumentContext batchContext = batchContextManager.createBatchContext(caseId, profile.getId(), idsToProcess,
                    request.getMessage());
            WorkflowType workflowType = determineWorkflowType(request, idsToProcess);
            batchContext.setWorkflowType(workflowType);
            if (workflowType == WorkflowType.PASSPORT_DIRECT) {
                log.info("Applying passport-direct workflow for case {} and document {}", caseId, idsToProcess);
            }

            ConversationMessageDto initialMessage = buildInitialProcessingMessage(caseId, idsToProcess, batchContext);
            String messageId = initialMessage.getId();
            sink.next(progressManager.createSseEvent(EVENT_CONVERSATION_MESSAGE, initialMessage));

            List<DocumentProcessingResponse> acceptedDocuments = new ArrayList<>();
            List<DocumentProcessingResponse> rejectedDocuments = new ArrayList<>();

            // Process documents concurrently using shared batch context
            // DocumentContext uses TransmittableThreadLocal for automatic thread
            // isolation
            List<CompletableFuture<DocumentProcessingResponse>> futures = new ArrayList<>();

            for (String documentId : idsToProcess) {
                CompletableFuture<DocumentProcessingResponse> future = support.supplyAsync(() -> {
                    try {
                        // Each async thread gets its own ThreadLocal context
                        // automatically
                        // But shares the batch coordination state (batchId, caseId, etc.)
                        batchContext.setCaseId(caseId);
                        batchContext.setDocumentId(documentId);
                        batchContext.setProfileId(profile.getId());
                        prepareContextForWorkflow(batchContext, workflowType);

                        ProgressCallback streamingCallback = progressManager.createStreamingCallback(caseId, documentId,
                                sink);
                        return documentProcessingService.processDocumentWithStreaming(caseId, profile.getId(),
                                documentId, request.getMessage(), batchContext, streamingCallback);
                    }
                    catch (Exception e) {
                        log.error("Error processing document {} for case {}", documentId, caseId, e);
                        return DocumentProcessingResponse.error("PROCESSING_ERROR", "Document processing failed",
                                e.getMessage(), documentId);
                    }
                });

                futures.add(future);
            }

            // Wait for all documents to complete and collect results
            try {
                CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

                for (CompletableFuture<DocumentProcessingResponse> future : futures) {
                    DocumentProcessingResponse result = future.get();
                    if (result.isSuccess()) {
                        acceptedDocuments.add(result);
                    }
                    else {
                        rejectedDocuments.add(result);
                    }
                }

                log.info("Completed concurrent processing of {} documents for case {}: {} accepted, {} rejected",
                        idsToProcess.size(), caseId, acceptedDocuments.size(), rejectedDocuments.size());
            }
            catch (Exception e) {
                log.error("Error waiting for concurrent document processing to complete for case {}", caseId, e);
                throw new RuntimeException("Failed to complete document processing", e);
            }

            // Auto-fill assessment from case note (non-fatal)
            if (workflowType == WorkflowType.CASE_NOTE_DIRECT && !acceptedDocuments.isEmpty()) {
                try {
                    sink.next(progressManager.createSseEvent("assessment_analysis_started",
                            Map.of("caseId", caseId, "message", "Analyzing case note for assessment...")));

                    // Find the CASE_NOTES DocumentGroup (created by
                    // CaseNoteDirectWorkflow)
                    var caseNoteGroup = documentGroupRepository.findByCaseId(caseId)
                        .stream()
                        .filter(g -> g.getDocumentType() == DocumentType.CASE_NOTE
                                && g.getMergedDocumentStorageId() != null)
                        .findFirst()
                        .orElse(null);

                    if (caseNoteGroup != null) {
                        int count = assessmentService.analyzeAndAutoFillAssessment(caseId, caseNoteGroup.getId());
                        sink.next(progressManager.createSseEvent("assessment_analysis_completed",
                                Map.of("caseId", caseId, "autoFilledCount", count)));
                    }
                }
                catch (Exception e) {
                    log.warn("Assessment auto-fill failed for case {} (non-fatal): {}", caseId, e.getMessage());
                }
            }

            ConversationMessageDto profileSummary = profileService.generateProfileSummaryResponse(caseId);

            LegalCase legalCase = caseService.findLegalCaseById(caseId);
            String updateSummaryMessage;
            if (request.getIsCreateCase()) {
                Map<String, Object> createCaseVars = new HashMap<>();
                createCaseVars.put("applicant_name", legalCase.getClientName());
                createCaseVars.put("critical_issue_count", 0);
                updateSummaryMessage = caseMessageFactory.processTemplate(SYS_RESP_001_TEMPLATE, createCaseVars);
            }
            else {
                Map<String, Object> variables = new HashMap<>();
                variables.put("clientName", legalCase.getClientName());
                variables.put("caseStage", legalCase.getDocStatus().getDisplayName());
                variables.put("completionPercentage", profileService.calculateProfileCompletionPercentage(caseId));
                updateSummaryMessage = caseMessageFactory.processTemplate(SYS_RESP_002_TEMPLATE, variables);
            }

            profileSummary.setContent(updateSummaryMessage);
            profileSummary.setId(messageId);
            sink.next(progressManager.createSseEvent(EVENT_CONVERSATION_MESSAGE, profileSummary));

            CaseDocumentationStatus finalStatus = CaseDocumentationStatus.DOCUMENTATION_COMPLETE;
            support.updateCaseStatus(caseId, caseSnapshot.getWorkspaceId(), finalStatus);

            log.debug("File processing completed with streaming for case: {}, batch: {}", caseId,
                    batchContext.getBatchId());
            sink.complete();
        }
        catch (Exception e) {
            log.error("Error in stream file processing for case: {}", caseId, e);

            if (statusLocked && caseSnapshot != null) {
                CaseDocumentationStatus statusToRestore = originalStatus != null ? originalStatus
                        : CaseDocumentationStatus.DOCUMENTATION_COMPLETE;
                try {
                    support.updateCaseStatus(caseId, caseSnapshot.getWorkspaceId(), statusToRestore);
                    log.info("Case {} status restored to {} after error", caseId, statusToRestore);
                }
                catch (Exception statusException) {
                    log.error("Failed to restore case status on error for case: {}", caseId, statusException);
                }
            }
            // Map.of() does not allow null values; exception messages (e.g., NPE) can be
            // null.
            Map<String, Object> errorData = new HashMap<>();
            errorData.put(EVENT_ERROR,
                    e.getMessage() != null ? e.getMessage() : ("Unexpected error: " + e.getClass().getSimpleName()));
            sink.next(progressManager.createSseEvent("fileProcessingError", errorData));
            sink.complete();
        }
    }

    private List<String> resolveDocumentIds(String caseId, StreamConversationRequest request) {
        List<String> idsToProcess;
        boolean usingStorageIds = false;

        if (request.getStorageIds() != null && !request.getStorageIds().isEmpty()) {
            idsToProcess = request.getStorageIds();
            usingStorageIds = true;
            log.debug("Using storage IDs for file processing: {}", idsToProcess);
        }
        else if (request.getDocumentIds() != null && !request.getDocumentIds().isEmpty()) {
            idsToProcess = request.getDocumentIds();
            log.warn("Using deprecated documentIds. Please migrate to storageIds: {}", idsToProcess);
        }
        else {
            throw new IllegalArgumentException("Either storageIds or documentIds are required for file processing");
        }

        if (usingStorageIds) {
            List<String> documentIds = caseDocumentService.createDocumentsFromStorageIds(caseId, idsToProcess);
            log.debug("Created {} CaseDocument records from storage IDs", documentIds.size());
            idsToProcess = documentIds;
        }

        return idsToProcess;
    }

    private WorkflowType determineWorkflowType(StreamConversationRequest request, List<String> documentIds) {
        DocumentType requestedType = resolveRequestedDocumentType(request != null ? request.getDocumentType() : null);
        // Check if a direct workflow exists for this document type (single document only)
        if (documentIds.size() == 1) {
            WorkflowType directWorkflow = WorkflowType.forDocumentType(requestedType);
            if (directWorkflow != null) {
                return directWorkflow;
            }
        }
        return WorkflowType.PROFILE_COLLECTION;
    }

    private void prepareContextForWorkflow(DocumentContext context, WorkflowType workflowType) {
        context.setWorkflowType(workflowType);
        // DocumentType is derived from WorkflowType (null for non-direct workflows)
        context.setDocumentType(workflowType.getDocumentType());
    }

    private DocumentType resolveRequestedDocumentType(String documentType) {
        if (documentType == null || documentType.isBlank()) {
            return null;
        }
        try {
            return DocumentType.valueOf(documentType.trim().toUpperCase());
        }
        catch (IllegalArgumentException ex) {
            log.warn("Unsupported documentType hint '{}', falling back to classifier", documentType);
            return null;
        }
    }

    private ConversationMessageDto buildRequestProcessingMessage(String caseId, List<String> documentIds,
            String userDescription, boolean isCreateCase) {
        List<DocumentInfo> documentInfos = new ArrayList<>();
        for (String documentId : documentIds) {
            caseDocumentService.getDocument(documentId)
                .ifPresent(doc -> documentInfos.add(new DocumentInfo(doc.getId(), doc.getStorageId(),
                        doc.getTitle() != null ? doc.getTitle() : "Document", doc.getFileType(), doc.getFilePath(),
                        doc.getFileSize())));
        }

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("documentCount", documentIds != null ? documentIds.size() : 0);
        metadata.put("processingType", "batch_document_processing");
        metadata.put("caseId", caseId);
        metadata.put("documentIds", documentIds);

        if (!documentInfos.isEmpty()) {
            List<Map<String, Object>> attachments = documentInfos.stream().map(doc -> {
                Map<String, Object> attachment = new HashMap<>();
                attachment.put("id", doc.getDocumentId());
                attachment.put("storageId", doc.getStorageId());
                attachment.put("name", doc.getFileName());
                attachment.put("type", doc.getFileType());
                attachment.put("path", doc.getFilePath());
                attachment.put("size", doc.getFileSize());
                return attachment;
            }).toList();
            metadata.put("attachments", attachments);
        }

        ConversationMessageDto userRequestMessage = isCreateCase
                ? caseMessageFactory.buildUserCommandCaseCreation(caseId, userDescription)
                : caseMessageFactory.buildUserCommandAdditionalDocuments(caseId, userDescription);
        userRequestMessage.setMetadata(metadata);
        return userRequestMessage;
    }

    private ConversationMessageDto buildInitialProcessingMessage(String caseId, List<String> documentIds,
            DocumentContext batchContext) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("batchId", batchContext.getBatchId());
        variables.put("totalDocuments", documentIds.size());
        variables.put("documentIds", documentIds);

        return caseMessageFactory.buildBatchProcessingStartedMessage(caseId, null, variables);
    }

}
