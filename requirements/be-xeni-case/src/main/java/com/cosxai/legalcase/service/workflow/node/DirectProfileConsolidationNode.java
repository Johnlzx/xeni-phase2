package com.cosxai.legalcase.service.workflow.node;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.ProcessingError;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.schema.ComposedSchema;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.service.ProfileDummyDataService;
import com.cosxai.legalcase.util.DeepUnionMergeUtils;
import com.cosxai.legalcase.util.JsonParsingUtils;
import com.cosxai.legalcase.util.ProfileSchemaMergeUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Lightweight consolidation node that merges OCR extracted data directly into profile
 * storage without invoking LLM prompts. Intended for single-document passport workflow.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DirectProfileConsolidationNode extends AbstractWorkflowNode {

    private final ProfileRepository profileRepository;

    private final ObjectMapper objectMapper;

    private final VisaProfileSchemaRegistry schemaRegistry;

    private final ProfileDummyDataService profileDummyDataService;

    @Override
    public void process(DocumentContext context) {
        processWithCompleteManagement(context,
                ProcessingConfiguration.builder()
                    .startStatus(CaseDocument.DocumentStatus.PROFILE_CONSOLIDATING)
                    .successStatus(CaseDocument.DocumentStatus.COMPLETED)
                    .failureStatus(CaseDocument.DocumentStatus.REJECTED)
                    .build());
    }

    @Override
    protected void doProcess(DocumentContext context) {
        Map<String, Object> extracted = resolveExtractedData(context);
        if (extracted == null || extracted.isEmpty()) {
            // Check if this document type allows empty extraction
            // CASE_NOTE and other supporting documents don't require mandatory data
            // extraction
            if (allowsEmptyExtraction(context)) {
                log.info("No extracted data for document type {}, but this is acceptable - skipping consolidation",
                        context.getDocumentType());
                return;
            }
            context.addError(new ProcessingError("DIRECT_CONSOLIDATION_EMPTY_DATA",
                    "No extracted data available for consolidation"));
            return;
        }

        String profileId = context.getProfileId();
        if (profileId == null || profileId.isBlank()) {
            context.addError(
                    new ProcessingError("DIRECT_CONSOLIDATION_NO_PROFILE", "Profile ID is required for consolidation"));
            return;
        }

        Profile profile = profileRepository.findById(profileId)
            .orElseThrow(() -> new ResourceNotFoundException("Profile", "id", profileId));

        JsonNode schemaRoot = resolveSchemaRoot(profile, context);

        // Determine if the current document type is high priority (can overwrite existing
        // data)
        // High priority: PASSPORT, COS, NIC - can overwrite existing values
        // Low priority: CASE_NOTE, etc. - can only fill empty fields, cannot overwrite
        String documentTypeName = context.getDocumentType() != null ? context.getDocumentType().name() : "";
        boolean allowOverwrite = DeepUnionMergeUtils.isHighPriorityDocument(documentTypeName);

        log.debug("Merging document type {} with allowOverwrite={}", documentTypeName, allowOverwrite);

        Map<String, Object> mergedProfile = ProfileSchemaMergeUtils.mergeUsingSchema(profile.getProfileData(),
                extracted, schemaRoot, objectMapper, allowOverwrite);

        // Apply conditional dummy data logic for missing fields
        // Map<String, Object> updatedDummyData =
        // profileDummyDataService.applyConditionalDummyDataForMissingFields(
        // profile, mergedProfile, context.getCaseId());

        profile.setProfileData(mergedProfile);
        // profile.setProfileDummyData(updatedDummyData);
        profile.setLastUpdatedFromDocument(context.getDocumentId());
        profile.setLastConsolidationAt(LocalDateTime.now());

        profileRepository.save(profile);

        // Mark the originating document as active for downstream usage
        activateDocument(context.getDocumentId());

        context.setProfile(mergedProfile);
        context.setExtractedData(extracted);
    }

    @Override
    public boolean canHandle(DocumentContext context) {
        return context.getProfileId() != null;
    }

    @Override
    public int getOrder() {
        return 4; // Runs after typed OCR in streamlined workflow
    }

    private void activateDocument(String documentId) {
        if (documentId == null) {
            return;
        }
        caseDocumentRepository.findById(documentId).ifPresent(document -> {
            if (!Boolean.TRUE.equals(document.getIsActive())) {
                document.setIsActive(true);
                caseDocumentRepository.save(document);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveExtractedData(DocumentContext context) {
        Map<String, Object> extracted = context.getExtractedData();
        if (extracted != null && !extracted.isEmpty()) {
            return extracted;
        }

        Map<String, Object> ocrResponse = JsonParsingUtils.castToMap(context.getMetadata().get("ocr_response"));
        if (ocrResponse != null) {
            Map<String, Object> ocrExtraction = JsonParsingUtils.castToMap(ocrResponse.get("ocr_extraction"));
            Map<String, Object> data = JsonParsingUtils
                .castToMap(ocrExtraction != null ? ocrExtraction.get("extracted_data") : null);
            if (data != null && !data.isEmpty()) {
                return data;
            }
        }

        // Fallback: fetch from persisted document metadata
        if (context.getDocumentId() != null) {
            return caseDocumentRepository.findById(context.getDocumentId()).map(doc -> {
                try {
                    if (doc.getMetadataJson() == null || doc.getMetadataJson().isBlank()) {
                        return Map.<String, Object>of();
                    }
                    return objectMapper.readValue(doc.getMetadataJson(), Map.class);
                }
                catch (Exception e) {
                    log.warn("Failed to parse metadataJson for document {}: {}", doc.getId(), e.getMessage());
                    return Map.<String, Object>of();
                }
            }).orElse(Map.of());
        }

        return Map.of();
    }

    /**
     * Check if the document type allows empty extraction data. Some document types like
     * CASE_NOTE are free-form and may not have structured data to extract.
     */
    private boolean allowsEmptyExtraction(DocumentContext context) {
        if (context.getDocumentType() == null) {
            return false;
        }
        // CASE_NOTE and similar supporting documents don't require mandatory extraction
        return switch (context.getDocumentType()) {
            case CASE_NOTE, ADDITIONAL_DOCUMENT -> true;
            default -> false;
        };
    }

    private JsonNode resolveSchemaRoot(Profile profile, DocumentContext context) {
        try {
            // First try from profile's legal case
            if (profile.getLegalCase() != null && profile.getLegalCase().getVisaType() != null) {
                ComposedSchema schema = schemaRegistry.getSchema(profile.getLegalCase().getVisaType());
                if (schema != null && schema.getJsonSchema() != null && !schema.getJsonSchema().isEmpty()) {
                    return objectMapper.valueToTree(schema.getJsonSchema());
                }
            }

            // Fallback: try from context's case ID
            if (context.getCaseId() != null) {
                return profileRepository.findByCaseIdWithLegalCase(context.getCaseId()).<JsonNode>map(p -> {
                    if (p.getLegalCase() != null && p.getLegalCase().getVisaType() != null) {
                        ComposedSchema schema = schemaRegistry.getSchema(p.getLegalCase().getVisaType());
                        if (schema != null && schema.getJsonSchema() != null && !schema.getJsonSchema().isEmpty()) {
                            return objectMapper.valueToTree(schema.getJsonSchema());
                        }
                    }
                    return null;
                }).orElse(null);
            }

            log.warn("Cannot resolve schema root for profile {} - missing legal case or caseId", profile.getId());
            return null;
        }
        catch (Exception e) {
            log.warn("Failed to resolve schema root for profile {}: {}", profile.getId(), e.getMessage());
            return null;
        }
    }

}
