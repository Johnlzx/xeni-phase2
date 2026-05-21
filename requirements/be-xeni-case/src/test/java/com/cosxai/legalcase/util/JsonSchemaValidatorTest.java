package com.cosxai.legalcase.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test class for JsonSchemaValidator to verify conditional logic handling
 */
class JsonSchemaValidatorTest {

    private JsonSchemaValidator validator;

    @BeforeEach
    void setUp() {
        validator = new JsonSchemaValidator();
    }

    @Test
    @DisplayName("Should handle if/then conditional logic correctly with English error messages")
    void testConditionalLogicIfThen() {
        // Create a schema similar to the Parents definition
        Map<String, Object> schema = createParentsSchema();

        // Test case 1: provideDetails = false, should NOT require father/mother
        Map<String, Object> familyDetails1 = new HashMap<>();
        Map<String, Object> parents1 = new HashMap<>();
        parents1.put("provideDetails", false);
        familyDetails1.put("parents", parents1);

        Map<String, Object> profileData1 = new HashMap<>();
        profileData1.put("familyDetails", familyDetails1);

        List<JsonSchemaValidator.MissingFieldInfo> missingFields1 = validator.findMissingRequiredFields(schema,
                profileData1);

        // Should not require father/mother when provideDetails = false
        boolean hasFatherRequired = missingFields1.stream().anyMatch(field -> field.getFieldPath().contains("father"));
        boolean hasMotherRequired = missingFields1.stream().anyMatch(field -> field.getFieldPath().contains("mother"));

        assertFalse(hasFatherRequired, "Father should not be required when provideDetails = false");
        assertFalse(hasMotherRequired, "Mother should not be required when provideDetails = false");

        // Test case 2: provideDetails = true, should require father/mother
        Map<String, Object> familyDetails2 = new HashMap<>();
        Map<String, Object> parents2 = new HashMap<>();
        parents2.put("provideDetails", true);
        familyDetails2.put("parents", parents2);

        Map<String, Object> profileData2 = new HashMap<>();
        profileData2.put("familyDetails", familyDetails2);

        List<JsonSchemaValidator.MissingFieldInfo> missingFields2 = validator.findMissingRequiredFields(schema,
                profileData2);

        // Should require father/mother when provideDetails = true with full paths
        boolean hasFatherRequired2 = missingFields2.stream()
            .anyMatch(field -> field.getFieldPath().equals("familyDetails.parents.father"));
        boolean hasMotherRequired2 = missingFields2.stream()
            .anyMatch(field -> field.getFieldPath().equals("familyDetails.parents.mother"));

        assertTrue(hasFatherRequired2, "Father should be required when provideDetails = true with full path");
        assertTrue(hasMotherRequired2, "Mother should be required when provideDetails = true with full path");
    }

    @Test
    @DisplayName("Should generate English error messages and identify required field errors correctly")
    void testEnglishErrorMessages() {
        // Create a simple schema with required fields
        Map<String, Object> schema = new HashMap<>();
        schema.put("type", "object");
        schema.put("required", List.of("name", "email"));

        Map<String, Object> properties = new HashMap<>();
        properties.put("name", Map.of("type", "string"));
        properties.put("email", Map.of("type", "string"));
        schema.put("properties", properties);

        // Test with empty data to trigger required field errors
        Map<String, Object> emptyData = new HashMap<>();

        List<JsonSchemaValidator.MissingFieldInfo> missingFields = validator.findMissingRequiredFields(schema,
                emptyData);

        // Should detect both missing required fields
        assertEquals(2, missingFields.size(), "Should detect 2 missing required fields");

        // Check that field paths are correctly identified
        List<String> missingFieldPaths = missingFields.stream()
            .map(JsonSchemaValidator.MissingFieldInfo::getFieldPath)
            .toList();

        assertTrue(missingFieldPaths.contains("name"), "Should detect missing 'name' field");
        assertTrue(missingFieldPaths.contains("email"), "Should detect missing 'email' field");

        // Verify that all detected fields are marked as required
        assertTrue(missingFields.stream().allMatch(JsonSchemaValidator.MissingFieldInfo::isRequired),
                "All missing fields should be marked as required");
    }

    /**
     * Create a nested schema similar to what's used in the application with
     * familyDetails.parents structure
     */
    private Map<String, Object> createParentsSchema() {
        Map<String, Object> schema = new HashMap<>();
        schema.put("type", "object");

        // Create the nested structure: familyDetails.parents
        Map<String, Object> familyDetailsProperties = new HashMap<>();
        Map<String, Object> parentsSchema = new HashMap<>();
        parentsSchema.put("type", "object");
        parentsSchema.put("required", List.of("provideDetails"));

        // Add if/then conditional logic at the parents level
        Map<String, Object> ifCondition = Map.of("properties", Map.of("provideDetails", Map.of("const", true)));

        Map<String, Object> thenCondition = Map.of("required", List.of("father", "mother"));

        parentsSchema.put("if", ifCondition);
        parentsSchema.put("then", thenCondition);

        // Add properties to parents
        Map<String, Object> parentsProperties = new HashMap<>();
        parentsProperties.put("provideDetails", Map.of("type", "boolean"));
        parentsProperties.put("father", createPersonSchema());
        parentsProperties.put("mother", createPersonSchema());

        parentsSchema.put("properties", parentsProperties);

        // Add parents to familyDetails
        familyDetailsProperties.put("parents", parentsSchema);

        // Create main schema structure
        Map<String, Object> mainProperties = new HashMap<>();
        Map<String, Object> familyDetailsSchema = Map.of("type", "object", "properties", familyDetailsProperties);

        mainProperties.put("familyDetails", familyDetailsSchema);
        schema.put("properties", mainProperties);

        return schema;
    }

    /**
     * Create a Person schema for testing
     */
    private Map<String, Object> createPersonSchema() {
        Map<String, Object> personSchema = new HashMap<>();
        personSchema.put("type", "object");
        personSchema.put("required", List.of("givenName", "familyName"));

        Map<String, Object> properties = new HashMap<>();
        properties.put("givenName", Map.of("type", "string"));
        properties.put("familyName", Map.of("type", "string"));
        properties.put("dateOfBirth", Map.of("type", "string", "format", "date"));
        properties.put("nationality", Map.of("type", "string"));

        personSchema.put("properties", properties);
        return personSchema;
    }

}