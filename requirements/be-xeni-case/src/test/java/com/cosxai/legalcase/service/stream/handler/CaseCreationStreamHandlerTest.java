package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.domain.CaseStatus;
import com.cosxai.legalcase.dto.CaseCreationCommandRequest;
import com.cosxai.legalcase.dto.CaseCreationCommandResult;
import com.cosxai.legalcase.dto.LegalCaseResponse;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.CaseCreationCommandService;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import com.cosxai.legalcase.service.stream.SseEventUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.FluxSink;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CaseCreationStreamHandlerTest {

    @Mock
    private CaseCreationCommandService caseCreationCommandService;

    @Mock
    private ProgressManager progressManager;

    @Mock
    private ConversationStreamSupport support;

    @Mock
    private FluxSink<String> sink;

    private CaseCreationStreamHandler handler;

    @BeforeEach
    void setUp() {
        SseEventUtils utils = new SseEventUtils();
        utils.setObjectMapper(new ObjectMapper());
        handler = new CaseCreationStreamHandler(caseCreationCommandService, progressManager, support);
    }

    @Nested
    @DisplayName("supports()")
    class Supports {

        @Test
        @DisplayName("should support case_creation type")
        void shouldSupportCaseCreationType() {
            // Given
            String messageType = "case_creation";

            // When
            boolean result = handler.supports(messageType);

            // Then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("should support case-insensitive matching")
        void shouldSupportCaseInsensitive() {
            // Given
            String messageType = "CASE_CREATION";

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
    @DisplayName("handle() - Validation")
    class Validation {

        @Test
        @DisplayName("should reject null case creation payload")
        void shouldRejectNullCaseCreationPayload() {
            // Given
            StreamConversationRequest request = StreamConversationRequest.builder().caseCreation(null).build();

            // When
            handler.handle(sink, "case-1", request);

            // Then
            verify(sink)
                .next(argThat(event -> event.contains("error") && event.contains("Case creation payload is required")));
            verify(sink).complete();
        }

    }

    @Nested
    @DisplayName("handle() - Happy Path")
    class HappyPath {

        @Test
        @DisplayName("should emit case_created event for new case")
        void shouldEmitCaseCreatedEventForNewCase() {
            // Given
            CaseCreationCommandRequest commandRequest = CaseCreationCommandRequest.builder()
                .createNewCase(true)
                .build();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .caseCreation(commandRequest)
                .build();
            String pathCaseId = "path-case-1";

            CaseCreationCommandResult commandResult = CaseCreationCommandResult.builder()
                .createdNewCase(true)
                .caseResponse(LegalCaseResponse.builder()
                    .id("case-1")
                    .title("Test Case")
                    .clientName("John")
                    .mainStatus(CaseStatus.READY_TO_FILL)
                    .build())
                .build();

            doAnswer(inv -> {
                inv.<Runnable>getArgument(0).run();
                return null;
            }).when(support).runAsync(any());
            when(caseCreationCommandService.handleCaseCreation(commandRequest, pathCaseId)).thenReturn(commandResult);

            // When
            handler.handle(sink, pathCaseId, request);

            // Then
            verify(sink).next(argThat(event -> event.contains("case_created") && event.contains("case-1")));
            verify(sink).complete();
        }

        @Test
        @DisplayName("should complete without event when not a new case")
        void shouldCompleteWithoutEventWhenNotNewCase() {
            // Given
            CaseCreationCommandRequest commandRequest = CaseCreationCommandRequest.builder()
                .createNewCase(false)
                .build();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .caseCreation(commandRequest)
                .build();
            String pathCaseId = "path-case-1";

            CaseCreationCommandResult commandResult = CaseCreationCommandResult.builder()
                .createdNewCase(false)
                .caseId("case-1")
                .build();

            doAnswer(inv -> {
                inv.<Runnable>getArgument(0).run();
                return null;
            }).when(support).runAsync(any());
            when(caseCreationCommandService.handleCaseCreation(commandRequest, pathCaseId)).thenReturn(commandResult);

            // When
            handler.handle(sink, pathCaseId, request);

            // Then
            verify(sink, never()).next(any());
            verify(sink).complete();
        }

        @Test
        @DisplayName("should complete without event when case response is null")
        void shouldCompleteWithoutEventWhenCaseResponseNull() {
            // Given
            CaseCreationCommandRequest commandRequest = CaseCreationCommandRequest.builder()
                .createNewCase(true)
                .build();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .caseCreation(commandRequest)
                .build();
            String pathCaseId = "path-case-1";

            CaseCreationCommandResult commandResult = CaseCreationCommandResult.builder()
                .createdNewCase(true)
                .caseResponse(null)
                .build();

            doAnswer(inv -> {
                inv.<Runnable>getArgument(0).run();
                return null;
            }).when(support).runAsync(any());
            when(caseCreationCommandService.handleCaseCreation(commandRequest, pathCaseId)).thenReturn(commandResult);

            // When
            handler.handle(sink, pathCaseId, request);

            // Then
            verify(sink, never()).next(any());
            verify(sink).complete();
        }

    }

    @Nested
    @DisplayName("handle() - Error Handling")
    class ErrorHandling {

        @Test
        @DisplayName("should emit error on exception")
        void shouldEmitErrorOnException() {
            // Given
            CaseCreationCommandRequest commandRequest = CaseCreationCommandRequest.builder()
                .createNewCase(true)
                .build();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .caseCreation(commandRequest)
                .build();
            String pathCaseId = "path-case-1";

            doAnswer(inv -> {
                inv.<Runnable>getArgument(0).run();
                return null;
            }).when(support).runAsync(any());
            when(caseCreationCommandService.handleCaseCreation(commandRequest, pathCaseId))
                .thenThrow(new RuntimeException("DB error"));

            // When
            handler.handle(sink, pathCaseId, request);

            // Then
            verify(sink).next(argThat(
                    event -> event.contains("error") && event.contains("Case creation processing failed: DB error")));
            verify(sink).complete();
        }

    }

}
