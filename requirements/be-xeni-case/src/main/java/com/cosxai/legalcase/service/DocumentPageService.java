package com.cosxai.legalcase.service;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.lock.annotation.DistributedLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Service for managing document pages within groups.
 *
 * Provides operations for: - Reordering pages within a group - Moving documents (with all
 * their pages) between groups - Assigning pages to groups - Querying pages by document or
 * group
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentPageService {

    private static final int MAX_PAGES_PER_GROUP = DocumentGroupService.MAX_PAGES_PER_GROUP;

    private final DocumentPageRepository documentPageRepository;

    private final DocumentGroupRepository documentGroupRepository;

    private final PageGroupMappingRepository pageGroupMappingRepository;

    private final PageOrderingService pageOrderingService;

    private final StorageClient storageClient;

    /**
     * Reorder pages within a group (legacy method for backward compatibility).
     * @param groupId Target group ID
     * @param pageOrders List of page order updates (pageId -> newOrderIndex)
     */
    @Transactional
    public void reorderPagesInGroup(String groupId, List<PageOrderUpdate> pageOrders) {
        // Convert to unified format with explicit targetGroupId
        List<PageMoveUpdate> moveUpdates = pageOrders.stream()
            .map(po -> new PageMoveUpdate(po.pageId(), groupId, po.newOrderIndex()))
            .toList();
        reorderAndMovePages(moveUpdates);
    }

    /**
     * Unified method to reorder pages within groups and/or move pages across groups.
     * Supports drag-drop operations both within a single group and between groups.
     *
     * For cross-group moves, implements pending confirmation workflow: - Creates a
     * MOVED_OUT placeholder in source group - Creates a PENDING_IN copy in target group -
     * Pages can be reverted before group confirmation
     * @param pageMoveUpdates List of page move updates with target group and order
     */
    @Transactional
    public void reorderAndMovePages(List<PageMoveUpdate> pageMoveUpdates) {
        if (pageMoveUpdates == null || pageMoveUpdates.isEmpty()) {
            throw new IllegalArgumentException("Page move updates cannot be empty");
        }

        log.info("Processing {} page move/reorder operations", pageMoveUpdates.size());

        // Track affected groups for status transition and page count updates
        java.util.Set<String> affectedGroupIds = new java.util.HashSet<>();

        Map<String, List<PageMoveUpdate>> intraGroupUpdates = new java.util.HashMap<>();
        List<MoveContext> crossGroupUpdates = new ArrayList<>();

        for (PageMoveUpdate update : pageMoveUpdates) {
            if (update.pageId() == null) {
                throw new IllegalArgumentException("Mapping ID is required for reorder");
            }

            // pageId is now a mapping ID - resolve via explicit JPQL query
            // (cannot use inherited findById due to WorkspaceAware cast issue)
            PageGroupMapping mapping = pageGroupMappingRepository.findMappingById(update.pageId())
                .orElseThrow(() -> new IllegalArgumentException("Page group mapping not found: " + update.pageId()));
            DocumentPage page = mapping.getPage();

            // The mapping directly tells us the current group - no hack needed
            String effectiveCurrentGroupId = mapping.getGroupId();

            String targetGroupId = update.targetGroupId();
            if (targetGroupId == null) {
                if (effectiveCurrentGroupId == null) {
                    throw new IllegalArgumentException("Target group is required for unassigned pages");
                }
                targetGroupId = effectiveCurrentGroupId;
            }

            if (effectiveCurrentGroupId != null && effectiveCurrentGroupId.equals(targetGroupId)) {
                intraGroupUpdates.computeIfAbsent(effectiveCurrentGroupId, key -> new ArrayList<>())
                    .add(new PageMoveUpdate(update.pageId(), targetGroupId, update.newOrderIndex()));
            }
            else {
                crossGroupUpdates.add(new MoveContext(mapping, targetGroupId, update.newOrderIndex()));
            }
        }

        for (Map.Entry<String, List<PageMoveUpdate>> entry : intraGroupUpdates.entrySet()) {
            handleIntraGroupReorderBatch(entry.getKey(), entry.getValue(), affectedGroupIds);
        }

        if (!crossGroupUpdates.isEmpty()) {
            handleCrossGroupMoves(crossGroupUpdates, affectedGroupIds);
        }

        // Update page counts and recalculate status for all affected groups
        for (String groupId : affectedGroupIds) {
            updateGroupTotalPages(groupId);
            recalculateGroupStatus(groupId);
        }

        log.info("Successfully processed {} page operations affecting {} groups", pageMoveUpdates.size(),
                affectedGroupIds.size());
    }

    /**
     * Handle cross-group move with pending confirmation workflow. Uses mapping-level
     * tracking: creates PENDING mapping in target, keeps original mapping intact.
     *
     * New approach (no page duplication): - Find or verify source mapping for the page -
     * Create PENDING mapping in target group referencing source mapping - Source mapping
     * remains unchanged until confirm/revert
     *
     * Benefits: - No duplicate DocumentPage records - Same page can have multiple pending
     * moves - Clean revert (just delete pending mapping)
     */
    private MoveImpact handleCrossGroupMove(PageGroupMapping sourceMapping, DocumentGroup sourceGroup,
            DocumentGroup targetGroup, int newOrderIndex, int currentVisibleSize,
            java.util.Set<String> affectedGroupIds) {
        DocumentPage sourcePage = sourceMapping.getPage();
        String sourceGroupId = sourceGroup.getId();
        String targetGroupId = targetGroup.getId();

        // Block moves when either group is in PROCESSING status
        if (sourceGroup.getStatus() == DocumentGroup.GroupStatus.PROCESSING) {
            throw new IllegalStateException("Cannot move pages from group in PROCESSING status: " + sourceGroupId);
        }
        if (targetGroup.getStatus() == DocumentGroup.GroupStatus.PROCESSING) {
            throw new IllegalStateException("Cannot move pages to group in PROCESSING status: " + targetGroupId);
        }

        // Check if this source mapping already has a pending move to this target.
        // Only match PENDING_IN mappings that reference THIS source mapping — other
        // mappings for the same physical page (from append, prior moves) are unrelated.
        // Round-trip detection (MOVED_OUT in target) is already handled by
        // isRoundTripMove.
        var existingPending = pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(sourcePage.getId(), targetGroupId)
            .stream()
            .filter(m -> m.getMoveStatus() == PageMoveStatus.PENDING_IN)
            .filter(m -> m.getSourceMapping() != null && m.getSourceMapping().getId().equals(sourceMapping.getId()))
            .findFirst()
            .orElse(null);

        if (existingPending != null) {
            // Same source mapping already has a pending move to this target — update
            // order
            log.info("Source mapping {} already has PENDING_IN in target group {}, updating order index",
                    sourceMapping.getId(), targetGroupId);
            existingPending.setOrderIndex(newOrderIndex);
            pageGroupMappingRepository.save(existingPending);
            affectedGroupIds.add(targetGroupId);
            return MoveImpact.none();
        }

        ensureGroupPageCapacity(targetGroup, currentVisibleSize, 1, "move pages");

        // Source mapping is already resolved from the mapping ID - use it directly
        Integer originalOrderIndex = sourceMapping.getOrderIndex();

        // Mark source mapping as MOVED_OUT (page moved to another group)
        sourceMapping.setMoveStatus(PageMoveStatus.MOVED_OUT);
        pageGroupMappingRepository.save(sourceMapping);

        // Shift existing mappings in target group to make room for insertion
        int shifted = pageGroupMappingRepository.shiftOrderIndicesUp(targetGroupId, newOrderIndex);
        if (shifted > 0) {
            log.debug("Shifted {} mappings in group {} to make room at index {}", shifted, targetGroupId,
                    newOrderIndex);
        }

        // Create PENDING mapping in target group
        // This does NOT create a new DocumentPage - the same page is referenced
        PageGroupMapping pendingMapping = PageGroupMapping.builder()
            .page(sourcePage)
            .group(targetGroup)
            .orderIndex(newOrderIndex)
            .isPrimary(Boolean.FALSE) // Will become primary on confirm
            .workspaceId(targetGroup.getWorkspaceId())
            .moveStatus(PageMoveStatus.PENDING_IN)
            .previousOrderIndex(originalOrderIndex)
            .sourceMapping(sourceMapping)
            .build();

        pageGroupMappingRepository.save(pendingMapping);

        // Track affected groups
        affectedGroupIds.add(sourceGroupId);
        affectedGroupIds.add(targetGroupId);

        log.debug("Cross-group move: created PENDING mapping for page {} from group {} to group {} at index {}",
                sourcePage.getId(), sourceGroupId, targetGroupId, newOrderIndex);
        return MoveImpact.added();
    }

    private void handleCrossGroupMoves(List<MoveContext> moveContexts, java.util.Set<String> affectedGroupIds) {
        Map<String, List<MoveContext>> movesByTarget = moveContexts.stream()
            .collect(Collectors.groupingBy(MoveContext::targetGroupId));

        for (Map.Entry<String, List<MoveContext>> entry : movesByTarget.entrySet()) {
            String targetGroupId = entry.getKey();
            DocumentGroup targetGroup = documentGroupRepository.findById(targetGroupId)
                .orElseThrow(() -> new IllegalArgumentException("Target group not found: " + targetGroupId));

            List<MoveContext> moves = entry.getValue()
                .stream()
                .sorted(java.util.Comparator.comparingInt(MoveContext::newOrderIndex)
                    .thenComparing(ctx -> ctx.page().getId()))
                .toList();

            // Use mapping-based count for proper ManyToMany support
            int currentSize = (int) pageGroupMappingRepository.countByGroup_Id(targetGroupId);
            int currentVisibleSize = (int) pageGroupMappingRepository.countVisibleByGroupId(targetGroupId);

            for (MoveContext move : moves) {
                int newOrderIndex = move.newOrderIndex();
                if (newOrderIndex < 0 || newOrderIndex > currentSize) {
                    throw new IllegalArgumentException("Invalid order index " + newOrderIndex + " for target group "
                            + targetGroupId + " (size " + currentSize + ")");
                }

                PageGroupMapping sourceMapping = move.sourceMapping();
                DocumentPage page = move.page();
                String sourceGroupId = move.sourceGroupId();
                MoveImpact impact;

                if (sourceGroupId == null) {
                    validateSameCaseForUnassigned(page, targetGroup);
                    impact = handleUnassignedMove(page, targetGroup, newOrderIndex, currentVisibleSize,
                            affectedGroupIds);
                }
                else {
                    DocumentGroup sourceGroup = documentGroupRepository.findById(sourceGroupId)
                        .orElseThrow(() -> new IllegalArgumentException("Source group not found: " + sourceGroupId));
                    validateSameCase(sourceGroup, targetGroup);

                    // Round-trip: source mapping is PENDING and points back to target
                    boolean isRoundTrip = isRoundTripMove(sourceMapping, targetGroupId);

                    if (isRoundTrip) {
                        impact = handleRoundTripMove(sourceMapping, currentVisibleSize, affectedGroupIds);
                    }
                    else {
                        impact = handleCrossGroupMove(sourceMapping, sourceGroup, targetGroup, newOrderIndex,
                                currentVisibleSize, affectedGroupIds);
                    }
                }

                if (impact.addedMapping()) {
                    currentSize += 1;
                }
                if (impact.addedVisiblePage()) {
                    currentVisibleSize += 1;
                }
            }
        }
    }

    private MoveImpact handleUnassignedMove(DocumentPage page, DocumentGroup targetGroup, int newOrderIndex,
            int currentVisibleSize, java.util.Set<String> affectedGroupIds) {
        if (targetGroup.getStatus() == DocumentGroup.GroupStatus.PROCESSING) {
            throw new IllegalStateException("Cannot move pages to group in PROCESSING status: " + targetGroup.getId());
        }

        // Shift existing mappings to make room at the target index
        int shifted = pageGroupMappingRepository.shiftOrderIndicesUp(targetGroup.getId(), newOrderIndex);
        if (shifted > 0) {
            log.debug("Shifted {} mappings in group {} to make room at index {}", shifted, targetGroup.getId(),
                    newOrderIndex);
        }

        // Keep legacy FK/order fields aligned while move status is managed by mapping.
        page.setAssignedGroup(targetGroup);
        page.setGroupOrderIndex(newOrderIndex);
        documentPageRepository.save(page);

        boolean hasExistingTargetMapping = !pageGroupMappingRepository
            .findAllByPage_IdAndGroup_Id(page.getId(), targetGroup.getId())
            .isEmpty();
        if (!hasExistingTargetMapping) {
            ensureGroupPageCapacity(targetGroup, currentVisibleSize, 1, "move pages");
        }

        // Create mapping as source of truth
        createPrimaryMapping(page, targetGroup, newOrderIndex);

        affectedGroupIds.add(targetGroup.getId());
        return hasExistingTargetMapping ? MoveImpact.none() : MoveImpact.added();
    }

    /**
     * Handle round-trip move: a PENDING mapping is moved back to its original group. The
     * pending mapping IS the source mapping resolved from the mapping ID. We simply
     * delete it and restore the original MOVED_OUT mapping.
     */
    private MoveImpact handleRoundTripMove(PageGroupMapping pendingMapping, int currentVisibleSize,
            java.util.Set<String> affectedGroupIds) {
        String currentGroupId = pendingMapping.getGroupId();
        String originalGroupId = pendingMapping.getSourceMapping() != null
                ? pendingMapping.getSourceMapping().getGroupId() : null;

        log.info("Round-trip detected: page {} returning from group {} to original group {}",
                pendingMapping.getPage().getId(), currentGroupId, originalGroupId);

        // Restore source mapping status from MOVED_OUT to NONE
        PageGroupMapping sourceMappingToRestore = pendingMapping.getSourceMapping();
        boolean restoredVisiblePage = false;
        if (sourceMappingToRestore != null) {
            if (sourceMappingToRestore.getMoveStatus() == PageMoveStatus.MOVED_OUT && originalGroupId != null) {
                ensureGroupPageCapacity(sourceMappingToRestore.getGroup(), currentVisibleSize, 1, "move pages");
                restoredVisiblePage = true;
            }
            sourceMappingToRestore.setMoveStatus(PageMoveStatus.NONE);
            pageGroupMappingRepository.save(sourceMappingToRestore);

            // Keep legacy FK/order fields aligned with restored source mapping.
            DocumentPage sourcePage = sourceMappingToRestore.getPage();
            if (sourcePage != null) {
                sourcePage.setAssignedGroup(sourceMappingToRestore.getGroup());
                sourcePage.setGroupOrderIndex(sourceMappingToRestore.getOrderIndex());
                documentPageRepository.save(sourcePage);
            }
        }

        // Delete the pending mapping
        pageGroupMappingRepository.delete(pendingMapping);

        // Compact order indices in current group to remove gap
        pageGroupMappingRepository.compactOrderIndices(currentGroupId);

        // Track affected groups for status recalculation
        if (originalGroupId != null) {
            affectedGroupIds.add(originalGroupId);
        }
        affectedGroupIds.add(currentGroupId);

        log.info("Successfully handled round-trip move: deleted pending mapping, page remains in original group");
        return restoredVisiblePage ? MoveImpact.visibleOnly() : MoveImpact.none();
    }

    private void ensureGroupPageCapacity(DocumentGroup group, int currentVisibleSize, int pagesToAdd,
            String operationName) {
        if (group == null || isUnclassifiedGroup(group)) {
            return;
        }
        String groupId = group.getId();
        int total = currentVisibleSize + pagesToAdd;
        if (total > MAX_PAGES_PER_GROUP) {
            throw new IllegalStateException("Let's keep it under " + MAX_PAGES_PER_GROUP
                    + ". The current selection exceeds our single-merge capacity.");
        }
    }

    /**
     * Handle intra-group reorder with final-position semantics and snapshot-based
     * round-trip detection.
     *
     * Example: a(0), b(1), c(2), d(3) with (b, 2) means b ends up at position 2: -
     * Result: a(0), c(1), b(2), d(3) → a, c, b, d
     *
     * Snapshot-based round-trip detection: - On first reorder of MERGED/COMPLETED group:
     * capture originalPageOrder snapshot - After each reorder: compare current order with
     * snapshot - If orders match (round-trip): clear snapshot and restore status
     *
     * This approach is simpler and handles index gaps naturally by comparing ordered
     * lists of page IDs instead of tracking individual page positions.
     *
     * IMPORTANT: Uses mapping table (not FK) to get accurate page list, especially when
     * pending mappings exist from cross-group moves.
     */
    private void handleIntraGroupReorderBatch(String groupId, List<PageMoveUpdate> updates,
            java.util.Set<String> affectedGroupIds) {
        // Use mapping-based query to get accurate page list (handles pending mappings
        // correctly)
        List<PageGroupMapping> mappings = pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(groupId);
        if (mappings.isEmpty()) {
            throw new IllegalArgumentException("No pages found for group: " + groupId);
        }

        // Extract pages from mappings, maintaining order
        List<DocumentPage> pages = mappings.stream().map(PageGroupMapping::getPage).toList();

        int groupSize = pages.size();

        // Build mapping lookup by mapping ID (pageId in updates is now a mapping ID)
        java.util.Map<String, PageGroupMapping> mappingsById = mappings.stream()
            .collect(java.util.stream.Collectors.toMap(PageGroupMapping::getId, m -> m));

        // Also build a page lookup by mapping ID for reorder logic
        java.util.Map<String, DocumentPage> pagesByMappingId = mappings.stream()
            .collect(java.util.stream.Collectors.toMap(PageGroupMapping::getId, PageGroupMapping::getPage));

        java.util.Set<String> seenMappingIds = new java.util.HashSet<>();
        for (PageMoveUpdate update : updates) {
            if (!seenMappingIds.add(update.pageId())) {
                throw new IllegalArgumentException("Duplicate page update for mapping: " + update.pageId());
            }
            if (!mappingsById.containsKey(update.pageId())) {
                throw new IllegalArgumentException("Mapping " + update.pageId() + " is not in group " + groupId);
            }
            int targetIndex = update.newOrderIndex();
            if (targetIndex < 0 || targetIndex > groupSize) {
                throw new IllegalArgumentException(
                        "Invalid order index " + targetIndex + " for group " + groupId + " (size " + groupSize + ")");
            }
        }

        // Build original page order list (before reordering) - this is the PRE-reorder
        // state. Uses physical page IDs for snapshot comparison.
        List<String> preReorderPageOrder = pages.stream().map(DocumentPage::getId).toList();

        // Apply reorder: remove mappings being moved, then insert at new positions.
        // Work with mappings as the unit of reorder.
        List<PageGroupMapping> orderedMappings = new ArrayList<>(mappings);
        orderedMappings.removeIf(m -> seenMappingIds.contains(m.getId()));

        List<PageMoveUpdate> sortedUpdates = updates.stream()
            .sorted(java.util.Comparator.comparingInt(PageMoveUpdate::newOrderIndex)
                .thenComparing(PageMoveUpdate::pageId))
            .toList();

        for (PageMoveUpdate update : sortedUpdates) {
            PageGroupMapping m = mappingsById.get(update.pageId());
            int insertIndex = Math.min(update.newOrderIndex(), orderedMappings.size());
            orderedMappings.add(insertIndex, m);
        }

        // Build new page order list (after reordering) - this is the POST-reorder state
        List<String> postReorderPageOrder = orderedMappings.stream().map(m -> m.getPage().getId()).toList();

        // Check if order actually changed
        boolean orderChanged = !preReorderPageOrder.equals(postReorderPageOrder);
        if (!orderChanged) {
            log.debug("No actual order change for group {}, skipping update", groupId);
            return;
        }

        // Update page indices and collect mappings to update
        List<DocumentPage> updatedPages = new ArrayList<>();
        List<PageGroupMapping> updatedMappings = new ArrayList<>();

        for (int i = 0; i < orderedMappings.size(); i++) {
            PageGroupMapping mapping = orderedMappings.get(i);
            DocumentPage page = mapping.getPage();
            int currentDbIndex = page.getGroupOrderIndex() != null ? page.getGroupOrderIndex() : -1;
            if (currentDbIndex != i) {
                page.setGroupOrderIndex(i);
                updatedPages.add(page);
            }

            // Batch collect mapping updates (avoid N+1)
            if (!Objects.equals(mapping.getOrderIndex(), i)) {
                mapping.setOrderIndex(i);
                updatedMappings.add(mapping);
            }
        }

        // Batch save pages and mappings
        if (!updatedPages.isEmpty()) {
            documentPageRepository.saveAll(updatedPages);
        }
        if (!updatedMappings.isEmpty()) {
            pageGroupMappingRepository.saveAll(updatedMappings);
        }

        // Handle group status transitions using snapshot-based round-trip detection
        // Pass BOTH pre-reorder and post-reorder page orders for proper snapshot
        // management
        DocumentGroup group = documentGroupRepository.findById(groupId).orElse(null);
        if (group != null && !isUnclassifiedGroup(group)) {
            handleSnapshotBasedStatusTransition(group, preReorderPageOrder, postReorderPageOrder);
        }

        affectedGroupIds.add(groupId);
    }

    /**
     * Handle group status transitions using snapshot-based round-trip detection.
     *
     * Algorithm: 1. If originalPageOrder is null and group needs tracking
     * (MERGED/COMPLETED, or PENDING_REVIEW with previousStatus being MERGED/COMPLETED): -
     * Capture PRE-reorder order as snapshot (the order BEFORE this change) - Set
     * hasOrderChange=true, transition to PENDING_REVIEW if not already 2. If
     * originalPageOrder exists: - First check if page sets match (same IDs, possibly
     * different order) - If sets don't match (pages added/removed), invalidate snapshot
     * but keep hasOrderChange - If sets match, compare order for round-trip detection -
     * If order matches (round-trip): clear snapshot, restore previous status 3. Backward
     * compatibility: If originalPageOrder is null but hasOrderChange is true, this is
     * existing data - we cannot reconstruct the original order
     * @param group The document group being reordered
     * @param preReorderPageOrder Page order BEFORE this reorder (for snapshot capture)
     * @param postReorderPageOrder Page order AFTER this reorder (for round-trip
     * comparison)
     */
    private void handleSnapshotBasedStatusTransition(DocumentGroup group, List<String> preReorderPageOrder,
            List<String> postReorderPageOrder) {
        String groupId = group.getId();
        List<String> originalPageOrder = group.getOriginalPageOrder();
        boolean needsSave = false;

        if (originalPageOrder == null) {
            // Check if this group needs order change tracking
            // Case 1: MERGED/COMPLETED - first reorder, need to capture and transition
            // Case 2: PENDING_REVIEW with previousStatus=MERGED/COMPLETED - already
            // transitioned
            // due to other reasons (e.g., cross-group move), but still need to capture
            // snapshot
            boolean shouldCaptureSnapshot = false;
            boolean shouldTransitionStatus = false;

            if (group.getStatus() == DocumentGroup.GroupStatus.MERGED
                    || group.getStatus() == DocumentGroup.GroupStatus.COMPLETED) {
                shouldCaptureSnapshot = true;
                shouldTransitionStatus = true;
            }
            else if (group.getStatus() == DocumentGroup.GroupStatus.PENDING_REVIEW
                    && (group.getPreviousStatus() == DocumentGroup.GroupStatus.MERGED
                            || group.getPreviousStatus() == DocumentGroup.GroupStatus.COMPLETED)) {
                // Already in PENDING_REVIEW due to other pending changes (e.g.,
                // cross-group move)
                // Still need to capture snapshot for intra-group reorder tracking
                shouldCaptureSnapshot = true;
                shouldTransitionStatus = false; // Already in PENDING_REVIEW
            }

            if (shouldCaptureSnapshot) {
                group.setOriginalPageOrder(new ArrayList<>(preReorderPageOrder));
                group.setHasOrderChange(true);
                if (shouldTransitionStatus) {
                    group.setPreviousStatus(group.getStatus());
                    group.setStatus(DocumentGroup.GroupStatus.PENDING_REVIEW);
                }
                needsSave = true;
                log.info("Group {} first reorder: captured snapshot with {} pages{}", groupId,
                        preReorderPageOrder.size(),
                        shouldTransitionStatus ? ", transitioning to PENDING_REVIEW" : " (already PENDING_REVIEW)");
            }
            else if (Boolean.TRUE.equals(group.getHasOrderChange())) {
                // Backward compatibility: hasOrderChange=true but no snapshot
                // This can happen with existing data migrated from old system
                // We cannot reconstruct the original order, so just leave it as is
                log.info("Group {} backward compatibility: hasOrderChange=true but no snapshot, skipping", groupId);
            }
        }
        else {
            // Snapshot exists: first check if page sets match
            java.util.Set<String> originalSet = new java.util.HashSet<>(originalPageOrder);
            java.util.Set<String> currentSet = new java.util.HashSet<>(postReorderPageOrder);

            if (!originalSet.equals(currentSet)) {
                // Page sets don't match - pages have been added or removed since snapshot
                // Invalidate snapshot but keep hasOrderChange=true (still has pending
                // changes)
                log.info("Group {} snapshot invalidated: page set changed (original={}, current={})", groupId,
                        originalSet.size(), currentSet.size());
                group.setOriginalPageOrder(null);
                // Keep hasOrderChange=true - there are still changes that need merge
                needsSave = true;
            }
            else if (originalPageOrder.equals(postReorderPageOrder)) {
                // Round-trip detected: pages returned to original order
                log.info("Group {} round-trip detected: order matches snapshot, restoring status", groupId);
                group.setOriginalPageOrder(null);
                group.setHasOrderChange(false);
                // Restore previous status directly here
                if (group.getPreviousStatus() != null) {
                    group.setStatus(group.getPreviousStatus());
                    group.setPreviousStatus(null);
                }
                needsSave = true;
            }
            else {
                log.debug("Group {} order changed but not round-trip (snapshot={}, new={})", groupId, originalPageOrder,
                        postReorderPageOrder);
            }
        }

        if (needsSave) {
            documentGroupRepository.save(group);
        }
    }

    private void validateSameCase(DocumentGroup sourceGroup, DocumentGroup targetGroup) {
        String sourceCaseId = sourceGroup.getLegalCase() != null ? sourceGroup.getLegalCase().getId() : null;
        String targetCaseId = targetGroup.getLegalCase() != null ? targetGroup.getLegalCase().getId() : null;
        if (sourceCaseId == null || !sourceCaseId.equals(targetCaseId)) {
            throw new IllegalArgumentException("Page move across different cases is not allowed");
        }
    }

    /**
     * Check if a move is a round-trip using the resolved source mapping. A round-trip
     * occurs when: 1. The source mapping has PENDING status 2. The target group is where
     * the source mapping originated from (via sourceMapping reference)
     */
    private boolean isRoundTripMove(PageGroupMapping sourceMapping, String targetGroupId) {
        if (!sourceMapping.isPending() || sourceMapping.getSourceMapping() == null) {
            return false;
        }
        // The source mapping's sourceMapping points to the original group
        String originalGroupId = sourceMapping.getSourceMapping().getGroupId();
        return targetGroupId.equals(originalGroupId);
    }

    private void validateSameCaseForUnassigned(DocumentPage page, DocumentGroup targetGroup) {
        String pageCaseId = page.getSourceDocument() != null && page.getSourceDocument().getLegalCase() != null
                ? page.getSourceDocument().getLegalCase().getId() : null;
        String targetCaseId = targetGroup.getLegalCase() != null ? targetGroup.getLegalCase().getId() : null;
        if (pageCaseId == null || targetCaseId == null || !pageCaseId.equals(targetCaseId)) {
            throw new IllegalArgumentException("Page move across different cases is not allowed");
        }
    }

    /**
     * Check if a group is an Unclassified container. Unclassified groups must always
     * remain in DRAFT status.
     * @param group DocumentGroup to check
     * @return true if the group is unclassified
     */
    private boolean isUnclassifiedGroup(DocumentGroup group) {
        if (group == null) {
            return false;
        }
        // Check category first (primary approach)
        if (group.getSuggestedCategory() == DocumentType.DocumentCategory.UNCLASSIFIED) {
            return true;
        }
        // Fallback for legacy data with isUnclassified flag
        return Boolean.TRUE.equals(group.getIsUnclassified());
    }

    /**
     * Determine the effective current group for a page based on mapping table. The FK
     * (page.assignedGroup) can be stale after cross-group moves because we use
     * mapping-based tracking during pending confirmation workflow.
     *
     * Logic: - If page has a PENDING_IN mapping in any group, that's where it effectively
     * is - Otherwise, fall back to the FK-based group ID
     * @param pageId The page ID to check
     * @param fkGroupId The FK-based group ID (may be stale)
     * @return The effective current group ID
     */
    /**
     * Recalculate and update group status based on mapping move states and order changes.
     *
     * Logic: - If any mapping has PENDING status (cross-group moves), group needs review
     * → PENDING_REVIEW - If any pending mappings originated FROM this group, it also
     * needs review - If hasOrderChange is true (intra-group reorder), group needs
     * re-merge → PENDING_REVIEW - If all pending changes are reverted AND hasOrderChange
     * is false, restore previousStatus
     *
     * This provides automatic status management based on actual mapping states.
     * @param groupId The group ID to recalculate status for
     */
    @Transactional
    public void recalculateGroupStatus(String groupId) {
        DocumentGroup group = documentGroupRepository.findById(groupId).orElse(null);
        if (group == null) {
            return;
        }

        // UNCLASSIFIED groups must always remain in DRAFT status - skip status
        // transitions
        if (isUnclassifiedGroup(group)) {
            log.debug("Skipping status recalculation for UNCLASSIFIED group {} - must remain DRAFT", groupId);
            return;
        }

        // Check if any mapping has PENDING status (pages moved INTO this group)
        boolean hasPendingMappingsIn = pageGroupMappingRepository.countPendingByGroupId(groupId) > 0;

        // Check if any pending mappings originated FROM this group (pages moved OUT)
        boolean hasPendingMappingsOut = pageGroupMappingRepository.countPendingMappingsFromSourceGroup(groupId) > 0;

        // Combined check for mapping-level pending status
        boolean hasPendingMappings = hasPendingMappingsIn || hasPendingMappingsOut;

        // Check if group has order changes (intra-group reorder)
        boolean hasOrderChange = Boolean.TRUE.equals(group.getHasOrderChange());

        // Combined check: any pending changes (cross-group or intra-group)
        boolean hasPendingChanges = hasPendingMappings || hasOrderChange;

        DocumentGroup.GroupStatus currentStatus = group.getStatus();

        if (hasPendingChanges) {
            // Has pending changes - should be PENDING_REVIEW
            if (currentStatus == DocumentGroup.GroupStatus.MERGED
                    || currentStatus == DocumentGroup.GroupStatus.COMPLETED) {
                log.info(
                        "Group {} has pending changes (mappings={}, order={}), transitioning from {} to PENDING_REVIEW",
                        groupId, hasPendingMappings, hasOrderChange, currentStatus);
                // Save the previous status for potential round-trip restoration
                group.setPreviousStatus(currentStatus);
                group.setStatus(DocumentGroup.GroupStatus.PENDING_REVIEW);
                documentGroupRepository.save(group);
            }
            else if (currentStatus == DocumentGroup.GroupStatus.DRAFT) {
                // DRAFT groups with pending mappings should also transition to
                // PENDING_REVIEW
                // This ensures user-created groups show proper status after pages are
                // moved in
                log.info(
                        "Group {} (DRAFT) has pending changes (mappings={}, order={}), transitioning to PENDING_REVIEW",
                        groupId, hasPendingMappings, hasOrderChange);
                // Only MERGED/COMPLETED should be restorable via previousStatus.
                // Clear stale/legacy values to avoid restoring to DRAFT later.
                group.setPreviousStatus(null);
                group.setStatus(DocumentGroup.GroupStatus.PENDING_REVIEW);
                documentGroupRepository.save(group);
            }
        }
        else {
            // No pending changes - check if we should restore previous status (round-trip
            // scenario)
            if (currentStatus == DocumentGroup.GroupStatus.PENDING_REVIEW && group.getPreviousStatus() != null) {
                if (isRestorablePreviousStatus(group.getPreviousStatus())) {
                    restorePreviousStatus(group, groupId);
                }
                else {
                    log.warn(
                            "Group {} has non-restorable previousStatus={} while in PENDING_REVIEW, clearing previousStatus",
                            groupId, group.getPreviousStatus());
                    group.setPreviousStatus(null);
                    documentGroupRepository.save(group);
                }
            }
            else if (currentStatus == DocumentGroup.GroupStatus.PENDING_REVIEW && group.getPreviousStatus() == null
                    && group.isMerged()) {
                log.info("Group {} has no pending changes and merged document, restoring status to MERGED", groupId);
                group.setStatus(DocumentGroup.GroupStatus.MERGED);
                documentGroupRepository.save(group);
            }
            else {
                log.debug("Group {} has no pending changes, current status: {}", groupId, currentStatus);
            }
        }
    }

    private boolean isRestorablePreviousStatus(DocumentGroup.GroupStatus previousStatus) {
        return previousStatus == DocumentGroup.GroupStatus.MERGED
                || previousStatus == DocumentGroup.GroupStatus.COMPLETED;
    }

    private void restorePreviousStatus(DocumentGroup group, String groupId) {
        DocumentGroup.GroupStatus previousStatus = group.getPreviousStatus();
        log.info("Group {} has no pending changes, restoring status from PENDING_REVIEW to {}", groupId,
                previousStatus);
        group.setStatus(previousStatus);
        group.setPreviousStatus(null);
        documentGroupRepository.save(group);
    }

    /**
     * Assign pages to a group (used during initial classification). This method handles
     * mapping-level move status transitions consistently with manual drag-drop
     * operations: UNCLASSIFIED targets are finalized as NONE; other targets are marked
     * PENDING_IN. DRAFT groups transition to PENDING_REVIEW when pages are assigned, and
     * page counts are updated.
     * @param pages List of pages to assign
     * @param targetGroup Target group
     */
    @DistributedLock(key = "'assign-pages:' + #targetGroup.id", waitTime = 300, leaseTime = 300)
    @Transactional
    public void assignPagesToGroup(List<DocumentPage> pages, DocumentGroup targetGroup) {
        if (pages == null || pages.isEmpty()) {
            return;
        }

        log.info("Assigning {} pages to group: {}", pages.size(), targetGroup.getId());

        // Get existing visible pages in the group using mapping table.
        List<DocumentPage> existingPages = pageGroupMappingRepository
            .findVisibleMappingsByGroupIdOrdered(targetGroup.getId())
            .stream()
            .map(PageGroupMapping::getPage)
            .toList();

        // Build set of existing page IDs for efficient lookup
        Set<String> existingPageIds = existingPages.stream().map(DocumentPage::getId).collect(Collectors.toSet());

        // Filter out pages that are already in the target group (prevent duplicates)
        List<DocumentPage> newPages = pages.stream().filter(page -> !existingPageIds.contains(page.getId())).toList();

        // For UNCLASSIFIED groups, classify completion should be NONE.
        // For other groups, pages should stay pending confirmation.
        PageMoveStatus targetMoveStatus = isUnclassifiedGroup(targetGroup) ? PageMoveStatus.NONE
                : PageMoveStatus.PENDING_IN;

        // Handle pages already in the target group: only transition mappings that are
        // still CLASSIFYING.
        List<String> existingPageIdsInRequest = pages.stream()
            .map(DocumentPage::getId)
            .filter(existingPageIds::contains)
            .toList();
        if (!existingPageIdsInRequest.isEmpty()) {
            int updatedExisting = pageGroupMappingRepository.updateMoveStatusByGroupIdAndPageIdsWithOldStatus(
                    targetGroup.getId(), existingPageIdsInRequest, PageMoveStatus.CLASSIFYING, targetMoveStatus);
            if (updatedExisting > 0) {
                log.info("Updated {} existing mappings in group {} from CLASSIFYING to {}", updatedExisting,
                        targetGroup.getId(), targetMoveStatus);
            }
        }

        if (newPages.isEmpty()) {
            // Still update page counts even if no new pages
            updateGroupTotalPages(targetGroup.getId());
            log.info("All {} pages are already in group {}, skipping assignment", pages.size(), targetGroup.getId());
            return;
        }

        if (newPages.size() < pages.size()) {
            log.info("Filtered {} duplicate pages, assigning {} new pages to group {}", pages.size() - newPages.size(),
                    newPages.size(), targetGroup.getId());
        }

        // Track source groups that need totalPages update (pages moving from other
        // groups)
        Set<String> sourceGroupIds = newPages.stream()
            .map(DocumentPage::getAssignedGroupId)
            .filter(Objects::nonNull)
            .filter(id -> !id.equals(targetGroup.getId()))
            .collect(Collectors.toSet());

        // Assign new pages to the group first (so they have the group reference)
        for (DocumentPage page : newPages) {
            page.setAssignedGroup(targetGroup);
        }

        // Combine existing and new pages for sorting
        List<DocumentPage> allPages = new ArrayList<>(existingPages.size() + newPages.size());
        allPages.addAll(existingPages);
        allPages.addAll(newPages);

        // Apply intelligent sorting for ALL pages in the group (e.g., bank statements,
        // utility bills)
        // Skip LLM ordering for UNCLASSIFIED category
        List<DocumentPage> sortedPages = pageOrderingService.orderPages(allPages, targetGroup.getEffectiveCategory());

        // Re-assign order indices to all pages (batch update for performance)
        for (int i = 0; i < sortedPages.size(); i++) {
            sortedPages.get(i).setGroupOrderIndex(i);
        }
        documentPageRepository.saveAll(sortedPages); // Batch save instead of individual
                                                     // saves

        // === DUAL-WRITE: Create/update PageGroupMapping records ===
        // This maintains both the legacy FK and the new mapping table during migration
        syncPageGroupMappings(sortedPages, targetGroup, targetMoveStatus);

        // Update total pages count for target group
        updateGroupTotalPages(targetGroup.getId());

        // Update total pages count for source groups (pages were moved out)
        // This is critical to prevent stale totalPages count in source groups like
        // UNCLASSIFIED
        for (String sourceGroupId : sourceGroupIds) {
            updateGroupTotalPages(sourceGroupId);
            log.debug("Updated totalPages for source group {} after pages moved to {}", sourceGroupId,
                    targetGroup.getId());
        }

        // Transition DRAFT, MERGED, or COMPLETED groups to PENDING_REVIEW when pages are
        // assigned
        // This is equivalent to manual drag-drop status management
        // Exception: UNCLASSIFIED groups must always remain in DRAFT status
        DocumentGroup.GroupStatus currentStatus = targetGroup.getStatus();
        if ((currentStatus == DocumentGroup.GroupStatus.DRAFT || currentStatus == DocumentGroup.GroupStatus.MERGED
                || currentStatus == DocumentGroup.GroupStatus.COMPLETED) && !isUnclassifiedGroup(targetGroup)) {
            log.info("Group {} ({}) has pages assigned, transitioning to PENDING_REVIEW", targetGroup.getId(),
                    currentStatus);
            if (currentStatus == DocumentGroup.GroupStatus.MERGED
                    || currentStatus == DocumentGroup.GroupStatus.COMPLETED) {
                targetGroup.setPreviousStatus(currentStatus);
            }
            else {
                targetGroup.setPreviousStatus(null);
            }
            targetGroup.setStatus(DocumentGroup.GroupStatus.PENDING_REVIEW);
            documentGroupRepository.save(targetGroup);
        }

        log.info("Successfully assigned {} pages to group: {} (moved from {} source groups)", newPages.size(),
                targetGroup.getId(), sourceGroupIds.size());
    }

    /**
     * Get all pages in a group ordered by groupOrderIndex.
     * @param groupId Group ID
     * @return Ordered list of pages
     */
    @Transactional(readOnly = true)
    public List<DocumentPage> getPagesInGroup(String groupId) {
        return pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(groupId)
            .stream()
            .map(PageGroupMapping::getPage)
            .toList();
    }

    /**
     * Get all pages for a source document.
     * @param documentId Document ID
     * @return List of pages ordered by page index
     */
    @Transactional(readOnly = true)
    public List<DocumentPage> getPagesByDocument(String documentId) {
        return documentPageRepository.findBySourceDocumentId(documentId);
    }

    /**
     * Get all pages for a source document with source document loaded.
     * @param documentId Document ID
     * @return List of pages with source document, ordered by page index
     */
    @Transactional(readOnly = true)
    public List<DocumentPage> getPagesByDocumentWithSourceDocument(String documentId) {
        return documentPageRepository.findBySourceDocumentIdWithSourceDocument(documentId);
    }

    /**
     * Update the total pages count on a group. Counts only visible pages (excludes
     * MOVED_OUT placeholders).
     * @param groupId Group ID
     */
    @Transactional
    public void updateGroupTotalPages(String groupId) {
        // Count only visible mappings (NONE and PENDING_IN, not MOVED_OUT)
        long pageCount = pageGroupMappingRepository.countVisibleByGroupId(groupId);
        DocumentGroup group = documentGroupRepository.findById(groupId).orElse(null);
        if (group != null) {
            group.setTotalPages((int) pageCount);
            documentGroupRepository.save(group);
        }
    }

    /**
     * Delete all pages for a document, including storage cleanup.
     * @param documentId Document ID
     * @return Number of pages deleted
     */
    @Transactional
    public int deletePagesByDocument(String documentId) {
        log.info("Deleting all pages for document: {}", documentId);

        // First, collect storage IDs before deletion
        List<DocumentPage> pages = documentPageRepository.findBySourceDocumentId(documentId);
        List<String> storageIds = collectStorageIds(pages);

        // Delete from database
        int deleted = documentPageRepository.deleteBySourceDocumentId(documentId);

        // Cleanup storage (async, non-blocking)
        if (!storageIds.isEmpty()) {
            cleanupStorage(storageIds);
        }

        log.info("Deleted {} pages for document: {}", deleted, documentId);
        return deleted;
    }

    /**
     * Collect all storage IDs (storageId + thumbnailStorageId) from pages.
     */
    private List<String> collectStorageIds(List<DocumentPage> pages) {
        return pages.stream().flatMap(page -> {
            List<String> ids = new ArrayList<>();
            if (page.getStorageId() != null) {
                ids.add(page.getStorageId());
            }
            if (page.getThumbnailStorageId() != null) {
                ids.add(page.getThumbnailStorageId());
            }
            return ids.stream();
        }).filter(Objects::nonNull).distinct().toList();
    }

    /**
     * Cleanup storage files asynchronously. Logs errors but doesn't fail the transaction.
     */
    private void cleanupStorage(List<String> storageIds) {
        try {
            log.info("Cleaning up {} storage files", storageIds.size());
            storageClient.deleteFiles(storageIds);
            log.debug("Successfully deleted storage files: {}", storageIds);
        }
        catch (Exception e) {
            // Log error but don't fail - storage cleanup is best-effort
            log.error("Failed to cleanup storage files {}: {}", storageIds, e.getMessage());
        }
    }

    // === Pending Confirmation Workflow Methods ===

    /**
     * Confirm all pending mappings in a group. Called during group confirmation to
     * finalize pending moves.
     *
     * Uses mapping-based approach: 1. Find all PENDING mappings in this group 2. Delete
     * the source mappings (old locations) 3. Set pending mappings to NONE and make them
     * primary
     * @param groupId The group ID to confirm pending mappings for
     * @return Number of mappings confirmed
     */
    @Transactional
    public int confirmPendingPagesInGroup(String groupId) {
        log.info("Confirming pending mappings in group: {}", groupId);

        // Get all PENDING mappings in this group with their source mappings loaded
        List<PageGroupMapping> pendingMappings = pageGroupMappingRepository
            .findPendingMappingsWithSourceByGroupId(groupId);

        if (pendingMappings.isEmpty()) {
            log.debug("No pending mappings to confirm in group: {}", groupId);
            return 0;
        }

        // Track source groups that need status recalculation
        Set<String> sourceGroupIds = pendingMappings.stream()
            .filter(m -> m.getSourceMapping() != null)
            .map(m -> m.getSourceMapping().getGroupId())
            .collect(Collectors.toSet());

        List<DocumentPage> pagesToSync = new ArrayList<>();

        // Process each pending mapping
        for (PageGroupMapping pendingMapping : pendingMappings) {
            // Delete the source mapping (the page is leaving the source group
            // permanently)
            if (pendingMapping.getSourceMapping() != null) {
                pageGroupMappingRepository.delete(pendingMapping.getSourceMapping());
            }

            // Confirm this mapping: set to NONE, make it primary
            pendingMapping.setMoveStatus(PageMoveStatus.NONE);
            pendingMapping.setIsPrimary(Boolean.TRUE);
            pendingMapping.setSourceMapping(null);
            pendingMapping.setPreviousOrderIndex(null);
            pageGroupMappingRepository.save(pendingMapping);

            // Keep legacy FK/order fields aligned with confirmed mapping.
            DocumentPage page = pendingMapping.getPage();
            if (page != null) {
                page.setAssignedGroup(pendingMapping.getGroup());
                page.setGroupOrderIndex(pendingMapping.getOrderIndex());
                pagesToSync.add(page);
            }
        }

        if (!pagesToSync.isEmpty()) {
            documentPageRepository.saveAll(pagesToSync);
        }

        // Compact order indices in source groups after removing mappings
        for (String sourceGroupId : sourceGroupIds) {
            pageGroupMappingRepository.compactOrderIndices(sourceGroupId);
            updateGroupTotalPages(sourceGroupId);
            recalculateGroupStatus(sourceGroupId);
        }

        log.info("Confirmed {} pending mappings in group: {}", pendingMappings.size(), groupId);
        return pendingMappings.size();
    }

    /**
     * Get visible pages in a group (excludes MOVED_OUT placeholders). Use this for group
     * listing where placeholders should not appear.
     *
     * Uses mapping-based approach: pages are retrieved via PageGroupMapping.
     * @param groupId Group ID
     * @return List of visible pages ordered by mapping orderIndex
     */
    @Transactional(readOnly = true)
    public List<DocumentPage> getVisiblePagesInGroup(String groupId) {
        // Use mapping-based approach - extract pages from visible mappings
        return pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(groupId)
            .stream()
            .map(PageGroupMapping::getPage)
            .toList();
    }

    /**
     * Finalize all pending outgoing moves from a source group.
     *
     * <p>
     * method confirms them: pending target mappings are promoted to confirmed mappings,
     * and source MOVED_OUT mappings are deleted.
     *
     * <p>
     * This is used during merge to make the current cross-group state durable so pending
     * pages shown in target groups (including UNCLASSIFIED) are preserved.
     * @param sourceGroupId Source group ID
     * @return Number of pending outgoing moves finalized
     */
    @Transactional
    public int finalizeOutgoingPendingMovesFromGroup(String sourceGroupId) {
        List<PageGroupMapping> pendingFromSource = pageGroupMappingRepository
            .findPendingMappingsFromSourceGroup(sourceGroupId);

        if (pendingFromSource.isEmpty()) {
            return 0;
        }

        Set<String> sourceGroupsToRefresh = new java.util.HashSet<>();
        Set<String> targetGroupsToRefresh = new java.util.HashSet<>();
        Set<String> deletedSourceMappingIds = new java.util.HashSet<>();
        java.util.Map<String, DocumentPage> pagesToSync = new java.util.HashMap<>();

        for (PageGroupMapping pending : pendingFromSource) {
            targetGroupsToRefresh.add(pending.getGroupId());

            PageGroupMapping sourceMapping = pending.getSourceMapping();
            if (sourceMapping != null) {
                sourceGroupsToRefresh.add(sourceMapping.getGroupId());
                if (sourceMapping.getId() != null && deletedSourceMappingIds.add(sourceMapping.getId())) {
                    pageGroupMappingRepository.delete(sourceMapping);
                }
            }

            pending.setMoveStatus(PageMoveStatus.NONE);
            pending.setIsPrimary(Boolean.TRUE);
            pending.setSourceMapping(null);
            pending.setPreviousOrderIndex(null);
            pageGroupMappingRepository.save(pending);

            DocumentPage page = pending.getPage();
            if (page != null) {
                page.setAssignedGroup(pending.getGroup());
                page.setGroupOrderIndex(pending.getOrderIndex());
                pagesToSync.put(page.getId(), page);
            }
        }

        if (!pagesToSync.isEmpty()) {
            documentPageRepository.saveAll(pagesToSync.values());
        }

        sourceGroupsToRefresh.add(sourceGroupId);
        for (String groupId : sourceGroupsToRefresh) {
            pageGroupMappingRepository.compactOrderIndices(groupId);
            updateGroupTotalPages(groupId);
            recalculateGroupStatus(groupId);
        }
        for (String groupId : targetGroupsToRefresh) {
            updateGroupTotalPages(groupId);
            recalculateGroupStatus(groupId);
        }

        log.info("Finalized {} outgoing pending moves from group {}", pendingFromSource.size(), sourceGroupId);
        return pendingFromSource.size();
    }

    /**
     * Clear order change flags after successful merge. This establishes a new baseline
     * order - subsequent moves will be tracked fresh.
     *
     * Clears at group level (snapshot-based approach): - originalPageOrder: snapshot used
     * for round-trip detection - hasOrderChange: flag indicating pending order changes
     *
     * Clears at page level (legacy, for backward compatibility): - previousOrderIndex:
     * order tracking for round-trip detection - previousGroupId: only relevant for
     * PENDING_IN pages (already cleared by confirmPendingPagesInGroup)
     * @param groupId Group ID to clear flags for
     */
    @Transactional
    public void clearOrderChangeFlags(String groupId) {
        // Clear group-level snapshot (new approach)
        DocumentGroup group = documentGroupRepository.findById(groupId).orElse(null);
        if (group != null) {
            boolean groupNeedsSave = false;
            if (group.getOriginalPageOrder() != null) {
                group.setOriginalPageOrder(null);
                groupNeedsSave = true;
            }
            if (Boolean.TRUE.equals(group.getHasOrderChange())) {
                group.setHasOrderChange(false);
                groupNeedsSave = true;
            }
            if (groupNeedsSave) {
                documentGroupRepository.save(group);
                log.info("Cleared order change snapshot for group {}", groupId);
            }
        }

        // Clear page-level flags (legacy, for backward compatibility).
        Set<String> seenPageIds = new java.util.HashSet<>();
        List<DocumentPage> pages = pageGroupMappingRepository.findByGroupIdOrdered(groupId)
            .stream()
            .map(PageGroupMapping::getPage)
            .filter(Objects::nonNull)
            .filter(page -> seenPageIds.add(page.getId()))
            .toList();
        if (pages.isEmpty()) {
            return;
        }

        int cleared = 0;
        for (DocumentPage page : pages) {
            if (page.getPreviousOrderIndex() != null || page.getPreviousGroupId() != null) {
                page.setPreviousOrderIndex(null);
                page.setPreviousGroupId(null);
                cleared++;
            }
        }

        if (cleared > 0) {
            documentPageRepository.saveAll(pages);
            log.info("Cleared order change flags on {} pages in group {}", cleared, groupId);
        }
    }

    /**
     * Update mapping move status for a list of pages grouped by their assigned group.
     * @param pages Pages to update
     * @param newStatus New move status to set
     */
    @Transactional
    public void updateMoveStatusForPages(List<DocumentPage> pages, PageMoveStatus newStatus) {
        if (pages == null || pages.isEmpty()) {
            return;
        }
        Map<String, List<String>> pageIdsByGroup = pages.stream()
            .filter(page -> page.getAssignedGroupId() != null)
            .collect(Collectors.groupingBy(DocumentPage::getAssignedGroupId,
                    Collectors.mapping(DocumentPage::getId, Collectors.toList())));

        int totalUpdated = 0;
        for (Map.Entry<String, List<String>> entry : pageIdsByGroup.entrySet()) {
            totalUpdated += pageGroupMappingRepository.updateMoveStatusByGroupIdAndPageIds(entry.getKey(),
                    entry.getValue(), newStatus);
        }
        log.info("Updated mapping move status to {} for {} mappings across {} groups", newStatus, totalUpdated,
                pageIdsByGroup.size());
    }

    /**
     * Create initial PageGroupMapping records for newly created pages. Called right after
     * page creation to ensure pages are immediately visible in the API (which reads
     * exclusively from page_group_mappings table).
     *
     * <p>
     * This bridges the gap between page creation (which sets assignedGroup FK) and group
     * assignment (which creates mappings via syncPageGroupMappings). Without this, pages
     * are invisible in the listGroups API during CLASSIFYING status.
     *
     * <p>
     * Idempotent: skips pages that already have a mapping in the target group.
     * @param pages List of newly saved pages
     * @param initialGroup The group these pages were initially placed in
     */
    @DistributedLock(key = "'initial-mappings:' + #initialGroup.id", waitTime = 300, leaseTime = 300)
    @Transactional
    public void createInitialMappings(List<DocumentPage> pages, DocumentGroup initialGroup, PageMoveStatus moveStatus) {
        if (pages == null || pages.isEmpty() || initialGroup == null) {
            return;
        }

        String groupId = initialGroup.getId();
        String workspaceId = initialGroup.getWorkspaceId();

        // Batch fetch existing mappings to avoid N+1 queries
        Set<String> existingPageIds = pageGroupMappingRepository.findByGroup_Id(groupId)
            .stream()
            .map(PageGroupMapping::getPageId)
            .collect(Collectors.toSet());

        int nextOrderIndex = pageGroupMappingRepository.findMaxOrderIndexByGroupId(groupId)
            .map(max -> max + 1)
            .orElse(0);

        List<PageGroupMapping> mappingsToCreate = new ArrayList<>();

        for (DocumentPage page : pages) {
            // Skip if mapping already exists (idempotent)
            if (existingPageIds.contains(page.getId())) {
                continue;
            }

            PageGroupMapping mapping = PageGroupMapping.builder()
                .page(page)
                .group(initialGroup)
                .orderIndex(nextOrderIndex++)
                .isPrimary(Boolean.TRUE)
                .workspaceId(workspaceId)
                .moveStatus(moveStatus != null ? moveStatus : PageMoveStatus.NONE)
                .build();

            mappingsToCreate.add(mapping);
        }

        if (mappingsToCreate.isEmpty()) {
            log.debug("All {} pages already have mappings in group {}, skipping creation", pages.size(), groupId);
            return;
        }

        pageGroupMappingRepository.saveAll(mappingsToCreate);
        log.info("Created {} initial page-group mappings for group {}", mappingsToCreate.size(), groupId);
    }

    /**
     * Sync orderIndex on existing PageGroupMapping records to match the groupOrderIndex
     * on the corresponding DocumentPage entities.
     *
     * <p>
     * Use after LLM-based sorting when mappings already exist but their orderIndex is
     * stale.
     * @param pages Pages whose groupOrderIndex has been updated
     * @param groupId The group these pages belong to
     */
    @Transactional
    public void syncMappingOrderIndices(List<DocumentPage> pages, String groupId) {
        if (pages == null || pages.isEmpty()) {
            return;
        }

        List<PageGroupMapping> mappings = pageGroupMappingRepository.findByGroup_Id(groupId);
        Map<String, PageGroupMapping> mappingByPageId = mappings.stream()
            .collect(Collectors.toMap(PageGroupMapping::getPageId, m -> m, (a, b) -> a));

        List<PageGroupMapping> toUpdate = new ArrayList<>();
        for (DocumentPage page : pages) {
            PageGroupMapping mapping = mappingByPageId.get(page.getId());
            if (mapping != null && !Objects.equals(mapping.getOrderIndex(), page.getGroupOrderIndex())) {
                mapping.setOrderIndex(page.getGroupOrderIndex());
                toUpdate.add(mapping);
            }
        }

        if (!toUpdate.isEmpty()) {
            pageGroupMappingRepository.saveAll(toUpdate);
            log.debug("Synced orderIndex for {} mappings in group {}", toUpdate.size(), groupId);
        }
    }

    // ===== DUAL-WRITE: PageGroupMapping Sync Methods =====

    /**
     * Synchronize PageGroupMapping records with the page-group assignments. This is the
     * dual-write method that maintains consistency between: - Legacy:
     * DocumentPage.assignedGroup FK - New: PageGroupMapping table
     *
     * During migration, both systems are kept in sync. After migration completes, the
     * legacy FK will be removed and only the mapping table will be used.
     * @param pages Pages with updated group assignments and order indices
     * @param targetGroup The group these pages belong to
     */
    private void syncPageGroupMappings(List<DocumentPage> pages, DocumentGroup targetGroup,
            PageMoveStatus newMappingStatus) {
        if (pages == null || pages.isEmpty()) {
            return;
        }

        String groupId = targetGroup.getId();
        String workspaceId = targetGroup.getWorkspaceId();

        for (DocumentPage page : pages) {
            // Check if mapping already exists (may have multiple, use first)
            var existingMappings = pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(page.getId(), groupId);

            if (!existingMappings.isEmpty()) {
                // Update order index if changed
                PageGroupMapping mapping = existingMappings.getFirst();
                if (!Objects.equals(mapping.getOrderIndex(), page.getGroupOrderIndex())) {
                    mapping.setOrderIndex(page.getGroupOrderIndex());
                }
                pageGroupMappingRepository.save(mapping);
            }
            else {
                // Delete stale primary mapping from old group (e.g., UNCLASSIFIED) before
                // creating new one
                pageGroupMappingRepository.findPrimaryMappingByPageId(page.getId())
                    .filter(old -> !old.getGroup().getId().equals(groupId))
                    .ifPresent(staleMapping -> {
                        log.debug("Removing stale primary mapping {} for page {} from old group {}",
                                staleMapping.getId(), page.getId(), staleMapping.getGroupId());
                        pageGroupMappingRepository.delete(staleMapping);
                    });

                // Create new primary mapping
                PageGroupMapping mapping = PageGroupMapping.builder()
                    .page(page)
                    .group(targetGroup)
                    .orderIndex(page.getGroupOrderIndex() != null ? page.getGroupOrderIndex() : 0)
                    .isPrimary(Boolean.TRUE)
                    .workspaceId(workspaceId)
                    .moveStatus(newMappingStatus != null ? newMappingStatus : PageMoveStatus.NONE)
                    .build();
                pageGroupMappingRepository.save(mapping);
            }
        }

        log.debug("Synced {} page-group mappings for group {}", pages.size(), groupId);
    }

    /**
     * Create a primary mapping for a page being assigned to a group. Used for individual
     * page assignments during cross-group moves.
     * @param page The page being assigned
     * @param targetGroup The target group
     * @param orderIndex The order index in the group
     */
    private void createPrimaryMapping(DocumentPage page, DocumentGroup targetGroup, int orderIndex) {
        // Remove any existing primary mapping for this page
        pageGroupMappingRepository.findPrimaryMappingByPageId(page.getId()).ifPresent(existing -> {
            existing.setIsPrimary(Boolean.FALSE);
            pageGroupMappingRepository.save(existing);
        });

        // Check if mapping to target group already exists (may have multiple, use first)
        var existingMappings = pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(page.getId(),
                targetGroup.getId());

        if (!existingMappings.isEmpty()) {
            // Update existing mapping
            PageGroupMapping mapping = existingMappings.getFirst();
            mapping.setOrderIndex(orderIndex);
            mapping.setIsPrimary(Boolean.TRUE);
            pageGroupMappingRepository.save(mapping);
        }
        else {
            // Create new primary mapping
            PageGroupMapping mapping = PageGroupMapping.builder()
                .page(page)
                .group(targetGroup)
                .orderIndex(orderIndex)
                .isPrimary(Boolean.TRUE)
                .workspaceId(targetGroup.getWorkspaceId())
                .build();
            pageGroupMappingRepository.save(mapping);
        }
    }

    /**
     * Remove all mappings for a page from a specific group. Used when a page is moved out
     * of a group.
     * @param pageId The page ID
     * @param groupId The group ID
     */
    private void removeMappingFromGroup(String pageId, String groupId) {
        pageGroupMappingRepository.deleteByPageIdAndGroupId(pageId, groupId);
    }

    /**
     * Record for page order update (legacy, for backward compatibility).
     */
    public record PageOrderUpdate(String pageId, int newOrderIndex) {
    }

    /**
     * Record for unified page move/reorder update. Supports both intra-group reordering
     * and cross-group moves.
     */
    public record PageMoveUpdate(String pageId, String targetGroupId, int newOrderIndex) {
    }

    private record MoveContext(PageGroupMapping sourceMapping, String targetGroupId, int newOrderIndex) {
        DocumentPage page() {
            return sourceMapping.getPage();
        }

        String sourceGroupId() {
            return sourceMapping.getGroupId();
        }
    }

    private record MoveImpact(boolean addedMapping, boolean addedVisiblePage) {
        private static MoveImpact none() {
            return new MoveImpact(false, false);
        }

        private static MoveImpact added() {
            return new MoveImpact(true, true);
        }

        private static MoveImpact visibleOnly() {
            return new MoveImpact(false, true);
        }
    }

}
