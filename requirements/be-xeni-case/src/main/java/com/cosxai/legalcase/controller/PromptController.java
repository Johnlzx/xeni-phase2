package com.cosxai.legalcase.controller;

import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.domain.prompt.PromptTemplate;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.dto.CaseTokenUsageRow;
import com.cosxai.legalcase.dto.PromptTemplateCreateRequest;
import com.cosxai.legalcase.dto.PromptTemplateUpdateRequest;
import com.cosxai.legalcase.service.FileProcessingService;
import com.cosxai.legalcase.service.prompt.PromptCommand;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.cosxai.legalcase.service.prompt.PromptResult;
import com.cosxai.legalcase.service.prompt.PromptTemplateService;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.tukaani.xz.lz.Matches;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;

/**
 * REST Controller for prompt management and execution Supports the prompt-oriented
 * programming interface
 */
@RestController
@RequestMapping({ "/prompts", "/api/legalcase/prompts" })
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Prompt Management", description = "APIs for prompt template management and execution")
@Hidden
public class PromptController {

    private final PromptTemplateService promptTemplateService;

    private final PromptExecutionService promptExecutionService;

    /**
     * Get all prompt templates
     */
    @GetMapping("/templates")
    @Operation(summary = "Get all prompt templates", description = "Retrieve all prompt templates with pagination")
    public ResponseEntity<Page<PromptTemplate>> getAllTemplates(
            @Parameter(description = "Page number") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size") @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size);
        Page<PromptTemplate> templates = promptTemplateService.getAllTemplates(pageable);
        return ResponseEntity.ok(templates);
    }

    /**
     * Get template by ID
     */
    @GetMapping("/templates/{id}")
    @Operation(summary = "Get template by ID", description = "Retrieve a specific template by ID")
    public ResponseEntity<PromptTemplate> getTemplateById(@PathVariable String id) {
        return promptTemplateService.getTemplateById(id)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Get template by name
     */
    @GetMapping("/templates/by-name/{name}")
    @Operation(summary = "Get template by name", description = "Retrieve a specific template by name")
    public ResponseEntity<PromptTemplate> getTemplateByName(@PathVariable String name) {
        return promptTemplateService.getTemplateByName(name)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Create a new template
     */
    @PostMapping("/templates")
    @Operation(summary = "Create prompt template",
            description = "Create a new prompt template with only modifiable fields")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Template created successfully",
                    content = @Content(schema = @Schema(implementation = PromptTemplate.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request data or validation errors"),
            @ApiResponse(responseCode = "409", description = "Template name already exists") })
    public ResponseEntity<PromptTemplate> createTemplate(
            @Valid @RequestBody PromptTemplateCreateRequest createRequest) {
        log.info("Creating new prompt template: {}", createRequest.getName());

        PromptTemplate created = promptTemplateService.createTemplate(createRequest);
        return ResponseEntity.ok(created);
    }

    /**
     * Update an existing template
     */
    @PutMapping("/templates/{id}")
    @Operation(summary = "Update prompt template",
            description = "Update an existing prompt template with only modifiable fields")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Template updated successfully",
                    content = @Content(schema = @Schema(implementation = PromptTemplate.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request data or validation errors"),
            @ApiResponse(responseCode = "404", description = "Template not found"),
            @ApiResponse(responseCode = "409", description = "Template name already exists") })
    public ResponseEntity<PromptTemplate> updateTemplate(@PathVariable String id,
            @Valid @RequestBody PromptTemplateUpdateRequest updateRequest) {

        log.info("Updating prompt template: {} with name: {}", id, updateRequest.getName());

        PromptTemplate updated = promptTemplateService.updateTemplate(id, updateRequest);
        return ResponseEntity.ok(updated);
    }

    /**
     * Delete a template
     */
    @DeleteMapping("/templates/{id}")
    @Operation(summary = "Delete prompt template", description = "Delete a prompt template")
    public ResponseEntity<Void> deleteTemplate(@PathVariable String id) {
        log.info("Deleting prompt template: {}", id);

        promptTemplateService.deleteTemplate(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Get template categories
     */
    @GetMapping("/templates/categories")
    @Operation(summary = "Get template categories", description = "Get summary of templates by category")
    public ResponseEntity<Map<PromptTemplate.PromptCategory, Long>> getCategories() {
        Map<PromptTemplate.PromptCategory, Long> categories = promptTemplateService.getCategorySummary();
        return ResponseEntity.ok(categories);
    }

    /**
     * Search templates
     */
    @GetMapping("/templates/search")
    @Operation(summary = "Search templates", description = "Search templates by keyword")
    public ResponseEntity<Page<PromptTemplate>> searchTemplates(@RequestParam String keyword,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {

        Pageable pageable = PageRequest.of(page, size);
        Page<PromptTemplate> templates = promptTemplateService.searchTemplates(keyword, pageable);
        return ResponseEntity.ok(templates);
    }

    /**
     * Get execution history
     */
    @GetMapping("/executions")
    @Operation(summary = "Get execution history", description = "Get prompt execution history")
    public ResponseEntity<List<PromptExecution>> getExecutions(@RequestParam(required = false) String templateName,
            @RequestParam(defaultValue = "50") int limit) {

        List<PromptExecution> executions;
        if (templateName != null) {
            executions = promptExecutionService.getExecutionsForTemplate(templateName, limit);
        }
        else {
            executions = promptExecutionService.getRecentFailedExecutions(limit);
        }

        return ResponseEntity.ok(executions);
    }

    /**
     * Get execution statistics
     */
    @GetMapping("/statistics")
    @Operation(summary = "Get execution statistics", description = "Get overall execution statistics")
    public ResponseEntity<Map<String, Object>> getStatistics() {
        Map<String, Object> statistics = promptExecutionService.getExecutionStatistics();
        return ResponseEntity.ok(statistics);
    }

    /**
     * Get dashboard metrics for real-time analytics
     */
    @GetMapping("/dashboard-metrics")
    @Operation(summary = "Get dashboard metrics", description = "Get real-time metrics for dashboard display")
    public ResponseEntity<Map<String, Object>> getDashboardMetrics(
            @Parameter(description = "Number of days to look back") @RequestParam(defaultValue = "7") int days) {
        log.info("Getting dashboard metrics for {} days", days);

        Map<String, Object> metrics = promptExecutionService.getDashboardMetrics(days);
        return ResponseEntity.ok(metrics);
    }

    /**
     * Daily token usage report grouped by provider+model
     */
    @GetMapping("/usage/daily")
    @Operation(summary = "Daily token usage report",
            description = "Get daily token usage grouped by provider and model")
    public ResponseEntity<List<CaseTokenUsageRow>> getDailyTokenUsageReport(
            @Parameter(description = "Number of days to look back") @RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(promptExecutionService.getDailyTokenUsageReport(days));
    }

    /**
     * Token usage for a specific case
     */
    @GetMapping("/usage/case/{caseId}")
    @Operation(summary = "Case token usage", description = "Get token usage for a specific case")
    public ResponseEntity<List<CaseTokenUsageRow>> getCaseTokenUsage(@PathVariable String caseId) {
        return ResponseEntity.ok(promptExecutionService.getCaseTokenUsage(caseId));
    }

    /**
     * Aggregated token usage by case
     */
    @GetMapping("/usage/cases")
    @Operation(summary = "Aggregated case token usage", description = "Get aggregated token usage by case")
    public ResponseEntity<List<CaseTokenUsageRow>> getAggregatedCaseTokenUsage(
            @Parameter(description = "Number of days to look back") @RequestParam(defaultValue = "30") int days) {
        return ResponseEntity.ok(promptExecutionService.getAggregatedCaseTokenUsage(days));
    }

    /**
     * Get template statistics
     */
    @GetMapping("/templates/{name}/statistics")
    @Operation(summary = "Get template statistics", description = "Get statistics for a specific template")
    public ResponseEntity<Map<String, Object>> getTemplateStatistics(@PathVariable String name) {
        Map<String, Object> statistics = promptTemplateService.getTemplateStatistics(name);
        return ResponseEntity.ok(statistics);
    }

    /**
     * Clone a template
     */
    @PostMapping("/templates/{id}/clone")
    @Operation(summary = "Clone template", description = "Create a copy of an existing template")
    public ResponseEntity<PromptTemplate> cloneTemplate(@PathVariable String id, @RequestBody CloneRequest request) {

        log.info("Cloning template: {} with new name: {}", id, request.getNewName());

        PromptTemplate cloned = promptTemplateService.cloneTemplate(id, request.getNewName());
        return ResponseEntity.ok(cloned);
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class CloneRequest {

        private String newName;

    }

}
