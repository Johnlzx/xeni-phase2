package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.*;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Test to explore alternative approaches to get ALL required fields from a JSON Schema
 * Including nested required fields at all levels
 */
public class AlternativeJsonSchemaValidatorsTest {

    private static final Logger log = LoggerFactory.getLogger(AlternativeJsonSchemaValidatorsTest.class);

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    public void testNetworkNTWithCustomWalker() throws Exception {
        // Create schema with nested required fields
        Map<String, Object> schemaMap = createNestedSchema();

        // Convert to JsonNode
        JsonNode schemaNode = objectMapper.valueToTree(schemaMap);
        JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);
        JsonSchema schema = factory.getSchema(schemaNode);

        // Test 1: Extract all validators from schema
        log.info("=== Test 1: Exploring JsonSchema validators ===");
        List<JsonValidator> validators = schema.getValidators();
        log.info("Root validators count: {}", validators.size());
        for (int i = 0; i < validators.size(); i++) {
            JsonValidator validator = validators.get(i);
            log.info("Validator[{}]: {}", i, validator.getClass().getSimpleName());
        }

        // Test 2: Try to walk the schema structure
        log.info("\n=== Test 2: Walking schema structure ===");
        Set<String> allRequiredPaths = new HashSet<>();
        walkSchemaForRequiredFields(schemaNode, "", allRequiredPaths);
        log.info("All required field paths found by walking schema:");
        allRequiredPaths.forEach(path -> log.info("  Required: {}", path));

        // Test 3: Use validation with empty data to find all missing
        log.info("\n=== Test 3: Validation with empty data ===");
        JsonNode emptyData = objectMapper.valueToTree(new HashMap<>());
        Set<ValidationMessage> errors = schema.validate(emptyData);
        log.info("Validation errors with empty data: {}", errors.size());
        errors.forEach(error -> {
            log.info("  Error: {} at {}", error.getMessage(), error.getInstanceLocation());
        });

        // Test 4: Validation with progressively filled data to discover nested
        // requirements
        log.info("\n=== Test 4: Progressive validation ===");
        Set<String> discoveredRequired = discoverAllRequiredFieldsProgressively(schema, schemaNode);
        log.info("Discovered required fields through progressive validation:");
        discoveredRequired.forEach(path -> log.info("  Required: {}", path));
    }

    /**
     * Walk through the JSON Schema structure to find all required fields
     */
    private void walkSchemaForRequiredFields(JsonNode schema, String basePath, Set<String> requiredPaths) {
        if (!schema.isObject()) {
            return;
        }

        // Check for required array at current level
        JsonNode requiredNode = schema.get("required");
        if (requiredNode != null && requiredNode.isArray()) {
            requiredNode.forEach(field -> {
                String fieldPath = basePath.isEmpty() ? field.asText() : basePath + "." + field.asText();
                requiredPaths.add(fieldPath);
            });
        }

        // Check properties for nested objects
        JsonNode properties = schema.get("properties");
        if (properties != null && properties.isObject()) {
            properties.fieldNames().forEachRemaining(fieldName -> {
                JsonNode fieldSchema = properties.get(fieldName);
                String fieldPath = basePath.isEmpty() ? fieldName : basePath + "." + fieldName;

                // Recursively walk nested objects
                if (fieldSchema.has("properties") || fieldSchema.has("required")) {
                    walkSchemaForRequiredFields(fieldSchema, fieldPath, requiredPaths);
                }

                // Handle arrays with items
                if ("array".equals(fieldSchema.path("type").asText())) {
                    JsonNode items = fieldSchema.get("items");
                    if (items != null) {
                        // Check for minItems constraint
                        if (fieldSchema.has("minItems") && fieldSchema.get("minItems").asInt() > 0) {
                            requiredPaths.add(fieldPath + "[minItems=" + fieldSchema.get("minItems").asInt() + "]");
                        }
                        // Walk array item schema
                        if (items.has("properties") || items.has("required")) {
                            walkSchemaForRequiredFields(items, fieldPath + "[]", requiredPaths);
                        }
                    }
                }

                // Check for string constraints
                if ("string".equals(fieldSchema.path("type").asText())) {
                    if (fieldSchema.has("minLength") && fieldSchema.get("minLength").asInt() > 0) {
                        requiredPaths.add(fieldPath + "[minLength=" + fieldSchema.get("minLength").asInt() + "]");
                    }
                }
            });
        }

        // Handle $ref references
        JsonNode ref = schema.get("$ref");
        if (ref != null) {
            log.debug("Found $ref at {}: {}", basePath, ref.asText());
            // In a real implementation, would need to resolve the reference
        }

        // Handle definitions
        JsonNode definitions = schema.get("definitions");
        if (definitions != null && definitions.isObject()) {
            definitions.fieldNames().forEachRemaining(defName -> {
                JsonNode defSchema = definitions.get(defName);
                walkSchemaForRequiredFields(defSchema, "#/definitions/" + defName, requiredPaths);
            });
        }
    }

    /**
     * Progressively fill data to discover all nested required fields
     */
    private Set<String> discoverAllRequiredFieldsProgressively(JsonSchema schema, JsonNode schemaNode) {
        Set<String> allRequired = new HashSet<>();
        Map<String, Object> testData = new HashMap<>();

        // Start with empty data
        JsonNode dataNode = objectMapper.valueToTree(testData);
        Set<ValidationMessage> errors = schema.validate(dataNode);

        int maxIterations = 100; // Prevent infinite loops
        int iteration = 0;

        while (!errors.isEmpty() && iteration < maxIterations) {
            iteration++;
            boolean dataChanged = false;

            for (ValidationMessage error : errors) {
                String path = extractFieldPath(error);
                if (path != null && !path.isEmpty()) {
                    allRequired.add(path);

                    // Add minimal data to satisfy this requirement
                    if (!fillMinimalData(testData, path, schemaNode)) {
                        log.debug("Could not fill data for path: {}", path);
                    }
                    else {
                        dataChanged = true;
                    }
                }
            }

            if (!dataChanged) {
                // No progress made, break to avoid infinite loop
                break;
            }

            // Validate again with updated data
            dataNode = objectMapper.valueToTree(testData);
            errors = schema.validate(dataNode);

            log.debug("Iteration {}: {} errors remaining", iteration, errors.size());
        }

        return allRequired;
    }

    /**
     * Extract field path from validation error message
     */
    private String extractFieldPath(ValidationMessage error) {
        String message = error.getMessage();
        String location = error.getInstanceLocation().toString();

        // Try to extract field name from message
        if (message.contains("required property")) {
            int start = message.indexOf("'");
            int end = message.lastIndexOf("'");
            if (start >= 0 && end > start) {
                String field = message.substring(start + 1, end);
                if (location.equals("$") || location.isEmpty()) {
                    return field;
                }
                else {
                    return location.substring(2) + "." + field; // Remove "$.
                }
            }
        }

        // For array/string constraints, use the location
        if (message.contains("minItems") || message.contains("minLength")) {
            return location.startsWith("$.") ? location.substring(2) : location;
        }

        return null;
    }

    /**
     * Fill minimal data to satisfy a field requirement
     */
    private boolean fillMinimalData(Map<String, Object> data, String path, JsonNode schema) {
        String[] parts = path.split("\\.");
        Map<String, Object> current = data;

        // Navigate/create path except last part
        for (int i = 0; i < parts.length - 1; i++) {
            String part = parts[i];
            if (!current.containsKey(part)) {
                current.put(part, new HashMap<String, Object>());
            }
            Object next = current.get(part);
            if (next instanceof Map) {
                current = (Map<String, Object>) next;
            }
            else {
                return false; // Can't navigate further
            }
        }

        // Add the final field with minimal value
        String fieldName = parts[parts.length - 1];
        if (!current.containsKey(fieldName)) {
            // Determine type from schema and add minimal value
            current.put(fieldName, getMinimalValue(path, schema));
            return true;
        }

        return false;
    }

    /**
     * Get minimal value for a field based on its schema
     */
    private Object getMinimalValue(String path, JsonNode schema) {
        // This is simplified - in real implementation would need to navigate schema
        // to find actual type of the field
        if (path.contains("children")) {
            return Arrays.asList(Map.of("name", "x", "age", 1));
        }
        return "x"; // Default to minimal string
    }

    /**
     * Create a complex nested schema for testing
     */
    private Map<String, Object> createNestedSchema() {
        Map<String, Object> schema = new HashMap<>();
        schema.put("$schema", "http://json-schema.org/draft-07/schema#");
        schema.put("type", "object");

        Map<String, Object> properties = new HashMap<>();

        // Personal details with nested required fields
        Map<String, Object> personalDetails = new HashMap<>();
        personalDetails.put("type", "object");
        Map<String, Object> personalProps = new HashMap<>();
        personalProps.put("firstName", Map.of("type", "string", "minLength", 1));
        personalProps.put("lastName", Map.of("type", "string", "minLength", 1));

        // Nested address
        Map<String, Object> address = new HashMap<>();
        address.put("type", "object");
        Map<String, Object> addressProps = new HashMap<>();
        addressProps.put("street", Map.of("type", "string", "minLength", 1));
        addressProps.put("city", Map.of("type", "string", "minLength", 1));
        addressProps.put("postalCode", Map.of("type", "string", "minLength", 1));
        address.put("properties", addressProps);
        address.put("required", Arrays.asList("city", "postalCode"));
        personalProps.put("address", address);

        personalDetails.put("properties", personalProps);
        personalDetails.put("required", Arrays.asList("firstName", "lastName", "address"));
        properties.put("personalDetails", personalDetails);

        // Family details with array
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
        schema.put("required", Arrays.asList("personalDetails", "familyDetails"));

        return schema;
    }

}