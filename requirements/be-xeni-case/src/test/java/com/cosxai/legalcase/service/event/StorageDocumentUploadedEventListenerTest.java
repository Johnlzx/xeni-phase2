package com.cosxai.legalcase.service.event;

import com.cosxai.core.common.constant.MessageQueue;
import com.cosxai.core.common.events.StorageDocumentUploadedEvent;
import com.cosxai.core.common.queue.QueueInterface;
import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.stream.handler.PreClassifyStreamHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.FluxSink;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for StorageDocumentUploadedEventListener. Focuses on sourceService
 * propagation from event to StreamConversationRequest.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("StorageDocumentUploadedEventListener Tests")
class StorageDocumentUploadedEventListenerTest {

    @Mock
    private QueueInterface queueInterface;

    @Mock
    private LegalCaseRepository legalCaseRepository;

    @Mock
    private PreClassifyStreamHandler preClassifyStreamHandler;

    @InjectMocks
    private StorageDocumentUploadedEventListener listener;

    private static final String CASE_ID = "case-123";

    private static final List<String> STORAGE_IDS = List.of("storage-1", "storage-2");

    @Nested
    @DisplayName("Listener Registration")
    class ListenerRegistrationTests {

        @Test
        @DisplayName("should register with correct queue on init")
        void shouldRegisterWithCorrectQueue() {
            listener.registerListener();
            verify(queueInterface).subscribe(eq(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE), eq(listener));
        }

    }

    @Nested
    @DisplayName("Source Service Propagation")
    class SourceServicePropagationTests {

        @BeforeEach
        void setup() {
            when(legalCaseRepository.existsById(CASE_ID)).thenReturn(true);
        }

        @Test
        @DisplayName("should propagate sourceService from event to StreamConversationRequest")
        void shouldPropagateSourceService() {
            var event = buildEvent("be-core-messaging");

            listener.handleDocumentUploaded(event);

            ArgumentCaptor<StreamConversationRequest> requestCaptor = ArgumentCaptor
                .forClass(StreamConversationRequest.class);
            verify(preClassifyStreamHandler).handle(any(FluxSink.class), eq(CASE_ID), requestCaptor.capture());

            StreamConversationRequest request = requestCaptor.getValue();
            assertThat(request.getSourceService()).isEqualTo("be-core-messaging");
        }

        @Test
        @DisplayName("should propagate storage sourceService")
        void shouldPropagateStorageSourceService() {
            var event = buildEvent("be-core-storage");

            listener.handleDocumentUploaded(event);

            ArgumentCaptor<StreamConversationRequest> requestCaptor = ArgumentCaptor
                .forClass(StreamConversationRequest.class);
            verify(preClassifyStreamHandler).handle(any(FluxSink.class), eq(CASE_ID), requestCaptor.capture());

            StreamConversationRequest request = requestCaptor.getValue();
            assertThat(request.getSourceService()).isEqualTo("be-core-storage");
        }

        @Test
        @DisplayName("should propagate null sourceService when not set on event")
        void shouldPropagateNullSourceService() {
            var event = buildEvent(null);

            listener.handleDocumentUploaded(event);

            ArgumentCaptor<StreamConversationRequest> requestCaptor = ArgumentCaptor
                .forClass(StreamConversationRequest.class);
            verify(preClassifyStreamHandler).handle(any(FluxSink.class), eq(CASE_ID), requestCaptor.capture());

            StreamConversationRequest request = requestCaptor.getValue();
            assertThat(request.getSourceService()).isNull();
        }

        @Test
        @DisplayName("should set correct message type and storageIds alongside sourceService")
        void shouldBuildCompleteRequest() {
            var event = StorageDocumentUploadedEvent.builder()
                .caseId(CASE_ID)
                .storageIds(STORAGE_IDS)
                .targetGroupId("group-99")
                .sourceService("be-core-messaging")
                .build();
            event.setMsgId("msg-1");

            listener.handleDocumentUploaded(event);

            ArgumentCaptor<StreamConversationRequest> requestCaptor = ArgumentCaptor
                .forClass(StreamConversationRequest.class);
            verify(preClassifyStreamHandler).handle(any(FluxSink.class), eq(CASE_ID), requestCaptor.capture());

            StreamConversationRequest request = requestCaptor.getValue();
            assertThat(request.getType()).isEqualTo(ConversationMessageType.PRE_CLASSIFY);
            assertThat(request.getStorageIds()).isEqualTo(STORAGE_IDS);
            assertThat(request.getTargetGroupId()).isEqualTo("group-99");
            assertThat(request.getSourceService()).isEqualTo("be-core-messaging");
        }

    }

    @Nested
    @DisplayName("Event Validation")
    class EventValidationTests {

        @Test
        @DisplayName("should skip processing for invalid event")
        void shouldSkipInvalidEvent() {
            var event = StorageDocumentUploadedEvent.builder().build(); // no caseId or
                                                                        // storageIds
            event.setMsgId("msg-invalid");

            listener.handleDocumentUploaded(event);

            verify(preClassifyStreamHandler, never()).handle(any(), any(), any());
        }

        @Test
        @DisplayName("should skip processing when case not found")
        void shouldSkipWhenCaseNotFound() {
            when(legalCaseRepository.existsById("non-existent")).thenReturn(false);
            var event = StorageDocumentUploadedEvent.builder().caseId("non-existent").storageIds(STORAGE_IDS).build();
            event.setMsgId("msg-2");

            listener.handleDocumentUploaded(event);

            verify(preClassifyStreamHandler, never()).handle(any(), any(), any());
        }

    }

    @Nested
    @DisplayName("onMessage Exception Handling")
    class OnMessageTests {

        @Test
        @DisplayName("should not throw when onMessage handler fails")
        void shouldNotThrowOnHandlerError() {
            var event = StorageDocumentUploadedEvent.builder().build();
            event.setMsgId("msg-error");

            // Invalid event causes early return, no exception
            listener.onMessage("test-channel", event);

            verify(preClassifyStreamHandler, never()).handle(any(), any(), any());
        }

    }

    private StorageDocumentUploadedEvent buildEvent(String sourceService) {
        var event = StorageDocumentUploadedEvent.builder()
            .caseId(CASE_ID)
            .storageIds(STORAGE_IDS)
            .sourceService(sourceService)
            .build();
        event.setMsgId("msg-1");
        return event;
    }

}
