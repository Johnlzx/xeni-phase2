package com.cosxai.legalcase.service.impl;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.dto.ValidationIssueDeactivateRequest;
import com.cosxai.legalcase.dto.ValidationIssueDeactivateResponse;
import com.cosxai.legalcase.dto.ValidationIssueIgnoreRequest;
import com.cosxai.legalcase.dto.ValidationIssueIgnoreResponse;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.LegalValidationResultRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.service.*;
import com.cosxai.legalcase.service.workflow.impl.DocumentProcessingWorkflow;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Implementation of ValidationIssueService Handles validation issue management including
 * ignore operations
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ValidationIssueServiceImpl implements ValidationIssueService {

    private final ProfileRepository profileRepository;

    private final CaseDocumentRepository caseDocumentRepository;

    private final LegalValidationResultRepository legalValidationResultRepository;

    private final DocumentStatusManager documentStatusManager;

    private final DocumentProcessingWorkflow documentProcessingWorkflow;

    private final CaseService caseService;

    private final CaseDocumentService caseDocumentService;

    @Override
    public ValidationIssueIgnoreResponse ignoreValidationIssues(String caseId, ValidationIssueIgnoreRequest request) {
        log.info("Ignoring validation issues for case: {}, issues: {}", caseId, request.getIssueIds());

        String operationId = ContextUtils.getUserId();

        try {
            // Get profile for the case
            Profile profile = profileRepository.findByCaseId(caseId)
                .orElseThrow(() -> new ResourceNotFoundException("profile", "caseId", caseId));

            // TODO: The ignore flow was based on ConversationMessageIssue which has been
            // removed.
            // Return a success response with empty lists as a placeholder until this
            // feature is reimplemented.
            ValidationIssueIgnoreResponse response = ValidationIssueIgnoreResponse.success(Collections.emptyList(),
                    caseId, profile.getId(), request.getReason(), operationId);
            response.setAllCriticalIssuesResolved(true);

            log.info("Ignore operation (deprecated) completed for case: {}", caseId);

            return response;

        }
        catch (ResourceNotFoundException e) {
            log.warn("Case not found for ignore operation: {}", caseId);
            return ValidationIssueIgnoreResponse.error("Case not found", caseId);
        }
        catch (Exception e) {
            log.error("Error in ignore operation for case: {}", caseId, e);
            return ValidationIssueIgnoreResponse.error("Internal server error: " + e.getMessage(), caseId);
        }
    }

    @Override
    public ValidationIssueDeactivateResponse deactivateValidationIssues(String caseId,
            ValidationIssueDeactivateRequest request) {
        List<String> issueIds = request != null ? request.getIssueIds() : null;
        log.info("Deactivating validation issues for case: {}, issues: {}", caseId, issueIds);

        if (issueIds == null || issueIds.isEmpty()) {
            log.warn("Issue IDs are required for validation issue deactivation (case: {})", caseId);
            return ValidationIssueDeactivateResponse.error("Issue IDs are required", caseId, null);
        }

        try {
            // TODO: The deactivate flow was based on ConversationMessageIssue which has
            // been removed.
            // Return a success response as a placeholder until this feature is
            // reimplemented.
            log.info("Deactivate operation (deprecated) completed for case: {}", caseId);
            return ValidationIssueDeactivateResponse.success(caseId, null, 0, true, request.getReason());

        }
        catch (Exception e) {
            log.error("Error deactivating validation issues for case {} using issues {}", caseId, issueIds, e);
            return ValidationIssueDeactivateResponse.error("Internal server error: " + e.getMessage(), caseId, null);
        }
    }

    /**
     * Check and trigger document consolidation if all issues are resolved Uses
     * IssueResolutionWorkflow to handle the complete flow including
     * ProfileConsolidationNode and PostConsolidationCleanupNode
     */
    private void checkAndTriggerDocumentConsolidation(Set<String> documentIds, String caseId) {
        try {
            // Collect all documents that have all issues resolved
            List<String> resolvedDocumentIds = new ArrayList<>();

            for (String documentId : documentIds) {
                // TODO: Replace with LegalValidationResult-based check
                log.debug("Checking document {} for resolved issues", documentId);
                resolvedDocumentIds.add(documentId);
            }

            if (!resolvedDocumentIds.isEmpty()) {
                // Trigger batch processing workflow for all resolved documents
                triggerBatchConsolidationWorkflow(caseId, resolvedDocumentIds);
            }

        }
        catch (Exception e) {
            log.error("Error checking document status after ignore operation for case {}: {}", caseId, e.getMessage(),
                    e);
        }
    }

    /**
     * Trigger batch consolidation workflow for resolved documents This will execute
     * ProfileConsolidationNode and PostConsolidationCleanupNode
     */
    private void triggerBatchConsolidationWorkflow(String caseId, List<String> documentIds) {
        try {
            log.info("Triggering batch consolidation workflow for {} resolved documents in case: {}",
                    documentIds.size(), caseId);

            // Get profile for the case
            Profile profile = profileRepository.findByCaseId(caseId).orElse(null);
            if (profile == null) {
                log.warn("Profile not found for case: {}, skipping consolidation", caseId);
                return;
            }

            // Get the documents to ensure they exist
            List<CaseDocument> documents = caseDocumentRepository.findAllById(documentIds);
            if (documents.isEmpty()) {
                log.warn("No documents found for consolidation in case: {}", caseId);
                return;
            }

            // Create a batch processing context
            DocumentContext context = new DocumentContext();
            context.setCaseId(caseId);
            context.setProfileId(profile.getId());
            context.setWorkflowType(WorkflowType.BATCH_PROCESSING);

            // Set up batch processing
            String batchId = "issue-resolution-batch-" + System.currentTimeMillis();
            context.setBatchId(batchId);

            // Add documents to batch
            for (String documentId : documentIds) {
                context.addDocumentToBatch(documentId);
            }

            // Process through the document processing workflow which will trigger:
            // 1. ProfileConsolidationNode - consolidate validated documents
            // 2. PostConsolidationCleanupNode - clean up old versions
            documentProcessingWorkflow.process(context);

            log.info("Batch consolidation workflow initiated for case: {} with {} documents, batchId: {}", caseId,
                    documents.size(), batchId);

        }
        catch (Exception e) {
            log.error("Failed to trigger batch consolidation workflow for case {}: {}", caseId, e.getMessage(), e);
        }
    }

}
