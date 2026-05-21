package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.domain.DocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * Request DTO for updating document type
 */
@Data
@Schema(description = "Request to update document type")
public class UpdateDocumentTypeRequest {

    @NotNull(message = "Document type is required")
    @Schema(description = "New document type", example = "PASSPORT", required = true)
    private DocumentType documentType;

    @Schema(description = "Reason for the document type change", example = "Manual correction after review")
    private String reason;

    @Schema(description = "User who is making the change", example = "admin@company.com")
    private String updatedBy;

}