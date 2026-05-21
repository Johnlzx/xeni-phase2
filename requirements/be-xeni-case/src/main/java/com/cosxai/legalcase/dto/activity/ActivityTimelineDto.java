package com.cosxai.legalcase.dto.activity;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ActivityTimelineDto {

    @JsonProperty("workflow_instance_id")
    private String workflowInstanceId;

    @JsonProperty("timeline")
    private List<ActivityTimelineItemDto> timeline;

    @JsonProperty("total_activities")
    private Integer totalActivities;

}