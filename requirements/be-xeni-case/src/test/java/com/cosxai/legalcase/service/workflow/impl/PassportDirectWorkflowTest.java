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

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PassportDirectWorkflowTest {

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

    private PassportDirectWorkflow workflow;

    @BeforeEach
    void setUp() {
        workflow = new PassportDirectWorkflow(typedOcrProcessingNode, directProfileConsolidationNode,
                postConsolidationCleanupNode, documentGroupService, documentPageService, pageExtractionService,
                caseDocumentRepository, storageClient, processingStatusStreamer);
    }

    @AfterEach
    void tearDown() {
        // Clean up ThreadLocal to prevent memory leaks
        DocumentContext.clearThreadLocal();
    }

    @Test
    @DisplayName("process sets passport document type and runs configured nodes with storage-based pages")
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
        CloudFileResponse cloudFileResponse = createMockCloudFileResponse("storage-789", 2);
        when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class)))
            .thenReturn(ResponseEntity.ok(List.of(cloudFileResponse)));

        // Mock group creation
        DocumentGroup mockGroup = DocumentGroup.builder().id("group-789").groupName("Identity").build();
        when(documentGroupService.createGroup(eq("case-123"), anyString(), eq(DocumentType.DocumentCategory.IDENTITY),
                eq(DocumentType.PASSPORT), eq(1.0), anyString(), eq(true), eq("passport"), any()))
            .thenReturn(mockGroup);

        // Mock unclassified group creation (called by createAdditionalGroups)
        DocumentGroup unclassifiedGroup = DocumentGroup.builder()
            .id("unclassified-group")
            .groupName("Unclassified")
            .build();
        when(documentGroupService.findOrCreateUnclassifiedGroup("case-123")).thenReturn(unclassifiedGroup);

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

        // Verify group was created with IDENTITY category
        verify(documentGroupService).createGroup(eq("case-123"), anyString(),
                eq(DocumentType.DocumentCategory.IDENTITY), eq(DocumentType.PASSPORT), eq(1.0), anyString(), eq(true),
                eq("passport"), any());

        // Verify context was updated
        assertThat(context.getDocumentType()).isEqualTo(DocumentType.PASSPORT);
        assertThat(context.getGroupId()).isEqualTo("group-789");
        assertThat(result.isSuccess()).isTrue();

        // Verify pages were loaded with temporal URLs
        assertThat(context.getProcessedAttachments()).hasSize(2);
        assertThat(context.getProcessedAttachments().get(0).getUrl()).contains("temporal");
    }

    @Test
    @DisplayName("process creates DocumentGroup and finalizes when documentId is provided")
    void processCreatesDocumentGroupWhenDocumentIdProvided() {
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

        // Mock group creation
        DocumentGroup mockGroup = DocumentGroup.builder().id("group-789").groupName("Identity").build();
        when(documentGroupService.createGroup(eq("case-123"), anyString(), eq(DocumentType.DocumentCategory.IDENTITY),
                eq(DocumentType.PASSPORT), eq(1.0), anyString(), eq(true), eq("passport"), any()))
            .thenReturn(mockGroup);

        // Mock unclassified group creation (called by createAdditionalGroups)
        DocumentGroup unclassifiedGroup = DocumentGroup.builder()
            .id("unclassified-group")
            .groupName("Unclassified")
            .build();
        when(documentGroupService.findOrCreateUnclassifiedGroup("case-123")).thenReturn(unclassifiedGroup);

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

        // Verify group was created
        verify(documentGroupService).createGroup(eq("case-123"), anyString(),
                eq(DocumentType.DocumentCategory.IDENTITY), eq(DocumentType.PASSPORT), eq(1.0), anyString(), eq(true),
                eq("passport"), any());

        // Verify context was updated with groupId
        assertThat(context.getGroupId()).isEqualTo("group-789");
        assertThat(context.getDocumentType()).isEqualTo(DocumentType.PASSPORT);
        assertThat(result.isSuccess()).isTrue();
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
        mockDocument.setStorageId(null); // No storage ID
        when(caseDocumentRepository.findById("doc-456")).thenReturn(Optional.of(mockDocument));

        // Mock group creation (happens before storage check)
        DocumentGroup mockGroup = DocumentGroup.builder().id("group-789").groupName("Identity").build();
        when(documentGroupService.createGroup(eq("case-123"), anyString(), eq(DocumentType.DocumentCategory.IDENTITY),
                eq(DocumentType.PASSPORT), eq(1.0), anyString(), eq(true), eq("passport"), any()))
            .thenReturn(mockGroup);

        // Mock unclassified group creation (called by createAdditionalGroups)
        DocumentGroup unclassifiedGroup = DocumentGroup.builder()
            .id("unclassified-group")
            .groupName("Unclassified")
            .build();
        when(documentGroupService.findOrCreateUnclassifiedGroup("case-123")).thenReturn(unclassifiedGroup);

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

        // Mock group creation (happens before storage check)
        DocumentGroup mockGroup = DocumentGroup.builder().id("group-789").groupName("Identity").build();
        when(documentGroupService.createGroup(eq("case-123"), anyString(), eq(DocumentType.DocumentCategory.IDENTITY),
                eq(DocumentType.PASSPORT), eq(1.0), anyString(), eq(true), eq("passport"), any()))
            .thenReturn(mockGroup);

        // Mock unclassified group creation (called by createAdditionalGroups)
        DocumentGroup unclassifiedGroup = DocumentGroup.builder()
            .id("unclassified-group")
            .groupName("Unclassified")
            .build();
        when(documentGroupService.findOrCreateUnclassifiedGroup("case-123")).thenReturn(unclassifiedGroup);

        // Mock storage client with no pages
        CloudFileResponse cloudFileResponse = CloudFileResponse.builder()
            .id("storage-789")
            .pages(List.of()) // Empty pages
            .build();
        when(storageClient.getDocumentDetails(any(DocumentDetailsRequest.class)))
            .thenReturn(ResponseEntity.ok(List.of(cloudFileResponse)));

        ProcessingResult result = workflow.process(context);

        assertThat(result.isSuccess()).isFalse();
        assertThat(context.hasErrors()).isTrue();
    }

    @Test
    @DisplayName("extractPersonIdentity returns identity from profile data")
    void extractPersonIdentityReturnsIdentityFromProfile() {
        DocumentContext context = new DocumentContext();
        context.setProfile(Map.of("personalDetails",
                Map.of("fullNameAsOnPassport", "John Doe", "dateOfBirth", "1990-01-15", "nationality", "British"),
                "passportDetails", Map.of("passportNumber", "AB123456")));

        var identity = workflow.extractPersonIdentity(context);

        assertThat(identity).isNotNull();
        assertThat(identity.getPersonName()).isEqualTo("John Doe");
        assertThat(identity.getDocumentNumber()).isEqualTo("AB123456");
        assertThat(identity.getDateOfBirth()).isEqualTo("1990-01-15");
        assertThat(identity.getNationality()).isEqualTo("British");
    }

    @Test
    @DisplayName("extractPersonIdentity builds name from givenNames and surname")
    void extractPersonIdentityBuildsNameFromParts() {
        DocumentContext context = new DocumentContext();
        context.setProfile(Map.of("personalDetails", Map.of("givenNames", "Jane Mary", "surname", "Smith"),
                "passportDetails", Map.of("passportNumber", "CD789012")));

        var identity = workflow.extractPersonIdentity(context);

        assertThat(identity).isNotNull();
        assertThat(identity.getPersonName()).isEqualTo("Jane Mary Smith");
        assertThat(identity.getDocumentNumber()).isEqualTo("CD789012");
    }

    @Test
    @DisplayName("extractPersonIdentity returns null when profile is empty")
    void extractPersonIdentityReturnsNullForEmptyProfile() {
        DocumentContext context = new DocumentContext();
        context.setProfile(Map.of());

        var identity = workflow.extractPersonIdentity(context);

        assertThat(identity).isNull();
    }

    // Helper method to create mock CloudFileResponse with pages
    private CloudFileResponse createMockCloudFileResponse(String storageId, int pageCount) {
        List<PageInfo> pages = new java.util.ArrayList<>();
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
