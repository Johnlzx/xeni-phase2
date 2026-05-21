package com.cosxai.legalcase.service.workflow.node;

import com.cosxai.legalcase.client.storage.CachingStorageService;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentSegment;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.ProcessingError;
import com.cosxai.legalcase.schema.SchemaMatchResult;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.StorageFileDownloader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Group Preload Node - Loads pre-classified page images for group-based processing.
 *
 * This node replaces PreprocessingNode in the group processing workflow: - Loads page
 * images from cloud storage using page.storageId - Builds FileAttachmentDTO list ordered
 * by groupOrderIndex - Pre-sets document type from group's suggestedDocumentType -
 * Triggers SchemaMatchingNode's schema-match-only mode
 *
 * Unlike PreprocessingNode which extracts images from uploaded files, GroupPreloadNode
 * uses images that were already extracted during page-level classification.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GroupPreloadNode extends AbstractWorkflowNode {

    private final DocumentGroupRepository documentGroupRepository;

    private final DocumentPageRepository documentPageRepository;

    private final PageGroupMappingRepository pageGroupMappingRepository;

    private final StorageClient storageClient;

    private final CachingStorageService cachingStorageService;

    private final StorageFileDownloader storageFileDownloader;

    @Value("${app.classification.page-level.temporal-url-expiration:3600}")
    private int temporalUrlExpiration;

    @Override
    public void process(DocumentContext context) {
        // No status updates for groups - group status managed by GroupProcessingService
        doProcess(context);
    }

    @Override
    protected void doProcess(DocumentContext context) {
        String groupId = context.getGroupId();
        if (groupId == null || groupId.trim().isEmpty()) {
            context.addError(new ProcessingError("GROUP_PRELOAD_ERROR", "No group ID provided for group preloading"));
            return;
        }

        log.debug("Starting group preload for groupId: {}", groupId);

        // Load group
        DocumentGroup group = documentGroupRepository.findById(groupId).orElse(null);
        if (group == null) {
            context.addError(new ProcessingError("GROUP_NOT_FOUND", "Document group not found: " + groupId));
            return;
        }

        // Load visible pages via mapping table (excludes MOVED_OUT), ordered by
        // orderIndex
        List<PageGroupMapping> mappings = pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(groupId);
        List<DocumentPage> pages = mappings.stream().map(PageGroupMapping::getPage).toList();
        if (pages.isEmpty()) {
            context.addError(new ProcessingError("NO_PAGES", "Document group has no pages assigned: " + groupId));
            return;
        }

        log.info("Group preload: groupId={}, groupName={}, pageCount={}, category={}", groupId, group.getGroupName(),
                pages.size(), group.getEffectiveCategory());

        // Step 1: Derive document type from pages (pages have fine-grained
        // classification)
        // Then pre-set document type to trigger schema-match-only mode in
        // SchemaMatchingNode
        DocumentType derivedType = deriveDocumentTypeFromPages(pages);
        if (derivedType != null) {
            context.setDocumentType(derivedType);
            context.setDocumentCategory(derivedType.getCategory());
            log.debug("Pre-set document type to: {} (derived from pages, will trigger schema-match-only mode)",
                    derivedType);
        }
        else if (group.getEffectiveCategory() != null) {
            // Fallback: use group's category when no documentType can be derived from
            // pages
            context.setDocumentCategory(group.getEffectiveCategory());
            log.debug(
                    "Pre-set document category to: {} (from group, documentType will be determined by schema matching)",
                    group.getEffectiveCategory());
        }

        // Step 2: Build attachments using temporal URLs (memory-efficient)
        List<FileAttachmentDTO> attachments = buildAttachmentsWithTemporalUrls(pages);
        int successCount = attachments.size();
        int failureCount = pages.size() - successCount;

        if (attachments.isEmpty()) {
            context.addError(
                    new ProcessingError("PAGE_LOAD_FAILED", "Failed to load any page images for group: " + groupId));
            return;
        }

        // Step 3: Set attachments in context
        for (FileAttachmentDTO attachment : attachments) {
            context.addProcessedAttachment(attachment);
        }

        // Step 4: Set metadata
        setMetadata(context, Map.of("group_id", groupId, "group_name", group.getGroupName(), "page_count", pages.size(),
                "pages_loaded", successCount, "pages_failed", failureCount, "document_type",
                derivedType != null ? derivedType.name()
                        : (group.getEffectiveCategory() != null ? group.getEffectiveCategory().name() : "UNKNOWN"),
                "group_preload", true, "supports_vision_analysis", true));

        // When section-targeted, create a default all-pages segment and set dummy
        // matchedSchemas so SchemaMatchingNode is skipped
        if (context.hasSectionMountPaths() && !context.hasDocumentSegments()) {
            int pageCount = attachments.size();
            var segment = DocumentSegment.allPages(pageCount, derivedType, 1.0, "section-targeted");
            context.addDocumentSegment(segment);
            context.setMatchedSchemas(List.of(new SchemaMatchResult("section-targeted", 1.0, "section-targeted")));
            log.info("Section-targeted processing: created default segment with {} pages, mountPaths={}", pageCount,
                    context.getSectionMountPaths());
        }

        log.info("Group preload completed: groupId={}, loaded={}/{} pages", groupId, successCount, pages.size());
    }

    /**
     * Build attachments using temporal URLs from storage service. Falls back to base64
     * download if temporal URL fetch fails.
     */
    private List<FileAttachmentDTO> buildAttachmentsWithTemporalUrls(List<DocumentPage> pages) {
        List<String> storageIds = pages.stream().map(DocumentPage::getStorageId).filter(Objects::nonNull).toList();

        if (storageIds.isEmpty()) {
            log.warn("No storage IDs found for group pages");
            return List.of();
        }

        // Batch fetch temporal URLs from storage service
        Map<String, String> temporalUrlsByStorageId;
        try {
            temporalUrlsByStorageId = fetchTemporalUrls(storageIds);
        }
        catch (Exception e) {
            log.error("Failed to fetch temporal URLs, falling back to base64: {}", e.getMessage());
            return buildAttachmentsWithBase64(pages);
        }

        List<FileAttachmentDTO> attachments = new ArrayList<>();
        for (int i = 0; i < pages.size(); i++) {
            DocumentPage page = pages.get(i);
            String temporalUrl = temporalUrlsByStorageId.get(page.getStorageId());

            if (temporalUrl != null) {
                attachments.add(FileAttachmentDTO.builder()
                    .id(page.getId())
                    .name(page.getDisplayLabel())
                    .type("image/png")
                    .url(temporalUrl)
                    .pageIndex(i)
                    .build());
            }
            else {
                log.warn("No temporal URL for page {}, storageId={}", page.getId(), page.getStorageId());
            }
        }

        log.info("Built {} attachments with temporal URLs (memory-efficient mode)", attachments.size());
        return attachments;
    }

    /**
     * Fetch temporal URLs from storage service in batch (with caching).
     */
    private Map<String, String> fetchTemporalUrls(List<String> storageIds) {
        Map<String, CloudFileResponse> cached = cachingStorageService.getDocumentDetailsWithCache(storageIds,
                temporalUrlExpiration);

        Map<String, String> urlMap = new HashMap<>();
        for (Map.Entry<String, CloudFileResponse> entry : cached.entrySet()) {
            if (entry.getValue().getTemporalUrl() != null) {
                urlMap.put(entry.getKey(), entry.getValue().getTemporalUrl());
            }
        }

        log.debug("Fetched {} temporal URLs for {} storage IDs (cache-enabled)", urlMap.size(), storageIds.size());
        return urlMap;
    }

    /**
     * Fallback: build attachments using base64 encoding when temporal URLs are
     * unavailable.
     */
    private List<FileAttachmentDTO> buildAttachmentsWithBase64(List<DocumentPage> pages) {
        List<FileAttachmentDTO> attachments = new ArrayList<>();

        for (int i = 0; i < pages.size(); i++) {
            DocumentPage page = pages.get(i);
            try {
                byte[] imageBytes = storageFileDownloader.downloadFileAsBytes(page.getStorageId());
                if (imageBytes == null || imageBytes.length == 0) {
                    log.warn("Downloaded empty image for page: pageId={}, storageId={}", page.getId(),
                            page.getStorageId());
                    continue;
                }

                attachments.add(FileAttachmentDTO.builder()
                    .id(page.getId())
                    .name(page.getDisplayLabel())
                    .type("image/png")
                    .contentBase64(java.util.Base64.getEncoder().encodeToString(imageBytes))
                    .size((long) imageBytes.length)
                    .pageIndex(i)
                    .build());
            }
            catch (Exception e) {
                log.error("Failed to load page image: pageId={}, error={}", page.getId(), e.getMessage(), e);
            }
        }

        log.warn("Built {} attachments with base64 (high memory mode - fallback)", attachments.size());
        return attachments;
    }

    @Override
    public boolean canHandle(DocumentContext context) {
        // GroupPreloadNode only runs for group-based processing
        if (context.getGroupId() == null || context.getGroupId().trim().isEmpty()) {
            return false;
        }

        // Skip if attachments already loaded
        if (context.hasProcessedAttachments()) {
            log.debug("GroupPreloadNode: Skipping - attachments already loaded");
            return false;
        }

        // Skip if there are errors
        if (context.hasErrors()) {
            log.debug("GroupPreloadNode: Skipping - context has errors");
            return false;
        }

        return true;
    }

    @Override
    public int getOrder() {
        return 1; // Same order as PreprocessingNode - runs first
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
