package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.FieldCondition;
import com.cosxai.legalcase.util.FieldPathParser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Processor for handling conditional field logic from JSON Schema Supports if-then-else
 * conditions for smart dummy data application
 */
@Component
@Slf4j
public class ConditionalFieldProcessor {

    /**
     * Extract field conditions from JSON Schema definitions Parses if-then-else
     * structures into FieldCondition objects
     */
    public List<FieldCondition> extractConditions(Map<String, Object> schemaDefinitions) {
        List<FieldCondition> conditions = new ArrayList<>();

        if (schemaDefinitions == null) {
            return conditions;
        }

        // Process each definition in the schema
        for (Map.Entry<String, Object> entry : schemaDefinitions.entrySet()) {
            String definitionName = entry.getKey();
            Object definitionValue = entry.getValue();

            if (definitionValue instanceof Map) {
                Map<String, Object> definition = (Map<String, Object>) definitionValue;
                conditions.addAll(extractConditionsFromDefinition(definition, definitionName));
            }
        }

        return conditions;
    }

    /**
     * Extract conditions from a single schema definition
     */
    private List<FieldCondition> extractConditionsFromDefinition(Map<String, Object> definition, String basePath) {
        List<FieldCondition> conditions = new ArrayList<>();

        // Look for if-then-else patterns
        if (definition.containsKey("if") && (definition.containsKey("then") || definition.containsKey("else"))) {
            FieldCondition condition = extractIfThenElseCondition(definition, basePath);
            if (condition != null) {
                conditions.add(condition);
                log.debug("Extracted condition for base path: {} with if condition: {}", basePath,
                        condition.getIfConditionPath());
            }
        }

        // Recursively process nested properties
        if (definition.containsKey("properties")) {
            Map<String, Object> properties = (Map<String, Object>) definition.get("properties");
            for (Map.Entry<String, Object> prop : properties.entrySet()) {
                String propName = prop.getKey();
                Object propValue = prop.getValue();

                if (propValue instanceof Map) {
                    String nestedBasePath = basePath.isEmpty() ? propName : basePath + "." + propName;
                    conditions.addAll(extractConditionsFromDefinition((Map<String, Object>) propValue, nestedBasePath));
                }
            }
        }

        return conditions;
    }

    /**
     * Extract a single if-then-else condition
     */
    private FieldCondition extractIfThenElseCondition(Map<String, Object> definition, String basePath) {
        try {
            Map<String, Object> ifClause = (Map<String, Object>) definition.get("if");
            Map<String, Object> thenClause = (Map<String, Object>) definition.get("then");
            Map<String, Object> elseClause = (Map<String, Object>) definition.get("else");

            // Extract if condition
            String conditionPath = null;
            Object conditionValue = null;
            String operator = "equals";

            if (ifClause.containsKey("properties")) {
                Map<String, Object> ifProperties = (Map<String, Object>) ifClause.get("properties");
                for (Map.Entry<String, Object> prop : ifProperties.entrySet()) {
                    conditionPath = basePath.isEmpty() ? prop.getKey() : basePath + "." + prop.getKey();
                    Map<String, Object> propDef = (Map<String, Object>) prop.getValue();

                    if (propDef.containsKey("const")) {
                        conditionValue = propDef.get("const");
                        operator = "const";
                        break;
                    }
                }
            }

            if (conditionPath == null) {
                log.warn("Could not extract condition path from if clause for base path: {}", basePath);
                return null;
            }

            // Extract then clause requirements
            List<String> thenRequired = extractRequiredFields(thenClause, basePath);

            // Extract else clause exclusions (opposite of then requirements)
            List<String> elseExcluded = thenRequired; // Fields required in 'then' are
                                                      // excluded in 'else'

            return FieldCondition.builder()
                .ifConditionPath(conditionPath)
                .ifConditionValue(conditionValue)
                .conditionOperator(operator)
                .thenRequiredFields(thenRequired)
                .elseExcludedFields(elseExcluded)
                .basePath(basePath)
                .build();

        }
        catch (Exception e) {
            log.error("Error extracting if-then-else condition for base path: {}", basePath, e);
            return null;
        }
    }

    /**
     * Extract required fields from a then/else clause
     */
    private List<String> extractRequiredFields(Map<String, Object> clause, String basePath) {
        List<String> requiredFields = new ArrayList<>();

        if (clause == null) {
            return requiredFields;
        }

        // Look for required array
        if (clause.containsKey("required")) {
            Object requiredObj = clause.get("required");
            if (requiredObj instanceof List) {
                List<String> required = (List<String>) requiredObj;
                for (String field : required) {
                    String fullPath = basePath.isEmpty() ? field : basePath + "." + field;
                    requiredFields.add(fullPath);
                }
            }
        }

        // Look for nested properties with required fields
        if (clause.containsKey("properties")) {
            Map<String, Object> properties = (Map<String, Object>) clause.get("properties");
            for (Map.Entry<String, Object> prop : properties.entrySet()) {
                String propName = prop.getKey();
                Object propValue = prop.getValue();

                if (propValue instanceof Map) {
                    String nestedBasePath = basePath.isEmpty() ? propName : basePath + "." + propName;
                    requiredFields.addAll(extractRequiredFields((Map<String, Object>) propValue, nestedBasePath));
                }
            }
        }

        return requiredFields;
    }

    /**
     * Evaluate whether a condition is met based on current data
     */
    public boolean evaluateCondition(FieldCondition condition, Map<String, Object> currentData) {
        if (condition == null || currentData == null) {
            return false;
        }

        try {
            Object actualValue = FieldPathParser.getValue(currentData, condition.getIfConditionPath());
            Object expectedValue = condition.getIfConditionValue();

            return compareValues(actualValue, expectedValue, condition.getConditionOperator());

        }
        catch (Exception e) {
            log.debug("Error evaluating condition for path: {}, treating as false", condition.getIfConditionPath(), e);
            return false;
        }
    }

    /**
     * Compare two values based on operator
     */
    private boolean compareValues(Object actual, Object expected, String operator) {
        if (actual == null && expected == null) {
            return true;
        }

        if (actual == null || expected == null) {
            return false;
        }

        switch (operator.toLowerCase()) {
            case "const":
            case "equals":
                return Objects.equals(actual, expected);
            case "not_equals":
                return !Objects.equals(actual, expected);
            default:
                log.warn("Unknown comparison operator: {}, defaulting to equals", operator);
                return Objects.equals(actual, expected);
        }
    }

    /**
     * Get fields that should have dummy data applied based on conditions
     */
    public Set<String> getApplicableFields(List<FieldCondition> conditions, Map<String, Object> currentData,
            Set<String> allDummyFields) {
        Set<String> applicableFields = new HashSet<>(allDummyFields);

        for (FieldCondition condition : conditions) {
            boolean conditionMet = evaluateCondition(condition, currentData);

            if (conditionMet) {
                // Condition is true - include then required fields, exclude then excluded
                // fields
                if (condition.getThenRequiredFields() != null) {
                    applicableFields.addAll(condition.getThenRequiredFields());
                }
                if (condition.getThenExcludedFields() != null) {
                    applicableFields.removeAll(condition.getThenExcludedFields());
                }
            }
            else {
                // Condition is false - include else required fields, exclude else
                // excluded fields
                if (condition.getElseRequiredFields() != null) {
                    applicableFields.addAll(condition.getElseRequiredFields());
                }
                if (condition.getElseExcludedFields() != null) {
                    applicableFields.removeAll(condition.getElseExcludedFields());
                }
            }
        }

        return applicableFields;
    }

    /**
     * Get fields that should be cleaned up (removed) based on conditions
     */
    public Set<String> getFieldsToCleanup(List<FieldCondition> conditions, Map<String, Object> currentData) {
        Set<String> fieldsToCleanup = new HashSet<>();

        for (FieldCondition condition : conditions) {
            boolean conditionMet = evaluateCondition(condition, currentData);

            if (conditionMet) {
                // Condition is true - cleanup then excluded fields
                if (condition.getThenExcludedFields() != null) {
                    fieldsToCleanup.addAll(condition.getThenExcludedFields());
                }
            }
            else {
                // Condition is false - cleanup else excluded fields
                if (condition.getElseExcludedFields() != null) {
                    fieldsToCleanup.addAll(condition.getElseExcludedFields());
                }
            }
        }

        return fieldsToCleanup;
    }

    /**
     * Check if a specific field path should be processed based on conditions
     */
    public boolean shouldProcessField(String fieldPath, List<FieldCondition> conditions,
            Map<String, Object> currentData) {
        // If no conditions affect this field, allow processing
        List<FieldCondition> relevantConditions = conditions.stream()
            .filter(condition -> condition.affectsField(fieldPath))
            .collect(Collectors.toList());

        if (relevantConditions.isEmpty()) {
            return true;
        }

        // Check all relevant conditions
        for (FieldCondition condition : relevantConditions) {
            boolean conditionMet = evaluateCondition(condition, currentData);

            if (conditionMet) {
                // If condition is true and field is in then excluded, don't process
                if (condition.getThenExcludedFields() != null
                        && condition.getThenExcludedFields().contains(fieldPath)) {
                    return false;
                }
                // If condition is true and field is in then required, process
                if (condition.getThenRequiredFields() != null
                        && condition.getThenRequiredFields().contains(fieldPath)) {
                    return true;
                }
            }
            else {
                // If condition is false and field is in else excluded, don't process
                if (condition.getElseExcludedFields() != null
                        && condition.getElseExcludedFields().contains(fieldPath)) {
                    return false;
                }
                // If condition is false and field is in else required, process
                if (condition.getElseRequiredFields() != null
                        && condition.getElseRequiredFields().contains(fieldPath)) {
                    return true;
                }
            }
        }

        // Default to allowing processing if no explicit rule matches
        return true;
    }

}