package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Result payload after executing a case creation command.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CaseCreationCommandResult {

    private boolean createdNewCase;

    private String caseId;

    private LegalCaseResponse caseResponse;

}
