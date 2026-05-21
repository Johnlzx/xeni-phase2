package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for SchemaFilterProcessor with focus on: - NUMERIC_GREATER_THAN rule -
 * NOT_EQUALS rule - Multiple filters (AND logic) - Integration with NaturalisationTravel
 * schema
 */
class SchemaFilterProcessorTest {

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    @DisplayName("NUMERIC_GREATER_THAN: Filter trips with duration > 2 days")
    void testNumericGreaterThan_FilterByDuration() throws Exception {
        // Arrange
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "trips": {
                      "type": "array",
                      "x-filter": {
                        "arrayField": "durationInDays",
                        "rule": "NUMERIC_GREATER_THAN",
                        "params": { "value": 2 }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> data = new HashMap<>();
        List<Map<String, Object>> trips = new ArrayList<>();

        // Trip 1: 1 day (should be removed)
        trips.add(Map.of("country", "France", "durationInDays", 1));

        // Trip 2: 2 days (should be removed - not > 2)
        trips.add(Map.of("country", "Spain", "durationInDays", 2));

        // Trip 3: 3 days (should be kept)
        trips.add(Map.of("country", "Italy", "durationInDays", 3));

        // Trip 4: 5 days (should be kept)
        trips.add(Map.of("country", "Germany", "durationInDays", 5));

        data.put("trips", trips);

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act
        Map<String, Object> result = SchemaFilterProcessor.applyFilters(data, schema);

        // Assert
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> filteredTrips = (List<Map<String, Object>>) result.get("trips");

        assertNotNull(filteredTrips);
        assertEquals(2, filteredTrips.size(), "Should keep only trips with duration > 2 days");

        // Verify kept trips
        assertTrue(filteredTrips.stream().anyMatch(t -> "Italy".equals(t.get("country"))));
        assertTrue(filteredTrips.stream().anyMatch(t -> "Germany".equals(t.get("country"))));

        // Verify removed trips
        assertFalse(filteredTrips.stream().anyMatch(t -> "France".equals(t.get("country"))));
        assertFalse(filteredTrips.stream().anyMatch(t -> "Spain".equals(t.get("country"))));
    }

    @Test
    @DisplayName("NOT_EQUALS: Filter out UK domestic trips (case-insensitive)")
    void testNotEquals_FilterUKTrips() throws Exception {
        // Arrange
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "trips": {
                      "type": "array",
                      "x-filter": {
                        "arrayField": "countryVisited",
                        "rule": "NOT_EQUALS",
                        "params": {
                          "value": ["UK", "United Kingdom", "England", "Scotland", "Wales"]
                        }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> data = new HashMap<>();
        List<Map<String, Object>> trips = new ArrayList<>();

        trips.add(Map.of("countryVisited", "France", "durationInDays", 5));
        trips.add(Map.of("countryVisited", "UK", "durationInDays", 3)); // Should be
                                                                        // removed
        trips.add(Map.of("countryVisited", "england", "durationInDays", 4)); // Should be
                                                                             // removed
                                                                             // (case-insensitive)
        trips.add(Map.of("countryVisited", "Spain", "durationInDays", 6));
        trips.add(Map.of("countryVisited", "United Kingdom", "durationInDays", 2)); // Should
                                                                                    // be
                                                                                    // removed
        trips.add(Map.of("countryVisited", "Italy", "durationInDays", 7));

        data.put("trips", trips);

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act
        Map<String, Object> result = SchemaFilterProcessor.applyFilters(data, schema);

        // Assert
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> filteredTrips = (List<Map<String, Object>>) result.get("trips");

        assertNotNull(filteredTrips);
        assertEquals(3, filteredTrips.size(), "Should keep only non-UK trips");

        // Verify kept trips
        Set<String> keptCountries = new HashSet<>();
        filteredTrips.forEach(t -> keptCountries.add((String) t.get("countryVisited")));

        assertTrue(keptCountries.contains("France"));
        assertTrue(keptCountries.contains("Spain"));
        assertTrue(keptCountries.contains("Italy"));

        // Verify no UK variants remain
        assertFalse(keptCountries.stream()
            .anyMatch(c -> c.equalsIgnoreCase("UK") || c.equalsIgnoreCase("England")
                    || c.equalsIgnoreCase("United Kingdom")));
    }

    @Test
    @DisplayName("Multiple Filters (AND logic): Filter by country AND duration")
    void testMultipleFilters_AndLogic() throws Exception {
        // Arrange - Exact structure from NaturalisationTravel.json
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
                          "arrayField": "durationInDays",
                          "rule": "NUMERIC_GREATER_THAN",
                          "params": { "value": 2 }
                        }
                      ]
                    }
                  }
                }
                """;

        Map<String, Object> data = new HashMap<>();
        List<Map<String, Object>> trips = new ArrayList<>();

        // Valid trip: non-UK, > 2 days (SHOULD KEEP)
        trips.add(Map.of("countryVisited", "France", "durationInDays", 5, "reason", "Holiday"));

        // Invalid: UK destination (SHOULD REMOVE)
        trips.add(Map.of("countryVisited", "England", "durationInDays", 4, "reason", "Business"));

        // Invalid: too short (SHOULD REMOVE)
        trips.add(Map.of("countryVisited", "Spain", "durationInDays", 2, "reason", "Weekend"));

        // Invalid: UK AND too short (SHOULD REMOVE)
        trips.add(Map.of("countryVisited", "Scotland", "durationInDays", 1, "reason", "Day trip"));

        // Valid trip: non-UK, > 2 days (SHOULD KEEP)
        trips.add(Map.of("countryVisited", "Italy", "durationInDays", 7, "reason", "Vacation"));

        // Invalid: exactly 2 days (not > 2) (SHOULD REMOVE)
        trips.add(Map.of("countryVisited", "Germany", "durationInDays", 2, "reason", "Conference"));

        // Valid trip: non-UK, > 2 days (SHOULD KEEP)
        trips.add(Map.of("countryVisited", "Japan", "durationInDays", 10, "reason", "Tourism"));

        data.put("trips", trips);

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act
        Map<String, Object> result = SchemaFilterProcessor.applyFilters(data, schema);

        // Assert
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> filteredTrips = (List<Map<String, Object>>) result.get("trips");

        assertNotNull(filteredTrips);
        assertEquals(3, filteredTrips.size(), "Should keep only non-UK trips with duration > 2 days");

        // Verify all kept trips meet BOTH criteria
        for (Map<String, Object> trip : filteredTrips) {
            String country = (String) trip.get("countryVisited");
            int duration = (int) trip.get("durationInDays");

            // Check NOT UK
            assertFalse(
                    country.equalsIgnoreCase("UK") || country.equalsIgnoreCase("England")
                            || country.equalsIgnoreCase("Scotland"),
                    "Trip to " + country + " should have been filtered out (UK)");

            // Check duration > 2
            assertTrue(duration > 2, "Trip to " + country + " has duration " + duration + " (should be > 2)");
        }

        // Verify kept trips
        Set<String> keptCountries = new HashSet<>();
        filteredTrips.forEach(t -> keptCountries.add((String) t.get("countryVisited")));

        assertTrue(keptCountries.contains("France"));
        assertTrue(keptCountries.contains("Italy"));
        assertTrue(keptCountries.contains("Japan"));
    }

    @Test
    @DisplayName("NUMERIC_GREATER_THAN: Handle string numeric values")
    void testNumericGreaterThan_StringValues() throws Exception {
        // Arrange
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "items": {
                      "type": "array",
                      "x-filter": {
                        "arrayField": "score",
                        "rule": "NUMERIC_GREATER_THAN",
                        "params": { "value": 50 }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> data = new HashMap<>();
        List<Map<String, Object>> items = new ArrayList<>();

        items.add(Map.of("name", "Item1", "score", "30")); // String - should be removed
        items.add(Map.of("name", "Item2", "score", "75")); // String - should be kept
        items.add(Map.of("name", "Item3", "score", 45)); // Number - should be removed
        items.add(Map.of("name", "Item4", "score", 60)); // Number - should be kept

        data.put("items", items);

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act
        Map<String, Object> result = SchemaFilterProcessor.applyFilters(data, schema);

        // Assert
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> filteredItems = (List<Map<String, Object>>) result.get("items");

        assertEquals(2, filteredItems.size());
        assertTrue(filteredItems.stream().anyMatch(i -> "Item2".equals(i.get("name"))));
        assertTrue(filteredItems.stream().anyMatch(i -> "Item4".equals(i.get("name"))));
    }

    @Test
    @DisplayName("Empty data should not throw exceptions")
    void testEmptyData() throws Exception {
        // Arrange
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "trips": {
                      "type": "array",
                      "x-filter": {
                        "arrayField": "durationInDays",
                        "rule": "NUMERIC_GREATER_THAN",
                        "params": { "value": 2 }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> data = new HashMap<>();
        data.put("trips", new ArrayList<>());

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act
        Map<String, Object> result = SchemaFilterProcessor.applyFilters(data, schema);

        // Assert
        @SuppressWarnings("unchecked")
        List<?> filteredTrips = (List<?>) result.get("trips");

        assertNotNull(filteredTrips);
        assertEquals(0, filteredTrips.size());
    }

    @Test
    @DisplayName("Null or missing fields should be handled gracefully")
    void testNullHandling() throws Exception {
        // Arrange
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "trips": {
                      "type": "array",
                      "x-filter": {
                        "arrayField": "durationInDays",
                        "rule": "NUMERIC_GREATER_THAN",
                        "params": { "value": 2 }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> data = new HashMap<>();
        List<Map<String, Object>> trips = new ArrayList<>();

        // Trip with null duration (should be kept - safe default)
        Map<String, Object> trip1 = new HashMap<>();
        trip1.put("country", "France");
        trip1.put("durationInDays", null);
        trips.add(trip1);

        // Trip without duration field (should be kept - safe default)
        trips.add(Map.of("country", "Spain"));

        // Valid trip
        trips.add(Map.of("country", "Italy", "durationInDays", 5));

        data.put("trips", trips);

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act
        Map<String, Object> result = SchemaFilterProcessor.applyFilters(data, schema);

        // Assert
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> filteredTrips = (List<Map<String, Object>>) result.get("trips");

        // Null values should be kept (safe default behavior)
        assertEquals(3, filteredTrips.size());
    }

    @Test
    @DisplayName("NUMERIC_GREATER_THAN: Nested value access with dot notation")
    void testNumericGreaterThan_NestedValue() throws Exception {
        // Arrange
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "trips": {
                      "type": "array",
                      "x-filter": {
                        "arrayField": "duration.value",
                        "rule": "NUMERIC_GREATER_THAN",
                        "params": { "value": 2 }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> data = new HashMap<>();
        List<Map<String, Object>> trips = new ArrayList<>();

        // Trip 1: duration = {unit: "Days", value: 1} (should be removed)
        Map<String, Object> trip1 = new HashMap<>();
        trip1.put("country", "France");
        trip1.put("duration", Map.of("unit", "Days", "value", 1));
        trips.add(trip1);

        // Trip 2: duration = {unit: "Days", value: 2} (should be removed - not > 2)
        Map<String, Object> trip2 = new HashMap<>();
        trip2.put("country", "Spain");
        trip2.put("duration", Map.of("unit", "Days", "value", 2));
        trips.add(trip2);

        // Trip 3: duration = {unit: "Days", value: 5} (should be kept)
        Map<String, Object> trip3 = new HashMap<>();
        trip3.put("country", "Italy");
        trip3.put("duration", Map.of("unit", "Days", "value", 5));
        trips.add(trip3);

        data.put("trips", trips);

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act
        Map<String, Object> result = SchemaFilterProcessor.applyFilters(data, schema);

        // Assert
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> filteredTrips = (List<Map<String, Object>>) result.get("trips");

        assertNotNull(filteredTrips);
        assertEquals(1, filteredTrips.size(), "Should keep only trips with duration.value > 2");

        Map<String, Object> keptTrip = filteredTrips.get(0);
        assertEquals("Italy", keptTrip.get("country"));
    }

    @Test
    @DisplayName("NOT_EQUALS: Single value comparison")
    void testNotEquals_SingleValue() throws Exception {
        // Arrange
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "items": {
                      "type": "array",
                      "x-filter": {
                        "arrayField": "status",
                        "rule": "NOT_EQUALS",
                        "params": { "value": "deleted" }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> data = new HashMap<>();
        List<Map<String, Object>> items = new ArrayList<>();

        items.add(Map.of("name", "Item1", "status", "active"));
        items.add(Map.of("name", "Item2", "status", "deleted")); // Should be removed
        items.add(Map.of("name", "Item3", "status", "DELETED")); // Should be removed
                                                                 // (case-insensitive)
        items.add(Map.of("name", "Item4", "status", "pending"));

        data.put("items", items);

        JsonNode schema = objectMapper.readTree(schemaJson);

        // Act
        Map<String, Object> result = SchemaFilterProcessor.applyFilters(data, schema);

        // Assert
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> filteredItems = (List<Map<String, Object>>) result.get("items");

        assertEquals(2, filteredItems.size());
        assertTrue(filteredItems.stream().anyMatch(i -> "Item1".equals(i.get("name"))));
        assertTrue(filteredItems.stream().anyMatch(i -> "Item4".equals(i.get("name"))));
    }

}
