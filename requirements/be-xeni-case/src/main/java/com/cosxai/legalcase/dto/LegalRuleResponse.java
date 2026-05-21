package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.enums.VisaType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Response DTO for legal rules
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Legal rule information")
public class LegalRuleResponse {

    @Schema(description = "Unique identifier of the legal rule", example = "rule-123-uuid")
    private String id;

    @Schema(description = "Title of the legal rule", example = "Passport validity requirement")
    private String ruleTitle;

    @Schema(description = "Detailed description of the legal rule",
            example = "Passport must be valid for at least 6 months from the date of travel")
    private String ruleDescription;

    @Schema(description = "Category of the legal rule", example = "DOCUMENT_REQUIREMENTS")
    private LegalRuleCategory category;

    @Schema(description = "Severity level of the rule violation", example = "CRITICAL")
    private ValidationSeverity severity;

    @Schema(description = "List of country codes this rule applies to", example = "[\"US\", \"CA\", \"UK\"]")
    private List<String> applicableCountries;

    @Schema(description = "List of visa types this rule applies to", example = "[\"SKILLED_WORKER\", \"STUDENT_VISA\"]")
    private List<VisaType> applicableVisaTypes;

    @Schema(description = "JSON structure defining validation conditions and logic")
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

    @Schema(description = "Whether this rule is currently active", example = "true")
    private Boolean isActive;

    @Schema(description = "Priority weight for this rule when multiple rules apply", example = "100")
    private Integer priorityWeight;

    @Schema(description = "Additional metadata for this rule")
    private Map<String, Object> metadata;

    @Schema(description = "Tags for categorization and filtering", example = "[\"passport\", \"validity\", \"travel\"]")
    private List<String> tags;

    @Schema(description = "Vector embedding for semantic search (if available)")
    private String vectorEmbedding;

    @Schema(description = "When this rule was created", example = "2024-01-01T10:00:00")
    private LocalDateTime createdAt;

    @Schema(description = "When this rule was last updated", example = "2024-01-01T10:00:00")
    private LocalDateTime updatedAt;

    @Schema(description = "Who created this rule", example = "admin@example.com")
    private String createdBy;

    @Schema(description = "Who last updated this rule", example = "admin@example.com")
    private String updatedBy;

    @Schema(description = "Whether this rule is currently valid based on effective and expiration dates")
    private Boolean currentlyValid;

    @Schema(description = "Field path that this rule validates (if applicable)")
    private String validationFieldPath;

    @Schema(description = "Validation condition type (if applicable)")
    private String validationConditionType;

}