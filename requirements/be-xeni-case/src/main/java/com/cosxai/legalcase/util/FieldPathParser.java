package com.cosxai.legalcase.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enhanced field path parser that supports array indexing and nested object navigation.
 *
 * Supported path formats: - Simple fields: "firstName", "email" - Nested objects:
 * "personalDetails.firstName", "contact.address.street" - Array indexing:
 * "addresses[0].street", "contacts[1].email" - Complex nesting:
 * "applicationDetails.employment[0].skills[2]" - Mixed notation:
 * "personalDetails.addresses[1].details.zipCode"
 */
public class FieldPathParser {

    private static final Pattern FIELD_PATTERN = Pattern.compile("([^\\[\\]]+)(?:\\[(\\d+)\\])?");

    /**
     * Represents a single segment in a field path
     */
    public static class PathSegment {

        private final String fieldName;

        private final Integer arrayIndex;

        private final boolean isArrayAccess;

        public PathSegment(String fieldName, Integer arrayIndex) {
            this.fieldName = fieldName;
            this.arrayIndex = arrayIndex;
            this.isArrayAccess = arrayIndex != null;
        }

        public String getFieldName() {
            return fieldName;
        }

        public Integer getArrayIndex() {
            return arrayIndex;
        }

        public boolean isArrayAccess() {
            return isArrayAccess;
        }

        @Override
        public String toString() {
            return isArrayAccess ? fieldName + "[" + arrayIndex + "]" : fieldName;
        }

    }

    /**
     * Parse a field path into segments supporting array indexing.
     *
     * Examples: - "firstName" → [PathSegment(firstName, null)] - "addresses[0].street" →
     * [PathSegment(addresses, 0), PathSegment(street, null)] - "contacts[1].phones[0]" →
     * [PathSegment(contacts, 1), PathSegment(phones, 0)]
     * @param fieldPath The field path to parse
     * @return List of path segments
     * @throws IllegalArgumentException if path format is invalid
     */
    public static List<PathSegment> parse(String fieldPath) {
        if (fieldPath == null || fieldPath.trim().isEmpty()) {
            throw new IllegalArgumentException("Field path cannot be null or empty");
        }

        String[] parts = fieldPath.split("\\.");
        List<PathSegment> segments = new ArrayList<>();

        for (String part : parts) {
            Matcher matcher = FIELD_PATTERN.matcher(part.trim());
            if (!matcher.matches()) {
                throw new IllegalArgumentException("Invalid field path segment: " + part);
            }

            String fieldName = matcher.group(1);
            String indexStr = matcher.group(2);
            Integer arrayIndex = null;

            if (indexStr != null) {
                try {
                    arrayIndex = Integer.parseInt(indexStr);
                    if (arrayIndex < 0) {
                        throw new IllegalArgumentException("Array index must be non-negative: " + arrayIndex);
                    }
                }
                catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Invalid array index: " + indexStr);
                }
            }

            segments.add(new PathSegment(fieldName, arrayIndex));
        }

        return segments;
    }

    /**
     * Navigate to a value using the parsed field path.
     * @param data Root data object (Map or List)
     * @param fieldPath Field path string
     * @return The value at the specified path, or null if not found
     */
    @SuppressWarnings("unchecked")
    public static Object getValue(Object data, String fieldPath) {
        if (data == null) {
            return null;
        }

        List<PathSegment> segments = parse(fieldPath);
        Object current = data;

        for (PathSegment segment : segments) {
            if (current == null) {
                return null;
            }

            if (segment.isArrayAccess()) {
                // Handle array access: field[index]
                if (current instanceof Map) {
                    Object arrayField = ((Map<String, Object>) current).get(segment.getFieldName());
                    if (arrayField instanceof List) {
                        List<Object> list = (List<Object>) arrayField;
                        int index = segment.getArrayIndex();
                        if (index >= 0 && index < list.size()) {
                            current = list.get(index);
                        }
                        else {
                            return null; // Index out of bounds
                        }
                    }
                    else {
                        return null; // Field is not an array
                    }
                }
                else {
                    return null; // Current object is not a Map
                }
            }
            else {
                // Handle regular field access
                if (current instanceof Map) {
                    current = ((Map<String, Object>) current).get(segment.getFieldName());
                }
                else {
                    return null; // Cannot access field on non-Map object
                }
            }
        }

        return current;
    }

    /**
     * Set a value using the parsed field path, creating intermediate objects as needed.
     * @param data Root data object (must be a Map)
     * @param fieldPath Field path string
     * @param value Value to set
     * @throws IllegalArgumentException if path is invalid or operation is not supported
     */
    @SuppressWarnings("unchecked")
    public static void setValue(Map<String, Object> data, String fieldPath, Object value) {
        if (data == null) {
            throw new IllegalArgumentException("Root data cannot be null");
        }

        List<PathSegment> segments = parse(fieldPath);
        if (segments.isEmpty()) {
            throw new IllegalArgumentException("Field path cannot be empty");
        }

        // Navigate to the parent of the target field
        Object current = data;
        for (int i = 0; i < segments.size() - 1; i++) {
            PathSegment segment = segments.get(i);
            current = navigateToSegment(current, segment, true);
        }

        // Set the final value
        PathSegment finalSegment = segments.get(segments.size() - 1);
        setValueAtSegment(current, finalSegment, value);
    }

    @SuppressWarnings("unchecked")
    private static Object navigateToSegment(Object current, PathSegment segment, boolean createIfMissing) {
        if (current == null) {
            throw new IllegalArgumentException("Cannot navigate through null object");
        }

        if (!(current instanceof Map)) {
            throw new IllegalArgumentException("Cannot navigate through non-Map object at segment: " + segment);
        }

        Map<String, Object> currentMap = (Map<String, Object>) current;

        if (segment.isArrayAccess()) {
            // Handle array access: field[index]
            String fieldName = segment.getFieldName();
            Object arrayField = currentMap.get(fieldName);

            if (arrayField == null && createIfMissing) {
                // Create new array if it doesn't exist
                arrayField = new ArrayList<>();
                currentMap.put(fieldName, arrayField);
            }

            if (!(arrayField instanceof List)) {
                throw new IllegalArgumentException("Field " + fieldName + " is not an array");
            }

            List<Object> list = (List<Object>) arrayField;
            int index = segment.getArrayIndex();

            // Extend array if necessary
            while (list.size() <= index && createIfMissing) {
                list.add(new HashMap<String, Object>());
            }

            if (index >= 0 && index < list.size()) {
                return list.get(index);
            }
            else {
                throw new IllegalArgumentException("Array index out of bounds: " + index);
            }
        }
        else {
            // Handle regular field access
            String fieldName = segment.getFieldName();
            Object fieldValue = currentMap.get(fieldName);

            if (fieldValue == null && createIfMissing) {
                fieldValue = new HashMap<String, Object>();
                currentMap.put(fieldName, fieldValue);
            }

            return fieldValue;
        }
    }

    @SuppressWarnings("unchecked")
    private static void setValueAtSegment(Object current, PathSegment segment, Object value) {
        if (current == null) {
            throw new IllegalArgumentException("Cannot set value on null object");
        }

        if (!(current instanceof Map)) {
            throw new IllegalArgumentException("Cannot set value on non-Map object");
        }

        Map<String, Object> currentMap = (Map<String, Object>) current;

        if (segment.isArrayAccess()) {
            // Handle array element assignment: field[index] = value
            String fieldName = segment.getFieldName();
            Object arrayField = currentMap.get(fieldName);

            if (arrayField == null) {
                arrayField = new ArrayList<>();
                currentMap.put(fieldName, arrayField);
            }

            if (!(arrayField instanceof List)) {
                throw new IllegalArgumentException("Field " + fieldName + " is not an array");
            }

            List<Object> list = (List<Object>) arrayField;
            int index = segment.getArrayIndex();

            // Extend array if necessary
            while (list.size() <= index) {
                list.add(null);
            }

            list.set(index, value);
        }
        else {
            // Handle regular field assignment: field = value
            currentMap.put(segment.getFieldName(), value);
        }
    }

    /**
     * Validate if a field path is syntactically correct.
     * @param fieldPath Field path to validate
     * @return true if valid, false otherwise
     */
    public static boolean isValidPath(String fieldPath) {
        try {
            parse(fieldPath);
            return true;
        }
        catch (IllegalArgumentException e) {
            return false;
        }
    }

}