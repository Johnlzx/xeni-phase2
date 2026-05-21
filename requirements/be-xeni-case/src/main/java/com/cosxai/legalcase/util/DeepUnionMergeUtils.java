package com.cosxai.legalcase.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Deep "union" merge utilities that prioritize preserving existing non-empty values while
 * incrementally adding new data.
 *
 * <p>
 * Key behaviors:
 * <ul>
 * <li>Never overwrite a non-empty existing value with an empty incoming value</li>
 * <li>Overwrite placeholder/invalid existing values when incoming value is non-empty</li>
 * <li>Recursively merge objects</li>
 * <li>Merge arrays by appending unique items (with best-effort dedupe)</li>
 * </ul>
 */
public class DeepUnionMergeUtils {

    private static final ObjectMapper CANONICAL_MAPPER = new ObjectMapper()
        .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true)
        .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true);

    private DeepUnionMergeUtils() {
        // Utility class
    }

    /**
     * Merge extracted sources into a profile template using deep union semantics.
     *
     * <p>
     * Expected extracted source shape: <pre>
     * { "document_type": "OTHER", "extracted_data": { ... } }
     * </pre>
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> mergeProfileTemplateWithExtractedSources(Map<String, Object> profileTemplate,
            List<Map<String, Object>> extractedDataSources) {
        Map<String, Object> merged = deepCopyMap(profileTemplate);

        if (extractedDataSources == null || extractedDataSources.isEmpty()) {
            return merged;
        }

        List<Map<String, Object>> sortedSources = new ArrayList<>(extractedDataSources);
        sortedSources.sort((a, b) -> Integer.compare(documentTypePriority(Objects.toString(a.get("document_type"), "")),
                documentTypePriority(Objects.toString(b.get("document_type"), ""))));

        for (Map<String, Object> source : sortedSources) {
            Object extracted = source.get("extracted_data");
            if (!(extracted instanceof Map<?, ?> extractedMap)) {
                continue;
            }
            merged = deepUnionMergeMaps(merged, (Map<String, Object>) extractedMap);
        }

        return merged;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> deepUnionMergeMaps(Map<String, Object> existing, Map<String, Object> incoming) {
        if (existing == null) {
            return deepCopyMap(incoming);
        }
        if (incoming == null || incoming.isEmpty()) {
            return deepCopyMap(existing);
        }

        Map<String, Object> merged = deepCopyMap(existing);
        for (Map.Entry<String, Object> entry : incoming.entrySet()) {
            String key = entry.getKey();
            Object newValue = entry.getValue();
            Object existingValue = merged.get(key);

            Object mergedValue = deepUnionMergeValues(existingValue, newValue);
            if (mergedValue != null) {
                merged.put(key, mergedValue);
            }
        }
        return merged;
    }

    @SuppressWarnings("unchecked")
    private static Object deepUnionMergeValues(Object existingValue, Object newValue) {
        if (isEffectivelyEmpty(newValue)) {
            return existingValue;
        }

        if (isEffectivelyEmpty(existingValue)) {
            return deepCopyValue(newValue);
        }

        if (existingValue instanceof Map && newValue instanceof Map) {
            return deepUnionMergeMaps((Map<String, Object>) existingValue, (Map<String, Object>) newValue);
        }

        if (existingValue instanceof List && newValue instanceof List) {
            return mergeListsUnion((List<?>) existingValue, (List<?>) newValue);
        }

        // Scalar vs scalar (or mismatched types): preserve existing non-empty.
        return existingValue;
    }

    private static List<Object> mergeListsUnion(List<?> existing, List<?> incoming) {
        if (existing == null || existing.isEmpty()) {
            return deepCopyList(incoming);
        }
        if (incoming == null || incoming.isEmpty()) {
            return deepCopyList(existing);
        }

        List<Object> merged = deepCopyList(existing);
        Map<String, Integer> fingerprintToIndex = new LinkedHashMap<>();

        for (int i = 0; i < merged.size(); i++) {
            String fingerprint = fingerprint(merged.get(i));
            if (fingerprint != null) {
                fingerprintToIndex.putIfAbsent(fingerprint, i);
            }
        }

        for (Object incomingItem : incoming) {
            if (isEffectivelyEmpty(incomingItem)) {
                continue;
            }

            String incomingFingerprint = fingerprint(incomingItem);
            Integer existingIndex = incomingFingerprint != null ? fingerprintToIndex.get(incomingFingerprint) : null;

            if (existingIndex != null) {
                Object existingItem = merged.get(existingIndex);
                if (existingItem instanceof Map && incomingItem instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> mergedItem = deepUnionMergeMaps((Map<String, Object>) existingItem,
                            (Map<String, Object>) incomingItem);
                    merged.set(existingIndex, mergedItem);
                }
                continue;
            }

            merged.add(deepCopyValue(incomingItem));
            if (incomingFingerprint != null) {
                fingerprintToIndex.put(incomingFingerprint, merged.size() - 1);
            }
        }

        return merged;
    }

    public static boolean isEffectivelyEmpty(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof String str) {
            String trimmed = str.trim();
            if (trimmed.isEmpty()) {
                return true;
            }

            String normalized = trimmed.toLowerCase(Locale.ROOT);
            if ("null".equals(normalized) || "undefined".equals(normalized)) {
                return true;
            }
            if ("unknown".equals(normalized) || "not stated".equals(normalized) || "n/a".equals(normalized)
                    || "not provided".equals(normalized)) {
                return true;
            }

            // Common placeholder dates (UK/ISO variants)
            if ("01-01-1900".equals(trimmed) || "01/01/1900".equals(trimmed) || "1900-01-01".equals(trimmed)) {
                return true;
            }
            return false;
        }
        if (value instanceof Map<?, ?> map) {
            return map.isEmpty();
        }
        if (value instanceof List<?> list) {
            return list.isEmpty();
        }
        return false;
    }

    /**
     * Returns the priority of a document type for merge conflict resolution. Lower number
     * = higher priority.
     * @param documentType the document type name
     * @return priority value (0 = highest, 3 = lowest)
     */
    public static int documentTypePriority(String documentType) {
        String normalized = documentType != null ? documentType.trim().toUpperCase(Locale.ROOT) : "";
        return switch (normalized) {
            case "PASSPORT" -> 0;
            case "CERTIFICATEOFSPONSORSHIP", "CERTIFICATE_OF_SPONSORSHIP", "COS" -> 1;
            case "NATIONALIDENTIFICATIONCARD", "NATIONAL_IDENTIFICATION_CARD", "NIC" -> 2;
            default -> 3;
        };
    }

    /**
     * Determines if a document type is high priority and should be allowed to overwrite
     * existing profile data. High priority documents (PASSPORT, COS, NIC) can overwrite,
     * while low priority documents (CASE_NOTE, etc.) cannot.
     * @param documentType the document type name
     * @return true if the document type has high priority (can overwrite existing data)
     */
    public static boolean isHighPriorityDocument(String documentType) {
        return documentTypePriority(documentType) < 3;
    }

    private static String fingerprint(Object item) {
        if (item == null) {
            return null;
        }
        if (item instanceof String s) {
            String trimmed = s.trim();
            return trimmed.isEmpty() ? null : "str:" + trimmed.toLowerCase(Locale.ROOT);
        }
        if (item instanceof Number || item instanceof Boolean) {
            return "scalar:" + item;
        }
        if (item instanceof Map<?, ?> map) {
            String key = fingerprintFromCommonIdentityFields(map);
            if (key != null) {
                return "id:" + key;
            }
            return "json:" + canonicalHash(item);
        }
        if (item instanceof List<?>) {
            return "list:" + canonicalHash(item);
        }
        return "obj:" + canonicalHash(item);
    }

    private static String fingerprintFromCommonIdentityFields(Map<?, ?> map) {
        // Passport / document numbers
        String passportNumber = getNonEmptyString(map, "passportNumber");
        if (passportNumber != null) {
            return "passportNumber=" + passportNumber.toLowerCase(Locale.ROOT);
        }

        // Full name + DoB
        String fullName = getNonEmptyString(map, "fullName");
        String dob = getNonEmptyString(map, "dateOfBirth");
        if (fullName != null && dob != null) {
            return "fullName=" + fullName.toLowerCase(Locale.ROOT) + "|dob=" + dob;
        }

        // Given + family + DoB
        String givenName = getNonEmptyString(map, "givenName");
        String familyName = getNonEmptyString(map, "familyName");
        if (givenName != null && familyName != null && dob != null) {
            return "givenName=" + givenName.toLowerCase(Locale.ROOT) + "|familyName="
                    + familyName.toLowerCase(Locale.ROOT) + "|dob=" + dob;
        }

        // Country + visit date (travel history)
        String country = getNonEmptyString(map, "country");
        String visitDate = getNonEmptyString(map, "visitDate");
        if (country != null && visitDate != null) {
            return "country=" + country.toLowerCase(Locale.ROOT) + "|visitDate=" + visitDate;
        }

        // Address-like fingerprints
        String addressLine1 = getNonEmptyString(map, "addressLine1");
        String postCode = getNonEmptyString(map, "postCode");
        if (addressLine1 != null && postCode != null) {
            return "addressLine1=" + addressLine1.toLowerCase(Locale.ROOT) + "|postCode="
                    + postCode.toLowerCase(Locale.ROOT);
        }

        return null;
    }

    private static String getNonEmptyString(Map<?, ?> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof String str)) {
            return null;
        }
        String trimmed = str.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String canonicalHash(Object value) {
        try {
            String json = CANONICAL_MAPPER.writeValueAsString(value);
            return HashUtils.generateSha256Hash(json);
        }
        catch (JsonProcessingException e) {
            return HashUtils.generateSha256Hash(String.valueOf(value));
        }
    }

    @SuppressWarnings("unchecked")
    private static Object deepCopyValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            return deepCopyMap((Map<String, Object>) map);
        }
        if (value instanceof List<?> list) {
            return deepCopyList(list);
        }
        return value;
    }

    private static Map<String, Object> deepCopyMap(Map<String, Object> map) {
        if (map == null) {
            return new LinkedHashMap<>();
        }
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            copy.put(entry.getKey(), deepCopyValue(entry.getValue()));
        }
        return copy;
    }

    private static List<Object> deepCopyList(List<?> list) {
        if (list == null) {
            return new ArrayList<>();
        }
        List<Object> copy = new ArrayList<>(list.size());
        for (Object item : list) {
            copy.add(deepCopyValue(item));
        }
        return copy;
    }

}
