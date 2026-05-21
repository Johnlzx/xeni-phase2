package com.cosxai.legalcase.controller;

import com.cosxai.legalcase.dto.*;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.service.LegalRuleService;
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
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

/**
 * REST Controller for Legal Rule management Provides endpoints for CRUD operations,
 * validation, and rule processing
 */
@RestController
@RequestMapping({ "/legal-rules", "/api/legalcase/legal-rules" })
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Legal Rules", description = "Legal rule management API for validation and compliance")
@Hidden
public class LegalRuleController {

    private final LegalRuleService legalRuleService;

    /**
     * Create a new legal rule
     */
    @PostMapping
    @Operation(summary = "Create a new legal rule",
            description = "Creates a new legal rule with validation conditions and applicability criteria")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Legal rule created successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LegalRuleResponse.class)) }),
            @ApiResponse(responseCode = "400", description = "Invalid input - validation errors"),
            @ApiResponse(responseCode = "500", description = "Internal server error") })
    public ResponseEntity<LegalRuleResponse> createLegalRule(@io.swagger.v3.oas.annotations.parameters.RequestBody(
            description = "Legal rule creation details", required = true, content = @Content(schema = @Schema(
                    implementation = LegalRuleRequest.class))) @Valid @RequestBody LegalRuleRequest request) {

        log.info("Received request to create legal rule: {}", request.getRuleTitle());

        LegalRuleResponse response = legalRuleService.createLegalRule(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Update an existing legal rule
     */
    @PutMapping("/{id}")
    @Operation(summary = "Update an existing legal rule",
            description = "Updates an existing legal rule with new validation conditions and criteria")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Legal rule updated successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LegalRuleResponse.class)) }),
            @ApiResponse(responseCode = "404", description = "Legal rule not found"),
            @ApiResponse(responseCode = "400", description = "Invalid input - validation errors"),
            @ApiResponse(responseCode = "500", description = "Internal server error") })
    public ResponseEntity<LegalRuleResponse> updateLegalRule(
            @Parameter(description = "Legal rule ID", required = true,
                    example = "rule-123-uuid") @PathVariable String id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Legal rule update details",
                    required = true, content = @Content(schema = @Schema(
                            implementation = LegalRuleRequest.class))) @Valid @RequestBody LegalRuleRequest request) {

        log.info("Received request to update legal rule with ID: {}", id);

        LegalRuleResponse response = legalRuleService.updateLegalRule(id, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Get legal rule by ID
     */
    @GetMapping("/{id}")
    @Operation(summary = "Get legal rule by ID",
            description = "Retrieves a specific legal rule by its unique identifier")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Legal rule found",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LegalRuleResponse.class)) }),
            @ApiResponse(responseCode = "404", description = "Legal rule not found"),
            @ApiResponse(responseCode = "500", description = "Internal server error") })
    public ResponseEntity<LegalRuleResponse> getLegalRule(@Parameter(description = "Legal rule ID", required = true,
            example = "rule-123-uuid") @PathVariable String id) {

        log.debug("Getting legal rule by ID: {}", id);

        Optional<LegalRuleResponse> response = legalRuleService.getLegalRuleById(id);
        return response.map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    /**
     * Delete legal rule by ID
     */
    @DeleteMapping("/{id}")
    @Operation(summary = "Delete legal rule", description = "Deletes a legal rule by its unique identifier")
    @ApiResponses(value = { @ApiResponse(responseCode = "204", description = "Legal rule deleted successfully"),
            @ApiResponse(responseCode = "404", description = "Legal rule not found"),
            @ApiResponse(responseCode = "500", description = "Internal server error") })
    public ResponseEntity<Void> deleteLegalRule(@Parameter(description = "Legal rule ID", required = true,
            example = "rule-123-uuid") @PathVariable String id) {

        log.info("Deleting legal rule with ID: {}", id);

        legalRuleService.deleteLegalRule(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Get all legal rules with pagination and search
     */
    @GetMapping
    @Operation(summary = "Search legal rules",
            description = "Retrieves legal rules with optional search and filtering capabilities")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Legal rules retrieved successfully",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters"),
            @ApiResponse(responseCode = "500", description = "Internal server error") })
    public ResponseEntity<Page<LegalRuleResponse>> searchLegalRules(
            @Parameter(description = "Search term to filter rules by title or description",
                    example = "passport validity") @RequestParam(value = "keyWord", required = false) String searchTerm,

            @Parameter(description = "Category filter",
                    example = "DOCUMENT_REQUIREMENTS") @RequestParam(required = false) LegalRuleCategory category,

            @Parameter(description = "Severity filter",
                    example = "CRITICAL") @RequestParam(required = false) ValidationSeverity severity,

            @Parameter(description = "Active status filter",
                    example = "true") @RequestParam(required = false) Boolean isActive,

            @Parameter(description = "Country code filter",
                    example = "US") @RequestParam(required = false) String country,

            @Parameter(description = "Page number (zero-based)",
                    example = "0") @RequestParam(defaultValue = "0") int page,

            @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size,

            @Parameter(description = "Sort direction (ASC/DESC)",
                    example = "DESC") @RequestParam(defaultValue = "DESC") String sortDirection,

            @Parameter(description = "Sort field",
                    example = "createdAt") @RequestParam(defaultValue = "createdAt") String sortField) {

        log.debug("Searching legal rules with filters - term: {}, category: {}, severity: {}, active: {}, country: {}",
                searchTerm, category, severity, isActive, country);

        Sort sort = Sort.by(Sort.Direction.fromString(sortDirection), sortField);
        Pageable pageable = PageRequest.of(page, size, sort);

        Page<LegalRuleResponse> response = legalRuleService.searchLegalRules(searchTerm, category, severity, isActive,
                country, pageable);

        return ResponseEntity.ok(response);
    }

    /**
     * Get legal rules by category
     */
    @GetMapping("/category/{category}")
    @Operation(summary = "Get legal rules by category",
            description = "Retrieves legal rules filtered by specific category")
    @ApiResponses(value = { @ApiResponse(responseCode = "200", description = "Legal rules retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid category"),
            @ApiResponse(responseCode = "500", description = "Internal server error") })
    public ResponseEntity<Page<LegalRuleResponse>> getLegalRulesByCategory(
            @Parameter(description = "Legal rule category", required = true,
                    example = "DOCUMENT_REQUIREMENTS") @PathVariable LegalRuleCategory category,

            @Parameter(description = "Page number (zero-based)",
                    example = "0") @RequestParam(defaultValue = "0") int page,

            @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size) {

        log.debug("Getting legal rules by category: {}", category);

        Pageable pageable = PageRequest.of(page, size);
        Page<LegalRuleResponse> response = legalRuleService.getLegalRulesByCategory(category, pageable);

        return ResponseEntity.ok(response);
    }

    /**
     * Get legal rules by severity
     */
    @GetMapping("/severity/{severity}")
    @Operation(summary = "Get legal rules by severity",
            description = "Retrieves legal rules filtered by specific severity level")
    public ResponseEntity<Page<LegalRuleResponse>> getLegalRulesBySeverity(
            @Parameter(description = "Validation severity", required = true,
                    example = "CRITICAL") @PathVariable ValidationSeverity severity,

            @Parameter(description = "Page number (zero-based)",
                    example = "0") @RequestParam(defaultValue = "0") int page,

            @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size) {

        log.debug("Getting legal rules by severity: {}", severity);

        Pageable pageable = PageRequest.of(page, size);
        Page<LegalRuleResponse> response = legalRuleService.getLegalRulesBySeverity(severity, pageable);

        return ResponseEntity.ok(response);
    }

    /**
     * Get active legal rules
     */
    @GetMapping("/active")
    @Operation(summary = "Get active legal rules", description = "Retrieves all currently active legal rules")
    public ResponseEntity<Page<LegalRuleResponse>> getActiveLegalRules(
            @Parameter(description = "Page number (zero-based)",
                    example = "0") @RequestParam(defaultValue = "0") int page,

            @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size) {

        log.debug("Getting active legal rules");

        Pageable pageable = PageRequest.of(page, size);
        Page<LegalRuleResponse> response = legalRuleService.getActiveLegalRules(pageable);

        return ResponseEntity.ok(response);
    }

    /**
     * Get currently valid legal rules
     */
    @GetMapping("/valid")
    @Operation(summary = "Get currently valid legal rules",
            description = "Retrieves legal rules that are currently active and within their effective date range")
    public ResponseEntity<Page<LegalRuleResponse>> getCurrentlyValidRules(
            @Parameter(description = "Page number (zero-based)",
                    example = "0") @RequestParam(defaultValue = "0") int page,

            @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size) {

        log.debug("Getting currently valid legal rules");

        Pageable pageable = PageRequest.of(page, size);
        Page<LegalRuleResponse> response = legalRuleService.getCurrentlyValidRules(pageable);

        return ResponseEntity.ok(response);
    }

    /**
     * Get applicable legal rules for specific context
     */
    @GetMapping("/applicable")
    @Operation(summary = "Get applicable legal rules",
            description = "Retrieves legal rules applicable to specific country and visa type")
    public ResponseEntity<List<LegalRuleResponse>> getApplicableRules(
            @Parameter(description = "Country code", required = true, example = "US") @RequestParam String country,

            @Parameter(description = "Visa type", required = true,
                    example = "SKILLED_WORKER") @RequestParam String visaType) {

        log.debug("Getting applicable rules for country: {} and visa type: {}", country, visaType);

        List<LegalRuleResponse> response = legalRuleService.getApplicableRules(country, visaType);
        return ResponseEntity.ok(response);
    }

    /**
     * Validate data against a specific legal rule
     */
    @PostMapping("/{id}/validate")
    @Operation(summary = "Validate data against a legal rule",
            description = "Validates provided data against a specific legal rule and returns validation results")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Validation completed successfully",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "404", description = "Legal rule not found"),
            @ApiResponse(responseCode = "400", description = "Invalid validation request"),
            @ApiResponse(responseCode = "500", description = "Validation failed") })
    public ResponseEntity<List<LegalRuleValidationResponse>> validateAgainstRule(
            @Parameter(description = "Legal rule ID", required = true,
                    example = "rule-123-uuid") @PathVariable String id,

            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Validation request with test data",
                    required = true, content = @Content(schema = @Schema(
                            implementation = LegalRuleValidationRequest.class))) @Valid @RequestBody LegalRuleValidationRequest request) {

        log.info("Validating data against legal rule: {}", id);

        List<LegalRuleValidationResponse> response = legalRuleService.validateAgainstRule(id, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Validate data against all applicable rules
     */
    @PostMapping("/validate")
    @Operation(summary = "Validate data against applicable rules",
            description = "Validates provided data against all applicable legal rules for specific context")
    public ResponseEntity<List<LegalRuleValidationResponse>> validateAgainstApplicableRules(
            @Parameter(description = "Country code", required = true, example = "US") @RequestParam String country,

            @Parameter(description = "Visa type", required = true,
                    example = "SKILLED_WORKER") @RequestParam String visaType,

            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Validation request with test data",
                    required = true, content = @Content(schema = @Schema(
                            implementation = LegalRuleValidationRequest.class))) @Valid @RequestBody LegalRuleValidationRequest request) {

        log.info("Validating data against applicable rules for country: {} and visa type: {}", country, visaType);

        List<LegalRuleValidationResponse> response = legalRuleService.validateAgainstApplicableRules(country, visaType,
                request);
        return ResponseEntity.ok(response);
    }

    /**
     * Get legal rule statistics
     */
    @GetMapping("/statistics")
    @Operation(summary = "Get legal rule statistics",
            description = "Retrieves comprehensive statistics about legal rules in the system")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Statistics retrieved successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LegalRuleStatisticsResponse.class)) }),
            @ApiResponse(responseCode = "500", description = "Internal server error") })
    public ResponseEntity<LegalRuleStatisticsResponse> getLegalRuleStatistics() {
        log.debug("Getting legal rule statistics");

        LegalRuleStatisticsResponse response = legalRuleService.getLegalRuleStatistics();
        return ResponseEntity.ok(response);
    }

    /**
     * Activate a legal rule
     */
    @PutMapping("/{id}/activate")
    @Operation(summary = "Activate a legal rule",
            description = "Activates a legal rule, making it available for validation")
    public ResponseEntity<LegalRuleResponse> activateLegalRule(@Parameter(description = "Legal rule ID",
            required = true, example = "rule-123-uuid") @PathVariable String id) {

        log.info("Activating legal rule with ID: {}", id);

        LegalRuleResponse response = legalRuleService.activateLegalRule(id);
        return ResponseEntity.ok(response);
    }

    /**
     * Deactivate a legal rule
     */
    @PutMapping("/{id}/deactivate")
    @Operation(summary = "Deactivate a legal rule",
            description = "Deactivates a legal rule, removing it from validation processes")
    public ResponseEntity<LegalRuleResponse> deactivateLegalRule(@Parameter(description = "Legal rule ID",
            required = true, example = "rule-123-uuid") @PathVariable String id) {

        log.info("Deactivating legal rule with ID: {}", id);

        LegalRuleResponse response = legalRuleService.deactivateLegalRule(id);
        return ResponseEntity.ok(response);
    }

    /**
     * Get legal rules by tag
     */
    @GetMapping("/tag/{tag}")
    @Operation(summary = "Get legal rules by tag", description = "Retrieves legal rules that contain a specific tag")
    public ResponseEntity<List<LegalRuleResponse>> getLegalRulesByTag(@Parameter(description = "Tag to search for",
            required = true, example = "passport") @PathVariable String tag) {

        log.debug("Getting legal rules by tag: {}", tag);

        List<LegalRuleResponse> response = legalRuleService.getLegalRulesByTag(tag);
        return ResponseEntity.ok(response);
    }

    /**
     * Get legal rules expiring within specified days
     */
    @GetMapping("/expiring")
    @Operation(summary = "Get expiring legal rules",
            description = "Retrieves legal rules that will expire within the specified number of days")
    public ResponseEntity<List<LegalRuleResponse>> getLegalRulesExpiringWithinDays(
            @Parameter(description = "Number of days", example = "30") @RequestParam(defaultValue = "30") int days) {

        log.debug("Getting legal rules expiring within {} days", days);

        List<LegalRuleResponse> response = legalRuleService.getLegalRulesExpiringWithinDays(days);
        return ResponseEntity.ok(response);
    }

    /**
     * Bulk update legal rules
     */
    @PutMapping("/bulk")
    @Operation(summary = "Bulk update legal rules", description = "Updates multiple legal rules with the same changes")
    public ResponseEntity<List<LegalRuleResponse>> bulkUpdateLegalRules(
            @Parameter(description = "List of legal rule IDs to update") @RequestParam List<String> ids,

            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Update data to apply to all selected rules", required = true,
                    content = @Content(schema = @Schema(
                            implementation = LegalRuleRequest.class))) @Valid @RequestBody LegalRuleRequest request) {

        log.info("Bulk updating {} legal rules", ids.size());

        List<LegalRuleResponse> response = legalRuleService.bulkUpdateLegalRules(ids, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Export legal rules
     */
    @GetMapping("/export")
    @Operation(summary = "Export legal rules", description = "Exports all legal rules in the specified format")
    public ResponseEntity<byte[]> exportLegalRules(@Parameter(description = "Export format",
            example = "JSON") @RequestParam(defaultValue = "JSON") String format) {

        log.info("Exporting legal rules in format: {}", format);

        byte[] exportData = legalRuleService.exportLegalRules(format);

        return ResponseEntity.ok()
            .header("Content-Disposition", "attachment; filename=legal-rules." + format.toLowerCase())
            .body(exportData);
    }

}