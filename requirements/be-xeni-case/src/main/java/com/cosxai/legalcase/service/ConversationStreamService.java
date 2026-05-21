package com.cosxai.legalcase.service;

import com.cosxai.core.common.constant.ContextsConstant;
import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.config.StreamTimeoutConfig;
import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.stream.ConversationStreamCoordinator;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_ERROR;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_HEARTBEAT;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_STREAM_CONNECTED;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_CASE_ID;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_ERROR;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_ERROR_TYPE;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_TIMESTAMP;
import static com.cosxai.legalcase.service.stream.ConversationConstants.MESSAGE_PROCESSING_TIMEOUT;
import static com.cosxai.legalcase.service.stream.ConversationConstants.ERROR_TYPE_TIMEOUT;
import static com.cosxai.legalcase.service.stream.ConversationConstants.ERROR_TYPE_SYSTEM;

import com.cosxai.legalcase.dto.ConversationMessageType;
import static com.cosxai.legalcase.service.stream.SseEventUtils.createSseEvent;
import static com.cosxai.legalcase.service.stream.SseEventUtils.createStreamConnectedEvent;
import static com.cosxai.legalcase.service.stream.SseEventUtils.sendErrorAndComplete;

@Service
@RequiredArgsConstructor
@Slf4j
public class ConversationStreamService {

    private final ConversationStreamCoordinator coordinator;

    private final ConversationStreamSupport support;

    private final StreamTimeoutConfig streamTimeoutConfig;

    /**
     * Heartbeat interval to keep SSE connection alive (prevents proxy/load balancer
     * timeouts)
     */
    private static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(30);

    public Flux<String> streamConversationResponse(String caseId, StreamConversationRequest request) {
        ConversationMessageType messageType = request != null ? request.getType() : null;
        boolean isFileProcessing = ConversationMessageType.FILE_PROCESSING == messageType;

        String workspaceId = ContextUtils.getWorkspaceId();
        String memberId = ContextUtils.get("member_id", String.class);

        // Get timeout for this specific message type
        Duration effectiveTimeout = streamTimeoutConfig.getTimeoutFor(messageType);
        log.debug("Stream timeout for case {} with type {}: {} seconds", caseId, messageType,
                effectiveTimeout.toSeconds());

        // Flag to stop heartbeat when main stream completes
        AtomicBoolean streamActive = new AtomicBoolean(true);

        // Main data stream
        Flux<String> mainStream = Flux
            .<String>create(sink -> handleStream(sink, caseId, request, workspaceId, memberId))
            .doOnComplete(() -> streamActive.set(false))
            .doOnError(_ -> streamActive.set(false))
            .doOnCancel(() -> streamActive.set(false));

        // Heartbeat stream - emits SSE comment to keep connection alive
        Flux<String> heartbeatStream = Flux.interval(HEARTBEAT_INTERVAL)
            .takeWhile(_ -> streamActive.get())
            .map(_ -> createSseEvent(EVENT_HEARTBEAT,
                    Map.of(FIELD_CASE_ID, caseId, FIELD_TIMESTAMP, System.currentTimeMillis())));

        return Flux.merge(mainStream, heartbeatStream)
            .doOnCancel(() -> log.debug("Client cancelled stream for case: {}", caseId))
            .doOnComplete(() -> log.debug("Stream completed for case: {}", caseId))
            .timeout(effectiveTimeout)
            .onErrorResume(throwable -> handleStreamError(caseId, workspaceId, memberId, isFileProcessing, throwable,
                    effectiveTimeout))
            // Bind tenant context to Reactor Context for the whole stream
            .contextWrite(com.cosxai.legalcase.context.ReactorTenantContext.with(workspaceId, memberId));
    }

    private void handleStream(FluxSink<String> sink, String caseId, StreamConversationRequest request,
            String workspaceId, String memberId) {
        withTenantContext(workspaceId, memberId, () -> {
            try {
                // Validate processing state - PRE_CLASSIFY can run concurrently with
                // other PRE_CLASSIFY (during CLASSIFYING),
                // but all operations are blocked during DOCUMENTATION_IN_PROGRESS
                ConversationMessageType messageType = request != null ? request.getType() : null;
                if (messageType == ConversationMessageType.PRE_CLASSIFY) {
                    support.validateCaseNotInDocumentProcessing(caseId);
                }
                else {
                    support.validateCaseNotInProcessing(caseId);
                }

                sink.next(createSseEvent(EVENT_STREAM_CONNECTED, createStreamConnectedEvent(caseId,
                        request != null && request.getType() != null ? request.getType().getValue() : "unknown")));
                coordinator.handle(sink, caseId, request);
            }
            catch (Exception e) {
                log.error("Error in stream conversation for case: {}", caseId, e);
                sendErrorAndComplete(sink, e.getMessage());
                sink.error(e);
            }
            return null;
        });
    }

    private <T> T withTenantContext(String workspaceId, String memberId, Supplier<T> action) {
        String prevWorkspaceId = ContextUtils.getWorkspaceId();
        String prevMemberId = ContextUtils.get("member_id", String.class);
        try {
            // Explicitly set (and later restore) ThreadLocal context. This prevents
            // leaking
            // tenant context across Reactor threads, especially in timeout/error
            // callbacks.
            ContextUtils.set(ContextsConstant.WORKSPACE_ID, workspaceId);
            ContextUtils.set("member_id", memberId);
            return action.get();
        }
        finally {
            ContextUtils.set(ContextsConstant.WORKSPACE_ID, prevWorkspaceId);
            ContextUtils.set("member_id", prevMemberId);
        }
    }

    private Flux<String> handleStreamError(String caseId, String workspaceId, String memberId, boolean isFileProcessing,
            Throwable throwable, Duration effectiveTimeout) {
        return withTenantContext(workspaceId, memberId, () -> {
            if (throwable instanceof TimeoutException) {
                log.warn("Stream timeout for case {} after {} seconds ({} minutes)", caseId,
                        effectiveTimeout.toSeconds(), effectiveTimeout.toMinutes());
                if (isFileProcessing) {
                    try {
                        support.updateCaseStatus(caseId, workspaceId, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
                    }
                    catch (Exception statusError) {
                        log.error("Failed to update case {} status after timeout", caseId, statusError);
                    }
                }
                return Flux.just(createSseEvent(EVENT_ERROR, Map.of(FIELD_CASE_ID, caseId, FIELD_ERROR,
                        MESSAGE_PROCESSING_TIMEOUT, FIELD_ERROR_TYPE, ERROR_TYPE_TIMEOUT)));
            }

            log.error("Stream error for case {}", caseId, throwable);
            String message = throwable.getMessage() != null ? throwable.getMessage() : "Unexpected stream error";
            return Flux.just(createSseEvent(EVENT_ERROR,
                    Map.of(FIELD_CASE_ID, caseId, FIELD_ERROR, message, FIELD_ERROR_TYPE, ERROR_TYPE_SYSTEM)));
        });
    }

}
