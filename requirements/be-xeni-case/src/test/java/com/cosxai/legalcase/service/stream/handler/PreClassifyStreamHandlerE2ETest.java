package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.client.storage.dto.DocumentDetailsRequest;
import com.cosxai.legalcase.client.storage.dto.PageInfo;
import com.cosxai.legalcase.config.PreClassifyConfig;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.dto.preclassify.PageClassificationResult;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.DocumentPageService;
import com.cosxai.legalcase.service.PageExtractionService;
import com.cosxai.legalcase.service.PageGroupingService;
import com.cosxai.legalcase.service.PageLevelClassificationService;
import com.cosxai.legalcase.service.PageOrderingService;
import com.cosxai.legalcase.service.ProcessingStatusStreamer;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyChunkProcessor;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyClassificationPhase;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyConversationService;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyExtractionPhase;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyFinalizePhase;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyGroupingPhase;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyInitPhase;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyWorkflow;
import com.cosxai.legalcase.service.stream.preclassify.PreClassifyTaskTracker;
import com.cosxai.legalcase.lock.DistributedLockService;
import com.cosxai.core.common.concurrent.ExecutionResult;
import com.cosxai.core.common.concurrent.ParallelExecutor;
import com.cosxai.core.common.concurrent.ParallelTask;
import com.cosxai.core.common.concurrent.TaskFailure;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.ResponseEntity;
import reactor.core.publisher.FluxSink;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PreClassifyStreamHandlerE2ETest {

    @Mock
    private ParallelExecutor parallelExecutor;

    @Mock
    private PreClassifyConfig config;

    @Mock
    private PageExtractionService pageExtractionService;

    @Mock
    private PageLevelClassificationService classificationService;

    @Mock
    private PageGroupingService pageGroupingService;

    @Mock
    private DocumentGroupService documentGroupService;

    @Mock
    private DocumentPageService documentPageService;

    @Mock
    private PageOrderingService pageOrderingService;

    @Mock
    private DocumentPageRepository documentPageRepository;

    @Mock
    private PageGroupMappingRepository pageGroupMappingRepository;

    @Mock
    private CaseDocumentRepository caseDocumentRepository;

    @Mock
    private LegalCaseRepository legalCaseRepository;

    @Mock
    private StorageClient storageClient;

    @Mock
    private CaseMessageFactory caseMessageFactory;

    @Mock
    private ConversationStreamSupport support;

    @Mock
    private ProcessingStatusStreamer processingStatusStreamer;

    @Mock
    private PreClassifyTaskTracker taskTracker;

    @Mock
    private DistributedLockService distributedLockService;

    @Mock
    private FluxSink<String> sink;

    private PreClassifyStreamHandler handler;

    private static final String CASE_ID = "case-e2e-123";

    private static final String WORKSPACE_ID = "workspace-123";

    @BeforeEach
    void setUp() {
        setupDefaultConfig();
        setupDefaultMocks();

        PreClassifyInitPhase initPhase = new PreClassifyInitPhase(caseDocumentRepository, legalCaseRepository,
                storageClient, documentGroupService);
        PreClassifyExtractionPhase extractionPhase = new PreClassifyExtractionPhase(parallelExecutor, config,
                pageExtractionService, documentPageService, processingStatusStreamer, support);
        PreClassifyClassificationPhase classificationPhase = new PreClassifyClassificationPhase(parallelExecutor,
                config, classificationService, processingStatusStreamer, support, Runnable::run);
        PreClassifyGroupingPhase groupingPhase = new PreClassifyGroupingPhase(pageGroupingService, documentGroupService,
                documentPageService, pageOrderingService, documentPageRepository, pageGroupMappingRepository,
                processingStatusStreamer, distributedLockService);
        PreClassifyConversationService preClassifyConversationService = new PreClassifyConversationService(
                caseMessageFactory, support);
        PreClassifyFinalizePhase finalizePhase = new PreClassifyFinalizePhase(documentGroupService,
                preClassifyConversationService, support);
        PreClassifyChunkProcessor chunkProcessor = new PreClassifyChunkProcessor(initPhase, extractionPhase,
                classificationPhase);
        PreClassifyWorkflow workflow = new PreClassifyWorkflow(parallelExecutor, config, initPhase, chunkProcessor,
                classificationPhase, groupingPhase, finalizePhase, preClassifyConversationService, support, taskTracker,
                documentGroupService);

        handler = new PreClassifyStreamHandler(workflow);
    }

    private void setupDefaultConfig() {
        PreClassifyConfig.Parallelism parallelism = new PreClassifyConfig.Parallelism();
        parallelism.setExtraction(5);
        parallelism.setClassification(3);
        parallelism.setPersistence(5);

        PreClassifyConfig.Classification classification = new PreClassifyConfig.Classification();
        classification.setBatchSize(10);
        classification.setAsyncPersistence(false);

        PreClassifyConfig.Chunking chunking = new PreClassifyConfig.Chunking();
        chunking.setEnabled(true);
        chunking.setChunkSize(5);
        chunking.setParallelChunks(3);

        PreClassifyConfig.Timeout timeout = new PreClassifyConfig.Timeout();
        timeout.setTotalWorkflowSeconds(300);
        timeout.setSingleTaskSeconds(60);
        timeout.setAllowPartialSuccess(true);

        when(config.getParallelism()).thenReturn(parallelism);
        when(config.getClassification()).thenReturn(classification);
        when(config.getChunking()).thenReturn(chunking);
        when(config.getTimeout()).thenReturn(timeout);
    }

    private void setupDefaultMocks() {
        doAnswer(invocation -> {
            Runnable runnable = invocation.getArgument(0);
            runnable.run();
            return null;
        }).when(support).runAsync(any());

        // Default mock for findOrCreateUnclassifiedGroup - required by
        // PreClassifyWorkflow.resolveEffectiveGroupId
        DocumentGroup defaultUnclassifiedGroup = new DocumentGroup();
        defaultUnclassifiedGroup.setId("default-unclassified-group");
        defaultUnclassifiedGroup.setIsUnclassified(true);
        when(documentGroupService.findOrCreateUnclassifiedGroup(CASE_ID)).thenReturn(defaultUnclassifiedGroup);

        when(parallelExecutor.executeParallel(anyList(), anyInt(), anyString(), any())).thenAnswer(invocation -> {
            List<ParallelTask<?>> tasks = invocation.getArgument(0);
            BiConsumer<Integer, Integer> progressCallback = invocation.getArgument(3);

            List<Object> successes = new ArrayList<>();
            List<TaskFailure> failures = new ArrayList<>();

            for (int i = 0; i < tasks.size(); i++) {
                try {
                    Object result = tasks.get(i).execute();
                    successes.add(result);
                }
                catch (Exception e) {
                    failures.add(TaskFailure.of(tasks.get(i).taskId(), e));
                }
                if (progressCallback != null) {
                    progressCallback.accept(i + 1, tasks.size());
                }
            }

            return new ExecutionResult<>(successes, failures, tasks.size());
        });
    }

    @Nested
    @DisplayName("Workflow Execution E2E")
    class WorkflowExecutionE2E {

        @Test
        @DisplayName("should complete workflow with 2 files successfully")
        void shouldCompleteWorkflowWithTwoFilesSuccessfully() {
            List<String> storageIds = List.of("storage-1", "storage-2");
            StreamConversationRequest request = new StreamConversationRequest();
            request.setStorageIds(storageIds);

            LegalCase legalCase = createLegalCase();
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));

            List<CloudFileResponse> cloudFiles = createCloudFileResponses(2, 3);
            when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class)))
                .thenReturn(ResponseEntity.ok(cloudFiles));

            List<CaseDocument> documents = createCaseDocuments(2, legalCase);
            when(caseDocumentRepository.saveAll(anyList())).thenReturn(documents);

            setupPageExtractionMock(documents);
            setupClassificationMock();
            setupGroupingMock(legalCase);
            setupConversationMocks();

            handler.handle(sink, CASE_ID, request);

            verify(documentGroupService, atLeast(1)).findOrCreateUnclassifiedGroup(CASE_ID);
            verify(storageClient).getDocumentDetails(any(DocumentDetailsRequest.class));
            verify(caseDocumentRepository).saveAll(anyList());
            verify(pageExtractionService, times(2)).saveDocumentPages(anyList());
            verify(classificationService).persistResults(anyList());
            verify(pageGroupingService).groupClassifiedPages(eq(CASE_ID), anyList());
            verify(sink).complete();
        }

        @Test
        @DisplayName("should handle empty storage IDs gracefully")
        void shouldHandleEmptyStorageIdsGracefully() {
            StreamConversationRequest request = new StreamConversationRequest();
            request.setStorageIds(List.of());

            handler.handle(sink, CASE_ID, request);

            verify(support).emitError(eq(sink), anyString(), contains("No storage IDs provided"));
            verify(sink).complete();
        }

        @Test
        @DisplayName("should handle null storage IDs gracefully")
        void shouldHandleNullStorageIdsGracefully() {
            StreamConversationRequest request = new StreamConversationRequest();
            request.setStorageIds(null);

            handler.handle(sink, CASE_ID, request);

            verify(support).emitError(eq(sink), anyString(), contains("No storage IDs provided"));
            verify(sink).complete();
        }

    }

    @Nested
    @DisplayName("Chunked Processing Flow E2E")
    class ChunkedProcessingFlowE2E {

        @Test
        @DisplayName("should process files in chunks when chunk size is exceeded")
        void shouldProcessFilesInChunksWhenChunkSizeExceeded() {
            List<String> storageIds = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                storageIds.add("storage-" + i);
            }

            StreamConversationRequest request = new StreamConversationRequest();
            request.setStorageIds(storageIds);

            LegalCase legalCase = createLegalCase();
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));

            List<CloudFileResponse> allCloudFiles = createCloudFileResponses(7, 2);
            when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class))).thenAnswer(inv -> {
                DocumentDetailsRequest detailsReq = inv.getArgument(0);
                List<String> ids = detailsReq.getDocumentIds();
                List<CloudFileResponse> filtered = allCloudFiles.stream()
                    .filter(cf -> ids.contains(cf.getId()))
                    .toList();
                return ResponseEntity.ok(filtered);
            });

            List<CaseDocument> allDocuments = createCaseDocuments(7, legalCase);
            when(caseDocumentRepository.saveAll(anyList())).thenAnswer(inv -> {
                List<CaseDocument> input = inv.getArgument(0);
                return allDocuments.subList(0, input.size());
            });

            setupPageExtractionMock(allDocuments);
            setupClassificationMock();
            setupGroupingMock(legalCase);
            setupConversationMocks();

            handler.handle(sink, CASE_ID, request);

            // Storage is called once in init phase with all storage IDs
            verify(storageClient).getDocumentDetails(any(DocumentDetailsRequest.class));
            verify(pageExtractionService, atLeast(2)).saveDocumentPages(anyList());
            verify(pageGroupingService).groupClassifiedPages(eq(CASE_ID), anyList());
            verify(sink).complete();
        }

        @Test
        @DisplayName("should emit chunk progress during chunked processing")
        void shouldEmitChunkProgressDuringChunkedProcessing() {
            List<String> storageIds = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                storageIds.add("storage-" + i);
            }

            StreamConversationRequest request = new StreamConversationRequest();
            request.setStorageIds(storageIds);

            LegalCase legalCase = createLegalCase();
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));

            List<CloudFileResponse> cloudFiles = createCloudFileResponses(6, 2);
            when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class))).thenAnswer(inv -> {
                DocumentDetailsRequest detailsReq = inv.getArgument(0);
                List<String> ids = detailsReq.getDocumentIds();
                List<CloudFileResponse> filtered = cloudFiles.stream().filter(cf -> ids.contains(cf.getId())).toList();
                return ResponseEntity.ok(filtered);
            });

            List<CaseDocument> documents = createCaseDocuments(6, legalCase);
            when(caseDocumentRepository.saveAll(anyList())).thenReturn(documents);

            setupPageExtractionMock(documents);
            setupClassificationMock();
            setupGroupingMock(legalCase);
            setupConversationMocks();

            handler.handle(sink, CASE_ID, request);

            verify(support, atLeast(1)).emitProgress(eq(sink), eq("chunkProgress"), anyInt(), anyInt());
        }

    }

    @Nested
    @DisplayName("Error Handling E2E")
    class ErrorHandlingE2E {

        @Test
        @DisplayName("should handle storage service failure gracefully")
        void shouldHandleStorageServiceFailureGracefully() {
            List<String> storageIds = List.of("storage-1");
            StreamConversationRequest request = new StreamConversationRequest();
            request.setStorageIds(storageIds);

            LegalCase legalCase = createLegalCase();
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));

            DocumentGroup unclassifiedGroup = new DocumentGroup();
            unclassifiedGroup.setId("unclassified-group");
            unclassifiedGroup.setLegalCase(legalCase);
            unclassifiedGroup.setIsUnclassified(true);
            when(documentGroupService.findOrCreateUnclassifiedGroup(CASE_ID)).thenReturn(unclassifiedGroup);

            when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class)))
                .thenReturn(ResponseEntity.internalServerError().build());

            setupConversationMocks();

            handler.handle(sink, CASE_ID, request);

            verify(sink).complete();
            // When storage returns error, no documents are created, workflow emits error
            verify(support).emitError(eq(sink), eq("classification_error"), contains("Failed to create documents"));
        }

        @Test
        @DisplayName("should continue processing other chunks on partial failure")
        void shouldContinueProcessingOtherChunksOnPartialFailure() {
            List<String> storageIds = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                storageIds.add("storage-" + i);
            }

            StreamConversationRequest request = new StreamConversationRequest();
            request.setStorageIds(storageIds);

            LegalCase legalCase = createLegalCase();
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));

            List<CloudFileResponse> cloudFiles = createCloudFileResponses(6, 2);
            AtomicInteger callCount = new AtomicInteger(0);
            when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class))).thenAnswer(inv -> {
                int call = callCount.incrementAndGet();
                if (call == 1) {
                    throw new RuntimeException("Simulated failure");
                }
                DocumentDetailsRequest detailsReq = inv.getArgument(0);
                List<String> ids = detailsReq.getDocumentIds();
                List<CloudFileResponse> filtered = cloudFiles.stream().filter(cf -> ids.contains(cf.getId())).toList();
                return ResponseEntity.ok(filtered);
            });

            List<CaseDocument> documents = createCaseDocuments(1, legalCase);
            when(caseDocumentRepository.saveAll(anyList())).thenReturn(documents);

            setupPageExtractionMock(documents);
            setupClassificationMock();
            setupGroupingMock(legalCase);
            setupConversationMocks();

            handler.handle(sink, CASE_ID, request);

            verify(sink).complete();
        }

    }

    @Nested
    @DisplayName("Target Group Processing E2E")
    class TargetGroupProcessingE2E {

        @Test
        @DisplayName("should assign pages to specified target group")
        void shouldAssignPagesToSpecifiedTargetGroup() throws Exception {
            String targetGroupId = "target-group-123";
            List<String> storageIds = List.of("storage-1");
            StreamConversationRequest request = new StreamConversationRequest();
            request.setStorageIds(storageIds);
            request.setTargetGroupId(targetGroupId);

            LegalCase legalCase = createLegalCase();
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));

            DocumentGroup targetGroup = new DocumentGroup();
            targetGroup.setId(targetGroupId);
            targetGroup.setLegalCase(legalCase);
            targetGroup.setStatus(DocumentGroup.GroupStatus.DRAFT);

            when(documentGroupService.findById(targetGroupId)).thenReturn(Optional.of(targetGroup));

            List<CloudFileResponse> cloudFiles = createCloudFileResponses(1, 3);
            when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class)))
                .thenReturn(ResponseEntity.ok(cloudFiles));

            List<CaseDocument> documents = createCaseDocuments(1, legalCase);
            when(caseDocumentRepository.saveAll(anyList())).thenReturn(documents);

            setupPageExtractionMock(documents);
            setupClassificationMock();
            setupConversationMocks();

            // Setup mocks for target group scenario
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(targetGroupId))
                .thenReturn(new ArrayList<>());
            // Mock distributedLockService to execute the supplier
            when(distributedLockService.executeWithLock(anyString(), anyLong(), anyLong(), any(), any()))
                .thenAnswer(inv -> {
                    java.util.function.Supplier<?> supplier = inv.getArgument(4);
                    return supplier.get();
                });

            handler.handle(sink, CASE_ID, request);

            verify(documentPageService).updateMoveStatusForPages(anyList(), eq(PageMoveStatus.PENDING_IN));
            verify(pageGroupingService, never()).groupClassifiedPages(anyString(), anyList());
            verify(sink).complete();
        }

        @Test
        @DisplayName("should set NONE status when target group is UNCLASSIFIED")
        void shouldSetNoneStatusWhenTargetGroupIsUnclassified() throws Exception {
            String targetGroupId = "target-group-unclassified";
            List<String> storageIds = List.of("storage-1");
            StreamConversationRequest request = new StreamConversationRequest();
            request.setStorageIds(storageIds);
            request.setTargetGroupId(targetGroupId);

            LegalCase legalCase = createLegalCase();
            when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));

            DocumentGroup targetGroup = new DocumentGroup();
            targetGroup.setId(targetGroupId);
            targetGroup.setLegalCase(legalCase);
            targetGroup.setStatus(DocumentGroup.GroupStatus.DRAFT);
            targetGroup.setIsUnclassified(true);

            when(documentGroupService.findById(targetGroupId)).thenReturn(Optional.of(targetGroup));
            when(documentGroupService.isUnclassifiedGroup(targetGroup)).thenReturn(true);

            List<CloudFileResponse> cloudFiles = createCloudFileResponses(1, 2);
            when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class)))
                .thenReturn(ResponseEntity.ok(cloudFiles));

            List<CaseDocument> documents = createCaseDocuments(1, legalCase);
            when(caseDocumentRepository.saveAll(anyList())).thenReturn(documents);

            setupPageExtractionMock(documents);
            setupClassificationMock();
            setupConversationMocks();

            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(targetGroupId))
                .thenReturn(new ArrayList<>());
            when(distributedLockService.executeWithLock(anyString(), anyLong(), anyLong(), any(), any()))
                .thenAnswer(inv -> {
                    java.util.function.Supplier<?> supplier = inv.getArgument(4);
                    return supplier.get();
                });

            handler.handle(sink, CASE_ID, request);

            verify(documentPageService).updateMoveStatusForPages(anyList(), eq(PageMoveStatus.NONE));
            verify(sink).complete();
        }

    }

    private LegalCase createLegalCase() {
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);
        legalCase.setWorkspaceId(WORKSPACE_ID);
        legalCase.setVisaType(VisaType.SKILLED_WORKER);
        return legalCase;
    }

    private List<CloudFileResponse> createCloudFileResponses(int fileCount, int pagesPerFile) {
        List<CloudFileResponse> responses = new ArrayList<>();
        for (int i = 0; i < fileCount; i++) {
            CloudFileResponse file = new CloudFileResponse();
            file.setId("storage-" + i);
            file.setOriginalName("document-" + i + ".pdf");
            file.setStoragePath("/path/to/document-" + i + ".pdf");
            file.setFileType("application/pdf");
            file.setFileSize(1024L * (i + 1));

            List<PageInfo> pages = new ArrayList<>();
            for (int p = 0; p < pagesPerFile; p++) {
                PageInfo pageInfo = new PageInfo();
                pageInfo.setPageIndex(p);
                pageInfo.setStorageId("page-storage-" + i + "-" + p);
                pageInfo.setThumbnailId("thumb-" + i + "-" + p);
                pageInfo.setSourceType(PageInfo.SourceType.PDF_PAGE);
                pages.add(pageInfo);
            }
            file.setPages(pages);
            responses.add(file);
        }
        return responses;
    }

    private List<CaseDocument> createCaseDocuments(int count, LegalCase legalCase) {
        List<CaseDocument> documents = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            CaseDocument doc = new CaseDocument();
            doc.setId("doc-" + i);
            doc.setLegalCase(legalCase);
            doc.setTitle("document-" + i + ".pdf");
            doc.setStorageId("storage-" + i);
            doc.setCreatedAt(LocalDateTime.now());
            documents.add(doc);
        }
        return documents;
    }

    private void setupPageExtractionMock(List<CaseDocument> documents) {
        when(pageExtractionService.saveDocumentPages(anyList())).thenAnswer(inv -> {
            List<DocumentPage> pages = inv.getArgument(0);
            for (int i = 0; i < pages.size(); i++) {
                if (pages.get(i).getId() == null) {
                    pages.get(i).setId("page-" + System.nanoTime() + "-" + i);
                }
            }
            return pages;
        });
    }

    private void setupClassificationMock() {
        when(classificationService.classifyPageBatch(anyList(), any())).thenAnswer(inv -> {
            List<DocumentPage> pages = inv.getArgument(0);
            List<PageClassificationResult> results = new ArrayList<>();
            for (DocumentPage page : pages) {
                results.add(PageClassificationResult.builder()
                    .pageId(page.getId())
                    .pageIndex(page.getPageIndex())
                    .documentType(DocumentType.PASSPORT)
                    .confidence(0.9)
                    .isDocumentBoundary(page.getPageIndex() == 0)
                    .briefSummary("Test summary")
                    .build());
            }
            return results;
        });
    }

    private void setupGroupingMock(LegalCase legalCase) {
        DocumentGroup unclassifiedGroup = new DocumentGroup();
        unclassifiedGroup.setId("unclassified-group");
        unclassifiedGroup.setLegalCase(legalCase);
        unclassifiedGroup.setIsUnclassified(true);
        when(documentGroupService.findOrCreateUnclassifiedGroup(CASE_ID)).thenReturn(unclassifiedGroup);
        when(documentGroupService.isUnclassifiedGroup(any())).thenReturn(false);

        DocumentGroup classifiedGroup = new DocumentGroup();
        classifiedGroup.setId("classified-group");
        classifiedGroup.setLegalCase(legalCase);
        classifiedGroup.setGroupName("Identity Documents");
        when(pageGroupingService.groupClassifiedPages(eq(CASE_ID), anyList())).thenReturn(List.of(classifiedGroup));
    }

    private void setupConversationMocks() {
        ConversationMessageDto mockMessageDto = ConversationMessageDto.builder().id("msg-1").build();
        when(caseMessageFactory.buildPreClassifyUserMessage(anyString(), any(), any())).thenReturn(mockMessageDto);
        when(caseMessageFactory.buildBatchProcessingStartedMessage(anyString(), any(), any()))
            .thenReturn(mockMessageDto);
        when(caseMessageFactory.buildPreClassifyCompleteMessage(anyString(), any(), any())).thenReturn(mockMessageDto);
    }

}
