package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for profile field update operation
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Response for profile field update operation including array operations")
public class ProfileFieldUpdateResponse {

    @Schema(description = "Whether the update was successful", example = "true")
    private boolean success;

    @Schema(description = "Response message", example = "Field updated successfully")
    private String message;

    @Schema(description = "Case ID", example = "case-123")
    private String caseId;

    @Schema(description = "Field path that was updated", example = "personalDetails.firstName")
    private String fieldPath;

    @Schema(description = "Operation that was performed", example = "SET")
    private String operation;

    @Schema(description = "The new value that was set", example = "John Doe")
    private Object newValue;

    @Schema(description = "Index used for array operations", example = "0")
    private Integer index;

    @Schema(description = "New completion percentage after update", example = "75")
    private Integer completionPercentage;

    @Schema(description = "Number of fields populated after update", example = "15")
    private Integer fieldsPopulated;

    @Schema(description = "Whether this field contains dummy data for UI tagging", example = "true")
    private Boolean isDummyData;

}