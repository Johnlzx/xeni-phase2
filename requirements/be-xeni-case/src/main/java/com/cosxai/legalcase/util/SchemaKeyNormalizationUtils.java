package com.cosxai.legalcase.util;

import com.cosxai.legalcase.schema.ComposedSchema;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

/**
 * Normalizes OCR-extracted data keys to match schema property names. LLM/AI extraction
 * sometimes returns keys with wrong casing (e.g., "postcode" instead of "postCode"). This
 * utility builds a case-insensitive lookup from the schema and recursively remaps data
 * keys to their canonical form.
 */
@Slf4j
public final class SchemaKeyNormalizationUtils {

    private SchemaKeyNormalizationUtils() {
    }

    /**
     * Build a case-insensitive canonical key mapping from all schema property names.
     * Collects property names from root properties and all definitions (recursively
     * through properties, allOf items, and array items).
     * @param schema The composed schema
     * @return Map where key = lowercase property name, value = canonical property name
     */
    @SuppressWarnings("unchecked")
    public static Map<String, String> buildCanonicalKeyMap(ComposedSchema schema) {
        var canonicalMap = new HashMap<String, String>();

        // Collect from root properties
        collectPropertyNames(schema.getProperties(), canonicalMap);

        // Collect from all definitions
        for (var entry : schema.getDefinitions().entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> defMap) {
                collectPropertyNamesDeep((Map<String, Object>) defMap, canonicalMap, new HashSet<>());
            }
        }

        return canonicalMap;
    }

    /**
     * Recursively normalize data map keys to match schema property names.
     * @param data The OCR-extracted data with potentially mismatched keys
     * @param canonicalKeyMap Case-insensitive key mapping from
     * {@link #buildCanonicalKeyMap}
     * @return New map with normalized keys (values unchanged)
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> normalizeKeys(Map<String, Object> data, Map<String, String> canonicalKeyMap) {
        if (data == null) {
            return null;
        }

        var normalized = new LinkedHashMap<String, Object>();
        for (var entry : data.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            // Look up canonical key
            String canonical = canonicalKeyMap.get(key.toLowerCase(Locale.ROOT));
            String normalizedKey = canonical != null ? canonical : key;

            if (!normalizedKey.equals(key)) {
                log.debug("Normalized key '{}' -> '{}'", key, normalizedKey);
            }

            // Recurse into nested structures
            if (value instanceof Map<?, ?> mapValue) {
                normalized.put(normalizedKey, normalizeKeys((Map<String, Object>) mapValue, canonicalKeyMap));
            }
            else if (value instanceof List<?> listValue) {
                normalized.put(normalizedKey, normalizeList(listValue, canonicalKeyMap));
            }
            else {
                normalized.put(normalizedKey, value);
            }
        }

        return normalized;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> normalizeList(List<?> list, Map<String, String> canonicalKeyMap) {
        var normalized = new ArrayList<Object>(list.size());
        for (var item : list) {
            if (item instanceof Map<?, ?> mapItem) {
                normalized.add(normalizeKeys((Map<String, Object>) mapItem, canonicalKeyMap));
            }
            else {
                normalized.add(item);
            }
        }
        return normalized;
    }

    /**
     * Collect property names from a properties map into the canonical key map.
     */
    private static void collectPropertyNames(Map<String, Object> properties, Map<String, String> canonicalMap) {
        if (properties == null) {
            return;
        }
        for (String propName : properties.keySet()) {
            canonicalMap.putIfAbsent(propName.toLowerCase(Locale.ROOT), propName);
        }
    }

    /**
     * Recursively collect property names from a schema node, handling nested properties,
     * allOf items, and array items.
     */
    @SuppressWarnings("unchecked")
    private static void collectPropertyNamesDeep(Map<String, Object> schemaNode, Map<String, String> canonicalMap,
            Set<String> visited) {
        // Avoid infinite loops on circular references
        int identity = System.identityHashCode(schemaNode);
        if (visited.contains(String.valueOf(identity))) {
            return;
        }
        visited.add(String.valueOf(identity));

        // Direct properties
        if (schemaNode.get("properties") instanceof Map<?, ?> props) {
            collectPropertyNames((Map<String, Object>) props, canonicalMap);

            // Recurse into each property definition
            for (var propValue : ((Map<String, Object>) props).values()) {
                if (propValue instanceof Map<?, ?> propDef) {
                    collectPropertyNamesDeep((Map<String, Object>) propDef, canonicalMap, visited);
                }
            }
        }

        // allOf items
        if (schemaNode.get("allOf") instanceof List<?> allOfList) {
            for (var item : allOfList) {
                if (item instanceof Map<?, ?> itemMap) {
                    collectPropertyNamesDeep((Map<String, Object>) itemMap, canonicalMap, visited);
                }
            }
        }

        // Array items
        if (schemaNode.get("items") instanceof Map<?, ?> itemsDef) {
            collectPropertyNamesDeep((Map<String, Object>) itemsDef, canonicalMap, visited);
        }
    }

}
