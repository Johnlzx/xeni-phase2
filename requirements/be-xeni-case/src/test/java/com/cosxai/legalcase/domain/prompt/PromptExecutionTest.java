package com.cosxai.legalcase.domain.prompt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for PromptExecution domain model. Tests markFailed/markCompleted methods and
 * requestId tracking for Langfuse lookup.
 */
@DisplayName("PromptExecution Domain Model Tests")
class PromptExecutionTest {

    private PromptExecution execution;

    @BeforeEach
    void setUp() {
        execution = PromptExecution.builder()
            .id("exec-123")
            .templateName("Test Template")
            .status(PromptExecution.ExecutionStatus.PENDING)
            .build();

        execution.markStarted();
    }

    @Test
    @DisplayName("Should mark execution as failed with error message only")
    void shouldMarkAsFailedWithErrorMessageOnly() {
        // Given
        String errorMessage = "Validation failed";

        // When
        execution.markFailed(errorMessage);

        // Then
        assertThat(execution.getStatus()).isEqualTo(PromptExecution.ExecutionStatus.FAILED);
        assertThat(execution.getErrorMessage()).isEqualTo(errorMessage);
        assertThat(execution.getRequestId()).isNull();
        assertThat(execution.getCompletedAt()).isNotNull();
        assertThat(execution.getDurationMs()).isNotNull();
    }

    @Test
    @DisplayName("Should mark execution as failed with error message and request ID")
    void shouldMarkAsFailedWithErrorMessageAndRequestId() {
        // Given
        String errorMessage = "JSON validation failed: Expected ']' but found '}'";
        String requestId = "chatcmpl-abc123";

        // When
        execution.markFailed(errorMessage, requestId);

        // Then
        assertThat(execution.getStatus()).isEqualTo(PromptExecution.ExecutionStatus.FAILED);
        assertThat(execution.getErrorMessage()).isEqualTo(errorMessage);
        assertThat(execution.getRequestId()).isNotNull().isEqualTo(requestId);
        assertThat(execution.getCompletedAt()).isNotNull();
        assertThat(execution.getDurationMs()).isNotNull();
    }

    @Test
    @DisplayName("Should preserve request ID for Langfuse debugging")
    void shouldPreserveRequestIdForDebugging() {
        // Given
        String errorMessage = "Invalid JSON structure";
        String requestId = "chatcmpl-D5ZbuVmCxtZxF0fbcON6bQ43yGbOw";

        // When
        execution.markFailed(errorMessage, requestId);

        // Then
        assertThat(execution.getRequestId()).isNotNull().isEqualTo(requestId).startsWith("chatcmpl-");
    }

    @Test
    @DisplayName("Should calculate duration when marking as failed")
    void shouldCalculateDurationWhenMarkingAsFailed() throws InterruptedException {
        // Given
        String errorMessage = "Processing failed";
        String requestId = "chatcmpl-test123";

        // Simulate some processing time
        Thread.sleep(10);

        // When
        execution.markFailed(errorMessage, requestId);

        // Then
        assertThat(execution.getDurationMs()).isNotNull().isGreaterThanOrEqualTo(10L);
    }

    @Test
    @DisplayName("Should handle null request ID gracefully")
    void shouldHandleNullRequestIdGracefully() {
        // Given
        String errorMessage = "Unknown error";

        // When
        execution.markFailed(errorMessage, null);

        // Then
        assertThat(execution.getStatus()).isEqualTo(PromptExecution.ExecutionStatus.FAILED);
        assertThat(execution.getErrorMessage()).isEqualTo(errorMessage);
        assertThat(execution.getRequestId()).isNull();
    }

    @Test
    @DisplayName("Should handle empty request ID")
    void shouldHandleEmptyRequestId() {
        // Given
        String errorMessage = "Empty response received";
        String emptyRequestId = "";

        // When
        execution.markFailed(errorMessage, emptyRequestId);

        // Then
        assertThat(execution.getStatus()).isEqualTo(PromptExecution.ExecutionStatus.FAILED);
        assertThat(execution.getErrorMessage()).isEqualTo(errorMessage);
        assertThat(execution.getRequestId()).isEmpty();
    }

    @Test
    @DisplayName("Should mark execution as completed successfully with request ID")
    void shouldMarkAsCompletedSuccessfully() {
        // Given
        String requestId = "chatcmpl-success123";

        // When
        execution.markCompleted(requestId);

        // Then
        assertThat(execution.getStatus()).isEqualTo(PromptExecution.ExecutionStatus.COMPLETED);
        assertThat(execution.getRequestId()).isEqualTo(requestId);
        assertThat(execution.getErrorMessage()).isNull();
        assertThat(execution.getCompletedAt()).isNotNull();
        assertThat(execution.getDurationMs()).isNotNull();
    }

    @Test
    @DisplayName("Should differentiate between failed with and without request ID")
    void shouldDifferentiateBetweenFailedWithAndWithoutRequestId() {
        // Given
        PromptExecution execution1 = PromptExecution.builder()
            .id("exec-1")
            .templateName("Template 1")
            .status(PromptExecution.ExecutionStatus.PENDING)
            .build();
        execution1.markStarted();

        PromptExecution execution2 = PromptExecution.builder()
            .id("exec-2")
            .templateName("Template 2")
            .status(PromptExecution.ExecutionStatus.PENDING)
            .build();
        execution2.markStarted();

        String errorMessage = "Processing error";
        String requestId = "chatcmpl-partial123";

        // When
        execution1.markFailed(errorMessage); // Without request ID
        execution2.markFailed(errorMessage, requestId); // With request ID

        // Then
        assertThat(execution1.getStatus()).isEqualTo(PromptExecution.ExecutionStatus.FAILED);
        assertThat(execution1.getRequestId()).isNull();

        assertThat(execution2.getStatus()).isEqualTo(PromptExecution.ExecutionStatus.FAILED);
        assertThat(execution2.getRequestId()).isEqualTo(requestId);
    }

    @Test
    @DisplayName("Should mark execution as completed with request ID and content")
    void shouldMarkCompletedWithRequestIdAndContent() {
        // Given
        String requestId = "chatcmpl-content123";
        String content = "{\"result\": \"success\", \"data\": [1, 2, 3]}";

        // When
        execution.markCompleted(requestId, content);

        // Then
        assertThat(execution.getStatus()).isEqualTo(PromptExecution.ExecutionStatus.COMPLETED);
        assertThat(execution.getRequestId()).isEqualTo(requestId);
        assertThat(execution.getResponseContent()).isEqualTo(content);
        assertThat(execution.getContent()).isEqualTo(content); // getContent() prefers
                                                               // responseContent
        assertThat(execution.getCompletedAt()).isNotNull();
        assertThat(execution.getDurationMs()).isNotNull();
    }

}
