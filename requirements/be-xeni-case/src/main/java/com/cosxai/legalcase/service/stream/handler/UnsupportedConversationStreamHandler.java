package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.stream.ConversationStreamHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.Map;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_ERROR;
import static com.cosxai.legalcase.service.stream.SseEventUtils.createSseEvent;

@Component
@Order(100)
@Slf4j
public class UnsupportedConversationStreamHandler implements ConversationStreamHandler {

    @Override
    public boolean supports(String messageType) {
        return true;
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        String type = request != null && request.getType() != null ? request.getType().getValue() : null;
        log.warn("Unsupported conversation stream type {} for case {}", type, caseId);
        sink.next(createSseEvent(EVENT_ERROR,
                Map.of(EVENT_ERROR, "Unsupported conversation stream type: " + (type == null ? "unknown" : type))));
        sink.complete();
    }

}
