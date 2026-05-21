package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.dto.checklist.AddReferenceResponse;
import com.cosxai.legalcase.dto.checklist.AssessmentResponse;
import com.cosxai.legalcase.dto.checklist.ManageReferenceResponse;
import com.cosxai.legalcase.dto.checklist.SaveAssessmentRequest;
import com.cosxai.legalcase.dto.checklist.SaveAssessmentResponse;

import java.util.List;

/**
 * Service for managing pre-assessment questionnaires and assessment evidence
 */
public interface AssessmentService {

    AssessmentResponse getAssessment(String caseId);

    SaveAssessmentResponse saveAssessment(String caseId, SaveAssessmentRequest request);

    /**
     * Analyze case note document images to auto-fill unanswered assessment questions.
     * @param caseId case ID
     * @param documentGroupId DocumentGroup ID containing page images for analysis
     * @return number of questions newly answered, or 0 if skipped
     */
    int analyzeAndAutoFillAssessment(String caseId, String documentGroupId);

    /**
     * Add a document reference to assessment evidence.
     */
    AddReferenceResponse addAssessmentReference(String caseId, String documentId);

    /**
     * Manage (unlink/remove/recover) an assessment reference.
     */
    ManageReferenceResponse manageAssessmentReference(String caseId, String documentId);

    /**
     * Core AI analysis logic for assessment. Used by both single-document auto-fill and
     * multi-document re-analysis.
     * @param overwrite if true, analyze ALL questions and overwrite existing answers
     * (re-analysis mode); if false, only fill unanswered questions (auto-fill mode)
     * @return number of questions filled or updated
     */
    int executeAssessmentAnalysis(String caseId, List<FileAttachmentDTO> pages, boolean overwrite);

    /**
     * Delete STALE assessment evidence records. Transactional wrapper for stream
     * handlers.
     * @return number of records deleted
     */
    int removeStaleAssessmentEvidence(String caseId);

    /**
     * Mark PENDING assessment evidence as ANALYZED. Transactional wrapper for stream
     * handlers.
     * @return number of records updated
     */
    int markPendingAssessmentEvidenceAnalyzed(String caseId);

}
