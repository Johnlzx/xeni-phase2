package com.cosxai.legalcase.service;

import com.cosxai.core.common.concurrent.ExecutionResult;
import com.cosxai.core.common.concurrent.ParallelExecutor;
import com.cosxai.core.common.concurrent.ParallelTask;
import com.cosxai.legalcase.config.GroupProcessingConfig;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.dto.DocumentProcessingResponse;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.lock.DistributedLockService;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import com.cosxai.legalcase.service.workflow.node.ProfileConsolidationNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.FluxSink;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_GROUP_PROCESSING_PROGRESS;

/**
 * Reusable service for batch OCR processing of document groups and profile consolidation.
 * Extracted from ConfirmProcessProcessingPhase to be shared by multiple stream handlers
 * (confirm-process, checklist, etc.).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GroupBatchProcessingService {

    private final GroupProcessingService groupProcessingService;

    private final BatchDocumentContextManager batchContextManager;

    private final ProfileService profileService;

    private final ProgressManager progressManager;

    private final ConversationStreamSupport support;

    private final ParallelExecutor parallelExecutor;

    private final GroupProcessingConfig groupProcessingConfig;

    private final DocumentGroupRepository documentGroupRepository;

    private final ProfileConsolidationNode profileConsolidationNode;

    private final DistributedLockService distributedLockService;

    /**
     * Process a batch of document groups through the OCR pipeline in parallel and
     * consolidate all extracted data into the profile. Groups are set to PROCESSING
     * status, processed via GroupProcessingWorkflow (with individual consolidation
     * skipped), then a single batch consolidation merges all data into the profile.
     * @param caseId the case ID
     * @param groupIds the document group IDs to process
     * @param sink SSE sink for streaming progress events
     * @param batchDescription optional description for the batch context
     * @return the batch context after consolidation
     */
    public DocumentContext processAndConsolidate(String caseId, List<String> groupIds, FluxSink<String> sink,
            String batchDescription) {
        return processAndConsolidate(caseId, groupIds, sink, batchDescription, null);
    }

    /**
     * Process a batch of document groups with section-targeted schema extraction. When
     * sectionMountPaths is provided, SchemaMatchingNode is bypassed and OCR extraction
     * uses only the specified mount paths (molecule keys from the checklist section).
     * @param caseId the case ID
     * @param groupIds the document group IDs to process
     * @param sink SSE sink for streaming progress events
     * @param batchDescription optional description for the batch context
     * @param sectionMountPaths optional molecule keys to restrict OCR extraction schema
     * @return the batch context after consolidation
     */
    public DocumentContext processAndConsolidate(String caseId, List<String> groupIds, FluxSink<String> sink,
            String batchDescription, List<String> sectionMountPaths) {
        if (groupIds == null || groupIds.isEmpty()) {
            return null;
        }

        var profile = profileService.getOrCreateProfile(caseId);
        var batchContext = batchContextManager.createGroupBatchContext(caseId, profile.getId(), groupIds,
                batchDescription);
        batchContext.setWorkflowType(WorkflowType.PROFILE_COLLECTION);

        // Pass section mount paths to batch context for section-targeted consolidation
        if (sectionMountPaths != null && !sectionMountPaths.isEmpty()) {
            batchContext.setSectionMountPaths(sectionMountPaths);
        }

        batchUpdateGroupStatus(groupIds, GroupStatus.PROCESSING);

        var tasks = buildTasks(caseId, groupIds, profile.getId(), batchContext.getBatchId(), sink, sectionMountPaths);

        var executionResult = parallelExecutor.executeParallel(tasks,
                groupProcessingConfig.getParallelism().getGroups(), "GROUP_PROCESSING",
                (done, total) -> support.emitProgress(sink, EVENT_GROUP_PROCESSING_PROGRESS, done, total));

        if (executionResult.hasFailures()) {
            log.warn("Group processing had {} failures out of {} groups: {}", executionResult.failureCount(),
                    executionResult.totalTasks(),
                    executionResult.failures()
                        .stream()
                        .map(f -> f.taskId() + ": " + f.errorMessage())
                        .collect(Collectors.joining(", ")));
        }

        log.info("Group processing: {}/{} groups succeeded", executionResult.successCount(),
                executionResult.totalTasks());

        runBatchConsolidation(batchContext, groupIds);

        return batchContext;
    }

    private List<ParallelTask<DocumentProcessingResponse>> buildTasks(String caseId, List<String> groupIds,
            String profileId, String batchId, FluxSink<String> sink, List<String> sectionMountPaths) {
        return groupIds.stream().map(groupId -> ParallelTask.of(groupId, () -> {
            try {
                var groupContext = new DocumentContext();
                groupContext.setCaseId(caseId);
                groupContext.setGroupId(groupId);
                groupContext.setProfileId(profileId);
                groupContext.setBatchId(batchId);
                groupContext.setWorkflowType(WorkflowType.PROFILE_COLLECTION);
                // Skip consolidation during individual group processing;
                // consolidation will run once after all groups complete OCR
                groupContext.setSkipProfileConsolidation(true);

                // Set section-targeted mount paths for focused schema extraction
                if (sectionMountPaths != null && !sectionMountPaths.isEmpty()) {
                    groupContext.setSectionMountPaths(sectionMountPaths);
                }

                ProgressCallback callback = progressManager.createStreamingCallback(caseId, groupId, sink);
                return groupProcessingService.processGroupWithStreaming(caseId, groupId, groupContext, callback);
            }
            catch (Exception e) {
                log.error("Error processing group {}: {}", groupId, e.getMessage(), e);
                return DocumentProcessingResponse.error("PROCESSING_ERROR", "Group processing failed", e.getMessage(),
                        groupId);
            }
        })).toList();
    }

    /**
     * Batch update the status of multiple document groups.
     */
    private void batchUpdateGroupStatus(List<String> groupIds, GroupStatus status) {
        if (groupIds == null || groupIds.isEmpty()) {
            return;
        }

        List<DocumentGroup> groups = documentGroupRepository.findAllById(groupIds);
        for (DocumentGroup group : groups) {
            group.setStatus(status);
        }
        documentGroupRepository.saveAll(groups);

        log.info("Batch updated {} groups to status: {}", groups.size(), status);
    }

    /**
     * Run profile consolidation once after all groups have completed OCR processing.
     */
    private void runBatchConsolidation(DocumentContext batchContext, List<String> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            log.warn("No groups to consolidate");
            return;
        }

        String lockKey = "profile-consolidation:" + batchContext.getCaseId();
        try {
            if (!distributedLockService.tryLock(lockKey, 300, 300, TimeUnit.SECONDS)) {
                throw new IllegalStateException(
                        "Failed to acquire profile consolidation lock for case: " + batchContext.getCaseId());
            }

            log.info("Starting batch profile consolidation for {} groups in case {}", groupIds.size(),
                    batchContext.getCaseId());

            batchContext.setGroupId(groupIds.get(0));
            batchContext.setSkipProfileConsolidation(false);

            if (!batchContext.isBatchGroupProcessing()) {
                batchContext.initBatchGroupTracking(groupIds);
            }

            // Mark all groups as OCR completed so ProfileConsolidationNode proceeds
            for (String groupId : groupIds) {
                DocumentGroup group = documentGroupRepository.findById(groupId).orElse(null);
                if (group != null && group.getMetadataJson() != null) {
                    batchContext.markGroupOcrCompleted(groupId, null, group.getMetadataJson());
                }
            }

            profileConsolidationNode.process(batchContext);

            log.info("Batch profile consolidation completed for {} groups in case {}", groupIds.size(),
                    batchContext.getCaseId());
        }
        catch (Exception e) {
            log.error("Error during batch profile consolidation for case {}: {}", batchContext.getCaseId(),
                    e.getMessage(), e);
        }
        finally {
            distributedLockService.unlock(lockKey);
        }
    }

}
