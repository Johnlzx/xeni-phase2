package com.cosxai.legalcase.service.workflow.impl;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.dto.preclassify.PersonIdentity;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.schema.SchemaMatchResult;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.DocumentPageService;
import com.cosxai.legalcase.service.PageExtractionService;
import com.cosxai.legalcase.service.ProcessingStatusStreamer;
import com.cosxai.legalcase.service.workflow.node.DirectProfileConsolidationNode;
import com.cosxai.legalcase.service.workflow.node.PostConsolidationCleanupNode;
import com.cosxai.legalcase.service.workflow.node.TypedOcrProcessingNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Workflow for passport document processing using storage-based page extraction.
 *
 * <p>
 * Extends {@link AbstractDirectWorkflow} with passport-specific configuration and person
 * identity extraction logic. Passport establishes baseline applicant identity for the
 * case profile.
 */
@Slf4j
@Service("passportDirectWorkflow")
public class PassportDirectWorkflow extends AbstractDirectWorkflow {

    public PassportDirectWorkflow(TypedOcrProcessingNode typedOcrProcessingNode,
            DirectProfileConsolidationNode directProfileConsolidationNode,
            PostConsolidationCleanupNode postConsolidationCleanupNode, DocumentGroupService documentGroupService,
            DocumentPageService documentPageService, PageExtractionService pageExtractionService,
            CaseDocumentRepository caseDocumentRepository, StorageClient storageClient,
            ProcessingStatusStreamer processingStatusStreamer) {
        super(typedOcrProcessingNode, directProfileConsolidationNode, postConsolidationCleanupNode,
                documentGroupService, documentPageService, pageExtractionService, caseDocumentRepository, storageClient,
                processingStatusStreamer);
    }

    @Override
    protected DocumentType getDocumentType() {
        return DocumentType.PASSPORT;
    }

    @Override
    protected DocumentType.DocumentCategory getDocumentCategory() {
        return DocumentType.DocumentCategory.IDENTITY;
    }

    @Override
    protected WorkflowType getWorkflowType() {
        return WorkflowType.PASSPORT_DIRECT;
    }

    @Override
    protected List<SchemaMatchResult> getDefaultSchemas() {
        return List.of(new SchemaMatchResult("molecules/Base", 1.0, "Passport identity fields"));
    }

    @Override
    protected List<String> getSectionMountPaths() {
        return List.of("personalDetails", "identityDocuments");
    }

    @Override
    protected String getWorkflowName() {
        return "passport";
    }

    /**
     * Returns "applicant" as the default role for passport documents. Passport uploads
     * are always for the main applicant in the initial case setup.
     */
    @Override
    protected String getDefaultRole() {
        return "applicant";
    }

    /**
     * Creates UNCLASSIFIED group alongside the passport identity group.
     *
     * <p>
     * UNCLASSIFIED group serves as a holding area for pages that cannot be classified
     * during pre-classification. It's created here during initial document upload rather
     * than lazily during pre-classification.
     *
     * <p>
     * Note: CASE_NOTES group is created by CaseNoteDirectWorkflow when case notes are
     * uploaded, not during passport processing.
     */
    @Override
    protected void createAdditionalGroups(DocumentContext context) {
        String caseId = context.getCaseId();
        if (caseId == null) {
            log.debug("No case ID in context, skipping additional group creation");
            return;
        }

        // Create UNCLASSIFIED group (for pre-classification workflow)
        try {
            DocumentGroup unclassifiedGroup = documentGroupService.findOrCreateUnclassifiedGroup(caseId);
            log.info("Created/found UNCLASSIFIED group {} for case {}", unclassifiedGroup.getId(), caseId);
        }
        catch (Exception e) {
            log.warn("Failed to create UNCLASSIFIED group for case {}: {}", caseId, e.getMessage());
            // Non-fatal: will be created lazily during pre-classification if needed
        }
    }

    /**
     * Extracts person identity from the profile data (consolidated by
     * DirectProfileConsolidationNode). This establishes the baseline applicant identity
     * for comparison with future uploads.
     */
    @Override
    protected PersonIdentity extractPersonIdentity(DocumentContext context) {
        // Primary source: profile data (already consolidated by
        // DirectProfileConsolidationNode)
        Map<String, Object> profileData = context.getProfile();
        if (profileData == null || profileData.isEmpty()) {
            log.debug("No profile data available for person identity extraction");
            return null;
        }

        try {
            // Extract identity fields from profile data
            // Profile typically has nested structure like personalDetails.fullName,
            // passportDetails.passportNumber
            String fullName = extractNestedStringField(profileData, "personalDetails.fullNameAsOnPassport",
                    "personalDetails.fullName", "personalDetails.name", "fullName", "name");
            String surname = extractNestedStringField(profileData, "personalDetails.surname",
                    "personalDetails.familyName", "surname");
            String givenNames = extractNestedStringField(profileData, "personalDetails.givenNames",
                    "personalDetails.givenName", "personalDetails.firstName", "givenNames");
            String documentNumber = extractNestedStringField(profileData, "identityDocuments.passport.passportNumber",
                    "passportDetails.passportNumber", "passportNumber", "documentNumber");
            String dateOfBirth = extractNestedStringField(profileData, "personalDetails.dateOfBirth", "dateOfBirth",
                    "dob");
            String nationality = extractNestedStringField(profileData, "personalDetails.nationality",
                    "personalDetails.countryOfNationality", "passportDetails.nationality", "nationality");

            // Build full name if not directly available
            if (fullName == null || fullName.isBlank()) {
                if (givenNames != null && surname != null) {
                    fullName = givenNames.trim() + " " + surname.trim();
                }
                else if (surname != null) {
                    fullName = surname;
                }
                else if (givenNames != null) {
                    fullName = givenNames;
                }
            }

            // Need at least document number or name to create identity
            if ((documentNumber == null || documentNumber.isBlank()) && (fullName == null || fullName.isBlank())) {
                log.debug("Insufficient data for person identity extraction from profile");
                return null;
            }

            PersonIdentity identity = PersonIdentity.builder()
                .personName(fullName)
                .documentNumber(documentNumber)
                .dateOfBirth(dateOfBirth)
                .nationality(nationality)
                .build();

            log.info("Extracted baseline person identity from profile: name={}, docNumber={}", identity.getPersonName(),
                    identity.getDocumentNumber());
            return identity;

        }
        catch (Exception e) {
            log.warn("Failed to extract person identity from profile: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Extract string field from map trying multiple key variants. Supports nested paths
     * with "." notation (e.g., "personalDetails.fullName").
     */
    @SuppressWarnings("unchecked")
    private String extractNestedStringField(Map<String, Object> data, String... keys) {
        for (String key : keys) {
            Object value = data.get(key);
            if (value instanceof String strVal && !strVal.isBlank()) {
                return strVal.trim();
            }
            // Try nested paths (e.g., "personalDetails.fullName")
            if (key.contains(".")) {
                String[] parts = key.split("\\.", 2);
                Object nested = data.get(parts[0]);
                if (nested instanceof Map) {
                    String nestedValue = extractNestedStringField((Map<String, Object>) nested, parts[1]);
                    if (nestedValue != null) {
                        return nestedValue;
                    }
                }
            }
        }
        return null;
    }

}
