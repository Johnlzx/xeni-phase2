package com.cosxai.legalcase.service.event;

import com.cosxai.core.common.constant.MessageQueue;
import com.cosxai.core.common.message.WorkspaceUpdatedMessage;
import com.cosxai.core.common.queue.QueueInterface;
import com.cosxai.legalcase.service.AdvisorContextSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.listener.MessageListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * Message queue listener for processing workspace update events and refreshing adviser
 * context (workspace name, address, regulatory details) into profile.profileData for all
 * affected cases in the workspace.
 *
 * Listens to: workspace_updated_queue (via Redisson RTopic) Published by:
 * be-core-workspace service
 *
 * @author system
 * @date 2025-10-31
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WorkspaceUpdatedListener implements MessageListener<WorkspaceUpdatedMessage> {

    private final QueueInterface queueInterface;

    private final AdvisorContextSyncService syncService;

    /**
     * Register this listener with the message queue on application startup
     */
    @PostConstruct
    public void registerListener() {
        queueInterface.subscribe(MessageQueue.WORKSPACE_UPDATED_QUEUE, this);
        log.info("WorkspaceUpdatedListener registered for queue: {}", MessageQueue.WORKSPACE_UPDATED_QUEUE);
    }

    /**
     * Cleanup on application shutdown
     */
    @PreDestroy
    public void unregisterListener() {
        // Cleanup is handled by RedissonMQ.shutdown()
        log.info("WorkspaceUpdatedListener shutting down");
    }

    /**
     * Handle incoming WorkspaceUpdatedMessage from the RTopic This method is called
     * automatically when a message is published to the topic
     */
    @Override
    public void onMessage(CharSequence channel, WorkspaceUpdatedMessage message) {
        log.debug("Received WorkspaceUpdatedMessage from channel: {}, workspaceId: {}", channel,
                message.getWorkspaceId());

        try {
            handleWorkspaceUpdated(message);
        }
        catch (Exception e) {
            log.error("Failed to process WorkspaceUpdatedMessage: workspaceId={}", message.getWorkspaceId(), e);
        }
    }

    /**
     * Handle WorkspaceUpdatedMessage and sync adviser context for all cases in the
     * workspace
     */
    @Transactional
    public void handleWorkspaceUpdated(WorkspaceUpdatedMessage message) {
        log.info("Processing WorkspaceUpdatedMessage: workspaceId={}", message.getWorkspaceId());

        try {
            syncService.syncForWorkspace(message.getWorkspaceId());
            log.info("Successfully synced adviser context for workspace: workspaceId={}", message.getWorkspaceId());
        }
        catch (Exception e) {
            log.error("Failed to sync adviser context for workspace {}: {}", message.getWorkspaceId(), e.getMessage(),
                    e);
            throw e; // Re-throw to ensure proper error handling
        }
    }

}