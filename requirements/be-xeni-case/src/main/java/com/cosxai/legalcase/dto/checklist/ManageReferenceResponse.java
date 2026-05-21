package com.cosxai.legalcase.dto.checklist;

import com.cosxai.legalcase.enums.DocumentAnalysisStatus;

/**
 * Response for PUT
 * /cases/{caseId}/checklist/sections/{sectionKey}/references/{documentId}
 */
public record ManageReferenceResponse(String sectionKey, String documentId, DocumentAnalysisStatus analysisStatus,
        boolean removed, String message) {
}
