package com.cosxai.legalcase.util;

import com.cosxai.legalcase.dto.MissingFieldOption;
import com.cosxai.legalcase.service.ProfileService;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.List;

/**
 * Utility class for handling missing fields logic Provides consistent missing fields
 * filtering and formatting across the application
 */
@UtilityClass
public class MissingFieldsHelper {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(MissingFieldsHelper.class);

    /**
     * Get missing fields filtered by selected field paths
     * @param profileService The profile service to get missing fields
     * @param caseId The case ID
     * @param selectedFields List of field paths to filter by (null or empty means all
     * fields)
     * @return Filtered list of missing fields
     */
    public static List<MissingFieldOption> getFilteredMissingFields(ProfileService profileService, String caseId,
            List<String> selectedFields) {
        try {
            // Get all missing fields from ProfileService
            List<MissingFieldOption> allMissingFields = profileService.getMissingFieldsList(caseId);

            // If specific fields are selected, filter the list
            if (selectedFields != null && !selectedFields.isEmpty()) {
                return allMissingFields.stream()
                    .filter(field -> selectedFields.contains(field.getFieldPath()))
                    .toList();
            }

            // Otherwise, return all missing fields
            return allMissingFields;
        }
        catch (Exception e) {
            log.warn("Could not load missing fields for case: {}", caseId, e);
            return new ArrayList<>();
        }
    }

    /**
     * Build formatted missing information text from missing fields
     * @param missingFields List of missing field options
     * @return Formatted text describing missing information
     */
    public static String buildMissingInformationText(List<MissingFieldOption> missingFields) {
        if (missingFields == null || missingFields.isEmpty()) {
            return "Additional documentation and information as needed for your case";
        }

        // Build formatted missing information text
        StringBuilder missingInfo = new StringBuilder();
        for (MissingFieldOption field : missingFields) {
            // Format the display name to be more user-friendly
            String displayName = formatDisplayName(field.getDisplayName());
            missingInfo.append("- ").append(displayName);
            if (field.getDescription() != null && !field.getDescription().trim().isEmpty()) {
                missingInfo.append(" (").append(field.getDescription()).append(")");
            }
            missingInfo.append(System.lineSeparator()).append(System.lineSeparator());
        }

        return missingInfo.toString().trim();
    }

    /**
     * Format display name to be more user-friendly Converts technical field paths to
     * readable names
     * @param displayName The original display name
     * @return Formatted user-friendly display name
     */
    private static String formatDisplayName(String displayName) {
        if (displayName == null || displayName.trim().isEmpty()) {
            return "Missing Information";
        }

        // Handle technical field paths like "Uk Visits[0] → TravelHistory UkVisits[0]
        // EntryDate"
        if (displayName.contains("→")) {
            // Extract the last part after the last arrow as it's usually the most
            // specific
            String[] parts = displayName.split("→");
            String lastPart = parts[parts.length - 1].trim();

            // Clean up the field name
            return cleanFieldName(lastPart);
        }

        // Clean up simple field names
        return cleanFieldName(displayName);
    }

    /**
     * Clean up field names to be more readable
     * @param fieldName The field name to clean
     * @return Cleaned field name
     */
    private static String cleanFieldName(String fieldName) {
        if (fieldName == null)
            return "Missing Information";

        // Remove array indices like [0], [1], etc.
        String cleaned = fieldName.replaceAll("\\[\\d+\\]", "");

        // Replace common technical terms with user-friendly names
        cleaned = cleaned.replace("UkVisits", "UK Visits");
        cleaned = cleaned.replace("EntryDate", "Entry Date");
        cleaned = cleaned.replace("ExitDate", "Exit Date");
        cleaned = cleaned.replace("TravelHistory", "Travel History");
        cleaned = cleaned.replace("DateOfBirth", "Date of Birth");
        cleaned = cleaned.replace("PersonalDetails", "Personal Details");
        cleaned = cleaned.replace("PassportNumber", "Passport Number");
        cleaned = cleaned.replace("GivenName", "Given Name");
        cleaned = cleaned.replace("FamilyName", "Family Name");

        // Add spaces before capital letters (camelCase to readable)
        cleaned = cleaned.replaceAll("([a-z])([A-Z])", "$1 $2");

        return cleaned.trim();
    }

    /**
     * Get missing fields and build formatted text in one call
     * @param profileService The profile service to get missing fields
     * @param caseId The case ID
     * @param selectedFields List of field paths to filter by (null or empty means all
     * fields)
     * @return Formatted text describing missing information
     */
    public static String getMissingInformationText(ProfileService profileService, String caseId,
            List<String> selectedFields) {
        try {
            List<MissingFieldOption> missingFields = getFilteredMissingFields(profileService, caseId, selectedFields);
            return buildMissingInformationText(missingFields);
        }
        catch (Exception e) {
            log.warn("Could not build missing information for case: {}", caseId, e);
            return "Additional documentation and information required for your case";
        }
    }

    /**
     * Build formatted missing fields description for prompt parameters (used in
     * EmailDraftServiceImpl)
     * @param missingFields List of missing field options
     * @return Formatted description with categories for AI prompts
     */
    public static String buildMissingFieldsDescription(List<MissingFieldOption> missingFields) {
        if (missingFields == null || missingFields.isEmpty()) {
            return "";
        }

        StringBuilder fieldsDescription = new StringBuilder();
        for (MissingFieldOption field : missingFields) {
            fieldsDescription.append("- ")
                .append(field.getDisplayName())
                .append(" (")
                .append(field.getCategory())
                .append(")");
            if (field.getDescription() != null && !field.getDescription().trim().isEmpty()) {
                fieldsDescription.append(": ").append(field.getDescription());
            }
            fieldsDescription.append("\n");
        }
        return fieldsDescription.toString();
    }

}