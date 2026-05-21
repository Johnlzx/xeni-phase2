package com.cosxai.legalcase.service.workflow.node;

import com.cosxai.legalcase.client.storage.CachingStorageService;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.StorageFileDownloader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupPreloadNodeTest {

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private DocumentPageRepository documentPageRepository;

    @Mock
    private PageGroupMappingRepository pageGroupMappingRepository;

    @Mock
    private StorageClient storageClient;

    @Mock
    private CachingStorageService cachingStorageService;

    @Mock
    private StorageFileDownloader storageFileDownloader;

    private GroupPreloadNode groupPreloadNode;

    private static final String CASE_ID = "test-case-id";

    private static final String GROUP_ID = "test-group-id";

    @BeforeEach
    void setUp() {
        // Clear ThreadLocal state before each test to ensure isolation
        DocumentContext.clearThreadLocal();
        groupPreloadNode = new GroupPreloadNode(documentGroupRepository, documentPageRepository,
                pageGroupMappingRepository, storageClient, cachingStorageService, storageFileDownloader);
    }

    @AfterEach
    void tearDown() {
        // Clean up ThreadLocal state after each test
        DocumentContext.clearThreadLocal();
    }

    @Test
    void canHandle_shouldReturnFalse_whenNoGroupId() {
        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(null);

        // When
        boolean result = groupPreloadNode.canHandle(context);

        // Then
        assertThat(result).isFalse();
    }

    @Test
    void canHandle_shouldReturnFalse_whenAttachmentsAlreadyLoaded() {
        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);
        context.addProcessedAttachment(
                com.cosxai.legalcase.dto.FileAttachmentDTO.builder().id("attachment-1").name("test.png").build());

        // When
        boolean result = groupPreloadNode.canHandle(context);

        // Then
        assertThat(result).isFalse();
    }

    @Test
    void canHandle_shouldReturnTrue_whenGroupIdSetAndNoAttachments() {
        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);

        // When
        boolean result = groupPreloadNode.canHandle(context);

        // Then
        assertThat(result).isTrue();
    }

    @Test
    void process_shouldAddError_whenGroupNotFound() {
        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);
        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.empty());

        // When
        groupPreloadNode.process(context);

        // Then
        assertThat(context.hasErrors()).isTrue();
        assertThat(context.getErrors().get(0).getCode()).isEqualTo("GROUP_NOT_FOUND");
    }

    @Test
    void process_shouldAddError_whenNoPagesFound() {
        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .build();

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_ID)).thenReturn(List.of());

        // When
        groupPreloadNode.process(context);

        // Then
        assertThat(context.hasErrors()).isTrue();
        assertThat(context.getErrors().get(0).getCode()).isEqualTo("NO_PAGES");
    }

    @Test
    void process_shouldSetDocumentType_whenPagesHaveDetectedType() throws Exception {
        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .build();

        // Pages have detected document type - this is how type is now derived
        DocumentPage page = createPageWithType("page-1", "storage-1", 0, DocumentType.PASSPORT);

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_ID))
            .thenReturn(createMappingsForPages(List.of(page)));
        when(cachingStorageService.getDocumentDetailsWithCache(anyList(), anyInt())).thenReturn(Map.of("storage-1",
                CloudFileResponse.builder().id("storage-1").temporalUrl("https://example.com/storage-1").build()));

        // When
        groupPreloadNode.process(context);

        // Then - Document type is derived from pages
        assertThat(context.getDocumentType()).isEqualTo(DocumentType.PASSPORT);
    }

    @Test
    void process_shouldLoadPageImages_andCreateAttachments() throws Exception {
        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .build();

        DocumentPage page1 = createPage("page-1", "storage-1", 0);
        DocumentPage page2 = createPage("page-2", "storage-2", 1);

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_ID))
            .thenReturn(createMappingsForPages(List.of(page1, page2)));
        when(cachingStorageService.getDocumentDetailsWithCache(anyList(), anyInt())).thenReturn(Map.of("storage-1",
                CloudFileResponse.builder().id("storage-1").temporalUrl("https://example.com/storage-1").build(),
                "storage-2",
                CloudFileResponse.builder().id("storage-2").temporalUrl("https://example.com/storage-2").build()));

        // When
        groupPreloadNode.process(context);

        // Then
        assertThat(context.hasProcessedAttachments()).isTrue();
        assertThat(context.getProcessedAttachments()).hasSize(2);
    }

    @Test
    void process_shouldContinue_whenSomePagesFail() throws Exception {
        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .build();

        DocumentPage page1 = createPage("page-1", "storage-1", 0);
        DocumentPage page2 = createPage("page-2", "storage-2", 1);

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_ID))
            .thenReturn(createMappingsForPages(List.of(page1, page2)));
        // Only storage-1 returns a temporal URL, storage-2 is missing
        when(cachingStorageService.getDocumentDetailsWithCache(anyList(), anyInt())).thenReturn(Map.of("storage-1",
                CloudFileResponse.builder().id("storage-1").temporalUrl("https://example.com/storage-1").build(),
                "storage-2", CloudFileResponse.builder().id("storage-2").temporalUrl(null).build()));

        // When
        groupPreloadNode.process(context);

        // Then - should still succeed with partial data
        assertThat(context.hasErrors()).isFalse();
        assertThat(context.hasProcessedAttachments()).isTrue();
        assertThat(context.getProcessedAttachments()).hasSize(1);
    }

    @Test
    void process_shouldAddError_whenAllPagesFail() throws Exception {
        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .build();

        DocumentPage page = createPage("page-1", null, 0); // No storage ID

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_ID))
            .thenReturn(createMappingsForPages(List.of(page)));

        // When
        groupPreloadNode.process(context);

        // Then
        assertThat(context.hasErrors()).isTrue();
        assertThat(context.getErrors().get(0).getCode()).isEqualTo("PAGE_LOAD_FAILED");
    }

    @Test
    void process_shouldSetMetadata() throws Exception {
        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .build();

        DocumentPage page = createPage("page-1", "storage-1", 0);

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_ID))
            .thenReturn(createMappingsForPages(List.of(page)));
        when(cachingStorageService.getDocumentDetailsWithCache(anyList(), anyInt())).thenReturn(Map.of("storage-1",
                CloudFileResponse.builder().id("storage-1").temporalUrl("https://example.com/storage-1").build()));

        // When
        groupPreloadNode.process(context);

        // Then
        assertThat(context.getMetadata().get("group_id")).isEqualTo(GROUP_ID);
        assertThat(context.getMetadata().get("group_name")).isEqualTo("Test Group");
        assertThat(context.getMetadata().get("page_count")).isEqualTo(1);
        assertThat(context.getMetadata().get("pages_loaded")).isEqualTo(1);
        assertThat(context.getMetadata().get("group_preload")).isEqualTo(true);
    }

    @Test
    void process_shouldLoadPages_whenPagesExistOnlyViaMappings() {
        // FIXED B2: GroupPreloadNode now uses mapping-based query
        // (findVisibleMappingsByGroupIdOrdered) instead of legacy FK query.
        // Pages that exist only via PageGroupMapping are now found correctly.

        // Given
        DocumentContext context = new DocumentContext();
        context.setCaseId(CASE_ID);
        context.setGroupId(GROUP_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .build();

        // Pages exist only via PageGroupMapping (not via legacy FK)
        DocumentPage page = createPageWithType("page-1", "storage-1", 0, DocumentType.PASSPORT);

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_ID))
            .thenReturn(createMappingsForPages(List.of(page)));
        when(cachingStorageService.getDocumentDetailsWithCache(anyList(), anyInt())).thenReturn(Map.of("storage-1",
                CloudFileResponse.builder().id("storage-1").temporalUrl("https://example.com/storage-1").build()));

        // When
        groupPreloadNode.process(context);

        // Then - pages are found via mapping table, no errors
        assertThat(context.hasErrors()).isFalse();
        assertThat(context.hasProcessedAttachments()).isTrue();
        assertThat(context.getProcessedAttachments()).hasSize(1);
    }

    @Test
    void getOrder_shouldReturn1() {
        // When
        int order = groupPreloadNode.getOrder();

        // Then
        assertThat(order).isEqualTo(1);
    }

    private DocumentPage createPage(String id, String storageId, int orderIndex) {
        DocumentPage page = new DocumentPage();
        page.setId(id);
        page.setStorageId(storageId);
        page.setGroupOrderIndex(orderIndex);
        page.setPageIndex(orderIndex);
        // displayLabel is computed from sourceDocument.title + pageIndex
        // For test purposes, pageIndex alone is sufficient
        return page;
    }

    private DocumentPage createPageWithType(String id, String storageId, int orderIndex, DocumentType type) {
        DocumentPage page = createPage(id, storageId, orderIndex);
        page.setDetectedDocumentType(type);
        return page;
    }

    private PageGroupMapping createMappingForPage(DocumentPage page, int orderIndex) {
        return PageGroupMapping.builder()
            .id("mapping-" + page.getId())
            .page(page)
            .orderIndex(orderIndex)
            .isPrimary(true)
            .build();
    }

    private List<PageGroupMapping> createMappingsForPages(List<DocumentPage> pages) {
        List<PageGroupMapping> mappings = new java.util.ArrayList<>();
        for (int i = 0; i < pages.size(); i++) {
            mappings.add(createMappingForPage(pages.get(i), i));
        }
        return mappings;
    }

}
