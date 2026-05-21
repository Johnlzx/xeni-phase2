package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.stream.ConversationStreamHandler;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyWorkflow;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.FluxSink;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(3)
@RequiredArgsConstructor
public class PreClassifyStreamHandler implements ConversationStreamHandler {

    private final PreClassifyWorkflow workflow;

    @Override
    public boolean supports(String messageType) {
        return ConversationMessageType.PRE_CLASSIFY.getValue().equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        workflow.handle(sink, caseId, request);
    }

}
