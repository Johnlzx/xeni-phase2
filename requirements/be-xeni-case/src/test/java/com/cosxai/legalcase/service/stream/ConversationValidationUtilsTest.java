package com.cosxai.legalcase.service.stream;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.service.CaseService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ConversationValidationUtils Tests")
class ConversationValidationUtilsTest {

    @Mock
    private CaseService caseService;

    @Mock
    private LegalCase legalCase;

    private static final String CASE_ID = "test-case-id";

    @Test
    @DisplayName("Should self-heal stale DOCUMENTATION_IN_PROGRESS and allow pre-classify")
    void validateCaseNotInDocumentProcessing_shouldSelfHealAndAllow_whenStoredInProgressButComputedComplete() {
        // Given
        when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
        when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS);
        when(caseService.computeDocStatusFromGroups(CASE_ID))
            .thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);

        // When
        ConversationValidationUtils.validateCaseNotInDocumentProcessing(CASE_ID, caseService);

        // Then
        verify(caseService).updateCaseStatus(CASE_ID, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
    }

    @Test
    @DisplayName("Should throw when computed status is DOCUMENTATION_IN_PROGRESS")
    void validateCaseNotInDocumentProcessing_shouldThrow_whenComputedStatusInProgress() {
        // Given
        when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
        when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
        when(caseService.computeDocStatusFromGroups(CASE_ID))
            .thenReturn(CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS);

        // When / Then
        assertThatThrownBy(() -> ConversationValidationUtils.validateCaseNotInDocumentProcessing(CASE_ID, caseService))
            .isInstanceOf(ConversationValidationUtils.CaseProcessingException.class)
            .hasMessageContaining("Cannot classify documents while document processing is in progress");

        verify(caseService, never()).updateCaseStatus(CASE_ID, CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS);
    }

    @Test
    @DisplayName("Should not update status when stored and computed statuses match")
    void validateCaseNotInDocumentProcessing_shouldNotUpdate_whenStatusesMatch() {
        // Given
        when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
        when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
        when(caseService.computeDocStatusFromGroups(CASE_ID))
            .thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);

        // When
        ConversationValidationUtils.validateCaseNotInDocumentProcessing(CASE_ID, caseService);

        // Then
        verify(caseService, never()).updateCaseStatus(CASE_ID, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
    }

}
