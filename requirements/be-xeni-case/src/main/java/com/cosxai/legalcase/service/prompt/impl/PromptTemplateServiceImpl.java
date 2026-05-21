package com.cosxai.legalcase.service.prompt.impl;

import com.cosxai.legalcase.domain.prompt.PromptTemplate;
import com.cosxai.legalcase.dto.PromptTemplateCreateRequest;
import com.cosxai.legalcase.dto.PromptTemplateUpdateRequest;
import com.cosxai.legalcase.repository.PromptTemplateRepository;
import com.cosxai.legalcase.service.prompt.PromptTemplateService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Implementation of PromptTemplateService for managing prompt templates Provides full
 * CRUD operations and business logic for prompt-oriented programming
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class PromptTemplateServiceImpl implements PromptTemplateService {

    private final PromptTemplateRepository promptTemplateRepository;

    private final ObjectMapper objectMapper;

    @Override
    public PromptTemplate createTemplate(PromptTemplate template) {
        log.info("Creating new prompt template: {}", template.getName());

        // Validate template before creation
        List<String> validationErrors = validateTemplate(template);
        if (!validationErrors.isEmpty()) {
            throw new IllegalArgumentException("Template validation failed: " + String.join(", ", validationErrors));
        }

        // Check for duplicate names
        if (promptTemplateRepository.findByName(template.getName()).isPresent()) {
            throw new IllegalArgumentException("Template with name '" + template.getName() + "' already exists");
        }

        // Set default values
        if (template.getStatus() == null) {
            template.setStatus(PromptTemplate.PromptStatus.DRAFT);
        }
        if (template.getVersion() == null) {
            template.setVersion(1);
        }
        if (template.getDefaultModel() == null) {
            template.setDefaultModel(PromptTemplate.AIModel.AUTO_SELECT);
        }

        // Auto-extract parameters from template content if not provided
        if (template.getParameterDefinitions().isEmpty()) {
            template.setParameterDefinitions(extractParametersFromTemplate(template));
        }

        PromptTemplate saved = promptTemplateRepository.save(template);
        log.info("Created prompt template with ID: {}", saved.getId());
        return saved;
    }

    @Override
    public PromptTemplate createTemplate(PromptTemplateCreateRequest createRequest) {
        log.info("Creating new prompt template from DTO: {}", createRequest.getName());

        // Build template from DTO
        PromptTemplate template = PromptTemplate.builder()
            .name(createRequest.getName())
            .title(createRequest.getTitle())
            .description(createRequest.getDescription())
            .content(createRequest.getContent())
            .systemPrompt(createRequest.getSystemPrompt())
            .userPrompt(createRequest.getUserPrompt())
            .promptStructure(createRequest.getPromptStructure())
            .category(createRequest.getCategory())
            .status(createRequest.getStatus() != null ? createRequest.getStatus() : PromptTemplate.PromptStatus.DRAFT)
            .defaultModel(createRequest.getDefaultModel() != null ? createRequest.getDefaultModel()
                    : PromptTemplate.AIModel.AUTO_SELECT)
            .modelConfig(createRequest.getModelConfig() != null ? createRequest.getModelConfig() : new HashMap<>())
            .parameterDefinitions(createRequest.getParameterDefinitions() != null
                    ? createRequest.getParameterDefinitions() : new HashMap<>())
            .outputSchema(createRequest.getOutputSchema())
            .metadata(createRequest.getMetadata() != null ? createRequest.getMetadata() : new HashMap<>())
            .active(createRequest.getActive() != null ? createRequest.getActive() : true)
            .version(1)
            .build();

        // Validate template before creation
        List<String> validationErrors = validateTemplate(template);
        if (!validationErrors.isEmpty()) {
            throw new IllegalArgumentException("Template validation failed: " + String.join(", ", validationErrors));
        }

        // Check for duplicate names
        if (promptTemplateRepository.findByName(template.getName()).isPresent()) {
            throw new IllegalArgumentException("Template with name '" + template.getName() + "' already exists");
        }

        // Auto-extract parameters from template content if not provided
        if (template.getParameterDefinitions().isEmpty()) {
            template.setParameterDefinitions(extractParametersFromTemplate(template));
        }

        PromptTemplate saved = promptTemplateRepository.save(template);
        log.info("Created prompt template from DTO with ID: {}", saved.getId());
        return saved;
    }

    @Override
    public PromptTemplate updateTemplate(String id, PromptTemplate template) {
        log.info("Updating prompt template: {}", id);

        PromptTemplate existing = promptTemplateRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Template not found: " + id));

        // Validate updated template
        List<String> validationErrors = validateTemplate(template);
        if (!validationErrors.isEmpty()) {
            throw new IllegalArgumentException("Template validation failed: " + String.join(", ", validationErrors));
        }

        // Check for name conflicts (excluding current template)
        if (!existing.getName().equals(template.getName())
                && promptTemplateRepository.existsByNameAndIdNot(template.getName(), id)) {
            throw new IllegalArgumentException("Template with name '" + template.getName() + "' already exists");
        }

        if (!hasMeaningfulChanges(existing, template)) {
            log.info("No changes detected for template {}, skipping update", id);
            return existing;
        }

        // Update fields
        existing.setName(template.getName());
        existing.setTitle(template.getTitle());
        existing.setDescription(template.getDescription());
        existing.setContent(template.getContent());
        existing.setSystemPrompt(template.getSystemPrompt());
        existing.setUserPrompt(template.getUserPrompt());
        existing.setPromptStructure(template.getPromptStructure());
        existing.setCategory(template.getCategory());
        existing.setDefaultModel(template.getDefaultModel());
        existing.setModelConfig(template.getModelConfig());
        existing.setParameterDefinitions(template.getParameterDefinitions());
        existing.setOutputSchema(template.getOutputSchema());
        existing.setMetadata(template.getMetadata());

        // Update status and active fields if provided
        if (template.getStatus() != null) {
            existing.setStatus(template.getStatus());
        }
        if (template.getActive() != null) {
            existing.setActive(template.getActive());
        }

        return promptTemplateRepository.save(existing);
    }

    @Override
    public PromptTemplate updateTemplate(String id, PromptTemplateUpdateRequest updateRequest) {
        log.info("Updating prompt template: {} with DTO", id);

        PromptTemplate existing = promptTemplateRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Template not found: " + id));

        // Create a temporary template for validation
        PromptTemplate tempTemplate = PromptTemplate.builder()
            .name(updateRequest.getName())
            .title(updateRequest.getTitle())
            .description(updateRequest.getDescription())
            .content(updateRequest.getContent())
            .category(updateRequest.getCategory())
            .defaultModel(updateRequest.getDefaultModel())
            .modelConfig(updateRequest.getModelConfig())
            .parameterDefinitions(updateRequest.getParameterDefinitions())
            .outputSchema(updateRequest.getOutputSchema())
            .metadata(updateRequest.getMetadata())
            .status(updateRequest.getStatus())
            .active(updateRequest.getActive())
            .build();

        // Validate updated template
        List<String> validationErrors = validateTemplate(tempTemplate);
        if (!validationErrors.isEmpty()) {
            throw new IllegalArgumentException("Template validation failed: " + String.join(", ", validationErrors));
        }

        // Check for name conflicts (excluding current template)
        if (!existing.getName().equals(updateRequest.getName())
                && promptTemplateRepository.existsByNameAndIdNot(updateRequest.getName(), id)) {
            throw new IllegalArgumentException("Template with name '" + updateRequest.getName() + "' already exists");
        }

        if (!hasMeaningfulChanges(existing, updateRequest)) {
            log.info("No changes detected for template {}, skipping update", id);
            return existing;
        }

        // Update only the fields from DTO
        existing.setName(updateRequest.getName());
        existing.setTitle(updateRequest.getTitle());
        existing.setDescription(updateRequest.getDescription());
        existing.setContent(updateRequest.getContent());
        if (updateRequest.getSystemPrompt() != null) {
            existing.setSystemPrompt(updateRequest.getSystemPrompt());
        }
        if (updateRequest.getUserPrompt() != null) {
            existing.setUserPrompt(updateRequest.getUserPrompt());
        }
        if (updateRequest.getPromptStructure() != null) {
            existing.setPromptStructure(updateRequest.getPromptStructure());
        }
        existing.setCategory(updateRequest.getCategory());
        if (updateRequest.getDefaultModel() != null) {
            existing.setDefaultModel(updateRequest.getDefaultModel());
        }
        if (updateRequest.getModelConfig() != null) {
            existing.setModelConfig(updateRequest.getModelConfig());
        }
        if (updateRequest.getParameterDefinitions() != null) {
            existing.setParameterDefinitions(updateRequest.getParameterDefinitions());
        }
        if (updateRequest.getOutputSchema() != null) {
            existing.setOutputSchema(updateRequest.getOutputSchema());
        }
        if (updateRequest.getMetadata() != null) {
            existing.setMetadata(updateRequest.getMetadata());
        }
        if (updateRequest.getStatus() != null) {
            existing.setStatus(updateRequest.getStatus());
        }
        if (updateRequest.getActive() != null) {
            existing.setActive(updateRequest.getActive());
        }

        // Auto-extract parameters if content changed and no explicit parameters provided
        boolean contentChanged = !Objects.equals(existing.getContent(), updateRequest.getContent());
        boolean systemPromptChanged = !Objects.equals(existing.getSystemPrompt(), updateRequest.getSystemPrompt());
        boolean userPromptChanged = !Objects.equals(existing.getUserPrompt(), updateRequest.getUserPrompt());

        if ((contentChanged || systemPromptChanged || userPromptChanged)
                && (updateRequest.getParameterDefinitions() == null
                        || updateRequest.getParameterDefinitions().isEmpty())) {
            existing.setParameterDefinitions(extractParametersFromTemplate(existing));
        }

        log.info("Successfully updated template: {} -> {}", id, updateRequest.getName());
        return promptTemplateRepository.save(existing);
    }

    @Override
    public PromptTemplate createVersion(String templateId, PromptTemplate newVersion) {
        log.info("Creating new version for template: {}", templateId);

        PromptTemplate parentTemplate = promptTemplateRepository.findById(templateId)
            .orElseThrow(() -> new IllegalArgumentException("Parent template not found: " + templateId));

        // Set version information
        newVersion.setParentTemplateId(templateId);
        newVersion.setName(parentTemplate.getName());
        newVersion.setVersion(parentTemplate.getVersion() + 1);
        newVersion.setStatus(PromptTemplate.PromptStatus.DRAFT);

        return promptTemplateRepository.save(newVersion);
    }

    @Override
    public Optional<PromptTemplate> getTemplateById(String id) {
        return promptTemplateRepository.findById(id);
    }

    @Override
    public Optional<PromptTemplate> getTemplateByName(String name) {
        return promptTemplateRepository.findLatestActiveVersion(name);
    }

    @Override
    public Optional<PromptTemplate> getTemplateVersion(String name, Integer version) {
        List<PromptTemplate> versions = promptTemplateRepository.findVersionHistory(null, name);
        return versions.stream().filter(t -> t.getVersion().equals(version)).findFirst();
    }

    @Override
    public Page<PromptTemplate> getAllTemplates(Pageable pageable) {
        return promptTemplateRepository.findAll(pageable);
    }

    @Override
    public Page<PromptTemplate> getTemplatesByCategory(PromptTemplate.PromptCategory category, Pageable pageable) {
        return promptTemplateRepository.findByCategory(category, pageable);
    }

    @Override
    public Page<PromptTemplate> getTemplatesByStatus(PromptTemplate.PromptStatus status, Pageable pageable) {
        return promptTemplateRepository.findByStatus(status, pageable);
    }

    @Override
    public Page<PromptTemplate> searchTemplates(String keyword, Pageable pageable) {
        return promptTemplateRepository.searchByKeyword(keyword, pageable);
    }

    @Override
    public List<PromptTemplate> getVersionHistory(String templateName) {
        return promptTemplateRepository.findVersionHistory(null, templateName);
    }

    @Override
    public PromptTemplate activateTemplate(String id) {
        log.info("Activating template: {}", id);

        PromptTemplate template = promptTemplateRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Template not found: " + id));

        template.setStatus(PromptTemplate.PromptStatus.ACTIVE);
        return promptTemplateRepository.save(template);
    }

    @Override
    public PromptTemplate deactivateTemplate(String id) {
        log.info("Deactivating template: {}", id);

        PromptTemplate template = promptTemplateRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Template not found: " + id));

        template.setStatus(PromptTemplate.PromptStatus.DEPRECATED);
        return promptTemplateRepository.save(template);
    }

    @Override
    public void deleteTemplate(String id) {
        log.info("Deleting template: {}", id);

        PromptTemplate template = promptTemplateRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Template not found: " + id));

        template.setStatus(PromptTemplate.PromptStatus.ARCHIVED);
        promptTemplateRepository.save(template);
    }

    @Override
    public List<String> validateTemplate(PromptTemplate template) {
        List<String> errors = new ArrayList<>();

        // Basic validation
        if (template.getName() == null || template.getName().trim().isEmpty()) {
            errors.add("Template name is required");
        }
        if (template.getTitle() == null || template.getTitle().trim().isEmpty()) {
            errors.add("Template title is required");
        }
        if (template.getCategory() == null) {
            errors.add("Template category is required");
        }

        // Validate based on prompt structure
        PromptTemplate.PromptStructure structure = template.getPromptStructure();
        if (structure == null) {
            structure = PromptTemplate.PromptStructure.UNIFIED; // Default to UNIFIED
        }

        if (structure == PromptTemplate.PromptStructure.SPLIT) {
            // For SPLIT structure, both systemPrompt and userPrompt are required
            if (template.getSystemPrompt() == null || template.getSystemPrompt().trim().isEmpty()) {
                errors.add("System prompt is required for SPLIT structure");
            }
            if (template.getUserPrompt() == null || template.getUserPrompt().trim().isEmpty()) {
                errors.add("User prompt is required for SPLIT structure");
            }

            // Validate both prompts for syntax errors
            if (template.getSystemPrompt() != null) {
                try {
                    validateTemplateContent(template.getSystemPrompt());
                }
                catch (Exception e) {
                    errors.add("System prompt syntax error: " + e.getMessage());
                }
            }
            if (template.getUserPrompt() != null) {
                try {
                    validateTemplateContent(template.getUserPrompt());
                }
                catch (Exception e) {
                    errors.add("User prompt syntax error: " + e.getMessage());
                }
            }
        }
        else {
            // For UNIFIED structure, content is required
            if (template.getContent() == null || template.getContent().trim().isEmpty()) {
                errors.add("Template content is required for UNIFIED structure");
            }

            // Validate template content for syntax errors
            if (template.getContent() != null) {
                try {
                    validateTemplateContent(template.getContent());
                }
                catch (Exception e) {
                    errors.add("Template content syntax error: " + e.getMessage());
                }
            }
        }

        // Validate parameter definitions
        if (template.getParameterDefinitions() != null) {
            for (Map.Entry<String, PromptTemplate.ParameterDefinition> entry : template.getParameterDefinitions()
                .entrySet()) {
                PromptTemplate.ParameterDefinition paramDef = entry.getValue();
                if (paramDef.getName() == null || paramDef.getName().trim().isEmpty()) {
                    errors.add("Parameter definition missing name: " + entry.getKey());
                }
                if (paramDef.getType() == null) {
                    errors.add("Parameter definition missing type: " + entry.getKey());
                }
            }
        }

        return errors;
    }

    @Override
    public Map<String, Object> getTemplateStatistics(String templateName) {
        Optional<PromptTemplate> template = getTemplateByName(templateName);
        if (template.isEmpty()) {
            return Collections.emptyMap();
        }

        PromptTemplate.PromptMetrics metrics = template.get().getMetrics();
        Map<String, Object> stats = new HashMap<>();
        stats.put("executionCount", metrics.getExecutionCount());
        stats.put("successCount", metrics.getSuccessCount());
        stats.put("successRate", metrics.getSuccessRate());
        stats.put("avgExecutionTime", metrics.getAvgExecutionTime());
        stats.put("avgTokenUsage", metrics.getAvgTokenUsage());

        return stats;
    }

    @Override
    public List<PromptTemplate> getMostUsedTemplates(int limit) {
        Pageable pageable = PageRequest.of(0, limit);
        return promptTemplateRepository.findMostUsedTemplates(pageable);
    }

    @Override
    public List<PromptTemplate> getHighestSuccessRateTemplates(int limit) {
        Pageable pageable = PageRequest.of(0, limit);
        return promptTemplateRepository.findHighestSuccessRateTemplates(pageable);
    }

    @Override
    public List<PromptTemplate> getTemplatesNeedingReview() {
        return promptTemplateRepository.findTemplatesNeedingReview(100L, 0.8);
    }

    @Override
    public PromptTemplate importTemplate(String jsonContent) {
        log.info("Importing template from JSON");

        try {
            PromptTemplate template = objectMapper.readValue(jsonContent, PromptTemplate.class);
            return createTemplate(template);
        }
        catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid JSON format: " + e.getMessage());
        }
    }

    @Override
    public String exportTemplate(String templateId) {
        PromptTemplate template = promptTemplateRepository.findById(templateId)
            .orElseThrow(() -> new IllegalArgumentException("Template not found: " + templateId));

        try {
            return objectMapper.writeValueAsString(template);
        }
        catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to export template: " + e.getMessage());
        }
    }

    @Override
    public PromptTemplate cloneTemplate(String sourceTemplateId, String newName) {
        log.info("Cloning template {} to {}", sourceTemplateId, newName);

        PromptTemplate source = promptTemplateRepository.findById(sourceTemplateId)
            .orElseThrow(() -> new IllegalArgumentException("Source template not found: " + sourceTemplateId));

        PromptTemplate clone = PromptTemplate.builder()
            .name(newName)
            .title(source.getTitle() + " (Copy)")
            .description(source.getDescription())
            .content(source.getContent())
            .systemPrompt(source.getSystemPrompt())
            .userPrompt(source.getUserPrompt())
            .promptStructure(source.getPromptStructure())
            .category(source.getCategory())
            .status(PromptTemplate.PromptStatus.DRAFT)
            .version(1)
            .defaultModel(source.getDefaultModel())
            .modelConfig(new HashMap<>(source.getModelConfig()))
            .parameterDefinitions(new HashMap<>(source.getParameterDefinitions()))
            .outputSchema(source.getOutputSchema())
            .metadata(new HashMap<>(source.getMetadata()))
            .build();

        return promptTemplateRepository.save(clone);
    }

    @Override
    public void recordExecution(String templateName, boolean success, long executionTimeMs, int tokenUsage) {
        // TEMPORARILY DISABLED: Blocking all recordExecution calls to prevent database
        // deadlock
        // TODO: Re-enable with REQUIRES_NEW transaction propagation to fix deadlock issue
        // See: https://github.com/your-org/your-repo/issues/XXX
        log.debug("recordExecution disabled - template: {}, success: {}, duration: {}ms, tokens: {}", templateName,
                success, executionTimeMs, tokenUsage);
        return;

        // Original code (disabled):
        // Optional<PromptTemplate> templateOpt = getTemplateByName(templateName);
        // if (templateOpt.isPresent()) {
        // PromptTemplate template = templateOpt.get();
        // template.recordExecution(success, executionTimeMs, tokenUsage);
        // promptTemplateRepository.save(template);
        // }
    }

    @Override
    public List<PromptTemplate> getTemplatesByCreator(String createdBy) {
        return promptTemplateRepository.findByCreatedByOrderByCreatedAtDesc(createdBy);
    }

    @Override
    public List<PromptTemplate> getRecentlyUpdatedTemplates(int limit) {
        Pageable pageable = PageRequest.of(0, limit);
        return promptTemplateRepository.findRecentlyUpdated(pageable);
    }

    @Override
    public boolean isTemplateNameAvailable(String name, String excludeId) {
        if (excludeId != null) {
            return !promptTemplateRepository.existsByNameAndIdNot(name, excludeId);
        }
        else {
            return !promptTemplateRepository.findByName(name).isPresent();
        }
    }

    @Override
    public Map<PromptTemplate.PromptCategory, Long> getCategorySummary() {
        Map<PromptTemplate.PromptCategory, Long> summary = new HashMap<>();
        for (PromptTemplate.PromptCategory category : PromptTemplate.PromptCategory.values()) {
            summary.put(category, promptTemplateRepository.countByCategory(category));
        }
        return summary;
    }

    @Override
    public Map<PromptTemplate.PromptStatus, Long> getStatusSummary() {
        Map<PromptTemplate.PromptStatus, Long> summary = new HashMap<>();
        for (PromptTemplate.PromptStatus status : PromptTemplate.PromptStatus.values()) {
            summary.put(status, promptTemplateRepository.countByStatus(status));
        }
        return summary;
    }

    /**
     * Extract parameter placeholders from template based on structure type Supports
     * {{parameter}} syntax
     */
    private Map<String, PromptTemplate.ParameterDefinition> extractParametersFromTemplate(PromptTemplate template) {
        Map<String, PromptTemplate.ParameterDefinition> parameters = new HashMap<>();

        // Extract from appropriate content based on structure
        if (template.isSplitPrompt()) {
            // Extract from both system and user prompts
            if (template.getSystemPrompt() != null) {
                extractParametersFromContent(template.getSystemPrompt(), parameters);
            }
            if (template.getUserPrompt() != null) {
                extractParametersFromContent(template.getUserPrompt(), parameters);
            }
        }
        else {
            // Extract from unified content
            if (template.getContent() != null) {
                extractParametersFromContent(template.getContent(), parameters);
            }
        }

        return parameters;
    }

    /**
     * Extract parameter placeholders from content string Supports {{parameter}} syntax
     */
    private void extractParametersFromContent(String content,
            Map<String, PromptTemplate.ParameterDefinition> parameters) {
        // Pattern to match {{parameter}}
        Pattern pattern = Pattern.compile("\\{\\{([a-zA-Z_][a-zA-Z0-9_]*)\\}\\}");
        Matcher matcher = pattern.matcher(content);

        while (matcher.find()) {
            String paramName = matcher.group(1);
            if (!parameters.containsKey(paramName)) {
                PromptTemplate.ParameterDefinition paramDef = PromptTemplate.ParameterDefinition.builder()
                    .name(paramName)
                    .displayName(paramName)
                    .description("Auto-extracted parameter")
                    .type(PromptTemplate.ParameterType.STRING)
                    .required(true)
                    .build();
                parameters.put(paramName, paramDef);
            }
        }
    }

    /**
     * Validate template content for syntax errors
     */
    private void validateTemplateContent(String content) {
        // Check for unmatched braces
        int openBraces = 0;
        for (char c : content.toCharArray()) {
            if (c == '{') {
                openBraces++;
            }
            else if (c == '}') {
                openBraces--;
                if (openBraces < 0) {
                    throw new IllegalArgumentException("Unmatched closing brace '}'");
                }
            }
        }
        if (openBraces > 0) {
            throw new IllegalArgumentException("Unmatched opening brace '{'");
        }

        // Additional validation can be added here
    }

    private Map<String, Object> ensureMetadata(PromptTemplate template) {
        Map<String, Object> metadata = template.getMetadata();
        if (metadata == null) {
            metadata = new HashMap<>();
            template.setMetadata(metadata);
        }
        return metadata;
    }

    private boolean hasMeaningfulChanges(PromptTemplate existing, PromptTemplate candidate) {
        if (candidate == null) {
            return false;
        }
        if (!Objects.equals(existing.getName(), candidate.getName())) {
            return true;
        }
        if (!Objects.equals(existing.getTitle(), candidate.getTitle())) {
            return true;
        }
        if (!Objects.equals(existing.getDescription(), candidate.getDescription())) {
            return true;
        }
        if (!Objects.equals(existing.getContent(), candidate.getContent())) {
            return true;
        }
        if (!Objects.equals(existing.getSystemPrompt(), candidate.getSystemPrompt())) {
            return true;
        }
        if (!Objects.equals(existing.getUserPrompt(), candidate.getUserPrompt())) {
            return true;
        }
        if (!Objects.equals(existing.getPromptStructure(), candidate.getPromptStructure())) {
            return true;
        }
        if (!Objects.equals(existing.getCategory(), candidate.getCategory())) {
            return true;
        }
        if (!Objects.equals(existing.getDefaultModel(), candidate.getDefaultModel())) {
            return true;
        }
        if (!Objects.equals(safeMap(existing.getModelConfig()), safeMap(candidate.getModelConfig()))) {
            return true;
        }
        if (!Objects.equals(safeMap(existing.getParameterDefinitions()),
                safeMap(candidate.getParameterDefinitions()))) {
            return true;
        }
        if (!Objects.equals(existing.getOutputSchema(), candidate.getOutputSchema())) {
            return true;
        }
        if (!Objects.equals(safeMap(existing.getMetadata()), safeMap(candidate.getMetadata()))) {
            return true;
        }
        if (!Objects.equals(existing.getStatus(), candidate.getStatus())) {
            return true;
        }
        return !Objects.equals(existing.getActive(), candidate.getActive());
    }

    private boolean hasMeaningfulChanges(PromptTemplate existing, PromptTemplateUpdateRequest request) {
        if (request == null) {
            return false;
        }
        if (request.getName() != null && !Objects.equals(existing.getName(), request.getName())) {
            return true;
        }
        if (request.getTitle() != null && !Objects.equals(existing.getTitle(), request.getTitle())) {
            return true;
        }
        if (request.getDescription() != null && !Objects.equals(existing.getDescription(), request.getDescription())) {
            return true;
        }
        if (request.getContent() != null && !Objects.equals(existing.getContent(), request.getContent())) {
            return true;
        }
        if (request.getSystemPrompt() != null
                && !Objects.equals(existing.getSystemPrompt(), request.getSystemPrompt())) {
            return true;
        }
        if (request.getUserPrompt() != null && !Objects.equals(existing.getUserPrompt(), request.getUserPrompt())) {
            return true;
        }
        if (request.getPromptStructure() != null
                && !Objects.equals(existing.getPromptStructure(), request.getPromptStructure())) {
            return true;
        }
        if (request.getCategory() != null && !Objects.equals(existing.getCategory(), request.getCategory())) {
            return true;
        }
        if (request.getDefaultModel() != null
                && !Objects.equals(existing.getDefaultModel(), request.getDefaultModel())) {
            return true;
        }
        if (request.getModelConfig() != null
                && !Objects.equals(safeMap(existing.getModelConfig()), safeMap(request.getModelConfig()))) {
            return true;
        }
        if (request.getParameterDefinitions() != null && !Objects.equals(safeMap(existing.getParameterDefinitions()),
                safeMap(request.getParameterDefinitions()))) {
            return true;
        }
        if (request.getOutputSchema() != null
                && !Objects.equals(existing.getOutputSchema(), request.getOutputSchema())) {
            return true;
        }
        if (request.getMetadata() != null
                && !Objects.equals(safeMap(existing.getMetadata()), safeMap(request.getMetadata()))) {
            return true;
        }
        if (request.getStatus() != null && !Objects.equals(existing.getStatus(), request.getStatus())) {
            return true;
        }
        return request.getActive() != null && !Objects.equals(existing.getActive(), request.getActive());
    }

    private Map<?, ?> safeMap(Map<?, ?> map) {
        return map == null ? Map.of() : map;
    }

}
