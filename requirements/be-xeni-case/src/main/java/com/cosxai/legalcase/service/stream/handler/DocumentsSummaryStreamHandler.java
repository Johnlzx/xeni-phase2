package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.enums.ConversationType;
import com.cosxai.legalcase.enums.MessageType;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.service.stream.ConversationStreamHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import com.cosxai.legalcase.dto.ConversationMessageType;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_ANALYSIS_START;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CONVERSATION_MESSAGE;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_MESSAGE;
import static com.cosxai.legalcase.service.stream.SseEventUtils.createSseEvent;

@Component
@Order(20)
@RequiredArgsConstructor
@Slf4j
public class DocumentsSummaryStreamHandler implements ConversationStreamHandler {

    private final ProfileService profileService;

    private final ProgressManager progressManager;

    @Override
    public boolean supports(String messageType) {
        return ConversationMessageType.DOCUMENTS_SUMMARY.getValue().equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        sink.next(createSseEvent(EVENT_ANALYSIS_START,
                Map.of(FIELD_MESSAGE, "Generating documents summary...", "phase", "documents_summary_analysis")));

        ConversationMessageDto userMessageDto = ConversationMessageDto.builder()
            .id(UUID.randomUUID().toString())
            .eventId(UUID.randomUUID().toString())
            .threadId(request.getThreadId())
            .title("Documents Summary")
            .content(request.getMessage() != null ? request.getMessage() : "Request documents summary")
            .messageType(MessageType.USER.name())
            .conversationType(ConversationType.SUMMARY)
            .icon("file-text")
            .status("completed")
            .build();
        sink.next(progressManager.createSseEvent(EVENT_CONVERSATION_MESSAGE, userMessageDto));

        String messageId = UUID.randomUUID().toString();

        ConversationMessageDto profileSummary = profileService.generateProfileSummaryResponse(caseId);

        profileSummary.setId(messageId);
        sink.next(progressManager.createSseEvent(EVENT_CONVERSATION_MESSAGE, profileSummary));

        log.info("Documents summary completed for case: {}", caseId);
        sink.complete();
    }

}
