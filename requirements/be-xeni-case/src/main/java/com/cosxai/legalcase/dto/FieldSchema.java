package com.cosxai.legalcase.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Structured representation of JSON Schema field definition
 *
 * This class provides type-safe access to JSON Schema properties, making it easier for
 * clients to work with field definitions.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Structured JSON Schema field definition with type-safe properties")
public class FieldSchema {

    @Schema(description = "JSON Schema type", example = "string",
            allowableValues = { "string", "number", "integer", "boolean", "array", "object" })
    private String type;

    @Schema(description = "Human-readable description of the field",
            example = "Full legal name as it appears on passport")
    private String description;

    @Schema(description = "Field title for display purposes", example = "Full Name")
    private String title;

    // String constraints
    @Schema(description = "Maximum length for string fields", example = "100")
    private Integer maxLength;

    @Schema(description = "Minimum length for string fields", example = "1")
    private Integer minLength;

    @Schema(description = "Regular expression pattern for string validation", example = "^[A-Za-z\\s]+$")
    private String pattern;

    @Schema(description = "Allowed string values (enumeration)", example = "[\"Mr\", \"Mrs\", \"Ms\", \"Dr\"]")
    private List<String> enumValues;

    // Number constraints
    @Schema(description = "Minimum value for numeric fields", example = "0")
    private Number minimum;

    @Schema(description = "Maximum value for numeric fields", example = "120")
    private Number maximum;

    @Schema(description = "Whether minimum is exclusive", example = "false")
    private Boolean exclusiveMinimum;

    @Schema(description = "Whether maximum is exclusive", example = "false")
    private Boolean exclusiveMaximum;

    @Schema(description = "Multiple constraint for numeric fields", example = "0.01")
    private Number multipleOf;

    // Array constraints
    @Schema(description = "Schema definition for array items")
    private FieldSchema items;

    @Schema(description = "Minimum number of items in array", example = "1")
    private Integer minItems;

    @Schema(description = "Maximum number of items in array", example = "5")
    private Integer maxItems;

    @Schema(description = "Whether array items must be unique", example = "false")
    private Boolean uniqueItems;

    // Object constraints
    @Schema(description = "Schema definitions for object properties")
    private Map<String, FieldSchema> properties;

    @Schema(description = "Required property names for object fields", example = "[\"street\", \"city\"]")
    private List<String> required;

    @Schema(description = "Additional properties allowed in object", example = "false")
    private Boolean additionalProperties;

    // Common constraints
    @Schema(description = "Default value for the field")
    private Object defaultValue;

    @Schema(description = "Example values for documentation", example = "[\"123 Main Street\", \"456 Oak Avenue\"]")
    private List<Object> examples;

    @Schema(description = "Constant value (field must have this exact value)")
    private Object constValue;

    // Metadata
    @Schema(description = "Format hint for string fields", example = "email",
            allowableValues = { "date", "date-time", "email", "uri", "uuid" })
    private String format;

    @Schema(description = "Whether this field is read-only", example = "false")
    private Boolean readOnly;

    @Schema(description = "Whether this field is write-only", example = "false")
    private Boolean writeOnly;

    // Conditional logic support - Standard JSON Schema format
    @JsonProperty("if")
    @Schema(description = "Conditional logic: if condition", example = "{\"properties\": {\"age\": {\"minimum\": 18}}}")
    private Map<String, Object> ifCondition;

    @JsonProperty("then")
    @Schema(description = "Conditional logic: then schema", example = "{\"required\": [\"parentConsent\"]}")
    private Map<String, Object> thenCondition;

    @JsonProperty("else")
    @Schema(description = "Conditional logic: else schema",
            example = "{\"properties\": {\"guardianInfo\": {\"type\": \"object\"}}}")
    private Map<String, Object> elseCondition;

    /**
     * Check if this field has conditional logic
     */
    @JsonIgnore
    public boolean hasConditionalLogic() {
        return ifCondition != null || thenCondition != null || elseCondition != null;
    }

    /**
     * Check if this is an array field
     */
    @JsonIgnore
    public boolean isArray() {
        return "array".equals(type);
    }

    /**
     * Check if this is an object field
     */
    @JsonIgnore
    public boolean isObject() {
        return "object".equals(type);
    }

    /**
     * Check if this is a string field
     */
    @JsonIgnore
    public boolean isString() {
        return "string".equals(type);
    }

    /**
     * Check if this is a numeric field
     */
    @JsonIgnore
    public boolean isNumeric() {
        return "number".equals(type) || "integer".equals(type);
    }

    /**
     * Check if this is a boolean field
     */
    @JsonIgnore
    public boolean isBoolean() {
        return "boolean".equals(type);
    }

    /**
     * Get array item schema (convenience method)
     */
    @JsonIgnore
    public FieldSchema getArrayItemSchema() {
        return isArray() ? items : null;
    }

    /**
     * Get property schema by name (convenience method)
     */
    @JsonIgnore
    public FieldSchema getPropertySchema(String propertyName) {
        return isObject() && properties != null ? properties.get(propertyName) : null;
    }

    /**
     * Check if a property is required (convenience method)
     */
    @JsonIgnore
    public boolean isPropertyRequired(String propertyName) {
        return required != null && required.contains(propertyName);
    }

}