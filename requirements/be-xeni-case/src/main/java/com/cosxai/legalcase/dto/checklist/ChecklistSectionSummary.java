package com.cosxai.legalcase.dto.checklist;

import com.cosxai.legalcase.enums.SectionStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * Summary of a single checklist section for the sidebar view
 */
public record ChecklistSectionSummary(String sectionKey, String sectionTitle, int sectionOrder, String type,
        SectionStatus status, BigDecimal completionPercentage, int totalFields, int completedFields, int totalItems,
        int completedItems, int fieldsNeeded, List<DocumentRefDto> documentRefs) {
}
