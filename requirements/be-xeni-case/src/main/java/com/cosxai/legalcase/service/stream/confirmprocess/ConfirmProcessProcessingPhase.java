package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.enums.ConversationType;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.GroupBatchProcessingService;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.cosxai.legalcase.service.CaseMessageFactory.SYS_RESP_002_TEMPLATE;
import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CONVERSATION_MESSAGE;

@Component
@RequiredArgsConstructor
@Slf4j
public class ConfirmProcessProcessingPhase {

    private final GroupBatchProcessingService groupBatchProcessingService;

    private final ProfileService profileService;

    private final CaseService caseService;

    private final ConversationStreamSupport support;

    private final CaseMessageFactory caseMessageFactory;

    private final ConfirmProcessConversationService confirmProcessConversationService;

    public void processGroups(ConfirmProcessWorkflowContext ctx, List<String> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return;
        }

        String caseId = ctx.getCaseId();
        String userMessage = ctx.getRequest() != null ? ctx.getRequest().getMessage() : null;

        // Emit conversation-specific processing started message
        ConversationMessageDto processingMessage = confirmProcessConversationService.emitProcessingStarted(ctx,
                groupIds, null);
        String messageId = processingMessage.getId();

        // Delegate core OCR + consolidation to shared service
        var batchContext = groupBatchProcessingService.processAndConsolidate(caseId, groupIds, ctx.getSink(),
                userMessage);

        // Emit conversation-specific profile summary
        ConversationMessageDto profileSummary = profileService.generateProfileSummaryResponse(caseId);

        LegalCase legalCase = caseService.findLegalCaseById(caseId);
        Map<String, Object> summaryVariables = new HashMap<>();
        summaryVariables.put("clientName", legalCase.getClientName());
        summaryVariables.put("caseStage", legalCase.getDocStatus().getDisplayName());
        summaryVariables.put("completionPercentage", profileService.calculateProfileCompletionPercentage(caseId));

        String updateSummaryMessage = caseMessageFactory.processTemplate(SYS_RESP_002_TEMPLATE, summaryVariables);

        profileSummary.setId(messageId);
        profileSummary.setContent(updateSummaryMessage);
        profileSummary.setConversationType(ConversationType.SUMMARY);
        support.emit(ctx.getSink(), EVENT_CONVERSATION_MESSAGE, profileSummary);

        log.info("Group processing completed for {} groups in case {}", groupIds.size(), caseId);
    }

}
