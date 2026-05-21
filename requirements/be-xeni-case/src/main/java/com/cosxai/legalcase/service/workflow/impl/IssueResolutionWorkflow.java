package com.cosxai.legalcase.service.workflow.impl;

import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.IssueResolutionContext;
import com.cosxai.legalcase.domain.ProcessingResult;
import com.cosxai.legalcase.enums.ResolutionMethod;
import com.cosxai.legalcase.service.workflow.DocumentWorkflow;
import com.cosxai.legalcase.service.workflow.node.FieldCorrectionNode;
import com.cosxai.legalcase.service.workflow.node.OcrProcessingNode;
import com.cosxai.legalcase.service.workflow.node.ProcessingNode;
import com.cosxai.legalcase.service.workflow.node.ValidationNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Issue Resolution Workflow for fixing validation problems
 *
 * Supports two main resolution methods: 1. FIELD_CORRECTION: Chat-based field corrections
 * → Direct document.metadata_json updates 2. FILE_PROCESSING: File reprocessing → OCR +
 * Type consistency check + Validation
 *
 * Key principles: - Document-level isolation (no profile impact) - Type consistency
 * checking for file reprocessing - Category-specific validation to prevent issue spread
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IssueResolutionWorkflow implements DocumentWorkflow {

    private final FieldCorrectionNode fieldCorrectionNode;

    private final OcrProcessingNode ocrProcessingNode; // Reused with workflow-aware
                                                       // behavior

    private final ValidationNode validationNode; // Reused for document-level validation

    @Override
    public ProcessingResult process(DocumentContext context) {
        if (!(context instanceof IssueResolutionContext)) {
            log.error("IssueResolutionWorkflow received non-IssueResolutionContext: {}", context.getClass());
            return ProcessingResult.failure(context);
        }

        IssueResolutionContext issueContext = (IssueResolutionContext) context;

        log.info("Starting issue resolution workflow: method={}, document={}", issueContext.getResolutionMethod(),
                issueContext.getTargetDocumentId());

        try {
            // Get processing nodes based on resolution method
            List<ProcessingNode> processingNodes = getProcessingNodesForMethod(issueContext.getResolutionMethod());

            // Execute nodes in order
            for (ProcessingNode node : processingNodes) {
                String nodeName = node.getClass().getSimpleName();

                if (node.canHandle(context)) {
                    log.info("Executing issue resolution node: {}", nodeName);

                    long startTime = System.currentTimeMillis();
                    node.process(context);
                    long duration = System.currentTimeMillis() - startTime;

                    log.info("Completed node {} in {}ms", nodeName, duration);

                    // Stop if errors occurred
                    if (context.hasErrors()) {
                        log.warn("Issue resolution stopped due to errors in node: {}", nodeName);
                        break;
                    }
                }
                else {
                    log.debug("Skipping node {} - cannot handle current context", nodeName);
                }
            }

            // Determine final result
            ProcessingResult result = context.hasErrors() ? ProcessingResult.failure(context)
                    : ProcessingResult.success(context);

            log.info("Issue resolution workflow completed: success={}, method={}, errors={}", result.isSuccess(),
                    issueContext.getResolutionMethod(), context.getErrors().size());

            return result;

        }
        catch (Exception e) {
            log.error("Issue resolution workflow failed for document: {}", issueContext.getTargetDocumentId(), e);
            context.addError(new com.cosxai.legalcase.domain.ProcessingError("ISSUE_RESOLUTION_WORKFLOW_FAILED",
                    "Issue resolution workflow failed: " + e.getMessage()));
            return ProcessingResult.failure(context);
        }
    }

    /**
     * Get processing nodes based on resolution method
     */
    private List<ProcessingNode> getProcessingNodesForMethod(ResolutionMethod method) {
        List<ProcessingNode> nodes = new ArrayList<>();

        switch (method) {
            case FIELD_CORRECTION:
                // Field correction workflow: Direct field updates + Validation
                nodes.add(fieldCorrectionNode); // Order 1: Apply field corrections
                nodes.add(validationNode); // Order 2: Validate corrections
                break;

            case FILE_PROCESSING:
                // File reprocessing workflow: OCR + Type check + Validation
                nodes.add(ocrProcessingNode); // Order 2: OCR processing (workflow-aware)
                nodes.add(validationNode); // Order 3: Document validation
                break;

            case MANUAL_RESOLUTION:
                // Manual resolution: Just validation to verify resolution
                nodes.add(validationNode); // Order 3: Validation only
                break;

            default:
                log.warn("Unknown resolution method: {}, defaulting to validation only", method);
                nodes.add(validationNode);
        }

        // Sort by order
        nodes.sort(Comparator.comparingInt(ProcessingNode::getOrder));

        log.info("Selected {} processing nodes for resolution method: {}", nodes.size(), method);
        return nodes;
    }

    /**
     * Create issue resolution context for field correction
     */
    public static IssueResolutionContext createFieldCorrectionContext(String caseId, String documentId,
            String fieldPath, Object correctedValue) {
        return IssueResolutionContext.forFieldCorrection(caseId, documentId, fieldPath, correctedValue);
    }

    /**
     * Create issue resolution context for file reprocessing
     */
    public static IssueResolutionContext createFileReprocessingContext(String caseId, String documentId) {
        return IssueResolutionContext.forFileReprocessing(caseId, documentId);
    }

}