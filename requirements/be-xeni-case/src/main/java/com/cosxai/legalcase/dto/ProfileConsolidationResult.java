package com.cosxai.legalcase.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Result DTO for profile consolidation operations Contains consolidated profile data and
 * detailed processing information
 */
@Data
@Builder
public class ProfileConsolidationResult {

    /**
     * Whether the consolidation was successful
     */
    private boolean success;

    /**
     * Consolidated profile data (matches profile template structure)
     */
    private Map<String, Object> consolidatedProfile;

    /**
     * Overall consolidation confidence score (0.0 - 1.0)
     */
    private double consolidationConfidence;

    /**
     * Strategy that was used for consolidation
     */
    private String strategyUsed;

    /**
     * Consolidation summary with statistics
     */
    private ConsolidationSummary consolidationSummary;

    /**
     * Detailed field mappings (if requested)
     */
    private List<FieldMapping> fieldMappings;

    /**
     * Validation summary with any issues found
     */
    private ValidationSummary validationSummary;

    /**
     * Processing status and timing information
     */
    private ProcessingStatus processingStatus;

    /**
     * Error message if consolidation failed
     */
    private String errorMessage;

    /**
     * Documents that had errors during processing
     */
    private List<String> documentsWithErrors;

    /**
     * Timestamp when consolidation was completed
     */
    private LocalDateTime completedAt;

    /**
     * Profile ID if profile was saved
     */
    private String profileId;

    // ========== Nested DTOs ==========

    @Data
    @Builder
    public static class ConsolidationSummary {

        private int documentsProcessed;

        private int fieldsUpdated;

        private int fieldsAdded;

        private int fieldsConflicted;

        private double dataQualityScore;

        private double completionPercentage;

        private List<String> updatedFields;

        private List<ConflictResolution> conflictedFields;

    }

    @Data
    @Builder
    public static class ConflictResolution {

        private String field;

        private String conflictResolution;

        private String winningDocument;

        private double winningConfidence;

        private String losingDocument;

        private double losingConfidence;

    }

    @Data
    @Builder
    public static class FieldMapping {

        private String sourceDocument;

        private String sourceField;

        private String targetField;

        private double confidence;

        private String mappingReason;

        private Object sourceValue;

        private Object targetValue;

    }

    @Data
    @Builder
    public static class ValidationSummary {

        private int totalValidationIssues;

        private int criticalValidationIssues;

        private List<ValidationIssue> issues;

        private ConsistencyChecks consistencyChecks;

    }

    @Data
    @Builder
    public static class ValidationIssue {

        private String issueCode;

        private List<String> fields;

        private String severity;

        private String description;

        private String resolution;

    }

    @Data
    @Builder
    public static class ConsistencyChecks {

        private String nameConsistency;

        private String dateConsistency;

        private String documentNumberConsistency;

        private String addressConsistency;

    }

    @Data
    @Builder
    public static class ProcessingStatus {

        private boolean success;

        private List<String> documentsWithErrors;

        private String errorMessage;

        private long consolidationTimeMs;

        private LocalDateTime processedAt;

    }

    // ========== Helper Methods ==========

    /**
     * Check if consolidation was successful with no critical issues
     */
    public boolean isFullySuccessful() {
        return success && (validationSummary == null || validationSummary.getCriticalValidationIssues() == 0)
                && (documentsWithErrors == null || documentsWithErrors.isEmpty());
    }

    /**
     * Get the number of documents that were successfully processed
     */
    public int getSuccessfulDocumentsCount() {
        if (consolidationSummary == null)
            return 0;

        int totalDocs = consolidationSummary.getDocumentsProcessed();
        int errorDocs = documentsWithErrors != null ? documentsWithErrors.size() : 0;

        return totalDocs - errorDocs;
    }

    /**
     * Check if there were any validation warnings or errors
     */
    public boolean hasValidationIssues() {
        return validationSummary != null && validationSummary.getTotalValidationIssues() > 0;
    }

    /**
     * Check if there were any critical validation issues
     */
    public boolean hasCriticalIssues() {
        return validationSummary != null && validationSummary.getCriticalValidationIssues() > 0;
    }

    /**
     * Get overall quality score combining confidence and data quality
     */
    public double getOverallQualityScore() {
        if (consolidationSummary == null) {
            return consolidationConfidence;
        }

        return (consolidationConfidence + consolidationSummary.getDataQualityScore()) / 2.0;
    }

}