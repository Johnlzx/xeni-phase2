package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import com.cosxai.legalcase.service.stream.SseEventUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.FluxSink;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AutoFillStreamHandlerTest {

    @Mock
    private CaseService caseService;

    @Mock
    private ProgressManager progressManager;

    @Mock
    private ConversationStreamSupport support;

    @Mock
    private FluxSink<String> sink;

    private AutoFillStreamHandler handler;

    private static final String CASE_ID = "case-789";

    @BeforeEach
    void setUp() {
        // Initialize SseEventUtils static ObjectMapper for createSseEvent calls
        SseEventUtils utils = new SseEventUtils();
        utils.setObjectMapper(new ObjectMapper());

        handler = new AutoFillStreamHandler(caseService, progressManager, support);
        ReflectionTestUtils.setField(handler, "showUserMsg", false);
    }

    @Nested
    @DisplayName("Supports")
    class Supports {

        @Test
        @DisplayName("should support auto_fill type")
        void shouldSupportAutoFillType() {
            // Given
            String messageType = "auto_fill";

            // When
            boolean result = handler.supports(messageType);

            // Then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("should not support other types")
        void shouldNotSupportOtherTypes() {
            // Given
            String messageType = "file_processing";

            // When
            boolean result = handler.supports(messageType);

            // Then
            assertThat(result).isFalse();
        }

    }

    @Nested
    @DisplayName("Validation")
    class Validation {

        @Test
        @DisplayName("should reject null workflow ID")
        void shouldRejectNullWorkflowId() {
            // Given
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.AUTO_FILL)
                .workflowId(null)
                .build();

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(sink).next(captor.capture());
            assertThat(captor.getValue()).contains("Workflow ID is required");
            verify(sink).complete();
        }

        @Test
        @DisplayName("should reject empty workflow ID")
        void shouldRejectEmptyWorkflowId() {
            // Given
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.AUTO_FILL)
                .workflowId("  ")
                .build();

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(sink).next(captor.capture());
            assertThat(captor.getValue()).contains("Workflow ID is required");
            verify(sink).complete();
        }

    }

    @Nested
    @DisplayName("HappyPath")
    class HappyPath {

        @Test
        @DisplayName("should emit assistant message and complete")
        void shouldEmitAssistantMessageAndComplete() {
            // Given
            mockRunAsyncSynchronous();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.AUTO_FILL)
                .workflowId("wf1")
                .threadId("t1")
                .message("Start auto-fill")
                .build();

            when(progressManager.createSseEvent(anyString(), any())).thenReturn("assistant-event");

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            verify(sink).next("assistant-event");
            verify(sink).complete();
        }

        @Test
        @DisplayName("should emit user message when showUserMsg enabled")
        void shouldEmitUserMessageWhenShowUserMsgEnabled() {
            // Given
            ReflectionTestUtils.setField(handler, "showUserMsg", true);
            mockRunAsyncSynchronous();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.AUTO_FILL)
                .workflowId("wf1")
                .threadId("t1")
                .message("Start auto-fill")
                .build();

            when(progressManager.createSseEvent(anyString(), any())).thenReturn("event-data");

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            // user msg + assistant msg = 2 calls
            verify(sink, times(2)).next(anyString());
            verify(sink).complete();
        }

    }

    @Nested
    @DisplayName("ShowUserMsg")
    class ShowUserMsg {

        @Test
        @DisplayName("should skip user message when showUserMsg disabled")
        void shouldSkipUserMessageWhenShowUserMsgDisabled() {
            // Given
            ReflectionTestUtils.setField(handler, "showUserMsg", false);
            mockRunAsyncSynchronous();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.AUTO_FILL)
                .workflowId("wf1")
                .threadId("t1")
                .message("Start auto-fill")
                .build();

            when(progressManager.createSseEvent(anyString(), any())).thenReturn("assistant-event");

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            // Only 1 sink.next call (assistant message only)
            verify(sink, times(1)).next(anyString());
            verify(sink).complete();
        }

    }

    @Nested
    @DisplayName("ErrorHandling")
    class ErrorHandling {

        @Test
        @DisplayName("should emit error and complete on exception")
        void shouldEmitErrorAndCompleteOnException() {
            // Given
            mockRunAsyncSynchronous();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.AUTO_FILL)
                .workflowId("wf-error")
                .threadId("t1")
                .message("Start auto-fill")
                .build();

            when(caseService.getLegalCase(CASE_ID)).thenThrow(new RuntimeException("Case not found"));

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(sink).next(captor.capture());
            assertThat(captor.getValue()).contains("Auto-fill processing failed");
            assertThat(captor.getValue()).contains("wf-error");
            verify(sink).complete();
        }

    }

    // ===== Helper Methods =====

    private void mockRunAsyncSynchronous() {
        doAnswer(inv -> {
            inv.<Runnable>getArgument(0).run();
            return null;
        }).when(support).runAsync(any());
    }

}
