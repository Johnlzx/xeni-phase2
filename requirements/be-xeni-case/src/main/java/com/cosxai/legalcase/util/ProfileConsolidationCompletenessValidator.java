package com.cosxai.legalcase.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Best-effort completeness checks for AI-produced profile consolidation output.
 *
 * <p>
 * Validation focuses on:
 * <ul>
 * <li>Preserving all non-empty values from the input profile_template</li>
 * <li>Adding new top-level sections introduced by extracted_data_sources</li>
 * </ul>
 */
public class ProfileConsolidationCompletenessValidator {

    private ProfileConsolidationCompletenessValidator() {
        // Utility class
    }

    public record ValidationResult(List<String> missingTemplatePaths, List<String> missingNewSections) {
        public boolean isComplete() {
            return missingTemplatePaths.isEmpty() && missingNewSections.isEmpty();
        }
    }

    private enum ExpectedKind {

        NON_EMPTY_VALUE, NON_EMPTY_LIST

    }

    private record ExpectedPath(String path, ExpectedKind kind) {
    }

    public static ValidationResult validate(Map<String, Object> profileTemplate,
            List<Map<String, Object>> extractedDataSources, Map<String, Object> consolidatedProfile) {
        if (profileTemplate == null) {
            profileTemplate = Map.of();
        }
        if (extractedDataSources == null) {
            extractedDataSources = List.of();
        }
        if (consolidatedProfile == null) {
            consolidatedProfile = Map.of();
        }

        List<ExpectedPath> expectedTemplatePaths = collectExpectedPaths(profileTemplate);

        List<String> missingTemplatePaths = new ArrayList<>();
        for (ExpectedPath expected : expectedTemplatePaths) {
            Object value = getValueByDotPath(consolidatedProfile, expected.path);
            boolean ok = switch (expected.kind) {
                case NON_EMPTY_VALUE -> !DeepUnionMergeUtils.isEffectivelyEmpty(value);
                case NON_EMPTY_LIST -> value instanceof List<?> list && list != null && !list.isEmpty();
            };
            if (!ok) {
                missingTemplatePaths.add(expected.path);
            }
        }

        Set<String> expectedNewSections = collectExpectedNewSections(profileTemplate, extractedDataSources);
        List<String> missingNewSections = new ArrayList<>();
        for (String sectionKey : expectedNewSections) {
            Object section = consolidatedProfile.get(sectionKey);
            if (DeepUnionMergeUtils.isEffectivelyEmpty(section)) {
                missingNewSections.add(sectionKey);
            }
        }

        return new ValidationResult(missingTemplatePaths, missingNewSections);
    }

    private static List<ExpectedPath> collectExpectedPaths(Map<String, Object> profileTemplate) {
        List<ExpectedPath> expected = new ArrayList<>();
        collectExpectedPathsRecursive(profileTemplate, "", expected);
        return expected;
    }

    @SuppressWarnings("unchecked")
    private static void collectExpectedPathsRecursive(Object node, String path, List<ExpectedPath> expected) {
        if (node == null) {
            return;
        }

        if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    continue;
                }
                String childPath = path.isEmpty() ? key : path + "." + key;
                collectExpectedPathsRecursive(entry.getValue(), childPath, expected);
            }
            return;
        }

        if (node instanceof List<?> list) {
            if (!list.isEmpty()) {
                expected.add(new ExpectedPath(path, ExpectedKind.NON_EMPTY_LIST));
            }
            return;
        }

        if (!DeepUnionMergeUtils.isEffectivelyEmpty(node)) {
            expected.add(new ExpectedPath(path, ExpectedKind.NON_EMPTY_VALUE));
        }
    }

    private static Set<String> collectExpectedNewSections(Map<String, Object> profileTemplate,
            List<Map<String, Object>> extractedDataSources) {
        Set<String> expected = new LinkedHashSet<>();

        for (Map<String, Object> source : extractedDataSources) {
            Object extracted = source != null ? source.get("extracted_data") : null;
            if (!(extracted instanceof Map<?, ?> extractedMap)) {
                continue;
            }

            for (Object keyObj : extractedMap.keySet()) {
                if (!(keyObj instanceof String key)) {
                    continue;
                }

                if (profileTemplate.containsKey(key)) {
                    continue;
                }

                Object section = extractedMap.get(key);
                if (DeepUnionMergeUtils.isEffectivelyEmpty(section)) {
                    continue;
                }

                expected.add(key);
            }
        }

        return expected;
    }

    @SuppressWarnings("unchecked")
    private static Object getValueByDotPath(Map<String, Object> root, String dotPath) {
        if (root == null || dotPath == null || dotPath.isBlank()) {
            return null;
        }

        Object current = root;
        String[] parts = dotPath.split("\\.");
        for (String part : parts) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = ((Map<String, Object>) map).get(part);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

}
