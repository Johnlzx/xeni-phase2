package com.cosxai.legalcase.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.service.workflow.node.ProfileConsolidationNode;
import com.cosxai.legalcase.util.FieldPathParser;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Type;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Profile entity to store consolidated visa-related information from documents
 */
@Entity
@Table(name = "profiles")
@Getter
@Setter
@ToString(exclude = "legalCase")
@EqualsAndHashCode(callSuper = true, exclude = "legalCase")
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Profile extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @OneToOne
    @JoinColumn(name = "case_id", nullable = false)
    @JsonIgnore
    private LegalCase legalCase;

    @Column(name = "profile_name")
    private String profileName;

    @Column(name = "profile_status")
    @Enumerated(EnumType.STRING)
    private ProfileStatus status;

    @Column(name = "completion_percentage")
    private Integer completionPercentage;

    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "profile_data")
    private Map<String, Object> profileData = new HashMap<>();

    /**
     * Merged profile data including selected dummy data for specific fields. This is what
     * should be displayed in the UI, while profileData contains only actual user data.
     */
    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "profile_dummy_data")
    private Map<String, Object> profileDummyData = new HashMap<>();

    @Column(name = "schema_version")
    private String schemaVersion;

    @Column(name = "last_updated_from_document")
    private String lastUpdatedFromDocument;

    @Column(name = "last_consolidation_at")
    private LocalDateTime lastConsolidationAt;

    @Column(name = "data_quality_score", precision = 5, scale = 4)
    private BigDecimal dataQualityScore;

    @Column(name = "total_validation_issues")
    private Integer totalValidationIssues;

    @Column(name = "critical_validation_issues")
    private Integer criticalValidationIssues;

    @Column(name = "fields_populated")
    private Integer fieldsPopulated;

    @Column(name = "fields_remaining_empty")
    private Integer fieldsRemainingEmpty;

    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "consolidation_summary")
    private String consolidationSummaryJson;

    @Transient
    private Map<String, Object> consolidationSummary = new HashMap<>();

    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "validation_summary")
    private String validationSummaryJson;

    @Transient
    private Map<String, Object> validationSummary = new HashMap<>();

    /**
     * Set of field paths that contain dummy data for UI tagging
     */
    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "dummy_data_fields")
    private Set<String> dummyDataFields = new HashSet<>();

    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "manual_override_fields")
    private Set<String> manualOverrideFields = new HashSet<>();

    // Static ObjectMapper for JSON conversion
    @Transient
    private static final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * JPA lifecycle method to convert JSON strings to Map objects after loading from
     * database
     */
    @PostLoad
    private void convertJsonToMaps() {
        // Convert consolidation summary JSON to Map
        if (consolidationSummaryJson != null && !consolidationSummaryJson.trim().isEmpty()) {
            try {
                this.consolidationSummary = objectMapper.readValue(consolidationSummaryJson,
                        new TypeReference<Map<String, Object>>() {
                        });
            }
            catch (Exception e) {
                this.consolidationSummary = new HashMap<>();
            }
        }
        else {
            this.consolidationSummary = new HashMap<>();
        }

        // Convert validation summary JSON to Map
        if (validationSummaryJson != null && !validationSummaryJson.trim().isEmpty()) {
            try {
                this.validationSummary = objectMapper.readValue(validationSummaryJson,
                        new TypeReference<Map<String, Object>>() {
                        });
            }
            catch (Exception e) {
                this.validationSummary = new HashMap<>();
            }
        }
        else {
            this.validationSummary = new HashMap<>();
        }
    }

    /**
     * JPA lifecycle method to convert Map objects to JSON strings before persisting to
     * database
     */
    @PrePersist
    @PreUpdate
    private void convertMapsToJson() {
        // Convert consolidation summary Map to JSON
        if (consolidationSummary != null) {
            try {
                this.consolidationSummaryJson = objectMapper.writeValueAsString(consolidationSummary);
            }
            catch (Exception e) {
                this.consolidationSummaryJson = "{}";
            }
        }

        // Convert validation summary Map to JSON
        if (validationSummary != null) {
            try {
                this.validationSummaryJson = objectMapper.writeValueAsString(validationSummary);
            }
            catch (Exception e) {
                this.validationSummaryJson = "{}";
            }
        }
    }

    /**
     * Setter for consolidation summary that also updates the JSON field
     */
    public void setConsolidationSummary(Map<String, Object> consolidationSummary) {
        this.consolidationSummary = consolidationSummary != null ? consolidationSummary : new HashMap<>();
        try {
            this.consolidationSummaryJson = objectMapper.writeValueAsString(this.consolidationSummary);
        }
        catch (Exception e) {
            this.consolidationSummaryJson = "{}";
        }
    }

    /**
     * Setter for validation summary that also updates the JSON field
     */
    public void setValidationSummary(Map<String, Object> validationSummary) {
        this.validationSummary = validationSummary != null ? validationSummary : new HashMap<>();
        try {
            this.validationSummaryJson = objectMapper.writeValueAsString(this.validationSummary);
        }
        catch (Exception e) {
            this.validationSummaryJson = "{}";
        }
    }

    /**
     * Profile status enumeration
     */
    public enum ProfileStatus {

        EMPTY("Empty"), PARTIAL("Partial"), COMPLETE("Complete"), VALIDATED("Validated"),
        HAS_CONFLICTS("Has Conflicts"), HAS_CRITICAL_ISSUES("Has Critical Issues"), EXPIRED("Expired");

        private final String displayName;

        ProfileStatus(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

    }

    /**
     * Check if profile is complete based on completion percentage
     */
    public boolean isComplete() {
        return completionPercentage != null && completionPercentage >= 100;
    }

    /**
     * Check if profile has critical issues
     */
    public boolean hasCriticalIssues() {
        return criticalValidationIssues != null && criticalValidationIssues > 0;
    }

    /**
     * Update completion percentage and status based on available data
     */
    public void updateCompletionPercentage() {
        if (fieldsPopulated == null || fieldsRemainingEmpty == null) {
            this.completionPercentage = 0;
            this.status = ProfileStatus.EMPTY;
            return;
        }

        // Calculate completion based on populated vs total fields
        int totalFields = fieldsPopulated + fieldsRemainingEmpty;
        this.completionPercentage = totalFields > 0 ? (fieldsPopulated * 100) / totalFields : 0;

        // Update status based on completion and validation issues
        updateStatus();
    }

    private void updateStatus() {
        if (hasCriticalIssues()) {
            this.status = ProfileStatus.HAS_CRITICAL_ISSUES;
        }
        else if (hasDataConflicts()) {
            this.status = ProfileStatus.HAS_CONFLICTS;
        }
        else if (completionPercentage == 0) {
            this.status = ProfileStatus.EMPTY;
        }
        else if (completionPercentage < 100) {
            this.status = ProfileStatus.PARTIAL;
        }
        else {
            this.status = ProfileStatus.COMPLETE;
        }
    }

    private boolean hasDataConflicts() {
        if (consolidationSummary != null) {
            List<Map<String, Object>> conflicts = (List<Map<String, Object>>) consolidationSummary
                .get("data_conflicts_found");
            return conflicts != null && !conflicts.isEmpty();
        }
        return false;
    }

    /**
     * Get number of populated fields
     */
    public Integer getFieldsPopulated() {
        return fieldsPopulated != null ? fieldsPopulated : 0;
    }

    /**
     * Get number of remaining empty fields
     */
    public Integer getFieldsRemainingEmpty() {
        return fieldsRemainingEmpty != null ? fieldsRemainingEmpty : 0;
    }

    /**
     * Get data quality score from consolidation summary
     */
    public BigDecimal getDataQualityScore() {
        if (dataQualityScore != null) {
            return dataQualityScore;
        }

        if (consolidationSummary != null) {
            Object score = consolidationSummary.get("data_quality_score");
            if (score instanceof Number) {
                return BigDecimal.valueOf(((Number) score).doubleValue());
            }
        }
        return null;
    }

    /**
     * Get critical missing data from consolidation summary
     */
    public List<String> getCriticalMissingData() {
        if (consolidationSummary != null) {
            return (List<String>) consolidationSummary.get("critical_missing_data");
        }
        return null;
    }

    /**
     * Get recommendations from consolidation summary
     */
    public List<String> getRecommendations() {
        if (consolidationSummary != null) {
            return (List<String>) consolidationSummary.get("recommendations");
        }
        return null;
    }

    /**
     * Get dummy data fields set
     */
    public Set<String> getDummyDataFields() {
        return dummyDataFields != null ? dummyDataFields : new HashSet<>();
    }

    /**
     * Add a field path to dummy data fields set
     */
    public void addDummyDataField(String fieldPath) {
        if (dummyDataFields == null) {
            dummyDataFields = new HashSet<>();
        }
        dummyDataFields.add(fieldPath);
    }

    /**
     * Remove a field path from dummy data fields set
     */
    public void removeDummyDataField(String fieldPath) {
        if (dummyDataFields != null) {
            dummyDataFields.remove(fieldPath);
        }
    }

    /**
     * Check if a field path contains dummy data
     */
    public boolean isDummyDataField(String fieldPath) {
        return dummyDataFields != null && dummyDataFields.contains(fieldPath);
    }

    /**
     * Clear all dummy data field markings
     */
    public void clearDummyDataFields() {
        if (dummyDataFields != null) {
            dummyDataFields.clear();
        }
    }

    /**
     * Synchronize dummyDataFields with the current profileDummyData This method
     * identifies which fields in profileDummyData are different from profileData and
     * marks them as dummy fields
     */
    private void synchronizeDummyDataFields() {
        if (dummyDataFields == null) {
            dummyDataFields = new HashSet<>();
        }
        else {
            dummyDataFields.clear();
        }

        Map<String, Object> dummySource = profileDummyData != null ? profileDummyData : Collections.emptyMap();
        Map<String, Object> originalSource = profileData != null ? profileData : Collections.emptyMap();

        // Compare profileDummyData with profileData to identify dummy fields
        identifyDummyFields("", dummySource, originalSource);
    }

    /**
     * Recursively identify dummy fields by comparing dummy data with original data. A
     * field is considered dummy ONLY if it exists in profileDummyData but NOT in
     * profileData (originalData). If profileData has a value (even if different from
     * profileDummyData), it's real data, not dummy.
     */
    private void identifyDummyFields(String basePath, Map<String, Object> dummyData, Map<String, Object> originalData) {
        for (Map.Entry<String, Object> entry : dummyData.entrySet()) {
            String key = entry.getKey();
            Object dummyValue = entry.getValue();
            String currentPath = basePath.isEmpty() ? key : basePath + "." + key;

            Object originalValue = originalData.get(key);

            // If originalValue exists and is not empty, it's real data - NOT dummy
            // This is the key fix: presence of real data means the field is no longer
            // dummy
            if (originalValue != null && !isFieldValueEmpty(originalValue)) {
                // Real data exists, skip this field (don't mark as dummy)
                // For nested objects, still need to recurse to check nested fields
                if (dummyValue instanceof Map && originalValue instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> dummyMap = (Map<String, Object>) dummyValue;
                    @SuppressWarnings("unchecked")
                    Map<String, Object> originalMap = (Map<String, Object>) originalValue;
                    identifyDummyFields(currentPath, dummyMap, originalMap);
                }
                // For List<Map> (arrays of objects), recurse into elements
                else if (dummyValue instanceof List && originalValue instanceof List) {
                    @SuppressWarnings("unchecked")
                    List<Object> dummyList = (List<Object>) dummyValue;
                    @SuppressWarnings("unchecked")
                    List<Object> originalList = (List<Object>) originalValue;

                    // Compare each element in the lists
                    int maxSize = Math.max(dummyList.size(), originalList.size());
                    for (int i = 0; i < maxSize; i++) {
                        Object dummyElement = i < dummyList.size() ? dummyList.get(i) : null;
                        Object originalElement = i < originalList.size() ? originalList.get(i) : null;
                        String elementPath = currentPath + "[" + i + "]";

                        // If both elements are Maps, recursively compare them
                        if (dummyElement instanceof Map && originalElement instanceof Map) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> dummyElemMap = (Map<String, Object>) dummyElement;
                            @SuppressWarnings("unchecked")
                            Map<String, Object> originalElemMap = (Map<String, Object>) originalElement;
                            identifyDummyFields(elementPath, dummyElemMap, originalElemMap);
                        }
                        // If only dummy element exists (original is null/missing), mark
                        // as dummy
                        else if ((originalElement == null || isFieldValueEmpty(originalElement))
                                && dummyElement != null) {
                            addDummyDataField(elementPath);
                            if (dummyElement instanceof Map) {
                                markAllNestedFieldsAsDummy(elementPath, (Map<String, Object>) dummyElement);
                            }
                        }
                        // If original element exists, it's real data - don't mark as
                        // dummy
                    }
                }
                // If real data exists, don't mark as dummy even if values differ
                continue;
            }

            // Only mark as dummy if field exists in dummyData but not in originalData (or
            // originalData is empty)
            if ((originalValue == null || isFieldValueEmpty(originalValue)) && dummyValue != null) {
                // Field exists in dummy data but not in original data - it's a dummy
                // field
                addDummyDataField(currentPath);
                // If it's a complex object, mark all nested fields as dummy too
                if (dummyValue instanceof Map) {
                    markAllNestedFieldsAsDummy(currentPath, (Map<String, Object>) dummyValue);
                }
                else if (dummyValue instanceof List) {
                    markAllListElementsAsDummy(currentPath, (List<Object>) dummyValue);
                }
            }
        }
    }

    /**
     * Mark all nested fields in a map as dummy fields
     */
    private void markAllNestedFieldsAsDummy(String basePath, Map<String, Object> map) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            String currentPath = basePath + "." + key;

            addDummyDataField(currentPath);

            if (value instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> nestedMap = (Map<String, Object>) value;
                markAllNestedFieldsAsDummy(currentPath, nestedMap);
            }
            else if (value instanceof List) {
                @SuppressWarnings("unchecked")
                List<Object> list = (List<Object>) value;
                markAllListElementsAsDummy(currentPath, list);
            }
        }
    }

    /**
     * Mark all elements in a list as dummy fields
     */
    private void markAllListElementsAsDummy(String basePath, List<Object> list) {
        for (int i = 0; i < list.size(); i++) {
            Object element = list.get(i);
            String elementPath = basePath + "[" + i + "]";

            addDummyDataField(elementPath);

            if (element instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> elementMap = (Map<String, Object>) element;
                markAllNestedFieldsAsDummy(elementPath, elementMap);
            }
        }
    }

    /**
     * Get profile dummy data (merged data for UI display)
     */
    public Map<String, Object> getProfileDummyData() {
        return profileDummyData != null ? profileDummyData : new HashMap<>();
    }

    /**
     * Set profile dummy data (merged data for UI display) Also updates dummyDataFields to
     * maintain synchronization
     */
    public void setProfileDummyData(Map<String, Object> profileDummyData) {
        this.profileDummyData = profileDummyData != null ? profileDummyData : new HashMap<>();
        // Clear existing dummy data fields and recalculate based on the new dummy data
        if (dummyDataFields == null) {
            dummyDataFields = new HashSet<>();
        }
        else {
            dummyDataFields.clear();
        }
        // Re-populate dummy data fields by comparing with original profile data
        synchronizeDummyDataFields();
    }

    /**
     * Get manual override field paths, ensuring a non-null collection
     */
    public Set<String> getManualOverrideFields() {
        if (manualOverrideFields == null) {
            manualOverrideFields = new HashSet<>();
        }
        return manualOverrideFields;
    }

    /**
     * Track a field as manually overridden by the user
     * @param fieldPath Field path that was manually updated
     */
    public void addManualOverrideField(String fieldPath) {
        if (fieldPath == null || fieldPath.isBlank()) {
            return;
        }
        getManualOverrideFields().add(fieldPath);
    }

    /**
     * Remove a manual override marker if the field should be controlled by documents
     * again
     * @param fieldPath Field path to remove from manual override tracking
     */
    public void removeManualOverrideField(String fieldPath) {
        if (fieldPath == null || fieldPath.isBlank() || manualOverrideFields == null) {
            return;
        }
        manualOverrideFields.remove(fieldPath);
    }

    /**
     * Check whether a field is currently flagged as a manual override
     */
    public boolean isManualOverrideField(String fieldPath) {
        if (fieldPath == null || fieldPath.isBlank() || manualOverrideFields == null) {
            return false;
        }
        return manualOverrideFields.contains(fieldPath);
    }

    /**
     * Build a structured map containing only manually overridden values. This map uses
     * the same nested structure as profileData and can be passed to consolidation
     * workflows to preserve user edits.
     */
    public Map<String, Object> getManualOverrideDataSnapshot() {
        Map<String, Object> snapshot = new HashMap<>();

        Set<String> overrides = getManualOverrideFields();
        if (profileData == null || overrides.isEmpty()) {
            return snapshot;
        }

        for (String fieldPath : overrides) {
            try {
                Object value = com.cosxai.legalcase.util.FieldPathParser.getValue(profileData, fieldPath);
                if (value != null) {
                    com.cosxai.legalcase.util.FieldPathParser.setValue(snapshot, fieldPath, value);
                }
            }
            catch (Exception e) {
                // Ignore invalid paths but keep processing the rest
            }
        }

        return snapshot;
    }

    /**
     * Apply manual override values on top of consolidated data from documents. Manual
     * edits always win over automated consolidation results.
     * @param consolidatedData Newly consolidated profile data from documents
     * @return A merged map containing consolidated data plus manual overrides
     */
    public Map<String, Object> applyManualOverrides(Map<String, Object> consolidatedData) {
        Map<String, Object> merged = consolidatedData != null ? new HashMap<>(consolidatedData) : new HashMap<>();

        Set<String> overrides = getManualOverrideFields();
        if (profileData == null || overrides.isEmpty()) {
            return merged;
        }

        for (String fieldPath : overrides) {
            try {
                Object value = FieldPathParser.getValue(profileData, fieldPath);
                if (value != null) {
                    FieldPathParser.setValue(merged, fieldPath, value);
                }
            }
            catch (Exception e) {
                // Ignore invalid paths but keep processing the rest
            }
        }

        return merged;
    }

    /**
     * Initialize profile dummy data from profile data This should be called when creating
     * a new profile to ensure both fields are in sync
     */
    public void initializeProfileDummyData() {
        if (profileDummyData == null || profileDummyData.isEmpty()) {
            this.profileDummyData = new HashMap<>(getProfileData());
        }
        else {
            // Merge profileData into profileDummyData to ensure all real data is present
            // This handles cases where profileData was updated after profileDummyData was
            // created
            mergeProfileDataIntoDummyData();
        }
    }

    /**
     * Merge profileData into profileDummyData, ensuring real data takes precedence
     */
    private void mergeProfileDataIntoDummyData() {
        if (profileData == null || profileData.isEmpty()) {
            return;
        }

        if (profileDummyData == null) {
            profileDummyData = new HashMap<>();
        }

        // Deep merge profileData into profileDummyData
        deepMerge(profileDummyData, profileData);
    }

    /**
     * Deep merge source into target, with source values taking precedence
     */
    @SuppressWarnings("unchecked")
    private void deepMerge(Map<String, Object> target, Map<String, Object> source) {
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            String key = entry.getKey();
            Object sourceValue = entry.getValue();
            Object targetValue = target.get(key);

            if (sourceValue instanceof Map && targetValue instanceof Map) {
                // Recursively merge nested maps
                deepMerge((Map<String, Object>) targetValue, (Map<String, Object>) sourceValue);
            }
            else if (sourceValue instanceof List && targetValue instanceof List) {
                // Handle arrays by merging field-level within array elements
                mergeArrays((List<Object>) targetValue, (List<Object>) sourceValue);
            }
            else if (sourceValue != null && !isFieldValueEmpty(sourceValue)) {
                // Replace target value with source value (real data takes precedence)
                target.put(key, sourceValue);
            }
            // If sourceValue is empty/null, keep the existing dummy data in target
        }
    }

    /**
     * Merge two arrays with field-level merging for object elements
     */
    @SuppressWarnings("unchecked")
    private void mergeArrays(List<Object> targetArray, List<Object> sourceArray) {
        // Iterate through source array elements
        for (int i = 0; i < sourceArray.size(); i++) {
            Object sourceElement = sourceArray.get(i);

            if (i < targetArray.size()) {
                Object targetElement = targetArray.get(i);

                // If both elements are Maps (objects), merge them field by field
                if (sourceElement instanceof Map && targetElement instanceof Map) {
                    deepMerge((Map<String, Object>) targetElement, (Map<String, Object>) sourceElement);
                }
                else if (sourceElement != null && !isFieldValueEmpty(sourceElement)) {
                    // Replace with source element if it's not empty
                    targetArray.set(i, sourceElement);
                }
                // If sourceElement is empty/null, keep existing target element
            }
            else if (sourceElement != null && !isFieldValueEmpty(sourceElement)) {
                // Source array is longer, add new elements
                targetArray.add(sourceElement);
            }
        }
    }

    /**
     * Apply dummy data to a specific field. Only overrides empty field values. If field
     * already has data, silently skips without error. This merges the dummy data value
     * into profileDummyData while keeping profileData unchanged. For objects, recursively
     * applies dummy data only to empty sub-fields.
     * @param fieldPath The field path to apply dummy data to
     * @param dummyValue The dummy value to apply
     * @return true if dummy data was applied (fully or partially), false if no dummy data
     * was applied
     */
    public boolean applyDummyDataToField(String fieldPath, Object dummyValue) {
        // Ensure profileDummyData is initialized
        if (profileDummyData == null) {
            profileDummyData = new HashMap<>(getProfileData());
        }

        // Get current value from profileData (actual user data)
        Object currentValue = null;
        try {
            if (profileData != null) {
                currentValue = com.cosxai.legalcase.util.FieldPathParser.getValue(profileData, fieldPath);
            }
        }
        catch (Exception e) {
            // Field doesn't exist yet, which means it's empty
            currentValue = null;
        }

        // Also check the current value in profileDummyData
        // If profileDummyData has an empty object but profileData doesn't have the field,
        // we should still consider it empty
        Object currentDummyValue = null;
        try {
            if (profileDummyData != null) {
                currentDummyValue = com.cosxai.legalcase.util.FieldPathParser.getValue(profileDummyData, fieldPath);
            }
        }
        catch (Exception e) {
            currentDummyValue = null;
        }

        // If profileData doesn't have the field but profileDummyData has an empty object,
        // treat it as empty and apply dummy data
        if (currentValue == null && isFieldValueEmpty(currentDummyValue)) {
            currentValue = currentDummyValue;
        }

        // Apply dummy data recursively, respecting existing data at field level
        boolean applied = applyDummyDataRecursively(fieldPath, currentValue, dummyValue);

        return applied;
    }

    /**
     * Recursively apply dummy data only to empty fields
     * @param currentPath The current field path
     * @param currentValue The current value in profileData
     * @param dummyValue The dummy value to apply
     * @return true if any dummy data was applied
     */
    @SuppressWarnings("unchecked")
    private boolean applyDummyDataRecursively(String currentPath, Object currentValue, Object dummyValue) {
        boolean anyApplied = false;

        // If current value is empty, apply dummy data directly
        if (isFieldValueEmpty(currentValue)) {
            try {
                com.cosxai.legalcase.util.FieldPathParser.setValue(profileData, currentPath, dummyValue);

                // Since dummy data is now applied to real profileData, remove dummy field
                // markings
                // The data is no longer "dummy" but real user data
                // Use the efficient path-based removal instead of recursive traversal
                removeDummyFieldsForPath(currentPath);

                return true;
            }
            catch (Exception e) {
                throw new IllegalArgumentException("Failed to apply dummy data to field: " + currentPath, e);
            }
        }
        else {
            removeDummyFieldsForPath(currentPath);
        }

        // Handle List<Map> (array of objects)
        if (currentValue instanceof List && dummyValue instanceof List) {
            List<Object> currentList = (List<Object>) currentValue;
            List<Object> dummyList = (List<Object>) dummyValue;

            // Ensure the list structure exists in profileDummyData
            try {
                Object existingDummyValue = com.cosxai.legalcase.util.FieldPathParser.getValue(profileDummyData,
                        currentPath);
                if (!(existingDummyValue instanceof List)) {
                    // Initialize with a copy of current data to preserve existing
                    // elements
                    com.cosxai.legalcase.util.FieldPathParser.setValue(profileDummyData, currentPath,
                            new ArrayList<>(currentList));
                }
            }
            catch (Exception e) {
                // Path doesn't exist, create it with current data
                try {
                    com.cosxai.legalcase.util.FieldPathParser.setValue(profileDummyData, currentPath,
                            new ArrayList<>(currentList));
                }
                catch (Exception ex) {
                    throw new IllegalArgumentException("Failed to initialize list structure for path: " + currentPath,
                            ex);
                }
            }

            // Process each element in the lists
            int maxSize = Math.max(currentList.size(), dummyList.size());
            for (int i = 0; i < maxSize; i++) {
                String elementPath = currentPath + "[" + i + "]";

                Object currentElement = i < currentList.size() ? currentList.get(i) : null;
                Object dummyElement = i < dummyList.size() ? dummyList.get(i) : null;

                if (dummyElement != null) {
                    // If current element is null and dummy element is a Map, mark all
                    // nested fields
                    if (currentElement == null && dummyElement instanceof Map) {
                        markDummyFieldsRecursively((Map<String, Object>) dummyElement, elementPath);
                    }

                    boolean elementApplied = applyDummyDataRecursively(elementPath, currentElement, dummyElement);
                    if (elementApplied) {
                        anyApplied = true;
                    }
                }
            }
        }
        // Handle Map (object)
        else if (currentValue instanceof Map && dummyValue instanceof Map) {
            Map<String, Object> currentMap = (Map<String, Object>) currentValue;
            Map<String, Object> dummyMap = (Map<String, Object>) dummyValue;

            // Ensure the object structure exists in profileDummyData
            try {
                Object existingDummyValue = com.cosxai.legalcase.util.FieldPathParser.getValue(profileDummyData,
                        currentPath);
                if (!(existingDummyValue instanceof Map)) {
                    // Initialize with a copy of current data to preserve existing fields
                    com.cosxai.legalcase.util.FieldPathParser.setValue(profileDummyData, currentPath,
                            new HashMap<>(currentMap));
                }
            }
            catch (Exception e) {
                // Path doesn't exist, create it with current data
                try {
                    com.cosxai.legalcase.util.FieldPathParser.setValue(profileDummyData, currentPath,
                            new HashMap<>(currentMap));
                }
                catch (Exception ex) {
                    throw new IllegalArgumentException("Failed to initialize structure for path: " + currentPath, ex);
                }
            }

            for (Map.Entry<String, Object> dummyEntry : dummyMap.entrySet()) {
                String fieldKey = dummyEntry.getKey();
                Object dummyFieldValue = dummyEntry.getValue();
                String fieldPath = currentPath.isEmpty() ? fieldKey : currentPath + "." + fieldKey;

                // Get current value for this sub-field
                Object currentFieldValue = currentMap.get(fieldKey);

                // If the sub-field doesn't exist in current map, it's considered empty
                // In this case, if we're dealing with a nested Map, we need to mark all
                // nested fields
                if (currentFieldValue == null && dummyFieldValue instanceof Map) {
                    // Mark all nested dummy fields recursively since parent is empty
                    markDummyFieldsRecursively((Map<String, Object>) dummyFieldValue, fieldPath);
                }

                // Recursively apply dummy data to this sub-field
                boolean fieldApplied = applyDummyDataRecursively(fieldPath, currentFieldValue, dummyFieldValue);
                if (fieldApplied) {
                    anyApplied = true;
                }
            }
        }

        return anyApplied;
    }

    /**
     * Recursively mark all fields in a dummy data structure as dummy fields This is
     * called when a parent object/map is empty and we need to mark all nested fields
     */
    private void markDummyFieldsRecursively(Map<String, Object> dummyData, String basePath) {
        for (Map.Entry<String, Object> entry : dummyData.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            String currentPath = basePath.isEmpty() ? key : basePath + "." + key;

            if (value instanceof Map) {
                // Recursively mark nested map fields
                markDummyFieldsRecursively((Map<String, Object>) value, currentPath);
            }
            else if (value instanceof List) {
                // Handle List of objects
                List<Object> listValue = (List<Object>) value;
                for (int i = 0; i < listValue.size(); i++) {
                    Object listItem = listValue.get(i);
                    String elementPath = currentPath + "[" + i + "]";
                    if (listItem instanceof Map) {
                        markDummyFieldsRecursively((Map<String, Object>) listItem, elementPath);
                    }
                    else {
                        // Mark primitive value in list
                        addDummyDataField(elementPath);
                    }
                }
            }
            else {
                // Mark this field as dummy data
                addDummyDataField(currentPath);
            }
        }
    }

    /**
     * Remove all dummy field markings for a given path and its nested fields
     * @param basePath The base path to remove (e.g., "travelHistory")
     */
    public void removeDummyFieldsForPath(String basePath) {
        if (dummyDataFields == null || dummyDataFields.isEmpty()) {
            return;
        }

        // Remove the exact path
        dummyDataFields.remove(basePath);

        // Find all paths that start with our prefix and collect them for removal
        String prefix = basePath + ".";
        String arrayPrefix = basePath + "[";

        Set<String> toRemove = new HashSet<>();
        for (String fieldPath : dummyDataFields) {
            if (fieldPath.startsWith(prefix) || fieldPath.startsWith(arrayPrefix)) {
                toRemove.add(fieldPath);
            }
        }

        // Remove all collected paths
        dummyDataFields.removeAll(toRemove);
    }

    /**
     * Update profile data and sync profileDummyData for fields that don't have dummy data
     * This should be called when user updates actual profile data
     * @param fieldPath The field path that was updated
     * @param newValue The new actual value
     */
    public void updateProfileDataAndSync(String fieldPath, Object newValue) {
        // Update profileData
        if (profileData == null) {
            profileData = new HashMap<>();
        }
        try {
            com.cosxai.legalcase.util.FieldPathParser.setValue(profileData, fieldPath, newValue);
        }
        catch (Exception e) {
            throw new IllegalArgumentException("Failed to update profile data field: " + fieldPath, e);
        }

        // Remove dummy data marker since user provided actual data
        removeDummyFieldsForPath(fieldPath);
    }

    /**
     * Get detailed empty fields information for manual completion
     */
    public List<EmptyFieldInfo> getEmptyFieldsForCompletion() {
        if (consolidationSummary == null) {
            return generateDefaultEmptyFields();
        }

        List<EmptyFieldInfo> emptyFields = new ArrayList<>();

        // Get empty fields from consolidation summary if available
        List<Map<String, Object>> emptyFieldsData = (List<Map<String, Object>>) consolidationSummary
            .get("empty_fields_details");

        if (emptyFieldsData != null) {
            for (Map<String, Object> fieldData : emptyFieldsData) {
                String fieldPath = (String) fieldData.get("field_path");
                String displayName = (String) fieldData.get("display_name");
                String category = (String) fieldData.get("category");
                Boolean required = (Boolean) fieldData.get("required");
                String description = (String) fieldData.get("description");
                String fieldType = (String) fieldData.get("field_type");

                emptyFields.add(new EmptyFieldInfo(fieldPath, displayName, category,
                        required != null ? required : false, description, fieldType));
            }
        }
        else {
            // Fallback: analyze current data to find empty fields
            emptyFields = analyzeEmptyFields();
        }

        return emptyFields;
    }

    /**
     * Generate default empty fields when no consolidation data is available
     */
    private List<EmptyFieldInfo> generateDefaultEmptyFields() {
        List<EmptyFieldInfo> defaultFields = new ArrayList<>();

        // Define critical fields that are commonly empty
        defaultFields.add(new EmptyFieldInfo("personalDetails.title", "Title", "Personal Details", false,
                "Title (Mr, Mrs, Ms, Dr, etc.)", "text"));
        defaultFields.add(new EmptyFieldInfo("personalDetails.relationshipStatus", "Relationship Status",
                "Personal Details", true, "Current relationship status", "select"));
        defaultFields.add(new EmptyFieldInfo("personalDetails.countryOfBirth", "Country of Birth", "Personal Details",
                true, "Country where you were born", "country"));
        defaultFields.add(new EmptyFieldInfo("personalDetails.placeOfBirth", "Place of Birth", "Personal Details", true,
                "City/town where you were born", "text"));
        defaultFields.add(new EmptyFieldInfo("applicationDetails.intendedArrivalDate", "Intended Arrival Date",
                "Application Details", true, "When do you plan to arrive in the UK", "date"));
        defaultFields.add(new EmptyFieldInfo("applicationDetails.visaLength", "Visa Length", "Application Details",
                true, "How long do you want the visa for", "text"));

        return defaultFields;
    }

    /**
     * Analyze current profile data to find empty fields
     */
    private List<EmptyFieldInfo> analyzeEmptyFields() {
        List<EmptyFieldInfo> emptyFields = new ArrayList<>();

        if (profileData == null) {
            return generateDefaultEmptyFields();
        }

        // Analyze personal details
        analyzePersonalDetailsEmptyFields(profileData, emptyFields);

        // Analyze application details
        analyzeApplicationDetailsEmptyFields(profileData, emptyFields);

        // Analyze identity documents
        analyzeIdentityDocumentsEmptyFields(profileData, emptyFields);

        // Analyze sponsorship details
        analyzeSponsorshipDetailsEmptyFields(profileData, emptyFields);

        return emptyFields;
    }

    private void analyzePersonalDetailsEmptyFields(Map<String, Object> applicationData,
            List<EmptyFieldInfo> emptyFields) {
        Map<String, Object> personalDetails = (Map<String, Object>) applicationData.get("personalDetails");
        if (personalDetails == null)
            return;

        checkAndAddEmptyField(personalDetails, "title", "personalDetails.title", "Title", "Personal Details", false,
                "Title (Mr, Mrs, Ms, Dr, etc.)", "text", emptyFields);
        checkAndAddEmptyField(personalDetails, "relationshipStatus", "personalDetails.relationshipStatus",
                "Relationship Status", "Personal Details", true, "Current relationship status", "select", emptyFields);
        checkAndAddEmptyField(personalDetails, "countryOfBirth", "personalDetails.countryOfBirth", "Country of Birth",
                "Personal Details", true, "Country where you were born", "country", emptyFields);
        checkAndAddEmptyField(personalDetails, "placeOfBirth", "personalDetails.placeOfBirth", "Place of Birth",
                "Personal Details", true, "City/town where you were born", "text", emptyFields);
    }

    private void analyzeApplicationDetailsEmptyFields(Map<String, Object> applicationData,
            List<EmptyFieldInfo> emptyFields) {
        Map<String, Object> applicationDetails = (Map<String, Object>) applicationData.get("applicationDetails");
        if (applicationDetails == null)
            return;

        checkAndAddEmptyField(applicationDetails, "intendedArrivalDate", "applicationDetails.intendedArrivalDate",
                "Intended Arrival Date", "Application Details", true, "When do you plan to arrive in the UK", "date",
                emptyFields);
        checkAndAddEmptyField(applicationDetails, "visaLength", "applicationDetails.visaLength", "Visa Length",
                "Application Details", true, "How long do you want the visa for", "text", emptyFields);
        checkAndAddEmptyField(applicationDetails, "applicationLocation", "applicationDetails.applicationLocation",
                "Application Location", "Application Details", true, "Where will you submit your application", "text",
                emptyFields);
    }

    private void analyzeIdentityDocumentsEmptyFields(Map<String, Object> applicationData,
            List<EmptyFieldInfo> emptyFields) {
        Map<String, Object> identityDocs = (Map<String, Object>) applicationData.get("identityDocuments");
        if (identityDocs == null)
            return;

        Map<String, Object> passport = (Map<String, Object>) identityDocs.get("passport");
        if (passport != null) {
            checkAndAddEmptyField(passport, "issuingAuthority", "identityDocuments.passport.issuingAuthority",
                    "Passport Issuing Authority", "Identity Documents", true, "Authority that issued your passport",
                    "text", emptyFields);
            checkAndAddEmptyField(passport, "issueDate", "identityDocuments.passport.issueDate", "Passport Issue Date",
                    "Identity Documents", true, "Date when your passport was issued", "date", emptyFields);
        }
    }

    private void analyzeSponsorshipDetailsEmptyFields(Map<String, Object> applicationData,
            List<EmptyFieldInfo> emptyFields) {
        Map<String, Object> sponsorship = (Map<String, Object>) applicationData.get("sponsorshipDetails");
        if (sponsorship == null)
            return;

        checkAndAddEmptyField(sponsorship, "workStartDate", "sponsorshipDetails.workStartDate", "Work Start Date",
                "Sponsorship Details", true, "When will you start working", "date", emptyFields);
        checkAndAddEmptyField(sponsorship, "workEndDate", "sponsorshipDetails.workEndDate", "Work End Date",
                "Sponsorship Details", false, "When will your work contract end", "date", emptyFields);
    }

    /**
     * Check if a field value is truly empty, considering arrays and objects
     * @param value The field value to check
     * @return true if the value should be considered empty/missing
     */
    private boolean isFieldValueEmpty(Object value) {
        if (value == null) {
            return true;
        }

        // Check for empty strings
        if (value instanceof String) {
            return ((String) value).trim().isEmpty();
        }

        // Check for empty arrays/lists
        if (value instanceof List) {
            return ((List<?>) value).isEmpty();
        }

        // Check for empty maps/objects
        if (value instanceof Map) {
            return ((Map<?, ?>) value).isEmpty();
        }

        // For other types, convert to string and check if it's meaningfully empty
        String stringValue = value.toString().trim();
        return stringValue.isEmpty() || "null".equalsIgnoreCase(stringValue);
    }

    private void checkAndAddEmptyField(Map<String, Object> data, String fieldKey, String fieldPath, String displayName,
            String category, boolean required, String description, String fieldType, List<EmptyFieldInfo> emptyFields) {
        Object value = data.get(fieldKey);
        if (isFieldValueEmpty(value)) {
            emptyFields.add(new EmptyFieldInfo(fieldPath, displayName, category, required, description, fieldType));
        }
    }

    /**
     * Information about an empty field that needs to be completed
     */
    public record EmptyFieldInfo(String fieldPath, String displayName, String category, boolean required,
            String description, String fieldType) {
    }

}
