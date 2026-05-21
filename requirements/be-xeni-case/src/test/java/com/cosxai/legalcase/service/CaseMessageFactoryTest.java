package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.enums.ConversationType;
import com.cosxai.legalcase.enums.MessageType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.UUID;

import static com.cosxai.legalcase.service.CaseMessageFactory.*;
import static com.cosxai.legalcase.service.stream.ConversationConstants.*;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
@DisplayName("CaseMessageFactory Tests")
class CaseMessageFactoryTest {

    private CaseMessageFactory factory;

    private static final String CASE_ID = "test-case-id";

    @BeforeEach
    void setUp() {
        factory = new CaseMessageFactory();
    }

    @Nested
    @DisplayName("Template Processing")
    class TemplateProcessing {

        @Test
        @DisplayName("Should substitute variables in template")
        void processTemplate_shouldSubstituteVariables() {
            // Given
            String template = "Hello {{name}}";
            Map<String, Object> variables = Map.of("name", "John");

            // When
            String result = factory.processTemplate(template, variables);

            // Then
            assertThat(result).isEqualTo("Hello John");
        }

        @Test
        @DisplayName("Should return raw template when variables are null")
        void processTemplate_shouldReturnRawTemplateWhenNoVariables() {
            // Given
            String template = "Hello {{name}}";

            // When
            String result = factory.processTemplate(template, null);

            // Then
            assertThat(result).isEqualTo(template);
        }

        @Test
        @DisplayName("Should return raw template when variables map is empty")
        void processTemplate_shouldReturnRawTemplateWhenEmptyVariables() {
            // Given
            String template = "Hello {{name}}";

            // When
            String result = factory.processTemplate(template, Map.of());

            // Then
            assertThat(result).isEqualTo(template);
        }

        @Test
        @DisplayName("Should handle multiple variables in template")
        void processTemplate_shouldHandleMultipleVariables() {
            // Given
            String template = "{{a}} and {{b}}";
            Map<String, Object> variables = Map.of("a", "first", "b", "second");

            // When
            String result = factory.processTemplate(template, variables);

            // Then
            assertThat(result).isEqualTo("first and second");
        }

    }

    @Nested
    @DisplayName("User Messages")
    class UserMessages {

        @Test
        @DisplayName("Should return user message for case creation command")
        void buildUserCommandCaseCreation_shouldReturnUserMessage() {
            // Given / When
            ConversationMessageDto message = factory.buildUserCommandCaseCreation(CASE_ID, null);

            // Then
            assertThat(message.getId()).isNotNull();
            assertThat(message.getEventId()).isNotNull();
            assertThat(message.getMessageType()).isEqualTo(MessageType.USER.name());
            assertThat(message.getConversationType()).isEqualTo(ConversationType.SUMMARY);
            assertThat(message.getTitle()).isEqualTo("Case Creation Command");
            assertThat(message.getContent()).isEqualTo(USR_CMD_001_TEMPLATE);
            assertThat(message.getMetadata()).containsEntry("commandId", "USR-CMD-001");
        }

        @Test
        @DisplayName("Should use message override for case creation command")
        void buildUserCommandCaseCreation_shouldUseMessageOverride() {
            // Given
            String override = "custom msg";

            // When
            ConversationMessageDto message = factory.buildUserCommandCaseCreation(CASE_ID, override);

            // Then
            assertThat(message.getContent()).isEqualTo("custom msg");
        }

        @Test
        @DisplayName("Should return correct message for additional documents")
        void buildUserCommandAdditionalDocuments_shouldReturnCorrectMessage() {
            // Given / When
            ConversationMessageDto message = factory.buildUserCommandAdditionalDocuments(CASE_ID, null);

            // Then
            assertThat(message.getTitle()).isEqualTo("Additional Documents");
            assertThat(message.getContent()).isEqualTo(USR_MSG_002_TEMPLATE);
        }

        @Test
        @DisplayName("Should return correct message for case summary command")
        void buildUserCommandCaseSummary_shouldReturnCorrectMessage() {
            // Given / When
            ConversationMessageDto message = factory.buildUserCommandCaseSummary(CASE_ID, null);

            // Then
            assertThat(message.getTitle()).isEqualTo("Request Case Summary");
        }

        @Test
        @DisplayName("Should set email conversation type for email draft command")
        void buildUserCommandEmailDraft_shouldSetEmailConversationType() {
            // Given / When
            ConversationMessageDto message = factory.buildUserCommandEmailDraft(CASE_ID, null, null);

            // Then
            assertThat(message.getConversationType()).isEqualTo(ConversationType.EMAIL);
        }

        @Test
        @DisplayName("Should return correct message for conflict resolution command")
        void buildUserCommandConflictResolution_shouldReturnCorrectMessage() {
            // Given / When
            ConversationMessageDto message = factory.buildUserCommandConflictResolution(CASE_ID, null);

            // Then
            assertThat(message.getTitle()).isEqualTo("Resolve Data Conflict");
        }

    }

    @Nested
    @DisplayName("Assistant Messages")
    class AssistantMessages {

        @Test
        @DisplayName("Should return assistant message for case creation response")
        void buildAssistantResponseCaseCreation_shouldReturnAssistantMessage() {
            // Given
            Map<String, Object> variables = Map.of("applicant_name", "Jane", "critical_issue_count", 2);

            // When
            ConversationMessageDto message = factory.buildAssistantResponseCaseCreation(CASE_ID, null, variables);

            // Then
            assertThat(message.getMessageType()).isEqualTo(MessageType.ASSISTANT.name());
            assertThat(message.getContent()).contains("Jane");
            assertThat(message.getContent()).contains("2");
        }

        @Test
        @DisplayName("Should substitute variables in case summary response")
        void buildAssistantResponseCaseSummary_shouldSubstituteVariables() {
            // Given
            Map<String, Object> variables = Map.of("clientName", "John", "completionPercentage", 80);

            // When
            ConversationMessageDto message = factory.buildAssistantResponseCaseSummary(CASE_ID, null, variables);

            // Then
            assertThat(message.getContent()).contains("John");
            assertThat(message.getContent()).contains("80");
        }

        @Test
        @DisplayName("Should set email conversation type for email draft response")
        void buildAssistantResponseEmailDraft_shouldSetEmailConversationType() {
            // Given / When
            ConversationMessageDto message = factory.buildAssistantResponseEmailDraft(CASE_ID, null, null);

            // Then
            assertThat(message.getConversationType()).isEqualTo(ConversationType.EMAIL);
        }

        @Test
        @DisplayName("Should use message override for case creation response")
        void buildAssistantResponseCaseCreation_shouldUseMessageOverride() {
            // Given
            String override = "custom assistant response";

            // When
            ConversationMessageDto message = factory.buildAssistantResponseCaseCreation(CASE_ID, override, null);

            // Then
            assertThat(message.getContent()).isEqualTo("custom assistant response");
        }

    }

    @Nested
    @DisplayName("Special Messages")
    class SpecialMessages {

        @Test
        @DisplayName("Should return processing message for batch processing started")
        void buildBatchProcessingStartedMessage_shouldReturnProcessingMessage() {
            // Given / When
            ConversationMessageDto message = factory.buildBatchProcessingStartedMessage(CASE_ID, null, null);

            // Then
            assertThat(message.getMessageType()).isEqualTo(MessageType.ASSISTANT.name());
            assertThat(message.getConversationType()).isEqualTo(ConversationType.PROCESSING);
            assertThat(message.getIcon()).isEqualTo(ICON_CLOCK);
            assertThat(message.getStatus()).isEqualTo(STATUS_PROCESSING);
            assertThat(message.getProgress()).isEqualTo(0);
            assertThat(message.getMetadata()).containsEntry("eventType", "BATCH_PROCESSING_STARTED");
            assertThat(message.getMetadata()).containsKey("timestamp");
        }

        @Test
        @DisplayName("Should return completed message for email processed")
        void buildEmailProcessedMessage_shouldReturnCompletedMessage() {
            // Given / When
            ConversationMessageDto message = factory.buildEmailProcessedMessage(CASE_ID, null, null);

            // Then
            assertThat(message.getStatus()).isEqualTo(STATUS_COMPLETED);
            assertThat(message.getIcon()).isEqualTo("mail");
            assertThat(message.getConversationType()).isEqualTo(ConversationType.SUMMARY);
            assertThat(message.getMetadata()).containsEntry("eventType", "EMAIL_PROCESSED");
        }

        @Test
        @DisplayName("Should return user message for pre-classify upload")
        void buildPreClassifyUserMessage_shouldReturnUserMessage() {
            // Given / When
            ConversationMessageDto message = factory.buildPreClassifyUserMessage(CASE_ID, null, null);

            // Then
            assertThat(message.getMessageType()).isEqualTo(MessageType.USER.name());
            assertThat(message.getConversationType()).isEqualTo(ConversationType.DOCUMENT_REVIEW);
            assertThat(message.getIcon()).isEqualTo(ICON_FILE_TEXT);
            assertThat(message.getMetadata()).containsEntry("commandId", "USR-MSG-007");
        }

        @Test
        @DisplayName("Should return assistant message for pre-classify complete")
        void buildPreClassifyCompleteMessage_shouldReturnAssistantMessage() {
            // Given / When
            ConversationMessageDto message = factory.buildPreClassifyCompleteMessage(CASE_ID, null, null);

            // Then
            assertThat(message.getMessageType()).isEqualTo(MessageType.ASSISTANT.name());
            assertThat(message.getConversationType()).isEqualTo(ConversationType.DOCUMENT_REVIEW);
            assertThat(message.getIcon()).isEqualTo(ICON_SPARKLES);
            assertThat(message.getMetadata()).containsEntry("eventType", "PRE_CLASSIFY_COMPLETE");
        }

        @Test
        @DisplayName("Should return user message for confirm and process command")
        void buildUserCommandConfirmAndProcess_shouldReturnUserMessage() {
            // Given / When
            ConversationMessageDto message = factory.buildUserCommandConfirmAndProcess(CASE_ID, null, null);

            // Then
            assertThat(message.getMessageType()).isEqualTo(MessageType.USER.name());
            assertThat(message.getConversationType()).isEqualTo(ConversationType.SUMMARY);
            assertThat(message.getMetadata()).containsEntry("commandId", "USR-CMD-008");
        }

        @Test
        @DisplayName("All messages should have non-null ids parseable as UUID")
        void allMessages_shouldHaveNonNullIds() {
            // Given / When
            ConversationMessageDto caseCreation = factory.buildUserCommandCaseCreation(CASE_ID, null);
            ConversationMessageDto additionalDocs = factory.buildUserCommandAdditionalDocuments(CASE_ID, null);
            ConversationMessageDto caseSummary = factory.buildUserCommandCaseSummary(CASE_ID, null);
            ConversationMessageDto batchProcessing = factory.buildBatchProcessingStartedMessage(CASE_ID, null, null);
            ConversationMessageDto emailProcessed = factory.buildEmailProcessedMessage(CASE_ID, null, null);
            ConversationMessageDto preClassifyUser = factory.buildPreClassifyUserMessage(CASE_ID, null, null);
            ConversationMessageDto preClassifyComplete = factory.buildPreClassifyCompleteMessage(CASE_ID, null, null);
            ConversationMessageDto confirmProcess = factory.buildUserCommandConfirmAndProcess(CASE_ID, null, null);

            // Then
            for (ConversationMessageDto msg : new ConversationMessageDto[] { caseCreation, additionalDocs, caseSummary,
                    batchProcessing, emailProcessed, preClassifyUser, preClassifyComplete, confirmProcess }) {
                assertThat(msg.getId()).isNotNull();
                assertThat(msg.getEventId()).isNotNull();
                UUID.fromString(msg.getId());
                UUID.fromString(msg.getEventId());
            }
        }

    }

}
