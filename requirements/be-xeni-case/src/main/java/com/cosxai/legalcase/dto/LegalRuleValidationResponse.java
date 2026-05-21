package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Response DTO for legal rule validation results
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Result of validating data against a legal rule")
public class LegalRuleValidationResponse {

    @Schema(description = "Whether the validation passed", example = "true")
    private Boolean valid;

    @Schema(description = "Validation result message", example = "Passport is valid for 18 months from travel date")
    private String message;

    @Schema(description = "Detailed validation information")
    private String details;

    @Schema(description = "ID of the rule that was validated", example = "rule-123-uuid")
    private String ruleId;

    @Schema(description = "Title of the rule that was validated", example = "Passport validity requirement")
    private String ruleTitle;

    @Schema(description = "Severity of the rule", example = "CRITICAL")
    private String severity;

    @Schema(description = "Field path that was validated", example = "passport.expiryDate")
    private String fieldPath;

    @Schema(description = "Extracted value from the test data", example = "2025-12-31")
    private Object extractedValue;

    @Schema(description = "Expected value or condition", example = "Must be valid for at least 6 months")
    private String expectedCondition;

    @Schema(description = "Additional validation context")
    private Map<String, Object> validationContext;

    @Schema(description = "When the validation was performed", example = "2024-01-01T10:00:00")
    private LocalDateTime validatedAt;

    @Schema(description = "Validation errors (if any)")
    private List<String> errors;

    @Schema(description = "Validation warnings (if any)")
    private List<String> warnings;

    @Schema(description = "Additional information about the validation")
    private Map<String, Object> additionalInfo;

}