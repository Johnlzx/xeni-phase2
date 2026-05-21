package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.stream.ConversationStreamHandler;
import com.cosxai.legalcase.service.stream.confirmprocess.ConfirmProcessWorkflow;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.FluxSink;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(4)
@RequiredArgsConstructor
public class ConfirmProcessStreamHandler implements ConversationStreamHandler {

    private final ConfirmProcessWorkflow workflow;

    @Override
    public boolean supports(String messageType) {
        return ConversationMessageType.CONFIRM_AND_PROCESS.getValue().equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        workflow.handle(sink, caseId, request);
    }

}
