package com.cosxai.legalcase.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("FieldPathParser Tests")
class FieldPathParserTest {

    @Nested
    @DisplayName("Path Parsing Tests")
    class PathParsingTests {

        @Test
        @DisplayName("Should parse simple field path")
        void shouldParseSimpleFieldPath() {
            List<FieldPathParser.PathSegment> segments = FieldPathParser.parse("firstName");

            assertEquals(1, segments.size());
            assertEquals("firstName", segments.get(0).getFieldName());
            assertFalse(segments.get(0).isArrayAccess());
            assertNull(segments.get(0).getArrayIndex());
        }

        @Test
        @DisplayName("Should parse nested field path")
        void shouldParseNestedFieldPath() {
            List<FieldPathParser.PathSegment> segments = FieldPathParser.parse("personalDetails.firstName");

            assertEquals(2, segments.size());

            assertEquals("personalDetails", segments.get(0).getFieldName());
            assertFalse(segments.get(0).isArrayAccess());

            assertEquals("firstName", segments.get(1).getFieldName());
            assertFalse(segments.get(1).isArrayAccess());
        }

        @Test
        @DisplayName("Should parse array field path")
        void shouldParseArrayFieldPath() {
            List<FieldPathParser.PathSegment> segments = FieldPathParser.parse("addresses[0]");

            assertEquals(1, segments.size());
            assertEquals("addresses", segments.get(0).getFieldName());
            assertTrue(segments.get(0).isArrayAccess());
            assertEquals(0, segments.get(0).getArrayIndex());
        }

        @Test
        @DisplayName("Should parse complex nested array path")
        void shouldParseComplexNestedArrayPath() {
            List<FieldPathParser.PathSegment> segments = FieldPathParser.parse("personalDetails.addresses[1].street");

            assertEquals(3, segments.size());

            assertEquals("personalDetails", segments.get(0).getFieldName());
            assertFalse(segments.get(0).isArrayAccess());

            assertEquals("addresses", segments.get(1).getFieldName());
            assertTrue(segments.get(1).isArrayAccess());
            assertEquals(1, segments.get(1).getArrayIndex());

            assertEquals("street", segments.get(2).getFieldName());
            assertFalse(segments.get(2).isArrayAccess());
        }

        @Test
        @DisplayName("Should parse multiple array accesses")
        void shouldParseMultipleArrayAccesses() {
            List<FieldPathParser.PathSegment> segments = FieldPathParser.parse("contacts[0].phones[2]");

            assertEquals(2, segments.size());

            assertEquals("contacts", segments.get(0).getFieldName());
            assertTrue(segments.get(0).isArrayAccess());
            assertEquals(0, segments.get(0).getArrayIndex());

            assertEquals("phones", segments.get(1).getFieldName());
            assertTrue(segments.get(1).isArrayAccess());
            assertEquals(2, segments.get(1).getArrayIndex());
        }

        @Test
        @DisplayName("Should throw exception for invalid path")
        void shouldThrowExceptionForInvalidPath() {
            assertThrows(IllegalArgumentException.class, () -> FieldPathParser.parse("addresses[invalid]"));

            assertThrows(IllegalArgumentException.class, () -> FieldPathParser.parse("addresses[-1]"));

            assertThrows(IllegalArgumentException.class, () -> FieldPathParser.parse(""));

            assertThrows(IllegalArgumentException.class, () -> FieldPathParser.parse(null));
        }

    }

    @Nested
    @DisplayName("Value Retrieval Tests")
    class ValueRetrievalTests {

        @Test
        @DisplayName("Should get simple field value")
        void shouldGetSimpleFieldValue() {
            Map<String, Object> data = Map.of("firstName", "John");

            Object value = FieldPathParser.getValue(data, "firstName");

            assertEquals("John", value);
        }

        @Test
        @DisplayName("Should get nested field value")
        void shouldGetNestedFieldValue() {
            Map<String, Object> data = Map.of("personalDetails", Map.of("firstName", "John"));

            Object value = FieldPathParser.getValue(data, "personalDetails.firstName");

            assertEquals("John", value);
        }

        @Test
        @DisplayName("Should get array element value")
        void shouldGetArrayElementValue() {
            Map<String, Object> data = Map.of("addresses",
                    List.of(Map.of("street", "123 Main St"), Map.of("street", "456 Oak Ave")));

            Object value = FieldPathParser.getValue(data, "addresses[1].street");

            assertEquals("456 Oak Ave", value);
        }

        @Test
        @DisplayName("Should get complex nested array value")
        void shouldGetComplexNestedArrayValue() {
            Map<String, Object> data = Map.of("personalDetails",
                    Map.of("contacts", List.of(Map.of("phones", List.of("123-456-7890", "098-765-4321")))));

            Object value = FieldPathParser.getValue(data, "personalDetails.contacts[0].phones[1]");

            assertEquals("098-765-4321", value);
        }

        @Test
        @DisplayName("Should return null for non-existent path")
        void shouldReturnNullForNonExistentPath() {
            Map<String, Object> data = Map.of("firstName", "John");

            assertNull(FieldPathParser.getValue(data, "lastName"));
            assertNull(FieldPathParser.getValue(data, "addresses[0].street"));
            assertNull(FieldPathParser.getValue(null, "firstName"));
        }

        @Test
        @DisplayName("Should return null for out of bounds array access")
        void shouldReturnNullForOutOfBoundsArrayAccess() {
            Map<String, Object> data = Map.of("addresses", List.of(Map.of("street", "123 Main St")));

            assertNull(FieldPathParser.getValue(data, "addresses[5].street"));
        }

    }

    @Nested
    @DisplayName("Value Setting Tests")
    class ValueSettingTests {

        @Test
        @DisplayName("Should set simple field value")
        void shouldSetSimpleFieldValue() {
            Map<String, Object> data = new HashMap<>();

            FieldPathParser.setValue(data, "firstName", "John");

            assertEquals("John", data.get("firstName"));
        }

        @Test
        @DisplayName("Should set nested field value")
        void shouldSetNestedFieldValue() {
            Map<String, Object> data = new HashMap<>();

            FieldPathParser.setValue(data, "personalDetails.firstName", "John");

            @SuppressWarnings("unchecked")
            Map<String, Object> personalDetails = (Map<String, Object>) data.get("personalDetails");
            assertEquals("John", personalDetails.get("firstName"));
        }

        @Test
        @DisplayName("Should set array element value")
        void shouldSetArrayElementValue() {
            Map<String, Object> data = new HashMap<>();

            FieldPathParser.setValue(data, "addresses[0].street", "123 Main St");

            @SuppressWarnings("unchecked")
            List<Object> addresses = (List<Object>) data.get("addresses");
            assertEquals(1, addresses.size());

            @SuppressWarnings("unchecked")
            Map<String, Object> firstAddress = (Map<String, Object>) addresses.get(0);
            assertEquals("123 Main St", firstAddress.get("street"));
        }

        @Test
        @DisplayName("Should set multiple array elements")
        void shouldSetMultipleArrayElements() {
            Map<String, Object> data = new HashMap<>();

            FieldPathParser.setValue(data, "addresses[0].street", "123 Main St");
            FieldPathParser.setValue(data, "addresses[1].street", "456 Oak Ave");
            FieldPathParser.setValue(data, "addresses[0].city", "New York");

            @SuppressWarnings("unchecked")
            List<Object> addresses = (List<Object>) data.get("addresses");
            assertEquals(2, addresses.size());

            @SuppressWarnings("unchecked")
            Map<String, Object> firstAddress = (Map<String, Object>) addresses.get(0);
            assertEquals("123 Main St", firstAddress.get("street"));
            assertEquals("New York", firstAddress.get("city"));

            @SuppressWarnings("unchecked")
            Map<String, Object> secondAddress = (Map<String, Object>) addresses.get(1);
            assertEquals("456 Oak Ave", secondAddress.get("street"));
        }

        @Test
        @DisplayName("Should set complex nested array value")
        void shouldSetComplexNestedArrayValue() {
            Map<String, Object> data = new HashMap<>();

            FieldPathParser.setValue(data, "personalDetails.contacts[0].phones[1]", "098-765-4321");

            @SuppressWarnings("unchecked")
            Map<String, Object> personalDetails = (Map<String, Object>) data.get("personalDetails");

            @SuppressWarnings("unchecked")
            List<Object> contacts = (List<Object>) personalDetails.get("contacts");
            assertEquals(1, contacts.size());

            @SuppressWarnings("unchecked")
            Map<String, Object> firstContact = (Map<String, Object>) contacts.get(0);

            @SuppressWarnings("unchecked")
            List<Object> phones = (List<Object>) firstContact.get("phones");
            assertEquals(2, phones.size());
            assertEquals("098-765-4321", phones.get(1));
        }

        @Test
        @DisplayName("Should extend array when setting high index")
        void shouldExtendArrayWhenSettingHighIndex() {
            Map<String, Object> data = new HashMap<>();

            FieldPathParser.setValue(data, "items[5]", "Item 6");

            @SuppressWarnings("unchecked")
            List<Object> items = (List<Object>) data.get("items");
            assertEquals(6, items.size());
            assertEquals("Item 6", items.get(5));

            // Check that intermediate elements are null
            for (int i = 0; i < 5; i++) {
                assertNull(items.get(i));
            }
        }

        @Test
        @DisplayName("Should throw exception for invalid operations")
        void shouldThrowExceptionForInvalidOperations() {
            assertThrows(IllegalArgumentException.class, () -> FieldPathParser.setValue(null, "field", "value"));

            assertThrows(IllegalArgumentException.class, () -> FieldPathParser.setValue(new HashMap<>(), "", "value"));
        }

    }

    @Nested
    @DisplayName("Path Validation Tests")
    class PathValidationTests {

        @Test
        @DisplayName("Should validate correct paths")
        void shouldValidateCorrectPaths() {
            assertTrue(FieldPathParser.isValidPath("firstName"));
            assertTrue(FieldPathParser.isValidPath("personalDetails.firstName"));
            assertTrue(FieldPathParser.isValidPath("addresses[0].street"));
            assertTrue(FieldPathParser.isValidPath("contacts[1].phones[0]"));
            assertTrue(FieldPathParser.isValidPath("personalDetails.addresses[1].details.zipCode"));
        }

        @Test
        @DisplayName("Should reject invalid paths")
        void shouldRejectInvalidPaths() {
            assertFalse(FieldPathParser.isValidPath(""));
            assertFalse(FieldPathParser.isValidPath(null));
            assertFalse(FieldPathParser.isValidPath("addresses[invalid]"));
            assertFalse(FieldPathParser.isValidPath("addresses[-1]"));
            assertFalse(FieldPathParser.isValidPath("field["));
            assertFalse(FieldPathParser.isValidPath("field]"));
        }

    }

    @Nested
    @DisplayName("Real-world Integration Tests")
    class IntegrationTests {

        @Test
        @DisplayName("Should handle typical legal case profile data")
        void shouldHandleTypicalLegalCaseProfileData() {
            // Simulate typical legal case profile structure
            Map<String, Object> profileData = new HashMap<>();

            // Set personal details
            FieldPathParser.setValue(profileData, "personalDetails.firstName", "John");
            FieldPathParser.setValue(profileData, "personalDetails.lastName", "Doe");
            FieldPathParser.setValue(profileData, "personalDetails.dateOfBirth", "1990-01-15");

            // Set multiple addresses
            FieldPathParser.setValue(profileData, "personalDetails.addresses[0].type", "home");
            FieldPathParser.setValue(profileData, "personalDetails.addresses[0].street", "123 Main St");
            FieldPathParser.setValue(profileData, "personalDetails.addresses[0].city", "London");
            FieldPathParser.setValue(profileData, "personalDetails.addresses[0].postcode", "SW1A 1AA");

            FieldPathParser.setValue(profileData, "personalDetails.addresses[1].type", "work");
            FieldPathParser.setValue(profileData, "personalDetails.addresses[1].street", "456 Business Ave");
            FieldPathParser.setValue(profileData, "personalDetails.addresses[1].city", "Manchester");

            // Set contact information
            FieldPathParser.setValue(profileData, "contactInformation.emails[0]", "john.doe@email.com");
            FieldPathParser.setValue(profileData, "contactInformation.phones[0].type", "mobile");
            FieldPathParser.setValue(profileData, "contactInformation.phones[0].number", "+44-7700-900123");

            // Verify the data structure
            assertEquals("John", FieldPathParser.getValue(profileData, "personalDetails.firstName"));
            assertEquals("SW1A 1AA", FieldPathParser.getValue(profileData, "personalDetails.addresses[0].postcode"));
            assertEquals("Manchester", FieldPathParser.getValue(profileData, "personalDetails.addresses[1].city"));
            assertEquals("john.doe@email.com", FieldPathParser.getValue(profileData, "contactInformation.emails[0]"));
            assertEquals("+44-7700-900123",
                    FieldPathParser.getValue(profileData, "contactInformation.phones[0].number"));

            // Test updates
            FieldPathParser.setValue(profileData, "personalDetails.addresses[0].street", "789 New Street");
            assertEquals("789 New Street",
                    FieldPathParser.getValue(profileData, "personalDetails.addresses[0].street"));
        }

        @Test
        @DisplayName("Should handle employment history arrays")
        void shouldHandleEmploymentHistoryArrays() {
            Map<String, Object> profileData = new HashMap<>();

            // Set multiple employment entries
            FieldPathParser.setValue(profileData, "applicationDetails.employmentHistory[0].company", "Tech Corp");
            FieldPathParser.setValue(profileData, "applicationDetails.employmentHistory[0].position",
                    "Software Engineer");
            FieldPathParser.setValue(profileData, "applicationDetails.employmentHistory[0].startDate", "2020-01-01");
            FieldPathParser.setValue(profileData, "applicationDetails.employmentHistory[0].skills[0]", "Java");
            FieldPathParser.setValue(profileData, "applicationDetails.employmentHistory[0].skills[1]", "Spring Boot");

            FieldPathParser.setValue(profileData, "applicationDetails.employmentHistory[1].company", "Previous Corp");
            FieldPathParser.setValue(profileData, "applicationDetails.employmentHistory[1].position",
                    "Junior Developer");
            FieldPathParser.setValue(profileData, "applicationDetails.employmentHistory[1].skills[0]", "Python");

            // Verify employment data
            assertEquals("Tech Corp",
                    FieldPathParser.getValue(profileData, "applicationDetails.employmentHistory[0].company"));
            assertEquals("Spring Boot",
                    FieldPathParser.getValue(profileData, "applicationDetails.employmentHistory[0].skills[1]"));
            assertEquals("Python",
                    FieldPathParser.getValue(profileData, "applicationDetails.employmentHistory[1].skills[0]"));

            // Update specific skill
            FieldPathParser.setValue(profileData, "applicationDetails.employmentHistory[1].skills[0]", "JavaScript");
            assertEquals("JavaScript",
                    FieldPathParser.getValue(profileData, "applicationDetails.employmentHistory[1].skills[0]"));
        }

    }

}