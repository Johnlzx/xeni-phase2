package com.cosxai.legalcase.dto.documentpage;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for document group templates. Templates define the available document
 * types that can be used to create new groups.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Document group template representing an available document type")
public class GroupTemplateResponse {

    @Schema(description = "Document type identifier (enum value)", example = "BANK_STATEMENT",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String documentType;

    @Schema(description = "Human-readable display name", example = "Personal Bank Statement",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String displayName;

    @Schema(description = "Detailed description of the document type",
            example = "Bank statements showing account activity and balances")
    private String description;

}
