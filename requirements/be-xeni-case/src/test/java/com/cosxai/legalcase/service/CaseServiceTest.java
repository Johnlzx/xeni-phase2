package com.cosxai.legalcase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.client.workspace.WorkspaceClient;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceMemberDetailsResponse;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.dto.LegalCaseResponse;
import com.cosxai.legalcase.dto.ProfileChecklistResponse;
import com.cosxai.legalcase.dto.SimpleLegalCaseResponse;
import com.cosxai.legalcase.dto.UpdateLegalCaseRequest;
import com.cosxai.legalcase.enums.CaseMemberRole;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.core.common.utils.ContextUtils;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.lenient;

/**
 * Comprehensive unit tests for CaseService with multi-tenant support Tests core business
 * logic including case creation, updates, document checklist building, case status
 * management, and workspace isolation
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CaseService Tests")
class CaseServiceTest {

    @Mock
    private LegalCaseRepository legalCaseRepository;

    @Mock
    private CaseDocumentRepository caseDocumentRepository;

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private ProfileService profileService;

    @Mock
    private ProfileDummyDataService profileDummyDataService;

    @Mock
    private WorkspaceClient workspaceClient;

    @Mock
    private WorkspaceClient workspaceMemberClient;

    @Mock
    private com.cosxai.legalcase.client.messaging.MessagingClient messagingClient;

    @Mock
    private CaseRlsService caseRlsService;

    @Mock
    private SecurityContextService securityContextService;

    @Mock
    private AdvisorContextSyncService advisorContextSyncService;

    private CaseService caseService;

    private static final String CASE_ID = "test-case-id";

    private static final String CLIENT_ID = "client-123";

    private static final String CLIENT_NAME = "John Doe";

    private static final String REF_NO = "CLIENT-2025-001";

    private static final String WORKSPACE_ID = "workspace-123";

    private static final String DIFFERENT_WORKSPACE_ID = "different-workspace-456";

    private LegalCase mockLegalCase;

    private Profile mockProfile;

    @BeforeEach
    void setUp() {
        caseService = new CaseService(legalCaseRepository, caseDocumentRepository, documentGroupRepository,
                profileRepository, objectMapper, profileService, profileDummyDataService, workspaceMemberClient,
                workspaceClient, messagingClient, caseRlsService, securityContextService, advisorContextSyncService);

        // Set up multi-tenant context
        ContextUtils.get().clearAll();
        ContextUtils.set("t-WorkspaceId", WORKSPACE_ID);
        ContextUtils.set("t-UserId", "user-123");

        // Mock SecurityContextService for role-based permissions - lenient to avoid
        // unnecessary stubbing warnings
        lenient().when(securityContextService.requireMemberId()).thenReturn("member-123");
        lenient().when(securityContextService.requireRole()).thenReturn(CaseMemberRole.ADMIN);
        lenient().when(securityContextService.requireWorkspaceId()).thenReturn(WORKSPACE_ID);
        lenient().when(legalCaseRepository.findByWorkspaceIdAndRefNo(anyString(), anyString()))
            .thenReturn(Optional.empty());

        mockLegalCase = createMockLegalCase();
        mockProfile = createMockProfile();
    }

    @Nested
    @DisplayName("Case Member Assignment Tests")
    class CaseMemberAssignmentTests {

        @Test
        @DisplayName("Should update advisor and assistant when provided")
        void updateLegalCase_shouldAssignMembers() {
            // Given
            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(mockLegalCase)).thenReturn(mockLegalCase);
            when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "advisor-2"))
                .thenReturn(createWorkspaceMemberDetails("advisor-2", "ADVISOR"));
            when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "assistant-2"))
                .thenReturn(createWorkspaceMemberDetails("assistant-2", "ASSISTANT"));
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder()
                .advisorMemberId("advisor-2")
                .assistantMemberId("assistant-2")
                .build();

            // When
            caseService.updateLegalCase(CASE_ID, request);

            // Then
            assertThat(mockLegalCase.getAdvisorMemberId()).isEqualTo("advisor-2");
            assertThat(mockLegalCase.getAssistantMemberId()).isEqualTo("assistant-2");
            verify(workspaceMemberClient, atLeastOnce()).getWorkspaceMember(WORKSPACE_ID, "advisor-2");
            verify(workspaceMemberClient, atLeastOnce()).getWorkspaceMember(WORKSPACE_ID, "assistant-2");
        }

        @Test
        @DisplayName("Should update advisor when new advisor provided")
        void updateLegalCase_shouldUpdateAdvisorWhenNewAdvisorProvided() {
            // Given
            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setAdvisorMemberId("advisor-existing");
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(mockLegalCase)).thenReturn(mockLegalCase);
            when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "advisor-new"))
                .thenReturn(createWorkspaceMemberDetails("advisor-new", "ADVISOR"));
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder().advisorMemberId("advisor-new").build();

            // When
            caseService.updateLegalCase(CASE_ID, request);

            // Then
            assertThat(mockLegalCase.getAdvisorMemberId()).isEqualTo("advisor-new");
            verify(workspaceMemberClient, atLeastOnce()).getWorkspaceMember(WORKSPACE_ID, "advisor-new");
        }

        @Test
        @DisplayName("Should clear advisor assignment when empty advisor ID provided")
        void updateLegalCase_shouldClearAdvisorWhenAdvisorIdEmpty() {
            // Given
            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setAdvisorMemberId("advisor-existing");
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(mockLegalCase)).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder().advisorMemberId("   ").build();

            // When
            caseService.updateLegalCase(CASE_ID, request);

            // Then
            assertThat(mockLegalCase.getAdvisorMemberId()).isNull();
            verify(workspaceMemberClient, never()).getWorkspaceMember(any(), any());
        }

        @Test
        @DisplayName("Should reject advisor clearing when role lacks permission")
        void updateLegalCase_shouldRejectAdvisorClearingWhenNotAllowed() {
            // Given
            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setAdvisorMemberId("advisor-existing");
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            lenient().when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            lenient().when(profileService.buildProfileChecklist(any(), any(), any()))
                .thenReturn(createMockProfileChecklist());

            when(securityContextService.requireRole()).thenReturn(CaseMemberRole.ADVISOR);

            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder().advisorMemberId("").build();

            // Then
            assertThatThrownBy(() -> caseService.updateLegalCase(CASE_ID, request))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("Advisors cannot remove advisor assignment from a case");
        }

        @Test
        @DisplayName("Should clear assistant assignment when empty assistant ID provided")
        void updateLegalCase_shouldClearAssistantWhenAssistantIdEmpty() {
            // Given
            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setAssistantMemberId("assistant-existing");
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(mockLegalCase)).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder().assistantMemberId("   ").build();

            // When
            caseService.updateLegalCase(CASE_ID, request);

            // Then
            assertThat(mockLegalCase.getAssistantMemberId()).isNull();
            verify(workspaceMemberClient, never()).getWorkspaceMember(any(), any());
        }

        @Test
        @DisplayName("Should keep advisor unchanged when field is null (field not provided)")
        void updateLegalCase_shouldKeepAdvisorUnchangedWhenFieldIsNull() {
            // Given
            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setAdvisorMemberId("advisor-existing");
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(mockLegalCase)).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());
            // Mock for buildMemberSummary call in convertToResponse (advisor remains
            // unchanged)
            // when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID,
            // "advisor-existing"))
            // .thenReturn(createWorkspaceMemberDetails("advisor-existing", "ADVISOR"));

            // Frontend might send null when field is not included in the request
            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder().advisorMemberId(null).build();
            // Explicitly set the advisorMemberId field through reflection to simulate
            // JSON deserialization
            request.setAdvisorMemberId(null);

            // When
            caseService.updateLegalCase(CASE_ID, request);

            // Then
            // Null value means field omitted in the PUT payload, so the advisor stays
            // unchanged
            assertThat(mockLegalCase.getAdvisorMemberId()).isEqualTo("advisor-existing");
            // Should call workspace member client once for buildMemberSummary in
            // convertToResponse
            // but NOT for validation since value was not changed
        }

        @Test
        @DisplayName("Should not update when advisor value is the same")
        void updateLegalCase_shouldNotUpdateWhenAdvisorValueUnchanged() {
            // Given
            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setAdvisorMemberId("advisor-existing");
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(mockLegalCase)).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());
            // Mock for buildMemberSummary call in convertToResponse
            // when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID,
            // "advisor-existing"))
            // .thenReturn(createWorkspaceMemberDetails("advisor-existing", "ADVISOR"));

            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder()
                .advisorMemberId("advisor-existing")
                .build();

            // When
            caseService.updateLegalCase(CASE_ID, request);

            // Then
            assertThat(mockLegalCase.getAdvisorMemberId()).isEqualTo("advisor-existing");
            // Should call workspace member client once for buildMemberSummary in
            // convertToResponse
            // but not for validation since value didn't change
            // verify(workspaceMemberClient, times(1)).getWorkspaceMember(WORKSPACE_ID,
            // "advisor-existing");
        }

        @Test
        @DisplayName("Should not update when assistant value is the same")
        void updateLegalCase_shouldNotUpdateWhenAssistantValueUnchanged() {
            // Given
            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setAssistantMemberId("assistant-existing");
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(mockLegalCase)).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());
            // Mock for buildMemberSummary call in convertToResponse
            // when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID,
            // "assistant-existing"))
            // .thenReturn(createWorkspaceMemberDetails("assistant-existing",
            // "ASSISTANT"));

            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder()
                .assistantMemberId("assistant-existing")
                .build();

            // When
            caseService.updateLegalCase(CASE_ID, request);

            // Then
            assertThat(mockLegalCase.getAssistantMemberId()).isEqualTo("assistant-existing");
            // Should call workspace member client once for buildMemberSummary in
            // convertToResponse
            // but not for validation since value didn't change
            // verify(workspaceMemberClient, times(1)).getWorkspaceMember(WORKSPACE_ID,
            // "assistant-existing");
        }

        @Test
        @DisplayName("Should not update when advisor member ID not provided in request")
        void updateLegalCase_shouldNotUpdateWhenAdvisorNotInRequest() {
            // Given
            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setAdvisorMemberId("advisor-existing");
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(mockLegalCase)).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());
            // Mock for buildMemberSummary call in convertToResponse
            // when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID,
            // "advisor-existing"))
            // .thenReturn(createWorkspaceMemberDetails("advisor-existing", "ADVISOR"));

            // Request without advisor member ID (null value means not provided)
            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder().title("Updated Title").build();

            // When
            caseService.updateLegalCase(CASE_ID, request);

            // Then
            assertThat(mockLegalCase.getAdvisorMemberId()).isEqualTo("advisor-existing");
            // Should call workspace member client once for buildMemberSummary in
            // convertToResponse
        }

    }

    @AfterEach
    void tearDown() {
        // Clean up multi-tenant context after each test
        ContextUtils.get().clearAll();
    }

    @Nested
    @DisplayName("Case Creation Tests")
    class CaseCreationTests {

        @Test
        @DisplayName("Should create empty case successfully with workspace context")
        void createEmptyCase_shouldCreateCaseSuccessfully_whenValidInputProvided() {
            // Given
            String title = "Test Case";
            String description = "Test case description";
            String profileId = "profile-123";
            LocalDateTime travelDate = LocalDateTime.now().plusDays(7);
            VisaType visaType = VisaType.VISITOR_VISA;

            when(legalCaseRepository.save(any(LegalCase.class))).thenAnswer(invocation -> {
                LegalCase savedCase = invocation.getArgument(0);
                savedCase.setId(CASE_ID);
                savedCase.setWorkspaceId(WORKSPACE_ID);
                return savedCase;
            });

            when(profileService.getOrCreateProfile(anyString())).thenReturn(mockProfile);
            lenient().when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "advisor-123"))
                .thenReturn(createWorkspaceMemberDetails("advisor-123", "ADVISOR"));

            // When
            LegalCase result = caseService.createEmptyCase(title, description, REF_NO, profileId, CLIENT_ID,
                    CLIENT_NAME, "test@example.com", "USA", travelDate, visaType, "advisor-123", null);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(CASE_ID);
            assertThat(result.getClientName()).isEqualTo(CLIENT_NAME);
            assertThat(result.getVisaType()).isEqualTo(visaType);
            assertThat(result.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
            assertThat(result.getRefNo()).isEqualTo(REF_NO);

            verify(legalCaseRepository).save(any(LegalCase.class));
            verify(profileService).getOrCreateProfile(anyString());
        }

        @Test
        @DisplayName("Should fail to create case without workspace context")
        void createEmptyCase_shouldThrowException_whenNoWorkspaceContext() {
            // Given
            ContextUtils.get().clearAll(); // Clear workspace context

            // When & Then - Should throw exception because workspace context is required
            assertThatThrownBy(
                    () -> caseService.createEmptyCase("Test", "Desc", REF_NO, "profile-123", CLIENT_ID, CLIENT_NAME,
                            "test@example.com", "USA", LocalDateTime.now(), VisaType.VISITOR_VISA, "advisor-123", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Workspace context is required for creating a case");
        }

        // @Test
        @DisplayName("Should handle null values in case creation")
        void createEmptyCase_shouldHandleNullValues() {
            // Given
            when(legalCaseRepository.save(any(LegalCase.class))).thenAnswer(invocation -> {
                LegalCase savedCase = invocation.getArgument(0);
                savedCase.setId(CASE_ID);
                return savedCase;
            });
            when(profileService.getOrCreateProfile(anyString())).thenReturn(mockProfile);
            lenient().when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "advisor-123"))
                .thenReturn(createWorkspaceMemberDetails("advisor-123", "ADVISOR"));

            // When - Use a valid VisaType to avoid NPE in constructor
            LegalCase result = caseService.createEmptyCase(null, null, REF_NO, null, CLIENT_ID, CLIENT_NAME, null, null,
                    null, VisaType.OTHER, null, null);

            // Then
            assertThat(result).isNotNull();
            verify(legalCaseRepository).save(any(LegalCase.class));
        }

        @Test
        @DisplayName("Should assign workspace members based on creator role during creation")
        void createEmptyCase_shouldAssignMembers_basedOnCreatorRole() {
            // Given - ADMIN role with provided advisor and assistant
            when(securityContextService.requireMemberId()).thenReturn("admin-member-123");
            when(securityContextService.requireRole()).thenReturn(CaseMemberRole.ADMIN);
            when(legalCaseRepository.save(any(LegalCase.class))).thenAnswer(invocation -> {
                LegalCase savedCase = invocation.getArgument(0);
                savedCase.setId(CASE_ID);
                savedCase.setWorkspaceId(WORKSPACE_ID);
                return savedCase;
            });
            when(profileService.getOrCreateProfile(anyString())).thenReturn(mockProfile);
            when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "advisor-1"))
                .thenReturn(createWorkspaceMemberDetails("advisor-1", "ADVISOR"));
            when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "assistant-1"))
                .thenReturn(createWorkspaceMemberDetails("assistant-1", "ASSISTANT"));

            // When
            LegalCase result = caseService.createEmptyCase("Case", "Desc", REF_NO, "profile", CLIENT_ID, CLIENT_NAME,
                    "test@example.com", "USA", LocalDateTime.now(), VisaType.VISITOR_VISA, "advisor-1", "assistant-1");

            // Then - Members ARE assigned based on creator role
            assertThat(result.getAdvisorMemberId()).isEqualTo("advisor-1");
            assertThat(result.getAssistantMemberId()).isEqualTo("assistant-1");
            verify(workspaceMemberClient).getWorkspaceMember(WORKSPACE_ID, "advisor-1");
            verify(workspaceMemberClient).getWorkspaceMember(WORKSPACE_ID, "assistant-1");
        }

        @Test
        @DisplayName("Should auto-assign ADVISOR as advisor during creation")
        void createEmptyCase_shouldAutoAssignAdvisor_whenCreatorIsAdvisor() {
            // Given - ADVISOR role auto-assigns themselves
            String advisorMemberId = "advisor-member-123";
            when(securityContextService.requireMemberId()).thenReturn(advisorMemberId);
            when(securityContextService.requireRole()).thenReturn(CaseMemberRole.ADVISOR);
            when(legalCaseRepository.save(any(LegalCase.class))).thenAnswer(invocation -> {
                LegalCase savedCase = invocation.getArgument(0);
                savedCase.setId(CASE_ID);
                savedCase.setWorkspaceId(WORKSPACE_ID);
                return savedCase;
            });
            when(profileService.getOrCreateProfile(anyString())).thenReturn(mockProfile);

            // When
            LegalCase result = caseService.createEmptyCase("Case", "Desc", REF_NO, "profile", CLIENT_ID, CLIENT_NAME,
                    "test@example.com", "USA", LocalDateTime.now(), VisaType.VISITOR_VISA, null, null);

            // Then - Advisor auto-assigned as themselves
            assertThat(result.getAdvisorMemberId()).isEqualTo(advisorMemberId);
            assertThat(result.getAssistantMemberId()).isNull();
        }

        @Test
        @DisplayName("Should auto-assign ASSISTANT as assistant during creation")
        void createEmptyCase_shouldAutoAssignAssistant_whenCreatorIsAssistant() {
            // Given - ASSISTANT role auto-assigns themselves
            String assistantMemberId = "assistant-member-123";
            when(securityContextService.requireMemberId()).thenReturn(assistantMemberId);
            when(securityContextService.requireRole()).thenReturn(CaseMemberRole.ASSISTANT);
            when(legalCaseRepository.save(any(LegalCase.class))).thenAnswer(invocation -> {
                LegalCase savedCase = invocation.getArgument(0);
                savedCase.setId(CASE_ID);
                savedCase.setWorkspaceId(WORKSPACE_ID);
                return savedCase;
            });
            when(profileService.getOrCreateProfile(anyString())).thenReturn(mockProfile);
            when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "advisor-1"))
                .thenReturn(createWorkspaceMemberDetails("advisor-1", "ADVISOR"));

            // When
            LegalCase result = caseService.createEmptyCase("Case", "Desc", REF_NO, "profile", CLIENT_ID, CLIENT_NAME,
                    "test@example.com", "USA", LocalDateTime.now(), VisaType.VISITOR_VISA, "advisor-1", null);

            // Then - Assistant auto-assigned as themselves
            assertThat(result.getAdvisorMemberId()).isEqualTo("advisor-1");
            assertThat(result.getAssistantMemberId()).isEqualTo(assistantMemberId);
        }

        // @Test
        @DisplayName("Should generate placeholder refNo when case reference is missing")
        void createEmptyCase_shouldGeneratePlaceholder_whenRefNoMissing() {
            // Given
            when(legalCaseRepository.save(any(LegalCase.class))).thenAnswer(invocation -> {
                LegalCase savedCase = invocation.getArgument(0);
                savedCase.setId(CASE_ID);
                return savedCase;
            });
            when(profileService.getOrCreateProfile(anyString())).thenReturn(mockProfile);

            // When
            LegalCase result = caseService.createEmptyCase("Case", "Desc", "  ", "profile", CLIENT_ID, CLIENT_NAME,
                    "test@example.com", "USA", LocalDateTime.now(), VisaType.VISITOR_VISA, null, null);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getRefNo()).startsWith("PENDING-");
            verify(legalCaseRepository).save(any(LegalCase.class));
        }

        @Test
        @DisplayName("Should throw exception when case reference already exists")
        void createEmptyCase_shouldThrowException_whenRefNoExists() {
            // Given
            when(legalCaseRepository.findByWorkspaceIdAndRefNo(WORKSPACE_ID, REF_NO))
                .thenReturn(Optional.of(mockLegalCase));
            // Mock workspace member calls since validation happens before ref check
            lenient().when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "advisor-1"))
                .thenReturn(createWorkspaceMemberDetails("advisor-1", "ADVISOR"));
            lenient().when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "assistant-1"))
                .thenReturn(createWorkspaceMemberDetails("assistant-1", "ASSISTANT"));

            // When & Then
            assertThatThrownBy(() -> caseService.createEmptyCase("Case", "Desc", REF_NO, "profile", CLIENT_ID,
                    CLIENT_NAME, "test@example.com", "USA", LocalDateTime.now(), VisaType.VISITOR_VISA, "advisor-1",
                    "assistant-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Case reference number already exists");

            verify(legalCaseRepository, never()).save(any());
        }

    }

    @Nested
    @DisplayName("Case Retrieval Tests")
    class CaseRetrievalTests {

        @Test
        @DisplayName("Should get legal case with workspace isolation")
        void getLegalCase_shouldReturnCaseResponse_whenCaseExists() {
            // Given
            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.getLegalCase(CASE_ID);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(CASE_ID);
            assertThat(result.getClientName()).isEqualTo(CLIENT_NAME);

            verify(legalCaseRepository).findById(CASE_ID);
            verify(profileRepository).findByCaseId(CASE_ID);
        }

        @Test
        @DisplayName("Should throw exception when case not found")
        void getLegalCase_shouldThrowException_whenCaseNotExists() {
            // Given
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.empty());

            // When & Then
            assertThatThrownBy(() -> caseService.getLegalCase(CASE_ID)).isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Legal case");

            verify(legalCaseRepository).findById(CASE_ID);
        }

        @Test
        @DisplayName("Should get case even without workspace context")
        void getLegalCase_shouldWorkWithoutWorkspaceContext() {
            // Given
            ContextUtils.get().clearAll();
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.getLegalCase(CASE_ID);

            // Then - should work even without context
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(CASE_ID);
            verify(legalCaseRepository).findById(CASE_ID);
        }

        @Test
        @DisplayName("Should handle case without profile")
        void getLegalCase_shouldHandleCaseWithoutProfile() {
            // Given
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.empty());
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.getLegalCase(CASE_ID);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getProfileData()).isEmpty();
        }

    }

    @Nested
    @DisplayName("Case Update Tests")
    class CaseUpdateTests {

        @Test
        @DisplayName("Should update legal case successfully")
        void updateLegalCase_shouldUpdateCaseSuccessfully_whenValidRequest() {
            // Given
            // Set visaType to null to test initial assignment (visaType can only be set
            // when null)
            mockLegalCase.setVisaType(null);

            UpdateLegalCaseRequest updateRequest = UpdateLegalCaseRequest.builder()
                .title("Updated Title")
                .description("Updated description")
                .clientName("Jane Smith")
                .travelDate(LocalDateTime.now().plusDays(14))
                .visaType(VisaType.SKILLED_WORKER)
                .build();

            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(any(LegalCase.class))).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.updateLegalCase(CASE_ID, updateRequest);

            // Then
            assertThat(result).isNotNull();
            verify(legalCaseRepository).findById(CASE_ID);
            verify(legalCaseRepository).save(mockLegalCase);

            // Verify the case was updated with new values
            assertThat(mockLegalCase.getClientName()).isEqualTo("Jane Smith");
            // Note: When visaType is set, title is auto-updated to "{clientName}'s
            // {visaType.displayName}"
            assertThat(mockLegalCase.getTitle()).isEqualTo("Jane Smith's Skilled Worker Visa");
            assertThat(mockLegalCase.getDescription()).isEqualTo("Updated description");
            assertThat(mockLegalCase.getVisaType()).isEqualTo(VisaType.SKILLED_WORKER);
        }

        @Test
        @DisplayName("Should handle partial updates")
        void updateLegalCase_shouldHandlePartialUpdates() {
            // Given
            UpdateLegalCaseRequest updateRequest = UpdateLegalCaseRequest.builder().title("Only Title Updated").build();

            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(any(LegalCase.class))).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.updateLegalCase(CASE_ID, updateRequest);

            // Then
            assertThat(result).isNotNull();
            assertThat(mockLegalCase.getTitle()).isEqualTo("Only Title Updated");
            assertThat(mockLegalCase.getDescription()).isEqualTo("Test description"); // Unchanged
        }

        @Test
        @DisplayName("Should throw exception when updating non-existent case")
        void updateLegalCase_shouldThrowException_whenCaseNotExists() {
            // Given
            UpdateLegalCaseRequest updateRequest = UpdateLegalCaseRequest.builder().clientName("Jane Smith").build();

            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.empty());

            // When & Then
            assertThatThrownBy(() -> caseService.updateLegalCase(CASE_ID, updateRequest))
                .isInstanceOf(ResourceNotFoundException.class);

            verify(legalCaseRepository).findById(CASE_ID);
            verify(legalCaseRepository, never()).save(any(LegalCase.class));
        }

        @Test
        @DisplayName("Should update refNo with uniqueness validation")
        void updateLegalCase_shouldUpdateRefNo_whenUnique() {
            // Given
            String newRefNo = "CLIENT-2025-002";
            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder().refNo(newRefNo).build();

            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setRefNo("CLIENT-2025-001");
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.findByWorkspaceIdAndRefNo(WORKSPACE_ID, newRefNo)).thenReturn(Optional.empty());
            when(legalCaseRepository.save(any(LegalCase.class))).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.updateLegalCase(CASE_ID, request);

            // Then
            assertThat(result).isNotNull();
            assertThat(mockLegalCase.getRefNo()).isEqualTo(newRefNo);
            verify(legalCaseRepository).findByWorkspaceIdAndRefNo(WORKSPACE_ID, newRefNo);
            verify(legalCaseRepository).save(mockLegalCase);
        }

        @Test
        @DisplayName("Should reject refNo update when already exists")
        void updateLegalCase_shouldRejectRefNo_whenAlreadyExists() {
            // Given
            String existingRefNo = "CLIENT-2025-002";
            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder().refNo(existingRefNo).build();

            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setRefNo("CLIENT-2025-001");

            LegalCase existingCase = new LegalCase();
            existingCase.setId("other-case-id");
            existingCase.setRefNo(existingRefNo);

            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.findByWorkspaceIdAndRefNo(WORKSPACE_ID, existingRefNo))
                .thenReturn(Optional.of(existingCase));

            // When & Then
            assertThatThrownBy(() -> caseService.updateLegalCase(CASE_ID, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists in this workspace");

            verify(legalCaseRepository, never()).save(any());
        }

        @Test
        @DisplayName("Should allow clearing refNo")
        void updateLegalCase_shouldClearRefNo_whenEmptyStringProvided() {
            // Given
            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder()
                .refNo("   ") // Empty/whitespace string
                .build();

            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setRefNo("CLIENT-2025-001");
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(any(LegalCase.class))).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.updateLegalCase(CASE_ID, request);

            // Then
            assertThat(result).isNotNull();
            assertThat(mockLegalCase.getRefNo()).isNull();
            verify(legalCaseRepository, never()).findByWorkspaceIdAndRefNo(any(), any());
            verify(legalCaseRepository).save(mockLegalCase);
        }

        @Test
        @DisplayName("Should not update refNo when same value provided")
        void updateLegalCase_shouldNotUpdateRefNo_whenSameValue() {
            // Given
            String currentRefNo = "CLIENT-2025-001";
            UpdateLegalCaseRequest request = UpdateLegalCaseRequest.builder().refNo(currentRefNo).build();

            mockLegalCase.setWorkspaceId(WORKSPACE_ID);
            mockLegalCase.setRefNo(currentRefNo);
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(any(LegalCase.class))).thenReturn(mockLegalCase);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.updateLegalCase(CASE_ID, request);

            // Then
            assertThat(result).isNotNull();
            assertThat(mockLegalCase.getRefNo()).isEqualTo(currentRefNo);
            // Should not call findByWorkspaceIdAndRefNo since value didn't change
            verify(legalCaseRepository, never()).findByWorkspaceIdAndRefNo(any(), any());
            verify(legalCaseRepository).save(mockLegalCase);
        }

        @Test
        @DisplayName("Should update case status successfully")
        void updateCaseStatus_shouldUpdateStatus() {
            // Given
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(any(LegalCase.class))).thenReturn(mockLegalCase);

            // When
            caseService.updateCaseStatus(CASE_ID, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);

            // Then
            assertThat(mockLegalCase.getDocStatus()).isEqualTo(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            verify(legalCaseRepository).save(mockLegalCase);
        }

    }

    @Nested
    @DisplayName("Case Deletion Tests")
    class CaseDeletionTests {

        @Test
        @DisplayName("Should delete case successfully")
        void deleteLegalCase_shouldDeleteCase_whenCaseExists() {
            // Given
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));

            // When
            caseService.deleteLegalCase(CASE_ID);

            // Then
            verify(legalCaseRepository).findById(CASE_ID);
            verify(legalCaseRepository).delete(mockLegalCase);
        }

        @Test
        @DisplayName("Should throw exception when deleting non-existent case")
        void deleteLegalCase_shouldThrowException_whenCaseNotExists() {
            // Given
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.empty());

            // When & Then
            assertThatThrownBy(() -> caseService.deleteLegalCase(CASE_ID))
                .isInstanceOf(ResourceNotFoundException.class);

            verify(legalCaseRepository).findById(CASE_ID);
            verify(legalCaseRepository, never()).delete(any(LegalCase.class));
        }

    }

    @Nested
    @DisplayName("Case Search Tests")
    class CaseSearchTests {

        @Test
        @DisplayName("Should search cases with pagination")
        void searchLegalCases_shouldReturnPagedResults() {
            // Given
            String searchQuery = "John";
            Pageable pageable = PageRequest.of(0, 10);
            List<LegalCase> caseList = Arrays.asList(mockLegalCase);
            Page<LegalCase> casePage = new PageImpl<>(caseList, pageable, 1);

            when(caseRlsService.searchAccessibleCases(searchQuery, pageable)).thenReturn(casePage);
            when(legalCaseRepository.getDocumentCountByCaseId(CASE_ID)).thenReturn(2L);

            // When
            Page<SimpleLegalCaseResponse> result = caseService.searchLegalCases(searchQuery, pageable);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getTotalElements()).isEqualTo(1);

            SimpleLegalCaseResponse response = result.getContent().get(0);
            assertThat(response.getId()).isEqualTo(CASE_ID);
            assertThat(response.getClientName()).isEqualTo(CLIENT_NAME);
            assertThat(response.getDocumentsCount()).isEqualTo(2L);

            verify(caseRlsService).searchAccessibleCases(searchQuery, pageable);
        }

        @Test
        @DisplayName("Should handle empty search results")
        void searchLegalCases_shouldHandleEmptyResults() {
            // Given
            String searchQuery = "NonExistent";
            Pageable pageable = PageRequest.of(0, 10);
            Page<LegalCase> emptyPage = new PageImpl<>(Collections.emptyList(), pageable, 0);

            when(caseRlsService.searchAccessibleCases(searchQuery, pageable)).thenReturn(emptyPage);

            // When
            Page<SimpleLegalCaseResponse> result = caseService.searchLegalCases(searchQuery, pageable);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).isEmpty();
            assertThat(result.getTotalElements()).isEqualTo(0);
        }

        @Test
        @DisplayName("Should handle null search term")
        void searchLegalCases_shouldHandleNullSearchTerm() {
            // Given
            Pageable pageable = PageRequest.of(0, 10);
            Page<LegalCase> casePage = new PageImpl<>(Arrays.asList(mockLegalCase), pageable, 1);

            when(caseRlsService.searchAccessibleCases(null, pageable)).thenReturn(casePage);
            when(legalCaseRepository.getDocumentCountByCaseId(CASE_ID)).thenReturn(0L);

            // When
            Page<SimpleLegalCaseResponse> result = caseService.searchLegalCases(null, pageable);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).hasSize(1);
        }

    }

    @Nested
    @DisplayName("Response Conversion Tests")
    class ResponseConversionTests {

        @Test
        @DisplayName("Should convert to response successfully")
        void convertToResponse_shouldReturnResponse() {
            // Given
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.convertToResponse(mockLegalCase);

            // Then
            assertThat(result).isNotNull();
            // Documents are now queried via separate endpoint: GET /cases/{id}/groups
        }

        @Test
        @DisplayName("Should convert to response with complete data")
        void convertToResponse_shouldHandleCompleteData() {
            // Given
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.convertToResponse(mockLegalCase);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(CASE_ID);
            assertThat(result.getProfileChecklist()).isNotNull();
            // Document checklist is currently disabled in the service
            assertThat(result.getDocumentChecklist()).isNull();
            // Documents are now queried via separate endpoint: GET /cases/{id}/groups
        }

        @Test
        @DisplayName("Should convert to simple response")
        void convertToSimpleResponse_shouldCreateSimplifiedView() {
            // Given
            when(legalCaseRepository.getDocumentCountByCaseId(CASE_ID)).thenReturn(5L);

            // When
            SimpleLegalCaseResponse result = caseService.convertToSimpleResponse(mockLegalCase);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(CASE_ID);
            assertThat(result.getClientName()).isEqualTo(CLIENT_NAME);
            assertThat(result.getDocumentsCount()).isEqualTo(5L);
        }

        @Test
        @DisplayName("Should handle null document count")
        void convertToSimpleResponse_shouldHandleNullDocumentCount() {
            // Given
            when(legalCaseRepository.getDocumentCountByCaseId(CASE_ID)).thenReturn(null);

            // When
            SimpleLegalCaseResponse result = caseService.convertToSimpleResponse(mockLegalCase);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getDocumentsCount()).isNull();
        }

    }

    @Nested
    @DisplayName("Document Checklist Tests")
    class DocumentChecklistTests {

        @Test
        @DisplayName("Should build document checklist for tourist visa")
        void buildDocumentChecklist_shouldCreateChecklistForTouristVisa() {
            // Given
            mockLegalCase.setVisaType(VisaType.VISITOR_VISA);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.convertToResponse(mockLegalCase);

            // Then
            // Document checklist is currently disabled in the service
            assertThat(result.getDocumentChecklist()).isNull();
            // Documents are now queried via separate endpoint: GET /cases/{id}/groups
        }

        @Test
        @DisplayName("Should handle null visa type in checklist")
        void buildDocumentChecklist_shouldHandleNullVisaType() {
            // Given
            mockLegalCase.setVisaType(null);
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.convertToResponse(mockLegalCase);

            // Then
            // Document checklist is currently disabled in the service
            assertThat(result.getDocumentChecklist()).isNull();
            // Verify case is still handled properly with null visa type
            assertThat(result.getVisaType()).isNull();
            // Documents are now queried via separate endpoint: GET /cases/{id}/groups
        }

        @Test
        @DisplayName("Should handle response conversion with profile")
        void buildDocumentChecklist_shouldHandleResponseConversion() {
            // Given
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.convertToResponse(mockLegalCase);

            // Then
            // Document checklist is currently disabled in the service
            assertThat(result.getDocumentChecklist()).isNull();
            // Documents are now queried via separate endpoint: GET /cases/{id}/groups
        }

    }

    @Nested
    @DisplayName("Multi-Tenant Isolation Tests")
    class MultiTenantIsolationTests {

        @Test
        @DisplayName("Should verify workspace context in all repository calls")
        void shouldUseWorkspaceContextInAllOperations() {
            // Given
            when(legalCaseRepository.save(any(LegalCase.class))).thenAnswer(invocation -> {
                LegalCase savedCase = invocation.getArgument(0);
                savedCase.setId(CASE_ID);
                return savedCase;
            });
            when(profileService.getOrCreateProfile(anyString())).thenReturn(mockProfile);
            lenient().when(workspaceMemberClient.getWorkspaceMember(WORKSPACE_ID, "advisor-123"))
                .thenReturn(createWorkspaceMemberDetails("advisor-123", "ADVISOR"));

            // When
            caseService.createEmptyCase("Test", "Desc", REF_NO, "profile-123", CLIENT_ID, CLIENT_NAME,
                    "test@example.com", "USA", LocalDateTime.now(), VisaType.VISITOR_VISA, "advisor-123", null);

            // Then
            // Verify workspace context is available during the operation
            assertThat(ContextUtils.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
            verify(legalCaseRepository).save(argThat(legalCase -> legalCase.getClientName().equals(CLIENT_NAME)));
        }

        @Test
        @DisplayName("Should maintain workspace context through transactional operations")
        void shouldMaintainWorkspaceContextInTransactions() {
            // Given
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
            when(legalCaseRepository.save(any(LegalCase.class))).thenReturn(mockLegalCase);

            // When
            caseService.updateCaseStatus(CASE_ID, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);

            // Then
            assertThat(ContextUtils.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
            verify(legalCaseRepository).save(mockLegalCase);
        }

        @Test
        @DisplayName("Should handle workspace context switch")
        void shouldHandleWorkspaceContextSwitch() {
            // Given - First workspace
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));

            // When - Get case with first workspace
            caseService.findLegalCaseById(CASE_ID);

            // Then
            verify(legalCaseRepository).findById(CASE_ID);

            // Given - Switch to different workspace
            ContextUtils.get().clearAll();
            ContextUtils.set("t-WorkspaceId", DIFFERENT_WORKSPACE_ID);

            // When - Try to get same case with different workspace
            caseService.findLegalCaseById(CASE_ID);

            // Then - Repository should still be called (filter will handle isolation)
            verify(legalCaseRepository, times(2)).findById(CASE_ID);
        }

    }

    @Nested
    @DisplayName("Edge Cases and Error Handling")
    class EdgeCasesTests {

        @Test
        @DisplayName("Should handle response conversion without profile")
        void shouldHandleResponseConversionWithoutProfile() {
            // Given
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.empty());
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.convertToResponse(mockLegalCase);

            // Then
            assertThat(result).isNotNull();
            // Documents are now queried via separate endpoint: GET /cases/{id}/groups
        }

        @Test
        @DisplayName("Should handle empty profile data gracefully")
        void shouldHandleEmptyProfileData() {
            // Given
            // Set empty collections to test the empty data handling path
            mockProfile.setProfileData(new HashMap<>());
            mockProfile.setProfileDummyData(new HashMap<>());

            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When & Then - Should not throw exception
            LegalCaseResponse result = caseService.convertToResponse(mockLegalCase);
            assertThat(result).isNotNull();
            assertThat(result.getProfileData()).isEmpty(); // Empty map instead of null
            // Documents are now queried via separate endpoint: GET /cases/{id}/groups
        }

        @Test
        @DisplayName("Should handle response conversion with profile")
        void shouldHandleResponseConversionWithProfile() {
            // Given
            when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
            when(profileService.buildProfileChecklist(any(), any(), any())).thenReturn(createMockProfileChecklist());

            // When
            LegalCaseResponse result = caseService.convertToResponse(mockLegalCase);

            // Then - Should handle gracefully and continue
            assertThat(result).isNotNull();
            // Document checklist is currently disabled in the service
            assertThat(result.getDocumentChecklist()).isNull();
            // Documents are now queried via separate endpoint: GET /cases/{id}/groups
        }

    }

    // Helper methods for creating test data

    private LegalCase createMockLegalCase() {
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);
        legalCase.setTitle("Test Case");
        legalCase.setDescription("Test description");
        legalCase.setClientName(CLIENT_NAME);
        legalCase.setClientId(CLIENT_ID);
        legalCase.setProfileId("profile-123");
        legalCase.setVisaType(VisaType.VISITOR_VISA);
        legalCase.setTravelDate(LocalDateTime.now().plusDays(7));
        legalCase.setCreatedAt(LocalDateTime.now());
        legalCase.setWorkspaceId(WORKSPACE_ID);
        legalCase.setRefNo(REF_NO);
        return legalCase;
    }

    private Profile createMockProfile() {
        Profile profile = new Profile();
        profile.setId("profile-123");

        Map<String, Object> profileData = new HashMap<>();
        Map<String, Object> personalInfo = new HashMap<>();
        personalInfo.put("firstName", "John");
        personalInfo.put("lastName", "Doe");
        profileData.put("personalInfo", personalInfo);

        profile.setProfileData(profileData);
        profile.setProfileDummyData(new HashMap<>());
        profile.setDummyDataFields(new HashSet<>());
        return profile;
    }

    private ProfileChecklistResponse createMockProfileChecklist() {
        return ProfileChecklistResponse.builder()
            .profileId("profile-123")
            .completionPercentage(50)
            .totalFields(10)
            .completedFields(5)
            .categoryCompletions(Collections.emptyMap())
            .build();
    }

    private WorkspaceMemberDetailsResponse createWorkspaceMemberDetails(String memberId, String role) {
        WorkspaceMemberDetailsResponse response = new WorkspaceMemberDetailsResponse();
        response.setId(memberId);
        response.setWorkspaceId(WORKSPACE_ID);
        response.setRole(role);
        response.setIsActive(true);
        response.setUserId(memberId + "-user");
        response.setEmail(memberId + "@example.com");
        response.setName("Member " + memberId);
        response.setGivenName("Member");
        response.setSurName(memberId);
        return response;
    }

}
