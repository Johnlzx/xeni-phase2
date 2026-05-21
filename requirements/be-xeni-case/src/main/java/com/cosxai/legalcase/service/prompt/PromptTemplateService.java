package com.cosxai.legalcase.service.prompt;

import com.cosxai.legalcase.domain.prompt.PromptTemplate;
import com.cosxai.legalcase.dto.PromptTemplateCreateRequest;
import com.cosxai.legalcase.dto.PromptTemplateUpdateRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Service interface for prompt template management Core service for prompt-oriented
 * programming architecture
 */
public interface PromptTemplateService {

    /**
     * Create a new prompt template
     */
    PromptTemplate createTemplate(PromptTemplate template);

    /**
     * Create a new prompt template using DTO (recommended)
     */
    PromptTemplate createTemplate(PromptTemplateCreateRequest createRequest);

    /**
     * Update an existing prompt template
     */
    PromptTemplate updateTemplate(String id, PromptTemplate template);

    /**
     * Update an existing prompt template using DTO (recommended)
     */
    PromptTemplate updateTemplate(String id, PromptTemplateUpdateRequest updateRequest);

    /**
     * Create a new version of an existing template
     */
    PromptTemplate createVersion(String templateId, PromptTemplate newVersion);

    /**
     * Get template by ID
     */
    Optional<PromptTemplate> getTemplateById(String id);

    /**
     * Get template by name (latest active version)
     */
    Optional<PromptTemplate> getTemplateByName(String name);

    /**
     * Get specific version of a template
     */
    Optional<PromptTemplate> getTemplateVersion(String name, Integer version);

    /**
     * Get all templates with pagination
     */
    Page<PromptTemplate> getAllTemplates(Pageable pageable);

    /**
     * Get templates by category
     */
    Page<PromptTemplate> getTemplatesByCategory(PromptTemplate.PromptCategory category, Pageable pageable);

    /**
     * Get templates by status
     */
    Page<PromptTemplate> getTemplatesByStatus(PromptTemplate.PromptStatus status, Pageable pageable);

    /**
     * Search templates by keyword
     */
    Page<PromptTemplate> searchTemplates(String keyword, Pageable pageable);

    /**
     * Get version history for a template
     */
    List<PromptTemplate> getVersionHistory(String templateName);

    /**
     * Activate a template (set status to ACTIVE)
     */
    PromptTemplate activateTemplate(String id);

    /**
     * Deactivate a template (set status to DEPRECATED)
     */
    PromptTemplate deactivateTemplate(String id);

    /**
     * Delete a template (soft delete by setting status to ARCHIVED)
     */
    void deleteTemplate(String id);

    /**
     * Validate template content and parameters
     */
    List<String> validateTemplate(PromptTemplate template);

    /**
     * Get template usage statistics
     */
    Map<String, Object> getTemplateStatistics(String templateName);

    /**
     * Get most used templates
     */
    List<PromptTemplate> getMostUsedTemplates(int limit);

    /**
     * Get templates with highest success rate
     */
    List<PromptTemplate> getHighestSuccessRateTemplates(int limit);

    /**
     * Find templates that need performance review
     */
    List<PromptTemplate> getTemplatesNeedingReview();

    /**
     * Import template from JSON
     */
    PromptTemplate importTemplate(String jsonContent);

    /**
     * Export template to JSON
     */
    String exportTemplate(String templateId);

    /**
     * Clone an existing template
     */
    PromptTemplate cloneTemplate(String sourceTemplateId, String newName);

    /**
     * Record template execution metrics
     */
    void recordExecution(String templateName, boolean success, long executionTimeMs, int tokenUsage);

    /**
     * Get templates created by user
     */
    List<PromptTemplate> getTemplatesByCreator(String createdBy);

    /**
     * Get recently updated templates
     */
    List<PromptTemplate> getRecentlyUpdatedTemplates(int limit);

    /**
     * Check if template name is available
     */
    boolean isTemplateNameAvailable(String name, String excludeId);

    /**
     * Get template categories summary
     */
    Map<PromptTemplate.PromptCategory, Long> getCategorySummary();

    /**
     * Get template status summary
     */
    Map<PromptTemplate.PromptStatus, Long> getStatusSummary();

}
