package com.cosxai.legalcase.service.impl;

import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.ProcessingResult;
import com.cosxai.legalcase.dto.DocumentProcessingResponse;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.service.CaseActivityService;
import com.cosxai.legalcase.service.DocumentPageService;
import com.cosxai.legalcase.service.GroupProcessingService;
import com.cosxai.legalcase.service.ProgressCallback;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.workflow.DocumentContextManager;
import com.cosxai.legalcase.service.workflow.DocumentWorkflow;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Implementation of group-based document processing.
 *
 * This service processes DocumentGroups after page-level classification has been
 * completed. It leverages pre-classified page images and uses an optimized pipeline that:
 * - Skips PreprocessingNode (uses GroupPreloadNode instead) - Pre-sets document type to
 * trigger schema-match-only mode in ClassificationNode
 */
@Slf4j
@Service
public class GroupProcessingServiceImpl implements GroupProcessingService {

    private final DocumentGroupRepository documentGroupRepository;

    private final DocumentPageService documentPageService;

    private final DocumentContextManager documentContextManager;

    private final DocumentWorkflow groupProcessingWorkflow;

    private final ProgressManager progressManager;

    private final CaseActivityService caseActivityService;

    public GroupProcessingServiceImpl(DocumentGroupRepository documentGroupRepository,
            DocumentPageService documentPageService, DocumentContextManager documentContextManager,
            @Qualifier("groupProcessingWorkflow") DocumentWorkflow groupProcessingWorkflow,
            ProgressManager progressManager, CaseActivityService caseActivityService) {
        this.documentGroupRepository = documentGroupRepository;
        this.documentPageService = documentPageService;
        this.documentContextManager = documentContextManager;
        this.groupProcessingWorkflow = groupProcessingWorkflow;
        this.progressManager = progressManager;
        this.caseActivityService = caseActivityService;
    }

    @Override
    public DocumentProcessingResponse processGroupWithStreaming(String caseId, String groupId,
            DocumentContext batchContext, ProgressCallback progressCallback) {
        log.debug("Starting group-based processing: groupId={}, caseId={}, batchId={}", groupId, caseId,
                batchContext.getBatchId());

        try {
            // Step 1: Validate and load group
            progressCallback.onProgress("validation", groupId, caseId, "Validating document group", Map.of());

            DocumentGroup group = documentGroupRepository.findById(groupId)
                .orElseThrow(() -> new IllegalArgumentException("Document group not found: " + groupId));

            if (!group.getLegalCase().getId().equals(caseId)) {
                return DocumentProcessingResponse.error("GROUP_CASE_MISMATCH",
                        "Document group does not belong to the specified case", groupId, group.getGroupName());
            }

            // Step 2: Verify group has pages (using mapping-based approach for
            // PageGroupMapping support)
            List<DocumentPage> pages = documentPageService.getVisiblePagesInGroup(groupId);
            if (pages.isEmpty()) {
                return DocumentProcessingResponse.error("NO_PAGES", "Document group has no pages assigned", groupId,
                        group.getGroupName());
            }

            // Step 3: Verify group has category
            if (group.getEffectiveCategory() == null) {
                return DocumentProcessingResponse.error("NO_CATEGORY", "Document group has no category assigned",
                        groupId, group.getGroupName());
            }

            // Step 4: Update group status to PROCESSING (idempotent - skip if already set
            // by batch update)
            if (group.getStatus() != GroupStatus.PROCESSING) {
                group.setStatus(GroupStatus.PROCESSING);
                documentGroupRepository.save(group);
            }

            // Record activity for SSE streaming
            caseActivityService.recordGroupProcessingStarted(caseId, groupId, group.getGroupName(), pages.size());

            // Step 5: Report processing start
            progressCallback.onStarted(groupId, caseId,
                    "Starting group processing for " + group.getGroupName() + " (" + pages.size() + " pages)");

            // Step 6: Derive document type from pages (pages have fine-grained
            // classification)
            DocumentType derivedDocumentType = deriveDocumentTypeFromPages(pages);

            // Step 7: Setup processing context
            progressCallback.onProgress("pipelineStart", groupId, caseId, "Starting group processing pipeline", Map.of(
                    "pageCount", pages.size(), "documentType",
                    derivedDocumentType != null ? derivedDocumentType.name() : group.getEffectiveCategory().name()));

            // Setup shared context with group information
            batchContext.setGroupId(groupId);
            batchContext.setDocumentType(derivedDocumentType);

            // Use ProgressManager to create enhanced callback
            ProgressCallback enhancedCallback = progressManager.createEnhancedCallback(caseId, groupId,
                    progressCallback);
            batchContext.setProgressCallback(enhancedCallback);

            // Step 7: Execute group processing pipeline
            try {
                log.debug("Starting group processing pipeline for groupId: {}", groupId);
                progressCallback.onProgress("pipeline_executing", groupId, caseId,
                        "Executing group processing pipeline", Map.of("stage", "starting"));

                ProcessingResult pipelineResult = groupProcessingWorkflow.process(batchContext);

                log.debug("Pipeline processing completed for groupId: {}, success: {}", groupId,
                        pipelineResult != null && pipelineResult.isSuccess());

                // Step 8: Report completion based on pipeline result
                DocumentGroup refreshedGroup = documentGroupRepository.findById(groupId).orElse(group);
                refreshedGroup.setStatus(GroupStatus.COMPLETED);
                documentGroupRepository.save(refreshedGroup);
                if (pipelineResult != null && pipelineResult.isSuccess()) {

                    // Record activity for SSE streaming
                    caseActivityService.recordGroupProcessingCompleted(caseId, groupId, group.getGroupName());

                    progressCallback.onProgress("pipelineCompleted", groupId, caseId,
                            "Pipeline processing completed successfully", Map.of("stage", "completed"));

                    progressCallback.onCompleted(groupId, caseId, "Group processing completed successfully",
                            Map.of("groupName", group.getGroupName(), "pageCount", pages.size(), "result", "success"));

                    log.debug("Group processing completed successfully: groupId={}, groupName={}, batchId={}", groupId,
                            group.getGroupName(), batchContext.getBatchId());
                }
                else {
                    String errorMsg = "Pipeline processing failed or returned unsuccessful result";

                    // Record failure activity for SSE streaming
                    caseActivityService.recordGroupProcessingFailed(caseId, groupId, group.getGroupName(), errorMsg);
                    progressCallback.onError(groupId, caseId, "Pipeline failed", errorMsg);
                    return DocumentProcessingResponse.error("PIPELINE_FAILED", errorMsg,
                            "Pipeline processing was not successful", groupId);
                }

            }
            catch (Exception e) {
                log.error("Error in group processing pipeline for groupId: {}", groupId, e);

                // Refresh group to preserve any metadataJson set during partial
                // processing
                // Reset to MERGED status so user can retry
                DocumentGroup refreshedGroup = documentGroupRepository.findById(groupId).orElse(group);
                refreshedGroup.setStatus(GroupStatus.MERGED);
                documentGroupRepository.save(refreshedGroup);

                // Record failure activity for SSE streaming
                caseActivityService.recordGroupProcessingFailed(caseId, groupId, group.getGroupName(), e.getMessage());

                progressCallback.onError(groupId, caseId, "Processing failed", e.getMessage());
                return DocumentProcessingResponse.error("PIPELINE_ERROR", "Pipeline processing failed", e.getMessage(),
                        groupId);
            }
            finally {
                try {
                    documentContextManager.cleanupAfterProcessing();
                    progressCallback.onProgress("cleanup_completed", groupId, caseId, "Processing cleanup completed",
                            Map.of("stage", "cleanup"));
                }
                catch (Exception cleanupEx) {
                    log.warn("Error during cleanup for groupId: {}", groupId, cleanupEx);
                }
            }

            // Step 9: Return success response
            return DocumentProcessingResponse.builder()
                .documentId(groupId) // Use groupId as documentId for compatibility
                .caseId(caseId)
                .filename(group.getGroupName())
                .fileSize(group.getMergedDocumentSize())
                .fileType("application/pdf")
                .message("Group processing completed successfully with streaming progress")
                .success(true)
                .build();

        }
        catch (Exception e) {
            log.error("Error in group processing for groupId: {}, exception: {}", groupId, e.getMessage(), e);

            // Always report error via callback first
            if (progressCallback != null) {
                try {
                    progressCallback.onError(groupId, caseId, "Processing initialization failed", e.getMessage());
                }
                catch (Exception callbackEx) {
                    log.error("Error reporting progress callback error for groupId: {}", groupId, callbackEx);
                }
            }

            // Reset group status to MERGED so user can retry
            try {
                documentGroupRepository.findById(groupId).ifPresent(g -> {
                    g.setStatus(GroupStatus.MERGED);
                    documentGroupRepository.save(g);

                    // Record failure activity for SSE streaming
                    caseActivityService.recordGroupProcessingFailed(caseId, groupId, g.getGroupName(), e.getMessage());
                });
            }
            catch (Exception statusEx) {
                log.error("Error updating group status for groupId: {}", groupId, statusEx);
            }

            return DocumentProcessingResponse.error("PROCESSING_ERROR", "Group processing failed", e.getMessage(),
                    groupId);
        }
        finally {
            try {
                DocumentContext.clearThreadLocal();
            }
            catch (Exception cleanupEx) {
                log.warn("Error clearing ThreadLocal for groupId: {}", groupId, cleanupEx);
            }
        }
    }

    /**
     * Derive the predominant document type from pages in the group. Uses the most common
     * detectedDocumentType from pages.
     * @param pages List of pages in the group
     * @return The most common DocumentType, or null if no pages have types
     */
    private DocumentType deriveDocumentTypeFromPages(List<DocumentPage> pages) {
        if (pages == null || pages.isEmpty()) {
            return null;
        }

        // Count occurrences of each document type
        java.util.Map<DocumentType, Long> typeCounts = pages.stream()
            .filter(p -> p.getDetectedDocumentType() != null)
            .collect(java.util.stream.Collectors.groupingBy(DocumentPage::getDetectedDocumentType,
                    java.util.stream.Collectors.counting()));

        if (typeCounts.isEmpty()) {
            return null;
        }

        // Return the most common type
        return typeCounts.entrySet()
            .stream()
            .max(java.util.Map.Entry.comparingByValue())
            .map(java.util.Map.Entry::getKey)
            .orElse(null);
    }

}
