package com.cosxai.legalcase.service.activity;

import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.client.intelligence.IntelligenceClient;
import com.cosxai.legalcase.client.workspace.WorkspaceClient;
import com.cosxai.legalcase.client.workspace.dto.WorkspaceMemberDetailsResponse;
import com.cosxai.legalcase.dto.activity.ActivityLogDto;
import com.cosxai.legalcase.dto.activity.ActivityLogRequest;
import com.cosxai.legalcase.dto.activity.ActivityTimelineDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityServiceImpl implements ActivityService {

    private final IntelligenceClient intelligenceClient;

    private final WorkspaceClient workspaceMemberClient;

    @Override
    public ActivityLogDto logActivity(ActivityLogRequest request) {
        log.info("Log activity: workflowInstanceId={}, activityType={}, workspaceId={}, userId={}",
                request.getWorkflowInstanceId(), request.getActivityType(), ContextUtils.getWorkspaceId(),
                ContextUtils.getUserId());
        request.setUserId(ContextUtils.getUserId());
        request.setWorkspaceId(ContextUtils.getWorkspaceId());
        if (null != ContextUtils.getWorkspaceId() && null != ContextUtils.getUserId()) {
            WorkspaceMemberDetailsResponse workspaceMemberByUserId = workspaceMemberClient
                .getWorkspaceMemberByUserId(request.getWorkspaceId(), request.getUserId());
            request.setFullName(workspaceMemberByUserId.getName());
        }
        return intelligenceClient.logActivity(request);
    }

    @Override
    public ActivityTimelineDto getWorkflowActivityTimeline(String workflowInstanceId) {
        log.info("Get workflow activity timeline: workflowInstanceId={}", workflowInstanceId);

        return intelligenceClient.getWorkflowActivityTimeline(workflowInstanceId);
    }

    @Override
    public List<ActivityLogDto> getUserActivityHistory(String userId, Integer limit) {
        log.info("Get user activity history: userId={}, limit={}", userId, limit);

        return intelligenceClient.getUserActivityHistory(userId, limit);
    }

}