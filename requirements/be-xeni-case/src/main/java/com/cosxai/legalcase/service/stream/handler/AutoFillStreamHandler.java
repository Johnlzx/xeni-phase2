package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.enums.ConversationType;
import com.cosxai.legalcase.enums.MessageType;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.stream.ConversationStreamHandler;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.Map;
import java.util.UUID;

import com.cosxai.legalcase.dto.ConversationMessageType;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CONVERSATION_MESSAGE;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_ERROR;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_WORKFLOW_ID;
import static com.cosxai.legalcase.service.stream.SseEventUtils.createSseEvent;

@Component
@Order(25)
@RequiredArgsConstructor
@Slf4j
public class AutoFillStreamHandler implements ConversationStreamHandler {

    private final CaseService caseService;

    private final ProgressManager progressManager;

    private final ConversationStreamSupport support;

    @Value("${app.conversation.show-user-msg:false}")
    private boolean showUserMsg;

    @Override
    public boolean supports(String messageType) {
        return ConversationMessageType.AUTO_FILL.getValue().equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        log.info("Starting stream auto-fill for case: {} with workflowId: {}", caseId, request.getWorkflowId());

        if (request.getWorkflowId() == null || request.getWorkflowId().trim().isEmpty()) {
            sink.next(createSseEvent(EVENT_ERROR,
                    Map.of(EVENT_ERROR, "Workflow ID is required for auto-fill processing")));
            sink.complete();
            return;
        }

        support.runAsync(() -> processAutoFill(sink, caseId, request));
    }

    private void processAutoFill(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        try {
            caseService.getLegalCase(caseId);

            if (showUserMsg) {
                ConversationMessageDto userMessageDto = ConversationMessageDto.builder()
                    .id(UUID.randomUUID().toString())
                    .eventId(UUID.randomUUID().toString())
                    .threadId(request.getThreadId())
                    .title("Auto-Fill Request")
                    .content(request.getMessage() != null ? request.getMessage() : "Start auto-fill")
                    .messageType(MessageType.USER.name())
                    .conversationType(ConversationType.AUTO_FILLING)
                    .icon("edit")
                    .status("completed")
                    .metadata(Map.of("workflowId", request.getWorkflowId(), "caseId", caseId))
                    .build();
                sink.next(progressManager.createSseEvent(EVENT_CONVERSATION_MESSAGE, userMessageDto));
            }

            ConversationMessageDto eventMessageDto = ConversationMessageDto.builder()
                .id(UUID.randomUUID().toString())
                .eventId(UUID.randomUUID().toString())
                .threadId(request.getThreadId())
                .title("Auto-Fill Started")
                .content("Auto-fill workflow initiated")
                .messageType(MessageType.ASSISTANT.name())
                .conversationType(ConversationType.AUTO_FILLING)
                .icon("sparkles")
                .status("completed")
                .metadata(Map.of("workflowId", request.getWorkflowId(), "caseId", caseId))
                .build();
            sink.next(progressManager.createSseEvent(EVENT_CONVERSATION_MESSAGE, eventMessageDto));

            log.info("Auto-fill workflow stream completed for case: {} with workflowId: {}", caseId,
                    request.getWorkflowId());
            sink.complete();
        }
        catch (Exception e) {
            log.error("Error in stream auto-fill for case: {}", caseId, e);
            sink.next(createSseEvent(EVENT_ERROR, Map.of(EVENT_ERROR, "Auto-fill processing failed: " + e.getMessage(),
                    FIELD_WORKFLOW_ID, request.getWorkflowId())));
            sink.complete();
        }
    }

}
