package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Utility methods for merging OCR extracted data into profile structures while respecting
 * the active profile schema. Any keys not defined in the schema are ignored.
 */
public final class ProfileSchemaMergeUtils {

    private ProfileSchemaMergeUtils() {
    }

    /**
     * Merges incoming data into base profile using schema validation. This overload
     * defaults to allowOverwrite=true for backward compatibility.
     */
    public static Map<String, Object> mergeUsingSchema(Map<String, Object> base, Map<String, Object> incoming,
            JsonNode schemaRoot, ObjectMapper objectMapper) {
        return mergeUsingSchema(base, incoming, schemaRoot, objectMapper, true);
    }

    /**
     * Merges incoming data into base profile using schema validation.
     * @param base the existing profile data (baseline)
     * @param incoming the new data to merge
     * @param schemaRoot the JSON schema for field validation
     * @param objectMapper Jackson ObjectMapper for deep copying
     * @param allowOverwrite if true, incoming values can overwrite existing non-empty
     * values; if false, existing non-empty values are preserved (for low-priority
     * documents)
     * @return the merged profile data
     */
    public static Map<String, Object> mergeUsingSchema(Map<String, Object> base, Map<String, Object> incoming,
            JsonNode schemaRoot, ObjectMapper objectMapper, boolean allowOverwrite) {
        if (incoming == null || incoming.isEmpty()) {
            return base != null ? deepCopyMap(base, objectMapper) : new LinkedHashMap<>();
        }

        Map<String, Object> result = base != null ? deepCopyMap(base, objectMapper) : new LinkedHashMap<>();
        mergeInto(result, incoming, schemaRoot, "", objectMapper, allowOverwrite);
        return result;
    }

    @SuppressWarnings("unchecked")
    private static void mergeInto(Map<String, Object> target, Map<String, Object> incoming, JsonNode schemaRoot,
            String basePath, ObjectMapper mapper, boolean allowOverwrite) {
        incoming.forEach((key, value) -> {
            String currentPath = basePath.isEmpty() ? key : basePath + "." + key;
            if (!isPathDefined(schemaRoot, currentPath)) {
                return;
            }

            if (value instanceof Map<?, ?> valueMap) {
                Map<String, Object> existing = target.containsKey(key)
                        && target.get(key) instanceof Map<?, ?> existingMap
                                ? deepCopyMap((Map<String, Object>) existingMap, mapper) : new LinkedHashMap<>();

                mergeInto(existing, (Map<String, Object>) valueMap, schemaRoot, currentPath, mapper, allowOverwrite);
                target.put(key, existing);
            }
            else if (value instanceof List<?> listValue) {
                String itemPath = currentPath + "[0]";
                if (!isPathDefined(schemaRoot, itemPath)) {
                    return;
                }

                List<Object> mergedList = new ArrayList<>(listValue.size());
                for (Object item : listValue) {
                    if (item instanceof Map<?, ?> itemMap) {
                        Map<String, Object> child = new LinkedHashMap<>();
                        mergeInto(child, (Map<String, Object>) itemMap, schemaRoot, itemPath, mapper, allowOverwrite);
                        if (!child.isEmpty()) {
                            mergedList.add(child);
                        }
                    }
                    else {
                        mergedList.add(deepCopy(item, mapper));
                    }
                }
                if (!mergedList.isEmpty()) {
                    target.put(key, mergedList);
                }
            }
            else {
                // Scalar value merge logic with priority support
                if (allowOverwrite) {
                    // High priority document: always overwrite (unless incoming is empty)
                    if (!DeepUnionMergeUtils.isEffectivelyEmpty(value)) {
                        target.put(key, deepCopy(value, mapper));
                    }
                }
                else {
                    // Low priority document: only fill empty fields, never overwrite
                    // existing values
                    Object existingValue = target.get(key);
                    if (DeepUnionMergeUtils.isEffectivelyEmpty(existingValue)
                            && !DeepUnionMergeUtils.isEffectivelyEmpty(value)) {
                        target.put(key, deepCopy(value, mapper));
                    }
                }
            }
        });
    }

    private static boolean isPathDefined(JsonNode schemaRoot, String path) {
        if (schemaRoot == null || path == null || path.isBlank()) {
            return true; // without schema we accept all fields
        }
        ObjectNode node = JsonSchemaResolver.resolveFieldsOnlyAtPath(schemaRoot, path);
        return node != null && !node.isEmpty();
    }

    private static Map<String, Object> deepCopyMap(Map<String, Object> source, ObjectMapper mapper) {
        if (source == null) {
            return new LinkedHashMap<>();
        }
        return mapper.convertValue(source, LinkedHashMap.class);
    }

    private static Object deepCopy(Object value, ObjectMapper mapper) {
        if (value == null) {
            return null;
        }
        return mapper.convertValue(value, Object.class);
    }

}
