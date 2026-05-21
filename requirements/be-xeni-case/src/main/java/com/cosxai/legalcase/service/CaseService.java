package com.cosxai.legalcase.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.client.messaging.dto.EmailDomainResponse;
import com.cosxai.legalcase.client.workspace.WorkspaceClient;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceResponse;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceMemberDetailsResponse;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.dto.*;
import com.cosxai.legalcase.enums.CaseMemberRole;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.specification.LegalCaseSpecifications;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.checkerframework.checker.units.qual.A;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import feign.FeignException;
import org.springframework.util.StringUtils;

/**
 * Service for optimized case creation process
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CaseService {

    private final LegalCaseRepository legalCaseRepository;

    private final CaseDocumentRepository caseDocumentRepository;

    private final DocumentGroupRepository documentGroupRepository;

    private final ProfileRepository profileRepository;

    private final ObjectMapper objectMapper;

    private final ProfileService profileService;

    private final ProfileDummyDataService profileDummyDataService;

    private final WorkspaceClient workspaceMemberClient;

    private final com.cosxai.legalcase.client.workspace.WorkspaceClient workspaceClient;

    private final com.cosxai.legalcase.client.messaging.MessagingClient messagingClient;

    private final CaseRlsService caseRlsService;

    private final SecurityContextService securityContextService;

    private final AdvisorContextSyncService advisorContextSyncService;

    @Transactional
    public LegalCase createEmptyCase(String title, String description, String refNo, String profileId, String clientId,
            String clientName, String clientEmail, String clientNationality, LocalDateTime travelDate,
            VisaType visaType, String advisorMemberId, String assistantMemberId) {
        log.info("Creating empty case with client: {} ({})", clientName, clientEmail);

        // refNo may be provided only at activation step; generate a placeholder when
        // absent
        String normalizedRefNo = StringUtils.hasText(refNo) ? refNo.trim() : null;

        // Avoid deriving title from clientName (may be null in the new two-step flow)
        String effectiveTitle = StringUtils.hasText(title) ? title : "Case (Pending Activation)";

        LegalCase legalCase = new LegalCase(clientId, clientName, clientEmail, clientNationality, profileId,
                effectiveTitle, description, travelDate, visaType);

        String workspaceId = ContextUtils.getWorkspaceId();
        if (!StringUtils.hasText(workspaceId)) {
            throw new IllegalStateException("Workspace context is required for creating a case");
        }

        // Assign creator based on their role to ensure they have access
        String currentMemberId = securityContextService.requireMemberId();
        CaseMemberRole currentRole = securityContextService.requireRole();

        switch (currentRole) {
            case ADMIN:
                // Admin: assign provided advisor or require one, assistant is optional
                if (StringUtils.hasText(advisorMemberId)) {
                    legalCase.setAdvisorMemberId(resolveWorkspaceMemberForRole(workspaceId, advisorMemberId,
                            CaseMemberRole.ADVISOR, CaseMemberRole.ADMIN));
                }
                if (StringUtils.hasText(assistantMemberId)) {
                    legalCase.setAssistantMemberId(
                            resolveWorkspaceMemberForRole(workspaceId, assistantMemberId, CaseMemberRole.ASSISTANT));
                }
                break;
            case ADVISOR:
                // Advisor: auto-assign themselves as advisor, assistant is optional
                legalCase.setAdvisorMemberId(currentMemberId);
                if (StringUtils.hasText(assistantMemberId)) {
                    legalCase.setAssistantMemberId(
                            resolveWorkspaceMemberForRole(workspaceId, assistantMemberId, CaseMemberRole.ASSISTANT));
                }
                break;
            case ASSISTANT:
                // Assistant: auto-assign themselves as assistant, require advisor
                legalCase.setAssistantMemberId(currentMemberId);
                if (StringUtils.hasText(advisorMemberId)) {
                    legalCase.setAdvisorMemberId(resolveWorkspaceMemberForRole(workspaceId, advisorMemberId,
                            CaseMemberRole.ADVISOR, CaseMemberRole.ADMIN));
                }
                break;
            default:
                throw new SecurityException("Unknown role cannot create cases: " + currentRole);
        }

        if (StringUtils.hasText(normalizedRefNo)) {
            // If a refNo is provided during creation, enforce uniqueness
            legalCaseRepository.findByWorkspaceIdAndRefNo(workspaceId, normalizedRefNo).ifPresent(existing -> {
                throw new IllegalArgumentException("Case reference number already exists in this workspace");
            });
            legalCase.setRefNo(normalizedRefNo);
        }

        // Ensure profile_id satisfies NOT NULL constraint in schema. We'll set a
        // temporary
        // placeholder, persist the case, create the real Profile entity, then update the
        // case with the actual profile id.
        if (!StringUtils.hasText(legalCase.getProfileId())) {
            String profilePlaceholder = "PENDING-PROFILE-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            legalCase.setProfileId(profilePlaceholder);
        }
        // A-state: mark as PRE_CREATED so it won't surface in list until activation
        legalCase.setStatus(CaseStatus.PRE_CREATED);
        // Initialize documentation workflow status to COMPLETE (no processing pending
        // yet)
        applyDocumentationStatus(legalCase, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);

        LegalCase savedCase = legalCaseRepository.save(legalCase);
        // Create or fetch the case profile (one-to-one by case id)
        Profile profile = profileService.getOrCreateProfile(savedCase.getId());

        // Synchronize legal_cases.profile_id with the actual profile id
        if (!Objects.equals(savedCase.getProfileId(), profile.getId())) {
            savedCase.setProfileId(profile.getId());
            savedCase = legalCaseRepository.save(savedCase);
        }

        log.info("Empty case created with ID: {}, ref_no: {}", savedCase.getId(), savedCase.getRefNo());

        // Initialize adviser/workspace section if advisor is assigned at creation time
        try {
            advisorContextSyncService.syncForCaseId(savedCase.getId());
        }
        catch (Exception e) {
            log.warn("Failed to initialize adviser context for case {}: {}", savedCase.getId(), e.getMessage());
        }
        return savedCase;
    }

    /**
     * Check if a reference number already exists in the current workspace
     * @param refNo Reference number to check
     * @param excludeCaseId Optional case ID to exclude (for update scenarios)
     * @return true if the refNo is already taken
     */
    @Transactional(readOnly = true)
    public boolean isRefNoDuplicate(String refNo, String excludeCaseId) {
        String workspaceId = ContextUtils.getWorkspaceId();
        if (!StringUtils.hasText(workspaceId)) {
            throw new IllegalStateException("Workspace context is required");
        }
        if (!StringUtils.hasText(refNo)) {
            return false;
        }
        String normalizedRefNo = refNo.trim();
        Optional<LegalCase> existing = legalCaseRepository.findByWorkspaceIdAndRefNo(workspaceId, normalizedRefNo);
        if (existing.isEmpty()) {
            return false;
        }
        // If excludeCaseId is provided, the same case's own refNo is not a duplicate
        return excludeCaseId == null || !existing.get().getId().equals(excludeCaseId);
    }

    public LegalCaseResponse getLegalCase(String caseId) {
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Legal case", "caseId", caseId));
        return convertToResponse(legalCase);
    }

    @Transactional
    public LegalCaseResponse updateLegalCase(String caseId, UpdateLegalCaseRequest request) {
        LegalCase legalCase = findLegalCaseById(caseId);
        String currentMemberId = securityContextService.requireMemberId();
        CaseMemberRole currentRole = securityContextService.requireRole();

        if (request.getTitle() != null) {
            legalCase.setTitle(request.getTitle());
        }

        if (request.getDescription() != null) {
            legalCase.setDescription(request.getDescription());
        }

        if (request.getClientName() != null) {
            legalCase.setClientName(request.getClientName());
        }

        if (request.getClientEmail() != null) {
            legalCase.setClientEmail(request.getClientEmail());
        }

        // Handle refNo update with uniqueness validation
        if (request.getRefNo() != null) {
            String newRefNo = request.getRefNo().trim();
            // Only update if it's different from current refNo
            if (!Objects.equals(legalCase.getRefNo(), newRefNo)) {
                if (StringUtils.hasText(newRefNo)) {
                    // Check uniqueness within the same workspace
                    String workspaceId = legalCase.getWorkspaceId();
                    legalCaseRepository.findByWorkspaceIdAndRefNo(workspaceId, newRefNo).ifPresent(existing -> {
                        if (!existing.getId().equals(legalCase.getId())) {
                            throw new IllegalArgumentException(
                                    "Case reference number '" + newRefNo + "' already exists in this workspace");
                        }
                    });
                    legalCase.setRefNo(newRefNo);
                }
                else {
                    // Allow clearing refNo if empty string provided
                    legalCase.setRefNo(null);
                }
            }
        }

        if (request.getTravelDate() != null) {
            legalCase.setTravelDate(request.getTravelDate());
        }

        // Visa type modification is restricted only after case activation (READY_TO_FILL
        // or later)
        if (request.getVisaType() != null) {
            if (legalCase.getVisaType() != null && isActivated(legalCase.getStatus())) {
                throw new IllegalStateException(
                        "Visa type cannot be modified once set. Use /switch-visa-type endpoint for activation-phase changes.");
            }
            legalCase.setVisaType(request.getVisaType());
            // Update title to reflect the new visa type (same logic as activateCase)
            legalCase.setTitle(Optional.ofNullable(legalCase.getClientName()).orElse(legalCase.getRefNo()) + "'s "
                    + Optional.ofNullable(legalCase.getVisaType()).map(VisaType::getDisplayName).orElse("case"));
        }

        // Handle advisor and assistant assignments (permission validation included)
        handleAdvisorAssignment(legalCase, request.getAdvisorMemberId(), currentRole, currentMemberId);
        handleAssistantAssignment(legalCase, request.getAssistantMemberId(), currentRole, currentMemberId);

        LegalCase updatedCase = legalCaseRepository.save(legalCase);

        // Initialize/refresh adviser context in profile when advisor assignment changes
        try {
            advisorContextSyncService.syncForCaseId(updatedCase.getId());
        }
        catch (Exception e) {
            log.warn("Failed to sync adviser context after update for case {}: {}", updatedCase.getId(),
                    e.getMessage());
        }
        return convertToResponse(updatedCase);
    }

    /**
     * Real-time switch of visa type on the activation page
     * (PRE_CREATED/PENDING_ACTIVATION only)
     */
    @Transactional
    public LegalCaseResponse switchVisaType(String caseId, com.cosxai.legalcase.enums.VisaType visaType) {
        if (visaType == null) {
            throw new IllegalArgumentException("Visa type is required");
        }

        LegalCase legalCase = findLegalCaseById(caseId);

        // Role guard: only ADMIN/ADVISOR can switch visa type during activation
        CaseMemberRole role = securityContextService.requireRole();
        if (!(role == CaseMemberRole.ADMIN || role == CaseMemberRole.ADVISOR)) {
            throw new SecurityException("Only ADMIN or ADVISOR can change visa type");
        }

        // State guard: only before activation or during activation
        if (legalCase.getStatus() == CaseStatus.READY_TO_FILL) {
            throw new IllegalStateException("Visa type can only be changed before activation");
        }

        legalCase.setVisaType(visaType);
        LegalCase saved = legalCaseRepository.save(legalCase);
        log.info("Visa type switched for case {} to {}", caseId, visaType);
        return convertToResponse(saved);
    }

    @Transactional
    public void deleteLegalCase(String caseId) {
        LegalCase legalCase = findLegalCaseById(caseId);
        legalCaseRepository.delete(legalCase);
    }

    /**
     * Transition case from B-state (PENDING_ACTIVATION) to C-state (READY_TO_FILL). Only
     * ADMIN and ADVISOR roles are allowed to activate a case. This method is idempotent -
     * if case is already activated (READY_TO_FILL or beyond), returns success.
     */
    @Transactional
    public LegalCaseResponse activateCase(String caseId, com.cosxai.legalcase.dto.ActivateCaseRequest request) {
        LegalCase legalCase = findLegalCaseById(caseId);

        CaseMemberRole role = securityContextService.requireRole();
        String currentMemberId = securityContextService.requireMemberId();

        // Idempotent: if already activated, return success response
        if (legalCase.getStatus() != CaseStatus.PENDING_ACTIVATION) {
            if (legalCase.getStatus() == CaseStatus.READY_TO_FILL) {
                log.info("Case {} already activated with status: {}, returning success", caseId, legalCase.getStatus());
                return convertToResponse(legalCase);
            }
            throw new IllegalStateException("Case can only be activated from PENDING_ACTIVATION state, current state: "
                    + legalCase.getStatus());
        }

        // Update refNo if provided (activation-time assignment)
        if (request != null && StringUtils.hasText(request.getRefNo())) {
            String workspaceId = legalCase.getWorkspaceId();
            String normalizedRef = request.getRefNo().trim();
            legalCaseRepository.findByWorkspaceIdAndRefNo(workspaceId, normalizedRef).ifPresent(existing -> {
                if (!existing.getId().equals(legalCase.getId())) {
                    throw new IllegalArgumentException("Case reference number already exists in this workspace");
                }
            });
            legalCase.setRefNo(normalizedRef);
        }

        // Update visa type if provided
        legalCase.setVisaType(request.getVisaType());

        // Handle advisor and assistant assignments (permission validation included)
        if (request != null) {
            handleAdvisorAssignment(legalCase, request.getAdvisorMemberId(), role, currentMemberId);
            handleAssistantAssignment(legalCase, request.getAssistantMemberId(), role, currentMemberId);
        }

        legalCase.setStatus(CaseStatus.READY_TO_FILL);
        legalCase.setTitle(Optional.ofNullable(legalCase.getClientName()).orElse(request.getRefNo()) + "'s "
                + Optional.ofNullable(legalCase.getVisaType()).map(VisaType::getDisplayName).orElse("case"));
        LegalCase saved = legalCaseRepository.save(legalCase);
        log.info("Case {} activated: status {} -> {}", caseId, CaseStatus.PENDING_ACTIVATION, CaseStatus.READY_TO_FILL);

        // Initialize adviser/workspace section if advisor is assigned at creation time
        try {
            advisorContextSyncService.syncForCaseId(saved.getId());
        }
        catch (Exception e) {
            log.warn("Failed to initialize adviser context for case {}: {}", saved.getId(), e.getMessage());
        }

        return convertToResponse(saved);
    }

    /**
     * Search legal cases with Row-Level Security filtering Users can only search cases
     * they have access to based on their role and assignments
     */
    public Page<SimpleLegalCaseResponse> searchLegalCases(String searchTerm, Pageable pageable) {
        // Use CaseRlsService to apply RLS filtering
        Page<LegalCase> cases = caseRlsService.searchAccessibleCases(searchTerm, pageable);
        return cases.map(this::convertToSimpleResponse);
    }

    /**
     * List cases for admin/bizops users using Specifications Non-invasive approach -
     * workspace filtering via context manipulation
     * @param workspaceId Workspace ID to filter cases (optional, null for all workspaces)
     * @param searchTerm Optional search term
     * @param pageable Pagination parameters
     * @return Page of admin case responses
     */
    public Page<AdminCaseListResponse> listCasesForAdmin(String workspaceId, String searchTerm, Pageable pageable) {
        Page<LegalCase> cases;

        // Save current workspace context
        String currentWorkspace = ContextUtils.getWorkspaceId();

        try {
            if (workspaceId != null && !workspaceId.trim().isEmpty()) {
                // Admin wants to see specific workspace - set context
                ContextUtils.get().put(ContextUtils.WORKSPACE_ID, workspaceId);
            }
            else {
                // Admin wants to see all workspaces - clear context
                ContextUtils.get().remove(ContextUtils.WORKSPACE_ID);
            }

            // Build specification with READY_TO_FILL status filter
            Specification<LegalCase> spec = Specification.where((root, query, criteriaBuilder) -> criteriaBuilder
                .equal(root.get("status"), CaseStatus.READY_TO_FILL));

            // Add search term if provided
            if (searchTerm != null && !searchTerm.trim().isEmpty()) {
                spec = spec.and(LegalCaseSpecifications.searchByTerm(searchTerm));
            }

            // Now use standard query methods - workspace filtering happens automatically
            cases = legalCaseRepository.findAll(spec, pageable);
        }
        finally {
            // Restore original context
            if (currentWorkspace != null) {
                ContextUtils.get().put(ContextUtils.WORKSPACE_ID, currentWorkspace);
            }
            else {
                ContextUtils.get().remove(ContextUtils.WORKSPACE_ID);
            }
        }

        return cases.map(this::convertToAdminResponse);
    }

    /**
     * Get statistics for admin dashboard
     * @param workspaceId Optional workspace ID to filter statistics
     * @return Statistics response with counts
     */
    public AdminCaseStatisticsResponse getAdminStatistics(String workspaceId) {
        long totalCases;
        long casesInCurrentMonth;

        if (workspaceId != null && !workspaceId.trim().isEmpty()) {
            // Get statistics for specific workspace
            totalCases = legalCaseRepository.countByWorkspaceId(workspaceId);
            casesInCurrentMonth = legalCaseRepository.countByWorkspaceIdAndCurrentMonth(workspaceId);
        }
        else {
            // Get statistics for all workspaces (admin view)
            totalCases = legalCaseRepository.countAllCases();
            casesInCurrentMonth = legalCaseRepository.countAllCasesCurrentMonth();
        }

        // For now, returning a placeholder value
        long totalUsers = 0L;

        return AdminCaseStatisticsResponse.builder()
            .totalCases(totalCases)
            .casesInCurrentMonth(casesInCurrentMonth)
            .workspaceId(workspaceId)
            .build();
    }

    /**
     * Convert LegalCase to admin-specific response
     */
    public AdminCaseListResponse convertToAdminResponse(LegalCase legalCase) {
        // Get document count efficiently without loading all documents
        Long documentsCount = legalCaseRepository.getDocumentCountByCaseId(legalCase.getId());

        // Compute docStatus in real-time from group statuses as fallback for concurrency
        // issues
        CaseDocumentationStatus computedDocStatus = computeDocStatusFromGroups(legalCase.getId());

        // Fetch creator's name from workspace member service
        String creatorName = null;
        if (legalCase.getCreatedBy() != null && legalCase.getWorkspaceId() != null) {
            try {
                WorkspaceMemberDetailsResponse memberDetails = workspaceMemberClient
                    .getWorkspaceMember(legalCase.getWorkspaceId(), legalCase.getCreatedBy());
                if (memberDetails != null) {
                    creatorName = memberDetails.getName();
                }
            }
            catch (FeignException e) {
                log.debug("Unable to fetch creator name for member ID: {} in workspace: {}", legalCase.getCreatedBy(),
                        legalCase.getWorkspaceId());
            }
            catch (Exception e) {
                log.debug("Unexpected error fetching creator name: {}", e.getMessage());
            }
        }

        return AdminCaseListResponse.builder()
            .id(legalCase.getId())
            .title(legalCase.getTitle())
            .createdAt(legalCase.getCreatedAt())
            .createdBy(legalCase.getCreatedBy())
            .createdByName(creatorName)
            .clientName(legalCase.getClientName())
            .refNo(legalCase.getRefNo())
            .mainStatus(legalCase.getStatus())
            .status(computedDocStatus)
            .visaType(legalCase.getVisaType())
            .documentsCount(documentsCount)
            .advisorMemberId(legalCase.getAdvisorMemberId())
            .assistantMemberId(legalCase.getAssistantMemberId())
            .build();
    }

    private void assignWorkspaceMembers(LegalCase legalCase, String advisorMemberId, String assistantMemberId) {
        String currentMemberId = securityContextService.requireMemberId();
        CaseMemberRole currentRole = securityContextService.requireRole();

        // Apply role-based creation permissions
        switch (currentRole) {
            case ADMIN:
                // Admin: advisorMemberId is required, assistantMemberId is optional
                if (advisorMemberId == null || advisorMemberId.trim().isEmpty()) {
                    throw new IllegalArgumentException("Admin must specify an advisor when creating a case");
                }
                break;
            case ADVISOR:
                // Advisor: advisorMemberId auto-filled as current user (read-only),
                // assistantMemberId is optional
                advisorMemberId = currentMemberId;
                break;
            case ASSISTANT:
                // Assistant: advisorMemberId is required, assistantMemberId auto-filled
                // as current user (read-only)
                if (advisorMemberId == null || advisorMemberId.trim().isEmpty()) {
                    throw new IllegalArgumentException("Assistant must specify an advisor when creating a case");
                }
                assistantMemberId = currentMemberId;
                break;
            default:
                throw new SecurityException("Unknown role cannot create cases: " + currentRole);
        }

        String advisorId = resolveWorkspaceMemberForRole(legalCase.getWorkspaceId(), advisorMemberId,
                CaseMemberRole.ADVISOR, CaseMemberRole.ADMIN);
        legalCase.setAdvisorMemberId(advisorId);

        String assistantId = resolveWorkspaceMemberForRole(legalCase.getWorkspaceId(), assistantMemberId,
                CaseMemberRole.ASSISTANT);
        legalCase.setAssistantMemberId(assistantId);
    }

    /**
     * Validate advisor assignment permission for editing
     */
    private void validateAdvisorAssignmentPermission(CaseMemberRole currentRole, String currentMemberId,
            String currentAdvisorId, String newAdvisorId) {
        // If the assignment hasn't actually changed, allow it (no-op)
        if (Objects.equals(currentAdvisorId, newAdvisorId)) {
            return;
        }

        switch (currentRole) {
            case ADMIN:
                // Admin can reassign advisor to anyone or clear it (null allowed for
                // clearing)
                // Note: newAdvisorId can be null to clear the assignment
                break;
            case ADVISOR:
                // Advisor can only assign themselves, not reassign to others or clear
                if (StringUtils.hasText(newAdvisorId)) {
                    // Allow advisor to assign themselves only
                    if (!newAdvisorId.equals(currentMemberId)) {
                        throw new SecurityException(
                                "Advisors can only assign themselves as case advisor, not other advisors");
                    }
                }
                else {
                    // Advisor cannot clear the advisor assignment (newAdvisorId is null
                    // or empty)
                    throw new SecurityException("Advisors cannot remove advisor assignment from a case");
                }
                break;
            case ASSISTANT:
                // Assistant can reassign advisor or clear it (null allowed for clearing)
                // Note: newAdvisorId can be null to clear the assignment
                break;
            default:
                throw new SecurityException("Unknown role cannot edit advisor assignment: " + currentRole);
        }
    }

    /**
     * Validate assistant assignment permission for editing
     */
    private void validateAssistantAssignmentPermission(CaseMemberRole currentRole, String currentMemberId,
            String currentAssistantId, String newAssistantId) {
        // If the assignment hasn't actually changed, allow it (no-op)
        if (Objects.equals(currentAssistantId, newAssistantId)) {
            return;
        }

        switch (currentRole) {
            case ADMIN:
                // Admin can reassign assistant or clear it (null allowed for clearing)
                break;
            case ADVISOR:
                // Advisor can reassign assistant or clear it (null allowed for clearing)
                break;
            case ASSISTANT:
                // Assistant cannot reassign themselves (read-only)
                throw new SecurityException("Assistants cannot reassign their assistance responsibility");
            default:
                throw new SecurityException("Unknown role cannot edit assistant assignment: " + currentRole);
        }
    }

    /**
     * Handle advisor assignment with permission validation and resolution Centralizes the
     * logic shared by updateLegalCase and activateCase
     */
    private void handleAdvisorAssignment(LegalCase legalCase, String requestedAdvisorId, CaseMemberRole currentRole,
            String currentMemberId) {
        if (requestedAdvisorId == null) {
            return; // No update requested
        }

        String currentAdvisorId = legalCase.getAdvisorMemberId();
        String newAdvisorId = StringUtils.hasText(requestedAdvisorId) ? requestedAdvisorId : null;

        // Validate permission (includes no-op check for unchanged assignment)
        validateAdvisorAssignmentPermission(currentRole, currentMemberId, currentAdvisorId, newAdvisorId);

        // Only update if there's an actual change
        if (!Objects.equals(currentAdvisorId, newAdvisorId)) {
            if (newAdvisorId != null) {
                String advisorId = resolveWorkspaceMemberForRole(legalCase.getWorkspaceId(), newAdvisorId,
                        CaseMemberRole.ADVISOR, CaseMemberRole.ADMIN);
                legalCase.setAdvisorMemberId(advisorId);
            }
            else {
                legalCase.setAdvisorMemberId(null);
            }
        }
    }

    /**
     * Handle assistant assignment with permission validation and resolution Centralizes
     * the logic shared by updateLegalCase and activateCase
     */
    private void handleAssistantAssignment(LegalCase legalCase, String requestedAssistantId, CaseMemberRole currentRole,
            String currentMemberId) {
        if (requestedAssistantId == null) {
            return; // No update requested
        }

        String currentAssistantId = legalCase.getAssistantMemberId();
        String newAssistantId = StringUtils.hasText(requestedAssistantId) ? requestedAssistantId : null;

        // Validate permission (includes no-op check for unchanged assignment)
        validateAssistantAssignmentPermission(currentRole, currentMemberId, currentAssistantId, newAssistantId);

        // Only update if there's an actual change
        if (!Objects.equals(currentAssistantId, newAssistantId)) {
            if (newAssistantId != null) {
                String assistantId = resolveWorkspaceMemberForRole(legalCase.getWorkspaceId(), newAssistantId,
                        CaseMemberRole.ASSISTANT);
                legalCase.setAssistantMemberId(assistantId);
            }
            else {
                legalCase.setAssistantMemberId(null);
            }
        }
    }

    /**
     * Resolve workspace member for multiple acceptable roles (OR matching)
     * @param workspaceId Workspace ID
     * @param memberId Member ID to resolve
     * @param expectedRoles Array of acceptable roles (OR matching)
     * @return Resolved member ID
     */
    private String resolveWorkspaceMemberForRole(String workspaceId, String memberId, CaseMemberRole... expectedRoles) {
        if (memberId == null) {
            return null;
        }

        String trimmedId = memberId.trim();
        if (trimmedId.isEmpty()) {
            return null;
        }

        if (expectedRoles == null || expectedRoles.length == 0) {
            throw new IllegalArgumentException("At least one expected role must be provided");
        }

        String effectiveWorkspaceId = workspaceId;
        if (effectiveWorkspaceId == null || effectiveWorkspaceId.isBlank()) {
            effectiveWorkspaceId = ContextUtils.getWorkspaceId();
        }

        if (effectiveWorkspaceId == null || effectiveWorkspaceId.isBlank()) {
            throw new IllegalStateException("Workspace context is required for assigning case members");
        }

        WorkspaceMemberDetailsResponse response;
        response = workspaceMemberClient.getWorkspaceMember(effectiveWorkspaceId, trimmedId);

        if (response.getWorkspaceId() != null && !effectiveWorkspaceId.equals(response.getWorkspaceId())) {
            throw new IllegalArgumentException("Workspace member does not belong to workspace " + effectiveWorkspaceId);
        }

        if (!Boolean.TRUE.equals(response.getIsActive())) {
            throw new IllegalArgumentException("Workspace member is inactive and cannot be assigned");
        }

        // Validate role: must match one of expectedRoles OR be ADMIN (ADMIN can fulfill
        // any role)
        String memberRole = response.getRole();
        if (memberRole == null) {
            throw new IllegalArgumentException("Workspace member has no role assigned");
        }

        // Check if member is ADMIN (can fulfill any role)
        if (CaseMemberRole.ADMIN.getCode().equalsIgnoreCase(memberRole)) {
            return response.getId();
        }

        // Check if member role matches any of the expected roles
        boolean roleMatches = Arrays.stream(expectedRoles)
            .anyMatch(expectedRole -> expectedRole.getCode().equalsIgnoreCase(memberRole));

        if (!roleMatches) {
            String expectedRoleNames = Arrays.stream(expectedRoles)
                .map(CaseMemberRole::getCode)
                .collect(Collectors.joining(", "));
            throw new IllegalArgumentException("Workspace member must have one of roles [" + expectedRoleNames
                    + "] or ADMIN but was " + memberRole);
        }

        return response.getId();
    }

    private CaseMemberSummary buildMemberSummary(String workspaceId, String memberId) {
        if (memberId == null || memberId.isBlank()) {
            return null;
        }

        String effectiveWorkspaceId = workspaceId;
        if (effectiveWorkspaceId == null || effectiveWorkspaceId.isBlank()) {
            effectiveWorkspaceId = ContextUtils.getWorkspaceId();
        }

        if (effectiveWorkspaceId == null || effectiveWorkspaceId.isBlank()) {
            return CaseMemberSummary.builder().workspaceMemberId(memberId).build();
        }

        try {
            WorkspaceMemberDetailsResponse response = workspaceMemberClient.getWorkspaceMember(effectiveWorkspaceId,
                    memberId);
            if (response == null) {
                return CaseMemberSummary.builder().workspaceMemberId(memberId).active(Boolean.FALSE).build();
            }
            return CaseMemberSummary.builder()
                .workspaceMemberId(response.getId())
                .userId(response.getUserId())
                .name(response.getName())
                .email(response.getEmail())
                .role(response.getRole())
                .active(response.getIsActive())
                .assignedAt(null)
                .build();
        }
        catch (FeignException ex) {
            return CaseMemberSummary.builder().workspaceMemberId(memberId).active(Boolean.FALSE).build();
        }
    }

    public LegalCaseResponse convertToResponse(LegalCase legalCase) {
        // Get the profile with merged dummy data for UI display
        Profile profile = profileRepository.findByCaseId(legalCase.getId()).orElse(null);

        Map<String, Object> profileData = new HashMap<>();
        Map<String, Object> profileDummyData = new HashMap<>();
        Set<String> dummyDataFields = new HashSet<>();

        if (profile != null) {
            // Ensure profileDummyData is initialized
            profile.initializeProfileDummyData();
            // Use profileDummyData which contains actual user data merged with selected
            // dummy data
            profileData = profile.getProfileData();
            profileDummyData = profile.getProfileDummyData();
            dummyDataFields = profile.getDummyDataFields();
        }

        // Compute docStatus in real-time from group statuses as fallback for concurrency
        // issues
        CaseDocumentationStatus computedDocStatus = computeDocStatusFromGroups(legalCase.getId());

        LegalCaseResponse response = LegalCaseResponse.builder()
            .id(legalCase.getId())
            .workspaceId(legalCase.getWorkspaceId())
            .title(legalCase.getTitle())
            .description(legalCase.getDescription())
            .profileId(legalCase.getProfileId())
            .clientId(legalCase.getClientId())
            .clientName(legalCase.getClientName())
            .clientEmail(legalCase.getClientEmail())
            .clientNationality(legalCase.getClientNationality())
            .refNo(legalCase.getRefNo())
            .travelDate(legalCase.getTravelDate())
            .visaType(legalCase.getVisaType())
            .mainStatus(legalCase.getStatus())
            .status(computedDocStatus)
            .createdAt(legalCase.getCreatedAt())
            .updatedAt(legalCase.getUpdatedAt())
            // Documents are now queried via separate endpoint: GET /cases/{id}/groups
            .additionalData(legalCase.getAdditionalData())
            .profileData(profileData) // Merged data for UI display
            .profileDummyData(profileDummyData) // Schema dummy data as template
            .dummyDataFields(dummyDataFields)
            .profileChecklist(profileService.buildProfileChecklist(legalCase, profileData, profileDummyData))
            // .documentChecklist(buildDocumentChecklist(legalCase))
            // .advisor(buildMemberSummary(legalCase.getWorkspaceId(),
            // legalCase.getAdvisorMemberId()))
            // .assistant(buildMemberSummary(legalCase.getWorkspaceId(),
            // legalCase.getAssistantMemberId()))
            .advisorMemberId(legalCase.getAdvisorMemberId())
            .assistantMemberId(legalCase.getAssistantMemberId())
            .build();

        return response;
    }

    /**
     * Get case email address for inbound email routing Format:
     * {workspace_domain}+{ref_no}@{email_domain} Example:
     * acme-law+CLIENT-2025-001@ginkgoo.ai
     * @param legalCase Legal case entity
     * @return Email address or null if domain not available
     */
    public String getCaseEmailAddress(LegalCaseResponse legalCase) {
        try {
            if (legalCase.getRefNo() == null || legalCase.getRefNo().isBlank()) {
                log.warn("Case {} has no ref_no, cannot generate email address", legalCase.getId());
                return null;
            }

            // Fetch workspace domain via internal API
            WorkspaceResponse workspace = workspaceClient.getWorkspace(legalCase.getWorkspaceId());
            if (workspace == null || workspace.getDomain() == null) {
                log.warn("Workspace {} has no domain, cannot generate email address for case {}",
                        legalCase.getWorkspaceId(), legalCase.getId());
                return null;
            }

            // Fetch email domain from messaging service
            String emailDomain = "msg.cosx.co"; // fallback default
            try {
                EmailDomainResponse emailDomainResponse = messagingClient.getEmailDomain();
                if (emailDomainResponse != null && emailDomainResponse.getEmailDomain() != null) {
                    emailDomain = emailDomainResponse.getEmailDomain();
                }
            }
            catch (Exception e) {
                log.warn("Failed to fetch email domain from messaging service, using default: {}", emailDomain, e);
            }

            return getCaseEmailAddress(workspace.getDomain(), emailDomain, legalCase.getRefNo());
        }
        catch (Exception e) {
            log.error("Failed to generate email address for case {}: {}", legalCase.getId(), e.getMessage());
            return null;
        }
    }

    /**
     * Generate case email address for inbound email routing Requires workspace.domain to
     * be set
     * @param workspaceDomain Workspace domain (e.g., "acme-law")
     * @param emailDomain Email domain (default: "cosx.co")
     * @return Email address (e.g., "acme-law+CLIENT-2025-001@cosx.co")
     */
    private String getCaseEmailAddress(String workspaceDomain, String emailDomain, String refNo) {
        if (refNo == null || refNo.isBlank()) {
            throw new IllegalStateException("Case reference number not initialized");
        }
        if (workspaceDomain == null || workspaceDomain.isBlank()) {
            throw new IllegalArgumentException("Workspace domain is required");
        }

        String domain = (emailDomain != null && !emailDomain.isBlank()) ? emailDomain : "msg.cosx.co";
        return String.format("%s+%s@%s", workspaceDomain.toLowerCase(), refNo, domain);
    }

    /**
     * Convert LegalCase to simplified response without loading documents
     */
    public SimpleLegalCaseResponse convertToSimpleResponse(LegalCase legalCase) {
        // Get document count efficiently without loading all documents
        Long documentsCount = legalCaseRepository.getDocumentCountByCaseId(legalCase.getId());

        // Compute docStatus in real-time from group statuses as fallback for concurrency
        // issues
        CaseDocumentationStatus computedDocStatus = computeDocStatusFromGroups(legalCase.getId());

        return SimpleLegalCaseResponse.builder()
            .id(legalCase.getId())
            .title(legalCase.getTitle())
            .description(legalCase.getDescription())
            .profileId(legalCase.getProfileId())
            .clientId(legalCase.getClientId())
            .clientName(legalCase.getClientName())
            .clientEmail(legalCase.getClientEmail())
            .clientNationality(legalCase.getClientNationality())
            .refNo(legalCase.getRefNo())
            .mainStatus(legalCase.getStatus())
            .status(computedDocStatus)
            .travelDate(legalCase.getTravelDate())
            .visaType(legalCase.getVisaType())
            .createdAt(legalCase.getCreatedAt())
            .updatedAt(legalCase.getUpdatedAt())
            .documentsCount(documentsCount)
            .advisorMemberId(legalCase.getAdvisorMemberId())
            .assistantMemberId(legalCase.getAssistantMemberId())
            .build();
    }

    public LegalCase findLegalCaseById(String caseId) {
        return legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Legal case", "caseId", caseId));
    }

    /**
     * Find legal case by ID with explicit workspace ID to avoid ThreadLocal pollution.
     *
     * HOTFIX: Use this method when you need to ensure workspace context is correct,
     * especially in async/background processing scenarios where ThreadLocal might be
     * polluted.
     * @param caseId Case ID
     * @param workspaceId Workspace ID
     * @return LegalCase entity
     * @throws ResourceNotFoundException if case not found in the specified workspace
     */
    public LegalCase findLegalCaseByIdAndWorkspaceId(String caseId, String workspaceId) {
        return legalCaseRepository.findByIdAndWorkspaceId(caseId, workspaceId)
            .orElseThrow(() -> new ResourceNotFoundException("Legal case",
                    "caseId=" + caseId + " in workspaceId=" + workspaceId, caseId));
    }

    /**
     * Update case status for processing workflow
     */
    @Transactional
    public void updateCaseStatus(String caseId, CaseDocumentationStatus status) {
        LegalCase legalCase = findLegalCaseById(caseId);
        applyDocumentationStatus(legalCase, status);
        legalCaseRepository.save(legalCase);
        log.info("Case {} documentation status updated to {}", caseId, status);
    }

    /**
     * Update case status with explicit workspace ID to avoid ThreadLocal pollution.
     *
     * HOTFIX: This method ensures workspace context is correct by using explicit
     * workspaceId instead of relying on ThreadLocal, which can be polluted in
     * async/background scenarios.
     * @param caseId Case ID
     * @param workspaceId Workspace ID
     * @param status New documentation status
     */
    @Transactional
    public void updateCaseStatus(String caseId, String workspaceId, CaseDocumentationStatus status) {
        if (!StringUtils.hasText(workspaceId)) {
            throw new IllegalArgumentException("workspaceId is required");
        }

        String prevWorkspace = ContextUtils.getWorkspaceId();
        try {
            // Ensure ThreadLocal workspace matches the explicit workspaceId.
            // This prevents cross-tenant PreUpdate failures when Reactor/async threads
            // carry
            // a different workspace in ContextUtils.
            ContextUtils.get().put(ContextUtils.WORKSPACE_ID, workspaceId);

            LegalCase legalCase = findLegalCaseByIdAndWorkspaceId(caseId, workspaceId);
            applyDocumentationStatus(legalCase, status);
            legalCaseRepository.save(legalCase);
            log.info("Case {} in workspace {} documentation status updated to {}", caseId, workspaceId, status);
        }
        finally {
            if (prevWorkspace != null) {
                ContextUtils.get().put(ContextUtils.WORKSPACE_ID, prevWorkspace);
            }
            else {
                ContextUtils.get().remove(ContextUtils.WORKSPACE_ID);
            }
        }
    }

    private void applyDocumentationStatus(LegalCase legalCase, CaseDocumentationStatus status) {
        legalCase.setDocStatus(status);
        if (status == CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS) {
            legalCase.setDocProcessingStartedAt(LocalDateTime.now());
        }
        else {
            legalCase.setDocProcessingStartedAt(null);
        }
    }

    /**
     * Compute CaseDocumentationStatus in real-time based on group statuses. This is a
     * fallback mechanism to ensure consistency when stored status becomes stale due to
     * concurrent group processing updates.
     *
     * <p>
     * Logic:
     * <ul>
     * <li>If ANY group is CLASSIFYING → CLASSIFYING</li>
     * <li>Else if ANY group is PROCESSING → DOCUMENTATION_IN_PROGRESS</li>
     * <li>Else → DOCUMENTATION_COMPLETE</li>
     * </ul>
     * @param caseId Case ID to compute status for
     * @return Computed CaseDocumentationStatus based on current group states
     */
    public CaseDocumentationStatus computeDocStatusFromGroups(String caseId) {
        // Check CLASSIFYING first (higher priority)
        if (documentGroupRepository.existsClassifyingByCaseId(caseId)) {
            return CaseDocumentationStatus.CLASSIFYING;
        }
        // Then check PROCESSING
        if (documentGroupRepository.existsProcessingByCaseId(caseId)) {
            return CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS;
        }
        // Default: no processing happening
        return CaseDocumentationStatus.DOCUMENTATION_COMPLETE;
    }

    /**
     * Build a document checklist item for a specific document type
     * @param document The case document (can be null if not uploaded)
     * @param docType The document type
     * @param isRequired Whether this document type is required
     * @return DocumentChecklistItem
     */
    private DocumentChecklistResponse.DocumentChecklistItem buildDocumentChecklistItem(CaseDocument document,
            DocumentType docType, boolean isRequired) {
        boolean isUploaded = document != null;
        boolean hasIssues = false;
        boolean isMarkedAsValid = false;
        List<DocumentChecklistResponse.DocumentIssue> issues = new ArrayList<>();

        if (isUploaded) {
            // Parse issues from metadata
            if (document.getMetadataJson() != null) {
                try {
                    Map<String, Object> metadata = objectMapper.readValue(document.getMetadataJson(),
                            new TypeReference<Map<String, Object>>() {
                            });

                    Map<String, Object> analysisResult = (Map<String, Object>) metadata.get("analysis_result");
                    if (analysisResult != null) {
                        List<Map<String, Object>> issuesList = (List<Map<String, Object>>) analysisResult.get("issues");
                        if (issuesList != null && !issuesList.isEmpty()) {
                            hasIssues = true;

                            for (Map<String, Object> issue : issuesList) {
                                issues.add(DocumentChecklistResponse.DocumentIssue.builder()
                                    .issueType(String.valueOf(issue.get("issue_code")))
                                    .description(String.valueOf(issue.get("details")))
                                    .build());
                            }
                        }

                        // Check if marked as valid
                        isMarkedAsValid = Boolean.TRUE.equals(metadata.get("marked_as_valid"));
                    }
                }
                catch (Exception e) {
                    log.warn("Error parsing document metadata for document {}: {}", document.getId(), e.getMessage());
                }
            }
        }

        String actionNeeded = determineActionNeeded(isUploaded, hasIssues, isMarkedAsValid, isRequired);

        return DocumentChecklistResponse.DocumentChecklistItem.builder()
            .documentType(docType)
            .documentDisplayName(docType.getDisplayName())
            .isRequired(isRequired)
            .isUploaded(isUploaded)
            .hasIssues(hasIssues)
            .isMarkedAsValid(isMarkedAsValid)
            .documentId(isUploaded ? document.getId() : null)
            .uploadStatus(isUploaded ? document.getStatus().name() : "NOT_UPLOADED")
            .uploadedAt(isUploaded ? document.getCreatedAt() : null)
            .issues(issues)
            .actionNeeded(actionNeeded)
            .build();
    }

    /**
     * Build a checklist item specifically for Other type documents Each Other document
     * gets its own unique checklist entry with the document title as display name
     * @param document The Other type document
     * @return DocumentChecklistItem
     */
    private DocumentChecklistResponse.DocumentChecklistItem buildOtherDocumentChecklistItem(CaseDocument document) {
        boolean hasIssues = false;
        boolean isMarkedAsValid = false;
        List<DocumentChecklistResponse.DocumentIssue> issues = new ArrayList<>();

        // Parse issues from metadata
        if (document.getMetadataJson() != null) {
            try {
                Map<String, Object> metadata = objectMapper.readValue(document.getMetadataJson(),
                        new TypeReference<Map<String, Object>>() {
                        });

                Map<String, Object> analysisResult = (Map<String, Object>) metadata.get("analysis_result");
                if (analysisResult != null) {
                    List<Map<String, Object>> issuesList = (List<Map<String, Object>>) analysisResult.get("issues");
                    if (issuesList != null && !issuesList.isEmpty()) {
                        hasIssues = true;

                        for (Map<String, Object> issue : issuesList) {
                            issues.add(DocumentChecklistResponse.DocumentIssue.builder()
                                .issueType(String.valueOf(issue.get("issue_code")))
                                .description(String.valueOf(issue.get("details")))
                                .build());
                        }
                    }

                    // Check if marked as valid
                    isMarkedAsValid = Boolean.TRUE.equals(metadata.get("marked_as_valid"));
                }
            }
            catch (Exception e) {
                log.warn("Error parsing document metadata for Other document {}: {}", document.getId(), e.getMessage());
            }
        }

        String actionNeeded = determineActionNeeded(true, hasIssues, isMarkedAsValid, false);

        // Use document title as display name to distinguish between different Other
        // documents
        String displayName = document.getTitle() != null ? document.getTitle() : "Other Document";

        return DocumentChecklistResponse.DocumentChecklistItem.builder()
            .documentType(DocumentType.ADDITIONAL_DOCUMENT)
            .documentDisplayName(displayName) // Use actual document title for uniqueness
            .isRequired(false) // Other documents are always optional
            .isUploaded(true) // This method is only called for uploaded documents
            .hasIssues(hasIssues)
            .isMarkedAsValid(isMarkedAsValid)
            .documentId(document.getId())
            .uploadStatus(document.getStatus().name())
            .uploadedAt(document.getCreatedAt())
            .issues(issues)
            .actionNeeded(actionNeeded)
            .build();
    }

    /**
     * Determine what action is needed for a document
     */
    private String determineActionNeeded(boolean isUploaded, boolean hasIssues, boolean isMarkedAsValid,
            boolean isRequired) {
        if (!isUploaded) {
            return isRequired ? "Upload Required" : "Optional - Not Uploaded";
        }
        if (hasIssues && !isMarkedAsValid) {
            return "Review Required";
        }
        if (isMarkedAsValid) {
            return "Valid";
        }
        return "Under Review";
    }

    /**
     * Get statistics for admin dashboard
     * @param workspaceIdList Workspace ID List
     * @return Statistics response with counts
     */
    public List<AdminCaseStatisticsResponse> getCaseStatistics(List<String> workspaceIdList) {
        if (workspaceIdList.isEmpty()) {
            return List.of();
        }

        // Get statistics for specific workspace
        List<CaseStatistics> caseStatistics = legalCaseRepository.countByWorkspaceIdList(workspaceIdList);
        List<CaseStatistics> casesInCurrentMonth = legalCaseRepository
            .countByWorkspaceIdListAndCurrentMonth(workspaceIdList);

        List<AdminCaseStatisticsResponse> responseList = new ArrayList<>();
        for (String workspaceId : workspaceIdList) {
            AdminCaseStatisticsResponse response = AdminCaseStatisticsResponse.builder()
                .totalCases(0L)
                .casesInCurrentMonth(0L)
                .workspaceId(workspaceId)
                .build();
            caseStatistics.stream()
                .filter(it -> Objects.equals(it.getWorkspaceId(), workspaceId))
                .findFirst()
                .ifPresent(it -> response.setTotalCases(it.getCaseCount()));
            casesInCurrentMonth.stream()
                .filter(it -> Objects.equals(it.getWorkspaceId(), workspaceId))
                .findFirst()
                .ifPresent(it -> response.setCasesInCurrentMonth(it.getCaseCount()));
            responseList.add(response);

        }

        return responseList;
    }

    public Long countAllCases() {
        return legalCaseRepository.countAllCases();
    }

    /**
     * Get available advisor options for case assignment Returns all Admin and Advisor
     * members in the current workspace
     * @return List of workspace members eligible to be advisors
     */
    public List<CaseMemberSummary> getAvailableAdvisors() {
        String workspaceId = securityContextService.requireWorkspaceId();

        try {
            // Get all Admin and Advisor members from the workspace service
            var adminMembers = workspaceMemberClient.getWorkspaceMemberList(workspaceId, "ADMIN", true, 0, 100, "name",
                    "asc");
            var advisorMembers = workspaceMemberClient.getWorkspaceMemberList(workspaceId, "ADVISOR", true, 0, 100,
                    "name", "asc");

            List<CaseMemberSummary> availableAdvisors = new ArrayList<>();

            // Add Admin members
            if (adminMembers != null && adminMembers.getContent() != null) {
                for (var member : adminMembers.getContent()) {
                    availableAdvisors.add(CaseMemberSummary.builder()
                        .workspaceMemberId(member.getId())
                        .userId(member.getUserId())
                        .name(member.getName())
                        .email(member.getEmail())
                        .role(member.getRole())
                        .active(member.getIsActive())
                        .build());
                }
            }

            // Add Advisor members
            if (advisorMembers != null && advisorMembers.getContent() != null) {
                for (var member : advisorMembers.getContent()) {
                    availableAdvisors.add(CaseMemberSummary.builder()
                        .workspaceMemberId(member.getId())
                        .userId(member.getUserId())
                        .name(member.getName())
                        .email(member.getEmail())
                        .role(member.getRole())
                        .active(member.getIsActive())
                        .build());
                }
            }

            // Sort by name for consistent ordering
            availableAdvisors.sort((a, b) -> {
                String nameA = a.getName() != null ? a.getName() : "";
                String nameB = b.getName() != null ? b.getName() : "";
                return nameA.compareToIgnoreCase(nameB);
            });

            return availableAdvisors;

        }
        catch (Exception e) {
            log.error("Failed to fetch available advisors for workspace {}: {}", workspaceId, e.getMessage());
            return Collections.emptyList();
        }
    }

    public List<StatisticsByRoleDto> statisticsManageCaseCount(List<String> memberIdList) {
        if (memberIdList.isEmpty()) {
            return List.of();
        }
        return legalCaseRepository.statisticsManageCaseCount(memberIdList)
            .stream()
            .map(it -> StatisticsByRoleDto.builder()
                .memberId(it.getMemberId())
                .manageCaseCount(it.getManageCaseCount())
                .build())
            .toList();
    }

    /**
     * Get case sync status for desktop app Returns document version and metadata to
     * determine if sync is needed
     * @param caseId Case ID
     * @return Sync status response
     */
    public CaseSyncStatusResponse getCaseSyncStatus(String caseId) {
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new RuntimeException("Case not found: " + caseId));

        List<CaseDocument> documents = caseDocumentRepository.findActiveByCaseId(caseId);

        // Count documents that have been submitted (filter out upload-phase documents)
        int totalDocuments = documents != null
                ? (int) documents.stream().filter(doc -> doc.getStatus().isSubmittedOrBeyond()).count() : 0;

        return CaseSyncStatusResponse.builder()
            .caseId(caseId)
            .refNo(legalCase.getRefNo())
            .documentsVersion(legalCase.getDocumentsVersion())
            .documentsLastModifiedAt(legalCase.getDocumentsLastModifiedAt())
            .totalDocuments(totalDocuments)
            .build();
    }

    /**
     * Check if the case is activated (READY_TO_FILL or later status). Activated cases
     * have restrictions on visa type modification.
     */
    private boolean isActivated(CaseStatus status) {
        return status == CaseStatus.READY_TO_FILL || status == CaseStatus.CLOSED;
    }

}
