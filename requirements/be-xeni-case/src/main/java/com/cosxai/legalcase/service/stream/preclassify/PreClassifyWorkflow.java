package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.config.PreClassifyConfig;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import com.cosxai.core.common.concurrent.ExecutionResult;
import com.cosxai.core.common.concurrent.ParallelExecutor;
import com.cosxai.core.common.concurrent.ParallelTask;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.FluxSink;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CLASSIFICATION_ERROR;

@Component
@RequiredArgsConstructor
@Slf4j
public class PreClassifyWorkflow {

    private final ParallelExecutor parallelExecutor;

    private final PreClassifyConfig config;

    private final PreClassifyInitPhase initPhase;

    private final PreClassifyChunkProcessor chunkProcessor;

    private final PreClassifyClassificationPhase classificationPhase;

    private final PreClassifyGroupingPhase groupingPhase;

    private final PreClassifyFinalizePhase finalizePhase;

    private final PreClassifyConversationService conversationService;

    private final ConversationStreamSupport support;

    private final PreClassifyTaskTracker taskTracker;

    private final DocumentGroupService documentGroupService;

    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        log.info("Starting pre-classification for case: {}, storageIds: {}", caseId,
                request != null ? request.getStorageIds() : null);

        String targetGroupId = request != null ? request.getTargetGroupId() : null;

        // Register case task start BEFORE async dispatch to prevent race condition.
        // Group task registration is handled in runWorkflow after determining
        // effectiveGroupId.
        taskTracker.registerCaseTaskStart(caseId);

        try {
            support.runAsync(() -> runWorkflow(sink, caseId, request, targetGroupId));
        }
        catch (Exception e) {
            // Executor rejected or unexpected error - rollback case registration
            log.error("Failed to dispatch workflow for case {}: {}", caseId, e.getMessage(), e);
            taskTracker.registerCaseTaskEnd(caseId);
            throw e;
        }
    }

    private void runWorkflow(FluxSink<String> sink, String caseId, StreamConversationRequest request,
            String targetGroupId) {
        PreClassifyWorkflowContext ctx = new PreClassifyWorkflowContext(sink, caseId, request);
        String effectiveGroupId = null;
        boolean isUnclassified = false;

        try {
            List<String> storageIds = request != null ? request.getStorageIds() : null;
            if (storageIds == null || storageIds.isEmpty()) {
                fail(ctx, "No storage IDs provided");
                return;
            }

            // Phase 1: Initialize workflow configuration
            ctx.enterPhase(PreClassifyPhase.INIT);
            PreClassifyInitPhase.InitSnapshot initSnapshot = initPhase.initializeWorkflow(caseId, targetGroupId);
            ctx.setVisaType(initSnapshot.visaType());
            ctx.setTargetGroup(initSnapshot.targetGroup());
            ctx.setInitialGroup(initSnapshot.initialGroup());

            // Register group task AFTER initialGroup is determined to avoid duplicate
            // queries
            DocumentGroup initialGroup = initSnapshot.initialGroup();
            effectiveGroupId = initialGroup.getId();
            isUnclassified = documentGroupService.isUnclassifiedGroup(initialGroup);
            taskTracker.registerGroupTaskStart(effectiveGroupId);

            // Phase 2: Create all documents BEFORE LLM calls
            // This enables emitting "processing" status before classification starts
            PreClassifyInitPhase.InitResult initResult = initPhase.initializeDocuments(caseId, storageIds,
                    initSnapshot.targetGroup());
            List<CaseDocument> allDocuments = initResult.documents();
            Map<String, CloudFileResponse> cloudFilesByStorageId = initResult.cloudFilesByStorageId();

            if (allDocuments.isEmpty()) {
                fail(ctx, "Failed to create documents from storage IDs");
                return;
            }

            // Index documents early for context access
            ctx.addDocuments(allDocuments);
            ctx.indexDocuments(allDocuments);

            // Phase 3: Emit "classifying" status BEFORE LLM calls
            // This ensures user sees the processing state during classification
            conversationService.emitInitialMessages(ctx, allDocuments);

            // Phase 4: Process chunks (extraction + classification with LLM)
            int chunkSize = config.getChunking().isEnabled() ? config.getChunking().getChunkSize()
                    : allDocuments.size();
            int parallelChunks = config.getChunking().isEnabled() ? config.getChunking().getParallelChunks() : 1;
            chunkSize = Math.max(chunkSize, 1);

            List<List<CaseDocument>> documentChunks = partitionDocuments(allDocuments, chunkSize);

            log.info("Processing {} documents in {} chunks (parallel={})", allDocuments.size(), documentChunks.size(),
                    parallelChunks);

            List<ParallelTask<PreClassifyChunkProcessor.ChunkResult>> chunkTasks = IntStream
                .range(0, documentChunks.size())
                .mapToObj(i -> ParallelTask.of("chunk-" + i, () -> {
                    List<CaseDocument> chunkDocs = documentChunks.get(i);
                    log.info("Processing chunk {}/{}: {} documents", i + 1, documentChunks.size(), chunkDocs.size());
                    // Filter cloudFiles for this chunk's documents
                    Map<String, CloudFileResponse> chunkCloudFiles = chunkDocs.stream()
                        .filter(doc -> cloudFilesByStorageId.containsKey(doc.getStorageId()))
                        .collect(Collectors.toMap(CaseDocument::getStorageId,
                                doc -> cloudFilesByStorageId.get(doc.getStorageId())));
                    return chunkProcessor.processDocumentChunk(ctx, chunkDocs, chunkCloudFiles);
                }))
                .toList();

            ExecutionResult<PreClassifyChunkProcessor.ChunkResult> result = parallelExecutor.executeParallel(chunkTasks,
                    parallelChunks, "CHUNK_PROCESSING",
                    (done, total) -> support.emitProgress(ctx.getSink(), "chunkProgress", done, total));

            result.successes().forEach(chunkResult -> {
                ctx.addPages(chunkResult.pages());
            });

            if (result.hasFailures()) {
                ctx.recordFailures(PreClassifyPhase.EXTRACTION, result.failures());
                if (!config.getTimeout().isAllowPartialSuccess()) {
                    throw new RuntimeException("Chunk processing failed: " + result.failures()
                        .stream()
                        .map(f -> f.taskId() + ": " + f.errorMessage())
                        .collect(Collectors.joining(", ")));
                }
            }

            log.info("Chunk processing complete: {}/{} chunks succeeded, {} documents, {} pages", result.successCount(),
                    result.totalTasks(), ctx.documentList().size(), ctx.pageList().size());

            List<DocumentPage> pageList = ctx.pageList();
            Map<String, CaseDocument> documentMap = ctx.documentMapSnapshot();

            classificationPhase.waitForPendingPersistence(ctx);

            ctx.enterPhase(PreClassifyPhase.GROUPING);
            List<DocumentGroup> groups = groupingPhase.groupPages(ctx, pageList, ctx.getInitialGroup(),
                    ctx.getTargetGroup());

            // Stamp groups with source (EMAIL, UPLOAD, etc.) when provided
            // Must explicitly save because groups are detached after grouping phase
            if (stampGroupSource(groups, request)) {
                documentGroupService.saveAll(groups);
            }

            ctx.enterPhase(PreClassifyPhase.FINALIZE);
            finalizePhase.finalizeWorkflow(ctx, groups, pageList, documentMap);

            logWorkflowSummary(ctx, caseId, groups);
            ctx.getSink().complete();
        }
        catch (Exception e) {
            log.error("Pre-classification failed for case {}: {}", caseId, e.getMessage(), e);
            fail(ctx, e.getMessage());
        }
        finally {
            // Always register task end to maintain accurate counts
            // Pass isUnclassified to avoid redundant DB query (context already has this
            // info)
            taskTracker.registerGroupTaskEnd(effectiveGroupId, isUnclassified);
            taskTracker.registerCaseTaskEnd(caseId);
        }
    }

    /**
     * Partition documents into chunks of specified size.
     */
    private List<List<CaseDocument>> partitionDocuments(List<CaseDocument> documents, int chunkSize) {
        List<List<CaseDocument>> chunks = new ArrayList<>();
        for (int i = 0; i < documents.size(); i += chunkSize) {
            int end = Math.min(i + chunkSize, documents.size());
            chunks.add(documents.subList(i, end));
        }
        return chunks;
    }

    private void fail(PreClassifyWorkflowContext ctx, String message) {
        log.error("Workflow failed at phase {}: {}",
                ctx.getCurrentPhase() != null ? ctx.getCurrentPhase().getDisplayName() : "UNKNOWN", message);
        support.emitError(ctx.getSink(), EVENT_CLASSIFICATION_ERROR, message);
        ctx.getSink().complete();
    }

    /**
     * Set the source on all groups based on the originating service. Maps service
     * identifiers to user-friendly labels (e.g. "be-core-messaging" → "EMAIL").
     */
    private boolean stampGroupSource(List<DocumentGroup> groups, StreamConversationRequest request) {
        if (groups == null || groups.isEmpty() || request == null || request.getSourceService() == null) {
            return false;
        }
        String source = mapSourceService(request.getSourceService());
        if (source == null) {
            return false;
        }
        boolean modified = false;
        for (DocumentGroup group : groups) {
            if (group.getSource() == null) {
                group.setSource(source);
                modified = true;
            }
        }
        return modified;
    }

    /**
     * Map internal service identifiers to user-friendly source labels. Returns null for
     * unknown services to prevent arbitrary values leaking into the database.
     */
    private String mapSourceService(String sourceService) {
        return switch (sourceService) {
            case "be-core-messaging" -> "EMAIL";
            case "be-core-storage" -> "UPLOAD";
            default -> {
                log.warn("Unknown sourceService '{}', skipping source stamping", sourceService);
                yield null;
            }
        };
    }

    private void logWorkflowSummary(PreClassifyWorkflowContext ctx, String caseId, List<DocumentGroup> groups) {
        StringBuilder summary = new StringBuilder();
        summary.append(
                String.format("Pre-classification completed for case %s: %d groups created", caseId, groups.size()));

        if (!ctx.getPhaseFailures().isEmpty()) {
            summary.append("\n  Failures by phase:");
            ctx.getPhaseFailures()
                .forEach((phase, failures) -> summary
                    .append(String.format("\n    - %s: %d failures", phase.getDisplayName(), failures.size())));
        }

        log.info(summary.toString());
    }

}
