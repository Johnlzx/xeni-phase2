package com.cosxai.legalcase.dto.documentpage;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO for creating a new document group from a template.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to create a new document group from a template")
public class CreateGroupRequest {

    @Schema(description = "Document type code that determines the group template to use", example = "BANK_STATEMENT",
            allowableValues = { "PASSPORT", "BANK_STATEMENT", "UTILITY_BILL", "PAYSLIP", "EMPLOYMENT_CONTRACT",
                    "LANDLORD_LETTER", "COUNCIL_TAX_BILL", "TAX_RETURN_SA302", "BIRTH_CERTIFICATE",
                    "MARRIAGE_CERTIFICATE", "DIVORCE_CERTIFICATE", "ENGLISH_LANGUAGE_CERTIFICATE", "DEGREE_CERTIFICATE",
                    "SPONSOR_SUPPORT_LETTER", "TUBERCULOSIS_TEST_CERTIFICATE", "CRIMINAL_RECORD_CERTIFICATE",
                    "ADDITIONAL_DOCUMENT" },
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "Document type is required")
    private String documentType;

    @Schema(description = "Optional custom name for the group. If not provided, the document type's display name will be used. "
            + "Useful when creating multiple groups of the same type (e.g., 'Bank Statement 2').",
            example = "Personal Bank Statement")
    private String customName;

}
