package com.cosxai.legalcase.service.activity;

import com.cosxai.legalcase.dto.activity.ActivityLogDto;
import com.cosxai.legalcase.dto.activity.ActivityLogRequest;
import com.cosxai.legalcase.dto.activity.ActivityTimelineDto;

import java.util.List;
import java.util.Map;

public interface ActivityService {

    ActivityLogDto logActivity(ActivityLogRequest request);

    ActivityTimelineDto getWorkflowActivityTimeline(String workflowInstanceId);

    List<ActivityLogDto> getUserActivityHistory(String userId, Integer limit);

}