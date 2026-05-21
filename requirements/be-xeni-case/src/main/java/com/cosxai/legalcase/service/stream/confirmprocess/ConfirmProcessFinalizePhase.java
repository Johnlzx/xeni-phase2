package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.dto.preclassify.GroupConfirmation;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ConfirmProcessFinalizePhase {

    private final DocumentGroupService documentGroupService;

    private final ConversationStreamSupport support;

    public void finalizeCase(ConfirmProcessWorkflowContext ctx, List<GroupConfirmation> groupConfirmations) {
        // Confirm and process workflow is complete at this point.
        CaseDocumentationStatus finalStatus = CaseDocumentationStatus.DOCUMENTATION_COMPLETE;

        support.updateCaseStatus(ctx.getCaseId(), ctx.getCaseSnapshot().getWorkspaceId(), finalStatus);

        for (GroupConfirmation groupConfirmation : groupConfirmations) {
            documentGroupService.updateStatus(groupConfirmation.getGroupId(), DocumentGroup.GroupStatus.COMPLETED);
        }
    }

}
