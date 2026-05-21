package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Utility to generate minimal profile template from JSON Schema This template is used for
 * LLM prompts to reduce token consumption
 */
@Slf4j
public class SchemaTemplateGenerator {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    private static final String BOOLEAN_TYPE_MARKER = "#boolean type";

    private static final String NUMBER_TYPE_MARKER = "#number type";

    private static final String STRING_TYPE_MARKER = "";

    private static final String ARRAY_TYPE_MARKER = "[]";

    // Cache for loaded external schema files
    private static final Map<String, Map<String, Object>> externalSchemaCache = new ConcurrentHashMap<>();

    // Thread-local to track current schema file path for resolving relative external refs
    private static final ThreadLocal<File> currentSchemaFile = new ThreadLocal<>();

    /**
     * Generate a minimal template from JSON Schema file
     * @param schemaFilePath Path to the JSON Schema file
     * @return Minimal template as Map
     */
    public static Map<String, Object> generateTemplateFromSchemaFile(String schemaFilePath) throws IOException {
        File schemaFile = new File(schemaFilePath);
        currentSchemaFile.set(schemaFile);
        try {
            Map<String, Object> schema = objectMapper.readValue(schemaFile, Map.class);
            return generateTemplateFromSchema(schema);
        }
        finally {
            currentSchemaFile.remove();
        }
    }

    /**
     * Generate a minimal template from JSON Schema
     * @param schema The JSON Schema as Map
     * @return Minimal template as Map
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> generateTemplateFromSchema(Map<String, Object> schema) {
        Map<String, Object> template = new LinkedHashMap<>();

        // Get properties from schema
        Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
        if (properties == null) {
            return template;
        }

        // Get definitions for resolving $ref
        Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");

        // Process each property
        for (Map.Entry<String, Object> entry : properties.entrySet()) {
            String key = entry.getKey();
            Map<String, Object> propertyDef = (Map<String, Object>) entry.getValue();

            Object templateValue = processProperty(propertyDef, definitions);
            if (templateValue != null) {
                template.put(key, templateValue);
            }
        }

        return template;
    }

    /**
     * Process a single property definition
     */
    @SuppressWarnings("unchecked")
    private static Object processProperty(Map<String, Object> propertyDef, Map<String, Object> definitions) {
        // Handle $ref
        if (propertyDef.containsKey("$ref")) {
            String ref = (String) propertyDef.get("$ref");
            return resolveReference(ref, definitions);
        }

        // Handle allOf (property-level composition)
        if (propertyDef.containsKey("allOf")) {
            List<Map<String, Object>> allOfList = (List<Map<String, Object>>) propertyDef.get("allOf");
            return processAllOf(allOfList, definitions);
        }

        // Handle type
        String type = (String) propertyDef.get("type");
        if (type == null) {
            return null;
        }

        switch (type) {
            case "object":
                return processObjectType(propertyDef, definitions);
            case "array":
                return processArrayType(propertyDef, definitions);
            case "string":
                return processStringType(propertyDef);
            case "boolean":
                return BOOLEAN_TYPE_MARKER;
            case "number":
            case "integer":
                return NUMBER_TYPE_MARKER;
            default:
                return STRING_TYPE_MARKER;
        }
    }

    /**
     * Process object type property
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> processObjectType(Map<String, Object> propertyDef,
            Map<String, Object> definitions) {
        Map<String, Object> result = new LinkedHashMap<>();

        Map<String, Object> properties = (Map<String, Object>) propertyDef.get("properties");
        if (properties != null) {
            for (Map.Entry<String, Object> entry : properties.entrySet()) {
                String key = entry.getKey();
                Map<String, Object> subPropertyDef = (Map<String, Object>) entry.getValue();
                Object value = processProperty(subPropertyDef, definitions);
                if (value != null) {
                    result.put(key, value);
                }
            }
        }

        return result;
    }

    /**
     * Process array type property
     */
    @SuppressWarnings("unchecked")
    private static Object processArrayType(Map<String, Object> propertyDef, Map<String, Object> definitions) {
        Map<String, Object> items = (Map<String, Object>) propertyDef.get("items");
        List<Object> demoArray = new ArrayList<>();

        if (items != null) {
            // Check if items is a $ref
            if (items.containsKey("$ref")) {
                // Resolve the reference and create a demo item
                Object resolvedItem = resolveReference((String) items.get("$ref"), definitions);
                if (resolvedItem != null) {
                    demoArray.add(resolvedItem);
                }
                return demoArray;
            }

            // Check if items has a specific type
            String itemType = (String) items.get("type");
            if (itemType != null) {
                switch (itemType) {
                    case "object":
                        // Process object type and add as demo item
                        Map<String, Object> demoObject = processObjectType(items, definitions);
                        if (!demoObject.isEmpty()) {
                            demoArray.add(demoObject);
                        }
                        break;
                    case "string":
                        demoArray.add(processStringType(items));
                        break;
                    case "boolean":
                        demoArray.add(BOOLEAN_TYPE_MARKER);
                        break;
                    case "number":
                    case "integer":
                        demoArray.add(NUMBER_TYPE_MARKER);
                        break;
                    default:
                        demoArray.add(STRING_TYPE_MARKER);
                        break;
                }
            }
        }

        // Return array with demo data if available, otherwise empty array
        return demoArray.isEmpty() ? new ArrayList<>() : demoArray;
    }

    /**
     * Process string type property
     */
    private static String processStringType(Map<String, Object> propertyDef) {
        // Check for format hints
        String format = (String) propertyDef.get("format");
        if ("date".equals(format)) {
            return ""; // Could use "#date type" if needed
        }
        else if ("email".equals(format)) {
            return ""; // Could use "#email type" if needed
        }
        return STRING_TYPE_MARKER;
    }

    /**
     * Resolve a $ref reference (supports both internal #/definitions/ and external file
     * refs)
     */
    @SuppressWarnings("unchecked")
    private static Object resolveReference(String ref, Map<String, Object> definitions) {
        // Handle external file reference (e.g.,
        // "../../molecules/Travel.json#/definitions/UKTravelHistory")
        if (ref.contains(".json#/definitions/")) {
            return resolveExternalReference(ref);
        }

        // Handle internal reference
        if (!ref.startsWith("#/definitions/")) {
            log.warn("Unsupported reference format: {}", ref);
            return null;
        }

        if (definitions == null) {
            return null;
        }

        String definitionName = ref.substring("#/definitions/".length());
        Map<String, Object> definition = (Map<String, Object>) definitions.get(definitionName);

        if (definition == null) {
            log.warn("Definition not found: {}", definitionName);
            return null;
        }

        return processSchemaFragment(definition, definitions);
    }

    /**
     * Resolve external file reference (e.g.,
     * "../../molecules/Travel.json#/definitions/UKTravelHistory")
     */
    @SuppressWarnings("unchecked")
    private static Object resolveExternalReference(String ref) {
        File baseFile = currentSchemaFile.get();
        if (baseFile == null) {
            log.warn("Cannot resolve external reference without base file context: {}", ref);
            return null;
        }

        // Split into file path and definition path
        int hashIndex = ref.indexOf("#/definitions/");
        if (hashIndex < 0) {
            log.warn("External reference missing #/definitions/: {}", ref);
            return null;
        }

        String relativeFilePath = ref.substring(0, hashIndex);
        String definitionName = ref.substring(hashIndex + "#/definitions/".length());

        // Resolve relative path from current schema file
        Path basePath = baseFile.getParentFile().toPath();
        Path externalFilePath = basePath.resolve(relativeFilePath).normalize();
        String absolutePath = externalFilePath.toString();
        File externalFile = new File(absolutePath);

        // Load external schema (with caching)
        Map<String, Object> externalSchema = externalSchemaCache.computeIfAbsent(absolutePath, path -> {
            try {
                if (!externalFile.exists()) {
                    log.warn("External schema file not found: {}", path);
                    return null;
                }
                return objectMapper.readValue(externalFile, Map.class);
            }
            catch (IOException e) {
                log.warn("Failed to load external schema: {} - {}", path, e.getMessage());
                return null;
            }
        });

        if (externalSchema == null) {
            return null;
        }

        // Get definitions from external schema
        Map<String, Object> externalDefinitions = (Map<String, Object>) externalSchema.get("definitions");
        if (externalDefinitions == null) {
            log.warn("External schema has no definitions: {}", absolutePath);
            return null;
        }

        Map<String, Object> definition = (Map<String, Object>) externalDefinitions.get(definitionName);
        if (definition == null) {
            log.warn("Definition not found in external schema: {} in {}", definitionName, absolutePath);
            return null;
        }

        // Save current context and set new context to the external file
        // This ensures nested external refs are resolved relative to the external file
        File previousContext = currentSchemaFile.get();
        currentSchemaFile.set(externalFile);
        try {
            // Process the external definition (use external definitions for nested refs)
            return processSchemaFragment(definition, externalDefinitions);
        }
        finally {
            // Restore previous context
            currentSchemaFile.set(previousContext);
        }
    }

    @SuppressWarnings("unchecked")
    private static Object processSchemaFragment(Map<String, Object> schema, Map<String, Object> definitions) {
        if (schema == null) {
            return null;
        }

        if (schema.containsKey("$ref")) {
            return resolveReference((String) schema.get("$ref"), definitions);
        }

        if (schema.containsKey("allOf")) {
            Object base = processAllOf((List<Map<String, Object>>) schema.get("allOf"), definitions);

            // Some schemas use allOf inheritance AND also define direct properties
            // alongside allOf.
            // For objects, merge the inherited properties with direct properties, with
            // direct taking precedence.
            Map<String, Object> direct = processObjectType(schema, definitions);
            if (base instanceof Map<?, ?> baseMap && !direct.isEmpty()) {
                Map<String, Object> merged = new LinkedHashMap<>((Map<String, Object>) baseMap);
                merged.putAll(direct);
                return merged;
            }
            if (!direct.isEmpty()) {
                return direct;
            }
            return base;
        }

        String type = (String) schema.get("type");
        if (type == null) {
            // No explicit type; treat as object-like container
            return processObjectType(schema, definitions);
        }

        switch (type) {
            case "object":
                return processObjectType(schema, definitions);
            case "array":
                return processArrayType(schema, definitions);
            case "string":
                return processStringType(schema);
            case "boolean":
                return BOOLEAN_TYPE_MARKER;
            case "number":
            case "integer":
                return NUMBER_TYPE_MARKER;
            default:
                return STRING_TYPE_MARKER;
        }
    }

    /**
     * Process allOf (schema composition)
     */
    @SuppressWarnings("unchecked")
    private static Object processAllOf(List<Map<String, Object>> allOfList, Map<String, Object> definitions) {
        Map<String, Object> merged = new LinkedHashMap<>();
        Object scalar = null;

        for (Map<String, Object> schema : allOfList) {
            Object processed = processSchemaFragment(schema, definitions);
            if (processed instanceof Map<?, ?> map) {
                merged.putAll((Map<String, Object>) map);
            }
            else if (processed != null) {
                scalar = processed;
            }
        }

        // If allOf is used for scalars (common for constraints/overrides), keep a scalar
        // marker
        return merged.isEmpty() ? scalar : merged;
    }

    /**
     * Generate template and save to file
     */
    public static void generateAndSaveTemplate(String schemaPath, String outputPath) throws IOException {
        Map<String, Object> template = generateTemplateFromSchemaFile(schemaPath);

        // Write to file with pretty printing
        ObjectMapper mapper = new ObjectMapper();
        mapper.writerWithDefaultPrettyPrinter().writeValue(new File(outputPath), template);

        log.info("Template generated and saved to: {}", outputPath);
    }

    /**
     * Clear the external schema cache (useful for testing)
     */
    public static void clearExternalSchemaCache() {
        externalSchemaCache.clear();
    }

}
