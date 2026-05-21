package com.cosxai.legalcase.service.stream;

import com.cosxai.legalcase.dto.StreamConversationRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class ConversationStreamCoordinator {

    private final List<ConversationStreamHandler> handlers;

    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        String type = request != null && request.getType() != null ? request.getType().getValue() : "";
        log.debug("Routing stream request type={} for case={}", type, caseId);
        AnnotationAwareOrderComparator.sort(handlers);
        for (ConversationStreamHandler handler : handlers) {
            if (handler.supports(type)) {
                handler.handle(sink, caseId, request);
                return;
            }
        }
        throw new IllegalArgumentException("Unsupported conversation stream type: " + type);
    }

}
