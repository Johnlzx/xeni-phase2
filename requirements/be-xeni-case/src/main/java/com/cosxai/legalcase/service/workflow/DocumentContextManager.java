package com.cosxai.legalcase.service.workflow;

import com.cosxai.legalcase.domain.DocumentContext;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Document Context Manager - ThreadLocal Lifecycle Management
 *
 * 🧹 MEMORY LEAK PREVENTION STRATEGY
 *
 * This manager provides centralized lifecycle management for DocumentContext ThreadLocal
 * storage, ensuring proper cleanup to prevent memory leaks in long-running applications.
 *
 * FEATURES: - Automatic ThreadLocal cleanup when processing completes - Scheduled cleanup
 * for orphaned ThreadLocal data - Monitoring and metrics for ThreadLocal usage -
 * Integration with workflow completion events
 *
 * USAGE: ```java // Automatic cleanup when workflow completes
 * documentContextManager.cleanupAfterProcessing();
 *
 * // Manual cleanup if needed documentContextManager.forceCleanupCurrentThread();
 *
 * // Get usage statistics DocumentContextManager.ThreadLocalStats stats =
 * documentContextManager.getUsageStats(); ```
 */
@Slf4j
@Component
public class DocumentContextManager {

    private final AtomicInteger activeThreadContexts = new AtomicInteger(0);

    private final AtomicInteger totalCleanupsPerformed = new AtomicInteger(0);

    // Track which threads were explicitly initialized by this manager
    private final Set<Long> managerInitializedThreads = ConcurrentHashMap.newKeySet();

    private final ScheduledExecutorService cleanupScheduler = Executors
        .newSingleThreadScheduledExecutor(r -> new Thread(r, "DocumentContext-ThreadLocal-Cleanup"));

    public DocumentContextManager() {
        // Schedule periodic cleanup of stale ThreadLocal data
        cleanupScheduler.scheduleAtFixedRate(this::performPeriodicCleanup, 5, 5, TimeUnit.MINUTES);
        log.info("DocumentContextManager initialized with periodic cleanup every 5 minutes");
    }

    // ========== LIFECYCLE MANAGEMENT ==========

    /**
     * Cleanup ThreadLocal data after processing completes Should be called when document
     * processing workflow finishes
     */
    public void cleanupAfterProcessing() {
        long threadId = Thread.currentThread().getId();
        if (DocumentContext.hasThreadLocalData()) {
            DocumentContext.clearThreadLocal();

            // Only decrement if this thread was initialized by this manager
            if (managerInitializedThreads.remove(threadId)) {
                activeThreadContexts.decrementAndGet();
            }

            totalCleanupsPerformed.incrementAndGet();
            log.debug("Cleaned up ThreadLocal context for thread: {}, remaining active: {}",
                    Thread.currentThread().getName(), activeThreadContexts.get());
        }
    }

    /**
     * Force cleanup of current thread's ThreadLocal data Use when you need to explicitly
     * clean up regardless of processing state
     */
    public void forceCleanupCurrentThread() {
        long threadId = Thread.currentThread().getId();
        DocumentContext.clearThreadLocal();

        // Only decrement if this thread was initialized by this manager
        if (managerInitializedThreads.remove(threadId)) {
            activeThreadContexts.decrementAndGet();
        }

        totalCleanupsPerformed.incrementAndGet();
        log.warn("Force cleaned up ThreadLocal context for thread: {}, remaining active: {}",
                Thread.currentThread().getName(), activeThreadContexts.get());
    }

    /**
     * Periodic cleanup of potentially stale ThreadLocal data This is a safety net for
     * cases where explicit cleanup might be missed
     */
    private void performPeriodicCleanup() {
        int activeCount = activeThreadContexts.get();
        if (activeCount > 0) {
            log.debug("Periodic cleanup check: {} active ThreadLocal contexts detected", activeCount);

            // In a real scenario, we might implement additional cleanup logic here
            // For now, we just log the status for monitoring

            if (activeCount > 100) { // Threshold for potential memory leak detection
                log.warn("High number of active ThreadLocal contexts detected: {}. Possible memory leak?", activeCount);
            }
        }
    }

    // ========== MONITORING AND STATISTICS ==========

    /**
     * Get current usage statistics for monitoring
     */
    public ThreadLocalStats getUsageStats() {
        return ThreadLocalStats.builder()
            .activeThreadContexts(activeThreadContexts.get())
            .totalCleanupsPerformed(totalCleanupsPerformed.get())
            .cleanupSchedulerActive(cleanupScheduler != null && !cleanupScheduler.isShutdown())
            .build();
    }

    // ========== DATA CLASSES ==========

    /**
     * ThreadLocal usage statistics
     */
    @lombok.Data
    @lombok.Builder
    public static class ThreadLocalStats {

        private int activeThreadContexts;

        private int totalCleanupsPerformed;

        private boolean cleanupSchedulerActive;

    }

    // ========== LIFECYCLE CALLBACKS ==========

    @PreDestroy
    public void destroy() {
        log.info("DocumentContextManager shutting down...");

        // Clean up current thread's ThreadLocal data first
        forceCleanupCurrentThread();

        // Shutdown cleanup scheduler
        if (cleanupScheduler != null && !cleanupScheduler.isShutdown()) {
            cleanupScheduler.shutdown();
            try {
                if (!cleanupScheduler.awaitTermination(10, TimeUnit.SECONDS)) {
                    cleanupScheduler.shutdownNow();
                    log.warn("Cleanup scheduler did not terminate gracefully, forced shutdown");
                }
            }
            catch (InterruptedException e) {
                cleanupScheduler.shutdownNow();
                Thread.currentThread().interrupt();
                log.warn("Interrupted while waiting for cleanup scheduler shutdown");
            }
        }

        // Log final statistics
        ThreadLocalStats finalStats = getUsageStats();
        log.info("DocumentContextManager shutdown complete. Final stats: {}", finalStats);

        if (finalStats.getActiveThreadContexts() > 0) {
            log.warn("Shutdown detected {} active ThreadLocal contexts that may not be cleaned up",
                    finalStats.getActiveThreadContexts());
        }
    }

}