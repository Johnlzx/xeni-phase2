package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentContext;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Batch Document Context Manager
 * <p>
 * Manages global DocumentContext instances for batch processing requests. A single
 * /process request creates one shared DocumentContext that tracks all documents in the
 * batch and their OCR processing status.
 * <p>
 * This elegant design eliminates the need for: - BatchDocumentProcessingTracker - Complex
 * event orchestration - Database queries for dependency checking
 * <p>
 * Instead, ValidationNode can directly check context.canProceedToValidation()
 * <p>
 * Includes automatic cleanup of completed/stale batch contexts to prevent memory leaks.
 */
@Slf4j
@Service
public class BatchDocumentContextManager {

    /**
     * Wrapper to track batch context with creation time
     */
    private record BatchContextEntry(DocumentContext context, Instant createdAt) {
    }

    // Global context storage: batchId -> BatchContextEntry
    private final Map<String, BatchContextEntry> batchContexts = new ConcurrentHashMap<>();

    private final ScheduledExecutorService cleanupScheduler;

    /**
     * Context expiration time in minutes (default: 30 minutes)
     */
    @Value("${batch.cleanup-delay-minutes:30}")
    private long cleanupDelayMinutes;

    /**
     * Cleanup interval in minutes (default: 5 minutes)
     */
    @Value("${batch.cleanup-interval-minutes:5}")
    private long cleanupIntervalMinutes;

    /**
     * Maximum batch contexts (default: 1000)
     */
    @Value("${batch.max-contexts:1000}")
    private int maxContexts;

    public BatchDocumentContextManager() {
        this.cleanupScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "BatchContext-Cleanup");
            t.setDaemon(true);
            return t;
        });
    }

    @PostConstruct
    public void init() {
        // Schedule periodic cleanup
        cleanupScheduler.scheduleAtFixedRate(this::cleanupExpiredContexts, cleanupIntervalMinutes,
                cleanupIntervalMinutes, TimeUnit.MINUTES);
        log.info("BatchDocumentContextManager initialized: cleanupDelay={}min, cleanupInterval={}min, maxContexts={}",
                cleanupDelayMinutes, cleanupIntervalMinutes, maxContexts);
    }

    @PreDestroy
    public void shutdown() {
        log.info("Shutting down BatchDocumentContextManager, active contexts: {}", batchContexts.size());
        cleanupScheduler.shutdown();
        try {
            if (!cleanupScheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                cleanupScheduler.shutdownNow();
            }
        }
        catch (InterruptedException e) {
            cleanupScheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
        batchContexts.clear();
    }

    /**
     * Create a new batch processing context. Enforces max contexts limit to prevent
     * memory exhaustion.
     */
    public DocumentContext createBatchContext(String caseId, String profileId, List<String> documentIds,
            String batchDescription) {

        // Enforce max contexts limit
        if (batchContexts.size() >= maxContexts) {
            log.warn("Max batch contexts limit reached ({}), cleaning up expired contexts first", maxContexts);
            cleanupExpiredContexts();

            // If still at limit after cleanup, reject
            if (batchContexts.size() >= maxContexts) {
                throw new IllegalStateException("Maximum batch contexts limit reached: " + maxContexts);
            }
        }

        String batchId = generateBatchId(caseId);

        DocumentContext context = new DocumentContext();
        context.setCaseId(caseId);
        context.setProfileId(profileId);
        context.setBatchId(batchId);

        // Initialize batch metadata
        DocumentContext.BatchProcessingMetadata metadata = context.getBatchMetadata();
        metadata.setBatchDescription(batchDescription);
        metadata.setTotalDocuments(documentIds.size());
        metadata.setInitiatedBy("system"); // Could be passed as parameter

        // Add all documents to the batch
        for (String documentId : documentIds) {
            context.addDocumentToBatch(documentId);
        }

        // Store in global contexts with creation time
        batchContexts.put(batchId, new BatchContextEntry(context, Instant.now()));

        log.debug("Created batch context: batchId={}, caseId={}, documents={}, totalContexts={}", batchId, caseId,
                documentIds.size(), batchContexts.size());

        return context;
    }

    /**
     * Get a batch context by ID
     */
    public DocumentContext getBatchContext(String batchId) {
        BatchContextEntry entry = batchContexts.get(batchId);
        return entry != null ? entry.context() : null;
    }

    /**
     * Remove a batch context when processing is complete
     */
    public void removeBatchContext(String batchId) {
        BatchContextEntry removed = batchContexts.remove(batchId);
        if (removed != null) {
            log.debug("Removed batch context: batchId={}, remainingContexts={}", batchId, batchContexts.size());
        }
    }

    /**
     * Get active context count
     */
    public int getActiveContextCount() {
        return batchContexts.size();
    }

    /**
     * Cleanup expired batch contexts. Called periodically by the scheduler or when max
     * limit is reached.
     */
    private void cleanupExpiredContexts() {
        int initialSize = batchContexts.size();
        int removedExpired = 0;
        Instant expirationThreshold = Instant.now().minusSeconds(cleanupDelayMinutes * 60);

        Iterator<Map.Entry<String, BatchContextEntry>> iterator = batchContexts.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, BatchContextEntry> entry = iterator.next();
            BatchContextEntry contextEntry = entry.getValue();

            // Remove expired contexts (older than cleanup delay)
            if (contextEntry.createdAt().isBefore(expirationThreshold)) {
                iterator.remove();
                removedExpired++;
                log.debug("Removed expired batch context: batchId={}, age={}min", entry.getKey(),
                        java.time.Duration.between(contextEntry.createdAt(), Instant.now()).toMinutes());
            }
        }

        if (removedExpired > 0) {
            log.info("Cleaned up batch contexts: expired={}, remaining={} (was {})", removedExpired,
                    batchContexts.size(), initialSize);
        }
    }

    /**
     * Force cleanup (for testing or manual trigger)
     */
    public void forceCleanup() {
        cleanupExpiredContexts();
    }

    /**
     * Create a new batch processing context for group-based processing. Unlike
     * createBatchContext which tracks individual documents, this method initializes
     * group-level tracking for parallel group processing.
     * @param caseId The case ID
     * @param profileId The profile ID
     * @param groupIds List of group IDs to be processed in parallel
     * @param batchDescription Description of this batch operation
     * @return A DocumentContext configured for group-based batch processing
     */
    public DocumentContext createGroupBatchContext(String caseId, String profileId, List<String> groupIds,
            String batchDescription) {

        // Enforce max contexts limit
        if (batchContexts.size() >= maxContexts) {
            log.warn("Max batch contexts limit reached ({}), cleaning up expired contexts first", maxContexts);
            cleanupExpiredContexts();

            if (batchContexts.size() >= maxContexts) {
                throw new IllegalStateException("Maximum batch contexts limit reached: " + maxContexts);
            }
        }

        String batchId = generateBatchId(caseId);

        DocumentContext context = new DocumentContext();
        context.setCaseId(caseId);
        context.setProfileId(profileId);
        context.setBatchId(batchId);

        // Initialize batch metadata for groups
        DocumentContext.BatchProcessingMetadata metadata = context.getBatchMetadata();
        metadata.setBatchDescription(batchDescription);
        metadata.setTotalDocuments(groupIds.size()); // Actually total groups
        metadata.setInitiatedBy("system");

        // Initialize group-level tracking (not document-level)
        context.initBatchGroupTracking(groupIds);

        // Store in global contexts with creation time
        batchContexts.put(batchId, new BatchContextEntry(context, Instant.now()));

        log.debug("Created group batch context: batchId={}, caseId={}, groups={}, totalContexts={}", batchId, caseId,
                groupIds.size(), batchContexts.size());

        return context;
    }

    /**
     * Generate unique batch ID
     */
    private String generateBatchId(String caseId) {
        return "batch_" + System.currentTimeMillis() + "_" + caseId.substring(0, Math.min(8, caseId.length()));
    }

}