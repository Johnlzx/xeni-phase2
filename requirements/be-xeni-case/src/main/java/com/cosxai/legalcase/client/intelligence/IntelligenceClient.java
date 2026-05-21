package com.cosxai.legalcase.client.intelligence;

import com.cosxai.legalcase.dto.activity.ActivityLogDto;
import com.cosxai.legalcase.dto.activity.ActivityLogRequest;
import com.cosxai.legalcase.dto.activity.ActivityTimelineDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@FeignClient(name = "be-core-intelligence")
public interface IntelligenceClient {

    @PostMapping("/workflows/activities")
    ActivityLogDto logActivity(@RequestBody ActivityLogRequest request);

    @GetMapping("/workflows/{workflowInstanceId}/activities")
    ActivityTimelineDto getWorkflowActivityTimeline(@PathVariable("workflowInstanceId") String workflowInstanceId);

    @GetMapping("/workflows/activities/user/{userId}")
    List<ActivityLogDto> getUserActivityHistory(@PathVariable("userId") String userId,
            @RequestParam(value = "limit", defaultValue = "50") Integer limit);

}