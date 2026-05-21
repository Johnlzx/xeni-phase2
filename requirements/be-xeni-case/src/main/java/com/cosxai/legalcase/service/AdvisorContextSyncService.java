package com.cosxai.legalcase.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.client.workspace.WorkspaceClient;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceMemberDetailsResponse;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceResponse;
import com.cosxai.legalcase.domain.CaseStatus;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.util.FieldPathParser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Sync service to merge adviser/workspace context into profile.profileData. Only
 * fills/updates fields that are not marked as manual override by users. Also updates
 * profileDummyData to keep dummy data in sync with real data.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdvisorContextSyncService {

    private final LegalCaseRepository legalCaseRepository;

    private final ProfileRepository profileRepository;

    private final WorkspaceClient workspaceClient;

    private final ProfileService profileService;

    private final ProfileDummyDataService profileDummyDataService;

    private final ObjectMapper objectMapper;

    private static final EnumSet<VisaType> VISA_TYPES_WITHOUT_ADVISER = EnumSet.of(VisaType.VISITOR_VISA);

    /**
     * Sync all cases assigned to the member within the workspace. Only syncs
     * READY_TO_FILL cases, CLOSED cases are excluded.
     */
    @Transactional
    public void syncForMember(String workspaceId, String memberId) {
        List<LegalCase> cases = legalCaseRepository.findByWorkspaceIdAndAdvisorMemberIdAndStatus(workspaceId, memberId,
                CaseStatus.READY_TO_FILL);
        if (cases.isEmpty()) {
            log.debug("No READY_TO_FILL cases to sync for member {} in workspace {}", memberId, workspaceId);
            return;
        }

        List<LegalCase> casesRequiringSync = cases.stream()
            .filter(this::requiresImmigrationAdviser)
            .collect(Collectors.toList());
        if (casesRequiringSync.isEmpty()) {
            log.debug("No cases require immigration adviser sync for member {} in workspace {}", memberId, workspaceId);
            return;
        }

        WorkspaceMemberDetailsResponse member;
        try {
            member = workspaceClient.getWorkspaceMember(workspaceId, memberId);
        }
        catch (Exception e) {
            log.warn("Failed to fetch workspace member {} in workspace {}: {}", memberId, workspaceId, e.getMessage());
            return;
        }

        for (LegalCase lc : casesRequiringSync) {
            try {
                syncSingleCase(lc, member);
            }
            catch (Exception e) {
                log.warn("Adviser context sync failed for case {}: {}", lc.getId(), e);
            }
        }
    }

    /**
     * Sync all cases in a workspace that have an advisor assigned. Used when workspace
     * information (name, address, regulatory details) changes. Only syncs workspace-level
     * fields, does NOT update member personal information. Only syncs READY_TO_FILL
     * cases, CLOSED cases are excluded.
     */
    @Transactional
    public void syncForWorkspace(String workspaceId) {
        List<LegalCase> cases = legalCaseRepository.findByWorkspaceIdWithAdvisorAndStatus(workspaceId,
                CaseStatus.READY_TO_FILL);
        if (cases.isEmpty()) {
            log.debug("No READY_TO_FILL cases with advisor to sync in workspace {}", workspaceId);
            return;
        }

        List<LegalCase> casesRequiringSync = cases.stream()
            .filter(this::requiresImmigrationAdviser)
            .collect(Collectors.toList());
        if (casesRequiringSync.isEmpty()) {
            log.debug("No READY_TO_FILL cases requiring immigration adviser sync in workspace {}", workspaceId);
            return;
        }

        log.info("Syncing {} READY_TO_FILL cases for workspace {} (workspace-level fields only)",
                casesRequiringSync.size(), workspaceId);

        // Fetch workspace info once for all cases
        WorkspaceResponse workspace;
        try {
            workspace = workspaceClient.getWorkspace(workspaceId);
        }
        catch (Exception e) {
            log.error("Failed to fetch workspace {}: {}", workspaceId, e.getMessage());
            return;
        }

        for (LegalCase lc : casesRequiringSync) {
            try {
                syncWorkspaceLevelFields(lc, workspace);
            }
            catch (Exception e) {
                log.warn("Workspace context sync failed for case {} in workspace {}: {}", lc.getId(), workspaceId,
                        e.getMessage());
            }
        }

        log.info("Synced workspace-level fields for {} cases in workspace {}", casesRequiringSync.size(), workspaceId);
    }

    /**
     * Sync only workspace-level fields for a case. Used when workspace information
     * changes (name, address, regulatory details). Does NOT update member personal
     * information (name, email, phone). Updates both profileData and profileDummyData to
     * keep them in sync.
     */
    @Transactional
    public void syncWorkspaceLevelFields(LegalCase legalCase, WorkspaceResponse workspace) {
        if (!requiresImmigrationAdviser(legalCase)) {
            log.debug("Skipping workspace-level adviser sync for case {} due to visa type {}", legalCase.getId(),
                    legalCase.getVisaType());
            return;
        }

        Profile profile = profileRepository.findByCaseId(legalCase.getId())
            .orElseGet(() -> profileService.getOrCreateProfile(legalCase.getId()));

        // Workspace-level organisation fields
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.companyName", workspace.getName());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.regulationBody", workspace.getRegulatoryBody());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.registrationNumber",
                workspace.getRegistrationNumber());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.notRegulatedAndNotExemptReason",
                workspace.getRegulatoryExemptionReason());

        // Address fields from workspace
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.address.addressLine1", workspace.getAddressLine1());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.address.addressLine2", workspace.getAddressLine2());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.address.townOrCity", workspace.getTownOrCity());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.address.postCode", workspace.getPostcode());
        // Default country to United Kingdom if empty
        String country = "United Kingdom"; // Default; workspace currently does not store
                                           // country
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.address.country", country);

        // Update dummy data to keep in sync with real data
        updateProfileDummyData(legalCase.getId(), profile);

        profileRepository.save(profile);
    }

    /**
     * Sync a single case with provided member/workspace snapshot. Uses workspace info
     * embedded in member response (legacy method). Updates both profileData and
     * profileDummyData to keep them in sync.
     */
    @Transactional
    public void syncSingleCase(LegalCase legalCase, WorkspaceMemberDetailsResponse member)
            throws JsonProcessingException {

        if (!requiresImmigrationAdviser(legalCase)) {
            log.debug("Skipping adviser sync for case {} due to visa type {}", legalCase.getId(),
                    legalCase.getVisaType());
            return;
        }

        log.debug("syncSingleCase:{}", objectMapper.writeValueAsString(member));

        Profile profile = profileRepository.findByCaseId(legalCase.getId())
            .orElseGet(() -> profileService.getOrCreateProfile(legalCase.getId()));

        // Ensure hasAdviser is true when advisor is assigned
        upsertIfAllowed(profile, "immigrationAdviser.hasAdviser", Boolean.TRUE);

        // Adviser details from member
        String givenName = resolveGivenName(member);
        String familyName = resolveFamilyName(member);
        if (StringUtils.hasText(givenName)) {
            upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.givenName", givenName);
        }
        if (StringUtils.hasText(familyName)) {
            upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.surname", familyName);
        }
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.email", member.getEmail());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.telephone", member.getPhoneNumber());

        // Reference number from legal case
        if (StringUtils.hasText(legalCase.getRefNo())) {
            upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.referenceNumber", legalCase.getRefNo());
        }

        // Workspace-level organisation
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.companyName", member.getWorkspaceName());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.regulationBody",
                member.getWorkspaceRegulatoryBody());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.registrationNumber",
                member.getWorkspaceRegistrationNumber());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.notRegulatedAndNotExemptReason",
                member.getWorkspaceRegulatoryExemptionReason());

        // Address
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.address.addressLine1",
                member.getWorkspaceAddressLine1());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.address.addressLine2",
                member.getWorkspaceAddressLine2());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.address.townOrCity",
                member.getWorkspaceTownOrCity());
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.address.postCode", member.getWorkspacePostcode());
        // Default country to United Kingdom if empty
        String country = "United Kingdom"; // Default; workspace currently does not store
                                           // country
        upsertIfAllowed(profile, "immigrationAdviser.adviserDetails.address.country", country);

        // Update dummy data to keep in sync with real data
        updateProfileDummyData(legalCase.getId(), profile);

        profileRepository.save(profile);
    }

    /**
     * Convenience: Sync a single case by caseId, auto-resolving advisor member.
     */
    @Transactional
    public void syncForCaseId(String caseId) {
        legalCaseRepository.findById(caseId).ifPresent(lc -> {
            if (!requiresImmigrationAdviser(lc)) {
                log.debug("Case {} with visa type {} does not require immigration adviser sync", caseId,
                        lc.getVisaType());
                return;
            }

            String advisorId = lc.getAdvisorMemberId();
            if (advisorId == null || advisorId.isBlank()) {
                log.debug("Case {} has no advisor assigned, skip adviser context init", caseId);
                return;
            }
            try {
                WorkspaceMemberDetailsResponse member = workspaceClient.getWorkspaceMember(lc.getWorkspaceId(),
                        advisorId);
                syncSingleCase(lc, member);
            }
            catch (Exception e) {
                log.warn("Failed to fetch advisor {} for case {}: {}", advisorId, caseId, e.getMessage());
            }
        });
    }

    private String resolveGivenName(WorkspaceMemberDetailsResponse member) {
        String given = normalize(member.getGivenName());
        if (StringUtils.hasText(given)) {
            return given;
        }
        return extractFromFullName(member.getName(), true);
    }

    private String resolveFamilyName(WorkspaceMemberDetailsResponse member) {
        String family = normalize(member.getSurName());
        if (StringUtils.hasText(family)) {
            return family;
        }
        return extractFromFullName(member.getName(), false);
    }

    private String extractFromFullName(String fullName, boolean given) {
        String normalized = normalize(fullName);
        if (!StringUtils.hasText(normalized)) {
            return null;
        }

        String[] parts = normalized.split("\\s+");
        if (parts.length == 1) {
            return parts[0];
        }

        if (given) {
            return String.join(" ", Arrays.copyOf(parts, parts.length - 1)).trim();
        }
        return parts[parts.length - 1];
    }

    private String normalize(String value) {
        return value != null ? value.trim() : null;
    }

    /**
     * Update profile dummy data to keep in sync with real data. This should be called
     * after modifying profileData to ensure dummy data reflects the changes.
     */
    private void updateProfileDummyData(String caseId, Profile profile) {
        try {
            if (profile.getProfileData() != null) {
                java.util.Map<String, Object> dummyData = profileDummyDataService.createDummyDataForProfile(caseId,
                        profile.getProfileData());
                profile.setProfileDummyData(dummyData);
                log.debug("Updated profileDummyData for case: {}", caseId);
            }
        }
        catch (Exception e) {
            log.warn("Failed to update profileDummyData for case {}: {}", caseId, e.getMessage());
        }
    }

    private boolean requiresImmigrationAdviser(LegalCase legalCase) {
        return requiresImmigrationAdviser(legalCase != null ? legalCase.getVisaType() : null);
    }

    private boolean requiresImmigrationAdviser(VisaType visaType) {
        return visaType == null || !VISA_TYPES_WITHOUT_ADVISER.contains(visaType);
    }

    /**
     * Upsert a profile field only if it is not manually overridden and value actually
     * differs.
     */
    @SuppressWarnings("unchecked")
    private void upsertIfAllowed(Profile profile, String fieldPath, Object newValue) {
        if (newValue == null)
            return;
        if (profile.isManualOverrideField(fieldPath)) {
            return; // Respect user edits
        }
        Object current;
        try {
            current = FieldPathParser.getValue(profile.getProfileData(), fieldPath);
        }
        catch (Exception e) {
            current = null;
        }
        if (Objects.equals(current, newValue)) {
            return; // No change
        }
        try {
            // Update profileData only; profileDummyData merges on read
            FieldPathParser.setValue(profile.getProfileData(), fieldPath, newValue);
            // Remove dummy markers if any on this path
            profile.removeDummyFieldsForPath(fieldPath);
        }
        catch (Exception e) {
            log.debug("Failed to set field {}: {}", fieldPath, e.getMessage());
        }
    }

}
