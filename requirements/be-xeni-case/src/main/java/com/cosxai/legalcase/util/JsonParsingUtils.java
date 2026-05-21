package com.cosxai.legalcase.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON parsing utilities for handling AI service responses Provides safe type conversion
 * methods to handle various data types returned by AI services (strings, numbers,
 * percentages, etc.)
 */
@Slf4j
@Component
public class JsonParsingUtils {

    private static ObjectMapper staticObjectMapper;

    /**
     * Inject the global ObjectMapper and set it to static field for static method access
     */
    @Autowired
    public void setObjectMapper(ObjectMapper objectMapper) {
        JsonParsingUtils.staticObjectMapper = objectMapper;
    }

    /**
     * Safely convert an object to string, handling various data types Useful for parsing
     * JSON values that might be strings or numbers
     * @param value The value to convert to string
     * @return String representation of the value, or null if value is null
     */
    public static String convertToString(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String) {
            return (String) value;
        }
        if (value instanceof Number) {
            return value.toString();
        }
        // For any other type, convert to string
        return String.valueOf(value);
    }

    /**
     * Safely parse confidence value as Double (0.0 to 1.0) Handles numeric values,
     * percentage strings, and null values
     * @param value The confidence value to parse
     * @return Double between 0.0 and 1.0, or 0.0 if parsing fails
     */
    public static Double parseConfidenceAsDouble(Object value) {
        if (value == null) {
            return 0.0;
        }

        if (value instanceof Number) {
            double numValue = ((Number) value).doubleValue();
            return normalizeConfidence(numValue);
        }

        if (value instanceof String) {
            try {
                String cleanStr = cleanPercentageString((String) value);
                double numValue = Double.parseDouble(cleanStr);
                return normalizeConfidence(numValue);
            }
            catch (NumberFormatException e) {
                log.warn("Failed to parse confidence value as Double: {}, using default 0.0", value);
                return 0.0;
            }
        }

        // For any other type, try to convert to string first
        return parseConfidenceAsDouble(String.valueOf(value));
    }

    /**
     * Safely parse confidence value as BigDecimal (0.0 to 1.0) Handles numeric values,
     * percentage strings, and null values
     * @param value The confidence value to parse
     * @return BigDecimal between 0.0 and 1.0, or 0.0 if parsing fails
     */
    public static BigDecimal parseConfidenceAsBigDecimal(Object value) {
        Double doubleValue = parseConfidenceAsDouble(value);
        return BigDecimal.valueOf(doubleValue);
    }

    /**
     * Safely parse integer value from JSON
     * @param value The value to parse
     * @param defaultValue Default value if parsing fails
     * @return Integer value or default
     */
    public static Integer parseInteger(Object value, Integer defaultValue) {
        if (value == null) {
            return defaultValue;
        }

        if (value instanceof Number) {
            return ((Number) value).intValue();
        }

        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            }
            catch (NumberFormatException e) {
                log.warn("Failed to parse integer value: {}, using default: {}", value, defaultValue);
                return defaultValue;
            }
        }

        log.warn("Cannot parse integer from type: {}, using default: {}", value.getClass().getSimpleName(),
                defaultValue);
        return defaultValue;
    }

    /**
     * Safely parse double value from JSON
     * @param value The value to parse
     * @param defaultValue Default value if parsing fails
     * @return Double value or default
     */
    public static Double parseDouble(Object value, Double defaultValue) {
        if (value == null) {
            return defaultValue;
        }

        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }

        if (value instanceof String) {
            try {
                return Double.parseDouble(((String) value).trim());
            }
            catch (NumberFormatException e) {
                log.warn("Failed to parse double value: {}, using default: {}", value, defaultValue);
                return defaultValue;
            }
        }

        log.warn("Cannot parse double from type: {}, using default: {}", value.getClass().getSimpleName(),
                defaultValue);
        return defaultValue;
    }

    /**
     * Safely parse boolean value from JSON
     * @param value The value to parse
     * @param defaultValue Default value if parsing fails
     * @return Boolean value or default
     */
    public static Boolean parseBoolean(Object value, Boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }

        if (value instanceof Boolean) {
            return (Boolean) value;
        }

        if (value instanceof String) {
            String str = ((String) value).trim().toLowerCase();
            if ("true".equals(str) || "yes".equals(str) || "1".equals(str)) {
                return true;
            }
            else if ("false".equals(str) || "no".equals(str) || "0".equals(str)) {
                return false;
            }
        }

        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }

        log.warn("Cannot parse boolean from value: {}, using default: {}", value, defaultValue);
        return defaultValue;
    }

    /**
     * Safely get string value from map
     * @param map The map to get value from
     * @param key The key to look up
     * @return String value or null
     */
    public static String getStringValue(Map<String, Object> map, String key) {
        if (map == null || key == null) {
            return null;
        }
        return convertToString(map.get(key));
    }

    /**
     * Safely get integer value from map
     * @param map The map to get value from
     * @param key The key to look up
     * @param defaultValue Default value if not found or parsing fails
     * @return Integer value or default
     */
    public static Integer getIntegerValue(Map<String, Object> map, String key, Integer defaultValue) {
        if (map == null || key == null) {
            return defaultValue;
        }
        return parseInteger(map.get(key), defaultValue);
    }

    /**
     * Safely get double value from map
     * @param map The map to get value from
     * @param key The key to look up
     * @param defaultValue Default value if not found or parsing fails
     * @return Double value or default
     */
    public static Double getDoubleValue(Map<String, Object> map, String key, Double defaultValue) {
        if (map == null || key == null) {
            return defaultValue;
        }
        return parseDouble(map.get(key), defaultValue);
    }

    /**
     * Safely get boolean value from map
     * @param map The map to get value from
     * @param key The key to look up
     * @param defaultValue Default value if not found or parsing fails
     * @return Boolean value or default
     */
    public static Boolean getBooleanValue(Map<String, Object> map, String key, Boolean defaultValue) {
        if (map == null || key == null) {
            return defaultValue;
        }
        return parseBoolean(map.get(key), defaultValue);
    }

    /**
     * Safely get confidence value from map as Double
     * @param map The map to get value from
     * @param key The key to look up
     * @return Confidence value between 0.0 and 1.0, or 0.0 if not found
     */
    public static Double getConfidenceValue(Map<String, Object> map, String key) {
        if (map == null || key == null) {
            return 0.0;
        }
        return parseConfidenceAsDouble(map.get(key));
    }

    /**
     * Safely cast to List<Map<String, Object>> for nested JSON structures
     * @param value The value to cast
     * @return List of maps or empty list if casting fails
     */
    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> castToListOfMaps(Object value) {
        if (value instanceof List) {
            try {
                return (List<Map<String, Object>>) value;
            }
            catch (ClassCastException e) {
                log.warn("Failed to cast to List<Map<String, Object>>: {}", e.getMessage());
            }
        }
        return List.of(); // Return empty list instead of null
    }

    /**
     * Safely cast to Map<String, Object> for JSON objects
     * @param value The value to cast
     * @return Map or empty map if casting fails
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> castToMap(Object value) {
        if (value instanceof Map) {
            try {
                return (Map<String, Object>) value;
            }
            catch (ClassCastException e) {
                log.warn("Failed to cast to Map<String, Object>: {}", e.getMessage());
            }
        }
        return Map.of(); // Return empty map instead of null
    }

    /**
     * Check if extracted data is empty or contains only irrelevant values This method
     * determines whether document data is meaningful enough to include in processing
     * @param metadata The metadata map to check
     * @return true if the data is empty or contains only empty/null values
     */
    public static boolean isExtractedDataEmpty(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return true;
        }

        // Check if all values are empty, null, or contain only whitespace
        return metadata.values().stream().allMatch(value -> {
            if (value == null) {
                return true;
            }
            if (value instanceof String) {
                return ((String) value).trim().isEmpty();
            }
            if (value instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> nestedMap = (Map<String, Object>) value;
                return isExtractedDataEmpty(nestedMap);
            }
            if (value instanceof List) {
                List<?> list = (List<?>) value;
                return list.isEmpty();
            }
            // For other types (numbers, booleans), consider them as meaningful data
            return false;
        });
    }

    /**
     * Check if extracted data is empty or contains only irrelevant values This method
     * determines whether JSON string data is meaningful enough to include in processing
     * Handles cases like "{}", "[]", "", null, and JSON strings with only empty values
     * @param jsonData The JSON string to check
     * @return true if the data is null, empty, or contains only empty/null values
     */
    public static boolean isExtractedDataEmpty(String jsonData) {
        if (jsonData == null || jsonData.trim().isEmpty()) {
            return true;
        }

        String trimmed = jsonData.trim();

        // Check for empty JSON objects and arrays
        if ("{}".equals(trimmed) || "[]".equals(trimmed)) {
            return true;
        }

        try {
            ObjectMapper objectMapper = new ObjectMapper();

            // Try to parse as JSON object
            if (trimmed.startsWith("{")) {
                Map<String, Object> map = objectMapper.readValue(trimmed, new TypeReference<Map<String, Object>>() {
                });
                return isExtractedDataEmpty(map);
            }

            // Try to parse as JSON array
            if (trimmed.startsWith("[")) {
                List<Object> list = objectMapper.readValue(trimmed, new TypeReference<List<Object>>() {
                });
                return list.isEmpty();
            }

            // For non-JSON strings, consider empty if only whitespace
            return trimmed.isEmpty();

        }
        catch (JsonProcessingException e) {
            log.warn("Failed to parse JSON string: {}, treating as non-empty string", jsonData);
            // If it's not valid JSON, treat as regular string
            return trimmed.isEmpty();
        }
    }

    /**
     * Clean empty values from data map recursively Removes fields with empty strings,
     * null values, empty collections, and empty objects
     * @param data The data map to clean
     * @return A new map with empty values removed, or null if input is null
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> cleanEmptyValues(Map<String, Object> data) {
        if (data == null) {
            return null;
        }

        Map<String, Object> cleaned = new HashMap<>();

        for (Map.Entry<String, Object> entry : data.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (value == null) {
                // Skip null values
                continue;
            }

            if (value instanceof String) {
                String stringValue = (String) value;
                // Only keep non-empty strings (after trimming whitespace)
                if (stringValue != null && !stringValue.trim().isEmpty()) {
                    cleaned.put(key, stringValue.trim());
                }
            }
            else if (value instanceof Map) {
                // Recursively clean nested objects
                Map<String, Object> cleanedNested = cleanEmptyValues((Map<String, Object>) value);
                if (cleanedNested != null && !cleanedNested.isEmpty()) {
                    cleaned.put(key, cleanedNested);
                }
            }
            else if (value instanceof List) {
                // Clean lists by removing empty elements
                List<Object> originalList = (List<Object>) value;
                List<Object> cleanedList = originalList.stream().filter(item -> {
                    if (item == null)
                        return false;
                    if (item instanceof String) {
                        return !((String) item).trim().isEmpty();
                    }
                    if (item instanceof Map) {
                        Map<String, Object> cleanedMap = cleanEmptyValues((Map<String, Object>) item);
                        return cleanedMap != null && !cleanedMap.isEmpty();
                    }
                    return true; // Keep other types
                }).toList();

                if (!cleanedList.isEmpty()) {
                    cleaned.put(key, cleanedList);
                }
            }
            else {
                // Keep all other types as-is (numbers, booleans, etc.)
                cleaned.put(key, value);
            }
        }

        return cleaned;
    }

    // ========== PRIVATE HELPER METHODS ==========

    /**
     * Clean percentage string by removing % symbols and whitespace
     */
    private static String cleanPercentageString(String value) {
        if (value == null) {
            return "0";
        }
        return value.replaceAll("[%\\s]", "");
    }

    /**
     * Normalize confidence value to 0.0-1.0 range If value > 1, assume it's a percentage
     * and convert to decimal
     */
    private static double normalizeConfidence(double value) {
        // If value is greater than 1, assume it's a percentage and convert to decimal
        if (value > 1.0) {
            value = value / 100.0;
        }

        // Clamp between 0 and 1
        return Math.max(0.0, Math.min(1.0, value));
    }

    /**
     * Deep copy a Map structure using Jackson serialization This prevents pollution of
     * the original profileData when discovering missing fields
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> deepCopy(Map<String, Object> original) {
        if (original == null) {
            return null;
        }

        try {
            // Use the global ObjectMapper configured in JacksonConfig
            String json = staticObjectMapper.writeValueAsString(original);
            return staticObjectMapper.readValue(json, HashMap.class);
        }
        catch (Exception e) {
            log.warn("Failed to deep copy using Jackson, falling back to shallow copy", e);
            // Fallback to shallow copy if Jackson fails
            return new HashMap<>(original);
        }
    }

    /**
     * Extract valid JSON from potentially malformed LLM response. Handles common issues
     * like markdown code blocks, text before/after JSON.
     * @param response The raw response string from LLM
     * @return Cleaned JSON string, or original if already valid
     */
    public static String extractJsonFromResponse(String response) {
        if (response == null || response.isBlank()) {
            return response;
        }

        String cleaned = response.trim();

        // Try parsing directly first
        if (isValidJson(cleaned)) {
            return cleaned;
        }

        // Remove markdown code blocks: ```json ... ``` or ``` ... ```
        if (cleaned.contains("```")) {
            java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("```(?:json)?\\s*([\\s\\S]*?)\\s*```",
                    java.util.regex.Pattern.CASE_INSENSITIVE);
            java.util.regex.Matcher matcher = pattern.matcher(cleaned);
            if (matcher.find()) {
                String extracted = matcher.group(1).trim();
                if (isValidJson(extracted)) {
                    log.debug("Extracted JSON from markdown code block");
                    return extracted;
                }
            }
        }

        // Find first { and last } for object, or first [ and last ] for array
        int firstBrace = cleaned.indexOf('{');
        int lastBrace = cleaned.lastIndexOf('}');
        int firstBracket = cleaned.indexOf('[');
        int lastBracket = cleaned.lastIndexOf(']');

        // Determine if it's an object or array
        String extracted = null;
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            if (firstBracket < 0 || firstBrace < firstBracket) {
                extracted = cleaned.substring(firstBrace, lastBrace + 1);
            }
        }
        if (extracted == null && firstBracket >= 0 && lastBracket > firstBracket) {
            extracted = cleaned.substring(firstBracket, lastBracket + 1);
        }

        if (extracted != null && isValidJson(extracted)) {
            log.debug("Extracted JSON by finding brace boundaries");
            return extracted;
        }

        log.warn("Could not extract valid JSON from response, returning original");
        return response;
    }

    /**
     * Check if a string is valid JSON.
     */
    private static boolean isValidJson(String json) {
        if (json == null || json.isBlank()) {
            return false;
        }
        try {
            ObjectMapper mapper = staticObjectMapper != null ? staticObjectMapper : new ObjectMapper();
            mapper.readTree(json);
            return true;
        }
        catch (Exception e) {
            return false;
        }
    }

}
