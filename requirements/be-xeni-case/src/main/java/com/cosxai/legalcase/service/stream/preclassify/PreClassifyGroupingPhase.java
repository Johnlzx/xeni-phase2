package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.dto.CaseActivityDto;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.lock.DistributedLockService;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.DocumentPageService;
import com.cosxai.legalcase.service.PageGroupingService;
import com.cosxai.legalcase.service.PageOrderingService;
import com.cosxai.legalcase.service.ProcessingStatusStreamer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class PreClassifyGroupingPhase {

    private final PageGroupingService pageGroupingService;

    private final DocumentGroupService documentGroupService;

    private final DocumentPageService documentPageService;

    private final PageOrderingService pageOrderingService;

    private final DocumentPageRepository documentPageRepository;

    private final PageGroupMappingRepository pageGroupMappingRepository;

    private final ProcessingStatusStreamer processingStatusStreamer;

    private final DistributedLockService distributedLockService;

    private static final long LOCK_WAIT_TIME = 120;

    private static final long LOCK_LEASE_TIME = 180;

    public List<DocumentGroup> groupPages(PreClassifyWorkflowContext ctx, List<DocumentPage> pages,
            DocumentGroup initialGroup, DocumentGroup targetGroup) {
        // NOTE: Do NOT call clearClassifyingStatus here!
        // Pages should transition directly from CLASSIFYING to PENDING_IN after being
        // assigned to their final group.
        // Clearing to NONE first creates a race condition window where concurrent
        // workflows can see/overwrite NONE status.

        List<DocumentGroup> groups;
        if (targetGroup != null) {
            // Use case-level distributed lock to prevent deadlocks from concurrent
            // workflows
            // targeting different groups within the same case. Must match the lock scope
            // used
            // by PageGroupingService.groupClassifiedPages ("grouping:" + caseId).
            String lockKey = "grouping:" + ctx.getCaseId();
            try {
                groups = distributedLockService.executeWithLock(lockKey, LOCK_WAIT_TIME, LOCK_LEASE_TIME,
                        TimeUnit.SECONDS, () -> assignPagesToTargetGroup(pages, targetGroup));
            }
            catch (Exception e) {
                log.error("Failed to acquire lock for group {} or execute grouping: {}", targetGroup.getId(),
                        e.getMessage(), e);
                throw new RuntimeException("Failed to execute grouping with lock: " + e.getMessage(), e);
            }
        }
        else {
            groups = pageGroupingService.groupClassifiedPages(ctx.getCaseId(), pages);
            emitPagesGroupedEvent(ctx.getCaseId(), initialGroup, pages, groups);
        }

        // Case status update moved to PreClassifyTaskTracker for concurrent task tracking
        return groups;
    }

    /**
     * Assign pages to a specific target group with proper locking. This method handles
     * sorting, status updates, and page count updates atomically.
     * @param pages Pages to assign (from THIS workflow only)
     * @param targetGroup Target group to assign pages to
     * @return List containing the target group
     */
    private List<DocumentGroup> assignPagesToTargetGroup(List<DocumentPage> pages, DocumentGroup targetGroup) {
        log.info("Target group specified: {}. {} new pages already assigned during extraction.", targetGroup.getId(),
                pages.size());

        // Get ALL pages in the target group (existing + newly added) for intelligent
        // sorting via mapping table
        // This ensures proper chronological ordering for document types like bank
        // statements
        List<DocumentPage> allPagesInGroup = pageGroupMappingRepository.findPagesByGroupIdOrdered(targetGroup.getId());

        if (!allPagesInGroup.isEmpty()) {
            // Apply intelligent sorting to ALL pages in the group
            // Skip LLM ordering for UNCLASSIFIED category
            List<DocumentPage> sortedPages = pageOrderingService.orderPages(allPagesInGroup,
                    targetGroup.getEffectiveCategory());

            // Update order indices based on sorted result
            for (int i = 0; i < sortedPages.size(); i++) {
                DocumentPage page = sortedPages.get(i);
                page.setGroupOrderIndex(i);
            }
            documentPageRepository.saveAll(sortedPages);

            log.info("Sorted {} pages in target group {} using intelligent ordering", sortedPages.size(),
                    targetGroup.getId());
            // Sync new order to page_group_mappings so listGroups API reflects sorted
            // order
            documentPageService.syncMappingOrderIndices(sortedPages, targetGroup.getId());

        }

        // Update mapping move status for pages processed in this workflow.
        // UNCLASSIFIED target should complete as NONE, other groups as PENDING_IN.
        PageMoveStatus targetStatus = documentGroupService.isUnclassifiedGroup(targetGroup) ? PageMoveStatus.NONE
                : PageMoveStatus.PENDING_IN;
        documentPageService.updateMoveStatusForPages(pages, targetStatus);

        // Update group total pages count
        documentPageService.updateGroupTotalPages(targetGroup.getId());

        // Group status update moved to PreClassifyTaskTracker for concurrent task
        // tracking
        return List.of(targetGroup);
    }

    private void emitPagesGroupedEvent(String caseId, DocumentGroup sourceGroup, List<DocumentPage> pages,
            List<DocumentGroup> targetGroups) {
        Map<String, DocumentGroup> groupMap = targetGroups.stream()
            .collect(Collectors.toMap(DocumentGroup::getId, g -> g, (a, b) -> a));

        List<CaseActivityDto.PageMovement> movements = new ArrayList<>();
        for (DocumentPage page : pages) {
            String assignedGroupId = page.getEffectiveGroupId();
            if (assignedGroupId != null && !assignedGroupId.equals(sourceGroup.getId())) {
                DocumentGroup targetGroup = groupMap.get(assignedGroupId);
                if (targetGroup != null) {
                    movements.add(CaseActivityDto.PageMovement.builder()
                        .pageId(page.getId())
                        .sourceGroupId(sourceGroup.getId())
                        .sourceGroupName(sourceGroup.getGroupName())
                        .targetGroupId(targetGroup.getId())
                        .targetGroupName(targetGroup.getGroupName())
                        .detectedDocumentType(
                                page.getDetectedDocumentType() != null ? page.getDetectedDocumentType().name() : null)
                        .build());
                }
            }
        }

        if (!movements.isEmpty()) {
            processingStatusStreamer.broadcastPagesGrouped(caseId, movements);
            log.debug("Emitted pages_grouped event: {} pages moved from {} to other groups", movements.size(),
                    sourceGroup.getGroupName());
        }
    }

}
