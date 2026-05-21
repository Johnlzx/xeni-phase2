package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Response DTO for profile checklist information
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileChecklistResponse {

    private String profileId;

    private int completionPercentage;

    private int totalFields;

    private int completedFields;

    private int missingFieldsCount;

    /**
     * Category-level completion status for first-level tabs Key: category name (e.g.,
     * "personalDetails", "applicationDetails") Value: completion information for that
     * category
     */
    private Map<String, ProfileCategoryCompletionDto> categoryCompletions;

}