package com.cosxai.legalcase.dto.checklist;

/**
 * Formerly held action field for manage-reference endpoint. Retained as empty marker; the
 * DELETE endpoint now derives action from the document's current analysis status.
 */
public record ManageReferenceRequest() {
}
