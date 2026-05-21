package com.cosxai.legalcase.controller;

import com.cosxai.legalcase.dto.MissingFieldOption;
import com.cosxai.legalcase.service.ProfileService;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controller for Profile management and completion
 */
@Slf4j
@RestController
@RequestMapping("/cases/{caseId}/profile")
@RequiredArgsConstructor
@Hidden
public class ProfileController {

    private final ProfileService profileService;

    /**
     * Get missing fields list for dropdown selection
     * @param caseId Case ID
     * @return List of missing fields for email template generation
     */
    @GetMapping("/missing-fields")
    @Operation(summary = "Get missing fields list",
            description = "Retrieve the list of missing fields for the specified case to be used in dropdown selection for email template generation")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Successfully retrieved missing fields list",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "404", description = "Case not found with the specified ID",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<List<MissingFieldOption>> getMissingFieldsList(
            @Parameter(description = "Unique identifier of the case to get missing fields for", required = true,
                    example = "case-123-uuid") @PathVariable String caseId) {

        log.info("Getting missing fields list for case: {}", caseId);

        try {
            List<MissingFieldOption> missingFields = profileService.getMissingFieldsList(caseId);

            return ResponseEntity.ok(missingFields);
        }
        catch (Exception e) {
            log.error("Failed to get missing fields list for case {}", caseId, e);
            throw e;
        }
    }

}