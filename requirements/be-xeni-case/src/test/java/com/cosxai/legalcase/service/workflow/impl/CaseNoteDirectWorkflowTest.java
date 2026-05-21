package com.cosxai.legalcase.service.workflow.impl;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.client.storage.dto.DocumentDetailsRequest;
import com.cosxai.legalcase.client.storage.dto.PageInfo;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.ProcessingResult;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.DocumentPageService;
import com.cosxai.legalcase.service.PageExtractionService;
import com.cosxai.legalcase.service.ProcessingStatusStreamer;
import com.cosxai.legalcase.service.workflow.node.DirectProfileConsolidationNode;
import com.cosxai.legalcase.service.workflow.node.PostConsolidationCleanupNode;
import com.cosxai.legalcase.service.workflow.node.TypedOcrProcessingNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for CaseNoteDirectWorkflow.
 *
 * <p>
 * Tests the case note document processing workflow using storage-based page extraction
 * with temporal URLs for LLM processing.
 */
@ExtendWith(MockitoExtension.class)
class CaseNoteDirectWorkflowTest {

    @Mock
    private TypedOcrProcessingNode typedOcrProcessingNode;

    @Mock
    private DirectProfileConsolidationNode directProfileConsolidationNode;

    @Mock
    private PostConsolidationCleanupNode postConsolidationCleanupNode;

    @Mock
    private DocumentGroupService documentGroupService;

    @Mock
    private DocumentPageService documentPageService;

    @Mock
    private PageExtractionService pageExtractionService;

    @Mock
    private CaseDocumentRepository caseDocumentRepository;

    @Mock
    private StorageClient storageClient;

    @Mock
    private ProcessingStatusStreamer processingStatusStreamer;

    private CaseNoteDirectWorkflow workflow;

    @BeforeEach
    void setUp() {
        workflow = new CaseNoteDirectWorkflow(typedOcrProcessingNode, directProfileConsolidationNode,
                postConsolidationCleanupNode, documentGroupService, documentPageService, pageExtractionService,
                caseDocumentRepository, storageClient, processingStatusStreamer);
    }

    @AfterEach
    void tearDown() {
        // Clean up ThreadLocal to prevent memory leaks
        DocumentContext.clearThreadLocal();
    }

    @Test
    @DisplayName("workflow returns correct document type CASE_NOTE")
    void workflowReturnsCorrectDocumentType() {
        assertThat(workflow.getDocumentType()).isEqualTo(DocumentType.CASE_NOTE);
    }

    @Test
    @DisplayName("workflow returns correct category CASE_NOTES")
    void workflowReturnsCorrectCategory() {
        assertThat(workflow.getDocumentCategory()).isEqualTo(DocumentType.DocumentCategory.CASE_NOTES);
    }

    @Test
    @DisplayName("workflow returns correct workflow type CASE_NOTE_DIRECT")
    void workflowReturnsCorrectWorkflowType() {
        assertThat(workflow.getWorkflowType()).isEqualTo(WorkflowType.CASE_NOTE_DIRECT);
    }

    @Test
    @DisplayName("workflow returns empty default schemas")
    void workflowReturnsEmptyDefaultSchemas() {
        assertThat(workflow.getDefaultSchemas()).isEmpty();
    }

    @Test
    @DisplayName("workflow returns correct name")
    void workflowReturnsCorrectName() {
        assertThat(workflow.getWorkflowName()).isEqualTo("case-note");
    }

    @Test
    @DisplayName("process sets case note document type and runs configured nodes with storage-based pages")
    void processRunsConfiguredNodesWithStoragePages() {
        // Setup context with document ID
        DocumentContext context = new DocumentContext();
        context.setCaseId("case-123");
        context.setDocumentId("doc-456");

        // Mock document lookup
        CaseDocument mockDocument = new CaseDocument();
        mockDocument.setId("doc-456");
        mockDocument.setWorkspaceId("ws-1");
        mockDocument.setStorageId("storage-789");
        mockDocument.setFileType("application/pdf");
        when(caseDocumentRepository.findById("doc-456")).thenReturn(Optional.of(mockDocument));

        // Mock storage client to return pages with temporal URLs
        CloudFileResponse cloudFileResponse = createMockCloudFileResponse("storage-789", 3);
        when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class)))
            .thenReturn(ResponseEntity.ok(List.of(cloudFileResponse)));

        // Mock findByCaseId for CaseNoteDirectWorkflow reuse check (returns empty - no
        // existing CASE_NOTES group)
        when(documentGroupService.findByCaseId("case-123")).thenReturn(List.of());

        // Mock group creation
        DocumentGroup mockGroup = DocumentGroup.builder().id("group-789").groupName("Case Notes").build();
        when(documentGroupService.createGroup(eq("case-123"), anyString(), eq(DocumentType.DocumentCategory.CASE_NOTES),
                eq(DocumentType.CASE_NOTE), eq(1.0), anyString(), eq(true), eq("case-note"), any()))
            .thenReturn(mockGroup);

        // Mock page extraction service
        when(pageExtractionService.saveDocumentPages(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // Mock node ordering and execution
        when(typedOcrProcessingNode.getOrder()).thenReturn(3);
        when(directProfileConsolidationNode.getOrder()).thenReturn(4);
        when(postConsolidationCleanupNode.getOrder()).thenReturn(5);

        when(typedOcrProcessingNode.canHandle(any())).thenReturn(true);
        when(directProfileConsolidationNode.canHandle(any())).thenReturn(true);
        when(postConsolidationCleanupNode.canHandle(any())).thenReturn(true);

        doNothing().when(typedOcrProcessingNode).process(any());
        doNothing().when(directProfileConsolidationNode).process(any());
        doNothing().when(postConsolidationCleanupNode).process(any());

        ProcessingResult result = workflow.process(context);

        // Verify storage client was called
        verify(storageClient).getDocumentDetails(any(DocumentDetailsRequest.class));

        // Verify workflow steps executed
        verify(typedOcrProcessingNode).process(any());
        verify(directProfileConsolidationNode).process(any());
        verify(postConsolidationCleanupNode).process(any());

        // Verify group was created with CASE_NOTES category
        verify(documentGroupService).createGroup(eq("case-123"), anyString(),
                eq(DocumentType.DocumentCategory.CASE_NOTES), eq(DocumentType.CASE_NOTE), eq(1.0), anyString(),
                eq(true), eq("case-note"), any());

        // Verify context was updated
        assertThat(context.getDocumentType()).isEqualTo(DocumentType.CASE_NOTE);
        assertThat(context.getGroupId()).isEqualTo("group-789");
        assertThat(result.isSuccess()).isTrue();

        // Verify pages were loaded with temporal URLs
        assertThat(context.getProcessedAttachments()).hasSize(3);
        assertThat(context.getProcessedAttachments().get(0).getUrl()).contains("temporal");
    }

    @Test
    @DisplayName("process creates DocumentGroup with CASE_NOTES category")
    void processCreatesDocumentGroupWithCaseNotesCategory() {
        DocumentContext context = new DocumentContext();
        context.setCaseId("case-123");
        context.setDocumentId("doc-456");

        // Mock document lookup
        CaseDocument mockDocument = new CaseDocument();
        mockDocument.setId("doc-456");
        mockDocument.setWorkspaceId("ws-1");
        mockDocument.setStorageId("storage-789");
        mockDocument.setFileType("application/pdf");
        when(caseDocumentRepository.findById("doc-456")).thenReturn(Optional.of(mockDocument));

        // Mock storage client
        CloudFileResponse cloudFileResponse = createMockCloudFileResponse("storage-789", 1);
        when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class)))
            .thenReturn(ResponseEntity.ok(List.of(cloudFileResponse)));

        // Mock findByCaseId for CaseNoteDirectWorkflow reuse check (returns empty - no
        // existing CASE_NOTES group)
        when(documentGroupService.findByCaseId("case-123")).thenReturn(List.of());

        // Mock group creation
        DocumentGroup mockGroup = DocumentGroup.builder().id("group-789").groupName("Case Notes").build();
        when(documentGroupService.createGroup(eq("case-123"), anyString(), eq(DocumentType.DocumentCategory.CASE_NOTES),
                eq(DocumentType.CASE_NOTE), eq(1.0), anyString(), eq(true), eq("case-note"), any()))
            .thenReturn(mockGroup);

        // Mock page extraction service
        when(pageExtractionService.saveDocumentPages(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // Mock node ordering
        when(typedOcrProcessingNode.getOrder()).thenReturn(3);
        when(directProfileConsolidationNode.getOrder()).thenReturn(4);
        when(postConsolidationCleanupNode.getOrder()).thenReturn(5);

        when(typedOcrProcessingNode.canHandle(any())).thenReturn(true);
        when(directProfileConsolidationNode.canHandle(any())).thenReturn(true);
        when(postConsolidationCleanupNode.canHandle(any())).thenReturn(true);

        doNothing().when(typedOcrProcessingNode).process(any());
        doNothing().when(directProfileConsolidationNode).process(any());
        doNothing().when(postConsolidationCleanupNode).process(any());

        ProcessingResult result = workflow.process(context);

        // Verify group was created with CASE_NOTES category
        verify(documentGroupService).createGroup(eq("case-123"), anyString(),
                eq(DocumentType.DocumentCategory.CASE_NOTES), eq(DocumentType.CASE_NOTE), eq(1.0), anyString(),
                eq(true), eq("case-note"), any());

        // Verify context was updated with groupId
        assertThat(context.getGroupId()).isEqualTo("group-789");
        assertThat(result.isSuccess()).isTrue();
    }

    @Test
    @DisplayName("process fails when document not found")
    void processFailsWhenDocumentNotFound() {
        DocumentContext context = new DocumentContext();
        context.setCaseId("case-123");
        context.setDocumentId("doc-456");

        // Mock document not found
        when(caseDocumentRepository.findById("doc-456")).thenReturn(Optional.empty());

        ProcessingResult result = workflow.process(context);

        assertThat(result.isSuccess()).isFalse();
        assertThat(context.hasErrors()).isTrue();
    }

    @Test
    @DisplayName("process fails when no storage ID on document")
    void processFailsWhenNoStorageId() {
        DocumentContext context = new DocumentContext();
        context.setCaseId("case-123");
        context.setDocumentId("doc-456");

        // Mock document without storage ID
        CaseDocument mockDocument = new CaseDocument();
        mockDocument.setId("doc-456");
        mockDocument.setWorkspaceId("ws-1");
        mockDocument.setStorageId(null);
        when(caseDocumentRepository.findById("doc-456")).thenReturn(Optional.of(mockDocument));

        // Mock findByCaseId for CaseNoteDirectWorkflow reuse check (returns empty - no
        // existing CASE_NOTES group)
        when(documentGroupService.findByCaseId("case-123")).thenReturn(List.of());

        // Mock group creation (happens before storage check)
        DocumentGroup mockGroup = DocumentGroup.builder().id("group-789").groupName("Case Notes").build();
        when(documentGroupService.createGroup(eq("case-123"), anyString(), eq(DocumentType.DocumentCategory.CASE_NOTES),
                eq(DocumentType.CASE_NOTE), eq(1.0), anyString(), eq(true), eq("case-note"), any()))
            .thenReturn(mockGroup);

        ProcessingResult result = workflow.process(context);

        assertThat(result.isSuccess()).isFalse();
        assertThat(context.hasErrors()).isTrue();
    }

    @Test
    @DisplayName("process fails when storage returns no pages")
    void processFailsWhenStorageReturnsNoPages() {
        DocumentContext context = new DocumentContext();
        context.setCaseId("case-123");
        context.setDocumentId("doc-456");

        // Mock document lookup
        CaseDocument mockDocument = new CaseDocument();
        mockDocument.setId("doc-456");
        mockDocument.setWorkspaceId("ws-1");
        mockDocument.setStorageId("storage-789");
        when(caseDocumentRepository.findById("doc-456")).thenReturn(Optional.of(mockDocument));

        // Mock findByCaseId for CaseNoteDirectWorkflow reuse check (returns empty - no
        // existing CASE_NOTES group)
        when(documentGroupService.findByCaseId("case-123")).thenReturn(List.of());

        // Mock group creation (happens before storage check)
        DocumentGroup mockGroup = DocumentGroup.builder().id("group-789").groupName("Case Notes").build();
        when(documentGroupService.createGroup(eq("case-123"), anyString(), eq(DocumentType.DocumentCategory.CASE_NOTES),
                eq(DocumentType.CASE_NOTE), eq(1.0), anyString(), eq(true), eq("case-note"), any()))
            .thenReturn(mockGroup);

        // Mock storage client with no pages
        CloudFileResponse cloudFileResponse = CloudFileResponse.builder().id("storage-789").pages(List.of()).build();
        when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class)))
            .thenReturn(ResponseEntity.ok(List.of(cloudFileResponse)));

        ProcessingResult result = workflow.process(context);

        assertThat(result.isSuccess()).isFalse();
        assertThat(context.hasErrors()).isTrue();
    }

    @Test
    @DisplayName("process handles multi-page case note documents")
    void processHandlesMultiPageDocuments() {
        DocumentContext context = new DocumentContext();
        context.setCaseId("case-123");
        context.setDocumentId("doc-456");

        // Mock document lookup
        CaseDocument mockDocument = new CaseDocument();
        mockDocument.setId("doc-456");
        mockDocument.setWorkspaceId("ws-1");
        mockDocument.setStorageId("storage-789");
        mockDocument.setFileType("application/pdf");
        when(caseDocumentRepository.findById("doc-456")).thenReturn(Optional.of(mockDocument));

        // Mock storage client with 5 pages
        CloudFileResponse cloudFileResponse = createMockCloudFileResponse("storage-789", 5);
        when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class)))
            .thenReturn(ResponseEntity.ok(List.of(cloudFileResponse)));

        // Mock findByCaseId for CaseNoteDirectWorkflow reuse check (returns empty - no
        // existing CASE_NOTES group)
        when(documentGroupService.findByCaseId("case-123")).thenReturn(List.of());

        // Mock group creation
        DocumentGroup mockGroup = DocumentGroup.builder().id("group-789").groupName("Case Notes").build();
        when(documentGroupService.createGroup(eq("case-123"), anyString(), eq(DocumentType.DocumentCategory.CASE_NOTES),
                eq(DocumentType.CASE_NOTE), eq(1.0), anyString(), eq(true), eq("case-note"), any()))
            .thenReturn(mockGroup);

        // Mock page extraction service
        when(pageExtractionService.saveDocumentPages(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // Mock node ordering
        when(typedOcrProcessingNode.getOrder()).thenReturn(3);
        when(directProfileConsolidationNode.getOrder()).thenReturn(4);
        when(postConsolidationCleanupNode.getOrder()).thenReturn(5);

        when(typedOcrProcessingNode.canHandle(any())).thenReturn(true);
        when(directProfileConsolidationNode.canHandle(any())).thenReturn(true);
        when(postConsolidationCleanupNode.canHandle(any())).thenReturn(true);

        doNothing().when(typedOcrProcessingNode).process(any());
        doNothing().when(directProfileConsolidationNode).process(any());
        doNothing().when(postConsolidationCleanupNode).process(any());

        ProcessingResult result = workflow.process(context);

        assertThat(result.isSuccess()).isTrue();
        assertThat(context.getProcessedAttachments()).hasSize(5);

        // Verify all pages have correct indices
        for (int i = 0; i < 5; i++) {
            assertThat(context.getProcessedAttachments().get(i).getPageIndex()).isEqualTo(i);
        }
    }

    @Test
    @DisplayName("extractPersonIdentity returns null for case notes (no identity extraction)")
    void extractPersonIdentityReturnsNullForCaseNotes() {
        DocumentContext context = new DocumentContext();
        context.setProfile(java.util.Map.of("notes", "Some case notes content"));

        // CaseNoteDirectWorkflow does not override extractPersonIdentity,
        // so it should return null (default behavior from AbstractDirectWorkflow)
        var identity = workflow.extractPersonIdentity(context);

        assertThat(identity).isNull();
    }

    @Test
    @DisplayName("process skips group creation when no documentId provided")
    void processSkipsGroupCreationWhenNoDocumentId() {
        DocumentContext context = new DocumentContext();
        context.setCaseId("case-123");
        // No documentId set

        ProcessingResult result = workflow.process(context);

        // Should fail because loadPagesFromStorage requires documentId
        assertThat(result.isSuccess()).isFalse();
        assertThat(context.hasErrors()).isTrue();

        // Verify group was not created (no documentId means we fail before group
        // creation)
        verify(documentGroupService, never()).createGroup(any(), any(), any(), any(), any(), any(), any(), any(),
                any());
    }

    // Helper method to create mock CloudFileResponse with pages
    private CloudFileResponse createMockCloudFileResponse(String storageId, int pageCount) {
        List<PageInfo> pages = new ArrayList<>();
        for (int i = 0; i < pageCount; i++) {
            pages.add(PageInfo.builder()
                .storageId("page-storage-" + i)
                .pageIndex(i)
                .temporalUrl("https://storage.example.com/temporal/page-" + i + "?token=abc123")
                .mimeType("image/png")
                .fileSize(50000L)
                .width(1200)
                .height(1600)
                .build());
        }

        return CloudFileResponse.builder().id(storageId).pageCount(pageCount).pages(pages).build();
    }

}
