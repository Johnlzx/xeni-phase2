package com.cosxai.legalcase.service.impl;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.client.storage.dto.DocumentDetailsRequest;
import com.cosxai.legalcase.domain.AssessmentQuestion;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.domain.SectionEvidence;
import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.dto.checklist.AddReferenceResponse;
import com.cosxai.legalcase.dto.checklist.AssessmentResponse;
import com.cosxai.legalcase.dto.checklist.DocumentRefDto;
import com.cosxai.legalcase.dto.checklist.ManageReferenceResponse;
import com.cosxai.legalcase.dto.checklist.SaveAssessmentRequest;
import com.cosxai.legalcase.dto.checklist.SaveAssessmentResponse;
import com.cosxai.legalcase.enums.AnswerType;
import com.cosxai.legalcase.enums.AssessmentStatus;
import com.cosxai.legalcase.enums.DocumentAnalysisStatus;
import com.cosxai.legalcase.repository.AssessmentQuestionRepository;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.SectionEvidenceRepository;
import com.cosxai.legalcase.service.AssessmentService;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Implementation of AssessmentService. Generates JSON Schema from assessment questions
 * and manages assessment data persistence. Supports AI-powered auto-fill from case note
 * documents.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class AssessmentServiceImpl implements AssessmentService {

    private final CaseService caseService;

    private final LegalCaseRepository legalCaseRepository;

    private final AssessmentQuestionRepository assessmentQuestionRepository;

    private final SectionEvidenceRepository evidenceRepository;

    private final DocumentGroupRepository documentGroupRepository;

    private final PromptExecutionService promptExecutionService;

    private final StorageClient storageClient;

    private final ProfileService profileService;

    private final ObjectMapper objectMapper;

    @Value("${app.prompt.templates.assessment-analyzer:Case Note Assessment Analyzer}")
    private String assessmentAnalyzerPromptName;

    @Value("${app.document.pdf.temporal-url-expiration-seconds:3600}")
    private int temporalUrlExpirationSeconds;

    @Override
    public AssessmentResponse getAssessment(String caseId) {
        var legalCase = caseService.findLegalCaseById(caseId);
        if (legalCase.getVisaType() == null) {
            throw new IllegalStateException("Case does not have a visa type set. Please select a visa type first.");
        }

        var visaType = legalCase.getVisaType();
        var questions = loadQuestionsForVisa(visaType.name());
        var jsonSchema = generateJsonSchema(questions);
        var data = legalCase.getAssessmentData() != null ? legalCase.getAssessmentData() : Map.<String, Object>of();

        int totalQuestions = countRequiredQuestions(questions);
        int answeredQuestions = countAnsweredQuestions(questions, data);
        var completionPercentage = calculateCompletion(answeredQuestions, totalQuestions);
        var status = determineAssessmentStatus(answeredQuestions, totalQuestions);

        var documentRefs = evidenceRepository.findByCaseId(caseId).stream().map(this::toDocRefDto).toList();

        return new AssessmentResponse(caseId, visaType.name(), visaType.getDisplayName(), status, completionPercentage,
                answeredQuestions, totalQuestions, jsonSchema, data, documentRefs);
    }

    @Override
    @Transactional
    public SaveAssessmentResponse saveAssessment(String caseId, SaveAssessmentRequest request) {
        var legalCase = caseService.findLegalCaseById(caseId);
        if (legalCase.getVisaType() == null) {
            throw new IllegalStateException("Case does not have a visa type set. Please select a visa type first.");
        }

        try {
            Map<String, Object> newData = new HashMap<>(request.data());
            String assessmentJson = objectMapper.writeValueAsString(newData);
            legalCaseRepository.updateAssessmentData(caseId, assessmentJson);
        }
        catch (Exception e) {
            throw new IllegalStateException("Failed to serialize assessment data for case " + caseId, e);
        }

        var questions = loadQuestionsForVisa(legalCase.getVisaType().name());
        int totalQuestions = countRequiredQuestions(questions);
        int answeredQuestions = countAnsweredQuestions(questions, request.data());
        var completionPercentage = calculateCompletion(answeredQuestions, totalQuestions);
        var status = determineAssessmentStatus(answeredQuestions, totalQuestions);

        log.info("Assessment saved for case {}: {}/{} questions answered ({}%)", caseId, answeredQuestions,
                totalQuestions, completionPercentage);

        return new SaveAssessmentResponse(caseId, status, completionPercentage, answeredQuestions, totalQuestions);
    }

    @Override
    @Transactional
    public int analyzeAndAutoFillAssessment(String caseId, String documentGroupId) {
        var legalCase = caseService.findLegalCaseById(caseId);

        // Guard: skip if no visa type
        if (legalCase.getVisaType() == null) {
            log.info("Assessment auto-fill skipped for case {}: no visa type set", caseId);
            return 0;
        }

        // Load page images from DocumentGroup's page mappings (not from merged PDF)
        List<FileAttachmentDTO> attachments = loadGroupPageAttachments(documentGroupId);
        if (attachments.isEmpty()) {
            log.warn("Assessment auto-fill skipped for case {}: no page images available for group {}", caseId,
                    documentGroupId);
            return 0;
        }

        int mergedCount = executeAssessmentAnalysis(caseId, attachments, false);

        // Create evidence record only when AI successfully filled questions
        if (mergedCount > 0) {
            createEvidenceFromGroup(caseId, documentGroupId);
        }

        return mergedCount;
    }

    @Override
    @Transactional
    public int executeAssessmentAnalysis(String caseId, List<FileAttachmentDTO> pages, boolean overwrite) {
        var legalCase = caseService.findLegalCaseById(caseId);

        if (legalCase.getVisaType() == null) {
            log.info("Assessment analysis skipped for case {}: no visa type set", caseId);
            return 0;
        }

        var visaType = legalCase.getVisaType();
        var allQuestions = loadQuestionsForVisa(visaType.name());
        if (allQuestions.isEmpty()) {
            log.info("Assessment analysis skipped for case {}: no questions for visa type {}", caseId, visaType);
            return 0;
        }

        // In overwrite mode: analyze ALL questions; otherwise only unanswered
        List<AssessmentQuestion> targetQuestions;
        if (overwrite) {
            targetQuestions = allQuestions;
        }
        else {
            var existingData = legalCase.getAssessmentData() != null ? legalCase.getAssessmentData()
                    : Map.<String, Object>of();
            targetQuestions = allQuestions.stream().filter(q -> !isAnswered(q.getQuestionId(), existingData)).toList();
        }

        if (targetQuestions.isEmpty()) {
            log.info("Assessment analysis skipped for case {}: all {} questions already answered", caseId,
                    allQuestions.size());
            return 0;
        }

        if (pages.isEmpty()) {
            log.warn("Assessment analysis skipped for case {}: no page attachments provided", caseId);
            return 0;
        }

        log.info("Assessment analysis started for case {}: {} target out of {} total questions (overwrite={})", caseId,
                targetQuestions.size(), allQuestions.size(), overwrite);

        String profileDataJson = loadProfileDataJson(caseId);
        Map<String, Object> outputSchema = buildAssessmentOutputSchema(targetQuestions);
        String questionsJson = buildQuestionsJsonForPrompt(targetQuestions);

        Map<String, Object> params = new HashMap<>();
        params.put("profileData", profileDataJson);
        params.put("questionsJson", questionsJson);
        params.put("caseId", caseId);
        params.put("visaType", visaType.getDisplayName());

        try {
            PromptExecution execution = promptExecutionService
                .executePromptWithStructuredOutputs(assessmentAnalyzerPromptName, params, outputSchema, pages, false);

            if (execution == null || !execution.isSuccessful()) {
                String errorMsg = execution != null ? execution.getErrorMessage() : "null execution";
                log.warn("Assessment analysis AI execution failed for case {}: {}", caseId, errorMsg);
                return 0;
            }

            String aiContent = execution.getContent();
            if (aiContent == null || aiContent.isBlank()) {
                log.warn("Assessment analysis returned empty content for case {}", caseId);
                return 0;
            }

            var mergeResult = mergeAiAnswers(legalCase.getAssessmentData(), aiContent, targetQuestions, overwrite);
            if (mergeResult.count() > 0) {
                String assessmentJson = objectMapper.writeValueAsString(mergeResult.mergedData());
                legalCaseRepository.updateAssessmentData(caseId, assessmentJson);
                log.info("Assessment analysis completed for case {}: {} questions updated (overwrite={})", caseId,
                        mergeResult.count(), overwrite);
            }
            else {
                log.info("Assessment analysis completed for case {}: AI could not answer any questions", caseId);
            }

            return mergeResult.count();
        }
        catch (Exception e) {
            log.warn("Assessment analysis failed for case {}: {}", caseId, e.getMessage(), e);
            return 0;
        }
    }

    @Override
    @Transactional
    public AddReferenceResponse addAssessmentReference(String caseId, String documentId) {
        var group = documentGroupRepository.findById(documentId)
            .orElseThrow(() -> new ResourceNotFoundException("DocumentGroup", "documentId", documentId));

        if (evidenceRepository.existsByCaseIdAndDocumentId(caseId, documentId)) {
            throw new IllegalStateException(
                    "Document " + documentId + " is already referenced in assessment for case " + caseId);
        }

        var uploadedAt = group.getCreatedAt() != null ? group.getCreatedAt().toInstant(ZoneOffset.UTC) : Instant.now();
        var docTypeStr = group.getDocumentType() != null ? group.getDocumentType().name() : "UNKNOWN";
        var documentName = resolveGroupDocumentName(group);

        var evidence = new SectionEvidence();
        evidence.setCaseId(caseId);
        evidence.setDocumentId(documentId);
        evidence.setDocumentName(documentName);
        evidence.setDocumentType(docTypeStr);
        evidence.setAnalysisStatus(DocumentAnalysisStatus.PENDING);
        evidence.setUploadedAt(uploadedAt);
        evidenceRepository.save(evidence);

        log.info("Added document reference {} to assessment of case {}", documentId, caseId);

        var displayName = resolveDisplayName(docTypeStr, documentName);
        return new AddReferenceResponse("assessment", documentId, documentName, docTypeStr, displayName,
                DocumentAnalysisStatus.PENDING, "Document added as reference. Click Re-analyze to extract data.");
    }

    @Override
    @Transactional
    public ManageReferenceResponse manageAssessmentReference(String caseId, String documentId) {
        var evidence = evidenceRepository.findByCaseIdAndDocumentId(caseId, documentId)
            .orElseThrow(() -> new ResourceNotFoundException("Assessment evidence", "documentId", documentId));

        return switch (evidence.getAnalysisStatus()) {
            case ANALYZED -> {
                evidence.setAnalysisStatus(DocumentAnalysisStatus.STALE);
                evidenceRepository.save(evidence);
                log.info("Unlinked document {} from assessment of case {}", documentId, caseId);
                yield new ManageReferenceResponse("assessment", documentId, DocumentAnalysisStatus.STALE, false,
                        "Document unlinked. Click Re-analyze to re-extract data.");
            }
            case PENDING -> {
                evidenceRepository.delete(evidence);
                log.info("Removed document reference {} from assessment of case {}", documentId, caseId);
                yield new ManageReferenceResponse("assessment", documentId, null, true, "Document reference removed.");
            }
            case STALE -> {
                evidence.setAnalysisStatus(DocumentAnalysisStatus.ANALYZED);
                evidenceRepository.save(evidence);
                log.info("Recovered document {} in assessment of case {}", documentId, caseId);
                yield new ManageReferenceResponse("assessment", documentId, DocumentAnalysisStatus.ANALYZED, false,
                        "Document recover analyzed.");
            }
        };
    }

    // ========================================================================
    // Assessment auto-fill helper methods
    // ========================================================================

    /**
     * Check if a question already has a non-empty answer in the assessment data.
     */
    private boolean isAnswered(String questionId, Map<String, Object> data) {
        if (data == null || data.isEmpty()) {
            return false;
        }
        var value = data.get(questionId);
        if (value == null) {
            return false;
        }
        if (value instanceof String s) {
            return !s.isBlank();
        }
        if (value instanceof List<?> list) {
            return !list.isEmpty();
        }
        // Boolean and other non-null types count as answered
        return true;
    }

    /**
     * Load page images from a DocumentGroup's page mappings. Retrieves individual page
     * storage IDs from the group's pages and requests temporal URLs from the storage
     * service.
     */
    private List<FileAttachmentDTO> loadGroupPageAttachments(String groupId) {
        try {
            var group = documentGroupRepository.findById(groupId).orElse(null);
            if (group == null) {
                log.warn("DocumentGroup not found for assessment page loading: {}", groupId);
                return List.of();
            }

            var pageStorageIds = group.getPageMappings()
                .stream()
                .map(mapping -> mapping.getPage().getStorageId())
                .filter(Objects::nonNull)
                .toList();

            if (pageStorageIds.isEmpty()) {
                log.warn("No page images found in group {}", groupId);
                return List.of();
            }

            var detailsRequest = DocumentDetailsRequest.builder()
                .documentIds(pageStorageIds)
                .includeTemporalToken(true)
                .tokenExpirationSeconds(temporalUrlExpirationSeconds)
                .build();

            ResponseEntity<List<CloudFileResponse>> response = storageClient.getDocumentDetails(detailsRequest);

            if (response.getBody() == null || response.getBody().isEmpty()) {
                log.warn("No document details returned from storage for group {}", groupId);
                return List.of();
            }

            var attachments = new ArrayList<FileAttachmentDTO>();
            int pageIndex = 0;
            for (var cloudFile : response.getBody()) {
                String temporalUrl = cloudFile.getTemporalUrl();
                if (temporalUrl != null && !temporalUrl.isBlank()) {
                    attachments.add(FileAttachmentDTO.builder()
                        .id(cloudFile.getId())
                        .name(String.format("page_%d.png", pageIndex))
                        .type(cloudFile.getFileType() != null ? cloudFile.getFileType() : "image/png")
                        .url(temporalUrl)
                        .size(cloudFile.getFileSize())
                        .pageIndex(pageIndex)
                        .build());
                }
                pageIndex++;
            }

            log.debug("Loaded {} page attachments from group {}", attachments.size(), groupId);
            return attachments;
        }
        catch (Exception e) {
            log.warn("Failed to load page attachments for group {}: {}", groupId, e.getMessage(), e);
            return List.of();
        }
    }

    /**
     * Load profile data from ProfileService and serialize to JSON string.
     */
    private String loadProfileDataJson(String caseId) {
        try {
            Optional<Profile> profileOpt = profileService.getProfileByCaseId(caseId);
            if (profileOpt.isEmpty() || profileOpt.get().getProfileData() == null
                    || profileOpt.get().getProfileData().isEmpty()) {
                return "{}";
            }
            return objectMapper.writeValueAsString(profileOpt.get().getProfileData());
        }
        catch (Exception e) {
            log.warn("Failed to serialize profile data for case {}: {}", caseId, e.getMessage());
            return "{}";
        }
    }

    /**
     * Build a structured output JSON Schema from unanswered questions. The schema maps
     * each question ID to the appropriate JSON type based on AnswerType.
     */
    Map<String, Object> buildAssessmentOutputSchema(List<AssessmentQuestion> questions) {
        var properties = new LinkedHashMap<String, Object>();

        for (var question : questions) {
            var property = new LinkedHashMap<String, Object>();
            property.put("description", question.getQuestionText());

            switch (question.getAnswerType()) {
                case SELECT -> {
                    property.put("type", List.of("string", "null"));
                    if (question.getAnswerOptions() != null && !question.getAnswerOptions().isEmpty()) {
                        property.put("enum", appendNull(question.getAnswerOptions()));
                    }
                }
                case MULTI_SELECT -> {
                    property.put("type", List.of("array", "null"));
                    var items = new LinkedHashMap<String, Object>();
                    items.put("type", "string");
                    if (question.getAnswerOptions() != null && !question.getAnswerOptions().isEmpty()) {
                        items.put("enum", question.getAnswerOptions());
                    }
                    property.put("items", items);
                }
                case TEXT -> property.put("type", List.of("string", "null"));
                case DATE -> {
                    property.put("type", List.of("string", "null"));
                    property.put("format", "date");
                }
                case BOOLEAN -> property.put("type", List.of("boolean", "null"));
            }

            properties.put(question.getQuestionId(), property);
        }

        var schema = new LinkedHashMap<String, Object>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", questions.stream().map(AssessmentQuestion::getQuestionId).toList());
        schema.put("additionalProperties", false);
        return schema;
    }

    /**
     * Append null to enum values list to allow AI to express uncertainty.
     */
    private List<Object> appendNull(List<String> options) {
        var result = new ArrayList<Object>(options.size() + 1);
        result.addAll(options);
        result.add(null);
        return result;
    }

    /**
     * Build a JSON string describing the questions for the AI prompt context.
     */
    private String buildQuestionsJsonForPrompt(List<AssessmentQuestion> questions) {
        try {
            var questionsList = new ArrayList<Map<String, Object>>();
            for (var question : questions) {
                var q = new LinkedHashMap<String, Object>();
                q.put("id", question.getQuestionId());
                q.put("question", question.getQuestionText());
                q.put("answerType", question.getAnswerType().name());
                if (question.getAnswerOptions() != null && !question.getAnswerOptions().isEmpty()) {
                    q.put("options", question.getAnswerOptions());
                }
                if (question.getRationale() != null && !question.getRationale().isBlank()) {
                    q.put("rationale", question.getRationale());
                }
                questionsList.add(q);
            }
            return objectMapper.writeValueAsString(questionsList);
        }
        catch (Exception e) {
            log.warn("Failed to build questions JSON: {}", e.getMessage());
            return "[]";
        }
    }

    /**
     * Result of merging AI answers into assessment data. Decoupled from the entity to
     * avoid JPA dirty-checking side effects.
     */
    private record MergeResult(int count, Map<String, Object> mergedData) {
    }

    /**
     * Parse AI response and merge answers into a COPY of the existing assessment data.
     * IMPORTANT: Does NOT mutate the LegalCase entity to prevent JPA dirty-checking from
     * flushing stale fields (e.g. case status) at transaction commit.
     * @return merge result with count and the merged data map
     */
    @SuppressWarnings("unchecked")
    private MergeResult mergeAiAnswers(Map<String, Object> existingAssessmentData, String aiContent,
            List<AssessmentQuestion> targetQuestions, boolean overwrite) {
        try {
            Map<String, Object> aiAnswers = objectMapper.readValue(aiContent, new TypeReference<Map<String, Object>>() {
            });

            var validQuestionIds = new HashSet<String>();
            for (var q : targetQuestions) {
                validQuestionIds.add(q.getQuestionId());
            }

            var mergedData = existingAssessmentData != null ? new HashMap<>(existingAssessmentData)
                    : new HashMap<String, Object>();

            int mergedCount = 0;
            for (var entry : aiAnswers.entrySet()) {
                String questionId = entry.getKey();
                Object value = entry.getValue();

                if (!validQuestionIds.contains(questionId)) {
                    continue;
                }

                // Skip null/empty AI answers
                if (value == null) {
                    continue;
                }
                if (value instanceof String s && s.isBlank()) {
                    continue;
                }
                if (value instanceof List<?> list && list.isEmpty()) {
                    continue;
                }

                // In fill-only mode, skip already-answered questions
                if (!overwrite && isAnswered(questionId, existingAssessmentData)) {
                    continue;
                }

                mergedData.put(questionId, value);
                mergedCount++;
            }

            return new MergeResult(mergedCount, mergedData);
        }
        catch (Exception e) {
            log.warn("Failed to parse/merge AI answers for assessment: {}", e.getMessage(), e);
            return new MergeResult(0, Map.of());
        }
    }

    // ========================================================================
    // Existing private methods
    // ========================================================================

    private List<AssessmentQuestion> loadQuestionsForVisa(String visaTypeName) {
        var visaQuestions = assessmentQuestionRepository.findByVisaTypeAndIsActiveTrueOrderByDisplayOrder(visaTypeName);
        var commonQuestions = assessmentQuestionRepository.findByVisaTypeIsNullAndIsActiveTrueOrderByDisplayOrder();

        var allQuestions = new ArrayList<AssessmentQuestion>(commonQuestions.size() + visaQuestions.size());
        allQuestions.addAll(commonQuestions);
        allQuestions.addAll(visaQuestions);
        return allQuestions;
    }

    /**
     * Generate a JSON Schema object from assessment questions. Maps each question to a
     * property with appropriate type, enum values, and metadata extensions.
     */
    Map<String, Object> generateJsonSchema(List<AssessmentQuestion> questions) {
        var properties = new LinkedHashMap<String, Object>();
        var required = new ArrayList<String>();

        for (var question : questions) {
            var propertyKey = question.getQuestionId();
            var property = new LinkedHashMap<String, Object>();
            property.put("title", question.getQuestionText());

            switch (question.getAnswerType()) {
                case SELECT -> {
                    property.put("type", "string");
                    if (question.getAnswerOptions() != null && !question.getAnswerOptions().isEmpty()) {
                        property.put("enum", question.getAnswerOptions());
                    }
                }
                case MULTI_SELECT -> {
                    property.put("type", "array");
                    var items = new LinkedHashMap<String, Object>();
                    items.put("type", "string");
                    if (question.getAnswerOptions() != null && !question.getAnswerOptions().isEmpty()) {
                        items.put("enum", question.getAnswerOptions());
                    }
                    property.put("items", items);
                }
                case TEXT -> property.put("type", "string");
                case DATE -> {
                    property.put("type", "string");
                    property.put("format", "date");
                }
                case BOOLEAN -> property.put("type", "boolean");
            }

            var scope = question.getVisaType() != null ? question.getVisaType() : "COMMON";
            property.put("x-scope", scope);
            property.put("x-displayOrder", question.getDisplayOrder());

            properties.put(propertyKey, property);

            if (question.isRequired()) {
                required.add(propertyKey);
            }
        }

        var schema = new LinkedHashMap<String, Object>();
        schema.put("type", "object");
        schema.put("required", required);
        schema.put("properties", properties);
        return schema;
    }

    private int countRequiredQuestions(List<AssessmentQuestion> questions) {
        return questions.size();
    }

    @SuppressWarnings("unchecked")
    private int countAnsweredQuestions(List<AssessmentQuestion> questions, Map<String, Object> data) {
        if (data == null || data.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (var question : questions) {
            var value = data.get(question.getQuestionId());
            if (value != null) {
                if (value instanceof String s && !s.isBlank()) {
                    count++;
                }
                else if (value instanceof List<?> list && !list.isEmpty()) {
                    count++;
                }
                else if (value instanceof Boolean) {
                    count++;
                }
                else if (!(value instanceof String)) {
                    count++;
                }
            }
        }
        return count;
    }

    private BigDecimal calculateCompletion(int answered, int total) {
        if (total == 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(answered)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(total), 0, RoundingMode.HALF_UP);
    }

    private AssessmentStatus determineAssessmentStatus(int answered, int total) {
        if (answered == 0) {
            return AssessmentStatus.PENDING;
        }
        if (answered >= total) {
            return AssessmentStatus.COMPLETED;
        }
        return AssessmentStatus.IN_PROGRESS;
    }

    @Override
    @Transactional
    public int removeStaleAssessmentEvidence(String caseId) {
        return evidenceRepository.deleteStaleByCase(caseId);
    }

    @Override
    @Transactional
    public int markPendingAssessmentEvidenceAnalyzed(String caseId) {
        return evidenceRepository.markPendingAsAnalyzedByCaseId(caseId);
    }

    // ========================================================================
    // Evidence helper methods
    // ========================================================================

    /**
     * Create an evidence record from a DocumentGroup ID.
     */
    private void createEvidenceFromGroup(String caseId, String groupId) {
        try {
            var group = documentGroupRepository.findById(groupId).orElse(null);
            if (group == null) {
                log.debug("No DocumentGroup found for id {} in case {}, skipping evidence creation", groupId, caseId);
                return;
            }

            if (evidenceRepository.existsByCaseIdAndDocumentId(caseId, groupId)) {
                log.debug("Evidence already exists for group {} in case {}", groupId, caseId);
                return;
            }

            var docTypeStr = group.getDocumentType() != null ? group.getDocumentType().name() : "UNKNOWN";
            var uploadedAt = group.getCreatedAt() != null ? group.getCreatedAt().toInstant(ZoneOffset.UTC)
                    : Instant.now();

            var evidence = new SectionEvidence();
            evidence.setCaseId(caseId);
            evidence.setDocumentId(groupId);
            evidence.setDocumentName(resolveGroupDocumentName(group));
            evidence.setDocumentType(docTypeStr);
            evidence.setAnalysisStatus(DocumentAnalysisStatus.ANALYZED);
            evidence.setUploadedAt(uploadedAt);
            evidence.setAnalyzedAt(Instant.now());
            evidenceRepository.save(evidence);

            log.info("Created assessment evidence for group {} in case {}", groupId, caseId);
        }
        catch (Exception e) {
            log.warn("Failed to create assessment evidence for group {} in case {}: {}", groupId, caseId,
                    e.getMessage());
        }
    }

    private DocumentRefDto toDocRefDto(SectionEvidence ev) {
        var displayName = resolveDisplayName(ev.getDocumentType(), ev.getDocumentName());
        return new DocumentRefDto(ev.getDocumentId(), ev.getDocumentName(), ev.getDocumentType(), displayName,
                ev.getAnalysisStatus(), ev.getUploadedAt(), ev.getAnalyzedAt());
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

}
