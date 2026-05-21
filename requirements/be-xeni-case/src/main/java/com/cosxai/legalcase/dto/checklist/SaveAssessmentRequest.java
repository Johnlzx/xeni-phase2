package com.cosxai.legalcase.dto.checklist;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

/**
 * Request body for PUT /cases/{caseId}/checklist/assessment
 */
public record SaveAssessmentRequest(@NotNull Map<String, Object> data) {
}
