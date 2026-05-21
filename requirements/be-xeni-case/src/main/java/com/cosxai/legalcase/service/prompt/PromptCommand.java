package com.cosxai.legalcase.service.prompt;

import com.cosxai.legalcase.domain.prompt.PromptTemplate;
import com.cosxai.legalcase.dto.FileAttachmentDTO;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Fluent command object describing how a prompt should be executed.
 */
public final class PromptCommand {

    public enum ExecutionMode {

        STANDARD, STREAMING, STRUCTURED_OUTPUTS

    }

    private final String templateName;

    private final String customPromptContent;

    private final Map<String, Object> parameters;

    private final PromptTemplate.AIModel model;

    private final List<FileAttachmentDTO> attachments;

    private final Map<String, Object> structuredSchema;

    private final Consumer<String> chunkCallback;

    private final ExecutionMode mode;

    private final String userMessage;

    private final String referenceId;

    private final String documentId;

    /**
     * Force native structured outputs mode for this request, overriding global config.
     * null = use global config, true = force native, false = force prompt injection
     */
    private final Boolean forceNativeMode;

    /**
     * Skip cache lookup for this request (useful for retries).
     */
    private final boolean skipCache;

    private PromptCommand(Builder builder) {
        this.templateName = builder.templateName;
        this.customPromptContent = builder.customPromptContent;
        this.parameters = builder.parameters != null ? Collections.unmodifiableMap(builder.parameters)
                : Collections.emptyMap();
        this.model = builder.model;
        this.attachments = builder.attachments != null ? List.copyOf(builder.attachments) : List.of();
        this.structuredSchema = builder.structuredSchema != null ? Collections.unmodifiableMap(builder.structuredSchema)
                : null;
        this.chunkCallback = builder.chunkCallback;
        this.mode = builder.mode;
        this.userMessage = builder.userMessage;
        this.referenceId = builder.referenceId;
        this.documentId = builder.documentId;
        this.forceNativeMode = builder.forceNativeMode;
        this.skipCache = builder.skipCache;
    }

    public static Builder forTemplate(String templateName) {
        return new Builder(templateName, null);
    }

    public static Builder customPrompt(String templateName, String promptContent) {
        return new Builder(templateName, promptContent);
    }

    public String getTemplateName() {
        return templateName;
    }

    public String getCustomPromptContent() {
        return customPromptContent;
    }

    public Map<String, Object> getParameters() {
        return parameters;
    }

    public PromptTemplate.AIModel getModel() {
        return model;
    }

    public List<FileAttachmentDTO> getAttachments() {
        return attachments;
    }

    public Map<String, Object> getStructuredSchema() {
        return structuredSchema;
    }

    public Consumer<String> getChunkCallback() {
        return chunkCallback;
    }

    public ExecutionMode getMode() {
        return mode;
    }

    public String getUserMessage() {
        return userMessage;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public String getDocumentId() {
        return documentId;
    }

    public boolean hasCustomPrompt() {
        return customPromptContent != null;
    }

    public boolean hasStructuredSchema() {
        return structuredSchema != null && !structuredSchema.isEmpty();
    }

    public Boolean getForceNativeMode() {
        return forceNativeMode;
    }

    public boolean isSkipCache() {
        return skipCache;
    }

    public static final class Builder {

        private final String templateName;

        private final String customPromptContent;

        private Map<String, Object> parameters;

        private PromptTemplate.AIModel model;

        private List<FileAttachmentDTO> attachments;

        private Map<String, Object> structuredSchema;

        private Consumer<String> chunkCallback;

        private ExecutionMode mode = ExecutionMode.STANDARD;

        private String userMessage;

        private String referenceId;

        private String documentId;

        private Boolean forceNativeMode;

        private boolean skipCache = false;

        private Builder(String templateName, String customPromptContent) {
            this.templateName = Objects.requireNonNull(templateName, "templateName must not be null");
            this.customPromptContent = customPromptContent;
        }

        public Builder parameters(Map<String, Object> parameters) {
            this.parameters = parameters;
            return this;
        }

        public Builder model(PromptTemplate.AIModel model) {
            this.model = model;
            return this;
        }

        public Builder attachments(List<FileAttachmentDTO> attachments) {
            this.attachments = attachments;
            return this;
        }

        public Builder structuredSchema(Map<String, Object> structuredSchema) {
            this.structuredSchema = structuredSchema;
            this.mode = ExecutionMode.STRUCTURED_OUTPUTS;
            return this;
        }

        public Builder streamTo(Consumer<String> chunkCallback) {
            this.chunkCallback = chunkCallback;
            this.mode = ExecutionMode.STREAMING;
            return this;
        }

        public Builder userMessage(String userMessage) {
            this.userMessage = userMessage;
            return this;
        }

        public Builder referenceId(String referenceId) {
            this.referenceId = referenceId;
            return this;
        }

        public Builder documentId(String documentId) {
            this.documentId = documentId;
            return this;
        }

        /**
         * Force native structured outputs mode for this request. Overrides global
         * spring.ai.structured-outputs.native-mode setting.
         * @param forceNative true = use native API, false = use prompt injection
         */
        public Builder forceNativeMode(boolean forceNative) {
            this.forceNativeMode = forceNative;
            return this;
        }

        /**
         * Skip cache lookup for this request. Useful for retries where cached results may
         * be invalid.
         * @param skipCache true to bypass cache lookup
         */
        public Builder skipCache(boolean skipCache) {
            this.skipCache = skipCache;
            return this;
        }

        public PromptCommand build() {
            return new PromptCommand(this);
        }

    }

}
