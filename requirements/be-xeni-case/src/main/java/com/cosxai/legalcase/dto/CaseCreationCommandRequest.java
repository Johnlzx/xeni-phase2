package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Command payload for creating a case or appending the system case creation message.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CaseCreationCommandRequest {

    @Builder.Default
    private boolean createNewCase = false;

    private CreateLegalCaseRequest caseDetails;

    private String caseId;

    private String profileId;

    private String messageOverride;

}
