package com.cosxai.legalcase.domain.prompt;

import com.cosxai.legalcase.domain.BaseAuditableEntity;
import com.cosxai.legalcase.util.MapToJsonConverter;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Prompt template entity for managing reusable AI prompts with parameters Supports
 * versioning, categorization, and metadata for prompt-oriented programming
 */
@Entity
@Table(name = "prompt_templates")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PromptTemplate extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    /**
     * Unique template name (business identifier)
     */
    @Column(nullable = false, unique = true, length = 100)
    private String name;

    /**
     * Display title for UI
     */
    @Column(nullable = false, length = 200)
    private String title;

    /**
     * Template description and usage instructions
     */
    @Column(length = 1000)
    private String description;

    /**
     * Template content with parameter placeholders Supports mustache-style syntax:
     * {{parameter_name}}
     * @deprecated Use systemPrompt + userPrompt for new templates (SPLIT structure)
     */
    @Column(columnDefinition = "TEXT")
    private String content;

    /**
     * System prompt - defines role, capabilities, and universal rules Has higher priority
     * in LLM processing (system message)
     */
    @Column(name = "system_prompt", columnDefinition = "TEXT")
    private String systemPrompt;

    /**
     * User prompt - defines specific task and inputs Can contain parameter placeholders:
     * {{parameter_name}}
     */
    @Column(name = "user_prompt", columnDefinition = "TEXT")
    private String userPrompt;

    /**
     * Prompt structure type - determines how prompts are processed
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "prompt_structure")
    @Builder.Default
    private PromptStructure promptStructure = PromptStructure.UNIFIED;

    /**
     * Template category for organization
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PromptCategory category;

    /**
     * Template status for lifecycle management
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private PromptStatus status = PromptStatus.DRAFT;

    /**
     * Template version for tracking changes
     */
    @Column(nullable = false)
    @Builder.Default
    private Integer version = 1;

    /**
     * Parent template ID for version chain
     */
    @Column(name = "parent_template_id")
    private String parentTemplateId;

    /**
     * Default AI model for this template
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "default_model")
    private AIModel defaultModel;

    /**
     * Model configuration (temperature, max_tokens, etc.)
     */
    @Column(name = "model_config", columnDefinition = "TEXT")
    @Convert(converter = MapToJsonConverter.class)
    @Builder.Default
    private Map<String, Object> modelConfig = new HashMap<>();

    /**
     * Parameter definitions with types and validation rules
     */
    @Column(name = "parameter_definitions", columnDefinition = "TEXT")
    @Convert(converter = MapToJsonConverter.class)
    @Builder.Default
    private Map<String, ParameterDefinition> parameterDefinitions = new HashMap<>();

    /**
     * Expected output format specification
     */
    @Column(name = "output_schema", columnDefinition = "TEXT")
    private String outputSchema;

    /**
     * Usage statistics and metrics
     */
    @Embedded
    @Builder.Default
    private PromptMetrics metrics = new PromptMetrics();

    /**
     * Additional metadata for extensibility
     */
    @Column(name = "metadata", columnDefinition = "TEXT")
    @Convert(converter = MapToJsonConverter.class)
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();

    /**
     * Whether this template is active/enabled
     */
    @Column(name = "is_active")
    @Builder.Default
    private Boolean active = true;

    /**
     * Template categories for organization
     */
    public enum PromptCategory {

        OCR_PROCESSING, DATA_CLEANING, VALIDATION, CLASSIFICATION, EXTRACTION, SUMMARIZATION, QUALITY_ASSESSMENT,
        PROFILE_MAPPING, CUSTOM, PROFILE_MANAGEMENT

    }

    /**
     * Template lifecycle status
     */
    public enum PromptStatus {

        DRAFT, TESTING, ACTIVE, DEPRECATED, ARCHIVED

    }

    /**
     * Prompt structure types
     */
    public enum PromptStructure {

        /**
         * Legacy: single content field (entire prompt in one block)
         */
        UNIFIED,

        /**
         * Modern: separate system and user prompts (recommended for better LLM
         * performance)
         */
        SPLIT

    }

    /**
     * AI Provider types for multi-provider support
     */
    public enum AIProvider {

        OPENAI, // Standard OpenAI API (api.openai.com)
        AZURE_OPENAI, // Azure OpenAI Service
        OPENROUTER // OpenRouter aggregator

    }

    /**
     * Supported AI models with model name mapping and provider routing.
     */
    public enum AIModel {

        // OpenRouter models (Gemini, Claude via OpenRouter)
        GEMINI_FLASH("google/gemini-2.5-flash", AIProvider.OPENROUTER),
        GEMINI_PRO("google/gemini-2.5-pro", AIProvider.OPENROUTER),
        GEMINI_3_PRO("google/gemini-3-pro-preview", AIProvider.OPENROUTER),
        GEMINI_3_FLASH("google/gemini-3-flash-preview", AIProvider.OPENROUTER),
        CLAUDE_SONNET_4("anthropic/claude-sonnet-4", AIProvider.OPENROUTER),

        // Standard OpenAI models
        OPENAI_GPT4O_MINI("gpt-4o-mini", AIProvider.OPENAI), OPENAI_GPT41_MINI("gpt-4.1-mini", AIProvider.OPENAI),
        OPENAI_GPT41("gpt-4.1", AIProvider.OPENAI), OPENAI_GPT5("gpt-5.1", AIProvider.OPENAI),
        OPENAI_GPT5_2_CHAT("gpt-5.2-chat", AIProvider.OPENAI),

        // Azure OpenAI models with specific versions
        // gpt-5-chat: version 2025-10-03 (primary model)
        AZURE_GPT5("gpt-5.0", AIProvider.AZURE_OPENAI), AZURE_GPT5_CHAT("gpt-5.0-chat", AIProvider.AZURE_OPENAI),
        AZURE_GPT5_1("gpt-5.1", AIProvider.AZURE_OPENAI), AZURE_GPT5_1_CHAT("gpt-5.1-chat", AIProvider.AZURE_OPENAI),
        AZURE_GPT5_2("gpt-5.2", AIProvider.AZURE_OPENAI), AZURE_GPT5_2_CHAT("gpt-5.2-chat", AIProvider.AZURE_OPENAI),
        // gpt-5-mini: version 2025-08-07
        AZURE_GPT5_MINI("gpt-5-mini", AIProvider.AZURE_OPENAI),

        // Auto-select: Special marker that resolves to actual model at runtime
        // Hard-pinned to the production default model/provider.
        AUTO_SELECT("gpt-5.2-chat", AIProvider.AZURE_OPENAI);

        private final String modelName;

        private final AIProvider provider;

        AIModel(String modelName, AIProvider provider) {
            this.modelName = modelName;
            this.provider = provider;
        }

        /**
         * Check if this is the AUTO_SELECT marker (not a real model)
         */
        public boolean isAutoSelect() {
            return this == AUTO_SELECT;
        }

        /**
         * Get the model name for API calls.
         */
        public String getModelName() {
            return modelName;
        }

        /**
         * Get the AI provider for this model.
         */
        public AIProvider getProvider() {
            return provider;
        }

        /**
         * Check if this model requires temperature to be set to 1 (default) Some models
         * like gpt-5-mini only support the default temperature value
         */
        public boolean requiresDefaultTemperature() {
            return List.of("gpt-5-mini", "gpt-5-nano", "gpt-5", "gpt-5.1", "gpt-5.1-chat", "gpt-5.2", "gpt-5.2-chat")
                .contains(this.modelName);
        }

        /**
         * Check if this model supports reasoning effort parameter Reasoning models like
         * gpt-5, gpt-4.1 support reasoning_effort configuration Values: "low" (minimal),
         * "medium", "high"
         */
        public boolean supportsReasoning() {
            return List
                .of("gpt-5", "gpt-5.1", "gpt-5.1-chat", "gpt-5.2", "gpt-5.2-chat", "gpt-5-mini", "gpt-5-nano",
                        "gpt-4.1", "gpt-4.1-mini")
                .contains(this.modelName);
        }

        /**
         * Parse model name back to enum (for response processing)
         */
        public static AIModel fromModelName(String modelName) {
            for (AIModel model : values()) {
                if (model.modelName != null && model.modelName.equals(modelName)) {
                    return model;
                }
            }
            return AUTO_SELECT; // fallback
        }

        /**
         * Parse enum from string name (case-insensitive)
         */
        public static AIModel fromString(String modelStr) {
            if (modelStr == null || modelStr.trim().isEmpty()) {
                return AUTO_SELECT;
            }

            try {
                return AIModel.valueOf(modelStr.toUpperCase());
            }
            catch (IllegalArgumentException e) {
                // Try to match by model name
                return fromModelName(modelStr);
            }
        }

        /**
         * Check if this model requires OpenRouter client
         * @deprecated Use getProvider() == AIProvider.OPENROUTER instead
         */
        @Deprecated(since = "1.1.0", forRemoval = false)
        public boolean requiresOpenRouter() {
            return provider == AIProvider.OPENROUTER;
        }

        /**
         * Check if this model requires Azure OpenAI client
         */
        public boolean requiresAzure() {
            return provider == AIProvider.AZURE_OPENAI;
        }

        /**
         * Check if this model uses standard OpenAI client
         */
        public boolean requiresOpenAI() {
            return provider == AIProvider.OPENAI;
        }

    }

    /**
     * Parameter definition for validation and UI generation
     */
    @Embeddable
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ParameterDefinition {

        private String name;

        private String displayName;

        private String description;

        private ParameterType type;

        private boolean required;

        private Object defaultValue;

        private String validation; // JSON schema or regex pattern

        private Set<String> allowedValues; // for enum-like parameters

    }

    /**
     * Parameter for template validation and execution
     */
    @Embeddable
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PromptParameter {

        @Column(name = "param_name")
        private String name;

        @Column(name = "param_display_name")
        private String displayName;

        @Column(name = "param_description")
        private String description;

        @Enumerated(EnumType.STRING)
        @Column(name = "param_type")
        private ParameterType type;

        @Column(name = "param_required")
        private boolean required;

        @Column(name = "param_default_value")
        private String defaultValue;

        @Column(name = "param_validation")
        private String validation;

    }

    /**
     * Parameter types for validation
     */
    public enum ParameterType {

        STRING, INTEGER, DECIMAL, BOOLEAN, DATE, JSON, FILE_URL, ENUM

    }

    /**
     * Usage metrics for analytics
     */
    @Embeddable
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PromptMetrics {

        @Builder.Default
        private Long executionCount = 0L;

        @Builder.Default
        private Long successCount = 0L;

        @Builder.Default
        private Double avgExecutionTime = 0.0;

        @Builder.Default
        private Double avgTokenUsage = 0.0;

        @Builder.Default
        private Double successRate = 1.0;

    }

    /**
     * Increment execution metrics
     */
    public void recordExecution(boolean success, long executionTimeMs, int tokenUsage) {
        this.metrics.executionCount++;
        if (success) {
            this.metrics.successCount++;
        }

        // Update running averages
        this.metrics.avgExecutionTime = updateAverage(this.metrics.avgExecutionTime, executionTimeMs,
                this.metrics.executionCount);
        this.metrics.avgTokenUsage = updateAverage(this.metrics.avgTokenUsage, tokenUsage, this.metrics.executionCount);
        this.metrics.successRate = (double) this.metrics.successCount / this.metrics.executionCount;
    }

    private double updateAverage(double currentAvg, double newValue, long count) {
        return ((currentAvg * (count - 1)) + newValue) / count;
    }

    /**
     * Check if template is ready for production use
     */
    public boolean isProductionReady() {
        return status == PromptStatus.ACTIVE && metrics.getSuccessRate() >= 0.95;
    }

    /**
     * Get display identifier for UI
     */
    public String getDisplayIdentifier() {
        return String.format("%s (v%d)", title, version);
    }

    // Convenience methods for backwards compatibility

    /**
     * Get the default AI model for this template
     */
    public AIModel getModel() {
        return defaultModel;
    }

    /**
     * Check if template is active
     */
    public boolean isActive() {
        return active != null && active;
    }

    /**
     * Get template version
     */
    public Integer getVersion() {
        return version;
    }

    /**
     * Get model configuration
     */
    public Map<String, Object> getModelConfig() {
        return modelConfig;
    }

    /**
     * Get output schema
     */
    public String getOutputSchema() {
        return outputSchema;
    }

    /**
     * Get the effective system prompt based on structure type
     * @return system prompt content, or null if not applicable
     */
    public String getEffectiveSystemPrompt() {
        if (promptStructure == PromptStructure.SPLIT) {
            return systemPrompt;
        }
        // For UNIFIED structure, system prompt is not separated
        return null;
    }

    /**
     * Get the effective user prompt based on structure type
     * @return user prompt content
     */
    public String getEffectiveUserPrompt() {
        if (promptStructure == PromptStructure.SPLIT) {
            return userPrompt;
        }
        // For UNIFIED structure, entire content is the user prompt
        return content;
    }

    /**
     * Check if this template uses split structure
     * @return true if using SPLIT structure (separate system/user prompts)
     */
    public boolean isSplitPrompt() {
        return promptStructure == PromptStructure.SPLIT;
    }

    /**
     * Check if this template uses unified structure (legacy)
     * @return true if using UNIFIED structure (single content field)
     */
    public boolean isUnifiedPrompt() {
        return promptStructure == null || promptStructure == PromptStructure.UNIFIED;
    }

}
