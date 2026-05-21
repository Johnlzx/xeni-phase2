package com.cosxai.legalcase.dto.checklist;

import com.cosxai.legalcase.enums.DocumentAnalysisStatus;

/**
 * Response for POST /cases/{caseId}/checklist/sections/{sectionKey}/references
 */
public record AddReferenceResponse(String sectionKey, String documentId, String documentName, String documentType,
        String displayName, DocumentAnalysisStatus analysisStatus, String message) {
}
