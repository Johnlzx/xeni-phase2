package com.cosxai.legalcase.dto.checklist;

import com.cosxai.legalcase.enums.DocumentAnalysisStatus;

import java.time.Instant;

/**
 * Document reference DTO in checklist section responses
 */
public record DocumentRefDto(String documentId, String documentName, String documentType, String displayName,
        DocumentAnalysisStatus analysisStatus, Instant uploadedAt, Instant analyzedAt) {
}
