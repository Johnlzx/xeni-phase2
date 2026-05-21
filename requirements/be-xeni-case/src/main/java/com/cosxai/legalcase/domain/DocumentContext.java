package com.cosxai.legalcase.domain;

import com.alibaba.ttl.TransmittableThreadLocal;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.service.ProgressCallback;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * Document Context - Thread-Isolated Processing Context Using TransmittableThreadLocal
 *
 * 🎯 THREAD ISOLATION STRATEGY: TransmittableThreadLocal + Shared Coordination
 *
 * This class uses TransmittableThreadLocal to provide complete thread isolation for
 * document-specific data while maintaining shared coordination state for batch
 * processing. TTL ensures context is automatically propagated to async threads when using
 * TTL-aware executors.
 *
 * ARCHITECTURE: - Thread-Isolated Data: extractedData, metadata, errors, validationIssues
 * (via TransmittableThreadLocal) - Shared Coordination: batchId, batch metadata
 * (thread-safe atomic operations) - Async Propagation: Automatically works with
 * ttlAwareExecutor
 *
 * BENEFITS: ✅ Zero code changes required in existing calling code ✅ Complete thread
 * isolation for document processing data ✅ Thread-safe coordination for batch processing
 * ✅ Automatic context propagation to async threads ✅ Works seamlessly with TTL-aware
 * executors
 *
 * USAGE (unchanged from before): ```java DocumentContext context = new DocumentContext();
 * context.setCaseId("case-123"); // Thread-isolated context.setExtractedData(data); //
 * Thread-isolated context.setBatchId("batch-456"); // Shared (coordination) ```
 *
 * MEMORY MANAGEMENT: Call DocumentContext.clearThreadLocal() when processing completes to
 * prevent memory leaks.
 */
@Data
@Slf4j
public class DocumentContext {

    // ========== THREAD-LOCAL STORAGE FOR ISOLATION ==========

    /**
     * TransmittableThreadLocal storage for document-specific processing data Each thread
     * gets its own isolated copy of this data, and it's automatically propagated to child
     * threads when using TTL-aware executors
     */
    private static final ThreadLocal<TlDocumentContextData> threadLocalData = new ThreadLocal<>();

    /**
     * Container for all thread-isolated data
     */
    private static class TlDocumentContextData {

        String documentId;

        // Group ID for group-based processing (thread-isolated for parallel group
        // processing)
        String groupId;

        // Workflow configuration (thread-isolated)
        WorkflowType workflowType = WorkflowType.PROFILE_COLLECTION;

        // File processing state (thread-isolated)
        MultipartFile uploadedFile;

        DocumentType documentType;

        DocumentType.DocumentCategory documentCategory;

        String classificationConfidence;

        String extractionConfidence;

        String consolidationConfidence;

        String classificationReasoning;

        // Schema matching results (when document type is OTHER or low confidence)
        List<com.cosxai.legalcase.schema.SchemaMatchResult> matchedSchemas = new ArrayList<>();

        // Section-targeted mount paths for checklist reanalyze (e.g.,
        // ["personalDetails", "identityDocuments"])
        List<String> sectionMountPaths = new ArrayList<>();

        // NOTE: documentSegments moved to instance field for cross-node persistence

        // Processing collections (thread-isolated)
        Map<String, Object> extractedData = new HashMap<>();

        Map<String, Object> metadata = new HashMap<>();

        List<ProcessingError> errors = new ArrayList<>();

        ProcessingStatus status = ProcessingStatus.PENDING;

        // Validation results (thread-isolated)
        List<Map<String, Object>> validationIssues = new ArrayList<>();

        Map<String, Object> validationMetadata = new HashMap<>();

        // Storage information (thread-isolated)
        String storageId;

        String filePath;

        String fileType;

        Long fileSize;

        // Legacy support (thread-isolated)
        List<FileAttachmentDTO> processedAttachments = new ArrayList<>();

        // Profile data (thread-isolated)
        Map<String, Object> profile;

        // Progress callback for streaming updates (thread-isolated)
        ProgressCallback progressCallback;

    }

    // ========== SHARED COORDINATION STATE (THREAD-SAFE) ==========

    /**
     * Batch ID for coordination between threads - shared but immutable after creation
     * This enables coordination while maintaining thread isolation for processing data
     */
    private volatile String batchId;

    private volatile String caseId;

    private volatile String profileId;

    /**
     * Document segments for multi-type documents (page-level classification results).
     * IMPORTANT: This is an INSTANCE field, not ThreadLocal, to ensure segments persist
     * across workflow nodes (ClassificationNode -> TypedOcrProcessingNode).
     */
    private final List<DocumentSegment> documentSegments = new ArrayList<>();

    /**
     * Batch processing metadata - shared coordination state using atomic operations Only
     * one thread can modify batch metadata at a time, but all can read
     */
    private final AtomicReference<BatchProcessingMetadata> batchMetadata = new AtomicReference<>(
            new BatchProcessingMetadata());

    /**
     * Batch document tracking - thread-safe for coordination Maps documentId -> OCR
     * completion status and type
     */
    private final Map<String, DocumentOcrStatus> batchDocuments = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Batch error tracking - thread-safe collection of all document processing errors
     * Maps documentId -> List of ProcessingErrors
     */
    private final Map<String, List<ProcessingError>> batchErrors = new java.util.concurrent.ConcurrentHashMap<>();

    // ========== BATCH GROUP TRACKING FOR PARALLEL GROUP PROCESSING ==========

    /**
     * Set of all group IDs in this batch (for confirm-and-process workflow). Used to
     * coordinate profile consolidation across multiple groups.
     */
    private final Set<String> batchGroupIds = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Tracks OCR completion status for each group in the batch. Maps groupId -> OCR
     * completion status (true = completed).
     */
    private final Map<String, GroupOcrStatus> groupOcrStatus = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * OCR status tracking for individual groups in batch processing.
     */
    @Data
    public static class GroupOcrStatus {

        private boolean ocrCompleted;

        private String metadataJson;

        private DocumentType documentType;

        private LocalDateTime completedAt;

        private String errorMessage;

    }

    /**
     * Flag to skip profile consolidation during parallel group processing. When true,
     * ProfileConsolidationNode will skip processing for this context. This is used to
     * defer consolidation until all groups complete OCR, at which point a single
     * consolidation is run with all group data.
     */
    private boolean skipProfileConsolidation = false;

    public boolean isSkipProfileConsolidation() {
        return skipProfileConsolidation;
    }

    public void setSkipProfileConsolidation(boolean skipProfileConsolidation) {
        this.skipProfileConsolidation = skipProfileConsolidation;
    }

    // ========== CONSTRUCTORS (UNCHANGED API) ==========

    /**
     * Default constructor - maintains API compatibility Creates context with thread-local
     * data automatically initialized
     */
    public DocumentContext() {
        // Always reset thread-local data to prevent stale state from previous tasks
        // on reused threads (e.g., sectionMountPaths leaking from checklist flow
        // into file_processing flow on the same pooled thread)
        threadLocalData.set(new TlDocumentContextData());
        log.debug("Created DocumentContext with thread-local isolation for thread: {}",
                Thread.currentThread().getName());
    }

    // ========== THREAD-LOCAL DATA ACCESS METHODS (UNCHANGED API) ==========
    public String getDocumentId() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().documentId;
    }

    public void setDocumentId(String documentId) {
        ensureThreadLocalInitialized();
        threadLocalData.get().documentId = documentId;
    }

    // Group ID (thread-isolated for parallel group processing)
    public String getGroupId() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().groupId;
    }

    public void setGroupId(String groupId) {
        ensureThreadLocalInitialized();
        threadLocalData.get().groupId = groupId;
    }

    // Workflow Configuration
    public WorkflowType getWorkflowType() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().workflowType;
    }

    public void setWorkflowType(WorkflowType workflowType) {
        ensureThreadLocalInitialized();
        threadLocalData.get().workflowType = workflowType;
    }

    // File Processing State
    @JsonIgnore
    public MultipartFile getUploadedFile() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().uploadedFile;
    }

    public void setUploadedFile(MultipartFile uploadedFile) {
        ensureThreadLocalInitialized();
        threadLocalData.get().uploadedFile = uploadedFile;
    }

    public DocumentType getDocumentType() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().documentType;
    }

    public void setDocumentType(DocumentType documentType) {
        ensureThreadLocalInitialized();
        threadLocalData.get().documentType = documentType;
    }

    public DocumentType.DocumentCategory getDocumentCategory() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().documentCategory;
    }

    public void setDocumentCategory(DocumentType.DocumentCategory documentCategory) {
        ensureThreadLocalInitialized();
        threadLocalData.get().documentCategory = documentCategory;
    }

    public String getClassificationConfidence() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().classificationConfidence;
    }

    public void setClassificationConfidence(String confidence) {
        ensureThreadLocalInitialized();
        threadLocalData.get().classificationConfidence = confidence;
    }

    public String getExtractionConfidence() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().extractionConfidence;
    }

    public void setExtractionConfidence(String confidence) {
        ensureThreadLocalInitialized();
        threadLocalData.get().extractionConfidence = confidence;
    }

    public String getConsolidationConfidence() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().consolidationConfidence;
    }

    public void setConsolidationConfidence(String confidence) {
        ensureThreadLocalInitialized();
        threadLocalData.get().consolidationConfidence = confidence;
    }

    public String getClassificationReasoning() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().classificationReasoning;
    }

    public void setClassificationReasoning(String reasoning) {
        ensureThreadLocalInitialized();
        threadLocalData.get().classificationReasoning = reasoning;
    }

    // Schema Matching Results
    public List<com.cosxai.legalcase.schema.SchemaMatchResult> getMatchedSchemas() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().matchedSchemas;
    }

    public void setMatchedSchemas(List<com.cosxai.legalcase.schema.SchemaMatchResult> matchedSchemas) {
        ensureThreadLocalInitialized();
        List<com.cosxai.legalcase.schema.SchemaMatchResult> current = threadLocalData.get().matchedSchemas;
        current.clear();
        if (matchedSchemas != null) {
            current.addAll(matchedSchemas);
        }
    }

    public void addMatchedSchema(com.cosxai.legalcase.schema.SchemaMatchResult match) {
        ensureThreadLocalInitialized();
        threadLocalData.get().matchedSchemas.add(match);
    }

    public boolean hasMatchedSchemas() {
        ensureThreadLocalInitialized();
        return !threadLocalData.get().matchedSchemas.isEmpty();
    }

    // Section Mount Paths (for section-targeted checklist reanalyze)
    public List<String> getSectionMountPaths() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().sectionMountPaths;
    }

    public void setSectionMountPaths(List<String> paths) {
        ensureThreadLocalInitialized();
        List<String> current = threadLocalData.get().sectionMountPaths;
        current.clear();
        if (paths != null) {
            current.addAll(paths);
        }
    }

    public boolean hasSectionMountPaths() {
        ensureThreadLocalInitialized();
        return !threadLocalData.get().sectionMountPaths.isEmpty();
    }

    // Document Segments (for multi-type documents) - INSTANCE FIELD for cross-node
    // persistence
    public List<DocumentSegment> getDocumentSegments() {
        return documentSegments;
    }

    public void setDocumentSegments(List<DocumentSegment> segments) {
        synchronized (documentSegments) {
            documentSegments.clear();
            if (segments != null) {
                documentSegments.addAll(segments);
            }
        }
    }

    public void addDocumentSegment(DocumentSegment segment) {
        synchronized (documentSegments) {
            documentSegments.add(segment);
        }
    }

    public boolean hasDocumentSegments() {
        return !documentSegments.isEmpty();
    }

    /**
     * Check if this document contains multiple types (multi-segment). Returns true if
     * there are 2+ segments with different document types.
     */
    public boolean isMultiTypeDocument() {
        if (documentSegments.size() <= 1) {
            return false;
        }
        long distinctTypes = documentSegments.stream().map(DocumentSegment::getDocumentType).distinct().count();
        return distinctTypes > 1;
    }

    /**
     * Get attachments for a specific segment based on page indices. Used for
     * segment-aware OCR processing.
     */
    public List<FileAttachmentDTO> getAttachmentsForSegment(DocumentSegment segment) {
        ensureThreadLocalInitialized();
        if (segment == null || segment.getPageIndices() == null) {
            return List.of();
        }
        List<FileAttachmentDTO> allAttachments = threadLocalData.get().processedAttachments;
        Set<Integer> pageSet = new HashSet<>(segment.getPageIndices());

        return allAttachments.stream()
            .filter(att -> att.getPageIndex() != null && pageSet.contains(att.getPageIndex()))
            .toList();
    }

    // Processing Status
    public ProcessingStatus getStatus() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().status;
    }

    public void setStatus(ProcessingStatus status) {
        ensureThreadLocalInitialized();
        threadLocalData.get().status = status;
    }

    // Storage Information
    public String getStorageId() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().storageId;
    }

    public void setStorageId(String storageId) {
        ensureThreadLocalInitialized();
        threadLocalData.get().storageId = storageId;
    }

    public String getFilePath() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().filePath;
    }

    public void setFilePath(String filePath) {
        ensureThreadLocalInitialized();
        threadLocalData.get().filePath = filePath;
    }

    public String getFileType() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().fileType;
    }

    public void setFileType(String fileType) {
        ensureThreadLocalInitialized();
        threadLocalData.get().fileType = fileType;
    }

    public Long getFileSize() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().fileSize;
    }

    public void setFileSize(Long fileSize) {
        ensureThreadLocalInitialized();
        threadLocalData.get().fileSize = fileSize;
    }

    // ========== COLLECTION ACCESS METHODS (THREAD-ISOLATED) ==========

    public Map<String, Object> getExtractedData() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().extractedData;
    }

    public void setExtractedData(Map<String, Object> extractedData) {
        ensureThreadLocalInitialized();
        Map<String, Object> current = threadLocalData.get().extractedData;
        current.clear();
        if (extractedData != null) {
            current.putAll(extractedData);
        }
    }

    public Map<String, Object> getMetadata() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().metadata;
    }

    public void setMetadata(Map<String, Object> metadata) {
        ensureThreadLocalInitialized();
        Map<String, Object> current = threadLocalData.get().metadata;
        current.clear();
        if (metadata != null) {
            current.putAll(metadata);
        }
    }

    public List<ProcessingError> getErrors() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().errors;
    }

    public void addError(ProcessingError error) {
        ensureThreadLocalInitialized();
        threadLocalData.get().errors.add(error);
    }

    public boolean hasErrors() {
        ensureThreadLocalInitialized();
        return !threadLocalData.get().errors.isEmpty();
    }

    public List<Map<String, Object>> getValidationIssues() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().validationIssues;
    }

    public void setValidationIssues(List<Map<String, Object>> issues) {
        ensureThreadLocalInitialized();
        List<Map<String, Object>> current = threadLocalData.get().validationIssues;
        current.clear();
        if (issues != null) {
            current.addAll(issues);
        }
    }

    public void addValidationIssue(Map<String, Object> issue) {
        ensureThreadLocalInitialized();
        threadLocalData.get().validationIssues.add(issue);
    }

    public boolean hasValidationIssues() {
        ensureThreadLocalInitialized();
        return !threadLocalData.get().validationIssues.isEmpty();
    }

    public void clearValidationIssues() {
        ensureThreadLocalInitialized();
        threadLocalData.get().validationIssues.clear();
    }

    public long getCriticalValidationIssuesCount() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().validationIssues.stream()
            .filter(issue -> "critical".equals(issue.get("severity")))
            .count();
    }

    public Map<String, Object> getValidationMetadata() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().validationMetadata;
    }

    public void setValidationMetadata(Map<String, Object> metadata) {
        ensureThreadLocalInitialized();
        Map<String, Object> current = threadLocalData.get().validationMetadata;
        current.clear();
        if (metadata != null) {
            current.putAll(metadata);
        }
    }

    public void setValidationMetadataValue(String key, Object value) {
        ensureThreadLocalInitialized();
        threadLocalData.get().validationMetadata.put(key, value);
    }

    // Legacy Support
    public List<FileAttachmentDTO> getProcessedAttachments() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().processedAttachments;
    }

    public void addProcessedAttachment(FileAttachmentDTO attachment) {
        ensureThreadLocalInitialized();
        threadLocalData.get().processedAttachments.add(attachment);
    }

    public boolean hasProcessedAttachments() {
        ensureThreadLocalInitialized();
        return !threadLocalData.get().processedAttachments.isEmpty();
    }

    public void clearProcessedAttachments() {
        ensureThreadLocalInitialized();
        threadLocalData.get().processedAttachments.clear();
    }

    // Profile Data
    public Map<String, Object> getProfile() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().profile;
    }

    public void setProfile(Map<String, Object> profile) {
        ensureThreadLocalInitialized();
        threadLocalData.get().profile = profile;
    }

    // Progress Callback for streaming
    public ProgressCallback getProgressCallback() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().progressCallback;
    }

    public void setProgressCallback(ProgressCallback progressCallback) {
        ensureThreadLocalInitialized();
        threadLocalData.get().progressCallback = progressCallback;
    }

    public boolean hasProgressCallback() {
        ensureThreadLocalInitialized();
        return threadLocalData.get().progressCallback != null;
    }

    /**
     * Get progress callback safely - returns a no-op callback if none is set This
     * eliminates the need for hasProgressCallback() checks everywhere
     */
    public ProgressCallback getProgressCallbackSafe() {
        ensureThreadLocalInitialized();
        ProgressCallback callback = threadLocalData.get().progressCallback;
        return callback != null ? callback : com.cosxai.legalcase.service.NoOpProgressCallback.INSTANCE;
    }

    // Download URL (stored in metadata)
    public void setDownloadUrl(String downloadUrl) {
        ensureThreadLocalInitialized();
        threadLocalData.get().metadata.put("downloadUrl", downloadUrl);
    }

    public String getDownloadUrl() {
        ensureThreadLocalInitialized();
        return (String) threadLocalData.get().metadata.get("downloadUrl");
    }

    // ========== SHARED COORDINATION METHODS (THREAD-SAFE) ==========

    public String getBatchId() {
        return batchId;
    }

    public void setBatchId(String batchId) {
        this.batchId = batchId;
        log.debug("Set batch ID: {} for thread: {}", batchId, Thread.currentThread().getName());
    }

    public boolean isPartOfBatch() {
        return batchId != null && !batchId.trim().isEmpty();
    }

    /**
     * @deprecated Use isPartOfBatch() instead
     */
    @Deprecated
    public boolean isBatchProcessing() {
        return isPartOfBatch();
    }

    // ========== MEMORY MANAGEMENT ==========

    /**
     * Clear thread-local data to prevent memory leaks Should be called when document
     * processing completes
     */
    public static void clearThreadLocal() {
        threadLocalData.remove();
        log.debug("Cleared thread-local data for thread: {}", Thread.currentThread().getName());
    }

    /**
     * Ensure ThreadLocal data is initialized - used internally
     */
    private static void ensureThreadLocalInitialized() {
        if (threadLocalData.get() == null) {
            threadLocalData.set(new TlDocumentContextData());
        }
    }

    /**
     * Get existing context without triggering initialization
     */
    public static DocumentContext getExistingContext() {
        TlDocumentContextData data = threadLocalData.get();
        if (data == null) {
            return null;
        }
        // Create DocumentContext without triggering ensureThreadLocalInitialized
        return new DocumentContext(false);
    }

    /**
     * Internal constructor to avoid auto-initialization
     */
    private DocumentContext(boolean autoInit) {
        if (autoInit) {
            ensureThreadLocalInitialized();
        }
        log.debug("Created DocumentContext for thread: {}", Thread.currentThread().getName());
    }

    /**
     * Get thread-local data size for monitoring
     */
    public static boolean hasThreadLocalData() {
        return threadLocalData.get() != null;
    }

    /**
     * Capture the current thread's context data for propagation to worker threads. This
     * should be called from the main thread BEFORE spawning parallel tasks.
     * @return A snapshot of the current context that can be used to initialize worker
     * threads
     */
    public WorkerContextSnapshot captureForWorkerThread() {
        ensureThreadLocalInitialized();
        TlDocumentContextData data = threadLocalData.get();
        return new WorkerContextSnapshot(data.documentId, data.groupId, data.workflowType, data.documentType,
                this.caseId, this.profileId, List.copyOf(data.sectionMountPaths));
    }

    /**
     * Snapshot of context data for worker thread initialization. Immutable record ensures
     * thread-safety. Includes both documentId and groupId for parallel processing
     * support.
     */
    public record WorkerContextSnapshot(String documentId, String groupId, WorkflowType workflowType,
            DocumentType documentType, String caseId, String profileId, List<String> sectionMountPaths) {
    }

    /**
     * Initialize ThreadLocal context for the current worker thread using a captured
     * snapshot. Creates an isolated copy with essential identifying information.
     *
     * Usage in parallel processing: <pre>
     * // Main thread - capture before spawning
     * WorkerContextSnapshot snapshot = context.captureForWorkerThread();
     *
     * CompletableFuture.supplyAsync(() -> {
     *     context.initWorkerThreadContext(snapshot);
     *     try {
     *         // do work
     *     } finally {
     *         DocumentContext.clearThreadLocal();
     *     }
     * }, executor);
     * </pre>
     * @param snapshot The context snapshot captured from the main thread
     */
    public void initWorkerThreadContext(WorkerContextSnapshot snapshot) {
        // Create fresh ThreadLocal data for this worker thread
        TlDocumentContextData workerData = new TlDocumentContextData();

        // Copy essential identifying information from snapshot
        workerData.documentId = snapshot.documentId();
        workerData.groupId = snapshot.groupId();
        workerData.workflowType = snapshot.workflowType();
        workerData.documentType = snapshot.documentType();
        if (snapshot.sectionMountPaths() != null && !snapshot.sectionMountPaths().isEmpty()) {
            workerData.sectionMountPaths = new ArrayList<>(snapshot.sectionMountPaths());
        }

        // Set the fresh data for this thread
        threadLocalData.set(workerData);

        log.trace("Initialized worker thread context: documentId={}, groupId={}, thread={}", snapshot.documentId(),
                snapshot.groupId(), Thread.currentThread().getName());
    }

    // ========== BATCH PROCESSING SUPPORT (THREAD-SAFE COORDINATION) ==========

    /**
     * Batch processing metadata for coordination between threads
     */
    @Data
    public static class BatchProcessingMetadata {

        private String batchDescription;

        private int totalDocuments;

        private String initiatedBy;

        private LocalDateTime batchStartTime = LocalDateTime.now();

        private boolean validationTriggered = false;

        private boolean summaryGenerated = false;

    }

    /**
     * OCR status tracking for individual documents in batch
     */
    @Data
    public static class DocumentOcrStatus {

        private boolean ocrCompleted;

        private DocumentType documentType;

        private Map<String, Object> extractedData;

        private LocalDateTime completedAt;

    }

    /**
     * OCR completion statistics for batch coordination
     */
    @Data
    public static class OcrCompletionStats {

        private int totalDocuments;

        private int completedDocuments;

        private int pendingDocuments;

        private double completionPercentage;

    }

    public BatchProcessingMetadata getBatchMetadata() {
        BatchProcessingMetadata metadata = batchMetadata.get();
        if (metadata == null) {
            metadata = new BatchProcessingMetadata();
            batchMetadata.set(metadata);
        }
        return metadata;
    }

    public void addDocumentToBatch(String documentId) {
        batchDocuments.put(documentId, new DocumentOcrStatus());
        log.debug("Added document {} to batch coordination", documentId);
    }

    public void updateDocumentOcrStatus(String documentId, boolean ocrCompleted, DocumentType documentType,
            Map<String, Object> extractedData) {
        DocumentOcrStatus status = batchDocuments.get(documentId);
        if (status != null) {
            status.setOcrCompleted(ocrCompleted);
            status.setDocumentType(documentType);
            status.setExtractedData(extractedData);
            status.setCompletedAt(LocalDateTime.now());
            log.debug("Updated OCR status for document {} in batch: completed={}", documentId, ocrCompleted);
        }
    }

    public boolean canProceedToValidation() {
        return batchDocuments.values().stream().allMatch(DocumentOcrStatus::isOcrCompleted);
    }

    public OcrCompletionStats getOcrCompletionStats() {
        int total = batchDocuments.size();
        int completed = (int) batchDocuments.values().stream().filter(DocumentOcrStatus::isOcrCompleted).count();
        int pending = total - completed;
        double percentage = total > 0 ? (completed * 100.0) / total : 0.0;

        OcrCompletionStats stats = new OcrCompletionStats();
        stats.setTotalDocuments(total);
        stats.setCompletedDocuments(completed);
        stats.setPendingDocuments(pending);
        stats.setCompletionPercentage(percentage);

        return stats;
    }

    public List<String> getBatchDocumentIds() {
        return new ArrayList<>(batchDocuments.keySet());
    }

    // ========== BATCH ERROR MANAGEMENT (THREAD-SAFE) ==========

    /**
     * Add an error to the batch error collection for a specific document This allows
     * ProfileConsolidationNode to see all document errors
     */
    public void addBatchError(String documentId, ProcessingError error) {
        batchErrors.computeIfAbsent(documentId, k -> new ArrayList<>()).add(error);
        log.debug("Added batch error for document {}: {}", documentId, error.getErrorCode());
    }

    /**
     * Add current thread's errors to the batch error collection This should be called
     * when a document finishes processing
     */
    public void addCurrentDocumentErrorsToBatch() {
        ensureThreadLocalInitialized();
        String currentDocId = getDocumentId();
        if (currentDocId != null && hasErrors()) {
            List<ProcessingError> currentErrors = new ArrayList<>(getErrors());
            batchErrors.put(currentDocId, currentErrors);
            log.debug("Added {} errors from current document {} to batch error collection", currentErrors.size(),
                    currentDocId);
        }
    }

    /**
     * Get all errors from all documents in the batch Returns a map of documentId -> List
     * of errors
     */
    public Map<String, List<ProcessingError>> getAllBatchErrors() {
        return new HashMap<>(batchErrors);
    }

    /**
     * Get a flattened list of all errors across all documents in the batch
     */
    public List<ProcessingError> getAllBatchErrorsFlattened() {
        return batchErrors.values().stream().flatMap(List::stream).collect(Collectors.toList());
    }

    /**
     * Get total error count across all documents in the batch
     */
    public long getBatchErrorCount() {
        return batchErrors.values().stream().mapToLong(List::size).sum();
    }

    /**
     * Check if any document in the batch has errors
     */
    public boolean hasBatchErrors() {
        return !batchErrors.isEmpty() && getBatchErrorCount() > 0;
    }

    /**
     * Get errors for a specific document in the batch
     */
    public List<ProcessingError> getDocumentErrors(String documentId) {
        return batchErrors.getOrDefault(documentId, Collections.emptyList());
    }

    /**
     * Clear all batch errors (for cleanup)
     */
    public void clearBatchErrors() {
        batchErrors.clear();
        log.debug("Cleared all batch errors");
    }

    // ========== CONSOLIDATION COORDINATION (THREAD-SAFE) ==========

    private final AtomicBoolean consolidationInProgress = new AtomicBoolean(false);

    private final AtomicReference<LocalDateTime> consolidationStartTime = new AtomicReference<>();

    private final AtomicReference<String> consolidationThreadId = new AtomicReference<>();

    /**
     * Try to start consolidation - only one thread can succeed Returns true if this
     * thread successfully acquired consolidation lock
     */
    public boolean tryStartConsolidation() {
        if (consolidationInProgress.compareAndSet(false, true)) {
            consolidationStartTime.set(LocalDateTime.now());
            consolidationThreadId.set(Thread.currentThread().getName());
            log.info("Thread {} successfully started consolidation for batch: {}", Thread.currentThread().getName(),
                    batchId);
            return true;
        }
        log.debug("Thread {} failed to start consolidation - already in progress by thread: {}",
                Thread.currentThread().getName(), consolidationThreadId.get());
        return false;
    }

    /**
     * Finish consolidation and release lock
     */
    public void finishConsolidation() {
        consolidationInProgress.set(false);
        LocalDateTime startTime = consolidationStartTime.get();
        Duration duration = startTime != null ? Duration.between(startTime, LocalDateTime.now()) : Duration.ZERO;
        log.info("Thread {} finished consolidation for batch: {}, duration: {}ms", Thread.currentThread().getName(),
                batchId, duration.toMillis());

        consolidationStartTime.set(null);
        consolidationThreadId.set(null);
    }

    /**
     * Check if consolidation is currently in progress
     */
    public boolean isConsolidationInProgress() {
        return consolidationInProgress.get();
    }

    // ========== BATCH GROUP COORDINATION (THREAD-SAFE) ==========

    /**
     * Initialize batch group tracking for parallel group processing. Should be called
     * before spawning parallel group processing tasks.
     * @param groupIds All group IDs that will be processed in this batch
     */
    public void initBatchGroupTracking(List<String> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return;
        }
        batchGroupIds.clear();
        groupOcrStatus.clear();
        batchGroupIds.addAll(groupIds);

        // Initialize status entries for each group
        for (String groupId : groupIds) {
            groupOcrStatus.put(groupId, new GroupOcrStatus());
        }

        log.info("Initialized batch group tracking for {} groups: {}", groupIds.size(), groupIds);
    }

    /**
     * Check if batch group tracking is enabled (multiple groups being processed).
     */
    public boolean isBatchGroupProcessing() {
        return !batchGroupIds.isEmpty() && batchGroupIds.size() > 1;
    }

    /**
     * Get all group IDs in this batch.
     */
    public Set<String> getBatchGroupIds() {
        return Collections.unmodifiableSet(batchGroupIds);
    }

    /**
     * Mark a group's OCR as completed. This should be called by TypedOcrProcessingNode
     * after successful OCR.
     * @param groupId The group ID that completed OCR
     * @param documentType The detected document type
     * @param metadataJson The extracted OCR data as JSON string
     */
    public void markGroupOcrCompleted(String groupId, DocumentType documentType, String metadataJson) {
        GroupOcrStatus status = groupOcrStatus.get(groupId);
        if (status != null) {
            status.setOcrCompleted(true);
            status.setDocumentType(documentType);
            status.setMetadataJson(metadataJson);
            status.setCompletedAt(LocalDateTime.now());
            log.info("Marked group {} OCR as completed (type={}, dataLength={})", groupId, documentType,
                    metadataJson != null ? metadataJson.length() : 0);
        }
        else {
            // Group not in batch tracking - single group processing
            log.debug("Group {} not in batch tracking (single group processing)", groupId);
        }
    }

    /**
     * Mark a group's OCR as failed.
     * @param groupId The group ID that failed
     * @param errorMessage The error message
     */
    public void markGroupOcrFailed(String groupId, String errorMessage) {
        GroupOcrStatus status = groupOcrStatus.get(groupId);
        if (status != null) {
            status.setOcrCompleted(true); // Marked as "done" even if failed
            status.setErrorMessage(errorMessage);
            status.setCompletedAt(LocalDateTime.now());
            log.warn("Marked group {} OCR as failed: {}", groupId, errorMessage);
        }
    }

    /**
     * Check if ALL groups in the batch have completed OCR. This is the key condition for
     * triggering profile consolidation.
     * @return true if all groups have completed (success or failure), false otherwise
     */
    public boolean allGroupsCompletedOcr() {
        if (batchGroupIds.isEmpty()) {
            return true; // No batch tracking, single group mode
        }

        boolean allCompleted = batchGroupIds.stream().allMatch(groupId -> {
            GroupOcrStatus status = groupOcrStatus.get(groupId);
            return status != null && status.isOcrCompleted();
        });

        if (allCompleted) {
            log.info("All {} groups in batch have completed OCR", batchGroupIds.size());
        }
        else {
            long completedCount = batchGroupIds.stream().filter(groupId -> {
                GroupOcrStatus status = groupOcrStatus.get(groupId);
                return status != null && status.isOcrCompleted();
            }).count();
            log.debug("OCR completion: {}/{} groups completed", completedCount, batchGroupIds.size());
        }

        return allCompleted;
    }

    /**
     * Get all completed group OCR data for profile consolidation. Returns a list of
     * GroupOcrStatus objects with extracted data.
     * @return List of completed GroupOcrStatus with metadataJson
     */
    public List<GroupOcrStatus> getCompletedGroupOcrData() {
        return batchGroupIds.stream()
            .map(groupOcrStatus::get)
            .filter(Objects::nonNull)
            .filter(GroupOcrStatus::isOcrCompleted)
            .filter(status -> status.getMetadataJson() != null && !status.getMetadataJson().isEmpty())
            .collect(Collectors.toList());
    }

    /**
     * Get OCR completion statistics for batch groups.
     */
    public OcrCompletionStats getGroupOcrCompletionStats() {
        int total = batchGroupIds.size();
        int completed = (int) batchGroupIds.stream().filter(groupId -> {
            GroupOcrStatus status = groupOcrStatus.get(groupId);
            return status != null && status.isOcrCompleted();
        }).count();
        int pending = total - completed;
        double percentage = total > 0 ? (completed * 100.0) / total : 0.0;

        OcrCompletionStats stats = new OcrCompletionStats();
        stats.setTotalDocuments(total);
        stats.setCompletedDocuments(completed);
        stats.setPendingDocuments(pending);
        stats.setCompletionPercentage(percentage);

        return stats;
    }

    // ========== DEBUGGING AND MONITORING ==========

    /**
     * Get current thread context summary for debugging
     */
    public String getThreadContextSummary() {
        ensureThreadLocalInitialized();
        TlDocumentContextData data = threadLocalData.get();
        return String.format(
                "Thread[%s] DocumentContext[caseId=%s, profileId=%s, documentId=%s, batchId=%s] - initialized",
                Thread.currentThread().getName(), caseId, profileId, data.documentId, batchId);
    }

}
