package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.dto.CaseCreationCommandRequest;
import com.cosxai.legalcase.dto.CaseCreationCommandResult;
import com.cosxai.legalcase.dto.LegalCaseResponse;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.CaseCreationCommandService;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import com.cosxai.legalcase.service.stream.ConversationStreamHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.Map;

import com.cosxai.legalcase.dto.ConversationMessageType;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CASE_CREATED;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_ERROR;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_CASE_ID;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_STATUS;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_TITLE;
import static com.cosxai.legalcase.service.stream.SseEventUtils.createSseEvent;

@Component
@Order(10)
@RequiredArgsConstructor
@Slf4j
public class CaseCreationStreamHandler implements ConversationStreamHandler {

    private final CaseCreationCommandService caseCreationCommandService;

    private final ProgressManager progressManager;

    private final ConversationStreamSupport support;

    @Override
    public boolean supports(String messageType) {
        return ConversationMessageType.CASE_CREATION.getValue().equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String pathCaseId, StreamConversationRequest request) {
        CaseCreationCommandRequest commandRequest = request.getCaseCreation();
        if (commandRequest == null) {
            sink.next(createSseEvent(EVENT_ERROR, Map.of(EVENT_ERROR, "Case creation payload is required")));
            sink.complete();
            return;
        }

        support.runAsync(() -> processCaseCreation(sink, pathCaseId, commandRequest));
    }

    private void processCaseCreation(FluxSink<String> sink, String pathCaseId,
            CaseCreationCommandRequest commandRequest) {
        try {
            CaseCreationCommandResult result = caseCreationCommandService.handleCaseCreation(commandRequest,
                    pathCaseId);

            if (result.isCreatedNewCase() && result.getCaseResponse() != null) {
                LegalCaseResponse caseResponse = result.getCaseResponse();
                sink.next(createSseEvent(EVENT_CASE_CREATED,
                        Map.of(FIELD_CASE_ID, caseResponse.getId(), FIELD_TITLE, caseResponse.getTitle(), "clientName",
                                caseResponse.getClientName(), FIELD_STATUS, caseResponse.getMainStatus())));
            }

            sink.complete();
        }
        catch (Exception e) {
            log.error("Error handling case creation stream for path case id {}", pathCaseId, e);
            sink.next(createSseEvent(EVENT_ERROR,
                    Map.of(EVENT_ERROR, "Case creation processing failed: " + e.getMessage())));
            sink.complete();
        }
    }

}
