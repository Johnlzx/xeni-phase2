package com.cosxai.legalcase.service.workflow.node;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.legal.LegalValidationEngine;
import com.cosxai.legalcase.service.workflow.ProgressReporter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ValidationNode - Coordinates legal validation using LegalValidationEngine Acts as a
 * processing step coordinator that: 1. Checks multi-document dependencies (all OCR
 * processing complete) 2. Prepares validation context based on CaseDocument.metadataJson
 * 3. Uses LegalValidationEngine for actual validation logic 4. Checks if all CRITICAL
 * legal rule results are resolved 5. Controls whether profile consolidation can proceed
 *
 * This node replaces BatchDocumentProcessingTracker by implementing proper workflow
 * dependencies
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ValidationNode extends AbstractWorkflowNode {

    private final LegalValidationEngine legalValidationEngine;

    private final LegalCaseRepository legalCaseRepository;

    @Value("${app.legal.validation.enabled:true}")
    private boolean validationEnabled;

    @Value("${app.legal.validation.block-on-critical:true}")
    private boolean blockOnCritical;

    @Value("${app.legal.validation.mode:COMPREHENSIVE}")
    private String validationMode;

    @Override
    public void process(DocumentContext context) {
        if (!validationEnabled) {
            log.debug("Legal validation is disabled, skipping validation step");
            return;
        }

        // Use the advanced template method with complete management
        processWithCompleteManagement(context,
                ProcessingConfiguration.builder()
                    .startStatus(CaseDocument.DocumentStatus.VALIDATING)
                    .successStatus(CaseDocument.DocumentStatus.VALIDATION_COMPLETED)
                    .failureStatus(CaseDocument.DocumentStatus.VALIDATION_FAILED)
                    .build());
    }

    @Override
    protected void doProcess(DocumentContext context) {
        long startTime = System.currentTimeMillis();

        try {
            String profileId = context.getProfileId();
            if (profileId == null) {
                log.warn("No profile ID found in context, skipping validation");
                context.addError(new ProcessingError("VALIDATION_NO_PROFILE", "No profile ID found in context"));
                return;
            }

            // Report validation started - consistent with ValidationStartedEvent
            String documentType = context.getDocumentType() != null ? context.getDocumentType().name() : "UNKNOWN";
            ProgressReporter.reportValidationStarted(context, documentType, validationMode);

            // Log batch processing context information
            if (context.isBatchProcessing()) {
                DocumentContext.OcrCompletionStats stats = context.getOcrCompletionStats();
                log.info(
                        "Starting validation coordination for batch: {} with profile: {} - OCR completion: {}/{} documents",
                        context.getBatchId(), profileId, stats.getCompletedDocuments(), stats.getTotalDocuments());
            }
            else {
                log.info("Starting validation coordination for single document with profile: {}", profileId);
            }

            // Get legal case
            LegalCase legalCase = legalCaseRepository.findById(context.getCaseId())
                .orElseThrow(() -> new ResourceNotFoundException("Legal case", "id", context.getCaseId()));

            // Get current document for isolated validation
            String documentId = context.getDocumentId();
            if (documentId == null) {
                log.warn("No document ID found in context, skipping validation");
                return;
            }

            CaseDocument document = caseDocumentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document", "id", documentId));

            // Prepare validation configuration based on context
            LegalValidationEngine.ValidationConfig config = prepareValidationConfig(context);

            // Execute document-specific validation using new validateDocument method
            log.info("Delegating document validation to LegalValidationEngine for document: {} type: {}", documentId,
                    document.getDocumentType());
            LegalValidationEngine.ValidationExecutionResult validationResult = legalValidationEngine
                .validateDocument(document, legalCase, config);

            // Process validation results
            processDocumentValidationResults(context, document, validationResult);

            // Store validation result for event publishing
            setMetadata(context, "validation_result", validationResult);
            setMetadata(context, "validation_document", document);

            // Report validation completed - consistent with ValidationCompletedEvent
            long processingDuration = System.currentTimeMillis() - startTime;
            boolean success = validationResult.isSuccess() && !validationResult.hasBlockingIssues();

            if (success) {
                // Create validation summary for progress report
                Map<String, Object> validationSummary = createValidationSummaryMap(validationResult);
                ProgressReporter.reportValidationCompleted(context, documentType, true, null, processingDuration,
                        validationSummary);
            }
            else {
                String errorMsg = validationResult.hasBlockingIssues() ? "Validation completed with blocking issues"
                        : "Validation failed";
                ProgressReporter.reportValidationCompleted(context, documentType, false, errorMsg, processingDuration,
                        null);
            }

            log.info("Validation coordination completed for profile: {}", profileId);

        }
        catch (Exception e) {
            log.error("Error during validation coordination", e);
            String errorMsg = "Validation coordination failed: " + e.getMessage();
            context.addError(new ProcessingError("VALIDATION_COORDINATION_ERROR", errorMsg));

            // Report validation failed - consistent with ValidationCompletedEvent
            long processingDuration = System.currentTimeMillis() - startTime;
            String documentType = context.getDocumentType() != null ? context.getDocumentType().name() : "UNKNOWN";
            ProgressReporter.reportValidationCompleted(context, documentType, false, errorMsg, processingDuration,
                    null);

            // Re-throw to let the framework handle it
            throw e;
        }
    }

    /**
     * Create validation summary map consistent with ValidationCompletedEvent format
     */
    private Map<String, Object> createValidationSummaryMap(
            LegalValidationEngine.ValidationExecutionResult validationResult) {
        Map<String, Object> summaryData = new HashMap<>();

        if (validationResult != null && validationResult.getSummary() != null) {
            LegalValidationEngine.ValidationSummary summary = validationResult.getSummary();
            summaryData.put("totalValidations", summary.getTotalValidations());
            summaryData.put("passedValidations", summary.getPassedValidations());
            summaryData.put("failedValidations", summary.getFailedValidations());
            summaryData.put("criticalIssues", summary.getCriticalIssues());
            summaryData.put("warningIssues", summary.getWarningIssues());
            summaryData.put("overallScore", summary.getOverallScore());
            summaryData.put("hasBlockingIssues", summary.isHasBlockingIssues());
            summaryData.put("readyForSubmission", summary.isReadyForSubmission());
            summaryData.put("statusDescription", summary.getStatusDescription());

            // Additional data for progress reporting
            summaryData.put("hasIssues", summary.getFailedValidations() > 0);
            summaryData.put("issueCount", summary.getFailedValidations());
        }

        return summaryData;
    }

    @Override
    public boolean canHandle(DocumentContext context) {
        if (!validationEnabled) {
            return false;
        }

        // Basic prerequisites
        if (context.getProfileId() == null || context.hasErrors()) {
            return false;
        }

        // Check document status - should be ready for validation
        if (context.getDocumentId() != null) {
            CaseDocument.DocumentStatus currentStatus = getCurrentDocumentStatus(context.getDocumentId());
            boolean statusReady = (currentStatus == CaseDocument.DocumentStatus.OCR_COMPLETED
                    || currentStatus == CaseDocument.DocumentStatus.VALIDATION_FAILED);

            if (!statusReady) {
                log.debug("ValidationNode cannot handle - current status: {}", currentStatus);
                return false;
            }
        }

        return context.getDocumentId() != null && !context.hasErrors();
    }

    @Override
    public int getOrder() {
        // Run after TypedOcrProcessingNode (order 3) but before ProfileConsolidationNode
        // (order 5)
        // Must be > 3 to ensure OCR has completed and documentType is set
        return 4;
    }

    /**
     * Prepare validation configuration based on document context Domain logic: Use
     * isolated validation per document type to prevent chain reactions
     */
    private LegalValidationEngine.ValidationConfig prepareValidationConfig(DocumentContext context) {
        LegalValidationEngine.ValidationConfig config;

        // Create configuration based on mode
        switch (validationMode.toUpperCase()) {
            case "CRITICAL_ONLY":
                config = LegalValidationEngine.ValidationConfig.criticalOnly();
                break;
            case "FAST":
                config = LegalValidationEngine.ValidationConfig.fast();
                break;
            case "COMPREHENSIVE":
                config = LegalValidationEngine.ValidationConfig.comprehensive();
                break;
            default:
                config = LegalValidationEngine.ValidationConfig.defaultConfig();
                break;
        }

        // Enable isolated validation to prevent chain reactions
        DocumentType documentType = context.getDocumentType();
        if (documentType != null && documentType.requiresIsolatedValidation()) {
            LegalRuleCategory category = documentType.getValidationCategory();

            // Configure isolated validation for this document type only
            config.setIsolatedMode(true);
            config.setRestrictToSingleCategory(category);

            log.info("Configured isolated validation for documentType: {} -> category: {}", documentType, category);
        }
        else {
            log.info("Using non-isolated validation for documentType: {}", documentType);
        }

        // Enhance configuration with document context
        enhanceConfigWithDocumentContext(config, context);

        return config;
    }

    /**
     * Enhance validation config with document context metadata
     */
    private void enhanceConfigWithDocumentContext(LegalValidationEngine.ValidationConfig config,
            DocumentContext context) {
        Map<String, Object> customParams = new HashMap<>();

        // Add workflow type context for document-level validation prompt
        if (context.getWorkflowType() != null) {
            customParams.put("workflowType", context.getWorkflowType().name());
        }

        // Add document type context
        if (context.getDocumentType() != null) {
            customParams.put("triggerDocumentType", context.getDocumentType().name());
        }

        // Add document metadata if available
        if (context.getMetadata() != null) {
            customParams.put("documentContext", context.getMetadata());
        }

        // Add processing confidence if available
        if (context.getConsolidationConfidence() != null) {
            customParams.put("consolidationConfidence", context.getConsolidationConfidence());
        }

        // Add batch processing context if available
        if (context.getMetadata() != null && context.getMetadata().containsKey("triggered_by")) {
            customParams.put("triggeredBy", context.getMetadata().get("triggered_by"));
            if (context.getMetadata().containsKey("batch_id")) {
                customParams.put("batchId", context.getMetadata().get("batch_id"));
            }
        }

        config.setCustomParameters(customParams);

        log.debug("Enhanced validation config with document context: workflowType={}, documentType={}, batchContext={}",
                context.getWorkflowType(), context.getDocumentType(), customParams.get("triggeredBy"));
    }

    /**
     * Check if all CRITICAL legal rule results are resolved This is the key business
     * logic that controls profile consolidation
     *
     * Note: Issues marked as "ignored" are considered resolved since ignore() sets
     * isResolved = true
     */
    private boolean checkCriticalIssuesResolved(LegalValidationEngine.ValidationExecutionResult validationResult) {
        if (!validationResult.hasCriticalFailures()) {
            return true;
        }

        // Get all current validation results for the profile
        List<LegalValidationResult> criticalResults = validationResult.getValidationResults()
            .stream()
            .filter(result -> result.getSeverity() == ValidationSeverity.CRITICAL)
            .filter(result -> result.isFailure())
            .toList();

        if (criticalResults.isEmpty()) {
            return true;
        }

        // Count unresolved critical issues (resolved includes both fixed and ignored)
        long unresolvedCriticalCount = criticalResults.stream()
            .filter(result -> !Boolean.TRUE.equals(result.getIsResolved()))
            .count();

        // Count ignored issues for logging
        long ignoredCriticalCount = criticalResults.stream().filter(LegalValidationResult::isIgnored).count();

        boolean canProceed = unresolvedCriticalCount == 0;

        log.info("Critical issues check: {} total critical failures, {} unresolved, {} ignored, can proceed: {}",
                criticalResults.size(), unresolvedCriticalCount, ignoredCriticalCount, canProceed);

        return canProceed;
    }

    /**
     * Update context metadata with validation results
     */
    private void updateValidationContextMetadata(DocumentContext context,
            LegalValidationEngine.ValidationExecutionResult validationResult, boolean canProceedToConsolidation) {
        Map<String, Object> metadata = context.getMetadata();
        if (metadata == null) {
            metadata = new HashMap<>();
            context.setMetadata(metadata);
        }

        // Create validation metadata from LegalValidationEngine results
        Map<String, Object> validationMeta = new HashMap<>();
        validationMeta.put("validation_executed", true);
        validationMeta.put("validation_engine_used", "LegalValidationEngine");
        validationMeta.put("validation_success", validationResult.isSuccess());
        validationMeta.put("has_blocking_issues", validationResult.hasBlockingIssues());
        validationMeta.put("has_critical_failures", validationResult.hasCriticalFailures());
        validationMeta.put("can_proceed_to_consolidation", canProceedToConsolidation);
        validationMeta.put("execution_time_ms", validationResult.getExecutionTimeMs());
        validationMeta.put("execution_method", validationResult.getExecutionMethod());

        if (validationResult.getValidationResults() != null) {
            validationMeta.put("total_validations", validationResult.getValidationResults().size());
            long criticalCount = validationResult.getValidationResults()
                .stream()
                .filter(r -> r.getSeverity() == ValidationSeverity.CRITICAL)
                .filter(r -> r.isFailure())
                .count();
            validationMeta.put("critical_issues", criticalCount);
        }

        if (validationResult.getSummary() != null) {
            LegalValidationEngine.ValidationSummary summary = validationResult.getSummary();
            validationMeta.put("overall_score", summary.getOverallScore());
            validationMeta.put("completion_percentage", summary.getCompletionPercentage());
            validationMeta.put("ready_for_submission", summary.isReadyForSubmission());
            validationMeta.put("validation_passed", !summary.isHasBlockingIssues());
        }

        metadata.put("validation", validationMeta);
    }

    /**
     * Add ALL validation errors to context to prevent unvalidated documents from being
     * imported to profile This ensures that any document with validation failures is
     * blocked from profile consolidation ENHANCED: Also handles system-level validation
     * errors (e.g., document relevance)
     */
    private void addAllValidationErrors(DocumentContext context,
            LegalValidationEngine.ValidationExecutionResult validationResult, CaseDocument document) {

        // HOTFIX: Handle system-level validation errors (e.g., irrelevant document
        // content)
        if (validationResult.getExecutionErrors() != null && !validationResult.getExecutionErrors().isEmpty()) {
            for (String executionError : validationResult.getExecutionErrors()) {
                if (executionError.startsWith("IRRELEVANT_DOCUMENT_CONTENT:")) {
                    // Extract validation error details from metadata
                    Map<String, Object> validationError = getValidationErrorFromMetadata(validationResult);
                    if (validationError != null) {
                        String errorCode = "IRRELEVANT_DOCUMENT_CONTENT";
                        String message = (String) validationError.get("message");
                        String suggestion = (String) validationError.get("suggestion");

                        String errorMsg = String.format("[CRITICAL] %s", message);
                        String details = String.format(
                                "Document: %s\nSuggestion: %s\nValidation Type: Document Relevance Check",
                                document.getTitle() != null ? document.getTitle() : document.getId(), suggestion);

                        context.addError(new ProcessingError(errorCode, errorMsg, details));
                        log.warn("Added document relevance error for document {}: {}", document.getId(), message);
                    }
                }
            }
        }

        if (validationResult.getValidationResults() == null) {
            return;
        }

        // Get all failed validation results (regardless of severity)
        List<LegalValidationResult> failedValidations = validationResult.getValidationResults()
            .stream()
            .filter(result -> result.isFailure())
            .filter(result -> !Boolean.TRUE.equals(result.getIsResolved())) // Exclude
                                                                            // resolved
                                                                            // issues
            .toList();

        if (failedValidations.isEmpty()) {
            // Only log success if there were no execution errors either
            if (validationResult.getExecutionErrors() == null || validationResult.getExecutionErrors().isEmpty()) {
                log.info("✅ Document {} ({}) passed all validations, allowing profile import", document.getId(),
                        document.getDocumentType());
            }
            return;
        }

        // Add each validation failure as a processing error
        for (LegalValidationResult issue : failedValidations) {
            String errorCode = determineErrorCode(issue.getSeverity());
            String errorMsg = String.format("[%s] %s (Field: %s, Document: %s)", issue.getSeverity().name(),
                    issue.getMessage() != null ? issue.getMessage() : "Validation failed",
                    issue.getFieldPath() != null ? issue.getFieldPath() : "unknown",
                    document.getTitle() != null ? document.getTitle() : document.getId());

            String details = buildErrorDetails(issue, document);

            context.addError(new ProcessingError(errorCode, errorMsg, details));
        }

        log.warn(
                "🚫 BLOCKED document {} ({}) from profile import due to {} validation failures: {} critical, {} warning, {} info. "
                        + "Document will not be consolidated until all issues are resolved or ignored.",
                document.getId(), document.getDocumentType(), failedValidations.size(),
                failedValidations.stream().filter(r -> r.getSeverity() == ValidationSeverity.CRITICAL).count(),
                failedValidations.stream().filter(r -> r.getSeverity() == ValidationSeverity.WARNING).count(),
                failedValidations.stream().filter(r -> r.getSeverity() == ValidationSeverity.INFO).count());
    }

    /**
     * Determine error code based on validation severity
     */
    private String determineErrorCode(ValidationSeverity severity) {
        switch (severity) {
            case CRITICAL:
                return "CRITICAL_VALIDATION_ISSUE";
            case WARNING:
                return "WARNING_VALIDATION_ISSUE";
            case INFO:
                return "INFO_VALIDATION_ISSUE";
            default:
                return "VALIDATION_ISSUE";
        }
    }

    /**
     * Build detailed error description for validation issue
     */
    private String buildErrorDetails(LegalValidationResult issue, CaseDocument document) {
        StringBuilder details = new StringBuilder();

        // Basic information
        details.append("Document: ")
            .append(document.getTitle() != null ? document.getTitle() : document.getId())
            .append(" (")
            .append(document.getDocumentType())
            .append(")\n");

        details.append("Severity: ").append(issue.getSeverity()).append("\n");
        details.append("Status: ").append(issue.getStatus()).append("\n");

        // // Rule information
        // if (issue.getLegalRule() != null) {
        // details.append("Rule:
        // ").append(issue.getLegalRule().getRuleTitle()).append("\n");
        // details.append("Category: ").append(issue.getCategory()).append("\n");
        // }

        // Detailed explanation
        if (issue.getDetailedExplanation() != null && !issue.getDetailedExplanation().trim().isEmpty()) {
            details.append("Explanation: ").append(issue.getDetailedExplanation()).append("\n");
        }

        // Confidence score
        if (issue.getConfidenceScore() != null) {
            details.append("Confidence: ").append(String.format("%.2f", issue.getConfidenceScore())).append("\n");
        }

        return details.toString().trim();
    }

    /**
     * Process validation results from document-specific validation Domain logic: Handle
     * document validation results in isolated context
     */
    private void processDocumentValidationResults(DocumentContext context, CaseDocument document,
            LegalValidationEngine.ValidationExecutionResult validationResult) {

        // Check if all CRITICAL issues are resolved
        boolean canProceedToConsolidation = checkCriticalIssuesResolved(validationResult);

        // Update context with validation metadata
        updateDocumentValidationContextMetadata(context, document, validationResult, canProceedToConsolidation);

        // Add validation issues as errors to prevent unvalidated documents from being
        // imported to profile
        addAllValidationErrors(context, validationResult, document);

        // Handle blocking critical issues (legacy behavior for critical-only blocking)
        if (blockOnCritical && validationResult.hasCriticalFailures() && !canProceedToConsolidation) {
            log.warn("Blocking processing due to unresolved critical validation issues for document: {}",
                    document.getId());
        }

        // Log validation summary
        if (validationResult.getSummary() != null) {
            LegalValidationEngine.ValidationSummary summary = validationResult.getSummary();
            log.info("Document validation summary for {} ({}): {} total, {} critical issues, {} passed, ready: {}",
                    document.getId(), document.getDocumentType(), summary.getTotalValidations(),
                    summary.getCriticalIssues(), summary.getPassedValidations(), summary.isReadyForSubmission());
        }
    }

    /**
     * Update context metadata with document validation results
     */
    private void updateDocumentValidationContextMetadata(DocumentContext context, CaseDocument document,
            LegalValidationEngine.ValidationExecutionResult validationResult, boolean canProceedToConsolidation) {
        Map<String, Object> metadata = context.getMetadata();
        if (metadata == null) {
            metadata = new HashMap<>();
            context.setMetadata(metadata);
        }

        // Create document validation metadata
        Map<String, Object> validationMeta = new HashMap<>();
        validationMeta.put("validation_executed", true);
        validationMeta.put("validation_type", "DOCUMENT_VALIDATION");
        validationMeta.put("document_id", document.getId());

        // Handle null documentType gracefully
        DocumentType docType = document.getDocumentType();
        if (docType != null) {
            validationMeta.put("document_type", docType.name());
            validationMeta.put("validation_category", docType.getValidationCategory().name());
        }
        else {
            validationMeta.put("document_type", "UNKNOWN");
            validationMeta.put("validation_category", "UNKNOWN");
            log.warn("Document {} has null documentType during validation metadata update", document.getId());
        }
        validationMeta.put("validation_engine_used", "LegalValidationEngine");
        validationMeta.put("validation_success", validationResult.isSuccess());
        validationMeta.put("has_blocking_issues", validationResult.hasBlockingIssues());
        validationMeta.put("has_critical_failures", validationResult.hasCriticalFailures());
        validationMeta.put("can_proceed_to_consolidation", canProceedToConsolidation);
        validationMeta.put("execution_time_ms", validationResult.getExecutionTimeMs());
        validationMeta.put("execution_method", validationResult.getExecutionMethod());
        validationMeta.put("isolated_validation", true);

        if (validationResult.getValidationResults() != null) {
            validationMeta.put("total_validations", validationResult.getValidationResults().size());
            long criticalCount = validationResult.getValidationResults()
                .stream()
                .filter(r -> r.getSeverity() == ValidationSeverity.CRITICAL)
                .filter(r -> r.isFailure())
                .count();
            validationMeta.put("critical_issues", criticalCount);
        }

        if (validationResult.getSummary() != null) {
            LegalValidationEngine.ValidationSummary summary = validationResult.getSummary();
            validationMeta.put("overall_score", summary.getOverallScore());
            validationMeta.put("completion_percentage", summary.getCompletionPercentage());
            validationMeta.put("ready_for_submission", summary.isReadyForSubmission());
            validationMeta.put("validation_passed", !summary.isHasBlockingIssues());
        }

        metadata.put("documentValidation", validationMeta);

        // Convert validation results to frontend-friendly format and store in dedicated
        // field
        List<Map<String, Object>> validationIssues = convertValidationResultsToIssues(validationResult);
        context.setValidationIssues(validationIssues);

        // Set validation metadata in dedicated field to avoid confusion with OCR metadata
        context.setValidationMetadataValue("validation_executed", true);
        context.setValidationMetadataValue("document_id", document.getId());
        context.setValidationMetadataValue("document_type",
                document.getDocumentType() != null ? document.getDocumentType().name() : "UNKNOWN");
        context.setValidationMetadataValue("validation_success", validationResult.isSuccess());
        context.setValidationMetadataValue("total_validations",
                validationResult.getValidationResults() != null ? validationResult.getValidationResults().size() : 0);
        context.setValidationMetadataValue("critical_issues_count", context.getCriticalValidationIssuesCount());

        log.debug(
                "Updated document validation for document: {} type: {} with {} validation issues (separate from OCR metadata)",
                document.getId(), document.getDocumentType() != null ? document.getDocumentType() : "UNKNOWN",
                validationIssues.size());
    }

    /**
     * Convert validation results to frontend-friendly validation issues format
     */
    private List<Map<String, Object>> convertValidationResultsToIssues(
            LegalValidationEngine.ValidationExecutionResult validationResult) {
        List<Map<String, Object>> issues = new ArrayList<>();

        if (validationResult.getValidationResults() == null) {
            return issues;
        }

        for (LegalValidationResult result : validationResult.getValidationResults()) {
            // Only include failed validations and warnings that need attention
            if (result.isFailure() || result.requiresAttention()) {
                Map<String, Object> issue = new HashMap<>();

                // Basic issue information
                issue.put("type", determineIssueType(result));
                issue.put("message", result.getMessage() != null ? result.getMessage() : "Validation issue detected");
                issue.put("severity", result.getSeverity().name().toLowerCase());
                issue.put("field_path", result.getFieldPath());
                issue.put("status", result.getStatus().name());

                // Additional details
                if (result.getDetailedExplanation() != null) {
                    issue.put("detailed_explanation", result.getDetailedExplanation());
                }

                if (result.getRecommendedActions() != null && !result.getRecommendedActions().isEmpty()) {
                    issue.put("recommended_actions", result.getRecommendedActions());
                }

                // Validation metadata
                issue.put("confidence_score", result.getConfidenceScore());
                issue.put("is_resolved", Boolean.TRUE.equals(result.getIsResolved()));
                issue.put("is_acknowledged", Boolean.TRUE.equals(result.getIsAcknowledged()));
                issue.put("rule_category", result.getCategory().name());

                // Rule information
                if (result.getLegalRule() != null) {
                    issue.put("rule_id", result.getLegalRule().getId());
                    issue.put("rule_title", result.getLegalRule().getRuleTitle());
                }

                issues.add(issue);
            }
        }

        // Sort by severity (critical first) and confidence (lower confidence first)
        issues.sort((a, b) -> {
            String severityA = (String) a.get("severity");
            String severityB = (String) b.get("severity");

            // Critical issues first
            if ("critical".equals(severityA) && !"critical".equals(severityB)) {
                return -1;
            }
            else if (!"critical".equals(severityA) && "critical".equals(severityB)) {
                return 1;
            }

            // Then by confidence score (lower first - more likely to need attention)
            Double confA = (Double) a.getOrDefault("confidence_score", 0.5);
            Double confB = (Double) b.getOrDefault("confidence_score", 0.5);
            return Double.compare(confA, confB);
        });

        return issues;
    }

    /**
     * Determine issue type based on validation result
     */
    private String determineIssueType(LegalValidationResult result) {
        if (result.getSeverity() == ValidationSeverity.CRITICAL) {
            return "conflict"; // Critical issues are treated as conflicts
        }
        else if (result.getSeverity() == ValidationSeverity.WARNING) {
            return "warning";
        }
        else {
            return "info";
        }
    }

    /**
     * Extract validation error details from execution metadata HOTFIX: Helper method to
     * get structured validation error information
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> getValidationErrorFromMetadata(
            LegalValidationEngine.ValidationExecutionResult validationResult) {
        try {
            if (validationResult.getExecutionMetadata() != null) {
                Object validationError = validationResult.getExecutionMetadata().get("validation_error");
                if (validationError instanceof Map) {
                    return (Map<String, Object>) validationError;
                }
            }
        }
        catch (Exception e) {
            log.warn("Failed to extract validation error from metadata: {}", e.getMessage());
        }
        return null;
    }

}