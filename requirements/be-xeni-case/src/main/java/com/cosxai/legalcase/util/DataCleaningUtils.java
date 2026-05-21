package com.cosxai.legalcase.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Utility class for data cleaning operations
 */
@Slf4j
public class DataCleaningUtils {

    private DataCleaningUtils() {
        // Private constructor to prevent instantiation
    }

    /**
     * Clean and normalize profile data for UK government form submission.
     *
     * <p>
     * This method performs two operations:
     * <ol>
     * <li>Removes empty values (null, empty strings, empty collections)</li>
     * <li>Transliterates non-ASCII characters to ASCII equivalents</li>
     * </ol>
     *
     * <p>
     * Example: <pre>
     * Input:  {"name": "Đorđe Đinđić", "address": "Bulevar Zorana Đinđića 12"}
     * Output: {"name": "Dorde Dindic", "address": "Bulevar Zorana Dindica 12"}
     * </pre>
     * @param data The profile data map to clean and normalize
     * @return A new map with empty values removed and non-ASCII characters transliterated
     */
    public static Map<String, Object> cleanAndNormalizeForSubmission(Map<String, Object> data) {
        if (data == null) {
            return null;
        }

        // Step 1: Clean empty values
        Map<String, Object> cleaned = cleanEmptyValues(data);
        if (cleaned == null || cleaned.isEmpty()) {
            return cleaned;
        }

        // Step 2: Transliterate non-ASCII characters
        Map<String, Object> normalized = TextTransliterationUtils.transliterateAllFields(cleaned);

        int originalFields = countNonEmptyFields(data);
        int normalizedFields = countNonEmptyFields(normalized);
        log.debug("Cleaned and normalized profile data: {} original fields -> {} normalized fields", originalFields,
                normalizedFields);

        return normalized;
    }

    /**
     * Field names that should be normalized as phone numbers. These fields will have
     * spaces, '+' signs, dashes, and parentheses removed.
     */
    private static final Set<String> PHONE_NUMBER_FIELDS = Set.of("telephoneNumber", "phoneNumber", "mobileNumber",
            "telephone", "phone", "mobile", "number", // Used in TelephoneNumber.number
            "countryCode" // Phone country code should also be normalized
    );

    /**
     * Pattern to match phone number-like values (contains digits and common phone
     * formatting chars).
     */
    private static final Pattern PHONE_NUMBER_PATTERN = Pattern.compile("^[+\\d\\s()\\-]+$");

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
                if (StringUtils.hasText(stringValue)) {
                    // Normalize phone number fields
                    String cleanedValue = isPhoneNumberField(key, stringValue) ? normalizePhoneNumber(stringValue)
                            : stringValue.trim();
                    cleaned.put(key, cleanedValue);
                }
            }
            else if (value instanceof Map) {
                // Recursively clean nested objects
                Map<String, Object> nestedCleaned = cleanEmptyValues((Map<String, Object>) value);
                // Only add if the nested object has content after cleaning
                if (nestedCleaned != null && !nestedCleaned.isEmpty()) {
                    cleaned.put(key, nestedCleaned);
                }
            }
            else if (value instanceof List) {
                // Clean empty values from lists
                List<?> listValue = (List<?>) value;
                List<Object> cleanedList = listValue.stream().filter(item -> {
                    if (item == null)
                        return false;
                    if (item instanceof String) {
                        return StringUtils.hasText((String) item);
                    }
                    if (item instanceof Map) {
                        Map<String, Object> cleanedItem = cleanEmptyValues((Map<String, Object>) item);
                        return cleanedItem != null && !cleanedItem.isEmpty();
                    }
                    return true; // Keep other types of values
                }).map(item -> {
                    if (item instanceof String) {
                        return ((String) item).trim();
                    }
                    if (item instanceof Map) {
                        return cleanEmptyValues((Map<String, Object>) item);
                    }
                    return item;
                }).collect(Collectors.toList());

                // Only add if the list has content after cleaning
                if (!cleanedList.isEmpty()) {
                    cleaned.put(key, cleanedList);
                }
            }
            else {
                // Keep other types of values (numbers, booleans, etc.)
                cleaned.put(key, value);
            }
        }

        return cleaned;
    }

    /**
     * Check if a field should be treated as a phone number field.
     * @param fieldName The field name to check
     * @param value The value to validate (must look like a phone number)
     * @return true if this is a phone number field with phone-like value
     */
    private static boolean isPhoneNumberField(String fieldName, String value) {
        if (fieldName == null || value == null) {
            return false;
        }

        // Check if field name matches phone number fields
        String lowerFieldName = fieldName.toLowerCase();
        boolean isPhoneField = PHONE_NUMBER_FIELDS.stream()
            .anyMatch(phone -> lowerFieldName.contains(phone.toLowerCase()));

        if (!isPhoneField) {
            return false;
        }

        // Validate that the value looks like a phone number
        // Must contain at least one digit and match phone pattern
        String trimmed = value.trim();
        return !trimmed.isEmpty() && trimmed.chars().anyMatch(Character::isDigit)
                && PHONE_NUMBER_PATTERN.matcher(trimmed).matches();
    }

    /**
     * Normalize a phone number by removing spaces, '+' signs, dashes, and parentheses.
     *
     * <p>
     * UK Government website forms require phone numbers without formatting:
     * <ul>
     * <li>Input: "+44 7448 229103" → Output: "447448229103"</li>
     * <li>Input: "+44 (0) 7448-229103" → Output: "4407448229103"</li>
     * <li>Input: "07448229103" → Output: "07448229103"</li>
     * </ul>
     * @param phoneNumber The phone number to normalize
     * @return Normalized phone number with only digits
     */
    public static String normalizePhoneNumber(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isBlank()) {
            return phoneNumber;
        }

        // Remove all non-digit characters: spaces, +, -, (, )
        String normalized = phoneNumber.replaceAll("[^0-9]", "");

        if (!normalized.equals(phoneNumber.trim())) {
            log.debug("Normalized phone number: '{}' -> '{}'", phoneNumber, normalized);
        }

        return normalized;
    }

    /**
     * Check if a map is considered empty (null or contains no entries after cleaning)
     * @param map The map to check
     * @return true if the map is empty, false otherwise
     */
    public static boolean isEmptyMap(Map<String, Object> map) {
        if (map == null || map.isEmpty()) {
            return true;
        }

        Map<String, Object> cleaned = cleanEmptyValues(map);
        return cleaned == null || cleaned.isEmpty();
    }

    /**
     * Check if a list is considered empty (null, empty, or contains only empty values)
     * @param list The list to check
     * @return true if the list is empty, false otherwise
     */
    public static boolean isEmptyList(List<?> list) {
        if (list == null || list.isEmpty()) {
            return true;
        }

        return list.stream().allMatch(item -> {
            if (item == null)
                return true;
            if (item instanceof String) {
                return isEmptyValue((String) item);
            }
            if (item instanceof Map) {
                return isEmptyMap((Map<String, Object>) item);
            }
            return false; // Non-empty for other types
        });
    }

    /**
     * Smart merge of profile data - preserves existing valuable data while adding new
     * information
     *
     * Merge strategy: 1. Keep existing non-empty values (they've been manually verified
     * or from previous documents) 2. Add new values only to empty/missing fields 3. For
     * nested objects, merge recursively 4. Track changes for audit purposes
     * @param existingData Current profile data
     * @param newData New data from LLM processing
     * @return Merged profile data
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> smartMergeProfileData(Map<String, Object> existingData,
            Map<String, Object> newData) {
        if (existingData == null) {
            return newData != null ? new HashMap<>(newData) : new HashMap<>();
        }
        if (newData == null) {
            return new HashMap<>(existingData);
        }

        Map<String, Object> merged = new HashMap<>(existingData);

        for (Map.Entry<String, Object> entry : newData.entrySet()) {
            String key = entry.getKey();
            Object newValue = entry.getValue();
            Object existingValue = merged.get(key);

            if (newValue instanceof Map && existingValue instanceof Map) {
                // Recursively merge nested objects
                Map<String, Object> mergedNested = smartMergeProfileData((Map<String, Object>) existingValue,
                        (Map<String, Object>) newValue);
                merged.put(key, mergedNested);

            }
            else if (newValue != null && !isEmptyValue(newValue)) {
                // Only add new value if existing field is empty or missing
                if (existingValue == null || isEmptyValue(existingValue)) {
                    merged.put(key, newValue);
                }
            }
        }

        return merged;
    }

    /**
     * Check if a value is considered empty for profile merging purposes Enhanced version
     * that handles more data types
     * @param value The value to check
     * @return true if the value is empty, false otherwise
     */
    public static boolean isEmptyValue(Object value) {
        if (value == null)
            return true;
        if (value instanceof String) {
            String str = ((String) value).trim();
            return str.isEmpty() || "null".equalsIgnoreCase(str) || "undefined".equalsIgnoreCase(str);
        }
        if (value instanceof Map)
            return ((Map<?, ?>) value).isEmpty();
        if (value instanceof List)
            return ((List<?>) value).isEmpty();
        return false;
    }

    /**
     * Merge profile data with new data taking precedence over existing data
     *
     * This method prioritizes the new data while preserving existing data where new data
     * is empty. Strategy: 1. Use new values when they are non-empty (latest parsed data
     * takes precedence) 2. Keep existing values only when new data is empty/missing 3.
     * For nested objects, merge recursively 4. Clean empty values after merging
     * @param existingData Current profile data (e.g., profileDummyData)
     * @param newData New data from latest parsing (takes precedence)
     * @return Merged profile data with new data having priority
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> mergeWithNewDataPriority(Map<String, Object> existingData,
            Map<String, Object> newData) {
        if (newData == null || newData.isEmpty()) {
            return existingData != null ? new HashMap<>(existingData) : new HashMap<>();
        }
        if (existingData == null || existingData.isEmpty()) {
            return cleanEmptyValues(newData);
        }

        Map<String, Object> merged = new HashMap<>(existingData);

        for (Map.Entry<String, Object> entry : newData.entrySet()) {
            String key = entry.getKey();
            Object newValue = entry.getValue();
            Object existingValue = merged.get(key);

            if (newValue instanceof Map && existingValue instanceof Map) {
                // Recursively merge nested objects
                Map<String, Object> mergedNested = mergeWithNewDataPriority((Map<String, Object>) existingValue,
                        (Map<String, Object>) newValue);
                merged.put(key, mergedNested);
            }
            else if (newValue instanceof List && existingValue instanceof List) {
                // Smart merge for lists - merge each element at corresponding index
                List<?> existingList = (List<?>) existingValue;
                List<?> newList = (List<?>) newValue;
                List<Object> mergedList = smartMergeList(existingList, newList);
                merged.put(key, mergedList);
            }
            else if (newValue != null && !isEmptyValue(newValue)) {
                // Use new value (new data takes precedence)
                merged.put(key, newValue);
            }
            // If newValue is empty, keep existing value (implicit - no action needed)
        }

        return cleanEmptyValues(merged);
    }

    /**
     * Count non-empty fields in profile data for logging and statistics Recursively
     * counts all non-empty fields in nested objects
     * @param data The data map to count
     * @return Number of non-empty fields
     */
    @SuppressWarnings("unchecked")
    public static int countNonEmptyFields(Map<String, Object> data) {
        if (data == null || data.isEmpty()) {
            return 0;
        }

        int count = 0;
        for (Object value : data.values()) {
            if (value instanceof Map) {
                // Count nested objects recursively
                int nestedCount = countNonEmptyFields((Map<String, Object>) value);
                count += nestedCount;
            }
            else if (!isEmptyValue(value)) {
                count++;
            }
        }

        return count;
    }

    /**
     * Smart merge of two lists by merging elements at corresponding indices
     *
     * Merge strategy: 1. For each index position, if both lists have Map elements,
     * recursively merge them 2. If only one list has an element at that index, use that
     * element 3. If both have elements but at least one is not a Map, use newList element
     * (new data priority) 4. Preserve all elements from both lists (extend to the longer
     * list length)
     * @param existingList The existing list
     * @param newList The new list with priority
     * @return Merged list with smart element-wise merging
     */
    @SuppressWarnings("unchecked")
    private static List<Object> smartMergeList(List<?> existingList, List<?> newList) {
        List<Object> mergedList = new ArrayList<>();
        int maxLength = Math.max(existingList.size(), newList.size());

        for (int i = 0; i < maxLength; i++) {
            Object existingElement = i < existingList.size() ? existingList.get(i) : null;
            Object newElement = i < newList.size() ? newList.get(i) : null;

            if (existingElement instanceof Map && newElement instanceof Map) {
                // Both are maps - recursively merge them
                Map<String, Object> mergedElement = mergeWithNewDataPriority((Map<String, Object>) existingElement,
                        (Map<String, Object>) newElement);
                if (mergedElement != null && !mergedElement.isEmpty()) {
                    mergedList.add(mergedElement);
                }
            }
            else if (newElement != null && !isEmptyValue(newElement)) {
                // New element exists and is not empty - use it (new data priority)
                mergedList.add(newElement);
            }
            else if (existingElement != null && !isEmptyValue(existingElement)) {
                // Only existing element exists - preserve it
                mergedList.add(existingElement);
            }
            // If both are empty/null, skip this index
        }

        return mergedList;
    }

    /**
     * Recursively remove ONLY null values from a map structure
     *
     * CRITICAL DIFFERENCE from cleanEmptyValues(): - cleanEmptyValues(): Removes null,
     * "", false, {}, [], 0 (aggressive cleaning) - removeNullValues(): Removes ONLY null
     * values (sparse output optimization)
     *
     * This method is designed for OpenAI Structured Outputs sparse output mode where: -
     * LLM may still output null values despite prompt instructions - We need defensive
     * post-processing to ensure no nulls pollute data - We must preserve meaningful
     * values: false, 0, "" (explicit values)
     *
     * Removes: - null values at any nesting level - Empty maps/objects after null removal
     * - Empty lists after null removal
     *
     * Preserves: - false booleans (explicit false is meaningful) - 0 numbers (explicit
     * zero is meaningful) - Empty strings (may be meaningful in some contexts)
     * @param map The map to clean of null values
     * @return New map with null values removed, or empty map if input is null
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> removeNullValues(Map<String, Object> map) {
        if (map == null || map.isEmpty()) {
            return new LinkedHashMap<>();
        }

        Map<String, Object> cleaned = new LinkedHashMap<>();
        int nullsRemoved = 0;

        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (value == null) {
                nullsRemoved++;
                continue; // Skip null values
            }

            // Recursively clean nested maps
            if (value instanceof Map) {
                Map<String, Object> nestedCleaned = removeNullValues((Map<String, Object>) value);
                if (!nestedCleaned.isEmpty()) {
                    cleaned.put(key, nestedCleaned);
                }
                // Empty nested map after null removal is removed
            }
            // Recursively clean lists
            else if (value instanceof List) {
                List<?> list = (List<?>) value;
                List<Object> cleanedList = new ArrayList<>();

                for (Object item : list) {
                    if (item == null) {
                        nullsRemoved++;
                        continue; // Skip null items
                    }
                    if (item instanceof Map) {
                        Map<String, Object> cleanedItem = removeNullValues((Map<String, Object>) item);
                        if (!cleanedItem.isEmpty()) {
                            cleanedList.add(cleanedItem);
                        }
                    }
                    else {
                        cleanedList.add(item);
                    }
                }

                if (!cleanedList.isEmpty()) {
                    cleaned.put(key, cleanedList);
                }
                // Empty list after null removal is removed
            }
            // Keep all other non-null values (including false, 0, "")
            else {
                cleaned.put(key, value);
            }
        }

        return cleaned;
    }

    /**
     * Convert a name string to Title Case format.
     *
     * <p>
     * This normalizes names from various formats (UPPERCASE, lowercase, mixed) to
     * consistent Title Case where each word starts with a capital letter.
     *
     * <p>
     * Examples:
     * <ul>
     * <li>"JOHN WILLIAM SMITH" → "John William Smith"</li>
     * <li>"john william smith" → "John William Smith"</li>
     * <li>"JoHn WiLLiaM sMiTh" → "John William Smith"</li>
     * </ul>
     *
     * <p>
     * This method is specifically designed for passport name normalization where MRZ data
     * returns UPPERCASE names but the expected output format is Title Case.
     * @param name The name string to convert
     * @return Name in Title Case format, or null/empty if input is null/empty
     */
    public static String toTitleCase(String name) {
        if (name == null || name.isBlank()) {
            return name;
        }

        String normalized = name.trim().replaceAll("\\s+", " ");

        return Arrays.stream(normalized.split("\\s+")).map(word -> {
            if (word.isEmpty()) {
                return word;
            }
            return Character.toUpperCase(word.charAt(0)) + word.substring(1).toLowerCase(Locale.ROOT);
        }).collect(Collectors.joining(" "));
    }

}