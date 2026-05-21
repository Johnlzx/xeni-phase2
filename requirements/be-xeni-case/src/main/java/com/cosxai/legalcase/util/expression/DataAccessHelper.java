package com.cosxai.legalcase.util.expression;

import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;

/**
 * Utility class for accessing nested data structures in JSON Schema validation context.
 *
 * Provides methods to safely navigate nested maps and retrieve values using dot notation
 * paths. Thread-safe as all methods are static and stateless.
 */
@Slf4j
public final class DataAccessHelper {

    private DataAccessHelper() {
        // Utility class, prevent instantiation
    }

    /**
     * Get a nested field value using dot notation path (e.g., "australia.visits"). Tries
     * current context first, then falls back to root context.
     * @param fieldPath the dot-separated path to the field
     * @param currentData the current context data
     * @param rootData the root data object
     * @return the field value, or null if not found
     */
    @SuppressWarnings("unchecked")
    public static Object getNestedValue(String fieldPath, Map<String, Object> currentData,
            Map<String, Object> rootData) {
        if (fieldPath == null || fieldPath.isBlank()) {
            return null;
        }

        String[] parts = fieldPath.split("\\.");

        // Try current context first
        Object value = traversePath(parts, currentData);
        if (value != null) {
            return value;
        }

        // Fallback to root context
        return traversePath(parts, rootData);
    }

    /**
     * Traverse a path through nested maps.
     * @param pathParts the path parts (e.g., ["australia", "visits"])
     * @param data the starting data object
     * @return the value at the path, or null if not found
     */
    @SuppressWarnings("unchecked")
    public static Object traversePath(String[] pathParts, Map<String, Object> data) {
        if (data == null || pathParts == null || pathParts.length == 0) {
            return null;
        }

        Object current = data;
        for (String part : pathParts) {
            if (current instanceof Map) {
                current = ((Map<String, Object>) current).get(part);
                if (current == null) {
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
     * Get the length of an array field, supporting nested paths.
     * @param fieldPath the path to the array field
     * @param currentData the current context data
     * @param rootData the root data object
     * @return the array length, or 0 if not found or not an array
     */
    @SuppressWarnings("unchecked")
    public static int getArrayLength(String fieldPath, Map<String, Object> currentData, Map<String, Object> rootData) {
        Object value = getNestedValue(fieldPath, currentData, rootData);

        if (value == null) {
            log.debug("Field path '{}' not found or is null", fieldPath);
            return 0;
        }

        if (value instanceof List) {
            int length = ((List<?>) value).size();
            log.debug("len({}): {}", fieldPath, length);
            return length;
        }

        log.debug("Field path '{}' is not a list, type: {}", fieldPath, value.getClass().getSimpleName());
        return 0;
    }

    /**
     * Safely get a field value from current data, with fallback to root data.
     * @param fieldName the field name (single level, no dots)
     * @param currentData the current context data
     * @param rootData the root data object
     * @return the field value, or null if not found
     */
    public static Object getFieldValue(String fieldName, Map<String, Object> currentData,
            Map<String, Object> rootData) {
        // First try current context
        Object value = currentData.get(fieldName);
        if (value != null) {
            return value;
        }

        // Fallback to root context
        return rootData.get(fieldName);
    }

}
