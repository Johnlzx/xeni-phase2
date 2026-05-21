package com.cosxai.legalcase.service;

import com.cosxai.core.common.constant.ContextsConstant;
import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.context.ReactorTenantContext;
import com.cosxai.legalcase.dto.CaseActivityDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.Map;

import static com.cosxai.legalcase.service.stream.ConversationConstants.*;
import static com.cosxai.legalcase.service.stream.SseEventUtils.createSseEvent;

/**
 * Service for streaming case activities via SSE. Provides real-time updates on case
 * activities including document processing progress.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CaseActivityStreamService {

    private final CaseActivityService activityService;

    private final ProcessingStatusStreamer processingStatusStreamer;

    @Value("${sse.activities.heartbeat-interval-seconds:30}")
    private int heartbeatIntervalSeconds;

    @Value("${sse.activities.timeout-minutes:60}")
    private int timeoutMinutes;

    /**
     * Stream case activities via SSE. Sends initial status snapshot on connect, then
     * registers for real-time updates. Auto-closes when no group is in processing (*ING)
     * state.
     * @param caseId The case ID
     * @return Flux of SSE events
     */
    public Flux<String> streamCaseActivities(String caseId) {
        log.debug("Connecting to activity stream for case: {}", caseId);

        String workspaceId = ContextUtils.getWorkspaceId();
        String memberId = ContextUtils.get("member_id", String.class);

        return Flux.<String>create(sink -> {
            try {
                // Restore context
                restoreContext(workspaceId, memberId);

                // 1. Send initial status snapshot
                CaseActivityDto.ProcessingStatus initialStatus = activityService.buildCurrentStatus(caseId);
                sink.next(createSseEvent(EVENT_ACTIVITIES_CONNECTED, initialStatus));

                log.debug("Sent initial status for case {}: stage={}, isProcessing={}, completeness={}%", caseId,
                        initialStatus.getCurrentStage(), initialStatus.isProcessing(), initialStatus.getCompleteness());

                // 2. Check if any processing is active - if not, complete immediately
                if (!initialStatus.isProcessing()) {
                    log.info("No active processing for case {}, closing SSE connection", caseId);
                    sink.complete();
                    return;
                }

                // 3. Register sink with ProcessingStatusStreamer for real-time updates
                processingStatusStreamer.registerSink(caseId, sink);

                // 4. Setup cancellation cleanup
                sink.onCancel(() -> {
                    log.debug("Activity stream cancelled for case: {}", caseId);
                    processingStatusStreamer.unregisterSink(caseId);
                });

                sink.onDispose(() -> {
                    log.debug("Activity stream disposed for case: {}", caseId);
                    processingStatusStreamer.unregisterSink(caseId);
                });

            }
            catch (Exception e) {
                log.error("Error connecting activity stream for case: {}", caseId, e);
                sink.next(createSseEvent(EVENT_ERROR, Map.of(FIELD_ERROR,
                        "Failed to connect activity stream: " + e.getMessage(), FIELD_CASE_ID, caseId)));
                sink.error(e);
            }
        })
            // Merge with heartbeat stream to keep connection alive
            .mergeWith(createHeartbeatStream(caseId))
            // Apply timeout
            .timeout(Duration.ofMinutes(timeoutMinutes))
            // Handle errors
            .onErrorResume(throwable -> handleStreamError(caseId, throwable))
            // Bind tenant context for Reactor schedulers
            .contextWrite(ReactorTenantContext.with(workspaceId, memberId))
            .doOnComplete(() -> log.debug("Activity stream completed for case: {}", caseId))
            .doOnCancel(() -> log.debug("Activity stream cancelled for case: {}", caseId));
    }

    /**
     * Create heartbeat stream to keep SSE connection alive.
     */
    private Flux<String> createHeartbeatStream(String caseId) {
        return Flux.interval(Duration.ofSeconds(heartbeatIntervalSeconds))
            .map(_ -> createSseEvent(EVENT_HEARTBEAT,
                    Map.of(FIELD_CASE_ID, caseId, FIELD_TIMESTAMP, System.currentTimeMillis())));
    }

    /**
     * Handle stream errors, including timeout.
     */
    private Flux<String> handleStreamError(String caseId, Throwable throwable) {
        if (throwable instanceof java.util.concurrent.TimeoutException) {
            log.info("Activity stream timeout for case {} after {} minutes", caseId, timeoutMinutes);
            return Flux.just(createSseEvent(EVENT_ERROR, Map.of(FIELD_CASE_ID, caseId, FIELD_ERROR, "Stream timeout",
                    FIELD_ERROR_TYPE, ERROR_TYPE_TIMEOUT)));
        }

        log.error("Activity stream error for case {}", caseId, throwable);
        String errorMessage = throwable.getMessage() != null ? throwable.getMessage() : "Unexpected stream error";
        return Flux.just(createSseEvent(EVENT_ERROR,
                Map.of(FIELD_CASE_ID, caseId, FIELD_ERROR, errorMessage, FIELD_ERROR_TYPE, ERROR_TYPE_SYSTEM)));
    }

    /**
     * Restore tenant context on Reactor scheduler threads.
     */
    private void restoreContext(String workspaceId, String memberId) {
        if (workspaceId != null) {
            ContextUtils.set(ContextsConstant.WORKSPACE_ID, workspaceId);
        }
        if (memberId != null) {
            ContextUtils.set("member_id", memberId);
        }
    }

}
