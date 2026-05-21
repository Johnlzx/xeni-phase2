package com.cosxai.legalcase.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Represents a conditional field rule extracted from JSON Schema Supports if-then-else
 * logic for field dependencies
 */
@Data
@Builder
public class FieldCondition {

    /**
     * The field path to check for the condition Example: "parents.provideDetails",
     * "relationshipStatus"
     */
    private String ifConditionPath;

    /**
     * The expected value for the condition to be true Example: true, "Single", "Married"
     */
    private Object ifConditionValue;

    /**
     * Comparison operator for the condition Supports: "equals", "not_equals", "const"
     */
    @Builder.Default
    private String conditionOperator = "equals";

    /**
     * Fields that should be required/filled when condition is true Example:
     * ["parents.father", "parents.mother"]
     */
    private List<String> thenRequiredFields;

    /**
     * Fields that should be excluded/cleared when condition is true Example:
     * ["spouse.givenName", "spouse.familyName"]
     */
    private List<String> thenExcludedFields;

    /**
     * Fields that should be required/filled when condition is false Example:
     * ["singlePersonDetails"]
     */
    private List<String> elseRequiredFields;

    /**
     * Fields that should be excluded/cleared when condition is false Example:
     * ["parents.father", "parents.mother"]
     */
    private List<String> elseExcludedFields;

    /**
     * The base path this condition applies to Example: "familyDetails", "personalDetails"
     */
    private String basePath;

    /**
     * Additional metadata for complex conditions
     */
    private Map<String, Object> metadata;

    /**
     * Nested conditions for complex logic Supports AND/OR operations between conditions
     */
    private List<FieldCondition> nestedConditions;

    /**
     * Logical operator for nested conditions Supports: "AND", "OR"
     */
    @Builder.Default
    private String logicalOperator = "AND";

    /**
     * Check if this condition has nested conditions
     */
    public boolean hasNestedConditions() {
        return nestedConditions != null && !nestedConditions.isEmpty();
    }

    /**
     * Check if this condition affects a specific field path
     */
    public boolean affectsField(String fieldPath) {
        if (fieldPath == null) {
            return false;
        }

        // Check in then required fields
        if (thenRequiredFields != null && thenRequiredFields.contains(fieldPath)) {
            return true;
        }

        // Check in then excluded fields
        if (thenExcludedFields != null && thenExcludedFields.contains(fieldPath)) {
            return true;
        }

        // Check in else required fields
        if (elseRequiredFields != null && elseRequiredFields.contains(fieldPath)) {
            return true;
        }

        // Check in else excluded fields
        if (elseExcludedFields != null && elseExcludedFields.contains(fieldPath)) {
            return true;
        }

        return false;
    }

    /**
     * Get all fields affected by this condition
     */
    public List<String> getAllAffectedFields() {
        List<String> allFields = new java.util.ArrayList<>();

        if (thenRequiredFields != null) {
            allFields.addAll(thenRequiredFields);
        }
        if (thenExcludedFields != null) {
            allFields.addAll(thenExcludedFields);
        }
        if (elseRequiredFields != null) {
            allFields.addAll(elseRequiredFields);
        }
        if (elseExcludedFields != null) {
            allFields.addAll(elseExcludedFields);
        }

        return allFields;
    }

}