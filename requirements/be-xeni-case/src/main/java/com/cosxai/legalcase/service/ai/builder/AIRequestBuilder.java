package com.cosxai.legalcase.service.ai.builder;

import com.cosxai.legalcase.domain.prompt.PromptTemplate.AIModel;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.service.ai.model.AIRequest;
import org.springframework.ai.chat.messages.Message;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Fluent builder for constructing AI requests. Provides convenience methods and
 * validation.
 *
 * @author COSX AI Team
 * @since 2.0.0
 */
public class AIRequestBuilder {

    private final AIModel model;

    private String systemMessage;

    private String userPrompt;

    private final Map<String, Object> modelConfig = new HashMap<>();

    private final List<FileAttachmentDTO> attachments = new ArrayList<>();

    private final List<Message> messages = new ArrayList<>();

    private final List<Object> tools = new ArrayList<>();

    private Map<String, Object> jsonSchema;

    private Consumer<String> streamingCallback;

    private AIRequestBuilder(AIModel model) {
        this.model = model;
    }

    /**
     * Create new builder for the specified model
     */
    public static AIRequestBuilder forModel(AIModel model) {
        return new AIRequestBuilder(model);
    }

    /**
     * Set system message (role, rules, context)
     */
    public AIRequestBuilder systemMessage(String systemMessage) {
        this.systemMessage = systemMessage;
        return this;
    }

    /**
     * Set user prompt (task, inputs)
     */
    public AIRequestBuilder userPrompt(String userPrompt) {
        this.userPrompt = userPrompt;
        return this;
    }

    /**
     * Add model configuration parameter
     */
    public AIRequestBuilder config(String key, Object value) {
        this.modelConfig.put(key, value);
        return this;
    }

    /**
     * Set all model configuration at once
     */
    public AIRequestBuilder config(Map<String, Object> config) {
        if (config != null) {
            this.modelConfig.putAll(config);
        }
        return this;
    }

    /**
     * Set temperature
     */
    public AIRequestBuilder temperature(double temperature) {
        this.modelConfig.put("temperature", temperature);
        return this;
    }

    /**
     * Set max tokens
     */
    public AIRequestBuilder maxTokens(int maxTokens) {
        this.modelConfig.put("max_tokens", maxTokens);
        return this;
    }

    /**
     * Add file attachment
     */
    public AIRequestBuilder attachment(FileAttachmentDTO attachment) {
        this.attachments.add(attachment);
        return this;
    }

    /**
     * Add multiple attachments
     */
    public AIRequestBuilder attachments(List<FileAttachmentDTO> attachments) {
        if (attachments != null) {
            this.attachments.addAll(attachments);
        }
        return this;
    }

    /**
     * Add message to conversation history
     */
    public AIRequestBuilder message(Message message) {
        this.messages.add(message);
        return this;
    }

    /**
     * Add multiple messages
     */
    public AIRequestBuilder messages(List<Message> messages) {
        if (messages != null) {
            this.messages.addAll(messages);
        }
        return this;
    }

    /**
     * Add function tool
     */
    public AIRequestBuilder tool(Object tool) {
        this.tools.add(tool);
        return this;
    }

    /**
     * Add multiple tools
     */
    public AIRequestBuilder tools(List<Object> tools) {
        if (tools != null) {
            this.tools.addAll(tools);
        }
        return this;
    }

    /**
     * Enable structured output with JSON Schema
     */
    public AIRequestBuilder structuredOutput(Map<String, Object> jsonSchema) {
        this.jsonSchema = jsonSchema;
        return this;
    }

    /**
     * Enable streaming with callback
     */
    public AIRequestBuilder streaming(Consumer<String> callback) {
        this.streamingCallback = callback;
        return this;
    }

    /**
     * Build the AIRequest
     */
    public AIRequest build() {
        return AIRequest.builder()
            .model(model)
            .systemMessage(systemMessage)
            .userPrompt(userPrompt)
            .modelConfig(modelConfig.isEmpty() ? null : modelConfig)
            .attachments(attachments.isEmpty() ? null : attachments)
            .messages(messages.isEmpty() ? null : messages)
            .tools(tools.isEmpty() ? null : tools.toArray())
            .jsonSchema(jsonSchema)
            .streamingCallback(streamingCallback)
            .build();
    }

}
