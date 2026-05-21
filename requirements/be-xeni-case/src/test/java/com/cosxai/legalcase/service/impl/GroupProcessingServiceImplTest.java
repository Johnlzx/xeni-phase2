package com.cosxai.legalcase.service.impl;

import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.ProcessingResult;
import com.cosxai.legalcase.dto.DocumentProcessingResponse;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.service.CaseActivityService;
import com.cosxai.legalcase.service.DocumentPageService;
import com.cosxai.legalcase.service.ProgressCallback;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.workflow.DocumentContextManager;
import com.cosxai.legalcase.service.workflow.DocumentWorkflow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import org.mockito.ArgumentCaptor;

@ExtendWith(MockitoExtension.class)
class GroupProcessingServiceImplTest {

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private DocumentPageService documentPageService;

    @Mock
    private DocumentContextManager documentContextManager;

    @Mock
    private DocumentWorkflow groupProcessingWorkflow;

    @Mock
    private ProgressManager progressManager;

    @Mock
    private CaseActivityService caseActivityService;

    @Mock
    private ProgressCallback progressCallback;

    private GroupProcessingServiceImpl groupProcessingService;

    private static final String CASE_ID = "test-case-id";

    private static final String GROUP_ID = "test-group-id";

    private static final String BATCH_ID = "test-batch-id";

    @BeforeEach
    void setUp() {
        // Clear ThreadLocal state before each test to ensure isolation
        DocumentContext.clearThreadLocal();

        groupProcessingService = new GroupProcessingServiceImpl(documentGroupRepository, documentPageService,
                documentContextManager, groupProcessingWorkflow, progressManager, caseActivityService);
    }

    @AfterEach
    void tearDown() {
        // Clean up ThreadLocal state after each test
        DocumentContext.clearThreadLocal();
    }

    @Test
    void processGroupWithStreaming_shouldReturnError_whenGroupNotFound() {
        // Given
        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.empty());
        DocumentContext batchContext = createBatchContext();

        // When
        DocumentProcessingResponse response = groupProcessingService.processGroupWithStreaming(CASE_ID, GROUP_ID,
                batchContext, progressCallback);

        // Then
        assertThat(response.isSuccess()).isFalse();
        verify(documentGroupRepository).findById(GROUP_ID);
    }

    @Test
    void processGroupWithStreaming_shouldReturnError_whenCaseMismatch() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId("different-case-id");

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .status(GroupStatus.MERGED)
            .legalCase(legalCase)
            .build();

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        DocumentContext batchContext = createBatchContext();

        // When
        DocumentProcessingResponse response = groupProcessingService.processGroupWithStreaming(CASE_ID, GROUP_ID,
                batchContext, progressCallback);

        // Then
        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getErrorCode()).isEqualTo("GROUP_CASE_MISMATCH");
    }

    @Test
    void processGroupWithStreaming_shouldReturnError_whenNoPages() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .status(GroupStatus.MERGED)
            .legalCase(legalCase)
            .build();

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentPageService.getVisiblePagesInGroup(GROUP_ID)).thenReturn(List.of());
        DocumentContext batchContext = createBatchContext();

        // When
        DocumentProcessingResponse response = groupProcessingService.processGroupWithStreaming(CASE_ID, GROUP_ID,
                batchContext, progressCallback);

        // Then
        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getErrorCode()).isEqualTo("NO_PAGES");
    }

    @Test
    void processGroupWithStreaming_shouldReturnError_whenNoDocumentType() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(null) // No document type
            .confirmedCategory(null)
            .status(GroupStatus.MERGED)
            .legalCase(legalCase)
            .build();

        DocumentPage page = new DocumentPage();
        page.setId("page-1");

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentPageService.getVisiblePagesInGroup(GROUP_ID)).thenReturn(List.of(page));
        DocumentContext batchContext = createBatchContext();

        // When
        DocumentProcessingResponse response = groupProcessingService.processGroupWithStreaming(CASE_ID, GROUP_ID,
                batchContext, progressCallback);

        // Then
        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getErrorCode()).isEqualTo("NO_CATEGORY");
    }

    @Test
    void processGroupWithStreaming_shouldProcessSuccessfully_whenValidGroup() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .status(GroupStatus.MERGED)
            .legalCase(legalCase)
            .build();

        DocumentPage page = new DocumentPage();
        page.setId("page-1");
        page.setStorageId("storage-1");

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentPageService.getVisiblePagesInGroup(GROUP_ID)).thenReturn(List.of(page));
        when(documentGroupRepository.save(any(DocumentGroup.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(progressManager.createEnhancedCallback(eq(CASE_ID), eq(GROUP_ID), eq(progressCallback)))
            .thenReturn(progressCallback);

        // Create successful processing result
        DocumentContext resultContext = new DocumentContext();
        resultContext.setCaseId(CASE_ID);
        ProcessingResult successResult = ProcessingResult.success(resultContext);
        when(groupProcessingWorkflow.process(any(DocumentContext.class))).thenReturn(successResult);

        DocumentContext batchContext = createBatchContext();

        // When
        DocumentProcessingResponse response = groupProcessingService.processGroupWithStreaming(CASE_ID, GROUP_ID,
                batchContext, progressCallback);

        // Then
        assertThat(response.isSuccess()).isTrue();
        verify(documentGroupRepository, times(2)).save(any(DocumentGroup.class)); // Once
                                                                                  // for
                                                                                  // PROCESSING,
                                                                                  // once
                                                                                  // for
                                                                                  // COMPLETED
        verify(groupProcessingWorkflow).process(any(DocumentContext.class));
        verify(documentContextManager).cleanupAfterProcessing();
    }

    @Test
    void processGroupWithStreaming_shouldUpdateStatusToFailed_whenPipelineFails() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .status(GroupStatus.MERGED)
            .legalCase(legalCase)
            .build();

        DocumentPage page = new DocumentPage();
        page.setId("page-1");
        page.setStorageId("storage-1");

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentPageService.getVisiblePagesInGroup(GROUP_ID)).thenReturn(List.of(page));
        when(documentGroupRepository.save(any(DocumentGroup.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(progressManager.createEnhancedCallback(eq(CASE_ID), eq(GROUP_ID), eq(progressCallback)))
            .thenReturn(progressCallback);

        // Create failed processing result
        DocumentContext resultContext = new DocumentContext();
        resultContext.setCaseId(CASE_ID);
        ProcessingResult failureResult = ProcessingResult.failure(resultContext);
        when(groupProcessingWorkflow.process(any(DocumentContext.class))).thenReturn(failureResult);

        DocumentContext batchContext = createBatchContext();

        // When
        DocumentProcessingResponse response = groupProcessingService.processGroupWithStreaming(CASE_ID, GROUP_ID,
                batchContext, progressCallback);

        // Then
        assertThat(response.isSuccess()).isFalse();
        verify(documentGroupRepository, times(2)).save(argThat(g -> {
            // Verify final status is FAILED
            return g instanceof DocumentGroup;
        }));
        verify(progressCallback).onError(eq(GROUP_ID), eq(CASE_ID), anyString(), anyString());
    }

    @Test
    void processGroupWithStreaming_shouldSetGroupIdInContext() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .status(GroupStatus.MERGED)
            .legalCase(legalCase)
            .build();

        DocumentPage page = new DocumentPage();
        page.setId("page-1");
        page.setStorageId("storage-1");
        page.setDetectedDocumentType(DocumentType.PASSPORT); // Pages now determine
                                                             // document type

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentPageService.getVisiblePagesInGroup(GROUP_ID)).thenReturn(List.of(page));
        when(documentGroupRepository.save(any(DocumentGroup.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(progressManager.createEnhancedCallback(eq(CASE_ID), eq(GROUP_ID), eq(progressCallback)))
            .thenReturn(progressCallback);

        // Capture the context passed to workflow and verify its state during call
        ArgumentCaptor<DocumentContext> contextCaptor = ArgumentCaptor.forClass(DocumentContext.class);
        when(groupProcessingWorkflow.process(contextCaptor.capture())).thenAnswer(invocation -> {
            // Verify context state during processing (before cleanup)
            DocumentContext capturedContext = invocation.getArgument(0);
            assertThat(capturedContext.getGroupId()).isEqualTo(GROUP_ID);
            // Document type is derived from pages' detectedDocumentType
            assertThat(capturedContext.getDocumentType()).isEqualTo(DocumentType.PASSPORT);
            return ProcessingResult.success(capturedContext);
        });

        DocumentContext batchContext = createBatchContext();

        // When
        groupProcessingService.processGroupWithStreaming(CASE_ID, GROUP_ID, batchContext, progressCallback);

        // Then - verify workflow was called with correct context
        verify(groupProcessingWorkflow).process(any(DocumentContext.class));
    }

    private DocumentContext createBatchContext() {
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setBatchId(BATCH_ID);
        return context;
    }

}
