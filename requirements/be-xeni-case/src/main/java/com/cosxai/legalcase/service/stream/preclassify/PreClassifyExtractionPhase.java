package com.cosxai.legalcase.service.stream.preclassify;

import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.client.storage.dto.PageInfo;
import com.cosxai.legalcase.config.PreClassifyConfig;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.dto.CaseActivityDto;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.service.DocumentPageService;
import com.cosxai.legalcase.service.PageExtractionService;
import com.cosxai.legalcase.service.ProcessingStatusStreamer;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import com.cosxai.core.common.concurrent.ExecutionResult;
import com.cosxai.core.common.concurrent.ParallelExecutor;
import com.cosxai.core.common.concurrent.ParallelTask;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class PreClassifyExtractionPhase {

    private final ParallelExecutor parallelExecutor;

    private final PreClassifyConfig config;

    private final PageExtractionService pageExtractionService;

    private final DocumentPageService documentPageService;

    private final ProcessingStatusStreamer processingStatusStreamer;

    private final ConversationStreamSupport support;

    public Map<String, List<DocumentPage>> extractPages(PreClassifyWorkflowContext ctx, List<CaseDocument> documents,
            Map<String, CloudFileResponse> cloudFilesByStorageId, DocumentGroup initialGroup) {

        List<ParallelTask<ExtractResult>> tasks = documents.stream().map(doc -> ParallelTask.of(doc.getId(), () -> {
            CloudFileResponse cloudFile = cloudFilesByStorageId.get(doc.getStorageId());
            List<PageInfo> preExtractedPages = (cloudFile != null) ? cloudFile.getPages() : null;

            if (preExtractedPages != null && !preExtractedPages.isEmpty()) {
                log.debug("Using {} pre-extracted pages for document: {} (storageId: {})", preExtractedPages.size(),
                        doc.getId(), doc.getStorageId());

                String caseId = doc.getLegalCase().getId();
                List<DocumentPage> pages = createPagesFromPreExtractedBatch(doc, preExtractedPages, initialGroup,
                        caseId);
                return new ExtractResult(doc.getId(), pages);
            }

            throw new IllegalStateException("Document " + doc.getId() + " (storageId: " + doc.getStorageId()
                    + ") has no pre-extracted pages. Please re-upload with extractPages=true.");
        })).toList();

        ExecutionResult<ExtractResult> result = parallelExecutor.executeParallel(tasks,
                config.getParallelism().getExtraction(), "EXTRACTION",
                (done, total) -> support.emitProgress(ctx.getSink(), "pageExtractionProgress", done, total));

        if (result.hasFailures()) {
            ctx.recordFailures(PreClassifyPhase.EXTRACTION, result.failures());
        }

        log.info("Phase EXTRACTION: {}/{} documents processed, {} failed", result.successCount(), result.totalTasks(),
                result.failureCount());

        return result.successes().stream().collect(Collectors.toMap(ExtractResult::documentId, ExtractResult::pages));
    }

    private List<DocumentPage> createPagesFromPreExtractedBatch(CaseDocument document, List<PageInfo> pageInfoList,
            DocumentGroup initialGroup, String caseId) {
        int totalPages = pageInfoList.size();

        Set<Integer> existingPageIndices = documentPageService.getPagesByDocument(document.getId())
            .stream()
            .map(DocumentPage::getPageIndex)
            .collect(Collectors.toSet());

        if (!existingPageIndices.isEmpty()) {
            log.warn("Document {} already has {} pages, will skip creating duplicates", document.getId(),
                    existingPageIndices.size());
        }

        List<DocumentPage> pages = pageInfoList.stream()
            .filter(pageInfo -> !existingPageIndices.contains(pageInfo.getPageIndex()))
            .map(pageInfo -> {
                DocumentPage.SourceType sourceType = mapSourceType(pageInfo.getSourceType());
                return DocumentPage.builder()
                    .sourceDocument(document)
                    .pageIndex(pageInfo.getPageIndex())
                    .storageId(pageInfo.getStorageId())
                    .thumbnailStorageId(pageInfo.getThumbnailId())
                    .sourceType(sourceType)
                    .totalPagesInSource(totalPages)
                    .assignedGroup(initialGroup)
                    .temporalUrl(pageInfo.getTemporalUrl())
                    .sourceOriginalName(pageInfo.getSourceOriginalName())
                    .sourceRelativePath(pageInfo.getSourceRelativePath())
                    .build();
            })
            .toList();

        if (pages.isEmpty()) {
            log.info("All {} pages already exist for document {}, returning existing pages", totalPages,
                    document.getId());
            return documentPageService.getPagesByDocument(document.getId())
                .stream()
                .sorted(Comparator.comparingInt(DocumentPage::getPageIndex))
                .toList();
        }

        List<DocumentPage> savedPages = pageExtractionService.saveDocumentPages(pages);

        // Create initial PageGroupMapping records so pages are visible in the API
        // immediately
        documentPageService.createInitialMappings(savedPages, initialGroup, PageMoveStatus.CLASSIFYING);
        documentPageService.updateGroupTotalPages(initialGroup.getId());

        log.debug(
                "Batch saved {} DocumentPage entities and initialized CLASSIFYING mappings in group {} for document: {}",
                savedPages.size(), initialGroup.getId(), document.getId());

        List<CaseActivityDto.PageClassificationInfo> pageInfos = savedPages.stream()
            .map(p -> CaseActivityDto.PageClassificationInfo.builder()
                .pageId(p.getId())
                .sourceFileName(document.getTitle())
                .pageIndex(p.getPageIndex())
                .thumbnailStorageId(p.getThumbnailStorageId())
                .groupId(initialGroup.getId())
                .groupName(initialGroup.getGroupName())
                .moveStatus(PageMoveStatus.CLASSIFYING.name())
                .build())
            .toList();
        processingStatusStreamer.broadcastPageClassificationStarted(caseId, pageInfos);

        if (!existingPageIndices.isEmpty()) {
            log.info("Returning {} total pages for document {} ({} existing + {} new)", totalPages, document.getId(),
                    existingPageIndices.size(), savedPages.size());
            return documentPageService.getPagesByDocument(document.getId())
                .stream()
                .sorted(Comparator.comparingInt(DocumentPage::getPageIndex))
                .toList();
        }

        return savedPages.stream().sorted(Comparator.comparingInt(DocumentPage::getPageIndex)).toList();
    }

    private DocumentPage.SourceType mapSourceType(PageInfo.SourceType sourceType) {
        if (sourceType == null) {
            return DocumentPage.SourceType.PDF_PAGE;
        }
        return switch (sourceType) {
            case PDF_PAGE -> DocumentPage.SourceType.PDF_PAGE;
            case WORD_PAGE -> DocumentPage.SourceType.WORD_PAGE;
            case EXCEL_SHEET -> DocumentPage.SourceType.EXCEL_SHEET;
            case CSV_PAGE -> DocumentPage.SourceType.CSV_PAGE;
            case EML_PAGE -> DocumentPage.SourceType.EML_PAGE;
            case STANDALONE_IMAGE -> DocumentPage.SourceType.STANDALONE_IMAGE;
        };
    }

    record ExtractResult(String documentId, List<DocumentPage> pages) {
    }

}
