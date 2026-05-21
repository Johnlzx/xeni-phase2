package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.MissingFieldOption;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.EmailDraftService;
import com.cosxai.legalcase.service.ProfileService;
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
import reactor.core.publisher.FluxSink;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailDraftStreamHandlerTest {

    @Mock
    private CaseMessageFactory caseMessageFactory;

    @Mock
    private EmailDraftService emailDraftService;

    @Mock
    private ProgressManager progressManager;

    @Mock
    private ProfileService profileService;

    @Mock
    private CaseService caseService;

    @Mock
    private ConversationStreamSupport support;

    @Mock
    private FluxSink<String> sink;

    private EmailDraftStreamHandler handler;

    private static final String CASE_ID = "case-456";

    @BeforeEach
    void setUp() {
        // Initialize SseEventUtils static ObjectMapper for createSseEvent calls
        SseEventUtils utils = new SseEventUtils();
        utils.setObjectMapper(new ObjectMapper());

        handler = new EmailDraftStreamHandler(caseMessageFactory, emailDraftService, progressManager, profileService,
                caseService, support);
    }

    @Nested
    @DisplayName("Supports")
    class Supports {

        @Test
        @DisplayName("should support email_draft type")
        void shouldSupportEmailDraftType() {
            // Given
            String messageType = "email_draft";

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
    @DisplayName("Handle")
    class Handle {

        @Test
        @DisplayName("should emit analysis_start event")
        void shouldEmitAnalysisStartEvent() {
            // Given
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.EMAIL_DRAFT)
                .message("Draft email")
                .build();

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(sink).next(captor.capture());
            assertThat(captor.getValue()).contains("analysis_start");
        }

        @Test
        @DisplayName("should run async processing")
        void shouldRunAsyncProcessing() {
            // Given
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.EMAIL_DRAFT)
                .message("Draft email")
                .build();

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            verify(support).runAsync(any());
        }

    }

    @Nested
    @DisplayName("EmailDraftProcessing")
    class EmailDraftProcessing {

        @Test
        @DisplayName("should build parameters and emit messages")
        void shouldBuildParametersAndEmitMessages() {
            // Given
            mockRunAsyncSynchronous();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.EMAIL_DRAFT)
                .message("Please draft an email")
                .fields(List.of("field1", "field2"))
                .build();

            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getClientName()).thenReturn("Alice");
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);

            when(profileService.getMissingFieldsList(CASE_ID)).thenReturn(List.of());

            ConversationMessageDto userMessageDto = ConversationMessageDto.builder().id("usr-1").build();
            when(caseMessageFactory.buildUserCommandEmailDraft(eq(CASE_ID), any(), any())).thenReturn(userMessageDto);

            ConversationMessageDto assistantMessageDto = ConversationMessageDto.builder().id("asst-1").build();
            when(caseMessageFactory.buildAssistantResponseEmailDraft(eq(CASE_ID), any(), any()))
                .thenReturn(assistantMessageDto);

            when(progressManager.createSseEvent(anyString(), any())).thenReturn("formatted-event");

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            // 8-arg overload: caseId, threadId, parentMessageId, content, fields,
            // missingFields, chunkCallback, resultCallback
            verify(emailDraftService).processEmailDraftMessageWithStreaming(eq(CASE_ID), anyString(), anyString(),
                    eq("Please draft an email"), eq(List.of("field1", "field2")), any(List.class), any(), any());
            // analysis_start + user msg + assistant msg = at least 3 sink.next calls
            verify(sink, atLeast(3)).next(anyString());
        }

    }

    @Nested
    @DisplayName("ErrorHandling")
    class ErrorHandling {

        @Test
        @DisplayName("should emit error on exception in email draft creation")
        void shouldEmitErrorOnException() {
            // Given
            mockRunAsyncSynchronous();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.EMAIL_DRAFT)
                .message("Draft email")
                .build();

            // Make buildUserCommandEmailDraft throw to trigger the inner catch block
            // (buildEmailDraftParameters catches findLegalCaseById exceptions internally)
            when(caseMessageFactory.buildUserCommandEmailDraft(eq(CASE_ID), any(), any()))
                .thenThrow(new RuntimeException("Failed to build user message"));

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(sink, atLeast(2)).next(captor.capture());
            List<String> allValues = captor.getAllValues();
            // At least one event should contain an error message
            boolean hasError = allValues.stream()
                .filter(v -> v != null)
                .anyMatch(v -> v.contains("error") || v.contains("failed"));
            assertThat(hasError).isTrue();
            verify(sink).complete();
        }

    }

    @Nested
    @DisplayName("FormatFieldsList")
    class FormatFieldsList {

        @Test
        @DisplayName("should format fields as bullet points in fallback path")
        void shouldFormatFieldsAsBulletPoints() {
            // Given
            mockRunAsyncSynchronous();
            List<String> fields = List.of("Passport Number", "Date of Birth");
            StreamConversationRequest request = StreamConversationRequest.builder()
                .type(ConversationMessageType.EMAIL_DRAFT)
                .message("Draft email")
                .fields(fields)
                .build();

            // Set up for the fallback path: caseService throws so
            // buildEmailDraftParameters
            // catches
            // and uses formatFieldsList in the catch block
            when(caseService.findLegalCaseById(CASE_ID)).thenThrow(new RuntimeException("Simulated error"));

            ConversationMessageDto userMsg = ConversationMessageDto.builder().id("usr-1").build();
            when(caseMessageFactory.buildUserCommandEmailDraft(eq(CASE_ID), any(), any())).thenReturn(userMsg);

            ConversationMessageDto assistantMsg = ConversationMessageDto.builder().id("asst-1").build();
            when(caseMessageFactory.buildAssistantResponseEmailDraft(eq(CASE_ID), any(), any()))
                .thenReturn(assistantMsg);

            when(progressManager.createSseEvent(anyString(), any())).thenReturn("formatted-event");

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            // Verify that buildUserCommandEmailDraft was called with parameters
            // containing
            // the formatted fields
            ArgumentCaptor<Map<String, Object>> paramsCaptor = ArgumentCaptor.forClass(Map.class);
            verify(caseMessageFactory).buildUserCommandEmailDraft(eq(CASE_ID), any(), paramsCaptor.capture());
            Map<String, Object> capturedParams = paramsCaptor.getValue();
            assertThat(capturedParams).containsKey("Missing_Information");
            String missingInfo = (String) capturedParams.get("Missing_Information");
            assertThat(missingInfo).contains("- Passport Number");
            assertThat(missingInfo).contains("- Date of Birth");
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
