package com.cosxai.legalcase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.FluxSink;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Singleton service for managing processing status SSE streams. Handles multiple
 * concurrent streams per case and provides thread-safe operations.
 * <p>
 * Includes automatic cleanup of stale connections to prevent memory leaks in long-running
 * production environments.
 */
@Service
@Slf4j
public class ProcessingStatusStreamer {

    private static final ProcessingStatusStreamer INSTANCE = new ProcessingStatusStreamer();

    /**
     * Cleanup interval in seconds (default: 30 seconds)
     */
    private static final long CLEANUP_INTERVAL_SECONDS = 30;

    /**
     * Maximum connections per case (default: 100)
     */
    private static final int MAX_CONNECTIONS_PER_CASE = 100;

    /**
     * Maximum total connections (default: 10000)
     */
    private static final int MAX_TOTAL_CONNECTIONS = 10000;

    // Map of caseId to list of FluxSink connections
    private final Map<String, CopyOnWriteArrayList<FluxSink<String>>> connections = new ConcurrentHashMap<>();

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final ScheduledExecutorService cleanupScheduler;

    private final AtomicBoolean isShutdown = new AtomicBoolean(false);

    private ProcessingStatusStreamer() {
        // Initialize cleanup scheduler
        this.cleanupScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ProcessingStatus-Cleanup");
            t.setDaemon(true);
            return t;
        });

        // Schedule periodic cleanup
        cleanupScheduler.scheduleAtFixedRate(this::cleanupStaleConnections, CLEANUP_INTERVAL_SECONDS,
                CLEANUP_INTERVAL_SECONDS, TimeUnit.SECONDS);

        log.info("ProcessingStatusStreamer initialized with cleanup interval={}s", CLEANUP_INTERVAL_SECONDS);
    }

    public static ProcessingStatusStreamer getInstance() {
        return INSTANCE;
    }

    /**
     * Register a new SSE sink for a case. Thread-safe operation that allows multiple
     * concurrent connections per case. Enforces connection limits to prevent resource
     * exhaustion.
     */
    public void registerSink(String caseId, FluxSink<String> sink) {
        // Check total connections limit
        int totalConnections = getTotalConnectionCount();
        if (totalConnections >= MAX_TOTAL_CONNECTIONS) {
            log.warn("Max total connections limit reached ({}), rejecting new connection for case: {}",
                    MAX_TOTAL_CONNECTIONS, caseId);
            sink.error(new IllegalStateException("Server connection limit reached"));
            return;
        }

        CopyOnWriteArrayList<FluxSink<String>> caseSinks = connections.computeIfAbsent(caseId,
                _key -> new CopyOnWriteArrayList<>());

        // Check per-case connections limit
        if (caseSinks.size() >= MAX_CONNECTIONS_PER_CASE) {
            log.warn("Max connections per case limit reached ({}) for case: {}", MAX_CONNECTIONS_PER_CASE, caseId);
            sink.error(new IllegalStateException("Case connection limit reached"));
            return;
        }

        caseSinks.add(sink);
        log.trace("Registered SSE sink for case: {}, total connections: {}", caseId, caseSinks.size());
    }

    /**
     * Unregister SSE sink for a case Cleans up closed/cancelled connections
     */
    public void unregisterSink(String caseId) {
        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        if (sinks != null) {
            // Remove cancelled or completed sinks
            sinks.removeIf(FluxSink::isCancelled);

            // Remove empty lists
            if (sinks.isEmpty()) {
                connections.remove(caseId);
                log.debug("Removed all connections for case: {}", caseId);
            }
            else {
                log.debug("Cleaned up connections for case: {}, remaining: {}", caseId, sinks.size());
            }
        }
    }

    /**
     * Broadcast processing status update to all connected clients for a case This method
     * is called from DocumentProcessingService during processing
     */
    public void broadcastProcessingUpdate(String caseId, String stage, boolean isProcessing, Integer progressPercentage,
            String message) {

        // Defensive programming: handle null caseId
        if (caseId == null || caseId.trim().isEmpty()) {
            log.warn("Cannot broadcast processing update: caseId is null or empty. Stage: {}, Message: {}", stage,
                    message);
            return;
        }

        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        if (sinks == null || sinks.isEmpty()) {
            log.trace("No SSE connections for case: {}, skipping broadcast", caseId);
            return;
        }

        Map<String, Object> updateData = Map.of("currentStage", stage, "isProcessing", isProcessing,
                "progressPercentage", progressPercentage != null ? progressPercentage : 0, "message",
                message != null ? message : "", "timestamp", System.currentTimeMillis(), "caseId", caseId);

        String sseEvent = createSseEvent("processing_status_update", updateData);

        // Broadcast to all connections, removing failed ones
        sinks.removeIf(sink -> {
            try {
                if (sink.isCancelled()) {
                    return true; // Remove cancelled sinks
                }
                sink.next(sseEvent);
                return false; // Keep successful sinks
            }
            catch (Exception e) {
                log.warn("Failed to send SSE update to client for case: {}, removing connection", caseId, e);
                return true; // Remove failed sinks
            }
        });

        log.trace("Broadcasted processing update to {} connections for case: {}", sinks.size(), caseId);
    }

    /**
     * Broadcast processing completion to all connected clients
     */
    public void broadcastProcessingCompleted(String caseId, String message, Map<String, Object> result) {
        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        if (sinks == null || sinks.isEmpty()) {
            return;
        }

        Map<String, Object> completionData = Map.of("currentStage", "COMPLETED", "isProcessing", false,
                "progressPercentage", 100, "message", message != null ? message : "Processing completed", "result",
                result != null ? result : Map.of(), "timestamp", System.currentTimeMillis(), "caseId", caseId);

        String sseEvent = createSseEvent("processing_completed", completionData);

        sinks.removeIf(sink -> {
            try {
                if (sink.isCancelled()) {
                    return true;
                }
                sink.next(sseEvent);
                return false;
            }
            catch (Exception e) {
                log.warn("Failed to send completion event to client for case: {}", caseId, e);
                return true;
            }
        });

        log.info("Broadcasted processing completion to {} connections for case: {}", sinks.size(), caseId);
    }

    /**
     * Broadcast processing error to all connected clients
     */
    public void broadcastProcessingError(String caseId, String error, String details) {
        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        if (sinks == null || sinks.isEmpty()) {
            return;
        }

        Map<String, Object> errorData = Map.of("currentStage", "FAILED", "isProcessing", false, "error", error,
                "details", details != null ? details : "", "timestamp", System.currentTimeMillis(), "caseId", caseId);

        String sseEvent = createSseEvent("processing_error", errorData);

        sinks.removeIf(sink -> {
            try {
                if (sink.isCancelled()) {
                    return true;
                }
                sink.next(sseEvent);
                return false;
            }
            catch (Exception e) {
                log.warn("Failed to send error event to client for case: {}", caseId, e);
                return true;
            }
        });

        log.error("Broadcasted processing error to {} connections for case: {}", sinks.size(), caseId);
    }

    /**
     * Broadcast when pages start classification (CLASSIFYING status). Notifies UI to show
     * classification spinners on the affected pages.
     * @param caseId Case ID
     * @param pages List of pages that started classification
     */
    public void broadcastPageClassificationStarted(String caseId,
            java.util.List<com.cosxai.legalcase.dto.CaseActivityDto.PageClassificationInfo> pages) {
        broadcast(caseId, "page_classification_started", Map.of("caseId", caseId, "stage", "CLASSIFYING", "totalPages",
                pages.size(), "pages", pages, "timestamp", System.currentTimeMillis()));
    }

    /**
     * Broadcast classification progress with results. Notifies UI of classification
     * progress and individual page results.
     * @param caseId Case ID
     * @param classified Number of pages classified so far
     * @param total Total pages to classify
     * @param classifiedPages Pages with classification results
     */
    public void broadcastPageClassificationProgress(String caseId, int classified, int total,
            java.util.List<com.cosxai.legalcase.dto.CaseActivityDto.PageClassificationInfo> classifiedPages) {
        broadcast(caseId, "page_classification_progress",
                Map.of("caseId", caseId, "stage", "CLASSIFYING", "classifiedCount", classified, "totalCount", total,
                        "progress", total > 0 ? (classified * 100 / total) : 0, "pages", classifiedPages, "timestamp",
                        System.currentTimeMillis()));
    }

    /**
     * Broadcast when pages are grouped (moved from UNCLASSIFIED to target groups).
     * Notifies UI to animate page movements to their new groups.
     * @param caseId Case ID
     * @param movements List of page movement events
     */
    public void broadcastPagesGrouped(String caseId,
            java.util.List<com.cosxai.legalcase.dto.CaseActivityDto.PageMovement> movements) {
        broadcast(caseId, "pages_grouped", Map.of("caseId", caseId, "stage", "GROUPING", "movements", movements,
                "movedCount", movements.size(), "timestamp", System.currentTimeMillis()));
    }

    /**
     * Generic broadcast helper method to reduce duplication. Handles connection cleanup
     * and error handling.
     * @param caseId Case ID
     * @param eventName SSE event name
     * @param data Event data payload
     */
    private void broadcast(String caseId, String eventName, Map<String, Object> data) {
        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        if (sinks == null || sinks.isEmpty()) {
            log.trace("No SSE connections for case: {}, skipping {} event", caseId, eventName);
            return;
        }

        String sseEvent = createSseEvent(eventName, data);

        sinks.removeIf(sink -> {
            try {
                if (sink.isCancelled()) {
                    return true;
                }
                sink.next(sseEvent);
                return false;
            }
            catch (Exception e) {
                log.warn("Failed to send {} event for case: {}", eventName, caseId, e);
                return true;
            }
        });

        log.debug("Broadcasted {} to {} connections for case: {}", eventName, sinks.size(), caseId);
    }

    /**
     * Get count of active connections for a case
     */
    public int getConnectionCount(String caseId) {
        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        return sinks != null ? sinks.size() : 0;
    }

    /**
     * Get total active connections across all cases
     */
    public int getTotalConnectionCount() {
        return connections.values().stream().mapToInt(CopyOnWriteArrayList::size).sum();
    }

    /**
     * Create SSE event in proper format
     */
    private String createSseEvent(String eventName, Object data) {
        try {
            String jsonData = objectMapper.writeValueAsString(data);
            return String.format("event: %s\ndata: %s\n\n", eventName, jsonData);
        }
        catch (Exception e) {
            log.error("Error creating SSE event", e);
            return String.format("event: error\ndata: {\"error\": \"Failed to serialize data\"}\n\n");
        }
    }

    /**
     * Periodic cleanup of stale connections. Removes cancelled sinks and empty case
     * entries.
     */
    private void cleanupStaleConnections() {
        if (isShutdown.get()) {
            return;
        }

        int totalRemoved = 0;
        int emptyCasesRemoved = 0;

        Iterator<Map.Entry<String, CopyOnWriteArrayList<FluxSink<String>>>> caseIterator = connections.entrySet()
            .iterator();

        while (caseIterator.hasNext()) {
            Map.Entry<String, CopyOnWriteArrayList<FluxSink<String>>> entry = caseIterator.next();
            CopyOnWriteArrayList<FluxSink<String>> sinks = entry.getValue();

            // Remove cancelled sinks
            int beforeSize = sinks.size();
            sinks.removeIf(FluxSink::isCancelled);
            totalRemoved += (beforeSize - sinks.size());

            // Remove empty case entries
            if (sinks.isEmpty()) {
                caseIterator.remove();
                emptyCasesRemoved++;
            }
        }

        if (totalRemoved > 0 || emptyCasesRemoved > 0) {
            log.info("Cleaned up SSE connections: removed={}, emptyCases={}, remainingCases={}, totalConnections={}",
                    totalRemoved, emptyCasesRemoved, connections.size(), getTotalConnectionCount());
        }
    }

    /**
     * Force cleanup of stale connections (for testing or manual trigger)
     */
    public void forceCleanup() {
        cleanupStaleConnections();
    }

    /**
     * Reset state for testing purposes only. This clears all connections without shutting
     * down the scheduler.
     */
    public void resetForTesting() {
        connections.clear();
        isShutdown.set(false);
    }

    /**
     * Clean up all connections (for shutdown)
     */
    public void shutdown() {
        if (isShutdown.getAndSet(true)) {
            return; // Already shutting down
        }

        log.info("Shutting down ProcessingStatusStreamer, total connections: {}", getTotalConnectionCount());

        // Stop the cleanup scheduler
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

        // Complete all active streams gracefully
        connections.values().forEach(sinks -> {
            sinks.forEach(sink -> {
                try {
                    if (!sink.isCancelled()) {
                        sink.next(createSseEvent("server_shutdown", Map.of("message", "Server is shutting down")));
                        sink.complete();
                    }
                }
                catch (Exception e) {
                    log.warn("Error closing SSE connection during shutdown", e);
                }
            });
        });

        connections.clear();
    }

}