package com.cosxai.legalcase.service.impl;

import com.cosxai.core.common.exception.ConflictException;
import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.dto.checklist.*;
import com.cosxai.legalcase.enums.*;
import com.cosxai.legalcase.repository.AssessmentQuestionRepository;
import com.cosxai.legalcase.repository.CaseChecklistRepository;
import com.cosxai.legalcase.repository.ChecklistSectionRepository;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.SectionEvidenceRepository;
import com.cosxai.legalcase.schema.SectionDocumentMappingRegistry;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.ChecklistService;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.util.JsonSchemaValidator;
import com.cosxai.legalcase.util.SchemaDocTypeResolver;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Implementation of ChecklistService. Manages case checklists, sections, completion
 * tracking, and section evidence (document references).
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class ChecklistServiceImpl implements ChecklistService {

    private final CaseChecklistRepository checklistRepository;

    private final ChecklistSectionRepository sectionRepository;

    private final SectionEvidenceRepository evidenceRepository;

    private final DocumentGroupRepository documentGroupRepository;

    private final AssessmentQuestionRepository assessmentQuestionRepository;

    private final CaseService caseService;

    private final ProfileService profileService;

    private final VisaProfileSchemaRegistry schemaRegistry;

    private final JsonSchemaValidator jsonSchemaValidator;

    private final SectionDocumentMappingRegistry sectionMappingRegistry;

    private final ObjectMapper objectMapper;

    @Override
    public ChecklistResponse getChecklist(String caseId) {
        var legalCase = caseService.findLegalCaseById(caseId);
        var checklist = checklistRepository.findByCaseId(caseId).orElseGet(() -> createChecklist(legalCase));

        var assessmentSummary = buildAssessmentSummary(legalCase);
        var schemaSummaries = checklist.getSections()
            .stream()
            .map(section -> buildSectionSummary(section, legalCase))
            .toList();

        var allSummaries = new ArrayList<ChecklistSectionSummary>();
        allSummaries.add(assessmentSummary);
        allSummaries.addAll(schemaSummaries);

        int completedSections = (int) allSummaries.stream().filter(s -> s.status() == SectionStatus.COMPLETE).count();

        int totalFieldsAll = allSummaries.stream().mapToInt(ChecklistSectionSummary::totalFields).sum();
        int completedFieldsAll = allSummaries.stream().mapToInt(ChecklistSectionSummary::completedFields).sum();
        var overallCompletion = totalFieldsAll > 0 ? BigDecimal.valueOf(completedFieldsAll)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(totalFieldsAll), 0, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        return new ChecklistResponse(checklist.getId(), caseId, checklist.getStatus(), overallCompletion,
                allSummaries.size(), completedSections, allSummaries);
    }

    @Override
    public SectionDetailResponse getSectionDetail(String caseId, String sectionKey) {
        var legalCase = caseService.findLegalCaseById(caseId);
        var checklist = checklistRepository.findByCaseId(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist", "caseId", caseId));
        var section = sectionRepository.findByChecklistIdAndSectionKey(checklist.getId(), sectionKey)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist section", "sectionKey", sectionKey));

        var sectionSchema = buildSectionSchema(legalCase, section);
        var sectionData = extractSectionData(legalCase, section);

        var rawMissingInfos = jsonSchemaValidator.findAllMissingRequiredFieldsRecursively(sectionSchema, sectionData);
        var missingFieldInfos = filterToRequiredAncestorPaths(rawMissingInfos, sectionSchema, sectionData);
        var missingFields = missingFieldInfos.stream().map(JsonSchemaValidator.MissingFieldInfo::getFieldPath).toList();

        var allFieldPaths = collectFieldPaths(sectionSchema, "");
        var requiredFieldPaths = collectRequiredFieldPaths(sectionSchema, "");

        int completedFields = countFilledRequiredFields(sectionSchema, sectionData);
        int fieldsNeeded = missingFieldInfos.size();
        int totalFields = completedFields + fieldsNeeded;
        var completionPercentage = totalFields > 0 ? BigDecimal.valueOf(completedFields)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(totalFields), 0, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        var status = computeSectionStatus(section, completedFields, totalFields, fieldsNeeded);

        var docRefs = section.getEvidence().stream().map(this::toDocRefDto).toList();

        return new SectionDetailResponse(sectionKey, section.getSectionTitle(), section.getSectionOrder(), status,
                completionPercentage, totalFields, completedFields, sectionSchema, sectionData, missingFields,
                requiredFieldPaths, allFieldPaths, docRefs, fieldsNeeded, "remaining");
    }

    @Override
    public AddReferenceResponse addReference(String caseId, String sectionKey, String documentId) {
        var checklist = checklistRepository.findByCaseId(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist", "caseId", caseId));
        var section = sectionRepository.findByChecklistIdAndSectionKey(checklist.getId(), sectionKey)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist section", "sectionKey", sectionKey));

        var group = documentGroupRepository.findById(documentId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "documentId", documentId));

        if (evidenceRepository.existsBySectionIdAndDocumentId(section.getId(), documentId)) {
            throw new IllegalStateException(
                    "Document " + documentId + " is already referenced in section " + sectionKey);
        }

        var uploadedAt = group.getCreatedAt() != null ? group.getCreatedAt().toInstant(ZoneOffset.UTC) : Instant.now();
        var docTypeStr = group.getDocumentType() != null ? group.getDocumentType().name() : "UNKNOWN";
        var documentName = resolveGroupDocumentName(group);

        var evidence = new SectionEvidence();
        evidence.setDocumentId(documentId);
        evidence.setDocumentName(documentName);
        evidence.setDocumentType(docTypeStr);
        evidence.setAnalysisStatus(DocumentAnalysisStatus.PENDING);
        evidence.setUploadedAt(uploadedAt);
        section.addEvidence(evidence);
        sectionRepository.save(section);

        log.info("Added document reference {} to section {} of case {}", documentId, sectionKey, caseId);

        var displayName = resolveDisplayName(docTypeStr, documentName);
        return new AddReferenceResponse(sectionKey, documentId, documentName, docTypeStr, displayName,
                DocumentAnalysisStatus.PENDING, "Document added as reference. Click Re-analyze to extract data.");
    }

    @Override
    public ManageReferenceResponse manageReference(String caseId, String sectionKey, String documentId) {
        var checklist = checklistRepository.findByCaseId(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist", "caseId", caseId));
        var section = sectionRepository.findByChecklistIdAndSectionKey(checklist.getId(), sectionKey)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist section", "sectionKey", sectionKey));

        var evidence = evidenceRepository.findBySectionIdAndDocumentId(section.getId(), documentId)
            .orElseThrow(() -> new ResourceNotFoundException("Section evidence", "documentId", documentId));

        return switch (evidence.getAnalysisStatus()) {
            case ANALYZED -> {
                evidence.setAnalysisStatus(DocumentAnalysisStatus.STALE);
                evidenceRepository.save(evidence);
                log.info("Unlinked document {} from section {} of case {}", documentId, sectionKey, caseId);
                yield new ManageReferenceResponse(sectionKey, documentId, DocumentAnalysisStatus.STALE, false,
                        "Document unlinked. Click Re-analyze to re-extract data.");
            }
            case PENDING -> {
                section.removeEvidenceByDocumentId(documentId);
                sectionRepository.save(section);
                log.info("Removed document reference {} from section {} of case {}", documentId, sectionKey, caseId);
                yield new ManageReferenceResponse(sectionKey, documentId, null, true, "Document reference removed.");
            }
            case STALE -> {
                evidence.setAnalysisStatus(DocumentAnalysisStatus.ANALYZED);
                evidenceRepository.save(evidence);
                log.info("Recover analyzed document {} from section {} of case {}", documentId, sectionKey, caseId);
                yield new ManageReferenceResponse(sectionKey, documentId, DocumentAnalysisStatus.ANALYZED, false,
                        "Document recover analyzed.");
            }
        };
    }

    @Override
    @SuppressWarnings("unchecked")
    public void generateSections(String caseId) {
        var legalCase = caseService.findLegalCaseById(caseId);
        var checklist = checklistRepository.findByCaseId(caseId).orElseGet(() -> createChecklist(legalCase));

        // Idempotent: skip if sections already exist
        if (!checklist.getSections().isEmpty()) {
            log.info("Sections already exist for case {}, skipping generation", caseId);
            return;
        }

        if (legalCase.getVisaType() == null) {
            log.warn("No visa type set for case {}, cannot generate sections", caseId);
            return;
        }

        var composedSchema = schemaRegistry.getSchemaOrThrow(legalCase.getVisaType());
        var fullSchema = composedSchema.getJsonSchema();
        var properties = (Map<String, Object>) fullSchema.get("properties");
        if (properties == null || properties.isEmpty()) {
            log.warn("No properties in schema for visa type {}", legalCase.getVisaType());
            return;
        }

        // Group properties by x-section
        var sectionGroups = new LinkedHashMap<String, SectionGroup>();
        for (var entry : properties.entrySet()) {
            var moleculeKey = entry.getKey();
            if (!(entry.getValue() instanceof Map<?, ?> propMap)) {
                continue;
            }
            var xSection = (String) propMap.get("x-section");
            var xSectionTitle = (String) propMap.get("x-sectionTitle");
            var xSectionOrder = propMap.get("x-sectionOrder");
            if (xSection == null) {
                continue;
            }
            int order = xSectionOrder instanceof Number n ? n.intValue() : 99;
            sectionGroups.computeIfAbsent(xSection, k -> new SectionGroup(k, xSectionTitle, order, new ArrayList<>()))
                .molecules()
                .add(moleculeKey);
        }

        // Sort by order and create section entities
        var sorted = sectionGroups.values().stream().sorted(Comparator.comparingInt(SectionGroup::order)).toList();
        for (var group : sorted) {
            var section = new ChecklistSection();
            section.setSectionKey(group.key());
            section.setSectionTitle(group.title());
            section.setSectionOrder(group.order());
            section.setMolecules(List.copyOf(group.molecules()));
            section.setCompletionPercentage(BigDecimal.ZERO);
            checklist.addSection(section);
        }

        checklistRepository.save(checklist);
        log.info("Generated {} sections for case {}", sorted.size(), caseId);
    }

    @Override
    public void matchDocumentsToSections(String caseId) {
        var legalCase = caseService.findLegalCaseById(caseId);
        var checklist = checklistRepository.findByCaseId(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist", "caseId", caseId));

        if (legalCase.getVisaType() == null) {
            return;
        }

        var composedSchema = schemaRegistry.getSchemaOrThrow(legalCase.getVisaType());
        JsonNode schemaNode = objectMapper.valueToTree(composedSchema.getJsonSchema());

        // Load MERGED/COMPLETED document groups (logical documents after page merging)
        var readyGroups = documentGroupRepository.findByCaseIdAndStatusIn(caseId,
                List.of(GroupStatus.MERGED, GroupStatus.COMPLETED));

        for (var section : checklist.getSections()) {
            var expectedDocTypes = new LinkedHashSet<DocumentType>();

            // Tier 1: molecule-level x-docTypes from schema definitions
            if (section.getMolecules() != null) {
                for (var moleculeKey : section.getMolecules()) {
                    for (var docType : DocumentType.values()) {
                        var matches = SchemaDocTypeResolver.findMatches(schemaNode, docType.name());
                        for (var match : matches) {
                            if (match.getMountPath() != null && (match.getMountPath().startsWith(moleculeKey + ".")
                                    || match.getMountPath().equals(moleculeKey))) {
                                expectedDocTypes.add(docType);
                            }
                        }
                    }
                }
            }

            // Tier 2: section-level from pre-mapping registry
            var preMappedTypes = sectionMappingRegistry.getDocumentTypes(legalCase.getVisaType(),
                    section.getSectionKey());
            expectedDocTypes.addAll(preMappedTypes);

            // Match document groups to this section
            var existingIds = section.getEvidence()
                .stream()
                .map(SectionEvidence::getDocumentId)
                .collect(Collectors.toSet());

            for (var group : readyGroups) {
                if (existingIds.contains(group.getId())) {
                    continue;
                }
                if (expectedDocTypes.contains(group.getDocumentType())) {
                    // applicant-identity section: only match groups belonging to the
                    // applicant
                    if ("applicant-identity".equals(section.getSectionKey())) {
                        String role = group.getRole();
                        String name = group.getGroupName();
                        boolean isApplicant = (role != null && role.startsWith("applicant"))
                                || (name != null && name.toLowerCase().startsWith("applicant_"));
                        if (!isApplicant) {
                            continue;
                        }
                    }
                    var createdAt = group.getCreatedAt() != null ? group.getCreatedAt().toInstant(ZoneOffset.UTC)
                            : Instant.now();
                    var evidence = new SectionEvidence();
                    evidence.setDocumentId(group.getId());
                    evidence.setDocumentName(resolveGroupDocumentName(group));
                    evidence.setDocumentType(group.getDocumentType().name());
                    evidence.setAnalysisStatus(DocumentAnalysisStatus.PENDING);
                    evidence.setUploadedAt(createdAt);
                    section.addEvidence(evidence);
                    existingIds.add(group.getId());
                    log.debug("Matched group {} ({}) to section {}", group.getId(), group.getDocumentType(),
                            section.getSectionKey());
                }
            }
        }

        checklistRepository.save(checklist);
        log.info("Completed document matching for case {}", caseId);
    }

    @Override
    public void updateSectionCompletion(String caseId, String sectionKey) {
        var legalCase = caseService.findLegalCaseById(caseId);
        var checklist = checklistRepository.findByCaseId(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist", "caseId", caseId));
        var section = sectionRepository.findByChecklistIdAndSectionKey(checklist.getId(), sectionKey)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist section", "sectionKey", sectionKey));

        var sectionSchema = buildSectionSchema(legalCase, section);
        var sectionData = extractSectionData(legalCase, section);

        var rawMissingInfos = jsonSchemaValidator.findAllMissingRequiredFieldsRecursively(sectionSchema, sectionData);
        var missingFieldInfos = filterToRequiredAncestorPaths(rawMissingInfos, sectionSchema, sectionData);
        int completedFields = countFilledRequiredFields(sectionSchema, sectionData);
        int fieldsNeeded = missingFieldInfos.size();
        int totalFields = completedFields + fieldsNeeded;

        var completionPercentage = totalFields > 0 ? BigDecimal.valueOf(completedFields)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(totalFields), 0, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        section.setTotalFields(totalFields);
        section.setCompletedFields(completedFields);
        section.setCompletionPercentage(completionPercentage);
        // Clear transient ANALYZING override now that OCR is done
        if (section.getStatus() == SectionStatus.ANALYZING) {
            section.setStatus(null);
        }
        sectionRepository.save(section);

        log.debug("Updated section {} completion: {}/{} ({}%)", sectionKey, completedFields, totalFields,
                completionPercentage);
    }

    @Override
    public void updateOverallCompletion(String caseId) {
        var checklist = checklistRepository.findByCaseId(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist", "caseId", caseId));

        int totalCompleted = 0;
        int totalFields = 0;
        for (var section : checklist.getSections()) {
            totalCompleted += section.getCompletedFields();
            totalFields += section.getTotalFields();
        }

        var overallCompletion = totalFields > 0 ? BigDecimal.valueOf(totalCompleted)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(totalFields), 2, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        var status = overallCompletion.compareTo(BigDecimal.ZERO) == 0 ? ChecklistStatus.DRAFT
                : overallCompletion.compareTo(BigDecimal.valueOf(100)) >= 0 ? ChecklistStatus.COMPLETE
                        : ChecklistStatus.IN_PROGRESS;

        checklist.setOverallCompletion(overallCompletion);
        checklist.setStatus(status);
        checklistRepository.save(checklist);

        // Sync completion to Profile so /cases/{id} returns the same value
        profileService.getProfileByCaseId(caseId).ifPresent(profile -> {
            int checklistCompletion = overallCompletion.intValue();
            if (profile.getCompletionPercentage() != checklistCompletion) {
                profile.setCompletionPercentage(checklistCompletion);
                profileService.saveProfile(profile);
                log.debug("Synced profile completion to {}% for case {}", checklistCompletion, caseId);
            }
        });

        log.info("Updated overall completion for case {}: {}% ({})", caseId, overallCompletion, status);
    }

    @Override
    public void updateDocumentRefStatus(String caseId, String sectionKey, String documentId,
            DocumentAnalysisStatus status) {
        var checklist = checklistRepository.findByCaseId(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist", "caseId", caseId));
        var section = sectionRepository.findByChecklistIdAndSectionKey(checklist.getId(), sectionKey)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist section", "sectionKey", sectionKey));

        var evidence = evidenceRepository.findBySectionIdAndDocumentId(section.getId(), documentId);
        if (evidence.isEmpty()) {
            return;
        }

        var ev = evidence.get();
        if (status == DocumentAnalysisStatus.ANALYZED) {
            ev.markAnalyzed();
        }
        else {
            ev.setAnalysisStatus(status);
        }
        evidenceRepository.save(ev);

        log.debug("Updated document {} status to {} in section {} of case {}", documentId, status, sectionKey, caseId);
    }

    @Override
    public void setSectionAnalyzingStatus(String caseId, String sectionKey) {
        var checklist = checklistRepository.findByCaseId(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist", "caseId", caseId));
        var section = sectionRepository.findByChecklistIdAndSectionKey(checklist.getId(), sectionKey)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist section", "sectionKey", sectionKey));

        section.setStatus(SectionStatus.ANALYZING);
        sectionRepository.save(section);
        log.debug("Set section {} status to ANALYZING for case {}", sectionKey, caseId);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void clearSectionProfileData(String caseId, List<String> mountPaths) {
        if (mountPaths == null || mountPaths.isEmpty()) {
            return;
        }
        var profile = profileService.getProfileByCaseId(caseId).orElse(null);
        if (profile == null || profile.getProfileData() == null) {
            return;
        }
        var profileData = new LinkedHashMap<>(profile.getProfileData());
        for (String mountPath : mountPaths) {
            var value = profileData.get(mountPath);
            if (value instanceof Map<?, ?> map) {
                profileData.put(mountPath, clearLeafValues((Map<String, Object>) map));
            }
            else if (value != null) {
                profileData.put(mountPath, null);
            }
        }
        profile.setProfileData(profileData);
        profileService.saveProfile(profile);
        log.info("Cleared section profile data for mount paths {} in case {}", mountPaths, caseId);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> clearLeafValues(Map<String, Object> data) {
        var cleared = new LinkedHashMap<String, Object>();
        for (var entry : data.entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> map) {
                cleared.put(entry.getKey(), clearLeafValues((Map<String, Object>) map));
            }
            else if (entry.getValue() instanceof List<?>) {
                cleared.put(entry.getKey(), List.of());
            }
            else {
                cleared.put(entry.getKey(), null);
            }
        }
        return cleared;
    }

    @Override
    public void markSectionRefsAnalyzed(String caseId, String sectionKey) {
        var checklist = checklistRepository.findByCaseId(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist", "caseId", caseId));
        var section = sectionRepository.findByChecklistIdAndSectionKey(checklist.getId(), sectionKey)
            .orElseThrow(() -> new ResourceNotFoundException("Checklist section", "sectionKey", sectionKey));

        int updated = evidenceRepository.markPendingAsAnalyzed(section.getId());
        if (updated > 0) {
            log.debug("Marked {} PENDING evidence as ANALYZED in section {} of case {}", updated, sectionKey, caseId);
        }
    }

    private record SectionGroup(String key, String title, int order, List<String> molecules) {
    }

    // -- Private helpers --

    CaseChecklist createChecklist(LegalCase legalCase) {
        var checklist = new CaseChecklist(legalCase.getId());
        checklist.setStatus(ChecklistStatus.DRAFT);
        checklist.setOverallCompletion(BigDecimal.ZERO);
        return checklistRepository.save(checklist);
    }

    private ChecklistSectionSummary buildAssessmentSummary(LegalCase legalCase) {
        var data = legalCase.getAssessmentData();
        int answeredQuestions = countAnsweredAssessmentQuestions(legalCase, data);
        int totalQuestions = countTotalAssessmentQuestions(legalCase);

        var status = answeredQuestions == 0 ? SectionStatus.NOT_STARTED
                : answeredQuestions >= totalQuestions ? SectionStatus.COMPLETE : SectionStatus.IN_PROGRESS;

        var completionPercentage = totalQuestions > 0 ? BigDecimal.valueOf(answeredQuestions)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(totalQuestions), 0, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        return new ChecklistSectionSummary("case-assessment", "Case Assessment", 0, "ASSESSMENT", status,
                completionPercentage, 0, 0, totalQuestions, answeredQuestions, 0, List.of());
    }

    private int countTotalAssessmentQuestions(LegalCase legalCase) {
        if (legalCase.getVisaType() == null) {
            return 0;
        }
        var visaQuestions = assessmentQuestionRepository
            .findByVisaTypeAndIsActiveTrueOrderByDisplayOrder(legalCase.getVisaType().name());
        var commonQuestions = assessmentQuestionRepository.findByVisaTypeIsNullAndIsActiveTrueOrderByDisplayOrder();
        return (int) (visaQuestions.stream().filter(AssessmentQuestion::isRequired).count()
                + commonQuestions.stream().filter(AssessmentQuestion::isRequired).count());
    }

    private int countAnsweredAssessmentQuestions(LegalCase legalCase, Map<String, Object> data) {
        if (data == null || data.isEmpty() || legalCase.getVisaType() == null) {
            return 0;
        }
        var visaQuestions = assessmentQuestionRepository
            .findByVisaTypeAndIsActiveTrueOrderByDisplayOrder(legalCase.getVisaType().name());
        var commonQuestions = assessmentQuestionRepository.findByVisaTypeIsNullAndIsActiveTrueOrderByDisplayOrder();

        var allQuestions = new ArrayList<AssessmentQuestion>(commonQuestions.size() + visaQuestions.size());
        allQuestions.addAll(commonQuestions);
        allQuestions.addAll(visaQuestions);

        int count = 0;
        for (var question : allQuestions) {
            var value = data.get(question.getQuestionId());
            if (isAnswered(value)) {
                count++;
            }
        }
        return count;
    }

    private boolean isAnswered(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof String s) {
            return !s.isBlank();
        }
        if (value instanceof List<?> list) {
            return !list.isEmpty();
        }
        return true;
    }

    private ChecklistSectionSummary buildSectionSummary(ChecklistSection section, LegalCase legalCase) {
        // Dynamic computation from profileData (same pattern as getSectionDetail)
        var sectionSchema = buildSectionSchema(legalCase, section);
        var sectionData = extractSectionData(legalCase, section);
        var rawMissingInfos = jsonSchemaValidator.findAllMissingRequiredFieldsRecursively(sectionSchema, sectionData);
        var missingFieldInfos = filterToRequiredAncestorPaths(rawMissingInfos, sectionSchema, sectionData);

        int completedFields = countFilledRequiredFields(sectionSchema, sectionData);
        int fieldsNeeded = missingFieldInfos.size();
        int totalFields = completedFields + fieldsNeeded;
        var completionPercentage = totalFields > 0 ? BigDecimal.valueOf(completedFields)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(totalFields), 0, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        var status = computeSectionStatus(section, completedFields, totalFields, fieldsNeeded);

        var docRefs = section.getEvidence().stream().map(this::toDocRefDto).toList();

        return new ChecklistSectionSummary(section.getSectionKey(), section.getSectionTitle(),
                section.getSectionOrder(), "SCHEMA", status, completionPercentage, totalFields, completedFields, 0, 0,
                fieldsNeeded, docRefs);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> buildSectionSchema(LegalCase legalCase, ChecklistSection section) {
        if (legalCase.getVisaType() == null) {
            return Map.of();
        }
        var composedSchema = schemaRegistry.getSchema(legalCase.getVisaType());
        if (composedSchema == null) {
            return Map.of();
        }

        var fullSchema = composedSchema.getJsonSchema();
        var fullProperties = (Map<String, Object>) fullSchema.get("properties");
        if (fullProperties == null) {
            return Map.of();
        }

        // Extract only the molecules that belong to this section
        var sectionProperties = new LinkedHashMap<String, Object>();
        var sectionRequired = new ArrayList<String>();

        if (section.getMolecules() != null) {
            for (var moleculeKey : section.getMolecules()) {
                var prop = fullProperties.get(moleculeKey);
                if (prop != null) {
                    sectionProperties.put(moleculeKey, prop);
                }
            }
        }

        // Build required list from the full schema required array, filtered to section
        // molecules
        var fullRequired = fullSchema.get("required");
        if (fullRequired instanceof List<?> reqList) {
            for (var req : reqList) {
                if (req instanceof String reqStr && sectionProperties.containsKey(reqStr)) {
                    sectionRequired.add(reqStr);
                }
            }
        }

        // Propagate relevant allOf conditionals from parent schema into section
        var sectionAllOf = new ArrayList<Map<String, Object>>();
        if (fullSchema.get("allOf") instanceof List<?> allOfList) {
            for (var item : allOfList) {
                if (item instanceof Map<?, ?> allOfItem) {
                    var itemMap = (Map<String, Object>) allOfItem;
                    if (itemMap.get("then") instanceof Map<?, ?> thenClause) {
                        var thenRequired = ((Map<String, Object>) thenClause).get("required");
                        if (thenRequired instanceof List<?> thenReqList) {
                            for (var req : thenReqList) {
                                if (req instanceof String reqStr && sectionProperties.containsKey(reqStr)) {
                                    sectionAllOf.add(itemMap);
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        }

        var sectionSchema = new LinkedHashMap<String, Object>();
        sectionSchema.put("type", "object");
        sectionSchema.put("title", section.getSectionTitle());
        sectionSchema.put("additionalProperties", false);
        if (!sectionRequired.isEmpty()) {
            sectionSchema.put("required", sectionRequired);
        }
        if (!sectionAllOf.isEmpty()) {
            sectionSchema.put("allOf", sectionAllOf);
        }
        sectionSchema.put("properties", sectionProperties);

        // Copy only definitions referenced by this section's molecules
        var allDefinitions = fullSchema.get("definitions");
        if (allDefinitions instanceof Map<?, ?> allDefs) {
            var referencedDefs = new LinkedHashMap<String, Object>();
            collectReferencedDefinitions(sectionProperties, (Map<String, Object>) allDefs, referencedDefs);
            if (!referencedDefs.isEmpty()) {
                sectionSchema.put("definitions", referencedDefs);
            }
        }

        return sectionSchema;
    }

    /**
     * Recursively collect definitions referenced by the given schema fragment via
     * {@code $ref} pointers.
     */
    @SuppressWarnings("unchecked")
    private void collectReferencedDefinitions(Map<String, Object> schemaFragment, Map<String, Object> allDefinitions,
            Map<String, Object> collected) {
        // Check if this fragment itself has a $ref
        var directRef = schemaFragment.get("$ref");
        if (directRef instanceof String ref && ref.startsWith("#/definitions/")) {
            var defName = ref.substring("#/definitions/".length());
            if (allDefinitions.containsKey(defName) && !collected.containsKey(defName)) {
                var defContent = (Map<String, Object>) allDefinitions.get(defName);
                collected.put(defName, defContent);
                collectReferencedDefinitions(defContent, allDefinitions, collected);
            }
        }

        // Recurse into child values
        for (var value : schemaFragment.values()) {
            if (value instanceof Map<?, ?> map) {
                collectReferencedDefinitions((Map<String, Object>) map, allDefinitions, collected);
            }
            else if (value instanceof List<?> list) {
                for (var item : list) {
                    if (item instanceof Map<?, ?> mapItem) {
                        collectReferencedDefinitions((Map<String, Object>) mapItem, allDefinitions, collected);
                    }
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractSectionData(LegalCase legalCase, ChecklistSection section) {
        var profile = profileService.getProfileByCaseId(legalCase.getId()).orElse(null);
        if (profile == null || profile.getProfileData() == null) {
            return Map.of();
        }

        var profileData = profile.getProfileData();
        var sectionData = new LinkedHashMap<String, Object>();

        if (section.getMolecules() != null) {
            for (var moleculeKey : section.getMolecules()) {
                var value = profileData.get(moleculeKey);
                if (value != null) {
                    sectionData.put(moleculeKey, value);
                }
            }
        }

        return sectionData;
    }

    private SectionStatus computeSectionStatus(ChecklistSection section, int completedFields, int totalFields,
            int fieldsNeeded) {
        if (section.getStatus() == SectionStatus.ANALYZING) {
            return SectionStatus.ANALYZING;
        }
        if (completedFields == 0) {
            return SectionStatus.NOT_STARTED;
        }
        if (fieldsNeeded == 0) {
            return SectionStatus.COMPLETE;
        }
        return SectionStatus.IN_PROGRESS;
    }

    @SuppressWarnings("unchecked")
    private List<String> collectFieldPaths(Map<String, Object> schema, String prefix) {
        var definitions = schema.get("definitions");
        var defMap = definitions instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.<String, Object>of();
        var paths = new ArrayList<String>();
        collectFieldPathsRecursive(schema, prefix, paths, defMap, new HashSet<>());
        return paths;
    }

    @SuppressWarnings("unchecked")
    private void collectFieldPathsRecursive(Map<String, Object> schema, String prefix, List<String> paths,
            Map<String, Object> definitions, Set<String> visitedRefs) {
        var properties = mergeProperties(schema, definitions, visitedRefs);
        if (properties == null) {
            return;
        }

        for (var entry : properties.entrySet()) {
            var fieldPath = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            if (!(entry.getValue() instanceof Map<?, ?> fieldDef)) {
                continue;
            }
            var fieldDefMap = (Map<String, Object>) fieldDef;

            // Resolve $ref to its actual definition
            Map<String, Object> resolved = fieldDefMap;
            String trackedRef = null;
            if (fieldDefMap.containsKey("$ref")) {
                var ref = (String) fieldDefMap.get("$ref");
                if (ref.startsWith("#/definitions/") && !visitedRefs.contains(ref)) {
                    var defName = ref.substring("#/definitions/".length());
                    if (definitions.get(defName) instanceof Map<?, ?> defValue) {
                        resolved = (Map<String, Object>) defValue;
                        trackedRef = ref;
                    }
                }
            }

            // Check if resolved node has nested properties (direct or via allOf)
            if (trackedRef != null) {
                visitedRefs.add(trackedRef);
            }
            var nestedProps = mergeProperties(resolved, definitions, visitedRefs);
            if (nestedProps != null && !nestedProps.isEmpty()) {
                var wrapper = new LinkedHashMap<String, Object>();
                wrapper.put("properties", nestedProps);
                collectFieldPathsRecursive(wrapper, fieldPath, paths, definitions, visitedRefs);
            }
            else {
                paths.add(fieldPath);
            }
            if (trackedRef != null) {
                visitedRefs.remove(trackedRef);
            }
        }
    }

    /**
     * Merge properties from a schema node, handling direct "properties" and "allOf" items
     * (which may contain "$ref" or inline "properties"). Returns null if no properties
     * found (i.e., the node is a leaf type).
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> mergeProperties(Map<String, Object> schema, Map<String, Object> definitions,
            Set<String> visitedRefs) {
        var merged = new LinkedHashMap<String, Object>();

        // Direct properties
        if (schema.get("properties") instanceof Map<?, ?> props) {
            merged.putAll((Map<String, Object>) props);
        }

        // allOf items
        if (schema.get("allOf") instanceof List<?> allOfList) {
            for (var item : allOfList) {
                if (!(item instanceof Map<?, ?>)) {
                    continue;
                }
                var itemMap = (Map<String, Object>) item;

                // allOf item with $ref — resolve and merge its properties
                if (itemMap.containsKey("$ref")) {
                    var ref = (String) itemMap.get("$ref");
                    if (ref.startsWith("#/definitions/") && !visitedRefs.contains(ref)) {
                        var defName = ref.substring("#/definitions/".length());
                        if (definitions.get(defName) instanceof Map<?, ?> resolvedDef) {
                            visitedRefs.add(ref);
                            var resolvedProps = mergeProperties((Map<String, Object>) resolvedDef, definitions,
                                    visitedRefs);
                            if (resolvedProps != null) {
                                merged.putAll(resolvedProps);
                            }
                            visitedRefs.remove(ref);
                        }
                    }
                }

                // allOf item with direct properties
                if (itemMap.get("properties") instanceof Map<?, ?> itemProps) {
                    merged.putAll((Map<String, Object>) itemProps);
                }
            }
        }

        return merged.isEmpty() ? null : merged;
    }

    /**
     * Merge required field names from a schema node, handling direct "required", "allOf"
     * items (which may contain "$ref" or inline "required"), and "if/then" conditionals.
     * When data is provided, if/then conditions are evaluated to include conditional
     * required fields.
     */
    @SuppressWarnings("unchecked")
    private Set<String> mergeRequired(Map<String, Object> schema, Map<String, Object> definitions,
            Set<String> visitedRefs, Map<String, Object> data) {
        var required = new LinkedHashSet<String>();

        // Direct required
        if (schema.get("required") instanceof List<?> reqList) {
            for (var req : reqList) {
                if (req instanceof String s) {
                    required.add(s);
                }
            }
        }

        // if/then conditional required (top-level)
        collectConditionalRequired(schema, data, required);

        // allOf items
        if (schema.get("allOf") instanceof List<?> allOfList) {
            for (var item : allOfList) {
                if (!(item instanceof Map<?, ?>)) {
                    continue;
                }
                var itemMap = (Map<String, Object>) item;

                // allOf item with $ref — resolve and merge its required
                if (itemMap.containsKey("$ref")) {
                    var ref = (String) itemMap.get("$ref");
                    if (ref.startsWith("#/definitions/") && !visitedRefs.contains(ref)) {
                        var defName = ref.substring("#/definitions/".length());
                        if (definitions.get(defName) instanceof Map<?, ?> resolvedDef) {
                            visitedRefs.add(ref);
                            required.addAll(
                                    mergeRequired((Map<String, Object>) resolvedDef, definitions, visitedRefs, data));
                            visitedRefs.remove(ref);
                        }
                    }
                }

                // allOf item with direct required
                if (itemMap.get("required") instanceof List<?> itemReq) {
                    for (var req : itemReq) {
                        if (req instanceof String s) {
                            required.add(s);
                        }
                    }
                }

                // allOf item with if/then conditional required
                collectConditionalRequired(itemMap, data, required);
            }
        }

        return required;
    }

    /**
     * Evaluate if/then conditional required fields. If the data matches the "if"
     * condition, add "then.required" fields to the result set. Supports nested property
     * conditions.
     */
    @SuppressWarnings("unchecked")
    private void collectConditionalRequired(Map<String, Object> schema, Map<String, Object> data,
            Set<String> required) {
        if (data == null || !schema.containsKey("if") || !schema.containsKey("then")) {
            return;
        }
        if (!(schema.get("if") instanceof Map<?, ?> ifClause)) {
            return;
        }
        if (!(((Map<String, Object>) ifClause).get("properties") instanceof Map<?, ?> ifProps)) {
            return;
        }
        boolean matches = matchesIfCondition((Map<String, Object>) ifProps, data);
        if (matches && schema.get("then") instanceof Map<?, ?> thenClause) {
            if (((Map<String, Object>) thenClause).get("required") instanceof List<?> thenReq) {
                for (var req : thenReq) {
                    if (req instanceof String s) {
                        required.add(s);
                    }
                }
            }
        }
    }

    /**
     * Recursively match if-condition properties against data. Handles both flat ({@code {
     * "const": "value" }}) and nested ({@code { "properties": { "subfield": { "const":
     * "value" } } }}) conditions.
     */
    @SuppressWarnings("unchecked")
    private boolean matchesIfCondition(Map<String, Object> ifProps, Map<String, Object> data) {
        for (var entry : ifProps.entrySet()) {
            if (!(entry.getValue() instanceof Map<?, ?> condition)) {
                continue;
            }
            var condMap = (Map<String, Object>) condition;

            var constValue = condMap.get("const");
            if (constValue != null) {
                if (!constValue.equals(data.get(entry.getKey()))) {
                    return false;
                }
                continue;
            }

            if (condMap.get("properties") instanceof Map<?, ?> nestedProps) {
                var nestedData = data.get(entry.getKey());
                if (!(nestedData instanceof Map<?, ?>)) {
                    return false;
                }
                if (!matchesIfCondition((Map<String, Object>) nestedProps, (Map<String, Object>) nestedData)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Count non-empty leaf values in the data that are REQUIRED by the schema. Traverses
     * schema and data together, only counting fields listed in the schema's "required"
     * arrays. For required objects with nested required fields, recurses into the
     * children instead of counting the parent.
     */
    @SuppressWarnings("unchecked")
    private int countFilledRequiredFields(Map<String, Object> sectionSchema, Map<String, Object> sectionData) {
        if (sectionData == null || sectionData.isEmpty()) {
            return 0;
        }
        var definitions = sectionSchema.get("definitions");
        var defMap = definitions instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.<String, Object>of();
        return countFilledRequiredFieldsRecursive(sectionSchema, sectionData, defMap, new HashSet<>());
    }

    @SuppressWarnings("unchecked")
    private int countFilledRequiredFieldsRecursive(Map<String, Object> schema, Map<String, Object> data,
            Map<String, Object> definitions, Set<String> visitedRefs) {
        var properties = mergeProperties(schema, definitions, visitedRefs);
        var required = mergeRequired(schema, definitions, visitedRefs, data);
        if (properties == null || required.isEmpty()) {
            return 0;
        }

        int count = 0;
        for (String reqField : required) {
            Object value = data.get(reqField);
            if (value == null) {
                continue;
            }
            if (!(properties.get(reqField) instanceof Map<?, ?> fieldDef)) {
                continue;
            }

            // Resolve the field's actual schema definition
            var resolved = (Map<String, Object>) fieldDef;
            String trackedRef = null;
            if (resolved.containsKey("$ref")) {
                var ref = (String) resolved.get("$ref");
                if (ref.startsWith("#/definitions/") && !visitedRefs.contains(ref)) {
                    var defName = ref.substring("#/definitions/".length());
                    if (definitions.get(defName) instanceof Map<?, ?> defValue) {
                        resolved = (Map<String, Object>) defValue;
                        trackedRef = ref;
                    }
                }
            }

            if (trackedRef != null) {
                visitedRefs.add(trackedRef);
            }
            var nestedProps = mergeProperties(resolved, definitions, visitedRefs);

            if (value instanceof Map<?, ?> mapValue && nestedProps != null && !nestedProps.isEmpty()) {
                // Required object with nested properties — recurse into children
                var nestedRequired = mergeRequired(resolved, definitions, visitedRefs, (Map<String, Object>) mapValue);
                if (!nestedRequired.isEmpty()) {
                    var wrapper = new LinkedHashMap<String, Object>();
                    wrapper.put("properties", nestedProps);
                    wrapper.put("required", new ArrayList<>(nestedRequired));
                    count += countFilledRequiredFieldsRecursive(wrapper, (Map<String, Object>) mapValue, definitions,
                            visitedRefs);
                }
                else if (countNonEmptyFields((Map<String, Object>) mapValue) > 0) {
                    // Required object with no nested required fields — count as 1
                    // only if it has actual non-empty leaf values
                    count++;
                }
            }
            else if (value instanceof List<?> listValue) {
                if (!listValue.isEmpty()) {
                    count++;
                }
            }
            else if (!isFieldValueEmpty(value)) {
                count++;
            }

            if (trackedRef != null) {
                visitedRefs.remove(trackedRef);
            }
        }
        return count;
    }

    /**
     * Filter missing field infos to only include fields where every ancestor segment is
     * in its parent's "required" array. This excludes missing fields inside optional
     * parents that happen to have data, ensuring fieldsNeeded matches the same
     * required-chain scope as countFilledRequiredFields.
     */
    @SuppressWarnings("unchecked")
    private List<JsonSchemaValidator.MissingFieldInfo> filterToRequiredAncestorPaths(
            List<JsonSchemaValidator.MissingFieldInfo> missingFields, Map<String, Object> sectionSchema,
            Map<String, Object> sectionData) {
        var definitions = sectionSchema.get("definitions");
        var defMap = definitions instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.<String, Object>of();

        return missingFields.stream()
            .filter(field -> isAncestorChainRequired(field.getFieldPath(), sectionSchema, sectionData, defMap))
            .toList();
    }

    /**
     * Check that every non-leaf segment in a field path is required by its parent schema.
     * For example, path "travelHistory.specialCountryTravelHistory.australia" returns
     * false if specialCountryTravelHistory is not in TravelHistory's required array.
     */
    @SuppressWarnings("unchecked")
    private boolean isAncestorChainRequired(String fieldPath, Map<String, Object> sectionSchema,
            Map<String, Object> sectionData, Map<String, Object> definitions) {
        // Split and strip array indices (e.g., "visits[0]" → "visits")
        String[] rawParts = fieldPath.split("\\.");
        var parts = new ArrayList<String>();
        for (var raw : rawParts) {
            parts.add(raw.contains("[") ? raw.substring(0, raw.indexOf("[")) : raw);
        }

        Map<String, Object> currentSchema = sectionSchema;
        Map<String, Object> currentData = sectionData != null ? sectionData : Map.of();
        var visitedRefs = new HashSet<String>();

        // Check each ancestor (all segments except the leaf)
        for (int i = 0; i < parts.size() - 1; i++) {
            String segment = parts.get(i);

            var properties = mergeProperties(currentSchema, definitions, visitedRefs);
            var required = mergeRequired(currentSchema, definitions, visitedRefs, currentData);

            if (properties == null || !required.contains(segment)) {
                return false;
            }

            // Navigate schema into this segment's definition
            if (!(properties.get(segment) instanceof Map<?, ?> fieldDef)) {
                return false;
            }
            var resolved = (Map<String, Object>) fieldDef;
            if (resolved.containsKey("$ref")) {
                var ref = (String) resolved.get("$ref");
                if (ref.startsWith("#/definitions/")) {
                    var defName = ref.substring("#/definitions/".length());
                    if (definitions.get(defName) instanceof Map<?, ?> defValue) {
                        resolved = (Map<String, Object>) defValue;
                    }
                }
            }

            // Build next-level schema from resolved definition
            var nestedProps = mergeProperties(resolved, definitions, visitedRefs);
            if (nestedProps != null) {
                var wrapper = new LinkedHashMap<String, Object>();
                wrapper.put("properties", nestedProps);
                var nestedRequired = mergeRequired(resolved, definitions, visitedRefs, currentData);
                if (!nestedRequired.isEmpty()) {
                    wrapper.put("required", new ArrayList<>(nestedRequired));
                }
                // Carry allOf for conditional required evaluation at next level
                if (resolved.containsKey("allOf")) {
                    wrapper.put("allOf", resolved.get("allOf"));
                }
                currentSchema = wrapper;
            }
            else {
                currentSchema = resolved;
            }

            // Navigate data for conditional required evaluation
            if (currentData.get(segment) instanceof Map<?, ?> nextData) {
                currentData = (Map<String, Object>) nextData;
            }
            else {
                currentData = Map.of();
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private List<String> collectRequiredFieldPaths(Map<String, Object> schema, String prefix) {
        var paths = new ArrayList<String>();
        var properties = (Map<String, Object>) schema.get("properties");
        var required = schema.get("required");
        if (properties == null) {
            return paths;
        }

        var requiredSet = new HashSet<String>();
        if (required instanceof List<?> reqList) {
            for (var req : reqList) {
                if (req instanceof String s) {
                    requiredSet.add(s);
                }
            }
        }

        for (var entry : properties.entrySet()) {
            var fieldPath = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            if (entry.getValue() instanceof Map<?, ?> fieldDef) {
                var type = fieldDef.get("type");
                if ("object".equals(type) && fieldDef.containsKey("properties")) {
                    paths.addAll(collectRequiredFieldPaths((Map<String, Object>) fieldDef, fieldPath));
                }
                else if (requiredSet.contains(entry.getKey())) {
                    paths.add(fieldPath);
                }
            }
        }
        return paths;
    }

    private DocumentRefDto toDocRefDto(SectionEvidence ev) {
        var displayName = resolveDisplayName(ev.getDocumentType(), ev.getDocumentName());
        return new DocumentRefDto(ev.getDocumentId(), ev.getDocumentName(), ev.getDocumentType(), displayName,
                ev.getAnalysisStatus(), ev.getUploadedAt(), ev.getAnalyzedAt());
    }

    private String resolveDisplayName(DocumentType documentType, String fallbackName) {
        if (documentType != null) {
            return documentType.getDisplayName();
        }
        return fallbackName;
    }

    /**
     * Resolve the document name from a DocumentGroup. Prefers mergedDocumentFilename (the
     * actual PDF filename), falls back to displayName.
     */
    private String resolveGroupDocumentName(DocumentGroup group) {
        var merged = group.getMergedDocumentFilename();
        return (merged != null && !merged.isBlank()) ? merged : group.getDisplayName();
    }

    private String resolveDisplayName(String documentTypeStr, String fallbackName) {
        if (documentTypeStr != null) {
            try {
                return DocumentType.valueOf(documentTypeStr).getDisplayName();
            }
            catch (IllegalArgumentException ignored) {
                return documentTypeStr;
            }
        }
        return fallbackName;
    }

    @SuppressWarnings("unchecked")
    private int countNonEmptyFields(Map<String, Object> data) {
        if (data == null || data.isEmpty()) {
            return 0;
        }

        int count = 0;
        for (Object value : data.values()) {
            if (value instanceof Map) {
                count += countNonEmptyFields((Map<String, Object>) value);
            }
            else if (value instanceof List) {
                if (!((List<?>) value).isEmpty()) {
                    count++;
                }
            }
            else if (!isFieldValueEmpty(value)) {
                count++;
            }
        }
        return count;
    }

    private boolean isFieldValueEmpty(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof String s) {
            return s.trim().isEmpty();
        }
        if (value instanceof List<?> list) {
            return list.isEmpty();
        }
        if (value instanceof Map<?, ?> map) {
            return map.isEmpty();
        }
        var stringValue = value.toString().trim();
        return stringValue.isEmpty() || "null".equalsIgnoreCase(stringValue);
    }

}
