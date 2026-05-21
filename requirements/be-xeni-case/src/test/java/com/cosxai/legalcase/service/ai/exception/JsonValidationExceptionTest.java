package com.cosxai.legalcase.service.ai.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("JsonValidationException Tests")
class JsonValidationExceptionTest {

    private static final String ERROR_MESSAGE = "Response is not valid JSON";

    private static final String RAW_RESPONSE = "{\"key\": \"value\", }"; // Malformed JSON
                                                                         // with trailing
                                                                         // comma

    @Test
    @DisplayName("Should create exception with message and raw response")
    void shouldCreateExceptionWithMessageAndRawResponse() {
        // When
        JsonValidationException exception = new JsonValidationException(ERROR_MESSAGE, RAW_RESPONSE);

        // Then
        assertThat(exception.getMessage()).isEqualTo(ERROR_MESSAGE);
        assertThat(exception.getRawResponse()).isEqualTo(RAW_RESPONSE);
        assertThat(exception.getCause()).isNull();
    }

    @Test
    @DisplayName("Should create exception with message, raw response, and cause")
    void shouldCreateExceptionWithMessageRawResponseAndCause() {
        // Given
        Throwable cause = new RuntimeException("JSON parse error");

        // When
        JsonValidationException exception = new JsonValidationException(ERROR_MESSAGE, RAW_RESPONSE, cause);

        // Then
        assertThat(exception.getMessage()).isEqualTo(ERROR_MESSAGE);
        assertThat(exception.getRawResponse()).isEqualTo(RAW_RESPONSE);
        assertThat(exception.getCause()).isEqualTo(cause);
    }

    @Test
    @DisplayName("Should preserve raw response for debugging")
    void shouldPreserveRawResponseForDebugging() {
        // Given
        String malformedJson = "{\"items\": [1, 2, 3}"; // Missing closing bracket

        // When
        JsonValidationException exception = new JsonValidationException("Expected ']' but found '}'", malformedJson);

        // Then
        assertThat(exception.getRawResponse()).isNotNull().contains("\"items\"").contains("[1, 2, 3");
    }

    @Test
    @DisplayName("Should handle null raw response gracefully")
    void shouldHandleNullRawResponseGracefully() {
        // When
        JsonValidationException exception = new JsonValidationException(ERROR_MESSAGE, null);

        // Then
        assertThat(exception.getMessage()).isEqualTo(ERROR_MESSAGE);
        assertThat(exception.getRawResponse()).isNull();
    }

    @Test
    @DisplayName("Should handle empty raw response")
    void shouldHandleEmptyRawResponse() {
        // When
        JsonValidationException exception = new JsonValidationException(ERROR_MESSAGE, "");

        // Then
        assertThat(exception.getMessage()).isEqualTo(ERROR_MESSAGE);
        assertThat(exception.getRawResponse()).isEmpty();
    }

}
