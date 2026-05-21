package com.cosxai.legalcase.service.workflow.impl;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.client.storage.dto.DocumentDetailsRequest;
import com.cosxai.legalcase.client.storage.dto.PageInfo;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentPage.SourceType;
import com.cosxai.legalcase.domain.DocumentSegment;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.domain.ProcessingError;
import com.cosxai.legalcase.domain.ProcessingResult;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.dto.preclassify.PersonIdentity;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.schema.SchemaMatchResult;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.DocumentPageService;
import com.cosxai.legalcase.service.PageExtractionService;
import com.cosxai.legalcase.service.ProcessingStatusStreamer;
import com.cosxai.legalcase.service.workflow.DocumentWorkflow;
import com.cosxai.legalcase.service.workflow.node.DirectProfileConsolidationNode;
import com.cosxai.legalcase.service.workflow.node.PostConsolidationCleanupNode;
import com.cosxai.legalcase.service.workflow.node.ProcessingNode;
import com.cosxai.legalcase.service.workflow.node.TypedOcrProcessingNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Abstract base class for direct document workflows using storage-based page extraction.
 *
 * <p>
 * This workflow leverages the optimized architecture where pages are pre-extracted by the
 * storage service during upload. It uses temporal URLs instead of base64 for
 * memory-efficient LLM processing.
 *
 * <p>
 * Processing pipeline:
 * <ol>
 * <li>Load page info from storage (pages already extracted during upload)</li>
 * <li>Create FileAttachments with temporal URLs</li>
 * <li>TypedOcrProcessingNode - OCR extraction with schema matching</li>
 * <li>DirectProfileConsolidationNode - profile merging</li>
 * <li>PostConsolidationCleanupNode - cleanup</li>
 * </ol>
 *
 * <p>
 * Subclasses must implement abstract methods to provide workflow-specific configuration.
 */
@Slf4j
public abstract class AbstractDirectWorkflow implements DocumentWorkflow {

    protected final TypedOcrProcessingNode typedOcrProcessingNode;

    protected final DirectProfileConsolidationNode directProfileConsolidationNode;

    protected final PostConsolidationCleanupNode postConsolidationCleanupNode;

    protected final DocumentGroupService documentGroupService;

    protected final DocumentPageService documentPageService;

    protected final PageExtractionService pageExtractionService;

    protected final CaseDocumentRepository caseDocumentRepository;

    protected final StorageClient storageClient;

    protected final ProcessingStatusStreamer processingStatusStreamer;

    @Value("${app.document.pdf.temporal-url-expiration-seconds:3600}")
    protected int temporalUrlExpirationSeconds;

    protected AbstractDirectWorkflow(TypedOcrProcessingNode typedOcrProcessingNode,
            DirectProfileConsolidationNode directProfileConsolidationNode,
            PostConsolidationCleanupNode postConsolidationCleanupNode, DocumentGroupService documentGroupService,
            DocumentPageService documentPageService, PageExtractionService pageExtractionService,
            CaseDocumentRepository caseDocumentRepository, StorageClient storageClient,
            ProcessingStatusStreamer processingStatusStreamer) {
        this.typedOcrProcessingNode = typedOcrProcessingNode;
        this.directProfileConsolidationNode = directProfileConsolidationNode;
        this.postConsolidationCleanupNode = postConsolidationCleanupNode;
        this.documentGroupService = documentGroupService;
        this.documentPageService = documentPageService;
        this.pageExtractionService = pageExtractionService;
        this.caseDocumentRepository = caseDocumentRepository;
        this.storageClient = storageClient;
        this.processingStatusStreamer = processingStatusStreamer;
    }

    // ==================== Abstract Methods ====================

    /**
     * Returns the document type for this workflow.
     */
    protected abstract DocumentType getDocumentType();

    /**
     * Returns the document category for this workflow.
     */
    protected abstract DocumentType.DocumentCategory getDocumentCategory();

    /**
     * Returns the workflow type for this workflow.
     */
    protected abstract WorkflowType getWorkflowType();

    /**
     * Returns the default schema match results for this workflow.
     */
    protected abstract List<SchemaMatchResult> getDefaultSchemas();

    /**
     * Returns the workflow name for logging purposes.
     */
    protected abstract String getWorkflowName();

    // ==================== Template Method ====================

    @Override
    public ProcessingResult process(DocumentContext context) {
        if (context.getWorkflowType() == null) {
            context.setWorkflowType(getWorkflowType());
        }
        if (context.getDocumentType() == null) {
            context.setDocumentType(getDocumentType());
        }

        // Set section mount paths for targeted schema resolution (overrides any
        // inherited paths to ensure correct schema scope for this workflow)
        List<String> mountPaths = getSectionMountPaths();
        if (mountPaths != null && !mountPaths.isEmpty()) {
            context.setSectionMountPaths(mountPaths);
        }

        // Store documentId before clearing it (needed for finalization)
        String originalDocumentId = context.getDocumentId();

        // Create DocumentGroup with PROCESSING status
        DocumentGroup group = createDocumentGroup(context);
        if (group != null) {
            context.setGroupId(group.getId());
            log.info("Created DocumentGroup {} with PROCESSING status for {} workflow", group.getId(),
                    getWorkflowName());
        }

        // Hook for subclasses to create additional groups
        createAdditionalGroups(context);

        // Load pages from storage service (pages already extracted during upload)
        boolean pagesLoaded = loadPagesFromStorage(context, originalDocumentId);
        if (!pagesLoaded) {
            return ProcessingResult.failure(context);
        }

        // Create DocumentPages in target group BEFORE processing (so UI can see pages in
        // PROCESSING state)
        List<DocumentPage> createdPages = createDocumentPagesInGroup(context, group, originalDocumentId);
        if (createdPages.isEmpty()) {
            log.warn("No pages created for document {}", originalDocumentId);
            return ProcessingResult.failure(context);
        }

        if (group != null) {
            documentPageService.createInitialMappings(createdPages, group, PageMoveStatus.NONE);
            documentPageService.updateGroupTotalPages(group.getId());
        }

        if (!context.hasDocumentSegments()) {
            createDefaultSegment(context);
        }

        // Execute workflow steps (OCR, consolidation, cleanup)
        boolean success = executeWorkflowSteps(context);
        if (!success) {
            return ProcessingResult.failure(context);
        }

        // Finalize: set classification results, merge group, update status
        finalizeProcessing(context, group, createdPages, originalDocumentId);
        return ProcessingResult.success(context);
    }

    // ==================== Common Implementation ====================

    /**
     * Loads page information from storage service using pre-extracted pages. Uses
     * temporal URLs for memory-efficient LLM processing.
     * @return true if pages loaded successfully, false otherwise
     */
    protected boolean loadPagesFromStorage(DocumentContext context, String documentId) {
        if (documentId == null) {
            log.error("No document ID provided for loading pages");
            context.addError(new ProcessingError("DOCUMENT_ID_MISSING", "No document ID provided"));
            return false;
        }

        CaseDocument document = caseDocumentRepository.findById(documentId).orElse(null);
        if (document == null) {
            log.error("Document not found: {}", documentId);
            context.addError(new ProcessingError("DOCUMENT_NOT_FOUND", "Document not found: " + documentId));
            return false;
        }

        String storageId = document.getStorageId();
        if (storageId == null || storageId.isBlank()) {
            log.error("No storage ID for document: {}", documentId);
            context.addError(new ProcessingError("STORAGE_ID_MISSING", "No storage ID for document"));
            return false;
        }

        try {
            // Clear any existing attachments to prevent duplication when context is
            // reused
            context.clearProcessedAttachments();

            // Get document details with pre-extracted pages and temporal URLs
            DocumentDetailsRequest detailsRequest = DocumentDetailsRequest.builder()
                .documentIds(List.of(storageId))
                .includePages(true)
                .includeTemporalToken(true)
                .tokenExpirationSeconds(temporalUrlExpirationSeconds)
                .build();
            ResponseEntity<List<CloudFileResponse>> response = storageClient.getDocumentDetails(detailsRequest);

            if (response.getBody() == null || response.getBody().isEmpty()) {
                log.error("No document details returned from storage for: {}", storageId);
                context.addError(new ProcessingError("STORAGE_RESPONSE_EMPTY", "No document details from storage"));
                return false;
            }

            CloudFileResponse cloudFile = response.getBody().get(0);
            List<PageInfo> pages = cloudFile.getPages();

            if (pages == null || pages.isEmpty()) {
                log.warn("No pages found for document {}. Was it uploaded with extractPages=true?", storageId);
                context.addError(new ProcessingError("NO_PAGES_EXTRACTED",
                        "No pages extracted. Ensure document was uploaded with extractPages=true"));
                return false;
            }

            // Create FileAttachmentDTO list from PageInfo using temporal URLs
            List<FileAttachmentDTO> attachments = new ArrayList<>();
            for (PageInfo pageInfo : pages) {
                String temporalUrl = pageInfo.getTemporalUrl();
                if (temporalUrl == null || temporalUrl.isBlank()) {
                    log.warn("No temporal URL for page {} of document {}", pageInfo.getPageIndex(), storageId);
                    continue;
                }

                FileAttachmentDTO attachment = FileAttachmentDTO.builder()
                    .id(pageInfo.getStorageId())
                    .name(String.format("page_%d.png", pageInfo.getPageIndex()))
                    .type(pageInfo.getMimeType() != null ? pageInfo.getMimeType() : "image/png")
                    .url(temporalUrl) // Use temporal URL instead of base64
                    .size(pageInfo.getFileSize())
                    .pageIndex(pageInfo.getPageIndex())
                    .build();

                attachments.add(attachment);
            }

            if (attachments.isEmpty()) {
                log.error("No valid page attachments created for document: {}", storageId);
                context.addError(new ProcessingError("NO_VALID_PAGES", "No valid pages with temporal URLs"));
                return false;
            }

            // Add attachments to context for downstream processing
            for (FileAttachmentDTO attachment : attachments) {
                context.addProcessedAttachment(attachment);
            }

            // Store metadata
            context.getMetadata().put("pages_loaded_from_storage", true);
            context.getMetadata().put("page_count", attachments.size());
            context.getMetadata().put("used_temporal_urls", true);
            // Store PageInfo list for thumbnail ID lookup during DocumentPage creation
            context.getMetadata().put("page_info_list", pages);

            log.info("Loaded {} pages from storage for document {} using temporal URLs", attachments.size(),
                    documentId);
            return true;

        }
        catch (Exception e) {
            log.error("Failed to load pages from storage for document {}: {}", documentId, e.getMessage(), e);
            context.addError(
                    new ProcessingError("STORAGE_LOAD_ERROR", "Failed to load pages from storage: " + e.getMessage()));
            return false;
        }
    }

    /**
     * Creates a default segment covering all pages when classification is skipped.
     */
    protected void createDefaultSegment(DocumentContext context) {
        int pageCount = context.hasProcessedAttachments() ? context.getProcessedAttachments().size() : 1;
        List<Integer> allPages = IntStream.range(0, pageCount).boxed().toList();

        DocumentSegment segment = DocumentSegment.builder()
            .pageIndices(allPages)
            .documentType(getDocumentType())
            .confidence(1.0)
            .reasoning(getWorkflowName() + " workflow default segment")
            .matchedSchemas(getDefaultSchemas())
            .build();

        context.setDocumentSegments(List.of(segment));
        log.debug("Created default {} segment for {} pages", getWorkflowName(), pageCount);
    }

    /**
     * Executes the workflow steps in order. Returns true if successful, false if errors
     * occurred. Note: PreprocessingNode is skipped - pages are loaded from storage
     * service.
     */
    protected boolean executeWorkflowSteps(DocumentContext context) {
        // Skip PreprocessingNode - pages already loaded from storage with temporal URLs
        List<ProcessingNode> orderedSteps = List
            .<ProcessingNode>of(typedOcrProcessingNode, directProfileConsolidationNode, postConsolidationCleanupNode)
            .stream()
            .sorted(Comparator.comparingInt(ProcessingNode::getOrder))
            .toList();

        log.info("Running {} direct workflow for case {} with {} steps (pages from storage)", getWorkflowName(),
                context.getCaseId(), orderedSteps.size());

        for (ProcessingNode step : orderedSteps) {
            String stepName = step.getClass().getSimpleName();

            if (!step.canHandle(context)) {
                log.debug("Skipping step {} due to unmet preconditions", stepName);
                continue;
            }

            try {
                step.process(context);
            }
            catch (Exception e) {
                log.error("Error in workflow step {}", stepName, e);
                context.addError(new ProcessingError("WORKFLOW_STEP_ERROR", stepName + " failed: " + e.getMessage()));
                return false;
            }

            if (context.hasErrors()) {
                log.warn("Workflow step {} completed with errors", stepName);
                return false;
            }
        }

        return true;
    }

    /**
     * Creates a DocumentGroup before processing so OCR results can be stored in it. Uses
     * the pattern: role_documentType for group naming instead of category display name.
     */
    protected DocumentGroup createDocumentGroup(DocumentContext context) {
        String caseId = context.getCaseId();
        String documentId = context.getDocumentId();

        if (documentId == null) {
            log.warn("No document ID in context, skipping DocumentGroup creation");
            return null;
        }

        CaseDocument document = caseDocumentRepository.findById(documentId).orElse(null);
        if (document == null) {
            log.warn("Document not found: {}, skipping DocumentGroup creation", documentId);
            return null;
        }

        try {
            // Generate group name using pattern: role_documentType
            DocumentType documentType = getDocumentType();
            String role = getDefaultRole();
            String groupName = generateGroupName(role, documentType);

            DocumentGroup group = documentGroupService.createGroup(caseId, groupName, getDocumentCategory(),
                    getDocumentType(), 1.0, // Direct workflow 100% confidence
                    "Created from " + getWorkflowName() + " direct workflow", true, getWorkflowName(), null);

            // Set role on the group
            if (role != null) {
                group.setRole(role);
            }

            // Set PROCESSING status - direct workflow starts processing immediately
            documentGroupService.updateStatus(group.getId(), DocumentGroup.GroupStatus.PROCESSING);

            log.info("Created DocumentGroup {} ('{}') with role '{}' for {} document {} in case {}", group.getId(),
                    groupName, role, getWorkflowName(), documentId, caseId);
            return group;
        }
        catch (Exception e) {
            log.error("Failed to create DocumentGroup for {} document {} in case {}: {}", getWorkflowName(), documentId,
                    caseId, e.getMessage(), e);
            return null;
        }
    }

    /**
     * Generate group name using pattern: role_documentType
     * @param role The role (applicant, sponsor, etc.) or null
     * @param documentType The document type
     * @return Group name like "applicant_passport" or "caseNote"
     */
    private String generateGroupName(String role, DocumentType documentType) {
        StringBuilder name = new StringBuilder();
        if (role != null && !role.isBlank()) {
            name.append(role);
            name.append("_");
        }
        name.append(documentType.getCamelCaseName());
        return name.toString();
    }

    /**
     * Get default role for this workflow. Override in subclasses if needed.
     * @return Default role (e.g., "applicant" for passport), or null if no role
     */
    protected String getDefaultRole() {
        return null; // Default: no role
    }

    /**
     * Returns section mount paths for targeted schema extraction. When set, the schema
     * resolver uses these paths directly instead of dynamic resolution from matched
     * schemas. Override in subclasses to scope OCR extraction to specific schema
     * sections.
     * @return List of mount paths (e.g., ["personalDetails", "identityDocuments"]), or
     * null for dynamic resolution
     */
    protected List<String> getSectionMountPaths() {
        return null; // Default: use dynamic resolution via matched schemas
    }

    /**
     * Creates DocumentPages in target group BEFORE workflow processing. This allows UI to
     * see pages in PROCESSING state while OCR runs.
     */
    protected List<DocumentPage> createDocumentPagesInGroup(DocumentContext context, DocumentGroup targetGroup,
            String documentId) {
        if (targetGroup == null || documentId == null) {
            log.warn("Missing group or document ID, skipping page creation");
            return new ArrayList<>();
        }

        CaseDocument document = caseDocumentRepository.findById(documentId).orElse(null);
        if (document == null) {
            log.warn("Document not found: {}, skipping page creation", documentId);
            return new ArrayList<>();
        }

        // Extract person identity (can be overridden by subclasses)
        PersonIdentity personIdentity = extractPersonIdentity(context);

        return createPagesInTargetGroup(context, document, personIdentity, targetGroup);
    }

    /**
     * Finalizes processing after workflow steps complete. Sets classification results,
     * merges group, updates document status.
     */
    protected void finalizeProcessing(DocumentContext context, DocumentGroup targetGroup, List<DocumentPage> pages,
            String documentId) {
        if (targetGroup == null || pages == null || pages.isEmpty()) {
            log.warn("Missing group or pages, skipping finalization");
            return;
        }

        CaseDocument document = caseDocumentRepository.findById(documentId).orElse(null);
        if (document == null) {
            log.warn("Document not found: {}, skipping finalization", documentId);
            return;
        }

        String caseId = context.getCaseId();

        try {
            // Set classification results (document type is known in direct workflow)
            setClassificationResults(pages);

            // Auto-merge group and set COMPLETED status
            autoMergeGroup(targetGroup);

            // Update document status
            document.setStatus(CaseDocument.DocumentStatus.COMPLETED);
            caseDocumentRepository.save(document);

            log.info("Finalized {} workflow: group {} with {} pages for document {} in case {}", getWorkflowName(),
                    targetGroup.getId(), pages.size(), documentId, caseId);
        }
        catch (Exception e) {
            log.error("Failed to finalize {} workflow for document {} in case {}: {}", getWorkflowName(), documentId,
                    caseId, e.getMessage(), e);
        }
    }

    /**
     * Creates DocumentPages directly in target group. Direct workflows skip UNCLASSIFIED
     * group since document type is known.
     */
    @SuppressWarnings("unchecked")
    protected List<DocumentPage> createPagesInTargetGroup(DocumentContext context, CaseDocument document,
            PersonIdentity personIdentity, DocumentGroup targetGroup) {

        List<FileAttachmentDTO> attachments = context.getProcessedAttachments();
        if (attachments == null || attachments.isEmpty()) {
            return new ArrayList<>();
        }

        // Sort attachments by pageIndex to ensure correct order in group
        List<FileAttachmentDTO> sortedAttachments = attachments.stream()
            .sorted(Comparator.comparingInt(a -> a.getPageIndex() != null ? a.getPageIndex() : 0))
            .toList();

        // Get PageInfo list from context for thumbnail ID lookup
        List<PageInfo> pageInfoList = (List<PageInfo>) context.getMetadata().get("page_info_list");
        java.util.Map<String, PageInfo> pageInfoByStorageId = new java.util.HashMap<>();
        if (pageInfoList != null) {
            for (PageInfo pi : pageInfoList) {
                if (pi.getStorageId() != null) {
                    pageInfoByStorageId.put(pi.getStorageId(), pi);
                }
            }
        }

        List<DocumentPage> pages = new ArrayList<>();
        int totalPages = sortedAttachments.size();

        for (int i = 0; i < sortedAttachments.size(); i++) {
            FileAttachmentDTO attachment = sortedAttachments.get(i);
            String pageStorageId = attachment.getId();
            if (pageStorageId == null || pageStorageId.isBlank()) {
                log.warn("No storage ID for page attachment: {}", attachment.getName());
                continue;
            }

            PageInfo pageInfo = pageInfoByStorageId.get(pageStorageId);
            String thumbnailStorageId = (pageInfo != null) ? pageInfo.getThumbnailId() : null;

            DocumentPage page = DocumentPage.builder()
                .sourceDocument(document)
                .pageIndex(attachment.getPageIndex() != null ? attachment.getPageIndex() : 0)
                .groupOrderIndex(i) // Set order index based on sorted position
                .storageId(pageStorageId)
                .thumbnailStorageId(thumbnailStorageId)
                .sourceType(SourceType.PDF_PAGE)
                .totalPagesInSource(totalPages)
                .assignedGroup(targetGroup) // Directly in target group
                .moveStatus(PageMoveStatus.NONE) // Normal status (not CLASSIFYING)
                .isDocumentBoundary(attachment.getPageIndex() != null && attachment.getPageIndex() == 0)
                .build();
            page.setWorkspaceId(document.getWorkspaceId());

            if (personIdentity != null) {
                page.setPersonIdentity(personIdentity);
            }

            pages.add(page);
        }

        // Batch save pages
        List<DocumentPage> savedPages = pageExtractionService.saveDocumentPages(pages);
        log.debug("Created {} pages directly in target group {}", savedPages.size(), targetGroup.getId());

        return savedPages;
    }

    /**
     * Sets classification results on pages. In direct workflows, document type is known.
     */
    protected void setClassificationResults(List<DocumentPage> pages) {
        DocumentType docType = getDocumentType();
        String reasoning = docType.getDisplayName() + " document processed via " + getWorkflowName()
                + "-direct workflow";

        for (DocumentPage page : pages) {
            page.setDetectedDocumentType(docType);
            page.setClassificationConfidence(1.0);
            page.setClassificationReasoning(reasoning);
        }

        pageExtractionService.saveDocumentPages(pages);
        log.debug("Set classification results for {} pages: type={}", pages.size(), docType);
    }

    /**
     * Extracts person identity from the context. Default implementation returns null.
     * Subclasses can override to provide workflow-specific identity extraction.
     */
    protected PersonIdentity extractPersonIdentity(DocumentContext context) {
        return null;
    }

    /**
     * Hook for subclasses to create additional document groups during workflow
     * processing. Called after the primary document group is created but before page
     * loading. Default implementation does nothing.
     * @param context the document context containing case information
     */
    protected void createAdditionalGroups(DocumentContext context) {
        // Default: no additional groups
    }

    /**
     * Auto-merges the group to generate merged_document_storage_id. Direct workflows
     * complete the full cycle without user review. After merge, status is set to
     * COMPLETED since data has been extracted to profile.
     */
    protected void autoMergeGroup(DocumentGroup group) {
        try {
            var mergeResult = documentGroupService.mergeGroup(group.getId(), getDocumentCategory(), false);
            // Direct workflow is fully automated - data extracted to profile, mark as
            // COMPLETED
            documentGroupService.updateStatus(group.getId(), DocumentGroup.GroupStatus.COMPLETED);
            log.info("Auto-merged group {} with {} pages, merged storageId: {}, status: COMPLETED", group.getId(),
                    mergeResult.getPageCount(), mergeResult.getMergedDocumentStorageId());
        }
        catch (Exception e) {
            log.warn("Auto-merge failed for group {}, group status unchanged: {}", group.getId(), e.getMessage());
        }
    }

}
