package com.cosxai.legalcase.service.legal;

import com.cosxai.legalcase.domain.LegalRule;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Legal context engineering service implementing the four context engineering strategies
 * from LangChain blog: Write Context, Select Context, Compress Context, Isolate Context
 */
public interface LegalContextEngineeringService {

    /**
     * Strategy 1: Write Context - Organize legal knowledge for optimal LLM comprehension
     */
    StructuredContext writeContext(List<LegalRule> rules, Profile profile);

    /**
     * Strategy 2: Select Context - Choose the most relevant context for validation scope
     */
    ContextSelectionResult selectContext(List<LegalRule> rules, ValidationScope scope);

    /**
     * Strategy 3: Compress Context - Reduce token usage while maintaining key information
     */
    CompressedContext compressContext(StructuredContext context, int maxTokens, List<String> preserveCategories);

    /**
     * Strategy 4: Isolate Context - Create focused context for specific validation tasks
     */
    IsolatedContext isolateContext(List<LegalRule> rules, String fieldPath, String validationType);

    /**
     * Combined context engineering workflow
     */
    EngineeringResult engineerContext(List<LegalRule> rules, Profile profile, ValidationScope scope,
            ContextConfig config);

    /**
     * Validation scope definition
     */
    @Data
    class ValidationScope {

        private List<String> fieldPaths;

        private List<LegalRuleCategory> categories;

        private boolean criticalOnly;

        private String validationType; // "COMPREHENSIVE", "CRITICAL", "FAST",
                                       // "FIELD_SPECIFIC"

        private Map<String, Object> contextHints;

        public static ValidationScope comprehensive() {
            ValidationScope scope = new ValidationScope();
            scope.validationType = "COMPREHENSIVE";
            scope.criticalOnly = false;
            return scope;
        }

        public static ValidationScope critical() {
            ValidationScope scope = new ValidationScope();
            scope.validationType = "CRITICAL";
            scope.criticalOnly = true;
            return scope;
        }

        public static ValidationScope forField(String fieldPath) {
            ValidationScope scope = new ValidationScope();
            scope.validationType = "FIELD_SPECIFIC";
            scope.fieldPaths = List.of(fieldPath);
            return scope;
        }

    }

    /**
     * Context configuration for engineering process
     */
    @Data
    class ContextConfig {

        private int maxTokens = 8000;

        private double compressionRatio = 0.7;

        private boolean includeExamples = true;

        private boolean includeRecommendations = true;

        private List<String> priorityCategories;

        private String outputFormat = "STRUCTURED"; // "STRUCTURED", "NARRATIVE",
                                                    // "BULLET_POINTS"

    }

    /**
     * Structured context result from Write Context strategy
     */
    @Data
    class StructuredContext {

        private Map<LegalRuleCategory, List<LegalRule>> rulesByCategory;

        private List<String> keyRequirements;

        private List<String> criticalWarnings;

        private Map<String, Object> contextMetadata;

        private String structuredText;

        private int estimatedTokens;

        /**
         * Get formatted context for LLM consumption
         */
        public String getFormattedForLLM() {
            StringBuilder sb = new StringBuilder();
            sb.append("LEGAL VALIDATION CONTEXT\n");
            sb.append("========================\n\n");

            // Add critical warnings first
            if (criticalWarnings != null && !criticalWarnings.isEmpty()) {
                sb.append("CRITICAL REQUIREMENTS:\n");
                criticalWarnings.forEach(warning -> sb.append("• ").append(warning).append("\n"));
                sb.append("\n");
            }

            // Add key requirements
            if (keyRequirements != null && !keyRequirements.isEmpty()) {
                sb.append("KEY REQUIREMENTS:\n");
                keyRequirements.forEach(req -> sb.append("• ").append(req).append("\n"));
                sb.append("\n");
            }

            // Add structured text if available
            if (structuredText != null && !structuredText.trim().isEmpty()) {
                sb.append("DETAILED RULES:\n");
                sb.append(structuredText);
            }

            return sb.toString();
        }

    }

    /**
     * Context selection result from Select Context strategy
     */
    @Data
    class ContextSelectionResult {

        private List<LegalRule> selectedRules;

        private Map<String, Double> selectionScores;

        private String selectionRationale;

        private List<LegalRule> excludedRules;

        private Map<String, Object> selectionMetadata;

        /**
         * Get summary of selection process
         */
        public String getSelectionSummary() {
            return String.format("Selected %d rules, excluded %d rules. %s",
                    selectedRules != null ? selectedRules.size() : 0, excludedRules != null ? excludedRules.size() : 0,
                    selectionRationale != null ? selectionRationale : "No rationale provided");
        }

    }

    /**
     * Compressed context result from Compress Context strategy
     */
    @Data
    class CompressedContext {

        private String compressedText;

        private int originalTokens;

        private int compressedTokens;

        private double compressionRatio;

        private List<String> preservedElements;

        private List<String> removedElements;

        private Map<String, Object> compressionMetadata;

        /**
         * Check if compression was successful
         */
        public boolean isCompressionSuccessful() {
            return compressedTokens < originalTokens && compressionRatio > 0;
        }

        /**
         * Get compression statistics
         */
        public String getCompressionStats() {
            return String.format("Compressed from %d to %d tokens (%.1f%% reduction)", originalTokens, compressedTokens,
                    (1 - compressionRatio) * 100);
        }

    }

    /**
     * Isolated context result from Isolate Context strategy
     */
    @Data
    class IsolatedContext {

        private String focusedContext;

        private String fieldPath;

        private String validationType;

        private List<LegalRule> relevantRules;

        private Map<String, Object> fieldSpecificMetadata;

        private List<String> validationInstructions;

        /**
         * Get focused validation prompt
         */
        public String getValidationPrompt() {
            StringBuilder sb = new StringBuilder();
            sb.append("FOCUSED VALIDATION TASK\n");
            sb.append("======================\n\n");
            sb.append("Field: ").append(fieldPath != null ? fieldPath : "Unknown").append("\n");
            sb.append("Validation Type: ").append(validationType != null ? validationType : "General").append("\n\n");

            if (validationInstructions != null && !validationInstructions.isEmpty()) {
                sb.append("INSTRUCTIONS:\n");
                validationInstructions.forEach(instruction -> sb.append("• ").append(instruction).append("\n"));
                sb.append("\n");
            }

            if (focusedContext != null && !focusedContext.trim().isEmpty()) {
                sb.append("CONTEXT:\n");
                sb.append(focusedContext);
            }

            return sb.toString();
        }

    }

    /**
     * Complete engineering result combining all strategies
     */
    @Data
    class EngineeringResult {

        private StructuredContext structuredContext;

        private ContextSelectionResult selectionResult;

        private CompressedContext compressedContext;

        private IsolatedContext isolatedContext;

        private String finalContext;

        private Map<String, Object> engineeringMetadata;

        private long processingTimeMs;

        /**
         * Get the best context based on configuration
         */
        public String getBestContext(ContextConfig config) {
            if (isolatedContext != null && config.getOutputFormat().equals("FOCUSED")) {
                return isolatedContext.getValidationPrompt();
            }
            else if (compressedContext != null && compressedContext.isCompressionSuccessful()) {
                return compressedContext.getCompressedText();
            }
            else if (structuredContext != null) {
                return structuredContext.getFormattedForLLM();
            }
            else {
                return finalContext;
            }
        }

        /**
         * Get engineering summary
         */
        public String getEngineeringSummary() {
            StringBuilder sb = new StringBuilder();
            sb.append("Context Engineering Summary:\n");

            if (structuredContext != null) {
                sb.append("• Structured: ").append(structuredContext.getEstimatedTokens()).append(" tokens\n");
            }

            if (selectionResult != null) {
                sb.append("• Selection: ").append(selectionResult.getSelectionSummary()).append("\n");
            }

            if (compressedContext != null) {
                sb.append("• Compression: ").append(compressedContext.getCompressionStats()).append("\n");
            }

            sb.append("• Processing time: ").append(processingTimeMs).append("ms");

            return sb.toString();
        }

    }

}