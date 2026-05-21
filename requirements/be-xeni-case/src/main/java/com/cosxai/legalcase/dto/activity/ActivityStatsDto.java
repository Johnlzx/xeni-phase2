package com.cosxai.legalcase.dto.activity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ActivityStatsDto {

    private Map<String, Integer> dailyStats;

    private Map<String, Integer> overallStats;

    private String startDate;

    private String endDate;

    private Integer days;

}