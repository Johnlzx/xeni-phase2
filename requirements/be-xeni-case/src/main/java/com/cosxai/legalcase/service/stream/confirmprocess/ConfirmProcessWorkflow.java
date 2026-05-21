package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.dto.preclassify.GroupConfirmation;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.FluxSink;

import org.springframework.stereotype.Component;

import java.util.List;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_ERROR;

@Component
@RequiredArgsConstructor
@Slf4j
public class ConfirmProcessWorkflow {

    private final ConfirmProcessInitPhase initPhase;

    private final ConfirmProcessConfirmationPhase confirmationPhase;

    private final ConfirmProcessProcessingPhase processingPhase;

    private final ConfirmProcessFinalizePhase finalizePhase;

    private final ConfirmProcessConversationService conversationService;

    private final ConversationStreamSupport support;

    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        log.info("Starting confirm and process stream for case: {}", caseId);
        support.runAsync(() -> runWorkflow(sink, caseId, request));
    }

    private void runWorkflow(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        ConfirmProcessWorkflowContext ctx = new ConfirmProcessWorkflowContext(sink, caseId, request);

        try {
            ConfirmProcessInitPhase.InitResult initResult = initPhase.initialize(caseId, request);
            ctx.setCaseSnapshot(initResult.caseSnapshot());
            ctx.setOriginalStatus(initResult.originalStatus());
            ctx.setStatusLocked(true);

            List<GroupConfirmation> groupConfirmations = initResult.groupConfirmations();
            if (groupConfirmations.isEmpty()) {
                sink.complete();
                return;
            }

            ctx.setGroupConfirmations(groupConfirmations);
            List<String> groupIds = groupConfirmations.stream().map(GroupConfirmation::getGroupId).toList();
            ctx.setGroupIds(groupIds);

            conversationService.emitUserConfirmationRequest(ctx, groupIds,
                    request != null ? request.getMessage() : null);

            ConfirmProcessConfirmationPhase.ConfirmationResult confirmationResult = confirmationPhase
                .confirmGroups(groupConfirmations);
            ctx.setGroupsToProcess(confirmationResult.groupsToProcess());

            if (ctx.getGroupsToProcess().isEmpty()) {
                log.info("No groups require processing (all are evidence-only) for case: {}", caseId);
            }
            else {
                processingPhase.processGroups(ctx, ctx.getGroupsToProcess());
            }

            finalizePhase.finalizeCase(ctx, groupConfirmations);
            ctx.setStatusFinalized(true);

            sink.complete();
        }
        catch (Exception e) {
            log.error("Confirm and process failed for case {}: {}", caseId, e.getMessage(), e);
            support.emitError(sink, EVENT_ERROR, "Processing failed: " + e.getMessage());
            sink.complete();
        }
        finally {
            restoreCaseStatusIfNeeded(ctx);
        }
    }

    private void restoreCaseStatusIfNeeded(ConfirmProcessWorkflowContext ctx) {
        if (!ctx.isStatusLocked() || ctx.isStatusFinalized() || ctx.getCaseSnapshot() == null) {
            return;
        }

        CaseDocumentationStatus statusToRestore = ctx.getOriginalStatus() != null ? ctx.getOriginalStatus()
                : CaseDocumentationStatus.DOCUMENTATION_COMPLETE;
        try {
            support.updateCaseStatus(ctx.getCaseId(), ctx.getCaseSnapshot().getWorkspaceId(), statusToRestore);
        }
        catch (Exception statusException) {
            log.error("Failed to restore case status for case: {}", ctx.getCaseId(), statusException);
        }
    }

}
