package com.cosxai.legalcase.service.impl;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.domain.CaseActivity;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.dto.CaseActivityDto;
import com.cosxai.legalcase.repository.CaseActivityRepository;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.CaseActivityService;
import com.cosxai.legalcase.service.ProcessingStatusStreamer;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyTaskTracker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Implementation of CaseActivityService. Records and queries case activities for SSE
 * streaming, audit trails, and analytics.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class CaseActivityServiceImpl implements CaseActivityService {

    private final CaseActivityRepository activityRepository;

    private final LegalCaseRepository legalCaseRepository;

    private final DocumentGroupRepository groupRepository;

    private final PageGroupMappingRepository pageGroupMappingRepository;

    private final ProcessingStatusStreamer processingStatusStreamer;

    private final PreClassifyTaskTracker taskTracker;

    /**
     * Observer-driven timeout threshold for stuck groups (in minutes). When an SSE client
     * connects, groups processing longer than this are reset.
     */
    @Value("${sse.activities.group-processing-timeout-minutes:10}")
    private int groupProcessingTimeoutMinutes;

    // ==================== Progress Calculation Constants ====================

    private static final int PROGRESS_CLASSIFICATION_MIN = 0;

    private static final int PROGRESS_CLASSIFICATION_MAX = 10;

    private static final int PROGRESS_OCR_MIN = 10;

    private static final int PROGRESS_OCR_MAX = 50;

    private static final int PROGRESS_VALIDATION_MIN = 50;

    private static final int PROGRESS_VALIDATION_MAX = 80;

    private static final int PROGRESS_CONSOLIDATION_MIN = 80;

    private static final int PROGRESS_CONSOLIDATION_MAX = 100;

    private static final int PROGRESS_COMPLETE = 100;

    // ==================== Activity Recording Methods ====================

    @Override
    public void recordCaseProcessingStarted(String caseId, int totalDocuments) {
        CaseActivity activity = CaseActivity.builder()
            .caseId(caseId)
            .activityType(CaseActivity.ActivityType.CASE_PROCESSING_STARTED)
            .stage(CaseActivity.Stage.CLASSIFICATION)
            .progress(0)
            .message("Started processing " + totalDocuments + " document(s)")
            .metadata(Map.of("totalDocuments", totalDocuments))
            .targetType(CaseActivity.TargetType.CASE)
            .targetId(caseId)
            .build();

        activityRepository.save(activity);
        log.debug("Recorded case processing started for case {}, {} documents", caseId, totalDocuments);

        // Broadcast to SSE clients
        processingStatusStreamer.broadcastProcessingUpdate(caseId, CaseActivity.Stage.CLASSIFICATION, true, 0,
                "Started processing " + totalDocuments + " document(s)");
    }

    @Override
    public void recordDocumentProcessingStarted(String caseId, String documentId, String stage) {
        CaseActivity activity = CaseActivity.builder()
            .caseId(caseId)
            .documentId(documentId)
            .activityType(CaseActivity.ActivityType.DOCUMENT_PROCESSING_STARTED)
            .currentStatus(CaseDocument.DocumentStatus.SUBMITTED.name())
            .stage(stage)
            .progress(calculateProgressForStage(stage))
            .message("Document processing started")
            .targetType(CaseActivity.TargetType.DOCUMENT)
            .targetId(documentId)
            .build();

        activityRepository.save(activity);
        log.debug("Recorded document processing started for document {} in case {}", documentId, caseId);
    }

    @Override
    public void recordDocumentStatusChange(String caseId, String documentId, String previousStatus,
            String currentStatus, String stage, Integer progress, String message) {

        int calculatedProgress = progress != null ? progress : calculateProgressForStage(stage);

        CaseActivity activity = CaseActivity.builder()
            .caseId(caseId)
            .documentId(documentId)
            .activityType(CaseActivity.ActivityType.DOCUMENT_STATUS_CHANGED)
            .previousStatus(previousStatus)
            .currentStatus(currentStatus)
            .stage(stage)
            .progress(calculatedProgress)
            .message(message)
            .targetType(CaseActivity.TargetType.DOCUMENT)
            .targetId(documentId)
            .build();

        activityRepository.save(activity);
        log.debug("Recorded status change for document {}: {} -> {} (stage: {}, progress: {}%)", documentId,
                previousStatus, currentStatus, stage, calculatedProgress);

        // Broadcast to SSE clients
        processingStatusStreamer.broadcastProcessingUpdate(caseId, stage, true, calculatedProgress, message);
    }

    @Override
    public void recordDocumentCompleted(String caseId, String documentId, String finalStatus) {
        CaseActivity activity = CaseActivity.builder()
            .caseId(caseId)
            .documentId(documentId)
            .activityType(CaseActivity.ActivityType.DOCUMENT_PROCESSING_COMPLETED)
            .currentStatus(finalStatus)
            .stage(CaseActivity.Stage.COMPLETED)
            .progress(PROGRESS_COMPLETE)
            .message("Document processing completed")
            .targetType(CaseActivity.TargetType.DOCUMENT)
            .targetId(documentId)
            .build();

        activityRepository.save(activity);
        log.debug("Recorded document completed for document {} in case {}", documentId, caseId);
    }

    @Override
    public void recordDocumentFailed(String caseId, String documentId, String error) {
        CaseActivity activity = CaseActivity.builder()
            .caseId(caseId)
            .documentId(documentId)
            .activityType(CaseActivity.ActivityType.DOCUMENT_PROCESSING_FAILED)
            .stage(CaseActivity.Stage.FAILED)
            .message(error)
            .metadata(Map.of("error", error))
            .targetType(CaseActivity.TargetType.DOCUMENT)
            .targetId(documentId)
            .build();

        activityRepository.save(activity);
        log.warn("Recorded document failed for document {} in case {}: {}", documentId, caseId, error);

        // Broadcast error to SSE clients
        processingStatusStreamer.broadcastProcessingError(caseId, "Document processing failed", error);
    }

    @Override
    public void recordCaseProcessingCompleted(String caseId) {
        CaseActivity activity = CaseActivity.builder()
            .caseId(caseId)
            .activityType(CaseActivity.ActivityType.CASE_PROCESSING_COMPLETED)
            .stage(CaseActivity.Stage.COMPLETED)
            .progress(PROGRESS_COMPLETE)
            .message("All documents processed")
            .targetType(CaseActivity.TargetType.CASE)
            .targetId(caseId)
            .build();

        activityRepository.save(activity);
        log.info("Recorded case processing completed for case {}", caseId);

        // Broadcast completion to SSE clients
        processingStatusStreamer.broadcastProcessingCompleted(caseId, "All documents processed", Map.of());
    }

    @Override
    public CaseActivity recordActivity(CaseActivity activity) {
        CaseActivity saved = activityRepository.save(activity);
        log.debug("Recorded activity {} for case {}", activity.getActivityType(), activity.getCaseId());
        return saved;
    }

    // ==================== Group Activity Recording Methods ====================

    @Override
    public void recordGroupProcessingStarted(String caseId, String groupId, String groupName, int pageCount) {
        CaseActivity activity = CaseActivity.builder()
            .caseId(caseId)
            .activityType(CaseActivity.ActivityType.DOCUMENT_PROCESSING_STARTED)
            .stage(CaseActivity.Stage.OCR_PROCESSING)
            .progress(PROGRESS_OCR_MIN)
            .message("Started processing group: " + groupName + " (" + pageCount + " pages)")
            .metadata(Map.of("groupId", groupId, "groupName", groupName, "pageCount", pageCount))
            .targetType(CaseActivity.TargetType.DOCUMENT)
            .targetId(groupId)
            .build();

        activityRepository.save(activity);
        log.debug("Recorded group processing started for group {} ({}) in case {}", groupId, groupName, caseId);

        // Broadcast to SSE clients
        processingStatusStreamer.broadcastProcessingUpdate(caseId, CaseActivity.Stage.OCR_PROCESSING, true,
                PROGRESS_OCR_MIN, "Started processing: " + groupName);
    }

    @Override
    public void recordGroupStatusChange(String caseId, String groupId, String groupName, String previousStatus,
            String currentStatus, String message) {

        int progress = calculateProgressForGroupStatus(currentStatus);

        CaseActivity activity = CaseActivity.builder()
            .caseId(caseId)
            .activityType(CaseActivity.ActivityType.DOCUMENT_STATUS_CHANGED)
            .previousStatus(previousStatus)
            .currentStatus(currentStatus)
            .stage(mapGroupStatusToStage(currentStatus))
            .progress(progress)
            .message(message)
            .metadata(Map.of("groupId", groupId, "groupName", groupName))
            .targetType(CaseActivity.TargetType.DOCUMENT)
            .targetId(groupId)
            .build();

        activityRepository.save(activity);
        log.debug("Recorded group status change for group {}: {} -> {}", groupId, previousStatus, currentStatus);

        // Broadcast to SSE clients
        boolean isProcessing = "PROCESSING".equals(currentStatus) || "CLASSIFYING".equals(currentStatus);
        processingStatusStreamer.broadcastProcessingUpdate(caseId, mapGroupStatusToStage(currentStatus), isProcessing,
                progress, message);
    }

    @Override
    public void recordGroupProcessingCompleted(String caseId, String groupId, String groupName) {
        CaseActivity activity = CaseActivity.builder()
            .caseId(caseId)
            .activityType(CaseActivity.ActivityType.DOCUMENT_PROCESSING_COMPLETED)
            .currentStatus("COMPLETED")
            .stage(CaseActivity.Stage.COMPLETED)
            .progress(PROGRESS_COMPLETE)
            .message("Group processing completed: " + groupName)
            .metadata(Map.of("groupId", groupId, "groupName", groupName))
            .targetType(CaseActivity.TargetType.DOCUMENT)
            .targetId(groupId)
            .build();

        activityRepository.save(activity);
        log.info("Recorded group processing completed for group {} ({}) in case {}", groupId, groupName, caseId);

        // Broadcast completion to SSE clients
        processingStatusStreamer.broadcastProcessingUpdate(caseId, CaseActivity.Stage.COMPLETED, false,
                PROGRESS_COMPLETE, "Completed: " + groupName);
    }

    @Override
    public void recordGroupProcessingFailed(String caseId, String groupId, String groupName, String error) {
        CaseActivity activity = CaseActivity.builder()
            .caseId(caseId)
            .activityType(CaseActivity.ActivityType.DOCUMENT_PROCESSING_FAILED)
            .stage(CaseActivity.Stage.FAILED)
            .message("Group processing failed: " + groupName)
            .metadata(Map.of("groupId", groupId, "groupName", groupName, "error", error))
            .targetType(CaseActivity.TargetType.DOCUMENT)
            .targetId(groupId)
            .build();

        activityRepository.save(activity);
        log.warn("Recorded group processing failed for group {} ({}) in case {}: {}", groupId, groupName, caseId,
                error);

        // Broadcast error to SSE clients
        processingStatusStreamer.broadcastProcessingError(caseId, "Group processing failed: " + groupName, error);
    }

    // ==================== Query Methods ====================

    @Override
    @Transactional(readOnly = true)
    public List<CaseActivity> getRecentActivities(String caseId, int limit) {
        return activityRepository.findByCaseIdOrderByCreatedAtDesc(caseId, PageRequest.of(0, limit));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CaseActivity> getActivitiesSince(String caseId, LocalDateTime since) {
        return activityRepository.findByCaseIdAndCreatedAtAfter(caseId, since);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isProcessingActive(String caseId) {
        return activityRepository.isProcessingActive(caseId);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CaseActivityDto> getActivities(String caseId, Pageable pageable) {
        return activityRepository.findByCaseIdPaged(caseId, pageable).map(CaseActivityDto::fromEntity);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CaseActivityDto> getActivitiesByTypes(String caseId, List<CaseActivity.ActivityType> activityTypes,
            Pageable pageable) {
        return activityRepository.findByCaseIdAndActivityTypesIn(caseId, activityTypes, pageable)
            .map(CaseActivityDto::fromEntity);
    }

    // ==================== Status Building ====================

    /**
     * Build current processing status for a case. This method implements observer-driven
     * timeout handling: when an SSE client connects and calls this method, stuck groups
     * are detected and reset immediately, ensuring the observer sees the state
     * transition.
     * @param caseId The case ID
     * @return Current processing status including any timeout resets
     */
    @Override
    public CaseActivityDto.ProcessingStatus buildCurrentStatus(String caseId) {
        // 1. Verify case exists
        if (!legalCaseRepository.existsById(caseId)) {
            throw new ResourceNotFoundException("Case", "id", caseId);
        }

        // 2. Get all document groups for the case
        List<DocumentGroup> groups = groupRepository.findByCaseId(caseId);

        // 3. Observer-driven timeout: detect and reset stuck groups
        // This ensures the SSE client immediately sees timeout state transitions.
        // Check Redis counter to avoid resetting groups with active PreClassify tasks.
        for (DocumentGroup group : groups) {
            if (group.isProcessingTimedOut(groupProcessingTimeoutMinutes)) {
                long activeCount = taskTracker.getGroupActiveCount(group.getId());
                if (activeCount > 0) {
                    log.info("Observer-driven reset skipped: group {} has {} active tasks", group.getId(), activeCount);
                    continue;
                }
                resetStuckGroup(group);
            }
        }

        // 4. Build group status summaries (after potential resets)
        List<CaseActivityDto.GroupStatusSummary> groupSummaries = groups.stream()
            .map(this::buildGroupSummary)
            .collect(Collectors.toList());

        // 5. Calculate aggregated status
        boolean isProcessing = groups.stream().anyMatch(g -> g.getStatus() != null && g.getStatus().isProcessing());
        String currentStage = determineCurrentStage(groups);
        int completeness = calculateCompleteness(groups);

        // 6. Build groups summary
        CaseActivityDto.GroupsSummary summary = buildGroupsSummary(groups);

        // 7. Build and return response
        return CaseActivityDto.ProcessingStatus.builder()
            .caseId(caseId)
            .isProcessing(isProcessing)
            .currentStage(currentStage)
            .completeness(completeness)
            .groups(groupSummaries)
            .summary(summary)
            .timestamp(System.currentTimeMillis())
            .build();
    }

    // ==================== Private Helper Methods ====================

    private CaseActivityDto.GroupStatusSummary buildGroupSummary(DocumentGroup group) {
        GroupStatus status = group.getStatus();

        // Count CLASSIFYING pages for UNCLASSIFIED groups
        int classifyingCount = 0;
        if (Boolean.TRUE.equals(group.getIsUnclassified())) {
            classifyingCount = (int) pageGroupMappingRepository.countByGroupIdAndMoveStatus(group.getId(),
                    PageMoveStatus.CLASSIFYING);
        }

        return CaseActivityDto.GroupStatusSummary.builder()
            .groupId(group.getId())
            .groupName(group.getGroupName())
            .status(status != null ? status.name() : null)
            .statusDisplayName(status != null ? status.getDisplayName() : null)
            .isProcessing(status != null && status.isProcessing())
            .needsReview(status == GroupStatus.DRAFT || status == GroupStatus.PENDING_REVIEW)
            .category(group.getEffectiveCategory() != null ? group.getEffectiveCategory().name() : null)
            .pageCount(group.getPageCount())
            .classifyingPageCount(classifyingCount)
            .build();
    }

    private CaseActivityDto.GroupsSummary buildGroupsSummary(List<DocumentGroup> groups) {
        int total = groups.size();
        int ready = 0;
        int needReview = 0;
        int processing = 0;

        for (DocumentGroup group : groups) {
            GroupStatus status = group.getStatus();
            if (status == null) {
                needReview++;
            }
            else if (status == GroupStatus.COMPLETED) {
                ready++;
            }
            else if (status.isProcessing()) {
                processing++;
            }
            else if (status == GroupStatus.DRAFT || status == GroupStatus.PENDING_REVIEW) {
                needReview++;
            }
        }

        return CaseActivityDto.GroupsSummary.builder()
            .total(total)
            .ready(ready)
            .needReview(needReview)
            .processing(processing)
            .build();
    }

    /**
     * Determine the current processing stage based on group statuses. Priority order: 1.
     * Any CLASSIFYING -> Stage: CLASSIFYING 2. Any PROCESSING -> Stage: PROCESSING 3. All
     * completed/idle -> Stage: IDLE
     */
    private String determineCurrentStage(List<DocumentGroup> groups) {
        boolean hasClassifying = false;
        boolean hasProcessing = false;

        for (DocumentGroup group : groups) {
            GroupStatus status = group.getStatus();
            if (status == null) {
                continue;
            }

            if (status == GroupStatus.CLASSIFYING) {
                hasClassifying = true;
            }
            else if (status == GroupStatus.PROCESSING) {
                hasProcessing = true;
            }
        }

        // Return highest priority stage
        if (hasClassifying) {
            return GroupStatus.CLASSIFYING.name();
        }
        if (hasProcessing) {
            return GroupStatus.PROCESSING.name();
        }

        return CaseActivity.Stage.IDLE;
    }

    /**
     * Calculate overall completeness percentage based on group statuses. Completeness =
     * (COMPLETED groups / Total groups) * 100
     */
    private int calculateCompleteness(List<DocumentGroup> groups) {
        if (groups.isEmpty()) {
            return PROGRESS_COMPLETE;
        }

        long completedCount = groups.stream().filter(g -> g.getStatus() == GroupStatus.COMPLETED).count();

        return (int) ((completedCount * 100) / groups.size());
    }

    /**
     * Calculate progress percentage for a given stage.
     */
    private int calculateProgressForStage(String stage) {
        if (stage == null) {
            return 0;
        }

        return switch (stage) {
            case CaseActivity.Stage.CLASSIFICATION -> PROGRESS_CLASSIFICATION_MAX;
            case CaseActivity.Stage.OCR_PROCESSING -> (PROGRESS_OCR_MIN + PROGRESS_OCR_MAX) / 2;
            case CaseActivity.Stage.VALIDATING -> (PROGRESS_VALIDATION_MIN + PROGRESS_VALIDATION_MAX) / 2;
            case CaseActivity.Stage.PROFILE_CONSOLIDATING ->
                (PROGRESS_CONSOLIDATION_MIN + PROGRESS_CONSOLIDATION_MAX) / 2;
            case CaseActivity.Stage.COMPLETED -> PROGRESS_COMPLETE;
            default -> 0;
        };
    }

    /**
     * Calculate progress percentage for a given GroupStatus.
     */
    private int calculateProgressForGroupStatus(String status) {
        if (status == null) {
            return 0;
        }

        return switch (status) {
            case "DRAFT" -> 0;
            case "CLASSIFYING" -> PROGRESS_CLASSIFICATION_MAX;
            case "PENDING_REVIEW" -> PROGRESS_CLASSIFICATION_MAX;
            case "MERGED" -> PROGRESS_CLASSIFICATION_MAX;
            case "PROCESSING" -> (PROGRESS_OCR_MIN + PROGRESS_OCR_MAX) / 2;
            case "COMPLETED" -> PROGRESS_COMPLETE;
            default -> 0;
        };
    }

    /**
     * Map GroupStatus to processing stage.
     */
    private String mapGroupStatusToStage(String status) {
        if (status == null) {
            return CaseActivity.Stage.IDLE;
        }

        return switch (status) {
            case "DRAFT", "PENDING_REVIEW", "MERGED" -> CaseActivity.Stage.IDLE;
            case "CLASSIFYING" -> CaseActivity.Stage.CLASSIFICATION;
            case "PROCESSING" -> CaseActivity.Stage.OCR_PROCESSING;
            case "COMPLETED" -> CaseActivity.Stage.COMPLETED;
            default -> CaseActivity.Stage.IDLE;
        };
    }

    /**
     * Reset a stuck group that has been processing for too long. This is called during
     * observer-driven timeout detection when an SSE client connects. The group is reset
     * to an appropriate state based on its current status:
     * <ul>
     * <li>CLASSIFYING → DRAFT (classification never completed, user can retry or manually
     * classify)</li>
     * <li>PROCESSING → MERGED (processing failed, user can retry from merged state)</li>
     * </ul>
     * @param group The stuck group to reset
     */
    private void resetStuckGroup(DocumentGroup group) {
        GroupStatus previousStatus = group.getStatus();
        String caseId = group.getLegalCase() != null ? group.getLegalCase().getId() : null;

        // Determine the appropriate reset state based on current status
        GroupStatus resetStatus = determineResetStatus(previousStatus);
        group.setStatus(resetStatus);
        groupRepository.save(group);

        // Record activity for UI notification (processing_timeout event)
        String errorMessage = String.format("Processing timeout after %d minutes (was %s, reset to %s)",
                groupProcessingTimeoutMinutes, previousStatus != null ? previousStatus.name() : "UNKNOWN",
                resetStatus.name());

        recordGroupProcessingFailed(caseId, group.getId(), group.getGroupName(), errorMessage);

        log.warn("Observer-driven reset: group {} '{}' from {} to {} (timeout after {} minutes)", group.getId(),
                group.getGroupName(), previousStatus, resetStatus, groupProcessingTimeoutMinutes);
    }

    /**
     * Determine the appropriate reset status for a stuck group.
     * <ul>
     * <li>CLASSIFYING → DRAFT: Classification never completed, go back to initial state
     * so user can retry classification or manually classify</li>
     * <li>PROCESSING → MERGED: Processing failed after merge, go back to merged state so
     * user can retry processing without losing the merged document</li>
     * </ul>
     * @param currentStatus The current stuck status
     * @return The appropriate status to reset to
     */
    private GroupStatus determineResetStatus(GroupStatus currentStatus) {
        if (currentStatus == null) {
            return GroupStatus.DRAFT;
        }

        return switch (currentStatus) {
            case CLASSIFYING -> GroupStatus.DRAFT; // Classification failed, retry from
                                                   // draft
            case PROCESSING -> GroupStatus.MERGED; // Processing failed, retry from merged
            default -> GroupStatus.DRAFT; // Fallback to draft
        };
    }

}
