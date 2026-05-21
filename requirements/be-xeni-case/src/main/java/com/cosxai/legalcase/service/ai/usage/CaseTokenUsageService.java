package com.cosxai.legalcase.service.ai.usage;

import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.dto.CaseTokenUsageRow;
import com.cosxai.legalcase.repository.CaseTokenUsageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Service
@RequiredArgsConstructor
@Slf4j
public class CaseTokenUsageService {

    private final CaseTokenUsageRepository repository;

    private final TransactionTemplate transactionTemplate;

    /**
     * Record token usage asynchronously in a separate transaction. Uses
     * CompletableFuture.runAsync() to bypass Spring's @Async infrastructure and avoid
     * AsyncConfigurer conflicts.
     *
     * CRITICAL: This method MUST remain async to isolate token tracking from the main
     * business transaction. If token tracking fails, the business logic (PromptExecution
     * save, document processing) continues successfully.
     */
    public void record(PromptExecution execution) {
        CompletableFuture.runAsync(() -> recordInternal(execution)).exceptionally(ex -> {
            log.error("Async token usage recording failed: {}", ex.getMessage());
            return null;
        });
    }

    /**
     * Internal method that performs the actual recording in a new transaction.
     */
    private void recordInternal(PromptExecution execution) {
        if (execution == null) {
            log.debug("Skipping token usage record: execution is null");
            return;
        }

        if (execution.getTokenUsage() == null) {
            log.warn("Skipping token usage record: tokenUsage is null for execution {}", execution.getId());
            return;
        }

        int promptTokens = execution.getTokenUsage().getPromptTokens() != null
                ? execution.getTokenUsage().getPromptTokens() : 0;
        int completionTokens = execution.getTokenUsage().getCompletionTokens() != null
                ? execution.getTokenUsage().getCompletionTokens() : 0;

        if (promptTokens <= 0 && completionTokens <= 0) {
            log.warn("Skipping token usage record: tokens are 0 for execution {} (prompt={}, completion={})",
                    execution.getId(), promptTokens, completionTokens);
            return;
        }

        String caseId = execution.getReferenceId() != null ? execution.getReferenceId() : "UNKNOWN";
        String provider = execution.getAiProvider() != null ? execution.getAiProvider() : "UNKNOWN";
        String model = execution.getAiModel() != null ? execution.getAiModel() : "UNKNOWN";

        LocalDate usageDate = execution.getCompletedAt() != null ? execution.getCompletedAt().toLocalDate()
                : LocalDate.now();

        try {
            transactionTemplate
                .executeWithoutResult(status -> upsertWithRetry(() -> repository.upsertIncrement(usageDate, caseId,
                        provider, model, promptTokens, completionTokens, 1L), caseId, provider, model));
            log.info("Recorded token usage: date={}, case={}, provider={}, model={}, prompt={}, completion={}",
                    usageDate, caseId, provider, model, promptTokens, completionTokens);
        }
        catch (Exception e) {
            log.error("Failed to upsert case_token_usage for case={}, provider={}, model={}: {}", caseId, provider,
                    model, e.getMessage(), e);
        }
    }

    public List<CaseTokenUsageRow> getUsageByCase(String caseId) {
        return repository.findByCase(caseId);
    }

    public List<CaseTokenUsageRow> getAggregatedByCase(LocalDate startDate) {
        return repository.findAggregatedByCase(startDate);
    }

    public List<CaseTokenUsageRow> getDailyUsage(LocalDate startDate) {
        return repository.findDailyUsage(startDate);
    }

    /**
     * Retry upsert operations to handle PostgreSQL deadlocks Deadlocks occur when
     * multiple threads concurrently upsert the same row
     */
    private void upsertWithRetry(Runnable upsertOperation, String caseId, String provider, String model) {
        int maxAttempts = 3;
        int attempt = 0;
        long backoffMs = 50; // Start with 50ms

        while (attempt < maxAttempts) {
            try {
                upsertOperation.run();
                return; // Success
            }
            catch (PessimisticLockingFailureException e) {
                attempt++;
                if (attempt >= maxAttempts) {
                    throw e; // Exhausted retries
                }

                // Check if it's a deadlock (PostgreSQL error code 40P01)
                boolean isDeadlock = e.getMessage() != null && e.getMessage().contains("deadlock detected");

                if (isDeadlock) {
                    log.warn("Deadlock detected on attempt {}/{} for case={}, provider={}, model={}. Retrying in {}ms",
                            attempt, maxAttempts, caseId, provider, model, backoffMs);

                    try {
                        Thread.sleep(backoffMs);
                    }
                    catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Interrupted during deadlock retry", ie);
                    }

                    backoffMs *= 2; // Exponential backoff: 50ms, 100ms, 200ms...
                }
                else {
                    throw e; // Not a deadlock, fail immediately
                }
            }
        }
    }

}
