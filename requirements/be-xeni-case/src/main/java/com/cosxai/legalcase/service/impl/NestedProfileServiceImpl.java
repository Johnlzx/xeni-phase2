package com.cosxai.legalcase.service.impl;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.schema.ComposedSchema;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.dto.FieldCondition;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
// ProfileSchemaRepository removed - use VisaProfileSchemaRegistry
import com.cosxai.legalcase.service.ConditionalFieldProcessor;
import com.cosxai.legalcase.util.JsonParsingUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

/**
 * Service for handling nested profile operations and dummy data
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NestedProfileServiceImpl {

    private final ProfileRepository profileRepository;

    private final VisaProfileSchemaRegistry schemaRegistry;

    private final LegalCaseRepository legalCaseRepository;

    private final ConditionalFieldProcessor conditionalFieldProcessor;

    /**
     * Apply dummy data to a specific field in the profile Uses existing profileDummyData
     * if available, otherwise falls back to schema
     * @param caseId The legal case ID
     * @param fieldPath The field path to apply dummy data to
     * @return Updated profile
     */
    @Transactional
    public Profile applyDummyDataToField(String caseId, String fieldPath) {
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Legal case", "id", caseId));

        if (legalCase.getVisaType() == null) {
            throw new IllegalStateException("Cannot apply dummy data: case has no visa type specified");
        }

        // Find the profile schema for the visa type
        ComposedSchema schema = schemaRegistry.getSchema(legalCase.getVisaType());
        if (schema == null) {
            throw new ResourceNotFoundException("Profile schema", "visaType", legalCase.getVisaType().toString());
        }

        // Find or create profile for the case
        Profile profile = profileRepository.findByCaseIdWithLegalCase(legalCase.getId())
            .orElse(createNewProfile(legalCase, schema));

        // Try to get dummy value from existing profileDummyData first
        Object dummyValue = null;
        boolean useExistingDummyData = false;
        try {
            // Check if the field already exists in profileDummyData
            dummyValue = getNestedValue(profile.getProfileDummyData(), fieldPath);
            if (dummyValue != null) {
                useExistingDummyData = true;
            }

            // If not found in profileDummyData, check if we already have dummy data
            // available from previous operations
            if (dummyValue == null) {
                // Get dummy data from schema as fallback
                dummyValue = schema.getDummyDataForField(fieldPath);
            }
        }
        catch (Exception e) {
            // Fallback to schema if profileDummyData doesn't have the field
            dummyValue = schema.getDummyDataForField(fieldPath);
        }

        if (dummyValue == null) {
            throw new IllegalArgumentException("No dummy data available for field: " + fieldPath);
        }

        // Apply dummy data to the specific field using Profile's built-in method
        // This properly maintains the dummyDataFields mapping
        try {
            boolean applied = profile.applyDummyDataToField(fieldPath, dummyValue);
            if (applied) {
                log.info("Applied dummy data to field {} for case: {}, value: {}", fieldPath, caseId, dummyValue);
            }
            else {
                log.info("Skipped dummy data for field {} for case: {} - field already has data", fieldPath, caseId);
            }
        }
        catch (Exception e) {
            log.error("Failed to apply dummy data to field {} for case {}: {}", fieldPath, caseId, e.getMessage());
            throw new IllegalArgumentException("Failed to apply dummy data to field: " + fieldPath, e);
        }

        // Update profile statistics based on profileDummyData (merged data)
        profile.setDataQualityScore(calculateDataQualityScore(profile.getProfileDummyData(), schema));
        profile.setFieldsPopulated(countPopulatedFields(profile.getProfileDummyData()));
        profile.setCompletionPercentage(calculateCompletionPercentage(profile.getProfileDummyData(), schema));

        Profile savedProfile = profileRepository.save(profile);

        log.info("Applied dummy data to field {} for case: {}, completion: {}%", fieldPath, caseId,
                savedProfile.getCompletionPercentage());

        return savedProfile;
    }

    /**
     * Recursively mark all fields in a dummy data structure as dummy fields This is
     * called when a parent object/map is empty and we need to mark all nested fields
     */
    private void markDummyFieldsRecursively(Map<String, Object> dummyData, String basePath, Profile profile) {
        for (Map.Entry<String, Object> entry : dummyData.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            String currentPath = basePath.isEmpty() ? key : basePath + "." + key;

            if (value instanceof Map) {
                // Recursively mark nested map fields
                markDummyFieldsRecursively((Map<String, Object>) value, currentPath, profile);
            }
            else if (value instanceof List) {
                markDummyListRecursively((List<Object>) value, currentPath, profile);
            }
            else {
                // Mark this field as dummy data
                profile.addDummyDataField(currentPath);
            }
        }
    }

    private void markDummyListRecursively(List<Object> dummyList, String basePath, Profile profile) {
        for (int i = 0; i < dummyList.size(); i++) {
            Object element = dummyList.get(i);
            String elementPath = basePath + "[" + i + "]";
            if (element instanceof Map) {
                markDummyFieldsRecursively((Map<String, Object>) element, elementPath, profile);
            }
            else if (element instanceof List) {
                markDummyListRecursively((List<Object>) element, elementPath, profile);
            }
            else {
                profile.addDummyDataField(elementPath);
            }
        }
    }

    private void ensureListSize(List<Object> list, int index) {
        while (list.size() <= index) {
            list.add(null);
        }
    }

    private List<Object> deepCopyList(List<Object> source) {
        if (source == null) {
            return null;
        }

        List<Object> copy = new ArrayList<>(source.size());
        for (Object element : source) {
            if (element instanceof Map) {
                copy.add(JsonParsingUtils.deepCopy((Map<String, Object>) element));
            }
            else if (element instanceof List) {
                copy.add(deepCopyList((List<Object>) element));
            }
            else {
                copy.add(element);
            }
        }
        return copy;
    }

    /**
     * Check if a value is considered empty
     */
    private boolean isEmptyValue(Object value) {
        if (value == null)
            return true;
        if (value instanceof String)
            return ((String) value).trim().isEmpty();
        if (value instanceof Collection)
            return ((Collection<?>) value).isEmpty();
        if (value instanceof Map)
            return ((Map<?, ?>) value).isEmpty();
        return false;
    }

    /**
     * Create a new profile for a legal case
     */
    private Profile createNewProfile(LegalCase legalCase, ComposedSchema schema) {
        Profile profile = Profile.builder()
            .legalCase(legalCase)
            .profileName("Profile for " + legalCase.getTitle())
            .status(Profile.ProfileStatus.EMPTY)
            .schemaVersion(schema.getSchemaVersion())
            .profileData(new HashMap<>())
            .profileDummyData(new HashMap<>()) // Initialize empty profileDummyData
            .completionPercentage(0)
            .dataQualityScore(BigDecimal.ZERO)
            .totalValidationIssues(0)
            .criticalValidationIssues(0)
            .fieldsPopulated(0)
            .build();

        // Initialize profileDummyData to match profileData
        profile.initializeProfileDummyData();

        return profile;
    }

    /**
     * Calculate data quality score based on completeness and accuracy
     */
    private BigDecimal calculateDataQualityScore(Map<String, Object> profileData, ComposedSchema schema) {
        List<String> allFieldPaths = schema.getAllRequiredFieldPaths();
        if (allFieldPaths.isEmpty()) {
            return BigDecimal.ONE;
        }

        int validFields = 0;
        for (String fieldPath : allFieldPaths) {
            Object value = getNestedValue(profileData, fieldPath);
            if (value != null && !isEmptyValue(value)) {
                validFields++;
            }
        }

        double score = (double) validFields / allFieldPaths.size();
        return BigDecimal.valueOf(score).setScale(4, java.math.RoundingMode.HALF_UP);
    }

    /**
     * Count populated fields in the profile data
     */
    private int countPopulatedFields(Map<String, Object> profileData) {
        return countPopulatedFieldsRecursively(profileData);
    }

    private int countPopulatedFieldsRecursively(Map<String, Object> data) {
        int count = 0;
        for (Object value : data.values()) {
            if (value instanceof Map) {
                count += countPopulatedFieldsRecursively((Map<String, Object>) value);
            }
            else if (!isEmptyValue(value)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Calculate completion percentage
     */
    private int calculateCompletionPercentage(Map<String, Object> profileData, ComposedSchema schema) {
        List<String> allFieldPaths = schema.getAllRequiredFieldPaths();
        if (allFieldPaths.isEmpty()) {
            return 100;
        }

        int completedFields = 0;
        for (String fieldPath : allFieldPaths) {
            Object value = getNestedValue(profileData, fieldPath);
            if (value != null && !isEmptyValue(value)) {
                completedFields++;
            }
        }

        return (completedFields * 100) / allFieldPaths.size();
    }

    /**
     * Get nested value from a map using dot notation path with array support Delegates to
     * FieldPathParser for consistent handling across the application
     */
    private Object getNestedValue(Map<String, Object> map, String path) {
        if (map == null || path == null) {
            return null;
        }
        try {
            return com.cosxai.legalcase.util.FieldPathParser.getValue(map, path);
        }
        catch (Exception e) {
            return null;
        }
    }

    // ========== CONDITIONAL LOGIC HELPER METHODS ==========

    /**
     * Remove a nested field from a map using dot notation path
     */
    private void removeNestedField(Map<String, Object> map, String fieldPath) {
        if (map == null || fieldPath == null || fieldPath.isEmpty()) {
            return;
        }

        String[] parts = fieldPath.split("\\.", 2);
        String currentField = parts[0];

        if (parts.length == 1) {
            // This is the final field, remove it
            map.remove(currentField);
            log.debug("Removed field: {}", fieldPath);
        }
        else {
            // Navigate to the nested map
            String remainingPath = parts[1];
            Object nestedObj = map.get(currentField);
            if (nestedObj instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> nestedMap = (Map<String, Object>) nestedObj;
                removeNestedField(nestedMap, remainingPath);
            }
        }
    }

    /**
     * Get all dummy field paths from dummy data structure
     */
    private Set<String> getAllDummyFieldPaths(Map<String, Object> dummyData, String prefix) {
        Set<String> paths = new HashSet<>();

        for (Map.Entry<String, Object> entry : dummyData.entrySet()) {
            String key = entry.getKey();
            String fullPath = prefix.isEmpty() ? key : prefix + "." + key;
            Object value = entry.getValue();

            if (value instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> nestedMap = (Map<String, Object>) value;
                paths.addAll(getAllDummyFieldPaths(nestedMap, fullPath));
            }
            else {
                paths.add(fullPath);
            }
        }

        return paths;
    }

}
