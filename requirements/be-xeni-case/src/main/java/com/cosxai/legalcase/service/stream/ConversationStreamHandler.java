package com.cosxai.legalcase.service.stream;

import com.cosxai.legalcase.dto.StreamConversationRequest;
import reactor.core.publisher.FluxSink;

public interface ConversationStreamHandler {

    boolean supports(String messageType);

    void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request);

}
