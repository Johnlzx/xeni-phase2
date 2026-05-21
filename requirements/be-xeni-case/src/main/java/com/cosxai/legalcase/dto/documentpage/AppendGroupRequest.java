package com.cosxai.legalcase.dto.documentpage;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request DTO for appending pages to a target group. At least one of
 * {@code sourceGroupIds} or {@code pageIds} must be provided.
 *
 * <ul>
 * <li>sourceGroupIds only: all visible pages from those groups are appended</li>
 * <li>pageIds only: specific pages are looked up directly and appended</li>
 * <li>both provided: pages are filtered from the source groups by the given IDs</li>
 * </ul>
 *
 * The source groups remain unchanged.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to append pages to a target group. "
        + "Provide sourceGroupIds to copy all visible pages from those groups, "
        + "or provide pageIds to copy specific pages directly, or both to filter.")
public class AppendGroupRequest {

    @Schema(description = "IDs of the source groups whose pages will be appended to the target group. "
            + "All visible pages from these groups will be added to the target group. "
            + "Optional if pageIds is provided.", example = "[\"source-group-uuid-1\", \"source-group-uuid-2\"]")
    private List<String> sourceGroupIds;

    @Schema(description = "Specific page IDs to append. "
            + "If provided without sourceGroupIds, pages are looked up directly. "
            + "If provided with sourceGroupIds, only these pages from the source groups are appended.",
            example = "[\"page-uuid-1\", \"page-uuid-2\"]")
    private List<String> pageIds;

}