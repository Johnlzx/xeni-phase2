package com.cosxai.legalcase.dto.checklist;

import com.cosxai.legalcase.enums.AssessmentStatus;

import java.math.BigDecimal;

/**
 * Response for PUT /cases/{caseId}/checklist/assessment
 */
public record SaveAssessmentResponse(String caseId, AssessmentStatus assessmentStatus, BigDecimal completionPercentage,
        int answeredQuestions, int totalQuestions) {
}
