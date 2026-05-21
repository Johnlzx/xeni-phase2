package com.cosxai.legalcase.dto.checklist;

import com.cosxai.legalcase.enums.SectionStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Response for GET /cases/{caseId}/checklist/sections/{sectionKey}
 */
public record SectionDetailResponse(String sectionKey, String sectionTitle, int sectionOrder, SectionStatus status,
        BigDecimal completionPercentage, int totalFields, int completedFields, Map<String, Object> jsonSchema,
        Map<String, Object> data, List<String> missingFields, List<String> requiredFieldPaths,
        List<String> allFieldPaths, List<DocumentRefDto> documentRefs, int fieldsNeeded, String showMode) {
}
