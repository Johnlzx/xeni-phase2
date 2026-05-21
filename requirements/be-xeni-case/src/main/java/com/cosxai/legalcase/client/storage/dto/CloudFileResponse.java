package com.cosxai.legalcase.client.storage.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Cloud file data transfer object")
public class CloudFileResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "File ID")
    private String id;

    private String originalName;

    private String storageName;

    private String storagePath;

    private String fileType;

    private Long fileSize;

    private String videoThumbnailId;

    private String videoThumbnailUrl;

    private Long videoDuration;

    private String videoResolution;

    private String createdAt;

    private String updatedAt;

    @Schema(description = "Number of pages/sheets in document (null if not applicable)")
    private Integer pageCount;

    @Schema(description = "Temporal download URL with embedded access token (null if not requested)")
    private String temporalUrl;

    @Schema(description = "Extracted page images (only present when using /v1/documents or extractPages=true)")
    private List<PageInfo> pages;

    // Fields from DocumentResponse (present when using POST /v1/documents endpoint)

    @Schema(description = "DPI used for page rendering (only from /v1/documents endpoint)")
    private Integer dpi;

    @Schema(description = "Processing time in milliseconds (only from /v1/documents endpoint)")
    private Long processingTimeMs;

    @Schema(description = "Whether compression was applied (only from /v1/documents endpoint)")
    private Boolean compressed;

    @Schema(description = "Relative path from folder upload (e.g., 'subfolder/document.pdf')")
    private String relativePath;

}
