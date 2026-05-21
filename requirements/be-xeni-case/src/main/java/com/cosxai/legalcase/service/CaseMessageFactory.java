package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.enums.ConversationType;
import com.cosxai.legalcase.enums.MessageType;
import com.github.jknack.handlebars.Handlebars;
import com.github.jknack.handlebars.Template;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.cosxai.legalcase.service.stream.ConversationConstants.*;

/**
 * Factory for building standardized messages based on the System Message Library.
 * Contains all message templates from conversation-message file. Returns
 * ConversationMessageDto directly (no persistence).
 */
@Component
@Slf4j
public class CaseMessageFactory {

    private final Handlebars handlebars;

    public CaseMessageFactory() {
        this.handlebars = new Handlebars();
    }

    // USR-CMD-001: Case Creation
    public static final String USR_CMD_001_TEMPLATE = String.join(System.lineSeparator() + System.lineSeparator(),
            "The client's documentation is now on file. Proceed with a full analysis and establish a new case.",
            "Your initial brief should identify the visa route, verify document consistency, and flag any immediate points of concern against the prevailing Home Office requirements. Report back with your findings.");

    // USR-CMD-001: Case Creation
    public static final String USR_MSG_002_TEMPLATE = String.join(System.lineSeparator() + System.lineSeparator(),
            "Additional supporting documents for review. Please incorporate these new files into the existing analysis and reassess the case strength.");

    // SYS-RESP-001: Case Creation Confirmation & Document Manifest
    public static final String SYS_RESP_001_TEMPLATE = String.join(System.lineSeparator() + System.lineSeparator(),
            "My initial analysis of the submitted documentation is complete. The findings have been synthesized into a structured summary to facilitate your review and decision-making.",
            "", "**Top-Line Case Overview**", "Applicant: {{applicant_name}}",
            "Summary: My analysis has identified {{critical_issue_count}} critical issue(s) require your attention.");

    // USR-CMD-002: Summarize a Case
    public static final String USR_CMD_002_TEMPLATE = "I need a summary of the key findings for this application.";

    // SYS-RESP-002: Case Summary Response
    public static final String SYS_RESP_002_TEMPLATE = String.join(System.lineSeparator() + System.lineSeparator(),
            "A review of the application for {{clientName}} indicates that it is approximately {{completionPercentage}}% complete.",
            "", "{{#if issueCount}}",
            "Our system has identified {{issueCount}} issues that are preventing any further progress. Your immediate attention is required to address these items so the application process can continue. Please review the case file at your earliest convenience.",
            "{{/if}}");

    // USR-CMD-003: Draft an Email Requesting Information
    public static final String USR_CMD_003_TEMPLATE = String.join(System.lineSeparator(),
            "Draft an email to {{client_name}} asking for the following:", "", "{{Missing_Information}}");

    // SYS-RESP-003: Email Draft Response
    public static final String SYS_RESP_003_TEMPLATE = String.join(System.lineSeparator() + System.lineSeparator(),
            "Certainly. Based on the outstanding issues we've identified for {{clientName}}'s case, I have prepared a draft email to {{clientName}} for your review.");

    // USR-CMD-004: Resolve Conflict with New Evidence
    public static final String USR_CMD_004_TEMPLATE = "This file confirms the correct value. Please update the record accordingly and use this new file as the primary source.";

    // SYS-RESP-004: Conflict Resolution Response
    public static final String SYS_RESP_004_TEMPLATE = String.join(System.lineSeparator() + System.lineSeparator(),
            "Thank you. The document \"{{file_name}}\" and your instructions have been received and processed.", "",
            "My understanding is that you wish to use this new document to resolve the conflict regarding the {{conflicting_field}}.",
            "", "Please review the proposed change below:", "", "Current Conflicting Information:",
            "- From {{source_file_A}}: \"{{conflicting_value_A}}\"",
            "- From {{source_file_B}}: \"{{conflicting_value_B}}\"", "", "Proposed Update:",
            "- New Primary Source: \"{{file_name}}\"", "- New Official Value: \"{{new_official_value}}\"", "",
            "Do you authorise me to set \"{{new_official_value}}\" as the correct value for this field, using the newly uploaded document as the definitive evidence? This action will override the previous information.");

    // SYS-MSG-005: Batch Processing Started
    public static final String SYS_MSG_005_TEMPLATE = String.join(System.lineSeparator() + System.lineSeparator(),
            "**Analyzing your documents...**", "", "This can take 1-2 minutes");

    // SYS-MSG-006: Email Document Processed
    public static final String SYS_MSG_006_TEMPLATE = "I have successfully received and processed the email with the subject \"{{email_subject}}\". "
            + "The contents have been added to the case file for {{applicant_name}}. "
            + "I am now re-analyzing the case with this new information.";

    // USR-MSG-007: Pre-classify Documents Upload
    public static final String USR_MSG_007_TEMPLATE = "Additional supporting documents for review.";

    // SYS-MSG-007: Pre-classify Documents Complete
    public static final String SYS_MSG_007_TEMPLATE = "Your documentation has been consolidated and organized. Please review the updated set; the analysis workflow will commence once all files are finalized.";

    // USR-CMD-008: Confirm and Process
    public static final String USR_CMD_008_TEMPLATE = "Proceed with confirmed documents. Documents marked as Pending Review will be excluded from the AI analysis process.";

    /**
     * Build USR-CMD-001: Case Creation user command message
     */
    public ConversationMessageDto buildUserCommandCaseCreation(String caseId, String messageOverride) {
        return buildUserMessage("USR-CMD-001", "Create a New Case", "Case Creation Command",
                !ObjectUtils.isEmpty(messageOverride) ? messageOverride : USR_CMD_001_TEMPLATE);
    }

    /**
     * Build SYS-RESP-001: Case Creation system response message
     */
    public ConversationMessageDto buildAssistantResponseCaseCreation(String caseId, String messageOverride,
            Map<String, Object> variables) {
        String template = messageOverride != null ? messageOverride : SYS_RESP_001_TEMPLATE;
        return buildAssistantMessage("SYS-RESP-001", "Case Creation Confirmation & Document Manifest", "Case Created",
                template, variables);
    }

    /**
     * Build USR-MSG-002: Additional Documents user message
     */
    public ConversationMessageDto buildUserCommandAdditionalDocuments(String caseId, String messageOverride) {
        return buildUserMessage("USR-MSG-002", "Submit additional supporting documents for review",
                "Additional Documents", !ObjectUtils.isEmpty(messageOverride) ? messageOverride : USR_MSG_002_TEMPLATE);
    }

    /**
     * Build USR-CMD-002: Summarize a Case user command message
     */
    public ConversationMessageDto buildUserCommandCaseSummary(String caseId, String messageOverride) {
        return buildUserMessage("USR-CMD-002", "Generate a high-level summary of an existing case",
                "Request Case Summary", messageOverride != null ? messageOverride : USR_CMD_002_TEMPLATE);
    }

    /**
     * Build SYS-RESP-002: Case Summary system response message
     */
    public ConversationMessageDto buildAssistantResponseCaseSummary(String caseId, String messageOverride,
            Map<String, Object> variables) {
        String template = messageOverride != null ? messageOverride : SYS_RESP_002_TEMPLATE;
        return buildAssistantMessage("SYS-RESP-002", "Case Summary Response", "Case Summary", template, variables);
    }

    /**
     * Build USR-CMD-003: Draft Email Request user command message
     */
    public ConversationMessageDto buildUserCommandEmailDraft(String caseId, String messageOverride,
            Map<String, Object> variables) {
        String template = messageOverride != null ? messageOverride : USR_CMD_003_TEMPLATE;
        ConversationMessageDto message = buildUserMessage("USR-CMD-003",
                "Draft an email to {{client_name}} asking for the following:\n" + "{{Missing_Information}}",
                "Request Email Draft", template, variables);
        message.setConversationType(ConversationType.EMAIL);
        return message;
    }

    /**
     * Build SYS-RESP-003: Email Draft system response message
     */
    public ConversationMessageDto buildAssistantResponseEmailDraft(String caseId, String messageOverride,
            Map<String, Object> variables) {
        String template = messageOverride != null ? messageOverride : SYS_RESP_003_TEMPLATE;
        ConversationMessageDto message = buildAssistantMessage("SYS-RESP-003", "Email Draft Response",
                "Email Draft Ready", template, variables);
        message.setConversationType(ConversationType.EMAIL);
        return message;
    }

    /**
     * Build USR-CMD-004: Resolve Conflict user command message
     */
    public ConversationMessageDto buildUserCommandConflictResolution(String caseId, String messageOverride) {
        return buildUserMessage("USR-CMD-004", "Resolve conflicting information using a new authoritative document",
                "Resolve Data Conflict", messageOverride != null ? messageOverride : USR_CMD_004_TEMPLATE);
    }

    /**
     * Build SYS-RESP-004: Conflict Resolution system response message
     */
    public ConversationMessageDto buildAssistantResponseConflictResolution(String caseId, String messageOverride,
            Map<String, Object> variables) {
        String template = messageOverride != null ? messageOverride : SYS_RESP_004_TEMPLATE;
        return buildAssistantMessage("SYS-RESP-004", "Conflict Resolution Response", "Conflict Resolution", template,
                variables);
    }

    /**
     * Build SYS-MSG-005: Batch Processing Started system message
     */
    public ConversationMessageDto buildBatchProcessingStartedMessage(String caseId, String messageOverride,
            Map<String, Object> variables) {
        String template = messageOverride != null ? messageOverride : SYS_MSG_005_TEMPLATE;

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("eventType", "BATCH_PROCESSING_STARTED");
        if (variables != null) {
            metadata.putAll(variables);
        }
        metadata.put(FIELD_TIMESTAMP, java.time.Instant.now().toString());

        String processedContent = processTemplate(template, variables);

        return ConversationMessageDto.builder()
            .id(UUID.randomUUID().toString())
            .eventId(UUID.randomUUID().toString())
            .title("Batch Processing")
            .content(processedContent)
            .messageType(MessageType.ASSISTANT.name())
            .conversationType(ConversationType.PROCESSING)
            .icon(ICON_CLOCK)
            .status(STATUS_PROCESSING)
            .progress(0)
            .metadata(metadata)
            .build();
    }

    /**
     * Build SYS-MSG-006: Email Document Processed system message
     */
    public ConversationMessageDto buildEmailProcessedMessage(String caseId, String messageOverride,
            Map<String, Object> variables) {
        String template = messageOverride != null ? messageOverride : SYS_MSG_006_TEMPLATE;

        Map<String, Object> metadata = new HashMap<>();
        if (variables != null) {
            metadata.putAll(variables);
        }
        metadata.put("eventType", "EMAIL_PROCESSED");
        metadata.put(FIELD_TIMESTAMP, java.time.Instant.now().toString());

        String processedContent = processTemplate(template, variables);

        return ConversationMessageDto.builder()
            .id(UUID.randomUUID().toString())
            .eventId(UUID.randomUUID().toString())
            .title("Email Processed")
            .content(processedContent)
            .messageType(MessageType.ASSISTANT.name())
            .conversationType(ConversationType.SUMMARY)
            .icon("mail")
            .status(STATUS_COMPLETED)
            .metadata(metadata)
            .build();
    }

    /**
     * Build USR-MSG-007: Pre-classify Documents Upload user message
     */
    public ConversationMessageDto buildPreClassifyUserMessage(String caseId, String messageOverride,
            Map<String, Object> metadata) {
        String content = messageOverride != null ? messageOverride : USR_MSG_007_TEMPLATE;

        Map<String, Object> msgMetadata = new HashMap<>();
        msgMetadata.put("commandId", "USR-MSG-007");
        msgMetadata.put("commandIntent", "Submit documents for pre-classification review");
        msgMetadata.put(FIELD_TIMESTAMP, java.time.Instant.now().toString());
        if (metadata != null) {
            msgMetadata.putAll(metadata);
        }

        return ConversationMessageDto.builder()
            .id(UUID.randomUUID().toString())
            .eventId(UUID.randomUUID().toString())
            .threadId(UUID.randomUUID().toString())
            .title("Document Review")
            .content(content)
            .messageType(MessageType.USER.name())
            .conversationType(ConversationType.DOCUMENT_REVIEW)
            .icon(ICON_FILE_TEXT)
            .status(STATUS_COMPLETED)
            .metadata(msgMetadata)
            .build();
    }

    /**
     * Build SYS-MSG-007: Pre-classify Documents Complete assistant message
     */
    public ConversationMessageDto buildPreClassifyCompleteMessage(String caseId, String messageOverride,
            Map<String, Object> metadata) {
        String content = messageOverride != null ? messageOverride : SYS_MSG_007_TEMPLATE;

        Map<String, Object> msgMetadata = new HashMap<>();
        msgMetadata.put("eventType", "PRE_CLASSIFY_COMPLETE");
        msgMetadata.put(FIELD_TIMESTAMP, java.time.Instant.now().toString());
        if (metadata != null) {
            msgMetadata.putAll(metadata);
        }

        return ConversationMessageDto.builder()
            .id(UUID.randomUUID().toString())
            .eventId(UUID.randomUUID().toString())
            .title("Documents Organized")
            .content(content)
            .messageType(MessageType.ASSISTANT.name())
            .conversationType(ConversationType.DOCUMENT_REVIEW)
            .icon(ICON_SPARKLES)
            .status(STATUS_COMPLETED)
            .metadata(msgMetadata)
            .build();
    }

    /**
     * Build USR-CMD-008: Confirm and Process user command message
     */
    public ConversationMessageDto buildUserCommandConfirmAndProcess(String caseId, String messageOverride,
            Map<String, Object> metadata) {
        String content = !ObjectUtils.isEmpty(messageOverride) ? messageOverride : USR_CMD_008_TEMPLATE;

        Map<String, Object> msgMetadata = new HashMap<>();
        msgMetadata.put("commandId", "USR-CMD-008");
        msgMetadata.put("commandIntent", "Confirm document classifications and proceed with processing");
        msgMetadata.put(FIELD_TIMESTAMP, java.time.Instant.now().toString());
        if (metadata != null) {
            msgMetadata.putAll(metadata);
        }

        return ConversationMessageDto.builder()
            .id(UUID.randomUUID().toString())
            .eventId(UUID.randomUUID().toString())
            .threadId(UUID.randomUUID().toString())
            .title("Confirm and Process")
            .content(content)
            .messageType(MessageType.USER.name())
            .conversationType(ConversationType.SUMMARY)
            .icon(ICON_FILE_TEXT)
            .status(STATUS_COMPLETED)
            .metadata(msgMetadata)
            .build();
    }

    /**
     * Private helper method to build user messages
     */
    private ConversationMessageDto buildUserMessage(String commandId, String commandIntent, String title,
            String content) {
        return buildUserMessage(commandId, commandIntent, title, content, null);
    }

    /**
     * Private helper method to build user messages with variables
     */
    private ConversationMessageDto buildUserMessage(String commandId, String commandIntent, String title,
            String content, Map<String, Object> variables) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("commandId", commandId);
        metadata.put("commandIntent", commandIntent);

        if (variables != null) {
            metadata.putAll(variables);
        }

        String processedContent = variables != null ? processTemplate(content, variables) : content;

        return ConversationMessageDto.builder()
            .id(UUID.randomUUID().toString())
            .eventId(UUID.randomUUID().toString())
            .threadId(UUID.randomUUID().toString())
            .title(title)
            .content(processedContent)
            .messageType(MessageType.USER.name())
            .conversationType(ConversationType.SUMMARY)
            .icon(ICON_SPARKLES)
            .status(STATUS_COMPLETED)
            .metadata(metadata)
            .build();
    }

    /**
     * Private helper method to build assistant messages
     */
    private ConversationMessageDto buildAssistantMessage(String messageId, String messageName, String title,
            String content, Map<String, Object> variables) {
        Map<String, Object> metadata = new HashMap<>();
        if (variables != null) {
            metadata.putAll(variables);
        }

        String processedContent = variables != null ? processTemplate(content, variables) : content;

        return ConversationMessageDto.builder()
            .id(UUID.randomUUID().toString())
            .eventId(UUID.randomUUID().toString())
            .title(title)
            .content(processedContent)
            .messageType(MessageType.ASSISTANT.name())
            .conversationType(ConversationType.GENERAL)
            .icon(ICON_SPARKLES)
            .status(STATUS_COMPLETED)
            .metadata(metadata)
            .build();
    }

    /**
     * Process template with variables using Handlebars
     */
    public String processTemplate(String template, Map<String, Object> variables) {
        if (variables == null || variables.isEmpty()) {
            return template;
        }

        try {
            Template compiledTemplate = handlebars.compileInline(template);
            return compiledTemplate.apply(variables);
        }
        catch (IOException e) {
            log.error("Error processing template with Handlebars", e);
            return template;
        }
    }

}
