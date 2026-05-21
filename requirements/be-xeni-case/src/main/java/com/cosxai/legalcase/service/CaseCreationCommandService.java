package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.dto.CaseCreationCommandRequest;
import com.cosxai.legalcase.dto.CaseCreationCommandResult;
import com.cosxai.legalcase.dto.CreateLegalCaseRequest;
import com.cosxai.legalcase.dto.LegalCaseResponse;
import com.cosxai.legalcase.enums.VisaType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Optional;
import java.util.UUID;

/**
 * Orchestrates case creation commands and ensures the standardized system message is
 * persisted.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CaseCreationCommandService {

    private static final String DEFAULT_PROFILE_ID = "default-profile";

    private final CaseService caseService;

    private final CaseMessageFactory messageFactory;

    public CaseCreationCommandResult handleCaseCreation(CaseCreationCommandRequest request, String fallbackCaseId) {
        if (request == null) {
            throw new IllegalArgumentException("Case creation request is required");
        }

        boolean createNewCase = request.isCreateNewCase();
        LegalCase legalCase;
        LegalCaseResponse caseResponse = null;

        if (createNewCase) {
            CreateLegalCaseRequest details = request.getCaseDetails();
            if (details == null) {
                throw new IllegalArgumentException("Case details are required when creating a new case");
            }

            String profileId = StringUtils.hasText(request.getProfileId()) ? request.getProfileId()
                    : DEFAULT_PROFILE_ID;
            String clientId = StringUtils.hasText(details.getClientId()) ? details.getClientId()
                    : UUID.randomUUID().toString();
            VisaType visaType = Optional.ofNullable(details.getVisaType()).orElse(VisaType.OTHER);

            legalCase = caseService.createEmptyCase(details.getTitle(), details.getDescription(), details.getRefNo(),
                    profileId, clientId, details.getClientName(), details.getClientEmail(),
                    details.getClientNationality(), details.getTravelDate(), visaType, details.getAdvisorMemberId(),
                    details.getAssistantMemberId());

            caseResponse = caseService.convertToResponse(legalCase);
        }
        else {
            String effectiveCaseId = StringUtils.hasText(request.getCaseId()) ? request.getCaseId() : fallbackCaseId;
            if (!StringUtils.hasText(effectiveCaseId)) {
                throw new IllegalArgumentException("Case ID is required when appending the case creation message");
            }

            legalCase = caseService.findLegalCaseById(effectiveCaseId);
        }

        return CaseCreationCommandResult.builder()
            .createdNewCase(createNewCase)
            .caseId(legalCase.getId())
            .caseResponse(caseResponse)
            // .message(savedAssistantMessage)
            .build();
    }

}
