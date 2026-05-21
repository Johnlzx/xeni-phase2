package com.cosxai.legalcase.client.storage.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Information about an extracted page image from a document. Used when uploading
 * documents with extractPages=true.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Extracted page image information")
public class PageInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "Storage ID for the page image")
    private String storageId;

    @Schema(description = "Zero-based page index within the source document")
    private int pageIndex;

    @Schema(description = "Page image width in pixels")
    private int width;

    @Schema(description = "Page image height in pixels")
    private int height;

    @Schema(description = "MIME type of the page image (typically image/png)")
    @Builder.Default
    private String mimeType = "image/png";

    @Schema(description = "File size in bytes")
    private long fileSize;

    @Schema(description = "Source type indicating the original document format")
    private SourceType sourceType;

    @Schema(description = "Temporal download URL with embedded access token")
    private String temporalUrl;

    @Schema(description = "Thumbnail ID for the page image")
    private String thumbnailId;

    @Schema(description = "Thumbnail URL for the page image")
    private String thumbnailUrl;

    @Schema(description = "Temporal URL for accessing the thumbnail")
    private String thumbnailTemporalUrl;

    @Schema(description = "Original filename of the parent document")
    private String sourceOriginalName;

    @Schema(description = "Relative path from folder upload (e.g., 'subfolder/document.pdf')")
    private String sourceRelativePath;

    /**
     * Source type of the extracted page.
     */
    public enum SourceType {

        PDF_PAGE, WORD_PAGE, EXCEL_SHEET, CSV_PAGE, EML_PAGE, STANDALONE_IMAGE

    }

}
