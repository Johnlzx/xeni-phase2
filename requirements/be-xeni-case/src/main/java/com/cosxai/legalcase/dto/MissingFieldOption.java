package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for missing field options in dropdown selection
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Missing field option for dropdown selection")
public class MissingFieldOption {

    @Schema(description = "Field path identifier", example = "personalDetails.dateOfBirth")
    private String fieldPath;

    @Schema(description = "Display name for the field", example = "Date of Birth")
    private String displayName;

    @Schema(description = "Field category", example = "Personal Details")
    private String category;

    @Schema(description = "Field type", example = "date")
    private String fieldType;

    @Schema(description = "Description or help text for the field", example = "Date when the applicant was born")
    private String description;

    @Schema(description = "Whether this field is required", example = "true")
    private boolean required;

}