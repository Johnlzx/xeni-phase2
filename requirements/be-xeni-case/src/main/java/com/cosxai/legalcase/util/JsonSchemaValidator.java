package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * JSON Schema validation utility using networknt/json-schema-validator Supports advanced
 * JSON Schema features like if/then/else, allOf, anyOf, etc.
 */
@Slf4j
@Component
public class JsonSchemaValidator {

    private final ObjectMapper objectMapper;

    private final JsonSchemaFactory schemaFactory;

    public JsonSchemaValidator() {
        this.objectMapper = new ObjectMapper();
        this.schemaFactory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);

        log.trace("JsonSchemaValidator initialized");
    }

    /**
     * Prepare schema for validation by removing external $id fields and converting
     * external $ref to local references. This prevents the validator from trying to
     * resolve relative $ref against external URLs which causes "URI is not absolute"
     * errors.
     * @param schemaMap The original schema map
     * @return A copy of the schema with $id fields removed and external $ref converted
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> prepareSchemaForValidation(Map<String, Object> schemaMap) {
        if (schemaMap == null) {
            return new HashMap<>();
        }

        // Deep copy the schema to avoid modifying the original
        Map<String, Object> prepared = JsonParsingUtils.deepCopy(schemaMap);

        // Remove $id at root level if it contains external URL
        Object id = prepared.get("$id");
        if (id instanceof String && ((String) id).startsWith("http")) {
            prepared.remove("$id");
            log.trace("Removed external $id from schema for validation: {}", id);
        }

        // Remove $id from definitions and convert external $ref to local
        Object definitions = prepared.get("definitions");
        if (definitions instanceof Map) {
            Map<String, Object> cleanedDefs = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : ((Map<String, Object>) definitions).entrySet()) {
                if (entry.getValue() instanceof Map) {
                    Map<String, Object> defCopy = new LinkedHashMap<>((Map<String, Object>) entry.getValue());
                    Object defId = defCopy.get("$id");
                    if (defId instanceof String && ((String) defId).startsWith("http")) {
                        defCopy.remove("$id");
                    }
                    // Recursively convert external $ref in definitions
                    convertExternalRefsToLocal(defCopy);
                    cleanedDefs.put(entry.getKey(), defCopy);
                }
                else {
                    cleanedDefs.put(entry.getKey(), entry.getValue());
                }
            }
            prepared.put("definitions", cleanedDefs);
        }

        // Convert external $ref in root level properties and other structures
        convertExternalRefsToLocal(prepared);

        return prepared;
    }

    /**
     * Recursively convert external $ref paths to local #/definitions/ references.
     * External refs like "../molecules/Base.json#/definitions/PersonalDetails" are
     * converted to "#/definitions/PersonalDetails". This prevents the networknt validator
     * from attempting to resolve external file paths as URIs.
     * @param obj The schema object to process (modified in place)
     */
    @SuppressWarnings("unchecked")
    private void convertExternalRefsToLocal(Object obj) {
        if (obj == null) {
            return;
        }

        if (obj instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) obj;

            // Convert $ref if it's an external reference
            Object ref = map.get("$ref");
            if (ref instanceof String) {
                String refStr = (String) ref;
                // Check for external file reference patterns
                if (!refStr.startsWith("#/") && refStr.contains("#/definitions/")) {
                    // Extract definition name from external ref like
                    // "../molecules/Base.json#/definitions/PersonalDetails"
                    String defName = refStr.substring(refStr.indexOf("#/definitions/") + "#/definitions/".length());
                    String localRef = "#/definitions/" + defName;
                    map.put("$ref", localRef);
                    log.trace("Converted external $ref '{}' to local '{}'", refStr, localRef);
                }
            }

            // Recursively process all values in the map
            for (Object value : map.values()) {
                convertExternalRefsToLocal(value);
            }
        }
        else if (obj instanceof List) {
            for (Object item : (List<?>) obj) {
                convertExternalRefsToLocal(item);
            }
        }
    }

    /**
     * Validate profile data against JSON Schema and return missing required fields This
     * method handles conditional logic (if/then/else) properly
     * @param schemaMap The JSON Schema as Map
     * @param profileData The profile data to validate
     * @return List of missing field paths with detailed information
     */
    public List<MissingFieldInfo> findMissingRequiredFields(Map<String, Object> schemaMap,
            Map<String, Object> profileData) {
        // Temporarily set locale to English for consistent error messages
        Locale originalLocale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);

        try {
            // Prepare schema by removing external $id to prevent network resolution
            Map<String, Object> preparedSchema = prepareSchemaForValidation(schemaMap);

            // Convert schema map to JsonNode
            JsonNode schemaNode = objectMapper.valueToTree(preparedSchema);
            JsonSchema schema = schemaFactory.getSchema(schemaNode);

            // Convert profile data to JsonNode
            JsonNode dataNode = objectMapper.valueToTree(profileData != null ? profileData : new HashMap<>());

            // Validate and get error messages
            Set<ValidationMessage> errors = schema.validate(dataNode);

            log.trace("Total validation errors: {}", errors.size());
            errors.forEach(error -> {
                log.trace("Validation error - Message: '{}', Type: '{}', Path: '{}', Code: '{}', SchemaLocation: '{}'",
                        error.getMessage(), error.getType(), error.getInstanceLocation(), error.getCode(),
                        error.getSchemaLocation());
            });

            // Filter for required field errors and convert to missing field info
            List<MissingFieldInfo> result = errors.stream()
                .filter(this::isRequiredFieldError)
                .map(error -> createMissingFieldInfo(error, schemaMap))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

            log.trace("Filtered missing fields count: {}", result.size());
            return result;

        }
        catch (Exception e) {
            log.error("Error validating JSON Schema", e);
            return Collections.emptyList();
        }
        finally {
            // Restore original locale
            Locale.setDefault(originalLocale);
        }
    }

    /**
     * Check if a validation error is related to missing required fields or array
     * constraints Now properly handles English error messages from networknt JsonSchema
     */
    private boolean isRequiredFieldError(ValidationMessage error) {
        String message = error.getMessage().toLowerCase();

        // Common patterns in networknt JsonSchema English error messages for required
        // properties
        boolean isRequiredPropertyMissing = message.contains("is required but is missing")
                || message.contains("required property") || message.contains("is missing")
                || (message.contains("required") && message.contains("missing"))
                || message.matches(".*\\$\\.[a-zA-Z0-9._\\[\\]]+:.*required.*")
                || message.matches(".*required.*property.*missing.*");

        // Array constraint violations (minItems, maxItems, etc.)
        boolean isArrayConstraintViolation = message.contains("minimum") || message.contains("maximum")
                || message.contains("items") || message.contains("must have at least")
                || message.contains("must have at most") || message.contains("does not have enough items")
                || message.contains("has too many items");

        // String length violations - especially important for empty string detection
        boolean isStringLengthViolation = message.contains("minlength") || message.contains("min length")
                || message.contains("minimum length") || message.contains("does not meet minimum length")
                || message.contains("string is too short") || message.contains("must be at least")
                || (message.contains("length") && message.contains("minimum"));

        return isRequiredPropertyMissing || isArrayConstraintViolation || isStringLengthViolation;
    }

    /**
     * Create MissingFieldInfo from validation error
     */
    private MissingFieldInfo createMissingFieldInfo(ValidationMessage error, Map<String, Object> schemaMap) {
        try {
            String path = error.getInstanceLocation().toString();
            String fieldPath;

            // Extract field name from error message
            String fieldName = extractFieldNameFromMessage(error.getMessage());

            if (fieldName != null && !fieldName.isEmpty()) {
                // Convert path + fieldName to complete field path (for required property
                // errors)
                String basePath = convertJsonPointerToFieldPath(path);
                if (basePath.isEmpty()) {
                    // For conditional logic errors at root level, try to find field in
                    // schema
                    fieldPath = findFieldPathInSchema(schemaMap, fieldName);
                    if (fieldPath == null) {
                        fieldPath = fieldName; // Final fallback
                    }
                }
                else {
                    fieldPath = basePath + "." + fieldName;
                }
            }
            else {
                // Fallback to path-based extraction (for array constraint violations,
                // etc.)
                fieldPath = convertJsonPointerToFieldPath(path);

                // If path is empty but we have validation message, try to extract from
                // message
                String errorMessage = error.getMessage();
                if (fieldPath.isEmpty() && errorMessage != null && errorMessage.contains("$.")) {
                    // Extract path from message like "$.FamilyDetails.children: ..."
                    String[] parts = errorMessage.split(":");
                    if (parts.length > 0) {
                        String pathFromMessage = convertJsonPointerToFieldPath(parts[0].trim());
                        if (!pathFromMessage.isEmpty()) {
                            fieldPath = pathFromMessage;
                        }
                    }
                }
            }

            log.trace("Extracted field path: '{}' from path: '{}' and field name: '{}'", fieldPath, path, fieldName);

            // Get field definition from schema
            Map<String, Object> fieldDef = getFieldDefinitionFromPath(schemaMap, fieldPath);

            return MissingFieldInfo.builder()
                .fieldPath(fieldPath)
                .title(getTitle(fieldDef, fieldPath))
                .category(getCategory(fieldDef))
                .required(true)
                .fieldType(getFieldType(fieldDef))
                .validationMessage(error.getMessage())
                .build();

        }
        catch (Exception e) {
            log.warn("Could not create MissingFieldInfo for error: {}", error.getMessage(), e);
            return null;
        }
    }

    /**
     * Extract field name from networknt JsonSchema error message Example: "$: required
     * property 'father' not found" -> "father" Example: "$.FamilyDetails.children: does
     * not have enough items (has 0, needs at least 1)" -> null (path-based)
     */
    private String extractFieldNameFromMessage(String message) {
        if (message == null || message.isEmpty()) {
            return null;
        }

        // Pattern to match: "required property 'fieldName' not found"
        java.util.regex.Pattern requiredPattern = java.util.regex.Pattern
            .compile("required property '([^']+)' not found");
        java.util.regex.Matcher requiredMatcher = requiredPattern.matcher(message);

        if (requiredMatcher.find()) {
            return requiredMatcher.group(1);
        }

        // For array constraint violations, we'll rely on the path extraction
        // since the field name is usually in the path prefix like
        // "$.FamilyDetails.children"
        return null;
    }

    /**
     * Convert JSON Pointer path to dot notation field path Example:
     * "/familyDetails/parents/father/givenName" ->
     * "familyDetails.parents.father.givenName" Example: "$.familyDetails.parents" ->
     * "familyDetails.parents"
     */
    private String convertJsonPointerToFieldPath(String jsonPointer) {
        if (jsonPointer == null || jsonPointer.isEmpty() || jsonPointer.equals("#") || jsonPointer.equals("$")) {
            return "";
        }

        // Handle networknt JsonSchema format with $ prefix
        if (jsonPointer.startsWith("$.")) {
            return jsonPointer.substring(2); // Remove "$."
        }

        // Handle standard JSON Pointer format
        return jsonPointer.startsWith("/") ? jsonPointer.substring(1).replace("/", ".") : jsonPointer.replace("/", ".");
    }

    /**
     * Simple search for field in schema properties (only first level found)
     */
    @SuppressWarnings("unchecked")
    private String findFieldPathInSchema(Map<String, Object> schema, String fieldName) {
        return findFieldPathRecursive(schema, fieldName, "");
    }

    @SuppressWarnings("unchecked")
    private String findFieldPathRecursive(Object schemaNode, String fieldName, String currentPath) {
        if (!(schemaNode instanceof Map)) {
            return null;
        }

        Map<String, Object> schema = (Map<String, Object>) schemaNode;
        Object properties = schema.get("properties");

        if (properties instanceof Map) {
            Map<String, Object> props = (Map<String, Object>) properties;

            // Check if field exists at this level
            if (props.containsKey(fieldName)) {
                String fullPath = currentPath.isEmpty() ? fieldName : currentPath + "." + fieldName;
                // Remove any leading $ symbol
                return fullPath.startsWith("$.") ? fullPath.substring(2) : fullPath.equals("$") ? fieldName : fullPath;
            }

            // Search recursively in nested properties
            for (Map.Entry<String, Object> entry : props.entrySet()) {
                String propName = entry.getKey();
                String newPath = currentPath.isEmpty() ? propName : currentPath + "." + propName;
                String result = findFieldPathRecursive(entry.getValue(), fieldName, newPath);
                if (result != null) {
                    return result;
                }
            }
        }

        return null;
    }

    /**
     * Get field definition from schema using field path
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> getFieldDefinitionFromPath(Map<String, Object> schema, String fieldPath) {
        if (fieldPath == null || fieldPath.isEmpty()) {
            return schema;
        }

        String[] parts = fieldPath.split("\\.");
        Map<String, Object> current = schema;

        for (String part : parts) {
            Object properties = current.get("properties");
            if (properties instanceof Map) {
                Map<String, Object> props = (Map<String, Object>) properties;
                Object fieldDef = props.get(part);
                if (fieldDef instanceof Map) {
                    current = (Map<String, Object>) fieldDef;

                    // Handle $ref resolution
                    if (current.containsKey("$ref")) {
                        String ref = (String) current.get("$ref");
                        current = resolveRef(schema, ref);
                    }
                }
                else {
                    return new HashMap<>();
                }
            }
            else {
                return new HashMap<>();
            }
        }

        return current;
    }

    /**
     * Resolve $ref reference in schema
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveRef(Map<String, Object> rootSchema, String ref) {
        if (ref == null || !ref.startsWith("#/")) {
            return new HashMap<>();
        }

        String[] parts = ref.substring(2).split("/");
        Object current = rootSchema;

        for (String part : parts) {
            if (current instanceof Map) {
                current = ((Map<String, Object>) current).get(part);
            }
            else {
                return new HashMap<>();
            }
        }

        return current instanceof Map ? (Map<String, Object>) current : new HashMap<>();
    }

    /**
     * Resolve an allOf schema by merging all items (including $ref-resolved definitions)
     * into a single map. This allows determining the effective type and properties of a
     * field defined via allOf composition.
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveAllOfSchema(Map<String, Object> rootSchema, Map<String, Object> fieldDef) {
        var merged = new LinkedHashMap<String, Object>();
        if (fieldDef.get("allOf") instanceof List<?> allOfList) {
            for (var item : allOfList) {
                if (item instanceof Map<?, ?> itemMap) {
                    var typedItem = (Map<String, Object>) itemMap;
                    if (typedItem.containsKey("$ref")) {
                        var resolved = resolveRef(rootSchema, (String) typedItem.get("$ref"));
                        merged.putAll(resolved);
                    }
                    else {
                        merged.putAll(typedItem);
                    }
                }
            }
        }
        // Merge top-level keys from the field def (excluding allOf itself)
        for (var entry : fieldDef.entrySet()) {
            if (!"allOf".equals(entry.getKey())) {
                merged.putIfAbsent(entry.getKey(), entry.getValue());
            }
        }
        return merged;
    }

    /**
     * Recursively strip null leaf values from a data map so that JSON Schema
     * required-field validation treats them as absent rather than present. Map structure
     * is preserved (even if empty after stripping) so nested required fields can still be
     * discovered.
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> stripNullValues(Map<String, Object> data) {
        var stripped = new LinkedHashMap<String, Object>();
        for (var entry : data.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            if (entry.getValue() instanceof Map<?, ?> map) {
                stripped.put(entry.getKey(), stripNullValues((Map<String, Object>) map));
            }
            else {
                stripped.put(entry.getKey(), entry.getValue());
            }
        }
        return stripped;
    }

    /**
     * Get display name from field definition
     */
    private String getTitle(Map<String, Object> fieldDef, String fieldPath) {
        Object title = fieldDef.get("title");
        if (title != null) {
            return title.toString();
        }

        // Convert fieldPath to readable format
        return Arrays.stream(fieldPath.split("\\.")).map(this::capitalizeFirst).collect(Collectors.joining(" "));
    }

    /**
     * Get category from field definition
     */
    private String getCategory(Map<String, Object> fieldDef) {
        Object category = fieldDef.get("category");
        return category != null ? category.toString() : "General";
    }

    /**
     * Get field type from field definition
     */
    private String getFieldType(Map<String, Object> fieldDef) {
        Object type = fieldDef.get("type");
        return type != null ? type.toString() : "string";
    }

    /**
     * Capitalize first letter of a string
     */
    private String capitalizeFirst(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        return str.substring(0, 1).toUpperCase() + str.substring(1);
    }

    /**
     * Recursively validate and find ALL missing required fields, including nested ones
     * This method will progressively fill in missing parent objects to discover nested
     * requirements
     * @param schemaMap The JSON Schema as Map
     * @param profileData The profile data to validate
     * @return List of all missing field paths with detailed information
     */
    public List<MissingFieldInfo> findAllMissingRequiredFieldsRecursively(Map<String, Object> schemaMap,
            Map<String, Object> profileData) {

        List<MissingFieldInfo> allMissingFields = new ArrayList<>();
        // Use deep copy to prevent pollution of original profileData
        Map<String, Object> workingData = profileData != null ? JsonParsingUtils.deepCopy(profileData)
                : new HashMap<>();

        // Strip null values so required-field validation treats them as absent
        workingData = stripNullValues(workingData);

        // Track visited paths to prevent infinite loops
        Set<String> visitedPaths = new HashSet<>();

        // Recursively discover missing fields by progressively filling data
        discoverMissingFieldsRecursively(schemaMap, workingData, allMissingFields, "", 0, visitedPaths);

        // Filter out parent fields that have child fields in the list
        // For example, if we have "personalDetails.firstName", we don't need
        // "personalDetails"
        return filterOutParentFields(allMissingFields);
    }

    /**
     * Filter out parent fields when their child fields are present in the list This
     * prevents double counting - if personalDetails.firstName is missing, we don't also
     * count personalDetails as missing
     */
    private List<MissingFieldInfo> filterOutParentFields(List<MissingFieldInfo> allFields) {
        List<MissingFieldInfo> filtered = new ArrayList<>();

        for (MissingFieldInfo field : allFields) {
            String fieldPath = field.getFieldPath();

            // Check if any other field in the list is a child of this field
            boolean hasChildFields = allFields.stream().anyMatch(other -> {
                String otherPath = other.getFieldPath();
                // Check if otherPath is a child of fieldPath
                // Examples: "personalDetails.firstName" is child of "personalDetails"
                // "personalDetails.address.city" is child of "personalDetails.address"
                return !otherPath.equals(fieldPath)
                        && (otherPath.startsWith(fieldPath + ".") || otherPath.startsWith(fieldPath + "["));
            });

            // Only include this field if it has no child fields in the list
            if (!hasChildFields) {
                filtered.add(field);
            }
            else {
                log.trace("Filtered out parent field '{}' because it has child fields", fieldPath);
            }
        }

        return filtered;
    }

    /**
     * Maximum recursion depth for discovering nested fields. Reduced from 50 to 15 to
     * prevent stack overflow on complex schemas.
     */
    private static final int MAX_RECURSION_DEPTH = 50;

    /**
     * Maximum number of validation iterations to prevent infinite loops.
     */
    private static final int MAX_VALIDATION_ITERATIONS = 2000;

    /**
     * Recursively discover missing fields by validating and progressively filling data
     */
    private void discoverMissingFieldsRecursively(Map<String, Object> schemaMap, Map<String, Object> workingData,
            List<MissingFieldInfo> allMissingFields, String currentPath, int depth, Set<String> visitedPaths) {

        // Prevent infinite recursion with reduced depth limit
        if (depth > MAX_RECURSION_DEPTH) {
            log.debug("Maximum recursion depth {} reached at path: {}", MAX_RECURSION_DEPTH, currentPath);
            return;
        }

        // Prevent visiting same path multiple times
        if (!currentPath.isEmpty() && visitedPaths.contains(currentPath)) {
            log.trace("Already visited path: {}, skipping", currentPath);
            return;
        }
        if (!currentPath.isEmpty()) {
            visitedPaths.add(currentPath);
        }

        // Validate current level
        List<MissingFieldInfo> currentMissing;
        try {
            currentMissing = findMissingRequiredFields(schemaMap, workingData);
        }
        catch (Exception e) {
            log.warn("Error validating schema at path '{}': {}", currentPath, e.getMessage());
            return;
        }

        // Process each missing field
        for (MissingFieldInfo missingField : currentMissing) {
            String fieldPath = missingField.getFieldPath();

            // Skip if we've already recorded this field
            if (allMissingFields.stream().anyMatch(field -> field.getFieldPath().equals(fieldPath))) {
                continue;
            }

            // Skip if this path was already visited (circular reference protection)
            if (visitedPaths.contains(fieldPath)) {
                log.trace("Circular reference detected at path: {}", fieldPath);
                continue;
            }

            allMissingFields.add(missingField);

            if (allMissingFields.size() > MAX_VALIDATION_ITERATIONS) {
                return;
            }

            // Try to get field schema definition to check if it has nested requirements
            Map<String, Object> fieldSchema = getFieldSchemaFromPath(schemaMap, fieldPath);

            if (fieldSchema != null && "object".equals(fieldSchema.get("type"))) {
                // This is an object field - fill it with empty object and recurse
                fillFieldWithEmptyValue(workingData, fieldPath, "object");

                // Recursively check this object's nested fields
                discoverMissingFieldsRecursively(schemaMap, workingData, allMissingFields, fieldPath, depth + 1,
                        visitedPaths);

            }
            else if (fieldSchema != null && "array".equals(fieldSchema.get("type"))) {
                // Check if array has minItems constraint
                Object minItems = fieldSchema.get("minItems");
                if (minItems != null && ((Number) minItems).intValue() > 0) {
                    // Fill array with minimal items to discover nested requirements
                    fillFieldWithEmptyValue(workingData, fieldPath, "array");

                    // Check array item schema for nested requirements
                    Object items = fieldSchema.get("items");
                    if (items instanceof Map) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> itemSchema = (Map<String, Object>) items;

                        // Handle $ref in array items (e.g., "$ref":
                        // "#/definitions/EmploymentHistoryItem")
                        if (itemSchema.containsKey("$ref")) {
                            String ref = (String) itemSchema.get("$ref");
                            itemSchema = resolveRef(schemaMap, ref);
                        }

                        if ("object".equals(itemSchema.get("type"))) {
                            // Recursively check array item requirements
                            discoverMissingFieldsRecursively(schemaMap, workingData, allMissingFields,
                                    fieldPath + "[0]", depth + 1, visitedPaths);
                        }
                    }
                }
            }
            else {
                // For primitive fields, just fill with minimal value
                fillFieldWithEmptyValue(workingData, fieldPath,
                        fieldSchema != null ? (String) fieldSchema.get("type") : "string");
            }
        }
    }

    /**
     * Get field schema definition from path
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> getFieldSchemaFromPath(Map<String, Object> schema, String fieldPath) {
        if (fieldPath == null || fieldPath.isEmpty()) {
            return schema;
        }

        String[] parts = fieldPath.split("\\.");
        Map<String, Object> current = schema;

        for (String part : parts) {
            Object properties = current.get("properties");
            if (properties instanceof Map) {
                Map<String, Object> props = (Map<String, Object>) properties;
                Object fieldDef = props.get(part);
                if (fieldDef instanceof Map) {
                    current = (Map<String, Object>) fieldDef;

                    // Handle $ref resolution
                    if (current.containsKey("$ref")) {
                        String ref = (String) current.get("$ref");
                        current = resolveRef(schema, ref);
                    }
                    // Handle allOf — merge $ref items to resolve actual type/properties
                    else if (current.containsKey("allOf")) {
                        current = resolveAllOfSchema(schema, current);
                    }
                }
                else {
                    return null;
                }
            }
            else {
                return null;
            }
        }

        return current;
    }

    /**
     * Fill a field in working data with minimal empty value
     */
    @SuppressWarnings("unchecked")
    private void fillFieldWithEmptyValue(Map<String, Object> workingData, String fieldPath, String type) {
        String[] parts = fieldPath.split("\\.");
        Map<String, Object> current = workingData;

        // Navigate/create path to parent
        for (int i = 0; i < parts.length - 1; i++) {
            String part = parts[i];

            // Handle array index notation like "children[0]"
            if (part.contains("[")) {
                String fieldName = part.substring(0, part.indexOf("["));
                int index = Integer.parseInt(part.substring(part.indexOf("[") + 1, part.indexOf("]")));

                if (!current.containsKey(fieldName)) {
                    current.put(fieldName, new ArrayList<>());
                }

                List<Object> list = (List<Object>) current.get(fieldName);
                while (list.size() <= index) {
                    list.add(new HashMap<String, Object>());
                }

                current = (Map<String, Object>) list.get(index);
            }
            else {
                if (!current.containsKey(part)) {
                    current.put(part, new HashMap<String, Object>());
                }
                Object next = current.get(part);
                if (next instanceof Map) {
                    current = (Map<String, Object>) next;
                }
                else {
                    return; // Can't navigate further
                }
            }
        }

        // Set the final field with minimal value
        String finalPart = parts[parts.length - 1];

        // Handle array index in final part
        if (finalPart.contains("[")) {
            String fieldName = finalPart.substring(0, finalPart.indexOf("["));
            int index = Integer.parseInt(finalPart.substring(finalPart.indexOf("[") + 1, finalPart.indexOf("]")));

            if (!current.containsKey(fieldName)) {
                current.put(fieldName, new ArrayList<>());
            }

            List<Object> list = (List<Object>) current.get(fieldName);
            while (list.size() <= index) {
                if ("object".equals(type)) {
                    list.add(new HashMap<String, Object>());
                }
                else {
                    list.add(getMinimalValueForType(type));
                }
            }
        }
        else {
            // Set field with appropriate empty value based on type
            if (!current.containsKey(finalPart)) {
                if ("object".equals(type)) {
                    current.put(finalPart, new HashMap<String, Object>());
                }
                else if ("array".equals(type)) {
                    // Create array with one empty object for discovery
                    List<Object> list = new ArrayList<>();
                    list.add(new HashMap<String, Object>());
                    current.put(finalPart, list);
                }
                else {
                    current.put(finalPart, getMinimalValueForType(type));
                }
            }
        }
    }

    /**
     * Get minimal value for a type
     */
    private Object getMinimalValueForType(String type) {
        if (type == null) {
            return "x"; // Default to string
        }

        switch (type) {
            case "string":
                return "x";
            case "integer":
            case "number":
                return 1;
            case "boolean":
                return true;
            case "array":
                return new ArrayList<>();
            case "object":
                return new HashMap<>();
            default:
                return "x";
        }
    }

    /**
     * Information about a missing required field
     */
    @lombok.Data
    @lombok.Builder
    @lombok.AllArgsConstructor
    @lombok.NoArgsConstructor
    public static class MissingFieldInfo {

        private String fieldPath;

        private String title;

        private String category;

        private boolean required;

        private String fieldType;

        private String validationMessage;

    }

    /**
     * Utility methods for configuring JSON Schema to properly validate empty strings
     */
    public static class EmptyStringValidationHelper {

        /**
         * Add minLength=1 constraint to all string fields in a JSON Schema This ensures
         * empty strings are treated as validation errors
         * @param schema The JSON Schema to modify
         * @return Modified schema with minLength constraints
         */
        @SuppressWarnings("unchecked")
        public static Map<String, Object> enforceNonEmptyStrings(Map<String, Object> schema) {
            if (schema == null) {
                return schema;
            }

            Map<String, Object> modifiedSchema = new HashMap<>(schema);
            Object properties = modifiedSchema.get("properties");

            if (properties instanceof Map) {
                Map<String, Object> props = new HashMap<>((Map<String, Object>) properties);
                addMinLengthToStringFields(props);
                modifiedSchema.put("properties", props);
            }

            // Handle definitions section
            Object definitions = modifiedSchema.get("definitions");
            if (definitions instanceof Map) {
                Map<String, Object> defs = new HashMap<>((Map<String, Object>) definitions);
                for (Map.Entry<String, Object> entry : defs.entrySet()) {
                    if (entry.getValue() instanceof Map) {
                        Map<String, Object> def = new HashMap<>((Map<String, Object>) entry.getValue());
                        Object defProperties = def.get("properties");
                        if (defProperties instanceof Map) {
                            Map<String, Object> defProps = new HashMap<>((Map<String, Object>) defProperties);
                            addMinLengthToStringFields(defProps);
                            def.put("properties", defProps);
                            defs.put(entry.getKey(), def);
                        }
                    }
                }
                modifiedSchema.put("definitions", defs);
            }

            return modifiedSchema;
        }

        /**
         * Recursively add minLength=1 to all string type fields
         */
        @SuppressWarnings("unchecked")
        private static void addMinLengthToStringFields(Map<String, Object> properties) {
            for (Map.Entry<String, Object> entry : properties.entrySet()) {
                Object fieldDef = entry.getValue();
                if (fieldDef instanceof Map) {
                    Map<String, Object> fieldDefMap = new HashMap<>((Map<String, Object>) fieldDef);

                    String type = (String) fieldDefMap.get("type");
                    if ("string".equals(type) && !fieldDefMap.containsKey("minLength")) {
                        // Add minLength=1 to string fields that don't already have it
                        fieldDefMap.put("minLength", 1);
                        log.trace("Added minLength=1 to string field: {}", entry.getKey());
                    }

                    // Handle nested object properties
                    Object nestedProperties = fieldDefMap.get("properties");
                    if (nestedProperties instanceof Map) {
                        Map<String, Object> nestedProps = new HashMap<>((Map<String, Object>) nestedProperties);
                        addMinLengthToStringFields(nestedProps);
                        fieldDefMap.put("properties", nestedProps);
                    }

                    // Handle array items
                    Object items = fieldDefMap.get("items");
                    if (items instanceof Map) {
                        Map<String, Object> itemsMap = new HashMap<>((Map<String, Object>) items);
                        Object itemProperties = itemsMap.get("properties");
                        if (itemProperties instanceof Map) {
                            Map<String, Object> itemProps = new HashMap<>((Map<String, Object>) itemProperties);
                            addMinLengthToStringFields(itemProps);
                            itemsMap.put("properties", itemProps);
                            fieldDefMap.put("items", itemsMap);
                        }
                    }

                    properties.put(entry.getKey(), fieldDefMap);
                }
            }
        }

        /**
         * Create a pattern that rejects empty strings and whitespace-only strings Use
         * this if you want to be stricter than just minLength=1
         * @return A regex pattern that requires at least one non-whitespace character
         */
        public static String getNonWhitespacePattern() {
            return ".*\\S.*"; // At least one non-whitespace character
        }

        /**
         * Add pattern constraint to reject whitespace-only strings This is stricter than
         * minLength as it also rejects strings with only spaces
         */
        @SuppressWarnings("unchecked")
        public static Map<String, Object> enforceNonWhitespaceStrings(Map<String, Object> schema) {
            Map<String, Object> modifiedSchema = enforceNonEmptyStrings(schema);
            String pattern = getNonWhitespacePattern();

            Object properties = modifiedSchema.get("properties");
            if (properties instanceof Map) {
                Map<String, Object> props = new HashMap<>((Map<String, Object>) properties);
                addPatternToStringFields(props, pattern);
                modifiedSchema.put("properties", props);
            }

            return modifiedSchema;
        }

        @SuppressWarnings("unchecked")
        private static void addPatternToStringFields(Map<String, Object> properties, String pattern) {
            for (Map.Entry<String, Object> entry : properties.entrySet()) {
                Object fieldDef = entry.getValue();
                if (fieldDef instanceof Map) {
                    Map<String, Object> fieldDefMap = new HashMap<>((Map<String, Object>) fieldDef);

                    String type = (String) fieldDefMap.get("type");
                    if ("string".equals(type) && !fieldDefMap.containsKey("pattern")) {
                        fieldDefMap.put("pattern", pattern);
                        log.trace("Added pattern constraint to string field: {}", entry.getKey());
                    }

                    // Handle nested structures
                    Object nestedProperties = fieldDefMap.get("properties");
                    if (nestedProperties instanceof Map) {
                        Map<String, Object> nestedProps = new HashMap<>((Map<String, Object>) nestedProperties);
                        addPatternToStringFields(nestedProps, pattern);
                        fieldDefMap.put("properties", nestedProps);
                    }

                    properties.put(entry.getKey(), fieldDefMap);
                }
            }
        }

    }

}