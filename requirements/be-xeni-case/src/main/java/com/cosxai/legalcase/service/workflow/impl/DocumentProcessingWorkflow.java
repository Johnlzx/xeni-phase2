package com.cosxai.legalcase.service.workflow.impl;

import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.ProcessingError;
import com.cosxai.legalcase.domain.ProcessingResult;
import com.cosxai.legalcase.service.workflow.DocumentWorkflow;
import com.cosxai.legalcase.service.workflow.node.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Document processing workflow for profile data collection Handles the complete pipeline
 * from file upload to profile consolidation and validation
 *
 * PROCESSING ORDER (OPTIMIZED FOR DATA SAFETY): 1. PreprocessingNode (order: 1) -
 * Document preprocessing and setup 2. OcrProcessingNode (order: 2) - OCR extraction and
 * document classification 3. ValidationNode (order: 3) - Validate extracted data from all
 * documents 4. ProfileConsolidationNode (order: 4) - Consolidate validated data into
 * profile 5. PostConsolidationCleanupNode (order: 5) - Safely deactivate old documents
 * AFTER successful consolidation
 *
 * KEY IMPROVEMENT: Deduplication now happens AFTER successful consolidation to ensure: -
 * Data safety: Old documents remain active until consolidation succeeds - Error recovery:
 * If consolidation fails, all documents remain available - Logical flow: Documents are
 * marked as superseded only after their data is safely merged
 *
 * Note: ProfileConsolidationNode only runs after validation succeeds, ensuring data
 * quality. Supports both single document and batch processing workflows
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentProcessingWorkflow implements DocumentWorkflow {

    private final PreprocessingNode preprocessingNode;

    private final SchemaMatchingNode schemaMatchingNode;

    private final TypedOcrProcessingNode typedOcrProcessingNode;

    private final ProfileConsolidationNode profileConsolidationNode;

    private final ValidationNode validationNode;

    private final PostConsolidationCleanupNode postConsolidationCleanupNode;

    @Override
    public ProcessingResult process(DocumentContext context) {
        log.debug("Starting document processing workflow for case: {} with workflow type: {}", context.getCaseId(),
                context.getWorkflowType());

        try {
            // Define processing pipeline with explicit nodes
            List<ProcessingNode> processingPipeline = getProcessingPipeline();

            // Sort by processing order
            List<ProcessingNode> orderedSteps = processingPipeline.stream()
                .sorted(Comparator.comparingInt(ProcessingNode::getOrder))
                .toList();

            log.info("Processing {} steps in document workflow: {}", orderedSteps.size(),
                    orderedSteps.stream().map(n -> n.getClass().getSimpleName()).toList());

            // support legacy OCR based on raw case documents
            if (context.getDocumentType() == null) {
                context.setDocumentType(DocumentType.ADDITIONAL_DOCUMENT);
            }
            if (context.getDocumentCategory() == null) {
                context.setDocumentCategory(DocumentType.DocumentCategory.ADDITIONAL);
            }

            // Process steps sequentially with dynamic filtering
            for (ProcessingNode step : orderedSteps) {
                String stepName = step.getClass().getSimpleName();

                // Check if this step can handle the current state
                if (!step.canHandle(context)) {
                    log.debug("Step {} cannot handle current context state {}, skipping", stepName,
                            context.getStatus());
                    continue;
                }

                try {
                    log.info("Executing workflow step: {} (order: {})", stepName, step.getOrder());

                    long startTime = System.currentTimeMillis();
                    step.process(context);
                    long duration = System.currentTimeMillis() - startTime;

                    log.info("Completed step: {} in {}ms", stepName, duration);

                    // Check if step added any errors
                    if (context.hasErrors()) {
                        log.warn("Step {} added {} errors to context", stepName, context.getErrors().size());
                        // Continue processing even if there are errors, let subsequent
                        // steps handle them
                    }

                }
                catch (Exception e) {
                    log.error("Error in workflow step: {}", stepName, e);
                    context.addError(
                            new ProcessingError("PROCESSING_ERROR", "Error in " + stepName + ": " + e.getMessage()));
                }
            }

            // Determine final result
            ProcessingResult result;
            if (context.hasErrors()) {
                log.warn("Document processing workflow completed with {} errors for case: {}",
                        context.getErrors().size(), context.getCaseId());
                result = ProcessingResult.failure(context);
            }
            else {
                log.debug("Document processing workflow completed successfully for case: {}", context.getCaseId());
                result = ProcessingResult.success(context);
            }

            return result;

        }
        catch (Exception e) {
            log.error("Fatal error in document processing workflow", e);
            context.addError(new ProcessingError("WORKFLOW_FATAL_ERROR", "Fatal workflow error: " + e.getMessage()));
            return ProcessingResult.failure(context);
        }
    }

    private List<ProcessingNode> getProcessingPipeline() {
        return Arrays.asList(preprocessingNode, schemaMatchingNode, typedOcrProcessingNode, validationNode,
                profileConsolidationNode, postConsolidationCleanupNode);

    }

}
