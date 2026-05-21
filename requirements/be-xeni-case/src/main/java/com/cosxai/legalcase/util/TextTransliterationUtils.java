package com.cosxai.legalcase.util;

import com.ibm.icu.text.Transliterator;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Utility class for transliterating Unicode text to ASCII-compatible Latin characters.
 *
 * <p>
 * This is essential for UK Home Office forms which typically only accept basic Latin
 * characters. The transliteration converts diacritics and special characters to their
 * closest ASCII equivalents:
 * <ul>
 * <li>Đ → D (Serbian/Croatian)</li>
 * <li>ć, č → c</li>
 * <li>ž → z</li>
 * <li>ü, ö, ä → u, o, a (German)</li>
 * <li>ł → l (Polish)</li>
 * <li>中文 → zhong wen (Chinese Pinyin)</li>
 * </ul>
 *
 * <p>
 * Example: <pre>
 * Input:  "Bulevar Zorana Đinđića 12, Blok 23"
 * Output: "Bulevar Zorana Dindica 12, Blok 23"
 * </pre>
 */
@Slf4j
public final class TextTransliterationUtils {

    private TextTransliterationUtils() {
        // Utility class - prevent instantiation
    }

    /**
     * ICU4J Transliterator for converting any script to Latin ASCII. Pipeline: Any script
     * → Latin → ASCII (removes diacritics)
     */
    private static final Transliterator TO_LATIN_ASCII;

    /**
     * Pattern to detect non-ASCII characters
     */
    private static final Pattern NON_ASCII_PATTERN = Pattern.compile("[^\\x00-\\x7F]");

    /**
     * Fields that should NOT be transliterated (preserve original Unicode). These are
     * typically internal identifiers or fields where exact matching is required.
     */
    private static final Set<String> EXCLUDED_FIELDS = Set.of("id", "uuid", "caseId", "profileId", "documentId",
            "workspaceId", "userId", "hash", "checksum", "signature");

    /**
     * Fields that SHOULD be transliterated (user-facing text fields). If a field name
     * contains any of these keywords, it will be transliterated.
     */
    private static final Set<String> TRANSLITERABLE_FIELD_KEYWORDS = Set.of("name", "surname", "givenName", "firstName",
            "lastName", "middleName", "address", "street", "city", "town", "district", "region", "province", "state",
            "country", "nationality", "birthPlace", "placeOfBirth", "employer", "company", "organization", "occupation",
            "title");

    static {
        // Initialize ICU4J Transliterator with pipeline:
        // 1. Any-Latin: Converts any script (Cyrillic, Chinese, Arabic, etc.) to Latin
        // 2. Latin-ASCII: Removes diacritics and converts to basic ASCII
        // 3. NFD; [:Nonspacing Mark:] Remove: Additional normalization to remove
        // combining marks
        TO_LATIN_ASCII = Transliterator.getInstance("Any-Latin; Latin-ASCII; NFD; [:Nonspacing Mark:] Remove; NFC");
        log.info("Initialized ICU4J Transliterator for Unicode to ASCII conversion");
    }

    /**
     * Transliterate a single string value to ASCII-compatible Latin characters.
     * @param input The input string (may contain Unicode characters)
     * @return The transliterated ASCII string, or original if input is null/empty
     */
    public static String transliterate(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }

        // Fast path: if already ASCII, return as-is
        if (!containsNonAscii(input)) {
            return input;
        }

        try {
            String result = TO_LATIN_ASCII.transliterate(input);
            if (!input.equals(result)) {
                log.debug("Transliterated: '{}' -> '{}'", input, result);
            }
            return result;
        }
        catch (Exception e) {
            log.warn("Failed to transliterate '{}': {}", input, e.getMessage());
            return input;
        }
    }

    /**
     * Check if a string contains non-ASCII characters.
     * @param input The string to check
     * @return true if the string contains non-ASCII characters
     */
    public static boolean containsNonAscii(String input) {
        if (input == null || input.isEmpty()) {
            return false;
        }
        return NON_ASCII_PATTERN.matcher(input).find();
    }

    /**
     * Check if a field should be transliterated based on its name.
     * @param fieldName The field name to check
     * @return true if the field should be transliterated
     */
    public static boolean shouldTransliterate(String fieldName) {
        if (fieldName == null || fieldName.isEmpty()) {
            return false;
        }

        // Exclude internal identifiers
        String lowerName = fieldName.toLowerCase();
        if (EXCLUDED_FIELDS.stream().anyMatch(excl -> lowerName.equals(excl.toLowerCase()))) {
            return false;
        }

        // Include if field name contains transliterable keywords
        return TRANSLITERABLE_FIELD_KEYWORDS.stream().anyMatch(keyword -> lowerName.contains(keyword.toLowerCase()));
    }

    /**
     * Recursively transliterate all string values in a Map structure. Only transliterates
     * fields that match the transliterable field patterns.
     * @param data The map to process
     * @return A new map with transliterated string values
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> transliterateMap(Map<String, Object> data) {
        if (data == null || data.isEmpty()) {
            return data;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        int transliteratedCount = 0;

        for (Map.Entry<String, Object> entry : data.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (value == null) {
                result.put(key, null);
                continue;
            }

            if (value instanceof String stringValue) {
                if (shouldTransliterate(key) && containsNonAscii(stringValue)) {
                    String transliterated = transliterate(stringValue);
                    result.put(key, transliterated);
                    if (!stringValue.equals(transliterated)) {
                        transliteratedCount++;
                    }
                }
                else {
                    result.put(key, stringValue);
                }
            }
            else if (value instanceof Map) {
                result.put(key, transliterateMap((Map<String, Object>) value));
            }
            else if (value instanceof List) {
                result.put(key, transliterateList((List<?>) value, key));
            }
            else {
                result.put(key, value);
            }
        }

        if (transliteratedCount > 0) {
            log.debug("Transliterated {} fields in map", transliteratedCount);
        }

        return result;
    }

    /**
     * Recursively transliterate all string values in a List.
     * @param list The list to process
     * @param parentKey The parent field name for context
     * @return A new list with transliterated string values
     */
    @SuppressWarnings("unchecked")
    private static List<Object> transliterateList(List<?> list, String parentKey) {
        if (list == null || list.isEmpty()) {
            return new ArrayList<>();
        }

        List<Object> result = new ArrayList<>();

        for (Object item : list) {
            if (item == null) {
                result.add(null);
            }
            else if (item instanceof String stringItem) {
                if (shouldTransliterate(parentKey) && containsNonAscii(stringItem)) {
                    result.add(transliterate(stringItem));
                }
                else {
                    result.add(stringItem);
                }
            }
            else if (item instanceof Map) {
                result.add(transliterateMap((Map<String, Object>) item));
            }
            else if (item instanceof List) {
                result.add(transliterateList((List<?>) item, parentKey));
            }
            else {
                result.add(item);
            }
        }

        return result;
    }

    /**
     * Transliterate all string values in a Map structure unconditionally. This version
     * transliterates ALL string fields regardless of field name.
     * @param data The map to process
     * @return A new map with all string values transliterated
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> transliterateAllFields(Map<String, Object> data) {
        if (data == null || data.isEmpty()) {
            return data;
        }

        Map<String, Object> result = new LinkedHashMap<>();

        for (Map.Entry<String, Object> entry : data.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (value == null) {
                result.put(key, null);
            }
            else if (value instanceof String stringValue) {
                // Skip excluded fields (IDs, hashes, etc.)
                if (EXCLUDED_FIELDS.stream().anyMatch(excl -> key.toLowerCase().equals(excl.toLowerCase()))) {
                    result.put(key, stringValue);
                }
                else {
                    result.put(key, transliterate(stringValue));
                }
            }
            else if (value instanceof Map) {
                result.put(key, transliterateAllFields((Map<String, Object>) value));
            }
            else if (value instanceof List) {
                result.put(key, transliterateAllFieldsInList((List<?>) value));
            }
            else {
                result.put(key, value);
            }
        }

        return result;
    }

    /**
     * Transliterate all string values in a List unconditionally.
     * @param list The list to process
     * @return A new list with all string values transliterated
     */
    @SuppressWarnings("unchecked")
    private static List<Object> transliterateAllFieldsInList(List<?> list) {
        if (list == null || list.isEmpty()) {
            return new ArrayList<>();
        }

        List<Object> result = new ArrayList<>();

        for (Object item : list) {
            if (item == null) {
                result.add(null);
            }
            else if (item instanceof String stringItem) {
                result.add(transliterate(stringItem));
            }
            else if (item instanceof Map) {
                result.add(transliterateAllFields((Map<String, Object>) item));
            }
            else if (item instanceof List) {
                result.add(transliterateAllFieldsInList((List<?>) item));
            }
            else {
                result.add(item);
            }
        }

        return result;
    }

}