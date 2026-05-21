package com.cosxai.legalcase.service.event;

import com.cosxai.core.common.constant.MessageQueue;
import com.cosxai.core.common.events.EmailReceivedEvent;
import com.cosxai.core.common.events.StorageDocumentUploadedEvent;
import com.cosxai.core.common.queue.QueueInterface;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.listener.MessageListener;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for EmailDocumentEventListener Tests the listener-based message queue
 * processing for email documents and StorageDocumentUploadedEvent publishing
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("EmailDocumentEventListener Tests")
class EmailDocumentEventListenerTest {

    @Mock
    private LegalCaseRepository legalCaseRepository;

    @Mock
    private QueueInterface queueInterface;

    @InjectMocks
    private EmailDocumentEventListener emailDocumentEventListener;

    private static final String WORKSPACE_ID = "workspace-123";

    private static final String CASE_ID = "case-123";

    private static final String REF_NO = "CLIENT-2025-001";

    private static final String EML_FILE_ID = "eml-file-123";

    private LegalCase mockLegalCase;

    private EmailReceivedEvent mockEmailEvent;

    @BeforeEach
    void setUp() {
        mockLegalCase = createMockLegalCase();
        mockEmailEvent = createMockEmailEvent();
    }

    @Nested
    @DisplayName("Listener Registration Tests")
    class ListenerRegistrationTests {

        @Test
        @DisplayName("Should register listener on application startup")
        void registerListener_shouldSubscribeToQueue() {
            // When
            emailDocumentEventListener.registerListener();

            // Then
            ArgumentCaptor<MessageListener> listenerCaptor = ArgumentCaptor.forClass(MessageListener.class);
            verify(queueInterface).subscribe(eq(MessageQueue.EMAIL_RECEIVED_QUEUE), listenerCaptor.capture());

            assertThat(listenerCaptor.getValue()).isEqualTo(emailDocumentEventListener);
        }

        @Test
        @DisplayName("Should unregister listener on application shutdown")
        void unregisterListener_shouldLogShutdown() {
            assertThatCode(() -> emailDocumentEventListener.unregisterListener()).doesNotThrowAnyException();
        }

    }

    @Nested
    @DisplayName("Message Processing Tests")
    class MessageProcessingTests {

        @Test
        @DisplayName("Should process email and publish StorageDocumentUploadedEvent")
        void onMessage_shouldPublishStorageDocumentUploadedEvent() {
            // Given
            when(legalCaseRepository.findByWorkspaceIdAndRefNo(WORKSPACE_ID, REF_NO))
                .thenReturn(Optional.of(mockLegalCase));

            // When
            emailDocumentEventListener.onMessage("channel", mockEmailEvent);

            // Then
            verify(legalCaseRepository).findByWorkspaceIdAndRefNo(WORKSPACE_ID, REF_NO);

            ArgumentCaptor<StorageDocumentUploadedEvent> eventCaptor = ArgumentCaptor
                .forClass(StorageDocumentUploadedEvent.class);
            verify(queueInterface).send(eq(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE), eventCaptor.capture());

            StorageDocumentUploadedEvent publishedEvent = eventCaptor.getValue();
            assertThat(publishedEvent.getCaseId()).isEqualTo(CASE_ID);
            assertThat(publishedEvent.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
            assertThat(publishedEvent.getStorageIds()).containsExactly(EML_FILE_ID);
            assertThat(publishedEvent.getSourceService()).isEqualTo("be-core-messaging");
            assertThat(publishedEvent.getMsgId()).isNotNull();
        }

        @Test
        @DisplayName("Should handle exception in message processing")
        void onMessage_shouldHandleException() {
            // Given
            when(legalCaseRepository.findByWorkspaceIdAndRefNo(any(), any()))
                .thenThrow(new RuntimeException("Database error"));

            // When & Then - Should not propagate exception
            assertThatCode(() -> emailDocumentEventListener.onMessage("channel", mockEmailEvent))
                .doesNotThrowAnyException();

            verify(legalCaseRepository).findByWorkspaceIdAndRefNo(WORKSPACE_ID, REF_NO);
            verify(queueInterface, never()).send(eq(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE), any());
        }

        @Test
        @DisplayName("Should skip processing when case not found")
        void handleEmailReceived_shouldSkipWhenCaseNotFound() {
            // Given
            when(legalCaseRepository.findByWorkspaceIdAndRefNo(WORKSPACE_ID, REF_NO)).thenReturn(Optional.empty());

            // When
            emailDocumentEventListener.handleEmailReceived(mockEmailEvent);

            // Then
            verify(legalCaseRepository).findByWorkspaceIdAndRefNo(WORKSPACE_ID, REF_NO);
            verify(queueInterface, never()).send(eq(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE), any());
        }

        @Test
        @DisplayName("Should skip processing when refNo cannot be extracted")
        void handleEmailReceived_shouldSkipWhenRefNoInvalid() {
            // Given
            mockEmailEvent.setToEmail("invalid-email-format@example.com");

            // When
            emailDocumentEventListener.handleEmailReceived(mockEmailEvent);

            // Then
            verify(legalCaseRepository, never()).findByWorkspaceIdAndRefNo(any(), any());
            verify(queueInterface, never()).send(eq(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE), any());
        }

    }

    @Nested
    @DisplayName("Email Parsing Tests")
    class EmailParsingTests {

        @Test
        @DisplayName("Should extract refNo from valid email format - case 1")
        void extractRefNo_shouldExtractFromValidFormat_case1() {
            testEmailExtraction("workspace-domain+CLIENT-2025-001@ginkgoo.ai", "CLIENT-2025-001");
        }

        @Test
        @DisplayName("Should extract refNo from valid email format - case 2")
        void extractRefNo_shouldExtractFromValidFormat_case2() {
            testEmailExtraction("acme-law+CASE-123@ginkgoo.ai", "CASE-123");
        }

        @Test
        @DisplayName("Should extract refNo from valid email format - case 3")
        void extractRefNo_shouldExtractFromValidFormat_case3() {
            testEmailExtraction("test123+REF_456@msg.cosx.co", "REF_456");
        }

        @Test
        @DisplayName("Should extract refNo from valid email format - case 4")
        void extractRefNo_shouldExtractFromValidFormat_case4() {
            testEmailExtraction("ab+B@domain.com", "B");
        }

        @Test
        @DisplayName("Should return empty for invalid email format - no plus sign")
        void extractRefNo_shouldReturnEmptyForInvalidFormat_noPlusSign() {
            testEmailExtraction("no-plus-sign@ginkgoo.ai", null);
        }

        @Test
        @DisplayName("Should return empty for invalid email format - no ref")
        void extractRefNo_shouldReturnEmptyForInvalidFormat_noRef() {
            testEmailExtraction("workspace@ginkgoo.ai", null);
        }

        @Test
        @DisplayName("Should return empty for invalid email format - empty string")
        void extractRefNo_shouldReturnEmptyForInvalidFormat_emptyString() {
            testEmailExtraction("", null);
        }

        @Test
        @DisplayName("Should return empty for invalid email format - null")
        void extractRefNo_shouldReturnEmptyForInvalidFormat_null() {
            testEmailExtraction(null, null);
        }

        @Test
        @DisplayName("Should return empty for invalid email format - empty ref after plus")
        void extractRefNo_shouldReturnEmptyForInvalidFormat_emptyRefAfterPlus() {
            testEmailExtraction("workspace+@ginkgoo.ai", null);
        }

        @Test
        @DisplayName("Should return empty for invalid email format - whitespace only")
        void extractRefNo_shouldReturnEmptyForInvalidFormat_whitespaceOnly() {
            testEmailExtraction("workspace+   @ginkgoo.ai", null);
        }

        private void testEmailExtraction(String email, String expectedRefNo) {
            EmailReceivedEvent testEvent = EmailReceivedEvent.builder()
                .emailInboxId(UUID.randomUUID().toString())
                .workspaceId(WORKSPACE_ID)
                .emlFileId(EML_FILE_ID)
                .fromEmail("sender@example.com")
                .toEmail(email)
                .subject("Test Subject")
                .receivedAt(LocalDateTime.now())
                .sourceService("test-service")
                .build();

            if (expectedRefNo != null) {
                when(legalCaseRepository.findByWorkspaceIdAndRefNo(WORKSPACE_ID, expectedRefNo))
                    .thenReturn(Optional.of(mockLegalCase));
            }

            emailDocumentEventListener.handleEmailReceived(testEvent);

            if (expectedRefNo != null) {
                verify(legalCaseRepository, times(1)).findByWorkspaceIdAndRefNo(WORKSPACE_ID, expectedRefNo);
                verify(queueInterface).send(eq(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE),
                        any(StorageDocumentUploadedEvent.class));
            }
            else {
                verify(legalCaseRepository, never()).findByWorkspaceIdAndRefNo(any(), any());
                verify(queueInterface, never()).send(eq(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE), any());
            }
        }

    }

    @Nested
    @DisplayName("Event Publishing Tests")
    class EventPublishingTests {

        @Test
        @DisplayName("Should publish event with correct case and storage IDs")
        void handleEmailReceived_shouldPublishEventWithCorrectFields() {
            // Given
            when(legalCaseRepository.findByWorkspaceIdAndRefNo(WORKSPACE_ID, REF_NO))
                .thenReturn(Optional.of(mockLegalCase));

            // When
            emailDocumentEventListener.handleEmailReceived(mockEmailEvent);

            // Then
            ArgumentCaptor<StorageDocumentUploadedEvent> eventCaptor = ArgumentCaptor
                .forClass(StorageDocumentUploadedEvent.class);
            verify(queueInterface).send(eq(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE), eventCaptor.capture());

            StorageDocumentUploadedEvent event = eventCaptor.getValue();
            assertThat(event.getCaseId()).isEqualTo(CASE_ID);
            assertThat(event.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
            assertThat(event.getStorageIds()).hasSize(1).containsExactly(EML_FILE_ID);
            assertThat(event.getSourceService()).isEqualTo("be-core-messaging");
            assertThat(event.getUploadedAt()).isNotNull();
            assertThat(event.getTargetGroupId()).isNull();
            assertThat(event.isValid()).isTrue();
        }

        @Test
        @DisplayName("Should not publish event when case is not found")
        void handleEmailReceived_shouldNotPublishWhenCaseNotFound() {
            // Given
            when(legalCaseRepository.findByWorkspaceIdAndRefNo(WORKSPACE_ID, REF_NO)).thenReturn(Optional.empty());

            // When
            emailDocumentEventListener.handleEmailReceived(mockEmailEvent);

            // Then
            verify(queueInterface, never()).send(eq(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE), any());
        }

        @Test
        @DisplayName("Should not publish event when email address is invalid")
        void handleEmailReceived_shouldNotPublishWhenEmailInvalid() {
            // Given
            mockEmailEvent.setToEmail("no-plus-sign@ginkgoo.ai");

            // When
            emailDocumentEventListener.handleEmailReceived(mockEmailEvent);

            // Then
            verify(queueInterface, never()).send(eq(MessageQueue.STORAGE_DOCUMENT_UPLOADED_QUEUE), any());
        }

    }

    // Helper methods for creating test data

    private LegalCase createMockLegalCase() {
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);
        legalCase.setWorkspaceId(WORKSPACE_ID);
        legalCase.setRefNo(REF_NO);
        legalCase.setClientName("John Doe");
        legalCase.setVisaType(VisaType.VISITOR_VISA);
        return legalCase;
    }

    private EmailReceivedEvent createMockEmailEvent() {
        return EmailReceivedEvent.builder()
            .emailInboxId(UUID.randomUUID().toString())
            .workspaceId(WORKSPACE_ID)
            .emlFileId(EML_FILE_ID)
            .fromEmail("sender@example.com")
            .toEmail("workspace-domain+" + REF_NO + "@ginkgoo.ai")
            .subject("Test Subject")
            .receivedAt(LocalDateTime.now())
            .sourceService("test-service")
            .build();
    }

}
