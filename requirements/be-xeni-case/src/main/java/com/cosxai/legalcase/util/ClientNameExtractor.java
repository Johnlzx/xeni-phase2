package com.cosxai.legalcase.util;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.Profile;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * Utility class for extracting client names from various sources Provides consistent
 * client name extraction logic across the application
 */
@UtilityClass
@Slf4j
public class ClientNameExtractor {

    /**
     * Extract client name from profile data, with fallback to legal case data
     */
    public static String extractClientName(Profile profile, LegalCase legalCase) {
        // Try profile first
        String profileName = extractFromProfile(profile);
        if (profileName != null) {
            return profileName;
        }

        // Fallback to legal case
        return extractFromLegalCase(legalCase);
    }

    /**
     * Extract client name from profile data only
     */
    public static String extractFromProfile(Profile profile) {
        if (profile == null) {
            return null;
        }

        try {
            Map<String, Object> profileData = profile.getProfileData();
            if (profileData != null) {
                Object personalDetails = profileData.get("personalDetails");
                if (personalDetails instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> details = (Map<String, Object>) personalDetails;

                    String givenName = (String) details.get("givenName");
                    String familyName = (String) details.get("familyName");

                    if (givenName != null && familyName != null) {
                        return givenName + " " + familyName;
                    }
                    else if (givenName != null) {
                        return givenName;
                    }

                    // Alternative field names
                    String firstName = (String) details.get("firstName");
                    String lastName = (String) details.get("lastName");
                    if (firstName != null && lastName != null) {
                        return firstName + " " + lastName;
                    }
                    else if (firstName != null) {
                        return firstName;
                    }

                    // Full name field
                    String fullName = (String) details.get("fullName");
                    if (fullName != null && !fullName.trim().isEmpty()) {
                        return fullName;
                    }
                }
            }
        }
        catch (Exception e) {
            log.debug("Error extracting client name from profile: {}", profile.getId(), e);
        }

        return null;
    }

    /**
     * Extract client name from legal case data
     */
    public static String extractFromLegalCase(LegalCase legalCase) {
        if (legalCase == null) {
            return "Client";
        }

        // Use case client name if available
        if (legalCase.getClientName() != null && !legalCase.getClientName().trim().isEmpty()) {
            return legalCase.getClientName();
        }

        // Fallback to case title if it contains a name
        if (legalCase.getTitle() != null && !legalCase.getTitle().trim().isEmpty()) {
            return legalCase.getTitle();
        }

        return "Client";
    }

}