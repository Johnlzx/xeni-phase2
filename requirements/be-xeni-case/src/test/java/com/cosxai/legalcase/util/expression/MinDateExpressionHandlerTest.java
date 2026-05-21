package com.cosxai.legalcase.util.expression;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MinDateExpressionHandlerTest {

    private MinDateExpressionHandler handler;

    @BeforeEach
    void setUp() {
        handler = new MinDateExpressionHandler();
    }

    @Test
    void canHandle_validExpression_returnsTrue() {
        assertTrue(handler.canHandle("minDate(trips, \"returnDate\")"));
        assertTrue(handler.canHandle("minDate(visits, \"entryDate\")"));
        assertTrue(handler.canHandle("minDate(array, 'dateField')"));
        assertTrue(handler.canHandle("MINDATE(trips, \"returnDate\")")); // case-insensitive
    }

    @Test
    void canHandle_invalidExpression_returnsFalse() {
        assertFalse(handler.canHandle("minDate(trips)"));
        assertFalse(handler.canHandle("len(trips)"));
        assertFalse(handler.canHandle(""));
        assertFalse(handler.canHandle(null));
    }

    @Test
    void evaluate_findsMinimumDate_returnsEarliestDate() {
        // Arrange
        Map<String, Object> trip1 = Map.of("returnDate", "15-06-2020", "country", "France");
        Map<String, Object> trip2 = Map.of("returnDate", "09-01-2020", "country", "Spain");
        Map<String, Object> trip3 = Map.of("returnDate", "22-12-2021", "country", "Italy");

        Map<String, Object> data = Map.of("trips", List.of(trip1, trip2, trip3));

        // Act
        Object result = handler.evaluate("minDate(trips, \"returnDate\")", data, data);

        // Assert
        assertEquals("09-01-2020", result);
    }

    @Test
    void evaluate_mixedDateFormats_normalizesToDDMMYYYY() {
        // Arrange
        Map<String, Object> trip1 = Map.of("returnDate", "15/06/2020"); // DD/MM/YYYY
        Map<String, Object> trip2 = Map.of("returnDate", "2020-01-09"); // YYYY-MM-DD
        Map<String, Object> trip3 = Map.of("returnDate", "22-12-2021"); // DD-MM-YYYY

        Map<String, Object> data = Map.of("trips", List.of(trip1, trip2, trip3));

        // Act
        Object result = handler.evaluate("minDate(trips, \"returnDate\")", data, data);

        // Assert
        assertEquals("09-01-2020", result);
    }

    @Test
    void evaluate_emptyArray_returnsNull() {
        // Arrange
        Map<String, Object> data = Map.of("trips", List.of());

        // Act
        Object result = handler.evaluate("minDate(trips, \"returnDate\")", data, data);

        // Assert
        assertNull(result);
    }

    @Test
    void evaluate_noValidDates_returnsNull() {
        // Arrange
        Map<String, Object> trip1 = Map.of("country", "France");
        Map<String, Object> trip2 = Map.of("returnDate", "invalid-date");

        Map<String, Object> data = Map.of("trips", List.of(trip1, trip2));

        // Act
        Object result = handler.evaluate("minDate(trips, \"returnDate\")", data, data);

        // Assert
        assertNull(result);
    }

    @Test
    void evaluate_fieldNotArray_returnsNull() {
        // Arrange
        Map<String, Object> data = Map.of("trips", "not-an-array");

        // Act
        Object result = handler.evaluate("minDate(trips, \"returnDate\")", data, data);

        // Assert
        assertNull(result);
    }

    @Test
    void evaluate_fieldDoesNotExist_returnsNull() {
        // Arrange
        Map<String, Object> data = Map.of();

        // Act
        Object result = handler.evaluate("minDate(trips, \"returnDate\")", data, data);

        // Assert
        assertNull(result);
    }

    @Test
    void getDescription_returnsDescription() {
        String description = handler.getDescription();
        assertNotNull(description);
        assertTrue(description.contains("earliest date"));
    }

}
