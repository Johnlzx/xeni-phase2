package com.cosxai.legalcase.controller;

import com.cosxai.legalcase.dto.AdminCaseListResponse;
import com.cosxai.legalcase.dto.AdminCaseStatisticsResponse;
import com.cosxai.legalcase.service.CaseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Admin/Bizops specific controller for cases management Provides simplified views and
 * operations for administrative users
 *
 * <p>
 * <strong>Access Control:</strong>
 * </p>
 * <ul>
 * <li>Requires ADMIN or BIZOPS role</li>
 * <li>Cross-workspace access allowed for administrative oversight</li>
 * <li>JWT authentication required</li>
 * </ul>
 */
@RestController
@RequestMapping("/admin/cases")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Admin Cases", description = "Admin/Bizops specific cases management API with simplified views")
@PreAuthorize("hasRole('ADMIN') or hasRole('BIZOPS')")
@SecurityRequirement(name = "bearerAuth")
public class AdminCasesController {

    private final CaseService caseService;

    /**
     * Get paginated list of cases for admin/bizops users Returns simplified case
     * information suitable for administrative overview
     * @param workspaceId Optional workspace ID to filter cases
     * @param searchTerm Optional search term for filtering cases
     * @param page Page number (zero-based)
     * @param size Page size
     * @param sortDirection Sort direction (ASC/DESC)
     * @param sortField Sort field
     * @return Paginated list of simplified case information
     */
    @GetMapping
    @Operation(summary = "List cases for admin/bizops users",
            description = "Retrieves a paginated list of cases with simplified information optimized for administrative users. "
                    + "Includes essential case details like ID, creation date, client information, and document counts. "
                    + "This endpoint is designed specifically for bizops and admin users who need quick overview of cases."
                    + "\n\n**Workspace Filtering:**"
                    + "\n- Provide workspaceId parameter to filter cases by specific workspace"
                    + "\n- Omit workspaceId to see cases from all workspaces (admin/bizops privilege)"
                    + "\n\n**Security Requirements:**" + "\n- Requires ADMIN or BIZOPS role in JWT token"
                    + "\n- Provides cross-workspace visibility for administrative oversight"
                    + "\n- JWT authentication is mandatory",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses(value = { @ApiResponse(responseCode = "200", description = "Cases retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters"),
            @ApiResponse(responseCode = "500", description = "Internal server error") })
    public ResponseEntity<Page<AdminCaseListResponse>> listCasesForAdmin(
            @Parameter(description = "Workspace ID to filter cases (optional, omit for all workspaces)",
                    required = false, example = "550e8400-e29b-41d4-a716-446655440000") @RequestParam(
                            value = "workspaceId", required = false) String workspaceId,

            @Parameter(description = "Search term to filter cases by title, client name, or case ID", required = false,
                    example = "Ahmed Hassan") @RequestParam(value = "keyword", required = false) String searchTerm,

            @Parameter(description = "Page number (zero-based)",
                    example = "0") @RequestParam(defaultValue = "0") int page,

            @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size,

            @Parameter(description = "Sort direction (ASC/DESC)",
                    example = "DESC") @RequestParam(defaultValue = "DESC") String sortDirection,

            @Parameter(description = "Sort field",
                    example = "createdAt") @RequestParam(defaultValue = "createdAt") String sortField) {
        log.debug("Admin cases list request - workspace: '{}', search: '{}', page: {}, size: {}", workspaceId,
                searchTerm, page, size);

        Sort sort = Sort.by(Sort.Direction.fromString(sortDirection), sortField);
        Pageable pageable = PageRequest.of(page, size, sort);

        Page<AdminCaseListResponse> response = caseService.listCasesForAdmin(workspaceId, searchTerm, pageable);

        return ResponseEntity.ok(response);
    }

    /**
     * Get statistics for admin/bizops dashboard Returns aggregated counts for cases and
     * users
     * @param workspaceId Optional workspace ID to filter statistics
     * @return Statistics with total and monthly counts
     */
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
    public ResponseEntity<AdminCaseStatisticsResponse> getStatistics(
            @Parameter(description = "Workspace ID to filter statistics (optional, omit for all workspaces)",
                    required = false, example = "550e8400-e29b-41d4-a716-446655440000") @RequestParam(
                            value = "workspaceId", required = false) String workspaceId) {
        log.debug("Admin statistics request for workspace: '{}'", workspaceId);

        AdminCaseStatisticsResponse statistics = caseService.getAdminStatistics(workspaceId);

        return ResponseEntity.ok(statistics);
    }

}