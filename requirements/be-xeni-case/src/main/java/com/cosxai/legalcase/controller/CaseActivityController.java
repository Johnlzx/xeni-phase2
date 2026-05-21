package com.cosxai.legalcase.controller;

import com.cosxai.legalcase.domain.CaseActivity;
import com.cosxai.legalcase.dto.CaseActivityDto;
import com.cosxai.legalcase.service.CaseActivityService;
import com.cosxai.legalcase.service.CaseActivityStreamService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * Controller for case activity endpoints. Provides both SSE streaming and REST endpoints
 * for case activities.
 */
@Slf4j
@RestController
@RequestMapping("/cases/{caseId}/activities")
@RequiredArgsConstructor
@Tag(name = "Case Activities", description = "Case activity tracking and streaming endpoints")
public class CaseActivityController {

    private final CaseActivityService activityService;

    private final CaseActivityStreamService streamService;

    /**
     * Stream case activities via SSE. Returns real-time updates on case activities
     * including document processing progress.
     *
     * Events: - activities_connected: Initial snapshot on connect -
     * processing_status_update: Real-time updates during processing -
     * processing_completed: Processing finished - processing_error: Processing error -
     * activity_created: New activity recorded - heartbeat: Keep-alive (every 30s)
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE + "; charset=utf-8")
    @Operation(summary = "Stream case activities",
            description = "Provides real-time SSE streaming of case activities. "
                    + "Sends initial status snapshot on connect, then streams updates as activities occur.")
    @ApiResponses({ @ApiResponse(responseCode = "200", description = "Stream established successfully"),
            @ApiResponse(responseCode = "404", description = "Case not found") })
    public Flux<String> streamActivities(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId) {
        log.debug("SSE activity stream requested for case: {}", caseId);
        return streamService.streamCaseActivities(caseId);
    }

    /**
     * Get paginated case activities (REST API). Returns activity history with optional
     * filtering by activity types.
     */
    @GetMapping
    @Operation(summary = "Get case activities",
            description = "Returns paginated activity history for a case. " + "Optionally filter by activity types.")
    @ApiResponses({ @ApiResponse(responseCode = "200", description = "Activities retrieved successfully"),
            @ApiResponse(responseCode = "404", description = "Case not found") })
    public Page<CaseActivityDto> getActivities(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId,
            @Parameter(
                    description = "Filter by activity types (e.g., DOCUMENT_STATUS_CHANGED, CASE_PROCESSING_COMPLETED)") @RequestParam(
                            required = false) List<CaseActivity.ActivityType> types,
            @PageableDefault(size = 20) Pageable pageable) {
        log.debug("REST activities requested for case: {}, types: {}", caseId, types);

        if (types != null && !types.isEmpty()) {
            return activityService.getActivitiesByTypes(caseId, types, pageable);
        }
        return activityService.getActivities(caseId, pageable);
    }

    /**
     * Get current processing status (for compatibility and quick status checks). Returns
     * a snapshot of the current processing state.
     */
    @GetMapping("/status")
    @Operation(summary = "Get current processing status",
            description = "Returns current document processing status for a case. "
                    + "Use this for quick status checks when SSE is not available.")
    @ApiResponses({ @ApiResponse(responseCode = "200", description = "Status retrieved successfully"),
            @ApiResponse(responseCode = "404", description = "Case not found") })
    public CaseActivityDto.ProcessingStatus getProcessingStatus(
            @Parameter(description = "Case ID", required = true) @PathVariable String caseId) {
        log.debug("REST processing status requested for case: {}", caseId);
        return activityService.buildCurrentStatus(caseId);
    }

}
