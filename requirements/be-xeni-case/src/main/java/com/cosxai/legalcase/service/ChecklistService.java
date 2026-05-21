package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.checklist.*;
import com.cosxai.legalcase.enums.DocumentAnalysisStatus;

import java.util.List;

/**
 * Service for managing case checklists and their sections
 */
public interface ChecklistService {

    /**
     * Get checklist overview for a case (sidebar data)
     */
    ChecklistResponse getChecklist(String caseId);

    /**
     * Get detailed section information including schema and data
     */
    SectionDetailResponse getSectionDetail(String caseId, String sectionKey);

    /**
     * Add a document reference to a section
     */
    AddReferenceResponse addReference(String caseId, String sectionKey, String documentId);

    /**
     * Manage a document reference. Action is derived from the document's current analysis
     * status: ANALYZED documents are unlinked (set STALE), PENDING documents are removed,
     * and STALE documents are rejected.
     */
    ManageReferenceResponse manageReference(String caseId, String sectionKey, String documentId);

    /**
     * Generate checklist sections from schema x-section annotations. Idempotent — skips
     * if sections already exist.
     */
    void generateSections(String caseId);

    /**
     * Match existing case documents to sections using schema x-docTypes and pre-mapping
     * registry.
     */
    void matchDocumentsToSections(String caseId);

    /**
     * Recalculate field completion for a single section.
     */
    void updateSectionCompletion(String caseId, String sectionKey);

    /**
     * Recalculate overall checklist completion from all sections.
     */
    void updateOverallCompletion(String caseId);

    /**
     * Update a document reference status within a section.
     */
    void updateDocumentRefStatus(String caseId, String sectionKey, String documentId, DocumentAnalysisStatus status);

    /**
     * Mark all PENDING document references in a section as ANALYZED after OCR +
     * consolidation completes.
     */
    void markSectionRefsAnalyzed(String caseId, String sectionKey);

    /**
     * Set a section's persisted status to {@code ANALYZING} to indicate that OCR
     * processing is in progress. The status is cleared automatically when
     * {@link #updateSectionCompletion} runs.
     */
    void setSectionAnalyzingStatus(String caseId, String sectionKey);

    /**
     * Clear profile data for the given mount paths (molecule keys) before reanalysis.
     * Ensures stale data from removed document references is cleaned up.
     */
    void clearSectionProfileData(String caseId, List<String> mountPaths);

}
