package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.enums.CaseMemberRole;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.Arrays;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit tests for CaseRlsService Tests Row-Level Security functionality only
 */
@ExtendWith(MockitoExtension.class)
class CaseRlsServiceTest {

    @Mock
    private SecurityContextService securityContext;

    @Mock
    private LegalCaseRepository legalCaseRepository;

    @InjectMocks
    private CaseRlsService caseRlsService;

    private static final String TEST_CASE_ID = "test-case-123";

    private static final String TEST_WORKSPACE_ID = "workspace-456";

    private static final String TEST_MEMBER_ID = "member-789";

    private static final String ADVISOR_MEMBER_ID = "advisor-111";

    private static final String ASSISTANT_MEMBER_ID = "assistant-222";

    private LegalCase testCase;

    @BeforeEach
    void setUp() {
        testCase = new LegalCase();
        testCase.setId(TEST_CASE_ID);
        testCase.setWorkspaceId(TEST_WORKSPACE_ID);
        testCase.setAdvisorMemberId(ADVISOR_MEMBER_ID);
        testCase.setAssistantMemberId(ASSISTANT_MEMBER_ID);
    }

    @Test
    void canAccessCase_AdminRole_ShouldReturnTrue() {
        // Given
        when(securityContext.requireMemberId()).thenReturn(TEST_MEMBER_ID);
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ADMIN);

        // When
        boolean result = caseRlsService.canAccessCase(TEST_CASE_ID);

        // Then
        assertTrue(result, "Admin should have access to all cases");
    }

    @Test
    void canAccessCase_AdvisorRole_AssignedCase_ShouldReturnTrue() {
        // Given
        when(securityContext.requireMemberId()).thenReturn(ADVISOR_MEMBER_ID);
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ADVISOR);
        when(legalCaseRepository.findById(TEST_CASE_ID)).thenReturn(Optional.of(testCase));

        // When
        boolean result = caseRlsService.canAccessCase(TEST_CASE_ID);

        // Then
        assertTrue(result, "Advisor should have access to assigned case");
    }

    @Test
    void canAccessCase_AssistantRole_AssignedCase_ShouldReturnTrue() {
        // Given
        when(securityContext.requireMemberId()).thenReturn(ASSISTANT_MEMBER_ID);
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ASSISTANT);
        when(legalCaseRepository.findById(TEST_CASE_ID)).thenReturn(Optional.of(testCase));

        // When
        boolean result = caseRlsService.canAccessCase(TEST_CASE_ID);

        // Then
        assertTrue(result, "Assistant should have access to assigned case");
    }

    @Test
    void canAccessCase_AdvisorRole_NonAssignedCase_ShouldReturnFalse() {
        // Given
        when(securityContext.requireMemberId()).thenReturn("other-advisor");
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ADVISOR);
        when(legalCaseRepository.findById(TEST_CASE_ID)).thenReturn(Optional.of(testCase));

        // When
        boolean result = caseRlsService.canAccessCase(TEST_CASE_ID);

        // Then
        assertFalse(result, "Advisor should not have access to non-assigned case");
    }

    @Test
    void canAccessCase_CaseNotFound_ShouldReturnFalse() {
        // Given
        when(securityContext.requireMemberId()).thenReturn(TEST_MEMBER_ID);
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ADVISOR);
        when(legalCaseRepository.findById(TEST_CASE_ID)).thenReturn(Optional.empty());

        // When
        boolean result = caseRlsService.canAccessCase(TEST_CASE_ID);

        // Then
        assertFalse(result, "Should return false when case not found");
    }

    @Test
    void canAssignAdvisor_AdminRole_ShouldReturnTrue() {
        // Given
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ADMIN);

        // When
        boolean result = caseRlsService.canAssignAdvisor("new-advisor", null);

        // Then
        assertTrue(result, "Admin should be able to assign any advisor");
    }

    @Test
    void canAssignAdvisor_AdvisorRole_AssignSelf_ShouldReturnTrue() {
        // Given
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ADVISOR);
        when(securityContext.requireMemberId()).thenReturn(ADVISOR_MEMBER_ID);

        // When
        boolean result = caseRlsService.canAssignAdvisor(ADVISOR_MEMBER_ID, null);

        // Then
        assertTrue(result, "Advisor should be able to assign themselves");
    }

    @Test
    void canAssignAdvisor_AdvisorRole_AssignOther_ShouldReturnFalse() {
        // Given
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ADVISOR);
        when(securityContext.requireMemberId()).thenReturn(ADVISOR_MEMBER_ID);

        // When
        boolean result = caseRlsService.canAssignAdvisor("other-advisor", null);

        // Then
        assertFalse(result, "Advisor should not be able to assign others");
    }

    @Test
    void canAssignAdvisor_AssistantRole_ShouldReturnFalse() {
        // Given
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ASSISTANT);

        // When
        boolean result = caseRlsService.canAssignAdvisor("any-advisor", null);

        // Then
        assertFalse(result, "Assistant should not be able to assign advisors");
    }

    @Test
    void searchAccessibleCases_ShouldUseRlsSpecification() {
        // Given
        Pageable pageable = PageRequest.of(0, 10);
        Page<LegalCase> expectedPage = new PageImpl<>(Arrays.asList(testCase), pageable, 1);

        when(securityContext.requireMemberId()).thenReturn(TEST_MEMBER_ID);
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ADMIN);
        when(securityContext.requireWorkspaceId()).thenReturn(TEST_WORKSPACE_ID);
        when(legalCaseRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(expectedPage);

        // When
        Page<LegalCase> result = caseRlsService.searchAccessibleCases("test", pageable);

        // Then
        assertNotNull(result);
        assertEquals(1, result.getContent().size());
        assertEquals(testCase.getId(), result.getContent().get(0).getId());
    }

    @Test
    void findAccessibleCases_ShouldApplyRlsFilter() {
        // Given
        Pageable pageable = PageRequest.of(0, 10);
        Page<LegalCase> expectedPage = new PageImpl<>(Arrays.asList(testCase), pageable, 1);

        when(securityContext.requireMemberId()).thenReturn(TEST_MEMBER_ID);
        when(securityContext.requireRole()).thenReturn(CaseMemberRole.ADMIN);
        when(securityContext.requireWorkspaceId()).thenReturn(TEST_WORKSPACE_ID);
        when(legalCaseRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(expectedPage);

        // When
        Page<LegalCase> result = caseRlsService.findAccessibleCases(pageable);

        // Then
        assertNotNull(result);
        assertEquals(1, result.getContent().size());
        assertEquals(testCase.getId(), result.getContent().get(0).getId());
    }

}