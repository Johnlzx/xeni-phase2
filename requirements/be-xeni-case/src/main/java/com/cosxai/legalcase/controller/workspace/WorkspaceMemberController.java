package com.cosxai.legalcase.controller.workspace;

import com.cosxai.core.common.dto.RestPage;
import com.cosxai.legalcase.client.workspace.WorkspaceClient;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceMemberDetailsResponse;
import com.cosxai.legalcase.service.SecurityContextService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

/**
 * Workspace Member Controller
 */
@Slf4j
@RestController
@RequestMapping("/members")
@RequiredArgsConstructor
@Tag(name = "Workspace Member", description = "Workspace member management APIs")
public class WorkspaceMemberController {

    private final WorkspaceClient workspaceMemberClient;

    private final SecurityContextService securityContextService;

    /**
     * Get workspace members with pagination
     */
    @GetMapping
    @Operation(summary = "Get workspace members",
            description = "Returns paginated workspace members with optional filtering")
    public RestPage<WorkspaceMemberDetailsResponse> getMembers(
            @Parameter(description = "Role filter") @RequestParam(required = false) String role,
            @Parameter(description = "Active status filter") @RequestParam(required = false) Boolean isActive,
            @Parameter(description = "Page number (0-based)") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "Sort field") @RequestParam(defaultValue = "createdAt") String sort,
            @Parameter(description = "Sort direction") @RequestParam(defaultValue = "desc") String direction) {

        String workspaceId = securityContextService.requireWorkspaceId();
        log.info("Fetching members for workspace: {}, role: {}, isActive: {}, page: {}, size: {}", workspaceId, role,
                isActive, page, size);

        return workspaceMemberClient.getWorkspaceMemberList(workspaceId, role, isActive, page, size, sort, direction);
    }

}