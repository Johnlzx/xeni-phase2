package com.cosxai.legalcase.dto.activity;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.cosxai.legalcase.domain.activity.ActivityType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ActivityLogRequest {

    @NotBlank(message = "Workflow instance ID cannot be empty")
    @JsonProperty("workflow_instance_id")
    private String workflowInstanceId;

    @NotNull(message = "Activity type cannot be empty")
    @JsonProperty("activity_type")
    private String activityType;

    @JsonProperty("user_id")
    private String userId;

    @JsonProperty("workspace_id")
    private String workspaceId;

    @JsonProperty("full_name")
    private String fullName;

    private Map<String, Object> metadata;

}