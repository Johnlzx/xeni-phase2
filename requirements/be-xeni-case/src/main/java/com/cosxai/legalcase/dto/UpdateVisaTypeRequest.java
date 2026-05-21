package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.enums.VisaType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to update visa type on the activation page")
public class UpdateVisaTypeRequest {

    @NotNull
    @Schema(description = "New visa type to be applied to the case", example = "SKILLED_WORKER", required = true)
    private VisaType visaType;

}
