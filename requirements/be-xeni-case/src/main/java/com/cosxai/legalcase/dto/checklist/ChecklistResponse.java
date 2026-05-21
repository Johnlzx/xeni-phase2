package com.cosxai.legalcase.dto.checklist;

import com.cosxai.legalcase.enums.ChecklistStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * Response for GET /cases/{caseId}/checklist — renders the left sidebar
 */
public record ChecklistResponse(String id, String caseId, ChecklistStatus status, BigDecimal overallCompletion,
        int totalSections, int completedSections, List<ChecklistSectionSummary> sections) {
}
