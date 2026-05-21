package com.cosxai.legalcase.dto.documentpage;

import com.cosxai.legalcase.domain.PageMoveStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for page thumbnail information. Used in the page review modal for
 * displaying and reordering pages.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Page thumbnail information for UI display and reordering")
public class PageThumbnailResponse {

    @Schema(description = "Unique identifier for this page within the group context (mapping ID). "
            + "Use this for reorder, revert, and append operations.", example = "c1949fc4-15b0-49ba-bf48-ecd649cd0684")
    private String pageId;

    @Schema(description = "Physical page identifier (DocumentPage.id). "
            + "Same physical page may appear in multiple groups with different pageId values.",
            example = "a2b3c4d5-e6f7-8901-abcd-ef1234567890")
    private String physicalPageId;

    @Schema(description = "0-indexed position in the source file", example = "0", minimum = "0")
    private Integer pageIndex;

    @Schema(description = "Position within the group for merge ordering. Determines the sequence when merging pages into a single PDF.",
            example = "0", minimum = "0")
    private Integer groupOrderIndex;

    @Schema(description = "URL path for the thumbnail image (access via authenticated storage API)",
            example = "/storage/files/a1b2c3d4-e5f6-7890-abcd-ef1234567890/page-001-thumb.png")
    private String thumbnailUrl;

    @Schema(description = "URL path for the full-size page image (access via authenticated storage API)",
            example = "/storage/files/f1e2d3c4-b5a6-9807-6543-210fedcba987/page-001.png")
    private String fullImageUrl;

    @Schema(description = "ID of the source document this page was extracted from",
            example = "11a31631-b090-4344-942c-454c8a843e9f")
    private String sourceDocumentId;

    @Schema(description = "Filename of the source document", example = "passport.pdf")
    private String sourceFileName;

    @Schema(description = "Storage ID of the source document (parent document)",
            example = "d2a3b4c5-e6f7-8901-ghij-klmnopqrstuv")
    private String sourceDocumentStorageId;

    @Schema(description = "Human-readable label for the page (e.g., 'Page 1 of passport.pdf')",
            example = "Page 1 of passport.pdf")
    private String displayLabel;

    @Schema(description = "File size of the full-size page image in bytes", example = "1048576")
    private Long size;

    // === Move Status Fields ===

    @Schema(description = "Page move status for pending confirmation workflow. "
            + "NONE: normal state, MOVED_OUT: placeholder in source group, PENDING_IN: pending in target group",
            example = "NONE")
    @Builder.Default
    private PageMoveStatus moveStatus = PageMoveStatus.NONE;

    @Schema(description = "Name of the target group for MOVED_OUT pages. Shows where the page was moved to.",
            example = "Bank Statement")
    private String targetGroupName;

    @Schema(description = "ID of the target group for MOVED_OUT pages. Used for navigation.",
            example = "c1949fc4-15b0-49ba-bf48-ecd649cd0684")
    private String targetGroupId;

    @Schema(description = "Whether this page can be reverted to its original position. "
            + "True for PENDING_IN pages that have a previous location recorded.", example = "true")
    @Builder.Default
    private Boolean canRevert = Boolean.FALSE;

}
