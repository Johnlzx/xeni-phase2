package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.enums.VisaType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request payload to activate a pre-created case")
public class ActivateCaseRequest {

    @Schema(description = "User-supplied case reference number used for email routing", example = "CLIENT-2025-001",
            maxLength = 128, requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "refNo must not be blank")
    private String refNo;

    @Schema(description = "ID of the advisor workspace member assigned to this case", example = "advisor-001")
    private String advisorMemberId;

    @Schema(description = "ID of the assistant workspace member assigned to this case", example = "assistant-001")
    private String assistantMemberId;

    @Schema(description = "Visa type for the case", example = "SKILLED_WORKER")
    private VisaType visaType;

}
