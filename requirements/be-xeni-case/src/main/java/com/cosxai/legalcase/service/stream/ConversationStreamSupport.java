package com.cosxai.legalcase.service.stream;

import com.cosxai.legalcase.service.stream.ConversationValidationUtils;
import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.CaseStatus;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.ProgressManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Component
@RequiredArgsConstructor
@Slf4j
public class ConversationStreamSupport {

    private final CaseService caseService;

    @Qualifier("virtualExecutor")
    private final Executor executor;

    private final ProgressManager progressManager;

    public void runAsync(Runnable task) {
        CompletableFuture.runAsync(task, executor);
    }

    public <T> CompletableFuture<T> supplyAsync(java.util.function.Supplier<T> supplier) {
        return CompletableFuture.supplyAsync(supplier, executor);
    }

    public Executor getExecutor() {
        return executor;
    }

    public void validateCaseNotInProcessing(String caseId) {
        ConversationValidationUtils.validateCaseNotInProcessing(caseId, caseService);
    }

    public void validateCaseNotInDocumentProcessing(String caseId) {
        ConversationValidationUtils.validateCaseNotInDocumentProcessing(caseId, caseService);
    }

    public void validateCaseStatusForProcessing(String caseId) {
        ConversationValidationUtils.validateCaseStatusForProcessing(caseId, caseService);
    }

    public void updateCaseStatus(String caseId, String workspaceId, CaseDocumentationStatus status) {
        try {
            // Prefer explicit workspace read to avoid relying on (possibly polluted)
            // ThreadLocal context.
            LegalCase legalCase = (workspaceId != null && !workspaceId.isBlank())
                    ? caseService.findLegalCaseByIdAndWorkspaceId(caseId, workspaceId)
                    : caseService.findLegalCaseById(caseId);
            CaseStatus caseStatus = legalCase.getStatus();

            // Skip docStatus update for cases in PRE_CREATED or PENDING_ACTIVATION status
            if (caseStatus == CaseStatus.PRE_CREATED || caseStatus == CaseStatus.PENDING_ACTIVATION) {
                log.debug("Skipping docStatus update for case {} in {} status", caseId, caseStatus);
                return;
            }

            caseService.updateCaseStatus(caseId, workspaceId, status);
            log.debug("Case {} status updated to {}", caseId, status);
        }
        catch (Exception e) {
            log.error("Error updating case status for case {}: {}", caseId, e.getMessage(), e);
            throw new RuntimeException("Failed to update case status", e);
        }
    }

    // ========== SSE Helper Methods ==========

    /**
     * Thread-safe emit to FluxSink.
     */
    public void emit(FluxSink<String> sink, String eventName, Object data) {
        synchronized (sink) {
            sink.next(progressManager.createSseEvent(eventName, data));
        }
    }

    /**
     * Emit error event with message.
     */
    public void emitError(FluxSink<String> sink, String eventName, String message) {
        Map<String, Object> data = new HashMap<>();
        data.put("error", message);
        data.put("timestamp", System.currentTimeMillis());
        emit(sink, eventName, data);
    }

    /**
     * Emit progress event with current/total/percentage.
     */
    public void emitProgress(FluxSink<String> sink, String eventName, int current, int total) {
        Map<String, Object> data = new HashMap<>();
        data.put("current", current);
        data.put("total", total);
        data.put("percentage", total > 0 ? (current * 100) / total : 0);
        data.put("timestamp", System.currentTimeMillis());
        emit(sink, eventName, data);
    }

    /**
     * Emit started event with count and caseId.
     */
    public void emitStarted(FluxSink<String> sink, String eventName, int count, String caseId) {
        Map<String, Object> data = new HashMap<>();
        data.put("totalFiles", count);
        data.put("caseId", caseId);
        data.put("timestamp", System.currentTimeMillis());
        emit(sink, eventName, data);
    }

}
