package com.cosxai.legalcase.service.legal;

import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.enums.ValidationStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Legal validation engine - Core orchestrator for legal knowledge validation Coordinates
 * RAG retrieval, context engineering, and LLM-based validation
 */
public interface LegalValidationEngine {

    /**
     * Validate a complete profile against legal requirements
     */
    ValidationExecutionResult validateProfile(Profile profile, LegalCase legalCase, ValidationConfig config);

    /**
     * Validate a specific field path against legal requirements
     */
    ValidationExecutionResult validateFieldPath(Profile profile, LegalCase legalCase, String fieldPath,
            ValidationConfig config);

    /**
     * Validate a profile against rules from a single category only (isolated validation)
     * Domain logic: Prevents chain reactions by limiting validation scope
     */
    ValidationExecutionResult validateProfileForCategory(Profile profile, LegalCase legalCase,
            LegalRuleCategory category, ValidationConfig config);

    /**
     * Validate a single document based on its OCR results (document.metadataJson) Domain
     * logic: True document-level isolation - only validates the current document's
     * content
     * @param document The document with OCR results in metadataJson
     * @param legalCase The legal case context
     * @param config Validation configuration
     * @return Validation results for this specific document only
     */
    ValidationExecutionResult validateDocument(CaseDocument document, LegalCase legalCase, ValidationConfig config);

    /**
     * Execute validation using pre-selected context and rules
     */
    ValidationExecutionResult executeValidationWithContext(Profile profile, LegalCase legalCase,
            String engineeredContext, List<LegalRule> applicableRules, ValidationConfig config);

    /**
     * Aggregate and process multiple validation results
     */
    ValidationSummary aggregateValidationResults(List<LegalValidationResult> results);

    /**
     * Validation configuration for different scenarios
     */
    @Data
    class ValidationConfig {

        private String mode = "DEFAULT"; // DEFAULT, CRITICAL_ONLY, FAST, COMPREHENSIVE

        private BigDecimal confidenceThreshold = BigDecimal.valueOf(0.7);

        private int maxRulesPerValidation = 20;

        private boolean saveResults = true;

        private boolean includeRecommendations = true;

        private List<LegalRuleCategory> focusCategories;

        private List<String> excludeFieldPaths;

        private Map<String, Object> customParameters;

        // New fields for isolated validation (prevent chain reactions)
        private boolean isolatedMode = false;

        private LegalRuleCategory restrictToSingleCategory;

        public static ValidationConfig defaultConfig() {
            return new ValidationConfig();
        }

        public static ValidationConfig criticalOnly() {
            ValidationConfig config = new ValidationConfig();
            config.mode = "CRITICAL_ONLY";
            config.confidenceThreshold = BigDecimal.valueOf(0.8);
            config.includeRecommendations = false;
            return config;
        }

        public static ValidationConfig fast() {
            ValidationConfig config = new ValidationConfig();
            config.mode = "FAST";
            config.confidenceThreshold = BigDecimal.valueOf(0.6);
            config.maxRulesPerValidation = 10;
            config.includeRecommendations = false;
            return config;
        }

        public static ValidationConfig comprehensive() {
            ValidationConfig config = new ValidationConfig();
            config.mode = "COMPREHENSIVE";
            config.confidenceThreshold = BigDecimal.valueOf(0.75);
            config.maxRulesPerValidation = 50;
            config.includeRecommendations = true;
            return config;
        }

    }

    /**
     * Validation execution result containing all validation outcomes
     */
    @Data
    class ValidationExecutionResult {

        private boolean success;

        private List<LegalValidationResult> validationResults;

        private ValidationSummary summary;

        private String executionMethod;

        private Map<String, Object> executionMetadata;

        private long executionTimeMs;

        private LocalDateTime executedAt;

        private List<String> executionErrors;

        /**
         * Check if there are any blocking issues
         */
        public boolean hasBlockingIssues() {
            return validationResults != null && validationResults.stream().anyMatch(LegalValidationResult::isBlocking);
        }

        /**
         * Check if there are any critical failures
         */
        public boolean hasCriticalFailures() {
            return validationResults != null && validationResults.stream()
                .anyMatch(result -> result.getSeverity() == ValidationSeverity.CRITICAL
                        && result.getStatus() == ValidationStatus.FAILED);
        }

    }

    /**
     * Validation summary with aggregated statistics
     */
    @Data
    class ValidationSummary {

        private int totalValidations;

        private int passedValidations;

        private int failedValidations;

        private int warningValidations;

        private int skippedValidations;

        private int criticalIssues;

        private int warningIssues;

        private int infoItems;

        private int recommendationItems;

        private BigDecimal overallScore;

        private boolean hasBlockingIssues;

        private List<String> criticalMessages;

        private List<String> warningMessages;

        private List<String> recommendations;

        private Map<LegalRuleCategory, Integer> issuesByCategory;

        private LocalDateTime validatedAt;

        /**
         * Calculate overall validation score (0.0 to 1.0)
         */
        public BigDecimal calculateOverallScore() {
            if (totalValidations == 0) {
                return BigDecimal.ZERO;
            }

            // Weight different types of validations
            double score = 0.0;
            score += passedValidations * 1.0;
            score += warningValidations * 0.7;
            score += failedValidations * 0.0;
            score += skippedValidations * 0.5;

            // Apply penalty for critical issues
            if (criticalIssues > 0) {
                score *= (1.0 - (criticalIssues * 0.2)); // 20% penalty per critical issue
            }

            double finalScore = Math.max(0.0, Math.min(1.0, score / totalValidations));
            this.overallScore = BigDecimal.valueOf(finalScore).setScale(4, java.math.RoundingMode.HALF_UP);
            return this.overallScore;
        }

        /**
         * Get completion percentage (0-100)
         */
        public int getCompletionPercentage() {
            if (totalValidations == 0) {
                return 0;
            }
            int completed = passedValidations + failedValidations + warningValidations;
            return (completed * 100) / totalValidations;
        }

        /**
         * Check if profile is ready for submission
         */
        public boolean isReadyForSubmission() {
            return !hasBlockingIssues && criticalIssues == 0 && failedValidations == 0;
        }

        /**
         * Get validation status description
         */
        public String getStatusDescription() {
            if (hasBlockingIssues || criticalIssues > 0) {
                return "Critical issues need to be resolved";
            }
            else if (failedValidations > 0) {
                return "Failed validations need attention";
            }
            else if (warningValidations > 0) {
                return "Warnings should be reviewed";
            }
            else if (passedValidations == totalValidations) {
                return "All validations passed";
            }
            else {
                return "Validation in progress";
            }
        }

        /**
         * Get action items based on validation results
         */
        public List<String> getActionItems() {
            List<String> actions = new java.util.ArrayList<>();

            if (criticalIssues > 0) {
                actions.add("Resolve " + criticalIssues + " critical issue" + (criticalIssues > 1 ? "s" : ""));
            }

            if (failedValidations > 0) {
                actions.add("Address " + failedValidations + " failed validation" + (failedValidations > 1 ? "s" : ""));
            }

            if (warningValidations > 0) {
                actions.add("Review " + warningValidations + " warning" + (warningValidations > 1 ? "s" : ""));
            }

            if (skippedValidations > 0) {
                actions.add("Complete missing data for " + skippedValidations + " skipped validation"
                        + (skippedValidations > 1 ? "s" : ""));
            }

            if (actions.isEmpty()) {
                actions.add("No immediate actions required");
            }

            return actions;
        }

    }

}