package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO representing completion status for a profile category (first-level tab) Used to
 * show completion indicators in the case details UI
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileCategoryCompletionDto {

    /**
     * Category identifier (e.g., "personalDetails", "applicationDetails")
     */
    private String categoryName;

    /**
     * Human-readable display name (e.g., "Personal Details", "Application Details")
     */
    private String displayName;

    /**
     * Total number of fields in this category
     */
    private int totalFields;

    /**
     * Number of completed fields in this category
     */
    private int completedFields;

    /**
     * Completion percentage (0-100)
     */
    private int completionPercentage;

    /**
     * Whether the category is considered complete (typically 100% completion or all
     * required fields filled)
     */
    private Boolean isComplete;

    /**
     * Number of required fields in this category
     */
    private int requiredFields;

    /**
     * Number of completed required fields in this category
     */
    private int completedRequiredFields;

}