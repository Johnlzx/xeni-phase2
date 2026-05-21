package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.ValidationIssueDeactivateRequest;
import com.cosxai.legalcase.dto.ValidationIssueDeactivateResponse;
import com.cosxai.legalcase.dto.ValidationIssueIgnoreRequest;
import com.cosxai.legalcase.dto.ValidationIssueIgnoreResponse;

/**
 * Service interface for managing validation issues Provides methods for viewing,
 * ignoring, and resolving validation issues
 */
public interface ValidationIssueService {

    /**
     * Ignore validation issues
     */
    ValidationIssueIgnoreResponse ignoreValidationIssues(String caseId, ValidationIssueIgnoreRequest request);

    /**
     * Deactivate validation issues for a document
     */
    ValidationIssueDeactivateResponse deactivateValidationIssues(String caseId,
            ValidationIssueDeactivateRequest request);

}
