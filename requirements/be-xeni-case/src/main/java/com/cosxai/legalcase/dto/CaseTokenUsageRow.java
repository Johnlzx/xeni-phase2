package com.cosxai.legalcase.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

@Data
@Builder
public class CaseTokenUsageRow {

    private LocalDate date;

    private String caseId;

    private String provider;

    private String model;

    // Actual API calls
    private Long promptTokens;

    private Long completionTokens;

    private Long callCount;

    // Cache hits (tokens saved)
    private Long cachedPromptTokens;

    private Long cachedCompletionTokens;

    private Long cacheHitCount;

}
