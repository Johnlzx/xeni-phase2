package com.cosxai.legalcase.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Case document response with file metadata and download information")
public class CaseDocumentResponse {

    @Schema(description = "Unique identifier of the document", example = "doc-123-uuid")
    private String id;

    @Schema(description = "Document title/filename", example = "passport_scan.pdf")
    private String title;

    @Schema(description = "Document description", example = "Passport bio-data page")
    private String description;

    @Schema(description = "File storage path (deprecated, use downloadUrl instead)", deprecated = true)
    private String filePath;

    @Schema(description = "MIME type of the file", example = "application/pdf")
    private String fileType;

    @Schema(description = "File size in bytes", example = "1048576")
    private Long fileSize;

    @Schema(description = "Storage service file identifier", example = "storage-123-uuid")
    private String storageId;

    @Schema(description = "Associated case identifier", example = "case-123-uuid")
    private String caseId;

    @Schema(description = "Document type classification")
    private DocumentType documentType;

    @Schema(description = "Download URL for the document. REQUIRES AUTHENTICATION - must include valid JWT token/Cookie in request headers",
            example = "/api/storage/files/abc123/download", requiredMode = Schema.RequiredMode.REQUIRED)
    private String downloadUrl;

    @Schema(description = "Additional metadata in JSON format")
    private String metadataJson;

    @Schema(description = "Current processing status of the document", example = "COMPLETED")
    private String status;

    @Schema(description = "Whether this document is currently active", example = "true")
    private Boolean isActive;

    @Schema(description = "Timestamp when the document was created", example = "2024-01-15T10:30:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @Schema(description = "Timestamp when the document was last updated", example = "2024-01-15T14:30:00")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;

    @Schema(description = "User who created the document", example = "user@example.com")
    private String createdBy;

    public static CaseDocumentResponse from(CaseDocument document) {
        return CaseDocumentResponse.builder()
            .id(document.getId())
            .title(document.getTitle())
            .description(document.getDescription())
            .status(document.getStatus().name())
            // .filePath(document.getFilePath())
            .fileType(document.getFileType())
            .fileSize(document.getFileSize())
            .storageId(document.getStorageId())
            .caseId(document.getLegalCase().getId())
            .documentType(document.getDocumentType())
            .downloadUrl(document.getFilePath())
            .isActive(document.getIsActive())
            .createdAt(document.getCreatedAt())
            .updatedAt(document.getUpdatedAt())
            .metadataJson(document.getMetadataJson())
            .build();
    }

}