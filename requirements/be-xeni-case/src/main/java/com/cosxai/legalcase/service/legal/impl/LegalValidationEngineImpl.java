package com.cosxai.legalcase.service.legal.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationExecutionType;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.enums.ValidationStatus;
import com.cosxai.legalcase.repository.LegalRuleRepository;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.service.legal.LegalKnowledgeRetrievalService;
import com.cosxai.legalcase.service.legal.LegalValidationEngine;
import com.cosxai.legalcase.service.legal.LegalValidationResultService;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.cosxai.legalcase.util.JsonParsingUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Simplified Legal Validation Engine focused on document-level validation Removed complex
 * profile validation and batch processing logic
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LegalValidationEngineImpl implements LegalValidationEngine {

    // Constants (kept for backward compatibility)
    private static final String DOCUMENT_RELEVANCE_RULE_ID = "710e8400-e29b-41d4-a716-446655440000";

    private static final String WORKFLOW_TYPE_KEY = "workflowType";

    private static final String ISSUE_RESOLUTION = "ISSUE_RESOLUTION";

    private static final String PROFILE_COLLECTION = "PROFILE_COLLECTION";

    private static final String BATCH_PROCESSING = "BATCH_PROCESSING";

    private static final String DOCUMENT_CONTENT_FIELD_PATH = "document.content";

    private static final String METADATA_JSON_PREFIX = "metadata_json.";

    private static final BigDecimal DEFAULT_CONFIDENCE_SCORE = new BigDecimal("0.95");

    // Messages
    private static final String IRRELEVANT_CONTENT_MESSAGE = "Document appears to contain irrelevant content (e.g., personal photos, non-legal documents). Please upload relevant legal documents only.";

    private static final String IRRELEVANT_CONTENT_EXPLANATION = "The document was analyzed and found to contain minimal or irrelevant extracted data. This typically indicates non-legal content such as personal photos, landscape images, or other irrelevant files.";

    private static final String UPLOAD_RELEVANT_DOCS_ACTION = "Please upload documents that are relevant to your legal case";

    private static final String SUPPORTED_DOCS_ACTION = "Supported document types include legal forms, certificates, official correspondence, and other case-related documents";

    private final LegalKnowledgeRetrievalService retrievalService;

    private final PromptExecutionService promptExecutionService;

    private final LegalValidationResultService validationResultService;

    private final ProfileService profileService;

    private final ObjectMapper objectMapper;

    private final LegalRuleRepository legalRuleRepository;

    @Value("${legal.validation.prompt.template:Legal Validation}")
    private String validationPromptTemplateName;

    // ========== Core Document Validation (Main Method) ==========

    @Override
    public ValidationExecutionResult validateDocument(CaseDocument document, LegalCase legalCase,
            ValidationConfig config) {
        log.info("Starting document validation for document: {} type: {}", document.getId(),
                document.getDocumentType());

        long startTime = System.currentTimeMillis();
        Map<String, Object> executionMetadata = new HashMap<>();
        List<String> executionErrors = new ArrayList<>();

        try {
            // 1. Validate prerequisites
            DocumentType documentType = document.getDocumentType();
            if (documentType == null) {
                return createEmptyResult(startTime, "Document type not available");
            }

            LegalRuleCategory category = documentType.getValidationCategory();
            if (category.isExcludedFromValidation()) {
                return createEmptyResult(startTime, "Category excluded from validation: " + category);
            }

            // 2. Extract document data
            String documentDataJson = extractDocumentDataAsJson(document);
            if (documentDataJson == null || documentDataJson.trim().isEmpty()) {
                return createEmptyResult(startTime, "No OCR data available for validation");
            }

            // 3. Retrieve relevant rules
            LegalKnowledgeRetrievalService.RetrievalResult retrievalResult = retrievalService
                .getRulesByCategory(category, legalCase.getVisaType(), null, config.getMaxRulesPerValidation());

            if (retrievalResult.getRules().isEmpty()) {
                return createEmptyResult(startTime, "No validation rules found for category: " + category);
            }

            // 4. Execute validation
            List<LegalValidationResult> results = executeDocumentValidation(document, legalCase, documentDataJson,
                    retrievalResult.getRules(), config);

            // 4.1 Save validation results to database and clean up old results
            saveValidationResults(results, document, legalCase, documentType, executionErrors);

            // 5. Build execution result
            ValidationSummary summary = aggregateValidationResults(results);
            long executionTime = System.currentTimeMillis() - startTime;

            executionMetadata.put("documentId", document.getId());
            executionMetadata.put("documentType", documentType.name());
            executionMetadata.put("validationCategory", category.name());
            executionMetadata.put("rulesCount", retrievalResult.getRules().size());
            executionMetadata.put("ocrDataLength", documentDataJson.length());

            log.info("Document validation completed for {} in {}ms with {} results", document.getId(), executionTime,
                    results.size());

            ValidationExecutionResult result = new ValidationExecutionResult();
            result.setSuccess(true);
            result.setValidationResults(results);
            result.setSummary(summary);
            result.setExecutionMethod("DOCUMENT_VALIDATION");
            result.setExecutionMetadata(executionMetadata);
            result.setExecutionTimeMs(executionTime);
            result.setExecutedAt(LocalDateTime.now());
            result.setExecutionErrors(executionErrors);
            return result;

        }
        catch (Exception e) {
            log.error("Document validation failed for document: {}", document.getId(), e);
            executionErrors.add("Document validation failed: " + e.getMessage());

            return createValidationExecutionResult(false, new ArrayList<>(), new ValidationSummary(),
                    "DOCUMENT_VALIDATION", executionMetadata, System.currentTimeMillis() - startTime, executionErrors);
        }
    }

    // ========== Placeholder Methods (Not Implemented - Too Complex) ==========

    @Override
    public ValidationExecutionResult validateProfile(Profile profile, LegalCase legalCase, ValidationConfig config) {
        log.warn("validateProfile is not implemented in simplified version - use validateDocument instead");
        return createEmptyResult(System.currentTimeMillis(), "Profile validation not supported in simplified mode");
    }

    @Override
    public ValidationExecutionResult validateFieldPath(Profile profile, LegalCase legalCase, String fieldPath,
            ValidationConfig config) {
        log.warn("validateFieldPath is not implemented in simplified version");
        return createEmptyResult(System.currentTimeMillis(), "Field path validation not supported in simplified mode");
    }

    @Override
    public ValidationExecutionResult validateProfileForCategory(Profile profile, LegalCase legalCase,
            LegalRuleCategory category, ValidationConfig config) {
        log.warn("validateProfileForCategory is not implemented in simplified version");
        return createEmptyResult(System.currentTimeMillis(),
                "Profile category validation not supported in simplified mode");
    }

    @Override
    public ValidationExecutionResult executeValidationWithContext(Profile profile, LegalCase legalCase,
            String engineeredContext, List<LegalRule> applicableRules, ValidationConfig config) {
        log.warn("executeValidationWithContext is not implemented in simplified version");
        return createEmptyResult(System.currentTimeMillis(), "Context validation not supported in simplified mode");
    }

    // ========== Core Helper Methods ==========

    @Override
    public ValidationSummary aggregateValidationResults(List<LegalValidationResult> results) {
        ValidationSummary summary = new ValidationSummary();

        if (results == null || results.isEmpty()) {
            summary.setTotalValidations(0);
            summary.setOverallScore(BigDecimal.ZERO);
            summary.setHasBlockingIssues(false);
            return summary;
        }

        // Count by status
        Map<ValidationStatus, Long> statusCounts = results.stream()
            .collect(Collectors.groupingBy(LegalValidationResult::getStatus, Collectors.counting()));

        summary.setTotalValidations(results.size());
        summary.setPassedValidations(statusCounts.getOrDefault(ValidationStatus.PASSED, 0L).intValue());
        summary.setFailedValidations(statusCounts.getOrDefault(ValidationStatus.FAILED, 0L).intValue());
        summary.setWarningValidations(statusCounts.getOrDefault(ValidationStatus.WARNING, 0L).intValue());
        summary.setSkippedValidations(statusCounts.getOrDefault(ValidationStatus.SKIPPED, 0L).intValue());

        // Count by severity
        Map<ValidationSeverity, Long> severityCounts = results.stream()
            .collect(Collectors.groupingBy(LegalValidationResult::getSeverity, Collectors.counting()));

        summary.setCriticalIssues(severityCounts.getOrDefault(ValidationSeverity.CRITICAL, 0L).intValue());
        summary.setWarningIssues(severityCounts.getOrDefault(ValidationSeverity.WARNING, 0L).intValue());
        summary.setInfoItems(severityCounts.getOrDefault(ValidationSeverity.INFO, 0L).intValue());
        summary.setRecommendationItems(severityCounts.getOrDefault(ValidationSeverity.RECOMMENDATION, 0L).intValue());

        // Check for blocking issues
        summary.setHasBlockingIssues(results.stream().anyMatch(LegalValidationResult::isBlocking));

        // Calculate overall score
        summary.calculateOverallScore();
        summary.setValidatedAt(LocalDateTime.now());

        return summary;
    }

    // ========== Document Relevance Validation Methods ==========

    /**
     * Save validation results with appropriate cleanup and logging
     */
    private void saveValidationResults(List<LegalValidationResult> results, CaseDocument document, LegalCase legalCase,
            DocumentType documentType, List<String> executionErrors) {
        try {
            if (!results.isEmpty()) {
                // Only save results that indicate validation issues (non-PASSED status)
                List<LegalValidationResult> failedResults = results.stream()
                    .filter(result -> result.getStatus() != ValidationStatus.PASSED)
                    .toList();

                // Always call cleanup - this ensures old failed results are cleared even
                // when current validation passes
                validationResultService.saveValidationResultsWithCleanup(failedResults, document, legalCase,
                        documentType);

                // Update document status if there are blocking failures
                boolean hasBlockingFailures = failedResults.stream()
                    .anyMatch(result -> result.getStatus() == ValidationStatus.FAILED && result.isBlocking());

                if (hasBlockingFailures) {
                    document.setStatus(CaseDocument.DocumentStatus.VALIDATION_FAILED);
                    log.info("Updated document {} status to VALIDATION_FAILED due to blocking validation failures",
                            document.getId());
                }

                if (!failedResults.isEmpty()) {
                    log.info(
                            "✅ Successfully saved {} failed validation results for document: {} and cleaned up old results",
                            failedResults.size(), document.getId());
                }
                else {
                    log.info("✅ Document {} validation passed completely - cleared all previous validation issues",
                            document.getId());
                }
            }
            else {
                // Even when no validation results exist, call cleanup to clear any old
                // results
                validationResultService.saveValidationResultsWithCleanup(new ArrayList<>(), document, legalCase,
                        documentType);
                log.info("✅ Document {} had no validation rules applied - cleared any previous validation issues",
                        document.getId());
            }
        }
        catch (Exception e) {
            log.error("Failed to save validation results for document: {}", document.getId(), e);
            executionErrors.add("Failed to save validation results: " + e.getMessage());
        }
    }

    // ========== Private Implementation Methods ==========

    /**
     * Execute document validation with both code-based and LLM-based validation
     */
    private List<LegalValidationResult> executeDocumentValidation(CaseDocument document, LegalCase legalCase,
            String documentDataJson, List<LegalRule> rules, ValidationConfig config) {

        List<LegalValidationResult> allResults = new ArrayList<>();

        // 1. Separate rules into code-based validation and LLM-based validation
        List<LegalRule> codeBasedRules = new ArrayList<>();
        List<LegalRule> llmBasedRules = new ArrayList<>();

        for (LegalRule rule : rules) {
            if (isCodeBasedValidationRule(rule)) {
                codeBasedRules.add(rule);
            }
            else {
                llmBasedRules.add(rule);
            }
        }

        // 2. Execute code-based validations first
        allResults.addAll(executeCodeBasedValidations(document, legalCase, codeBasedRules));

        // 3. Execute LLM-based validations only if needed (no blocking failures from
        // code-based)
        boolean hasBlockingFailures = allResults.stream()
            .anyMatch(result -> result.getStatus() == ValidationStatus.FAILED && result.isBlocking());

        if (!hasBlockingFailures && !llmBasedRules.isEmpty()) {
            allResults.addAll(executeLlmBasedValidations(document, legalCase, documentDataJson, llmBasedRules, config));
        }

        return allResults;
    }

    /**
     * Determine if a rule should be validated via code instead of LLM
     */
    private boolean isCodeBasedValidationRule(LegalRule rule) {
        // Check the validation execution type field
        return rule.getValidationExecutionType() == ValidationExecutionType.CODE_BASED;
    }

    /**
     * Execute code-based validations (e.g., document relevance check)
     */
    private List<LegalValidationResult> executeCodeBasedValidations(CaseDocument document, LegalCase legalCase,
            List<LegalRule> codeBasedRules) {

        List<LegalValidationResult> results = new ArrayList<>();

        for (LegalRule rule : codeBasedRules) {
            LegalValidationResult result = executeCodeBasedValidation(document, legalCase, rule);
            if (result != null) {
                results.add(result);
            }
        }

        return results;
    }

    /**
     * Execute a single code-based validation rule
     */
    private LegalValidationResult executeCodeBasedValidation(CaseDocument document, LegalCase legalCase,
            LegalRule rule) {
        // Determine validation type based on rule characteristics
        if (isDocumentRelevanceRule(rule)) {
            return validateDocumentRelevance(document, legalCase, rule);
        }

        // Add more code-based validation types here in the future
        // e.g., format validation, required field validation, etc.

        log.warn("Unknown code-based validation rule: {} - {}", rule.getId(), rule.getRuleTitle());
        return null;
    }

    /**
     * Check if this is a document relevance rule
     */
    private boolean isDocumentRelevanceRule(LegalRule rule) {
        // Check if it's the specific document relevance rule ID (for backward
        // compatibility)
        // or if it's a rule with document relevance category characteristics
        return rule.getCategory() == LegalRuleCategory.OTHER_DOCUMENT_VALIDATION && rule.getRuleTitle() != null
                && rule.getRuleTitle().toLowerCase().contains("relevance");
    }

    /**
     * Execute LLM-based validations using prompt execution
     */
    private List<LegalValidationResult> executeLlmBasedValidations(CaseDocument document, LegalCase legalCase,
            String documentDataJson, List<LegalRule> llmBasedRules, ValidationConfig config) {

        if (llmBasedRules.isEmpty()) {
            return new ArrayList<>();
        }

        // Build parameters for document validation prompt
        Map<String, Object> parameters = buildDocumentValidationParameters(document, legalCase, documentDataJson,
                llmBasedRules, config);

        try {
            // Execute validation prompt
            PromptExecution execution = promptExecutionService.executePrompt(validationPromptTemplateName, parameters);

            if (execution.getStatus() != PromptExecution.ExecutionStatus.COMPLETED) {
                throw new RuntimeException(
                        "Document validation prompt execution failed: " + execution.getErrorMessage());
            }

            // Parse results
            return parseDocumentValidationResults(execution.getContent(), document, legalCase, llmBasedRules);

        }
        catch (Exception e) {
            log.error("Document validation execution failed for document: {}", document.getId(), e);
            throw new RuntimeException("Document validation failed", e);
        }
    }

    /**
     * Validate document relevance using code-based logic
     */
    private LegalValidationResult validateDocumentRelevance(CaseDocument document, LegalCase legalCase,
            LegalRule rule) {
        DocumentType documentType = document.getDocumentType();

        // Check if document is relevant
        if (isDocumentRelevant(document, documentType)) {
            return null; // Document is relevant, no validation issue
        }

        // Document is irrelevant - create validation failure
        Profile profile = profileService.getOrCreateProfile(legalCase.getId());

        return LegalValidationResult.builder()
            .profile(profile)
            .document(document)
            .legalRule(rule)
            .status(ValidationStatus.FAILED)
            .severity(ValidationSeverity.CRITICAL)
            .category(documentType.getValidationCategory())
            .message(IRRELEVANT_CONTENT_MESSAGE)
            .detailedExplanation(IRRELEVANT_CONTENT_EXPLANATION)
            .confidenceScore(DEFAULT_CONFIDENCE_SCORE)
            .validatedAt(LocalDateTime.now())
            .fieldPath(DOCUMENT_CONTENT_FIELD_PATH)
            .recommendedActions(List.of(UPLOAD_RELEVANT_DOCS_ACTION, SUPPORTED_DOCS_ACTION))
            .build();
    }

    /**
     * Build validation parameters for document-level prompt
     */
    private Map<String, Object> buildDocumentValidationParameters(CaseDocument document, LegalCase legalCase,
            String documentDataJson, List<LegalRule> rules, ValidationConfig config) {

        Map<String, Object> parameters = new HashMap<>();

        // Core document data for new prompt template
        parameters.put("caseId", legalCase.getId());
        parameters.put("applicantName", legalCase.getClientName());
        parameters.put("documentId", document.getId());
        parameters.put("documentType", document.getDocumentType().name());
        parameters.put("visaType", legalCase.getVisaType().getDisplayName());
        parameters.put("documentData", documentDataJson);
        parameters.put("plannedTravelDate", LocalDate.now().toString());

        // Workflow context if available
        String workflowType = null;
        if (config.getCustomParameters() != null && config.getCustomParameters().containsKey(WORKFLOW_TYPE_KEY)) {
            workflowType = (String) config.getCustomParameters().get(WORKFLOW_TYPE_KEY);
            parameters.put(WORKFLOW_TYPE_KEY, workflowType);
        }

        // Add workflow-specific boolean flags for template conditionals
        parameters.put("isIssueResolution", ISSUE_RESOLUTION.equals(workflowType));
        parameters.put("isProfileCollection", PROFILE_COLLECTION.equals(workflowType));
        parameters.put("isBatchProcessing", BATCH_PROCESSING.equals(workflowType));

        // Legal rules for validation
        parameters.put("validationRules", enrichValidationRules(rules));

        // Configuration
        parameters.put("confidenceThreshold", config.getConfidenceThreshold());
        parameters.put("includeRecommendations", config.isIncludeRecommendations());

        log.debug("Built document validation parameters for document: {} with {} rules", document.getId(),
                rules.size());

        return parameters;
    }

    /**
     * Parse document validation results from AI response
     */
    @SuppressWarnings("unchecked")
    private List<LegalValidationResult> parseDocumentValidationResults(String aiResponse, CaseDocument document,
            LegalCase legalCase, List<LegalRule> rules) {
        List<LegalValidationResult> results = new ArrayList<>();

        try {
            // Parse JSON response
            Map<String, Object> response = objectMapper.readValue(aiResponse, new TypeReference<Map<String, Object>>() {
            });

            // Extract validation results
            List<Map<String, Object>> validationResults = (List<Map<String, Object>>) response.get("validationResults");
            if (validationResults != null) {
                for (Map<String, Object> resultData : validationResults) {
                    LegalValidationResult result = createDocumentValidationResult(resultData, document, legalCase,
                            rules);
                    if (result != null) {
                        results.add(result);
                    }
                }
            }

            // Log summary
            Map<String, Object> summary = (Map<String, Object>) response.get("validationSummary");
            if (summary != null) {
                log.info("Document validation summary for {}: {} total, {} passed, {} failed", document.getId(),
                        summary.get("totalRules"), summary.get("passedRules"), summary.get("failedRules"));
            }

        }
        catch (Exception e) {
            log.error("Failed to parse document validation results for document {}: {}", document.getId(),
                    e.getMessage(), e);

            // Create error result for parsing failure
            LegalValidationResult errorResult = createParsingErrorResult(document, legalCase, e.getMessage());
            results.add(errorResult);
        }

        return results;
    }

    /**
     * Create error result for parsing failures
     */
    private LegalValidationResult createParsingErrorResult(CaseDocument document, LegalCase legalCase,
            String errorMessage) {
        Profile profile = profileService.getOrCreateProfile(legalCase.getId());

        return LegalValidationResult.builder()
            .profile(profile) // Associate with profile for database constraints
            .document(document) // Associate with specific document that failed validation
            .status(ValidationStatus.ERROR)
            .severity(ValidationSeverity.CRITICAL)
            .category(document.getDocumentType().getValidationCategory())
            .message("Failed to parse validation results: " + errorMessage)
            .confidenceScore(BigDecimal.ZERO)
            .validatedAt(LocalDateTime.now())
            .build();
    }

    /**
     * Create validation result from document validation data
     */
    @SuppressWarnings("unchecked")
    private LegalValidationResult createDocumentValidationResult(Map<String, Object> resultData, CaseDocument document,
            LegalCase legalCase, List<LegalRule> rules) {
        try {
            String ruleId = (String) resultData.get("ruleId");
            LegalRule rule = rules.stream().filter(r -> r.getId().equals(ruleId)).findFirst().orElse(null);

            // Get profile for this case - required for database constraints
            Profile profile = profileService.getOrCreateProfile(legalCase.getId());

            // Build validation result
            LegalValidationResult.LegalValidationResultBuilder builder = LegalValidationResult.builder()
                .profile(profile) // Associate with profile for database constraints
                .document(document) // Associate with specific document being validated
                .legalRule(rule)
                .category(rule != null ? rule.getCategory() : document.getDocumentType().getValidationCategory())
                .status(ValidationStatus.valueOf((String) resultData.get("status")))
                .severity(ValidationSeverity.valueOf((String) resultData.get("severity")))
                .message((String) resultData.get("message"))
                .confidenceScore(JsonParsingUtils.parseConfidenceAsBigDecimal(resultData.get("confidenceScore")))
                .validatedAt(LocalDateTime.now());

            // Add field path with document context
            if (resultData.containsKey("fieldPath")) {
                String fieldPath = (String) resultData.get("fieldPath");
                if (fieldPath != null && !fieldPath.startsWith(METADATA_JSON_PREFIX)) {
                    fieldPath = METADATA_JSON_PREFIX + fieldPath;
                }
                builder.fieldPath(fieldPath);
            }

            // Add optional fields
            if (resultData.containsKey("recommendations")) {
                builder.recommendedActions((List<String>) resultData.get("recommendations"));
            }

            if (resultData.containsKey("explanation")) {
                builder.detailedExplanation((String) resultData.get("explanation"));
            }

            return builder.build();

        }
        catch (Exception e) {
            log.error("Failed to create document validation result from data: {}", resultData, e);
            return null;
        }
    }

    /**
     * Enrich validation rules with metadata for prompt processing
     */
    private List<Map<String, Object>> enrichValidationRules(List<LegalRule> rules) {
        return rules.stream()
            .sorted(Comparator
                .<LegalRule, Integer>comparing(rule -> rule.getSeverity().ordinal(), Comparator.reverseOrder())
                .thenComparing(rule -> rule.getCategory().name())
                .thenComparing(LegalRule::getId))
            .map(rule -> {
                Map<String, Object> enrichedRule = new LinkedHashMap<>();
                enrichedRule.put("id", rule.getId());
                enrichedRule.put("ruleTitle", rule.getRuleTitle());
                enrichedRule.put("ruleDescription", rule.getRuleDescription());
                enrichedRule.put("category", rule.getCategory());
                enrichedRule.put("severity", rule.getSeverity());
                // enrichedRule.put("validationCondition",
                // formatValidationCondition(rule.getValidationCondition()));
                enrichedRule.put("applicabilityCondition", buildApplicabilityCondition(rule));
                enrichedRule.put("isActive", rule.getIsActive());
                return enrichedRule;
            })
            .toList();
    }

    /**
     * Build applicability condition from LegalRule's applicable countries and visa types
     */
    private String buildApplicabilityCondition(LegalRule rule) {
        List<String> conditions = new ArrayList<>();

        if (rule.getApplicableCountries() != null && !rule.getApplicableCountries().isEmpty()) {
            conditions.add("Countries: " + String.join(", ", rule.getApplicableCountries()));
        }

        if (rule.getApplicableVisaTypes() != null && !rule.getApplicableVisaTypes().isEmpty()) {
            List<String> visaTypeNames = rule.getApplicableVisaTypes()
                .stream()
                .map(visaType -> visaType.name())
                .toList();
            conditions.add("Visa Types: " + String.join(", ", visaTypeNames));
        }

        if (conditions.isEmpty()) {
            return "Applies to all cases";
        }

        return String.join(" | ", conditions);
    }

    /**
     * Format validation condition Map into readable string
     */
    private String formatValidationCondition(Map<String, Object> validationCondition) {
        if (validationCondition == null || validationCondition.isEmpty()) {
            return "No specific validation condition";
        }

        try {
            // Convert to JSON string for readability
            return objectMapper.writeValueAsString(validationCondition);
        }
        catch (Exception e) {
            // Fallback to simple key-value pairs
            return validationCondition.entrySet()
                .stream()
                .map(entry -> entry.getKey() + ": " + entry.getValue())
                .collect(Collectors.joining(", "));
        }
    }

    /**
     * Extract OCR data from document metadata as JSON string Simplified: metadataJson now
     * directly contains extracted_data
     */
    private String extractDocumentDataAsJson(CaseDocument document) {
        try {
            if (document.getMetadataJson() == null || document.getMetadataJson().trim().isEmpty()) {
                return null;
            }

            // Simplified: metadataJson directly contains extracted_data
            return document.getMetadataJson();

        }
        catch (Exception e) {
            log.warn("Failed to extract OCR data from document {}: {}", document.getId(), e.getMessage());
            return null;
        }
    }

    /**
     * Factory method for creating ValidationExecutionResult with consistent structure
     */
    private ValidationExecutionResult createValidationExecutionResult(boolean success,
            List<LegalValidationResult> validationResults, ValidationSummary summary, String executionMethod,
            Map<String, Object> executionMetadata, long executionTimeMs, List<String> executionErrors) {

        ValidationExecutionResult result = new ValidationExecutionResult();
        result.setSuccess(success);
        result.setValidationResults(validationResults);
        result.setSummary(summary);
        result.setExecutionMethod(executionMethod);
        result.setExecutionMetadata(executionMetadata);
        result.setExecutionTimeMs(executionTimeMs);
        result.setExecutedAt(LocalDateTime.now());
        result.setExecutionErrors(executionErrors);
        return result;
    }

    /**
     * Create empty validation result for early returns
     */
    private ValidationExecutionResult createEmptyResult(long startTime, String reason) {
        return createValidationExecutionResult(true, new ArrayList<>(), new ValidationSummary(), "EMPTY_VALIDATION",
                Map.of("reason", reason), System.currentTimeMillis() - startTime, new ArrayList<>());
    }

    /**
     * Check if document contains relevant content based on extracted data HOTFIX:
     * Prevents irrelevant content (flowers, personal photos) from being processed
     *
     * Logic: If a document has a specific type (PASSPORT, VISA, etc.), it likely passed
     * document classification and should be considered relevant. The main concern is
     * OTHER type documents that might contain irrelevant content like personal photos.
     * @param document The document to check
     * @param documentType The document type
     * @return true if document is relevant for legal processing
     */
    private boolean isDocumentRelevant(CaseDocument document, DocumentType documentType) {
        try {
            // If document has a specific recognized type (not OTHER), assume it's
            // relevant
            // because it passed document classification
            if (documentType != DocumentType.ADDITIONAL_DOCUMENT) {
                log.debug("Document {} has specific type {}, assuming relevant", document.getId(), documentType);
                return true;
            }

            // For OTHER type documents, check if they contain meaningful extracted data
            if (document.getMetadataJson() == null || document.getMetadataJson().trim().isEmpty()) {
                log.warn(
                        "OTHER type document {} has no extracted metadata - likely irrelevant content (e.g., personal photos)",
                        document.getId());
                return false;
            }

            // Parse metadata and check if it contains meaningful data
            TypeReference<Map<String, Object>> typeRef = new TypeReference<Map<String, Object>>() {
            };
            Map<String, Object> metadata = objectMapper.readValue(document.getMetadataJson(), typeRef);

            boolean hasRelevantData = !JsonParsingUtils.isExtractedDataEmpty(metadata);

            if (!hasRelevantData) {
                log.warn(
                        "OTHER type document {} appears to contain irrelevant content - empty/meaningless extracted data (likely personal photos, flowers, etc.)",
                        document.getId());
            }

            return hasRelevantData;

        }
        catch (Exception e) {
            log.warn("Failed to check document relevance for {}: {}", document.getId(), e.getMessage());
            // If we can't parse the data, assume it might be relevant to avoid blocking
            // legitimate documents
            return true;
        }
    }

}