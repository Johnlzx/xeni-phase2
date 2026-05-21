package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.dto.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Service interface for Profile management
 */
public interface ProfileService {

    /**
     * Get profile by case ID
     * @param caseId Case ID
     * @return Profile if found
     */
    Optional<Profile> getProfileByCaseId(String caseId);

    /**
     * Get existing profile for the case or create a new one
     */
    Profile getOrCreateProfile(String caseId);

    ProfileChecklistResponse buildProfileChecklist(LegalCase legalCase, Map<String, Object> profileRawData,
            Map<String, Object> profileDummyData);

    /**
     * Create or update profile
     * @param profile Profile to save
     * @return Saved profile
     */
    Profile saveProfile(Profile profile);

    /**
     * Get field completion statistics
     * @param caseId Case ID
     * @return Field completion statistics
     */
    FieldCompletionStats getFieldCompletionStats(String caseId);

    /**
     * Update a specific field in the profile
     * @param caseId Case ID
     * @param fieldPath Field path (e.g., "personalDetails.title")
     * @param value New value
     * @return Updated profile
     */
    Profile updateProfileField(String caseId, String fieldPath, Object value);

    /**
     * Enhanced field update method supporting array operations through request body
     * @param caseId Case ID
     * @param fieldPath Field path (e.g., "personalDetails.addresses")
     * @param request Field update request with operation and value
     * @return Updated profile
     */
    Profile updateProfileFieldWithOperation(String caseId, String fieldPath, ProfileFieldUpdateRequest request);

    /**
     * Get schema information for a specific field
     * @param caseId Case ID
     * @param fieldPath Field path
     * @return Field schema information
     */
    ProfileFieldSchemaResponse getFieldSchema(String caseId, String fieldPath);

    /**
     * Calculate profile completion percentage based on schema requirements
     * @param caseId Case ID
     * @return Completion percentage (0-100)
     */
    int calculateProfileCompletionPercentage(String caseId);

    ProfileCompletionSummary getProfileCompletionSummary(String caseId);

    /**
     * Generate simplified profile summary message using ValidationMessageBuilder
     * @param caseId Case ID
     * @return ConversationMessage with summary content and validation data
     */
    ConversationMessageDto generateProfileSummaryResponse(String caseId);

    List<MissingFieldOption> getMissingFieldsList(String caseId);

    /**
     * Profile completion summary DTO
     */
    record ProfileCompletionSummary(String profileId, String caseId, Profile.ProfileStatus status,
            Integer completionPercentage, BigDecimal dataQualityScore, Integer totalValidationIssues,
            Integer criticalValidationIssues, List<String> criticalMissingData, List<String> recommendations) {
    }

    /**
     * Data conflict DTO
     */
    record DataConflict(String field, List<String> conflictBetween, String resolution, Object resolvedValue) {
    }

    /**
     * Empty fields grouped by category
     */
    record EmptyFieldsByCategory(List<Profile.EmptyFieldInfo> personalDetails,
            List<Profile.EmptyFieldInfo> applicationDetails, List<Profile.EmptyFieldInfo> identityDocuments,
            List<Profile.EmptyFieldInfo> sponsorshipDetails, List<Profile.EmptyFieldInfo> englishLanguage,
            List<Profile.EmptyFieldInfo> healthAndMedical, List<Profile.EmptyFieldInfo> other) {
    }

    /**
     * Field completion statistics
     */
    record FieldCompletionStats(Integer totalFields, Integer fieldsPopulated, Integer fieldsRemainingEmpty,
            Integer requiredFieldsEmpty, Integer optionalFieldsEmpty, Double completionPercentage) {
    }

}
