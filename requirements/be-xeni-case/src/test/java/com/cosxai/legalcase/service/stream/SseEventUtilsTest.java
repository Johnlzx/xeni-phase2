package com.cosxai.legalcase.service.stream;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.FluxSink;

import java.util.Map;

import static com.cosxai.legalcase.service.stream.ConversationConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SseEventUtils Tests")
class SseEventUtilsTest {

    @Mock
    private FluxSink<String> sink;

    private ObjectMapper originalMapper;

    @BeforeEach
    void setUp() {
        originalMapper = new ObjectMapper();
        SseEventUtils instance = new SseEventUtils();
        instance.setObjectMapper(originalMapper);
    }

    @Nested
    @DisplayName("Create SSE Event")
    class CreateSseEvent {

        @Test
        @DisplayName("Should format SSE event correctly")
        void shouldFormatSseEventCorrectly() {
            // Given
            Map<String, String> data = Map.of("key", "value");

            // When
            String result = SseEventUtils.createSseEvent("test_event", data);

            // Then
            assertThat(result).startsWith("event: test_event\n");
            assertThat(result).contains("data: ");
            assertThat(result).contains("\"key\":\"value\"");
        }

        @Test
        @DisplayName("Should handle complex data object")
        void shouldHandleComplexDataObject() {
            // Given
            Map<String, Object> data = Map.of("a", 1, "b", "text");

            // When
            String result = SseEventUtils.createSseEvent("complex_event", data);

            // Then
            assertThat(result).contains("\"a\":1");
            assertThat(result).contains("\"b\":\"text\"");
        }

        @Test
        @DisplayName("Should return error event on serialization failure")
        void shouldReturnErrorEventOnSerializationFailure() throws Exception {
            // Given
            ObjectMapper brokenMapper = mock(ObjectMapper.class);
            when(brokenMapper.writeValueAsString(any())).thenThrow(new JsonProcessingException("boom") {
            });
            SseEventUtils instance = new SseEventUtils();
            instance.setObjectMapper(brokenMapper);

            try {
                // When
                String result = SseEventUtils.createSseEvent("test_event", Map.of("key", "value"));

                // Then
                assertThat(result).contains("error");
                assertThat(result).contains("Failed to serialize data");
            }
            finally {
                // Restore original mapper
                instance.setObjectMapper(originalMapper);
            }
        }

    }

    @Nested
    @DisplayName("Send Error And Complete")
    class SendErrorAndComplete {

        @Test
        @DisplayName("Should send error event and complete sink")
        void shouldSendErrorEventAndComplete() {
            // Given / When
            SseEventUtils.sendErrorAndComplete(sink, "something went wrong");

            // Then
            verify(sink).next(argThat(event -> event.contains("error") && event.contains("something went wrong")));
            verify(sink).complete();
        }

        @Test
        @DisplayName("Should use fallback for null message")
        void shouldUseFallbackForNullMessage() {
            // Given / When
            SseEventUtils.sendErrorAndComplete(sink, null);

            // Then
            verify(sink).next(argThat(event -> event.contains("Unexpected error")));
            verify(sink).complete();
        }

        @Test
        @DisplayName("Should include context when provided")
        void shouldIncludeContextWhenProvided() {
            // Given / When
            SseEventUtils.sendErrorAndComplete(sink, "error msg", "caseId", "123");

            // Then
            verify(sink).next(argThat(event -> event.contains("caseId") && event.contains("123")));
            verify(sink).complete();
        }

    }

    @Nested
    @DisplayName("Event Factory Methods")
    class EventFactoryMethods {

        @Test
        @DisplayName("Should create stream connected event with caseId and type")
        void createStreamConnectedEvent_shouldContainCaseIdAndType() {
            // Given / When
            Map<String, Object> event = SseEventUtils.createStreamConnectedEvent("case-1", "file_processing");

            // Then
            assertThat(event).containsEntry(FIELD_CASE_ID, "case-1");
            assertThat(event).containsEntry("type", "file_processing");
            assertThat(event).containsKey(FIELD_TIMESTAMP);
        }

        @Test
        @DisplayName("Should create auto-fill progress event with progress data")
        void createAutoFillProgressEvent_shouldContainProgressData() {
            // Given / When
            Map<String, Object> event = SseEventUtils.createAutoFillProgressEvent("msg-1", 50, "filling_forms");

            // Then
            assertThat(event).containsEntry(FIELD_MESSAGE_ID, "msg-1");
            assertThat(event).containsEntry(FIELD_PROGRESS, 50);
            assertThat(event).containsEntry("phase", "filling_forms");
        }

        @Test
        @DisplayName("Should create auto-fill completed event with status completed")
        void createAutoFillCompletedEvent_shouldContainStatusCompleted() {
            // Given / When
            Map<String, Object> event = SseEventUtils.createAutoFillCompletedEvent("msg-1", "wf-123");

            // Then
            assertThat(event).containsEntry(FIELD_STATUS, STATUS_COMPLETED);
            assertThat(event).containsEntry(FIELD_WORKFLOW_ID, "wf-123");
            assertThat(event).containsEntry(FIELD_MESSAGE_ID, "msg-1");
        }

    }

}
