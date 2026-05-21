package com.cosxai.legalcase.service.event;

import com.cosxai.core.common.constant.MessageQueue;
import com.cosxai.core.common.message.WorkspaceMemberUpdatedMessage;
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
 * Message queue listener for processing workspace member update events and refreshing
 * adviser context into profile.profileData for affected cases.
 *
 * Listens to: workspace_member_updated_queue (via Redisson RTopic) Published by:
 * be-core-workspace service
 *
 * @author system
 * @date 2025-10-31
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WorkspaceMemberUpdatedEventListener implements MessageListener<WorkspaceMemberUpdatedMessage> {

    private final QueueInterface queueInterface;

    private final AdvisorContextSyncService syncService;

    /**
     * Register this listener with the message queue on application startup
     */
    @PostConstruct
    public void registerListener() {
        queueInterface.subscribe(MessageQueue.WORKSPACE_MEMBER_UPDATED_QUEUE, this);
        log.info("WorkspaceMemberUpdatedConsumer registered for queue: {}",
                MessageQueue.WORKSPACE_MEMBER_UPDATED_QUEUE);
    }

    /**
     * Cleanup on application shutdown
     */
    @PreDestroy
    public void unregisterListener() {
        // Cleanup is handled by RedissonMQ.shutdown()
        log.info("WorkspaceMemberUpdatedConsumer shutting down");
    }

    /**
     * Handle incoming WorkspaceMemberUpdatedMessage from the RTopic This method is called
     * automatically when a message is published to the topic
     */
    @Override
    public void onMessage(CharSequence channel, WorkspaceMemberUpdatedMessage message) {
        log.debug("Received WorkspaceMemberUpdatedMessage from channel: {}, workspaceId: {}, memberId: {}", channel,
                message.getWorkspaceId(), message.getMemberId());

        try {
            handleMemberUpdated(message);
        }
        catch (Exception e) {
            log.error("Failed to process WorkspaceMemberUpdatedMessage: workspaceId={}, memberId={}",
                    message.getWorkspaceId(), message.getMemberId(), e);
        }
    }

    /**
     * Handle WorkspaceMemberUpdatedMessage and sync adviser context for affected cases
     */
    @Transactional
    public void handleMemberUpdated(WorkspaceMemberUpdatedMessage message) {
        log.info("Processing WorkspaceMemberUpdatedMessage: workspaceId={}, memberId={}", message.getWorkspaceId(),
                message.getMemberId());

        try {
            syncService.syncForMember(message.getWorkspaceId(), message.getMemberId());
            log.info("Successfully synced adviser context for member: workspaceId={}, memberId={}",
                    message.getWorkspaceId(), message.getMemberId());
        }
        catch (Exception e) {
            log.error("Failed to sync adviser context for member {} in workspace {}: {}", message.getMemberId(),
                    message.getWorkspaceId(), e.getMessage(), e);
            throw e; // Re-throw to ensure proper error handling
        }
    }

}
