package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for SchemaExpressionEvaluator - validates x-default-expression evaluation for
 * computed fields like calculateDuration(startDate, now()).
 */
class SchemaExpressionEvaluatorTest {

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    void testCalculateDurationForNestedResidenceAddress() throws Exception {
        // Schema mimicking profileSchemaAddress.json structure with duration object
        String schemaJson = """
                {
                  "definitions": {
                    "AddressInformation": {
                      "type": "object",
                      "properties": {
                        "residenceAddress": {
                          "$ref": "#/definitions/ResidenceAddressDetail"
                        }
                      }
                    },
                    "ResidenceAddressDetail": {
                      "allOf": [
                        {
                          "type": "object",
                          "properties": {
                            "addressLine1": {"type": "string"},
                            "townOrCity": {"type": "string"}
                          }
                        },
                        {
                          "type": "object",
                          "properties": {
                            "startDate": {"type": "string"},
                            "howLongLived": {
                              "type": "object",
                              "x-default-expression": "calculateDuration(startDate, now())"
                            }
                          }
                        }
                      ]
                    }
                  },
                  "properties": {
                    "addressInformation": {
                      "$ref": "#/definitions/AddressInformation"
                    }
                  }
                }
                """;

        // Extracted data with nested addressInformation.residenceAddress
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> addressInfo = new LinkedHashMap<>();
        Map<String, Object> residence = new LinkedHashMap<>();
        residence.put("addressLine1", "123 Test Street");
        residence.put("townOrCity", "London");
        residence.put("startDate", "09/2019"); // Using slash format as from OCR
        // howLongLived is intentionally missing - should be computed

        addressInfo.put("residenceAddress", residence);
        extractedData.put("addressInformation", addressInfo);

        // Apply expressions
        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        // Verify howLongLived was computed
        @SuppressWarnings("unchecked")
        Map<String, Object> resultAddressInfo = (Map<String, Object>) result.get("addressInformation");
        assertNotNull(resultAddressInfo, "addressInformation should exist");

        @SuppressWarnings("unchecked")
        Map<String, Object> resultResidence = (Map<String, Object>) resultAddressInfo.get("residenceAddress");
        assertNotNull(resultResidence, "residenceAddress should exist");

        Object howLongLived = resultResidence.get("howLongLived");
        assertNotNull(howLongLived, "howLongLived should be computed");
        assertTrue(howLongLived instanceof Map, "howLongLived should be a Map with years and months");

        @SuppressWarnings("unchecked")
        Map<String, Object> durationMap = (Map<String, Object>) howLongLived;
        assertTrue(durationMap.containsKey("years"), "duration should have years");
        assertTrue(durationMap.containsKey("months"), "duration should have months");

        // Verify the calculation is reasonable (from Sep 2019 to now)
        YearMonth start = YearMonth.of(2019, 9);
        YearMonth now = YearMonth.now();
        long expectedMonths = java.time.temporal.ChronoUnit.MONTHS.between(start, now);
        int expectedYears = (int) (expectedMonths / 12);

        assertEquals(expectedYears, durationMap.get("years"), "Years should match expected");
    }

    @Test
    void testCalculateDurationWithHyphenDateFormat() throws Exception {
        String schemaJson = """
                {
                  "definitions": {
                    "ResidenceAddressDetail": {
                      "type": "object",
                      "properties": {
                        "startDate": {"type": "string"},
                        "howLongLived": {
                          "type": "object",
                          "x-default-expression": "calculateDuration(startDate, now())"
                        }
                      }
                    }
                  },
                  "properties": {
                    "residenceAddress": {
                      "$ref": "#/definitions/ResidenceAddressDetail"
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> residence = new LinkedHashMap<>();
        residence.put("startDate", "01-2020"); // Hyphen format
        extractedData.put("residenceAddress", residence);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultResidence = (Map<String, Object>) result.get("residenceAddress");
        assertNotNull(resultResidence.get("howLongLived"), "howLongLived should be computed for hyphen date format");
        assertTrue(resultResidence.get("howLongLived") instanceof Map, "howLongLived should be a Map");
    }

    @Test
    void testSkipsExistingValue() throws Exception {
        String schemaJson = """
                {
                  "definitions": {
                    "ResidenceAddressDetail": {
                      "type": "object",
                      "properties": {
                        "startDate": {"type": "string"},
                        "howLongLived": {
                          "type": "object",
                          "x-default-expression": "calculateDuration(startDate, now())"
                        }
                      }
                    }
                  },
                  "properties": {
                    "residenceAddress": {
                      "$ref": "#/definitions/ResidenceAddressDetail"
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> residence = new LinkedHashMap<>();
        residence.put("startDate", "01-2020");
        // Pre-existing value should NOT be overwritten
        residence.put("howLongLived", Map.of("years", 99, "months", 0));
        extractedData.put("residenceAddress", residence);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultResidence = (Map<String, Object>) result.get("residenceAddress");

        // Should keep original value, not recalculate
        @SuppressWarnings("unchecked")
        Map<String, Object> howLongLived = (Map<String, Object>) resultResidence.get("howLongLived");
        assertEquals(99, howLongLived.get("years"), "Existing value should be preserved");
    }

    @Test
    void testHandlesMissingStartDate() throws Exception {
        String schemaJson = """
                {
                  "definitions": {
                    "ResidenceAddressDetail": {
                      "type": "object",
                      "properties": {
                        "startDate": {"type": "string"},
                        "howLongLived": {
                          "type": "object",
                          "x-default-expression": "calculateDuration(startDate, now())"
                        }
                      }
                    }
                  },
                  "properties": {
                    "residenceAddress": {
                      "$ref": "#/definitions/ResidenceAddressDetail"
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> residence = new LinkedHashMap<>();
        // startDate is missing
        residence.put("addressLine1", "123 Test Street");
        extractedData.put("residenceAddress", residence);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultResidence = (Map<String, Object>) result.get("residenceAddress");
        assertNull(resultResidence.get("howLongLived"), "howLongLived should be null when startDate is missing");
    }

    @Test
    void testMatchesDefinitionByNamingConvention() throws Exception {
        // Tests that "residenceAddress" field matches "ResidenceAddressDetail" definition
        String schemaJson = """
                {
                  "definitions": {
                    "ResidenceAddressDetail": {
                      "type": "object",
                      "properties": {
                        "startDate": {"type": "string"},
                        "duration": {
                          "type": "object",
                          "x-default-expression": "calculateDuration(startDate, now())"
                        }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> residence = new LinkedHashMap<>();
        residence.put("startDate", "06/2020");
        extractedData.put("residenceAddress", residence);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultResidence = (Map<String, Object>) result.get("residenceAddress");
        assertNotNull(resultResidence.get("duration"), "duration should be computed via naming convention match");
        assertTrue(resultResidence.get("duration") instanceof Map, "duration should be a Map");
    }

    @Test
    void testCalculateDurationReturnsYearsAndMonths() throws Exception {
        // Test the original calculateDuration expression that returns {years, months}
        String schemaJson = """
                {
                  "definitions": {
                    "DurationTest": {
                      "type": "object",
                      "properties": {
                        "startDate": {"type": "string"},
                        "duration": {
                          "x-default-expression": "calculateDuration(startDate, now())"
                        }
                      }
                    }
                  },
                  "properties": {
                    "test": {
                      "$ref": "#/definitions/DurationTest"
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> test = new LinkedHashMap<>();
        test.put("startDate", "06/2020");
        extractedData.put("test", test);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultTest = (Map<String, Object>) result.get("test");
        Object duration = resultTest.get("duration");
        assertNotNull(duration, "duration should be computed");
        assertTrue(duration instanceof Map, "duration should be a Map with years and months");

        @SuppressWarnings("unchecked")
        Map<String, Object> durationMap = (Map<String, Object>) duration;
        assertTrue(durationMap.containsKey("years"), "duration should have years");
        assertTrue(durationMap.containsKey("months"), "duration should have months");
    }

    @Test
    void testLenExpressionForSimpleArray() throws Exception {
        String schemaJson = """
                {
                  "definitions": {
                    "UKTravelHistory": {
                      "type": "object",
                      "properties": {
                        "visits": {
                          "type": "array"
                        },
                        "numberOfVisits": {
                          "type": "integer",
                          "x-default-expression": "len(visits)",
                          "readOnly": true
                        }
                      }
                    }
                  },
                  "properties": {
                    "ukTravelHistory": {
                      "$ref": "#/definitions/UKTravelHistory"
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> ukHistory = new LinkedHashMap<>();
        // Create a visits array with 3 items
        ukHistory.put("visits",
                java.util.List.of(Map.of("entryDate", "01-01-2020", "leaveDate", "15-01-2020"),
                        Map.of("entryDate", "01-06-2021", "leaveDate", "15-06-2021"),
                        Map.of("entryDate", "01-12-2022", "leaveDate", "15-12-2022")));
        extractedData.put("ukTravelHistory", ukHistory);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultHistory = (Map<String, Object>) result.get("ukTravelHistory");
        assertEquals(3, resultHistory.get("numberOfVisits"), "numberOfVisits should equal visits array length");
    }

    @Test
    void testMapVisitCountExpression() throws Exception {
        String schemaJson = """
                {
                  "definitions": {
                    "WorldTravelHistory": {
                      "type": "object",
                      "properties": {
                        "visits": {
                          "type": "array"
                        },
                        "numberOfVisits": {
                          "type": "string",
                          "x-default-expression": "mapVisitCount(len(visits))",
                          "readOnly": true
                        }
                      }
                    }
                  },
                  "properties": {
                    "worldTravelHistory": {
                      "$ref": "#/definitions/WorldTravelHistory"
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> worldHistory = new LinkedHashMap<>();

        // Test with 3 visits - should map to "2 to 5 times"
        worldHistory.put("visits", java.util.List.of(Map.of("country", "France"), Map.of("country", "Germany"),
                Map.of("country", "Spain")));
        extractedData.put("worldTravelHistory", worldHistory);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultHistory = (Map<String, Object>) result.get("worldTravelHistory");
        assertEquals("2 to 5 times", resultHistory.get("numberOfVisits"), "3 visits should map to '2 to 5 times'");
    }

    @Test
    void testMapVisitCountBoundaries() throws Exception {
        // Test all boundary cases for mapVisitCount
        String schemaJson = """
                {
                  "properties": {
                    "test": {
                      "type": "object",
                      "properties": {
                        "visits": {"type": "array"},
                        "count": {
                          "type": "string",
                          "x-default-expression": "mapVisitCount(len(visits))"
                        }
                      }
                    }
                  }
                }
                """;

        JsonNode schemaNode = objectMapper.readTree(schemaJson);

        // Test Zero
        Map<String, Object> data0 = new LinkedHashMap<>();
        Map<String, Object> test0 = new LinkedHashMap<>();
        test0.put("visits", java.util.List.of());
        data0.put("test", test0);
        Map<String, Object> result0 = SchemaExpressionEvaluator.applyExpressions(data0, schemaNode);
        assertEquals("Zero", ((Map<?, ?>) result0.get("test")).get("count"));

        // Test Once
        Map<String, Object> data1 = new LinkedHashMap<>();
        Map<String, Object> test1 = new LinkedHashMap<>();
        test1.put("visits", java.util.List.of("a"));
        data1.put("test", test1);
        Map<String, Object> result1 = SchemaExpressionEvaluator.applyExpressions(data1, schemaNode);
        assertEquals("Once", ((Map<?, ?>) result1.get("test")).get("count"));

        // Test 2 to 5 times (lower bound)
        Map<String, Object> data2 = new LinkedHashMap<>();
        Map<String, Object> test2 = new LinkedHashMap<>();
        test2.put("visits", java.util.List.of("a", "b"));
        data2.put("test", test2);
        Map<String, Object> result2 = SchemaExpressionEvaluator.applyExpressions(data2, schemaNode);
        assertEquals("2 to 5 times", ((Map<?, ?>) result2.get("test")).get("count"));

        // Test 2 to 5 times (upper bound)
        Map<String, Object> data5 = new LinkedHashMap<>();
        Map<String, Object> test5 = new LinkedHashMap<>();
        test5.put("visits", java.util.List.of("a", "b", "c", "d", "e"));
        data5.put("test", test5);
        Map<String, Object> result5 = SchemaExpressionEvaluator.applyExpressions(data5, schemaNode);
        assertEquals("2 to 5 times", ((Map<?, ?>) result5.get("test")).get("count"));

        // Test 6 or more times
        Map<String, Object> data6 = new LinkedHashMap<>();
        Map<String, Object> test6 = new LinkedHashMap<>();
        test6.put("visits", java.util.List.of("a", "b", "c", "d", "e", "f"));
        data6.put("test", test6);
        Map<String, Object> result6 = SchemaExpressionEvaluator.applyExpressions(data6, schemaNode);
        assertEquals("6 or more times", ((Map<?, ?>) result6.get("test")).get("count"));
    }

    @Test
    void testArithmeticExpressionWithNestedPaths() throws Exception {
        String schemaJson = """
                {
                  "definitions": {
                    "SpecialCountryTravelHistory": {
                      "type": "object",
                      "properties": {
                        "australia": {
                          "type": "object",
                          "properties": {
                            "visits": {"type": "array"}
                          }
                        },
                        "canada": {
                          "type": "object",
                          "properties": {
                            "visits": {"type": "array"}
                          }
                        },
                        "usa": {
                          "type": "object",
                          "properties": {
                            "visits": {"type": "array"}
                          }
                        },
                        "numberOfVisits": {
                          "type": "string",
                          "x-default-expression": "mapVisitCount(len(australia.visits) + len(canada.visits) + len(usa.visits))",
                          "readOnly": true
                        }
                      }
                    }
                  },
                  "properties": {
                    "specialCountryTravel": {
                      "$ref": "#/definitions/SpecialCountryTravelHistory"
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> specialTravel = new LinkedHashMap<>();

        // Australia: 2 visits, Canada: 1 visit, USA: 0 visits = 3 total
        specialTravel.put("australia",
                Map.of("visits", java.util.List.of(Map.of("date", "01-2020"), Map.of("date", "06-2021"))));
        specialTravel.put("canada", Map.of("visits", java.util.List.of(Map.of("date", "12-2022"))));
        specialTravel.put("usa", Map.of("visits", java.util.List.of()));

        extractedData.put("specialCountryTravel", specialTravel);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultTravel = (Map<String, Object>) result.get("specialCountryTravel");
        assertEquals("2 to 5 times", resultTravel.get("numberOfVisits"),
                "Total of 3 visits (2+1+0) should map to '2 to 5 times'");
    }

    @Test
    void testLenWithEmptyArray() throws Exception {
        String schemaJson = """
                {
                  "properties": {
                    "test": {
                      "type": "object",
                      "properties": {
                        "visits": {"type": "array"},
                        "count": {
                          "type": "integer",
                          "x-default-expression": "len(visits)"
                        }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> test = new LinkedHashMap<>();
        test.put("visits", java.util.List.of());
        extractedData.put("test", test);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultTest = (Map<String, Object>) result.get("test");
        assertEquals(0, resultTest.get("count"), "Empty array should have length 0");
    }

    @Test
    void testLenWithMissingField() throws Exception {
        String schemaJson = """
                {
                  "properties": {
                    "test": {
                      "type": "object",
                      "properties": {
                        "count": {
                          "type": "integer",
                          "x-default-expression": "len(visits)"
                        }
                      }
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> test = new LinkedHashMap<>();
        // visits field is missing
        extractedData.put("test", test);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultTest = (Map<String, Object>) result.get("test");
        assertEquals(0, resultTest.get("count"), "Missing field should return 0");
    }

    @Test
    void testExistsExpressionWithNonEmptyMap() throws Exception {
        // Test exists() expression for income and savings scenario
        String schemaJson = """
                {
                  "definitions": {
                    "IncomeAndSavings": {
                      "type": "object",
                      "properties": {
                        "hasOtherIncome": {
                          "type": "boolean",
                          "x-computed": "exists(additionalIncome)"
                        },
                        "hasSavings": {
                          "type": "boolean",
                          "x-computed": "exists(savings)"
                        },
                        "additionalIncome": {
                          "type": "object"
                        },
                        "savings": {
                          "type": "object"
                        }
                      }
                    }
                  },
                  "properties": {
                    "incomeAndSavings": {
                      "$ref": "#/definitions/IncomeAndSavings"
                    }
                  }
                }
                """;

        // Test case: only additionalIncome provided, no savings
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> incomeAndSavings = new LinkedHashMap<>();
        incomeAndSavings.put("additionalIncome", Map.of("incomeTypes", java.util.List.of("Pension"), "totalAmount",
                Map.of("amount", 1000, "currency", "GBP")));
        // savings is not provided
        extractedData.put("incomeAndSavings", incomeAndSavings);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultIncome = (Map<String, Object>) result.get("incomeAndSavings");
        assertEquals(true, resultIncome.get("hasOtherIncome"),
                "hasOtherIncome should be true when additionalIncome is provided");
        assertEquals(false, resultIncome.get("hasSavings"), "hasSavings should be false when savings is not provided");
    }

    @Test
    void testExistsExpressionWithOnlySavings() throws Exception {
        String schemaJson = """
                {
                  "definitions": {
                    "IncomeAndSavings": {
                      "type": "object",
                      "properties": {
                        "hasOtherIncome": {
                          "type": "boolean",
                          "x-computed": "exists(additionalIncome)"
                        },
                        "hasSavings": {
                          "type": "boolean",
                          "x-computed": "exists(savings)"
                        },
                        "additionalIncome": {"type": "object"},
                        "savings": {"type": "object"}
                      }
                    }
                  },
                  "properties": {
                    "incomeAndSavings": {
                      "$ref": "#/definitions/IncomeAndSavings"
                    }
                  }
                }
                """;

        // Test case: only savings provided, no additionalIncome
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> incomeAndSavings = new LinkedHashMap<>();
        incomeAndSavings.put("savings", Map.of("amount", Map.of("amount", 5000, "currency", "GBP")));
        // additionalIncome is not provided
        extractedData.put("incomeAndSavings", incomeAndSavings);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultIncome = (Map<String, Object>) result.get("incomeAndSavings");
        assertEquals(false, resultIncome.get("hasOtherIncome"),
                "hasOtherIncome should be false when additionalIncome is not provided");
        assertEquals(true, resultIncome.get("hasSavings"), "hasSavings should be true when savings is provided");
    }

    @Test
    void testExistsExpressionWithEmptyMap() throws Exception {
        String schemaJson = """
                {
                  "properties": {
                    "test": {
                      "type": "object",
                      "properties": {
                        "hasData": {
                          "type": "boolean",
                          "x-computed": "exists(data)"
                        },
                        "data": {"type": "object"}
                      }
                    }
                  }
                }
                """;

        // Test case: data is an empty map
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> test = new LinkedHashMap<>();
        test.put("data", Map.of()); // Empty map
        extractedData.put("test", test);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultTest = (Map<String, Object>) result.get("test");
        assertEquals(false, resultTest.get("hasData"), "hasData should be false when data is an empty map");
    }

    @Test
    void testExistsExpressionWithNullValues() throws Exception {
        String schemaJson = """
                {
                  "properties": {
                    "test": {
                      "type": "object",
                      "properties": {
                        "hasData": {
                          "type": "boolean",
                          "x-computed": "exists(data)"
                        },
                        "data": {"type": "object"}
                      }
                    }
                  }
                }
                """;

        // Test case: data is a map with only null/empty values
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> test = new LinkedHashMap<>();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("field1", null);
        data.put("field2", "");
        data.put("field3", "   "); // whitespace only
        test.put("data", data);
        extractedData.put("test", test);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultTest = (Map<String, Object>) result.get("test");
        assertEquals(false, resultTest.get("hasData"), "hasData should be false when data has only null/empty values");
    }

    @Test
    void testXComputedExistsExpressionOverwritesIncorrectValue() throws Exception {
        // x-computed fields are ALWAYS recalculated because they are derived values
        // If data exists but hasData was incorrectly set to false, it should be corrected
        String schemaJson = """
                {
                  "properties": {
                    "test": {
                      "type": "object",
                      "properties": {
                        "hasData": {
                          "type": "boolean",
                          "x-computed": "exists(data)"
                        },
                        "data": {"type": "object"}
                      }
                    }
                  }
                }
                """;

        // Test case: hasData was incorrectly set to false, but data exists
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> test = new LinkedHashMap<>();
        test.put("data", Map.of("amount", 100)); // Data exists
        test.put("hasData", false); // INCORRECT value - data exists so should be true
        extractedData.put("test", test);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultTest = (Map<String, Object>) result.get("test");
        // x-computed should CORRECT the value based on actual data
        assertEquals(true, resultTest.get("hasData"),
                "x-computed hasData should be recalculated to true because data exists");
    }

    @Test
    void testExistsExpressionWithNestedPath() throws Exception {
        String schemaJson = """
                {
                  "properties": {
                    "test": {
                      "type": "object",
                      "properties": {
                        "hasFinancialSupport": {
                          "type": "boolean",
                          "x-computed": "exists(tripCost.financialSupporters)"
                        },
                        "tripCost": {
                          "type": "object",
                          "properties": {
                            "financialSupporters": {"type": "array"}
                          }
                        }
                      }
                    }
                  }
                }
                """;

        // Test case: nested path with array
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> test = new LinkedHashMap<>();
        test.put("tripCost", Map.of("totalCost", Map.of("amount", 2000), "financialSupporters",
                java.util.List.of(Map.of("name", "John", "contributionAmount", 500))));
        extractedData.put("test", test);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultTest = (Map<String, Object>) result.get("test");
        assertEquals(true, resultTest.get("hasFinancialSupport"),
                "hasFinancialSupport should be true when financialSupporters array is non-empty");
    }

    @Test
    void testExistsExpressionWithEmptyArray() throws Exception {
        String schemaJson = """
                {
                  "properties": {
                    "test": {
                      "type": "object",
                      "properties": {
                        "hasItems": {
                          "type": "boolean",
                          "x-computed": "exists(items)"
                        },
                        "items": {"type": "array"}
                      }
                    }
                  }
                }
                """;

        // Test case: empty array
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> test = new LinkedHashMap<>();
        test.put("items", java.util.List.of());
        extractedData.put("test", test);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultTest = (Map<String, Object>) result.get("test");
        assertEquals(false, resultTest.get("hasItems"), "hasItems should be false when items array is empty");
    }

    @Test
    void testXComputedFieldOverwritesExistingIncorrectValue() throws Exception {
        // This test verifies that x-computed fields are always recalculated,
        // even if they already have a value (which may be incorrect from LLM output)
        String schemaJson = """
                {
                  "definitions": {
                    "WorldTravelHistory": {
                      "type": "object",
                      "properties": {
                        "visits": {"type": "array"},
                        "numberOfVisits": {
                          "type": "string",
                          "x-computed": "mapVisitCount(len(visits))",
                          "readOnly": true
                        }
                      }
                    }
                  },
                  "properties": {
                    "worldTravelHistory": {
                      "$ref": "#/definitions/WorldTravelHistory"
                    }
                  }
                }
                """;

        // Simulate LLM output with incorrect numberOfVisits value
        // visits has 3 items but numberOfVisits says "6 or more times"
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> worldHistory = new LinkedHashMap<>();
        worldHistory.put("visits", java.util.List.of(Map.of("country", "Turkey"), Map.of("country", "Nigeria"),
                Map.of("country", "India")));
        // INCORRECT value from LLM - should be "2 to 5 times" for 3 visits
        worldHistory.put("numberOfVisits", "6 or more times");
        extractedData.put("worldTravelHistory", worldHistory);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultHistory = (Map<String, Object>) result.get("worldTravelHistory");

        // x-computed should OVERWRITE the incorrect value
        assertEquals("2 to 5 times", resultHistory.get("numberOfVisits"),
                "x-computed field should overwrite incorrect LLM value: 3 visits = '2 to 5 times', not '6 or more times'");
    }

    @Test
    void testXDefaultExpressionDoesNotOverwriteExistingValue() throws Exception {
        // This test verifies that x-default-expression fields do NOT overwrite existing
        // values
        // (this is the existing behavior we want to preserve for default values)
        String schemaJson = """
                {
                  "definitions": {
                    "TestObject": {
                      "type": "object",
                      "properties": {
                        "startDate": {"type": "string"},
                        "howLongLived": {
                          "type": "object",
                          "x-default-expression": "calculateDuration(startDate, now())"
                        }
                      }
                    }
                  },
                  "properties": {
                    "test": {
                      "$ref": "#/definitions/TestObject"
                    }
                  }
                }
                """;

        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> test = new LinkedHashMap<>();
        test.put("startDate", "01-2020");
        // Pre-existing value should NOT be overwritten by x-default-expression
        test.put("howLongLived", Map.of("years", 99, "months", 0));
        extractedData.put("test", test);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultTest = (Map<String, Object>) result.get("test");

        // x-default-expression should NOT overwrite
        @SuppressWarnings("unchecked")
        Map<String, Object> howLongLived = (Map<String, Object>) resultTest.get("howLongLived");
        assertEquals(99, howLongLived.get("years"), "x-default-expression should preserve existing value");
    }

    @Test
    void testWorldTravelHistoryDoesNotCountOtherVisitsArrays() throws Exception {
        // This test verifies that WorldTravelHistory.numberOfVisits only counts
        // visits within WorldTravelHistory, not visits from other objects like
        // UKTravelHistory or SpecialCountryTravelHistory
        String schemaJson = """
                {
                  "definitions": {
                    "UKTravelHistory": {
                      "type": "object",
                      "properties": {
                        "visits": {"type": "array"},
                        "numberOfVisits": {
                          "type": "integer",
                          "x-computed": "len(visits)"
                        }
                      }
                    },
                    "WorldTravelHistory": {
                      "type": "object",
                      "properties": {
                        "visits": {"type": "array"},
                        "numberOfVisits": {
                          "type": "string",
                          "x-computed": "mapVisitCount(len(visits))"
                        }
                      }
                    },
                    "SpecialCountryTravelHistory": {
                      "type": "object",
                      "properties": {
                        "australia": {
                          "type": "object",
                          "properties": {
                            "visits": {"type": "array"}
                          }
                        },
                        "canada": {
                          "type": "object",
                          "properties": {
                            "visits": {"type": "array"}
                          }
                        },
                        "numberOfVisits": {
                          "type": "string",
                          "x-computed": "mapVisitCount(len(australia.visits) + len(canada.visits))"
                        }
                      }
                    }
                  },
                  "properties": {
                    "ukTravelHistory": {
                      "$ref": "#/definitions/UKTravelHistory"
                    },
                    "worldTravelHistory": {
                      "$ref": "#/definitions/WorldTravelHistory"
                    },
                    "specialCountryTravelHistory": {
                      "$ref": "#/definitions/SpecialCountryTravelHistory"
                    }
                  }
                }
                """;

        // Create data with multiple travel history objects, each with different visit
        // counts
        Map<String, Object> extractedData = new LinkedHashMap<>();

        // UK Travel History: 5 visits
        Map<String, Object> ukHistory = new LinkedHashMap<>();
        ukHistory.put("visits", java.util.List.of(Map.of("date", "01-2020"), Map.of("date", "06-2020"),
                Map.of("date", "01-2021"), Map.of("date", "06-2021"), Map.of("date", "01-2022")));
        extractedData.put("ukTravelHistory", ukHistory);

        // World Travel History: only 1 visit
        Map<String, Object> worldHistory = new LinkedHashMap<>();
        worldHistory.put("visits", java.util.List.of(Map.of("country", "Thailand")));
        extractedData.put("worldTravelHistory", worldHistory);

        // Special Country Travel History: australia 3 visits, canada 2 visits
        Map<String, Object> specialHistory = new LinkedHashMap<>();
        specialHistory.put("australia", Map.of("visits",
                java.util.List.of(Map.of("date", "01-2020"), Map.of("date", "06-2020"), Map.of("date", "01-2021"))));
        specialHistory.put("canada",
                Map.of("visits", java.util.List.of(Map.of("date", "06-2021"), Map.of("date", "01-2022"))));
        extractedData.put("specialCountryTravelHistory", specialHistory);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        // Verify each travel history counts only its own visits
        @SuppressWarnings("unchecked")
        Map<String, Object> resultUK = (Map<String, Object>) result.get("ukTravelHistory");
        assertEquals(5, resultUK.get("numberOfVisits"), "UK Travel should count 5 visits (only its own visits array)");

        @SuppressWarnings("unchecked")
        Map<String, Object> resultWorld = (Map<String, Object>) result.get("worldTravelHistory");
        assertEquals("Once", resultWorld.get("numberOfVisits"),
                "World Travel should count only 1 visit, mapping to 'Once' - not other visits arrays!");

        @SuppressWarnings("unchecked")
        Map<String, Object> resultSpecial = (Map<String, Object>) result.get("specialCountryTravelHistory");
        assertEquals("2 to 5 times", resultSpecial.get("numberOfVisits"),
                "Special Country Travel should count 5 visits (3+2), mapping to '2 to 5 times'");
    }

    @Test
    void testCalculateDurationBetweenTwoDates() throws Exception {
        // Schema for travel history with duration calculated from entry/leave dates
        String schemaJson = """
                {
                  "definitions": {
                    "TravelRecord": {
                      "type": "object",
                      "properties": {
                        "entryDate": {"type": "string"},
                        "leaveDate": {"type": "string"},
                        "duration": {
                          "type": "object",
                          "x-computed": "calculateDuration(entryDate, leaveDate)"
                        }
                      }
                    }
                  },
                  "properties": {
                    "travelRecord": {
                      "$ref": "#/definitions/TravelRecord"
                    }
                  }
                }
                """;

        // Test case 1: 7 days trip
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> travelRecord = new LinkedHashMap<>();
        travelRecord.put("entryDate", "15-01-2024");
        travelRecord.put("leaveDate", "21-01-2024"); // 7 days inclusive
        extractedData.put("travelRecord", travelRecord);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultRecord = (Map<String, Object>) result.get("travelRecord");
        assertNotNull(resultRecord, "travelRecord should exist");

        @SuppressWarnings("unchecked")
        Map<String, Object> duration = (Map<String, Object>) resultRecord.get("duration");
        assertNotNull(duration, "duration should be computed");
        assertEquals("Days", duration.get("unit"), "Short trips should use Days unit");
        assertEquals(7, duration.get("value"), "Duration should be 7 days (15th to 21st inclusive)");
    }

    @Test
    void testCalculateDurationForLongerTrips() throws Exception {
        String schemaJson = """
                {
                  "definitions": {
                    "TravelRecord": {
                      "type": "object",
                      "properties": {
                        "entryDate": {"type": "string"},
                        "leaveDate": {"type": "string"},
                        "duration": {
                          "type": "object",
                          "x-computed": "calculateDuration(entryDate, leaveDate)"
                        }
                      }
                    }
                  },
                  "properties": {
                    "travelRecord": {
                      "$ref": "#/definitions/TravelRecord"
                    }
                  }
                }
                """;

        // Test case: ~45 days trip (should use Weeks)
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> travelRecord = new LinkedHashMap<>();
        travelRecord.put("entryDate", "01-01-2024");
        travelRecord.put("leaveDate", "14-02-2024"); // 45 days
        extractedData.put("travelRecord", travelRecord);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultRecord = (Map<String, Object>) result.get("travelRecord");
        @SuppressWarnings("unchecked")
        Map<String, Object> duration = (Map<String, Object>) resultRecord.get("duration");

        assertNotNull(duration, "duration should be computed");
        assertEquals("Weeks", duration.get("unit"), "Medium trips (32-90 days) should use Weeks unit");
        assertTrue((Integer) duration.get("value") >= 6 && (Integer) duration.get("value") <= 7,
                "45 days should round to approximately 6-7 weeks");
    }

    @Test
    void testCalculateDurationForArrayElements() throws Exception {
        // This test verifies that x-computed expressions work for elements inside arrays
        // This is the scenario for visits arrays in travel history schemas
        String schemaJson = """
                {
                  "definitions": {
                    "VisitDuration": {
                      "type": "object",
                      "properties": {
                        "unit": {"type": "string"},
                        "value": {"type": "integer"}
                      }
                    },
                    "TravelRecord": {
                      "type": "object",
                      "properties": {
                        "entryDate": {"type": "string"},
                        "leaveDate": {"type": "string"},
                        "duration": {
                          "allOf": [
                            {"$ref": "#/definitions/VisitDuration"},
                            {"x-computed": "calculateDuration(entryDate, leaveDate)"}
                          ]
                        }
                      }
                    },
                    "TravelHistory": {
                      "type": "object",
                      "properties": {
                        "visits": {
                          "type": "array",
                          "items": {
                            "$ref": "#/definitions/TravelRecord"
                          }
                        }
                      }
                    }
                  },
                  "properties": {
                    "travelHistory": {
                      "$ref": "#/definitions/TravelHistory"
                    }
                  }
                }
                """;

        // Create test data with multiple visits in array
        Map<String, Object> extractedData = new LinkedHashMap<>();
        Map<String, Object> travelHistory = new LinkedHashMap<>();

        // Create visits array with 3 records
        java.util.List<Map<String, Object>> visits = new java.util.ArrayList<>();

        // Visit 1: 7 days trip
        Map<String, Object> visit1 = new LinkedHashMap<>();
        visit1.put("entryDate", "01-01-2024");
        visit1.put("leaveDate", "07-01-2024");
        // duration should be computed
        visits.add(visit1);

        // Visit 2: 14 days trip
        Map<String, Object> visit2 = new LinkedHashMap<>();
        visit2.put("entryDate", "15-06-2024");
        visit2.put("leaveDate", "28-06-2024");
        // duration should be computed
        visits.add(visit2);

        // Visit 3: 45 days trip (should use Weeks)
        Map<String, Object> visit3 = new LinkedHashMap<>();
        visit3.put("entryDate", "01-09-2024");
        visit3.put("leaveDate", "15-10-2024");
        // duration should be computed
        visits.add(visit3);

        travelHistory.put("visits", visits);
        extractedData.put("travelHistory", travelHistory);

        JsonNode schemaNode = objectMapper.readTree(schemaJson);
        Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(extractedData, schemaNode);

        // Verify all visit durations were computed
        @SuppressWarnings("unchecked")
        Map<String, Object> resultHistory = (Map<String, Object>) result.get("travelHistory");
        assertNotNull(resultHistory, "travelHistory should exist");

        @SuppressWarnings("unchecked")
        java.util.List<Map<String, Object>> resultVisits = (java.util.List<Map<String, Object>>) resultHistory
            .get("visits");
        assertEquals(3, resultVisits.size(), "Should have 3 visits");

        // Check visit 1 duration (7 days)
        @SuppressWarnings("unchecked")
        Map<String, Object> duration1 = (Map<String, Object>) resultVisits.get(0).get("duration");
        assertNotNull(duration1, "Visit 1 duration should be computed");
        assertEquals("Days", duration1.get("unit"), "Visit 1 should use Days unit");
        assertEquals(7, duration1.get("value"), "Visit 1 should be 7 days");

        // Check visit 2 duration (14 days)
        @SuppressWarnings("unchecked")
        Map<String, Object> duration2 = (Map<String, Object>) resultVisits.get(1).get("duration");
        assertNotNull(duration2, "Visit 2 duration should be computed");
        assertEquals("Days", duration2.get("unit"), "Visit 2 should use Days unit");
        assertEquals(14, duration2.get("value"), "Visit 2 should be 14 days");

        // Check visit 3 duration (45 days = ~6-7 weeks)
        @SuppressWarnings("unchecked")
        Map<String, Object> duration3 = (Map<String, Object>) resultVisits.get(2).get("duration");
        assertNotNull(duration3, "Visit 3 duration should be computed");
        assertEquals("Weeks", duration3.get("unit"), "Visit 3 should use Weeks unit (>31 days)");
        assertTrue((Integer) duration3.get("value") >= 6 && (Integer) duration3.get("value") <= 7,
                "Visit 3 should be approximately 6-7 weeks");
    }

}
