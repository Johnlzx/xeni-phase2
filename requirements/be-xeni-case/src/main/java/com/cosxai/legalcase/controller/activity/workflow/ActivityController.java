package com.cosxai.legalcase.controller.activity.workflow;

import com.cosxai.legalcase.dto.activity.ActivityLogDto;
import com.cosxai.legalcase.dto.activity.ActivityLogRequest;
import com.cosxai.legalcase.dto.activity.ActivityTimelineDto;
import com.cosxai.legalcase.service.activity.ActivityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/activities/workflows")
@RequiredArgsConstructor
@Tag(name = "Activity Management", description = "Activity management APIs")
public class ActivityController {

    private final ActivityService activityService;

    @PostMapping
    @Operation(summary = "Log activity", description = "Record activity operations in workflow")
    public ResponseEntity<ActivityLogDto> logActivity(@Valid @RequestBody ActivityLogRequest request) {
        log.info("Log activity request: {}", request);
        ActivityLogDto result = activityService.logActivity(request);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/{workflowInstanceId}")
    @Operation(summary = "Get workflow activity timeline",
            description = "Get activity timeline by workflow instance ID")
    public ResponseEntity<ActivityTimelineDto> getWorkflowActivityTimeline(
            @Parameter(description = "Workflow instance ID") @PathVariable String workflowInstanceId) {
        log.info("Get workflow activity timeline: {}", workflowInstanceId);
        ActivityTimelineDto timeline = activityService.getWorkflowActivityTimeline(workflowInstanceId);
        return ResponseEntity.ok(timeline);
    }

    @GetMapping("/user/{userId}")
    @Operation(summary = "Get user activity history", description = "Get activity history by user ID")
    public ResponseEntity<List<ActivityLogDto>> getUserActivityHistory(
            @Parameter(description = "User ID") @PathVariable String userId,
            @Parameter(description = "Limit of returned records") @RequestParam(defaultValue = "50") Integer limit) {
        log.info("Get user activity history: userId={}, limit={}", userId, limit);
        List<ActivityLogDto> history = activityService.getUserActivityHistory(userId, limit);
        return ResponseEntity.ok(history);
    }

}