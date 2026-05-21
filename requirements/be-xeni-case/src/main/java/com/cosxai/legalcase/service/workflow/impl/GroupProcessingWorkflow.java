package com.cosxai.legalcase.service.workflow.impl;

import com.cosxai.legalcase.domain.DocumentContext;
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
 * Group-based document processing workflow for processing DocumentGroups.
 *
 * This workflow is optimized for group-based processing after page-level classification:
 * - Uses GroupPreloadNode instead of PreprocessingNode (loads pre-extracted page images)
 * - Pre-sets document type to trigger SchemaMatchingNode's schema-match-only mode - Skips
 * document type classification (already done during pre-classification)
 *
 * PROCESSING ORDER: 1. GroupPreloadNode (order: 1) - Load page images from storage, set
 * document type 2. SchemaMatchingNode (order: 2) - Schema matching only (document type
 * already set) 3. TypedOcrProcessingNode (order: 3) - OCR extraction with matched schemas
 * 4. ValidationNode (order: 4) - Validate extracted data 5. ProfileConsolidationNode
 * (order: 5) - Consolidate data into profile 6. PostConsolidationCleanupNode (order: 6) -
 * Cleanup after consolidation
 *
 * KEY DIFFERENCE FROM DocumentProcessingWorkflow: - GroupPreloadNode loads existing page
 * images (no file upload/conversion) - Document type is pre-set, triggering
 * schema-match-only mode in SchemaMatchingNode - Pages are processed in user-confirmed
 * groupOrderIndex order
 */
@Slf4j
@Service("groupProcessingWorkflow")
@RequiredArgsConstructor
public class GroupProcessingWorkflow implements DocumentWorkflow {

    // Group-specific preprocessing node
    private final GroupPreloadNode groupPreloadNode;

    // Shared nodes with DocumentProcessingWorkflow
    private final SchemaMatchingNode schemaMatchingNode;

    private final TypedOcrProcessingNode typedOcrProcessingNode;

    private final ValidationNode validationNode;

    private final ProfileConsolidationNode profileConsolidationNode;

    private final PostConsolidationCleanupNode postConsolidationCleanupNode;

    @Override
    public ProcessingResult process(DocumentContext context) {
        log.debug("Starting group processing workflow for case: {}, group: {}", context.getCaseId(),
                context.getGroupId());

        try {
            // Define processing pipeline
            List<ProcessingNode> processingPipeline = getProcessingPipeline();

            // Sort by processing order
            List<ProcessingNode> orderedSteps = processingPipeline.stream()
                .sorted(Comparator.comparingInt(ProcessingNode::getOrder))
                .toList();

            log.info("Processing {} steps in group workflow: {}", orderedSteps.size(),
                    orderedSteps.stream().map(n -> n.getClass().getSimpleName()).toList());

            // Process steps sequentially with dynamic filtering
            for (ProcessingNode step : orderedSteps) {
                String stepName = step.getClass().getSimpleName();

                // Check if this step can handle the current state
                if (!step.canHandle(context)) {
                    log.debug("Step {} cannot handle current context state, skipping", stepName);
                    continue;
                }

                try {
                    log.info("Executing group workflow step: {} (order: {})", stepName, step.getOrder());

                    long startTime = System.currentTimeMillis();
                    step.process(context);
                    long duration = System.currentTimeMillis() - startTime;

                    log.info("Completed step: {} in {}ms", stepName, duration);

                    // Check if step added any errors
                    if (context.hasErrors()) {
                        log.warn("Step {} added {} errors to context", stepName, context.getErrors().size());
                        // Continue processing even if there are errors
                    }

                }
                catch (Exception e) {
                    log.error("Error in group workflow step: {}", stepName, e);
                    context.addError(
                            new ProcessingError("PROCESSING_ERROR", "Error in " + stepName + ": " + e.getMessage()));
                }
            }

            // Determine final result
            ProcessingResult result;
            if (context.hasErrors()) {
                log.warn("Group processing workflow completed with {} errors for case: {}, group: {}",
                        context.getErrors().size(), context.getCaseId(), context.getGroupId());
                result = ProcessingResult.failure(context);
            }
            else {
                log.debug("Group processing workflow completed successfully for case: {}, group: {}",
                        context.getCaseId(), context.getGroupId());
                result = ProcessingResult.success(context);
            }

            return result;

        }
        catch (Exception e) {
            log.error("Fatal error in group processing workflow", e);
            context.addError(new ProcessingError("WORKFLOW_FATAL_ERROR", "Fatal workflow error: " + e.getMessage()));
            return ProcessingResult.failure(context);
        }
    }

    /**
     * Get the processing pipeline for group-based processing.
     *
     * Key differences from DocumentProcessingWorkflow: - Uses GroupPreloadNode instead of
     * PreprocessingNode - SchemaMatchingNode runs in schema-match-only mode (document
     * type pre-set)
     */
    private List<ProcessingNode> getProcessingPipeline() {
        return Arrays.asList(groupPreloadNode, // Order 1: Load pre-extracted page images
                schemaMatchingNode, // Order 2: Schema matching only (document type
                                    // already set)
                typedOcrProcessingNode, // Order 3: OCR extraction with schemas
                validationNode, // Order 4: Validation
                profileConsolidationNode, // Order 5: Profile consolidation
                postConsolidationCleanupNode // Order 6: Cleanup
        );
    }

}
