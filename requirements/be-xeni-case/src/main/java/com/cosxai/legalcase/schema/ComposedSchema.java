package com.cosxai.legalcase.schema;

import com.cosxai.legalcase.dto.FieldCondition;
import com.cosxai.legalcase.enums.VisaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Immutable composed schema for a visa type. Pre-computed at startup for optimal runtime
 * performance.
 */
@Slf4j
@Getter
public class ComposedSchema {

    private final VisaType visaType;

    private final String name;

    private final String description;

    private final String version;

    private final Map<String, Object> jsonSchema;

    private final Map<String, Object> flattenedSchema;

    private final Map<String, Object> definitions;

    private final Map<String, Object> properties;

    private final Map<String, Object> dummyData;

    private final List<String> allFieldPaths;

    private final List<String> requiredFieldPaths;

    private final List<Set<String>> alternativeRequiredGroups;

    private final List<Map<String, Object>> llmRules;

    /**
     * Maps source schema file name to definition names from that source. e.g., "Base" ->
     * {"PersonalDetails", "IdentityDocuments", ...} This structure supports multiple
     * source files having definitions with the same name.
     */
    private final Map<String, Set<String>> sourceToDefinitionsMap;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public ComposedSchema(VisaType visaType, String name, String description, String version,
            Map<String, Object> jsonSchema, Map<String, Object> dummyData) {
        this(visaType, name, description, version, jsonSchema, null, dummyData, null, null);
    }

    public ComposedSchema(VisaType visaType, String name, String description, String version,
            Map<String, Object> jsonSchema, Map<String, Object> dummyData, List<Map<String, Object>> llmRules) {
        this(visaType, name, description, version, jsonSchema, null, dummyData, llmRules, null);
    }

    public ComposedSchema(VisaType visaType, String name, String description, String version,
            Map<String, Object> jsonSchema, Map<String, Object> dummyData, List<Map<String, Object>> llmRules,
            Map<String, Set<String>> sourceToDefinitionsMap) {
        this(visaType, name, description, version, jsonSchema, null, dummyData, llmRules, sourceToDefinitionsMap);
    }

    /**
     * Full constructor with all parameters including flattenedSchema.
     * @param jsonSchema Original composed schema with allOf structures intact
     * @param flattenedSchema Pre-computed flattened schema for LLM structured output
     * (allOf resolved)
     */
    public ComposedSchema(VisaType visaType, String name, String description, String version,
            Map<String, Object> jsonSchema, Map<String, Object> flattenedSchema, Map<String, Object> dummyData,
            List<Map<String, Object>> llmRules, Map<String, Set<String>> sourceToDefinitionsMap) {
        this.visaType = visaType;
        this.name = name;
        this.description = description;
        this.version = version;
        this.jsonSchema = Collections.unmodifiableMap(new LinkedHashMap<>(jsonSchema));
        this.flattenedSchema = flattenedSchema != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(flattenedSchema)) : null;
        this.dummyData = dummyData != null ? Collections.unmodifiableMap(new LinkedHashMap<>(dummyData)) : Map.of();
        this.llmRules = llmRules != null ? Collections.unmodifiableList(new ArrayList<>(llmRules)) : List.of();
        this.sourceToDefinitionsMap = sourceToDefinitionsMap != null ? deepCopySourceMap(sourceToDefinitionsMap)
                : Map.of();

        // Extract definitions and properties
        this.definitions = extractDefinitions(jsonSchema);
        this.properties = extractProperties(jsonSchema);

        // Pre-compute field paths
        this.allFieldPaths = Collections.unmodifiableList(computeAllFieldPaths());
        this.requiredFieldPaths = Collections.unmodifiableList(computeRequiredFieldPaths());
        this.alternativeRequiredGroups = Collections.unmodifiableList(computeAlternativeRequiredGroups());

        log.debug(
                "ComposedSchema created for {}: {} fields, {} required, {} alternative groups, {} llmRules, {} source files tracked, flattenedSchema={}",
                visaType, allFieldPaths.size(), requiredFieldPaths.size(), alternativeRequiredGroups.size(),
                this.llmRules.size(), this.sourceToDefinitionsMap.size(), this.flattenedSchema != null);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractDefinitions(Map<String, Object> schema) {
        Object defs = schema.get("definitions");
        if (defs instanceof Map) {
            return Collections.unmodifiableMap((Map<String, Object>) defs);
        }
        return Map.of();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractProperties(Map<String, Object> schema) {
        Object props = schema.get("properties");
        if (props instanceof Map) {
            return Collections.unmodifiableMap((Map<String, Object>) props);
        }
        return Map.of();
    }

    // ========== Field Path Methods ==========

    private List<String> computeAllFieldPaths() {
        List<String> paths = new ArrayList<>();
        Set<String> visitedRefs = new HashSet<>();
        extractFieldPaths(properties, "", paths, visitedRefs);
        return paths;
    }

    @SuppressWarnings("unchecked")
    private void extractFieldPaths(Map<String, Object> schema, String prefix, List<String> paths,
            Set<String> visitedRefs) {
        if (schema == null)
            return;

        for (Map.Entry<String, Object> entry : schema.entrySet()) {
            String key = entry.getKey();
            String fullPath = prefix.isEmpty() ? key : prefix + "." + key;
            Object value = entry.getValue();

            if (value instanceof Map) {
                Map<String, Object> valueMap = (Map<String, Object>) value;

                if (valueMap.containsKey("$ref")) {
                    String ref = (String) valueMap.get("$ref");
                    paths.add(fullPath);

                    if (visitedRefs.contains(ref))
                        continue;
                    visitedRefs.add(ref);

                    try {
                        Map<String, Object> resolvedSchema = resolveRef(ref);
                        Object props = resolvedSchema.get("properties");
                        if (props instanceof Map) {
                            extractFieldPaths((Map<String, Object>) props, fullPath, paths, visitedRefs);
                        }
                    }
                    finally {
                        visitedRefs.remove(ref);
                    }
                }
                else if (valueMap.containsKey("properties")) {
                    Object props = valueMap.get("properties");
                    if (props instanceof Map) {
                        extractFieldPaths((Map<String, Object>) props, fullPath, paths, visitedRefs);
                    }
                }
                else if (valueMap.containsKey("items")) {
                    Object items = valueMap.get("items");
                    paths.add(fullPath);
                    if (items instanceof Map) {
                        Map<String, Object> itemsMap = (Map<String, Object>) items;
                        if (itemsMap.containsKey("$ref")) {
                            String ref = (String) itemsMap.get("$ref");
                            if (!visitedRefs.contains(ref)) {
                                visitedRefs.add(ref);
                                try {
                                    Map<String, Object> resolvedSchema = resolveRef(ref);
                                    Object props = resolvedSchema.get("properties");
                                    if (props instanceof Map) {
                                        extractFieldPaths((Map<String, Object>) props, fullPath, paths, visitedRefs);
                                    }
                                }
                                finally {
                                    visitedRefs.remove(ref);
                                }
                            }
                        }
                        else if (itemsMap.containsKey("properties")) {
                            extractFieldPaths((Map<String, Object>) itemsMap.get("properties"), fullPath, paths,
                                    visitedRefs);
                        }
                    }
                }
                else if (valueMap.containsKey("type")) {
                    paths.add(fullPath);
                }
            }
        }
    }

    // ========== Required Field Methods ==========

    private List<String> computeRequiredFieldPaths() {
        return allFieldPaths.stream().filter(this::isFieldRequired).collect(Collectors.toList());
    }

    public boolean isFieldRequired(String fieldPath) {
        return isFieldRequiredInSchema(jsonSchema, fieldPath);
    }

    @SuppressWarnings("unchecked")
    private boolean isFieldRequiredInSchema(Map<String, Object> schema, String fieldPath) {
        if (schema == null || fieldPath == null)
            return false;

        String[] parts = fieldPath.split("\\.", 2);
        String currentField = parts[0];
        String remainingPath = parts.length > 1 ? parts[1] : null;

        if (remainingPath == null) {
            Object requiredObj = schema.get("required");
            if (requiredObj instanceof List) {
                return ((List<String>) requiredObj).contains(currentField);
            }
            return false;
        }

        Object propertiesObj = schema.get("properties");
        if (propertiesObj instanceof Map) {
            Map<String, Object> properties = (Map<String, Object>) propertiesObj;
            Object fieldDef = properties.get(currentField);

            if (fieldDef instanceof Map) {
                Map<String, Object> fieldDefMap = (Map<String, Object>) fieldDef;

                if (fieldDefMap.containsKey("$ref")) {
                    String ref = (String) fieldDefMap.get("$ref");
                    Map<String, Object> resolvedSchema = resolveRef(ref);
                    return isFieldRequiredInSchema(resolvedSchema, remainingPath);
                }

                if (fieldDefMap.containsKey("properties")) {
                    return isFieldRequiredInSchema(fieldDefMap, remainingPath);
                }
            }
        }

        return false;
    }

    // ========== Alternative Required Groups ==========

    private List<Set<String>> computeAlternativeRequiredGroups() {
        List<Set<String>> groups = new ArrayList<>();
        Set<String> visitedRefs = new HashSet<>();
        collectAlternativeRequiredGroups(jsonSchema, "", groups, visitedRefs);
        return groups;
    }

    @SuppressWarnings("unchecked")
    private void collectAlternativeRequiredGroups(Map<String, Object> schema, String prefix, List<Set<String>> groups,
            Set<String> visitedRefs) {
        if (schema == null || schema.isEmpty())
            return;

        // Handle allOf with conditional then->required blocks
        Object allOfObj = schema.get("allOf");
        if (allOfObj instanceof List) {
            Set<String> conditionalRequired = new HashSet<>();
            for (Object item : (List<?>) allOfObj) {
                if (item instanceof Map) {
                    Map<String, Object> itemMap = (Map<String, Object>) item;
                    Object thenObj = itemMap.get("then");
                    if (thenObj instanceof Map) {
                        Object requiredObj = ((Map<String, Object>) thenObj).get("required");
                        if (requiredObj instanceof List) {
                            for (Object req : (List<?>) requiredObj) {
                                if (req instanceof String) {
                                    String fullPath = prefix.isEmpty() ? (String) req : prefix + "." + req;
                                    conditionalRequired.add(fullPath);
                                }
                            }
                        }
                    }
                }
            }
            if (!conditionalRequired.isEmpty()) {
                groups.add(conditionalRequired);
            }
        }

        Object propertiesObj = schema.get("properties");
        if (propertiesObj instanceof Map) {
            Map<String, Object> properties = (Map<String, Object>) propertiesObj;
            for (Map.Entry<String, Object> entry : properties.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                String nextPrefix = prefix.isEmpty() ? key : prefix + "." + key;

                if (value instanceof Map) {
                    Map<String, Object> valueMap = (Map<String, Object>) value;

                    if (valueMap.containsKey("$ref")) {
                        String ref = (String) valueMap.get("$ref");
                        if (!visitedRefs.contains(ref)) {
                            visitedRefs.add(ref);
                            try {
                                Map<String, Object> resolvedSchema = resolveRef(ref);
                                collectAlternativeRequiredGroups(resolvedSchema, nextPrefix, groups, visitedRefs);
                            }
                            finally {
                                visitedRefs.remove(ref);
                            }
                        }
                        continue;
                    }

                    collectAlternativeRequiredGroups(valueMap, nextPrefix, groups, visitedRefs);
                }
            }
        }
    }

    // ========== Reference Resolution ==========

    @SuppressWarnings("unchecked")
    public Map<String, Object> resolveRef(String ref) {
        if (ref == null || !ref.startsWith("#/")) {
            return Map.of();
        }

        String[] parts = ref.substring(2).split("/");
        Object current = jsonSchema;

        for (String part : parts) {
            if (current instanceof Map) {
                current = ((Map<String, Object>) current).get(part);
            }
            else {
                return Map.of();
            }
        }

        if (current instanceof Map) {
            return (Map<String, Object>) current;
        }
        return Map.of();
    }

    // ========== Field Definition Methods ==========

    @SuppressWarnings("unchecked")
    public Map<String, Object> getFieldDefinition(String fieldPath) {
        if (fieldPath == null || fieldPath.isEmpty()) {
            return Map.of();
        }

        String[] parts = fieldPath.split("\\.", 2);
        String topLevelField = parts[0];
        String remainingPath = parts.length > 1 ? parts[1] : null;

        // First check definitions
        if (definitions.containsKey(topLevelField)) {
            Object topLevelDef = definitions.get(topLevelField);
            if (topLevelDef instanceof Map) {
                Map<String, Object> topLevelDefMap = (Map<String, Object>) topLevelDef;
                if (remainingPath == null) {
                    return new HashMap<>(topLevelDefMap);
                }
                return getNestedFieldFromDefinition(topLevelDefMap, remainingPath);
            }
        }

        // Then check properties
        return getFieldFromProperties(properties, fieldPath);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getNestedFieldFromDefinition(Map<String, Object> parentDef, String fieldPath) {
        String[] parts = fieldPath.split("\\.", 2);
        String currentField = parts[0];
        String remainingPath = parts.length > 1 ? parts[1] : null;

        Object propsObj = parentDef.get("properties");
        if (!(propsObj instanceof Map)) {
            return Map.of();
        }

        Map<String, Object> props = (Map<String, Object>) propsObj;
        Object fieldDef = props.get(currentField);

        if (!(fieldDef instanceof Map)) {
            return Map.of();
        }

        Map<String, Object> fieldDefMap = (Map<String, Object>) fieldDef;

        if (remainingPath == null) {
            if (fieldDefMap.containsKey("$ref")) {
                String ref = (String) fieldDefMap.get("$ref");
                Map<String, Object> resolved = new HashMap<>(resolveRef(ref));
                // Inherit metadata from $ref field
                for (String key : fieldDefMap.keySet()) {
                    if (!"$ref".equals(key) && !resolved.containsKey(key)) {
                        resolved.put(key, fieldDefMap.get(key));
                    }
                }
                return resolved;
            }
            return new HashMap<>(fieldDefMap);
        }

        if (fieldDefMap.containsKey("$ref")) {
            String ref = (String) fieldDefMap.get("$ref");
            Map<String, Object> resolvedDef = resolveRef(ref);
            if (resolvedDef instanceof Map) {
                return getNestedFieldFromDefinition(resolvedDef, remainingPath);
            }
        }

        if (fieldDefMap.containsKey("properties")) {
            return getNestedFieldFromDefinition(fieldDefMap, remainingPath);
        }

        return Map.of();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getFieldFromProperties(Map<String, Object> props, String fieldPath) {
        if (props == null || fieldPath == null) {
            return Map.of();
        }

        String[] parts = fieldPath.split("\\.", 2);
        String currentField = parts[0];
        String remainingPath = parts.length > 1 ? parts[1] : null;

        Object fieldDef = props.get(currentField);
        if (!(fieldDef instanceof Map)) {
            return Map.of();
        }

        Map<String, Object> fieldDefMap = (Map<String, Object>) fieldDef;

        if (remainingPath == null) {
            // Resolve $ref if present
            if (fieldDefMap.containsKey("$ref")) {
                String ref = (String) fieldDefMap.get("$ref");
                Map<String, Object> resolved = new HashMap<>(resolveRef(ref));
                // Inherit metadata from $ref field
                for (String key : fieldDefMap.keySet()) {
                    if (!"$ref".equals(key) && !resolved.containsKey(key)) {
                        resolved.put(key, fieldDefMap.get(key));
                    }
                }
                return resolved;
            }
            return fieldDefMap;
        }

        if (fieldDefMap.containsKey("$ref")) {
            String ref = (String) fieldDefMap.get("$ref");
            Map<String, Object> resolvedSchema = resolveRef(ref);
            Object nestedProps = resolvedSchema.get("properties");
            if (nestedProps instanceof Map) {
                return getFieldFromProperties((Map<String, Object>) nestedProps, remainingPath);
            }
        }

        Object nestedProps = fieldDefMap.get("properties");
        if (nestedProps instanceof Map) {
            return getFieldFromProperties((Map<String, Object>) nestedProps, remainingPath);
        }

        return Map.of();
    }

    // ========== Field Conditions ==========

    public List<FieldCondition> getFieldConditions() {
        List<FieldCondition> conditions = new ArrayList<>();
        extractConditionsFromDefinitions(definitions, conditions);
        return conditions;
    }

    @SuppressWarnings("unchecked")
    private void extractConditionsFromDefinitions(Map<String, Object> defs, List<FieldCondition> conditions) {
        for (Map.Entry<String, Object> entry : defs.entrySet()) {
            String definitionName = entry.getKey();
            Object definitionValue = entry.getValue();

            if (definitionValue instanceof Map) {
                Map<String, Object> definition = (Map<String, Object>) definitionValue;
                extractConditionsFromDefinition(definition, definitionName, conditions);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void extractConditionsFromDefinition(Map<String, Object> definition, String basePath,
            List<FieldCondition> conditions) {
        // Look for if-then-else patterns
        if (definition.containsKey("if") && (definition.containsKey("then") || definition.containsKey("else"))) {
            FieldCondition condition = extractIfThenElseCondition(definition, basePath);
            if (condition != null) {
                conditions.add(condition);
            }
        }

        // Recursively process nested properties
        if (definition.containsKey("properties")) {
            Map<String, Object> props = (Map<String, Object>) definition.get("properties");
            for (Map.Entry<String, Object> prop : props.entrySet()) {
                String propName = prop.getKey();
                Object propValue = prop.getValue();

                if (propValue instanceof Map) {
                    String nestedBasePath = basePath + "." + propName;
                    extractConditionsFromDefinition((Map<String, Object>) propValue, nestedBasePath, conditions);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private FieldCondition extractIfThenElseCondition(Map<String, Object> definition, String basePath) {
        try {
            Map<String, Object> ifClause = (Map<String, Object>) definition.get("if");
            Map<String, Object> thenClause = (Map<String, Object>) definition.get("then");

            String conditionPath = null;
            Object conditionValue = null;

            if (ifClause.containsKey("properties")) {
                Map<String, Object> ifProperties = (Map<String, Object>) ifClause.get("properties");
                for (Map.Entry<String, Object> prop : ifProperties.entrySet()) {
                    conditionPath = basePath + "." + prop.getKey();
                    Map<String, Object> propDef = (Map<String, Object>) prop.getValue();

                    if (propDef.containsKey("const")) {
                        conditionValue = propDef.get("const");
                        break;
                    }
                }
            }

            if (conditionPath == null) {
                return null;
            }

            List<String> thenRequired = extractRequiredFieldsFromClause(thenClause, basePath);

            return FieldCondition.builder()
                .ifConditionPath(conditionPath)
                .ifConditionValue(conditionValue)
                .conditionOperator("const")
                .thenRequiredFields(thenRequired)
                .elseExcludedFields(thenRequired)
                .basePath(basePath)
                .build();

        }
        catch (Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> extractRequiredFieldsFromClause(Map<String, Object> clause, String basePath) {
        List<String> requiredFields = new ArrayList<>();

        if (clause == null) {
            return requiredFields;
        }

        if (clause.containsKey("required")) {
            Object requiredObj = clause.get("required");
            if (requiredObj instanceof List) {
                for (String field : (List<String>) requiredObj) {
                    requiredFields.add(basePath + "." + field);
                }
            }
        }

        return requiredFields;
    }

    // ========== Alias Methods for Backward Compatibility ==========

    /**
     * Alias for getVersion() - for backward compatibility
     */
    public String getSchemaVersion() {
        return version;
    }

    /**
     * Alias for getRequiredFieldPaths() - for backward compatibility
     */
    public List<String> getAllRequiredFieldPaths() {
        return requiredFieldPaths;
    }

    /**
     * Alias for getFieldDefinition() - for backward compatibility
     */
    public Map<String, Object> getCompleteFieldDefinition(String fieldPath) {
        return getFieldDefinition(fieldPath);
    }

    /**
     * Alias for isFieldRequired() - for backward compatibility
     */
    public boolean isFieldRequiredInJsonSchema(String fieldPath) {
        return isFieldRequired(fieldPath);
    }

    /**
     * Alias for resolveRef() - for backward compatibility Resolves a JSON reference like
     * "#/definitions/Name" or "XXX.json#/definitions/Name"
     */
    public Map<String, Object> resolveJsonSchemaRef(String ref) {
        // Handle external file references by extracting just the definition name
        if (ref != null && ref.contains("#/definitions/")) {
            String defName = ref.substring(ref.indexOf("#/definitions/") + "#/definitions/".length());
            if (definitions.containsKey(defName)) {
                @SuppressWarnings("unchecked")
                Map<String, Object> result = (Map<String, Object>) definitions.get(defName);
                return result != null ? result : Map.of();
            }
        }
        return resolveRef(ref);
    }

    // ========== Utility Methods ==========

    public JsonNode toJsonNode() {
        return OBJECT_MAPPER.valueToTree(jsonSchema);
    }

    /**
     * Get the flattened schema for LLM structured output. Returns the pre-computed
     * flattened schema if available, otherwise returns the original jsonSchema. The
     * flattened schema has allOf structures resolved, making it more compatible with
     * OpenAI structured output and other LLM APIs that don't fully support allOf.
     * @return Flattened schema map optimized for LLM consumption
     */
    public Map<String, Object> getFlattenedSchemaForLlm() {
        return flattenedSchema != null ? flattenedSchema : jsonSchema;
    }

    /**
     * Get the flattened schema as a JsonNode for LLM structured output.
     * @return JsonNode of the flattened schema
     */
    public JsonNode toFlattenedJsonNode() {
        return OBJECT_MAPPER.valueToTree(getFlattenedSchemaForLlm());
    }

    /**
     * Check if a pre-computed flattened schema is available.
     * @return true if flattenedSchema was provided at construction time
     */
    public boolean hasFlattenedSchema() {
        return flattenedSchema != null;
    }

    public Object getDummyDataForField(String fieldPath) {
        return getNestedValue(dummyData, fieldPath);
    }

    @SuppressWarnings("unchecked")
    private Object getNestedValue(Map<String, Object> map, String path) {
        if (map == null || path == null) {
            return null;
        }

        String[] parts = path.split("\\.");
        Object current = map;

        for (String part : parts) {
            if (current instanceof Map) {
                current = ((Map<String, Object>) current).get(part);
            }
            else {
                return null;
            }
        }

        return current;
    }

    // ========== Definition Source Methods ==========

    /**
     * Get all definition names that originated from a specific source schema file.
     * @param sourceSchemaName The source schema file name (e.g., "Base", "Contact")
     * @return Set of definition names from that source, or empty set if none found
     */
    public Set<String> getDefinitionsFromSource(String sourceSchemaName) {
        if (sourceSchemaName == null || sourceToDefinitionsMap.isEmpty()) {
            return Set.of();
        }
        Set<String> definitions = sourceToDefinitionsMap.get(sourceSchemaName);
        return definitions != null ? Collections.unmodifiableSet(definitions) : Set.of();
    }

    /**
     * Deep copy the source to definitions map to ensure immutability.
     */
    private static Map<String, Set<String>> deepCopySourceMap(Map<String, Set<String>> original) {
        Map<String, Set<String>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Set<String>> entry : original.entrySet()) {
            copy.put(entry.getKey(), new LinkedHashSet<>(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }

    /**
     * Get the source schema file names for a definition. A definition may exist in
     * multiple source files (e.g., AddressInformation in both Address and
     * NaturalisationAddress).
     * @param definitionName The definition name (e.g., "PersonalDetails")
     * @return Set of source schema file names containing this definition, or empty set if
     * not found
     */
    public Set<String> getSourcesForDefinition(String definitionName) {
        if (definitionName == null) {
            return Set.of();
        }
        Set<String> sources = new LinkedHashSet<>();
        for (Map.Entry<String, Set<String>> entry : sourceToDefinitionsMap.entrySet()) {
            if (entry.getValue().contains(definitionName)) {
                sources.add(entry.getKey());
            }
        }
        return sources;
    }

    /**
     * Check if a definition exists and came from a specific source.
     * @param definitionName The definition name
     * @param sourceSchemaName The source schema file name
     * @return true if the definition exists and came from the specified source
     */
    public boolean isDefinitionFromSource(String definitionName, String sourceSchemaName) {
        if (definitionName == null || sourceSchemaName == null) {
            return false;
        }
        Set<String> definitions = sourceToDefinitionsMap.get(sourceSchemaName);
        return definitions != null && definitions.contains(definitionName);
    }

}
