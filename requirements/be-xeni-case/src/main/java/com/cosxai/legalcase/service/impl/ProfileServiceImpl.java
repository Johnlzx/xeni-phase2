package com.cosxai.legalcase.service.impl;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.dto.*;
import com.cosxai.legalcase.enums.ConversationType;
import com.cosxai.legalcase.enums.MessageType;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.LegalValidationResultRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.schema.ComposedSchema;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.util.FieldPathParser;
import com.cosxai.legalcase.util.JsonSchemaValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static com.cosxai.legalcase.service.CaseMessageFactory.SYS_RESP_002_TEMPLATE;

/**
 * Implementation of ProfileService
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProfileServiceImpl implements ProfileService {

    private final ProfileRepository profileRepository;

    private final VisaProfileSchemaRegistry schemaRegistry;

    private final LegalCaseRepository legalCaseRepository;

    private final LegalValidationResultRepository validationResultRepository;

    private final JsonSchemaValidator jsonSchemaValidator;

    private final CaseMessageFactory messageFactory;

    @Override
    public Optional<Profile> getProfileByCaseId(String caseId) {
        return profileRepository.findByCaseId(caseId);
    }

    @Override
    public Profile getOrCreateProfile(String caseId) {
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new ResourceNotFoundException("Legal case", "id", caseId));

        // Try to find existing profile
        Optional<Profile> existingProfile = profileRepository.findByCaseId(caseId);

        if (existingProfile.isPresent()) {
            Profile profile = existingProfile.get();
            log.info("Using existing profile: {} for case: {}", profile.getId(), caseId);
            return profile;
        }

        // Create new profile with proper JSON field initialization
        Profile newProfile = Profile.builder()
            .legalCase(legalCase)
            .profileData(new HashMap<>())
            .profileDummyData(new HashMap<>()) // Initialize empty profileDummyData
            .manualOverrideFields(new HashSet<>())
            .status(Profile.ProfileStatus.EMPTY)
            .completionPercentage(0)
            .dataQualityScore(BigDecimal.ZERO)
            .totalValidationIssues(0)
            .criticalValidationIssues(0)
            .fieldsPopulated(0)
            .fieldsRemainingEmpty(0)
            .lastConsolidationAt(LocalDateTime.now())
            .build();

        // Initialize summary fields with empty objects using setter methods
        newProfile.setConsolidationSummary(new HashMap<>());
        newProfile.setValidationSummary(new HashMap<>());

        // Initialize profileDummyData to match profileData
        newProfile.initializeProfileDummyData();

        Profile savedProfile = profileRepository.save(newProfile);
        log.info("Created new profile: {} for case: {}", savedProfile.getId(), caseId);

        return savedProfile;
    }

    @Override
    public Profile saveProfile(Profile profile) {
        return profileRepository.save(profile);
    }

    @Override
    public ProfileCompletionSummary getProfileCompletionSummary(String caseId) {
        Optional<Profile> profileOpt = profileRepository.findByCaseId(caseId);

        if (profileOpt.isEmpty()) {
            return new ProfileCompletionSummary(null, caseId, Profile.ProfileStatus.EMPTY, 0, BigDecimal.ZERO, 0, 0,
                    List.of(), List.of());
        }

        Profile profile = profileOpt.get();
        return new ProfileCompletionSummary(profile.getId(), caseId, profile.getStatus(),
                profile.getCompletionPercentage(), profile.getDataQualityScore(), profile.getTotalValidationIssues(),
                profile.getCriticalValidationIssues(),
                profile.getCriticalMissingData() != null ? profile.getCriticalMissingData() : List.of(),
                profile.getRecommendations() != null ? profile.getRecommendations() : List.of());
    }

    @Override
    public FieldCompletionStats getFieldCompletionStats(String caseId) {
        Optional<Profile> profileOpt = profileRepository.findByCaseId(caseId);
        if (profileOpt.isEmpty()) {
            return new FieldCompletionStats(0, 0, 0, 0, 0, 0.0);
        }

        Profile profile = profileOpt.get();
        Integer fieldsPopulated = profile.getFieldsPopulated();
        Integer fieldsRemainingEmpty = profile.getFieldsRemainingEmpty();
        Integer totalFields = fieldsPopulated + fieldsRemainingEmpty;

        List<Profile.EmptyFieldInfo> emptyFields = profile.getEmptyFieldsForCompletion();
        long requiredFieldsEmpty = emptyFields.stream().filter(field -> field.required()).count();
        long optionalFieldsEmpty = emptyFields.stream().filter(field -> !field.required()).count();

        Double completionPercentage = totalFields > 0
                ? (fieldsPopulated.doubleValue() / totalFields.doubleValue()) * 100 : 0.0;

        return new FieldCompletionStats(totalFields, fieldsPopulated, fieldsRemainingEmpty, (int) requiredFieldsEmpty,
                (int) optionalFieldsEmpty, completionPercentage);
    }

    @Override
    @Transactional
    public Profile updateProfileField(String caseId, String fieldPath, Object value) {
        Profile profile = profileRepository.findByCaseId(caseId)
            .orElseThrow(() -> new IllegalArgumentException("Profile not found for case: " + caseId));

        Map<String, Object> profileData = profile.getProfileData();
        if (profileData == null) {
            profileData = new HashMap<>();
            profile.setProfileData(profileData);
        }

        // Update the field using the field path
        updateNestedField(profileData, fieldPath, value);

        // Remove the field from dummyDataFields since user provided actual data
        profile.removeDummyFieldsForPath(fieldPath);

        // Recalculate completion percentage
        profile.updateCompletionPercentage();

        return profileRepository.save(profile);
    }

    /**
     * Enhanced field update method - simplified to only support SET operations All
     * operations are now SET operations (full replacement for arrays)
     */
    @Transactional
    public Profile updateProfileFieldWithOperation(String caseId, String fieldPath, ProfileFieldUpdateRequest request) {
        // Validate the request
        request.validate();

        Profile profile = getOrCreateProfile(caseId);

        // Ensure profileDummyData is initialized
        profile.initializeProfileDummyData();

        // Use Profile's new method to update both profileData and profileDummyData
        // This will also remove dummy data marking when user provides actual data
        profile.updateProfileDataAndSync(fieldPath, request.getValue());

        log.debug("Updated field {} for case {} with value type: {}", fieldPath, caseId,
                request.getValue() != null ? request.getValue().getClass().getSimpleName() : "null");

        // Recalculate completion percentage based on profileDummyData (merged data for
        // display)
        profile.updateCompletionPercentage();

        return profileRepository.save(profile);
    }

    /**
     * Enhanced updateNestedField method with array indexing support.
     *
     * Now supports: - Simple paths: "firstName", "personalDetails.email" - Array
     * indexing: "addresses[0].street", "contacts[1].phones[0]" - Mixed notation:
     * "personalDetails.addresses[1].details.zipCode"
     */
    private void updateNestedField(Map<String, Object> data, String fieldPath, Object value) {
        try {
            // Use enhanced field path parser for array indexing support
            FieldPathParser.setValue(data, fieldPath, value);
            log.debug("Successfully updated field path: {} with value type: {}", fieldPath,
                    value != null ? value.getClass().getSimpleName() : "null");
        }
        catch (Exception e) {
            log.error("Failed to update field path: {} with error: {}", fieldPath, e.getMessage());
            // Fallback to legacy method for backward compatibility
            updateNestedFieldLegacy(data, fieldPath, value);
        }
    }

    /**
     * Legacy updateNestedField method for backward compatibility. Only supports simple
     * dot notation without array indexing.
     */
    private void updateNestedFieldLegacy(Map<String, Object> data, String fieldPath, Object value) {
        String[] pathParts = fieldPath.split("\\.");
        Map<String, Object> current = data;

        // Navigate to the parent object
        for (int i = 0; i < pathParts.length - 1; i++) {
            String part = pathParts[i];
            if (!current.containsKey(part)) {
                current.put(part, new HashMap<String, Object>());
            }
            current = (Map<String, Object>) current.get(part);
        }

        // Set the final value
        String finalKey = pathParts[pathParts.length - 1];
        current.put(finalKey, value);
    }

    /**
     * Enhanced getNestedValue method with array indexing support.
     *
     * Now supports: - Simple paths: "firstName", "personalDetails.email" - Array
     * indexing: "addresses[0].street", "contacts[1].phones[0]" - Mixed notation:
     * "personalDetails.addresses[1].details.zipCode"
     */
    private Object getNestedValue(Map<String, Object> data, String fieldPath) {
        if (data == null) {
            return null;
        }

        try {
            // Use enhanced field path parser for array indexing support
            return FieldPathParser.getValue(data, fieldPath);
        }
        catch (Exception e) {
            log.debug("Failed to get value using enhanced parser, falling back to legacy method: {}", e.getMessage());
            // Fallback to legacy method for backward compatibility
            return getNestedValueLegacy(data, fieldPath);
        }
    }

    /**
     * Legacy getNestedValue method for backward compatibility. Only supports simple dot
     * notation without array indexing.
     */
    @SuppressWarnings("unchecked")
    private Object getNestedValueLegacy(Map<String, Object> data, String fieldPath) {
        if (data == null) {
            return null;
        }

        String[] pathParts = fieldPath.split("\\.");
        Object current = data;

        for (String part : pathParts) {
            if (current instanceof Map) {
                current = ((Map<String, Object>) current).get(part);
            }
            else {
                return null;
            }
        }

        return current;
    }

    @Override
    public int calculateProfileCompletionPercentage(String caseId) {
        log.debug("Calculating profile completion percentage for case: {}", caseId);

        // Get profile and legal case
        Profile profile = profileRepository.findByCaseId(caseId).orElse(null);
        if (profile == null) {
            log.debug("No profile found for case: {}, returning 0% completion", caseId);
            return 0;
        }

        LegalCase legalCase = legalCaseRepository.findById(caseId).orElse(null);
        if (legalCase == null || legalCase.getVisaType() == null) {
            log.debug("No legal case or visa type found for case: {}, returning 0% completion", caseId);
            return 0;
        }

        // Find the profile schema for the visa type
        ComposedSchema schema = schemaRegistry.getSchema(legalCase.getVisaType());
        if (schema == null) {
            log.debug("No profile schema found for visa type: {}, returning 0% completion", legalCase.getVisaType());
            return 0;
        }

        Map<String, Object> profileData = profile.getProfileData() != null ? profile.getProfileData() : new HashMap<>();

        // Use the optimized calculation method
        return calculateProfileCompletionPercentageWithData(schema, profileData, caseId);
    }

    /**
     * Calculate profile completion percentage with provided data Ultra-simplified: Just
     * count what we have vs what's missing
     */
    private int calculateProfileCompletionPercentageWithData(ComposedSchema schema, Map<String, Object> profileData,
            String caseId) {
        // Get currently missing fields (what the validator says we still need)
        List<JsonSchemaValidator.MissingFieldInfo> currentlyMissing = jsonSchemaValidator
            .findAllMissingRequiredFieldsRecursively(schema.getJsonSchema(), profileData);

        // Count non-empty fields in the data
        int completedCount = countNonEmptyFields(profileData);
        int missingCount = currentlyMissing.size();

        // If we have fields but none are missing, we're 100% complete
        if (missingCount == 0 && completedCount > 0) {
            return 100;
        }

        // Total is what we have + what we're missing
        int totalFields = completedCount + missingCount;

        if (totalFields == 0) {
            log.debug("No fields in schema for case: {}, returning 100% completion", caseId);
            return 100;
        }

        int completionPercentage = (completedCount * 100) / totalFields;
        log.debug("Profile completion for case {}: {}/{} fields completed ({}%)", caseId, completedCount, totalFields,
                completionPercentage);

        return completionPercentage;
    }

    /**
     * Simply count all non-empty leaf fields in the data
     */
    private int countNonEmptyFields(Map<String, Object> data) {
        if (data == null || data.isEmpty()) {
            return 0;
        }

        int count = 0;
        for (Object value : data.values()) {
            if (value instanceof Map) {
                // Recursively count fields in nested objects
                @SuppressWarnings("unchecked")
                Map<String, Object> nestedMap = (Map<String, Object>) value;
                count += countNonEmptyFields(nestedMap);
            }
            else if (value instanceof List) {
                // Count non-empty lists as one field
                List<?> list = (List<?>) value;
                if (!list.isEmpty()) {
                    count++;
                }
            }
            else if (!isFieldValueEmpty(value)) {
                // Count non-empty primitive values
                count++;
            }
        }
        return count;
    }

    /**
     * Recursively resolve all $ref references in a field definition
     * @param fieldDefinition The field definition that may contain $ref references
     * @param schema The ComposedSchema to resolve references from
     * @return A fully resolved field definition with all $ref references expanded
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveAllRefs(Map<String, Object> fieldDefinition, ComposedSchema schema) {
        if (fieldDefinition == null || fieldDefinition.isEmpty()) {
            return fieldDefinition;
        }

        Map<String, Object> resolved = new HashMap<>(fieldDefinition);

        // If this field definition itself contains a $ref, resolve it first
        if (resolved.containsKey("$ref")) {
            String ref = (String) resolved.get("$ref");
            Map<String, Object> refResolved = schema.resolveJsonSchemaRef(ref);
            // Merge the resolved definition, keeping any additional properties from the
            // original
            resolved = new HashMap<>(refResolved);
            // Copy non-$ref properties from original definition
            for (Map.Entry<String, Object> entry : fieldDefinition.entrySet()) {
                if (!"$ref".equals(entry.getKey())) {
                    resolved.put(entry.getKey(), entry.getValue());
                }
            }
        }

        // Resolve $ref in array items
        if ("array".equals(resolved.get("type")) && resolved.containsKey("items")) {
            Object items = resolved.get("items");
            if (items instanceof Map) {
                Map<String, Object> itemsMap = (Map<String, Object>) items;
                Map<String, Object> resolvedItems = resolveAllRefs(itemsMap, schema);
                resolved.put("items", resolvedItems);
            }
        }

        // Resolve $ref in object properties
        if ("object".equals(resolved.get("type")) && resolved.containsKey("properties")) {
            Object properties = resolved.get("properties");
            if (properties instanceof Map) {
                Map<String, Object> propertiesMap = (Map<String, Object>) properties;
                Map<String, Object> resolvedProperties = new HashMap<>();
                for (Map.Entry<String, Object> entry : propertiesMap.entrySet()) {
                    if (entry.getValue() instanceof Map) {
                        Map<String, Object> propertyDef = (Map<String, Object>) entry.getValue();
                        resolvedProperties.put(entry.getKey(), resolveAllRefs(propertyDef, schema));
                    }
                    else {
                        resolvedProperties.put(entry.getKey(), entry.getValue());
                    }
                }
                resolved.put("properties", resolvedProperties);
            }
        }

        return resolved;
    }

    /**
     * Check if a field value is considered empty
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

    /**
     * Extract applicant name from profile or case data
     */
    private String extractApplicantName(Profile profile, LegalCase legalCase) {
        // Try to get name from profile data
        Map<String, Object> profileData = profile.getProfileData();
        if (profileData != null) {
            Object personalDetails = profileData.get("personalDetails");
            if (personalDetails instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> details = (Map<String, Object>) personalDetails;
                Object fullName = details.get("fullName");
                if (fullName instanceof String && !((String) fullName).trim().isEmpty()) {
                    return (String) fullName;
                }
                Object firstName = details.get("firstName");
                Object lastName = details.get("lastName");
                if (firstName instanceof String && lastName instanceof String) {
                    String combinedName = ((String) firstName).trim() + " " + ((String) lastName).trim();
                    if (!combinedName.trim().isEmpty()) {
                        return combinedName.trim();
                    }
                }
            }
        }

        // Fallback to client name from legal case
        if (legalCase.getClientName() != null && !legalCase.getClientName().trim().isEmpty()) {
            return legalCase.getClientName();
        }

        return "this applicant";
    }

    /**
     * Get field description for email template based on field path
     */
    private String getFieldDescriptionFromPath(String fieldPath) {
        // You can customize this based on field types or add specific descriptions
        if (fieldPath.contains("startDate")) {
            return "e.g., 2024-01-15";
        }
        else if (fieldPath.contains("referenceNumber")) {
            return "reference number from your sponsor";
        }
        else if (fieldPath.contains("englishLanguage") || fieldPath.contains("languageTest")) {
            return "e.g., IELTS test results";
        }
        else if (fieldPath.contains("jobTitle")) {
            return "your exact job title";
        }
        else if (fieldPath.contains("occupationCode")) {
            return "SOC code for your role";
        }

        return null;
    }

    /**
     * Build profile checklist information for a legal case
     */
    public ProfileChecklistResponse buildProfileChecklist(LegalCase legalCase, Map<String, Object> profileRawData,
            Map<String, Object> profileDummyData) {
        if (legalCase.getVisaType() == null) {
            return ProfileChecklistResponse.builder()
                .profileId(legalCase.getProfileId())
                .completionPercentage(0)
                .totalFields(0)
                .completedFields(0)
                .categoryCompletions(Map.of())
                .build();
        }

        // Get the active profile schema
        ComposedSchema schema = schemaRegistry.getSchema(legalCase.getVisaType());
        if (schema == null) {
            throw new IllegalArgumentException(
                    "No active profile schema found for visa type: " + legalCase.getVisaType());
        }

        // Simplified approach: use the same logic as
        // calculateProfileCompletionPercentageWithData
        Map<String, Object> dataToValidate = profileRawData != null ? profileRawData : new HashMap<>();

        // Get currently missing fields with actual data (includes conditional fields)
        List<JsonSchemaValidator.MissingFieldInfo> currentlyMissingFields = jsonSchemaValidator
            .findAllMissingRequiredFieldsRecursively(schema.getJsonSchema(), dataToValidate);

        // Count completed fields directly from the data
        int completedFields = countNonEmptyFields(dataToValidate);

        // Simple calculation: total = completed + missing (never negative!)
        int totalFields = completedFields + currentlyMissingFields.size();

        // Calculate completion percentage directly (avoid duplicate validation calls)
        int completionPercentage = totalFields > 0 ? (completedFields * 100) / totalFields : 100;

        // Calculate category-level completions
        Map<String, ProfileCategoryCompletionDto> categoryCompletions = calculateCategoryCompletions(schema,
                profileRawData);

        log.info("Built profile checklist for case {} with {}% completion, {}/{} fields completed, {} categories",
                legalCase.getId(), completionPercentage, completedFields, totalFields, categoryCompletions.size());

        return ProfileChecklistResponse.builder()
            .profileId(legalCase.getProfileId())
            .completionPercentage(completionPercentage)
            .totalFields(totalFields)
            .completedFields(completedFields)
            .missingFieldsCount(currentlyMissingFields.size())
            .categoryCompletions(categoryCompletions)
            .build();
    }

    /**
     * Extract category name from field path root Examples: -
     * "familyDetails.spouse.givenName" -> "Family Details" - "personalDetails.firstName"
     * -> "Personal Details" - "employmentInformation.jobTitle" -> "Employment
     * Information"
     * @param fieldPath The field path
     * @return Formatted category name
     */
    private String extractCategoryFromFieldPath(String fieldPath) {
        if (fieldPath == null || fieldPath.trim().isEmpty()) {
            return "Other";
        }

        // Get the root path (first part before the dot)
        String rootPath = fieldPath.split("\\.")[0];

        // Convert camelCase to Title Case
        return rootPath;
    }

    /**
     * Calculate completion statistics for each profile category (first-level tabs)
     * @param schema The profile schema
     * @param profileData The current profile data
     * @return Map of category completion statistics
     */
    private Map<String, ProfileCategoryCompletionDto> calculateCategoryCompletions(ComposedSchema schema,
            Map<String, Object> profileData) {

        Map<String, ProfileCategoryCompletionDto> categoryCompletions = new HashMap<>();

        // Get all required field paths from schema
        List<String> allFieldPaths = schema.getAllRequiredFieldPaths();
        List<Set<String>> alternativeRequiredGroups = schema.getAlternativeRequiredGroups();

        // Group all fields by category
        Map<String, List<String>> fieldsByCategory = new HashMap<>();
        Map<String, List<String>> requiredFieldsByCategory = new HashMap<>();
        Map<String, List<Set<String>>> altGroupsByCategory = new HashMap<>();
        Map<String, List<Set<String>>> selectedGroupsByCategory = new HashMap<>();

        for (String fieldPath : allFieldPaths) {
            String categoryName = extractCategoryFromFieldPath(fieldPath);
            fieldsByCategory.computeIfAbsent(categoryName, k -> new ArrayList<>()).add(fieldPath);

            // Check if field is required
            if (schema.isFieldRequiredInJsonSchema(fieldPath)) {
                requiredFieldsByCategory.computeIfAbsent(categoryName, k -> new ArrayList<>()).add(fieldPath);
            }
        }

        for (Set<String> group : alternativeRequiredGroups) {
            if (group.isEmpty()) {
                continue;
            }
            String categoryName = extractCategoryFromFieldPath(group.iterator().next());
            altGroupsByCategory.computeIfAbsent(categoryName, k -> new ArrayList<>()).add(group);

            // Track which members are actually present in data
            for (String member : group) {
                Object value = getNestedValue(profileData, member);
                if (!isFieldValueEmpty(value)) {
                    selectedGroupsByCategory.computeIfAbsent(categoryName, k -> new ArrayList<>())
                        .add(Collections.singleton(member));
                }
            }
        }

        // Calculate completion for each category
        for (Map.Entry<String, List<String>> entry : fieldsByCategory.entrySet()) {
            String categoryName = entry.getKey();
            List<String> categoryFields = entry.getValue();
            List<String> categoryRequiredFields = requiredFieldsByCategory.getOrDefault(categoryName,
                    new ArrayList<>());
            List<Set<String>> categoryAltGroups = altGroupsByCategory.getOrDefault(categoryName, new ArrayList<>());
            Set<String> selectedGroupMembers = selectedGroupsByCategory.getOrDefault(categoryName, List.of())
                .stream()
                .flatMap(Set::stream)
                .collect(Collectors.toSet());

            // Build sets for faster lookup
            Set<String> groupedMembers = categoryAltGroups.stream().flatMap(Set::stream).collect(Collectors.toSet());
            Set<String> groupedPrefixes = new HashSet<>(groupedMembers);

            // Helper: skip fields that live under an alternative group prefix
            java.util.function.Predicate<String> isUnderGrouped = path -> {
                for (String prefix : groupedPrefixes) {
                    if (path.equals(prefix) || path.startsWith(prefix + ".") || path.startsWith(prefix + "[")) {
                        return true;
                    }
                }
                return false;
            };

            // Recompute totals treating each alternative group as a single slot
            Set<String> includedPaths = new LinkedHashSet<>();
            // Always include non-grouped paths
            categoryFields.stream().filter(path -> !isUnderGrouped.test(path)).forEach(includedPaths::add);
            // Include paths under selected group members
            categoryFields.stream()
                .filter(path -> selectedGroupMembers.stream()
                    .anyMatch(prefix -> path.equals(prefix) || path.startsWith(prefix + ".")
                            || path.startsWith(prefix + "[")))
                .forEach(includedPaths::add);

            Set<String> nonGroupedRequired = categoryRequiredFields.stream()
                .filter(path -> !isUnderGrouped.test(path))
                .collect(Collectors.toSet());
            Set<String> groupedRequired = categoryRequiredFields.stream()
                .filter(path -> selectedGroupMembers.stream()
                    .anyMatch(prefix -> path.equals(prefix) || path.startsWith(prefix + ".")
                            || path.startsWith(prefix + "[")))
                .collect(Collectors.toSet());

            int totalFields = includedPaths.size();
            int requiredFields = nonGroupedRequired.size() + groupedRequired.size()
                    + (selectedGroupMembers.isEmpty() && !categoryAltGroups.isEmpty() ? 1 : 0);
            int completedFields = 0;
            int completedRequiredFields = 0;

            // Count completed fields
            for (String fieldPath : includedPaths) {
                Object currentValue = getNestedValue(profileData, fieldPath);
                if (!isFieldValueEmpty(currentValue)) {
                    completedFields++;
                    if (nonGroupedRequired.contains(fieldPath)) {
                        completedRequiredFields++;
                    }
                    if (groupedRequired.contains(fieldPath)) {
                        completedRequiredFields++;
                    }
                }
            }

            // If no branch selected, count group slot as required and check completion
            if (selectedGroupMembers.isEmpty() && !categoryAltGroups.isEmpty()) {
                requiredFields = requiredFields + 0; // already accounted
                // completedRequiredFields stays as is (0 for this slot)
            }

            // Calculate completion percentage
            int finalRequiredFields = Math.min(requiredFields, totalFields);
            int finalCompletedRequired = Math.min(completedRequiredFields, finalRequiredFields);
            int completionPercentage = totalFields > 0 ? (completedFields * 100) / totalFields : 100;

            // Determine if category is complete (all required fields completed)
            boolean isComplete = finalRequiredFields == 0 || finalCompletedRequired == finalRequiredFields;

            // Convert category name to display name
            String displayName = convertCamelCaseToTitleCase(categoryName);

            ProfileCategoryCompletionDto completion = ProfileCategoryCompletionDto.builder()
                .categoryName(categoryName)
                .displayName(displayName)
                .totalFields(totalFields)
                .completedFields(completedFields)
                .completionPercentage(completionPercentage)
                .isComplete(isComplete)
                .requiredFields(finalRequiredFields)
                .completedRequiredFields(finalCompletedRequired)
                .build();

            categoryCompletions.put(categoryName, completion);
        }

        return categoryCompletions;
    }

    /**
     * Convert camelCase string to Title Case with spaces Examples: "personalDetails" ->
     * "Personal Details", "applicationDetails" -> "Application Details"
     */
    private String convertCamelCaseToTitleCase(String camelCase) {
        if (camelCase == null || camelCase.trim().isEmpty()) {
            return "Other";
        }

        // Insert space before uppercase letters and capitalize first letter
        String result = camelCase.replaceAll("([a-z])([A-Z])", "$1 $2");

        // Capitalize first letter
        return result.substring(0, 1).toUpperCase() + result.substring(1);
    }

    @Override
    public ProfileFieldSchemaResponse getFieldSchema(String caseId, String fieldPath) {
        // Get legal case to determine visa type
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new IllegalArgumentException("Legal case not found: " + caseId));

        if (legalCase.getVisaType() == null) {
            throw new IllegalStateException("Case has no visa type specified");
        }

        // Get the active profile schema
        ComposedSchema schema = schemaRegistry.getSchema(legalCase.getVisaType());
        if (schema == null) {
            throw new IllegalArgumentException(
                    "No active profile schema found for visa type: " + legalCase.getVisaType());
        }

        // Get complete field definition from JSON Schema including conditional logic
        // (if/then/else)
        Map<String, Object> fieldDefinition = schema.getCompleteFieldDefinition(fieldPath);
        if (fieldDefinition.isEmpty()) {
            throw new IllegalArgumentException("Field path not found in schema: " + fieldPath);
        }

        // Resolve all $ref references to provide complete schema to clients
        Map<String, Object> resolvedFieldDefinition = resolveAllRefs(fieldDefinition, schema);

        // Convert to structured FieldSchema
        FieldSchema structuredFieldDefinition = convertToFieldSchema(resolvedFieldDefinition);

        // Get current value from profile
        Profile profile = profileRepository.findByCaseId(caseId).orElse(null);
        Object currentValue = null;
        if (profile != null && profile.getProfileData() != null) {
            currentValue = getNestedValue(profile.getProfileData(), fieldPath);
        }

        // Get display information
        String displayName = (String) resolvedFieldDefinition.get("displayName");
        String category = (String) resolvedFieldDefinition.get("category");
        boolean required = schema.isFieldRequiredInJsonSchema(fieldPath);

        return ProfileFieldSchemaResponse.builder()
            .fieldPath(fieldPath)
            .type((String) resolvedFieldDefinition.get("type"))
            .displayName(displayName != null ? displayName : fieldPath)
            .category(category != null ? category : "Other")
            .required(required)
            .isArray("array".equals(resolvedFieldDefinition.get("type")))
            .fieldDefinition(structuredFieldDefinition)
            .currentValue(currentValue)
            .build();
    }

    /**
     * Convert Map-based JSON Schema to structured FieldSchema
     */
    @SuppressWarnings("unchecked")
    private FieldSchema convertToFieldSchema(Map<String, Object> jsonSchema) {
        if (jsonSchema == null || jsonSchema.isEmpty()) {
            return null;
        }

        FieldSchema.FieldSchemaBuilder builder = FieldSchema.builder();

        // Basic properties
        builder.type((String) jsonSchema.get("type"));
        builder.description((String) jsonSchema.get("description"));
        builder.title((String) jsonSchema.get("title"));

        // String constraints
        if (jsonSchema.containsKey("maxLength")) {
            builder.maxLength(((Number) jsonSchema.get("maxLength")).intValue());
        }
        if (jsonSchema.containsKey("minLength")) {
            builder.minLength(((Number) jsonSchema.get("minLength")).intValue());
        }
        builder.pattern((String) jsonSchema.get("pattern"));
        if (jsonSchema.containsKey("enum")) {
            List<Object> enumList = (List<Object>) jsonSchema.get("enum");
            builder.enumValues(enumList.stream().map(Object::toString).collect(Collectors.toList()));
        }

        // Number constraints
        if (jsonSchema.containsKey("minimum")) {
            builder.minimum((Number) jsonSchema.get("minimum"));
        }
        if (jsonSchema.containsKey("maximum")) {
            builder.maximum((Number) jsonSchema.get("maximum"));
        }
        if (jsonSchema.containsKey("exclusiveMinimum")) {
            builder.exclusiveMinimum((Boolean) jsonSchema.get("exclusiveMinimum"));
        }
        if (jsonSchema.containsKey("exclusiveMaximum")) {
            builder.exclusiveMaximum((Boolean) jsonSchema.get("exclusiveMaximum"));
        }
        if (jsonSchema.containsKey("multipleOf")) {
            builder.multipleOf((Number) jsonSchema.get("multipleOf"));
        }

        // Array constraints
        if (jsonSchema.containsKey("items")) {
            Object items = jsonSchema.get("items");
            if (items instanceof Map) {
                builder.items(convertToFieldSchema((Map<String, Object>) items));
            }
        }
        if (jsonSchema.containsKey("minItems")) {
            builder.minItems(((Number) jsonSchema.get("minItems")).intValue());
        }
        if (jsonSchema.containsKey("maxItems")) {
            builder.maxItems(((Number) jsonSchema.get("maxItems")).intValue());
        }
        if (jsonSchema.containsKey("uniqueItems")) {
            builder.uniqueItems((Boolean) jsonSchema.get("uniqueItems"));
        }

        // Object constraints
        if (jsonSchema.containsKey("properties")) {
            Map<String, Object> properties = (Map<String, Object>) jsonSchema.get("properties");
            Map<String, FieldSchema> convertedProperties = new HashMap<>();
            for (Map.Entry<String, Object> entry : properties.entrySet()) {
                if (entry.getValue() instanceof Map) {
                    convertedProperties.put(entry.getKey(),
                            convertToFieldSchema((Map<String, Object>) entry.getValue()));
                }
            }
            builder.properties(convertedProperties);
        }
        if (jsonSchema.containsKey("required")) {
            List<Object> requiredList = (List<Object>) jsonSchema.get("required");
            builder.required(requiredList.stream().map(Object::toString).collect(Collectors.toList()));
        }
        if (jsonSchema.containsKey("additionalProperties")) {
            builder.additionalProperties((Boolean) jsonSchema.get("additionalProperties"));
        }

        // Common constraints
        builder.defaultValue(jsonSchema.get("default"));
        if (jsonSchema.containsKey("examples")) {
            builder.examples((List<Object>) jsonSchema.get("examples"));
        }
        builder.constValue(jsonSchema.get("const"));

        // Metadata
        builder.format((String) jsonSchema.get("format"));
        if (jsonSchema.containsKey("readOnly")) {
            builder.readOnly((Boolean) jsonSchema.get("readOnly"));
        }
        if (jsonSchema.containsKey("writeOnly")) {
            builder.writeOnly((Boolean) jsonSchema.get("writeOnly"));
        }

        // Conditional logic support (if/then/else)
        if (jsonSchema.containsKey("if")) {
            builder.ifCondition((Map<String, Object>) jsonSchema.get("if"));
        }
        if (jsonSchema.containsKey("then")) {
            builder.thenCondition((Map<String, Object>) jsonSchema.get("then"));
        }
        if (jsonSchema.containsKey("else")) {
            builder.elseCondition((Map<String, Object>) jsonSchema.get("else"));
        }

        return builder.build();
    }

    /**
     * Build simplified summary content matching design mockup
     */
    private String buildSimplifiedSummaryContent(String applicantName, int completionPercentage,
            List<LegalValidationResult> validationResults) {
        StringBuilder content = new StringBuilder();

        // Main summary line (like design mockup)
        content.append(String.format("The application for %s is approximately %d%% complete", applicantName,
                completionPercentage));

        if (completionPercentage >= 80) {
            content.append(" and is currently on hold pending the submission of critical documentation.");
        }
        else {
            content.append(" and requires additional information to proceed.");
        }

        content.append("\n\n");

        // AI analysis confirmation (simplified)
        List<LegalValidationResult> passedValidations = validationResults.stream()
            .filter(r -> r.getStatus() == com.cosxai.legalcase.enums.ValidationStatus.PASSED)
            .collect(Collectors.toList());

        if (!passedValidations.isEmpty()) {
            content.append("The AI-driven analysis confirms that the applicant's ");
            List<String> confirmedItems = new ArrayList<>();

            // Check for common validation categories
            if (passedValidations.stream()
                .anyMatch(r -> r.getCategory() == com.cosxai.legalcase.enums.LegalRuleCategory.COS_VALIDATION)) {
                confirmedItems.add("Certificate of Sponsorship (CoS)");
            }
            if (passedValidations.stream()
                .anyMatch(r -> r.getCategory() == com.cosxai.legalcase.enums.LegalRuleCategory.PASSPORT_VALIDATION)) {
                confirmedItems.add("identity");
            }
            if (passedValidations.stream()
                .anyMatch(r -> r
                    .getCategory() == com.cosxai.legalcase.enums.LegalRuleCategory.ENGLISH_LANGUAGE_VALIDATION)) {
                confirmedItems.add("English language ability");
            }

            // Add educational qualifications check
            boolean hasEducationValidation = passedValidations.stream()
                .anyMatch(r -> r.getFieldPath() != null
                        && (r.getFieldPath().contains("qualification") || r.getFieldPath().contains("education")));
            if (hasEducationValidation) {
                confirmedItems.add("educational qualifications");
            }

            if (!confirmedItems.isEmpty()) {
                content.append(String.join(", ", confirmedItems));
                content.append(" meet the visa requirements.");

                // Add salary compliance if available
                if (passedValidations.stream()
                    .anyMatch(r -> r.getFieldPath() != null && r.getFieldPath().contains("salary"))) {
                    content.append(" The proposed salary is compliant with the rules.");
                }
            }
        }

        return content.toString();
    }

    /**
     * Determine message status based on validation results
     */
    private String determineStatus(List<LegalValidationResult> validationResults) {
        long criticalIssues = validationResults.stream()
            .filter(r -> r.getSeverity() == com.cosxai.legalcase.enums.ValidationSeverity.CRITICAL)
            .filter(r -> !Boolean.TRUE.equals(r.getIsResolved()))
            .count();

        if (criticalIssues > 0) {
            return "error";
        }

        long pendingIssues = validationResults.stream()
            .filter(r -> !Boolean.TRUE.equals(r.getIsResolved()) && !r.isIgnored())
            .count();

        if (pendingIssues > 0) {
            return "warning";
        }

        return "success";
    }

    /**
     * Create error message when summary generation fails
     */
    private ConversationMessageDto createErrorSummaryMessage(String caseId, String errorMessage) {
        return ConversationMessageDto.builder()
            .title("Profile Summary")
            .content("Unable to generate profile summary at this time: " + errorMessage)
            .icon("exclamation-triangle")
            .status("error")
            .messageType("PROFILE_SUMMARY")
            .build();
    }

    @Override
    public ConversationMessageDto generateProfileSummaryResponse(String caseId) {
        try {
            // Get basic data
            Profile profile = getOrCreateProfile(caseId);
            LegalCase legalCase = legalCaseRepository.findById(caseId).orElse(null);

            // Get completion percentage using standard calculation
            int completionPercentage = calculateProfileCompletionPercentage(caseId);

            // Build content with status-aware messaging
            String summaryContent = buildStatusAwareSummaryContent(legalCase.getClientName(), legalCase.getDocStatus(),
                    completionPercentage);

            // Create simplified ConversationMessageResponse (only essential fields)
            return ConversationMessageDto.builder()
                .id(generateUniqueMessageId())
                .content(summaryContent)
                .progress(completionPercentage)
                .conversationType(ConversationType.SUMMARY)
                .messageType(MessageType.ASSISTANT.name())
                .build();

        }
        catch (Exception e) {
            log.error("Failed to generate profile summary response for case: {}", caseId, e);
            return createErrorSummaryResponse(caseId, e.getMessage());
        }
    }

    /**
     * Build status-aware summary content with different messages based on case status
     */
    private String buildStatusAwareSummaryContent(String applicantName, CaseDocumentationStatus status,
            int completionPercentage) {
        StringBuilder content = new StringBuilder();

        // Build variables map with conditional issueCount
        Map<String, Object> variables = new HashMap<>();
        variables.put("clientName", applicantName);
        variables.put("caseStage", status.getDisplayName());
        variables.put("completionPercentage", completionPercentage);

        // Main status line with dynamic messaging using merged template
        content.append(messageFactory.processTemplate(SYS_RESP_002_TEMPLATE, variables));

        content.append("\n\n");

        return content.toString();
    }

    /**
     * Generate unique message ID
     */
    private String generateUniqueMessageId() {
        return "msg-" + java.util.UUID.randomUUID().toString();
    }

    /**
     * Create simplified error response when summary generation fails
     */
    private ConversationMessageDto createErrorSummaryResponse(String caseId, String errorMessage) {
        return ConversationMessageDto.builder()
            .id(generateUniqueMessageId())
            .threadId("error-" + caseId)
            .content("Unable to generate profile summary at this time: " + errorMessage)
            .icon("exclamation-triangle")
            .build();
    }

    @Override
    public List<MissingFieldOption> getMissingFieldsList(String caseId) {
        log.debug("Getting missing fields list for case: {}", caseId);

        // Get legal case information
        LegalCase legalCase = legalCaseRepository.findById(caseId)
            .orElseThrow(() -> new IllegalArgumentException("Legal case not found: " + caseId));

        // Get the profile schema and data for JSON Schema validation
        ComposedSchema schema = null;
        Map<String, Object> profileData = new HashMap<>();
        if (legalCase.getVisaType() != null) {
            schema = schemaRegistry.getSchema(legalCase.getVisaType());

            // Get current profile data
            Optional<Profile> profile = profileRepository.findByCaseId(caseId);
            if (profile.isPresent() && profile.get().getProfileData() != null) {
                profileData = profile.get().getProfileData();
            }
        }

        // Create final schema reference for lambda
        final ComposedSchema finalSchema = schema;

        // Use JSON Schema validator to find missing required fields
        List<MissingFieldOption> missingFields = new ArrayList<>();
        if (finalSchema != null) {
            List<JsonSchemaValidator.MissingFieldInfo> validatorMissingFields = jsonSchemaValidator
                .findAllMissingRequiredFieldsRecursively(finalSchema.getJsonSchema(), profileData);

            // Convert to MissingFieldOption format for dropdown selection
            for (JsonSchemaValidator.MissingFieldInfo validatorField : validatorMissingFields) {
                // Get enhanced field definition for complete schema info
                // Generate enhanced display name with hierarchical context
                String displayName = validatorField.getTitle();
                if (displayName == null || displayName.trim().isEmpty()) {
                    // Use the full path for context-aware display name
                    displayName = generateDisplayNameFromPath(validatorField.getFieldPath());
                }
                else {
                    // Even if title exists, add context for deeply nested fields
                    String[] pathParts = validatorField.getFieldPath().split("\\.");
                    if (pathParts.length > 2) {
                        // For deeply nested fields, prepend parent context
                        String parentContext = convertCamelCaseToTitleCase(pathParts[pathParts.length - 2]);
                        displayName = parentContext + " → " + displayName;
                    }
                }

                // Generate description from field path
                String description = getFieldDescriptionFromPath(validatorField.getFieldPath());

                missingFields.add(MissingFieldOption.builder()
                    .fieldPath(validatorField.getFieldPath())
                    .displayName(displayName)
                    .category(validatorField.getCategory())
                    .fieldType(validatorField.getFieldType())
                    .description(description)
                    .required(validatorField.isRequired())
                    .build());
            }
        }

        log.debug("Found {} missing fields for case: {}", missingFields.size(), caseId);
        return missingFields;
    }

    /**
     * Generate display name from field path with hierarchical context Examples: -
     * "identityDocuments.nationalIdentityCard.idCardNumber" -> "Identity Documents →
     * National Identity Card → ID Card Number" - "personalDetails.firstName" -> "Personal
     * Details → First Name" - "employmentInformation.jobTitle" -> "Employment Information
     * → Job Title"
     */
    private String generateDisplayNameFromPath(String fieldPath) {
        if (fieldPath == null || fieldPath.trim().isEmpty()) {
            return "Unknown Field";
        }

        String[] parts = fieldPath.split("\\.");

        // For single-part paths, just convert to title case
        if (parts.length == 1) {
            return convertCamelCaseToTitleCase(parts[0]);
        }

        // Build hierarchical display with contextual abbreviation
        StringBuilder displayName = new StringBuilder();

        // Determine how many parent levels to show based on depth
        int startIndex = 0;
        if (parts.length > 3) {
            // For very deep paths, show only last 3 levels for readability
            startIndex = parts.length - 3;
            displayName.append("... → ");
        }

        // Build the hierarchical path
        for (int i = startIndex; i < parts.length; i++) {
            String part = parts[i];

            // Handle array indices in the path
            if (part.contains("[")) {
                String fieldName = part.substring(0, part.indexOf("["));
                // Remove array index for cleaner display
                displayName.append(convertCamelCaseToTitleCase(fieldName));
            }
            else {
                // Special handling for common abbreviations and terms
                String converted = convertFieldNameWithContext(part);
                displayName.append(converted);
            }

            // Add separator except for last element
            if (i < parts.length - 1) {
                displayName.append(" → ");
            }
        }

        return displayName.toString();
    }

    /**
     * Convert field name with context awareness Handles common abbreviations and
     * domain-specific terms
     */
    private String convertFieldNameWithContext(String fieldName) {
        // Common field name mappings for better readability
        Map<String, String> fieldMappings = Map.of("cos", "Certificate of Sponsorship", "soc", "SOC Code", "naric",
                "NARIC Statement", "ielts", "IELTS", "uk", "UK", "eu", "EU", "eea", "EEA", "dob", "Date of Birth",
                "nino", "National Insurance Number");

        // Check if it's a known abbreviation (case-insensitive)
        String lowerFieldName = fieldName.toLowerCase();
        for (Map.Entry<String, String> entry : fieldMappings.entrySet()) {
            if (lowerFieldName.equals(entry.getKey())) {
                return entry.getValue();
            }
        }

        // Special case handling before camelCase conversion
        String processedFieldName = fieldName;

        // First handle special "id" patterns before case conversion
        // Only for fields that start with "id" followed by uppercase (like "idCard")
        // but not for "identity" or similar words
        if (processedFieldName.startsWith("id") && processedFieldName.length() > 2
                && Character.isUpperCase(processedFieldName.charAt(2))) {
            processedFieldName = "ID" + processedFieldName.substring(2);
        }

        // Convert camelCase to Title Case
        String result = processedFieldName.replaceAll("([a-z])([A-Z])", "$1 $2");

        // Handle any remaining "Id" patterns that might appear
        if (result.contains("Id ") || result.endsWith("Id")) {
            // Replace standalone "Id" with "ID" but not when it's part of "Identity"
            result = result.replaceAll("\\bId\\b(?!entity)", "ID");
        }

        // Handle special cases for ID fields
        // Convert patterns like "ID Card Number" properly
        if (result.contains("ID")) {
            result = result.replaceAll("\\bID\\s*Card\\b", "ID Card");
            result = result.replaceAll("\\bId\\s*Card\\b", "ID Card");
        }

        // Capitalize first letter
        if (!result.isEmpty()) {
            result = result.substring(0, 1).toUpperCase() + result.substring(1);
        }

        // Clean up extra spaces
        result = result.replaceAll("\\s+", " ").trim();

        return result;
    }

    /**
     * Generate a compact display name with category context Alternative format: "ID Card
     * Number (Identity Documents)"
     */
    private String generateCompactDisplayNameFromPath(String fieldPath) {
        if (fieldPath == null || fieldPath.trim().isEmpty()) {
            return "Unknown Field";
        }

        String[] parts = fieldPath.split("\\.");

        // Get the field name (last part)
        String fieldName = parts[parts.length - 1];
        String displayFieldName = convertFieldNameWithContext(fieldName);

        // For single-part paths, return just the field name
        if (parts.length == 1) {
            return displayFieldName;
        }

        // Get the category (first part) for context
        String category = convertCamelCaseToTitleCase(parts[0]);

        // For deeply nested fields (3+ levels), also show immediate parent
        if (parts.length > 2) {
            String immediateParent = convertFieldNameWithContext(parts[parts.length - 2]);
            return String.format("%s (%s - %s)", displayFieldName, category, immediateParent);
        }

        // For 2-level paths, show category in parentheses
        return String.format("%s (%s)", displayFieldName, category);
    }

}
