package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test for StructuredOutputSchemaAdapter allOf handling with $ref resolution
 */
class StructuredOutputSchemaAdapterAllOfTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void testExpandAllOf_WithRef_ShouldMergeReferencedDefinition() {
        // Create schema with definitions and allOf with $ref
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("$schema", "http://json-schema.org/draft-07/schema#");
        schema.put("type", "object");

        // Define UKAddressBase
        Map<String, Object> ukAddressBase = new LinkedHashMap<>();
        ukAddressBase.put("type", "object");
        Map<String, Object> baseProperties = new LinkedHashMap<>();

        Map<String, Object> addressLine1Field = new LinkedHashMap<>();
        addressLine1Field.put("type", "string");
        addressLine1Field.put("description", "Address Line 1");
        baseProperties.put("addressLine1", addressLine1Field);

        Map<String, Object> townField = new LinkedHashMap<>();
        townField.put("type", "string");
        townField.put("description", "Town or City");
        baseProperties.put("townOrCity", townField);

        Map<String, Object> postcodeField = new LinkedHashMap<>();
        postcodeField.put("type", "string");
        postcodeField.put("description", "Postcode");
        baseProperties.put("postcode", postcodeField);

        ukAddressBase.put("properties", baseProperties);
        ukAddressBase.put("required", List.of("addressLine1", "townOrCity"));

        // Define PreviousAddressWithDuration using allOf
        Map<String, Object> previousAddress = new LinkedHashMap<>();

        // First schema in allOf: $ref to UKAddressBase
        Map<String, Object> refSchema = new LinkedHashMap<>();
        refSchema.put("$ref", "#/definitions/UKAddressBase");

        // Second schema in allOf: additional properties
        Map<String, Object> extensionSchema = new LinkedHashMap<>();
        extensionSchema.put("type", "object");
        extensionSchema.put("required", List.of("startDate"));
        extensionSchema.put("additionalProperties", false);

        Map<String, Object> extensionProps = new LinkedHashMap<>();
        Map<String, Object> endDateField = new LinkedHashMap<>();
        endDateField.put("type", "string");
        endDateField.put("default", "31-12-2010");
        endDateField.put("description", "End Date (MM-YYYY)");
        extensionProps.put("endDate", endDateField);

        Map<String, Object> startDateField = new LinkedHashMap<>();
        startDateField.put("type", "string");
        startDateField.put("default", "01-01-2010");
        startDateField.put("description", "Start Date (MM-YYYY)");
        extensionProps.put("startDate", startDateField);

        extensionSchema.put("properties", extensionProps);

        List<Object> allOfSchemas = List.of(refSchema, extensionSchema);
        previousAddress.put("allOf", allOfSchemas);

        // Add definitions
        Map<String, Object> definitions = new LinkedHashMap<>();
        definitions.put("UKAddressBase", ukAddressBase);
        definitions.put("PreviousAddressWithDuration", previousAddress);
        schema.put("definitions", definitions);

        // Adapt for structured outputs
        Map<String, Object> adapted = StructuredOutputSchemaAdapter.adaptForStructuredOutputs(schema);

        // Print the result
        System.out.println("\n=== ADAPTED SCHEMA ===");
        try {
            String json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(adapted);
            System.out.println(json);
        }
        catch (Exception e) {
            e.printStackTrace();
        }

        // Verify the adapted schema
        assertNotNull(adapted);
        assertTrue(adapted.containsKey("definitions"), "Should have definitions");

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedDefs = (Map<String, Object>) adapted.get("definitions");

        // Check PreviousAddressWithDuration
        assertTrue(adaptedDefs.containsKey("PreviousAddressWithDuration"),
                "Should have PreviousAddressWithDuration definition");

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedPrevAddress = (Map<String, Object>) adaptedDefs.get("PreviousAddressWithDuration");

        // Should NOT have allOf anymore (it should be expanded)
        assertFalse(adaptedPrevAddress.containsKey("allOf"), "allOf should be removed after expansion");

        // Should have properties merged from both schemas
        assertTrue(adaptedPrevAddress.containsKey("properties"), "Should have properties field");

        @SuppressWarnings("unchecked")
        Map<String, Object> properties = (Map<String, Object>) adaptedPrevAddress.get("properties");

        // CRITICAL: Check that ALL properties are present (from both base and extension)
        System.out.println("\n=== CHECKING PROPERTIES ===");
        System.out.println("Properties in PreviousAddressWithDuration: " + properties.keySet());

        // From UKAddressBase
        assertTrue(properties.containsKey("addressLine1"), "Should have addressLine1 from UKAddressBase");
        assertTrue(properties.containsKey("townOrCity"), "Should have townOrCity from UKAddressBase");
        assertTrue(properties.containsKey("postcode"), "Should have postcode from UKAddressBase");

        // From the second schema in allOf
        assertTrue(properties.containsKey("startDate"), "Should have startDate from extension schema");
        assertTrue(properties.containsKey("endDate"), "Should have endDate from extension schema");

        // Check that default values are removed (unsupported by OpenAI)
        @SuppressWarnings("unchecked")
        Map<String, Object> startDateProp = (Map<String, Object>) properties.get("startDate");
        assertFalse(startDateProp.containsKey("default"), "default field should be removed");

        // Check additionalProperties: false
        assertEquals(false, adaptedPrevAddress.get("additionalProperties"), "Should have additionalProperties: false");
    }

    @Test
    void testExpandAllOf_MultipleRefs_ShouldMergeAll() {
        // Test case with multiple $refs in allOf
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");

        // Define base schemas - PersonBase
        Map<String, Object> personBase = new LinkedHashMap<>();
        personBase.put("type", "object");
        Map<String, Object> personProps = new LinkedHashMap<>();
        personProps.put("givenName", new LinkedHashMap<>(Map.of("type", "string")));
        personProps.put("familyName", new LinkedHashMap<>(Map.of("type", "string")));
        personBase.put("properties", personProps);

        // Define ContactBase
        Map<String, Object> contactBase = new LinkedHashMap<>();
        contactBase.put("type", "object");
        Map<String, Object> contactProps = new LinkedHashMap<>();
        contactProps.put("email", new LinkedHashMap<>(Map.of("type", "string")));
        contactProps.put("phone", new LinkedHashMap<>(Map.of("type", "string")));
        contactBase.put("properties", contactProps);

        // Define combined schema using multiple $refs
        Map<String, Object> employee = new LinkedHashMap<>();

        Map<String, Object> refPerson = new LinkedHashMap<>();
        refPerson.put("$ref", "#/definitions/PersonBase");

        Map<String, Object> refContact = new LinkedHashMap<>();
        refContact.put("$ref", "#/definitions/ContactBase");

        Map<String, Object> extensionSchema = new LinkedHashMap<>();
        extensionSchema.put("type", "object");
        Map<String, Object> extensionProps = new LinkedHashMap<>();
        extensionProps.put("employeeId", new LinkedHashMap<>(Map.of("type", "string")));
        extensionSchema.put("properties", extensionProps);

        employee.put("allOf", List.of(refPerson, refContact, extensionSchema));

        Map<String, Object> definitions = new LinkedHashMap<>();
        definitions.put("PersonBase", personBase);
        definitions.put("ContactBase", contactBase);
        definitions.put("Employee", employee);
        schema.put("definitions", definitions);

        // Adapt
        Map<String, Object> adapted = StructuredOutputSchemaAdapter.adaptForStructuredOutputs(schema);

        // Verify
        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedDefs = (Map<String, Object>) adapted.get("definitions");

        @SuppressWarnings("unchecked")
        Map<String, Object> adaptedEmployee = (Map<String, Object>) adaptedDefs.get("Employee");

        @SuppressWarnings("unchecked")
        Map<String, Object> properties = (Map<String, Object>) adaptedEmployee.get("properties");

        // Should have all properties from all three schemas
        assertTrue(properties.containsKey("givenName"), "Should have givenName from PersonBase");
        assertTrue(properties.containsKey("familyName"), "Should have familyName from PersonBase");
        assertTrue(properties.containsKey("email"), "Should have email from ContactBase");
        assertTrue(properties.containsKey("phone"), "Should have phone from ContactBase");
        assertTrue(properties.containsKey("employeeId"), "Should have employeeId from inline schema");
    }

}