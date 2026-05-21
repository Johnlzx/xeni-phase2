package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.MissingFieldOption;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.enums.ConversationType;
import com.cosxai.legalcase.enums.MessageType;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.EmailDraftService;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.service.stream.ConversationStreamHandler;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import com.cosxai.legalcase.util.MissingFieldsHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.cosxai.legalcase.dto.ConversationMessageType;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_ANALYSIS_START;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CONVERSATION_MESSAGE;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_ERROR;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_CONTENT;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_MESSAGE;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_STATUS;
import static com.cosxai.legalcase.service.stream.ConversationConstants.FIELD_THREAD_ID;
import static com.cosxai.legalcase.service.stream.ConversationConstants.STATUS_COMPLETED;
import static com.cosxai.legalcase.service.stream.SseEventUtils.createSseEvent;

@Component
@Order(15)
@RequiredArgsConstructor
@Slf4j
public class EmailDraftStreamHandler implements ConversationStreamHandler {

    private final CaseMessageFactory caseMessageFactory;

    private final EmailDraftService emailDraftService;

    private final ProgressManager progressManager;

    private final ProfileService profileService;

    private final CaseService caseService;

    private final ConversationStreamSupport support;

    @Override
    public boolean supports(String messageType) {
        return ConversationMessageType.EMAIL_DRAFT.getValue().equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        sink.next(createSseEvent(EVENT_ANALYSIS_START,
                Map.of(FIELD_MESSAGE, "Starting email draft processing...", "phase", "email_draft_analysis")));

        support.runAsync(() -> processEmailDraft(sink, caseId, request));
    }

    private void processEmailDraft(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        try {
            log.info("Creating new email draft for case: {}", caseId);
            handleNewEmailDraftCreation(sink, caseId, request.getMessage(), request.getFields());
        }
        catch (Exception e) {
            log.error("Error in email draft stream for case: {}", caseId, e);
            sink.next(createSseEvent(EVENT_ERROR, Map.of(EVENT_ERROR, "Email draft failed: " + e.getMessage())));
            sink.complete();
        }
    }

    private void handleNewEmailDraftCreation(FluxSink<String> sink, String caseId, String message,
            List<String> fields) {
        try {
            EmailDraftParametersResult emailDraftResult = buildEmailDraftParameters(caseId, fields);

            ConversationMessageDto userMessageDto = caseMessageFactory.buildUserCommandEmailDraft(caseId, null,
                    emailDraftResult.templateParameters());
            sink.next(progressManager.createSseEvent(EVENT_CONVERSATION_MESSAGE, userMessageDto));

            String threadId = UUID.randomUUID().toString();
            ConversationMessageDto assistantMessageDto = caseMessageFactory.buildAssistantResponseEmailDraft(caseId,
                    null, emailDraftResult.templateParameters());
            assistantMessageDto.setThreadId(threadId);
            String parentMessageId = assistantMessageDto.getId();
            sink.next(progressManager.createSseEvent(EVENT_CONVERSATION_MESSAGE, assistantMessageDto));

            emailDraftService.processEmailDraftMessageWithStreaming(caseId, threadId, parentMessageId, message, fields,
                    emailDraftResult.missingFields(), chunk -> sink.next(createSseEvent("email_content_chunk", Map
                        .of(FIELD_CONTENT, chunk, "parentMessageId", parentMessageId, FIELD_THREAD_ID, threadId))),
                    emailResult -> {
                        try {
                            log.info("New email draft created for case: {}, thread: {}", caseId, threadId);
                            sink.next(createSseEvent("email_draft_created", Map.of("parentMessageId", parentMessageId,
                                    FIELD_THREAD_ID, threadId, FIELD_STATUS, STATUS_COMPLETED)));
                            sink.complete();
                        }
                        catch (Exception e) {
                            log.error("Error completing new email draft for case: {}", caseId, e);
                            sink.next(createSseEvent(EVENT_ERROR,
                                    Map.of(EVENT_ERROR, "Failed to complete new email draft: " + e.getMessage())));
                            sink.complete();
                        }
                    });
        }
        catch (Exception e) {
            log.error("Error creating new email draft for case: {}", caseId, e);
            sink.next(createSseEvent(EVENT_ERROR,
                    Map.of(EVENT_ERROR, "New email draft creation failed: " + e.getMessage())));
            sink.complete();
        }
    }

    private EmailDraftParametersResult buildEmailDraftParameters(String caseId, List<String> fields) {
        Map<String, Object> parameters = new HashMap<>();
        List<MissingFieldOption> missingFields;

        try {
            LegalCase legalCase = caseService.findLegalCaseById(caseId);
            String clientName = legalCase.getClientName();
            parameters.put("client_name", clientName);

            missingFields = MissingFieldsHelper.getFilteredMissingFields(profileService, caseId, fields);
            String missingInformation = MissingFieldsHelper.buildMissingInformationText(missingFields);

            if (missingInformation.equals("Additional documentation and information as needed for your case")
                    && fields != null && !fields.isEmpty()) {
                log.debug("Using fallback formatting for fields: {}", fields);
                missingInformation = formatFieldsList(fields);
            }

            parameters.put("Missing_Information", missingInformation);
        }
        catch (Exception e) {
            log.warn("Could not build complete email draft parameters for case: {}", caseId, e);
            parameters.put("client_name", "Client");
            if (fields != null && !fields.isEmpty()) {
                parameters.put("Missing_Information", formatFieldsList(fields));
            }
            else {
                parameters.put("Missing_Information", "Additional documentation required");
            }
            missingFields = List.of();
        }

        return new EmailDraftParametersResult(parameters, missingFields);
    }

    private String formatFieldsList(List<String> fields) {
        if (fields == null || fields.isEmpty()) {
            return "Additional documentation and information as needed for your case";
        }

        StringBuilder formatted = new StringBuilder();
        for (String field : fields) {
            formatted.append("- ").append(field).append(System.lineSeparator()).append(System.lineSeparator());
        }
        return formatted.toString().trim();
    }

    private record EmailDraftParametersResult(Map<String, Object> templateParameters,
            List<MissingFieldOption> missingFields) {
    }

}
