package com.cosxai.legalcase.service.scheduler;

import com.cosxai.legalcase.repository.PromptExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

/**
 * Scheduled task to clean up old prompt execution records. Prevents the prompt_executions
 * table from growing indefinitely.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PromptExecutionCleanupScheduler {

    private final PromptExecutionRepository promptExecutionRepository;

    private final TransactionTemplate transactionTemplate;

    /**
     * Number of days to retain prompt execution records. Default: 30 days
     */
    @Value("${prompt.execution.retention-days:3}")
    private int retentionDays;

    /**
     * Enable or disable the cleanup task. Default: true
     */
    @Value("${prompt.execution.cleanup-enabled:true}")
    private boolean cleanupEnabled;

    /**
     * Batch size for deletion to avoid large transactions. Default: 1000 records per
     * batch
     */
    @Value("${prompt.execution.cleanup-batch-size:100}")
    private int batchSize;

    /**
     * Run cleanup on application startup.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        log.info("Running prompt execution cleanup on startup...");
        doCleanup();
    }

    /**
     * Run cleanup daily at 2:00 AM. Uses cron expression for precise scheduling.
     */
    @Scheduled(cron = "${prompt.execution.cleanup-cron:0 0 2 * * ?}")
    public void scheduledCleanup() {
        doCleanup();
    }

    /**
     * Core cleanup logic - deletes records older than retention period in batches. Each
     * batch runs in its own transaction to avoid large transaction logs.
     */
    private void doCleanup() {
        if (!cleanupEnabled) {
            log.debug("Prompt execution cleanup is disabled");
            return;
        }

        if (retentionDays <= 0) {
            log.warn("Invalid retention days: {}. Cleanup skipped.", retentionDays);
            return;
        }

        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(retentionDays);
        int totalDeleted = 0;
        int batchCount = 0;

        try {
            int deleted;
            do {
                deleted = deleteBatch(cutoffDate);
                totalDeleted += deleted;
                batchCount++;

                if (deleted > 0) {
                    log.debug("Batch {}: deleted {} records", batchCount, deleted);
                }
            }
            while (deleted >= batchSize);

            if (totalDeleted > 0) {
                log.info("Prompt execution cleanup completed: deleted {} records in {} batches (retention: {} days)",
                        totalDeleted, batchCount, retentionDays);
            }
            else {
                log.debug("Prompt execution cleanup: no records older than {} days found", retentionDays);
            }
        }
        catch (Exception e) {
            log.error("Failed to cleanup prompt executions older than {} (deleted {} so far)", cutoffDate, totalDeleted,
                    e);
        }
    }

    /**
     * Delete a single batch of old records. Runs in its own transaction to keep
     * transaction size small.
     */
    private int deleteBatch(LocalDateTime cutoffDate) {
        Integer result = transactionTemplate
            .execute(status -> promptExecutionRepository.deleteOldExecutionsBatch(cutoffDate, batchSize));
        return result != null ? result : 0;
    }

}
