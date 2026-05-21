package com.cosxai.legalcase.service.prompt;

import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.repository.PromptExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dedicated service for recording prompt execution errors in a separate transaction.
 *
 * <p>
 * This service ensures that error information is persisted even when the parent
 * transaction is rolled back due to exceptions (e.g., rate limits, AI failures).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PromptExecutionErrorRecorder {

    private final PromptExecutionRepository promptExecutionRepository;

    /**
     * Save failed execution in a new transaction (REQUIRES_NEW).
     *
     * <p>
     * This method runs in a separate transaction that commits independently of the
     * caller's transaction. Even if the parent transaction rolls back, the error record
     * will be persisted for debugging and monitoring.
     * @param execution The execution to save (may be detached)
     * @param errorMessage Error message to record
     * @param rawResponse Optional raw response from AI provider
     * @return The saved execution entity
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PromptExecution recordFailedExecution(PromptExecution execution, String errorMessage, String rawResponse) {
        try {
            // Update failure info directly on the execution object
            // Don't use findById() as PromptExecution doesn't have workspaceId
            // (it uses WorkspaceAwareRepositoryImpl globally but isn't a multi-tenant
            // entity)
            if (rawResponse != null) {
                execution.markFailed(errorMessage, rawResponse);
            }
            else {
                execution.markFailed(errorMessage);
            }

            // Save directly - JPA merge will handle both new and existing entities
            PromptExecution saved = promptExecutionRepository.save(execution);
            log.info("✅ Recorded failed execution in separate transaction: {}", saved.getId());
            return saved;
        }
        catch (Exception e) {
            // If save still fails, log the error but don't propagate
            // (don't let tracking failure break the business flow)
            log.error("❌ Failed to record execution failure in separate transaction: {}", e.getMessage(), e);
            return execution;
        }
    }

}
