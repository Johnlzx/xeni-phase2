package com.cosxai.legalcase.dto.documentpage;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request DTO for reordering pages within or across groups. Supports both intra-group
 * reordering and cross-group page moves.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to reorder pages within or across document groups. "
        + "Supports drag-drop reordering within a group and moving pages between groups. "
        + "The order determines the sequence when merging pages into a single PDF for UK government submission.")
public class PageReorderRequest {

    @ArraySchema(schema = @Schema(implementation = PageOrder.class), minItems = 1)
    @Schema(description = "List of page order updates. Each entry specifies a page, its target group, and new position.",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "Page orders cannot be empty")
    private List<PageOrder> pageOrders;

    /**
     * Single page order update with optional cross-group move support
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Single page order update specifying the target group and new position for a page")
    public static class PageOrder {

        @Schema(description = "ID of the page to reorder or move", example = "c1949fc4-15b0-49ba-bf48-ecd649cd0684",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "Page ID is required")
        private String pageId;

        @Schema(description = "Target group ID. If different from current group, page will be moved. "
                + "If null, uses the group ID from the URL path.", example = "cb1499a9-baac-4cd3-9d71-09acec1530aa")
        private String targetGroupId;

        @Schema(description = "New 0-indexed position for the page within the target group", example = "0",
                minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "New order index is required")
        private Integer newOrderIndex;

    }

}
