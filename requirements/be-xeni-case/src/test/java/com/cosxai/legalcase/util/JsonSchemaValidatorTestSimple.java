package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.schema.ComposedSchema;
import com.cosxai.legalcase.enums.VisaType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Simple test for JsonSchemaValidator focusing on the core functionality
 */
class JsonSchemaValidatorTestSimple {

    private ComposedSchema composedSchema;

    private JsonSchemaValidator validator;

    @BeforeEach
    void setUp() {
        composedSchema = createTestSchema();
        validator = new JsonSchemaValidator();
    }

    @Test
    @DisplayName("Test getEnhancedFieldDefinition resolves $ref properly")
    void testGetEnhancedFieldDefinition() {
        // Test that getEnhancedFieldDefinition resolves $ref references
        Map<String, Object> parentsDefinition = composedSchema.getFieldDefinition("familyDetails.parents");

        // Debug: Print the result to see what we get
        System.out.println("Enhanced field definition for 'familyDetails.parents':");
        System.out.println(parentsDefinition);

        // Should not contain $ref anymore - should be resolved
        assertFalse(parentsDefinition.containsKey("$ref"),
                "Enhanced field definition should not contain $ref, it should be resolved");

        // Should contain the actual Parent definition properties
        assertTrue(parentsDefinition.containsKey("type"), "Should have type property");
        assertEquals("object", parentsDefinition.get("type"), "Should be object type");

        // Should contain properties from Parent definition
        assertTrue(parentsDefinition.containsKey("properties"), "Should have properties");
        Map<String, Object> properties = (Map<String, Object>) parentsDefinition.get("properties");
        assertNotNull(properties, "Properties should not be null");

        // Verify specific properties exist (from Parent definition)
        assertTrue(properties.containsKey("father"), "Should have father property");
        assertTrue(properties.containsKey("mother"), "Should have mother property");

        System.out.println("✓ Test passed: getEnhancedFieldDefinition properly resolves $ref references");
    }

    @Test
    @DisplayName("Test findMissingRequiredFields with conditional logic")
    void testFindMissingRequiredFieldsWithConditionalLogic() {
        Map<String, Object> schema = composedSchema.getJsonSchema();

        // Test data with maritalStatus = "Married" (should require spouse info)
        Map<String, Object> profileData = new HashMap<>();
        Map<String, Object> familyDetails = new HashMap<>();
        familyDetails.put("maritalStatus", "Married");
        profileData.put("familyDetails", familyDetails);

        List<JsonSchemaValidator.MissingFieldInfo> missingFields = validator.findMissingRequiredFields(schema,
                profileData);

        System.out.println("Missing fields for married person:");
        for (JsonSchemaValidator.MissingFieldInfo field : missingFields) {
            System.out.println("- " + field.getFieldPath() + " (" + field.getTitle() + ")");
        }

        // For married person, should require spouse information
        boolean hasSpouseFields = missingFields.stream().anyMatch(field -> field.getFieldPath().contains("spouse"));

        assertTrue(hasSpouseFields, "Should require spouse fields when maritalStatus is Married");

        System.out.println("✓ Test passed: Conditional logic working correctly");
    }

    @Test
    @DisplayName("Test empty string validation behavior with com.networknt.schema")
    void testEmptyStringValidation() {
        // Create a schema without minLength constraint
        Map<String, Object> schemaWithoutMinLength = new HashMap<>();
        schemaWithoutMinLength.put("type", "object");
        schemaWithoutMinLength.put("required", List.of("name", "email"));

        Map<String, Object> properties = new HashMap<>();
        properties.put("name", Map.of("type", "string"));
        properties.put("email", Map.of("type", "string"));
        schemaWithoutMinLength.put("properties", properties);

        // Test data with empty strings
        Map<String, Object> dataWithEmptyStrings = new HashMap<>();
        dataWithEmptyStrings.put("name", ""); // Empty string
        dataWithEmptyStrings.put("email", ""); // Empty string

        List<JsonSchemaValidator.MissingFieldInfo> missingFields1 = validator
            .findMissingRequiredFields(schemaWithoutMinLength, dataWithEmptyStrings);

        System.out.println("Schema without minLength - Missing fields for empty strings:");
        for (JsonSchemaValidator.MissingFieldInfo field : missingFields1) {
            System.out.println("- " + field.getFieldPath() + " (" + field.getValidationMessage() + ")");
        }

        // Empty strings are not caught by default com.networknt.schema
        assertEquals(0, missingFields1.size(),
                "Without minLength constraint, empty strings are considered valid by default");

        // Create a schema WITH minLength constraint
        Map<String, Object> schemaWithMinLength = new HashMap<>();
        schemaWithMinLength.put("type", "object");
        schemaWithMinLength.put("required", List.of("name", "email"));

        Map<String, Object> propertiesWithMinLength = new HashMap<>();
        propertiesWithMinLength.put("name", Map.of("type", "string", "minLength", 1));
        propertiesWithMinLength.put("email", Map.of("type", "string", "minLength", 1));
        schemaWithMinLength.put("properties", propertiesWithMinLength);

        List<JsonSchemaValidator.MissingFieldInfo> missingFields2 = validator
            .findMissingRequiredFields(schemaWithMinLength, dataWithEmptyStrings);

        System.out.println("\nSchema with minLength=1 - Missing fields for empty strings:");
        for (JsonSchemaValidator.MissingFieldInfo field : missingFields2) {
            System.out.println("- " + field.getFieldPath() + " (" + field.getValidationMessage() + ")");
        }

        // With minLength=1, empty strings should be caught
        assertTrue(missingFields2.size() > 0,
                "With minLength=1 constraint, empty strings should be caught as validation errors");

        System.out.println("✓ Empty string validation test completed");
    }

    @Test
    @DisplayName("Test different empty value scenarios")
    void testDifferentEmptyValueScenarios() {
        // Create schema with minLength constraint
        Map<String, Object> schema = new HashMap<>();
        schema.put("type", "object");
        schema.put("required", List.of("name", "email", "phone"));

        Map<String, Object> properties = new HashMap<>();
        properties.put("name", Map.of("type", "string", "minLength", 1));
        properties.put("email", Map.of("type", "string", "minLength", 1));
        properties.put("phone", Map.of("type", "string", "minLength", 1));
        schema.put("properties", properties);

        // Test different scenarios
        Map<String, Object> testCases = new HashMap<>();

        // Case 1: Missing field entirely
        Map<String, Object> missingField = new HashMap<>();
        missingField.put("name", "John");
        missingField.put("email", "john@example.com");
        // phone is missing entirely

        // Case 2: Empty string
        Map<String, Object> emptyString = new HashMap<>();
        emptyString.put("name", "John");
        emptyString.put("email", "john@example.com");
        emptyString.put("phone", "");

        // Case 3: Whitespace only
        Map<String, Object> whitespaceOnly = new HashMap<>();
        whitespaceOnly.put("name", "John");
        whitespaceOnly.put("email", "john@example.com");
        whitespaceOnly.put("phone", "   ");

        // Case 4: Null value
        Map<String, Object> nullValue = new HashMap<>();
        nullValue.put("name", "John");
        nullValue.put("email", "john@example.com");
        nullValue.put("phone", null);

        System.out.println("\n=== Testing different empty value scenarios ===");

        // Test each case
        System.out.println("\n1. Missing field entirely:");
        List<JsonSchemaValidator.MissingFieldInfo> missing1 = validator.findMissingRequiredFields(schema, missingField);
        missing1
            .forEach(field -> System.out.println("   - " + field.getFieldPath() + ": " + field.getValidationMessage()));

        System.out.println("\n2. Empty string:");
        List<JsonSchemaValidator.MissingFieldInfo> missing2 = validator.findMissingRequiredFields(schema, emptyString);
        missing2
            .forEach(field -> System.out.println("   - " + field.getFieldPath() + ": " + field.getValidationMessage()));

        System.out.println("\n3. Whitespace only:");
        List<JsonSchemaValidator.MissingFieldInfo> missing3 = validator.findMissingRequiredFields(schema,
                whitespaceOnly);
        missing3
            .forEach(field -> System.out.println("   - " + field.getFieldPath() + ": " + field.getValidationMessage()));

        System.out.println("\n4. Null value:");
        List<JsonSchemaValidator.MissingFieldInfo> missing4 = validator.findMissingRequiredFields(schema, nullValue);
        missing4
            .forEach(field -> System.out.println("   - " + field.getFieldPath() + ": " + field.getValidationMessage()));

        // Assertions
        assertTrue(missing1.size() > 0, "Missing field should be detected");
        assertTrue(missing2.size() > 0, "Empty string should be detected with minLength=1");

        // Note: whitespace-only strings with length > 0 will pass minLength=1
        // This is expected behavior - if you want to reject whitespace, use pattern
        // constraint

        // Note: null values in JSON are different from missing properties in JSON Schema
        // validation
        // A field with null value is considered "present" but with a null value
        // To catch null values, you need "type" validation, not "required" validation
        System.out.println("Note: null values are treated as 'present' fields in JSON Schema");
        System.out.println("To validate against null, use 'type' constraints instead of 'required'");

        System.out.println("✓ Different empty value scenarios test completed");
    }

    @Test
    @DisplayName("Demonstrate the difference between 'required' and 'minLength' for strings")
    void testRequiredVsMinLengthForStrings() {
        System.out.println("\n=== Required vs MinLength for String Validation ===");

        // Test case 1: Only 'required' constraint (no minLength)
        Map<String, Object> onlyRequiredSchema = new HashMap<>();
        onlyRequiredSchema.put("type", "object");
        onlyRequiredSchema.put("required", List.of("name", "email"));

        Map<String, Object> properties1 = new HashMap<>();
        properties1.put("name", Map.of("type", "string")); // No minLength
        properties1.put("email", Map.of("type", "string")); // No minLength
        onlyRequiredSchema.put("properties", properties1);

        // Test data scenarios
        Map<String, Object> missingField = new HashMap<>();
        missingField.put("name", "John");
        // email field is completely missing

        Map<String, Object> emptyStringField = new HashMap<>();
        emptyStringField.put("name", "John");
        emptyStringField.put("email", ""); // Empty string present

        Map<String, Object> validField = new HashMap<>();
        validField.put("name", "John");
        validField.put("email", "john@example.com");

        System.out.println("\n1. Schema with only 'required' constraint (no minLength):");

        System.out.println("\n   Scenario A: Missing field entirely");
        List<JsonSchemaValidator.MissingFieldInfo> missing1 = validator.findMissingRequiredFields(onlyRequiredSchema,
                missingField);
        missing1
            .forEach(field -> System.out.println("   ❌ " + field.getFieldPath() + ": " + field.getValidationMessage()));

        System.out.println("\n   Scenario B: Empty string field");
        List<JsonSchemaValidator.MissingFieldInfo> missing2 = validator.findMissingRequiredFields(onlyRequiredSchema,
                emptyStringField);
        if (missing2.isEmpty()) {
            System.out.println("   ✅ No validation errors - empty string is considered VALID!");
        }
        else {
            missing2.forEach(
                    field -> System.out.println("   ❌ " + field.getFieldPath() + ": " + field.getValidationMessage()));
        }

        System.out.println("\n   Scenario C: Valid field");
        List<JsonSchemaValidator.MissingFieldInfo> missing3 = validator.findMissingRequiredFields(onlyRequiredSchema,
                validField);
        if (missing3.isEmpty()) {
            System.out.println("   ✅ No validation errors - valid data");
        }

        // Test case 2: Both 'required' AND 'minLength' constraints
        Map<String, Object> requiredAndMinLengthSchema = new HashMap<>();
        requiredAndMinLengthSchema.put("type", "object");
        requiredAndMinLengthSchema.put("required", List.of("name", "email"));

        Map<String, Object> properties2 = new HashMap<>();
        properties2.put("name", Map.of("type", "string", "minLength", 1));
        properties2.put("email", Map.of("type", "string", "minLength", 1));
        requiredAndMinLengthSchema.put("properties", properties2);

        System.out.println("\n2. Schema with both 'required' AND 'minLength=1' constraints:");

        System.out.println("\n   Scenario A: Missing field entirely");
        List<JsonSchemaValidator.MissingFieldInfo> missing4 = validator
            .findMissingRequiredFields(requiredAndMinLengthSchema, missingField);
        missing4
            .forEach(field -> System.out.println("   ❌ " + field.getFieldPath() + ": " + field.getValidationMessage()));

        System.out.println("\n   Scenario B: Empty string field");
        List<JsonSchemaValidator.MissingFieldInfo> missing5 = validator
            .findMissingRequiredFields(requiredAndMinLengthSchema, emptyStringField);
        missing5
            .forEach(field -> System.out.println("   ❌ " + field.getFieldPath() + ": " + field.getValidationMessage()));

        System.out.println("\n   Scenario C: Valid field");
        List<JsonSchemaValidator.MissingFieldInfo> missing6 = validator
            .findMissingRequiredFields(requiredAndMinLengthSchema, validField);
        if (missing6.isEmpty()) {
            System.out.println("   ✅ No validation errors - valid data");
        }

        // Assertions to verify the behavior
        assertEquals(1, missing1.size(), "Missing field should be detected with required only");
        assertEquals(0, missing2.size(), "Empty string should NOT be detected with required only");
        assertEquals(0, missing3.size(), "Valid field should pass with required only");

        assertEquals(1, missing4.size(), "Missing field should be detected with required + minLength");
        assertEquals(1, missing5.size(), "Empty string should be detected with required + minLength");
        assertEquals(0, missing6.size(), "Valid field should pass with required + minLength");

        System.out.println("\n📋 Conclusion:");
        System.out.println("   • 'required' only checks if field exists, not field value");
        System.out.println("   • Empty string \"\" is considered a valid existing string value");
        System.out.println("   • To reject empty strings, 'minLength: 1' constraint must be added");
        System.out
            .println("   • For string types, combination of required + minLength effectively prevents empty values");

        System.out.println("\n✓ Required vs MinLength demonstration completed");
    }

    @Test
    @DisplayName("Add minLength and maxLength constraints to complex visa application schema")
    void testEnhanceVisaApplicationSchema() {
        // The complex visa application schema provided by user
        String schemaJson = """
                {"type": "object", "$schema": "https://json-schema.org/draft/2019-09/schema", "required": ["applicationDetails", "personalDetails", "contactInformation", "identityDocuments", "sponsorshipDetails", "englishLanguageAbility", "travelHistory", "immigrationHistory", "familyDetails", "healthAndMedical", "financialDetails", "characterAndSecurity"], "properties": {"familyDetails": {"$ref": "#/definitions/FamilyDetails"}, "travelHistory": {"$ref": "#/definitions/TravelHistory"}, "qualifications": {"$ref": "#/definitions/Qualifications"}, "currentUKStatus": {"$ref": "#/definitions/CurrentUKStatus"}, "personalDetails": {"$ref": "#/definitions/PersonalDetails"}, "ukAccommodation": {"$ref": "#/definitions/UKAccommodation"}, "financialDetails": {"$ref": "#/definitions/FinancialDetails"}, "healthAndMedical": {"$ref": "#/definitions/HealthAndMedical"}, "familyApplication": {"$ref": "#/definitions/FamilyApplication"}, "identityDocuments": {"$ref": "#/definitions/IdentityDocuments"}, "applicationDetails": {"$ref": "#/definitions/ApplicationDetails"}, "contactInformation": {"$ref": "#/definitions/ContactInformation"}, "immigrationAdviser": {"$ref": "#/definitions/ImmigrationAdviser"}, "immigrationHistory": {"$ref": "#/definitions/ImmigrationHistory"}, "sponsorshipDetails": {"$ref": "#/definitions/SponsorshipDetails"}, "characterAndSecurity": {"$ref": "#/definitions/CharacterAndSecurity"}, "englishLanguageAbility": {"$ref": "#/definitions/EnglishLanguageAbility"}, "statusInApplicationCountry": {"$ref": "#/definitions/StatusInApplicationCountry"}}, "definitions": {"Child": {"type": "object", "required": ["givenName", "familyName", "dateOfBirth", "relationship", "nationality", "isApplyingWithYou"], "properties": {"givenName": {"type": "string"}, "familyName": {"type": "string"}, "dateOfBirth": {"type": "string", "format": "date"}, "nationality": {"type": "string"}, "relationship": {"type": "string"}, "passportNumber": {"type": "string"}, "isApplyingWithYou": {"type": "boolean"}}}, "Parent": {"type": "object", "properties": {"givenName": {"type": "string"}, "familyName": {"type": "string"}, "dateOfBirth": {"type": "string", "format": "date"}, "nationality": {"type": "string"}}}, "Spouse": {"type": "object", "required": ["isApplyingWithYou"], "properties": {"givenName": {"type": "string"}, "familyName": {"type": "string"}, "dateOfBirth": {"type": "string", "format": "date"}, "nationality": {"type": "string"}, "passportNumber": {"type": "string"}, "currentLocation": {"$ref": "#/definitions/CurrentLocation"}, "isApplyingWithYou": {"type": "boolean"}}}, "Address": {"type": "object", "required": ["addressLine1", "city", "postalCode", "country", "isInUK"], "properties": {"city": {"type": "string"}, "isInUK": {"type": "boolean"}, "country": {"type": "string"}, "postalCode": {"type": "string"}, "dateMovedIn": {"type": "string", "format": "date"}, "addressLine1": {"type": "string"}, "addressLine2": {"type": "string"}, "ownershipStatus": {"type": "string"}, "provinceOrState": {"type": "string"}, "ownershipDetails": {"type": "string"}}}, "Parents": {"if": {"properties": {"provideDetails": {"const": true}}}, "then": {"required": ["father", "mother"]}, "type": "object", "required": ["provideDetails"], "properties": {"father": {"$ref": "#/definitions/Parent"}, "mother": {"$ref": "#/definitions/Parent"}, "provideDetails": {"type": "boolean"}}}, "Passport": {"type": "object", "required": ["passportNumber", "issuingAuthority", "issueDate", "expiryDate"], "properties": {"issueDate": {"type": "string", "format": "date"}, "expiryDate": {"type": "string", "format": "date"}, "passportNumber": {"type": "string"}, "issuingAuthority": {"type": "string"}}}, "UKVisits": {"if": {"properties": {"hasVisitedLast10Years": {"const": true}}}, "then": {"required": ["numberOfVisits", "visits"]}, "type": "object", "required": ["hasVisitedLast10Years"], "properties": {"visits": {"type": "array", "items": {"$ref": "#/definitions/PreviousVisa"}}, "numberOfVisits": {"type": "number"}, "hasVisitedLast10Years": {"type": "boolean"}}}, "OtherName": {"type": "object", "required": ["givenName", "familyName"], "properties": {"givenName": {"type": "string"}, "familyName": {"type": "string"}}}, "PhdDetails": {"type": "object", "required": ["hasRelevantPhD"], "properties": {"hasRelevantPhD": {"type": "boolean"}}}, "TestScores": {"type": "object", "required": ["reading", "writing", "speaking", "listening", "overall"], "properties": {"overall": {"type": "number"}, "reading": {"type": "number"}, "writing": {"type": "number"}, "speaking": {"type": "number"}, "listening": {"type": "number"}}}, "PublicFunds": {"if": {"properties": {"hasReceived": {"const": true}}}, "then": {"required": ["fundsReceived"], "properties": {"fundsReceived": {"minItems": 1}}}, "type": "object", "required": ["hasReceived"], "properties": {"hasReceived": {"type": "boolean"}, "fundsReceived": {"type": "array", "items": {"$ref": "#/definitions/FundReceived"}}}}, "TestDetails": {"type": "object", "properties": {"type": {"type": "string"}, "scores": {"$ref": "#/definitions/TestScores"}, "provider": {"type": "string"}, "dateOfTest": {"type": "string", "format": "date"}, "referenceNumber": {"type": "string"}}}, "TravelVisit": {"type": "object", "required": ["reasonForVisit", "entryDate", "exitDate"], "properties": {"country": {"type": "string"}, "exitDate": {"type": "string", "format": "date"}, "entryDate": {"type": "string", "format": "date"}, "reasonForVisit": {"type": "string"}}}, "CountryVisit": {"if": {"properties": {"hasVisited": {"const": true}}}, "then": {"properties": {"visits": {"minItems": 1}}}, "type": "object", "required": ["hasVisited"], "properties": {"visits": {"type": "array", "items": {"$ref": "#/definitions/TravelVisit"}}, "hasVisited": {"type": "boolean"}}}, "FamilyMember": {"type": "object", "required": ["givenName", "familyName", "relationshipToApplicant"], "properties": {"givenName": {"type": "string"}, "familyName": {"type": "string"}, "relationshipToApplicant": {"type": "string"}}}, "FundReceived": {"type": "object", "required": ["fundName", "paymentFrequency", "paymentAmount", "startDate"], "properties": {"endDate": {"type": "string", "format": "date"}, "fundName": {"type": "string"}, "startDate": {"type": "string", "format": "date"}, "paymentAmount": {"type": "number"}, "paymentFrequency": {"type": "string"}}}, "PreviousVisa": {"type": "object", "required": ["visaType", "issueDate", "expiryDate"], "properties": {"visaType": {"type": "string"}, "issueDate": {"type": "string", "format": "date"}, "expiryDate": {"type": "string", "format": "date"}, "mainPurposeOfStay": {"type": "string"}}}, "BreachDetails": {"if": {"properties": {"hasOccurred": {"const": true}}}, "then": {"required": ["details"]}, "type": "object", "required": ["hasOccurred"], "properties": {"details": {"type": "string"}, "hasOccurred": {"type": "boolean"}}}, "DegreeDetails": {"type": "object", "properties": {"degreeTitle": {"type": "string"}, "yearOfAward": {"type": "string"}, "countryOfAward": {"type": "string"}, "awardingInstitution": {"type": "string"}}}, "FamilyDetails": {"type": "object", "required": ["spouse", "children", "parents"], "properties": {"spouse": {"$ref": "#/definitions/Spouse"}, "parents": {"$ref": "#/definitions/Parents"}, "children": {"type": "array", "items": {"$ref": "#/definitions/Child"}, "minItems": 1}}}, "TravelHistory": {"type": "object", "required": ["hasTravelledLast10Years", "specificCountries", "otherCountries", "ukVisits"], "properties": {"ukVisits": {"$ref": "#/definitions/UKVisits"}, "otherCountries": {"$ref": "#/definitions/OtherCountries"}, "specificCountries": {"$ref": "#/definitions/SpecificCountries"}, "hasTravelledLast10Years": {"type": "boolean"}}}, "AdviserAddress": {"type": "object", "required": ["addressLine1", "city", "postcode", "country"], "properties": {"city": {"type": "string"}, "country": {"type": "string"}, "postcode": {"type": "string"}, "addressLine1": {"type": "string"}, "addressLine2": {"type": "string"}}}, "AdviserDetails": {"type": "object", "properties": {"name": {"type": "string"}, "email": {"type": "string"}, "address": {"$ref": "#/definitions/AdviserAddress"}, "telephone": {"type": "string"}, "companyName": {"type": "string"}, "regulationBody": {"type": "string"}, "registrationNumber": {"type": "string"}}}, "OtherCountries": {"if": {"properties": {"hasTravelled": {"const": true}}}, "then": {"properties": {"visits": {"minItems": 1}}}, "type": "object", "required": ["hasTravelled"], "properties": {"visits": {"type": "array", "items": {"$ref": "#/definitions/TravelVisit"}}, "hasTravelled": {"type": "boolean"}}}, "Qualifications": {"type": "object", "properties": {"phdDetails": {"$ref": "#/definitions/PhdDetails"}}}, "SponsorAddress": {"type": "object", "required": ["addressLine1", "city", "postalCode", "country"], "properties": {"city": {"type": "string"}, "country": {"type": "string"}, "postalCode": {"type": "string"}, "addressLine1": {"type": "string"}, "addressLine2": {"type": "string"}}}, "CriminalHistory": {"if": {"anyOf": [{"properties": {"hasConvictions": {"const": true}}}, {"properties": {"hasDrivingOffences": {"const": true}}}, {"properties": {"hasArrestsAwaitingTrial": {"const": true}}}, {"properties": {"hasCautionsOrWarnings": {"const": true}}}, {"properties": {"hasCivilCourtJudgements": {"const": true}}}, {"properties": {"hasImmigrationPenalties": {"const": true}}}]}, "then": {"required": ["details"]}, "type": "object", "required": ["hasConvictions", "hasDrivingOffences", "hasArrestsAwaitingTrial", "hasCautionsOrWarnings", "hasCivilCourtJudgements", "hasImmigrationPenalties"], "properties": {"details": {"type": "string"}, "hasConvictions": {"type": "boolean"}, "hasDrivingOffences": {"type": "boolean"}, "hasCautionsOrWarnings": {"type": "boolean"}, "hasArrestsAwaitingTrial": {"type": "boolean"}, "hasCivilCourtJudgements": {"type": "boolean"}, "hasImmigrationPenalties": {"type": "boolean"}}}, "CurrentLocation": {"type": "object", "required": ["country", "isInUK"], "properties": {"isInUK": {"type": "boolean"}, "country": {"type": "string"}}}, "CurrentUKStatus": {"if": {"properties": {"hasCurrentLeave": {"const": true}}}, "then": {"required": ["currentVisaType", "expiryDate"]}, "type": "object", "required": ["hasCurrentLeave"], "properties": {"expiryDate": {"type": "string"}, "currentVisaType": {"type": "string"}, "hasCurrentLeave": {"type": "boolean"}}}, "PersonalDetails": {"if": {"properties": {"hasOtherNames": {"const": true}}}, "then": {"properties": {"otherNames": {"minItems": 1}}}, "type": "object", "required": ["title", "givenName", "familyName", "fullNameAsOnPassport", "hasOtherNames", "sex", "relationshipStatus", "nationality", "countryOfBirth", "placeOfBirth", "dateOfBirth", "hasOtherNationalities"], "properties": {"sex": {"type": "string"}, "title": {"type": "string"}, "givenName": {"type": "string"}, "familyName": {"type": "string"}, "otherNames": {"type": "array", "items": {"$ref": "#/definitions/OtherName"}}, "dateOfBirth": {"type": "string", "format": "date"}, "nationality": {"type": "string"}, "placeOfBirth": {"type": "string"}, "hasOtherNames": {"type": "boolean"}, "countryOfBirth": {"type": "string"}, "otherNationalities": {"type": "array", "items": {"type": "string"}}, "relationshipStatus": {"type": "string"}, "fullNameAsOnPassport": {"type": "string"}, "hasOtherNationalities": {"type": "boolean"}}}, "PreviousUKVisas": {"if": {"properties": {"hasHadPreviousVisas": {"const": true}}}, "then": {"properties": {"visas": {"minItems": 1}}}, "type": "object", "required": ["hasHadPreviousVisas"], "properties": {"visas": {"type": "array", "items": {"$ref": "#/definitions/PreviousVisa"}}, "hasHadPreviousVisas": {"type": "boolean"}}}, "UKAccommodation": {"type": "object", "required": ["hasAccommodationArranged"], "properties": {"addressDetails": {"type": "object"}, "hasAccommodationArranged": {"type": "boolean"}}}, "ExemptionDetails": {"type": "object", "properties": {"reason": {"type": "string"}, "professionalRegistrationNumber": {"type": "string"}}}, "FinancialDetails": {"type": "object", "required": ["nationalInsuranceNumber", "publicFunds", "maintenanceCertification"], "properties": {"publicFunds": {"$ref": "#/definitions/PublicFunds"}, "nationalInsuranceNumber": {"$ref": "#/definitions/NationalInsuranceNumber"}, "maintenanceCertification": {"$ref": "#/definitions/MaintenanceCertification"}}}, "HealthAndMedical": {"type": "object", "required": ["tuberculosisTest", "ukMedicalHistory"], "properties": {"tuberculosisTest": {"$ref": "#/definitions/TuberculosisTest"}, "ukMedicalHistory": {"$ref": "#/definitions/UKMedicalHistory"}}}, "MedicalTreatment": {"if": {"properties": {"wasRequiredToPay": {"const": true}}}, "then": {"required": ["hasPaidInFull"]}, "type": "object", "required": ["facilityName", "startDate", "wasRequiredToPay"], "properties": {"endDate": {"type": "string", "format": "date"}, "startDate": {"type": "string", "format": "date"}, "facilityName": {"type": "string"}, "hasPaidInFull": {"type": "boolean"}, "wasRequiredToPay": {"type": "boolean"}}}, "SecurityQuestion": {"if": {"properties": {"hasInvolvement": {"const": true}}}, "then": {"required": ["details"]}, "type": "object", "required": ["hasInvolvement"], "properties": {"details": {"type": "string"}, "hasInvolvement": {"type": "boolean"}}}, "TuberculosisTest": {"if": {"properties": {"isRequired": {"const": true}}}, "then": {"if": {"properties": {"hasCertificate": {"const": false}}}, "then": {"required": ["reasonForNoCertificate"]}, "required": ["hasCertificate"]}, "type": "object", "required": ["isRequired"], "properties": {"isRequired": {"type": "boolean"}, "hasCertificate": {"type": "boolean"}, "reasonForNoCertificate": {"type": "string"}}}, "UKMedicalHistory": {"if": {"properties": {"hasReceivedTreatment": {"const": true}}}, "then": {"properties": {"treatments": {"minItems": 1}}}, "type": "object", "required": ["hasReceivedTreatment"], "properties": {"treatments": {"type": "array", "items": {"$ref": "#/definitions/MedicalTreatment"}}, "hasReceivedTreatment": {"type": "boolean"}}}, "FamilyApplication": {"if": {"properties": {"willOthersApply": {"const": true}}}, "else": {"if": {"properties": {"isJoiningExistingGroup": {"const": true}}}, "then": {"required": ["leadApplicantName", "familyLinkingCode"]}}, "then": {"properties": {"membersApplyingWithYou": {"minItems": 1}}}, "type": "object", "required": ["willOthersApply", "isJoiningExistingGroup"], "properties": {"willOthersApply": {"type": "boolean"}, "familyLinkingCode": {"type": "string"}, "leadApplicantName": {"type": "string"}, "isJoiningExistingGroup": {"type": "boolean"}, "membersApplyingWithYou": {"type": "array", "items": {"$ref": "#/definitions/FamilyMember"}}}}, "IdentityDocuments": {"type": "object", "required": ["passport", "biometricResidencePermit", "nationalIdentityCard"], "properties": {"passport": {"$ref": "#/definitions/Passport"}, "nationalIdentityCard": {"$ref": "#/definitions/NationalIdentityCard"}, "biometricResidencePermit": {"$ref": "#/definitions/BiometricResidencePermit"}}}, "SecurityQuestions": {"type": "object", "required": ["warCrimes", "terroristActivities", "terroristSupport", "extremistViews"], "properties": {"warCrimes": {"$ref": "#/definitions/SecurityQuestion"}, "extremistViews": {"$ref": "#/definitions/SecurityViewsQuestion"}, "terroristSupport": {"$ref": "#/definitions/SecuritySupportQuestion"}, "terroristActivities": {"$ref": "#/definitions/SecurityQuestion"}}}, "SpecificCountries": {"type": "object", "properties": {"eea": {"$ref": "#/definitions/CountryVisit"}, "usa": {"$ref": "#/definitions/CountryVisit"}, "canada": {"$ref": "#/definitions/CountryVisit"}, "australia": {"$ref": "#/definitions/CountryVisit"}, "newZealand": {"$ref": "#/definitions/CountryVisit"}, "switzerland": {"$ref": "#/definitions/CountryVisit"}}}, "ApplicationDetails": {"type": "object", "required": ["intendedArrivalDate", "visaLength", "applicationLocation"], "properties": {"visaLength": {"type": "string"}, "applicationLocation": {"type": "string"}, "intendedArrivalDate": {"type": "string", "format": "date"}}}, "ContactInformation": {"type": "object", "required": ["primaryEmail", "confirmationEmail", "telephoneNumber", "telephoneType", "currentAddress", "interviewLanguage"], "properties": {"primaryEmail": {"type": "string"}, "telephoneType": {"type": "string"}, "currentAddress": {"$ref": "#/definitions/Address"}, "telephoneNumber": {"type": "string"}, "confirmationEmail": {"type": "string"}, "interviewLanguage": {"type": "string"}}}, "EmploymentQuestion": {"if": {"properties": {"hasWorked": {"const": true}}}, "then": {"required": ["details"]}, "type": "object", "required": ["hasWorked"], "properties": {"details": {"type": "string"}, "hasWorked": {"type": "boolean"}}}, "ImmigrationAdviser": {"if": {"properties": {"hasAdviser": {"const": true}}}, "then": {"properties": {"adviserDetails": {"required": ["name", "companyName", "address", "email", "telephone", "regulationBody", "registrationNumber"]}}}, "type": "object", "required": ["hasAdviser"], "properties": {"hasAdviser": {"type": "boolean"}, "adviserDetails": {"$ref": "#/definitions/AdviserDetails"}}}, "ImmigrationHistory": {"type": "object", "required": ["previousUKVisas", "immigrationBreaches"], "properties": {"previousUKVisas": {"$ref": "#/definitions/PreviousUKVisas"}, "immigrationBreaches": {"$ref": "#/definitions/ImmigrationBreaches"}, "ukImmigrationViolations": {"$ref": "#/definitions/UKImmigrationViolations"}, "detailedImmigrationHistory": {"$ref": "#/definitions/DetailedImmigrationHistory"}}}, "SponsorshipDetails": {"type": "object", "required": ["certificateOfSponsorshipNumber", "sponsorLicenceNumber", "sponsorName", "sponsorAddress", "jobTitle", "socCode", "grossAnnualSalary", "workStartDate", "workEndDate"], "properties": {"socCode": {"type": "string"}, "jobTitle": {"type": "string"}, "sponsorName": {"type": "string"}, "workEndDate": {"type": "string", "format": "date"}, "workStartDate": {"type": "string", "format": "date"}, "sponsorAddress": {"$ref": "#/definitions/SponsorAddress"}, "grossAnnualSalary": {"type": "number"}, "sponsorLicenceNumber": {"type": "string"}, "certificateOfSponsorshipNumber": {"type": "string"}}}, "ImmigrationBreaches": {"type": "object", "required": ["enteredUKIllegally", "overstayedVisa", "breachedVisaConditions", "deportedOrRemoved", "refusedVisa", "refusedEntry"], "properties": {"refusedVisa": {"$ref": "#/definitions/BreachDetails"}, "refusedEntry": {"$ref": "#/definitions/BreachDetails"}, "overstayedVisa": {"$ref": "#/definitions/BreachDetails"}, "deportedOrRemoved": {"$ref": "#/definitions/BreachDetails"}, "enteredUKIllegally": {"$ref": "#/definitions/BreachDetails"}, "breachedVisaConditions": {"$ref": "#/definitions/BreachDetails"}}}, "SensitiveEmployment": {"type": "object", "required": ["armedForces", "government", "media", "securityServices", "judiciary"], "properties": {"media": {"$ref": "#/definitions/EmploymentQuestion"}, "judiciary": {"$ref": "#/definitions/EmploymentQuestion"}, "government": {"$ref": "#/definitions/EmploymentQuestion"}, "armedForces": {"$ref": "#/definitions/EmploymentQuestion"}, "securityServices": {"$ref": "#/definitions/EmploymentQuestion"}}}, "CharacterAndSecurity": {"type": "object", "required": ["criminalHistory", "securityQuestions", "sensitiveEmployment", "additionalInformation"], "properties": {"criminalHistory": {"$ref": "#/definitions/CriminalHistory"}, "securityQuestions": {"$ref": "#/definitions/SecurityQuestions"}, "sensitiveEmployment": {"$ref": "#/definitions/SensitiveEmployment"}, "additionalInformation": {"$ref": "#/definitions/AdditionalInformation"}, "detailedSecurityAssessment": {"$ref": "#/definitions/DetailedSecurityAssessment"}}}, "NationalIdentityCard": {"if": {"properties": {"hasNationalIdCard": {"const": true}}}, "then": {"required": ["idCardNumber", "issuingAuthority", "issueDate", "expiryDate"]}, "type": "object", "required": ["hasNationalIdCard"], "properties": {"issueDate": {"type": "string"}, "expiryDate": {"type": "string"}, "idCardNumber": {"type": "string"}, "issuingAuthority": {"type": "string"}, "hasNationalIdCard": {"type": "boolean"}}}, "AdditionalInformation": {"if": {"properties": {"hasInfoToDeclare": {"const": true}}}, "then": {"required": ["details"]}, "type": "object", "required": ["hasInfoToDeclare"], "properties": {"details": {"type": "string"}, "hasInfoToDeclare": {"type": "boolean"}}}, "SecurityViewsQuestion": {"if": {"properties": {"hasExpressed": {"const": true}}}, "then": {"required": ["details"]}, "type": "object", "required": ["hasExpressed"], "properties": {"details": {"type": "string"}, "hasExpressed": {"type": "boolean"}}}, "EnglishLanguageAbility": {"if": {"properties": {"methodOfProof": {"const": "degree"}}}, "else": {"if": {"properties": {"methodOfProof": {"const": "test"}}}, "else": {"if": {"properties": {"methodOfProof": {"const": "exemption"}}}, "then": {"required": ["exemptionDetails"]}}, "then": {"required": ["testDetails"]}}, "then": {"required": ["degreeDetails"]}, "type": "object", "required": ["methodOfProof"], "properties": {"testDetails": {"$ref": "#/definitions/TestDetails"}, "degreeDetails": {"$ref": "#/definitions/DegreeDetails"}, "methodOfProof": {"enum": ["degree", "test", "exemption"], "type": "string"}, "exemptionDetails": {"$ref": "#/definitions/ExemptionDetails"}}}, "NationalInsuranceNumber": {"if": {"properties": {"hasNumber": {"const": true}}}, "then": {"required": ["number"]}, "type": "object", "required": ["hasNumber"], "properties": {"number": {"type": "string"}, "hasNumber": {"type": "boolean"}}}, "SecuritySupportQuestion": {"if": {"properties": {"hasGivenSupport": {"const": true}}}, "then": {"required": ["details"]}, "type": "object", "required": ["hasGivenSupport"], "properties": {"details": {"type": "string"}, "hasGivenSupport": {"type": "boolean"}}}, "UKImmigrationViolations": {"type": "object", "properties": {"illegalEntry": {"type": "object", "properties": {"hasEnteredIllegally": {"type": "boolean"}}}, "overstayedVisa": {"type": "object", "properties": {"hasOverstayed": {"type": "boolean"}}}, "otherViolations": {"type": "object", "properties": {"hasOtherViolations": {"type": "boolean"}}}, "falseInformation": {"type": "object", "properties": {"hasProvidedFalseInfo": {"type": "boolean"}}}, "breachedConditions": {"type": "object", "properties": {"hasBreachedConditions": {"type": "boolean"}}}}}, "BiometricResidencePermit": {"if": {"properties": {"hasBRP": {"const": true}}}, "then": {"required": ["brpNumber", "issueDate", "expiryDate"]}, "type": "object", "required": ["hasBRP"], "properties": {"hasBRP": {"type": "boolean"}, "brpNumber": {"type": "string"}, "issueDate": {"type": "string"}, "expiryDate": {"type": "string"}}}, "MaintenanceCertification": {"type": "object", "required": ["isCertifiedByCompany", "isFamilyCertifiedByCompany"], "properties": {"isCertifiedByCompany": {"type": "boolean"}, "isFamilyCertifiedByCompany": {"type": "boolean"}}}, "DetailedImmigrationHistory": {"type": "object", "properties": {"removal": {"type": "object", "properties": {"hasBeenRemoved": {"type": "boolean"}}}, "deportation": {"type": "object", "properties": {"hasBeenDeported": {"type": "boolean"}}}, "visaRefusals": {"type": "object", "properties": {"hasBeenRefused": {"type": "boolean"}}}, "asylumRefusals": {"type": "object", "properties": {"hasBeenRefusedAsylum": {"type": "boolean"}}}, "borderRefusals": {"type": "object", "properties": {"hasBeenRefusedEntry": {"type": "boolean"}}}, "exclusionOrBan": {"type": "object", "properties": {"hasBeenExcludedOrBanned": {"type": "boolean"}}}, "requiredToLeave": {"type": "object", "properties": {"hasBeenRequiredToLeave": {"type": "boolean"}}}, "permissionRefusals": {"type": "object", "properties": {"hasBeenRefusedPermission": {"type": "boolean"}}}}}, "DetailedSecurityAssessment": {"type": "object", "properties": {"warCrimes": {"type": "object", "properties": {"hasBeenInvolved": {"type": "boolean"}}}, "extremistViews": {"type": "object", "properties": {"hasExpressed": {"type": "boolean"}}}, "terroristViews": {"type": "object", "properties": {"hasExpressed": {"type": "boolean"}}}, "terroristActivities": {"type": "object", "properties": {"hasBeenInvolved": {"type": "boolean"}}}, "extremistOrganisations": {"type": "object", "properties": {"hasBeenInvolved": {"type": "boolean"}}}, "terroristOrganisations": {"type": "object", "properties": {"hasBeenInvolved": {"type": "boolean"}}}}}, "StatusInApplicationCountry": {"type": "object", "properties": {"statusDetails": {"type": "string"}, "permissionType": {"type": "string"}}}}}
                """;

        try {
            // Parse the JSON schema
            ObjectMapper objectMapper = new ObjectMapper();
            Map<String, Object> originalSchema = objectMapper.readValue(schemaJson, Map.class);

            System.out.println("\n=== Enhancing Visa Application Schema with minLength/maxLength ===");

            // Create enhanced schema with domain-specific constraints
            Map<String, Object> enhancedSchema = createEnhancedVisaSchema(originalSchema);

            // Convert back to JSON and display sample
            String enhancedJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(enhancedSchema);

            System.out.println("\n✅ Schema enhancement completed!");
            System.out.println("📊 Sample enhanced field definitions:");

            // Show some examples of enhanced fields
            showEnhancedFieldExamples(enhancedSchema);

            // Save the enhanced schema
            try (java.io.FileWriter writer = new java.io.FileWriter("enhanced-visa-schema.json")) {
                writer.write(enhancedJson);
                System.out.println("\n💾 Enhanced schema saved to: enhanced-visa-schema.json");
            }

            System.out.println("\n✓ Visa application schema enhancement test completed");

        }
        catch (Exception e) {
            System.err.println("Error processing schema: " + e.getMessage());
            e.printStackTrace();
            fail("Schema processing failed: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> createEnhancedVisaSchema(Map<String, Object> originalSchema) {
        Map<String, Object> enhancedSchema = new HashMap<>(originalSchema);

        // Apply basic minLength=1 for all strings
        enhancedSchema = JsonSchemaValidator.EmptyStringValidationHelper.enforceNonEmptyStrings(enhancedSchema);

        // Apply domain-specific maxLength constraints
        enhancedSchema = applyDomainSpecificConstraints(enhancedSchema);

        return enhancedSchema;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> applyDomainSpecificConstraints(Map<String, Object> schema) {
        Map<String, Object> modifiedSchema = new HashMap<>(schema);

        // Get definitions section
        Object definitions = modifiedSchema.get("definitions");
        if (definitions instanceof Map) {
            Map<String, Object> defs = new HashMap<>((Map<String, Object>) definitions);

            // Apply specific constraints to known field types
            applyFieldSpecificConstraints(defs);

            modifiedSchema.put("definitions", defs);
        }

        return modifiedSchema;
    }

    @SuppressWarnings("unchecked")
    private void applyFieldSpecificConstraints(Map<String, Object> definitions) {
        // Field type constraints mapping
        Map<String, Integer> fieldMaxLengths = new HashMap<>();
        fieldMaxLengths.put("givenName", 50);
        fieldMaxLengths.put("familyName", 100);
        fieldMaxLengths.put("title", 20);
        fieldMaxLengths.put("passportNumber", 15);
        fieldMaxLengths.put("nationalityNumber", 3); // ISO country codes
        fieldMaxLengths.put("nationality", 50);
        fieldMaxLengths.put("city", 100);
        fieldMaxLengths.put("country", 60);
        fieldMaxLengths.put("postalCode", 20);
        fieldMaxLengths.put("postcode", 20);
        fieldMaxLengths.put("addressLine1", 200);
        fieldMaxLengths.put("addressLine2", 200);
        fieldMaxLengths.put("primaryEmail", 254); // RFC 5321 limit
        fieldMaxLengths.put("confirmationEmail", 254);
        fieldMaxLengths.put("telephoneNumber", 20);
        fieldMaxLengths.put("socCode", 10);
        fieldMaxLengths.put("visaType", 100);
        fieldMaxLengths.put("jobTitle", 200);
        fieldMaxLengths.put("sponsorName", 200);
        fieldMaxLengths.put("companyName", 200);
        fieldMaxLengths.put("facilityName", 200);
        fieldMaxLengths.put("fundName", 200);
        fieldMaxLengths.put("reasonForVisit", 500);
        fieldMaxLengths.put("relationship", 50);
        fieldMaxLengths.put("relationshipToApplicant", 50);
        fieldMaxLengths.put("relationshipStatus", 30);
        fieldMaxLengths.put("ownershipStatus", 50);
        fieldMaxLengths.put("telephoneType", 20);
        fieldMaxLengths.put("interviewLanguage", 50);
        fieldMaxLengths.put("paymentFrequency", 30);
        fieldMaxLengths.put("currentVisaType", 100);
        fieldMaxLengths.put("regulationBody", 200);
        fieldMaxLengths.put("registrationNumber", 50);
        fieldMaxLengths.put("professionalRegistrationNumber", 50);
        fieldMaxLengths.put("referenceNumber", 100);
        fieldMaxLengths.put("brpNumber", 20);
        fieldMaxLengths.put("idCardNumber", 30);
        fieldMaxLengths.put("issuingAuthority", 200);
        fieldMaxLengths.put("number", 20); // National Insurance Number
        fieldMaxLengths.put("degreeTitle", 200);
        fieldMaxLengths.put("yearOfAward", 4);
        fieldMaxLengths.put("countryOfAward", 60);
        fieldMaxLengths.put("awardingInstitution", 300);
        fieldMaxLengths.put("provider", 100);
        fieldMaxLengths.put("type", 100);
        fieldMaxLengths.put("leadApplicantName", 150);
        fieldMaxLengths.put("familyLinkingCode", 20);
        fieldMaxLengths.put("name", 200);
        fieldMaxLengths.put("email", 254);
        fieldMaxLengths.put("telephone", 20);
        fieldMaxLengths.put("placeOfBirth", 100);
        fieldMaxLengths.put("fullNameAsOnPassport", 200);
        fieldMaxLengths.put("sex", 10);
        fieldMaxLengths.put("provinceOrState", 100);
        fieldMaxLengths.put("mainPurposeOfStay", 200);
        fieldMaxLengths.put("ownershipDetails", 500);
        fieldMaxLengths.put("statusDetails", 1000);
        fieldMaxLengths.put("permissionType", 100);
        fieldMaxLengths.put("visaLength", 50);
        fieldMaxLengths.put("applicationLocation", 200);
        fieldMaxLengths.put("reason", 1000);
        fieldMaxLengths.put("details", 2000); // For longer text fields
        fieldMaxLengths.put("reasonForNoCertificate", 500);

        // Apply constraints to all definitions
        for (Map.Entry<String, Object> defEntry : definitions.entrySet()) {
            if (defEntry.getValue() instanceof Map) {
                Map<String, Object> def = (Map<String, Object>) defEntry.getValue();
                applyConstraintsToDefinition(def, fieldMaxLengths);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void applyConstraintsToDefinition(Map<String, Object> definition, Map<String, Integer> fieldMaxLengths) {
        Object properties = definition.get("properties");
        if (properties instanceof Map) {
            Map<String, Object> props = (Map<String, Object>) properties;

            for (Map.Entry<String, Object> propEntry : props.entrySet()) {
                String fieldName = propEntry.getKey();
                Object fieldDef = propEntry.getValue();

                if (fieldDef instanceof Map) {
                    Map<String, Object> fieldDefMap = (Map<String, Object>) fieldDef;
                    String type = (String) fieldDefMap.get("type");

                    if ("string".equals(type)) {
                        // Apply maxLength if we have a mapping for this field
                        Integer maxLength = fieldMaxLengths.get(fieldName);
                        if (maxLength != null && !fieldDefMap.containsKey("maxLength")) {
                            fieldDefMap.put("maxLength", maxLength);
                            System.out.println("  ✅ Added maxLength=" + maxLength + " to field: " + fieldName);
                        }

                        // For email fields, add email format
                        if (fieldName.toLowerCase().contains("email") && !fieldDefMap.containsKey("format")) {
                            fieldDefMap.put("format", "email");
                            System.out.println("  📧 Added email format to field: " + fieldName);
                        }
                    }

                    // Recursively process nested objects
                    applyConstraintsToDefinition(fieldDefMap, fieldMaxLengths);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void showEnhancedFieldExamples(Map<String, Object> schema) {
        Object definitions = schema.get("definitions");
        if (definitions instanceof Map) {
            Map<String, Object> defs = (Map<String, Object>) definitions;

            // Show some examples
            showFieldExample(defs, "PersonalDetails", "givenName");
            showFieldExample(defs, "PersonalDetails", "primaryEmail");
            showFieldExample(defs, "Passport", "passportNumber");
            showFieldExample(defs, "Address", "addressLine1");
        }
    }

    @SuppressWarnings("unchecked")
    private void showFieldExample(Map<String, Object> definitions, String defName, String fieldName) {
        Object def = definitions.get(defName);
        if (def instanceof Map) {
            Map<String, Object> defMap = (Map<String, Object>) def;
            Object properties = defMap.get("properties");
            if (properties instanceof Map) {
                Map<String, Object> props = (Map<String, Object>) properties;
                Object field = props.get(fieldName);
                if (field instanceof Map) {
                    Map<String, Object> fieldMap = (Map<String, Object>) field;
                    System.out.println("  " + defName + "." + fieldName + ": " + fieldMap);
                }
            }
        }
    }

    /**
     * Create a test schema with $ref references and conditional logic
     */
    private ComposedSchema createTestSchema() {

        // Create JSON schema with $ref references
        Map<String, Object> jsonSchema = new HashMap<>();

        // Root properties
        Map<String, Object> properties = new HashMap<>();

        // Family details with $ref to parents
        Map<String, Object> familyDetails = new HashMap<>();
        familyDetails.put("type", "object");
        Map<String, Object> familyProps = new HashMap<>();

        // maritalStatus for conditional logic
        familyProps.put("maritalStatus",
                Map.of("type", "string", "enum", Arrays.asList("Single", "Married", "Divorced", "Widowed")));

        // parents with $ref
        familyProps.put("parents", Map.of("$ref", "#/definitions/Parent"));

        familyDetails.put("properties", familyProps);
        properties.put("familyDetails", familyDetails);

        jsonSchema.put("properties", properties);

        // Definitions section
        Map<String, Object> definitions = new HashMap<>();

        // Parent definition
        Map<String, Object> parentDef = new HashMap<>();
        parentDef.put("type", "object");
        Map<String, Object> parentProps = new HashMap<>();

        // Father
        Map<String, Object> fatherDef = new HashMap<>();
        fatherDef.put("type", "object");
        Map<String, Object> fatherProps = new HashMap<>();
        fatherProps.put("givenName", Map.of("type", "string", "displayName", "Father's Given Name"));
        fatherProps.put("familyName", Map.of("type", "string", "displayName", "Father's Family Name"));
        fatherDef.put("properties", fatherProps);
        parentProps.put("father", fatherDef);

        // Mother
        Map<String, Object> motherDef = new HashMap<>();
        motherDef.put("type", "object");
        Map<String, Object> motherProps = new HashMap<>();
        motherProps.put("givenName", Map.of("type", "string", "displayName", "Mother's Given Name"));
        motherProps.put("familyName", Map.of("type", "string", "displayName", "Mother's Family Name"));
        motherDef.put("properties", motherProps);
        parentProps.put("mother", motherDef);

        parentDef.put("properties", parentProps);
        definitions.put("Parent", parentDef);

        jsonSchema.put("definitions", definitions);

        // Add conditional logic for spouse
        jsonSchema.put("if", Map.of("properties",
                Map.of("familyDetails", Map.of("properties", Map.of("maritalStatus", Map.of("const", "Married"))))));

        jsonSchema.put("then",
                Map.of("properties", Map.of("familyDetails",
                        Map.of("properties", Map.of("spouse", Map.of("type", "object", "properties",
                                Map.of("givenName", Map.of("type", "string", "displayName", "Spouse Given Name"),
                                        "familyName", Map.of("type", "string", "displayName", "Spouse Family Name")),
                                "required", Arrays.asList("givenName", "familyName"))), "required",
                                Arrays.asList("spouse")))));

        return new ComposedSchema(VisaType.SKILLED_WORKER, "Test Schema", "Test schema with conditionals", "1.0.0",
                jsonSchema, new HashMap<>());
    }

}