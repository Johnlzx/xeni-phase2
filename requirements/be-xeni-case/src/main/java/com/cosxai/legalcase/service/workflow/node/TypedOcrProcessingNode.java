package com.cosxai.legalcase.service.workflow.node;

import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.cosxai.core.common.concurrent.ExecutionResult;
import com.cosxai.core.common.concurrent.ParallelExecutor;
import com.cosxai.core.common.concurrent.ParallelTask;
import com.cosxai.core.common.concurrent.TaskFailure;
import com.cosxai.legalcase.schema.SchemaMatchResult;
import com.cosxai.legalcase.service.workflow.node.ocr.*;
import com.cosxai.legalcase.service.workflow.node.ocr.OcrSchemaResolver.SchemaResolutionResult;
import com.cosxai.legalcase.service.workflow.node.ocr.OcrQualityAssessor.QualityAssessment;
import com.cosxai.legalcase.util.DataCleaningUtils;
import com.cosxai.legalcase.util.SchemaDocTypeResolver;
import com.cosxai.legalcase.util.HashUtils;
import com.cosxai.legalcase.util.JsonParsingUtils;
import com.cosxai.legalcase.util.DeepUnionMergeUtils;
import com.cosxai.legalcase.util.SchemaExpressionEvaluator;
import com.cosxai.legalcase.util.SchemaFilterProcessor;
import com.cosxai.legalcase.util.StructuredOutputSchemaAdapter;
import com.cosxai.legalcase.util.TextTransliterationUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

import static com.cosxai.legalcase.service.stream.ConversationConstants.ERROR_TYPE_SYSTEM;

/**
 * Typed OCR processing node: uses classification result (DocumentType) to guide OCR
 * extraction. - If schema section found via x-docTypes: use fields-only template
 * (guidance only) for extraction - If not found: use generic meta extractor to maximize
 * info recall - No merging; outputs extracted_data only; LegalValidationEngine runs
 * (CRITICAL_ONLY, isolated) - Status transitions to VALIDATION_COMPLETED or
 * VALIDATION_FAILED
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TypedOcrProcessingNode extends AbstractWorkflowNode {

    private final PromptExecutionService promptExecutionService;

    private final LegalCaseRepository legalCaseRepository;

    private final DocumentGroupRepository documentGroupRepository;

    private final ObjectMapper objectMapper;

    // Extracted helper components
    private final OcrSchemaResolver schemaResolver;

    private final PassportFieldFallbackProcessor passportFallbackProcessor;

    private final OcrQualityAssessor qualityAssessor;

    private final TypedOcrSchemaBuilder schemaBuilder;

    private final PersonalInfoExtractor personalInfoExtractor;

    private final ProfileContextExtractor profileContextExtractor;

    // Virtual thread executor for parallel segment processing
    private final ParallelExecutor parallelExecutor;

    @Value("${app.prompt.templates.typed-ocr-extractor:Typed OCR Extractor}")
    private String typedOcrPromptName;

    // Quality assessment retry configuration
    @Value("${app.ocr.quality-retry.enabled:true}")
    private boolean qualityRetryEnabled;

    @Value("${app.ocr.quality-retry.max-attempts:2}")
    private int qualityRetryMaxAttempts;

    // Segment processing timeout (per segment)
    @Value("${app.ocr.segment-timeout-minutes:5}")
    private int segmentTimeoutMinutes;

    // Rate limit for AI API calls (virtual thread concurrency control)
    @Value("${app.concurrency.rate-limits.ai-api-calls:5}")
    private int aiApiRateLimit;

    @Override
    public void process(DocumentContext context) {
        processWithCompleteManagement(context,
                ProcessingConfiguration.builder()
                    .startStatus(CaseDocument.DocumentStatus.OCR_PROCESSING)
                    .successStatus(CaseDocument.DocumentStatus.OCR_COMPLETED)
                    .failureStatus(CaseDocument.DocumentStatus.OCR_FAILED)
                    .eventType("OCR_PROCESSING")
                    .build());
    }

    @Override
    protected void doProcess(DocumentContext context) {
        long startTime = System.currentTimeMillis();
        String documentName = context.getUploadedFile() != null ? context.getUploadedFile().getOriginalFilename()
                : "Unknown Document";

        try {
            if (!validatePrerequisites(context))
                return;

            // Validate segments are available (set by SchemaMatchingNode or workflow)
            if (!context.hasDocumentSegments() || context.getDocumentSegments().isEmpty()) {
                context.addError(new ProcessingError("TYPED_OCR_ERROR",
                        "No document segments available. Classification must run first."));
                return;
            }

            List<DocumentSegment> segments = context.getDocumentSegments();
            log.info("Processing document with {} segments: {}", segments.size(),
                    segments.stream()
                        .map(s -> String.format("%s[pages=%s]", s.getDocumentType(), s.getPageIndices()))
                        .toList());

            processSegments(context, documentName, startTime);

        }
        catch (Exception e) {
            log.error("Error during typed OCR processing for case: {}", context.getCaseId(), e);
            context.addError(new ProcessingError("TYPED_OCR_ERROR", "Typed OCR processing failed: " + e.getMessage()));
            handleOcrFailure(context, documentName, "Typed OCR processing failed: " + e.getMessage(), startTime);
        }
    }

    private void handleOcrFailure(DocumentContext context, String documentName, String errorMsg, long startTime) {
        context.addError(new ProcessingError("TYPED_OCR_ERROR", errorMsg));
        long processingDuration = System.currentTimeMillis() - startTime;
        com.cosxai.legalcase.service.workflow.ProgressReporter.reportOcrCompleted(context, documentName, false,
                errorMsg, processingDuration, ERROR_TYPE_SYSTEM);
    }

    private Map<String, Object> parseOcrResponse(String jsonResult) {
        try {
            // Extract JSON from potentially malformed response (handles markdown, text
            // before/after)
            String cleanedJson = JsonParsingUtils.extractJsonFromResponse(jsonResult);
            return objectMapper.readValue(cleanedJson, new TypeReference<>() {
            });
        }
        catch (Exception e) {
            log.error("Failed to parse OCR result: {}", e.getMessage());
            return Collections.emptyMap();
        }
    }

    private boolean validatePrerequisites(DocumentContext context) {
        if (!context.hasProcessedAttachments()) {
            context.addError(new ProcessingError("TYPED_OCR_ERROR", "No processed attachments available"));
            return false;
        }
        if (context.getCaseId() == null) {
            context.addError(new ProcessingError("TYPED_OCR_ERROR", "Case ID is required"));
            return false;
        }
        // For group-based processing, we may have groupId instead of documentId
        if (context.getDocumentId() == null && context.getGroupId() == null) {
            context.addError(new ProcessingError("TYPED_OCR_ERROR", "Document ID or Group ID is required"));
            return false;
        }
        return true;
    }

    private Map<String, Object> toPromptAttachment(FileAttachmentDTO attachment) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", attachment.getName());
        m.put("type", attachment.getType());
        m.put("size", attachment.getSize());
        if (attachment.getContentBase64() != null) {
            m.put("contentHash", HashUtils.generateContentHash(attachment.getContentBase64()));
        }
        return m;
    }

    private void updateLegalCaseClientFromPassport(String caseId, Map<String, Object> extracted) {
        try {
            String fullName = personalInfoExtractor.deriveFullName(extracted);
            String nationality = personalInfoExtractor.deriveNationality(extracted);

            // Convert blank strings to null (COALESCE in JPQL treats null as "keep
            // existing")
            String nameParam = (fullName != null && !fullName.isBlank()) ? fullName : null;
            String nationalityParam = (nationality != null && !nationality.isBlank()) ? nationality : null;

            if (nameParam == null && nationalityParam == null) {
                return;
            }

            // Atomic conditional update: only touches PRE_CREATED/PENDING_ACTIVATION
            // cases.
            // READY_TO_FILL and CLOSED cases are protected by the WHERE clause,
            // eliminating the race condition with activateCase().
            int updated = legalCaseRepository.updateClientInfoFromPassport(caseId, nameParam, nationalityParam);

            if (updated > 0) {
                log.info("Updated LegalCase client info from passport for case {}: name='{}', nationality='{}'", caseId,
                        nameParam, nationalityParam);
            }
            else {
                log.debug("Skipped passport client update for case {} - status is READY_TO_FILL or CLOSED", caseId);
            }
        }
        catch (Exception e) {
            log.warn("Failed to update LegalCase client info from passport OCR for case {}: {}", caseId,
                    e.getMessage());
        }
    }

    @Override
    public boolean canHandle(DocumentContext context) {
        // For document-based processing, check document status
        if (context.getDocumentId() != null) {
            CaseDocument.DocumentStatus currentStatus = getCurrentDocumentStatus(context.getDocumentId());
            boolean statusReady = (currentStatus == CaseDocument.DocumentStatus.SUBMITTED
                    || currentStatus == CaseDocument.DocumentStatus.OCR_FAILED);
            if (!statusReady)
                return false;
        }

        // For group-based processing (groupId set, documentId null), skip status check
        // The group workflow manages its own state

        // Skip OCR for upload-only document types (evidence documents that don't need
        // extraction)
        DocumentType docType = context.getDocumentType();
        if (docType != null && !docType.requiresExtraction()) {
            log.info("Skipping OCR for upload-only document type: {}", docType);
            return false;
        }

        // Require either:
        // 1. Document type (set by SchemaMatchingNode or pre-classification)
        // 2. Document segments (set by SchemaMatchingNode) - allows processing even if
        // type inference failed
        boolean hasDocType = docType != null;
        boolean hasSegments = context.hasDocumentSegments() && !context.getDocumentSegments().isEmpty();

        if (!hasDocType && !hasSegments) {
            log.debug("Skipping OCR: no document type and no segments available");
            return false;
        }

        return context.hasProcessedAttachments() && !context.hasErrors();
    }

    @Override
    public int getOrder() {
        return 3; // After classification
    }

    // ==================== Segment-Aware Processing Methods ====================

    /**
     * Extract data from OCR response structure.
     */
    private Map<String, Object> extractDataFromResponse(Map<String, Object> response) {
        try {
            Map<String, Object> ocr = JsonParsingUtils.castToMap(response.get("ocr_extraction"));
            Map<String, Object> extracted = JsonParsingUtils.castToMap(ocr.get("extracted_data"));
            return extracted != null ? extracted : Collections.emptyMap();
        }
        catch (Exception e) {
            log.warn("Failed to extract data from response: {}", e.getMessage());
            return Collections.emptyMap();
        }
    }

    /**
     * Process document segments in parallel with segment-specific schemas. Each segment
     * is processed with its own matched schemas and the results are merged.
     */
    private void processSegments(DocumentContext context, String documentName, long startTime) {
        try {
            List<DocumentSegment> segments = context.getDocumentSegments();

            com.cosxai.legalcase.service.workflow.ProgressReporter.reportGenericProgress(context, "ai_analysis",
                    "started", String.format("Processing %d document segments in parallel", segments.size()),
                    "SEGMENT_PROCESSING_STARTED", null);

            // Capture context snapshot BEFORE spawning parallel tasks
            // This ensures each worker thread gets the correct documentId for logging
            DocumentContext.WorkerContextSnapshot contextSnapshot = context.captureForWorkerThread();

            // Build segment processing tasks
            List<SegmentTask> segmentTasks = new ArrayList<>();
            for (int i = 0; i < segments.size(); i++) {
                DocumentSegment segment = segments.get(i);
                List<FileAttachmentDTO> segmentAttachments = context.getAttachmentsForSegment(segment);

                if (segmentAttachments.isEmpty()) {
                    log.warn("No attachments found for segment {}, skipping", i);
                    continue;
                }

                segmentTasks.add(new SegmentTask(i, segment, segmentAttachments, contextSnapshot));
                log.info("Prepared segment {}/{}: type={}, pages={}", i + 1, segments.size(), segment.getDocumentType(),
                        segment.getPageIndices());
            }

            // Build parallel tasks for ParallelExecutor (virtual threads)
            List<ParallelTask<SegmentResult>> parallelTasks = segmentTasks.stream()
                .map(task -> ParallelTask.of("segment-" + task.segmentIndex() + "-" + task.segment().getDocumentType(),
                        () -> processSegmentAsync(context, task)))
                .toList();

            // Execute all segments in parallel using virtual threads with AI API rate
            // limiting
            ExecutionResult<SegmentResult> executionResult = parallelExecutor.executeParallel(parallelTasks,
                    aiApiRateLimit, // Rate limit AI API calls
                    "OCR_SEGMENTS", (done, total) -> log.debug("OCR segment progress: {}/{}", done, total));

            // Collect results from execution (already sorted by task completion order)
            List<SegmentResult> results = new ArrayList<>(executionResult.successes());

            // Add failure results for failed tasks
            for (TaskFailure failure : executionResult.failures()) {
                // Extract segment index from task ID (format: "segment-{index}-{type}")
                String taskId = failure.taskId();
                int segmentIndex = extractSegmentIndex(taskId);
                DocumentType docType = extractDocumentType(taskId, segmentTasks);
                results.add(SegmentResult.failure(segmentIndex, docType, failure.errorMessage()));
            }
            results.sort(Comparator.comparingInt(SegmentResult::segmentIndex));

            // Merge all segment results and track success/failure counts
            Map<String, Object> mergedExtracted = new LinkedHashMap<>();
            int successCount = 0;
            int failureCount = 0;
            List<String> failureMessages = new ArrayList<>();

            for (SegmentResult result : results) {
                if (result.success() && result.extractedData() != null && !result.extractedData().isEmpty()) {
                    mergedExtracted = DeepUnionMergeUtils.deepUnionMergeMaps(mergedExtracted, result.extractedData());
                    successCount++;
                    log.info("Segment {} ({}) extracted {} fields, total now: {}", result.segmentIndex() + 1,
                            result.documentType(), result.extractedData().size(), mergedExtracted.size());
                }
                else if (!result.success()) {
                    failureCount++;
                    failureMessages.add(String.format("Segment %d (%s): %s", result.segmentIndex() + 1,
                            result.documentType(), result.errorMessage()));
                    log.warn("Segment {} ({}) failed: {}", result.segmentIndex() + 1, result.documentType(),
                            result.errorMessage());
                }
            }

            // Store segment processing statistics
            // For group-based processing, use groupId; for document-based, use documentId
            if (context.getGroupId() != null) {
                setMetadata(context, "groupId", context.getGroupId());
            }
            else {
                setMetadata(context, "documentId", context.getDocumentId());
            }
            setMetadata(context, "segments_processed", segments.size());
            setMetadata(context, "segments_succeeded", successCount);
            setMetadata(context, "segments_failed", failureCount);
            setMetadata(context, "segment_types",
                    segments.stream().map(s -> s.getDocumentType().name()).collect(Collectors.joining(", ")));
            setMetadata(context, "parallel_processing", true);

            // Set final extracted data if any segment succeeded
            if (!mergedExtracted.isEmpty()) {
                context.setExtractedData(mergedExtracted);

                // Persist merged data to database
                persistMergedSegmentData(context, mergedExtracted);

                // Mark group OCR as completed for batch group coordination
                // This enables ProfileConsolidationNode to check if all groups finished
                // OCR
                if (context.getGroupId() != null) {
                    try {
                        String metadataJson = objectMapper.writeValueAsString(mergedExtracted);
                        DocumentType primaryType = segments.stream()
                            .map(DocumentSegment::getDocumentType)
                            .findFirst()
                            .orElse(null);
                        context.markGroupOcrCompleted(context.getGroupId(), primaryType, metadataJson);
                    }
                    catch (Exception e) {
                        log.warn("Failed to mark group OCR completed: {}", e.getMessage());
                    }
                }

                // Update case info if any segment was a passport
                boolean hasPassport = segments.stream().anyMatch(s -> s.getDocumentType() == DocumentType.PASSPORT);
                if (hasPassport) {
                    updateLegalCaseClientFromPassport(context.getCaseId(), mergedExtracted);
                }
            }

            // Report completion status
            long processingDuration = System.currentTimeMillis() - startTime;
            boolean hasData = !mergedExtracted.isEmpty();

            // Check if any segment is PASSPORT type - only PASSPORT requires mandatory
            // extraction
            boolean hasPassportSegment = segments.stream().anyMatch(s -> s.getDocumentType() == DocumentType.PASSPORT);

            if (hasData) {
                // At least some data extracted - report success, allow workflow to
                // continue
                com.cosxai.legalcase.service.workflow.ProgressReporter.reportOcrCompleted(context, documentName, true,
                        null, processingDuration, null);

                if (failureCount > 0) {
                    // Partial success - log warning but don't add error (workflow
                    // continues)
                    log.warn("OCR completed with partial success: {}/{} segments extracted data. Failures: {}",
                            successCount, segments.size(), failureMessages);
                    setMetadata(context, "partial_success", true);
                    setMetadata(context, "failure_messages", failureMessages);
                }
            }
            else if (hasPassportSegment) {
                // PASSPORT type with no data extracted - this is an error
                // PASSPORT is a structured document that must have extractable fields
                log.error("PASSPORT OCR failed: no data extracted. Failures: {}", failureMessages);
                handleOcrFailure(context, documentName, "No data extracted from PASSPORT", startTime);
                setMetadata(context, "ocr_complete_failure", true);

                // Mark group OCR as failed for batch group coordination
                if (context.getGroupId() != null) {
                    context.markGroupOcrFailed(context.getGroupId(), "No data extracted from PASSPORT");
                }
            }
            else {
                // Non-PASSPORT type with no data extracted - this is acceptable
                // Evidence documents or supporting files may not have structured
                // extractable data
                log.info("OCR completed with no extractable data for non-PASSPORT document type. "
                        + "This is acceptable for evidence/supporting documents.");
                com.cosxai.legalcase.service.workflow.ProgressReporter.reportOcrCompleted(context, documentName, true,
                        null, processingDuration, null);
                setMetadata(context, "no_extractable_data", true);
                setMetadata(context, "document_types",
                        segments.stream().map(s -> s.getDocumentType().name()).collect(Collectors.joining(", ")));

                // Mark group OCR as completed (not failed) for non-mandatory extraction
                if (context.getGroupId() != null) {
                    context.markGroupOcrCompleted(context.getGroupId(), null, null);
                }
            }

        }
        catch (Exception e) {
            log.error("Error during multi-segment processing for case: {}", context.getCaseId(), e);
            // DON'T add error - store as metadata and let workflow continue
            // Profile consolidation can still work with existing data
            setMetadata(context, "ocr_exception", e.getMessage());
            handleOcrFailure(context, documentName, "Multi-segment processing failed: " + e.getMessage(), startTime);

            // Mark group OCR as failed for batch group coordination
            if (context.getGroupId() != null) {
                context.markGroupOcrFailed(context.getGroupId(), "Multi-segment processing failed: " + e.getMessage());
            }
        }
    }

    /**
     * Extract segment index from task ID (format: "segment-{index}-{type}").
     */
    private int extractSegmentIndex(String taskId) {
        try {
            String[] parts = taskId.split("-");
            if (parts.length >= 2) {
                return Integer.parseInt(parts[1]);
            }
        }
        catch (NumberFormatException e) {
            log.warn("Failed to parse segment index from taskId: {}", taskId);
        }
        return -1;
    }

    /**
     * Extract document type from task ID or lookup from segment tasks.
     */
    private DocumentType extractDocumentType(String taskId, List<SegmentTask> segmentTasks) {
        int segmentIndex = extractSegmentIndex(taskId);
        if (segmentIndex >= 0 && segmentIndex < segmentTasks.size()) {
            return segmentTasks.get(segmentIndex).segment().getDocumentType();
        }
        // Try to extract from taskId (format: "segment-{index}-{type}")
        try {
            String[] parts = taskId.split("-", 3);
            if (parts.length >= 3) {
                return DocumentType.valueOf(parts[2]);
            }
        }
        catch (IllegalArgumentException e) {
            log.warn("Failed to parse document type from taskId: {}", taskId);
        }
        return DocumentType.ADDITIONAL_DOCUMENT;
    }

    /**
     * Process a single segment asynchronously and return result. Initializes worker
     * thread context for proper documentId tracking.
     */
    private SegmentResult processSegmentAsync(DocumentContext context, SegmentTask task) {
        // Initialize worker thread context with captured snapshot
        // This ensures documentId is available for logging in this thread
        context.initWorkerThreadContext(task.contextSnapshot());

        try {
            log.debug("Starting parallel OCR for segment {}: type={}", task.segmentIndex(),
                    task.segment().getDocumentType());

            Map<String, Object> extracted = processSingleSegment(context, task.segment(), task.attachments());

            if (extracted != null && !extracted.isEmpty()) {
                return SegmentResult.success(task.segmentIndex(), task.segment().getDocumentType(), extracted);
            }
            else {
                return SegmentResult.failure(task.segmentIndex(), task.segment().getDocumentType(),
                        "No data extracted from segment");
            }
        }
        catch (Exception e) {
            log.error("Error processing segment {} ({}): {}", task.segmentIndex(), task.segment().getDocumentType(),
                    e.getMessage(), e);
            return SegmentResult.failure(task.segmentIndex(), task.segment().getDocumentType(), e.getMessage());
        }
        finally {
            // Clean up worker thread's ThreadLocal to prevent memory leaks
            DocumentContext.clearThreadLocal();
        }
    }

    /**
     * Persist merged segment data to database. For PASSPORT_DIRECT workflow: always
     * update documentType to context value (no SchemaMatchingNode runs). For other
     * workflows: only update if document doesn't have one set (preserves
     * SchemaMatchingNode result).
     *
     * For group-based processing (groupId set), persist to DocumentGroup. GroupId takes
     * priority over documentId to ensure group metadata is always saved.
     */
    private void persistMergedSegmentData(DocumentContext context, Map<String, Object> mergedExtracted) {
        log.info("persistMergedSegmentData: groupId={}, documentId={}, extractedFields={}", context.getGroupId(),
                context.getDocumentId(), mergedExtracted.size());

        // For group-based processing, persist to DocumentGroup (groupId takes priority)
        if (context.getGroupId() != null) {
            persistToDocumentGroup(context.getGroupId(), mergedExtracted);
            return;
        }

        // For document-based processing, persist to CaseDocument
        if (context.getDocumentId() == null) {
            log.warn("Neither groupId nor documentId set in context, cannot persist OCR data");
            return;
        }

        caseDocumentRepository.findById(context.getDocumentId()).ifPresent(doc -> {
            try {
                // Clean empty values and transliterate non-ASCII characters for UK
                // government form compatibility
                Map<String, Object> cleanedData = DataCleaningUtils.cleanEmptyValues(mergedExtracted);
                Map<String, Object> normalizedData = TextTransliterationUtils.transliterateAllFields(cleanedData);
                doc.setMetadataJson(objectMapper.writeValueAsString(normalizedData));
                log.debug("Applied Unicode to ASCII transliteration for document {}", doc.getId());

                DocumentType contextType = context.getDocumentType();
                WorkflowType workflowType = context.getWorkflowType();

                // PASSPORT_DIRECT workflow: force update documentType (no
                // SchemaMatchingNode runs)
                if (workflowType == WorkflowType.PASSPORT_DIRECT && contextType != null) {
                    if (doc.getDocumentType() != contextType) {
                        doc.setDocumentType(contextType);
                    }
                }
                // Other workflows: only set if document doesn't have one (preserves
                // SchemaMatchingNode result)
                else if (contextType != null && doc.getDocumentType() == null) {
                    doc.setDocumentType(contextType);
                    log.debug("Set documentType {} for document {} (was null)", contextType, doc.getId());
                }
                else if (contextType == null && doc.getDocumentType() == null) {
                    log.warn("Both context and document have null documentType for document {}", doc.getId());
                }

                caseDocumentRepository.save(doc);
                log.info("Saved merged extracted_data for document {} ({} fields, type={})", doc.getId(),
                        mergedExtracted.size(), doc.getDocumentType());
            }
            catch (Exception e) {
                log.warn("Failed to save merged extracted_data for document {}: {}", doc.getId(), e.getMessage());
            }
        });
    }

    /**
     * Persist extracted data to DocumentGroup for group-based processing. This allows
     * ProfileConsolidationNode to read the extracted data from the group.
     */
    private void persistToDocumentGroup(String groupId, Map<String, Object> mergedExtracted) {
        log.info("persistToDocumentGroup called: groupId={}, fieldsCount={}", groupId, mergedExtracted.size());

        Optional<DocumentGroup> groupOpt = documentGroupRepository.findById(groupId);
        if (groupOpt.isEmpty()) {
            log.error("Cannot persist extracted_data: group {} not found in database", groupId);
            return;
        }

        DocumentGroup group = groupOpt.get();
        try {
            // Clean empty values and transliterate non-ASCII characters for UK form
            // compatibility
            Map<String, Object> cleanedData = DataCleaningUtils.cleanEmptyValues(mergedExtracted);
            Map<String, Object> normalizedData = TextTransliterationUtils.transliterateAllFields(cleanedData);
            String metadataJson = objectMapper.writeValueAsString(normalizedData);
            group.setMetadataJson(metadataJson);

            DocumentGroup savedGroup = documentGroupRepository.save(group);
            log.info("Successfully persisted metadata_json for group {} ({} fields, category={}, jsonLength={})",
                    savedGroup.getId(), mergedExtracted.size(), savedGroup.getEffectiveCategory(),
                    metadataJson.length());
        }
        catch (Exception e) {
            log.error("Failed to persist metadata_json for group {}: {}", group.getId(), e.getMessage(), e);
        }
    }

    /**
     * Task holder for segment processing. Includes context snapshot for worker thread
     * initialization.
     */
    private record SegmentTask(int segmentIndex, DocumentSegment segment, List<FileAttachmentDTO> attachments,
            DocumentContext.WorkerContextSnapshot contextSnapshot) {
    }

    /**
     * Result holder for segment processing.
     */
    private record SegmentResult(int segmentIndex, DocumentType documentType, boolean success,
            Map<String, Object> extractedData, String errorMessage) {
        static SegmentResult success(int index, DocumentType type, Map<String, Object> data) {
            return new SegmentResult(index, type, true, data, null);
        }

        static SegmentResult failure(int index, DocumentType type, String error) {
            return new SegmentResult(index, type, false, Collections.emptyMap(), error);
        }
    }

    /**
     * Process a single segment and return extracted data. Includes retry loop with
     * quality assessment.
     */
    private Map<String, Object> processSingleSegment(DocumentContext context, DocumentSegment segment,
            List<FileAttachmentDTO> segmentAttachments) {
        try {
            DocumentType segmentType = segment.getDocumentType();

            // For PASSPORT types, use fixed schema (molecules/Base) to ensure consistent
            // behavior
            // with PassportDirectWorkflow. LLM-analyzed matchedSchemas may incorrectly
            // identify
            // visa stamps or other content, leading to over-extraction.
            List<SchemaMatchResult> schemasToUse;
            if (segmentType == DocumentType.PASSPORT || segmentType == DocumentType.PREVIOUS_PASSPORT) {
                schemasToUse = List.of(new SchemaMatchResult("molecules/Base", 1.0, "Passport identity fields"));
                log.debug("Using fixed molecules/Base schema for {} (overriding LLM matchedSchemas)", segmentType);
            }
            else {
                schemasToUse = segment.getMatchedSchemas();
            }

            // Resolve schema: use section mount paths for targeted extraction, or
            // matched schemas for generic processing
            SchemaResolutionResult schemaResult;
            if (context.hasSectionMountPaths()) {
                schemaResult = schemaResolver.resolveSchemaForMountPaths(context.getCaseId(), segmentType,
                        context.getSectionMountPaths());
            }
            else {
                schemaResult = schemaResolver.resolveSchemaTemplate(context.getCaseId(), segmentType, schemasToUse);
            }
            Map<String, Object> typedOcrSchema = schemaBuilder.build(segmentType, schemaResult.typedMode(),
                    schemaResult.extractedDataSchema());
            Map<String, Object> fullTypedOcrSchema = buildFullTypedOcrSchema(segmentType,
                    schemaResult.fullJsonSchema());

            // Build prompt inputs for segment
            Map<String, Object> promptInputs = buildPromptInputsForSegment(context, segment, segmentAttachments,
                    schemaResult);

            // TEMPORARILY DISABLED: Quality assessment retry mechanism
            // Now using fullTypedOcrSchema directly in first attempt without quality
            // check retries

            // For PASSPORT: use typedOcrSchema (compressed) to avoid over-extracting
            // visa stamps as travel history. For other types: use fullTypedOcrSchema if
            // available.
            Map<String, Object> schemaToUse;
            if (segmentType == DocumentType.PASSPORT || segmentType == DocumentType.PREVIOUS_PASSPORT) {
                schemaToUse = typedOcrSchema;
                log.info("Processing PASSPORT segment with compressed schema (avoiding visa over-extraction)");
            }
            else {
                schemaToUse = fullTypedOcrSchema != null && !fullTypedOcrSchema.isEmpty() ? fullTypedOcrSchema
                        : typedOcrSchema;
                log.info("Processing segment {} with {} schema", segmentType,
                        schemaToUse == fullTypedOcrSchema ? "FULL" : "compressed");
            }

            // Single attempt with full schema, no cache bypass
            PromptExecution exec = promptExecutionService.executePromptWithStructuredOutputs(typedOcrPromptName,
                    promptInputs, schemaToUse, segmentAttachments, false); // skipCache =
                                                                           // false

            if (!exec.isSuccessful() || exec.getContent() == null) {
                log.warn("OCR extraction failed for segment {}: {}", segmentType, exec.getErrorMessage());
                return Collections.emptyMap();
            }

            // Parse response
            Map<String, Object> response = parseOcrResponse(exec.getContent());
            if (response == null || response.isEmpty()) {
                log.warn("Failed to parse OCR result for segment {}", segmentType);
                return Collections.emptyMap();
            }

            // QUALITY ASSESSMENT DISABLED - Accept all results
            log.debug("Quality assessment skipped for segment {} (temporarily disabled)", segmentType);

            // Extract data
            Map<String, Object> extracted = extractDataFromResponse(response);

            // Apply segment-specific post-processing
            if (segmentType == DocumentType.PASSPORT) {
                extracted = passportFallbackProcessor.ensureCriticalFields(extracted);
            }

            // Apply schema expressions and filters
            if (schemaResult.fullJsonSchema() != null && !schemaResult.fullJsonSchema().isEmpty()) {
                try {
                    JsonNode schemaNode = objectMapper.valueToTree(schemaResult.fullJsonSchema());
                    extracted = SchemaExpressionEvaluator.applyExpressions(extracted, schemaNode);
                    extracted = SchemaFilterProcessor.applyFilters(extracted, schemaNode);
                }
                catch (Exception e) {
                    log.warn("Failed to apply schema post-processing for segment: {}", e.getMessage());
                }
            }

            return extracted;

        }
        catch (Exception e) {
            log.error("Error processing segment {}: {}", segment.getDocumentType(), e.getMessage(), e);
            return Collections.emptyMap();
        }
    }

    private Map<String, Object> buildFullTypedOcrSchema(DocumentType documentType, Map<String, Object> fullJsonSchema) {
        if (fullJsonSchema == null || fullJsonSchema.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<String, Object> compressedSchema = StructuredOutputSchemaAdapter.compressSchema(fullJsonSchema);
        JsonNode root = objectMapper.valueToTree(compressedSchema);
        Map<String, Object> fullTemplate = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(root, true);
        if (fullTemplate.isEmpty()) {
            return Collections.emptyMap();
        }

        return schemaBuilder.build(documentType, false, fullTemplate);
    }

    /**
     * Build prompt inputs for a specific segment.
     */
    private Map<String, Object> buildPromptInputsForSegment(DocumentContext context, DocumentSegment segment,
            List<FileAttachmentDTO> segmentAttachments, SchemaResolutionResult schemaResult) {
        Map<String, Object> inputs = new HashMap<>();
        inputs.put("caseId", context.getCaseId());

        // Determine documentId for PromptExecution tracking.
        // Use documentId if available, otherwise fallback to groupId
        if (context.getDocumentId() != null && !context.getDocumentId().isEmpty()) {
            inputs.put("documentId", context.getDocumentId());
        }
        else if (context.getGroupId() != null) {
            // Fallback: use groupId if no document ID available
            inputs.put("groupId", context.getGroupId());
        }

        inputs.put("segment_pages", segment.getPageIndices());
        inputs.put("attachments", segmentAttachments.stream().map(this::toPromptAttachment).toList());

        if (segment.getDocumentType() == DocumentType.PASSPORT) {
            inputs.put("passport_rules", true);
        }

        if (segment.getDocumentType() != DocumentType.PASSPORT) {
            Map<String, Object> profileContext = profileContextExtractor.extractForOcr(context.getCaseId());
            if (!profileContext.isEmpty()) {
                inputs.put("profile_context", profileContext);
            }
        }

        List<Map<String, Object>> llmRules = schemaResult.llmRules();
        if (llmRules != null && !llmRules.isEmpty()) {
            inputs.put("llm_rules", llmRules);
        }

        return inputs;
    }

}
