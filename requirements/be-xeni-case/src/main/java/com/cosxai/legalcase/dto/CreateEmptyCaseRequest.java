package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.enums.VisaType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to create a minimal pre-created case")
public class CreateEmptyCaseRequest {

    @Schema(description = "Optional case title", example = "UK Visa Application")
    private String title;

    @Schema(description = "Optional case description")
    private String description;

    @Schema(description = "Optional visa type")
    private VisaType visaType;

}
