package com.cosxai.legalcase.util;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Utilities for resolving JSON Schema fragments by path and expanding $ref recursively.
 *
 * Features: - Navigate to a property via path (supports "/" and "." separators) -
 * Recursively resolve "$ref" and merge "allOf" structures (no conditionals) - Return a
 * cleaned schema fragment with irrelevant keywords removed
 *
 * Irrelevant keywords we strip from the final result: required, if/then/else,
 * allOf/anyOf/oneOf/not, $schema, $id, $defs/definitions (unless inside a nested object
 * value), $ref (after resolution).
 */
@Slf4j
public final class JsonSchemaResolver {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // Keywords to remove in the final simplified output
    private static final Set<String> IRRELEVANT_KEYS = new HashSet<>(Arrays.asList("required", "if", "then", "else",
            "allOf", "anyOf", "oneOf", "not", "$schema", "$id", "$defs", "definitions", "$ref"));

    // Whitelist for fields-only output intended for LLM context
    private static final Set<String> FIELDS_ONLY_ALLOWED_KEYS = new HashSet<>(
            Arrays.asList("type", "properties", "items", "enum", "description", "additionalProperties"));

    // Cache for loaded external schema files (keyed by absolute path or classpath
    // resource)
    private static final Map<String, JsonNode> externalSchemaCache = new ConcurrentHashMap<>();

    // Thread-local to track current schema file path for resolving relative external refs
    private static final ThreadLocal<File> currentSchemaFile = new ThreadLocal<>();

    // Resource resolver for classpath resources
    private static final PathMatchingResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();

    private JsonSchemaResolver() {
    }

    /**
     * Clear the external schema cache (useful for testing or reloading).
     */
    public static void clearExternalSchemaCache() {
        externalSchemaCache.clear();
    }

    /**
     * Load schema from file into a JsonNode tree and set file context for external ref
     * resolution.
     */
    public static JsonNode loadSchema(String filePath) throws IOException {
        File schemaFile = new File(filePath);
        currentSchemaFile.set(schemaFile);
        return MAPPER.readTree(schemaFile);
    }

    /**
     * Load schema from file with context tracking for external references. The file
     * context is used to resolve relative external $ref paths.
     */
    public static JsonNode loadSchemaWithContext(File schemaFile) throws IOException {
        currentSchemaFile.set(schemaFile);
        return MAPPER.readTree(schemaFile);
    }

    /**
     * Resolve the schema fragment at the provided path (e.g. "identityDocuments.passport"
     * or "identityDocuments/passport") and return a simplified object with "$ref"
     * resolved and irrelevant keywords removed.
     */
    public static ObjectNode resolveAtPath(@NonNull JsonNode rootSchema, @NonNull String path) {
        List<String> tokens = normalizePath(path);
        DocContext rootContext = new DocContext(rootSchema, inferDocId(rootSchema));
        JsonNode node = traverseToNode(rootContext, tokens);
        if (node == null || node.isMissingNode()) {
            log.warn("Path not found in schema: {}", path);
            return MAPPER.createObjectNode();
        }

        JsonNode resolved = resolveSchemaNode(node, rootContext, new HashSet<>());
        ObjectNode cleaned = stripIrrelevant(resolved);
        return cleaned;
    }

    /**
     * Resolve using a schema represented as Map and return a Map (useful for callers
     * avoiding Jackson types).
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> resolveToMap(@NonNull Map<String, Object> schemaMap, @NonNull String path) {
        JsonNode root = MAPPER.valueToTree(schemaMap);
        ObjectNode node = resolveAtPath(root, path);
        return MAPPER.convertValue(node, Map.class);
    }

    /**
     * Overload that accepts a Map and returns an ObjectNode.
     */
    public static ObjectNode resolveAtPath(@NonNull Map<String, Object> schemaMap, @NonNull String path) {
        JsonNode root = MAPPER.valueToTree(schemaMap);
        return resolveAtPath(root, path);
    }

    /**
     * Resolve and return only structural field definitions for LLM context. Keeps only
     * keys in FIELDS_ONLY_ALLOWED_KEYS and removes presentation/validation keywords like
     * title, x-*, maxLength, format, etc.
     */
    public static ObjectNode resolveFieldsOnlyAtPath(@NonNull JsonNode rootSchema, @NonNull String path) {
        ObjectNode resolved = resolveAtPath(rootSchema, path);
        return stripToFieldsOnly(resolved);
    }

    /**
     * Overload: map in, map out for fields-only structure.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> resolveFieldsOnlyToMap(@NonNull Map<String, Object> schemaMap,
            @NonNull String path) {
        JsonNode root = MAPPER.valueToTree(schemaMap);
        ObjectNode node = resolveFieldsOnlyAtPath(root, path);
        return MAPPER.convertValue(node, Map.class);
    }

    /**
     * Traverse schema properties following tokens; resolves $ref and allOf on the way so
     * that intermediate property maps are visible.
     */
    private static JsonNode traverseToNode(JsonNode root, List<String> tokens) {
        return traverseToNode(new DocContext(root, inferDocId(root)), tokens);
    }

    private static JsonNode traverseToNode(DocContext rootContext, List<String> tokens) {
        JsonNode current = rootContext.root();
        for (String token : tokens) {
            current = resolveSchemaNode(current, rootContext, new HashSet<>());
            if (current == null || current.isMissingNode())
                return current;

            JsonNode props = current.get("properties");
            if (props == null || !props.isObject()) {
                // Not an object with properties; cannot descend further
                return MAPPER.nullNode();
            }
            current = props.get(token);
            if (current == null)
                return MAPPER.nullNode();
        }
        return current;
    }

    /**
     * Resolve a schema node by expanding $ref and merging allOf recursively. A simple
     * cycle guard is used via visited anchors.
     */
    private static JsonNode resolveSchemaNode(JsonNode node, DocContext context, Set<String> visitedRefs) {
        if (node == null || node.isMissingNode())
            return node;

        // If it's a $ref-only node, resolve first; if it has local overrides next to
        // $ref, merge them.
        if (node.has("$ref")) {
            String ref = node.get("$ref").asText();
            String visitKey = context.id() + "->" + ref;
            // Prevent cycles (scoped to the document context)
            if (!visitedRefs.add(visitKey)) {
                log.warn("Detected circular $ref: {}", visitKey);
                return node;
            }

            ResolvedRef resolvedRef = resolveRef(context, ref);
            JsonNode target = resolvedRef != null ? resolvedRef.node() : null;
            if (target == null || target.isMissingNode()) {
                visitedRefs.remove(visitKey);
                return node;
            }

            DocContext targetContext = resolvedRef != null ? resolvedRef.context() : context;
            JsonNode resolvedTarget = resolveSchemaNode(target, targetContext, visitedRefs);
            ObjectNode merged = mergeNodes(objectCopy(resolvedTarget), objectCopy(node));
            // Remove $ref from the merged result; content is already included
            merged.remove("$ref");
            node = merged;
            visitedRefs.remove(visitKey);
        }

        // Merge allOf into this node
        if (node.has("allOf") && node.get("allOf").isArray()) {
            ArrayNode allOf = (ArrayNode) node.get("allOf");
            ObjectNode base = MAPPER.createObjectNode();
            for (JsonNode part : allOf) {
                JsonNode resolvedPart = resolveSchemaNode(part, context, new HashSet<>(visitedRefs));
                base = mergeNodes(base, objectCopy(resolvedPart));
            }
            // merge current (without allOf) to allow local overrides
            ObjectNode localWithoutAllOf = objectCopy(node);
            localWithoutAllOf.remove("allOf");
            node = mergeNodes(base, localWithoutAllOf);
        }

        // If this is an object, resolve sub-properties
        if (node.has("properties") && node.get("properties").isObject()) {
            ObjectNode props = (ObjectNode) node.get("properties");
            Iterator<String> fieldNames = props.fieldNames();
            List<String> names = new ArrayList<>();
            while (fieldNames.hasNext())
                names.add(fieldNames.next());
            for (String name : names) {
                JsonNode sub = props.get(name);
                JsonNode resolvedSub = resolveSchemaNode(sub, context, new HashSet<>(visitedRefs));
                props.set(name, resolvedSub);
            }
        }

        // If array, resolve items
        if (node.has("items")) {
            JsonNode items = node.get("items");
            JsonNode resolvedItems = resolveSchemaNode(items, context, new HashSet<>(visitedRefs));
            if (node.isObject())
                ((ObjectNode) node).set("items", resolvedItems);
        }

        return node;
    }

    /**
     * Resolve a $ref against the current document context. Supports: - Local refs:
     * "#/definitions/Passport" - External file refs:
     * "../../common/Common.json#/definitions/DateField"
     */
    private static ResolvedRef resolveRef(DocContext context, String ref) {
        if (ref == null || context == null || context.root() == null) {
            return null;
        }

        // Handle local reference within the current document
        if (ref.startsWith("#/")) {
            String pointerExpr = ref.substring(1); // drop leading '#'
            try {
                return new ResolvedRef(context, context.root().at(JsonPointer.compile(pointerExpr)));
            }
            catch (IllegalArgumentException e) {
                log.warn("Invalid $ref pointer: {}", ref, e);
                return new ResolvedRef(context, MAPPER.nullNode());
            }
        }

        // Handle external file reference (e.g.,
        // "../molecules/Base.json#/definitions/PersonalDetails")
        if (ref.contains(".json#/")) {
            return resolveExternalRef(ref);
        }

        log.warn("Unsupported $ref format: {}", ref);
        return new ResolvedRef(context, MAPPER.nullNode());
    }

    /**
     * Resolve an external file $ref. Format:
     * "relative/path/to/file.json#/definitions/DefinitionName"
     */
    private static ResolvedRef resolveExternalRef(String ref) {
        int hashIndex = ref.indexOf("#/");
        if (hashIndex < 0) {
            log.warn("External reference missing fragment: {}", ref);
            return new ResolvedRef(new DocContext(MAPPER.nullNode(), "external:invalid"), MAPPER.nullNode());
        }

        String relativeFilePath = ref.substring(0, hashIndex);
        String pointerExpr = ref.substring(hashIndex + 1); // Keep the '/' for JsonPointer

        // Try to resolve from file system first (for tests and file-based loading)
        File baseFile = currentSchemaFile.get();
        if (baseFile != null && baseFile.exists()) {
            try {
                Path basePath = baseFile.getParentFile().toPath();
                Path externalFilePath = basePath.resolve(relativeFilePath).normalize();
                String absolutePath = externalFilePath.toString();

                JsonNode externalSchema = externalSchemaCache.computeIfAbsent(absolutePath, path -> {
                    try {
                        File externalFile = new File(path);
                        if (!externalFile.exists()) {
                            log.warn("External schema file not found: {}", path);
                            return null;
                        }
                        return MAPPER.readTree(externalFile);
                    }
                    catch (IOException e) {
                        log.warn("Failed to load external schema: {} - {}", path, e.getMessage());
                        return null;
                    }
                });

                if (externalSchema != null) {
                    try {
                        return new ResolvedRef(new DocContext(externalSchema, absolutePath),
                                externalSchema.at(JsonPointer.compile(pointerExpr)));
                    }
                    catch (IllegalArgumentException e) {
                        log.warn("Invalid pointer in external ref: {}", ref, e);
                    }
                }
            }
            catch (Exception e) {
                log.debug("File-based resolution failed for {}: {}", ref, e.getMessage());
            }
        }

        // Try to resolve from classpath (for runtime loading)
        try {
            // Convert relative path to classpath resource path
            // Assuming schemas are under "classpath:schemas/"
            String classpathResource = resolveClasspathResource(relativeFilePath);
            if (classpathResource != null) {
                JsonNode externalSchema = externalSchemaCache.computeIfAbsent(classpathResource, resourcePath -> {
                    try {
                        Resource resource = resourceResolver.getResource(resourcePath);
                        if (resource.exists()) {
                            try (InputStream is = resource.getInputStream()) {
                                return MAPPER.readTree(is);
                            }
                        }
                        log.warn("Classpath resource not found: {}", resourcePath);
                        return null;
                    }
                    catch (IOException e) {
                        log.warn("Failed to load classpath resource: {} - {}", resourcePath, e.getMessage());
                        return null;
                    }
                });

                if (externalSchema != null) {
                    try {
                        return new ResolvedRef(new DocContext(externalSchema, classpathResource),
                                externalSchema.at(JsonPointer.compile(pointerExpr)));
                    }
                    catch (IllegalArgumentException e) {
                        log.warn("Invalid pointer in external ref: {}", ref, e);
                    }
                }
            }
        }
        catch (Exception e) {
            log.debug("Classpath resolution failed for {}: {}", ref, e.getMessage());
        }

        log.warn("Could not resolve external $ref: {}", ref);
        return new ResolvedRef(new DocContext(MAPPER.nullNode(), "external:unresolved"), MAPPER.nullNode());
    }

    private record DocContext(JsonNode root, String id) {
    }

    private record ResolvedRef(DocContext context, JsonNode node) {
    }

    private static String inferDocId(JsonNode rootSchema) {
        File baseFile = currentSchemaFile.get();
        if (baseFile != null && baseFile.exists()) {
            return baseFile.getAbsolutePath();
        }
        return "memory:" + System.identityHashCode(rootSchema);
    }

    /**
     * Convert a relative file path to a classpath resource path. Handles reference
     * patterns based on schema directory structure: - Root schemas in visaForms/
     * reference molecules/common with "../molecules/..." or "../common/..." - From
     * molecules/: "../common/..." -> "classpath:schemas/common/..."
     */
    private static String resolveClasspathResource(String relativePath) {
        String normalized = relativePath.replace("\\", "/");

        // Count and remove leading "../" segments
        while (normalized.startsWith("../")) {
            normalized = normalized.substring(3);
        }

        // Pattern: ../common/... -> schemas/common/...
        // Pattern: ../molecules/... -> schemas/molecules/...
        if (normalized.startsWith("common/") || normalized.startsWith("molecules/")) {
            return "classpath:schemas/" + normalized;
        }

        // Pattern: ../visaForms/... -> schemas/visaForms/...
        if (normalized.startsWith("visaForms/")) {
            return "classpath:schemas/" + normalized;
        }

        // Default: try as-is under schemas/
        return "classpath:schemas/" + normalized;
    }

    /**
     * Merge two schema nodes. Object fields are merged recursively. Arrays are overridden
     * by the right node. Scalar fields are overridden by the right node. Left node is
     * mutated and returned.
     */
    private static ObjectNode mergeNodes(ObjectNode left, ObjectNode right) {
        if (right == null)
            return left;
        Iterator<String> it = right.fieldNames();
        while (it.hasNext()) {
            String key = it.next();
            JsonNode rightVal = right.get(key);
            JsonNode leftVal = left.get(key);

            if (leftVal != null && leftVal.isObject() && rightVal.isObject()) {
                left.set(key, mergeNodes((ObjectNode) leftVal, (ObjectNode) rightVal));
            }
            else {
                left.set(key, rightVal);
            }
        }
        return left;
    }

    /**
     * Remove irrelevant keywords from the schema fragment, recursively.
     */
    private static ObjectNode stripIrrelevant(JsonNode node) {
        if (node == null || node.isMissingNode())
            return MAPPER.createObjectNode();
        if (!node.isObject())
            return MAPPER.createObjectNode().set("value", node);

        ObjectNode src = (ObjectNode) node;
        ObjectNode out = MAPPER.createObjectNode();

        Iterator<String> it = src.fieldNames();
        while (it.hasNext()) {
            String key = it.next();
            if (IRRELEVANT_KEYS.contains(key))
                continue;
            // Drop vendor extensions like x-*
            if (isVendorExtension(key))
                continue;

            JsonNode val = src.get(key);
            if (val == null || val.isNull())
                continue;

            if (val.isObject()) {
                out.set(key, stripIrrelevant(val));
            }
            else if (val.isArray()) {
                ArrayNode arr = MAPPER.createArrayNode();
                for (JsonNode elem : val) {
                    if (elem.isObject())
                        arr.add(stripIrrelevant(elem));
                    else
                        arr.add(elem);
                }
                out.set(key, arr);
            }
            else {
                out.set(key, val);
            }
        }
        return out;
    }

    /**
     * Reduce a resolved schema fragment to only the structural field keys.
     */
    private static ObjectNode stripToFieldsOnly(JsonNode node) {
        if (node == null || node.isMissingNode())
            return MAPPER.createObjectNode();
        if (!node.isObject())
            return MAPPER.createObjectNode();

        ObjectNode src = (ObjectNode) node;
        ObjectNode out = MAPPER.createObjectNode();

        Iterator<String> it = src.fieldNames();
        while (it.hasNext()) {
            String key = it.next();
            if (!FIELDS_ONLY_ALLOWED_KEYS.contains(key))
                continue;

            JsonNode val = src.get(key);
            if (val == null || val.isNull())
                continue;

            if ("properties".equals(key) && val.isObject()) {
                ObjectNode props = MAPPER.createObjectNode();
                Iterator<String> names = val.fieldNames();
                while (names.hasNext()) {
                    String name = names.next();
                    JsonNode sub = val.get(name);
                    // Recursively strip children
                    ObjectNode cleaned = stripToFieldsOnly(sub);
                    props.set(name, cleaned);
                }
                out.set("properties", props);
            }
            else if ("items".equals(key)) {
                if (val.isObject()) {
                    out.set("items", stripToFieldsOnly(val));
                }
                else if (val.isArray()) {
                    ArrayNode arr = MAPPER.createArrayNode();
                    for (JsonNode elem : val) {
                        if (elem.isObject())
                            arr.add(stripToFieldsOnly(elem));
                    }
                    out.set("items", arr);
                }
            }
            else {
                out.set(key, val);
            }
        }
        return out;
    }

    private static boolean isVendorExtension(String key) {
        return key != null && key.startsWith("x-");
    }

    /**
     * Convert any JsonNode to an ObjectNode copy (scalars/arrays become wrapped objects).
     */
    private static ObjectNode objectCopy(JsonNode node) {
        if (node == null || node.isMissingNode())
            return MAPPER.createObjectNode();
        if (node.isObject())
            return ((ObjectNode) node).deepCopy();
        ObjectNode wrapper = MAPPER.createObjectNode();
        wrapper.set("value", node.deepCopy());
        return wrapper;
    }

    /**
     * Normalize path string into tokens. Supported separators: '/', '.' and spaces around
     * '/'. Example inputs: "applicationDetails", "identityDocuments.passport",
     * "identityDocuments/passport".
     */
    private static List<String> normalizePath(String path) {
        String cleaned = path.trim();
        // Replace whitespace-slash-whitespace with '/'
        cleaned = cleaned.replaceAll("\\s*/\\s*", "/");
        // If no slash, split by '.'
        if (!cleaned.contains("/")) {
            return Arrays.asList(cleaned.split("\\."));
        }
        // For each slash token, also split inner dot
        List<String> out = new ArrayList<>();
        for (String part : cleaned.split("/")) {
            if (part.contains("."))
                out.addAll(Arrays.asList(part.split("\\.")));
            else
                out.add(part);
        }
        return out;
    }

}
