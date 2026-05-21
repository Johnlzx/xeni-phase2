package com.cosxai.legalcase.dto.documentpage;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for a successful merge operation.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Response from merging document pages into a consolidated PDF")
public class MergeGroupResponse {

    @Schema(description = "Group ID that was merged", example = "grp-uuid-123")
    private String groupId;

    @Schema(description = "Storage ID of the merged PDF document", example = "storage-uuid-456")
    private String mergedDocumentStorageId;

    @Schema(description = "Filename of the merged PDF", example = "Financial_Documents.pdf")
    private String mergedDocumentFilename;

    @Schema(description = "File size in bytes", example = "1048576")
    private Long mergedDocumentSize;

    @Schema(description = "Number of pages merged", example = "5")
    private int pageCount;

}