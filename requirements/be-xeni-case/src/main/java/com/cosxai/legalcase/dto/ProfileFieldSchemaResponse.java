package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for profile field schema information
 *
 * This response provides complete JSON Schema information for any profile field, enabling
 * clients to generate proper forms, validate input, and create templates. All $ref
 * references are automatically resolved for immediate use.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Complete schema information for a profile field including JSON Schema definition, validation rules, and current value")
public class ProfileFieldSchemaResponse {

    @Schema(description = "Full dot-notation path to the field", example = "personalDetails.addresses")
    private String fieldPath;

    @Schema(description = "Primary field type from JSON Schema", example = "array",
            allowableValues = { "string", "number", "integer", "boolean", "array", "object" })
    private String type;

    @Schema(description = "Human-readable display name for UI labels", example = "Home Addresses")
    private String displayName;

    @Schema(description = "Logical grouping category for field organization", example = "Personal Information")
    private String category;

    @Schema(description = "Whether this field is required according to the schema", example = "true")
    private boolean required;

    @Schema(description = "Quick check if this field contains an array of items", example = "true")
    private boolean isArray;

    @Schema(description = "**Structured JSON Schema field definition**\n\n"
            + "Complete type-safe representation of the JSON Schema for this field. "
            + "All properties are strongly typed and include comprehensive validation rules. "
            + "Use the FieldSchema properties directly instead of manual map access.")
    private FieldSchema fieldDefinition;

    @Schema(description = "Current value stored in the profile for this field. "
            + "Use this to pre-populate forms or check if the field is empty. "
            + "Value type matches the field's JSON Schema type.",
            example = "[{\"street\": \"123 Main Street\", \"city\": \"London\", \"postalCode\": \"SW1A 1AA\"}]")
    private Object currentValue;

}