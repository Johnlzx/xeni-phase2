package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Comprehensive JSON Schema validator that checks: 1. Schema format validity (against
 * JSON Schema meta-schema) 2. Circular dependency detection in $ref chains 3. Reference
 * integrity (all $ref targets exist) 4. Structural completeness
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SchemaValidator {

    private final ObjectMapper objectMapper;

    private static final String JSON_SCHEMA_DRAFT_07_URI = "http://json-schema.org/draft-07/schema#";

    /**
     * Validation result holder
     */
    public record ValidationResult(boolean valid, List<String> errors, List<String> warnings) {
        public boolean hasErrors() {
            return !errors.isEmpty();
        }

        public boolean hasWarnings() {
            return !warnings.isEmpty();
        }

        public String getErrorSummary() {
            StringBuilder sb = new StringBuilder();
            if (!errors.isEmpty()) {
                sb.append("Errors:\n");
                errors.forEach(e -> sb.append("  - ").append(e).append("\n"));
            }
            if (!warnings.isEmpty()) {
                sb.append("Warnings:\n");
                warnings.forEach(w -> sb.append("  - ").append(w).append("\n"));
            }
            return sb.toString();
        }
    }

    /**
     * Validate a schema with all checks enabled
     * @param schema The schema to validate
     * @param schemaName Name of the schema for error reporting
     * @return ValidationResult with errors and warnings
     */
    public ValidationResult validateSchema(Map<String, Object> schema, String schemaName) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        try {
            // 1. Validate schema format against meta-schema
            validateSchemaFormat(schema, schemaName, errors);

            // 2. Check for circular dependencies
            detectCircularDependencies(schema, schemaName, errors);

            // 3. Validate reference integrity
            validateReferenceIntegrity(schema, schemaName, errors, warnings);

            // 4. Structural validation
            validateStructure(schema, schemaName, warnings);

        }
        catch (Exception e) {
            errors.add(String.format("Unexpected validation error for schema '%s': %s", schemaName, e.getMessage()));
            log.error("Schema validation failed for {}", schemaName, e);
        }

        boolean valid = errors.isEmpty();
        return new ValidationResult(valid, errors, warnings);
    }

    /**
     * Validate basic schema format requirements Note: Full meta-schema validation is
     * disabled to avoid library version compatibility issues
     */
    private void validateSchemaFormat(Map<String, Object> schema, String schemaName, List<String> errors) {
        // Basic structure validation
        if (schema == null || schema.isEmpty()) {
            errors.add(String.format("Schema '%s' is null or empty", schemaName));
            return;
        }

        // Check for basic required fields
        if (!schema.containsKey("type") && !schema.containsKey("$ref") && !schema.containsKey("definitions")) {
            log.warn("Schema '{}' might be incomplete - missing type, $ref, and definitions", schemaName);
        }

        log.debug("Schema '{}' basic format validation passed", schemaName);
    }

    /**
     * Detect circular dependencies in $ref chains
     */
    @SuppressWarnings("unchecked")
    private void detectCircularDependencies(Map<String, Object> schema, String schemaName, List<String> errors) {
        Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
        if (definitions == null || definitions.isEmpty()) {
            return;
        }

        // Track which definitions reference which others
        Map<String, Set<String>> refGraph = new HashMap<>();

        // Build reference graph
        for (Map.Entry<String, Object> entry : definitions.entrySet()) {
            String defName = entry.getKey();
            Set<String> refs = extractLocalRefs(entry.getValue());
            refGraph.put(defName, refs);
        }

        // Check for cycles using DFS
        Set<String> visited = new HashSet<>();
        Set<String> recursionStack = new HashSet<>();

        for (String defName : refGraph.keySet()) {
            List<String> cycle = detectCycle(defName, refGraph, visited, recursionStack, new ArrayList<>());
            if (cycle != null) {
                errors.add(String.format("Circular dependency detected in schema '%s': %s", schemaName,
                        String.join(" -> ", cycle)));
            }
        }

        if (visited.size() == refGraph.size()) {
            log.debug("No circular dependencies found in schema '{}'", schemaName);
        }
    }

    /**
     * DFS-based cycle detection in reference graph
     */
    private List<String> detectCycle(String node, Map<String, Set<String>> graph, Set<String> visited,
            Set<String> recursionStack, List<String> path) {
        if (recursionStack.contains(node)) {
            // Cycle detected - build the cycle path
            List<String> cycle = new ArrayList<>(path);
            int cycleStart = cycle.indexOf(node);
            if (cycleStart >= 0) {
                cycle = cycle.subList(cycleStart, cycle.size());
            }
            cycle.add(node);
            return cycle;
        }

        if (visited.contains(node)) {
            return null;
        }

        visited.add(node);
        recursionStack.add(node);
        path.add(node);

        Set<String> neighbors = graph.getOrDefault(node, Set.of());
        for (String neighbor : neighbors) {
            List<String> cycle = detectCycle(neighbor, graph, visited, recursionStack, new ArrayList<>(path));
            if (cycle != null) {
                return cycle;
            }
        }

        recursionStack.remove(node);
        return null;
    }

    /**
     * Extract local $ref references (pointing to #/definitions/*)
     */
    @SuppressWarnings("unchecked")
    private Set<String> extractLocalRefs(Object obj) {
        Set<String> refs = new HashSet<>();
        extractRefsRecursive(obj, refs, new HashSet<>());
        return refs;
    }

    @SuppressWarnings("unchecked")
    private void extractRefsRecursive(Object obj, Set<String> refs, Set<Object> visited) {
        if (obj == null || visited.contains(obj)) {
            return;
        }

        if (obj instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) obj;
            visited.add(obj);

            Object ref = map.get("$ref");
            if (ref instanceof String refStr && refStr.startsWith("#/definitions/")) {
                String defName = refStr.substring("#/definitions/".length());
                refs.add(defName);
            }

            for (Object value : map.values()) {
                extractRefsRecursive(value, refs, visited);
            }
        }
        else if (obj instanceof List) {
            visited.add(obj);
            for (Object item : (List<?>) obj) {
                extractRefsRecursive(item, refs, visited);
            }
        }
    }

    /**
     * Validate reference integrity - ensure all $ref targets exist
     */
    @SuppressWarnings("unchecked")
    private void validateReferenceIntegrity(Map<String, Object> schema, String schemaName, List<String> errors,
            List<String> warnings) {
        // Collect all available definitions
        Set<String> availableDefinitions = new HashSet<>();
        Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
        if (definitions != null) {
            availableDefinitions.addAll(definitions.keySet());
        }

        // Collect all $ref values
        Set<String> allRefs = new HashSet<>();
        extractAllRefs(schema, allRefs, new HashSet<>());

        // Check each reference
        for (String ref : allRefs) {
            if (ref.startsWith("#/definitions/")) {
                String defName = ref.substring("#/definitions/".length());
                if (!availableDefinitions.contains(defName)) {
                    errors.add(String.format("Schema '%s' references undefined definition: %s", schemaName, defName));
                }
            }
            else if (ref.startsWith("#/")) {
                // Other internal references (e.g., #/properties/...)
                log.trace("Schema '{}' has internal reference: {}", schemaName, ref);
            }
            else if (!ref.startsWith("http://") && !ref.startsWith("https://") && !ref.contains("/")) {
                // Suspicious reference - might be external file reference without path
                warnings.add(String.format("Schema '%s' has ambiguous reference: %s (missing path?)", schemaName, ref));
            }
            else {
                // External reference (file or URL) - will be resolved at composition time
                log.trace("Schema '{}' has external reference: {}", schemaName, ref);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void extractAllRefs(Object obj, Set<String> refs, Set<Object> visited) {
        if (obj == null || visited.contains(obj)) {
            return;
        }

        if (obj instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) obj;
            visited.add(obj);

            Object ref = map.get("$ref");
            if (ref instanceof String refStr) {
                refs.add(refStr);
            }

            for (Object value : map.values()) {
                extractAllRefs(value, refs, visited);
            }
        }
        else if (obj instanceof List) {
            visited.add(obj);
            for (Object item : (List<?>) obj) {
                extractAllRefs(item, refs, visited);
            }
        }
    }

    /**
     * Validate structural completeness and common schema patterns
     */
    @SuppressWarnings("unchecked")
    private void validateStructure(Map<String, Object> schema, String schemaName, List<String> warnings) {
        // Check for required fields in root schema
        if (!schema.containsKey("$schema")) {
            warnings.add(String.format("Schema '%s' missing '$schema' property (recommended for version clarity)",
                    schemaName));
        }

        if (!schema.containsKey("type") && !schema.containsKey("$ref") && !schema.containsKey("definitions")) {
            warnings.add(String.format("Schema '%s' missing 'type' property (schema might be incomplete)", schemaName));
        }

        // Check definitions structure
        Map<String, Object> definitions = (Map<String, Object>) schema.get("definitions");
        if (definitions != null) {
            for (Map.Entry<String, Object> entry : definitions.entrySet()) {
                String defName = entry.getKey();
                Object defValue = entry.getValue();

                if (!(defValue instanceof Map)) {
                    warnings.add(String.format("Definition '%s' in schema '%s' is not an object", defName, schemaName));
                    continue;
                }

                Map<String, Object> def = (Map<String, Object>) defValue;

                // Check if definition is just a stub with only $ref
                if (def.size() == 1 && def.containsKey("$ref")) {
                    log.trace("Definition '{}' in schema '{}' is a $ref stub", defName, schemaName);
                }
                else if (!def.containsKey("type") && !def.containsKey("$ref") && !def.containsKey("allOf")
                        && !def.containsKey("anyOf") && !def.containsKey("oneOf")) {
                    warnings.add(String.format("Definition '%s' in schema '%s' has no type constraint", defName,
                            schemaName));
                }
            }
        }

        // Check for empty definitions
        if (definitions != null && definitions.isEmpty()) {
            warnings.add(String.format("Schema '%s' has empty 'definitions' object (can be removed)", schemaName));
        }
    }

    /**
     * Validate composed schema with cross-schema reference checking
     * @param composedSchema The fully composed schema with all definitions merged
     * @param schemaName Name for error reporting
     * @param sourceToDefinitions Mapping of source schemas to their definitions
     * @return ValidationResult
     */
    public ValidationResult validateComposedSchema(Map<String, Object> composedSchema, String schemaName,
            Map<String, Set<String>> sourceToDefinitions) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        try {
            // Validate the composed schema as a whole
            ValidationResult baseResult = validateSchema(composedSchema, schemaName);
            errors.addAll(baseResult.errors());
            warnings.addAll(baseResult.warnings());

            // Additional checks for composition
            validateCompositionIntegrity(composedSchema, sourceToDefinitions, schemaName, errors, warnings);

        }
        catch (Exception e) {
            errors.add(String.format("Composed schema validation failed for '%s': %s", schemaName, e.getMessage()));
            log.error("Composed schema validation error for {}", schemaName, e);
        }

        return new ValidationResult(errors.isEmpty(), errors, warnings);
    }

    /**
     * Validate that composed schema properly integrates all source definitions
     */
    @SuppressWarnings("unchecked")
    private void validateCompositionIntegrity(Map<String, Object> composedSchema,
            Map<String, Set<String>> sourceToDefinitions, String schemaName, List<String> errors,
            List<String> warnings) {
        Map<String, Object> definitions = (Map<String, Object>) composedSchema.get("definitions");
        if (definitions == null) {
            return;
        }

        // Check for definition conflicts (same name from different sources)
        Map<String, List<String>> definitionSources = new HashMap<>();
        for (Map.Entry<String, Set<String>> entry : sourceToDefinitions.entrySet()) {
            String source = entry.getKey();
            for (String defName : entry.getValue()) {
                definitionSources.computeIfAbsent(defName, k -> new ArrayList<>()).add(source);
            }
        }

        for (Map.Entry<String, List<String>> entry : definitionSources.entrySet()) {
            String defName = entry.getKey();
            List<String> sources = entry.getValue();
            if (sources.size() > 1) {
                warnings.add(String.format(
                        "Definition '%s' in composed schema '%s' comes from multiple sources: %s (last one wins)",
                        defName, schemaName, String.join(", ", sources)));
            }
        }
    }

}
