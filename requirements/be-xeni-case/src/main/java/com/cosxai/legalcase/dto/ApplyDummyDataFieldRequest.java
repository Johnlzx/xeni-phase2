package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

/**
 * Request DTO for applying dummy data to a specific field
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to apply dummy data to a specific profile field")
public class ApplyDummyDataFieldRequest {

    @NotBlank(message = "Field path is required")
    @Schema(description = "Field path using dot notation with full array syntax support",
            example = "travelHistory.ukVisits[0].country", requiredMode = Schema.RequiredMode.REQUIRED)
    private String field;

}