package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for NaturalisationTravel schema filtering. Tests the complete
 * workflow: x-computed (calculateDuration) -> x-filter (NOT_EQUALS +
 * NUMERIC_GREATER_THAN)
 *
 * This validates the fix for GitHub issue #536: - Separate UK arrival info from travel
 * history - Only collect trips OUTSIDE UK - Only collect trips > 2 days
 */
class NaturalisationTravelFilterIntegrationTest {

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    @DisplayName("Integration: x-computed THEN x-filter for NaturalisationTravel")
    void testCompleteWorkflow_ComputeThenFilter() throws Exception {
        // Arrange - Simulated schema structure from NaturalisationTravel.json
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "trips": {
                      "type": "array",
                      "x-filter": [
                        {
                          "arrayField": "countryVisited",
                          "rule": "NOT_EQUALS",
                          "params": {
                            "value": ["UK", "United Kingdom", "U.K.", "Great Britain", "GB", "England", "Scotland", "Wales", "Northern Ireland"]
                          }
                        },
                        {
                          "arrayField": "durationInDays.value",
                          "rule": "NUMERIC_GREATER_THAN",
                          "params": { "value": 2 }
                        }
                      ],
                      "items": {
                        "type": "object",
                        "properties": {
                          "countryVisited": { "type": "string" },
                          "reasonForTrip": { "type": "string" },
                          "departureDate": { "type": "string" },
                          "returnDate": { "type": "string" },
                          "durationInDays": {
                            "type": "object",
                            "x-computed": "calculateDuration(departureDate, returnDate)",
                            "properties": {
                              "unit": { "type": "string" },
                              "value": { "type": "integer" }
                            }
                          }
                        }
                      }
                    }
                  }
                }
                """;

        // Simulated OCR extraction result (BEFORE x-computed and x-filter)
        Map<String, Object> extractedData = new HashMap<>();
        List<Map<String, Object>> trips = new ArrayList<>();

        // Trip 1: Valid - France, 6 days (21-01 to 26-01 inclusive = 6 days)
        trips.add(createTrip("France", "Holiday", "21-01-2024", "26-01-2024"));

        // Trip 2: Invalid - UK domestic trip, 5 days (should be filtered - UK)
        trips.add(createTrip("England", "Business", "01-02-2024", "05-02-2024"));

        // Trip 3: Invalid - Too short, exactly 2 days (10-02 to 11-02 = 2 days, should be
        // filtered)
        trips.add(createTrip("Spain", "Weekend", "10-02-2024", "11-02-2024"));

        // Trip 4: Invalid - UK AND too short (should be filtered - UK)
        trips.add(createTrip("Scotland", "Day trip", "15-02-2024", "16-02-2024"));

        // Trip 5: Valid - Italy, 8 days (01-03 to 08-03 = 8 days)
        trips.add(createTrip("Italy", "Vacation", "01-03-2024", "08-03-2024"));

        // Trip 6: Invalid - Exactly 2 days (20-03 to 21-03 = 2 days, should be filtered)
        trips.add(createTrip("Germany", "Conference", "20-03-2024", "21-03-2024"));

        // Trip 7: Valid - Japan, 11 days (01-04 to 11-04 = 11 days)
        trips.add(createTrip("Japan", "Tourism", "01-04-2024", "11-04-2024"));

        extractedData.put("trips", trips);

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act - Step 1: Apply x-computed expressions to calculate durationInDays
        Map<String, Object> afterComputed = SchemaExpressionEvaluator.applyExpressions(extractedData, schema);

        // Verify durations were computed correctly
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> tripsAfterComputed = (List<Map<String, Object>>) afterComputed.get("trips");

        assertNotNull(tripsAfterComputed);
        assertEquals(7, tripsAfterComputed.size(), "All trips should still be present after x-computed");

        // Verify some computed durations (format: {unit: "Days", value: N})
        Optional<Map<String, Object>> franceTrip = tripsAfterComputed.stream()
            .filter(t -> "France".equals(t.get("countryVisited")))
            .findFirst();
        assertTrue(franceTrip.isPresent());
        @SuppressWarnings("unchecked")
        Map<String, Object> franceDuration = (Map<String, Object>) franceTrip.get().get("durationInDays");
        assertNotNull(franceDuration);
        assertEquals("Days", franceDuration.get("unit"));
        assertEquals(6, franceDuration.get("value"), "France trip should be 6 days (21-01 to 26-01 inclusive)");

        Optional<Map<String, Object>> scotlandTrip = tripsAfterComputed.stream()
            .filter(t -> "Scotland".equals(t.get("countryVisited")))
            .findFirst();
        assertTrue(scotlandTrip.isPresent());
        @SuppressWarnings("unchecked")
        Map<String, Object> scotlandDuration = (Map<String, Object>) scotlandTrip.get().get("durationInDays");
        assertNotNull(scotlandDuration);
        assertEquals(2, scotlandDuration.get("value"), "Scotland trip should be 2 days (15-02 to 16-02 inclusive)");

        Optional<Map<String, Object>> spainTrip = tripsAfterComputed.stream()
            .filter(t -> "Spain".equals(t.get("countryVisited")))
            .findFirst();
        assertTrue(spainTrip.isPresent());
        @SuppressWarnings("unchecked")
        Map<String, Object> spainDuration = (Map<String, Object>) spainTrip.get().get("durationInDays");
        assertNotNull(spainDuration);
        assertEquals(2, spainDuration.get("value"), "Spain trip should be 2 days (10-02 to 11-02)");

        // Act - Step 2: Apply x-filter rules using computed durationInDays
        Map<String, Object> afterFiltered = SchemaFilterProcessor.applyFilters(afterComputed, schema);

        // Assert - Final result should contain only valid trips
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> finalTrips = (List<Map<String, Object>>) afterFiltered.get("trips");

        assertNotNull(finalTrips);
        assertEquals(3, finalTrips.size(), "Should keep only 3 valid trips (non-UK, > 2 days)");

        // Verify kept trips
        Set<String> keptCountries = new HashSet<>();
        for (Map<String, Object> trip : finalTrips) {
            String country = (String) trip.get("countryVisited");
            keptCountries.add(country);

            @SuppressWarnings("unchecked")
            Map<String, Object> duration = (Map<String, Object>) trip.get("durationInDays");
            assertNotNull(duration, "Duration should be present for " + country);

            Integer durationValue = (Integer) duration.get("value");
            assertNotNull(durationValue, "Duration value should be present for " + country);
            assertTrue(durationValue > 2, country + " trip duration (" + durationValue + " days) should be > 2 days");

            // Should not be UK
            assertFalse(isUKCountry(country), country + " should not be a UK country");
        }

        // Verify expected countries
        assertTrue(keptCountries.contains("France"), "France trip should be kept");
        assertTrue(keptCountries.contains("Italy"), "Italy trip should be kept");
        assertTrue(keptCountries.contains("Japan"), "Japan trip should be kept");

        // Verify filtered out countries
        assertFalse(keptCountries.contains("England"), "England trip should be filtered");
        assertFalse(keptCountries.contains("Scotland"), "Scotland trip should be filtered");
        assertFalse(keptCountries.contains("Spain"), "Spain trip should be filtered (2 days)");
        assertFalse(keptCountries.contains("Germany"), "Germany trip should be filtered (1 day)");
    }

    @Test
    @DisplayName("Regression: x-filter BEFORE x-computed should fail (wrong order)")
    void testWrongOrder_FilterBeforeCompute_ShouldNotWork() throws Exception {
        // Arrange
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "trips": {
                      "type": "array",
                      "x-filter": {
                        "arrayField": "durationInDays.value",
                        "rule": "NUMERIC_GREATER_THAN",
                        "params": { "value": 2 }
                      },
                      "items": {
                        "type": "object",
                        "properties": {
                          "durationInDays": {
                            "type": "object",
                            "x-computed": "calculateDuration(departureDate, returnDate)",
                            "properties": {
                              "unit": { "type": "string" },
                              "value": { "type": "integer" }
                            }
                          }
                        }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> data = new HashMap<>();
        List<Map<String, Object>> trips = new ArrayList<>();

        // Trip with dates but NO durationInDays yet
        trips.add(createTrip("France", "Holiday", "21-01-2024", "26-01-2024")); // Will be
                                                                                // 6 days
        trips.add(createTrip("Spain", "Weekend", "10-02-2024", "11-02-2024")); // Will be
                                                                               // 2 days

        data.put("trips", trips);

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act - WRONG ORDER: Apply filter BEFORE compute
        Map<String, Object> afterFilter = SchemaFilterProcessor.applyFilters(data, schema);

        // Assert - Filter cannot work because durationInDays doesn't exist yet
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> tripsAfterFilter = (List<Map<String, Object>>) afterFilter.get("trips");

        // Since durationInDays is null/missing, filter will keep all items (safe default)
        assertEquals(2, tripsAfterFilter.size(), "Filter keeps items when field is missing");

        // Now verify none of them have durationInDays computed
        for (Map<String, Object> trip : tripsAfterFilter) {
            assertFalse(trip.containsKey("durationInDays"), "durationInDays should not exist yet");
        }

        // Now apply x-computed
        Map<String, Object> afterComputed = SchemaExpressionEvaluator.applyExpressions(afterFilter, schema);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> tripsAfterComputed = (List<Map<String, Object>>) afterComputed.get("trips");

        // Now durations are computed, but the invalid trip is still there (filter ran too
        // early)
        assertEquals(2, tripsAfterComputed.size(), "Both trips remain because filter ran before compute");

        // This demonstrates the problem: short trip (2 days) is still present
        Optional<Map<String, Object>> spainTrip = tripsAfterComputed.stream()
            .filter(t -> "Spain".equals(t.get("countryVisited")))
            .findFirst();
        assertTrue(spainTrip.isPresent(), "Spain trip (2 days) incorrectly kept due to wrong order");
        @SuppressWarnings("unchecked")
        Map<String, Object> spainDuration = (Map<String, Object>) spainTrip.get().get("durationInDays");
        assertEquals(2, spainDuration.get("value"), "Spain trip is only 2 days but wasn't filtered");
    }

    @Test
    @DisplayName("Real-world scenario: Mixed valid and invalid trips")
    void testRealWorldScenario() throws Exception {
        // Arrange
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "firstArrivalDate": { "type": "string" },
                    "firstArrivalLocation": { "type": "string" },
                    "trips": {
                      "type": "array",
                      "x-filter": [
                        {
                          "arrayField": "countryVisited",
                          "rule": "NOT_EQUALS",
                          "params": {
                            "value": ["UK", "United Kingdom", "England", "Scotland", "Wales"]
                          }
                        },
                        {
                          "arrayField": "durationInDays.value",
                          "rule": "NUMERIC_GREATER_THAN",
                          "params": { "value": 2 }
                        }
                      ],
                      "items": {
                        "type": "object",
                        "properties": {
                          "durationInDays": {
                            "type": "object",
                            "x-computed": "calculateDuration(departureDate, returnDate)",
                            "properties": {
                              "unit": { "type": "string" },
                              "value": { "type": "integer" }
                            }
                          }
                        }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> data = new HashMap<>();
        data.put("firstArrivalDate", "01-01-2020");
        data.put("firstArrivalLocation", "London Heathrow");

        List<Map<String, Object>> trips = new ArrayList<>();

        // Real travel patterns
        trips.add(createTrip("France", "Business meeting", "15-01-2024", "20-01-2024")); // Valid:
                                                                                         // 6
                                                                                         // days
                                                                                         // (15-20
                                                                                         // inclusive)
        trips.add(createTrip("UK", "Domestic", "25-01-2024", "30-01-2024")); // Invalid:
                                                                             // UK
        trips.add(createTrip("Netherlands", "Quick visit", "05-02-2024", "06-02-2024")); // Invalid:
                                                                                         // 2
                                                                                         // days
                                                                                         // exactly
                                                                                         // (should
                                                                                         // be
                                                                                         // removed)
        trips.add(createTrip("Germany", "Conference", "10-02-2024", "17-02-2024")); // Valid:
                                                                                    // 8
                                                                                    // days
                                                                                    // (10-17
                                                                                    // inclusive)
        trips.add(createTrip("england", "Family visit", "20-02-2024", "25-02-2024")); // Invalid:
                                                                                      // UK
                                                                                      // (case-insensitive)

        data.put("trips", trips);

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act - Correct order
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(data, schema);
        result = SchemaFilterProcessor.applyFilters(result, schema);

        // Assert
        assertEquals("01-01-2020", result.get("firstArrivalDate"), "UK arrival info should be preserved");
        assertEquals("London Heathrow", result.get("firstArrivalLocation"), "UK arrival location should be preserved");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> finalTrips = (List<Map<String, Object>>) result.get("trips");

        assertEquals(2, finalTrips.size(), "Should keep only France (5d) and Germany (7d)");

        Set<String> keptCountries = new HashSet<>();
        finalTrips.forEach(t -> keptCountries.add((String) t.get("countryVisited")));

        assertTrue(keptCountries.contains("France"));
        assertTrue(keptCountries.contains("Germany"));
        assertFalse(keptCountries.contains("UK"));
        assertFalse(keptCountries.contains("england"));
        assertFalse(keptCountries.contains("Netherlands"));
    }

    // Helper methods

    private Map<String, Object> createTrip(String country, String reason, String departureDate, String returnDate) {
        Map<String, Object> trip = new HashMap<>();
        trip.put("countryVisited", country);
        trip.put("reasonForTrip", reason);
        trip.put("departureDate", departureDate);
        trip.put("returnDate", returnDate);
        return trip;
    }

    private boolean isUKCountry(String country) {
        if (country == null)
            return false;
        String lower = country.toLowerCase();
        return lower.equals("uk") || lower.equals("united kingdom") || lower.equals("u.k.")
                || lower.equals("great britain") || lower.equals("gb") || lower.equals("england")
                || lower.equals("scotland") || lower.equals("wales") || lower.equals("northern ireland");
    }

}
