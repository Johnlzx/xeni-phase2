package com.cosxai.legalcase.dto.preclassify;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for a document within a group.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Document within a classification group")
public class GroupedDocumentResponse {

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
    @Schema(description = "Original filename", example = "bank_statement_jan_2025.pdf")
    private String filename;

    /**
     * File type / MIME type
     */
    @Schema(description = "File MIME type", example = "application/pdf")
    private String fileType;

    /**
     * File size in bytes
     */
    @Schema(description = "File size in bytes", example = "1024000")
    private Long fileSize;

    /**
     * Current merge order index within group
     */
    @Schema(description = "Current order index in group", example = "0")
    private Integer orderIndex;

    /**
     * Download URL for preview
     */
    @Schema(description = "Presigned download URL for preview")
    private String downloadUrl;

}
