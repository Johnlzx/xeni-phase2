package com.cosxai.legalcase.service.prompt.impl;

import com.cosxai.legalcase.config.StructuredOutputsProperties;
import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.domain.prompt.PromptTemplate;
import com.cosxai.legalcase.repository.PromptExecutionRepository;
import com.cosxai.legalcase.service.ai.AIExecutionService;
import com.cosxai.legalcase.service.ai.exception.JsonValidationException;
import com.cosxai.legalcase.service.ai.model.AIRequest;
import com.cosxai.legalcase.service.ai.model.AIResponse;
import com.cosxai.legalcase.service.prompt.PromptTemplateService;
import com.cosxai.legalcase.service.prompt.PromptExecutionErrorRecorder;
import com.cosxai.legalcase.service.ai.usage.CaseTokenUsageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for PromptExecutionServiceImpl retry mechanism. Tests the
 * executePromptWithStructuredOutputs retry logic by mocking aiExecutionService to throw
 * JsonValidationException.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("PromptExecution Retry Mechanism Tests")
class PromptExecutionRetryTest {

    private static final String TEMPLATE_NAME = "Test Template";

    private static final String VALID_JSON = "{\"result\": \"success\"}";

    private static final String INVALID_JSON = "{\"result\": [1, 2, 3}"; // Missing
                                                                         // closing
                                                                         // bracket

    @Mock
    private PromptTemplateService promptTemplateService;

    @Mock
    private PromptExecutionRepository promptExecutionRepository;

    @Mock
    private AIExecutionService aiExecutionService;

    @Mock
    private StructuredOutputsProperties structuredOutputsProps;

    @Mock(lenient = true)
    private StructuredOutputsProperties.RetryConfig retryConfig;

    @Mock
    private CaseTokenUsageService caseTokenUsageService;

    @Mock
    private PromptExecutionErrorRecorder errorRecorder;

    private PromptExecutionServiceImpl service;

    private PromptTemplate template;

    private Map<String, Object> parameters;

    private Map<String, Object> jsonSchema;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        service = new PromptExecutionServiceImpl(promptTemplateService, promptExecutionRepository, aiExecutionService,
                errorRecorder, objectMapper, structuredOutputsProps, caseTokenUsageService);

        // Setup template
        template = new PromptTemplate();
        template.setId("template-123");
        template.setName(TEMPLATE_NAME);
        template.setVersion(1);
        template.setContent("Test prompt: {{input}}");
        template.setDefaultModel(PromptTemplate.AIModel.AZURE_GPT5);

        // Setup parameters
        parameters = new HashMap<>();
        parameters.put("input", "test value");

        // Setup JSON schema
        jsonSchema = new HashMap<>();
        jsonSchema.put("type", "object");
        jsonSchema.put("properties", Map.of("result", Map.of("type", "string")));

        // Setup retry config
        when(structuredOutputsProps.getRetry()).thenReturn(retryConfig);
    }

    @Test
    @DisplayName("Should succeed on first attempt when JSON is valid")
    void shouldSucceedOnFirstAttemptWhenJsonIsValid() {
        // Given
        when(retryConfig.isEnabled()).thenReturn(true);
        when(retryConfig.getMaxAttempts()).thenReturn(3);
        when(promptTemplateService.getTemplateByName(TEMPLATE_NAME)).thenReturn(Optional.of(template));

        AIResponse successResponse = AIResponse.builder().content(VALID_JSON).model("gpt-5").totalTokens(100).build();

        when(aiExecutionService.execute(any(AIRequest.class))).thenReturn(successResponse);

        PromptExecution mockExecution = PromptExecution.builder()
            .id("exec-123")
            .templateId(template.getId())
            .templateName(TEMPLATE_NAME)
            .status(PromptExecution.ExecutionStatus.COMPLETED)
            .durationMs(100L) // Add duration to avoid NPE
            .build();

        when(promptExecutionRepository.save(any(PromptExecution.class))).thenAnswer(invocation -> {
            PromptExecution exec = invocation.getArgument(0);
            // Ensure durationMs is set to avoid NPE
            if (exec.getDurationMs() == null) {
                exec.setDurationMs(100L);
            }
            return exec;
        });

        // When
        PromptExecution result = service.executePromptWithStructuredOutputs(TEMPLATE_NAME, parameters, jsonSchema, null,
                null);

        // Then
        assertThat(result).isNotNull();
        verify(aiExecutionService, times(1)).execute(any(AIRequest.class)); // Only 1
                                                                            // attempt
    }

    @Test
    @DisplayName("Should retry when JSON validation fails and succeed on second attempt")
    void shouldRetryWhenValidationFailsAndSucceedOnSecondAttempt() {
        // Given
        when(retryConfig.isEnabled()).thenReturn(true);
        when(retryConfig.getMaxAttempts()).thenReturn(3);
        when(promptTemplateService.getTemplateByName(TEMPLATE_NAME)).thenReturn(Optional.of(template));

        // Second attempt succeeds
        AIResponse successResponse = AIResponse.builder().content(VALID_JSON).model("gpt-5").totalTokens(100).build();

        // First attempt throws JsonValidationException, second succeeds
        when(aiExecutionService.execute(any(AIRequest.class)))
            .thenThrow(new JsonValidationException("Invalid JSON", INVALID_JSON)) // First
                                                                                  // attempt
                                                                                  // fails
            .thenReturn(successResponse); // Second attempt succeeds

        PromptExecution mockExecution = PromptExecution.builder()
            .id("exec-123")
            .templateId(template.getId())
            .templateName(TEMPLATE_NAME)
            .status(PromptExecution.ExecutionStatus.COMPLETED)
            .durationMs(100L)
            .build();

        when(promptExecutionRepository.save(any(PromptExecution.class))).thenAnswer(invocation -> {
            PromptExecution exec = invocation.getArgument(0);
            if (exec.getDurationMs() == null) {
                exec.setDurationMs(100L);
            }
            return exec;
        });

        // When
        PromptExecution result = service.executePromptWithStructuredOutputs(TEMPLATE_NAME, parameters, jsonSchema, null,
                null);

        // Then
        assertThat(result).isNotNull();
        verify(aiExecutionService, times(2)).execute(any(AIRequest.class)); // 2 attempts
    }

    @Test
    @DisplayName("Should exhaust all retry attempts and save raw response on final failure")
    void shouldExhaustAllRetryAttemptsAndSaveRawResponse() {
        // Given
        when(retryConfig.isEnabled()).thenReturn(true);
        when(retryConfig.getMaxAttempts()).thenReturn(3);
        when(promptTemplateService.getTemplateByName(TEMPLATE_NAME)).thenReturn(Optional.of(template));

        // All attempts throw JsonValidationException
        when(aiExecutionService.execute(any(AIRequest.class)))
            .thenThrow(new JsonValidationException("Invalid JSON - attempt 1", INVALID_JSON))
            .thenThrow(new JsonValidationException("Invalid JSON - attempt 2", INVALID_JSON))
            .thenThrow(new JsonValidationException("Invalid JSON - attempt 3", INVALID_JSON));

        PromptExecution mockExecution = PromptExecution.builder()
            .id("exec-123")
            .templateId(template.getId())
            .templateName(TEMPLATE_NAME)
            .status(PromptExecution.ExecutionStatus.COMPLETED)
            .durationMs(100L) // Add duration to avoid NPE
            .build();

        when(promptExecutionRepository.save(any(PromptExecution.class))).thenAnswer(invocation -> {
            PromptExecution exec = invocation.getArgument(0);
            // Ensure durationMs is set to avoid NPE
            if (exec.getDurationMs() == null) {
                exec.setDurationMs(100L);
            }
            return exec;
        });

        // Mock errorRecorder to return the execution
        when(errorRecorder.recordFailedExecution(any(PromptExecution.class), anyString(), anyString()))
            .thenAnswer(invocation -> invocation.getArgument(0));

        // When & Then
        assertThatThrownBy(
                () -> service.executePromptWithStructuredOutputs(TEMPLATE_NAME, parameters, jsonSchema, null, null))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("JSON validation failed after 3 attempts");

        // Verify all 3 attempts were made
        verify(aiExecutionService, times(3)).execute(any(AIRequest.class));

        // Verify errorRecorder was called to save the failed execution
        ArgumentCaptor<PromptExecution> executionCaptor = ArgumentCaptor.forClass(PromptExecution.class);
        ArgumentCaptor<String> errorMessageCaptor = ArgumentCaptor.forClass(String.class);

        verify(errorRecorder, times(1)).recordFailedExecution(executionCaptor.capture(), errorMessageCaptor.capture(),
                anyString());

        // Verify the error message was captured
        assertThat(errorMessageCaptor.getValue()).contains("Invalid JSON");
    }

    @Test
    @DisplayName("Should not retry when retry is disabled")
    void shouldNotRetryWhenRetryIsDisabled() {
        // Given
        when(retryConfig.isEnabled()).thenReturn(false);
        when(retryConfig.getMaxAttempts()).thenReturn(1);
        when(promptTemplateService.getTemplateByName(TEMPLATE_NAME)).thenReturn(Optional.of(template));

        when(aiExecutionService.execute(any(AIRequest.class)))
            .thenThrow(new JsonValidationException("Invalid JSON", INVALID_JSON));

        PromptExecution mockExecution = PromptExecution.builder()
            .id("exec-123")
            .templateId(template.getId())
            .templateName(TEMPLATE_NAME)
            .status(PromptExecution.ExecutionStatus.COMPLETED)
            .durationMs(100L) // Add duration to avoid NPE
            .build();

        when(promptExecutionRepository.save(any(PromptExecution.class))).thenAnswer(invocation -> {
            PromptExecution exec = invocation.getArgument(0);
            // Ensure durationMs is set to avoid NPE
            if (exec.getDurationMs() == null) {
                exec.setDurationMs(100L);
            }
            return exec;
        });

        // Mock errorRecorder to return the execution
        when(errorRecorder.recordFailedExecution(any(PromptExecution.class), anyString(), anyString()))
            .thenAnswer(invocation -> invocation.getArgument(0));

        // When & Then
        assertThatThrownBy(
                () -> service.executePromptWithStructuredOutputs(TEMPLATE_NAME, parameters, jsonSchema, null, null))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("JSON validation failed");

        // Verify only 1 attempt was made (no retries)
        verify(aiExecutionService, times(1)).execute(any(AIRequest.class));
    }

    @Test
    @DisplayName("Should respect maxAttempts configuration")
    void shouldRespectMaxAttemptsConfiguration() {
        // Given
        when(retryConfig.isEnabled()).thenReturn(true);
        when(retryConfig.getMaxAttempts()).thenReturn(5); // Allow up to 5 attempts
        when(promptTemplateService.getTemplateByName(TEMPLATE_NAME)).thenReturn(Optional.of(template));

        when(aiExecutionService.execute(any(AIRequest.class)))
            .thenThrow(new JsonValidationException("Invalid JSON", INVALID_JSON));

        PromptExecution mockExecution = PromptExecution.builder()
            .id("exec-123")
            .templateId(template.getId())
            .templateName(TEMPLATE_NAME)
            .status(PromptExecution.ExecutionStatus.COMPLETED)
            .durationMs(100L) // Add duration to avoid NPE
            .build();

        when(promptExecutionRepository.save(any(PromptExecution.class))).thenAnswer(invocation -> {
            PromptExecution exec = invocation.getArgument(0);
            // Ensure durationMs is set to avoid NPE
            if (exec.getDurationMs() == null) {
                exec.setDurationMs(100L);
            }
            return exec;
        });

        // Mock errorRecorder to return the execution
        when(errorRecorder.recordFailedExecution(any(PromptExecution.class), anyString(), anyString()))
            .thenAnswer(invocation -> invocation.getArgument(0));

        // When & Then
        assertThatThrownBy(
                () -> service.executePromptWithStructuredOutputs(TEMPLATE_NAME, parameters, jsonSchema, null, null))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("JSON validation failed after 5 attempts");

        // Verify all 5 attempts were made
        verify(aiExecutionService, times(5)).execute(any(AIRequest.class));
    }

    @Test
    @DisplayName("Should succeed on third attempt after two failures")
    void shouldSucceedOnThirdAttemptAfterTwoFailures() {
        // Given
        when(retryConfig.isEnabled()).thenReturn(true);
        when(retryConfig.getMaxAttempts()).thenReturn(3);
        when(promptTemplateService.getTemplateByName(TEMPLATE_NAME)).thenReturn(Optional.of(template));

        AIResponse successResponse = AIResponse.builder().content(VALID_JSON).model("gpt-5").totalTokens(100).build();

        when(aiExecutionService.execute(any(AIRequest.class)))
            .thenThrow(new JsonValidationException("Invalid JSON - attempt 1", INVALID_JSON)) // Attempt
                                                                                              // 1:
                                                                                              // Fail
            .thenThrow(new JsonValidationException("Invalid JSON - attempt 2", INVALID_JSON)) // Attempt
                                                                                              // 2:
                                                                                              // Fail
            .thenReturn(successResponse); // Attempt 3: Success

        PromptExecution mockExecution = PromptExecution.builder()
            .id("exec-123")
            .templateId(template.getId())
            .templateName(TEMPLATE_NAME)
            .status(PromptExecution.ExecutionStatus.COMPLETED)
            .durationMs(100L) // Add duration to avoid NPE
            .build();

        when(promptExecutionRepository.save(any(PromptExecution.class))).thenAnswer(invocation -> {
            PromptExecution exec = invocation.getArgument(0);
            // Ensure durationMs is set to avoid NPE
            if (exec.getDurationMs() == null) {
                exec.setDurationMs(100L);
            }
            return exec;
        });

        // When
        PromptExecution result = service.executePromptWithStructuredOutputs(TEMPLATE_NAME, parameters, jsonSchema, null,
                null);

        // Then
        assertThat(result).isNotNull();
        verify(aiExecutionService, times(3)).execute(any(AIRequest.class)); // All 3
                                                                            // attempts
                                                                            // made
    }

}
