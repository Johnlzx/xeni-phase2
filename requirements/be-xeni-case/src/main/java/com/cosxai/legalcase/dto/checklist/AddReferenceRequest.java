package com.cosxai.legalcase.dto.checklist;

import jakarta.validation.constraints.NotBlank;

/**
 * Request body for POST /cases/{caseId}/checklist/sections/{sectionKey}/references
 */
public record AddReferenceRequest(@NotBlank String documentId) {
}
