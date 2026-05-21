package com.cosxai.legalcase.controller;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.dto.LegalCaseResponse;
import com.cosxai.legalcase.dto.ValidationIssueDeactivateRequest;
import com.cosxai.legalcase.dto.ValidationIssueDeactivateResponse;
import com.cosxai.legalcase.dto.ValidationIssueIgnoreRequest;
import com.cosxai.legalcase.dto.ValidationIssueIgnoreResponse;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.ValidationIssueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST Controller for managing validation issues Provides endpoints for viewing,
 * ignoring, and resolving validation issues
 */
@Slf4j
@RestController
@RequestMapping("/cases/{caseId}/validation-issues")
@RequiredArgsConstructor
@Tag(name = "Validation Issues", description = "APIs for managing validation issues and resolutions")
public class ValidationIssueController {

    private final ValidationIssueService validationIssueService;

    private final CaseService caseService;

    @Operation(summary = "Ignore validation issues",
            description = "Mark one or more validation issues as ignored by the user")
    @ApiResponses(value = { @ApiResponse(responseCode = "200", description = "Issues ignored successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request"),
            @ApiResponse(responseCode = "404", description = "Case or issues not found"),
            @ApiResponse(responseCode = "500", description = "Internal server error") })
    @PostMapping("/ignore")
    public ResponseEntity<ValidationIssueIgnoreResponse> ignoreValidationIssues(
            @Parameter(description = "Case ID") @PathVariable String caseId,
            @Valid @RequestBody ValidationIssueIgnoreRequest request) {

        log.info("Ignoring validation issues for case: {}, issues: {}, reason: {}", caseId, request.getIssueIds(),
                request.getReason());

        try {

            ValidationIssueIgnoreResponse response = validationIssueService.ignoreValidationIssues(caseId, request);

            // Get case details first
            LegalCaseResponse caseDetails = caseService.getLegalCase(caseId);

            // Add case details to response
            response.setCaseDetails(caseDetails);

            if (response.getSuccess()) {
                return ResponseEntity.ok(response);
            }
            else {
                return ResponseEntity.badRequest().body(response);
            }

        }
        catch (ResourceNotFoundException e) {
            log.warn("Case or issues not found for ignore operation: {}", caseId);
            return ResponseEntity.status(404)
                .body(ValidationIssueIgnoreResponse.error("Case or issues not found", caseId));
        }
        catch (Exception e) {
            log.error("Error ignoring validation issues for case: {}", caseId, e);
            return ResponseEntity.status(500)
                .body(ValidationIssueIgnoreResponse.error("Internal server error: " + e.getMessage(), caseId));
        }
    }

    @Operation(summary = "Deactivate validation issues",
            description = "Mark all validation issue snapshots for a document as inactive to allow new uploads")
    @ApiResponses(value = { @ApiResponse(responseCode = "200", description = "Issues deactivated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request"),
            @ApiResponse(responseCode = "404", description = "Case or document not found"),
            @ApiResponse(responseCode = "500", description = "Internal server error") })
    @PostMapping("/deactivate")
    public ResponseEntity<ValidationIssueDeactivateResponse> deactivateValidationIssues(
            @Parameter(description = "Case ID") @PathVariable String caseId,
            @Valid @RequestBody ValidationIssueDeactivateRequest request) {

        log.info("Deactivating validation issues for case: {}, issues: {}", caseId, request.getIssueIds());

        try {
            ValidationIssueDeactivateResponse response = validationIssueService.deactivateValidationIssues(caseId,
                    request);

            // Get case details first
            LegalCaseResponse caseDetails = caseService.getLegalCase(caseId);

            // Add case details to response
            response.setCaseDetails(caseDetails);

            if (Boolean.TRUE.equals(response.getSuccess())) {
                return ResponseEntity.ok(response);
            }

            String message = response.getMessage() != null ? response.getMessage().toLowerCase() : "";
            if (message.contains("not found")) {
                return ResponseEntity.status(404).body(response);
            }
            return ResponseEntity.badRequest().body(response);

        }
        catch (ResourceNotFoundException e) {
            log.warn("Case or document not found for deactivate operation: {}", caseId);
            return ResponseEntity.status(404)
                .body(ValidationIssueDeactivateResponse.error("Case or issues not found", caseId, null));
        }
        catch (Exception e) {
            log.error("Error deactivating validation issues for case: {}", caseId, e);
            return ResponseEntity.status(500)
                .body(ValidationIssueDeactivateResponse.error("Internal server error: " + e.getMessage(), caseId,
                        null));
        }
    }

}
