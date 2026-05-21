package com.cosxai.legalcase.controller.internal;

import com.cosxai.legalcase.dto.AdminCaseStatisticsResponse;
import com.cosxai.legalcase.dto.StatisticsByRoleDto;
import com.cosxai.legalcase.service.CaseService;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Slf4j
@Hidden
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/cases")
public class InternalCasesController {

    private final CaseService caseService;

    @GetMapping("/statistics")
    @Operation(summary = "Get case statistics for admin/bizops dashboard",
            description = "Retrieves aggregated statistics including total cases, cases created in current month, and total users. "
                    + "Statistics can be filtered by workspace or shown for all workspaces."
                    + "\n\n**Workspace Filtering:**"
                    + "\n- Provide workspaceId parameter to get statistics for specific workspace"
                    + "\n- Omit workspaceId to get statistics across all workspaces (admin privilege)"
                    + "\n\n**Security Requirements:**" + "\n- Requires ADMIN or BIZOPS role in JWT token"
                    + "\n- JWT authentication is mandatory",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Statistics retrieved successfully",
                    content = { @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AdminCaseStatisticsResponse.class)) }),
            @ApiResponse(responseCode = "403", description = "Insufficient permissions",
                    content = { @Content(mediaType = "application/json") }),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = { @Content(mediaType = "application/json") }) })
    public ResponseEntity<List<AdminCaseStatisticsResponse>> getStatistics(
            @Parameter(description = "Workspace ID to filter statistics (optional, omit for all workspaces)",
                    required = false, example = "550e8400-e29b-41d4-a716-446655440000") @RequestParam(
                            value = "workspaceId") List<String> workspaceIdList) {
        log.info("Admin statistics request for workspace: '{}'", workspaceIdList);

        List<AdminCaseStatisticsResponse> statisticsList = caseService.getCaseStatistics(workspaceIdList);
        return ResponseEntity.ok(statisticsList);
    }

    @ApiResponses(value = { @ApiResponse(responseCode = "200", description = "Statistics retrieved successfully",
            content = { @Content(mediaType = "text/plain") }) })
    @GetMapping("/total")
    public ResponseEntity<Long> getTotalCase() {
        Long total = caseService.countAllCases();
        return ResponseEntity.ok(total);
    }

    @ApiResponses(value = { @ApiResponse(responseCode = "200", description = "Statistics retrieved successfully") })
    @GetMapping("/statistics-by-role")
    public ResponseEntity<List<StatisticsByRoleDto>> statisticsManageCaseCount(
            @RequestParam List<String> memberIdList) {
        List<StatisticsByRoleDto> dtoList = caseService.statisticsManageCaseCount(memberIdList);
        return ResponseEntity.ok(dtoList);
    }

}
