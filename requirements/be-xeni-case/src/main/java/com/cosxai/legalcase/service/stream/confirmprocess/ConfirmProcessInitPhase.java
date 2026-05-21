package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.dto.preclassify.GroupConfirmation;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ConfirmProcessInitPhase {

    private final CaseService caseService;

    private final ConversationStreamSupport support;

    private final ConfirmProcessGroupSelectionService groupSelectionService;

    public InitResult initialize(String caseId, StreamConversationRequest request) {
        LegalCase caseSnapshot = caseService.findLegalCaseById(caseId);
        CaseDocumentationStatus originalStatus = caseSnapshot.getDocStatus();

        if (caseSnapshot.getVisaType() == null) {
            throw new IllegalStateException("Visa type must be set before processing documents. "
                    + "Please set the visa type on the case first.");
        }

        support.validateCaseStatusForProcessing(caseId);
        support.updateCaseStatus(caseId, caseSnapshot.getWorkspaceId(),
                CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS);

        List<GroupConfirmation> groupConfirmations = groupSelectionService.resolveGroupConfirmations(caseId,
                request != null ? request.getClassificationConfirmation() : null);

        return new InitResult(caseSnapshot, originalStatus, groupConfirmations);
    }

    public record InitResult(LegalCase caseSnapshot, CaseDocumentationStatus originalStatus,
            List<GroupConfirmation> groupConfirmations) {
    }

}
