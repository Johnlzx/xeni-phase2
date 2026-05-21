package com.cosxai.legalcase.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class JsonSchemaValidatorRecursiveTest {

    private static final Logger log = LoggerFactory.getLogger(JsonSchemaValidatorRecursiveTest.class);

    private JsonSchemaValidator validator;

    @BeforeEach
    public void setUp() {
        validator = new JsonSchemaValidator();
    }

    @Test
    public void testRecursiveValidationFindsAllNestedRequiredFields() {
        // Create a complex nested schema
        Map<String, Object> schema = createComplexNestedSchema();

        // Test 1: Empty data - should find ALL required fields
        log.info("=== Test 1: Recursive validation with empty data ===");
        List<JsonSchemaValidator.MissingFieldInfo> allMissing = validator
            .findAllMissingRequiredFieldsRecursively(schema, new HashMap<>());

        log.info("Found {} missing fields recursively:", allMissing.size());
        allMissing.forEach(field -> {
            log.info("  Missing: {} (type: {})", field.getFieldPath(), field.getFieldType());
        });

        // Verify we found nested required fields (parent fields should be filtered out)
        // personalDetails is filtered out because it has child fields
        assertFalse(allMissing.stream().anyMatch(f -> f.getFieldPath().equals("personalDetails")));
        assertTrue(allMissing.stream().anyMatch(f -> f.getFieldPath().equals("personalDetails.firstName")));
        assertTrue(allMissing.stream().anyMatch(f -> f.getFieldPath().equals("personalDetails.lastName")));
        // personalDetails.address is filtered out because it has child fields
        assertFalse(allMissing.stream().anyMatch(f -> f.getFieldPath().equals("personalDetails.address")));
        assertTrue(allMissing.stream().anyMatch(f -> f.getFieldPath().equals("personalDetails.address.city")));
        assertTrue(allMissing.stream().anyMatch(f -> f.getFieldPath().equals("personalDetails.address.postalCode")));

        // Test 2: Compare with non-recursive method
        log.info("\n=== Test 2: Compare with non-recursive method ===");
        List<JsonSchemaValidator.MissingFieldInfo> nonRecursiveMissing = validator.findMissingRequiredFields(schema,
                new HashMap<>());

        log.info("Non-recursive found {} missing fields", nonRecursiveMissing.size());
        log.info("Recursive found {} missing fields", allMissing.size());

        // Recursive should find more fields than non-recursive
        assertTrue(allMissing.size() > nonRecursiveMissing.size());

        // Test 3: Partial data - should find only remaining missing fields
        log.info("\n=== Test 3: Recursive validation with partial data ===");
        Map<String, Object> partialData = new HashMap<>();
        Map<String, Object> personalDetails = new HashMap<>();
        personalDetails.put("firstName", "John");
        // Missing lastName and address
        partialData.put("personalDetails", personalDetails);

        List<JsonSchemaValidator.MissingFieldInfo> partialMissing = validator
            .findAllMissingRequiredFieldsRecursively(schema, partialData);

        log.info("Found {} missing fields with partial data:", partialMissing.size());
        partialMissing.forEach(field -> {
            log.info("  Missing: {}", field.getFieldPath());
        });

        // Should find missing lastName and nested address fields
        assertTrue(partialMissing.stream().anyMatch(f -> f.getFieldPath().equals("personalDetails.lastName")));
        // personalDetails.address is filtered out because it has child fields (city and
        // postalCode)
        assertFalse(partialMissing.stream().anyMatch(f -> f.getFieldPath().equals("personalDetails.address")));
        // Should find nested city and postalCode instead
        assertTrue(partialMissing.stream().anyMatch(f -> f.getFieldPath().equals("personalDetails.address.city")));
        assertTrue(
                partialMissing.stream().anyMatch(f -> f.getFieldPath().equals("personalDetails.address.postalCode")));
    }

    @Test
    public void testRecursiveValidationWithArrays() {
        // Create schema with array requirements
        Map<String, Object> schema = createSchemaWithArrays();

        log.info("=== Test: Recursive validation with array constraints ===");
        List<JsonSchemaValidator.MissingFieldInfo> missing = validator.findAllMissingRequiredFieldsRecursively(schema,
                new HashMap<>());

        log.info("Found {} missing fields including arrays:", missing.size());
        missing.forEach(field -> {
            log.info("  Missing: {}", field.getFieldPath());
        });

        // Should find array field and its nested requirements (parent fields filtered
        // out)
        assertFalse(missing.stream().anyMatch(f -> f.getFieldPath().equals("familyDetails")));
        assertFalse(missing.stream().anyMatch(f -> f.getFieldPath().equals("familyDetails.children")));
        // Note: Array item requirements might show up as children[0].name,
        // children[0].age
        // depending on how the validator handles array schemas
    }

    @Test
    public void testComparisonWithEmptyHashMapApproach() {
        Map<String, Object> schema = createComplexNestedSchema();

        log.info("=== Comparison: Empty HashMap vs Recursive Approach ===");

        // Approach 1: Empty HashMap (current implementation)
        List<JsonSchemaValidator.MissingFieldInfo> emptyHashMapApproach = validator.findMissingRequiredFields(schema,
                new HashMap<>());

        // Approach 2: New recursive approach
        List<JsonSchemaValidator.MissingFieldInfo> recursiveApproach = validator
            .findAllMissingRequiredFieldsRecursively(schema, new HashMap<>());

        log.info("Empty HashMap approach found: {} fields", emptyHashMapApproach.size());
        log.info("Recursive approach found: {} fields", recursiveApproach.size());

        // Log the differences
        Set<String> emptyHashMapPaths = new HashSet<>();
        emptyHashMapApproach.forEach(f -> emptyHashMapPaths.add(f.getFieldPath()));

        Set<String> recursivePaths = new HashSet<>();
        recursiveApproach.forEach(f -> recursivePaths.add(f.getFieldPath()));

        Set<String> onlyInRecursive = new HashSet<>(recursivePaths);
        onlyInRecursive.removeAll(emptyHashMapPaths);

        if (!onlyInRecursive.isEmpty()) {
            log.info("Fields found only by recursive approach:");
            onlyInRecursive.forEach(path -> log.info("  - {}", path));
        }

        Set<String> onlyInEmptyHashMap = new HashSet<>(emptyHashMapPaths);
        onlyInEmptyHashMap.removeAll(recursivePaths);

        if (!onlyInEmptyHashMap.isEmpty()) {
            log.info("Fields found only by empty HashMap approach:");
            onlyInEmptyHashMap.forEach(path -> log.info("  - {}", path));
        }
    }

    private Map<String, Object> createComplexNestedSchema() {
        Map<String, Object> schema = new HashMap<>();
        schema.put("$schema", "http://json-schema.org/draft-07/schema#");
        schema.put("type", "object");

        Map<String, Object> properties = new HashMap<>();

        // Personal details with nested address
        Map<String, Object> personalDetails = new HashMap<>();
        personalDetails.put("type", "object");
        Map<String, Object> personalProps = new HashMap<>();

        personalProps.put("firstName", Map.of("type", "string", "minLength", 1));
        personalProps.put("lastName", Map.of("type", "string", "minLength", 1));

        // Nested address object
        Map<String, Object> address = new HashMap<>();
        address.put("type", "object");
        Map<String, Object> addressProps = new HashMap<>();
        addressProps.put("street", Map.of("type", "string"));
        addressProps.put("city", Map.of("type", "string", "minLength", 1));
        addressProps.put("postalCode", Map.of("type", "string", "minLength", 1));
        address.put("properties", addressProps);
        address.put("required", Arrays.asList("city", "postalCode"));
        personalProps.put("address", address);

        personalDetails.put("properties", personalProps);
        personalDetails.put("required", Arrays.asList("firstName", "lastName", "address"));
        properties.put("personalDetails", personalDetails);

        schema.put("properties", properties);
        schema.put("required", Arrays.asList("personalDetails"));

        return schema;
    }

    private Map<String, Object> createSchemaWithArrays() {
        Map<String, Object> schema = new HashMap<>();
        schema.put("$schema", "http://json-schema.org/draft-07/schema#");
        schema.put("type", "object");

        Map<String, Object> properties = new HashMap<>();

        // Family details with array of children
        Map<String, Object> familyDetails = new HashMap<>();
        familyDetails.put("type", "object");
        Map<String, Object> familyProps = new HashMap<>();

        Map<String, Object> children = new HashMap<>();
        children.put("type", "array");
        children.put("minItems", 1);

        Map<String, Object> childSchema = new HashMap<>();
        childSchema.put("type", "object");
        Map<String, Object> childProps = new HashMap<>();
        childProps.put("name", Map.of("type", "string", "minLength", 1));
        childProps.put("age", Map.of("type", "integer", "minimum", 0));
        childSchema.put("properties", childProps);
        childSchema.put("required", Arrays.asList("name", "age"));
        children.put("items", childSchema);

        familyProps.put("children", children);
        familyDetails.put("properties", familyProps);
        familyDetails.put("required", Arrays.asList("children"));

        properties.put("familyDetails", familyDetails);
        schema.put("properties", properties);
        schema.put("required", Arrays.asList("familyDetails"));

        return schema;
    }

}