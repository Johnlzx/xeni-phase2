package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.enums.VisaType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Request DTO for creating and updating legal rules
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request for creating or updating a legal rule")
public class LegalRuleRequest {

    @NotBlank(message = "Rule title is required")
    @Schema(description = "Title of the legal rule", example = "Passport validity requirement", required = true)
    private String ruleTitle;

    @Schema(description = "Detailed description of the legal rule",
            example = "Passport must be valid for at least 6 months from the date of travel")
    private String ruleDescription;

    @NotNull(message = "Category is required")
    @Schema(description = "Category of the legal rule", example = "DOCUMENT_REQUIREMENTS", required = true)
    private LegalRuleCategory category;

    @NotNull(message = "Severity is required")
    @Schema(description = "Severity level of the rule violation", example = "CRITICAL", required = true)
    private ValidationSeverity severity;

    @Schema(description = "List of country codes this rule applies to", example = "[\"US\", \"CA\", \"UK\"]")
    private List<String> applicableCountries;

    @Schema(description = "List of visa types this rule applies to", example = "[\"SKILLED_WORKER\", \"STUDENT_VISA\"]")
    private List<VisaType> applicableVisaTypes;

    @Schema(description = "JSON structure defining validation conditions and logic",
            example = "{\"field_path\": \"passport.expiryDate\", \"condition\": \"must_be_valid_for_months\", \"value\": 6}")
    private Map<String, Object> validationCondition;

    @Schema(description = "Source authority or organization that defined this rule",
            example = "Department of Home Affairs")
    private String sourceAuthority;

    @Schema(description = "URL or reference to the official source", example = "https://example.com/regulation")
    private String sourceReference;

    @Schema(description = "Date when this rule becomes effective", example = "2024-01-01")
    private LocalDate effectiveDate;

    @Schema(description = "Date when this rule expires", example = "2025-12-31")
    private LocalDate expirationDate;

    @Schema(description = "Whether this rule is currently active", example = "true", defaultValue = "true")
    private Boolean isActive = true;

    @Schema(description = "Priority weight for this rule when multiple rules apply", example = "100",
            defaultValue = "100")
    private Integer priorityWeight = 100;

    @Schema(description = "Additional metadata for this rule")
    private Map<String, Object> metadata;

    @Schema(description = "Tags for categorization and filtering", example = "[\"passport\", \"validity\", \"travel\"]")
    private List<String> tags;

}