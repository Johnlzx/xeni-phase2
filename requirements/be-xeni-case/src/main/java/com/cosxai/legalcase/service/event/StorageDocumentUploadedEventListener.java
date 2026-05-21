package com.cosxai.legalcase.service.event;

import com.cosxai.core.common.constant.MessageQueue;
import com.cosxai.core.common.events.StorageDocumentUploadedEvent;
import com.cosxai.core.common.queue.QueueInterface;
import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.stream.handler.PreClassifyStreamHandler;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.listener.MessageListener;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Message queue listener for processing storage document upload events. Triggers
 * pre-classification workflow when documents are uploaded with case context.
 *
 * Listens to: storage_document_uploaded_queue (via Redisson MQ) Published by:
 * be-core-storage service
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StorageDocumentUploadedEventListener implements MessageListener<StorageDocumentUploadedEvent> {

    private final QueueInterface queueInterface;

    private final LegalCaseRepository legalCaseRepository;

    private final PreClassifyStreamHandler preClassifyStreamHandler;

    /**
     * Register this listener with the message queue on application startup.
     */
    @PostConstruct
    public void registerListener() {
        queueInterface.subscribe(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE, this);
        log.info("StorageDocumentUploadedEventListener registered for queue: {}",
                MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE);
    }

    /**
     * Cleanup on application shutdown.
     */
    @PreDestroy
    public void unregisterListener() {
        log.info("StorageDocumentUploadedEventListener shutting down");
    }

    /**
     * Handle incoming StorageDocumentUploadedEvent messages from the queue. This method
     * is called automatically when a message is published to the topic.
     */
    @Override
    public void onMessage(CharSequence channel, StorageDocumentUploadedEvent event) {
        log.debug("Received StorageDocumentUploadedEvent from channel: {}, msgId: {}", channel, event.getMsgId());

        try {
            handleDocumentUploaded(event);
        }
        catch (Exception e) {
            log.error("Failed to process StorageDocumentUploadedEvent: msgId={}, caseId={}", event.getMsgId(),
                    event.getCaseId(), e);
        }
    }

    /**
     * Handle StorageDocumentUploadedEvent and trigger pre-classification workflow.
     */
    public void handleDocumentUploaded(StorageDocumentUploadedEvent event) {
        log.info("Processing StorageDocumentUploadedEvent: msgId={}, caseId={}, storageIds={}, targetGroupId={}",
                event.getMsgId(), event.getCaseId(), event.getStorageIds() != null ? event.getStorageIds().size() : 0,
                event.getTargetGroupId());

        // Validate event
        if (!event.isValid()) {
            log.warn("Invalid StorageDocumentUploadedEvent: caseId or storageIds missing, skipping");
            return;
        }

        String caseId = event.getCaseId();

        // Validate case exists
        if (!legalCaseRepository.existsById(caseId)) {
            log.warn("Case not found for upload event: caseId={}, skipping pre-classification", caseId);
            return;
        }

        // Set workspace context for multi-tenant entity persistence.
        // Event-driven paths (Redisson MQ) have no HTTP request / JWT, so
        // WorkspaceContextInterceptor never fires. We must populate the
        // ThreadLocal manually so that BaseMultiTenantEntity.@PrePersist
        // can resolve the workspace ID.
        if (event.getWorkspaceId() != null) {
            ContextUtils.set(ContextUtils.WORKSPACE_ID, event.getWorkspaceId());
        }

        // Build StreamConversationRequest for pre-classification
        StreamConversationRequest request = StreamConversationRequest.builder()
            .type(ConversationMessageType.PRE_CLASSIFY)
            .storageIds(event.getStorageIds())
            .targetGroupId(event.getTargetGroupId())
            .sourceService(event.getSourceService())
            .build();

        // Create a sink to capture and log the streaming output
        AtomicReference<FluxSink<String>> sinkRef = new AtomicReference<>();

        Flux<String> flux = Flux.create(sink -> {
            sinkRef.set(sink);
            try {
                preClassifyStreamHandler.handle(sink, caseId, request);
            }
            catch (Exception e) {
                log.error("Error during pre-classification for caseId={}: {}", caseId, e.getMessage(), e);
                sink.error(e);
            }
        });

        // Subscribe and log results (non-blocking)
        flux.subscribe(message -> log.debug("Pre-classification stream message for caseId={}: {}", caseId, message),
                error -> log.error("Pre-classification failed for caseId={}: {}", caseId, error.getMessage(), error),
                () -> log.info("Pre-classification completed for caseId={}, storageIds={}", caseId,
                        event.getStorageIds().size()));
    }

}
