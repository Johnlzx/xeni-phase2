package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.dto.ProfileFieldUpdateRequest;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.LegalValidationResultRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.impl.ProfileServiceImpl;
import com.cosxai.legalcase.util.JsonSchemaValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for ProfileService basic operations Tests core CRUD operations and field
 * management
 */
@ExtendWith(MockitoExtension.class)
class ProfileServiceBasicTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private VisaProfileSchemaRegistry schemaRegistry;

    @Mock
    private LegalCaseRepository legalCaseRepository;

    @Mock
    private LegalValidationResultRepository validationResultRepository;

    @Mock
    private JsonSchemaValidator jsonSchemaValidator;

    @Mock
    private CaseMessageFactory caseMessageFactory;

    private ProfileServiceImpl profileService;

    private static final String CASE_ID = "test-case-id";

    private static final String PROFILE_ID = "test-profile-id";

    private Profile mockProfile;

    private LegalCase mockLegalCase;

    @BeforeEach
    void setUp() {
        profileService = new ProfileServiceImpl(profileRepository, schemaRegistry, legalCaseRepository,
                validationResultRepository, jsonSchemaValidator, caseMessageFactory);

        mockProfile = createMockProfile();
        mockLegalCase = createMockLegalCase();
    }

    @Test
    void getProfileByCaseId_shouldReturnProfile_whenProfileExists() {
        // Given
        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));

        // When
        Optional<Profile> result = profileService.getProfileByCaseId(CASE_ID);

        // Then
        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(PROFILE_ID);

        verify(profileRepository).findByCaseId(CASE_ID);
    }

    @Test
    void getProfileByCaseId_shouldReturnEmpty_whenProfileNotExists() {
        // Given
        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.empty());

        // When
        Optional<Profile> result = profileService.getProfileByCaseId(CASE_ID);

        // Then
        assertThat(result).isEmpty();

        verify(profileRepository).findByCaseId(CASE_ID);
    }

    @Test
    void updateProfileFieldWithOperation_shouldUpdateField_whenValidRequest() {
        // Given
        String fieldPath = "personalInfo.firstName";
        ProfileFieldUpdateRequest request = ProfileFieldUpdateRequest.builder()
            .value("John")

            .build();

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
        when(profileRepository.save(any(Profile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        Profile result = profileService.updateProfileFieldWithOperation(CASE_ID, fieldPath, request);

        // Then
        assertThat(result).isNotNull();
        verify(profileRepository).findByCaseId(CASE_ID);
        verify(profileRepository).save(mockProfile);
    }

    @Test
    void updateProfileFieldWithOperation_shouldThrowException_whenProfileNotFound() {
        // Given
        String fieldPath = "personalInfo.firstName";
        ProfileFieldUpdateRequest request = ProfileFieldUpdateRequest.builder()
            .value("John")

            .build();

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> profileService.updateProfileFieldWithOperation(CASE_ID, fieldPath, request))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("Legal case not found");

        verify(legalCaseRepository).findById(CASE_ID);
    }

    @Test
    void getOrCreateProfile_shouldReturnExistingProfile_whenProfileExists() {
        // Given
        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));

        // When
        Profile result = profileService.getOrCreateProfile(CASE_ID);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(PROFILE_ID);

        verify(profileRepository).findByCaseId(CASE_ID);
        verify(profileRepository, never()).save(any());
    }

    @Test
    void getOrCreateProfile_shouldCreateNewProfile_whenProfileNotExists() {
        // Given
        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(mockLegalCase));
        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.empty());
        when(profileRepository.save(any(Profile.class))).thenAnswer(invocation -> {
            Profile profile = invocation.getArgument(0);
            profile.setId("new-profile-id");
            return profile;
        });

        // When
        Profile result = profileService.getOrCreateProfile(CASE_ID);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo("new-profile-id");

        verify(profileRepository).findByCaseId(CASE_ID);
        verify(profileRepository).save(any(Profile.class));
    }

    @Test
    void saveProfile_shouldSaveProfile() {
        // Given
        when(profileRepository.save(mockProfile)).thenReturn(mockProfile);

        // When
        Profile result = profileService.saveProfile(mockProfile);

        // Then
        assertThat(result).isEqualTo(mockProfile);
        verify(profileRepository).save(mockProfile);
    }

    @Test
    void updateProfileField_shouldUpdateField_whenValidInput() {
        // Given
        String fieldPath = "personalInfo.firstName";
        Object fieldValue = "John";

        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));
        when(profileRepository.save(any(Profile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        Profile result = profileService.updateProfileField(CASE_ID, fieldPath, fieldValue);

        // Then
        assertThat(result).isNotNull();
        verify(profileRepository).findByCaseId(CASE_ID);
        verify(profileRepository).save(mockProfile);
    }

    @Test
    void calculateProfileCompletionPercentage_shouldReturnValidPercentage() {
        // Given
        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));

        // When
        double result = profileService.calculateProfileCompletionPercentage(CASE_ID);

        // Then
        assertThat(result).isBetween(0.0, 100.0);
        verify(profileRepository).findByCaseId(CASE_ID);
    }

    @Test
    void getProfileCompletionSummary_shouldReturnSummary() {
        // Given
        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));

        // When
        ProfileService.ProfileCompletionSummary result = profileService.getProfileCompletionSummary(CASE_ID);

        // Then
        assertThat(result).isNotNull();
        verify(profileRepository).findByCaseId(CASE_ID);
    }

    @Test
    void getFieldCompletionStats_shouldReturnStats() {
        // Given
        when(profileRepository.findByCaseId(CASE_ID)).thenReturn(Optional.of(mockProfile));

        // When
        ProfileService.FieldCompletionStats result = profileService.getFieldCompletionStats(CASE_ID);

        // Then
        assertThat(result).isNotNull();
        verify(profileRepository).findByCaseId(CASE_ID);
    }

    // Helper methods for creating test data

    private Profile createMockProfile() {
        Profile profile = new Profile();
        profile.setId(PROFILE_ID);
        profile.setCreatedAt(LocalDateTime.now());
        profile.setUpdatedAt(LocalDateTime.now());

        Map<String, Object> profileData = new HashMap<>();

        // Personal Information
        Map<String, Object> personalInfo = new HashMap<>();
        personalInfo.put("firstName", "Jane");
        personalInfo.put("lastName", "Doe");
        personalInfo.put("dateOfBirth", "1990-01-15");
        personalInfo.put("email", "jane.doe@example.com");
        profileData.put("personalInfo", personalInfo);

        // Contact Information
        Map<String, Object> contact = new HashMap<>();
        contact.put("phone", "555-0123");
        contact.put("address", "123 Main St");
        profileData.put("contact", contact);

        profile.setProfileData(profileData);

        return profile;
    }

    private LegalCase createMockLegalCase() {
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);
        legalCase.setClientName("Jane Doe");
        legalCase.setCreatedAt(LocalDateTime.now());
        return legalCase;
    }

}
