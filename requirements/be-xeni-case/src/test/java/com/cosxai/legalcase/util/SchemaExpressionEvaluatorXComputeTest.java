package com.cosxai.legalcase.util;

import com.cosxai.legalcase.util.expression.EvaluationPhase;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for x-compute support in SchemaExpressionEvaluator. Tests the income
 * calculation feature with ocr-first priority.
 */
class SchemaExpressionEvaluatorXComputeTest {

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Nested
    @DisplayName("x-compute with ocr-first priority")
    class XComputeOcrFirstTests {

        @Test
        @DisplayName("should compute yearlyEarnings from monthlyEarnings when yearly is missing")
        void shouldComputeYearlyFromMonthly() throws Exception {
            // Schema with x-compute
            String schemaJson = """
                    {
                        "type": "object",
                        "properties": {
                            "monthlyEarnings": {
                                "type": "object",
                                "properties": {
                                    "currency": { "type": "string" },
                                    "amount": { "type": "number" }
                                }
                            },
                            "yearlyEarnings": {
                                "allOf": [
                                    {
                                        "type": "object",
                                        "properties": {
                                            "currency": { "type": "string" },
                                            "amount": { "type": "number" }
                                        }
                                    },
                                    {
                                        "x-computed": {
                                            "from": "monthlyEarnings",
                                            "formula": "monthlyEarnings.amount * 12",
                                            "priority": "ocr-first"
                                        }
                                    }
                                ]
                            }
                        }
                    }
                    """;

            JsonNode schema = objectMapper.readTree(schemaJson);

            // Data with only monthlyEarnings (OCR extracted)
            Map<String, Object> data = new HashMap<>();
            Map<String, Object> monthlyEarnings = new LinkedHashMap<>();
            monthlyEarnings.put("currency", "GBP");
            monthlyEarnings.put("amount", 2500);
            data.put("monthlyEarnings", monthlyEarnings);

            // Apply expressions
            Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(data, schema,
                    EvaluationPhase.DATA_MERGE);

            // Verify yearlyEarnings was computed
            assertNotNull(result.get("yearlyEarnings"));
            @SuppressWarnings("unchecked")
            Map<String, Object> yearlyEarnings = (Map<String, Object>) result.get("yearlyEarnings");
            assertEquals("GBP", yearlyEarnings.get("currency"));
            assertEquals(30000L, yearlyEarnings.get("amount"));
        }

        @Test
        @DisplayName("should NOT overwrite OCR-extracted yearlyEarnings")
        void shouldNotOverwriteOcrExtractedYearly() throws Exception {
            // Schema with x-compute
            String schemaJson = """
                    {
                        "type": "object",
                        "properties": {
                            "monthlyEarnings": {
                                "type": "object",
                                "properties": {
                                    "currency": { "type": "string" },
                                    "amount": { "type": "number" }
                                }
                            },
                            "yearlyEarnings": {
                                "allOf": [
                                    {
                                        "type": "object",
                                        "properties": {
                                            "currency": { "type": "string" },
                                            "amount": { "type": "number" }
                                        }
                                    },
                                    {
                                        "x-computed": {
                                            "from": "monthlyEarnings",
                                            "formula": "monthlyEarnings.amount * 12",
                                            "priority": "ocr-first"
                                        }
                                    }
                                ]
                            }
                        }
                    }
                    """;

            JsonNode schema = objectMapper.readTree(schemaJson);

            // Data with BOTH values (both OCR extracted)
            Map<String, Object> data = new HashMap<>();
            Map<String, Object> monthlyEarnings = new LinkedHashMap<>();
            monthlyEarnings.put("currency", "GBP");
            monthlyEarnings.put("amount", 2500);
            data.put("monthlyEarnings", monthlyEarnings);

            Map<String, Object> yearlyEarnings = new LinkedHashMap<>();
            yearlyEarnings.put("currency", "GBP");
            yearlyEarnings.put("amount", 35000); // OCR extracted (different from computed
                                                 // 30000)
            data.put("yearlyEarnings", yearlyEarnings);

            // Apply expressions
            Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(data, schema,
                    EvaluationPhase.DATA_MERGE);

            // Verify yearlyEarnings was NOT overwritten
            @SuppressWarnings("unchecked")
            Map<String, Object> resultYearly = (Map<String, Object>) result.get("yearlyEarnings");
            assertEquals(35000, resultYearly.get("amount")); // Original OCR value
                                                             // preserved
        }

        @Test
        @DisplayName("should compute monthlyIncome from yearlyIncome when monthly is missing")
        void shouldComputeMonthlyFromYearly() throws Exception {
            // Schema with x-compute for reverse calculation
            String schemaJson = """
                    {
                        "type": "object",
                        "properties": {
                            "yearlyIncome": {
                                "type": "object",
                                "properties": {
                                    "currency": { "type": "string" },
                                    "amount": { "type": "number" }
                                }
                            },
                            "monthlyIncome": {
                                "allOf": [
                                    {
                                        "type": "object",
                                        "properties": {
                                            "currency": { "type": "string" },
                                            "amount": { "type": "number" }
                                        }
                                    },
                                    {
                                        "x-computed": {
                                            "from": "yearlyIncome",
                                            "formula": "yearlyIncome.amount / 12",
                                            "priority": "ocr-first"
                                        }
                                    }
                                ]
                            }
                        }
                    }
                    """;

            JsonNode schema = objectMapper.readTree(schemaJson);

            // Data with only yearlyIncome (OCR extracted)
            Map<String, Object> data = new HashMap<>();
            Map<String, Object> yearlyIncome = new LinkedHashMap<>();
            yearlyIncome.put("currency", "GBP");
            yearlyIncome.put("amount", 36000);
            data.put("yearlyIncome", yearlyIncome);

            // Apply expressions
            Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(data, schema,
                    EvaluationPhase.DATA_MERGE);

            // Verify monthlyIncome was computed
            assertNotNull(result.get("monthlyIncome"));
            @SuppressWarnings("unchecked")
            Map<String, Object> monthlyIncome = (Map<String, Object>) result.get("monthlyIncome");
            assertEquals("GBP", monthlyIncome.get("currency"));
            assertEquals(3000L, monthlyIncome.get("amount"));
        }

        @Test
        @DisplayName("should skip computation when source field is missing")
        void shouldSkipWhenSourceFieldMissing() throws Exception {
            String schemaJson = """
                    {
                        "type": "object",
                        "properties": {
                            "yearlyEarnings": {
                                "allOf": [
                                    {
                                        "type": "object",
                                        "properties": {
                                            "currency": { "type": "string" },
                                            "amount": { "type": "number" }
                                        }
                                    },
                                    {
                                        "x-computed": {
                                            "from": "monthlyEarnings",
                                            "formula": "monthlyEarnings.amount * 12",
                                            "priority": "ocr-first"
                                        }
                                    }
                                ]
                            }
                        }
                    }
                    """;

            JsonNode schema = objectMapper.readTree(schemaJson);

            // Data with NO monthlyEarnings
            Map<String, Object> data = new HashMap<>();

            // Apply expressions
            Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(data, schema,
                    EvaluationPhase.DATA_MERGE);

            // Verify yearlyEarnings was NOT computed (source field missing)
            assertNull(result.get("yearlyEarnings"));
        }

    }

    @Nested
    @DisplayName("x-compute with always priority")
    class XComputeAlwaysPriorityTests {

        @Test
        @DisplayName("should always compute when priority is 'always'")
        void shouldAlwaysComputeWhenPriorityIsAlways() throws Exception {
            String schemaJson = """
                    {
                        "type": "object",
                        "properties": {
                            "monthlyEarnings": {
                                "type": "object",
                                "properties": {
                                    "currency": { "type": "string" },
                                    "amount": { "type": "number" }
                                }
                            },
                            "yearlyEarnings": {
                                "allOf": [
                                    {
                                        "type": "object",
                                        "properties": {
                                            "currency": { "type": "string" },
                                            "amount": { "type": "number" }
                                        }
                                    },
                                    {
                                        "x-computed": {
                                            "from": "monthlyEarnings",
                                            "formula": "monthlyEarnings.amount * 12",
                                            "priority": "always"
                                        }
                                    }
                                ]
                            }
                        }
                    }
                    """;

            JsonNode schema = objectMapper.readTree(schemaJson);

            // Data with BOTH values
            Map<String, Object> data = new HashMap<>();
            Map<String, Object> monthlyEarnings = new LinkedHashMap<>();
            monthlyEarnings.put("currency", "GBP");
            monthlyEarnings.put("amount", 2500);
            data.put("monthlyEarnings", monthlyEarnings);

            Map<String, Object> yearlyEarnings = new LinkedHashMap<>();
            yearlyEarnings.put("currency", "GBP");
            yearlyEarnings.put("amount", 35000); // Will be overwritten
            data.put("yearlyEarnings", yearlyEarnings);

            // Apply expressions
            Map<String, Object> result = SchemaExpressionEvaluator.applyExpressions(data, schema,
                    EvaluationPhase.DATA_MERGE);

            // Verify yearlyEarnings WAS overwritten (priority=always)
            @SuppressWarnings("unchecked")
            Map<String, Object> resultYearly = (Map<String, Object>) result.get("yearlyEarnings");
            assertEquals(30000L, resultYearly.get("amount")); // Computed value
        }

    }

}
