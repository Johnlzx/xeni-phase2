package com.cosxai.legalcase.service;

import com.cosxai.legalcase.service.impl.ProfileServiceImpl;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test for enhanced display name generation with hierarchical context
 */
public class DisplayNameEnhancementTest {

    private static final Logger log = LoggerFactory.getLogger(DisplayNameEnhancementTest.class);

    @Test
    public void testHierarchicalDisplayNameGeneration() throws Exception {
        ProfileServiceImpl service = new ProfileServiceImpl(null, null, null, null, null, null);

        // Use reflection to access private method
        Method method = ProfileServiceImpl.class.getDeclaredMethod("generateDisplayNameFromPath", String.class);
        method.setAccessible(true);

        // Test cases with expected outputs
        Map<String, String> testCases = new LinkedHashMap<>();

        // Simple fields
        testCases.put("firstName", "First Name");
        testCases.put("email", "Email");

        // Two-level paths
        testCases.put("personalDetails.firstName", "Personal Details → First Name");
        testCases.put("personalDetails.lastName", "Personal Details → Last Name");
        testCases.put("employmentInformation.jobTitle", "Employment Information → Job Title");

        // Three-level paths
        testCases.put("identityDocuments.passport.passportNumber", "Identity Documents → Passport → Passport Number");
        testCases.put("identityDocuments.nationalIdentityCard.idCardNumber",
                "Identity Documents → National Identity Card → ID Card Number");
        testCases.put("familyDetails.spouse.givenName", "Family Details → Spouse → Given Name");

        // Deep nested paths (should show truncation)
        testCases.put("applicationDetails.sponsorInformation.companyDetails.registrationNumber",
                "... → Sponsor Information → Company Details → Registration Number");
        testCases.put("employmentHistory.previousEmployers.employer1.contactDetails.phoneNumber",
                "... → Employer1 → Contact Details → Phone Number");

        // Fields with abbreviations
        testCases.put("employmentInformation.soc", "Employment Information → SOC Code");
        testCases.put("languageQualifications.ielts", "Language Qualifications → IELTS");
        testCases.put("personalDetails.nino", "Personal Details → National Insurance Number");

        // Run tests
        log.info("=== Testing Hierarchical Display Names ===");
        for (Map.Entry<String, String> entry : testCases.entrySet()) {
            String fieldPath = entry.getKey();
            String expected = entry.getValue();
            String actual = (String) method.invoke(service, fieldPath);

            log.info("Field Path: {}", fieldPath);
            log.info("  Generated: {}", actual);
            log.info("  Expected:  {}", expected);

            assertEquals(expected, actual, "Display name mismatch for: " + fieldPath);
        }

        log.info("\n=== All tests passed! ===");
    }

    @Test
    public void testCompactDisplayNameGeneration() throws Exception {
        ProfileServiceImpl service = new ProfileServiceImpl(null, null, null, null, null, null);

        // Use reflection to access private method
        Method method = ProfileServiceImpl.class.getDeclaredMethod("generateCompactDisplayNameFromPath", String.class);
        method.setAccessible(true);

        // Test cases for compact format
        Map<String, String> testCases = new LinkedHashMap<>();

        // Simple fields
        testCases.put("firstName", "First Name");

        // Two-level paths
        testCases.put("personalDetails.firstName", "First Name (Personal Details)");
        testCases.put("employmentInformation.jobTitle", "Job Title (Employment Information)");

        // Three-level paths - shows immediate parent for context
        testCases.put("identityDocuments.passport.passportNumber", "Passport Number (Identity Documents - Passport)");
        testCases.put("identityDocuments.nationalIdentityCard.idCardNumber",
                "ID Card Number (Identity Documents - National Identity Card)");

        log.info("\n=== Testing Compact Display Names ===");
        for (Map.Entry<String, String> entry : testCases.entrySet()) {
            String fieldPath = entry.getKey();
            String expected = entry.getValue();
            String actual = (String) method.invoke(service, fieldPath);

            log.info("Field Path: {}", fieldPath);
            log.info("  Compact:  {}", actual);
            log.info("  Expected: {}", expected);

            assertEquals(expected, actual, "Compact display name mismatch for: " + fieldPath);
        }
    }

    @Test
    public void testEdgeCases() throws Exception {
        ProfileServiceImpl service = new ProfileServiceImpl(null, null, null, null, null, null);

        Method method = ProfileServiceImpl.class.getDeclaredMethod("generateDisplayNameFromPath", String.class);
        method.setAccessible(true);

        // Test null and empty
        assertEquals("Unknown Field", method.invoke(service, (String) null));
        assertEquals("Unknown Field", method.invoke(service, ""));
        assertEquals("Unknown Field", method.invoke(service, "   "));

        // Test array indices
        assertEquals("Family Details → Children → Name", method.invoke(service, "familyDetails.children[0].name"));

        log.info("\n=== Edge cases handled correctly ===");
    }

}