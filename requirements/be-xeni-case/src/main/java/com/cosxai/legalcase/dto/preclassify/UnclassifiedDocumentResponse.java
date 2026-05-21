package com.cosxai.legalcase.dto.preclassify;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for a document that could not be classified.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Document that could not be classified")
public class UnclassifiedDocumentResponse {

    /**
     * Document ID
     */
    @Schema(description = "Document ID", example = "doc-uuid-123")
    private String documentId;

    /**
     * Storage ID for file access
     */
    @Schema(description = "Storage service file ID", example = "storage-uuid-123")
    private String storageId;

    /**
     * Original filename
     */
    @Schema(description = "Original filename", example = "scan123.pdf")
    private String filename;

    /**
     * File type / MIME type
     */
    @Schema(description = "File MIME type", example = "application/pdf")
    private String fileType;

    /**
     * Reason why classification failed
     */
    @Schema(description = "Reason for classification failure", example = "Cannot determine document type from content")
    private String reason;

    /**
     * Download URL for manual review
     */
    @Schema(description = "Presigned download URL for manual review")
    private String downloadUrl;

}
