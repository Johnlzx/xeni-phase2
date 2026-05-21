package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.Profile;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Request DTO for profile consolidation operations Contains all parameters needed for
 * AI-driven profile data consolidation
 */
@Data
@Builder
public class ProfileConsolidationRequest {

    /**
     * Case ID for context and logging
     */
    private String caseId;

    /**
     * List of processed documents with metadata_json containing extracted_data
     */
    private List<CaseDocument> processedDocuments;

    /**
     * Current profile data (may be empty for new profiles)
     */
    private Map<String, Object> existingProfileData;

    /**
     * Profile template JSON defining the target schema structure
     */
    private Map<String, Object> profileTemplate;

    /**
     * Consolidation strategy: "MERGE", "OVERWRITE", "CONSERVATIVE"
     */
    @Builder.Default
    private String consolidationStrategy = "MERGE";

    /**
     * Whether to save the consolidated profile automatically
     */
    @Builder.Default
    private boolean autoSave = true;

    /**
     * Whether to return detailed field mappings in the result
     */
    @Builder.Default
    private boolean includeDetailedMappings = true;

    /**
     * Whether to perform cross-document validation checks
     */
    @Builder.Default
    private boolean enableCrossValidation = true;

    /**
     * Minimum confidence threshold for accepting extracted data
     */
    @Builder.Default
    private double confidenceThreshold = 0.5;

    /**
     * Custom field mapping rules (optional) Key: source field path, Value: target field
     * path
     */
    private Map<String, String> customFieldMappings;

    /**
     * Fields to exclude from consolidation (optional)
     */
    private List<String> excludedFields;

    /**
     * Additional metadata for context
     */
    private Map<String, Object> additionalMetadata;

    /**
     * Request timestamp for tracking
     */
    private Long requestTimestamp;

    /**
     * User ID who initiated the consolidation (for audit)
     */
    private String initiatedBy;

}