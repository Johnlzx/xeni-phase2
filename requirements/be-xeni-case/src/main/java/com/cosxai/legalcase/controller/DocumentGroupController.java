package com.cosxai.legalcase.controller;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.client.storage.CachingStorageService;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.dto.documentpage.AppendGroupRequest;
import com.cosxai.legalcase.dto.documentpage.AppendPagesResponse;
import com.cosxai.legalcase.dto.documentpage.CreateGroupRequest;
import com.cosxai.legalcase.dto.documentpage.DocumentGroupResponse;
import com.cosxai.legalcase.dto.documentpage.GroupTemplateResponse;
import com.cosxai.legalcase.dto.documentpage.MergeGroupRequest;
import com.cosxai.legalcase.dto.documentpage.MergeGroupResponse;
import com.cosxai.legalcase.dto.documentpage.MultiSelectCombineRequest;
import com.cosxai.legalcase.dto.documentpage.MultiSelectCombineResponse;
import com.cosxai.legalcase.dto.documentpage.PageReorderRequest;
import com.cosxai.legalcase.dto.documentpage.PageThumbnailResponse;
import com.cosxai.legalcase.dto.documentpage.RenameGroupDisplayNameRequest;
import com.cosxai.legalcase.dto.documentpage.RenameGroupRequest;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.DocumentPageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * REST API Controller for Document Group Management.
 * <p>
 * Provides endpoints for managing document groups within a legal case:
 * <ul>
 * <li>CRUD operations on document groups</li>
 * <li>Group templates for creating new groups</li>
 * <li>Page listing and reordering within groups</li>
 * <li>Document assignment to groups</li>
 * </ul>
 * </p>
 *
 * @see DocumentGroupService
 * @see DocumentPageService
 */
@RestController
@RequestMapping(value = "/cases/{caseId}/document-groups", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Document Groups", description = "APIs for managing document groups within a case. "
        + "Groups are containers that organize related documents by type (e.g., Bank Statements, Passport).")
public class DocumentGroupController {

    private final DocumentPageService documentPageService;

    private final DocumentGroupService documentGroupService;

    private final DocumentGroupRepository documentGroupRepository;

    private final PageGroupMappingRepository pageGroupMappingRepository;

    private final LegalCaseRepository legalCaseRepository;

    private final StorageClient storageClient;

    private final CachingStorageService cachingStorageService;

    // ========================================================================
    // Group CRUD Operations
    // ========================================================================

    @GetMapping
    @Operation(summary = "List document groups",
            description = "Retrieves all document groups for a case with summary information including "
                    + "document counts, status, and classification details.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Document groups retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            array = @ArraySchema(schema = @Schema(implementation = DocumentGroupResponse.class)))),
            @ApiResponse(responseCode = "401", description = "Unauthorized - Invalid or missing authentication token",
                    content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden - No access to workspace", content = @Content),
            @ApiResponse(responseCode = "404", description = "Case not found", content = @Content) })
    public ResponseEntity<List<DocumentGroupResponse>> listGroups(@Parameter(description = "Case ID", required = true,
            example = "705ffe95-84e9-4888-9175-d92ad2581db8") @PathVariable String caseId) {

        log.info("Listing document groups for case: {}", caseId);

        // === P0 Optimization: Batch loading to eliminate N+1 queries ===

        // Step 1: Load all groups (without pages to avoid Cartesian product)
        List<DocumentGroup> groups = documentGroupRepository.findAllByCaseId(caseId);
        if (groups.isEmpty()) {
            return ResponseEntity.ok(Collections.emptyList());
        }

        // Step 2: Batch load VISIBLE page mappings for all groups using PageGroupMapping
        // This excludes pages that have been moved out (have PENDING mapping in another
        // group)
        List<String> groupIds = groups.stream().map(DocumentGroup::getId).toList();
        List<PageGroupMapping> allMappings = pageGroupMappingRepository
            .findVisibleMappingsForDisplayByGroupIds(groupIds);

        // Step 3: Group mappings by groupId for O(1) lookup
        Map<String, List<PageGroupMapping>> mappingsByGroupId = allMappings.stream()
            .collect(Collectors.groupingBy(m -> m.getGroup().getId()));

        // Step 4: Extract all pages from mappings for storage info batch fetch
        List<DocumentPage> allPages = allMappings.stream().map(PageGroupMapping::getPage).toList();

        // Step 5: Batch fetch ALL storage info in ONE call
        List<String> allStorageIds = collectStorageIds(allPages);
        Map<String, CloudFileResponse> storageFileMap = getStorageFileInfo(allStorageIds);

        // Step 6: Batch fetch source group names for PENDING mappings (cross-group moves)
        Set<String> sourceGroupIds = allMappings.stream()
            .filter(m -> m.getMoveStatus() == PageMoveStatus.PENDING_IN && m.getSourceMapping() != null)
            .map(m -> m.getSourceMapping().getGroup().getId())
            .collect(Collectors.toSet());
        Map<String, String> sourceGroupNameMap = resolveTargetGroupNames(sourceGroupIds);

        // Step 7: Build responses and sort by createdAt ASC, UNCLASSIFIED always last
        List<DocumentGroupResponse> responses = groups.stream()
            .map(group -> toGroupResponseOptimizedWithMappings(group, mappingsByGroupId, storageFileMap,
                    sourceGroupNameMap))
            .sorted(this::compareGroupsForDisplay)
            .collect(Collectors.toList());

        return ResponseEntity.ok(responses);
    }

    /**
     * Sort groups by createdAt ASC, with UNCLASSIFIED always last.
     */
    private int compareGroupsForDisplay(DocumentGroupResponse a, DocumentGroupResponse b) {
        boolean aUnclassified = "UNCLASSIFIED".equals(a.getDocumentCategory());
        boolean bUnclassified = "UNCLASSIFIED".equals(b.getDocumentCategory());
        if (aUnclassified != bUnclassified) {
            return aUnclassified ? 1 : -1;
        }
        return a.getCreatedAt().compareTo(b.getCreatedAt());
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Create document group", description = "Creates a new empty document group from a template. "
            + "If a group with the same document type already exists, a sequence number will be appended (e.g., 'Bank Statement 2').")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Group created successfully",
                    content = @Content(schema = @Schema(implementation = DocumentGroupResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid document type or request body",
                    content = @Content),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content) })
    public ResponseEntity<DocumentGroupResponse> createGroup(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Group creation request",
                    required = true, content = @Content(schema = @Schema(
                            implementation = CreateGroupRequest.class))) @Valid @RequestBody CreateGroupRequest request) {

        log.info("Creating group from template: {} for case: {}", request.getDocumentType(), caseId);

        DocumentType documentType;
        try {
            documentType = DocumentType.valueOf(request.getDocumentType().toUpperCase());
        }
        catch (IllegalArgumentException e) {
            log.warn("Invalid document type: {}", request.getDocumentType());
            return ResponseEntity.badRequest().build();
        }

        DocumentGroup group = documentGroupService.createGroupFromTemplate(caseId, documentType,
                request.getCustomName());

        return ResponseEntity.status(HttpStatus.CREATED).body(toGroupResponse(group));
    }

    @DeleteMapping("/{groupId}")
    @Operation(summary = "Delete document group",
            description = "Deletes an empty document group. Groups containing documents cannot be deleted.")
    @ApiResponses({ @ApiResponse(responseCode = "204", description = "Group deleted successfully"),
            @ApiResponse(responseCode = "400", description = "Group is not empty or cannot be deleted",
                    content = @Content),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content),
            @ApiResponse(responseCode = "404", description = "Group not found", content = @Content) })
    public ResponseEntity<Void> deleteGroup(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Group ID to delete", required = true) @PathVariable String groupId) {

        log.info("Deleting group: {} in case: {}", groupId, caseId);

        try {
            documentGroupService.deleteGroup(groupId);
            return ResponseEntity.noContent().build();
        }
        catch (IllegalStateException e) {
            log.warn("Cannot delete group {}: {}", groupId, e.getMessage());
            return ResponseEntity.badRequest().build();
        }
    }

    @PatchMapping(value = "/{groupId}/filename", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Rename merged document filename",
            description = "Updates the merged document filename for a group. "
                    + "This filename will be used when the group is merged into a PDF. "
                    + "Unclassified groups cannot be renamed.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Filename updated successfully",
                    content = @Content(schema = @Schema(implementation = DocumentGroupResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid filename or unclassified group",
                    content = @Content),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content),
            @ApiResponse(responseCode = "404", description = "Group not found", content = @Content) })
    public ResponseEntity<DocumentGroupResponse> renameGroupFilename(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Group ID to rename", required = true) @PathVariable String groupId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "New filename for the merged document",
                    required = true, content = @Content(schema = @Schema(
                            implementation = RenameGroupRequest.class))) @Valid @RequestBody RenameGroupRequest request) {

        log.info("Renaming merged document filename for group: {} to: {}", groupId, request.getFilename());

        try {
            DocumentGroup group = documentGroupService.renameMergedDocumentFilename(groupId, request.getFilename());
            return ResponseEntity.ok(toGroupResponse(group));
        }
        catch (IllegalStateException | IllegalArgumentException e) {
            log.warn("Cannot rename group {}: {}", groupId, e.getMessage());
            return ResponseEntity.badRequest().build();
        }
    }

    @PatchMapping(value = "/{groupId}/display-name", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Rename group display name",
            description = "Updates the display name for a group. This is case-specific and does not affect "
                    + "classification, grouping logic, or downstream automation. "
                    + "Unclassified groups cannot be renamed.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Display name updated successfully",
                    content = @Content(schema = @Schema(implementation = DocumentGroupResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid name or unclassified group", content = @Content),
            @ApiResponse(responseCode = "404", description = "Group not found", content = @Content) })
    public ResponseEntity<DocumentGroupResponse> renameGroupDisplayName(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Group ID to rename", required = true) @PathVariable String groupId,
            @Valid @RequestBody RenameGroupDisplayNameRequest request) {

        log.info("Renaming display name for group: {} to: '{}'", groupId, request.getDisplayName());

        try {
            DocumentGroup group = documentGroupService.renameGroupDisplayName(groupId, request.getDisplayName());
            return ResponseEntity.ok(toGroupResponse(group));
        }
        catch (IllegalStateException | IllegalArgumentException e) {
            log.warn("Cannot rename group {}: {}", groupId, e.getMessage());
            return ResponseEntity.badRequest().build();
        }
    }

    @DeleteMapping("/{groupId}/display-name")
    @Operation(summary = "Revert group display name to default",
            description = "Removes the custom display name and reverts to the system-generated default name.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Display name reverted to default",
                    content = @Content(schema = @Schema(implementation = DocumentGroupResponse.class))),
            @ApiResponse(responseCode = "404", description = "Group not found", content = @Content) })
    public ResponseEntity<DocumentGroupResponse> revertGroupDisplayName(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Group ID to revert", required = true) @PathVariable String groupId) {

        log.info("Reverting display name for group: {} to system default", groupId);

        DocumentGroup group = documentGroupService.revertGroupDisplayName(groupId);
        return ResponseEntity.ok(toGroupResponse(group));
    }

    @PostMapping(value = "/{groupId}/merge", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Merge group pages into PDF",
            description = "Merges all pages in a document group into a single consolidated PDF file. "
                    + "This is typically done before submitting documents to UK government systems. "
                    + "The merged PDF will be compressed to meet UK gov file size limits (6MB). "
                    + "Unclassified groups cannot be merged - documents must be classified first.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pages merged successfully",
                    content = @Content(schema = @Schema(implementation = MergeGroupResponse.class))),
            @ApiResponse(responseCode = "400", description = "Cannot merge - group is unclassified or empty",
                    content = @Content),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content),
            @ApiResponse(responseCode = "404", description = "Group not found", content = @Content),
            @ApiResponse(responseCode = "500", description = "Merge operation failed", content = @Content) })
    public ResponseEntity<MergeGroupResponse> mergeGroup(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Group ID to merge", required = true) @PathVariable String groupId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Optional merge configuration",
                    content = @Content(schema = @Schema(implementation = MergeGroupRequest.class))) @RequestBody(
                            required = false) MergeGroupRequest request) {

        log.info("Merging group: {} in case: {}", groupId, caseId);

        try {
            MergeGroupResponse response = documentGroupService.mergeGroup(groupId,
                    request != null ? request.getConfirmedCategory() : null,
                    request != null ? request.getIsEvidence() : null);

            return ResponseEntity.ok(response);
        }
        catch (IllegalStateException e) {
            log.warn("Cannot merge group {}: {}", groupId, e.getMessage());
            return ResponseEntity.badRequest().build();
        }
    }

    // ========================================================================
    // Page Append & Multi-Select Merge (R6)
    // ========================================================================

    @PostMapping(value = "/{groupId}/append", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Append pages to a group",
            description = "Appends pages from one or more source document groups to the target group. "
                    + "By default, ALL visible pages from the source groups are appended. "
                    + "If pageIds is provided, only those specific pages are appended. "
                    + "Pages are added as secondary (non-primary) mappings, meaning they remain in their "
                    + "original group while also appearing in the target group. "
                    + "Duplicate pages are silently skipped. "
                    + "All source groups and the target group must NOT be in PROCESSING or CLASSIFYING status. "
                    + "After append, the target group status becomes PENDING_REVIEW.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pages appended successfully",
                    content = @Content(schema = @Schema(implementation = AppendPagesResponse.class))),
            @ApiResponse(responseCode = "400",
                    description = "Invalid request - groups in processing state or validation error",
                    content = @Content),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content),
            @ApiResponse(responseCode = "404", description = "Group not found", content = @Content) })
    public ResponseEntity<AppendPagesResponse> appendGroupToGroup(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Target group ID to append pages to",
                    required = true) @PathVariable String groupId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Source groups and optional page IDs to append", required = true,
                    content = @Content(schema = @Schema(
                            implementation = AppendGroupRequest.class))) @Valid @RequestBody AppendGroupRequest request) {

        log.info("Appending from {} source groups ({} explicit pages) to group {} in case: {}",
                request.getSourceGroupIds() == null ? 0 : request.getSourceGroupIds().size(),
                request.getPageIds() == null ? 0 : request.getPageIds().size(), groupId, caseId);

        // Validate target group belongs to case
        if (!documentGroupRepository.existsByIdAndLegalCaseId(groupId, caseId)) {
            throw new ResourceNotFoundException("DocumentGroup", "id", groupId);
        }

        var response = documentGroupService.appendGroupToGroup(groupId, request.getSourceGroupIds(),
                request.getPageIds());
        return ResponseEntity.ok(response);
    }

    @PostMapping(value = "/combine", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Multi-select merge groups",
            description = "Creates a NEW document group containing pages from multiple source groups. "
                    + "Original source groups remain unchanged - this creates a composite/union view. "
                    + "Pages are added as secondary mappings so they still belong to their original groups. "
                    + "Useful when users want to combine documents from different categories for submission.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Combined group created successfully",
                    content = @Content(schema = @Schema(implementation = MultiSelectCombineResponse.class))),
            @ApiResponse(responseCode = "400",
                    description = "Invalid request - missing source groups or validation error", content = @Content),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content),
            @ApiResponse(responseCode = "404", description = "Source group not found", content = @Content) })
    public ResponseEntity<MultiSelectCombineResponse> multiGroupCombine(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Multi-select combine request",
                    required = true, content = @Content(schema = @Schema(
                            implementation = MultiSelectCombineRequest.class))) @Valid @RequestBody MultiSelectCombineRequest request) {

        log.info("Multi-select combine: {} groups in case: {}", request.getSourceGroupIds().size(), caseId);

        var response = documentGroupService.combineMultipleGroups(caseId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // ========================================================================
    // Group Templates
    // ========================================================================

    @GetMapping("/templates")
    @Operation(summary = "List group templates",
            description = "Retrieves available document type templates that can be used to create new groups. "
                    + "Templates define the document types supported by the system.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Templates retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            array = @ArraySchema(schema = @Schema(implementation = GroupTemplateResponse.class)))),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content) })
    public ResponseEntity<List<GroupTemplateResponse>> listGroupTemplates(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId) {

        log.debug("Listing group templates for case: {}", caseId);

        // Get document types appropriate for the visa type
        List<GroupTemplateResponse> templates = Arrays.stream(DocumentType.values())
            .filter(dt -> dt != DocumentType.UNCLASSIFIED)
            .map(dt -> GroupTemplateResponse.builder()
                .documentType(dt.name())
                .displayName(dt.getDisplayName())
                .description(dt.getDescription())
                .build())
            .toList();

        return ResponseEntity.ok(templates);
    }

    // ========================================================================
    // Page Queries
    // ========================================================================

    @GetMapping("/pages/{pageId}")
    @Operation(summary = "Get page details",
            description = "Retrieves details for a single page including full-size image URL.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page retrieved successfully",
                    content = @Content(schema = @Schema(implementation = PageThumbnailResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content),
            @ApiResponse(responseCode = "404", description = "Page not found", content = @Content) })
    public ResponseEntity<PageThumbnailResponse> getPage(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Page ID", required = true) @PathVariable String pageId) {

        log.info("Getting page: {}", pageId);

        // pageId is now a mapping ID - look up via mapping repository
        return pageGroupMappingRepository.findByIdWithPageAndSourceDocument(pageId).map(mapping -> {
            DocumentPage page = mapping.getPage();
            Map<String, CloudFileResponse> storageFileMap = getStorageFileInfo(collectStorageIds(List.of(page)));

            // Resolve source group name for PENDING mappings
            Map<String, String> sourceGroupNameMap = Collections.emptyMap();
            if (mapping.getMoveStatus() == PageMoveStatus.PENDING_IN && mapping.getSourceMapping() != null) {
                String sourceGroupId = mapping.getSourceMapping().getGroup().getId();
                sourceGroupNameMap = resolveTargetGroupNames(Set.of(sourceGroupId));
            }

            return ResponseEntity.ok(toPageThumbnailResponseFromMapping(mapping, storageFileMap, sourceGroupNameMap));
        }).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/pages")
    @Operation(summary = "List pages by document",
            description = "Retrieves all pages extracted from a specific document, ordered by page index.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pages retrieved successfully",
                    content = @Content(
                            array = @ArraySchema(schema = @Schema(implementation = PageThumbnailResponse.class)))),
            @ApiResponse(responseCode = "400", description = "documentId parameter is required", content = @Content),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content),
            @ApiResponse(responseCode = "404", description = "Document not found", content = @Content) })
    public ResponseEntity<List<PageThumbnailResponse>> listPagesByDocument(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Document ID to filter pages", required = true) @RequestParam String documentId) {

        log.info("Listing pages for document: {}", documentId);

        List<DocumentPage> pages = documentPageService.getPagesByDocumentWithSourceDocument(documentId);

        Map<String, CloudFileResponse> storageFileMap = getStorageFileInfo(collectStorageIds(pages));

        // Batch-resolve mappings for consistent pageId and mapping-based fields.
        // Prefer primary mapping when available.
        List<String> physicalPageIds = pages.stream().map(DocumentPage::getId).toList();
        List<PageGroupMapping> mappings = physicalPageIds.isEmpty() ? List.of()
                : pageGroupMappingRepository.findMappingsByPageIdsPreferPrimary(physicalPageIds);
        Map<String, PageGroupMapping> mappingByPageId = new LinkedHashMap<>();
        for (PageGroupMapping mapping : mappings) {
            String physicalPageId = mapping.getPage() != null ? mapping.getPage().getId() : null;
            if (physicalPageId != null) {
                mappingByPageId.putIfAbsent(physicalPageId, mapping);
            }
        }
        if (mappingByPageId.size() < physicalPageIds.size()) {
            log.warn("Document {} has {} pages without mapping; falling back to physical page IDs for those pages",
                    documentId, physicalPageIds.size() - mappingByPageId.size());
        }

        List<PageThumbnailResponse> responses = pages.stream().map(page -> {
            CloudFileResponse thumbnailFile = page.getThumbnailStorageId() != null
                    ? storageFileMap.get(page.getThumbnailStorageId()) : null;
            CloudFileResponse fullImageFile = page.getStorageId() != null ? storageFileMap.get(page.getStorageId())
                    : null;

            String thumbnailUrl = thumbnailFile != null ? thumbnailFile.getStoragePath() : null;
            String fullImageUrl = fullImageFile != null ? fullImageFile.getStoragePath() : null;
            Long size = fullImageFile != null ? fullImageFile.getFileSize() : null;

            // Use primary mapping for consistent data (mapping is source of truth)
            PageGroupMapping mapping = mappingByPageId.get(page.getId());
            String mappingId = mapping != null ? mapping.getId() : page.getId();
            Integer orderIndex = mapping != null ? mapping.getOrderIndex() : page.getGroupOrderIndex();
            PageMoveStatus moveStatus = mapping != null ? mapping.getMoveStatus() : PageMoveStatus.NONE;
            boolean canRevert = mapping != null && mapping.canRevert();

            return PageThumbnailResponse.builder()
                .pageId(mappingId)
                .physicalPageId(page.getId())
                .pageIndex(page.getPageIndex())
                .groupOrderIndex(orderIndex)
                .thumbnailUrl(thumbnailUrl)
                .fullImageUrl(fullImageUrl)
                .sourceDocumentId(page.getSourceDocumentId())
                .sourceFileName(page.getSourceFileName())
                .sourceDocumentStorageId(page.getSourceDocumentStorageId())
                .displayLabel(page.getDisplayLabel())
                .size(size)
                .moveStatus(moveStatus)
                .canRevert(canRevert)
                .build();
        }).collect(Collectors.toList());

        return ResponseEntity.ok(responses);
    }

    // ========================================================================
    // Group Pages Operations
    // ========================================================================

    @GetMapping("/{groupId}/pages")
    @Operation(summary = "List pages in group",
            description = "Retrieves pages assigned to a document group, ordered by their group order index. "
                    + "Pages include thumbnail URLs and metadata for UI rendering. "
                    + "Use includePlaceholders=true to include MOVED_OUT placeholders for detailed view.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pages retrieved successfully",
                    content = @Content(
                            array = @ArraySchema(schema = @Schema(implementation = PageThumbnailResponse.class)))),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content),
            @ApiResponse(responseCode = "404", description = "Group not found", content = @Content) })
    public ResponseEntity<List<PageThumbnailResponse>> listGroupPages(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Group ID", required = true) @PathVariable String groupId,
            @Parameter(description = "Include MOVED_OUT placeholders for detailed view",
                    example = "false") @RequestParam(defaultValue = "true") boolean includePlaceholders) {

        log.info("Listing pages for group: {}, includePlaceholders: {}", groupId, includePlaceholders);

        // Use mapping-based approach for consistent pageId = mapping.id semantics
        List<String> groupIds = List.of(groupId);
        List<PageGroupMapping> mappings;
        if (includePlaceholders) {
            // All mappings including those with MOVED_OUT (for detailed view)
            mappings = pageGroupMappingRepository.findByGroupIdsWithSourceDocumentOrdered(groupIds);
        }
        else {
            // Visible mappings only (excludes MOVED_OUT)
            mappings = pageGroupMappingRepository.findVisibleMappingsForDisplayByGroupIds(groupIds);
        }

        // Extract pages for storage info batch fetch
        List<DocumentPage> pages = mappings.stream().map(PageGroupMapping::getPage).toList();

        // Batch fetch storage info (paths + sizes) for all pages
        Map<String, CloudFileResponse> storageFileMap = getStorageFileInfo(collectStorageIds(pages));

        // Batch fetch source group names for PENDING mappings
        Set<String> sourceGroupIds = mappings.stream()
            .filter(m -> m.getMoveStatus() == PageMoveStatus.PENDING_IN && m.getSourceMapping() != null)
            .map(m -> m.getSourceMapping().getGroup().getId())
            .collect(Collectors.toSet());
        Map<String, String> sourceGroupNameMap = resolveTargetGroupNames(sourceGroupIds);

        List<PageThumbnailResponse> responses = mappings.stream()
            .map(mapping -> toPageThumbnailResponseFromMapping(mapping, storageFileMap, sourceGroupNameMap))
            .collect(Collectors.toList());

        return ResponseEntity.ok(responses);
    }

    @PutMapping(value = "/{groupId}/pages/reorder", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Reorder and move pages",
            description = "Updates the order of pages within a group and/or moves pages between groups. "
                    + "Supports drag-drop reordering within a single group and cross-group page moves. "
                    + "This order determines the sequence when merging pages into a single PDF for UK government submission.")
    @ApiResponses({ @ApiResponse(responseCode = "204", description = "Pages reordered/moved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request - page or group not found",
                    content = @Content),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content),
            @ApiResponse(responseCode = "404", description = "Group or page not found", content = @Content) })
    public ResponseEntity<Void> reorderPages(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(description = "Default target group ID (used when targetGroupId is not specified in request)",
                    required = true) @PathVariable String groupId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Page order updates with optional cross-group moves", required = true,
                    content = @Content(schema = @Schema(
                            implementation = PageReorderRequest.class))) @Valid @RequestBody PageReorderRequest request) {

        if (!documentGroupRepository.existsByIdAndLegalCaseId(groupId, caseId)) {
            throw new ResourceNotFoundException("DocumentGroup", "id", groupId);
        }

        // pageIds are now mapping IDs - validate via mapping repository
        List<String> mappingIds = request.getPageOrders()
            .stream()
            .map(PageReorderRequest.PageOrder::getPageId)
            .collect(Collectors.toList());

        long mappingCount = pageGroupMappingRepository.countByIdInAndCaseId(mappingIds, caseId);
        if (mappingCount != mappingIds.size()) {
            throw new ResourceNotFoundException("PageGroupMapping", "caseId", caseId);
        }

        Set<String> targetGroupIds = request.getPageOrders()
            .stream()
            .map(PageReorderRequest.PageOrder::getTargetGroupId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        if (!targetGroupIds.isEmpty()) {
            long groupCount = documentGroupRepository.countByIdInAndCaseId(new ArrayList<>(targetGroupIds), caseId);
            if (groupCount != targetGroupIds.size()) {
                throw new ResourceNotFoundException("DocumentGroup", "caseId", caseId);
            }
        }

        log.info("Processing {} page reorder/move operations, default group: {}", request.getPageOrders().size(),
                groupId);

        // Convert to unified PageMoveUpdate, using path groupId as default if
        // targetGroupId not specified. pageId is now a mapping ID.
        List<DocumentPageService.PageMoveUpdate> updates = request.getPageOrders()
            .stream()
            .map(po -> new DocumentPageService.PageMoveUpdate(po.getPageId(),
                    po.getTargetGroupId() != null ? po.getTargetGroupId() : groupId, po.getNewOrderIndex()))
            .collect(Collectors.toList());

        documentPageService.reorderAndMovePages(updates);

        return ResponseEntity.noContent().build();
    }

    // ========================================================================
    // Helper Methods
    // ========================================================================

    /**
     * Optimized version of toGroupResponse that uses PageGroupMapping. Uses mapping-based
     * approach for proper ManyToMany support.
     */
    private DocumentGroupResponse toGroupResponseOptimizedWithMappings(DocumentGroup group,
            Map<String, List<PageGroupMapping>> mappingsByGroupId, Map<String, CloudFileResponse> storageFileMap,
            Map<String, String> sourceGroupNameMap) {

        // Get pre-loaded mappings for this group
        List<PageGroupMapping> mappings = mappingsByGroupId.getOrDefault(group.getId(), Collections.emptyList());

        // Sort by orderIndex and build page responses
        List<PageThumbnailResponse> pageResponses = mappings.stream()
            .sorted(Comparator.comparingInt(PageGroupMapping::getOrderIndex))
            .map(mapping -> toPageThumbnailResponseFromMapping(mapping, storageFileMap, sourceGroupNameMap))
            .collect(Collectors.toList());

        // Count PENDING mappings (for NEW badge display - pages moved into this group)
        int pendingInCount = (int) mappings.stream()
            .filter(m -> m.getMoveStatus() == PageMoveStatus.PENDING_IN)
            .count();

        String displayName = group.getDisplayName();
        String documentCategory = group.getEffectiveCategory() != null ? group.getEffectiveCategory().name() : null;

        return DocumentGroupResponse.builder()
            .id(group.getId())
            .documentCategory(documentCategory)
            .documentType(group.getDocumentType() != null ? group.getDocumentType().name() : null)
            .displayName(displayName)
            .status(group.getStatus())
            .mergedDocumentFilename(group.getMergedDocumentFilename())
            .mergedDocumentStorageId(group.getMergedDocumentStorageId())
            .mergedDocumentSize(group.getMergedDocumentSize())
            .totalPages(mappings.size())
            .pages(pageResponses)
            .isEvidenceOnly(Boolean.TRUE.equals(group.getIsEvidenceOnly()))
            .classificationConfidence(group.getClassificationConfidence())
            .systemGeneratedName(group.getSystemGeneratedName())
            .hasCustomName(group.hasCustomName())
            .newPageCount(pendingInCount)
            .movedOutPageCount(0) // No MOVED_OUT concept with mapping-based approach
            .source(group.getSource())
            .createdAt(group.getCreatedAt())
            .build();
    }

    /**
     * Convert PageGroupMapping to PageThumbnailResponse.
     */
    private PageThumbnailResponse toPageThumbnailResponseFromMapping(PageGroupMapping mapping,
            Map<String, CloudFileResponse> storageFileMap, Map<String, String> sourceGroupNameMap) {

        DocumentPage page = mapping.getPage();

        CloudFileResponse thumbnailFile = page.getThumbnailStorageId() != null
                ? storageFileMap.get(page.getThumbnailStorageId()) : null;
        CloudFileResponse fullImageFile = page.getStorageId() != null ? storageFileMap.get(page.getStorageId()) : null;

        String thumbnailUrl = thumbnailFile != null ? thumbnailFile.getStoragePath() : null;
        String fullImageUrl = fullImageFile != null ? fullImageFile.getStoragePath() : null;
        Long size = fullImageFile != null ? fullImageFile.getFileSize() : null;

        // For PENDING mappings, show the source group name
        String sourceGroupName = null;
        String sourceGroupId = null;
        if (mapping.getMoveStatus() == PageMoveStatus.PENDING_IN && mapping.getSourceMapping() != null) {
            sourceGroupId = mapping.getSourceMapping().getGroup().getId();
            sourceGroupName = sourceGroupNameMap.get(sourceGroupId);
        }

        // Determine move status for UI based on mapping status
        PageMoveStatus displayMoveStatus = mapping.getMoveStatus();

        return PageThumbnailResponse.builder()
            .pageId(mapping.getId())
            .physicalPageId(page.getId())
            .pageIndex(page.getPageIndex())
            .groupOrderIndex(mapping.getOrderIndex())
            .thumbnailUrl(thumbnailUrl)
            .fullImageUrl(fullImageUrl)
            .sourceDocumentId(page.getSourceDocumentId())
            .sourceFileName(page.getSourceFileName())
            .sourceDocumentStorageId(page.getSourceDocumentStorageId())
            .displayLabel(page.getDisplayLabel())
            .size(size)
            // Move status fields for mapping-based approach
            .moveStatus(displayMoveStatus)
            .targetGroupName(sourceGroupName) // Shows source group for PENDING_IN
            .targetGroupId(sourceGroupId)
            .canRevert(mapping.canRevert())
            .build();
    }

    /**
     * Batch resolves target group IDs to display names. Uses single database query
     * instead of N queries.
     */
    private Map<String, String> resolveTargetGroupNames(Set<String> targetGroupIds) {
        if (targetGroupIds == null || targetGroupIds.isEmpty()) {
            return Collections.emptyMap();
        }

        List<Object[]> results = documentGroupRepository.findCategoriesByIds(targetGroupIds);
        Map<String, String> nameMap = new HashMap<>();
        for (Object[] row : results) {
            String groupId = (String) row[0];
            DocumentType.DocumentCategory category = (DocumentType.DocumentCategory) row[1];
            String displayName = category != null ? category.getDisplayName() : "Unknown";
            nameMap.put(groupId, displayName);
        }
        return nameMap;
    }

    private DocumentGroupResponse toGroupResponse(DocumentGroup group) {
        // Use mapping-based approach for consistent pageId = mapping.id semantics
        List<String> groupIds = List.of(group.getId());
        List<PageGroupMapping> mappings = pageGroupMappingRepository.findVisibleMappingsForDisplayByGroupIds(groupIds);

        // Extract pages from mappings for storage info batch fetch
        List<DocumentPage> allPages = mappings.stream().map(PageGroupMapping::getPage).toList();

        // Batch fetch storage info (paths + sizes) for all pages
        Map<String, CloudFileResponse> storageFileMap = getStorageFileInfo(collectStorageIds(allPages));

        // Batch fetch source group names for PENDING mappings
        Set<String> sourceGroupIds = mappings.stream()
            .filter(m -> m.getMoveStatus() == PageMoveStatus.PENDING_IN && m.getSourceMapping() != null)
            .map(m -> m.getSourceMapping().getGroup().getId())
            .collect(Collectors.toSet());
        Map<String, String> sourceGroupNameMap = resolveTargetGroupNames(sourceGroupIds);

        // Sort by orderIndex and build page responses
        List<PageThumbnailResponse> pageResponses = mappings.stream()
            .sorted(Comparator.comparingInt(PageGroupMapping::getOrderIndex))
            .map(mapping -> toPageThumbnailResponseFromMapping(mapping, storageFileMap, sourceGroupNameMap))
            .collect(Collectors.toList());

        // Count PENDING mappings (for NEW badge display)
        int pendingInCount = (int) mappings.stream()
            .filter(m -> m.getMoveStatus() == PageMoveStatus.PENDING_IN)
            .count();

        String displayName = group.getDisplayName();
        String documentCategory = group.getEffectiveCategory() != null ? group.getEffectiveCategory().name() : null;

        return DocumentGroupResponse.builder()
            .id(group.getId())
            .documentCategory(documentCategory)
            .documentType(group.getDocumentType() != null ? group.getDocumentType().name() : null)
            .displayName(displayName)
            .status(group.getStatus())
            .mergedDocumentFilename(group.getMergedDocumentFilename())
            .mergedDocumentStorageId(group.getMergedDocumentStorageId())
            .mergedDocumentSize(group.getMergedDocumentSize())
            .totalPages(mappings.size())
            .pages(pageResponses)
            .isEvidenceOnly(Boolean.TRUE.equals(group.getIsEvidenceOnly()))
            .classificationConfidence(group.getClassificationConfidence())
            .systemGeneratedName(group.getSystemGeneratedName())
            .hasCustomName(group.hasCustomName())
            .newPageCount(pendingInCount)
            .movedOutPageCount(0)
            .source(group.getSource())
            .build();
    }

    /**
     * Fetches storage file info (path and size) for a list of storage IDs. Supports
     * batching to avoid overwhelming the storage service with large requests.
     * @param storageIds list of storage IDs to resolve
     * @return map of storageId -> CloudFileResponse
     */
    private Map<String, CloudFileResponse> getStorageFileInfo(List<String> storageIds) {
        if (storageIds == null || storageIds.isEmpty()) {
            return Collections.emptyMap();
        }

        // Filter out null values and deduplicate
        List<String> validIds = storageIds.stream().filter(Objects::nonNull).distinct().toList();

        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }

        try {
            return cachingStorageService.getFileDetailsWithCache(validIds);
        }
        catch (Exception e) {
            log.error("Failed to fetch storage info for {} files: {}", validIds.size(), e.getMessage());
            return Collections.emptyMap();
        }
    }

    // ========================================================================
    // Helper Methods
    // ========================================================================

    /**
     * Collects all storage IDs from a list of pages.
     */
    private List<String> collectStorageIds(List<DocumentPage> pages) {
        List<String> storageIds = new ArrayList<>();
        for (DocumentPage page : pages) {
            if (page.getThumbnailStorageId() != null) {
                storageIds.add(page.getThumbnailStorageId());
            }
            if (page.getStorageId() != null) {
                storageIds.add(page.getStorageId());
            }
        }
        return storageIds;
    }

}
