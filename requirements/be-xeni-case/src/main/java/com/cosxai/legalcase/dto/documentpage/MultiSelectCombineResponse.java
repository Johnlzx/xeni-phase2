package com.cosxai.legalcase.dto.documentpage;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response DTO for multi-select combine operation.
 *
 * <p>
 * Note: "Combine" is used to distinguish from "Merge" which refers to merging pages
 * within a single group into a consolidated PDF.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Response from multi-select combine operation")
public class MultiSelectCombineResponse {

    @Schema(description = "ID of the newly created combined group", example = "combined-group-uuid")
    private String groupId;

    @Schema(description = "Display name of the combined group", example = "Combined Financial Documents")
    private String groupName;

    @Schema(description = "Number of pages in the combined group", example = "10")
    private int pageCount;

    @Schema(description = "IDs of source groups that were combined from", example = "[\"group-1\", \"group-2\"]")
    private List<String> sourceGroupIds;

    @Schema(description = "Status of the new group", example = "PENDING_REVIEW")
    private String status;

}
