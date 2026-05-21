package com.cosxai.legalcase.service;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.domain.DocumentGroup.OrderSuggestion;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.DocumentType.DocumentCategory;
import com.cosxai.legalcase.dto.documentpage.AppendPagesResponse;
import com.cosxai.legalcase.dto.documentpage.MergeGroupResponse;
import com.cosxai.legalcase.dto.documentpage.MultiSelectCombineRequest;
import com.cosxai.legalcase.dto.documentpage.MultiSelectCombineResponse;
import com.cosxai.legalcase.lock.annotation.DistributedLock;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.util.FilenameConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentGroupService {

    private static final long UK_GOV_MAX_FILE_SIZE = 6 * 1024 * 1024; // 6MB

    public static final int MAX_PAGES_PER_GROUP = 100;

    private static final Pattern MERGED_FILENAME_PATTERN = Pattern.compile(FilenameConstants.MERGED_FILENAME_REGEX,
            Pattern.CASE_INSENSITIVE);

    private final DocumentGroupRepository documentGroupRepository;

    private final DocumentPageRepository documentPageRepository;

    private final PageGroupMappingRepository pageGroupMappingRepository;

    private final LegalCaseRepository legalCaseRepository;

    private final DocumentPageService documentPageService;

    private final PdfMergeService pdfMergeService;

    private final StorageClient storageClient;

    @Transactional
    public DocumentGroup createGroup(String caseId, String groupName, DocumentCategory suggestedCategory,
            DocumentType documentType, Double confidence, String reasoning, Boolean mergeRecommended,
            String mergeReasoning, List<OrderSuggestion> suggestedOrder) {

        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("LegalCase", "id", caseId));

        String normalizedName = toSystemName(groupName);
        DocumentGroup group = DocumentGroup.builder()
            .legalCase(legalCase)
            .groupName(normalizedName)
            .suggestedCategory(suggestedCategory)
            .documentType(documentType)
            .classificationConfidence(confidence)
            .classificationReasoning(reasoning)
            .mergeRecommended(mergeRecommended)
            .mergeReasoning(mergeReasoning)
            .suggestedOrder(suggestedOrder)
            .status(GroupStatus.DRAFT)
            .systemGeneratedName(normalizedName)
            .mergedDocumentFilename(toFilename(normalizedName))
            .build();

        DocumentGroup savedGroup = documentGroupRepository.save(group);
        log.info("Created DocumentGroup: {} for case: {} with category: {}, documentType: {}", savedGroup.getId(),
                caseId, suggestedCategory, documentType);

        return savedGroup;
    }

    /**
     * Confirm a document group with user decisions. Pages are now the primary unit - page
     * ordering is managed via DocumentPageService.
     * @param groupId the group ID to confirm
     * @param confirmedCategory the category (null = use suggestedCategory)
     * @param isEvidence whether this is evidence-only (skips profile consolidation)
     * @param confirmedOrder optional page order override (null = use existing order)
     * @return the confirmed DocumentGroup
     */
    @Transactional
    public DocumentGroup confirmGroup(String groupId, DocumentCategory confirmedCategory, boolean isEvidence,
            List<String> confirmedOrder) {

        DocumentGroup group = documentGroupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", groupId));

        // Allow confirmation from: DRAFT, PENDING_REVIEW, MERGED (retry)
        // Block confirmation during: PROCESSING (operation in progress)
        GroupStatus currentStatus = group.getStatus();
        if (currentStatus == GroupStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Group " + groupId + " is currently " + currentStatus + ", cannot confirm while in progress");
        }

        // Use confirmed category if provided, otherwise fall back to suggested category
        DocumentCategory effectiveCategory = confirmedCategory != null ? confirmedCategory
                : group.getSuggestedCategory();

        group.setConfirmedCategory(effectiveCategory);
        group.setIsEvidenceOnly(isEvidence);
        group.setConfirmedOrder(confirmedOrder);

        // Page ordering is now handled via DocumentPageService.reorderPagesInGroup
        // confirmedOrder contains page IDs, not document IDs

        DocumentGroup savedGroup = documentGroupRepository.save(group);
        log.info("Confirmed group: {} with category: {}, isEvidence: {}", groupId, effectiveCategory, isEvidence);

        return savedGroup;
    }

    @Transactional
    public void setMergedDocument(String groupId, String mergedDocumentId) {
        documentGroupRepository.setMergedDocument(groupId, mergedDocumentId);
        log.info("Set merged document {} for group {}", mergedDocumentId, groupId);
    }

    @Transactional
    public void updateStatus(String groupId, GroupStatus status) {
        documentGroupRepository.updateStatus(groupId, status);
        log.debug("Updated group {} status to {}", groupId, status);
    }

    public Optional<DocumentGroup> findById(String groupId) {
        return documentGroupRepository.findById(groupId);
    }

    public List<DocumentGroup> findByCaseId(String caseId) {
        return documentGroupRepository.findByCaseId(caseId);
    }

    @Transactional
    public void updateGroupRole(String groupId, String role) {
        DocumentGroup group = documentGroupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", groupId));
        group.setRole(role);
        documentGroupRepository.save(group);
        log.info("Updated role to '{}' for group {}", role, groupId);
    }

    public long countDraftGroupsByCaseId(String caseId) {
        return documentGroupRepository.countByCaseIdAndStatus(caseId, GroupStatus.DRAFT);
    }

    /**
     * Create an empty group from a category template. Used when users manually add a new
     * group via "Add Group from Template".
     * @param caseId Case ID
     * @param category Document category for the group
     * @param customName Optional custom name (uses category display name if null)
     * @return Created DocumentGroup
     */
    @Transactional
    public DocumentGroup createGroupFromTemplate(String caseId, DocumentCategory category, String customName) {
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("LegalCase", "id", caseId));

        // Generate group name with sequence number if duplicates exist
        String groupName = generateGroupName(caseId, category, customName);

        DocumentGroup group = DocumentGroup.builder()
            .legalCase(legalCase)
            .groupName(groupName)
            .suggestedCategory(category)
            .confirmedCategory(category) // Pre-confirmed since user selected it
            .classificationConfidence(1.0) // User selected, 100% confidence
            .status(GroupStatus.DRAFT)
            .isUnclassified(false)
            .isEvidenceOnly(false)
            .totalPages(0)
            .systemGeneratedName(groupName)
            .mergedDocumentFilename(toFilename(groupName))
            .build();

        DocumentGroup savedGroup = documentGroupRepository.save(group);
        log.info("Created group from template: {} for case: {} with category: {}, name: {}", savedGroup.getId(), caseId,
                category, groupName);

        return savedGroup;
    }

    /**
     * Create an empty group from a document type template. Used when users manually add a
     * new group via "Add Group from Template". The document type's category is used for
     * the group's suggested/confirmed category.
     * @param caseId Case ID
     * @param documentType Document type for the group
     * @param customName Optional custom name (uses document type display name if null)
     * @return Created DocumentGroup
     */
    @Transactional
    public DocumentGroup createGroupFromTemplate(String caseId, DocumentType documentType, String customName) {
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("LegalCase", "id", caseId));

        DocumentCategory category = documentType.getCategory();

        // Generate group name with sequence number if duplicates exist
        String groupName = generateGroupName(caseId, documentType, customName);

        DocumentGroup group = DocumentGroup.builder()
            .legalCase(legalCase)
            .groupName(groupName)
            .suggestedCategory(category)
            .confirmedCategory(category) // Pre-confirmed since user selected it
            .documentType(documentType)
            .classificationConfidence(1.0) // User selected, 100% confidence
            .status(GroupStatus.DRAFT)
            .isUnclassified(false)
            .isEvidenceOnly(false)
            .totalPages(0)
            .systemGeneratedName(groupName)
            .mergedDocumentFilename(toFilename(groupName))
            .build();

        DocumentGroup savedGroup = documentGroupRepository.save(group);
        log.info("Created group from template: {} for case: {} with documentType: {}, name: {}", savedGroup.getId(),
                caseId, documentType, groupName);

        return savedGroup;
    }

    /**
     * Convert group name to system name format: spaces replaced with underscores.
     * Example: "Bank Statements" -> "Bank_Statements"
     */
    private String toSystemName(String groupName) {
        return groupName != null ? groupName.replace(" ", "_") : null;
    }

    /**
     * Convert group name to filename format: spaces replaced with underscores, with .pdf
     * extension. Example: "Bank Statements" -> "Bank_Statements.pdf"
     */
    private String toFilename(String groupName) {
        return toSystemName(groupName) + ".pdf";
    }

    /**
     * Generate group name with sequence number if needed. If custom name is provided, use
     * that. Otherwise, use short category name with sequence number if duplicates exist.
     * Pattern: "Identity" -> "Identity 1" -> "Identity 2"
     *
     * Note: Finds the maximum suffix number to avoid conflicts when groups are deleted.
     * Example: If "Identity 1" is deleted and "Identity", "Identity 2" exist, the next
     * group will be "Identity 3" (not "Identity 2").
     * @param caseId Case ID
     * @param category Document category for the group
     * @param customName Optional custom name (uses category display name if null)
     * @return Generated group name
     */
    String generateGroupName(String caseId, DocumentCategory category, String customName) {
        if (customName != null && !customName.isBlank()) {
            return toSystemName(customName);
        }

        // Use full display name as base with underscores: "Identity_Documents",
        // "Financial_Documents", etc.
        String baseName = toSystemName(category.getDisplayName());

        // Find existing groups with same category
        List<DocumentGroup> existingGroups = documentGroupRepository.findByCaseId(caseId);
        List<DocumentGroup> categoryGroups = existingGroups.stream()
            .filter(g -> category.equals(g.getSuggestedCategory()) || category.equals(g.getConfirmedCategory()))
            .toList();

        if (categoryGroups.isEmpty()) {
            return baseName; // First group: "Identity_Documents"
        }

        // Find the maximum suffix number used to avoid naming conflicts
        // Pattern matches: "Identity_Documents" (implicit 0), "Identity_Documents_2",
        // etc. Also handles legacy format with spaces.
        int maxSuffix = 0;
        for (DocumentGroup group : categoryGroups) {
            String name = toSystemName(group.getGroupName());
            if (name == null) {
                continue;
            }
            if (name.equals(baseName)) {
                // Base name without number counts as 0
                maxSuffix = Math.max(maxSuffix, 0);
            }
            else if (name.startsWith(baseName + "_")) {
                // Extract numeric suffix: "Identity_Documents_2" -> 2
                String suffix = name.substring(baseName.length() + 1);
                try {
                    int num = Integer.parseInt(suffix);
                    maxSuffix = Math.max(maxSuffix, num);
                }
                catch (NumberFormatException ignored) {
                    // Non-numeric suffix, ignore
                }
            }
        }

        // Next group uses max + 1
        return baseName + "_" + (maxSuffix + 1);
    }

    /**
     * Generate group name with sequence number if needed for a document type. If custom
     * name is provided, use that. Otherwise, use document type display name with sequence
     * number if duplicates exist. Pattern: "Bank Statement" -> "Bank Statement 2" ->
     * "Bank Statement 3"
     * @param caseId Case ID
     * @param documentType Document type for the group
     * @param customName Optional custom name (uses document type display name if null)
     * @return Generated group name
     */
    String generateGroupName(String caseId, DocumentType documentType, String customName) {
        if (customName != null && !customName.isBlank()) {
            return toSystemName(customName);
        }

        // Use document type display name as base with underscores: "Bank_Statement",
        // "Passport", etc.
        String baseName = toSystemName(documentType.getDisplayName());

        // Find existing groups with same base name (handles both legacy spaces and new
        // underscores)
        List<DocumentGroup> existingGroups = documentGroupRepository.findByCaseId(caseId);
        List<DocumentGroup> matchingGroups = existingGroups.stream().filter(g -> {
            String name = toSystemName(g.getGroupName());
            return name != null && (name.equals(baseName) || name.startsWith(baseName + "_"));
        }).toList();

        if (matchingGroups.isEmpty()) {
            return baseName; // First group: "Bank_Statement"
        }

        // Find the maximum suffix number used to avoid naming conflicts
        int maxSuffix = 0;
        for (DocumentGroup group : matchingGroups) {
            String name = toSystemName(group.getGroupName());
            if (name.equals(baseName)) {
                maxSuffix = Math.max(maxSuffix, 0);
            }
            else if (name.startsWith(baseName + "_")) {
                String suffix = name.substring(baseName.length() + 1);
                try {
                    int num = Integer.parseInt(suffix);
                    maxSuffix = Math.max(maxSuffix, num);
                }
                catch (NumberFormatException ignored) {
                    // Non-numeric suffix, ignore
                }
            }
        }

        // Next group uses max + 1
        return baseName + "_" + (maxSuffix + 1);
    }

    /**
     * Create an "Unclassified" group for documents that couldn't be classified.
     * @param caseId Case ID
     * @return Created Unclassified DocumentGroup
     */
    @Transactional
    public DocumentGroup createUnclassifiedGroup(String caseId) {
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("LegalCase", "id", caseId));

        DocumentGroup group = DocumentGroup.builder()
            .legalCase(legalCase)
            .groupName("Unclassified")
            .suggestedCategory(DocumentCategory.UNCLASSIFIED)
            .status(GroupStatus.DRAFT)
            .isUnclassified(true)
            .isEvidenceOnly(false)
            .totalPages(0)
            .systemGeneratedName("Unclassified")
            // No mergedDocumentFilename - unclassified groups cannot be merged
            .build();

        DocumentGroup savedGroup = documentGroupRepository.save(group);
        log.info("Created Unclassified group: {} for case: {}", savedGroup.getId(), caseId);

        return savedGroup;
    }

    /**
     * Find or create an Unclassified group for a case. Uses distributed lock to prevent
     * race condition where concurrent requests could create duplicate unclassified groups
     * for the same case.
     * @param caseId Case ID
     * @return Existing or newly created Unclassified group
     */
    @DistributedLock(key = "'unclassified-group:' + #caseId", waitTime = 10, leaseTime = 30)
    @Transactional
    public DocumentGroup findOrCreateUnclassifiedGroup(String caseId) {
        List<DocumentGroup> groups = documentGroupRepository.findByCaseId(caseId);
        for (DocumentGroup group : groups) {
            if (isUnclassifiedGroup(group)) {
                return group;
            }
        }
        return createUnclassifiedGroup(caseId);
    }

    /**
     * Check if a group is an Unclassified container. Uses category-based check:
     * suggestedCategory == UNCLASSIFIED
     * @param group DocumentGroup to check
     * @return true if the group is unclassified
     */
    public boolean isUnclassifiedGroup(DocumentGroup group) {
        if (group == null) {
            return false;
        }
        // Check category first (new approach)
        if (group.getSuggestedCategory() == DocumentCategory.UNCLASSIFIED) {
            return true;
        }
        // Fallback for legacy data with isUnclassified flag
        return Boolean.TRUE.equals(group.getIsUnclassified());
    }

    /**
     * Persist a batch of document groups. Used to flush in-memory modifications (e.g.
     * source stamping) on detached entities back to the database.
     */
    @Transactional
    public List<DocumentGroup> saveAll(List<DocumentGroup> groups) {
        return documentGroupRepository.saveAll(groups);
    }

    /**
     * Set case documentation status to CLASSIFYING. Also sets docProcessingStartedAt to
     * current time so the timeout scheduler can correctly determine when the processing
     * started (not use a stale timestamp from a previous processing cycle). If already
     * CLASSIFYING, refreshes the timestamp to reflect concurrent workflow starts.
     * @param caseId Case ID
     */
    @Transactional
    public void setCaseDocStatusClassifying(String caseId) {
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("LegalCase", "id", caseId));
        LocalDateTime now = LocalDateTime.now();
        if (legalCase.getDocStatus() != CaseDocumentationStatus.CLASSIFYING) {
            legalCase.setDocStatus(CaseDocumentationStatus.CLASSIFYING);
            legalCase.setDocProcessingStartedAt(now);
            legalCaseRepository.save(legalCase);
            log.info("Case {} documentation status set to CLASSIFYING", caseId);
            return;
        }

        legalCase.setDocProcessingStartedAt(now);
        legalCaseRepository.save(legalCase);
        log.debug("Case {} documentation status CLASSIFYING refreshed processing timestamp", caseId);
    }

    /**
     * Set case documentation status to DOCUMENTATION_COMPLETE. Clears
     * docProcessingStartedAt to prevent stale timestamps from affecting future timeout
     * scheduler checks.
     * @param caseId Case ID
     */
    @Transactional
    public void setCaseDocStatusComplete(String caseId) {
        LegalCase legalCase = legalCaseRepository.findById(caseId).orElse(null);
        if (legalCase != null && legalCase.getDocStatus() == CaseDocumentationStatus.CLASSIFYING) {
            legalCase.setDocStatus(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            legalCase.setDocProcessingStartedAt(null);
            legalCaseRepository.save(legalCase);
            log.info("Case {} documentation status set to DOCUMENTATION_COMPLETE", caseId);
        }
    }

    /**
     * Find the UNCLASSIFIED group for a case if it exists.
     * @param caseId Case ID
     * @return Optional containing the UNCLASSIFIED group, or empty if none exists
     */
    @Transactional(readOnly = true)
    public Optional<DocumentGroup> findUnclassifiedGroup(String caseId) {
        List<DocumentGroup> groups = documentGroupRepository.findByCaseId(caseId);
        return groups.stream().filter(this::isUnclassifiedGroup).findFirst();
    }

    /**
     * Validate that merge is allowed for a group. Unclassified containers cannot be
     * merged - documents must be moved to proper groups first.
     * @param group DocumentGroup to validate
     * @throws IllegalStateException if merge is not allowed
     */
    public void validateMergeAllowed(DocumentGroup group) {
        if (isUnclassifiedGroup(group)) {
            throw new IllegalStateException("Cannot merge documents in Unclassified container. "
                    + "Please classify and move documents to appropriate groups first.");
        }
    }

    /**
     * Rename the merged document filename for a group. Only non-unclassified groups can
     * have their filename renamed.
     * @param groupId Group ID
     * @param filename New filename (must end with .pdf)
     * @return Updated DocumentGroup
     */
    @Transactional
    public DocumentGroup renameMergedDocumentFilename(String groupId, String filename) {
        DocumentGroup group = documentGroupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", groupId));

        if (isUnclassifiedGroup(group)) {
            throw new IllegalStateException("Cannot rename merged document for Unclassified group");
        }

        validateMergedDocumentFilename(filename);

        group.setMergedDocumentFilename(filename);
        DocumentGroup savedGroup = documentGroupRepository.save(group);

        log.info("Renamed merged document filename for group {}: {}", groupId, filename);
        return savedGroup;
    }

    private void validateMergedDocumentFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Filename is required");
        }
        if (filename.length() > FilenameConstants.MAX_FILENAME_LENGTH) {
            throw new IllegalArgumentException("Filename must not exceed 255 characters");
        }
        if (!MERGED_FILENAME_PATTERN.matcher(filename).matches()) {
            throw new IllegalArgumentException(
                    "Invalid filename format. Filenames must end with .pdf (case-insensitive), "
                            + "use letters or numbers with single separators (space, _ or -), contain no extra dots, and "
                            + "not start or end with a separator.");
        }
    }

    /**
     * Rename the display name of a document group. This is case-specific and does not
     * affect classification or grouping logic.
     * @param groupId the group to rename
     * @param newDisplayName the new display name
     * @return the updated group
     */
    @Transactional
    public DocumentGroup renameGroupDisplayName(String groupId, String newDisplayName) {
        DocumentGroup group = documentGroupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", groupId));

        if (isUnclassifiedGroup(group)) {
            throw new IllegalStateException("Cannot rename the Unclassified group");
        }

        if (newDisplayName == null || newDisplayName.isBlank()) {
            throw new IllegalArgumentException("Display name cannot be empty");
        }

        String trimmed = newDisplayName.trim();
        validateMergedDocumentFilename(trimmed);
        group.setUserCustomName(trimmed);
        DocumentGroup savedGroup = documentGroupRepository.save(group);

        log.info("Renamed display name for group {}: '{}'", groupId, trimmed);
        return savedGroup;
    }

    /**
     * Revert the display name of a document group back to the system-generated default.
     * @param groupId the group to revert
     * @return the updated group
     */
    @Transactional
    public DocumentGroup revertGroupDisplayName(String groupId) {
        DocumentGroup group = documentGroupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", groupId));

        group.setUserCustomName(null);
        DocumentGroup savedGroup = documentGroupRepository.save(group);

        log.info("Reverted display name for group {} to system default: '{}'", groupId,
                savedGroup.getSystemGeneratedName());
        return savedGroup;
    }

    /**
     * Delete an empty group or a group with only MOVED_OUT mappings.
     *
     * <p>
     * When deleting a group with MOVED_OUT mappings:
     * <ol>
     * <li>PENDING_IN mappings in target groups (that originated from this group) are
     * auto-confirmed</li>
     * <li>All mappings for this group are deleted</li>
     * <li>The group is deleted</li>
     * </ol>
     *
     * <p>
     * This allows users to delete a group after moving all its pages elsewhere, even if
     * the moves haven't been confirmed yet.
     *
     * <p>
     * UNCLASSIFIED groups cannot be deleted - they are permanent system groups.
     * @param groupId Group ID
     * @throws IllegalStateException if group has visible mappings (NONE or PENDING_IN
     * status)
     */
    @Transactional
    public void deleteGroup(String groupId) {
        DocumentGroup group = documentGroupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", groupId));

        // UNCLASSIFIED groups are permanent and cannot be deleted
        if (isUnclassifiedGroup(group)) {
            throw new IllegalStateException("Cannot delete Unclassified group. This is a permanent system group.");
        }

        // Check for visible mappings (NONE or PENDING_IN) - these block deletion
        // MOVED_OUT mappings are allowed and will be cleaned up
        long visibleMappings = pageGroupMappingRepository.countVisibleByGroupId(groupId);
        if (visibleMappings > 0) {
            throw new IllegalStateException(
                    "Cannot delete group with " + visibleMappings + " visible pages. Move or remove pages first.");
        }

        // Auto-confirm PENDING_IN mappings that originated FROM this group (in target
        // groups)
        // This makes them non-revertable since the source group is being deleted
        int confirmedMappings = pageGroupMappingRepository.confirmPendingMappingsFromSourceGroup(groupId);
        if (confirmedMappings > 0) {
            log.info("Auto-confirmed {} PENDING_IN mappings from deleted group {} in target groups", confirmedMappings,
                    groupId);
        }

        // Delete all mappings for this group (including MOVED_OUT)
        pageGroupMappingRepository.deleteByGroup_Id(groupId);

        // Use native query soft delete to bypass Hibernate's entity loading
        int deleted = documentGroupRepository.softDeleteById(groupId);
        if (deleted == 0) {
            log.warn("Group {} was not deleted (already deleted or not found)", groupId);
        }
        else {
            log.info("Deleted group: {}", groupId);
        }
    }

    /**
     * Attempt to delete a group if it has no visible mappings. This is a safe operation
     * that won't throw exceptions if the group has pages or is UNCLASSIFIED. Used for
     * cleanup after page deletion events.
     * @param groupId Group ID to potentially delete
     * @return true if the group was deleted, false otherwise
     */
    @Transactional
    public boolean deleteGroupIfEmpty(String groupId) {
        if (groupId == null) {
            return false;
        }

        DocumentGroup group = documentGroupRepository.findById(groupId).orElse(null);
        if (group == null) {
            log.debug("Group {} not found, skipping deletion", groupId);
            return false;
        }

        // UNCLASSIFIED groups are permanent and cannot be deleted
        if (isUnclassifiedGroup(group)) {
            log.debug("Skipping deletion of UNCLASSIFIED group {}", groupId);
            return false;
        }

        // Check for visible mappings (NONE or PENDING_IN) - these block deletion
        long visibleMappings = pageGroupMappingRepository.countVisibleByGroupId(groupId);
        if (visibleMappings > 0) {
            log.debug("Group {} has {} visible pages, skipping deletion", groupId, visibleMappings);
            return false;
        }

        // Group is empty (or only has MOVED_OUT mappings), safe to delete
        try {
            // Auto-confirm PENDING_IN mappings that originated FROM this group
            int confirmedMappings = pageGroupMappingRepository.confirmPendingMappingsFromSourceGroup(groupId);
            if (confirmedMappings > 0) {
                log.info("Auto-confirmed {} PENDING_IN mappings from deleted group {}", confirmedMappings, groupId);
            }

            // Delete all mappings for this group
            pageGroupMappingRepository.deleteByGroup_Id(groupId);

            // Soft delete the group
            int deleted = documentGroupRepository.softDeleteById(groupId);
            if (deleted > 0) {
                log.info("Deleted empty group {} during cleanup", groupId);
                return true;
            }
        }
        catch (Exception e) {
            log.warn("Failed to delete empty group {}: {}", groupId, e.getMessage());
        }

        return false;
    }

    /**
     * Merge pages in a document group into a consolidated PDF. This method: - Validates
     * merge is allowed (not Unclassified) - Auto-confirms any PENDING_IN pages in the
     * merge target group before merging - Finalizes outgoing pending moves from the merge
     * source group - Gets visible pages ordered by groupOrderIndex - Merges page images
     * into a single PDF - Uploads the merged PDF to storage - Updates the group with
     * merged document info
     *
     * For empty groups (no visible pages or all pages moved out): - Skips PDF merge
     * operation - Marks group as MERGED with pageCount=0 - Returns response with null
     * storage ID
     *
     * NOTE: This method intentionally does NOT use @Transactional at the top level
     * because it contains long-running I/O operations (PDF merge and upload). Database
     * operations are split into prepareMerge and saveMergeResult for minimal transaction
     * scope.
     * @param groupId Group ID to merge
     * @param confirmedCategory Optional category override for filename
     * @param isEvidence Whether to mark as evidence-only after merge
     * @return MergeGroupResponse with merge result info
     */
    public MergeGroupResponse mergeGroup(String groupId, DocumentCategory confirmedCategory, Boolean isEvidence) {
        // Idempotent: if already MERGED or COMPLETED, return existing result
        DocumentGroup existingGroup = documentGroupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", groupId));

        if (existingGroup.getStatus() == GroupStatus.MERGED || existingGroup.getStatus() == GroupStatus.COMPLETED) {
            log.info("Group {} already in {} status, returning existing merge result (idempotent)", groupId,
                    existingGroup.getStatus());
            return MergeGroupResponse.builder()
                .groupId(groupId)
                .mergedDocumentStorageId(existingGroup.getMergedDocumentStorageId())
                .mergedDocumentFilename(existingGroup.getMergedDocumentFilename())
                .mergedDocumentSize(
                        existingGroup.getMergedDocumentSize() != null ? existingGroup.getMergedDocumentSize() : 0L)
                .pageCount(existingGroup.getTotalPages() != null ? existingGroup.getTotalPages() : 0)
                .build();
        }

        // Capture old merged file ID for cleanup after successful re-merge
        String oldMergedStorageId = existingGroup.getMergedDocumentStorageId();

        // Phase 1: Prepare merge (database reads + pending page confirmation) -
        // transactional
        MergePreparation preparation = prepareMerge(groupId, confirmedCategory);

        // Handle empty groups (no visible pages) - reset to DRAFT status
        if (preparation.pageStorageIds().isEmpty()) {
            log.info("Group {} has no visible pages, resetting to DRAFT status", groupId);
            resetEmptyGroupToDraft(groupId);
            cleanupOldMergedFile(oldMergedStorageId, groupId);
            return MergeGroupResponse.builder()
                .groupId(groupId)
                .mergedDocumentStorageId(null)
                .mergedDocumentFilename(null)
                .mergedDocumentSize(0L)
                .pageCount(0)
                .build();
        }

        try {
            // Phase 2: I/O operations (merge and upload) - no transaction needed
            CloudFileResponse uploadResponse = pdfMergeService.mergePageImagesAndUpload(preparation.pageStorageIds(),
                    preparation.filename(), UK_GOV_MAX_FILE_SIZE, null);

            // Phase 3: Save result - minimal transaction scope
            saveMergeResult(groupId, uploadResponse, preparation.filename(), isEvidence);

            // Phase 4: Cleanup old merged file (best-effort, after new file is persisted)
            cleanupOldMergedFile(oldMergedStorageId, groupId);

            log.info("Merged {} pages into consolidated PDF {} for group {}: {}", preparation.pageStorageIds().size(),
                    preparation.filename(), groupId, uploadResponse.getId());

            return MergeGroupResponse.builder()
                .groupId(groupId)
                .mergedDocumentStorageId(uploadResponse.getId())
                .mergedDocumentFilename(preparation.filename())
                .mergedDocumentSize(uploadResponse.getFileSize())
                .pageCount(preparation.pageStorageIds().size())
                .build();

        }
        catch (Exception e) {
            log.error("Merge failed for group {}: {}", groupId, e.getMessage(), e);
            throw new RuntimeException("Merge failed: " + e.getMessage(), e);
        }
    }

    /**
     * Internal record to hold merge preparation data.
     */
    private record MergePreparation(List<String> pageStorageIds, String filename) {
    }

    /**
     * Prepare for merge: validate, confirm pending pages, and collect page storage IDs.
     * This is separated to minimize transaction scope - done before I/O operations.
     */
    @Transactional
    protected MergePreparation prepareMerge(String groupId, DocumentCategory confirmedCategory) {
        DocumentGroup group = documentGroupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", groupId));

        // Validate merge is allowed (Unclassified containers cannot be merged)
        validateMergeAllowed(group);

        // Auto-confirm any PENDING_IN pages in this group before merging
        int confirmedPages = documentPageService.confirmPendingPagesInGroup(groupId);
        if (confirmedPages > 0) {
            log.info("Auto-confirmed {} pending page moves in group {} before merge", confirmedPages, groupId);
        }

        // Finalize outgoing pending moves from this group.
        // This confirms pages currently shown in target groups (including
        // UNCLASSIFIED), instead of canceling and deleting them.
        int finalizedOutgoing = documentPageService.finalizeOutgoingPendingMovesFromGroup(groupId);
        if (finalizedOutgoing > 0) {
            log.info("Finalized {} outgoing pending page moves from group {} before merge", finalizedOutgoing, groupId);
        }

        // Get visible pages in the group (excludes MOVED_OUT placeholders), ordered by
        // groupOrderIndex
        List<DocumentPage> orderedPages = documentPageService.getVisiblePagesInGroup(groupId);

        // Get storage IDs for page images in order (may be empty for empty groups)
        List<String> pageStorageIds = orderedPages.stream().map(DocumentPage::getStorageId).toList();

        // Use confirmed category from request, or fall back to group's effective category
        DocumentCategory category = confirmedCategory != null ? confirmedCategory : group.getEffectiveCategory();

        // Generate consolidated filename from category
        String filename = pdfMergeService.generateConsolidatedFilename(category);

        return new MergePreparation(pageStorageIds, filename);
    }

    /**
     * Save merge result to database with minimal transaction scope. Separated from I/O
     * operations to avoid holding database connections during network calls.
     *
     * Note: Does NOT override user-customized filename. Only sets filename if not already
     * set.
     */
    @Transactional
    protected void saveMergeResult(String groupId, CloudFileResponse uploadResponse, String filename,
            Boolean isEvidence) {
        DocumentGroup group = documentGroupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", groupId));

        group.setMergedDocumentStorageId(uploadResponse.getId());
        group.setMergedDocumentSize(uploadResponse.getFileSize());
        group.setStatus(GroupStatus.MERGED);

        // Clear pending change flags - merge represents a clean state
        // This ensures subsequent page moves will properly trigger PENDING_REVIEW
        group.setHasOrderChange(false);
        group.setPreviousStatus(null);

        // Only set filename if not already set (preserves user-customized filename)
        if (group.getMergedDocumentFilename() == null || group.getMergedDocumentFilename().isBlank()) {
            group.setMergedDocumentFilename(filename);
        }

        // Update evidence flag if specified
        if (isEvidence != null) {
            group.setIsEvidenceOnly(isEvidence);
        }

        documentGroupRepository.save(group);

        // Clear previousOrderIndex on all pages - merge establishes new baseline order
        documentPageService.clearOrderChangeFlags(groupId);
    }

    /**
     * Reset empty group back to DRAFT status. Called when merge is attempted on a group
     * with no visible pages. Clears any previous merged document info and resets status.
     */
    @Transactional
    protected void resetEmptyGroupToDraft(String groupId) {
        DocumentGroup group = documentGroupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", groupId));

        group.setMergedDocumentStorageId(null);
        group.setMergedDocumentSize(null);
        group.setStatus(GroupStatus.DRAFT);
        group.setPreviousStatus(null);

        documentGroupRepository.save(group);
        log.info("Reset empty group {} to DRAFT status", groupId);
    }

    /**
     * Best-effort cleanup of a previously merged file from storage. Called after a
     * successful re-merge or reset to avoid orphan files. Failures are logged but do not
     * affect the main flow.
     */
    private void cleanupOldMergedFile(String oldStorageId, String groupId) {
        if (oldStorageId == null || oldStorageId.isBlank()) {
            return;
        }
        try {
            storageClient.deleteFile(oldStorageId);
            log.info("Cleaned up old merged file {} for group {}", oldStorageId, groupId);
        }
        catch (Exception e) {
            log.warn("Failed to cleanup old merged file {} for group {}: {}", oldStorageId, groupId, e.getMessage());
        }
    }

    // ========================================================================
    // Group Append & Multi-Select Merge Operations (R6)
    // ========================================================================

    /**
     * Append pages to a target group. At least one of {@code sourceGroupIds} or
     * {@code pageIds} must be provided.
     *
     * <ul>
     * <li>sourceGroupIds only: all visible pages from those groups are appended</li>
     * <li>pageIds only: pages are looked up directly and appended</li>
     * <li>both: pages from source groups are filtered by the given page IDs</li>
     * </ul>
     *
     * <p>
     * Pages are added as secondary (non-primary) mappings so they remain in their
     * original group while also appearing in the target group.
     *
     * <p>
     * After append, the target group status becomes PENDING_REVIEW.
     * @param targetGroupId ID of the group to append pages to
     * @param sourceGroupIds optional IDs of the source groups; nullable
     * @param pageIds optional list of specific PageGroupMapping IDs (logical page IDs) to
     * append; nullable
     * @return AppendPagesResponse with operation result
     */
    @Transactional
    public AppendPagesResponse appendGroupToGroup(String targetGroupId, List<String> sourceGroupIds,
            List<String> pageIds) {
        boolean hasSourceGroups = sourceGroupIds != null && !sourceGroupIds.isEmpty();
        boolean hasPageIds = pageIds != null && !pageIds.isEmpty();

        if (!hasSourceGroups && !hasPageIds) {
            throw new IllegalArgumentException("Either sourceGroupIds or pageIds must be provided");
        }

        List<String> uniqueSourceIds = hasSourceGroups ? sourceGroupIds.stream().distinct().toList() : List.of();

        // Validate no source group is the target itself
        if (uniqueSourceIds.contains(targetGroupId)) {
            throw new IllegalArgumentException("Cannot append a group to itself");
        }

        // Load target group
        DocumentGroup targetGroup = documentGroupRepository.findById(targetGroupId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", targetGroupId));

        String targetCaseId = targetGroup.getLegalCase().getId();
        GroupStatus targetStatus = targetGroup.getStatus();

        if (isUnclassifiedGroup(targetGroup)) {
            throw new IllegalStateException("Cannot append to Unclassified group");
        }
        if (targetStatus == GroupStatus.PROCESSING || targetStatus == GroupStatus.CLASSIFYING) {
            throw new IllegalStateException("Cannot append to group in " + targetStatus + " status");
        }

        String workspaceId = targetGroup.getWorkspaceId();
        List<DocumentPage> allSourcePages = new ArrayList<>();

        if (hasSourceGroups) {
            // Mode 1: Collect pages from source groups
            List<DocumentGroup> sourceGroups = new ArrayList<>();
            for (String sourceGroupId : uniqueSourceIds) {
                DocumentGroup sourceGroup = documentGroupRepository.findById(sourceGroupId)
                    .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", sourceGroupId));

                if (!targetCaseId.equals(sourceGroup.getLegalCase().getId())) {
                    throw new IllegalArgumentException(
                            "Source group " + sourceGroupId + " does not belong to case " + targetCaseId);
                }
                if (isUnclassifiedGroup(sourceGroup)) {
                    throw new IllegalStateException("Cannot append from Unclassified group: " + sourceGroupId);
                }
                GroupStatus sourceStatus = sourceGroup.getStatus();
                if (sourceStatus == GroupStatus.PROCESSING || sourceStatus == GroupStatus.CLASSIFYING) {
                    throw new IllegalStateException(
                            "Cannot append from group in " + sourceStatus + " status: " + sourceGroupId);
                }
                sourceGroups.add(sourceGroup);
            }

            // Collect all visible mappings from source groups
            List<PageGroupMapping> allSourceMappings = new ArrayList<>();
            for (DocumentGroup sourceGroup : sourceGroups) {
                List<PageGroupMapping> groupMappings = pageGroupMappingRepository
                    .findVisibleMappingsByGroupIdOrdered(sourceGroup.getId());
                allSourceMappings.addAll(groupMappings);
            }

            // If both sourceGroupIds and pageIds provided, filter by mapping IDs
            if (hasPageIds) {
                Set<String> requestedMappingIdSet = new HashSet<>(pageIds);
                allSourceMappings = allSourceMappings.stream()
                    .filter(mapping -> requestedMappingIdSet.contains(mapping.getId()))
                    .toList();
            }

            // Extract pages from mappings
            for (PageGroupMapping mapping : allSourceMappings) {
                if (mapping.getPage() != null) {
                    allSourcePages.add(mapping.getPage());
                }
            }
        }
        else {
            // Mode 2: Look up mappings directly by mapping IDs (pageIds are
            // PageGroupMapping IDs)
            List<String> uniqueMappingIds = pageIds.stream().distinct().toList();
            List<PageGroupMapping> mappings = pageGroupMappingRepository.findMappingsByIds(uniqueMappingIds);
            Set<String> sourceGroupIdsFromMappings = new LinkedHashSet<>();

            // Validate all mappings belong to the same case and source-group constraints.
            for (PageGroupMapping mapping : mappings) {
                DocumentGroup sourceGroup = mapping.getGroup();

                if (!targetCaseId.equals(sourceGroup.getLegalCase().getId())) {
                    throw new IllegalArgumentException(
                            "Page mapping " + mapping.getId() + " does not belong to case " + targetCaseId);
                }
                if (targetGroupId.equals(sourceGroup.getId())) {
                    throw new IllegalArgumentException(
                            "Cannot append from target group itself via page mapping: " + mapping.getId());
                }
                GroupStatus sourceStatus = sourceGroup.getStatus();
                if (sourceStatus == GroupStatus.PROCESSING || sourceStatus == GroupStatus.CLASSIFYING) {
                    throw new IllegalStateException(
                            "Cannot append from group in " + sourceStatus + " status: " + sourceGroup.getId());
                }

                sourceGroupIdsFromMappings.add(sourceGroup.getId());
                if (mapping.getPage() != null) {
                    allSourcePages.add(mapping.getPage());
                }
            }

            uniqueSourceIds = sourceGroupIdsFromMappings.stream().toList();
        }

        List<String> uniquePageIds = hasPageIds ? pageIds.stream().distinct().toList() : List.of();

        if (allSourcePages.isEmpty()) {
            log.info("No visible pages to append to group {}", targetGroupId);
            int skippedCount = hasPageIds ? uniquePageIds.size() : 0;
            return AppendPagesResponse.builder()
                .groupId(targetGroupId)
                .appendedCount(0)
                .skippedCount(skippedCount)
                .totalPages(targetGroup.getTotalPages() != null ? targetGroup.getTotalPages() : 0)
                .sourceGroupIds(uniqueSourceIds)
                .status(targetGroup.getStatus().name())
                .build();
        }

        validateGroupPageCapacity(targetGroupId, allSourcePages.size(), "append pages");

        // Get current max order index in target group
        int currentMaxOrder = pageGroupMappingRepository.findMaxOrderIndexByGroupId(targetGroupId).orElse(-1);

        // Create secondary mappings for all source pages (duplicates allowed)
        List<PageGroupMapping> newMappings = new ArrayList<>();
        int skippedCount = hasPageIds ? uniquePageIds.size() - allSourcePages.size() : 0;
        for (DocumentPage page : allSourcePages) {
            currentMaxOrder++;
            PageGroupMapping mapping = PageGroupMapping.builder()
                .page(page)
                .group(targetGroup)
                .orderIndex(currentMaxOrder)
                .isPrimary(Boolean.FALSE)
                .workspaceId(workspaceId)
                .build();
            newMappings.add(mapping);
        }

        pageGroupMappingRepository.saveAll(newMappings);
        int appendedCount = newMappings.size();

        // Update total pages count (visible mappings only; excludes MOVED_OUT)
        long totalMappings = pageGroupMappingRepository.countVisibleByGroupId(targetGroupId);
        targetGroup.setTotalPages((int) totalMappings);

        // Transition to PENDING_REVIEW after append
        if (appendedCount > 0) {
            targetGroup.setPreviousStatus(targetStatus);
            targetGroup.setStatus(GroupStatus.PENDING_REVIEW);
            log.info("Group {} appended from {}, transitioning from {} to PENDING_REVIEW", targetGroupId,
                    uniqueSourceIds, targetStatus);
        }

        documentGroupRepository.save(targetGroup);
        log.info("Appended {} pages from groups {} to group {} ({} skipped)", appendedCount, uniqueSourceIds,
                targetGroupId, skippedCount);

        return AppendPagesResponse.builder()
            .groupId(targetGroupId)
            .appendedCount(appendedCount)
            .skippedCount(skippedCount)
            .totalPages((int) totalMappings)
            .sourceGroupIds(uniqueSourceIds)
            .status(targetGroup.getStatus().name())
            .build();
    }

    /**
     * Combine pages from multiple source groups into a NEW document group. Original
     * source groups remain unchanged - this creates a union/composite view.
     *
     * <p>
     * Use case: User selects multiple groups and wants to create a combined document for
     * submission, while preserving the original group organization.
     *
     * <p>
     * Note: "Combine" is used to distinguish from "Merge" which refers to merging pages
     * within a single group into a consolidated PDF.
     * @param caseId Case ID
     * @param request MultiSelectCombineRequest with source groups and optional page
     * ordering
     * @return MultiSelectCombineResponse with the new group details
     */
    @Transactional
    public MultiSelectCombineResponse combineMultipleGroups(String caseId, MultiSelectCombineRequest request) {
        List<String> sourceGroupIds = request.getSourceGroupIds();
        if (sourceGroupIds == null || sourceGroupIds.isEmpty()) {
            throw new IllegalArgumentException("Source group IDs cannot be empty");
        }

        // Deduplicate source group IDs (consistent with append behavior)
        List<String> uniqueSourceGroupIds = sourceGroupIds.stream().filter(Objects::nonNull).distinct().toList();

        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("LegalCase", "id", caseId));

        // Validate all source groups exist, belong to the same case, and are not in
        // processing state
        List<DocumentGroup> sourceGroups = new ArrayList<>();
        for (String sourceGroupId : uniqueSourceGroupIds) {
            DocumentGroup sourceGroup = documentGroupRepository.findById(sourceGroupId)
                .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "id", sourceGroupId));

            if (!caseId.equals(sourceGroup.getLegalCase().getId())) {
                throw new IllegalArgumentException(
                        "Source group " + sourceGroupId + " does not belong to case " + caseId);
            }

            if (isUnclassifiedGroup(sourceGroup)) {
                throw new IllegalStateException("Cannot combine from Unclassified group: " + sourceGroupId);
            }

            GroupStatus status = sourceGroup.getStatus();
            if (status == GroupStatus.PROCESSING || status == GroupStatus.CLASSIFYING) {
                throw new IllegalStateException("Cannot combine from group in " + status + " status: " + sourceGroupId);
            }

            sourceGroups.add(sourceGroup);
        }

        // Collect all pages from source groups (mapping-based, preserving group order,
        // duplicates allowed)
        List<DocumentPage> allPages = new ArrayList<>();
        for (DocumentGroup sourceGroup : sourceGroups) {
            List<PageGroupMapping> groupMappings = pageGroupMappingRepository
                .findVisibleMappingsByGroupIdOrdered(sourceGroup.getId());
            for (PageGroupMapping mapping : groupMappings) {
                DocumentPage page = mapping.getPage();
                if (page != null) {
                    allPages.add(page);
                }
            }
        }
        if (allPages.isEmpty()) {
            throw new IllegalStateException("No visible pages available to combine");
        }
        if (allPages.size() > MAX_PAGES_PER_GROUP) {
            throw new IllegalStateException("Let's keep it under " + MAX_PAGES_PER_GROUP
                    + ". The current selection exceeds our single-merge capacity.");
        }

        // Generate group name if not provided, normalize spaces to underscores
        String groupName = request.getName();
        if (groupName == null || groupName.isBlank()) {
            groupName = generateMergedGroupName(sourceGroups);
        }

        String workspaceId = sourceGroups.get(0).getWorkspaceId();

        // Create new document group with final totalPages
        DocumentGroup newGroup = DocumentGroup.builder()
            .legalCase(legalCase)
            .groupName(groupName)
            .systemGeneratedName(groupName)
            .suggestedCategory(DocumentCategory.ADDITIONAL)
            .documentType(DocumentType.ADDITIONAL_DOCUMENT)
            .status(GroupStatus.PENDING_REVIEW)
            .isUnclassified(false)
            .isEvidenceOnly(false)
            .totalPages(allPages.size())
            .mergedDocumentFilename(groupName)
            .build();
        newGroup.setWorkspaceId(workspaceId);

        DocumentGroup savedGroup = documentGroupRepository.save(newGroup);
        String newGroupId = savedGroup.getId();

        // Create secondary mappings for all pages in the new group (batch save)
        List<PageGroupMapping> newMappings = new ArrayList<>();
        int orderIndex = 0;
        for (DocumentPage page : allPages) {
            PageGroupMapping mapping = PageGroupMapping.builder()
                .page(page)
                .group(savedGroup)
                .orderIndex(orderIndex++)
                .isPrimary(Boolean.FALSE)
                .workspaceId(workspaceId)
                .build();
            newMappings.add(mapping);
        }
        pageGroupMappingRepository.saveAll(newMappings);

        log.info("Created combined group {} with {} pages from {} source groups", newGroupId, allPages.size(),
                uniqueSourceGroupIds.size());

        return MultiSelectCombineResponse.builder()
            .groupId(newGroupId)
            .groupName(groupName)
            .pageCount(allPages.size())
            .sourceGroupIds(uniqueSourceGroupIds)
            .status(savedGroup.getStatus().name())
            .build();
    }

    /**
     * Generate a name for a merged group based on source groups.
     */
    private String generateMergedGroupName(List<DocumentGroup> sourceGroups) {
        if (sourceGroups.size() == 1) {
            return sourceGroups.get(0).getDisplayName() + " (Copy)";
        }

        // Collect unique category names
        List<String> categoryNames = sourceGroups.stream()
            .map(g -> g.getEffectiveCategory() != null ? toSystemName(g.getEffectiveCategory().getDisplayName())
                    : "Documents")
            .distinct()
            .limit(3) // Limit to avoid very long names
            .collect(Collectors.toList());

        if (categoryNames.size() == 1) {
            return "Combined " + categoryNames.get(0);
        }
        else if (categoryNames.size() == 2) {
            return categoryNames.get(0) + " & " + categoryNames.get(1);
        }
        else {
            return "Combined Documents";
        }
    }

    public void validateGroupPageCapacity(String groupId, int additionalPages, String operationName) {
        if (additionalPages <= 0) {
            return;
        }

        DocumentGroup group = documentGroupRepository.findById(groupId).orElse(null);
        if (isUnclassifiedGroup(group)) {
            return;
        }

        long currentPages = pageGroupMappingRepository.countVisibleByGroupId(groupId);
        long totalPages = currentPages + additionalPages;
        if (totalPages > MAX_PAGES_PER_GROUP) {
            throw new IllegalStateException("Let's keep it under " + MAX_PAGES_PER_GROUP
                    + ". The current selection exceeds our single-merge capacity.");
        }
    }

}
