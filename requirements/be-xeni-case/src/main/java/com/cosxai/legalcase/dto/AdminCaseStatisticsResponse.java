package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for admin case statistics Provides aggregated statistics for
 * administrative dashboard
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Admin case statistics response containing total and monthly counts")
public class AdminCaseStatisticsResponse {

    @Schema(description = "Total number of cases in the workspace/system", example = "23")
    private Long totalCases;

    @Schema(description = "Number of cases created in the current month", example = "12")
    private Long casesInCurrentMonth;

    @Schema(description = "Workspace ID if statistics are for a specific workspace",
            example = "550e8400-e29b-41d4-a716-446655440000")
    private String workspaceId;

    @Schema(description = "Workspace name if available", example = "Xeni Immigration Law")
    private String workspaceName;

}