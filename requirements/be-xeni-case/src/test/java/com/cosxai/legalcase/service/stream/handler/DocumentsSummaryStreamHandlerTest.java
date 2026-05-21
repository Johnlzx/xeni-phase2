package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.service.stream.SseEventUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.FluxSink;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentsSummaryStreamHandlerTest {

    @Mock
    private ProfileService profileService;

    @Mock
    private ProgressManager progressManager;

    @Mock
    private FluxSink<String> sink;

    @Captor
    private ArgumentCaptor<String> eventNameCaptor;

    @Captor
    private ArgumentCaptor<Object> eventDataCaptor;

    private DocumentsSummaryStreamHandler handler;

    @BeforeEach
    void setUp() {
        SseEventUtils utils = new SseEventUtils();
        utils.setObjectMapper(new ObjectMapper());
        handler = new DocumentsSummaryStreamHandler(profileService, progressManager);
    }

    @Nested
    @DisplayName("supports()")
    class Supports {

        @Test
        @DisplayName("should support documents_summary type")
        void shouldSupportDocumentsSummaryType() {
            // Given
            String messageType = "documents_summary";

            // When
            boolean result = handler.supports(messageType);

            // Then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("should not support other types")
        void shouldNotSupportOtherTypes() {
            // Given
            String messageType = "email_draft";

            // When
            boolean result = handler.supports(messageType);

            // Then
            assertThat(result).isFalse();
        }

    }

    @Nested
    @DisplayName("handle()")
    class Handle {

        @Test
        @DisplayName("should emit analysis start, user message and profile summary")
        void shouldEmitAnalysisStartUserMessageAndProfileSummary() {
            // Given
            String caseId = "case-1";
            StreamConversationRequest request = StreamConversationRequest.builder()
                .message("Show me summary")
                .threadId("t1")
                .build();

            ConversationMessageDto profileSummary = ConversationMessageDto.builder()
                .id("old-id")
                .content("summary")
                .build();
            when(profileService.generateProfileSummaryResponse(caseId)).thenReturn(profileSummary);
            when(progressManager.createSseEvent(anyString(), any())).thenReturn("formatted");

            // When
            handler.handle(sink, caseId, request);

            // Then
            verify(sink, times(3)).next(any(String.class));

            ArgumentCaptor<String> sinkCaptor = ArgumentCaptor.forClass(String.class);
            verify(sink, times(3)).next(sinkCaptor.capture());
            assertThat(sinkCaptor.getAllValues().get(0)).contains("analysis_start");
            verify(sink).complete();
        }

        @Test
        @DisplayName("should use request message when provided")
        void shouldUseRequestMessageWhenProvided() {
            // Given
            String caseId = "case-1";
            StreamConversationRequest request = StreamConversationRequest.builder()
                .message("My question")
                .threadId("t1")
                .build();

            ConversationMessageDto profileSummary = ConversationMessageDto.builder()
                .id("old-id")
                .content("summary")
                .build();
            when(profileService.generateProfileSummaryResponse(caseId)).thenReturn(profileSummary);
            when(progressManager.createSseEvent(anyString(), any())).thenReturn("formatted");

            // When
            handler.handle(sink, caseId, request);

            // Then
            verify(progressManager, atLeastOnce()).createSseEvent(eventNameCaptor.capture(), eventDataCaptor.capture());

            Object firstConversationData = eventDataCaptor.getAllValues().get(0);
            assertThat(firstConversationData).isInstanceOf(ConversationMessageDto.class);
            ConversationMessageDto userMessage = (ConversationMessageDto) firstConversationData;
            assertThat(userMessage.getContent()).isEqualTo("My question");
        }

        @Test
        @DisplayName("should use default message when request message is null")
        void shouldUseDefaultMessageWhenRequestMessageNull() {
            // Given
            String caseId = "case-1";
            StreamConversationRequest request = StreamConversationRequest.builder()
                .message(null)
                .threadId("t1")
                .build();

            ConversationMessageDto profileSummary = ConversationMessageDto.builder()
                .id("old-id")
                .content("summary")
                .build();
            when(profileService.generateProfileSummaryResponse(caseId)).thenReturn(profileSummary);
            when(progressManager.createSseEvent(anyString(), any())).thenReturn("formatted");

            // When
            handler.handle(sink, caseId, request);

            // Then
            verify(progressManager, atLeastOnce()).createSseEvent(eventNameCaptor.capture(), eventDataCaptor.capture());

            Object firstConversationData = eventDataCaptor.getAllValues().get(0);
            assertThat(firstConversationData).isInstanceOf(ConversationMessageDto.class);
            ConversationMessageDto userMessage = (ConversationMessageDto) firstConversationData;
            assertThat(userMessage.getContent()).isEqualTo("Request documents summary");
        }

        @Test
        @DisplayName("should set new id on profile summary")
        void shouldSetNewIdOnProfileSummary() {
            // Given
            String caseId = "case-1";
            StreamConversationRequest request = StreamConversationRequest.builder()
                .message("Show summary")
                .threadId("t1")
                .build();

            ConversationMessageDto profileSummary = ConversationMessageDto.builder()
                .id("original-id")
                .content("summary content")
                .build();
            when(profileService.generateProfileSummaryResponse(caseId)).thenReturn(profileSummary);
            when(progressManager.createSseEvent(anyString(), any())).thenReturn("formatted");

            // When
            handler.handle(sink, caseId, request);

            // Then
            verify(progressManager, atLeastOnce()).createSseEvent(eventNameCaptor.capture(), eventDataCaptor.capture());

            // The second call to progressManager.createSseEvent is for the profile
            // summary
            ConversationMessageDto summaryDto = (ConversationMessageDto) eventDataCaptor.getAllValues().get(1);
            assertThat(summaryDto.getId()).isNotEqualTo("original-id");
            assertThat(summaryDto.getId()).isNotNull();
        }

    }

}
