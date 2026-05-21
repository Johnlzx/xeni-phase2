package com.cosxai.legalcase.util;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DeepUnionMergeUtilsTest {

    @Test
    void deepUnionMerge_preservesExistingNonEmptyScalar() {
        Map<String, Object> existing = Map.of("a", "keep");
        Map<String, Object> incoming = Map.of("a", "new");

        Map<String, Object> merged = DeepUnionMergeUtils.deepUnionMergeMaps(existing, incoming);
        assertEquals("keep", merged.get("a"));
    }

    @Test
    void deepUnionMerge_overwritesPlaceholderWithNonEmpty() {
        Map<String, Object> existing = Map.of("a", "Unknown");
        Map<String, Object> incoming = Map.of("a", "Real Value");

        Map<String, Object> merged = DeepUnionMergeUtils.deepUnionMergeMaps(existing, incoming);
        assertEquals("Real Value", merged.get("a"));
    }

    @Test
    void deepUnionMerge_mergesNestedMaps() {
        Map<String, Object> existing = Map.of("obj", Map.of("x", "X"));
        Map<String, Object> incoming = Map.of("obj", Map.of("y", "Y"));

        Map<String, Object> merged = DeepUnionMergeUtils.deepUnionMergeMaps(existing, incoming);
        assertEquals("X", ((Map<?, ?>) merged.get("obj")).get("x"));
        assertEquals("Y", ((Map<?, ?>) merged.get("obj")).get("y"));
    }

    @Test
    void mergeListsUnion_appendsAndDedupesByPassportNumber() {
        Map<String, Object> existingItem = Map.of("passportNumber", "G12345678", "givenName", "Li");
        Map<String, Object> incomingSame = Map.of("passportNumber", "G12345678", "familyName", "Mei");
        Map<String, Object> incomingNew = Map.of("passportNumber", "X999", "givenName", "Other");

        Map<String, Object> existing = Map.of("dependants", List.of(existingItem));
        Map<String, Object> incoming = Map.of("dependants", List.of(incomingSame, incomingNew));

        Map<String, Object> merged = DeepUnionMergeUtils.deepUnionMergeMaps(existing, incoming);
        Object listObj = merged.get("dependants");
        assertTrue(listObj instanceof List<?>);

        List<?> list = (List<?>) listObj;
        assertEquals(2, list.size());

        @SuppressWarnings("unchecked")
        Map<String, Object> mergedFirst = (Map<String, Object>) list.get(0);
        assertEquals("G12345678", mergedFirst.get("passportNumber"));
        assertEquals("Li", mergedFirst.get("givenName"));
        assertEquals("Mei", mergedFirst.get("familyName"));
    }

}
