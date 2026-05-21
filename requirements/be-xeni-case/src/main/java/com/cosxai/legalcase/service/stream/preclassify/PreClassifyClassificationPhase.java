package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.config.PreClassifyConfig;
import com.cosxai.legalcase.dto.CaseActivityDto;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.dto.preclassify.PageClassificationResult;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.service.PageLevelClassificationService;
import com.cosxai.legalcase.service.ProcessingStatusStreamer;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import com.cosxai.core.common.concurrent.ExecutionResult;
import com.cosxai.core.common.concurrent.ParallelExecutor;
import com.cosxai.core.common.concurrent.ParallelTask;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.cosxai.legalcase.service.stream.ConversationConstants.EVENT_CLASSIFICATION_PROGRESS;

@Component
@RequiredArgsConstructor
@Slf4j
public class PreClassifyClassificationPhase {

    private final ParallelExecutor parallelExecutor;

    private final PreClassifyConfig config;

    private final PageLevelClassificationService classificationService;

    private final ProcessingStatusStreamer processingStatusStreamer;

    private final ConversationStreamSupport support;

    @Qualifier("virtualExecutor")
    private final Executor asyncExecutor;

    public void classifyPages(PreClassifyWorkflowContext ctx, List<DocumentPage> allPages, VisaType visaType) {
        if (allPages == null || allPages.isEmpty()) {
            return;
        }

        List<DocumentPage> sortedPages = allPages.stream()
            .sorted(Comparator.comparing((DocumentPage page) -> page.getSourceDocument().getCreatedAt())
                .thenComparing(DocumentPage::getPageIndex))
            .toList();

        int batchSize = config.getClassification().getBatchSize();
        List<List<DocumentPage>> batches = PreClassifyBatchPartitioner.partition(sortedPages, batchSize);

        log.info("Phase CLASSIFICATION: {} pages in {} batches", sortedPages.size(), batches.size());

        AtomicInteger completedBatches = new AtomicInteger(0);
        AtomicInteger totalClassifiedPages = new AtomicInteger(0);
        int totalBatches = batches.size();
        int totalPages = sortedPages.size();

        List<ParallelTask<List<PageClassificationResult>>> tasks = IntStream.range(0, batches.size())
            .mapToObj(i -> ParallelTask.of("batch-" + i, () -> {
                List<PageClassificationResult> results = classificationService.classifyPageBatch(batches.get(i),
                        visaType);

                if (config.getClassification().isAsyncPersistence() && !results.isEmpty()) {
                    CompletableFuture<Void> persistFuture = classificationService.persistResultsAsync(results,
                            asyncExecutor);
                    ctx.addPendingPersistence(persistFuture);
                }

                updateInMemoryPages(batches.get(i), results);

                int done = completedBatches.incrementAndGet();
                int classifiedCount = totalClassifiedPages.addAndGet(results.size());
                support.emitProgress(ctx.getSink(), EVENT_CLASSIFICATION_PROGRESS, done, totalBatches);

                List<CaseActivityDto.PageClassificationInfo> classifiedInfos = results.stream()
                    .map(r -> CaseActivityDto.PageClassificationInfo.builder()
                        .pageId(r.getPageId())
                        .detectedDocumentType(r.getDocumentType() != null ? r.getDocumentType().name() : null)
                        .confidence(r.getConfidence())
                        .briefSummary(r.getBriefSummary())
                        .build())
                    .toList();
                processingStatusStreamer.broadcastPageClassificationProgress(ctx.getCaseId(), classifiedCount,
                        totalPages, classifiedInfos);

                return results;
            }))
            .toList();

        ExecutionResult<List<PageClassificationResult>> result = parallelExecutor.executeParallel(tasks,
                config.getParallelism().getClassification(), "CLASSIFICATION", null);

        if (!config.getClassification().isAsyncPersistence()) {
            List<PageClassificationResult> allResults = result.successes().stream().flatMap(List::stream).toList();
            if (!allResults.isEmpty()) {
                classificationService.persistResults(allResults);
            }
        }

        if (result.hasFailures()) {
            ctx.recordFailures(PreClassifyPhase.CLASSIFICATION, result.failures());
        }

        log.info("Phase CLASSIFICATION: {}/{} batches succeeded", result.successCount(), result.totalTasks());
    }

    public void waitForPendingPersistence(PreClassifyWorkflowContext ctx) {
        if (ctx.getPendingPersistence().isEmpty()) {
            return;
        }

        log.info("Waiting for {} async persistence operations to complete", ctx.getPendingPersistence().size());

        try {
            CompletableFuture<Void> allPersistence = CompletableFuture
                .allOf(ctx.getPendingPersistence().toArray(new CompletableFuture[0]));

            allPersistence.get(config.getTimeout().getSingleTaskSeconds() * 2L, TimeUnit.SECONDS);
            log.info("All async persistence operations completed");

        }
        catch (TimeoutException e) {
            log.warn("Async persistence timeout - some results may not be persisted yet");
        }
        catch (Exception e) {
            log.error("Error waiting for async persistence: {}", e.getMessage());
        }
    }

    static void updateInMemoryPages(List<DocumentPage> pages, List<PageClassificationResult> results) {
        Map<String, PageClassificationResult> resultsByPageId = results.stream()
            .collect(Collectors.toMap(PageClassificationResult::getPageId, r -> r, (a, b) -> a));

        for (DocumentPage page : pages) {
            PageClassificationResult classResult = resultsByPageId.get(page.getId());
            if (classResult != null) {
                page.setDetectedDocumentType(classResult.getDocumentType());
                page.setClassificationConfidence(classResult.getConfidence());
                page.setClassificationReasoning(classResult.getReasoning());
                page.setIsDocumentBoundary(classResult.isDocumentBoundary());
                page.setDetectedDate(classResult.getDetectedDate());
                page.setBriefSummary(classResult.getBriefSummary());
                page.setPersonIdentity(classResult.getPersonIdentity());
            }
        }
    }

}
