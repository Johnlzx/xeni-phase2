package com.cosxai.legalcase.dto.checklist;

import com.cosxai.legalcase.enums.AssessmentStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Response for GET /cases/{caseId}/checklist/assessment
 */
public record AssessmentResponse(String caseId, String visaType, String visaTypeDisplayName, AssessmentStatus status,
        BigDecimal completionPercentage, int answeredQuestions, int totalQuestions, Map<String, Object> jsonSchema,
        Map<String, Object> data, List<DocumentRefDto> documentRefs) {
}
