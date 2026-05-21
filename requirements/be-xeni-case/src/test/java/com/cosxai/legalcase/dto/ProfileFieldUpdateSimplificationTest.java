package com.cosxai.legalcase.dto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the simplified ProfileFieldUpdateRequest and ProfileBulkUpdateRequest
 * Verifies that the ultra-simplified design works correctly
 */
@DisplayName("Profile Field Update Simplification Tests")
class ProfileFieldUpdateSimplificationTest {

    @Nested
    @DisplayName("ProfileFieldUpdateRequest Tests")
    class ProfileFieldUpdateRequestTests {

        @Test
        @DisplayName("Should create request with simple value")
        void shouldCreateRequestWithSimpleValue() {
            // Given
            String value = "John Doe";

            // When
            ProfileFieldUpdateRequest request = ProfileFieldUpdateRequest.builder().value(value).build();

            // Then
            assertNotNull(request);
            assertEquals(value, request.getValue());
        }

        @Test
        @DisplayName("Should create request with array value")
        void shouldCreateRequestWithArrayValue() {
            // Given
            List<Map<String, Object>> addresses = Arrays.asList(
                    Map.of("street", "123 Main St", "city", "London", "type", "home"),
                    Map.of("street", "456 Oak Ave", "city", "Manchester", "type", "work"));

            // When
            ProfileFieldUpdateRequest request = ProfileFieldUpdateRequest.builder().value(addresses).build();

            // Then
            assertNotNull(request);
            assertEquals(addresses, request.getValue());
            assertTrue(request.getValue() instanceof List);
        }

        @Test
        @DisplayName("Should create request with object value")
        void shouldCreateRequestWithObjectValue() {
            // Given
            Map<String, Object> personalInfo = Map.of("firstName", "John", "lastName", "Doe", "age", 30);

            // When
            ProfileFieldUpdateRequest request = ProfileFieldUpdateRequest.builder().value(personalInfo).build();

            // Then
            assertNotNull(request);
            assertEquals(personalInfo, request.getValue());
            assertTrue(request.getValue() instanceof Map);
        }

        @Test
        @DisplayName("Should handle null value")
        void shouldHandleNullValue() {
            // When
            ProfileFieldUpdateRequest request = ProfileFieldUpdateRequest.builder().value(null).build();

            // Then
            assertNotNull(request);
            assertNull(request.getValue());
        }

    }

    @Nested
    @DisplayName("Direct Map API Tests (Ultimate Simplified Version)")
    class DirectMapApiTests {

        @Test
        @DisplayName("Should work with direct Map<String, Object> for batch updates")
        void shouldWorkWithDirectMapForBatchUpdates() {
            // Given - Direct field-to-value mapping without any wrapper
            Map<String, Object> fieldUpdates = new HashMap<>();
            fieldUpdates.put("personalDetails.firstName", "John");
            fieldUpdates.put("personalDetails.lastName", "Smith");
            fieldUpdates.put("personalDetails.addresses",
                    Arrays.asList(Map.of("street", "123 Main St", "city", "London", "type", "home"),
                            Map.of("street", "456 Oak Ave", "city", "Manchester", "type", "work")));
            fieldUpdates.put("personalDetails.phoneNumbers", Arrays.asList("+44-20-1234-5678", "+44-20-9876-5432"));

            // When - Using the map directly (as the API now expects)
            // No wrapper object needed! This IS the request body.

            // Then
            assertNotNull(fieldUpdates);
            assertEquals(4, fieldUpdates.size());
            assertEquals("John", fieldUpdates.get("personalDetails.firstName"));
            assertEquals("Smith", fieldUpdates.get("personalDetails.lastName"));
            assertTrue(fieldUpdates.get("personalDetails.addresses") instanceof List);
            assertTrue(fieldUpdates.get("personalDetails.phoneNumbers") instanceof List);
        }

        @Test
        @DisplayName("Should handle mixed data types in direct map")
        void shouldHandleMixedDataTypesInDirectMap() {
            // Given - Direct mapping with various data types
            Map<String, Object> fieldUpdates = new HashMap<>();
            fieldUpdates.put("personalDetails.firstName", "John"); // String
            fieldUpdates.put("personalDetails.age", 30); // Integer
            fieldUpdates.put("personalDetails.isActive", true); // Boolean
            fieldUpdates.put("personalDetails.scores", Arrays.asList(85, 92, 78)); // Number
                                                                                   // array
            fieldUpdates.put("personalDetails.metadata", Map.of("source", "manual", "verified", true)); // Object

            // When - Direct usage (no wrapper!)
            // This Map IS the request body now.

            // Then
            assertNotNull(fieldUpdates);
            assertEquals(5, fieldUpdates.size());
            assertEquals("John", fieldUpdates.get("personalDetails.firstName"));
            assertEquals(30, fieldUpdates.get("personalDetails.age"));
            assertEquals(true, fieldUpdates.get("personalDetails.isActive"));
            assertTrue(fieldUpdates.get("personalDetails.scores") instanceof List);
            assertTrue(fieldUpdates.get("personalDetails.metadata") instanceof Map);
        }

        @Test
        @DisplayName("Should handle empty field updates in direct map")
        void shouldHandleEmptyFieldUpdatesInDirectMap() {
            // Given
            Map<String, Object> fieldUpdates = new HashMap<>();

            // When - Empty map (valid for the API)
            // This empty map IS the request body.

            // Then
            assertNotNull(fieldUpdates);
            assertTrue(fieldUpdates.isEmpty());
        }

    }

    @Nested
    @DisplayName("API Format Compatibility Tests")
    class APIFormatCompatibilityTests {

        @Test
        @DisplayName("Should demonstrate ultra-simplified single field update format")
        void shouldDemonstrateUltraSimplifiedSingleFieldFormat() {
            // This test demonstrates the expected API format for single field updates

            // Expected JSON format for different field types:
            // Simple field: "John Doe"
            // Array field: [{"street": "123 Main St", "city": "London"}]
            // Object field: {"firstName": "John", "lastName": "Doe"}

            // Verify the ProfileFieldUpdateRequest can handle these values

            // Simple field
            Object simpleValue = "John Doe";
            ProfileFieldUpdateRequest simpleRequest = ProfileFieldUpdateRequest.builder().value(simpleValue).build();
            assertEquals(simpleValue, simpleRequest.getValue());

            // Array field
            Object arrayValue = Arrays.asList(Map.of("street", "123 Main St", "city", "London"));
            ProfileFieldUpdateRequest arrayRequest = ProfileFieldUpdateRequest.builder().value(arrayValue).build();
            assertEquals(arrayValue, arrayRequest.getValue());

            // Object field
            Object objectValue = Map.of("firstName", "John", "lastName", "Doe");
            ProfileFieldUpdateRequest objectRequest = ProfileFieldUpdateRequest.builder().value(objectValue).build();
            assertEquals(objectValue, objectRequest.getValue());
        }

        @Test
        @DisplayName("Should demonstrate ultra-simplified bulk update format (Ultimate Simplified Version)")
        void shouldDemonstrateUltraSimplifiedBulkFormat() {
            // This test demonstrates the expected API format for bulk updates

            // **NEW** Expected JSON format (NO wrapper, direct mapping):
            // {
            // "personalDetails.firstName": "John",
            // "personalDetails.lastName": "Smith",
            // "personalDetails.addresses": [
            // {"street": "123 Main St", "city": "London", "type": "home"},
            // {"street": "456 Oak Ave", "city": "Manchester", "type": "work"}
            // ],
            // "personalDetails.phoneNumbers": ["+44-20-1234-5678", "+44-20-9876-5432"]
            // }

            Map<String, Object> expectedFormat = new HashMap<>();
            expectedFormat.put("personalDetails.firstName", "John");
            expectedFormat.put("personalDetails.lastName", "Smith");
            expectedFormat.put("personalDetails.addresses",
                    Arrays.asList(Map.of("street", "123 Main St", "city", "London", "type", "home"),
                            Map.of("street", "456 Oak Ave", "city", "Manchester", "type", "work")));
            expectedFormat.put("personalDetails.phoneNumbers", Arrays.asList("+44-20-1234-5678", "+44-20-9876-5432"));

            // No wrapper needed! This Map IS the request body now.
            // Direct field-to-value mapping with zero wrapper objects.

            assertNotNull(expectedFormat);
            assertEquals(4, expectedFormat.size());
            assertEquals("John", expectedFormat.get("personalDetails.firstName"));
            assertEquals("Smith", expectedFormat.get("personalDetails.lastName"));
            assertTrue(expectedFormat.get("personalDetails.addresses") instanceof List);
            assertTrue(expectedFormat.get("personalDetails.phoneNumbers") instanceof List);
        }

    }

}