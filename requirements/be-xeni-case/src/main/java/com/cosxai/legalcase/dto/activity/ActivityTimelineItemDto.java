package com.cosxai.legalcase.dto.activity;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.sql.Timestamp;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ActivityTimelineItemDto {

    private Long id;

    @JsonProperty("activity_type")
    private String activityType;

    @JsonProperty("user_id")
    private String userId;

    @JsonProperty("full_name")
    private String fullName;

    @JsonProperty("occurred_at")
    private Timestamp occurredAt;

    @JsonProperty("occurred_at_formatted")
    private String occurredAtFormatted;

    private Map<String, Object> metadata;

    @JsonProperty("display_message")
    private String displayMessage;

}