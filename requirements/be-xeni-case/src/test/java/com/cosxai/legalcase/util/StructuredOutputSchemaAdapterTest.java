package com.cosxai.legalcase.util;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test for StructuredOutputSchemaAdapter
 */
class StructuredOutputSchemaAdapterTest {

    @Test
    void testAdaptForStructuredOutputs_AddsTypeToDefinitions() {
        // Create a schema with definitions missing type fields
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");

        Map<String, Object> properties = new LinkedHashMap<>();
        Map<String, Object> nameProperty = new LinkedHashMap<>();
        nameProperty.put("$ref", "#/definitions/PersonalDetails");
        properties.put("personalDetails", nameProperty);
        schema.put("properties", properties);

        // Create definitions section with missing type fields
        Map<String, Object> definitions = new LinkedHashMap<>();

        // PersonalDetails definition without type field (common bug)
        Map<String, Object> personalDetails = new LinkedHashMap<>();
        Map<String, Object> pdProperties = new LinkedHashMap<>();
        pdProperties.put("givenName", Map.of("type", "string"));
        pdProperties.put("familyName", Map.of("type", "string"));
        personalDetails.put("properties", pdProperties);
        personalDetails.put("required", List.of("givenName", "familyName"));
        // Missing: personalDetails.put("type", "object");

        definitions.put("PersonalDetails", personalDetails);
        schema.put("definitions", definitions);

        // Run the adapter
        Map<String, Object> adapted = StructuredOutputSchemaAdapter.adaptForStructuredOutputs(schema);

        // Verify root schema has type
        assertTrue(adapted.containsKey("type"), "Root schema should have type");
        assertEquals("object", adapted.get("type"));

        // Verify definitions section exists
        assertTrue(adapted.containsKey("definitions"), "Schema should have definitions");

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedDefinitions = (Map<String, Object>) adapted.get("definitions");

        // Verify PersonalDetails definition now has type field
        assertTrue(adaptedDefinitions.containsKey("PersonalDetails"), "Definitions should contain PersonalDetails");

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedPersonalDetails = (Map<String, Object>) adaptedDefinitions.get("PersonalDetails");

        assertTrue(adaptedPersonalDetails.containsKey("type"), "PersonalDetails definition should have type field");
        assertEquals("object", adaptedPersonalDetails.get("type"), "PersonalDetails type should be 'object'");

        // Verify additionalProperties is set to false (required by OpenAI)
        assertTrue(adaptedPersonalDetails.containsKey("additionalProperties"),
                "PersonalDetails should have additionalProperties");
        assertEquals(false, adaptedPersonalDetails.get("additionalProperties"),
                "PersonalDetails additionalProperties should be false");
    }

    @Test
    void testAdaptForStructuredOutputs_HandlesNestedObjects() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");

        Map<String, Object> properties = new LinkedHashMap<>();

        // Nested object without explicit type
        Map<String, Object> nestedObject = new LinkedHashMap<>();
        Map<String, Object> nestedProps = new LinkedHashMap<>();
        nestedProps.put("field1", Map.of("type", "string"));
        nestedObject.put("properties", nestedProps);
        // Missing: nestedObject.put("type", "object");

        properties.put("nested", nestedObject);
        schema.put("properties", properties);

        Map<String, Object> adapted = StructuredOutputSchemaAdapter.adaptForStructuredOutputs(schema);

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedProperties = (Map<String, Object>) adapted.get("properties");

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedNested = (Map<String, Object>) adaptedProperties.get("nested");

        assertTrue(adaptedNested.containsKey("type"), "Nested object should have type field");
        assertEquals("object", adaptedNested.get("type"));
    }

    @Test
    void testAdaptForStructuredOutputs_HandlesEnums() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");

        Map<String, Object> properties = new LinkedHashMap<>();

        // Enum definition without type
        Map<String, Object> enumDef = new LinkedHashMap<>();
        enumDef.put("enum", List.of("Option1", "Option2", "Option3"));
        // Missing: enumDef.put("type", "string");

        properties.put("enumField", enumDef);
        schema.put("properties", properties);

        Map<String, Object> adapted = StructuredOutputSchemaAdapter.adaptForStructuredOutputs(schema);

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedProperties = (Map<String, Object>) adapted.get("properties");

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedEnum = (Map<String, Object>) adaptedProperties.get("enumField");

        assertTrue(adaptedEnum.containsKey("type"), "Enum field should have type field");
        assertEquals("string", adaptedEnum.get("type"));
    }

    @Test
    void testAdaptForStructuredOutputs_SkipsRefsCorrectly() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");

        Map<String, Object> properties = new LinkedHashMap<>();

        // $ref should not get type added
        Map<String, Object> refProperty = new LinkedHashMap<>();
        refProperty.put("$ref", "#/definitions/SomeType");

        properties.put("reference", refProperty);
        schema.put("properties", properties);

        Map<String, Object> adapted = StructuredOutputSchemaAdapter.adaptForStructuredOutputs(schema);

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedProperties = (Map<String, Object>) adapted.get("properties");

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedRef = (Map<String, Object>) adaptedProperties.get("reference");

        // $ref properties should not have type added
        assertFalse(adaptedRef.containsKey("type"), "$ref properties should not have type field added");
        assertTrue(adaptedRef.containsKey("$ref"), "$ref should be preserved");
    }

}
