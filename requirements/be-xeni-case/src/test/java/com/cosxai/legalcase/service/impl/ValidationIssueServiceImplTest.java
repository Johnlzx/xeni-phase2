package com.cosxai.legalcase.service.impl;

import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.dto.ValidationIssueDeactivateRequest;
import com.cosxai.legalcase.dto.ValidationIssueDeactivateResponse;
import com.cosxai.legalcase.dto.ValidationIssueIgnoreRequest;
import com.cosxai.legalcase.dto.ValidationIssueIgnoreResponse;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.LegalValidationResultRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.service.CaseDocumentService;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.DocumentStatusManager;
import com.cosxai.legalcase.service.workflow.impl.DocumentProcessingWorkflow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ValidationIssueServiceImplTest {

    private static final String CASE_ID = "case-123";

    private static final String PROFILE_ID = "profile-456";

    private static final String ISSUE_ID = "issue-001";

    private static final String REASON = "Approved by reviewer";

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private CaseDocumentRepository caseDocumentRepository;

    @Mock
    private LegalValidationResultRepository legalValidationResultRepository;

    @Mock
    private DocumentStatusManager documentStatusManager;

    @Mock
    private DocumentProcessingWorkflow documentProcessingWorkflow;

    @Mock
    private CaseService caseService;

    @Mock
    private CaseDocumentService caseDocumentService;

    private ValidationIssueServiceImpl validationIssueService;

    private Profile profile;

    @BeforeEach
    void setUp() {
        validationIssueService = new ValidationIssueServiceImpl(profileRepository, caseDocumentRepository,
                legalValidationResultRepository, documentStatusManager, documentProcessingWorkflow, caseService,
                caseDocumentService);

        profile = new Profile();
        profile.setId(PROFILE_ID);
    }

    @Test
    @DisplayName("Should return success with empty lists when ignoring issues (deprecated feature)")
    void ignoreValidationIssues_shouldReturnSuccessWithEmptyLists() {
        ValidationIssueIgnoreRequest request = ValidationIssueIgnoreRequest.builder()
            .issueIds(List.of(ISSUE_ID))
            .reason(REASON)
            .build();

        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(profile));

        ValidationIssueIgnoreResponse response = validationIssueService.ignoreValidationIssues(CASE_ID, request);

        assertThat(response.getSuccess()).isTrue();
        assertThat(response.getIgnoredIssueIds()).isEmpty();
        assertThat(response.getAllCriticalIssuesResolved()).isTrue();
    }

    @Test
    @DisplayName("Should return error when profile for case cannot be located")
    void ignoreValidationIssues_shouldReturnError_whenProfileNotFound() {
        ValidationIssueIgnoreRequest request = ValidationIssueIgnoreRequest.builder()
            .issueIds(List.of(ISSUE_ID))
            .reason(REASON)
            .build();

        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.empty());

        ValidationIssueIgnoreResponse response = validationIssueService.ignoreValidationIssues(CASE_ID, request);

        assertThat(response.getSuccess()).isFalse();
        assertThat(response.getMessage()).contains("Case not found");
    }

    @Test
    @DisplayName("Should return success when no issue IDs are provided (deprecated feature)")
    void ignoreValidationIssues_shouldHandleEmptyIssueIds() {
        ValidationIssueIgnoreRequest request = ValidationIssueIgnoreRequest.builder()
            .issueIds(Collections.emptyList())
            .reason(REASON)
            .build();

        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(profile));

        ValidationIssueIgnoreResponse response = validationIssueService.ignoreValidationIssues(CASE_ID, request);

        assertThat(response.getSuccess()).isTrue();
        assertThat(response.getIgnoredIssueIds()).isEmpty();
        assertThat(response.getAllCriticalIssuesResolved()).isTrue();
    }

    @Test
    @DisplayName("Should return success for deactivation (deprecated feature)")
    void deactivateValidationIssues_shouldReturnSuccess() {
        ValidationIssueDeactivateRequest request = ValidationIssueDeactivateRequest.builder()
            .issueIds(List.of(ISSUE_ID))
            .reason("Uploading refreshed document")
            .build();

        ValidationIssueDeactivateResponse response = validationIssueService.deactivateValidationIssues(CASE_ID,
                request);

        assertThat(response.getSuccess()).isTrue();
        assertThat(response.getDeactivatedCount()).isEqualTo(0);
        assertThat(response.getAllIssuesResolved()).isTrue();
    }

    @Test
    @DisplayName("Should return error when issue IDs are null for deactivation")
    void deactivateValidationIssues_shouldReturnError_whenIssueIdsNull() {
        ValidationIssueDeactivateRequest request = ValidationIssueDeactivateRequest.builder().issueIds(null).build();

        ValidationIssueDeactivateResponse response = validationIssueService.deactivateValidationIssues(CASE_ID,
                request);

        assertThat(response.getSuccess()).isFalse();
        assertThat(response.getMessage()).contains("Issue IDs are required");
    }

    @Test
    @DisplayName("Should return error when issue IDs are empty for deactivation")
    void deactivateValidationIssues_shouldReturnError_whenIssueIdsEmpty() {
        ValidationIssueDeactivateRequest request = ValidationIssueDeactivateRequest.builder()
            .issueIds(Collections.emptyList())
            .build();

        ValidationIssueDeactivateResponse response = validationIssueService.deactivateValidationIssues(CASE_ID,
                request);

        assertThat(response.getSuccess()).isFalse();
        assertThat(response.getMessage()).contains("Issue IDs are required");
    }

}
