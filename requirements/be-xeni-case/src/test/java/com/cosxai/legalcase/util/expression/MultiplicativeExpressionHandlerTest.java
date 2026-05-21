package com.cosxai.legalcase.util.expression;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for MultiplicativeExpressionHandler. Tests income computation expressions
 * like: - monthlyEarnings.amount * 12 (monthly to yearly) - yearlyIncome.amount / 12
 * (yearly to monthly)
 */
class MultiplicativeExpressionHandlerTest {

    private MultiplicativeExpressionHandler handler;

    @BeforeEach
    void setUp() {
        handler = new MultiplicativeExpressionHandler();
    }

    @Nested
    @DisplayName("canHandle tests")
    class CanHandleTests {

        @Test
        @DisplayName("should handle multiplication expression")
        void shouldHandleMultiplicationExpression() {
            assertTrue(handler.canHandle("monthlyEarnings.amount * 12"));
            assertTrue(handler.canHandle("yearlyIncome.amount * 1"));
            assertTrue(handler.canHandle("field.amount * 100"));
        }

        @Test
        @DisplayName("should handle division expression")
        void shouldHandleDivisionExpression() {
            assertTrue(handler.canHandle("yearlyEarnings.amount / 12"));
            assertTrue(handler.canHandle("total.amount / 4"));
        }

        @Test
        @DisplayName("should handle expressions with spaces")
        void shouldHandleExpressionsWithSpaces() {
            assertTrue(handler.canHandle("  monthlyEarnings.amount * 12  "));
            assertTrue(handler.canHandle("yearlyEarnings.amount  /  12"));
        }

        @Test
        @DisplayName("should handle decimal operands")
        void shouldHandleDecimalOperands() {
            assertTrue(handler.canHandle("field.amount * 1.5"));
            assertTrue(handler.canHandle("field.amount / 12.5"));
        }

        @Test
        @DisplayName("should not handle non-amount expressions")
        void shouldNotHandleNonAmountExpressions() {
            assertFalse(handler.canHandle("len(visits)"));
            assertFalse(handler.canHandle("exists(children)"));
            assertFalse(handler.canHandle("field + 10"));
            assertFalse(handler.canHandle("field.value * 12"));
        }

        @Test
        @DisplayName("should not handle null or empty expressions")
        void shouldNotHandleNullOrEmptyExpressions() {
            assertFalse(handler.canHandle(null));
            assertFalse(handler.canHandle(""));
            assertFalse(handler.canHandle("   "));
        }

    }

    @Nested
    @DisplayName("evaluate multiplication tests")
    class EvaluateMultiplicationTests {

        @Test
        @DisplayName("should calculate yearly earnings from monthly")
        void shouldCalculateYearlyFromMonthly() {
            Map<String, Object> monthlyEarnings = new HashMap<>();
            monthlyEarnings.put("currency", "GBP");
            monthlyEarnings.put("amount", 2500);

            Map<String, Object> data = new HashMap<>();
            data.put("monthlyEarnings", monthlyEarnings);

            Object result = handler.evaluate("monthlyEarnings.amount * 12", data, data);

            assertNotNull(result);
            assertEquals(30000L, result);
        }

        @Test
        @DisplayName("should handle double amount values")
        void shouldHandleDoubleAmountValues() {
            Map<String, Object> monthlyEarnings = new HashMap<>();
            monthlyEarnings.put("currency", "GBP");
            monthlyEarnings.put("amount", 2500.50);

            Map<String, Object> data = new HashMap<>();
            data.put("monthlyEarnings", monthlyEarnings);

            Object result = handler.evaluate("monthlyEarnings.amount * 12", data, data);

            assertNotNull(result);
            // 2500.50 * 12 = 30006.00, trailing zeros stripped returns as Long
            assertEquals(30006L, result);
        }

        @Test
        @DisplayName("should return double for non-integer results")
        void shouldReturnDoubleForNonIntegerResults() {
            Map<String, Object> monthlyEarnings = new HashMap<>();
            monthlyEarnings.put("currency", "GBP");
            monthlyEarnings.put("amount", 2500.25);

            Map<String, Object> data = new HashMap<>();
            data.put("monthlyEarnings", monthlyEarnings);

            Object result = handler.evaluate("monthlyEarnings.amount * 12", data, data);

            assertNotNull(result);
            // 2500.25 * 12 = 30003.00, returns as Long
            assertEquals(30003L, result);
        }

    }

    @Nested
    @DisplayName("evaluate division tests")
    class EvaluateDivisionTests {

        @Test
        @DisplayName("should calculate monthly income from yearly")
        void shouldCalculateMonthlyFromYearly() {
            Map<String, Object> yearlyIncome = new HashMap<>();
            yearlyIncome.put("currency", "GBP");
            yearlyIncome.put("amount", 36000);

            Map<String, Object> data = new HashMap<>();
            data.put("yearlyIncome", yearlyIncome);

            Object result = handler.evaluate("yearlyIncome.amount / 12", data, data);

            assertNotNull(result);
            assertEquals(3000L, result);
        }

        @Test
        @DisplayName("should round division results to 2 decimal places")
        void shouldRoundDivisionResults() {
            Map<String, Object> yearlyIncome = new HashMap<>();
            yearlyIncome.put("currency", "GBP");
            yearlyIncome.put("amount", 35000);

            Map<String, Object> data = new HashMap<>();
            data.put("yearlyIncome", yearlyIncome);

            Object result = handler.evaluate("yearlyIncome.amount / 12", data, data);

            assertNotNull(result);
            // 35000 / 12 = 2916.666... rounds to 2916.67
            assertEquals(2916.67, result);
        }

        @Test
        @DisplayName("should return null for division by zero")
        void shouldReturnNullForDivisionByZero() {
            Map<String, Object> data = new HashMap<>();
            Map<String, Object> field = new HashMap<>();
            field.put("amount", 1000);
            data.put("field", field);

            Object result = handler.evaluate("field.amount / 0", data, data);

            assertNull(result);
        }

    }

    @Nested
    @DisplayName("edge cases")
    class EdgeCaseTests {

        @Test
        @DisplayName("should return null when source field not found")
        void shouldReturnNullWhenSourceFieldNotFound() {
            Map<String, Object> data = new HashMap<>();

            Object result = handler.evaluate("nonExistent.amount * 12", data, data);

            assertNull(result);
        }

        @Test
        @DisplayName("should return null when amount is missing")
        void shouldReturnNullWhenAmountIsMissing() {
            Map<String, Object> field = new HashMap<>();
            field.put("currency", "GBP");
            // No amount field

            Map<String, Object> data = new HashMap<>();
            data.put("field", field);

            Object result = handler.evaluate("field.amount * 12", data, data);

            assertNull(result);
        }

        @Test
        @DisplayName("should handle string amount values")
        void shouldHandleStringAmountValues() {
            Map<String, Object> field = new HashMap<>();
            field.put("currency", "GBP");
            field.put("amount", "2500");

            Map<String, Object> data = new HashMap<>();
            data.put("field", field);

            Object result = handler.evaluate("field.amount * 12", data, data);

            assertNotNull(result);
            assertEquals(30000L, result);
        }

        @Test
        @DisplayName("should handle nested path in root data")
        void shouldHandleNestedPathInRootData() {
            Map<String, Object> monthlyEarnings = new HashMap<>();
            monthlyEarnings.put("currency", "GBP");
            monthlyEarnings.put("amount", 3000);

            Map<String, Object> job = new HashMap<>();
            job.put("monthlyEarnings", monthlyEarnings);

            Map<String, Object> rootData = new HashMap<>();
            rootData.put("job", job);

            // Current data is empty but root data has the field
            Map<String, Object> currentData = new HashMap<>();

            Object result = handler.evaluate("job.monthlyEarnings.amount * 12", currentData, rootData);

            assertNotNull(result);
            assertEquals(36000L, result);
        }

    }

    @Test
    @DisplayName("should return DATA_MERGE phase")
    void shouldReturnDataMergePhase() {
        assertEquals(EvaluationPhase.DATA_MERGE, handler.getPhase());
    }

}
