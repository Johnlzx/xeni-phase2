package com.cosxai.legalcase.dto.documentpage;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response DTO for append pages operation.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Response from appending pages to a document group")
public class AppendPagesResponse {

    @Schema(description = "ID of the target group pages were appended to", example = "group-uuid")
    private String groupId;

    @Schema(description = "Number of pages successfully appended", example = "5")
    private int appendedCount;

    @Schema(description = "Number of pages skipped (already in target or not found in source)", example = "1")
    private int skippedCount;

    @Schema(description = "Total number of pages now in the group", example = "15")
    private int totalPages;

    @Schema(description = "IDs of source groups that were appended from", example = "[\"group-1\", \"group-2\"]")
    private List<String> sourceGroupIds;

    @Schema(description = "Updated status of the group", example = "PENDING_REVIEW")
    private String status;

}
