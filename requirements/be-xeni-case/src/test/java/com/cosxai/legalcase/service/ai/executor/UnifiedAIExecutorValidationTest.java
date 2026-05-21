package com.cosxai.legalcase.service.ai.executor;

import com.cosxai.legalcase.config.StructuredOutputsProperties;
import com.cosxai.legalcase.service.ai.exception.JsonValidationException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for UnifiedAIExecutor JSON validation logic. Tests the
 * validateStructuredOutput private method using reflection.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UnifiedAIExecutor Validation Tests")
class UnifiedAIExecutorValidationTest {

    @Mock
    private StructuredOutputsProperties structuredOutputsProps;

    private UnifiedAIExecutor executor;

    private ObjectMapper objectMapper;

    private Method validateMethod;

    @BeforeEach
    void setUp() throws Exception {
        objectMapper = new ObjectMapper();
        executor = new UnifiedAIExecutor(structuredOutputsProps, objectMapper);

        // Access private method for testing
        validateMethod = UnifiedAIExecutor.class.getDeclaredMethod("validateAndRepairStructuredOutput", String.class);
        validateMethod.setAccessible(true);
    }

    @Test
    @DisplayName("Should pass validation for valid JSON object")
    void shouldPassValidationForValidJsonObject() throws Exception {
        // Given
        String validJson = "{\"name\": \"John\", \"age\": 30}";

        // When & Then - Should not throw exception
        validateMethod.invoke(executor, validJson);
    }

    @Test
    @DisplayName("Should pass validation for valid JSON array")
    void shouldPassValidationForValidJsonArray() throws Exception {
        // Given
        String validJson = "[1, 2, 3, 4, 5]";

        // When & Then - Should not throw exception
        validateMethod.invoke(executor, validJson);
    }

    @Test
    @DisplayName("Should pass validation for complex nested JSON")
    void shouldPassValidationForComplexNestedJson() throws Exception {
        // Given
        String complexJson = "{" + "\"user\": {" + "  \"name\": \"Alice\"," + "  \"address\": {"
                + "    \"city\": \"London\"," + "    \"postcode\": \"SW1A 1AA\"" + "  },"
                + "  \"hobbies\": [\"reading\", \"coding\"]" + "}" + "}";

        // When & Then - Should not throw exception
        validateMethod.invoke(executor, complexJson);
    }

    @Test
    @DisplayName("Should auto-repair truncated JSON with missing closing brace")
    void shouldAutoRepairMissingClosingBrace() throws Exception {
        // Given - truncated JSON missing closing brace (Azure SDK bug scenario)
        String truncatedJson = "{\"name\": \"John\", \"age\": 30";

        // When - auto-repair should fix this
        String result = (String) validateMethod.invoke(executor, truncatedJson);

        // Then - repaired JSON should be valid
        assertThat(result).isEqualTo("{\"name\": \"John\", \"age\": 30}");
    }

    @Test
    @DisplayName("Should throw JsonValidationException for malformed JSON - unexpected closing bracket")
    void shouldThrowExceptionForUnexpectedClosingBracket() {
        // Given - This mimics the actual error from the logs: expected ']' but got '}'
        String malformedJson = "{" + "\"items\": [" + "  {\"id\": 1}," + "  {\"id\": 2}" + "}" // Wrong:
                                                                                               // should
                                                                                               // be
                                                                                               // ']'
                + "}";

        // When & Then
        assertThatThrownBy(() -> validateMethod.invoke(executor, malformedJson))
            .hasCauseInstanceOf(JsonValidationException.class)
            .cause()
            .satisfies(cause -> {
                JsonValidationException ex = (JsonValidationException) cause;
                assertThat(ex.getMessage()).contains("Response is not valid JSON");
                assertThat(ex.getRawResponse()).isEqualTo(malformedJson);
            });
    }

    @Test
    @DisplayName("Should throw JsonValidationException for trailing comma")
    void shouldThrowExceptionForTrailingComma() {
        // Given
        String malformedJson = "{\"name\": \"John\", \"age\": 30, }";

        // When & Then
        assertThatThrownBy(() -> validateMethod.invoke(executor, malformedJson))
            .hasCauseInstanceOf(JsonValidationException.class)
            .cause()
            .satisfies(cause -> {
                JsonValidationException ex = (JsonValidationException) cause;
                assertThat(ex.getRawResponse()).isEqualTo(malformedJson);
            });
    }

    @Test
    @DisplayName("Should throw JsonValidationException for invalid JSON syntax")
    void shouldThrowExceptionForInvalidSyntax() {
        // Given
        String invalidJson = "not a json";

        // When & Then
        assertThatThrownBy(() -> validateMethod.invoke(executor, invalidJson))
            .hasCauseInstanceOf(JsonValidationException.class)
            .cause()
            .satisfies(cause -> {
                JsonValidationException ex = (JsonValidationException) cause;
                assertThat(ex.getMessage()).contains("Response is not valid JSON");
                assertThat(ex.getRawResponse()).isEqualTo(invalidJson);
            });
    }

    @Test
    @DisplayName("Should preserve raw response in exception for debugging")
    void shouldPreserveRawResponseInException() {
        // Given
        String malformedJson = "{\"data\": [1, 2, 3}"; // Missing closing bracket

        // When & Then
        assertThatThrownBy(() -> validateMethod.invoke(executor, malformedJson))
            .hasCauseInstanceOf(JsonValidationException.class)
            .cause()
            .satisfies(cause -> {
                JsonValidationException ex = (JsonValidationException) cause;
                // Verify raw response is preserved exactly as received
                assertThat(ex.getRawResponse()).isEqualTo(malformedJson).contains("\"data\"").contains("[1, 2, 3");
            });
    }

    @Test
    @DisplayName("Should handle empty JSON object")
    void shouldHandleEmptyJsonObject() throws Exception {
        // Given
        String emptyJson = "{}";

        // When & Then - Should not throw exception
        validateMethod.invoke(executor, emptyJson);
    }

    @Test
    @DisplayName("Should handle empty JSON array")
    void shouldHandleEmptyJsonArray() throws Exception {
        // Given
        String emptyArray = "[]";

        // When & Then - Should not throw exception
        validateMethod.invoke(executor, emptyArray);
    }

}
