package com.cosxai.legalcase.util;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for DataCleaningUtils - validates data cleaning and phone number normalization.
 */
class DataCleaningUtilsTest {

    @Test
    void testNormalizePhoneNumber_withPlusAndSpaces() {
        // UK mobile with international code and spaces
        String result = DataCleaningUtils.normalizePhoneNumber("+44 7448 229103");
        assertEquals("447448229103", result);
    }

    @Test
    void testNormalizePhoneNumber_withPlusSpacesDashes() {
        // Phone with dashes
        String result = DataCleaningUtils.normalizePhoneNumber("+44-7448-229103");
        assertEquals("447448229103", result);
    }

    @Test
    void testNormalizePhoneNumber_withParentheses() {
        // UK phone with (0) notation
        String result = DataCleaningUtils.normalizePhoneNumber("+44 (0) 7448 229103");
        assertEquals("4407448229103", result);
    }

    @Test
    void testNormalizePhoneNumber_alreadyNormalized() {
        // Already clean number should remain unchanged
        String result = DataCleaningUtils.normalizePhoneNumber("07448229103");
        assertEquals("07448229103", result);
    }

    @Test
    void testNormalizePhoneNumber_nullInput() {
        assertNull(DataCleaningUtils.normalizePhoneNumber(null));
    }

    @Test
    void testNormalizePhoneNumber_emptyInput() {
        assertEquals("", DataCleaningUtils.normalizePhoneNumber(""));
    }

    @Test
    void testNormalizePhoneNumber_blankInput() {
        assertEquals("   ", DataCleaningUtils.normalizePhoneNumber("   "));
    }

    @Test
    void testCleanEmptyValues_normalizesPhoneNumberField() {
        Map<String, Object> data = new HashMap<>();
        data.put("name", "John Doe");
        data.put("telephoneNumber", "+44 7448 229103");

        Map<String, Object> result = DataCleaningUtils.cleanEmptyValues(data);

        assertEquals("John Doe", result.get("name"));
        assertEquals("447448229103", result.get("telephoneNumber"), "telephoneNumber should be normalized");
    }

    @Test
    void testCleanEmptyValues_normalizesNestedPhoneNumber() {
        Map<String, Object> contact = new HashMap<>();
        contact.put("telephoneNumber", "+44 7448 229103");
        contact.put("email", "test@example.com");

        Map<String, Object> data = new HashMap<>();
        data.put("contactInfo", contact);

        Map<String, Object> result = DataCleaningUtils.cleanEmptyValues(data);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultContact = (Map<String, Object>) result.get("contactInfo");
        assertEquals("447448229103", resultContact.get("telephoneNumber"),
                "Nested telephoneNumber should be normalized");
    }

    @Test
    void testCleanEmptyValues_normalizesCountryCode() {
        Map<String, Object> phone = new HashMap<>();
        phone.put("countryCode", "+44");
        phone.put("number", "7448 229103");

        Map<String, Object> data = new HashMap<>();
        data.put("phone", phone);

        Map<String, Object> result = DataCleaningUtils.cleanEmptyValues(data);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultPhone = (Map<String, Object>) result.get("phone");
        assertEquals("44", resultPhone.get("countryCode"), "countryCode should be normalized (+ removed)");
        assertEquals("7448229103", resultPhone.get("number"), "number should be normalized (spaces removed)");
    }

    @Test
    void testCleanEmptyValues_doesNotNormalizeNonPhoneFields() {
        Map<String, Object> data = new HashMap<>();
        data.put("name", "John+Smith"); // Has + but not a phone field
        data.put("address", "123 Main St");
        data.put("notes", "Call +44 7448 229103"); // Has phone-like content but not a
                                                   // phone field

        Map<String, Object> result = DataCleaningUtils.cleanEmptyValues(data);

        assertEquals("John+Smith", result.get("name"), "name should not be normalized");
        assertEquals("123 Main St", result.get("address"), "address should not be normalized");
        assertEquals("Call +44 7448 229103", result.get("notes"), "notes should not be normalized");
    }

    @Test
    void testCleanEmptyValues_normalizesPhoneBasicTelephoneNumber() {
        // Simulating PhoneBasic structure from schema
        Map<String, Object> phoneBasic = new HashMap<>();
        phoneBasic.put("telephoneNumber", "+44 7448 229103");
        phoneBasic.put("usageLocation", java.util.List.of("For use whilst out of the UK"));
        phoneBasic.put("telephoneType", java.util.List.of("Mobile telephone number"));

        Map<String, Object> data = new HashMap<>();
        data.put("phoneBasic", phoneBasic);

        Map<String, Object> result = DataCleaningUtils.cleanEmptyValues(data);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultPhone = (Map<String, Object>) result.get("phoneBasic");
        assertEquals("447448229103", resultPhone.get("telephoneNumber"),
                "PhoneBasic.telephoneNumber should be normalized");
    }

    @Test
    void testCleanEmptyValues_handlesComplexPhoneFormats() {
        Map<String, Object> data = new HashMap<>();
        data.put("phone", "(+1) 555-123-4567");
        data.put("mobile", "+86 138 1234 5678");
        data.put("telephone", "020 7946 0958");

        Map<String, Object> result = DataCleaningUtils.cleanEmptyValues(data);

        assertEquals("15551234567", result.get("phone"), "US phone should be normalized");
        assertEquals("8613812345678", result.get("mobile"), "Chinese mobile should be normalized");
        assertEquals("02079460958", result.get("telephone"), "UK landline should be normalized");
    }

    @Test
    void testCleanEmptyValues_preservesNonPhoneLikeValues() {
        Map<String, Object> data = new HashMap<>();
        // These look like phone fields but contain non-phone values
        data.put("telephoneNumber", "Not Available");
        data.put("phone", "N/A");

        Map<String, Object> result = DataCleaningUtils.cleanEmptyValues(data);

        assertEquals("Not Available", result.get("telephoneNumber"), "Non-phone-like value should not be modified");
        assertEquals("N/A", result.get("phone"), "Non-phone-like value should not be modified");
    }

    // ==================== toTitleCase Tests ====================

    @Test
    void testToTitleCase_uppercaseName() {
        // MRZ returns UPPERCASE names
        assertEquals("Firstname Middlename Surname", DataCleaningUtils.toTitleCase("FIRSTNAME MIDDLENAME SURNAME"));
    }

    @Test
    void testToTitleCase_lowercaseName() {
        assertEquals("Firstname Surname", DataCleaningUtils.toTitleCase("firstname surname"));
    }

    @Test
    void testToTitleCase_mixedCaseName() {
        assertEquals("Firstname Surname", DataCleaningUtils.toTitleCase("FiRsTnAmE sUrNaMe"));
    }

    @Test
    void testToTitleCase_multiPartSurname() {
        // Multi-part surnames from MRZ (e.g., LORD HUGH CARNEGIE)
        assertEquals("Lord Hugh Carnegie", DataCleaningUtils.toTitleCase("LORD HUGH CARNEGIE"));
    }

    @Test
    void testToTitleCase_singleWord() {
        assertEquals("Firstname", DataCleaningUtils.toTitleCase("FIRSTNAME"));
    }

    @Test
    void testToTitleCase_alreadyTitleCase() {
        // Already Title Case should remain unchanged
        assertEquals("Firstname Surname", DataCleaningUtils.toTitleCase("Firstname Surname"));
    }

    @Test
    void testToTitleCase_withExtraSpaces() {
        // Extra spaces should be normalized to single space
        assertEquals("Firstname Middlename Surname",
                DataCleaningUtils.toTitleCase("FIRSTNAME   MIDDLENAME    SURNAME"));
    }

    @Test
    void testToTitleCase_withLeadingTrailingSpaces() {
        assertEquals("Firstname Surname", DataCleaningUtils.toTitleCase("  FIRSTNAME SURNAME  "));
    }

    @Test
    void testToTitleCase_nullInput() {
        assertNull(DataCleaningUtils.toTitleCase(null));
    }

    @Test
    void testToTitleCase_emptyInput() {
        assertEquals("", DataCleaningUtils.toTitleCase(""));
    }

    @Test
    void testToTitleCase_blankInput() {
        assertEquals("   ", DataCleaningUtils.toTitleCase("   "));
    }

    @Test
    void testToTitleCase_fullNameFromMrz() {
        // Simulates full name combined from MRZ given + surname
        // Given: HUGH ALEXANDER, Surname: LORD HUGH CARNEGIE
        // Combined: HUGH ALEXANDER LORD HUGH CARNEGIE
        assertEquals("Hugh Alexander Lord Hugh Carnegie",
                DataCleaningUtils.toTitleCase("HUGH ALEXANDER LORD HUGH CARNEGIE"));
    }

}
