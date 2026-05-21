package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolve DocumentType -> (definitionName, mount paths) using x-docTypes in schema
 * definitions.
 */
@Slf4j
public final class SchemaDocTypeResolver {

    private SchemaDocTypeResolver() {
    }

    @Data
    @AllArgsConstructor
    public static class Match {

        private String definitionName; // e.g., "Passport"

        private String mountPath; // e.g., "identityDocuments.passport"

    }

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private static final Pattern NOW_PLUS_DAYS_EXPRESSION = Pattern.compile("^(now|today)\\s*\\+\\s*(\\d+)d$",
            Pattern.CASE_INSENSITIVE);

    private record DocContext(JsonNode root, String id) {
    }

    private record ResolvedRef(DocContext context, JsonNode node) {
    }

    private static final Map<String, JsonNode> externalSchemaCache = new ConcurrentHashMap<>();

    /**
     * Resolve external $ref paths to internal format. Converts paths like
     * "../../molecules/Base.json#/definitions/Foo" to "#/definitions/Foo" for use with
     * rootSchema.at().
     *
     * Also handles file-only references like "VisaType.json" by extracting the definition
     * name from the filename.
     * @param ref The original $ref value
     * @return Internal ref format (starting with #/) or null if cannot resolve
     */
    private static String resolveToInternalRef(String ref) {
        if (ref == null || ref.isBlank()) {
            return null;
        }

        // Already internal reference
        if (ref.startsWith("#/")) {
            return ref;
        }

        // External reference with #/definitions/ fragment
        // e.g., "../../molecules/Base.json#/definitions/IdentityDocuments"
        if (ref.contains("#/definitions/")) {
            String defName = ref.substring(ref.indexOf("#/definitions/") + "#/definitions/".length());
            return "#/definitions/" + defName;
        }

        // File-only reference without fragment
        // e.g., "VisaType.json" -> extract definition name from filename
        // Convention: Xxx.json -> definition name is "Xxx"
        if (ref.endsWith(".json") && !ref.contains("#")) {
            String defName = extractDefinitionNameFromFilename(ref);
            if (defName != null) {
                return "#/definitions/" + defName;
            }
        }

        // Cannot resolve
        return null;
    }

    /**
     * Extract definition name from schema filename. Convention: Xxx.json -> Xxx e.g.,
     * "VisaType.json" -> "VisaType" "../common/Common.json" -> "Common"
     * @param filename The schema filename (may include path)
     * @return The extracted definition name, or null if cannot extract
     */
    private static String extractDefinitionNameFromFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }

        // Get just the filename without path
        String name = filename;
        int lastSlash = Math.max(filename.lastIndexOf('/'), filename.lastIndexOf('\\'));
        if (lastSlash >= 0) {
            name = filename.substring(lastSlash + 1);
        }

        // Remove .json extension
        if (name.endsWith(".json")) {
            name = name.substring(0, name.length() - 5);
        }

        // Use filename as definition name (capitalize first letter if needed)
        if (!name.isEmpty()) {
            return Character.toUpperCase(name.charAt(0)) + name.substring(1);
        }

        return null;
    }

    /**
     * Find the first matching definition/mount path pair for the provided document type.
     */
    public static Optional<Match> findFirstMatch(JsonNode rootSchema, String docType) {
        return findMatches(rootSchema, docType).stream().findFirst();
    }

    /**
     * Build a combined template from the entire rootSchema by automatically collecting
     * all top-level properties.
     *
     * This method generates a complete template structure including all fields defined in
     * the schema's properties section.
     * @param rootSchema The complete JSON schema
     * @return A map representing the combined template structure, or empty map if schema
     * is invalid
     */
    public static java.util.Map<String, Object> buildCombinedTemplate(JsonNode rootSchema) {
        if (rootSchema == null || !rootSchema.isObject()) {
            return Collections.emptyMap();
        }

        JsonNode properties = rootSchema.get("properties");
        if (properties == null || !properties.isObject()) {
            return Collections.emptyMap();
        }

        // Collect all top-level property names as mount paths
        List<String> allMountPaths = new ArrayList<>();
        Iterator<String> fieldNames = properties.fieldNames();
        while (fieldNames.hasNext()) {
            allMountPaths.add(fieldNames.next());
        }

        // Delegate to the existing method with all paths
        return buildCombinedTemplate(rootSchema, allMountPaths);
    }

    /**
     * Build a combined template that preserves $ref references from the entire rootSchema
     * by automatically collecting all top-level properties.
     *
     * This method preserves $ref references instead of expanding them, and includes only
     * the definitions that are actually used.
     * @param rootSchema The complete JSON schema
     * @return A map with preserved $ref and only used definitions, or empty map if schema
     * is invalid
     */
    public static java.util.Map<String, Object> buildCombinedTemplateWithRefs(JsonNode rootSchema) {
        return buildCombinedTemplateWithRefs(rootSchema, false);
    }

    /**
     * Build a combined template from entire rootSchema with optional allOf flattening.
     * Automatically collects all top-level properties.
     * @param rootSchema The complete JSON schema
     * @param flattenAllOf If true, flatten allOf structures by merging inherited
     * properties
     * @return A map with preserved $ref and only used definitions, or empty map if schema
     * is invalid
     */
    public static java.util.Map<String, Object> buildCombinedTemplateWithRefs(JsonNode rootSchema,
            boolean flattenAllOf) {
        if (rootSchema == null || !rootSchema.isObject()) {
            return Collections.emptyMap();
        }

        JsonNode properties = rootSchema.get("properties");
        if (properties == null || !properties.isObject()) {
            return Collections.emptyMap();
        }

        // Collect all top-level property names as mount paths
        List<String> allMountPaths = new ArrayList<>();
        Iterator<String> fieldNames = properties.fieldNames();
        while (fieldNames.hasNext()) {
            allMountPaths.add(fieldNames.next());
        }

        // Delegate to the existing method with all paths
        return buildCombinedTemplateWithRefs(rootSchema, allMountPaths, Set.of("default"), flattenAllOf);
    }

    /**
     * Build a combined template that preserves $ref references instead of expanding them.
     * This creates a much more compact schema by only including used definitions.
     * @param rootSchema The complete JSON schema
     * @param mountPaths List of dot-notation paths to include in the template
     * @return A map with preserved $ref and only used definitions, with 'default' field
     * removed
     */
    public static java.util.Map<String, Object> buildCombinedTemplateWithRefs(JsonNode rootSchema,
            List<String> mountPaths) {
        return buildCombinedTemplateWithRefs(rootSchema, mountPaths, Set.of("default"));
    }

    /**
     * Build a combined template that preserves $ref references instead of expanding them.
     * This creates a much more compact schema by only including used definitions.
     * @param rootSchema The complete JSON schema
     * @param mountPaths List of dot-notation paths to include in the template
     * @param excludeFields Set of field names to exclude from the schema
     * @return A map with preserved $ref and only used definitions, with specified fields
     * removed
     */
    public static java.util.Map<String, Object> buildCombinedTemplateWithRefs(JsonNode rootSchema,
            List<String> mountPaths, Set<String> excludeFields) {
        return buildCombinedTemplateWithRefs(rootSchema, mountPaths, excludeFields, false);
    }

    /**
     * Build a combined template with optional flattening of allOf structures. When
     * flattenAllOf is true, definitions using allOf to inherit from other definitions
     * will have all inherited properties merged directly into their properties section,
     * making the schema easier for LLMs to understand.
     * @param rootSchema The complete JSON schema
     * @param mountPaths List of dot-notation paths to include in the template
     * @param excludeFields Set of field names to exclude from the schema
     * @param flattenAllOf If true, flatten allOf structures by merging inherited
     * properties
     * @return A map with preserved $ref and only used definitions, with specified fields
     * removed
     */
    public static java.util.Map<String, Object> buildCombinedTemplateWithRefs(JsonNode rootSchema,
            List<String> mountPaths, Set<String> excludeFields, boolean flattenAllOf) {
        if (rootSchema == null || mountPaths == null || mountPaths.isEmpty()) {
            return Collections.emptyMap();
        }

        Set<String> fieldsToExclude = excludeFields != null ? excludeFields : Collections.emptySet();
        ObjectNode result = OBJECT_MAPPER.createObjectNode();
        Set<String> usedRefs = new LinkedHashSet<>();

        // Build the structure with preserved $ref
        for (String mountPath : mountPaths) {
            if (mountPath == null || mountPath.isBlank()) {
                continue;
            }
            ObjectNode fragment = extractSchemaFragment(rootSchema, mountPath, usedRefs, fieldsToExclude);
            if (fragment == null || fragment.isEmpty()) {
                continue;
            }
            mergeFragment(result, mountPath, fragment);
        }

        if (result.isEmpty()) {
            return Collections.emptyMap();
        }

        // Add definitions section with only used definitions
        if (!usedRefs.isEmpty()) {
            JsonNode definitions = rootSchema.get("definitions");
            if (definitions != null && definitions.isObject()) {
                ObjectNode usedDefinitions = OBJECT_MAPPER.createObjectNode();
                collectUsedDefinitions(rootSchema, usedRefs, usedDefinitions, fieldsToExclude, flattenAllOf);
                if (!usedDefinitions.isEmpty()) {
                    result.set("definitions", usedDefinitions);
                }
            }
        }

        Map<String, Object> combined = OBJECT_MAPPER.convertValue(result, java.util.Map.class);
        return StructuredOutputSchemaAdapter.compressSchema(combined);
    }

    /**
     * Extract schema fragment at given path while preserving $ref references. Collects
     * all $ref usage into the usedRefs set.
     */
    private static ObjectNode extractSchemaFragment(JsonNode rootSchema, String path, Set<String> usedRefs,
            Set<String> excludeFields) {
        if (rootSchema == null || path == null || path.isBlank()) {
            return null;
        }

        String[] tokens = path.split("\\.");
        JsonNode current = rootSchema.get("properties");
        if (current == null) {
            return null;
        }

        // Navigate to the target property
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];

            if (token.contains("[")) {
                // Handle array notation
                String fieldName = token.substring(0, token.indexOf('['));
                current = current.get(fieldName);
                if (current != null && current.has("items")) {
                    current = current.get("items");
                }
            }
            else {
                current = current.get(token);
            }

            if (current == null) {
                return null;
            }

            // Check if we need to navigate deeper (not the last token)
            boolean isLastToken = (i == tokens.length - 1);
            if (isLastToken) {
                // At the last token - preserve whatever is here, including $ref
                break;
            }

            // For non-last tokens, resolve $ref to continue navigation
            if (current.has("$ref")) {
                String ref = current.get("$ref").asText();
                if (ref.startsWith("#/")) {
                    JsonNode resolved = rootSchema.at(ref.substring(1));
                    if (resolved != null && !resolved.isMissingNode()) {
                        current = resolved;
                    }
                }
            }

            // Navigate into properties for next level
            if (current.has("properties")) {
                current = current.get("properties");
            }
        }

        // Extract the schema node while preserving $ref
        ObjectNode fragment = OBJECT_MAPPER.createObjectNode();
        log.trace("extractSchemaFragment: path={}, current node has $ref={}", path, current.has("$ref"));
        if (current.has("$ref")) {
            log.trace("extractSchemaFragment: $ref value={}", current.get("$ref").asText());
        }
        copySchemaNode(current, fragment, usedRefs, excludeFields);
        log.trace("extractSchemaFragment: fragment after copy has $ref={}", fragment.has("$ref"));
        return fragment;
    }

    /**
     * Copy schema node while preserving $ref and collecting references. Filters out
     * specified fields from all copied nodes.
     */
    private static void copySchemaNode(JsonNode source, ObjectNode target, Set<String> usedRefs,
            Set<String> excludeFields) {
        if (source == null || !source.isObject()) {
            return;
        }

        // Check if this node itself is a $ref pointer
        if (source.has("$ref")) {
            String ref = source.get("$ref").asText();
            if (ref.startsWith("#/definitions/")) {
                String defName = ref.substring("#/definitions/".length());
                usedRefs.add(defName);
            }
            // Copy the $ref and any other properties at this level
            target.put("$ref", ref);

            // If there are other properties besides $ref (like in allOf scenarios), copy
            // them too
            Iterator<Map.Entry<String, JsonNode>> fields = source.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String key = entry.getKey();
                // Skip $ref and excluded fields
                if (!"$ref".equals(key) && !excludeFields.contains(key)) {
                    JsonNode value = entry.getValue();
                    if (value.isObject()) {
                        ObjectNode nested = OBJECT_MAPPER.createObjectNode();
                        copySchemaNode(value, nested, usedRefs, excludeFields);
                        target.set(key, nested);
                    }
                    else if (value.isArray()) {
                        ArrayNode array = OBJECT_MAPPER.createArrayNode();
                        for (JsonNode item : value) {
                            if (item.isObject()) {
                                ObjectNode arrayItem = OBJECT_MAPPER.createObjectNode();
                                copySchemaNode(item, arrayItem, usedRefs, excludeFields);
                                array.add(arrayItem);
                            }
                            else {
                                array.add(item.deepCopy());
                            }
                        }
                        target.set(key, array);
                    }
                    else {
                        target.set(key, value.deepCopy());
                    }
                }
            }
            return;
        }

        // Regular node without $ref - copy all fields except excluded ones
        Iterator<Map.Entry<String, JsonNode>> fields = source.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String key = entry.getKey();
            JsonNode value = entry.getValue();

            // Skip excluded fields
            if (excludeFields.contains(key)) {
                continue;
            }

            // Special handling for "properties" node - filter out computed fields
            if ("properties".equals(key) && value.isObject()) {
                ObjectNode filteredProperties = OBJECT_MAPPER.createObjectNode();
                Iterator<Map.Entry<String, JsonNode>> propFields = value.fields();
                while (propFields.hasNext()) {
                    Map.Entry<String, JsonNode> propEntry = propFields.next();
                    String propName = propEntry.getKey();
                    JsonNode propSchema = propEntry.getValue();

                    // Skip fields with x-computed (post-OCR calculated fields)
                    if (shouldExcludeComputedField(propSchema)) {
                        log.debug("Excluding computed field '{}' from LLM template", propName);
                        continue;
                    }

                    // Copy the property schema
                    ObjectNode propCopy = OBJECT_MAPPER.createObjectNode();
                    copySchemaNode(propSchema, propCopy, usedRefs, excludeFields);
                    filteredProperties.set(propName, propCopy);
                }
                if (!filteredProperties.isEmpty()) {
                    target.set(key, filteredProperties);
                }
            }
            else if (value.isObject()) {
                ObjectNode nested = OBJECT_MAPPER.createObjectNode();
                copySchemaNode(value, nested, usedRefs, excludeFields);
                target.set(key, nested);
            }
            else if (value.isArray()) {
                ArrayNode array = OBJECT_MAPPER.createArrayNode();
                for (JsonNode item : value) {
                    if (item.isObject()) {
                        ObjectNode arrayItem = OBJECT_MAPPER.createObjectNode();
                        copySchemaNode(item, arrayItem, usedRefs, excludeFields);
                        array.add(arrayItem);
                    }
                    else {
                        array.add(item.deepCopy());
                    }
                }
                target.set(key, array);
            }
            else {
                target.set(key, value.deepCopy());
            }
        }
    }

    /**
     * Check if a field schema should be excluded from LLM templates due to being a
     * computed field.
     *
     * <p>
     * UPDATED: Now returns false for all fields, allowing LLM to extract x-computed
     * fields. This enables extraction of fields like "howLongLived" where users may
     * directly provide values (e.g., "I've lived here for 2 years") instead of relying on
     * post-OCR calculation.
     *
     * <p>
     * Post-OCR calculation via SchemaExpressionEvaluator will still run as a fallback for
     * fields that weren't extracted by the LLM.
     * @param fieldSchema the field schema to check
     * @return false - all fields including x-computed are now included in LLM templates
     */
    private static boolean shouldExcludeComputedField(JsonNode fieldSchema) {
        // No longer exclude x-computed fields - allow LLM to extract them
        // Post-OCR calculation will serve as fallback for missing values
        return false;
    }

    /**
     * Collect all used definitions recursively, including nested references. Resolves
     * chained internal references (definitions that point to other definitions). Filters
     * out specified fields from all copied definitions.
     */
    private static void collectUsedDefinitions(JsonNode rootSchema, Set<String> usedRefs, ObjectNode targetDefinitions,
            Set<String> excludeFields) {
        collectUsedDefinitions(rootSchema, usedRefs, targetDefinitions, excludeFields, false);
    }

    /**
     * Collect all used definitions recursively, with optional flattening of allOf
     * structures. When flattenAllOf is true, definitions using allOf inheritance will
     * have all inherited properties merged directly into their properties section.
     */
    private static void collectUsedDefinitions(JsonNode rootSchema, Set<String> usedRefs, ObjectNode targetDefinitions,
            Set<String> excludeFields, boolean flattenAllOf) {
        JsonNode definitions = rootSchema.get("definitions");
        if (definitions == null || !definitions.isObject()) {
            return;
        }

        Set<String> processedRefs = new HashSet<>();
        Queue<String> refsToProcess = new LinkedList<>(usedRefs);

        while (!refsToProcess.isEmpty()) {
            String refName = refsToProcess.poll();
            if (processedRefs.contains(refName)) {
                continue;
            }
            processedRefs.add(refName);

            JsonNode defNode = definitions.get(refName);
            if (defNode != null) {
                // Check if this definition is just a $ref pointer to another definition
                if (defNode.isObject() && defNode.has("$ref") && defNode.size() == 1) {
                    String chainedRef = defNode.get("$ref").asText();
                    // If it's an internal reference, resolve it and continue
                    if (chainedRef.startsWith("#/definitions/")) {
                        String chainedDefName = chainedRef.substring("#/definitions/".length());
                        JsonNode resolvedDef = definitions.get(chainedDefName);
                        if (resolvedDef != null && !resolvedDef.isMissingNode()) {
                            // Copy the resolved definition, filtering out excluded fields
                            JsonNode processedDef = flattenAllOf
                                    ? flattenDefinition(rootSchema, resolvedDef, excludeFields)
                                    : removeFields(resolvedDef, excludeFields);
                            targetDefinitions.set(refName, processedDef);
                            // Also ensure the chained definition is processed
                            if (!processedRefs.contains(chainedDefName) && !flattenAllOf) {
                                refsToProcess.add(chainedDefName);
                            }
                            // Continue to process nested refs in the resolved definition
                            defNode = resolvedDef;
                        }
                        else {
                            // Can't resolve, copy as-is but filter excluded fields
                            targetDefinitions.set(refName, removeFields(defNode, excludeFields));
                        }
                    }
                    else {
                        // External reference or other, copy as-is but filter excluded
                        // fields
                        targetDefinitions.set(refName, removeFields(defNode, excludeFields));
                    }
                }
                else {
                    // Regular definition, copy it and filter excluded fields
                    // If flattenAllOf is true, flatten allOf structures
                    JsonNode processedDef = flattenAllOf ? flattenDefinition(rootSchema, defNode, excludeFields)
                            : removeFields(defNode, excludeFields);
                    targetDefinitions.set(refName, processedDef);
                }

                // Find nested $ref in this definition (if it's an object)
                // CRITICAL: When flattening, we must collect refs from the PROCESSED
                // (flattened) definition,
                // not the original defNode, because flattening merges allOf properties
                // which may contain $refs
                JsonNode definitionToScan = flattenAllOf ? targetDefinitions.get(refName) // Use
                                                                                          // the
                                                                                          // flattened
                                                                                          // definition
                                                                                          // we
                                                                                          // just
                                                                                          // added
                        : defNode; // Use original definition if not flattening

                if (definitionToScan != null && definitionToScan.isObject()) {
                    Set<String> nestedRefs = new HashSet<>();
                    // When flattening, collect all refs (allOf refs are now merged into
                    // properties)
                    // When not flattening, also collect all refs normally
                    collectReferencesInNode(definitionToScan, nestedRefs);

                    // Add nested refs to processing queue
                    for (String nestedRef : nestedRefs) {
                        if (nestedRef.startsWith("#/definitions/")) {
                            String nestedDefName = nestedRef.substring("#/definitions/".length());
                            if (!processedRefs.contains(nestedDefName)) {
                                refsToProcess.add(nestedDefName);
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Flatten a definition by merging allOf inherited properties into the properties
     * section. This makes the schema easier for LLMs to understand by eliminating nested
     * $ref structures.
     */
    private static JsonNode flattenDefinition(JsonNode rootSchema, JsonNode defNode, Set<String> excludeFields) {
        if (defNode == null || !defNode.isObject()) {
            return defNode;
        }

        JsonNode allOf = defNode.get("allOf");
        if (allOf == null || !allOf.isArray()) {
            // No definition-level allOf, but may have property-level allOf
            // Process properties to flatten any property-level allOf
            return flattenPropertiesOnly(rootSchema, defNode, excludeFields);
        }

        ObjectNode result = OBJECT_MAPPER.createObjectNode();
        ObjectNode mergedProperties = OBJECT_MAPPER.createObjectNode();
        Set<String> mergedRequired = new LinkedHashSet<>();

        // First, collect all properties and required fields from allOf elements
        for (JsonNode item : allOf) {
            if (item.has("$ref")) {
                String ref = item.get("$ref").asText();
                if (ref.startsWith("#/definitions/")) {
                    String refDefName = ref.substring("#/definitions/".length());
                    JsonNode refDef = rootSchema.path("definitions").path(refDefName);
                    if (refDef != null && !refDef.isMissingNode()) {
                        // Recursively flatten the referenced definition
                        JsonNode flattenedRef = flattenDefinition(rootSchema, refDef, excludeFields);
                        // Pass rootSchema for property-level allOf resolution
                        mergeDefinitionInto(rootSchema, flattenedRef, mergedProperties, mergedRequired, excludeFields);

                        // CRITICAL: For simple type definitions (type but no properties),
                        // copy the type and other base attributes to result
                        if (flattenedRef.has("type") && !flattenedRef.has("properties")) {
                            Iterator<Map.Entry<String, JsonNode>> refFields = flattenedRef.fields();
                            while (refFields.hasNext()) {
                                Map.Entry<String, JsonNode> refEntry = refFields.next();
                                String refKey = refEntry.getKey();
                                if (!excludeFields.contains(refKey)) {
                                    // Later allOf items can override, so use set not
                                    // putIfAbsent
                                    result.set(refKey, refEntry.getValue().deepCopy());
                                }
                            }
                        }
                    }
                }
            }
            else {
                // Direct properties in allOf element - pass rootSchema for property-level
                // allOf
                mergeDefinitionInto(rootSchema, item, mergedProperties, mergedRequired, excludeFields);

                // CRITICAL: Also copy non-property fields from allOf items (like
                // description, enum)
                // These override earlier values (later allOf items take precedence)
                Iterator<Map.Entry<String, JsonNode>> itemFields = item.fields();
                while (itemFields.hasNext()) {
                    Map.Entry<String, JsonNode> itemEntry = itemFields.next();
                    String itemKey = itemEntry.getKey();
                    // Skip structural keys and excluded fields
                    if (!"properties".equals(itemKey) && !"required".equals(itemKey) && !"allOf".equals(itemKey)
                            && !excludeFields.contains(itemKey)) {
                        result.set(itemKey, itemEntry.getValue().deepCopy());
                    }
                }
            }
        }

        // Copy non-allOf fields from original definition
        Iterator<Map.Entry<String, JsonNode>> fields = defNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String key = entry.getKey();
            if ("allOf".equals(key) || excludeFields.contains(key)) {
                continue;
            }
            if ("properties".equals(key)) {
                // Merge with already collected properties, flattening property-level
                // allOf
                JsonNode props = entry.getValue();
                if (props.isObject()) {
                    Iterator<Map.Entry<String, JsonNode>> propFields = props.fields();
                    while (propFields.hasNext()) {
                        Map.Entry<String, JsonNode> propEntry = propFields.next();
                        String propName = propEntry.getKey();
                        JsonNode propValue = propEntry.getValue();

                        // Skip computed fields
                        if (shouldExcludeComputedField(propValue)) {
                            log.debug("Excluding computed field '{}' from flattened properties", propName);
                            continue;
                        }

                        JsonNode flattenedProp = flattenPropertyAllOf(rootSchema, propValue, excludeFields);
                        mergedProperties.set(propName, flattenedProp);
                    }
                }
            }
            else if ("required".equals(key)) {
                // Merge with already collected required fields
                JsonNode req = entry.getValue();
                if (req.isArray()) {
                    for (JsonNode r : req) {
                        mergedRequired.add(r.asText());
                    }
                }
            }
            else {
                result.set(key, removeFields(entry.getValue(), excludeFields));
            }
        }

        // Set merged properties and required
        if (!mergedProperties.isEmpty()) {
            result.set("properties", mergedProperties);
        }
        if (!mergedRequired.isEmpty()) {
            ArrayNode reqArray = OBJECT_MAPPER.createArrayNode();
            for (String r : mergedRequired) {
                reqArray.add(r);
            }
            result.set("required", reqArray);
        }

        return result;
    }

    /**
     * Flatten only property-level allOf structures in a definition that doesn't have
     * definition-level allOf.
     */
    private static JsonNode flattenPropertiesOnly(JsonNode rootSchema, JsonNode defNode, Set<String> excludeFields) {
        if (defNode == null || !defNode.isObject()) {
            return defNode;
        }

        JsonNode props = defNode.get("properties");
        if (props == null || !props.isObject()) {
            // No properties to flatten
            return removeFields(defNode, excludeFields);
        }

        // Check if any property has allOf
        boolean hasPropertyAllOf = false;
        Iterator<JsonNode> propValues = props.elements();
        while (propValues.hasNext()) {
            JsonNode prop = propValues.next();
            if (prop.has("allOf")) {
                hasPropertyAllOf = true;
                break;
            }
        }

        if (!hasPropertyAllOf) {
            // No property-level allOf, just remove excluded fields
            return removeFields(defNode, excludeFields);
        }

        // Flatten property-level allOf
        ObjectNode result = OBJECT_MAPPER.createObjectNode();
        ObjectNode flattenedProps = OBJECT_MAPPER.createObjectNode();

        Iterator<Map.Entry<String, JsonNode>> propFields = props.fields();
        while (propFields.hasNext()) {
            Map.Entry<String, JsonNode> entry = propFields.next();
            String propName = entry.getKey();
            JsonNode propValue = entry.getValue();

            // Skip computed fields
            if (shouldExcludeComputedField(propValue)) {
                log.debug("Excluding computed field '{}' from flattened properties", propName);
                continue;
            }

            JsonNode flattenedProp = flattenPropertyAllOf(rootSchema, propValue, excludeFields);
            flattenedProps.set(propName, flattenedProp);
        }

        // Copy all other fields
        Iterator<Map.Entry<String, JsonNode>> fields = defNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String key = entry.getKey();
            if (excludeFields.contains(key)) {
                continue;
            }
            if ("properties".equals(key)) {
                result.set("properties", flattenedProps);
            }
            else {
                result.set(key, removeFields(entry.getValue(), excludeFields));
            }
        }

        return result;
    }

    /**
     * Merge properties and required fields from a definition into target collections.
     * Also flattens property-level allOf structures (e.g., combining $ref with
     * description overrides).
     */
    private static void mergeDefinitionInto(JsonNode source, ObjectNode targetProperties, Set<String> targetRequired,
            Set<String> excludeFields) {
        mergeDefinitionInto(null, source, targetProperties, targetRequired, excludeFields);
    }

    /**
     * Merge properties and required fields from a definition into target collections.
     * Also flattens property-level allOf structures (e.g., combining $ref with
     * description overrides).
     * @param rootSchema Root schema for resolving $ref (can be null if no resolution
     * needed)
     */
    private static void mergeDefinitionInto(JsonNode rootSchema, JsonNode source, ObjectNode targetProperties,
            Set<String> targetRequired, Set<String> excludeFields) {
        if (source == null || !source.isObject()) {
            return;
        }

        // Merge properties
        JsonNode props = source.get("properties");
        if (props != null && props.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = props.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String propName = entry.getKey();
                JsonNode propValue = entry.getValue();

                // Skip computed fields (post-OCR calculations)
                if (shouldExcludeComputedField(propValue)) {
                    log.debug("Excluding computed field '{}' from flattened definition", propName);
                    continue;
                }

                // Flatten property-level allOf if present
                // Later allOf elements override earlier ones (e.g., override properties
                // after $ref base)
                JsonNode flattenedProp = flattenPropertyAllOf(rootSchema, propValue, excludeFields);
                targetProperties.set(propName, flattenedProp);
            }
        }

        // Merge required
        JsonNode required = source.get("required");
        if (required != null && required.isArray()) {
            for (JsonNode r : required) {
                targetRequired.add(r.asText());
            }
        }
    }

    /**
     * Flatten a property-level allOf structure. Handles cases like: { "allOf": [ {
     * "$ref": "#/definitions/DateField" }, { "description": "Date you lived there from
     * (DD-MM-YYYY)" } ] }
     *
     * This should become: { "type": "string", "pattern": "...", "description": "Date you
     * lived there from (DD-MM-YYYY)" }
     */
    private static JsonNode flattenPropertyAllOf(JsonNode rootSchema, JsonNode property, Set<String> excludeFields) {
        if (property == null || !property.isObject()) {
            return property;
        }

        JsonNode allOf = property.get("allOf");
        if (allOf == null || !allOf.isArray()) {
            // No allOf, just remove excluded fields
            return removeFields(property, excludeFields);
        }

        // Merge all allOf elements into a single object
        ObjectNode merged = OBJECT_MAPPER.createObjectNode();

        for (JsonNode item : allOf) {
            if (item.has("$ref") && rootSchema != null) {
                // Resolve the $ref and merge its properties
                String ref = item.get("$ref").asText();
                if (ref.startsWith("#/definitions/")) {
                    String defName = ref.substring("#/definitions/".length());
                    JsonNode refDef = rootSchema.path("definitions").path(defName);
                    if (refDef != null && !refDef.isMissingNode() && refDef.isObject()) {
                        // Recursively flatten if the referenced definition also has allOf
                        JsonNode flattenedRef = flattenPropertyAllOf(rootSchema, refDef, excludeFields);
                        mergeJsonObjects(flattenedRef, merged, excludeFields);
                    }
                }
            }
            else {
                // Direct properties - merge them
                mergeJsonObjects(item, merged, excludeFields);
            }
        }

        // Also merge any non-allOf properties from the original
        // Property-level fields (like description) should override those from $ref
        Iterator<Map.Entry<String, JsonNode>> fields = property.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String key = entry.getKey();
            if (!"allOf".equals(key) && !excludeFields.contains(key)) {
                // Property-level description takes precedence over $ref description
                merged.set(key, removeFields(entry.getValue(), excludeFields));
            }
        }

        return merged;
    }

    /**
     * Merge source JSON object into target, excluding specified fields. Later values
     * (from source) override earlier values in target.
     *
     * Special handling for "properties": when both source and target have "properties",
     * the individual properties are merged rather than replacing the entire object. This
     * allows allOf structures like: { "allOf": [ { "$ref": "#/definitions/ParentDetail"
     * }, { "type": "object", "properties": { "relationship": { "default": "Father" } } }
     * ] } to correctly merge the referenced definition's properties with the override
     * properties.
     */
    private static void mergeJsonObjects(JsonNode source, ObjectNode target, Set<String> excludeFields) {
        if (source == null || !source.isObject()) {
            return;
        }

        Iterator<Map.Entry<String, JsonNode>> fields = source.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String key = entry.getKey();
            if (!excludeFields.contains(key)) {
                JsonNode sourceValue = entry.getValue();

                // Special handling for "properties" - deep merge instead of replace
                if ("properties".equals(key) && sourceValue.isObject() && target.has("properties")) {
                    JsonNode targetProps = target.get("properties");
                    if (targetProps.isObject()) {
                        ObjectNode mergedProps = (ObjectNode) targetProps;
                        // Merge each property individually
                        Iterator<Map.Entry<String, JsonNode>> propFields = sourceValue.fields();
                        while (propFields.hasNext()) {
                            Map.Entry<String, JsonNode> propEntry = propFields.next();
                            String propName = propEntry.getKey();
                            JsonNode propValue = propEntry.getValue();

                            if (mergedProps.has(propName) && mergedProps.get(propName).isObject()
                                    && propValue.isObject()) {
                                // Merge property schemas - override values take
                                // precedence
                                ObjectNode existingProp = (ObjectNode) mergedProps.get(propName);
                                Iterator<Map.Entry<String, JsonNode>> overrideFields = propValue.fields();
                                while (overrideFields.hasNext()) {
                                    Map.Entry<String, JsonNode> overrideEntry = overrideFields.next();
                                    if (!excludeFields.contains(overrideEntry.getKey())) {
                                        existingProp.set(overrideEntry.getKey(),
                                                removeFields(overrideEntry.getValue(), excludeFields));
                                    }
                                }
                            }
                            else {
                                // New property or non-object - just set it
                                mergedProps.set(propName, removeFields(propValue, excludeFields));
                            }
                        }
                        continue;
                    }
                }

                // Default behavior: override existing value
                target.set(key, removeFields(sourceValue, excludeFields));
            }
        }
    }

    /**
     * Collect $ref references that are NOT inside allOf structures. Used when flattening
     * to avoid including already-merged base definitions.
     */
    private static void collectNonAllOfReferences(JsonNode node, Set<String> refs) {
        if (node == null) {
            return;
        }

        if (node.isObject()) {
            // Skip allOf when collecting references
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String key = entry.getKey();
                JsonNode value = entry.getValue();

                if ("allOf".equals(key)) {
                    // Skip allOf - those refs are already merged
                    continue;
                }

                if ("$ref".equals(key)) {
                    refs.add(value.asText());
                }
                else {
                    collectNonAllOfReferences(value, refs);
                }
            }
        }
        else if (node.isArray()) {
            for (JsonNode item : node) {
                collectNonAllOfReferences(item, refs);
            }
        }
    }

    /**
     * Remove specified fields recursively from a JsonNode. This is a generic utility
     * method that can filter out any fields from JSON schema.
     * @param source JsonNode to process
     * @param excludeFields Set of field names to exclude
     * @return A new JsonNode with specified fields removed
     */
    public static JsonNode removeFields(JsonNode source, Set<String> excludeFields) {
        if (source == null || excludeFields == null || excludeFields.isEmpty()) {
            return source == null ? null : source.deepCopy();
        }

        if (source.isObject()) {
            ObjectNode result = OBJECT_MAPPER.createObjectNode();
            Iterator<Map.Entry<String, JsonNode>> fields = source.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String key = entry.getKey();
                // Skip excluded fields
                if (!excludeFields.contains(key)) {
                    JsonNode value = entry.getValue();
                    result.set(key, removeFields(value, excludeFields));
                }
            }
            return result;
        }
        else if (source.isArray()) {
            ArrayNode result = OBJECT_MAPPER.createArrayNode();
            for (JsonNode item : source) {
                result.add(removeFields(item, excludeFields));
            }
            return result;
        }
        else {
            return source.deepCopy();
        }
    }

    /**
     * Recursively collect all $ref references in a node
     */
    private static void collectReferencesInNode(JsonNode node, Set<String> refs) {
        if (node == null) {
            return;
        }

        if (node.isObject()) {
            if (node.has("$ref")) {
                refs.add(node.get("$ref").asText());
            }

            Iterator<JsonNode> elements = node.elements();
            while (elements.hasNext()) {
                collectReferencesInNode(elements.next(), refs);
            }
        }
        else if (node.isArray()) {
            for (JsonNode item : node) {
                collectReferencesInNode(item, refs);
            }
        }
    }

    /**
     * Build a merged template containing the field structures for the provided mount
     * paths. Used to guide typed OCR prompts when multiple schema sections correspond to
     * the same document type.
     * @param rootSchema The complete JSON schema
     * @param mountPaths List of dot-notation paths to include in the template (e.g.,
     * "personalDetails", "identityDocuments.passport")
     * @return A map representing the combined template structure
     */
    public static java.util.Map<String, Object> buildCombinedTemplate(JsonNode rootSchema, List<String> mountPaths) {
        if (rootSchema == null || mountPaths == null || mountPaths.isEmpty()) {
            return Collections.emptyMap();
        }

        ObjectNode combined = OBJECT_MAPPER.createObjectNode();

        for (String mountPath : mountPaths) {
            if (mountPath == null || mountPath.isBlank()) {
                continue;
            }
            ObjectNode fragment = JsonSchemaResolver.resolveFieldsOnlyAtPath(rootSchema, mountPath);
            if (fragment == null || fragment.isEmpty()) {
                continue;
            }
            mergeFragment(combined, mountPath, fragment);
        }

        if (combined.isEmpty()) {
            return Collections.emptyMap();
        }

        return OBJECT_MAPPER.convertValue(combined, java.util.Map.class);
    }

    /**
     * Find all definitions that have x-docTypes annotation (for any document type). Used
     * by ProfileSchemaSectionInitializer to extract all sections from schema.
     * @param rootSchema The root schema node
     * @return List of all matches (definition name + mount path)
     */
    public static List<Match> findAllMatches(JsonNode rootSchema) {
        if (rootSchema == null || !rootSchema.isObject())
            return List.of();

        JsonNode definitions = rootSchema.get("definitions");
        if (definitions == null || !definitions.isObject()) {
            return List.of();
        }

        List<Match> matches = new ArrayList<>();
        Iterator<String> defNames = definitions.fieldNames();
        while (defNames.hasNext()) {
            String defName = defNames.next();
            JsonNode defNode = definitions.get(defName);
            if (defNode == null || !defNode.isObject())
                continue;

            // Check if this definition has x-docTypes
            JsonNode xDocTypes = extractXDocTypes(defNode);
            if (xDocTypes != null && xDocTypes.isArray() && xDocTypes.size() > 0) {
                // Find all mount paths for this definition
                List<String> mountPaths = findAllRefPaths(rootSchema, defName);
                if (mountPaths.isEmpty()) {
                    matches.add(new Match(defName, null));
                }
                else {
                    for (String path : mountPaths) {
                        log.debug("Found definition={} with mountPath={}", defName, path);
                        matches.add(new Match(defName, path));
                    }
                }
            }
        }

        return matches;
    }

    /**
     * Find all definition/mount path pairs that map to the provided document type.
     */
    public static List<Match> findMatches(JsonNode rootSchema, String docType) {
        if (rootSchema == null || !rootSchema.isObject())
            return List.of();

        JsonNode definitions = rootSchema.get("definitions");
        if (definitions == null || !definitions.isObject()) {
            return List.of();
        }

        List<Match> matches = new ArrayList<>();
        Iterator<String> defNames = definitions.fieldNames();
        while (defNames.hasNext()) {
            String defName = defNames.next();
            JsonNode defNode = definitions.get(defName);
            if (defNode == null || !defNode.isObject())
                continue;

            JsonNode xDocTypes = extractXDocTypes(defNode);
            if (xDocTypes != null && xDocTypes.isArray() && containsDocType(xDocTypes, docType)) {
                List<String> mountPaths = findAllRefPaths(rootSchema, defName);
                if (mountPaths.isEmpty()) {
                    matches.add(new Match(defName, null));
                }
                else {
                    for (String path : mountPaths) {
                        log.debug("Matched docType={} to definition={} mountPath={}", docType, defName, path);
                        matches.add(new Match(defName, path));
                    }
                }
            }
        }

        return matches;
    }

    /**
     * Extract x-docTypes from a definition node, supporting allOf inheritance structures.
     * This method checks: 1. Direct x-docTypes at the definition level 2. x-docTypes
     * nested within allOf array elements
     * @param defNode The definition node to extract x-docTypes from
     * @return The x-docTypes array node, or null if not found
     */
    private static JsonNode extractXDocTypes(JsonNode defNode) {
        if (defNode == null || !defNode.isObject()) {
            return null;
        }

        // First, check for direct x-docTypes
        JsonNode xDocTypes = defNode.get("x-docTypes");
        if (xDocTypes != null && xDocTypes.isArray()) {
            return xDocTypes;
        }

        // Check within allOf structure
        JsonNode allOf = defNode.get("allOf");
        if (allOf != null && allOf.isArray()) {
            for (JsonNode item : allOf) {
                if (item.isObject()) {
                    xDocTypes = item.get("x-docTypes");
                    if (xDocTypes != null && xDocTypes.isArray()) {
                        return xDocTypes;
                    }
                }
            }
        }

        return null;
    }

    private static boolean containsDocType(JsonNode xDocTypes, String docType) {
        for (JsonNode node : xDocTypes) {
            if (docType.equalsIgnoreCase(node.asText())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Find all property paths (dot notation) in rootSchema.properties that reference
     * #/definitions/{defName}
     */
    private static List<String> findAllRefPaths(JsonNode root, String defName) {
        JsonNode properties = root.get("properties");
        if (properties == null || !properties.isObject()) {
            return List.of();
        }

        Set<String> paths = new LinkedHashSet<>();
        String ref = "#/definitions/" + defName;
        collectRefPaths(new DocContext(root, "memory:" + System.identityHashCode(root)), "", properties, ref, paths,
                new HashSet<>());
        return new ArrayList<>(paths);
    }

    private static void collectRefPaths(DocContext context, String base, JsonNode propsNode, String ref,
            Set<String> paths, Set<String> visitedRefs) {
        Iterator<String> names = propsNode.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            JsonNode node = propsNode.get(name);
            String currentPath = base.isEmpty() ? name : base + "." + name;

            // Direct $ref
            if (node.has("$ref") && ref.equals(node.get("$ref").asText())) {
                paths.add(currentPath);
            }

            // If node has $ref to another def, resolve and scan inside
            if (node.has("$ref")) {
                String refVal = node.get("$ref").asText();
                collectRefPathsFromRef(context, currentPath, refVal, ref, paths, visitedRefs);
            }

            // allOf may wrap $ref
            if (node.has("allOf") && node.get("allOf").isArray()) {
                for (JsonNode part : node.get("allOf")) {
                    if (part.has("$ref") && ref.equals(part.get("$ref").asText())) {
                        paths.add(currentPath);
                    }
                    else if (part.has("$ref")) {
                        collectRefPathsFromRef(context, currentPath, part.get("$ref").asText(), ref, paths,
                                visitedRefs);
                    }
                    else if (part.has("properties") && part.get("properties").isObject()) {
                        collectRefPaths(context, currentPath, part.get("properties"), ref, paths, visitedRefs);
                    }
                }
            }

            // Nested properties
            if (node.has("properties") && node.get("properties").isObject()) {
                collectRefPaths(context, currentPath, node.get("properties"), ref, paths, visitedRefs);
            }

            // Array items
            if (node.has("items")) {
                JsonNode items = node.get("items");
                String arrayPath = currentPath + "[0]";
                if (items.has("$ref") && ref.equals(items.get("$ref").asText())) {
                    paths.add(arrayPath);
                }
                else if (items.has("$ref")) {
                    collectRefPathsFromRef(context, arrayPath, items.get("$ref").asText(), ref, paths, visitedRefs);
                }
                if (items.has("properties") && items.get("properties").isObject()) {
                    collectRefPaths(context, arrayPath, items.get("properties"), ref, paths, visitedRefs);
                }
            }
        }
    }

    private static void collectRefPathsFromRef(DocContext context, String currentPath, String refVal, String targetRef,
            Set<String> paths, Set<String> visitedRefs) {
        ResolvedRef resolved = resolveRef(context, refVal);
        if (resolved == null || resolved.node() == null || resolved.node().isMissingNode()
                || !resolved.node().isObject()) {
            return;
        }

        String visitKey = resolved.context().id() + "->" + refVal;
        if (!visitedRefs.add(visitKey)) {
            return;
        }

        List<JsonNode> propsNodes = extractEffectiveProperties(resolved.context(), resolved.node(), visitedRefs);
        for (JsonNode props : propsNodes) {
            if (props != null && props.isObject()) {
                collectRefPaths(resolved.context(), currentPath, props, targetRef, paths, visitedRefs);
            }
        }

        visitedRefs.remove(visitKey);
    }

    private static List<JsonNode> extractEffectiveProperties(DocContext context, JsonNode schemaNode,
            Set<String> visitedRefs) {
        if (schemaNode == null || !schemaNode.isObject() || context == null || context.root() == null) {
            return List.of();
        }

        // Direct properties
        JsonNode props = schemaNode.get("properties");
        if (props != null && props.isObject()) {
            return List.of(props);
        }

        // Resolve node-level $ref
        if (schemaNode.has("$ref")) {
            String refVal = schemaNode.get("$ref").asText();
            ResolvedRef resolved = resolveRef(context, refVal);
            if (resolved != null && resolved.node() != null && resolved.node().isObject()) {
                return extractEffectiveProperties(resolved.context(), resolved.node(), visitedRefs);
            }
        }

        // allOf wrapper (inheritance / stubs)
        JsonNode allOf = schemaNode.get("allOf");
        if (allOf != null && allOf.isArray()) {
            List<JsonNode> out = new ArrayList<>();
            for (JsonNode part : allOf) {
                if (part == null || !part.isObject()) {
                    continue;
                }
                if (part.has("$ref")) {
                    String refVal = part.get("$ref").asText();
                    ResolvedRef resolved = resolveRef(context, refVal);
                    if (resolved != null && resolved.node() != null && resolved.node().isObject()) {
                        out.addAll(extractEffectiveProperties(resolved.context(), resolved.node(), visitedRefs));
                    }
                }
                else {
                    JsonNode partProps = part.get("properties");
                    if (partProps != null && partProps.isObject()) {
                        out.add(partProps);
                    }
                }
            }
            return out;
        }

        return List.of();
    }

    /**
     * Resolve internal and external $ref for doc-type path collection.
     *
     * <p>
     * External refs are loaded from classpath resources under "schemas/".
     */
    private static ResolvedRef resolveRef(DocContext context, String refVal) {
        if (context == null || context.root() == null || refVal == null || refVal.isBlank()) {
            return null;
        }

        // Internal reference in current document
        if (refVal.startsWith("#/")) {
            JsonNode node = context.root().at(refVal.substring(1));
            return new ResolvedRef(context, node);
        }

        // External reference with fragment
        if (refVal.contains(".json#/")) {
            int hashIndex = refVal.indexOf("#/");
            if (hashIndex < 0) {
                return null;
            }

            String relativeFilePath = refVal.substring(0, hashIndex).replace("\\", "/");
            String pointerExpr = refVal.substring(hashIndex + 1); // keep leading '/'

            String resourcePath = toSchemaClasspathResource(relativeFilePath);
            if (resourcePath == null) {
                return null;
            }

            JsonNode externalRoot = externalSchemaCache.computeIfAbsent(resourcePath, path -> {
                try (var is = SchemaDocTypeResolver.class.getClassLoader().getResourceAsStream(path)) {
                    if (is == null) {
                        return null;
                    }
                    return OBJECT_MAPPER.readTree(is);
                }
                catch (Exception e) {
                    log.debug("Failed to load external schema resource {}: {}", path, e.getMessage());
                    return null;
                }
            });

            if (externalRoot == null) {
                return null;
            }

            JsonNode node = externalRoot.at(pointerExpr);
            return new ResolvedRef(new DocContext(externalRoot, "classpath:" + resourcePath), node);
        }

        return null;
    }

    private static String toSchemaClasspathResource(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            return null;
        }

        String normalized = relativePath.replace("\\", "/");
        while (normalized.startsWith("../")) {
            normalized = normalized.substring(3);
        }

        if (normalized.startsWith("schemas/")) {
            return normalized;
        }

        if (normalized.startsWith("common/") || normalized.startsWith("molecules/")
                || normalized.startsWith("visaForms/")) {
            return "schemas/" + normalized;
        }

        // Default: treat as under schemas/
        return "schemas/" + normalized;
    }

    private static void mergeFragment(ObjectNode target, String mountPath, ObjectNode fragment) {
        String[] tokens = mountPath.split("\\.");
        ObjectNode current = target;

        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];
            String fieldName = token;
            boolean arraySegment = false;
            if (token.contains("[")) {
                int idx = token.indexOf('[');
                fieldName = token.substring(0, idx);
                arraySegment = true;
            }

            boolean last = (i == tokens.length - 1);
            if (arraySegment) {
                ArrayNode arrayNode = ensureArrayNode(current, fieldName);
                ObjectNode next = extractOrCreateArrayObject(arrayNode);
                if (last) {
                    ObjectNode fragmentCopy = fragment.deepCopy();
                    if (!fragmentCopy.isEmpty()) {
                        next.setAll(fragmentCopy);
                    }
                }
                else {
                    current = next;
                }
            }
            else if (last) {
                ObjectNode fragmentCopy = fragment.deepCopy();
                if (fragmentCopy.isEmpty()) {
                    continue;
                }
                JsonNode existing = current.get(fieldName);
                if (existing instanceof ObjectNode existingObj) {
                    existingObj.setAll(fragmentCopy);
                }
                else {
                    current.set(fieldName, fragmentCopy);
                }
            }
            else {
                JsonNode next = current.get(fieldName);
                ObjectNode nextObj;
                if (next instanceof ObjectNode obj) {
                    nextObj = obj;
                }
                else {
                    nextObj = OBJECT_MAPPER.createObjectNode();
                    current.set(fieldName, nextObj);
                }
                current = nextObj;
            }
        }
    }

    private static ArrayNode ensureArrayNode(ObjectNode parent, String fieldName) {
        JsonNode existing = parent.get(fieldName);
        if (existing instanceof ArrayNode arrayNode) {
            return arrayNode;
        }
        ArrayNode arrayNode = OBJECT_MAPPER.createArrayNode();
        parent.set(fieldName, arrayNode);
        return arrayNode;
    }

    private static ObjectNode extractOrCreateArrayObject(ArrayNode arrayNode) {
        if (!arrayNode.isEmpty() && arrayNode.get(0) instanceof ObjectNode existing) {
            return existing;
        }
        ObjectNode created = OBJECT_MAPPER.createObjectNode();
        if (arrayNode.isEmpty()) {
            arrayNode.add(created);
        }
        else {
            arrayNode.set(0, created);
        }
        return created;
    }

    /**
     * Extract all default values from a JSON schema and create a complete dummy data JSON
     * object. This method traverses the entire schema including all definitions and
     * nested properties to collect default values and construct a complete data object.
     * @param rootSchema The complete JSON schema
     * @return A Map containing the dummy data with all default values
     */
    public static Map<String, Object> extractDefaultValues(JsonNode rootSchema) {
        if (rootSchema == null || !rootSchema.isObject()) {
            return Collections.emptyMap();
        }

        ObjectNode result = OBJECT_MAPPER.createObjectNode();

        // Process root properties
        JsonNode properties = rootSchema.get("properties");
        if (properties != null && properties.isObject()) {
            processProperties(rootSchema, properties, result, new HashSet<>());
        }

        // Convert to Map
        return OBJECT_MAPPER.convertValue(result, Map.class);
    }

    /**
     * Process properties and extract default values recursively
     */
    private static void processProperties(JsonNode rootSchema, JsonNode properties, ObjectNode target,
            Set<String> visitedRefs) {
        Iterator<String> fieldNames = properties.fieldNames();
        while (fieldNames.hasNext()) {
            String fieldName = fieldNames.next();
            JsonNode property = properties.get(fieldName);

            JsonNode expressionValue = resolveDefaultExpressionValue(property);
            if (expressionValue != null) {
                target.set(fieldName, expressionValue);
                continue;
            }

            // Handle $ref (both internal and external references)
            if (property.has("$ref")) {
                // Check for inline default first - it takes priority over $ref
                if (property.has("default")) {
                    target.set(fieldName, property.get("default").deepCopy());
                    continue;
                }

                String ref = property.get("$ref").asText();
                String resolvedRef = resolveToInternalRef(ref);

                if (resolvedRef != null) {
                    // Check for cycles
                    if (visitedRefs.contains(resolvedRef)) {
                        continue;
                    }

                    JsonNode referencedNode = rootSchema.at(resolvedRef.substring(1));
                    if (referencedNode != null && !referencedNode.isMissingNode()) {
                        visitedRefs.add(resolvedRef);
                        try {
                            processPropertyNode(rootSchema, referencedNode, fieldName, target, visitedRefs);
                        }
                        finally {
                            visitedRefs.remove(resolvedRef);
                        }
                    }
                }
            }
            else {
                processPropertyNode(rootSchema, property, fieldName, target, visitedRefs);
            }
        }
    }

    private static JsonNode resolveDefaultExpressionValue(JsonNode property) {
        String expression = extractDefaultExpression(property);
        if (expression == null) {
            return null;
        }
        return evaluateDefaultExpression(expression);
    }

    private static String extractDefaultExpression(JsonNode node) {
        if (node == null) {
            return null;
        }

        JsonNode expressionNode = node.get("x-default-expression");
        if (expressionNode != null && expressionNode.isTextual()) {
            return expressionNode.asText();
        }

        JsonNode allOf = node.get("allOf");
        if (allOf != null && allOf.isArray()) {
            for (JsonNode item : allOf) {
                JsonNode itemExpression = item.get("x-default-expression");
                if (itemExpression != null && itemExpression.isTextual()) {
                    return itemExpression.asText();
                }
            }
        }

        return null;
    }

    private static JsonNode evaluateDefaultExpression(String expression) {
        if (expression == null || expression.isBlank()) {
            return null;
        }

        Matcher matcher = NOW_PLUS_DAYS_EXPRESSION.matcher(expression.trim());
        if (matcher.matches()) {
            try {
                int daysToAdd = Integer.parseInt(matcher.group(2));
                LocalDate date = LocalDate.now(ZoneOffset.UTC).plusDays(daysToAdd);
                return OBJECT_MAPPER.getNodeFactory().textNode(date.format(DATE_FORMATTER));
            }
            catch (NumberFormatException e) {
                log.warn("Failed to parse default expression '{}'", expression, e);
            }
        }

        return null;
    }

    /**
     * Extract default value from allOf array elements. This handles cases where default
     * is specified: 1. Directly in one of the allOf elements: allOf: [ { $ref: ... }, {
     * default: "value" } ] 2. In the referenced definition: allOf: [ { $ref:
     * "#/definitions/TypeWithDefault" } ]
     * @param allOfNode The allOf array node
     * @param rootSchema The root schema for resolving $ref (optional, can be null)
     * @return The default value if found, null otherwise
     */
    private static JsonNode extractDefaultFromAllOf(JsonNode allOfNode, JsonNode rootSchema) {
        if (!allOfNode.isArray()) {
            return null;
        }

        // First pass: look for inline default values (takes priority)
        for (JsonNode item : allOfNode) {
            if (item.has("default")) {
                return item.get("default");
            }
        }

        // Second pass: look for default in $ref targets
        if (rootSchema != null) {
            for (JsonNode item : allOfNode) {
                if (item.has("$ref")) {
                    String ref = item.get("$ref").asText();
                    String resolvedRef = resolveToInternalRef(ref);
                    if (resolvedRef != null) {
                        JsonNode referencedNode = rootSchema.at(resolvedRef.substring(1));
                        if (referencedNode != null && !referencedNode.isMissingNode()) {
                            if (referencedNode.has("default")) {
                                return referencedNode.get("default");
                            }
                            // Also check for nested allOf in referenced definition
                            if (referencedNode.has("allOf")) {
                                JsonNode nestedDefault = extractDefaultFromAllOf(referencedNode.get("allOf"),
                                        rootSchema);
                                if (nestedDefault != null) {
                                    return nestedDefault;
                                }
                            }
                        }
                    }
                }
            }
        }

        return null;
    }

    /**
     * Extract default value from allOf array elements (legacy overload without
     * rootSchema).
     */
    private static JsonNode extractDefaultFromAllOf(JsonNode allOfNode) {
        return extractDefaultFromAllOf(allOfNode, null);
    }

    /**
     * Process a single property node and extract its default value or nested structure
     */
    private static void processPropertyNode(JsonNode rootSchema, JsonNode property, String fieldName, ObjectNode target,
            Set<String> visitedRefs) {
        JsonNode expressionValue = resolveDefaultExpressionValue(property);
        if (expressionValue != null) {
            target.set(fieldName, expressionValue);
            return;
        }

        // Check for allOf first - it may contain default values
        if (property.has("allOf")) {
            JsonNode allOfNode = property.get("allOf");
            if (allOfNode.isArray()) {
                // Check if any allOf element has a default value (including from $ref
                // targets)
                JsonNode defaultValue = extractDefaultFromAllOf(allOfNode, rootSchema);
                if (defaultValue != null) {
                    target.set(fieldName, defaultValue.deepCopy());
                    return;
                }
                // If no default found, continue to process allOf structure
            }
        }

        // Check for explicit default value at property level
        boolean hasExplicitDefault = property.has("default");
        if (hasExplicitDefault) {
            JsonNode defaultValue = property.get("default");
            // For arrays with empty default values, we'll check if items have defaults
            // and generate sample data if they do
            String propType = property.has("type") ? property.get("type").asText() : null;
            if (defaultValue.isArray() && defaultValue.size() == 0 && "array".equals(propType)) {
                // Handle empty array defaults specially - continue to check items for
                // defaults
                // This allows us to generate better dummy data
            }
            else {
                // Non-empty array or non-array default, use as-is
                if (defaultValue.isArray()) {
                    ArrayNode defaultArray = (ArrayNode) defaultValue.deepCopy();
                    target.set(fieldName, defaultArray);
                }
                else {
                    target.set(fieldName, defaultValue.deepCopy());
                }
                return;
            }
        }

        // Handle different property types
        String type = property.has("type") ? property.get("type").asText() : null;

        if ("object".equals(type)) {
            ObjectNode nestedObject = OBJECT_MAPPER.createObjectNode();

            // Check for nested properties
            if (property.has("properties")) {
                processProperties(rootSchema, property.get("properties"), nestedObject, visitedRefs);
            }

            // Check for allOf
            if (property.has("allOf")) {
                processAllOf(rootSchema, property.get("allOf"), nestedObject, visitedRefs);
            }

            // Only add the nested object if it's not empty
            if (!nestedObject.isEmpty()) {
                target.set(fieldName, nestedObject);
            }
        }
        else if ("array".equals(type)) {
            ArrayNode arrayNode = OBJECT_MAPPER.createArrayNode();

            // Check if this is an empty default array case that we should populate
            boolean shouldGenerateItems = hasExplicitDefault && property.get("default").isArray()
                    && property.get("default").size() == 0;

            if (property.has("items")) {
                JsonNode items = property.get("items");

                // Check if items itself is an array (tuple validation)
                if (items.isArray()) {
                    // Process each item schema in the array
                    for (JsonNode itemSchema : items) {
                        if (itemSchema.has("default")) {
                            arrayNode.add(itemSchema.get("default").deepCopy());
                        }
                        else {
                            // Process the item schema to extract nested defaults
                            ObjectNode itemObject = OBJECT_MAPPER.createObjectNode();
                            processPropertyNode(rootSchema, itemSchema, "temp", itemObject, visitedRefs);
                            if (itemObject.has("temp")) {
                                arrayNode.add(itemObject.get("temp"));
                            }
                        }
                    }
                }
                else {
                    // Single item schema for all array elements
                    // Handle array items with default values
                    if (items.has("default")) {
                        // If items has a default, create an array with that default value
                        // You can add multiple instances if needed
                        arrayNode.add(items.get("default").deepCopy());
                    }
                    else if (items.has("$ref")) {
                        String ref = items.get("$ref").asText();
                        String resolvedRef = resolveToInternalRef(ref);
                        if (resolvedRef != null) {
                            JsonNode referencedNode = rootSchema.at(resolvedRef.substring(1));
                            if (referencedNode != null && !referencedNode.isMissingNode()) {
                                ObjectNode itemObject = OBJECT_MAPPER.createObjectNode();
                                processPropertyNode(rootSchema, referencedNode, "temp", itemObject, visitedRefs);
                                if (itemObject.has("temp")) {
                                    arrayNode.add(itemObject.get("temp"));
                                }
                            }
                        }
                    }
                    else if (items.has("type")) {
                        String itemType = items.get("type").asText();
                        if ("object".equals(itemType)) {
                            ObjectNode itemObject = OBJECT_MAPPER.createObjectNode();
                            if (items.has("properties")) {
                                processProperties(rootSchema, items.get("properties"), itemObject, visitedRefs);
                            }
                            if (!itemObject.isEmpty()) {
                                arrayNode.add(itemObject);
                            }
                        }
                        else if (items.has("enum") && items.get("enum").isArray() && items.get("enum").size() > 0) {
                            // For enum types, use the first enum value as default if no
                            // explicit default
                            arrayNode.add(items.get("enum").get(0).deepCopy());
                        }
                    }
                }
            }

            // Only add the array if it's not empty OR if we have an explicit empty
            // default
            // (in which case we want to generate at least one item if possible)
            if (!arrayNode.isEmpty() || shouldGenerateItems) {
                target.set(fieldName, arrayNode);
            }
        }
        else if ("boolean".equals(type)) {
            // For boolean without default, we could set a reasonable default (false)
            // But only if explicitly requested or if there's a pattern in the schema
            // For now, skip if no default is specified
        }
        else if ("string".equals(type) || "number".equals(type) || "integer".equals(type)) {
            // For primitive types without defaults, skip them
            // Unless we want to generate sample data
        }

        // Handle allOf at the property level
        if (property.has("allOf")) {
            ObjectNode nestedObject = OBJECT_MAPPER.createObjectNode();
            processAllOf(rootSchema, property.get("allOf"), nestedObject, visitedRefs);
            if (!nestedObject.isEmpty()) {
                target.set(fieldName, nestedObject);
            }
        }
    }

    /**
     * Process allOf array and merge results. Handles: 1. $ref to definitions with direct
     * properties 2. $ref to definitions that use allOf inheritance (e.g., ParentDetail
     * extends PersonBase) 3. Direct properties in allOf elements 4. Property overrides
     * (e.g., relationship: { default: "Father" } overriding base default)
     */
    private static void processAllOf(JsonNode rootSchema, JsonNode allOf, ObjectNode target, Set<String> visitedRefs) {
        if (!allOf.isArray()) {
            return;
        }

        for (JsonNode item : allOf) {
            if (item.has("$ref")) {
                String ref = item.get("$ref").asText();
                String resolvedRef = resolveToInternalRef(ref);
                if (resolvedRef != null) {
                    // Check for cycles
                    if (visitedRefs.contains(resolvedRef)) {
                        continue;
                    }
                    visitedRefs.add(resolvedRef);
                    try {
                        JsonNode referencedNode = rootSchema.at(resolvedRef.substring(1));
                        if (referencedNode != null && !referencedNode.isMissingNode()) {
                            // Handle referenced definition that uses allOf inheritance
                            if (referencedNode.has("allOf")) {
                                processAllOf(rootSchema, referencedNode.get("allOf"), target, visitedRefs);
                            }
                            // Handle direct properties in referenced definition
                            if (referencedNode.has("properties")) {
                                processProperties(rootSchema, referencedNode.get("properties"), target, visitedRefs);
                            }
                            // Also check for default in the referenced node itself
                            if (referencedNode.has("default")) {
                                JsonNode defaultNode = referencedNode.get("default");
                                if (defaultNode.isObject()) {
                                    target.setAll((ObjectNode) defaultNode.deepCopy());
                                }
                            }
                        }
                    }
                    finally {
                        visitedRefs.remove(resolvedRef);
                    }
                }
            }
            else if (item.has("properties")) {
                processProperties(rootSchema, item.get("properties"), target, visitedRefs);
            }
        }
    }

    /**
     * Create a dummy data JSON string from schema with all default values
     * @param rootSchema The complete JSON schema
     * @return A JSON string containing the dummy data
     */
    public static String extractDefaultValuesAsJson(JsonNode rootSchema) {
        Map<String, Object> dummyData = extractDefaultValues(rootSchema);
        try {
            return OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(dummyData);
        }
        catch (Exception e) {
            log.error("Failed to convert dummy data to JSON string", e);
            return "{}";
        }
    }

    /**
     * Create a minimal dummy data JSON with only required fields and their defaults
     * @param rootSchema The complete JSON schema
     * @return A Map containing the minimal dummy data with required fields only
     */
    public static Map<String, Object> extractRequiredDefaults(JsonNode rootSchema) {
        if (rootSchema == null || !rootSchema.isObject()) {
            return Collections.emptyMap();
        }

        ObjectNode result = OBJECT_MAPPER.createObjectNode();

        // Get required fields at root level
        Set<String> requiredFields = new HashSet<>();
        JsonNode required = rootSchema.get("required");
        if (required != null && required.isArray()) {
            for (JsonNode field : required) {
                requiredFields.add(field.asText());
            }
        }

        // Process only required properties
        JsonNode properties = rootSchema.get("properties");
        if (properties != null && properties.isObject()) {
            processRequiredProperties(rootSchema, properties, result, requiredFields, new HashSet<>());
        }

        return OBJECT_MAPPER.convertValue(result, Map.class);
    }

    /**
     * Process only required properties and extract their default values
     */
    private static void processRequiredProperties(JsonNode rootSchema, JsonNode properties, ObjectNode target,
            Set<String> requiredFields, Set<String> visitedRefs) {
        for (String fieldName : requiredFields) {
            JsonNode property = properties.get(fieldName);
            if (property == null)
                continue;

            JsonNode expressionValue = resolveDefaultExpressionValue(property);
            if (expressionValue != null) {
                target.set(fieldName, expressionValue);
                continue;
            }

            // Handle $ref (both internal and external references)
            if (property.has("$ref")) {
                String ref = property.get("$ref").asText();
                String resolvedRef = resolveToInternalRef(ref);
                if (resolvedRef != null) {
                    // Check for cycles
                    if (visitedRefs.contains(resolvedRef)) {
                        continue;
                    }

                    JsonNode referencedNode = rootSchema.at(resolvedRef.substring(1));
                    if (referencedNode != null && !referencedNode.isMissingNode()) {
                        visitedRefs.add(resolvedRef);
                        try {
                            processRequiredPropertyNode(rootSchema, referencedNode, fieldName, target, visitedRefs);
                        }
                        finally {
                            visitedRefs.remove(resolvedRef);
                        }
                    }
                }
            }
            else {
                processRequiredPropertyNode(rootSchema, property, fieldName, target, visitedRefs);
            }
        }
    }

    /**
     * Process a single required property node. Handles definitions that use allOf
     * inheritance (e.g., CriminalityAndCharacter extends Character).
     */
    private static void processRequiredPropertyNode(JsonNode rootSchema, JsonNode property, String fieldName,
            ObjectNode target, Set<String> visitedRefs) {
        JsonNode expressionValue = resolveDefaultExpressionValue(property);
        if (expressionValue != null) {
            target.set(fieldName, expressionValue);
            return;
        }

        // Check for explicit default value first
        if (property.has("default")) {
            JsonNode defaultValue = property.get("default");
            target.set(fieldName, defaultValue.deepCopy());
            return;
        }

        // Handle object type with nested required fields
        String type = property.has("type") ? property.get("type").asText() : null;

        // Handle allOf at the top level (e.g., definitions that use allOf inheritance)
        // This must be checked before the type check since allOf definitions may not have
        // explicit type
        if (property.has("allOf") && type == null) {
            ObjectNode nestedObject = OBJECT_MAPPER.createObjectNode();
            processAllOf(rootSchema, property.get("allOf"), nestedObject, visitedRefs);
            if (!nestedObject.isEmpty()) {
                target.set(fieldName, nestedObject);
            }
            return;
        }

        if ("object".equals(type)) {
            ObjectNode nestedObject = OBJECT_MAPPER.createObjectNode();

            // For required object fields, extract all default values
            // This ensures we include objects that have defaults in their properties
            if (property.has("properties")) {
                processProperties(rootSchema, property.get("properties"), nestedObject, visitedRefs);
            }

            // Handle allOf
            if (property.has("allOf")) {
                processAllOf(rootSchema, property.get("allOf"), nestedObject, visitedRefs);
            }

            // Only add if we found some defaults
            if (!nestedObject.isEmpty()) {
                target.set(fieldName, nestedObject);
            }
        }
        else if ("array".equals(type)) {
            // For required arrays, create empty array by default
            ArrayNode arrayNode = OBJECT_MAPPER.createArrayNode();
            target.set(fieldName, arrayNode);
        }
        else if ("boolean".equals(type)) {
            // For required booleans without default, use false
            target.put(fieldName, false);
        }
        else if ("string".equals(type)) {
            // For required strings without default, use empty string
            target.put(fieldName, "");
        }
        else if ("number".equals(type) || "integer".equals(type)) {
            // For required numbers without default, use 0
            target.put(fieldName, 0);
        }
    }

    /**
     * Process allOf for required fields only. Handles $ref to definitions that use allOf
     * inheritance.
     */
    private static void processRequiredAllOf(JsonNode rootSchema, JsonNode allOf, ObjectNode target,
            Set<String> visitedRefs) {
        if (!allOf.isArray()) {
            return;
        }

        for (JsonNode item : allOf) {
            if (item.has("$ref")) {
                String ref = item.get("$ref").asText();
                String resolvedRef = resolveToInternalRef(ref);
                if (resolvedRef != null) {
                    // Check for cycles
                    if (visitedRefs.contains(resolvedRef)) {
                        continue;
                    }
                    visitedRefs.add(resolvedRef);
                    try {
                        JsonNode referencedNode = rootSchema.at(resolvedRef.substring(1));
                        if (referencedNode != null && !referencedNode.isMissingNode()) {
                            // Handle referenced definition that uses allOf inheritance
                            if (referencedNode.has("allOf")) {
                                processRequiredAllOf(rootSchema, referencedNode.get("allOf"), target, visitedRefs);
                            }

                            // Get required fields from referenced node
                            Set<String> requiredFields = new HashSet<>();
                            JsonNode required = referencedNode.get("required");
                            if (required != null && required.isArray()) {
                                for (JsonNode field : required) {
                                    requiredFields.add(field.asText());
                                }
                            }

                            if (referencedNode.has("properties") && !requiredFields.isEmpty()) {
                                processRequiredProperties(rootSchema, referencedNode.get("properties"), target,
                                        requiredFields, visitedRefs);
                            }
                        }
                    }
                    finally {
                        visitedRefs.remove(resolvedRef);
                    }
                }
            }
        }
    }

}
