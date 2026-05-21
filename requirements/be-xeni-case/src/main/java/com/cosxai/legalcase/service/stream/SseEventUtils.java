package com.cosxai.legalcase.service.stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.HashMap;
import java.util.Map;

import static com.cosxai.legalcase.service.stream.ConversationConstants.*;

/**
 * Utility class for SSE event creation and error handling
 */
@Slf4j
@Component
public class SseEventUtils {

    private static ObjectMapper objectMapper;

    @Autowired
    public void setObjectMapper(ObjectMapper objectMapper) {
        SseEventUtils.objectMapper = objectMapper;
    }

    /**
     * Create SSE event in proper format
     */
    public static String createSseEvent(String eventName, Object data) {
        try {
            String jsonData = objectMapper.writeValueAsString(data);
            return String.format("event: %s%ndata: %s%n%n", eventName, jsonData);
        }
        catch (Exception e) {
            log.error("Error creating SSE event", e);
            return String.format("event: %s%ndata: {\"error\": \"Failed to serialize data\"}%n%n", EVENT_ERROR);
        }
    }

    /**
     * Send error event and complete sink
     */
    public static void sendErrorAndComplete(FluxSink<String> sink, String errorMessage) {
        Map<String, Object> errorData = new HashMap<>();
        errorData.put(FIELD_ERROR, errorMessage != null ? errorMessage : "Unexpected error");
        sink.next(createSseEvent(EVENT_ERROR, errorData));
        sink.complete();
    }

    /**
     * Send error event with additional context and complete sink
     */
    public static void sendErrorAndComplete(FluxSink<String> sink, String errorMessage, String context,
            String contextValue) {
        Map<String, Object> errorData = new HashMap<>();
        errorData.put(FIELD_ERROR, errorMessage != null ? errorMessage : "Unexpected error");
        if (context != null) {
            errorData.put(context, contextValue);
        }
        sink.next(createSseEvent(EVENT_ERROR, errorData));
        sink.complete();
    }

    /**
     * Create stream connected event
     */
    public static Map<String, Object> createStreamConnectedEvent(String caseId, String type) {
        return Map.of(FIELD_CASE_ID, caseId, "type", type, FIELD_TIMESTAMP, System.currentTimeMillis());
    }

    /**
     * Create auto-fill progress event
     */
    public static Map<String, Object> createAutoFillProgressEvent(String messageId, int progress, String phase) {
        return Map.of(FIELD_MESSAGE_ID, messageId, FIELD_PROGRESS, progress, "phase", phase);
    }

    /**
     * Create auto-fill completed event
     */
    public static Map<String, Object> createAutoFillCompletedEvent(String messageId, String workflowId) {
        return Map.of(FIELD_MESSAGE_ID, messageId, FIELD_WORKFLOW_ID, workflowId, FIELD_STATUS, STATUS_COMPLETED);
    }

}
