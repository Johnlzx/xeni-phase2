package com.cosxai.legalcase.service.prompt;

import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.domain.prompt.PromptTemplate;
import com.cosxai.legalcase.dto.CaseTokenUsageRow;
import com.cosxai.legalcase.dto.FileAttachmentDTO;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Service for executing prompt templates with AI models Now includes streaming support
 * for real-time conversation
 */
public interface PromptExecutionService {

    /**
     * Execute a prompt template by name with parameters
     */
    @Deprecated(forRemoval = false, since = "0.0.1")
    PromptExecution executePrompt(String templateName, Map<String, Object> parameters);

    /**
     * Execute a prompt template by name with parameters and specific model
     */
    @Deprecated(forRemoval = false, since = "0.0.1")
    PromptExecution executePrompt(String templateName, Map<String, Object> parameters, PromptTemplate.AIModel model);

    /**
     * Execute a prompt template with attachments
     */
    @Deprecated(forRemoval = false, since = "0.0.1")
    PromptExecution executePrompt(String templateName, Map<String, Object> parameters, PromptTemplate.AIModel model,
            List<FileAttachmentDTO> attachments);

    /**
     * NEW: Execute prompt with streaming response for real-time conversation
     * @param templateName Name of the prompt template
     * @param parameters Template parameters
     * @param chunkCallback Callback for receiving streaming chunks
     * @return Final AI response after streaming is complete
     */
    @Deprecated(forRemoval = false, since = "0.0.1")
    String executePromptWithStreaming(String templateName, Map<String, Object> parameters,
            Consumer<String> chunkCallback);

    /**
     * NEW: Execute prompt with streaming response and specific model
     * @param templateName Name of the prompt template
     * @param parameters Template parameters
     * @param model AI model to use
     * @param chunkCallback Callback for receiving streaming chunks
     * @return Final AI response after streaming is complete
     */
    @Deprecated(forRemoval = false, since = "0.0.1")
    String executePromptWithStreaming(String templateName, Map<String, Object> parameters, PromptTemplate.AIModel model,
            Consumer<String> chunkCallback);

    /**
     * NEW: Execute prompt with streaming response, separating system and user messages
     * @param templateName Name of the prompt template (used as system message template)
     * @param parameters Template parameters for system message
     * @param userMessage The user's message/prompt
     * @param chunkCallback Callback for receiving streaming chunks
     * @return Final AI response after streaming is complete
     */
    @Deprecated(forRemoval = false, since = "0.0.1")
    String executePromptWithStreaming(String templateName, Map<String, Object> parameters, String userMessage,
            Consumer<String> chunkCallback);

    /**
     * NEW: Execute prompt with streaming response, separating system and user messages
     * with specific model
     * @param templateName Name of the prompt template (used as system message template)
     * @param parameters Template parameters for system message
     * @param userMessage The user's message/prompt
     * @param model AI model to use
     * @param chunkCallback Callback for receiving streaming chunks
     * @return Final AI response after streaming is complete
     */
    @Deprecated(forRemoval = false, since = "0.0.1")
    String executePromptWithStreaming(String templateName, Map<String, Object> parameters, String userMessage,
            PromptTemplate.AIModel model, Consumer<String> chunkCallback);

    /**
     * NEW: Execute custom prompt with streaming response
     * @param templateName Template name for identification
     * @param promptContent Custom prompt content
     * @param parameters Template parameters
     * @param model AI model to use
     * @param chunkCallback Callback for receiving streaming chunks
     * @return Final AI response after streaming is complete
     */
    @Deprecated(forRemoval = false, since = "0.0.1")
    String executeCustomPromptWithStreaming(String templateName, String promptContent, Map<String, Object> parameters,
            PromptTemplate.AIModel model, Consumer<String> chunkCallback);

    /**
     * NEW: Execute prompt with attachments and streaming support
     * @param templateName Name of the prompt template
     * @param parameters Template parameters
     * @param model AI model to use
     * @param attachments File attachments
     * @param chunkCallback Callback for receiving streaming chunks
     * @return Final AI response after streaming is complete
     */
    @Deprecated(forRemoval = false, since = "0.0.1")
    String executePromptWithStreamingAndAttachments(String templateName, Map<String, Object> parameters,
            PromptTemplate.AIModel model, List<FileAttachmentDTO> attachments, Consumer<String> chunkCallback);

    /**
     * Render template with parameters (template engine)
     */
    String renderTemplate(String templateContent, Map<String, Object> parameters);

    /**
     * Get executions for a template
     */
    List<PromptExecution> getExecutionsForTemplate(String templateName, int limit);

    /**
     * Get recent failed executions for debugging
     */
    List<PromptExecution> getRecentFailedExecutions(int limit);

    /**
     * Get execution statistics
     */
    Map<String, Object> getExecutionStatistics();

    /**
     * Get dashboard metrics for real-time analytics display
     */
    Map<String, Object> getDashboardMetrics();

    /**
     * Get dashboard metrics for a specific time period
     */
    Map<String, Object> getDashboardMetrics(int days);

    /**
     * Daily token usage report grouped by provider+model.
     */
    List<CaseTokenUsageRow> getDailyTokenUsageReport(int days);

    /**
     * Token usage for a specific case.
     */
    List<CaseTokenUsageRow> getCaseTokenUsage(String caseId);

    /**
     * Aggregated token usage by case.
     */
    List<CaseTokenUsageRow> getAggregatedCaseTokenUsage(int days);

    /**
     * Validate template parameters against template definition
     */
    List<String> validateParameters(String templateName, Map<String, Object> parameters);

    PromptExecution executePromptWithStructuredOutputs(String templateName, Map<String, Object> parameters,
            Map<String, Object> jsonSchema, List<FileAttachmentDTO> attachments, Boolean forceNativeMode);

}
