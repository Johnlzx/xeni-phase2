package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.domain.prompt.PromptTemplate;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashMap;
import java.util.Map;

/**
 * DTO for creating new prompt templates Contains only business-modifiable fields,
 * excluding system-managed fields
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PromptTemplateCreateRequest {

    /**
     * Unique template name (business identifier)
     */
    @NotBlank(message = "Template name is required")
    @Size(min = 1, max = 100, message = "Template name must be between 1 and 100 characters")
    private String name;

    /**
     * Display title for UI
     */
    @NotBlank(message = "Template title is required")
    @Size(min = 1, max = 200, message = "Template title must be between 1 and 200 characters")
    private String title;

    /**
     * Template description and usage instructions
     */
    @Size(max = 1000, message = "Description must not exceed 1000 characters")
    private String description;

    /**
     * Template content with parameter placeholders (for UNIFIED structure)
     */
    private String content;

    /**
     * System prompt - defines role, capabilities, and universal rules (for SPLIT
     * structure)
     */
    private String systemPrompt;

    /**
     * User prompt - defines specific task and inputs (for SPLIT structure)
     */
    private String userPrompt;

    /**
     * Prompt structure type (UNIFIED or SPLIT) (optional, defaults to UNIFIED)
     */
    @Builder.Default
    private PromptTemplate.PromptStructure promptStructure = PromptTemplate.PromptStructure.UNIFIED;

    /**
     * Template category for organization
     */
    @NotNull(message = "Template category is required")
    private PromptTemplate.PromptCategory category;

    /**
     * Template status for lifecycle management (optional, defaults to DRAFT)
     */
    private PromptTemplate.PromptStatus status;

    /**
     * Default AI model for this template (optional, defaults to AUTO_SELECT)
     */
    private PromptTemplate.AIModel defaultModel;

    /**
     * Model configuration (temperature, max_tokens, etc.)
     */
    @Builder.Default
    private Map<String, Object> modelConfig = new HashMap<>();

    /**
     * Parameter definitions with types and validation rules
     */
    @Builder.Default
    private Map<String, PromptTemplate.ParameterDefinition> parameterDefinitions = new HashMap<>();

    /**
     * Expected output format specification
     */
    private String outputSchema;

    /**
     * Additional metadata for extensibility
     */
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();

    /**
     * Whether this template is active/enabled (optional, defaults to true)
     */
    private Boolean active;

}
