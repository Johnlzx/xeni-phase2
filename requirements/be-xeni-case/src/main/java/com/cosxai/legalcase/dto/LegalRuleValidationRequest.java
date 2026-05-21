package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request DTO for validating data against a legal rule
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request for validating data against a legal rule")
public class LegalRuleValidationRequest {

    @NotNull(message = "Test data is required")
    @Schema(description = "Data to validate against the legal rule",
            example = "{\"passport\": {\"expiryDate\": \"2025-12-31\"}, \"personalInfo\": {\"dateOfBirth\": \"1990-01-01\"}}")
    private Map<String, Object> testData;

    @Schema(description = "Additional context for validation",
            example = "{\"currentDate\": \"2024-01-01\", \"travelDate\": \"2024-06-15\"}")
    private Map<String, Object> context;

}