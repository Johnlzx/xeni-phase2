package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.*;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

public class JsonSchemaValidatorWalkTest {

    private static final Logger log = LoggerFactory.getLogger(JsonSchemaValidatorWalkTest.class);

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final JsonSchemaFactory schemaFactory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);

    @Test
    public void testWalkMethodForRecursiveValidation() throws Exception {
        // Create a complex nested schema
        Map<String, Object> schemaMap = new HashMap<>();
        schemaMap.put("$schema", "http://json-schema.org/draft-07/schema#");
        schemaMap.put("type", "object");

        // Properties with nested structure
        Map<String, Object> properties = new HashMap<>();

        // Personal details with nested required fields
        Map<String, Object> personalDetails = new HashMap<>();
        personalDetails.put("type", "object");
        Map<String, Object> personalProps = new HashMap<>();
        personalProps.put("firstName", Map.of("type", "string", "minLength", 1));
        personalProps.put("lastName", Map.of("type", "string", "minLength", 1));
        personalDetails.put("properties", personalProps);
        personalDetails.put("required", Arrays.asList("firstName", "lastName"));
        properties.put("personalDetails", personalDetails);

        // Family details with array of children
        Map<String, Object> familyDetails = new HashMap<>();
        familyDetails.put("type", "object");
        Map<String, Object> familyProps = new HashMap<>();

        // Children array with minItems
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
        properties.put("familyDetails", familyDetails);

        schemaMap.put("properties", properties);
        schemaMap.put("required", Arrays.asList("personalDetails"));

        // Convert to JsonNode
        JsonNode schemaNode = objectMapper.valueToTree(schemaMap);
        JsonSchema schema = schemaFactory.getSchema(schemaNode);

        // Test 1: Empty data - should find all required fields
        JsonNode emptyData = objectMapper.valueToTree(new HashMap<>());

        log.info("=== Test 1: validate() with empty data ===");
        Set<ValidationMessage> errors = schema.validate(emptyData);
        log.info("Validation errors count: {}", errors.size());
        errors.forEach(error -> {
            log.info("Error: {} at path: {}", error.getMessage(), error.getInstanceLocation());
        });

        // Test 2: Use walk method if available
        try {
            log.info("\n=== Test 2: walk() with empty data ===");
            ValidationResult walkResult = schema.walk(emptyData, true);
            Set<ValidationMessage> walkErrors = walkResult.getValidationMessages();
            log.info("Walk errors count: {}", walkErrors.size());
            walkErrors.forEach(error -> {
                log.info("Walk Error: {} at path: {}", error.getMessage(), error.getInstanceLocation());
            });
        }
        catch (Exception e) {
            log.error("Walk method not available or error: {}", e.getMessage());
        }

        // Test 3: Partial data - missing nested fields
        Map<String, Object> partialData = new HashMap<>();
        Map<String, Object> pd = new HashMap<>();
        pd.put("firstName", "John"); // Missing lastName
        partialData.put("personalDetails", pd);

        JsonNode partialDataNode = objectMapper.valueToTree(partialData);

        log.info("\n=== Test 3: validate() with partial data ===");
        Set<ValidationMessage> partialErrors = schema.validate(partialDataNode);
        log.info("Partial validation errors count: {}", partialErrors.size());
        partialErrors.forEach(error -> {
            log.info("Partial Error: {} at path: {}", error.getMessage(), error.getInstanceLocation());
        });

        // Test 4: Data with array that doesn't meet minItems
        Map<String, Object> dataWithEmptyArray = new HashMap<>();
        dataWithEmptyArray.put("personalDetails", Map.of("firstName", "John", "lastName", "Doe"));
        dataWithEmptyArray.put("familyDetails", Map.of("children", new ArrayList<>())); // Empty
                                                                                        // array

        JsonNode arrayDataNode = objectMapper.valueToTree(dataWithEmptyArray);

        log.info("\n=== Test 4: validate() with empty array ===");
        Set<ValidationMessage> arrayErrors = schema.validate(arrayDataNode);
        log.info("Array validation errors count: {}", arrayErrors.size());
        arrayErrors.forEach(error -> {
            log.info("Array Error: {} at path: {}", error.getMessage(), error.getInstanceLocation());
        });
    }

    @Test
    public void testValidatorConfiguration() throws Exception {
        // Test if we can configure the validator to be more recursive
        Map<String, Object> schemaMap = new HashMap<>();
        schemaMap.put("$schema", "http://json-schema.org/draft-07/schema#");
        schemaMap.put("type", "object");

        // Create nested required structure
        Map<String, Object> properties = new HashMap<>();

        Map<String, Object> level1 = new HashMap<>();
        level1.put("type", "object");
        Map<String, Object> level1Props = new HashMap<>();

        Map<String, Object> level2 = new HashMap<>();
        level2.put("type", "object");
        Map<String, Object> level2Props = new HashMap<>();
        level2Props.put("field", Map.of("type", "string", "minLength", 1));
        level2.put("properties", level2Props);
        level2.put("required", Arrays.asList("field"));

        level1Props.put("nested", level2);
        level1.put("properties", level1Props);
        level1.put("required", Arrays.asList("nested"));

        properties.put("level1", level1);
        schemaMap.put("properties", properties);
        schemaMap.put("required", Arrays.asList("level1"));

        JsonNode schemaNode = objectMapper.valueToTree(schemaMap);

        // Try with different configuration
        SchemaValidatorsConfig config = SchemaValidatorsConfig.builder()
            .failFast(false) // Don't fail on first error
            .build();

        JsonSchema schema = schemaFactory.getSchema(schemaNode, config);

        // Test with empty data
        JsonNode emptyData = objectMapper.valueToTree(new HashMap<>());

        log.info("\n=== Test with custom config ===");
        Set<ValidationMessage> errors = schema.validate(emptyData);
        log.info("Errors count: {}", errors.size());
        errors.forEach(error -> {
            log.info("Config Error: {} at path: {}", error.getMessage(), error.getInstanceLocation());
        });

        // Test with partial nested data
        Map<String, Object> partialNested = new HashMap<>();
        partialNested.put("level1", Map.of("nested", new HashMap<>())); // Empty nested
                                                                        // object

        JsonNode partialNode = objectMapper.valueToTree(partialNested);

        log.info("\n=== Test partial nested with custom config ===");
        Set<ValidationMessage> nestedErrors = schema.validate(partialNode);
        log.info("Nested errors count: {}", nestedErrors.size());
        nestedErrors.forEach(error -> {
            log.info("Nested Error: {} at path: {}", error.getMessage(), error.getInstanceLocation());
        });
    }

}