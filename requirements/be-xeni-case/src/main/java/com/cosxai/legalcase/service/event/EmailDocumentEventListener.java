package com.cosxai.legalcase.service.event;

import com.cosxai.core.common.constant.MessageQueue;
import com.cosxai.core.common.events.EmailReceivedEvent;
import com.cosxai.core.common.events.StorageDocumentUploadedEvent;
import com.cosxai.core.common.queue.QueueInterface;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.listener.MessageListener;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Message queue listener for processing emails received via SendGrid webhook. Resolves
 * the target legal case from the email address and publishes a
 * {@link StorageDocumentUploadedEvent} so the existing PreClassify pipeline handles the
 * .eml document, producing DocumentGroups for user review.
 *
 * Listens to: email_received_queue (via Redisson RTopic) Published by: be-core-messaging
 * service
 *
 * Format: {workspace_domain}+{ref_no}@ginkgoo.ai (e.g.,
 * acme-law+CLIENT-2025-001@ginkgoo.ai)
 *
 * @author system
 * @date 2025-09-30
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EmailDocumentEventListener implements MessageListener<EmailReceivedEvent> {

    private final LegalCaseRepository legalCaseRepository;

    private final QueueInterface queueInterface;

    // Pattern for extracting workspace domain and ref_no from email
    // Format: {workspace_domain}+{ref_no}@ginkgoo.ai
    // Example: acme-law+CLIENT-2025-001@ginkgoo.ai
    private static final Pattern CASE_EMAIL_PATTERN = Pattern.compile("^([a-z0-9][a-z0-9-]*[a-z0-9])\\+([^@]+)@",
            Pattern.CASE_INSENSITIVE);

    /**
     * Register this listener with the message queue on application startup
     */
    @PostConstruct
    public void registerListener() {
        queueInterface.subscribe(MessageQueue.EMAIL_RECEIVED_QUEUE, this);
        log.info("EmailDocumentEventListener registered for queue: {}", MessageQueue.EMAIL_RECEIVED_QUEUE);
    }

    /**
     * Cleanup on application shutdown
     */
    @PreDestroy
    public void unregisterListener() {
        // Cleanup is handled by RedissonMQ.shutdown()
        log.info("EmailDocumentEventListener shutting down");
    }

    /**
     * Handle incoming EmailReceivedEvent messages from the RTopic This method is called
     * automatically when a message is published to the topic
     */
    @Override
    public void onMessage(CharSequence channel, EmailReceivedEvent event) {
        log.debug("Received EmailReceivedEvent from channel: {}, msgId: {}", channel, event.getMsgId());

        try {
            handleEmailReceived(event);
        }
        catch (Exception e) {
            log.error("Failed to process EmailReceivedEvent: msgId={}, emailId={}", event.getMsgId(),
                    event.getEmailInboxId(), e);
        }
    }

    /**
     * Handle EmailReceivedEvent: resolve the target case and publish a
     * StorageDocumentUploadedEvent so the existing PreClassify pipeline processes the
     * .eml document.
     */
    public void handleEmailReceived(EmailReceivedEvent event) {
        log.info("Processing EmailReceivedEvent: emailId={}, workspace={}, from={}", event.getEmailInboxId(),
                event.getWorkspaceId(), event.getFromEmail());

        // Extract case number from email address
        Optional<String> refNoOpt = extractRefNoFromEmail(event.getToEmail());

        if (refNoOpt.isEmpty()) {
            log.warn("Could not extract case reference from email address: {}", event.getToEmail());
            return;
        }

        String refNo = refNoOpt.get();
        String workspaceId = event.getWorkspaceId().toString();

        // Find case by workspace_id + ref_no
        Optional<LegalCase> caseOpt = legalCaseRepository.findByWorkspaceIdAndRefNo(workspaceId, refNo);

        if (caseOpt.isEmpty()) {
            log.warn("Case not found: workspaceId={}, refNo={}", workspaceId, refNo);
            return;
        }

        LegalCase legalCase = caseOpt.get();

        // Build and publish StorageDocumentUploadedEvent for the PreClassify pipeline
        var uploadEvent = StorageDocumentUploadedEvent.builder()
            .caseId(legalCase.getId())
            .workspaceId(workspaceId)
            .storageIds(List.of(event.getEmlFileId().toString()))
            .uploadedAt(LocalDateTime.now())
            .sourceService("be-core-messaging")
            .build();

        uploadEvent.setMsgId(UUID.randomUUID().toString());
        uploadEvent.setTimestamp(System.currentTimeMillis());

        queueInterface.send(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE, uploadEvent);

        log.info(
                "Published StorageDocumentUploadedEvent for email document: caseId={}, workspaceId={}, storageIds={}, refNo={}",
                legalCase.getId(), workspaceId, uploadEvent.getStorageIds(), refNo);
    }

    /**
     * Extract ref_no from email address Expected format:
     * {workspace_domain}+{ref_no}@ginkgoo.ai Example: acme-law+CLIENT-2025-001@ginkgoo.ai
     * → returns CLIENT-2025-001
     */
    private Optional<String> extractRefNoFromEmail(String emailAddress) {
        if (emailAddress == null || emailAddress.isBlank()) {
            return Optional.empty();
        }

        Matcher matcher = CASE_EMAIL_PATTERN.matcher(emailAddress);
        if (matcher.find()) {
            String refNo = matcher.group(2);
            if (refNo != null) {
                String trimmed = refNo.trim();
                if (!trimmed.isEmpty()) {
                    return Optional.of(trimmed);
                }
            }
        }

        log.warn("Email address does not match pattern {domain}+{ref_no}@domain: {}", emailAddress);
        return Optional.empty();
    }

}
