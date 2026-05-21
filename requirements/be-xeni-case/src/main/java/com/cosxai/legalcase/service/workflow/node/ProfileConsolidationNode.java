package com.cosxai.legalcase.service.workflow.node;

import com.cosxai.legalcase.service.ProfileDummyDataService;
import com.cosxai.legalcase.util.StructuredOutputSchemaAdapter;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.dto.ProfileConsolidationResult;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.schema.ComposedSchema;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.cosxai.legalcase.util.DataCleaningUtils;
import com.cosxai.legalcase.util.DeepUnionMergeUtils;
import com.cosxai.legalcase.util.JsonParsingUtils;
import com.cosxai.legalcase.util.ProfileConsolidationCompletenessValidator;
import com.cosxai.legalcase.util.SchemaExpressionEvaluator;
import com.cosxai.legalcase.util.SchemaKeyNormalizationUtils;
import com.cosxai.legalcase.util.SchemaTemplateGenerator;
import com.cosxai.legalcase.util.TextTransliterationUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import jakarta.persistence.EntityManager;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Enhanced profile consolidation node with built-in concurrency control Uses
 * DocumentContext's static AtomicBoolean + CAS for thread-safe consolidation coordination
 * Consolidates profile data from ALL validated documents in a case using AI-driven
 * prompts
 *
 * Execution order: 4 (after validation completion, order 3)
 *
 * CRITICAL BUSINESS RULES: 1. Only executes when ALL documents in case have
 * VALIDATION_COMPLETED status 2. Only processes documents with VALIDATION_COMPLETED
 * status for consolidation 3. Will NOT start if any documents are still in validation
 * process (VALIDATING, VALIDATION_FAILED) 4. Ensures complete validation workflow before
 * consolidation begins 5. Uses AtomicBoolean + CAS to ensure only ONE thread processes
 * consolidation per case
 *
 * CONCURRENCY CONTROL: - DocumentContext.tryStartConsolidation() - Atomic lock
 * acquisition - DocumentContext.finishConsolidation() - Lock release with timing -
 * DocumentContextCleanupService - Periodic cleanup of stale locks
 *
 * Document scope: Processes ALL VALIDATION_COMPLETED documents in the case (case-level
 * scope) ensuring comprehensive consolidation across all successfully validated documents
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProfileConsolidationNode extends AbstractWorkflowNode {

    private static final String META_BATCH_DOCUMENT_IDS = "batch_document_ids_for_status_update";

    private static final String META_BATCH_DOCUMENT_COUNT = "batch_document_count";

    private static final String META_BATCH_ERRORS = "batch_processing_errors";

    private static final String META_BATCH_TOTAL_ERROR_COUNT = "total_batch_error_count";

    private static final String META_BATCH_DOCUMENTS_WITH_ERRORS = "documents_with_errors";

    private static final BatchErrorSummary EMPTY_ERRORS = new BatchErrorSummary(Collections.emptyMap(), 0L);

    /**
     * Default visa type to use when LegalCase.visaType is null. This allows document
     * processing to proceed before the user sets a specific visa type. Consistent with
     * OcrSchemaResolver's default behavior.
     */
    private static final VisaType DEFAULT_VISA_TYPE = VisaType.NATURALISATION;

    private final ProfileDummyDataService profileDummyDataService;

    private record BatchErrorSummary(Map<String, List<ProcessingError>> errors, long totalErrorCount) {

        BatchErrorSummary {
            errors = errors != null ? Collections.unmodifiableMap(new LinkedHashMap<>(errors)) : Collections.emptyMap();
        }

        int documentsWithErrors() {
            return (int) errors.values().stream().filter(list -> list != null && !list.isEmpty()).count();
        }

        boolean hasErrors(String documentId) {
            List<ProcessingError> documentErrors = errors.get(documentId);
            return documentErrors != null && !documentErrors.isEmpty();
        }
    }

    private record ConsolidationBatch(List<CaseDocument> documents, BatchErrorSummary errors) {

        ConsolidationBatch {
            documents = documents != null ? List.copyOf(documents) : List.of();
            errors = errors != null ? errors : EMPTY_ERRORS;
        }

        boolean isEmpty() {
            return documents.isEmpty();
        }
    }

    // Dependencies
    private final PromptExecutionService promptExecutionService;

    private final ProfileRepository profileRepository;

    private final VisaProfileSchemaRegistry schemaRegistry;

    private final LegalCaseRepository legalCaseRepository;

    private final DocumentGroupRepository documentGroupRepository;

    private final ObjectMapper objectMapper;

    private final EntityManager entityManager;

    // Configuration
    @Value("${app.prompt.templates.profile-consolidation:Profile Data Consolidation}")
    private String profileConsolidationPromptName;

    @Value("${app.profile.consolidation.strategy:MERGE}")
    private String defaultConsolidationStrategy;

    @Value("${app.profile.consolidation.use-structured-outputs:false}")
    private boolean useStructuredOutputs;

    @Value("${app.profile.consolidation.structured-outputs.chunk-processing:false}")
    private boolean useChunkedProcessing;

    @Override
    public void process(DocumentContext context) {
        // Try to acquire consolidation lock using DocumentContext's built-in
        // AtomicBoolean + CAS
        if (!context.tryStartConsolidation()) {
            log.info("Consolidation already in progress for case: {}, current thread skipping", context.getCaseId());
            return;
        }

        try {
            // Check if this is group-based processing (no document IDs needed)
            boolean isGroupMode = context.getGroupId() != null && !context.getGroupId().trim().isEmpty();

            if (isGroupMode) {
                log.info("Group-based consolidation for case: {}, groupId: {}", context.getCaseId(),
                        context.getGroupId());
                // Group mode: skip document status management, use simplified processing
                processWithCompleteManagement(context, ProcessingConfiguration.builder()
                    .startStatus(null) // No status transition for group mode
                    .successStatus(null)
                    .failureStatus(null)
                    .eventType("PROFILE_CONSOLIDATION")
                    .build());
                return;
            }

            // Document-based processing: require eligible document IDs
            @SuppressWarnings("unchecked")
            List<String> eligibleDocumentIds = (List<String>) getMetadata(context, META_BATCH_DOCUMENT_IDS, List.class,
                    List.of());

            if (eligibleDocumentIds.isEmpty()) {
                return;
            }

            List<CaseDocument> eligibleDocuments = caseDocumentRepository.findAllById(eligibleDocumentIds);
            if (eligibleDocuments.isEmpty()) {
                log.info("Unable to load documents for consolidation in case: {}", context.getCaseId());
                return;
            }

            // Use standard complete management template with overridden status update
            // methods
            processWithCompleteManagement(context,
                    ProcessingConfiguration.builder()
                        .startStatus(CaseDocument.DocumentStatus.PROFILE_CONSOLIDATING)
                        .successStatus(CaseDocument.DocumentStatus.COMPLETED)
                        .failureStatus(CaseDocument.DocumentStatus.REJECTED)
                        .eventType("PROFILE_CONSOLIDATION")
                        .build());

        }
        finally {
            // Always release the consolidation lock
            context.finishConsolidation();
        }
    }

    @Override
    protected void doProcess(DocumentContext context) {
        log.info("Starting profile consolidation for case: {}", context.getCaseId());
        ConsolidationBatch batch = buildConsolidationBatch(context);

        // Check if this is group-based processing
        boolean isGroupMode = context.getGroupId() != null && !context.getGroupId().trim().isEmpty();

        // For group mode, empty documents list is expected (data comes from
        // DocumentGroup)
        // For document mode, empty documents list means nothing to consolidate
        if (batch.isEmpty() && !isGroupMode) {
            handleConsolidationResult(context, batch, createFailedResult("Empty documents for consolidation"));
            return;
        }

        reportProfileConsolidationStarted(context, batch);

        // Skip document validation for group mode (no documents to validate)
        if (!isGroupMode) {
            validateDocumentsForConsolidation(batch.documents(), context);
            // If validation added errors, stop processing
            if (context.hasErrors()) {
                handleConsolidationResult(context, batch, createFailedResult("Document validation failed"));
                return;
            }
        }

        ProfileConsolidationResult result = executeConsolidation(context, batch.documents());

        handleConsolidationResult(context, batch, result);
    }

    @Override
    public boolean canHandle(DocumentContext context) {
        // Skip consolidation if explicitly disabled (used for parallel group processing)
        // Consolidation will be run once after all groups complete OCR
        if (context.isSkipProfileConsolidation()) {
            log.debug("Skipping consolidation: skipProfileConsolidation flag is set for group {}",
                    context.getGroupId());
            return false;
        }

        if (context.getCaseId() == null) {
            return false;
        }

        if (context.getProfileId() == null) {
            return false;
        }

        // For group-based processing, check if ALL groups in batch have completed OCR
        if (context.getGroupId() != null && !context.getGroupId().trim().isEmpty()) {
            // Check if this is batch group processing (multiple groups)
            if (context.isBatchGroupProcessing()) {
                // Wait for ALL groups to complete OCR before consolidation
                if (!context.allGroupsCompletedOcr()) {
                    log.debug("Skipping consolidation for group {}: waiting for all {} groups to complete OCR",
                            context.getGroupId(), context.getBatchGroupIds().size());
                    return false;
                }
                log.info("All {} groups completed OCR, proceeding with batch consolidation",
                        context.getBatchGroupIds().size());
            }
            // Single group or all groups completed - check if current group has data
            return hasGroupDataForConsolidation(context.getGroupId());
        }

        // For document-based processing, use existing validation check
        return hasValidationCompletedSuccessfully(context);
    }

    /**
     * Check if DocumentGroup has extracted data ready for consolidation.
     */
    private boolean hasGroupDataForConsolidation(String groupId) {
        try {
            Optional<DocumentGroup> groupOpt = documentGroupRepository.findById(groupId);
            if (groupOpt.isEmpty()) {
                log.debug("Group not found for consolidation check: {}", groupId);
                return false;
            }

            DocumentGroup group = groupOpt.get();
            if (group.getMetadataJson() == null || group.getMetadataJson().trim().isEmpty()) {
                log.debug("Group {} has no extracted data for consolidation", groupId);
                return false;
            }

            // Group must not be evidence-only
            if (Boolean.TRUE.equals(group.getIsEvidenceOnly())) {
                log.debug("Group {} is evidence-only, skipping consolidation", groupId);
                return false;
            }

            log.debug("Group {} has data ready for consolidation", groupId);
            return true;
        }
        catch (Exception e) {
            log.error("Error checking group data for consolidation: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public int getOrder() {
        return 5; // After validation (order 4)
    }

    private List<String> resolveBatchDocumentIds(DocumentContext context) {
        List<String> batchDocumentIds = context.getBatchDocumentIds();
        if (batchDocumentIds == null || batchDocumentIds.isEmpty()) {
            return List.of();
        }

        return batchDocumentIds.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(id -> !id.isEmpty())
            .distinct()
            .collect(Collectors.toList());
    }

    private void prepareBatchMetadata(DocumentContext context, List<String> documentIds) {
        setMetadata(context, META_BATCH_DOCUMENT_IDS, List.copyOf(documentIds));
        setMetadata(context, META_BATCH_DOCUMENT_COUNT, documentIds.size());
    }

    private static final EnumSet<CaseDocument.DocumentStatus> ALLOWED_PRE_CONSOLIDATION_STATUSES = EnumSet.of(
            CaseDocument.DocumentStatus.VALIDATION_COMPLETED, CaseDocument.DocumentStatus.VALIDATION_FAILED,
            CaseDocument.DocumentStatus.COMPLETED, CaseDocument.DocumentStatus.REJECTED,
            CaseDocument.DocumentStatus.OCR_FAILED);

    private List<String> determineEligibleDocumentIds(DocumentContext context) {
        // CRITICAL: Clear JPA first-level cache to force fresh database reads
        // This prevents stale status reads during concurrent document processing
        // When TypedOcr hits cache and processes very fast, multiple threads may
        // reach this point simultaneously and read outdated document statuses
        // from EntityManager cache, even though DocumentStatusManager has already
        // committed status updates via auto-commit
        entityManager.clear();
        log.debug("Cleared EntityManager cache before querying document statuses for case {}", context.getCaseId());

        List<String> candidateIds;

        if (context.isBatchProcessing()) {
            candidateIds = resolveBatchDocumentIds(context);
        }
        else {
            String documentId = context.getDocumentId();
            candidateIds = (documentId != null && !documentId.trim().isEmpty()) ? List.of(documentId.trim())
                    : List.of();
        }

        if (candidateIds.isEmpty()) {
            return List.of();
        }

        List<CaseDocument> documents = caseDocumentRepository.findAllById(candidateIds);

        if (documents.size() != candidateIds.size()) {
            log.warn("Expected {} documents but found {} while determining eligible documents for case {}",
                    candidateIds.size(), documents.size(), context.getCaseId());
        }

        // Debug log: Verify fresh status reads after cache clear
        Map<String, String> statusMap = documents.stream()
            .collect(Collectors.toMap(doc -> doc.getId().substring(0, Math.min(8, doc.getId().length())),
                    doc -> doc.getStatus().name()));
        log.debug("Fresh document statuses for case {} (after cache clear): {}", context.getCaseId(), statusMap);

        boolean allDocumentsCompletedProcessing = documents.stream()
            .allMatch(doc -> ALLOWED_PRE_CONSOLIDATION_STATUSES.contains(doc.getStatus()));

        if (!allDocumentsCompletedProcessing) {
            log.info(
                    "Validation check failed: batch for case {} still contains documents outside completed statuses {}",
                    context.getCaseId(), ALLOWED_PRE_CONSOLIDATION_STATUSES);
            return List.of();
        }

        // All VALIDATION_COMPLETED documents are eligible for consolidation
        // Evidence-only filtering is now done at the DocumentGroup level
        List<CaseDocument> eligibleDocuments = documents.stream()
            .filter(doc -> doc.getStatus() == CaseDocument.DocumentStatus.VALIDATION_COMPLETED)
            .toList();

        log.debug("Filtered {} documents that are not VALIDATION_COMPLETED for case {}",
                documents.size() - eligibleDocuments.size(), context.getCaseId());

        return eligibleDocuments.stream().map(CaseDocument::getId).toList();
    }

    private ConsolidationBatch buildConsolidationBatch(DocumentContext context) {
        BatchErrorSummary errorSummary = collectBatchErrors(context);

        // For group-based processing, documents list may be empty
        // The extracted data comes from DocumentGroup.metadataJson instead
        if (context.getGroupId() != null && !context.getGroupId().trim().isEmpty()) {
            log.debug("Building consolidation batch for group-based processing: groupId={}", context.getGroupId());
            // Return empty documents list - data will be extracted from group in
            // buildConsolidationParameters
            return new ConsolidationBatch(Collections.emptyList(), errorSummary);
        }

        List<CaseDocument> documents = getProcessedDocuments(context);
        return new ConsolidationBatch(documents, errorSummary);
    }

    /**
     * Collect batch processing errors for display without affecting document status
     */
    private BatchErrorSummary collectBatchErrors(DocumentContext context) {
        if (!context.isBatchProcessing()) {
            log.debug("Not in batch processing mode, skipping batch error collection");
            setMetadata(context, META_BATCH_ERRORS, new HashMap<>());
            setMetadata(context, META_BATCH_TOTAL_ERROR_COUNT, 0L);
            setMetadata(context, META_BATCH_DOCUMENTS_WITH_ERRORS, 0);
            return EMPTY_ERRORS;
        }

        Map<String, List<ProcessingError>> allBatchErrors = Optional.ofNullable(context.getAllBatchErrors())
            .map(errors -> new LinkedHashMap<>(errors))
            .orElseGet(LinkedHashMap::new);

        long totalErrorCount = context.getBatchErrorCount();

        if (totalErrorCount > 0) {
            log.info("Collected {} total errors across {} documents in batch for case: {} (for summary display only)",
                    totalErrorCount, allBatchErrors.size(), context.getCaseId());

            allBatchErrors.forEach((documentId, errors) -> {
                if (errors != null && !errors.isEmpty()) {
                    log.debug("Document {} has {} errors for display: {}", documentId, errors.size(),
                            errors.stream().map(ProcessingError::getErrorCode).collect(Collectors.joining(", ")));
                }
            });
        }
        else {
            log.debug("No processing errors found in batch for case: {}", context.getCaseId());
        }

        setMetadata(context, META_BATCH_ERRORS, allBatchErrors);
        setMetadata(context, META_BATCH_TOTAL_ERROR_COUNT, totalErrorCount);
        setMetadata(context, META_BATCH_DOCUMENTS_WITH_ERRORS, allBatchErrors.size());

        return new BatchErrorSummary(allBatchErrors, totalErrorCount);
    }

    private void reportProfileConsolidationStarted(DocumentContext context, ConsolidationBatch batch) {
        String consolidationStrategy = defaultConsolidationStrategy != null ? defaultConsolidationStrategy : "default";
        com.cosxai.legalcase.service.workflow.ProgressReporter.reportProfileConsolidationStarted(context,
                context.getProfileId(), batch.documents().size(), consolidationStrategy);
    }

    private void handleConsolidationResult(DocumentContext context, ConsolidationBatch batch,
            ProfileConsolidationResult result) {
        Map<String, Object> consolidationMetadata = new HashMap<>();

        if (batch.errors().totalErrorCount() > 0) {
            log.debug("Batch consolidation completed with {} accumulated errors", batch.errors().totalErrorCount());
        }

        // Check if this is group-based processing
        boolean isGroupMode = context.getGroupId() != null && !context.getGroupId().trim().isEmpty();

        if (result.isSuccess() && result.getConsolidatedProfile() != null) {
            updateContextWithResults(context, result);
            saveConsolidatedProfile(context, result);

            // Update DocumentGroup status and metadata for group-based processing
            if (isGroupMode) {
                updateDocumentGroupAfterConsolidation(context.getGroupId(), result, true);
            }

            consolidationMetadata.put("consolidation_confidence", result.getConsolidationConfidence());
            if (result.getConsolidationSummary() != null) {
                consolidationMetadata.put("fields_updated", result.getConsolidationSummary().getFieldsUpdated());
                consolidationMetadata.put("batch_documents_updated",
                        result.getConsolidationSummary().getDocumentsProcessed());
            }
            consolidationMetadata.put("processing_scope", "profile_consolidation");

            com.cosxai.legalcase.service.workflow.ProgressReporter.reportProfileConsolidationCompleted(context,
                    context.getProfileId(), true, null, consolidationMetadata);
        }
        else {
            String errorMsg = Optional.ofNullable(result.getErrorMessage()).orElse("Consolidation failed");
            context.addError(new ProcessingError("CONSOLIDATION_FAILED", errorMsg));

            // Update DocumentGroup status for group-based processing (failure case)
            if (isGroupMode) {
                updateDocumentGroupAfterConsolidation(context.getGroupId(), result, false);
            }

            com.cosxai.legalcase.service.workflow.ProgressReporter.reportProfileConsolidationCompleted(context,
                    context.getProfileId(), false, errorMsg, consolidationMetadata);
        }

        setMetadata(context, "consolidation_result", result);
    }

    /**
     * Update DocumentGroup after consolidation completes. Updates metadataJson with
     * consolidated data and status to COMPLETED/FAILED.
     */
    @Transactional
    protected void updateDocumentGroupAfterConsolidation(String groupId, ProfileConsolidationResult result,
            boolean success) {
        try {
            Optional<DocumentGroup> groupOpt = documentGroupRepository.findById(groupId);
            if (groupOpt.isEmpty()) {
                log.warn("DocumentGroup not found for post-consolidation update: {}", groupId);
                return;
            }

            DocumentGroup group = groupOpt.get();

            group.setStatus(DocumentGroup.GroupStatus.COMPLETED);
            if (success && result.getConsolidatedProfile() != null) {
                // Update metadataJson with consolidated profile data
                String consolidatedJson = objectMapper.writeValueAsString(result.getConsolidatedProfile());
                group.setMetadataJson(consolidatedJson);
                log.info("Updated DocumentGroup {} metadataJson with consolidated data, status=COMPLETED", groupId);
            }
            else {
                log.info("Updated DocumentGroup {} status=FAILED (consolidation error: {})", groupId,
                        result.getErrorMessage());
            }

            documentGroupRepository.save(group);

        }
        catch (Exception e) {
            log.error("Failed to update DocumentGroup {} after consolidation: {}", groupId, e.getMessage(), e);
        }
    }

    // ========== POLYMORPHIC DOCUMENT STATUS UPDATE ==========

    /**
     * Polymorphic override of updateDocumentStatus to support intelligent batch document
     * updates
     *
     * IMPORTANT: This method now intelligently handles batch updates: - For
     * PROFILE_CONSOLIDATING (start status): Only updates documents with
     * VALIDATION_COMPLETED status This prevents updating documents that failed validation
     * or are in other states - For SUCCESS status: Updates ALL batch documents to
     * COMPLETED (successful consolidation) - For FAILURE status: Only updates documents
     * that have ACTUAL errors to REJECTED Documents without errors remain in their
     * current status or get COMPLETED
     *
     * This prevents the bug where correct documents get REJECTED due to errors in other
     * documents.
     */
    @Override
    @Transactional
    protected void updateDocumentStatus(DocumentContext context, CaseDocument.DocumentStatus status) {
        // Skip status update for group-based processing (no documents to update)
        if (context.getGroupId() != null && !context.getGroupId().trim().isEmpty()) {
            log.debug("Skipping document status update for group-based consolidation: groupId={}",
                    context.getGroupId());
            return;
        }

        // Check if batch document IDs are stored in metadata (indicates batch mode)
        @SuppressWarnings("unchecked")
        List<String> batchDocumentIds = (List<String>) getMetadata(context, META_BATCH_DOCUMENT_IDS, List.class, null);

        if (batchDocumentIds != null && !batchDocumentIds.isEmpty()) {
            // Batch mode: Use intelligent batch status update
            updateBatchDocumentStatusIntelligently(context, batchDocumentIds, status);
        }
    }

    /**
     * Intelligently update batch document status based on individual document errors
     * @param context Document context
     * @param documentIds List of document IDs to update
     * @param intendedStatus The status that would be set in non-batch mode
     */
    @Transactional
    public void updateBatchDocumentStatusIntelligently(DocumentContext context, List<String> documentIds,
            CaseDocument.DocumentStatus intendedStatus) {
        try {
            // Fetch all documents by IDs
            List<CaseDocument> documents = caseDocumentRepository.findAllById(documentIds);

            if (documents.size() != documentIds.size()) {
                log.warn("Expected {} documents but found {} for batch status update", documentIds.size(),
                        documents.size());
            }

            // Get batch errors to determine which documents actually have problems
            Map<String, List<ProcessingError>> batchErrors = context.getAllBatchErrors();

            int successCount = 0;
            int rejectCount = 0;
            int skippedCount = 0;

            // Update status for each document based on its individual error status
            for (CaseDocument document : documents) {
                CaseDocument.DocumentStatus finalStatus;

                if (intendedStatus == CaseDocument.DocumentStatus.PROFILE_CONSOLIDATING) {
                    // For start status (PROFILE_CONSOLIDATING): Only update documents
                    // with VALIDATION_COMPLETED status
                    // This prevents updating documents that failed validation or are in
                    // other states
                    if (document.getStatus() != CaseDocument.DocumentStatus.VALIDATION_COMPLETED) {
                        log.debug(
                                "Document {} skipped for PROFILE_CONSOLIDATING update: current status is {} (not VALIDATION_COMPLETED)",
                                document.getId(), document.getStatus());
                        skippedCount++;
                        continue;
                    }
                    finalStatus = CaseDocument.DocumentStatus.PROFILE_CONSOLIDATING;
                    successCount++;
                    log.debug("Document {} updated from VALIDATION_COMPLETED to PROFILE_CONSOLIDATING",
                            document.getId());
                }
                else if (intendedStatus == CaseDocument.DocumentStatus.REJECTED) {
                    // For failure case: Only reject documents that actually have errors
                    List<ProcessingError> documentErrors = batchErrors.get(document.getId());
                    boolean hasErrors = documentErrors != null && !documentErrors.isEmpty();

                    if (hasErrors) {
                        finalStatus = CaseDocument.DocumentStatus.REJECTED;
                        rejectCount++;
                        log.debug("Document {} has {} errors, setting to REJECTED", document.getId(),
                                documentErrors.size());
                    }
                    else {
                        // Document has no errors, should be COMPLETED even if
                        // consolidation overall failed
                        finalStatus = CaseDocument.DocumentStatus.COMPLETED;
                        document.setIsActive(true); // Activate document on successful
                                                    // completion
                        successCount++;
                        log.debug(
                                "Document {} has no errors, setting to COMPLETED and ACTIVE despite consolidation failure",
                                document.getId());
                    }
                }
                else {
                    // For success case: All documents get the intended status
                    finalStatus = intendedStatus;
                    if (finalStatus == CaseDocument.DocumentStatus.COMPLETED) {
                        document.setIsActive(true); // Activate document on successful
                                                    // completion
                        log.debug("Document {} set to COMPLETED and ACTIVE", document.getId());
                    }
                    successCount++;
                }

                document.setStatus(finalStatus);
            }

            // Batch save for better performance
            caseDocumentRepository.saveAll(documents);

            if (intendedStatus == CaseDocument.DocumentStatus.PROFILE_CONSOLIDATING) {
                log.info(
                        "Batch status update to PROFILE_CONSOLIDATING for case: {} - {} documents updated, {} documents skipped (not VALIDATION_COMPLETED)",
                        context.getCaseId(), successCount, skippedCount);
            }
            else {
                log.info(
                        "Intelligent batch update completed for case: {} - {} documents COMPLETED, {} documents REJECTED (intended: {})",
                        context.getCaseId(), successCount, rejectCount, intendedStatus);
            }

        }
        catch (Exception e) {
            log.error("Failed to intelligently update batch document status for case {}: {}", context.getCaseId(),
                    e.getMessage(), e);
            throw new RuntimeException("Intelligent batch document status update failed", e);
        }
    }

    /**
     * Check if validation has completed successfully for ALL documents in current batch
     * ProfileConsolidationNode should only run after ALL documents have
     * VALIDATION_COMPLETED status
     *
     * Business Rule: Consolidation can only start when: 1. ALL documents have
     * VALIDATION_COMPLETED status 2. NO documents are still in validation process
     * (VALIDATING, VALIDATION_FAILED, etc.) 3. ALL documents have valid extracted data
     * (metadataJson)
     */
    private boolean hasValidationCompletedSuccessfully(DocumentContext context) {
        try {
            List<String> eligibleDocumentIds = determineEligibleDocumentIds(context);

            if (eligibleDocumentIds.isEmpty()) {
                log.info(
                        "Validation check failed: no VALIDATION_COMPLETED documents available for consolidation in case {}",
                        context.getCaseId());
                return false;
            }

            prepareBatchMetadata(context, eligibleDocumentIds);

            log.info("Validation check passed: {} documents eligible for consolidation in case {}",
                    eligibleDocumentIds.size(), context.getCaseId());

            return true;

        }
        catch (Exception e) {
            log.error("Failed to check validation completed documents: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Get processed documents for consolidation - Current batch documents with
     * PROFILE_CONSOLIDATING status
     *
     * FIXED: Now correctly queries current batch documents with PROFILE_CONSOLIDATING
     * status
     *
     * Business Rule: Only documents in current batch that have been successfully updated
     * to PROFILE_CONSOLIDATING status should be included in consolidation
     */
    private List<CaseDocument> getProcessedDocuments(DocumentContext context) {
        try {
            String caseId = context.getCaseId();
            if (caseId == null || caseId.trim().isEmpty()) {
                log.warn("No case ID available for processing");
                return Collections.emptyList();
            }

            // Get batch document IDs from metadata (set during process() method)
            @SuppressWarnings("unchecked")
            List<String> batchDocumentIds = (List<String>) getMetadata(context, META_BATCH_DOCUMENT_IDS, List.class,
                    null);

            if (batchDocumentIds == null || batchDocumentIds.isEmpty()) {
                log.warn("No batch document IDs available for consolidation in case: {}", caseId);
                return Collections.emptyList();
            }

            // Query documents by IDs (they should now have PROFILE_CONSOLIDATING status)
            List<CaseDocument> batchDocuments = caseDocumentRepository.findAllById(batchDocumentIds);

            log.debug("Retrieved {} documents from current batch for consolidation in case: {}", batchDocuments.size(),
                    caseId);

            // Verify documents have correct status and valid data
            List<CaseDocument> validDocuments = batchDocuments.stream()
                .filter(this::isValidForConsolidation)
                .collect(Collectors.toList());

            return validDocuments;

        }
        catch (Exception e) {
            log.error("Failed to retrieve processed documents for case: {}", context.getCaseId(), e);
            context.addError(
                    new ProcessingError("DOCUMENT_RETRIEVAL_ERROR", "Failed to retrieve documents: " + e.getMessage()));
            return Collections.emptyList();
        }
    }

    /**
     * Check if document is valid for consolidation
     *
     * Business Rule: Document must meet ALL these criteria: 1. Status =
     * PROFILE_CONSOLIDATING (documents in current processing batch) 2. Has valid
     * metadataJson (extracted data from validation phase) 3. MetadataJson is not empty
     */
    private boolean isValidForConsolidation(CaseDocument document) {
        boolean hasValidStatus = document.getStatus() == CaseDocument.DocumentStatus.PROFILE_CONSOLIDATING;
        boolean hasValidData = !JsonParsingUtils.isExtractedDataEmpty(document.getMetadataJson());

        boolean isValid = hasValidStatus && hasValidData;
        if (!isValid) {
            log.debug("Document {} excluded from consolidation: status={}, hasData={}", document.getId(),
                    document.getStatus(), hasValidData);
        }

        return isValid;
    }

    /**
     * Validate documents for consolidation - ensures all documents are in
     * PROFILE_CONSOLIDATING status
     *
     * Business Rule Verification: 1. At least one document in PROFILE_CONSOLIDATING
     * status must be available 2. ALL documents must have PROFILE_CONSOLIDATING status
     * (double-check) 3. Profile must exist and be valid
     */
    private void validateDocumentsForConsolidation(List<CaseDocument> documents, DocumentContext context) {
        if (documents.isEmpty()) {
            context.addError(new ProcessingError("NO_CONSOLIDATING_DOCUMENTS",
                    "No documents with PROFILE_CONSOLIDATING status available for consolidation"));
            return;
        }

        if (context.getProfileId() == null) {
            context.addError(new ProcessingError("NO_PROFILE_ID", "Profile ID is required for consolidation"));
            return;
        }

        // Check profile exists
        if (!profileRepository.existsById(context.getProfileId())) {
            context.addError(new ProcessingError("PROFILE_NOT_FOUND", "Profile not found: " + context.getProfileId()));
            return;
        }

        // Double-check: Ensure ALL documents have PROFILE_CONSOLIDATING status
        // This is a safety check in case filtering logic missed something
        List<CaseDocument> nonConsolidatingDocs = documents.stream()
            .filter(doc -> doc.getStatus() != CaseDocument.DocumentStatus.PROFILE_CONSOLIDATING)
            .collect(Collectors.toList());

        if (!nonConsolidatingDocs.isEmpty()) {
            String nonConsolidatingIds = nonConsolidatingDocs.stream()
                .map(CaseDocument::getId)
                .collect(Collectors.joining(", "));

            context.addError(new ProcessingError("INVALID_DOCUMENT_STATUS",
                    String.format("Found %d documents without PROFILE_CONSOLIDATING status: %s",
                            nonConsolidatingDocs.size(), nonConsolidatingIds)));
            return;
        }

        log.info("Validation passed: {} documents with PROFILE_CONSOLIDATING status ready for consolidation",
                documents.size());
    }

    /**
     * Execute consolidation process with performance monitoring OPTIMIZATION: Track
     * payload size and execution time for performance analysis NEW: Support for
     * Structured Outputs with guaranteed schema compliance
     */
    private ProfileConsolidationResult executeConsolidation(DocumentContext context, List<CaseDocument> documents) {
        long startTime = System.currentTimeMillis();

        try {
            // Build consolidation parameters
            Map<String, Object> parameters = buildConsolidationParameters(context, documents);

            // OPTIMIZATION: Log payload size for performance monitoring
            String payloadJson = (String) parameters.get("json_template");
            int payloadSize = payloadJson != null ? payloadJson.length() : 0;

            // Choose execution path based on configuration
            if (useStructuredOutputs) {
                log.info(
                        "🔧 Consolidation starting with STRUCTURED OUTPUTS for case {}: {} documents, payload {} chars",
                        context.getCaseId(), documents.size(), payloadSize);
                return executeConsolidationWithStructuredOutputs(context, documents, parameters, startTime);
            }
            else {
                log.info("📊 Consolidation starting (legacy mode) for case {}: {} documents, payload {} chars",
                        context.getCaseId(), documents.size(), payloadSize);
                return executeConsolidationLegacy(context, parameters, payloadSize, documents.size(), startTime);
            }

        }
        catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.error("❌ Error during consolidation execution for case {} after {}ms: {}", context.getCaseId(),
                    duration, e.getMessage(), e);
            context.addError(new ProcessingError("CONSOLIDATION_ERROR", "Consolidation failed: " + e.getMessage()));
            return createFailedResult(e.getMessage());
        }
    }

    /**
     * Execute consolidation with OpenAI Structured Outputs for 100% schema compliance
     */
    private ProfileConsolidationResult executeConsolidationWithStructuredOutputs(DocumentContext context,
            List<CaseDocument> documents, Map<String, Object> parameters, long startTime) {
        try {
            // Get the JSON Schema for this case's visa type (filtered for section if
            // applicable)
            Map<String, Object> jsonSchema = context.hasSectionMountPaths()
                    ? resolveAndAdaptJsonSchema(context.getCaseId(), context.getSectionMountPaths())
                    : resolveAndAdaptJsonSchema(context.getCaseId());

            log.info("Using Structured Outputs with schema: {} top-level properties, {} definitions",
                    jsonSchema.containsKey("properties") ? ((Map<?, ?>) jsonSchema.get("properties")).size() : 0,
                    jsonSchema.containsKey("definitions") ? ((Map<?, ?>) jsonSchema.get("definitions")).size() : 0);

            // Execute with Structured Outputs
            PromptExecution execution = promptExecutionService.executePromptWithStructuredOutputs(
                    profileConsolidationPromptName, parameters, jsonSchema, null, false);

            long duration = System.currentTimeMillis() - startTime;

            if (execution.isSuccessful() && execution.getContent() != null) {
                ProfileConsolidationResult parsed = parseConsolidationResult(execution.getContent());
                return ensureCompletenessOrFallback(parsed, parameters, documents.size());
            }
            else {
                String errorMsg = "Structured Outputs consolidation failed: " + execution.getErrorMessage();
                log.error("❌ Structured Outputs consolidation failed for case {} after {}ms: {}", context.getCaseId(),
                        duration, errorMsg);
                context.addError(new ProcessingError("STRUCTURED_OUTPUTS_ERROR", errorMsg));
                return createFailedResult(errorMsg);
            }

        }
        catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.error("❌ Structured Outputs execution error for case {} after {}ms: {}", context.getCaseId(), duration,
                    e.getMessage(), e);
            throw e;
        }
    }

    /**
     * Legacy consolidation execution (original implementation)
     */
    private ProfileConsolidationResult executeConsolidationLegacy(DocumentContext context,
            Map<String, Object> parameters, int payloadSize, int documentsProcessed, long startTime) {
        try {
            // Execute consolidation prompt (original way)
            PromptExecution execution = promptExecutionService.executePrompt(profileConsolidationPromptName,
                    parameters);

            long duration = System.currentTimeMillis() - startTime;

            if (execution.isSuccessful() && execution.getContent() != null) {
                // Warn if execution is slow
                if (duration > 30000) {
                    log.warn("⚠️ SLOW CONSOLIDATION: {}ms for case {} - consider enabling Structured Outputs", duration,
                            context.getCaseId());
                }

                ProfileConsolidationResult parsed = parseConsolidationResult(execution.getContent());
                return ensureCompletenessOrFallback(parsed, parameters, documentsProcessed);
            }
            else {
                String errorMsg = "Consolidation execution failed: " + execution.getErrorMessage();
                log.error("❌ Legacy consolidation failed for case {} after {}ms: {}", context.getCaseId(), duration,
                        errorMsg);
                context.addError(new ProcessingError("CONSOLIDATION_EXECUTION_ERROR", errorMsg));
                return createFailedResult(errorMsg);
            }

        }
        catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.error("❌ Legacy consolidation error for case {} after {}ms: {}", context.getCaseId(), duration,
                    e.getMessage(), e);
            throw e;
        }
    }

    /**
     * Resolve and adapt JSON Schema for the case's visa type
     *
     * UPDATED: Creates wrapped structure with profile_consolidation wrapper to match the
     * prompt-defined output format for clarity and consistency.
     *
     * Structure: { "profile_consolidation": { ...profile schema... },
     * "consolidation_confidence": number, "fields_updated": integer,
     * "updated_fields_list": string[], "data_conflicts_found": object[],
     * "consolidation_summary": object }
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveAndAdaptJsonSchema(String caseId) {
        try {
            Map<String, Object> adaptedProfileSchema = resolveAdaptedProfileSchema(caseId);
            return wrapProfileSchema(adaptedProfileSchema);
        }
        catch (Exception e) {
            log.error("Failed to resolve JSON Schema for case {}: {}", caseId, e.getMessage(), e);
            throw new RuntimeException("Schema resolution failed", e);
        }
    }

    /**
     * Resolve and adapt JSON Schema filtered to specific section mount paths. Only
     * properties matching the given mount paths are included in the schema, reducing
     * token usage and focusing AI extraction on the relevant section.
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveAndAdaptJsonSchema(String caseId, List<String> mountPaths) {
        try {
            Map<String, Object> adaptedProfileSchema = resolveAdaptedProfileSchema(caseId);

            // Filter to section's mount paths only
            Map<String, Object> fullProperties = (Map<String, Object>) adaptedProfileSchema.get("properties");
            if (fullProperties != null && mountPaths != null && !mountPaths.isEmpty()) {
                Map<String, Object> filteredProperties = new LinkedHashMap<>();
                for (String mp : mountPaths) {
                    if (fullProperties.containsKey(mp)) {
                        filteredProperties.put(mp, fullProperties.get(mp));
                    }
                }
                adaptedProfileSchema = new LinkedHashMap<>(adaptedProfileSchema);
                adaptedProfileSchema.put("properties", filteredProperties);
                log.info("Section-targeted schema: filtered to {} properties from {} total", filteredProperties.size(),
                        fullProperties.size());
            }

            return wrapProfileSchema(adaptedProfileSchema);
        }
        catch (Exception e) {
            log.error("Failed to resolve section-targeted JSON Schema for case {}: {}", caseId, e.getMessage(), e);
            throw new RuntimeException("Schema resolution failed", e);
        }
    }

    /**
     * Resolve the adapted profile schema for a case's visa type. Shared by both full and
     * section-targeted schema resolution.
     */
    private Map<String, Object> resolveAdaptedProfileSchema(String caseId) {
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new RuntimeException("Case not found: " + caseId));

        VisaType effectiveVisaType = getEffectiveVisaType(legalCase);
        ComposedSchema schema = schemaRegistry.getSchema(effectiveVisaType);
        if (schema == null) {
            throw new RuntimeException("No active schema found for visa type: " + effectiveVisaType);
        }

        Map<String, Object> originalSchema = schema.getJsonSchema();

        // Adapt for Structured Outputs compatibility
        // Use compressSchemaExcludeComputed to remove x-computed fields from LLM prompt
        // These derived fields (like numberOfVisits) should be calculated by the system
        // after consolidation, not output by the LLM which may produce incorrect values
        return StructuredOutputSchemaAdapter.compressSchemaExcludeComputed(originalSchema);
    }

    /**
     * Wrap the adapted profile schema with the consolidation output structure.
     *
     * Structure: { "profile_consolidation": { ...profile schema... },
     * "consolidation_confidence": number, "fields_updated": integer,
     * "updated_fields_list": string[], "data_conflicts_found": object[],
     * "consolidation_summary": object }
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> wrapProfileSchema(Map<String, Object> adaptedProfileSchema) {
        Map<String, Object> wrappedSchema = new LinkedHashMap<>();
        wrappedSchema.put("type", "object");
        wrappedSchema.put("additionalProperties", false);

        Map<String, Object> rootProperties = new LinkedHashMap<>();

        // 1. profile_consolidation field (contains the full profile schema)
        Map<String, Object> profileConsolidationField = new LinkedHashMap<>();
        profileConsolidationField.put("type", "object");
        profileConsolidationField.put("properties", adaptedProfileSchema.get("properties"));
        profileConsolidationField.put("additionalProperties", false);

        // Copy definitions if present (for $ref support)
        if (adaptedProfileSchema.containsKey("definitions")) {
            profileConsolidationField.put("definitions", adaptedProfileSchema.get("definitions"));
        }
        rootProperties.put("profile_consolidation", profileConsolidationField);

        // 2. consolidation_confidence field
        Map<String, Object> confidenceField = new LinkedHashMap<>();
        confidenceField.put("type", "number");
        confidenceField.put("description", "Consolidation confidence score (0.0-1.0)");
        rootProperties.put("consolidation_confidence", confidenceField);

        // 3. fields_updated field
        Map<String, Object> fieldsUpdatedField = new LinkedHashMap<>();
        fieldsUpdatedField.put("type", "integer");
        fieldsUpdatedField.put("description", "Number of fields updated");
        rootProperties.put("fields_updated", fieldsUpdatedField);

        // 4. updated_fields_list field
        Map<String, Object> updatedFieldsListField = new LinkedHashMap<>();
        updatedFieldsListField.put("type", "array");
        updatedFieldsListField.put("description", "List of updated field paths in dot notation");
        Map<String, Object> stringItems = new LinkedHashMap<>();
        stringItems.put("type", "string");
        updatedFieldsListField.put("items", stringItems);
        rootProperties.put("updated_fields_list", updatedFieldsListField);

        // 5. data_conflicts_found field
        Map<String, Object> dataConflictsField = new LinkedHashMap<>();
        dataConflictsField.put("type", "array");
        dataConflictsField.put("description", "List of data conflicts found during consolidation");
        Map<String, Object> conflictObject = new LinkedHashMap<>();
        conflictObject.put("type", "object");
        conflictObject.put("additionalProperties", false);
        Map<String, Object> conflictProps = new LinkedHashMap<>();
        conflictProps.put("field", Map.of("type", "string"));
        conflictProps.put("resolution", Map.of("type", "string"));
        conflictObject.put("properties", conflictProps);
        dataConflictsField.put("items", conflictObject);
        rootProperties.put("data_conflicts_found", dataConflictsField);

        // 6. consolidation_summary field
        Map<String, Object> summaryField = new LinkedHashMap<>();
        summaryField.put("type", "object");
        summaryField.put("additionalProperties", false);
        Map<String, Object> summaryProps = new LinkedHashMap<>();
        summaryProps.put("fields_updated", Map.of("type", "integer"));
        summaryProps.put("documents_processed", Map.of("type", "integer"));
        summaryField.put("properties", summaryProps);
        rootProperties.put("consolidation_summary", summaryField);

        wrappedSchema.put("properties", rootProperties);

        // Copy definitions to root level (for $ref support across the schema)
        if (adaptedProfileSchema.containsKey("definitions")) {
            wrappedSchema.put("definitions", adaptedProfileSchema.get("definitions"));
        }

        int profileFieldsCount = adaptedProfileSchema.containsKey("properties")
                ? ((Map<?, ?>) adaptedProfileSchema.get("properties")).size() : 0;

        log.debug(
                "Created wrapped schema for Structured Outputs: profile_consolidation ({} fields) + 5 metadata fields",
                profileFieldsCount);

        return wrappedSchema;
    }

    /**
     * Build consolidation parameters - matches new prompt structure
     *
     * IMPORTANT: extracted_data_sources must be serialized as JSON string for LLM prompt
     *
     * For Structured Outputs mode: - profile_template = existing data only (no schema
     * structure needed) - Schema structure is enforced by JSON Schema automatically
     *
     * For Legacy mode: - profile_template = merged schema template + existing data -
     * Provides both structure guidance and current data
     *
     * For Group-based processing: - extracted_data_sources comes from
     * DocumentGroup.metadataJson instead of CaseDocument.metadataJson
     */
    private Map<String, Object> buildConsolidationParameters(DocumentContext context, List<CaseDocument> documents) {
        Map<String, Object> parameters = new HashMap<>();

        Map<String, Object> existingProfileData = resolveExistingProfileData(context.getProfileId());

        // Section-targeted: only include relevant section data for AI context
        if (context.hasSectionMountPaths()) {
            Map<String, Object> filteredData = new LinkedHashMap<>();
            for (String mountPath : context.getSectionMountPaths()) {
                if (existingProfileData.containsKey(mountPath)) {
                    filteredData.put(mountPath, existingProfileData.get(mountPath));
                }
            }
            existingProfileData = filteredData;
            log.info("Section-targeted consolidation: filtered existing profile to {} mount paths",
                    filteredData.size());
        }

        // Check for group-based processing
        List<Map<String, Object>> extractedDataSources;
        if (context.getGroupId() != null && !context.getGroupId().trim().isEmpty()) {
            // Check if this is batch group processing (multiple groups)
            if (context.isBatchGroupProcessing()) {
                // Batch group processing: collect OCR data from ALL groups
                extractedDataSources = extractAllGroupsData(context);
                log.info("Batch group consolidation: extracted {} data sources from {} groups",
                        extractedDataSources.size(), context.getBatchGroupIds().size());
            }
            else {
                // Single group processing: extract data from current group only
                extractedDataSources = extractGroupData(context.getGroupId());
                log.info("Single group consolidation: extracted {} data sources from group {}",
                        extractedDataSources.size(), context.getGroupId());
            }
        }
        else {
            // Document-based processing: extract data from CaseDocuments
            // Filter to only include documents with PROFILE_CONSOLIDATING status
            // (successful ones)
            List<CaseDocument> successfulDocuments = documents.stream()
                .filter(doc -> doc.getStatus() == CaseDocument.DocumentStatus.PROFILE_CONSOLIDATING)
                .collect(Collectors.toList());

            if (successfulDocuments.size() < documents.size()) {
                log.info("Filtered {} documents by status, consolidating {} successful documents",
                        documents.size() - successfulDocuments.size(), successfulDocuments.size());
            }

            // Add extracted data from successful documents only
            extractedDataSources = successfulDocuments.stream()
                .map(this::extractDocumentData)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        }

        // Build profile_template based on mode
        Map<String, Object> profileTemplate;
        if (useStructuredOutputs) {
            // Structured Outputs mode: Only include existing data (no schema needed)
            profileTemplate = DataCleaningUtils.cleanEmptyValues(existingProfileData);
            if (profileTemplate == null) {
                profileTemplate = new LinkedHashMap<>();
            }
            log.debug("Using existing data only for Structured Outputs mode ({} fields)",
                    DataCleaningUtils.countNonEmptyFields(profileTemplate));
        }
        else {
            // Legacy mode: Merge schema template with existing data for structure
            // guidance
            // profileTemplate = buildJsonTemplateBaseline(context.getCaseId(),
            // existingProfileData);
            profileTemplate = DataCleaningUtils.cleanEmptyValues(existingProfileData);
            log.debug("Using merged template+data for legacy mode ({} fields)",
                    DataCleaningUtils.countNonEmptyFields(profileTemplate));
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("profile_template", profileTemplate);
        payload.put("extracted_data_sources", extractedDataSources);
        payload.put("consolidation_strategy", defaultConsolidationStrategy);

        Map<String, Object> caseContext = new LinkedHashMap<>();
        caseContext.put("case_id", context.getCaseId());
        caseContext.put("document_count", documents.size());
        payload.put("case_context", caseContext);

        // Add caseId at top level for prompt execution tracking
        parameters.put("caseId", context.getCaseId());

        try {
            String payloadJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(payload);
            parameters.put("json_template", payloadJson);
            log.debug("Built consolidation payload: {} documents, payload size: {} chars", documents.size(),
                    payloadJson.length());
        }
        catch (JsonProcessingException e) {
            log.error("Failed to serialize profile consolidation payload: {}", e.getMessage());
            parameters.put("json_template", "{}");
        }

        return parameters;
    }

    /**
     * Extract document data for consolidation with aggressive empty value cleaning
     * OPTIMIZATION: Clean empty values to reduce payload size and improve LLM performance
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> extractDocumentData(CaseDocument document) {
        try {
            if (document.getMetadataJson() == null || document.getMetadataJson().trim().isEmpty()) {
                log.debug("Skipping document {} with empty metadataJson", document.getId());
                return null;
            }

            Map<String, Object> metadata = objectMapper.readValue(document.getMetadataJson(),
                    new TypeReference<Map<String, Object>>() {
                    });

            // OPTIMIZATION: Aggressively clean empty values before sending to LLM
            Map<String, Object> cleanedMetadata = DataCleaningUtils.cleanEmptyValues(metadata);

            // Skip document if cleaning resulted in empty data
            if (cleanedMetadata == null || cleanedMetadata.isEmpty()) {
                log.debug("Skipping document {} - no meaningful data after cleaning", document.getId());
                return null;
            }

            int fieldCount = DataCleaningUtils.countNonEmptyFields(cleanedMetadata);
            log.debug("Including document {} with {} non-empty fields (cleaned from raw metadata)", document.getId(),
                    fieldCount);

            Map<String, Object> documentData = new HashMap<>();
            documentData.put("document_type",
                    document.getDocumentType() != null ? document.getDocumentType().name() : "UNKNOWN");
            documentData.put("extracted_data", cleanedMetadata);

            return documentData;

        }
        catch (Exception e) {
            log.warn("Failed to extract data from document {}: {}", document.getId(), e.getMessage());
            return null;
        }
    }

    /**
     * Extract data from DocumentGroup for group-based consolidation. Returns a list with
     * a single data source entry from the group's metadataJson.
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> extractGroupData(String groupId) {
        try {
            Optional<DocumentGroup> groupOpt = documentGroupRepository.findById(groupId);
            if (groupOpt.isEmpty()) {
                log.warn("DocumentGroup not found for group-based consolidation: {}", groupId);
                return Collections.emptyList();
            }

            DocumentGroup group = groupOpt.get();
            if (group.getMetadataJson() == null || group.getMetadataJson().trim().isEmpty()) {
                log.warn("DocumentGroup {} has empty metadataJson", groupId);
                return Collections.emptyList();
            }

            Map<String, Object> metadata = objectMapper.readValue(group.getMetadataJson(),
                    new TypeReference<Map<String, Object>>() {
                    });

            // OPTIMIZATION: Aggressively clean empty values before sending to LLM
            Map<String, Object> cleanedMetadata = DataCleaningUtils.cleanEmptyValues(metadata);

            if (cleanedMetadata == null || cleanedMetadata.isEmpty()) {
                log.warn("DocumentGroup {} has no meaningful data after cleaning", groupId);
                return Collections.emptyList();
            }

            int fieldCount = DataCleaningUtils.countNonEmptyFields(cleanedMetadata);
            log.info("Extracted {} non-empty fields from group {} (category={})", fieldCount, groupId,
                    group.getEffectiveCategory());

            Map<String, Object> groupData = new HashMap<>();
            groupData.put("document_type",
                    group.getEffectiveCategory() != null ? group.getEffectiveCategory().name() : "UNKNOWN");
            groupData.put("extracted_data", cleanedMetadata);
            groupData.put("source_type", "document_group");
            groupData.put("group_id", groupId);

            return List.of(groupData);

        }
        catch (Exception e) {
            log.error("Failed to extract data from group {}: {}", groupId, e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    /**
     * Extract data from ALL groups in the batch for batch group consolidation. Collects
     * OCR data from all groups that have completed processing.
     *
     * This method is used when multiple groups are processed in parallel and
     * consolidation should combine all their extracted data.
     * @param context The document context containing batch group information
     * @return List of data source entries from all groups
     */
    private List<Map<String, Object>> extractAllGroupsData(DocumentContext context) {
        List<Map<String, Object>> allExtractedData = new ArrayList<>();
        Set<String> batchGroupIds = context.getBatchGroupIds();

        if (batchGroupIds.isEmpty()) {
            log.warn("No batch group IDs found for batch consolidation");
            return Collections.emptyList();
        }

        log.info("Extracting OCR data from {} groups for batch consolidation", batchGroupIds.size());

        for (String groupId : batchGroupIds) {
            try {
                // First try to get data from context (already loaded during OCR)
                List<DocumentContext.GroupOcrStatus> completedData = context.getCompletedGroupOcrData();
                Optional<DocumentContext.GroupOcrStatus> groupStatus = completedData.stream().filter(status -> {
                    // Match by checking if the groupId is in the status
                    // Note: GroupOcrStatus doesn't have groupId field, so we use
                    // extractGroupData
                    return true; // We'll extract from DB instead
                }).findFirst();

                // Extract data from DocumentGroup (persisted during OCR)
                List<Map<String, Object>> groupData = extractGroupData(groupId);
                if (!groupData.isEmpty()) {
                    allExtractedData.addAll(groupData);
                    log.debug("Added {} data sources from group {}", groupData.size(), groupId);
                }
                else {
                    log.warn("No data extracted from group {} for batch consolidation", groupId);
                }
            }
            catch (Exception e) {
                log.error("Error extracting data from group {} for batch consolidation: {}", groupId, e.getMessage());
            }
        }

        log.info("Collected {} total data sources from {} groups for batch consolidation", allExtractedData.size(),
                batchGroupIds.size());

        return allExtractedData;
    }

    /**
     * Build merged profile template for the case (LEGACY MODE ONLY).
     *
     * In Legacy mode, this provides BOTH structure guidance AND existing data to LLM. In
     * Structured Outputs mode, this method is NOT used (schema is enforced
     * automatically).
     *
     * Uses schema template as baseline and overlays existing profile data so LLM receives
     * a single authoritative structure.
     *
     * OPTIMIZATION: Clean empty values to reduce payload size and improve LLM performance
     * Strategy: 1. Start with existing profile data as base (preserves all
     * custom/additional fields) 2. Add schema template fields that are missing in
     * existing data 3. Clean all empty values to minimize payload 4. Result: Compact data
     * structure with only meaningful fields
     */
    private Map<String, Object> buildJsonTemplateBaseline(String caseId, Map<String, Object> existingProfileData) {
        Map<String, Object> templateMap = resolveSchemaTemplate(caseId);
        Map<String, Object> templateBaseline = templateMap != null ? new LinkedHashMap<>(templateMap)
                : new LinkedHashMap<>();
        Map<String, Object> existingSafe = existingProfileData != null ? new LinkedHashMap<>(existingProfileData)
                : new LinkedHashMap<>();

        // Merge existing data with template structure
        Map<String, Object> mergedTemplate = DataCleaningUtils.smartMergeProfileData(existingSafe, templateBaseline);
        if (mergedTemplate == null || mergedTemplate.isEmpty()) {
            mergedTemplate = existingSafe.isEmpty() ? templateBaseline : existingSafe;
        }

        // OPTIMIZATION: Aggressively clean empty values to reduce LLM payload
        Map<String, Object> cleanedTemplate = DataCleaningUtils.cleanEmptyValues(mergedTemplate);

        int originalFields = DataCleaningUtils.countNonEmptyFields(mergedTemplate);
        int cleanedFields = cleanedTemplate != null ? DataCleaningUtils.countNonEmptyFields(cleanedTemplate) : 0;

        if (originalFields != cleanedFields) {
            log.debug("Template cleaning: {} original fields → {} cleaned fields (saved {} empty fields)",
                    originalFields, cleanedFields, originalFields - cleanedFields);
        }

        return cleanedTemplate != null ? new LinkedHashMap<>(cleanedTemplate) : new LinkedHashMap<>();
    }

    private Map<String, Object> resolveSchemaTemplate(String caseId) {
        Map<String, Object> empty = new LinkedHashMap<>();
        try {
            LegalCase legalCase = legalCaseRepository.findById(caseId).orElse(null);
            if (legalCase == null) {
                log.warn("Legal case not found for case: {}", caseId);
                return empty;
            }

            // Use effective visa type (default if null, allowing processing before user
            // sets visa type)
            VisaType effectiveVisaType = getEffectiveVisaType(legalCase);
            ComposedSchema schema = schemaRegistry.getSchema(effectiveVisaType);
            if (schema == null) {
                log.warn("No active profile schema found for visa type: {}", effectiveVisaType);
                return empty;
            }

            Map<String, Object> jsonSchema = schema.getJsonSchema();
            if (jsonSchema != null && !jsonSchema.isEmpty()) {
                Map<String, Object> generated = SchemaTemplateGenerator.generateTemplateFromSchema(jsonSchema);
                if (generated != null) {
                    return new LinkedHashMap<>(generated);
                }
            }

            return empty;
        }
        catch (Exception e) {
            log.warn("Failed to resolve schema template for case {}: {}", caseId, e.getMessage());
            return empty;
        }
    }

    private Map<String, Object> resolveExistingProfileData(String profileId) {
        if (profileId == null) {
            return Collections.emptyMap();
        }

        return profileRepository.findById(profileId)
            .map(Profile::getProfileData)
            .map(data -> data != null ? new LinkedHashMap<>(data) : new LinkedHashMap<String, Object>())
            .orElse(new LinkedHashMap<>());
    }

    /**
     * Get effective visa type for a legal case, using default if not specified. This
     * allows document processing to proceed before the user sets a specific visa type.
     * @param legalCase The legal case (may have null visaType)
     * @return The effective visa type (never null)
     */
    private VisaType getEffectiveVisaType(LegalCase legalCase) {
        if (legalCase == null) {
            return DEFAULT_VISA_TYPE;
        }
        return legalCase.getVisaType() != null ? legalCase.getVisaType() : DEFAULT_VISA_TYPE;
    }

    /**
     * Parse consolidation result - supports both Legacy and Structured Outputs modes
     *
     * Legacy mode: Requires defensive parsing with type casting and cleaning Structured
     * Outputs mode: Direct parsing with 100% schema compliance guarantee
     */
    @SuppressWarnings("unchecked")
    private ProfileConsolidationResult parseConsolidationResult(String resultJson) {
        if (useStructuredOutputs) {
            return parseConsolidationResultStructuredOutputs(resultJson);
        }
        else {
            return parseConsolidationResultLegacy(resultJson);
        }
    }

    /**
     * Parse consolidation result for Structured Outputs mode
     *
     * UPDATED: Now expects the same structure as Legacy mode with profile_consolidation
     * wrapper for consistency and clarity.
     *
     * Structure: { "profile_consolidation": { ...all profile fields... },
     * "consolidation_confidence": 0.95, "fields_updated": 5, "updated_fields_list":
     * ["path1", "path2"], "data_conflicts_found": [...], "consolidation_summary": {
     * "fields_updated": 5, "documents_processed": 1 } }
     *
     * OPTIMIZATION: 100% schema compliance guaranteed by Structured Outputs API
     */
    @SuppressWarnings("unchecked")
    private ProfileConsolidationResult parseConsolidationResultStructuredOutputs(String resultJson) {
        try {
            // Extract JSON from potentially malformed response (handles markdown, text
            // before/after)
            String cleanedJson = JsonParsingUtils.extractJsonFromResponse(resultJson);
            // Parse the wrapped structure
            Map<String, Object> result = objectMapper.readValue(cleanedJson, new TypeReference<Map<String, Object>>() {
            });

            // Extract profile_consolidation wrapper
            Map<String, Object> consolidatedProfile = JsonParsingUtils.castToMap(result.get("profile_consolidation"));

            if (consolidatedProfile == null) {
                log.error("Missing profile_consolidation in Structured Outputs result");
                return createFailedResult("Invalid output structure: missing profile_consolidation wrapper");
            }

            // Extract metadata fields from root level
            Double consolidationConfidence = extractDoubleMetadata(result, "consolidation_confidence", 1.0);
            Integer fieldsUpdated = extractIntegerMetadata(result, "fields_updated", 0);

            @SuppressWarnings("unchecked")
            List<String> updatedFieldsList = result.containsKey("updated_fields_list")
                    ? (List<String>) result.get("updated_fields_list") : new ArrayList<>();

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> dataConflictsFound = result.containsKey("data_conflicts_found")
                    ? (List<Map<String, Object>>) result.get("data_conflicts_found") : new ArrayList<>();

            // CRITICAL: Remove null values that LLM might still output
            Map<String, Object> cleanedProfile = DataCleaningUtils.removeNullValues(consolidatedProfile);

            int fieldsInProfile = DataCleaningUtils.countNonEmptyFields(cleanedProfile);
            log.info("Parsed Structured Outputs result: {} non-empty fields, {} updated, confidence={}, {} conflicts",
                    fieldsInProfile, fieldsUpdated, consolidationConfidence, dataConflictsFound.size());

            // Build result with cleaned profile
            ProfileConsolidationResult consolidationResult = ProfileConsolidationResult.builder()
                .success(true)
                .consolidatedProfile(cleanedProfile)
                .consolidationConfidence(consolidationConfidence)
                .strategyUsed(defaultConsolidationStrategy)
                .build();

            // Build summary from consolidation_summary object (if present) or fall back
            // to root-level fields
            Map<String, Object> summaryObj = JsonParsingUtils.castToMap(result.get("consolidation_summary"));
            int documentsProcessed = 1; // Default value

            if (summaryObj != null && !summaryObj.isEmpty()) {
                fieldsUpdated = JsonParsingUtils.getIntegerValue(summaryObj, "fields_updated", fieldsUpdated);
                documentsProcessed = JsonParsingUtils.getIntegerValue(summaryObj, "documents_processed", 1);
            }

            ProfileConsolidationResult.ConsolidationSummary summary = ProfileConsolidationResult.ConsolidationSummary
                .builder()
                .fieldsUpdated(fieldsUpdated)
                .documentsProcessed(documentsProcessed)
                .updatedFields(updatedFieldsList)
                .build();

            consolidationResult.setConsolidationSummary(summary);

            log.debug("Consolidation summary: {} fields updated, {} documents processed, {} conflicts", fieldsUpdated,
                    documentsProcessed, dataConflictsFound.size());

            return consolidationResult;

        }
        catch (Exception e) {
            // This should rarely happen with Structured Outputs
            log.error("Unexpected error parsing Structured Outputs result: {}", e.getMessage(), e);
            return createFailedResult("Failed to parse result: " + e.getMessage());
        }
    }

    /**
     * Safely extract double metadata field with default fallback
     */
    private Double extractDoubleMetadata(Map<String, Object> result, String fieldName, Double defaultValue) {
        if (!result.containsKey(fieldName)) {
            return defaultValue;
        }
        Object value = result.get(fieldName);
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        log.warn("Metadata field '{}' has unexpected type: {}, using default: {}", fieldName,
                value != null ? value.getClass().getName() : "null", defaultValue);
        return defaultValue;
    }

    /**
     * Safely extract integer metadata field with default fallback
     */
    private Integer extractIntegerMetadata(Map<String, Object> result, String fieldName, Integer defaultValue) {
        if (!result.containsKey(fieldName)) {
            return defaultValue;
        }
        Object value = result.get(fieldName);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        log.warn("Metadata field '{}' has unexpected type: {}, using default: {}", fieldName,
                value != null ? value.getClass().getName() : "null", defaultValue);
        return defaultValue;
    }

    /**
     * Parse consolidation result for Legacy mode
     *
     * DEFENSIVE: Uses type casting, null checks, and cleaning for LLM output variability
     *
     * ENHANCED: Now extracts additional fields (updated_fields_list,
     * data_conflicts_found) to match Structured Outputs capabilities
     */
    @SuppressWarnings("unchecked")
    private ProfileConsolidationResult parseConsolidationResultLegacy(String resultJson) {
        try {
            Map<String, Object> result = objectMapper.readValue(resultJson, new TypeReference<Map<String, Object>>() {
            });

            // Defensive parsing with type safety utilities
            Map<String, Object> consolidatedProfile = JsonParsingUtils.castToMap(result.get("profile_consolidation"));
            Double consolidationConfidence = JsonParsingUtils
                .parseConfidenceAsDouble(result.get("consolidation_confidence"));
            Map<String, Object> consolidationSummary = JsonParsingUtils.castToMap(result.get("consolidation_summary"));

            // Extract additional fields for enhanced reporting
            @SuppressWarnings("unchecked")
            List<String> updatedFieldsList = result.containsKey("updated_fields_list")
                    ? (List<String>) result.get("updated_fields_list") : new ArrayList<>();

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> dataConflictsFound = result.containsKey("data_conflicts_found")
                    ? (List<Map<String, Object>>) result.get("data_conflicts_found") : new ArrayList<>();

            // Clean empty values (LLM may return empty fields)
            Map<String, Object> cleanedProfile = DataCleaningUtils.cleanEmptyValues(consolidatedProfile);
            if (cleanedProfile == null) {
                cleanedProfile = consolidatedProfile != null ? consolidatedProfile : new LinkedHashMap<>();
            }

            int fieldsInProfile = DataCleaningUtils.countNonEmptyFields(cleanedProfile);
            log.debug("Parsed legacy result: {} non-empty fields, confidence={}, {} conflicts (cleaned)",
                    fieldsInProfile, consolidationConfidence, dataConflictsFound.size());

            // Build result with cleaned data
            ProfileConsolidationResult consolidationResult = ProfileConsolidationResult.builder()
                .success(true)
                .consolidatedProfile(cleanedProfile)
                .consolidationConfidence(consolidationConfidence != null ? consolidationConfidence : 0.0)
                .strategyUsed(defaultConsolidationStrategy)
                .build();

            // Parse summary with defensive access
            if (consolidationSummary != null && !consolidationSummary.isEmpty()) {
                int fieldsUpdated = JsonParsingUtils.getIntegerValue(consolidationSummary, "fields_updated", 0);
                int documentsProcessed = JsonParsingUtils.getIntegerValue(consolidationSummary, "documents_processed",
                        1);

                ProfileConsolidationResult.ConsolidationSummary summary = ProfileConsolidationResult.ConsolidationSummary
                    .builder()
                    .fieldsUpdated(fieldsUpdated)
                    .documentsProcessed(documentsProcessed)
                    .updatedFields(updatedFieldsList)
                    .build();

                consolidationResult.setConsolidationSummary(summary);

                log.debug("Consolidation summary: {} fields updated, {} documents processed, {} updated field paths",
                        fieldsUpdated, documentsProcessed, updatedFieldsList.size());
            }

            return consolidationResult;

        }
        catch (Exception e) {
            log.error("Failed to parse legacy consolidation result: {}", e.getMessage(), e);
            return createFailedResult("Failed to parse consolidation result: " + e.getMessage());
        }
    }

    /**
     * Create failed result for error scenarios
     */
    private ProfileConsolidationResult createFailedResult(String errorMessage) {
        return ProfileConsolidationResult.builder()
            .success(false)
            .errorMessage(errorMessage)
            .strategyUsed(defaultConsolidationStrategy)
            .build();
    }

    /**
     * Validate AI output completeness against the original prompt payload and fall back
     * to deterministic code merge when output is incomplete.
     *
     * <p>
     * Primary goal: prevent data loss (missing baseline fields or missing new sections).
     */
    private ProfileConsolidationResult ensureCompletenessOrFallback(ProfileConsolidationResult aiResult,
            Map<String, Object> promptParameters, int documentsProcessed) {
        if (aiResult == null || !aiResult.isSuccess()) {
            return aiResult;
        }

        String payloadJson = Objects.toString(promptParameters.get("json_template"), "");
        if (!StringUtils.hasText(payloadJson) || "{}".equals(payloadJson.trim())) {
            return aiResult;
        }

        try {
            Map<String, Object> payload = objectMapper.readValue(payloadJson, new TypeReference<Map<String, Object>>() {
            });
            Map<String, Object> profileTemplate = JsonParsingUtils.castToMap(payload.get("profile_template"));
            List<Map<String, Object>> extractedSources = JsonParsingUtils
                .castToListOfMaps(payload.get("extracted_data_sources"));

            Map<String, Object> consolidated = aiResult.getConsolidatedProfile();
            ProfileConsolidationCompletenessValidator.ValidationResult validation = ProfileConsolidationCompletenessValidator
                .validate(profileTemplate, extractedSources, consolidated);

            if (validation.isComplete()) {
                return aiResult;
            }

            log.warn(
                    "⚠️ Incomplete AI consolidation output detected; applying code fallback merge. Missing template paths: {}, missing new sections: {}",
                    validation.missingTemplatePaths().size(), validation.missingNewSections().size());

            if (!validation.missingTemplatePaths().isEmpty()) {
                log.debug("Missing template paths (sample up to 50): {}",
                        validation.missingTemplatePaths().stream().limit(50).toList());
            }
            if (!validation.missingNewSections().isEmpty()) {
                log.debug("Missing new sections: {}", validation.missingNewSections());
            }

            Map<String, Object> fallbackProfile = DeepUnionMergeUtils
                .mergeProfileTemplateWithExtractedSources(profileTemplate, extractedSources);

            int baselineFields = DataCleaningUtils.countNonEmptyFields(profileTemplate);
            int fallbackFields = DataCleaningUtils.countNonEmptyFields(fallbackProfile);
            int fieldsAdded = Math.max(0, fallbackFields - baselineFields);

            List<String> referencedFields = Stream
                .concat(validation.missingTemplatePaths().stream(), validation.missingNewSections().stream())
                .distinct()
                .toList();

            ProfileConsolidationResult.ValidationIssue issue = ProfileConsolidationResult.ValidationIssue.builder()
                .issueCode("LLM_OUTPUT_INCOMPLETE_FALLBACK_APPLIED")
                .severity("WARNING")
                .fields(referencedFields)
                .description(
                        "AI consolidation output was missing baseline fields and/or new sections; fallback code merge applied to prevent data loss.")
                .resolution("Fallback merge preserved baseline data and union-added extracted sections where possible.")
                .build();

            ProfileConsolidationResult.ValidationSummary validationSummary = ProfileConsolidationResult.ValidationSummary
                .builder()
                .totalValidationIssues(1)
                .criticalValidationIssues(0)
                .issues(List.of(issue))
                .build();

            ProfileConsolidationResult.ConsolidationSummary summary = ProfileConsolidationResult.ConsolidationSummary
                .builder()
                .documentsProcessed(documentsProcessed)
                .fieldsUpdated(0)
                .fieldsAdded(fieldsAdded)
                .fieldsConflicted(0)
                .updatedFields(List.of())
                .build();

            return ProfileConsolidationResult.builder()
                .success(true)
                .consolidatedProfile(fallbackProfile)
                .consolidationConfidence(Math.min(aiResult.getConsolidationConfidence(), 0.6))
                .strategyUsed(aiResult.getStrategyUsed() + "+CODE_FALLBACK_UNION_MERGE")
                .consolidationSummary(summary)
                .validationSummary(validationSummary)
                .build();
        }
        catch (Exception e) {
            log.warn("Failed to validate AI consolidation completeness; skipping fallback: {}", e.getMessage());
            return aiResult;
        }
    }

    /**
     * Update context with consolidation results
     */
    private void updateContextWithResults(DocumentContext context, ProfileConsolidationResult result) {
        if (result.getConsolidatedProfile() != null) {
            context.setProfile(result.getConsolidatedProfile());
        }

        // Set completion metadata
        setCompletionMetadata(context, true, "profile_consolidation");
        setMetadata(context, Map.of("consolidation_confidence", result.getConsolidationConfidence()));

        if (result.getConsolidationSummary() != null) {
            setMetadata(context, Map.of("fields_updated", result.getConsolidationSummary().getFieldsUpdated()));
        }
    }

    /**
     * Save consolidated profile with simplified dummy data merge logic
     *
     * SIMPLIFIED DESIGN: 1. profileData = consolidated real data 2. profileDummyData =
     * schema dummy data merged with real data 3. No complex evaluation profiles or deep
     * copies needed
     *
     * IMPORTANT: Preserves immigrationAdviser field from event-driven updates
     * immigrationAdviser should ONLY be updated via workspace/member events, not document
     * consolidation
     */
    private void saveConsolidatedProfile(DocumentContext context, ProfileConsolidationResult result) {
        try {
            String profileId = context.getProfileId();
            if (profileId == null || result.getConsolidatedProfile() == null) {
                log.warn("Cannot save profile: missing profile ID or consolidated data");
                return;
            }

            // Use fresh query pattern to avoid concurrency issues
            profileRepository.findById(profileId).ifPresent(freshProfile -> {
                try {
                    Map<String, Object> consolidatedProfile = result.getConsolidatedProfile();

                    // Step 0: Normalize keys to match schema property names
                    // LLM extraction may return wrong casing (e.g., "postcode" instead of
                    // "postCode")
                    LegalCase legalCase = legalCaseRepository.findById(context.getCaseId()).orElse(null);
                    if (legalCase != null) {
                        ComposedSchema schema = schemaRegistry.getSchema(getEffectiveVisaType(legalCase));
                        if (schema != null) {
                            consolidatedProfile = SchemaKeyNormalizationUtils.normalizeKeys(consolidatedProfile,
                                    SchemaKeyNormalizationUtils.buildCanonicalKeyMap(schema));
                        }
                    }

                    // CRITICAL: Preserve immigrationAdviser from existing profile
                    // This field is managed by event-driven updates
                    // (WorkspaceMemberUpdatedListener, WorkspaceUpdatedListener)
                    // and should NOT be modified by document consolidation
                    Map<String, Object> existingProfileData = freshProfile.getProfileData();
                    Object existingImmigrationAdviser = existingProfileData != null
                            ? existingProfileData.get("immigrationAdviser") : null;

                    // Remove immigrationAdviser from consolidated data if AI included it
                    if (consolidatedProfile.containsKey("immigrationAdviser")) {
                        log.debug(
                                "Removing immigrationAdviser from consolidated data - this field is managed by event-driven updates only");
                        consolidatedProfile.remove("immigrationAdviser");
                    }

                    // Restore the existing immigrationAdviser value
                    if (existingImmigrationAdviser != null) {
                        consolidatedProfile.put("immigrationAdviser", existingImmigrationAdviser);
                        log.debug("Preserved existing immigrationAdviser field from event-driven updates");
                    }

                    // Step 1: Apply x-computed expressions to recalculate derived fields
                    // This is critical for fields like numberOfVisits that depend on
                    // array lengths
                    // after documents are merged together
                    consolidatedProfile = applyComputedExpressions(context.getCaseId(), consolidatedProfile);

                    // Step 2: Transliterate non-ASCII characters to ASCII for UK
                    // government form compatibility
                    // Example: "Bulevar Zorana Đinđića" -> "Bulevar Zorana Dindica"
                    consolidatedProfile = TextTransliterationUtils.transliterateAllFields(consolidatedProfile);
                    log.debug("Applied Unicode to ASCII transliteration for profile {}", profileId);

                    // Step 3: Set real data (with protected immigrationAdviser)
                    // Section-targeted: only update the section's molecule keys, preserve
                    // other sections
                    if (context.hasSectionMountPaths()) {
                        Map<String, Object> mergedData = existingProfileData != null
                                ? new LinkedHashMap<>(existingProfileData) : new LinkedHashMap<>();
                        for (String mountPath : context.getSectionMountPaths()) {
                            if (consolidatedProfile.containsKey(mountPath)) {
                                mergedData.put(mountPath, consolidatedProfile.get(mountPath));
                            }
                        }
                        // Preserve immigrationAdviser in merged result
                        if (existingImmigrationAdviser != null) {
                            mergedData.put("immigrationAdviser", existingImmigrationAdviser);
                        }
                        freshProfile.setProfileData(mergedData);
                        log.info("Section-targeted profile save: updated {} mount paths for profile {}",
                                context.getSectionMountPaths().size(), profileId);
                    }
                    else {
                        freshProfile.setProfileData(consolidatedProfile);
                    }

                    // Resolve the full profile data for dummy data generation
                    Map<String, Object> finalProfileData = freshProfile.getProfileData();

                    // Step 4: Create dummy data by merging schema dummy with real data
                    Map<String, Object> dummyData = profileDummyDataService
                        .createDummyDataForProfile(context.getCaseId(), finalProfileData);
                    freshProfile.setProfileDummyData(dummyData);

                    // Step 5: Update completion percentage
                    if (result.getConsolidationSummary() != null) {
                        Double completionPercentage = result.getConsolidationSummary().getCompletionPercentage();
                        if (completionPercentage != null) {
                            freshProfile.setCompletionPercentage(completionPercentage.intValue());
                        }
                    }

                    Profile savedProfile = profileRepository.save(freshProfile);
                    log.info("Profile {} consolidated and saved successfully (simplified approach)",
                            savedProfile.getId());

                }
                catch (Exception e) {
                    log.error("Failed to save consolidated profile: {}", e.getMessage(), e);
                    context.addError(new ProcessingError("PROFILE_SAVE_ERROR",
                            "Failed to save consolidated profile: " + e.getMessage()));
                }
            });

        }
        catch (Exception e) {
            log.error("Error saving consolidated profile: {}", e.getMessage(), e);
            context.addError(new ProcessingError("PROFILE_SAVE_ERROR", e.getMessage()));
        }
    }

    /**
     * Apply x-computed expressions to consolidated profile data.
     *
     * <p>
     * This recalculates derived fields like numberOfVisits after documents are merged.
     * For example, if multiple documents each have travel records, the merged visits
     * array will have a different count than individual documents, so numberOfVisits must
     * be recalculated.
     *
     * <p>
     * This is the authoritative calculation point for x-computed fields. The OCR
     * extraction phase may also calculate these fields, but those values are superseded
     * by this calculation after consolidation.
     * @param caseId the case ID to lookup the schema
     * @param consolidatedProfile the merged profile data
     * @return the profile data with x-computed fields recalculated
     */
    private Map<String, Object> applyComputedExpressions(String caseId, Map<String, Object> consolidatedProfile) {
        try {
            // Get case (visa type may be null)
            LegalCase legalCase = legalCaseRepository.findById(caseId).orElse(null);
            if (legalCase == null) {
                log.warn("Cannot apply computed expressions: case not found for caseId={}", caseId);
                return consolidatedProfile;
            }

            // Use effective visa type (default if null, allowing processing before user
            // sets visa type)
            VisaType effectiveVisaType = getEffectiveVisaType(legalCase);

            // Get the original schema (not compressed) to preserve $ref structure for
            // expression evaluation
            ComposedSchema schema = schemaRegistry.getSchema(effectiveVisaType);
            if (schema == null) {
                log.warn("Cannot apply computed expressions: no schema found for visa type={}", effectiveVisaType);
                return consolidatedProfile;
            }

            // Convert schema to JsonNode for expression evaluator
            JsonNode schemaNode = objectMapper.valueToTree(schema.getJsonSchema());

            // Apply x-computed expressions
            Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(consolidatedProfile, schemaNode);

            log.info("Applied x-computed expressions to consolidated profile for case {} (visa type: {})", caseId,
                    effectiveVisaType);

            return result;

        }
        catch (Exception e) {
            log.warn("Failed to apply computed expressions for case {}: {}", caseId, e.getMessage());
            // Return original data if expression evaluation fails
            return consolidatedProfile;
        }
    }

}
