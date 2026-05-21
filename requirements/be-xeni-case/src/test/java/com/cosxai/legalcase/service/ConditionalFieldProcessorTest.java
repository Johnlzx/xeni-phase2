package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.FieldCondition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConditionalFieldProcessorTest {

    private ConditionalFieldProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new ConditionalFieldProcessor();
    }

    @Test
    void testEvaluateCondition_SimpleBoolean() {
        // Create a simple boolean condition
        FieldCondition condition = FieldCondition.builder()
            .ifConditionPath("familyDetails.parents.provideDetails")
            .ifConditionValue(true)
            .conditionOperator("equals")
            .build();

        // Test data where condition is true
        Map<String, Object> data = new HashMap<>();
        Map<String, Object> familyDetails = new HashMap<>();
        Map<String, Object> parents = new HashMap<>();
        parents.put("provideDetails", true);
        familyDetails.put("parents", parents);
        data.put("familyDetails", familyDetails);

        assertTrue(processor.evaluateCondition(condition, data));

        // Test data where condition is false
        parents.put("provideDetails", false);
        assertFalse(processor.evaluateCondition(condition, data));
    }

    @Test
    void testEvaluateCondition_StringValue() {
        FieldCondition condition = FieldCondition.builder()
            .ifConditionPath("personalDetails.relationshipStatus")
            .ifConditionValue("Single")
            .conditionOperator("equals")
            .build();

        Map<String, Object> data = new HashMap<>();
        Map<String, Object> personalDetails = new HashMap<>();
        personalDetails.put("relationshipStatus", "Single");
        data.put("personalDetails", personalDetails);

        assertTrue(processor.evaluateCondition(condition, data));

        personalDetails.put("relationshipStatus", "Married");
        assertFalse(processor.evaluateCondition(condition, data));
    }

    @Test
    void testShouldProcessField() {
        // Create condition: if hasFamily = false, then exclude family fields
        FieldCondition condition = FieldCondition.builder()
            .ifConditionPath("hasFamily")
            .ifConditionValue(false)
            .conditionOperator("equals")
            .thenExcludedFields(Arrays.asList("familyDetails.spouse", "familyDetails.children"))
            .build();

        List<FieldCondition> conditions = Arrays.asList(condition);

        // Test data where hasFamily is false
        Map<String, Object> data = new HashMap<>();
        data.put("hasFamily", false);

        // Should not process excluded fields
        assertFalse(processor.shouldProcessField("familyDetails.spouse", conditions, data));
        assertFalse(processor.shouldProcessField("familyDetails.children", conditions, data));

        // Should process non-excluded fields
        assertTrue(processor.shouldProcessField("personalDetails.firstName", conditions, data));

        // Test data where hasFamily is true
        data.put("hasFamily", true);

        // Should process all fields when condition is not met
        assertTrue(processor.shouldProcessField("familyDetails.spouse", conditions, data));
        assertTrue(processor.shouldProcessField("familyDetails.children", conditions, data));
    }

    @Test
    void testGetApplicableFields() {
        FieldCondition condition = FieldCondition.builder()
            .ifConditionPath("hasFamily")
            .ifConditionValue(true)
            .conditionOperator("equals")
            .thenRequiredFields(Arrays.asList("familyDetails.spouse.givenName"))
            .elseExcludedFields(Arrays.asList("familyDetails.spouse.givenName"))
            .build();

        List<FieldCondition> conditions = Arrays.asList(condition);
        Set<String> allDummyFields = Set.of("personalDetails.firstName", "familyDetails.spouse.givenName",
                "familyDetails.children");

        // When hasFamily = true, should include spouse fields
        Map<String, Object> dataWithFamily = new HashMap<>();
        dataWithFamily.put("hasFamily", true);

        Set<String> applicableFields = processor.getApplicableFields(conditions, dataWithFamily, allDummyFields);
        assertTrue(applicableFields.contains("familyDetails.spouse.givenName"));
        assertTrue(applicableFields.contains("personalDetails.firstName"));

        // When hasFamily = false, should exclude spouse fields
        Map<String, Object> dataWithoutFamily = new HashMap<>();
        dataWithoutFamily.put("hasFamily", false);

        applicableFields = processor.getApplicableFields(conditions, dataWithoutFamily, allDummyFields);
        assertFalse(applicableFields.contains("familyDetails.spouse.givenName"));
        assertTrue(applicableFields.contains("personalDetails.firstName"));
    }

    @Test
    void testGetFieldsToCleanup() {
        FieldCondition condition = FieldCondition.builder()
            .ifConditionPath("hasFamily")
            .ifConditionValue(false)
            .conditionOperator("equals")
            .thenExcludedFields(Arrays.asList("familyDetails.spouse", "familyDetails.children"))
            .build();

        List<FieldCondition> conditions = Arrays.asList(condition);

        // When hasFamily = false, should cleanup family fields
        Map<String, Object> data = new HashMap<>();
        data.put("hasFamily", false);

        Set<String> fieldsToCleanup = processor.getFieldsToCleanup(conditions, data);
        assertTrue(fieldsToCleanup.contains("familyDetails.spouse"));
        assertTrue(fieldsToCleanup.contains("familyDetails.children"));

        // When hasFamily = true, should not cleanup family fields
        data.put("hasFamily", true);
        fieldsToCleanup = processor.getFieldsToCleanup(conditions, data);
        assertFalse(fieldsToCleanup.contains("familyDetails.spouse"));
        assertFalse(fieldsToCleanup.contains("familyDetails.children"));
    }

}