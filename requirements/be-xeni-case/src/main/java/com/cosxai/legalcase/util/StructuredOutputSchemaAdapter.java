package com.cosxai.legalcase.util;

import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Adapter to convert ProfileSchema JSON Schema to OpenAI Structured Outputs compatible
 * format
 *
 * OpenAI/Azure Structured Outputs requirements (as of 2024): 1. All objects MUST have
 * "additionalProperties": false (REQUIRED) 2. All objects with "properties" MUST have
 * "required" array containing ALL property keys (REQUIRED) 3. "default" values are NOT
 * supported - must be removed 4. Certain advanced JSON Schema features are not supported:
 * - Pattern properties - patternProperties - unevaluatedProperties - allOf, anyOf, oneOf
 * (allOf is expanded and merged) - Conditional logic (if/then/else) 5. Maximum schema
 * complexity limits (avoid overly deep nesting)
 *
 * IMPORTANT: This adapter ensures ALL fields in objects are marked as required because
 * the OpenAI API strictly enforces this requirement. The API will return an error if any
 * object has "properties" without a complete "required" array.
 *
 * This adapter ensures our complex visa profile schemas work with Structured Outputs API
 */
@Slf4j
public class StructuredOutputSchemaAdapter {

    private static final int MAX_SCHEMA_DEPTH = 10;

    private static final int MAX_PROPERTIES_PER_OBJECT = 100;

    // Schema limits from OpenAI documentation
    private static final int MAX_PROPERTIES_TOTAL = 5000;

    private static final int MAX_NESTING_DEPTH = 10;

    private static final int MAX_STRING_LENGTH_TOTAL = 120000;

    private static final int MAX_ENUM_VALUES_TOTAL = 1000;

    private static final int MAX_ENUM_STRING_LENGTH = 15000; // when > 250 enum values

    // Keywords that can be safely dropped for LLM consumption to shrink schema size
    private static final Set<String> LLM_IRRELEVANT_KEYWORDS = Set.of(
            // Conditional/validation logic the LLM will not evaluate
            "if", "then", "else", "dependentRequired", "dependentSchemas", "not",
            // Required arrays are ignored for free-form LLM output
            "required",
            // Validation constraints
            "minLength", "maxLength", "pattern", "format", "minimum", "maximum", "exclusiveMinimum", "exclusiveMaximum",
            "multipleOf", "minItems", "maxItems", "uniqueItems", "minProperties", "maxProperties",
            // Metadata and cosmetic fields (keep descriptions)
            "examples", "$schema",
            // Defaults and pattern-based keys
            "default", "patternProperties", "unevaluatedProperties",
            // Read-only marker (LLM should still extract these fields)
            "readOnly",
            // Custom field
            "x-default-expression", "x-docTypes", "x-llmHint", "x-computed", "x-filter");

    // Unsupported JSON Schema keywords (will be removed during adaptation)
    // Based on OpenAI Structured Outputs documentation
    private static final Set<String> UNSUPPORTED_KEYWORDS = Set.of(
            // Core unsupported features
            "default", // Default values not supported
            "patternProperties", // Pattern properties not supported
            "unevaluatedProperties", // Unevaluated properties not supported

            // Composition keywords (ALL unsupported)
            "allOf", // Composition - not supported
            "not", // Negation - not supported
            "dependentRequired", // Dependent required - not supported
            "dependentSchemas", // Dependent schemas - not supported
            "if", // Conditional logic - not supported
            "then", // Conditional logic - not supported
            "else", // Conditional logic - not supported

            // Validation constraints (meaningless for LLM output, adds complexity)
            "minLength", // String length validation - unnecessary
            "maxLength", // String length validation - unnecessary
            "pattern", // String pattern validation - unnecessary
            "format", // String format validation - unnecessary
            "minimum", // Number range validation - unnecessary
            "maximum", // Number range validation - unnecessary
            "multipleOf", // Number multiple validation - unnecessary
            "minItems", // Array length validation - unnecessary
            "maxItems", // Array length validation - unnecessary

            // Metadata fields (no impact on LLM output, adds complexity)
            "title", // Human-readable title - unnecessary for LLM
            // NOTE: "description" is intentionally NOT removed - it's critical for LLM
            // understanding
            "examples", // Example values - unnecessary for LLM

            // Custom fields (no impact on LLM output)
            "x-default-expression", "x-docTypes", // Custom field for document types -
                                                  // unnecessary
            "x-computed", // Custom field for post-ocr compute
            "x-llmHint", "x-filter",

            // Schema metadata (not required by OpenAI)
            "$schema" // JSON Schema version identifier - unnecessary
    );

    /**
     * Adapt ProfileSchema jsonSchema for OpenAI Structured Outputs
     * @param originalSchema The original JSON Schema from ProfileSchema entity
     * @return Adapted schema compatible with Structured Outputs API
     */
    public static Map<String, Object> adaptForStructuredOutputs(Map<String, Object> originalSchema) {
        if (originalSchema == null || originalSchema.isEmpty()) {
            log.warn("Empty schema provided for Structured Outputs adaptation");
            return new LinkedHashMap<>();
        }

        try {
            // CRITICAL: Deep copy to make all Maps mutable (buildTypedOcrSchema uses
            // Map.of)
            Map<String, Object> adapted = deepCopySchema(originalSchema);

            // Step 1: Remove unsupported JSON Schema keywords (default,
            // patternProperties, etc.)
            // Pass the root schema so that definitions can be accessed when expanding
            // allOf
            removeUnsupportedKeywords(adapted, 0, adapted);

            // Step 2: Normalize embedded schemas (fix extracted_data structure)
            normalizeEmbeddedSchemas(adapted);

            // Step 3: Add additionalProperties: false to all objects (REQUIRED by OpenAI)
            enforceNoAdditionalProperties(adapted, 0);

            // Step 4: Ensure all objects with properties have complete required arrays
            // CRITICAL: OpenAI Structured Outputs requires every object with "properties"
            // to have a "required" array containing ALL property keys
            ensureCompleteRequiredArrays(adapted, 0);

            // Step 5: Fix invalid/empty schemas (must have type or $ref)
            fixInvalidSchemas(adapted, 0);

            // Step 6: Process definitions section
            if (adapted.containsKey("definitions")) {
                processDefinitions(adapted);
            }

            // Step 7: Remove empty object definitions (violate JSON Schema spec)
            removeEmptyDefinitions(adapted);

            // Step 8: Validate schema complexity
            validateSchemaComplexity(adapted);

            log.info(
                    "Successfully adapted schema for Structured Outputs (root properties: {}, definitions: {}, unsupported features removed)",
                    countRootProperties(adapted), countDefinitions(adapted));

            return adapted;

        }
        catch (Exception e) {
            log.error("Failed to adapt schema for Structured Outputs: {}", e.getMessage(), e);
            throw new RuntimeException("Schema adaptation failed", e);
        }
    }

    /**
     * Extract a focused subset of schema for specific sections Useful for processing
     * large schemas in chunks
     * @param fullSchema The complete schema
     * @param sectionNames List of top-level property names to include
     * @return Focused schema with only specified sections
     */
    public static Map<String, Object> extractFocusedSchema(Map<String, Object> fullSchema, List<String> sectionNames) {
        if (fullSchema == null || sectionNames == null || sectionNames.isEmpty()) {
            return fullSchema;
        }

        Map<String, Object> focused = new LinkedHashMap<>();
        focused.put("type", "object");
        focused.put("$schema", fullSchema.get("$schema"));

        // Extract only requested properties
        @SuppressWarnings("unchecked")
        Map<String, Object> allProperties = (Map<String, Object>) fullSchema.get("properties");
        if (allProperties != null) {
            Map<String, Object> focusedProperties = new LinkedHashMap<>();
            sectionNames.forEach(sectionName -> {
                if (allProperties.containsKey(sectionName)) {
                    focusedProperties.put(sectionName, allProperties.get(sectionName));
                }
            });
            focused.put("properties", focusedProperties);

            // Update required to match focused properties
            focused.put("required", new ArrayList<>(sectionNames));
        }

        // Extract relevant definitions
        @SuppressWarnings("unchecked")
        Map<String, Object> allDefinitions = (Map<String, Object>) fullSchema.get("definitions");
        if (allDefinitions != null) {
            Set<String> referencedDefinitions = findReferencedDefinitions(focused, new HashSet<>());
            Map<String, Object> focusedDefinitions = new LinkedHashMap<>();
            referencedDefinitions.forEach(defName -> {
                if (allDefinitions.containsKey(defName)) {
                    focusedDefinitions.put(defName, allDefinitions.get(defName));
                }
            });
            if (!focusedDefinitions.isEmpty()) {
                focused.put("definitions", focusedDefinitions);
            }
        }

        focused.put("additionalProperties", false);

        log.info("Extracted focused schema with {} sections: {}", sectionNames.size(), sectionNames);
        return adaptForStructuredOutputs(focused);
    }

    /**
     * Compress schema by stripping validation/metadata fields that LLMs ignore. This is
     * useful for shrinking prompt size (e.g., SchemaDocTypeResolver) without changing
     * structural information like properties or $ref.
     * @param originalSchema The full JSON Schema map
     * @return Compressed schema with LLM-irrelevant keywords removed
     */
    public static Map<String, Object> compressSchema(Map<String, Object> originalSchema) {
        if (originalSchema == null || originalSchema.isEmpty()) {
            return new LinkedHashMap<>();
        }

        Map<String, Object> copy = deepCopySchema(originalSchema);
        stripLlmIrrelevantKeywords(copy, 0);
        return copy;
    }

    /**
     * Compress schema and exclude x-computed fields entirely.
     *
     * <p>
     * x-computed fields are derived values that should be calculated by the system, not
     * output by the LLM. This method removes these fields from the schema structure so
     * that the LLM doesn't include them in its output.
     *
     * <p>
     * Use this for LLM prompts where computed fields should be excluded. After LLM
     * processing, use {@link com.cosxai.legalcase.util.SchemaExpressionEvaluator} to
     * calculate these fields.
     * @param originalSchema The full JSON Schema map
     * @return Compressed schema with x-computed fields removed
     */
    public static Map<String, Object> compressSchemaExcludeComputed(Map<String, Object> originalSchema) {
        if (originalSchema == null || originalSchema.isEmpty()) {
            return new LinkedHashMap<>();
        }

        Map<String, Object> copy = deepCopySchema(originalSchema);
        stripLlmIrrelevantKeywords(copy, 0);
        removeComputedFields(copy, 0);
        return copy;
    }

    /**
     * Recursively remove fields that have x-computed attribute. These are derived fields
     * that should be calculated by the system, not the LLM.
     */
    @SuppressWarnings("unchecked")
    private static void removeComputedFields(Map<String, Object> schema, int depth) {
        if (schema == null || depth > MAX_SCHEMA_DEPTH) {
            return;
        }

        // Process properties - remove x-computed fields
        Object propertiesObj = schema.get("properties");
        if (propertiesObj instanceof Map) {
            Map<String, Object> properties = (Map<String, Object>) propertiesObj;
            List<String> fieldsToRemove = new ArrayList<>();

            for (Map.Entry<String, Object> entry : properties.entrySet()) {
                String fieldName = entry.getKey();
                Object fieldSchema = entry.getValue();

                if (fieldSchema instanceof Map) {
                    Map<String, Object> fieldSchemaMap = (Map<String, Object>) fieldSchema;

                    // Check if this field has x-computed attribute
                    if (hasXComputedAttribute(fieldSchemaMap)) {
                        fieldsToRemove.add(fieldName);
                        log.debug("Removing x-computed field '{}' from schema for LLM", fieldName);
                    }
                    else {
                        // Recurse into nested properties
                        removeComputedFields(fieldSchemaMap, depth + 1);
                    }
                }
            }

            // Remove marked fields
            for (String fieldName : fieldsToRemove) {
                properties.remove(fieldName);
            }

            // Also remove from required array if present
            Object requiredObj = schema.get("required");
            if (requiredObj instanceof List) {
                List<String> required = (List<String>) requiredObj;
                required.removeAll(fieldsToRemove);
            }
        }

        // Process items (arrays)
        Object itemsObj = schema.get("items");
        if (itemsObj instanceof Map) {
            removeComputedFields((Map<String, Object>) itemsObj, depth + 1);
        }

        // Process combiners
        for (String combiner : List.of("anyOf", "oneOf", "allOf")) {
            Object combinerValue = schema.get(combiner);
            if (combinerValue instanceof List) {
                for (Object entry : (List<?>) combinerValue) {
                    if (entry instanceof Map) {
                        removeComputedFields((Map<String, Object>) entry, depth + 1);
                    }
                }
            }
        }

        // Process definitions
        Object definitionsObj = schema.get("definitions");
        if (definitionsObj instanceof Map) {
            Map<String, Object> definitions = (Map<String, Object>) definitionsObj;
            for (Object def : definitions.values()) {
                if (def instanceof Map) {
                    removeComputedFields((Map<String, Object>) def, depth + 1);
                }
            }
        }
    }

    /**
     * Check if a field schema has x-computed attribute (directly or in allOf).
     */
    @SuppressWarnings("unchecked")
    private static boolean hasXComputedAttribute(Map<String, Object> fieldSchema) {
        if (fieldSchema == null) {
            return false;
        }

        // Direct x-computed attribute
        if (fieldSchema.containsKey("x-computed")) {
            return true;
        }

        // Check in allOf
        Object allOfObj = fieldSchema.get("allOf");
        if (allOfObj instanceof List) {
            for (Object item : (List<?>) allOfObj) {
                if (item instanceof Map) {
                    Map<String, Object> itemMap = (Map<String, Object>) item;
                    if (itemMap.containsKey("x-computed")) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    /**
     * Recursively remove keywords that don't affect LLM understanding/output.
     */
    @SuppressWarnings("unchecked")
    private static void stripLlmIrrelevantKeywords(Map<String, Object> schema, int depth) {
        if (schema == null) {
            return;
        }

        if (depth > MAX_SCHEMA_DEPTH) {
            log.warn("Schema depth exceeds maximum ({}) during compression, stopping recursion", MAX_SCHEMA_DEPTH);
            return;
        }

        // Remove targeted keywords
        for (String keyword : LLM_IRRELEVANT_KEYWORDS) {
            schema.remove(keyword);
        }

        // Process properties
        Object propertiesObj = schema.get("properties");
        if (propertiesObj instanceof Map) {
            Map<String, Object> properties = (Map<String, Object>) propertiesObj;
            properties.values().forEach(value -> {
                if (value instanceof Map) {
                    stripLlmIrrelevantKeywords((Map<String, Object>) value, depth + 1);
                }
            });
        }

        // Process items (arrays)
        Object itemsObj = schema.get("items");
        if (itemsObj instanceof Map) {
            stripLlmIrrelevantKeywords((Map<String, Object>) itemsObj, depth + 1);
        }
        else if (itemsObj instanceof List) {
            for (Object item : (List<?>) itemsObj) {
                if (item instanceof Map) {
                    stripLlmIrrelevantKeywords((Map<String, Object>) item, depth + 1);
                }
            }
        }

        // Process combiners
        for (String combiner : List.of("anyOf", "oneOf", "allOf")) {
            Object combinerValue = schema.get(combiner);
            if (combinerValue instanceof List) {
                ((List<?>) combinerValue).forEach(entry -> {
                    if (entry instanceof Map) {
                        stripLlmIrrelevantKeywords((Map<String, Object>) entry, depth + 1);
                    }
                });
            }
            else if (combinerValue instanceof Map) {
                stripLlmIrrelevantKeywords((Map<String, Object>) combinerValue, depth + 1);
            }
        }

        // Process definitions
        Object definitionsObj = schema.get("definitions");
        if (definitionsObj instanceof Map) {
            Map<String, Object> definitions = (Map<String, Object>) definitionsObj;
            definitions.values().forEach(def -> {
                if (def instanceof Map) {
                    stripLlmIrrelevantKeywords((Map<String, Object>) def, depth + 1);
                }
            });
        }

        // Fallback traversal for non-standard shapes (e.g., SchemaDocTypeResolver output
        // where top-level entries are directly objects)
        for (Object value : schema.values()) {
            if (value instanceof Map) {
                stripLlmIrrelevantKeywords((Map<String, Object>) value, depth + 1);
            }
            else if (value instanceof List) {
                for (Object element : (List<?>) value) {
                    if (element instanceof Map) {
                        stripLlmIrrelevantKeywords((Map<String, Object>) element, depth + 1);
                    }
                }
            }
        }

        // Remove empty combiners like allOf: [], allOf: [{}]
        pruneEmptyCombiners(schema);
    }

    private static void pruneEmptyCombiners(Map<String, Object> schema) {
        for (String combiner : List.of("allOf", "anyOf", "oneOf")) {
            Object combinerValue = schema.get(combiner);
            if (combinerValue instanceof List) {
                List<?> entries = (List<?>) combinerValue;
                List<Object> cleaned = new ArrayList<>();
                for (Object entry : entries) {
                    if (entry instanceof Map && ((Map<?, ?>) entry).isEmpty()) {
                        continue; // drop empty map entries
                    }
                    cleaned.add(entry);
                }
                if (cleaned.isEmpty()) {
                    schema.remove(combiner);
                }
                else if (cleaned.size() != entries.size()) {
                    schema.put(combiner, cleaned);
                }
            }
            else if (combinerValue instanceof Map && ((Map<?, ?>) combinerValue).isEmpty()) {
                schema.remove(combiner);
            }
        }
    }

    /**
     * Recursively remove unsupported JSON Schema keywords
     *
     * OpenAI Structured Outputs does NOT support: - default: Default values for
     * properties - patternProperties: Pattern-based property matching -
     * unevaluatedProperties: Handling of unevaluated properties
     * @param schema The schema node to process
     * @param depth Current recursion depth
     * @param rootSchema The root schema (for accessing definitions when expanding allOf)
     */
    @SuppressWarnings("unchecked")
    private static void removeUnsupportedKeywords(Map<String, Object> schema, int depth,
            Map<String, Object> rootSchema) {
        if (depth > MAX_SCHEMA_DEPTH) {
            log.warn("Schema depth exceeds maximum ({}), stopping recursion", MAX_SCHEMA_DEPTH);
            return;
        }

        // CRITICAL: Handle allOf BEFORE removing it - expand and merge sub-schemas
        if (schema.containsKey("allOf")) {
            expandAllOf(schema, rootSchema);
        }

        // Remove unsupported keywords from current level
        int removedCount = 0;
        for (String unsupportedKeyword : UNSUPPORTED_KEYWORDS) {
            if (schema.remove(unsupportedKeyword) != null) {
                removedCount++;
                log.trace("Removed unsupported keyword '{}' at depth {}", unsupportedKeyword, depth);
            }
        }

        if (removedCount > 0) {
            log.debug("Removed {} unsupported keywords at depth {}", removedCount, depth);
        }

        // Process properties
        if (schema.containsKey("properties")) {
            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
            properties.values().forEach(prop -> {
                if (prop instanceof Map) {
                    removeUnsupportedKeywords((Map<String, Object>) prop, depth + 1, rootSchema);
                }
            });
        }

        // Process items (for arrays)
        if (schema.containsKey("items")) {
            Object items = schema.get("items");
            if (items instanceof Map) {
                removeUnsupportedKeywords((Map<String, Object>) items, depth + 1, rootSchema);
            }
        }

        // Process anyOf, oneOf (allOf is now in UNSUPPORTED_KEYWORDS and will be removed)
        for (String combiner : List.of("anyOf", "oneOf")) {
            if (schema.containsKey(combiner)) {
                Object combinerValue = schema.get(combiner);
                if (combinerValue instanceof List) {
                    ((List<?>) combinerValue).forEach(item -> {
                        if (item instanceof Map) {
                            removeUnsupportedKeywords((Map<String, Object>) item, depth + 1, rootSchema);
                        }
                    });
                }
            }
        }

        // Note: if/then/else, allOf are now in UNSUPPORTED_KEYWORDS and removed at line
        // 187-191
        // No need to recursively process their contents as they will be completely
        // removed

        // Process definitions
        if (schema.containsKey("definitions")) {
            Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
            definitions.values().forEach(def -> {
                if (def instanceof Map) {
                    removeUnsupportedKeywords((Map<String, Object>) def, depth + 1, rootSchema);
                }
            });
        }
    }

    /**
     * Normalize embedded schemas that have incorrect structure
     *
     * Fixes cases where a schema object contains both: - Schema metadata (type,
     * additionalProperties) - Property definitions (personalDetails, identityDocuments,
     * etc.) - Definitions
     *
     * All at the same level, instead of having properties inside a "properties" object.
     *
     * Example: BEFORE: { "personalDetails": {...}, "identityDocuments": {...},
     * "definitions": {...}, "type": "object", "additionalProperties": false }
     *
     * AFTER: { "type": "object", "additionalProperties": false, "properties": {
     * "personalDetails": {...}, "identityDocuments": {...} } } And "definitions" are
     * moved to root schema
     */
    @SuppressWarnings("unchecked")
    private static void normalizeEmbeddedSchemas(Map<String, Object> rootSchema) {
        if (rootSchema == null)
            return;

        // Get or create root definitions
        Map<String, Object> rootDefinitions = (Map<String, Object>) rootSchema.get("definitions");
        if (rootDefinitions == null) {
            rootDefinitions = new LinkedHashMap<>();
            rootSchema.put("definitions", rootDefinitions);
        }

        // Recursively normalize all schema nodes
        normalizeSchemaNode(rootSchema, rootDefinitions);
    }

    @SuppressWarnings("unchecked")
    private static void normalizeSchemaNode(Map<String, Object> schema, Map<String, Object> rootDefinitions) {
        if (schema == null)
            return;

        // Check if this node has both schema metadata and property-like keys at the same
        // level
        boolean hasType = schema.containsKey("type");
        boolean hasDefinitions = schema.containsKey("definitions");
        boolean hasProperties = schema.containsKey("properties");

        // Detect keys that look like property definitions (not schema keywords)
        Set<String> schemaKeywords = Set.of("type", "properties", "required", "additionalProperties", "items",
                "definitions", "enum", "$ref", "anyOf", "oneOf", "allOf");

        List<String> propertyLikeKeys = schema.keySet().stream().filter(key -> !schemaKeywords.contains(key)).toList();

        // If we have type="object" but no "properties", and we have property-like keys,
        // this is a malformed structure that needs fixing
        if (hasType && "object".equals(schema.get("type")) && !hasProperties && !propertyLikeKeys.isEmpty()) {
            log.debug("Normalizing embedded schema with {} property-like keys: {}", propertyLikeKeys.size(),
                    propertyLikeKeys);

            // Extract property-like keys into a new "properties" map
            Map<String, Object> properties = new LinkedHashMap<>();
            for (String key : propertyLikeKeys) {
                properties.put(key, schema.get(key));
                schema.remove(key);
            }
            schema.put("properties", properties);

            // Extract embedded definitions to root
            if (hasDefinitions) {
                Map<String, Object> embeddedDefs = (Map<String, Object>) schema.remove("definitions");
                rootDefinitions.putAll(embeddedDefs);
                log.debug("Moved {} embedded definitions to root", embeddedDefs.size());
            }
        }

        // Recursively process properties
        if (schema.containsKey("properties")) {
            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
            for (Object value : properties.values()) {
                if (value instanceof Map) {
                    normalizeSchemaNode((Map<String, Object>) value, rootDefinitions);
                }
            }
        }

        // Recursively process items
        if (schema.containsKey("items") && schema.get("items") instanceof Map) {
            normalizeSchemaNode((Map<String, Object>) schema.get("items"), rootDefinitions);
        }

        // Recursively process anyOf, oneOf
        for (String combiner : List.of("anyOf", "oneOf")) {
            if (schema.containsKey(combiner) && schema.get(combiner) instanceof List) {
                List<?> schemas = (List<?>) schema.get(combiner);
                for (Object item : schemas) {
                    if (item instanceof Map) {
                        normalizeSchemaNode((Map<String, Object>) item, rootDefinitions);
                    }
                }
            }
        }
    }

    /**
     * Recursively add "additionalProperties": false to all object types
     */
    @SuppressWarnings("unchecked")
    private static void enforceNoAdditionalProperties(Map<String, Object> schema, int depth) {
        if (depth > MAX_SCHEMA_DEPTH) {
            log.warn("Schema depth exceeds maximum ({}), stopping recursion", MAX_SCHEMA_DEPTH);
            return;
        }

        if ("object".equals(schema.get("type"))) {
            schema.putIfAbsent("additionalProperties", false);
        }

        // Process properties
        if (schema.containsKey("properties")) {
            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
            properties.values().forEach(prop -> {
                if (prop instanceof Map) {
                    enforceNoAdditionalProperties((Map<String, Object>) prop, depth + 1);
                }
            });
        }

        // Process items (for arrays)
        if (schema.containsKey("items")) {
            Object items = schema.get("items");
            if (items instanceof Map) {
                enforceNoAdditionalProperties((Map<String, Object>) items, depth + 1);
            }
        }

        // Process anyOf, oneOf (allOf, if/then/else removed by removeUnsupportedKeywords)
        for (String combiner : List.of("anyOf", "oneOf")) {
            if (schema.containsKey(combiner)) {
                Object combinerValue = schema.get(combiner);
                if (combinerValue instanceof List) {
                    ((List<?>) combinerValue).forEach(item -> {
                        if (item instanceof Map) {
                            enforceNoAdditionalProperties((Map<String, Object>) item, depth + 1);
                        }
                    });
                }
            }
        }
    }

    /**
     * Ensure all objects with properties have complete required arrays
     *
     * OpenAI/Azure Structured Outputs API requirement: - Every object with "properties"
     * MUST have a "required" array - The "required" array MUST contain ALL keys from
     * "properties"
     *
     * This prevents the error: "'required' is required to be supplied and to be an array
     * including every key in properties. Missing 'xxx'."
     */
    @SuppressWarnings("unchecked")
    private static void ensureCompleteRequiredArrays(Map<String, Object> schema, int depth) {
        if (depth > MAX_SCHEMA_DEPTH) {
            log.warn("Schema depth exceeds maximum ({}), stopping recursion", MAX_SCHEMA_DEPTH);
            return;
        }

        // If this object has properties, ensure it has a complete required array
        if (schema.containsKey("properties") && schema.get("properties") instanceof Map) {
            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");

            if (!properties.isEmpty()) {
                // Get all property keys
                List<String> allKeys = new ArrayList<>(properties.keySet());

                // Set required array to include ALL keys
                schema.put("required", allKeys);

                log.trace("Set required array with {} fields at depth {}", allKeys.size(), depth);
            }

            // Recursively process each property
            for (Object propertyValue : properties.values()) {
                if (propertyValue instanceof Map) {
                    ensureCompleteRequiredArrays((Map<String, Object>) propertyValue, depth + 1);
                }
            }
        }

        // Process items (for arrays)
        if (schema.containsKey("items") && schema.get("items") instanceof Map) {
            ensureCompleteRequiredArrays((Map<String, Object>) schema.get("items"), depth + 1);
        }

        // Process anyOf, oneOf
        for (String combiner : List.of("anyOf", "oneOf")) {
            if (schema.containsKey(combiner) && schema.get(combiner) instanceof List) {
                List<?> schemas = (List<?>) schema.get(combiner);
                for (Object item : schemas) {
                    if (item instanceof Map) {
                        ensureCompleteRequiredArrays((Map<String, Object>) item, depth + 1);
                    }
                }
            }
        }

        // CRITICAL: Process definitions
        if (schema.containsKey("definitions") && schema.get("definitions") instanceof Map) {
            Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
            for (Object defValue : definitions.values()) {
                if (defValue instanceof Map) {
                    ensureCompleteRequiredArrays((Map<String, Object>) defValue, depth + 1);
                }
            }
        }
    }

    /**
     * Fix invalid/empty schemas that are missing required properties
     *
     * OpenAI Structured Outputs requires all schemas to have either: - A "type" property
     * - A "$ref" property - Or be an enum
     *
     * Empty objects {} are not valid and will cause API errors. This method detects and
     * fixes such invalid schemas by: 1. Adding a default type if missing 2. Logging
     * warnings for investigation
     */
    @SuppressWarnings("unchecked")
    private static void fixInvalidSchemas(Map<String, Object> schema, int depth) {
        if (depth > MAX_SCHEMA_DEPTH) {
            log.warn("Schema depth exceeds maximum ({}), stopping recursion", MAX_SCHEMA_DEPTH);
            return;
        }

        // First, check if this schema node itself needs a type field
        boolean hasType = schema.containsKey("type");
        boolean hasRef = schema.containsKey("$ref");
        boolean hasEnum = schema.containsKey("enum");
        boolean hasComposition = schema.containsKey("anyOf") || schema.containsKey("oneOf");
        boolean hasProperties = schema.containsKey("properties");

        if (!hasType && !hasRef && !hasComposition) {
            if (hasProperties) {
                // Schema has properties but no type - add type "object"
                log.trace("Adding type 'object' to schema with properties at depth {}", depth);
                schema.put("type", "object");
            }
            else if (hasEnum) {
                // Schema has enum but no type - add type "string"
                log.trace("Adding type 'string' to enum schema at depth {}", depth);
                schema.put("type", "string");
            }
        }

        // Process properties
        if (schema.containsKey("properties") && schema.get("properties") instanceof Map) {
            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");

            for (Map.Entry<String, Object> entry : properties.entrySet()) {
                String propName = entry.getKey();
                Object propValue = entry.getValue();

                if (propValue instanceof Map) {
                    Map<String, Object> propSchema = (Map<String, Object>) propValue;

                    // Check if schema is invalid (no type, no $ref, no enum, no
                    // anyOf/oneOf)
                    boolean propHasType = propSchema.containsKey("type");
                    boolean propHasRef = propSchema.containsKey("$ref");
                    boolean propHasEnum = propSchema.containsKey("enum");
                    boolean propHasComposition = propSchema.containsKey("anyOf") || propSchema.containsKey("oneOf");
                    boolean propHasProperties = propSchema.containsKey("properties"); // Nested
                    // object

                    if (!propHasType && !propHasRef && !propHasComposition) {
                        if (propHasProperties) {
                            // Schema has properties but no type - add type "object"
                            log.trace("Adding type 'object' to property '{}' with properties at depth {}", propName,
                                    depth);
                            propSchema.put("type", "object");
                        }
                        else if (propHasEnum) {
                            // Schema has enum but no type - add type "string"
                            log.trace("Adding type 'string' to enum property '{}' at depth {}", propName, depth);
                            propSchema.put("type", "string");
                        }
                        else if (!propHasProperties && !propHasEnum) {
                            // Invalid schema - add default type
                            log.warn(
                                    "Found invalid/empty schema for property '{}' at depth {}, adding default type 'string'",
                                    propName, depth);
                            propSchema.put("type", "string");
                        }
                    }

                    // Recursively process nested schemas
                    fixInvalidSchemas(propSchema, depth + 1);
                }
            }
        }

        // Process items (for arrays)
        if (schema.containsKey("items") && schema.get("items") instanceof Map) {
            fixInvalidSchemas((Map<String, Object>) schema.get("items"), depth + 1);
        }

        // Process anyOf, oneOf
        for (String combiner : List.of("anyOf", "oneOf")) {
            if (schema.containsKey(combiner) && schema.get(combiner) instanceof List) {
                List<?> schemas = (List<?>) schema.get(combiner);
                for (Object item : schemas) {
                    if (item instanceof Map) {
                        fixInvalidSchemas((Map<String, Object>) item, depth + 1);
                    }
                }
            }
        }

        // Process definitions
        if (schema.containsKey("definitions") && schema.get("definitions") instanceof Map) {
            Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
            for (Object defValue : definitions.values()) {
                if (defValue instanceof Map) {
                    fixInvalidSchemas((Map<String, Object>) defValue, depth + 1);
                }
            }
        }
    }

    /**
     * Recursively remove all "required" constraints from schema This allows LLM to output
     * only fields with actual values, preventing empty defaults
     *
     * DEPRECATED: This method is no longer used because OpenAI Structured Outputs API
     * REQUIRES all objects with properties to have complete required arrays.
     * @deprecated Use ensureCompleteRequiredArrays() instead
     */
    @Deprecated
    @SuppressWarnings("unchecked")
    private static void removeRequiredConstraints(Map<String, Object> schema, int depth) {
        if (depth > MAX_SCHEMA_DEPTH) {
            log.warn("Schema depth exceeds maximum ({}), stopping recursion", MAX_SCHEMA_DEPTH);
            return;
        }

        // Remove "required" array from current level
        if (schema.containsKey("required")) {
            schema.remove("required");
            log.trace("Removed 'required' constraint at depth {}", depth);
        }

        // Process properties
        if (schema.containsKey("properties")) {
            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
            properties.values().forEach(prop -> {
                if (prop instanceof Map) {
                    removeRequiredConstraints((Map<String, Object>) prop, depth + 1);
                }
            });
        }

        // Process items (for arrays)
        if (schema.containsKey("items")) {
            Object items = schema.get("items");
            if (items instanceof Map) {
                removeRequiredConstraints((Map<String, Object>) items, depth + 1);
            }
        }

        // Process anyOf, oneOf (allOf, if/then/else removed by removeUnsupportedKeywords)
        for (String combiner : List.of("anyOf", "oneOf")) {
            if (schema.containsKey(combiner)) {
                Object combinerValue = schema.get(combiner);
                if (combinerValue instanceof List) {
                    ((List<?>) combinerValue).forEach(item -> {
                        if (item instanceof Map) {
                            removeRequiredConstraints((Map<String, Object>) item, depth + 1);
                        }
                    });
                }
            }
        }

        // CRITICAL FIX: Process definitions (was missing before!)
        if (schema.containsKey("definitions")) {
            Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
            definitions.values().forEach(def -> {
                if (def instanceof Map) {
                    removeRequiredConstraints((Map<String, Object>) def, depth + 1);
                }
            });
        }
    }

    /**
     * Process definitions section to ensure compatibility
     */
    @SuppressWarnings("unchecked")
    private static void processDefinitions(Map<String, Object> schema) {
        Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
        if (definitions == null) {
            return;
        }

        definitions.forEach((defName, defValue) -> {
            if (defValue instanceof Map) {
                Map<String, Object> definition = (Map<String, Object>) defValue;
                enforceNoAdditionalProperties(definition, 0);
            }
        });
    }

    /**
     * Expand allOf composition by merging all sub-schemas into the parent schema
     *
     * CRITICAL: allOf is unsupported by OpenAI Structured Outputs, but we can't just
     * remove it. We must merge all schemas in the allOf array into a single schema.
     *
     * Example: { "allOf": [ {"$ref": "#/definitions/PersonBase"}, {"type": "object",
     * "properties": {"age": {"type": "number"}}} ] }
     *
     * Becomes (after $ref resolution and merging): { "type": "object", "properties": {
     * "name": {"type": "string"}, // from PersonBase "age": {"type": "number"} // from
     * second schema } }
     * @param schema The schema containing allOf to expand
     * @param rootSchema The root schema (for accessing definitions)
     */
    @SuppressWarnings("unchecked")
    private static void expandAllOf(Map<String, Object> schema, Map<String, Object> rootSchema) {
        Object allOfValue = schema.get("allOf");
        if (!(allOfValue instanceof List)) {
            log.warn("allOf value is not a list, skipping expansion");
            return;
        }

        List<?> allOfSchemas = (List<?>) allOfValue;
        if (allOfSchemas.isEmpty()) {
            schema.remove("allOf");
            return;
        }

        // Get definitions from root schema for $ref resolution
        Map<String, Object> definitions = null;
        if (rootSchema != null && rootSchema.containsKey("definitions")) {
            definitions = (Map<String, Object>) rootSchema.get("definitions");
        }

        // Merge all schemas in allOf into the parent
        Map<String, Object> merged = new LinkedHashMap<>(schema);
        merged.remove("allOf"); // Remove allOf from merged result

        for (Object subSchemaObj : allOfSchemas) {
            if (subSchemaObj instanceof Map) {
                Map<String, Object> subSchema = (Map<String, Object>) subSchemaObj;

                // Handle $ref - resolve it to the actual definition
                if (subSchema.containsKey("$ref")) {
                    String ref = (String) subSchema.get("$ref");
                    Map<String, Object> resolvedSchema = resolveRef(ref, definitions);
                    if (resolvedSchema != null) {
                        log.trace("Resolved $ref in allOf: {}", ref);
                        subSchema = resolvedSchema;
                    }
                    else {
                        log.warn("Failed to resolve $ref in allOf: {}", ref);
                        continue;
                    }
                }

                // Merge properties
                if (subSchema.containsKey("properties")) {
                    Map<String, Object> subProps = (Map<String, Object>) subSchema.get("properties");
                    if (!merged.containsKey("properties")) {
                        merged.put("properties", new LinkedHashMap<>());
                    }
                    Map<String, Object> mergedProps = (Map<String, Object>) merged.get("properties");
                    // Deep copy properties to avoid modifying original definitions
                    for (Map.Entry<String, Object> entry : subProps.entrySet()) {
                        mergedProps.put(entry.getKey(), deepCopy(entry.getValue()));
                    }
                }

                // Merge required arrays
                if (subSchema.containsKey("required")) {
                    List<?> subRequired = (List<?>) subSchema.get("required");
                    if (!merged.containsKey("required")) {
                        merged.put("required", new ArrayList<>());
                    }
                    @SuppressWarnings("unchecked")
                    List<Object> mergedRequired = (List<Object>) merged.get("required");
                    mergedRequired.addAll(subRequired);
                }

                // Copy other top-level properties (type, title, etc.)
                for (Map.Entry<String, Object> entry : subSchema.entrySet()) {
                    String key = entry.getKey();
                    if (!key.equals("properties") && !key.equals("required") && !key.equals("$ref")) {
                        merged.putIfAbsent(key, deepCopy(entry.getValue()));
                    }
                }
            }
        }

        // Replace original schema with merged version
        schema.clear();
        schema.putAll(merged);

        log.trace("Expanded allOf with {} sub-schemas", allOfSchemas.size());
    }

    /**
     * Resolve a $ref to the actual schema definition Supports references in the format
     * "#/definitions/DefinitionName"
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> resolveRef(String ref, Map<String, Object> definitions) {
        if (ref == null || !ref.startsWith("#/definitions/")) {
            log.warn("Unsupported $ref format: {}", ref);
            return null;
        }

        if (definitions == null) {
            log.warn("No definitions available to resolve $ref: {}", ref);
            return null;
        }

        String defName = ref.substring("#/definitions/".length());
        Object definition = definitions.get(defName);

        if (definition instanceof Map) {
            // Return a deep copy to avoid modifying the original definition
            return deepCopy((Map<String, Object>) definition);
        }

        log.warn("Definition not found for $ref: {}", ref);
        return null;
    }

    /**
     * Deep copy schema to make all Maps mutable This is critical for handling schemas
     * built with Map.of() which are immutable
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> deepCopySchema(Map<String, Object> original) {
        if (original == null) {
            return null;
        }

        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : original.entrySet()) {
            copy.put(entry.getKey(), deepCopyValue(entry.getValue()));
        }
        return copy;
    }

    /**
     * Deep copy any value (Map, List, or primitive)
     */
    @SuppressWarnings("unchecked")
    private static Object deepCopyValue(Object obj) {
        if (obj == null) {
            return null;
        }

        if (obj instanceof Map) {
            return deepCopySchema((Map<String, Object>) obj);
        }

        if (obj instanceof List) {
            List<?> original = (List<?>) obj;
            List<Object> copy = new ArrayList<>();
            for (Object item : original) {
                copy.add(deepCopyValue(item));
            }
            return copy;
        }

        // Primitives, Strings, Numbers, Booleans - return as-is
        return obj;
    }

    /**
     * Deep copy a map or list structure to avoid modifying originals (kept for backward
     * compatibility, delegates to deepCopySchema)
     */
    @SuppressWarnings("unchecked")
    private static <T> T deepCopy(T obj) {
        if (obj == null) {
            return null;
        }

        if (obj instanceof Map) {
            return (T) deepCopySchema((Map<String, Object>) obj);
        }

        if (obj instanceof List) {
            List<?> original = (List<?>) obj;
            List<Object> copy = new ArrayList<>();
            for (Object item : original) {
                copy.add(deepCopy(item));
            }
            return (T) copy;
        }

        // For primitives and strings, just return as-is
        return obj;
    }

    /**
     * Remove empty object definitions that violate JSON Schema spec Empty definitions
     * like "Child": {}, "Spouse": {} provide no structure guidance
     */
    @SuppressWarnings("unchecked")
    private static void removeEmptyDefinitions(Map<String, Object> schema) {
        Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
        if (definitions == null || definitions.isEmpty()) {
            return;
        }

        // Find all referenced definitions to avoid removing used ones
        Set<String> referencedDefs = findReferencedDefinitions(schema, new HashSet<>());

        // Collect empty definitions that are not referenced
        List<String> emptyDefs = new ArrayList<>();
        definitions.forEach((defName, defValue) -> {
            if (defValue instanceof Map) {
                Map<String, Object> definition = (Map<String, Object>) defValue;

                // Check if definition is effectively empty (no properties, no type, etc.)
                boolean isEmpty = definition.isEmpty()
                        || (definition.size() == 1 && definition.containsKey("additionalProperties"));

                if (isEmpty) {
                    if (referencedDefs.contains(defName)) {
                        // Empty but referenced - log warning but keep it
                        log.warn(
                                "Empty definition '{}' is referenced but has no structure - may cause schema validation issues",
                                defName);
                    }
                    else {
                        // Empty and not referenced - safe to remove
                        emptyDefs.add(defName);
                    }
                }
            }
        });

        // Remove unreferenced empty definitions
        if (!emptyDefs.isEmpty()) {
            emptyDefs.forEach(definitions::remove);
            log.info("Removed {} unreferenced empty definitions: {}", emptyDefs.size(), emptyDefs);
        }
    }

    /**
     * Find all referenced definitions in schema
     */
    @SuppressWarnings("unchecked")
    private static Set<String> findReferencedDefinitions(Object schema, Set<String> found) {
        if (schema instanceof Map) {
            Map<String, Object> schemaMap = (Map<String, Object>) schema;

            // Check for $ref
            if (schemaMap.containsKey("$ref")) {
                String ref = (String) schemaMap.get("$ref");
                if (ref.startsWith("#/definitions/")) {
                    String defName = ref.substring("#/definitions/".length());
                    found.add(defName);
                }
            }

            // Recursively search in all values
            schemaMap.values().forEach(value -> findReferencedDefinitions(value, found));

        }
        else if (schema instanceof List) {
            ((List<?>) schema).forEach(item -> findReferencedDefinitions(item, found));
        }

        return found;
    }

    /**
     * Validate schema doesn't exceed complexity limits
     */
    @SuppressWarnings("unchecked")
    private static void validateSchemaComplexity(Map<String, Object> schema) {
        // Check properties count
        if (schema.containsKey("properties")) {
            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
            if (properties.size() > MAX_PROPERTIES_PER_OBJECT) {
                log.warn("Root schema has {} properties (exceeds recommended max {})", properties.size(),
                        MAX_PROPERTIES_PER_OBJECT);
            }
        }

        // Check definitions count
        if (schema.containsKey("definitions")) {
            Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
            log.debug("Schema contains {} definitions", definitions.size());
        }
    }

    /**
     * Count root properties in schema
     */
    @SuppressWarnings("unchecked")
    private static int countRootProperties(Map<String, Object> schema) {
        if (schema.containsKey("properties")) {
            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
            return properties.size();
        }
        return 0;
    }

    /**
     * Count definitions in schema
     */
    @SuppressWarnings("unchecked")
    private static int countDefinitions(Map<String, Object> schema) {
        if (schema.containsKey("definitions")) {
            Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
            return definitions.size();
        }
        return 0;
    }

    /**
     * Get recommended sections for chunked processing Splits large schema into manageable
     * chunks
     */
    public static List<List<String>> getRecommendedChunks(Map<String, Object> schema) {
        List<List<String>> chunks = new ArrayList<>();

        // Chunk 1: Identity and Personal Information
        chunks.add(List.of("personalDetails", "identityDocuments", "contactInformation"));

        // Chunk 2: Immigration and Status
        chunks
            .add(List.of("applicationDetails", "currentUKStatus", "immigrationHistory", "statusInApplicationCountry"));

        // Chunk 3: Sponsorship and Work
        chunks.add(List.of("sponsorshipDetails", "qualifications", "englishLanguageAbility"));

        // Chunk 4: Travel and Accommodation
        chunks.add(List.of("travelHistory", "ukAccommodation"));

        // Chunk 5: Family and Financial
        chunks.add(List.of("familyDetails", "familyApplication", "financialDetails"));

        // Chunk 6: Health and Security
        chunks.add(List.of("healthAndMedical", "characterAndSecurity", "immigrationAdviser"));

        return chunks;
    }

    /**
     * Create a minimal schema for testing
     */
    public static Map<String, Object> createMinimalTestSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("additionalProperties", false);
        schema.put("required", List.of("personalDetails"));

        Map<String, Object> properties = new LinkedHashMap<>();
        Map<String, Object> personalDetails = new LinkedHashMap<>();
        personalDetails.put("type", "object");
        personalDetails.put("additionalProperties", false);
        personalDetails.put("required", List.of("givenName", "familyName"));

        Map<String, Object> pdProperties = new LinkedHashMap<>();
        pdProperties.put("givenName", Map.of("type", "string"));
        pdProperties.put("familyName", Map.of("type", "string"));
        personalDetails.put("properties", pdProperties);

        properties.put("personalDetails", personalDetails);
        schema.put("properties", properties);

        return schema;
    }

}
