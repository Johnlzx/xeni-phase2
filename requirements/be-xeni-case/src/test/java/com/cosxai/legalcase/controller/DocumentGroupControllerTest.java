package com.cosxai.legalcase.controller;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.client.storage.CachingStorageService;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.dto.documentpage.AppendGroupRequest;
import com.cosxai.legalcase.dto.documentpage.AppendPagesResponse;
import com.cosxai.legalcase.dto.documentpage.CreateGroupRequest;
import com.cosxai.legalcase.dto.documentpage.DocumentGroupResponse;
import com.cosxai.legalcase.dto.documentpage.MultiSelectCombineRequest;
import com.cosxai.legalcase.dto.documentpage.MultiSelectCombineResponse;
import com.cosxai.legalcase.dto.documentpage.PageReorderRequest;
import com.cosxai.legalcase.dto.documentpage.PageThumbnailResponse;
import com.cosxai.legalcase.dto.documentpage.RenameGroupDisplayNameRequest;
import com.cosxai.legalcase.dto.documentpage.RenameGroupRequest;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.DocumentPageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentGroupControllerTest {

    private static final String CASE_ID = "case-id";

    private static final String GROUP_ID = "group-id";

    private static final String PAGE_ID = "page-id";

    @Mock
    private DocumentPageService documentPageService;

    @Mock
    private DocumentGroupService documentGroupService;

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private PageGroupMappingRepository pageGroupMappingRepository;

    @Mock
    private LegalCaseRepository legalCaseRepository;

    @Mock
    private StorageClient storageClient;

    @Mock
    private CachingStorageService cachingStorageService;

    @InjectMocks
    private DocumentGroupController documentGroupController;

    @Test
    void reorderPages_shouldThrowWhenGroupNotInCase() {
        when(documentGroupRepository.existsByIdAndLegalCaseId(GROUP_ID, CASE_ID)).thenReturn(false);

        PageReorderRequest request = PageReorderRequest.builder()
            .pageOrders(List.of(buildOrder(PAGE_ID, GROUP_ID, 0)))
            .build();

        assertThatThrownBy(() -> documentGroupController.reorderPages(CASE_ID, GROUP_ID, request))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void reorderPages_shouldThrowWhenPageNotInCase() {
        when(documentGroupRepository.existsByIdAndLegalCaseId(GROUP_ID, CASE_ID)).thenReturn(true);
        when(pageGroupMappingRepository.countByIdInAndCaseId(List.of(PAGE_ID), CASE_ID)).thenReturn(0L);

        PageReorderRequest request = PageReorderRequest.builder()
            .pageOrders(List.of(buildOrder(PAGE_ID, GROUP_ID, 0)))
            .build();

        assertThatThrownBy(() -> documentGroupController.reorderPages(CASE_ID, GROUP_ID, request))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void reorderPages_shouldThrowWhenTargetGroupNotInCase() {
        when(documentGroupRepository.existsByIdAndLegalCaseId(GROUP_ID, CASE_ID)).thenReturn(true);
        when(pageGroupMappingRepository.countByIdInAndCaseId(List.of(PAGE_ID), CASE_ID)).thenReturn(1L);
        when(documentGroupRepository.countByIdInAndCaseId(List.of(GROUP_ID), CASE_ID)).thenReturn(0L);

        PageReorderRequest request = PageReorderRequest.builder()
            .pageOrders(List.of(buildOrder(PAGE_ID, GROUP_ID, 0)))
            .build();

        assertThatThrownBy(() -> documentGroupController.reorderPages(CASE_ID, GROUP_ID, request))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void reorderPages_shouldDelegateToServiceWhenValid() {
        when(documentGroupRepository.existsByIdAndLegalCaseId(GROUP_ID, CASE_ID)).thenReturn(true);
        when(pageGroupMappingRepository.countByIdInAndCaseId(List.of(PAGE_ID), CASE_ID)).thenReturn(1L);
        when(documentGroupRepository.countByIdInAndCaseId(List.of(GROUP_ID), CASE_ID)).thenReturn(1L);

        PageReorderRequest request = PageReorderRequest.builder()
            .pageOrders(List.of(buildOrder(PAGE_ID, GROUP_ID, 0)))
            .build();

        documentGroupController.reorderPages(CASE_ID, GROUP_ID, request);

        ArgumentCaptor<List<DocumentPageService.PageMoveUpdate>> captor = ArgumentCaptor.forClass(List.class);
        verify(documentPageService).reorderAndMovePages(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        assertThat(captor.getValue().get(0).pageId()).isEqualTo(PAGE_ID);
        assertThat(captor.getValue().get(0).targetGroupId()).isEqualTo(GROUP_ID);
        assertThat(captor.getValue().get(0).newOrderIndex()).isEqualTo(0);
    }

    @Test
    void listGroups_shouldSortWithNaturalOrderForNumbers() {
        // Given: Groups with names containing numbers (identity_2, identity_10,
        // identity_3)
        // Controller sorts by createdAt ASC, so we set times to match expected order
        var baseTime = java.time.LocalDateTime.of(2024, 1, 1, 0, 0);
        var group2 = createGroupWithName("identity_2", DocumentType.DocumentCategory.IDENTITY);
        group2.setCreatedAt(baseTime.plusMinutes(1));
        var group10 = createGroupWithName("identity_10", DocumentType.DocumentCategory.IDENTITY);
        group10.setCreatedAt(baseTime.plusMinutes(3));
        var group3 = createGroupWithName("identity_3", DocumentType.DocumentCategory.IDENTITY);
        group3.setCreatedAt(baseTime.plusMinutes(2));
        var groupUnclassified = createGroupWithName("Unclassified", DocumentType.DocumentCategory.UNCLASSIFIED);
        groupUnclassified.setCreatedAt(baseTime.plusMinutes(5));
        var groupAdditional = createGroupWithName("Additional", DocumentType.DocumentCategory.ADDITIONAL);
        groupAdditional.setCreatedAt(baseTime.plusMinutes(4));

        // Return groups in random order to test sorting
        when(documentGroupRepository.findAllByCaseId(CASE_ID))
            .thenReturn(List.of(group10, groupAdditional, group3, group2, groupUnclassified));
        // Use new visibility-aware mapping-based repository method
        when(pageGroupMappingRepository.findVisibleMappingsForDisplayByGroupIds(anyList()))
            .thenReturn(Collections.emptyList());

        // When
        ResponseEntity<List<DocumentGroupResponse>> response = documentGroupController.listGroups(CASE_ID);

        // Then: Groups should be sorted in natural order
        assertThat(response.getBody()).isNotNull();
        List<String> groupNames = response.getBody().stream().map(DocumentGroupResponse::getDisplayName).toList();

        // Expected order: identity_2, identity_3, identity_10, Additional (second to
        // last), Unclassified (last)
        assertThat(groupNames).containsExactly("identity_2", "identity_3", "identity_10", "Additional", "Unclassified");
    }

    @Test
    void listGroups_shouldReturnGroupsWithPagesFromMappings() {
        // Given: A group with pages via mappings
        var group = createGroupWithName("Financial", DocumentType.DocumentCategory.FINANCIAL);
        var page1 = createPageWithStorage("page-1");
        var page2 = createPageWithStorage("page-2");

        // Create mappings
        var mapping1 = createMapping(page1, group, 0);
        var mapping2 = createMapping(page2, group, 1);

        when(documentGroupRepository.findAllByCaseId(CASE_ID)).thenReturn(List.of(group));
        when(pageGroupMappingRepository.findVisibleMappingsForDisplayByGroupIds(anyList()))
            .thenReturn(List.of(mapping1, mapping2));
        when(cachingStorageService.getFileDetailsWithCache(anyList())).thenReturn(Collections.emptyMap());

        // When
        ResponseEntity<List<DocumentGroupResponse>> response = documentGroupController.listGroups(CASE_ID);

        // Then
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).hasSize(1);
        DocumentGroupResponse groupResponse = response.getBody().get(0);
        assertThat(groupResponse.getTotalPages()).isEqualTo(2);
        assertThat(groupResponse.getPages()).hasSize(2);
    }

    @Test
    void listGroups_shouldCountPendingMappingsAsNewPages() {
        // Given: A group with a pending mapping (page moved from another group)
        var group = createGroupWithName("Financial", DocumentType.DocumentCategory.FINANCIAL);
        var page = createPageWithStorage("page-1");

        var mapping = createMapping(page, group, 0);
        mapping.setMoveStatus(PageMoveStatus.PENDING_IN);

        when(documentGroupRepository.findAllByCaseId(CASE_ID)).thenReturn(List.of(group));
        when(pageGroupMappingRepository.findVisibleMappingsForDisplayByGroupIds(anyList()))
            .thenReturn(List.of(mapping));
        when(cachingStorageService.getFileDetailsWithCache(anyList())).thenReturn(Collections.emptyMap());

        // When
        ResponseEntity<List<DocumentGroupResponse>> response = documentGroupController.listGroups(CASE_ID);

        // Then: PENDING mappings should be counted as new pages
        assertThat(response.getBody()).isNotNull();
        DocumentGroupResponse groupResponse = response.getBody().get(0);
        assertThat(groupResponse.getNewPageCount()).isEqualTo(1);
    }

    // ========================================================================
    // Group CRUD Tests
    // ========================================================================

    @Test
    void createGroup_shouldCreateGroupWithValidCategory() {
        // Given - controller now parses DocumentType (not DocumentCategory)
        CreateGroupRequest request = CreateGroupRequest.builder()
            .documentType("BANK_STATEMENT")
            .customName("My Financial Documents")
            .build();

        DocumentGroup createdGroup = createGroupWithName("Bank Statement", DocumentType.DocumentCategory.FINANCIAL);
        when(documentGroupService.createGroupFromTemplate(CASE_ID, DocumentType.BANK_STATEMENT,
                "My Financial Documents"))
            .thenReturn(createdGroup);
        when(pageGroupMappingRepository.findVisibleMappingsForDisplayByGroupIds(anyList()))
            .thenReturn(Collections.emptyList());

        // When
        ResponseEntity<DocumentGroupResponse> response = documentGroupController.createGroup(CASE_ID, request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        verify(documentGroupService).createGroupFromTemplate(CASE_ID, DocumentType.BANK_STATEMENT,
                "My Financial Documents");
    }

    @Test
    void createGroup_shouldReturnBadRequestForInvalidCategory() {
        // Given
        CreateGroupRequest request = CreateGroupRequest.builder().documentType("INVALID_CATEGORY").build();

        // When
        ResponseEntity<DocumentGroupResponse> response = documentGroupController.createGroup(CASE_ID, request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(documentGroupService, never()).createGroupFromTemplate(any(String.class),
                any(DocumentType.DocumentCategory.class), any());
    }

    @Test
    void deleteGroup_shouldReturnNoContentOnSuccess() {
        // When
        ResponseEntity<Void> response = documentGroupController.deleteGroup(CASE_ID, GROUP_ID);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(documentGroupService).deleteGroup(GROUP_ID);
    }

    @Test
    void deleteGroup_shouldReturnBadRequestWhenGroupNotEmpty() {
        // Given
        doThrow(new IllegalStateException("Group is not empty")).when(documentGroupService).deleteGroup(GROUP_ID);

        // When
        ResponseEntity<Void> response = documentGroupController.deleteGroup(CASE_ID, GROUP_ID);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ========================================================================
    // Group Rename Tests
    // ========================================================================

    @Test
    void renameGroupFilename_shouldUpdateFilename() {
        // Given
        RenameGroupRequest request = new RenameGroupRequest();
        request.setFilename("new-filename.pdf");

        DocumentGroup updatedGroup = createGroupWithName("Financial Documents",
                DocumentType.DocumentCategory.FINANCIAL);
        updatedGroup.setMergedDocumentFilename("new-filename.pdf");
        when(documentGroupService.renameMergedDocumentFilename(GROUP_ID, "new-filename.pdf")).thenReturn(updatedGroup);
        when(pageGroupMappingRepository.findVisibleMappingsForDisplayByGroupIds(anyList()))
            .thenReturn(Collections.emptyList());

        // When
        ResponseEntity<DocumentGroupResponse> response = documentGroupController.renameGroupFilename(CASE_ID, GROUP_ID,
                request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        verify(documentGroupService).renameMergedDocumentFilename(GROUP_ID, "new-filename.pdf");
    }

    @Test
    void renameGroupFilename_shouldReturnBadRequestForUnclassifiedGroup() {
        // Given
        RenameGroupRequest request = new RenameGroupRequest();
        request.setFilename("new-filename.pdf");

        when(documentGroupService.renameMergedDocumentFilename(GROUP_ID, "new-filename.pdf"))
            .thenThrow(new IllegalStateException("Cannot rename unclassified group"));

        // When
        ResponseEntity<DocumentGroupResponse> response = documentGroupController.renameGroupFilename(CASE_ID, GROUP_ID,
                request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void renameGroupDisplayName_shouldUpdateDisplayName() {
        // Given
        RenameGroupDisplayNameRequest request = new RenameGroupDisplayNameRequest();
        request.setDisplayName("Custom-Display-Name.pdf");

        DocumentGroup updatedGroup = createGroupWithName("Financial Documents",
                DocumentType.DocumentCategory.FINANCIAL);
        updatedGroup.setUserCustomName("Custom-Display-Name.pdf");
        when(documentGroupService.renameGroupDisplayName(GROUP_ID, "Custom-Display-Name.pdf")).thenReturn(updatedGroup);
        when(pageGroupMappingRepository.findVisibleMappingsForDisplayByGroupIds(anyList()))
            .thenReturn(Collections.emptyList());

        // When
        ResponseEntity<DocumentGroupResponse> response = documentGroupController.renameGroupDisplayName(CASE_ID,
                GROUP_ID, request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(documentGroupService).renameGroupDisplayName(GROUP_ID, "Custom-Display-Name.pdf");
    }

    @Test
    void renameGroupDisplayName_shouldReturnBadRequestForInvalidName() {
        // Given
        RenameGroupDisplayNameRequest request = new RenameGroupDisplayNameRequest();
        request.setDisplayName("");

        when(documentGroupService.renameGroupDisplayName(GROUP_ID, ""))
            .thenThrow(new IllegalArgumentException("Display name cannot be empty"));

        // When
        ResponseEntity<DocumentGroupResponse> response = documentGroupController.renameGroupDisplayName(CASE_ID,
                GROUP_ID, request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void revertGroupDisplayName_shouldRevertToDefault() {
        // Given
        DocumentGroup revertedGroup = createGroupWithName("Financial Documents",
                DocumentType.DocumentCategory.FINANCIAL);
        when(documentGroupService.revertGroupDisplayName(GROUP_ID)).thenReturn(revertedGroup);
        when(pageGroupMappingRepository.findVisibleMappingsForDisplayByGroupIds(anyList()))
            .thenReturn(Collections.emptyList());

        // When
        ResponseEntity<DocumentGroupResponse> response = documentGroupController.revertGroupDisplayName(CASE_ID,
                GROUP_ID);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(documentGroupService).revertGroupDisplayName(GROUP_ID);
    }

    // ========================================================================
    // Append and Multi-Select Merge Tests
    // ========================================================================

    @Test
    void appendGroupToGroup_shouldAppendSingleSourceGroup() {
        // Given
        List<String> sourceGroupIds = List.of("source-group-id");
        AppendGroupRequest request = AppendGroupRequest.builder().sourceGroupIds(sourceGroupIds).build();

        when(documentGroupRepository.existsByIdAndLegalCaseId(GROUP_ID, CASE_ID)).thenReturn(true);

        AppendPagesResponse mockResponse = AppendPagesResponse.builder()
            .groupId(GROUP_ID)
            .appendedCount(3)
            .totalPages(10)
            .sourceGroupIds(sourceGroupIds)
            .status("PENDING_REVIEW")
            .build();
        when(documentGroupService.appendGroupToGroup(GROUP_ID, sourceGroupIds, null)).thenReturn(mockResponse);

        // When
        ResponseEntity<AppendPagesResponse> response = documentGroupController.appendGroupToGroup(CASE_ID, GROUP_ID,
                request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getAppendedCount()).isEqualTo(3);
        assertThat(response.getBody().getSourceGroupIds()).isEqualTo(sourceGroupIds);
    }

    @Test
    void appendGroupToGroup_shouldAppendMultipleSourceGroups() {
        // Given
        List<String> sourceGroupIds = List.of("source-1", "source-2", "source-3");
        AppendGroupRequest request = AppendGroupRequest.builder().sourceGroupIds(sourceGroupIds).build();

        when(documentGroupRepository.existsByIdAndLegalCaseId(GROUP_ID, CASE_ID)).thenReturn(true);

        AppendPagesResponse mockResponse = AppendPagesResponse.builder()
            .groupId(GROUP_ID)
            .appendedCount(9)
            .totalPages(15)
            .sourceGroupIds(sourceGroupIds)
            .status("PENDING_REVIEW")
            .build();
        when(documentGroupService.appendGroupToGroup(GROUP_ID, sourceGroupIds, null)).thenReturn(mockResponse);

        // When
        ResponseEntity<AppendPagesResponse> response = documentGroupController.appendGroupToGroup(CASE_ID, GROUP_ID,
                request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getAppendedCount()).isEqualTo(9);
        assertThat(response.getBody().getSourceGroupIds()).hasSize(3);
    }

    @Test
    void appendGroupToGroup_shouldThrowWhenTargetGroupNotInCase() {
        // Given
        AppendGroupRequest request = AppendGroupRequest.builder().sourceGroupIds(List.of("source-group-id")).build();

        when(documentGroupRepository.existsByIdAndLegalCaseId(GROUP_ID, CASE_ID)).thenReturn(false);

        // When/Then
        assertThatThrownBy(() -> documentGroupController.appendGroupToGroup(CASE_ID, GROUP_ID, request))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void appendGroupToGroup_shouldPropagateServiceException() {
        // Given
        List<String> sourceGroupIds = List.of("source-group-id");
        AppendGroupRequest request = AppendGroupRequest.builder().sourceGroupIds(sourceGroupIds).build();

        when(documentGroupRepository.existsByIdAndLegalCaseId(GROUP_ID, CASE_ID)).thenReturn(true);
        when(documentGroupService.appendGroupToGroup(GROUP_ID, sourceGroupIds, null))
            .thenThrow(new IllegalStateException("Group is processing"));

        // When/Then — exception propagates to GlobalExceptionHandler
        assertThatThrownBy(() -> documentGroupController.appendGroupToGroup(CASE_ID, GROUP_ID, request))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Group is processing");
    }

    @Test
    void multiGroupCombine_shouldCreateCombinedGroupFromMultipleSources() {
        // Given
        List<String> sourceGroupIds = List.of("group-1", "group-2", "group-3");
        MultiSelectCombineRequest request = MultiSelectCombineRequest.builder()
            .sourceGroupIds(sourceGroupIds)
            .name("Combined Documents")
            .build();

        MultiSelectCombineResponse mockResponse = MultiSelectCombineResponse.builder()
            .groupId("new-combined-group-id")
            .groupName("Combined Documents")
            .pageCount(10)
            .sourceGroupIds(sourceGroupIds)
            .status("DRAFT")
            .build();
        when(documentGroupService.combineMultipleGroups(CASE_ID, request)).thenReturn(mockResponse);

        // When
        ResponseEntity<MultiSelectCombineResponse> response = documentGroupController.multiGroupCombine(CASE_ID,
                request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getGroupId()).isEqualTo("new-combined-group-id");
        assertThat(response.getBody().getGroupName()).isEqualTo("Combined Documents");
        assertThat(response.getBody().getSourceGroupIds()).hasSize(3);
    }

    @Test
    void multiGroupCombine_shouldCreateCombinedGroupFromSingleSource() {
        // Given
        List<String> sourceGroupIds = List.of("group-1");
        MultiSelectCombineRequest request = MultiSelectCombineRequest.builder().sourceGroupIds(sourceGroupIds).build();

        MultiSelectCombineResponse mockResponse = MultiSelectCombineResponse.builder()
            .groupId("new-combined-group-id")
            .groupName("Financial Documents (Copy)")
            .pageCount(5)
            .sourceGroupIds(sourceGroupIds)
            .status("DRAFT")
            .build();
        when(documentGroupService.combineMultipleGroups(CASE_ID, request)).thenReturn(mockResponse);

        // When
        ResponseEntity<MultiSelectCombineResponse> response = documentGroupController.multiGroupCombine(CASE_ID,
                request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getSourceGroupIds()).hasSize(1);
    }

    @Test
    void multiGroupCombine_shouldPropagateServiceException() {
        // Given
        List<String> sourceGroupIds = List.of("group-1", "group-2");
        MultiSelectCombineRequest request = MultiSelectCombineRequest.builder().sourceGroupIds(sourceGroupIds).build();

        when(documentGroupService.combineMultipleGroups(CASE_ID, request))
            .thenThrow(new IllegalStateException("Cannot combine from Unclassified group: group-2"));

        // When/Then — exception propagates to GlobalExceptionHandler
        assertThatThrownBy(() -> documentGroupController.multiGroupCombine(CASE_ID, request))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Unclassified");
    }

    // ========================================================================
    // Group Templates Tests
    // ========================================================================

    @Test
    void listGroupTemplates_shouldReturnTemplatesForVisaType() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);
        legalCase.setVisaType(VisaType.SKILLED_WORKER);
        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));

        // When
        ResponseEntity<?> response = documentGroupController.listGroupTemplates(CASE_ID);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
    }

    // ========================================================================
    // Page Query Tests
    // ========================================================================

    @Test
    void getPage_shouldReturnPageWhenFound() {
        // Given - pageId is now a mapping ID
        DocumentPage page = createPageWithStorage("physical-page-id");
        var group = createGroupWithName("Financial", DocumentType.DocumentCategory.FINANCIAL);
        var mapping = createMapping(page, group, 0);
        mapping.setId(PAGE_ID); // mapping ID is what frontend sends as pageId

        when(pageGroupMappingRepository.findByIdWithPageAndSourceDocument(PAGE_ID)).thenReturn(Optional.of(mapping));
        when(cachingStorageService.getFileDetailsWithCache(anyList())).thenReturn(Collections.emptyMap());

        // When
        ResponseEntity<PageThumbnailResponse> response = documentGroupController.getPage(CASE_ID, PAGE_ID);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getPageId()).isEqualTo(PAGE_ID); // mapping ID
        assertThat(response.getBody().getPhysicalPageId()).isEqualTo("physical-page-id");
    }

    @Test
    void getPage_shouldReturnNotFoundWhenPageMissing() {
        // Given - mapping not found
        when(pageGroupMappingRepository.findByIdWithPageAndSourceDocument(PAGE_ID)).thenReturn(Optional.empty());

        // When
        ResponseEntity<PageThumbnailResponse> response = documentGroupController.getPage(CASE_ID, PAGE_ID);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void listGroupPages_shouldReturnVisiblePagesWhenPlaceholdersExcluded() {
        // Given
        DocumentPage page1 = createPageWithStorage("page-1");
        DocumentPage page2 = createPageWithStorage("page-2");
        var group = createGroupWithName("Financial", DocumentType.DocumentCategory.FINANCIAL);
        var mapping1 = createMapping(page1, group, 0);
        var mapping2 = createMapping(page2, group, 1);

        when(pageGroupMappingRepository.findVisibleMappingsForDisplayByGroupIds(anyList()))
            .thenReturn(List.of(mapping1, mapping2));
        when(cachingStorageService.getFileDetailsWithCache(anyList())).thenReturn(Collections.emptyMap());

        // When
        ResponseEntity<List<PageThumbnailResponse>> response = documentGroupController.listGroupPages(CASE_ID, GROUP_ID,
                false);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).hasSize(2);
    }

    @Test
    void listGroupPages_shouldIncludePlaceholdersWhenRequested() {
        // Given
        DocumentPage normalPage = createPageWithStorage("page-1");
        DocumentPage movedOutPage = createPageWithStorage("page-2");
        var group = createGroupWithName("Financial", DocumentType.DocumentCategory.FINANCIAL);
        var mapping1 = createMapping(normalPage, group, 0);
        var mapping2 = createMapping(movedOutPage, group, 1);
        mapping2.setMoveStatus(PageMoveStatus.MOVED_OUT);

        when(pageGroupMappingRepository.findByGroupIdsWithSourceDocumentOrdered(anyList()))
            .thenReturn(List.of(mapping1, mapping2));
        when(cachingStorageService.getFileDetailsWithCache(anyList())).thenReturn(Collections.emptyMap());

        // When
        ResponseEntity<List<PageThumbnailResponse>> response = documentGroupController.listGroupPages(CASE_ID, GROUP_ID,
                true);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).hasSize(2);
    }

    @Test
    void listPagesByDocument_shouldReturnPagesForDocument() {
        // Given
        String documentId = "doc-123";
        DocumentPage page = createPageWithStorage(PAGE_ID);
        when(documentPageService.getPagesByDocumentWithSourceDocument(documentId)).thenReturn(List.of(page));
        when(cachingStorageService.getFileDetailsWithCache(anyList())).thenReturn(Collections.emptyMap());

        // When
        ResponseEntity<List<PageThumbnailResponse>> response = documentGroupController.listPagesByDocument(CASE_ID,
                documentId);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).hasSize(1);
    }

    // ========================================================================
    // Reorder Pages Tests (Additional)
    // ========================================================================

    @Test
    void reorderPages_shouldUsePathGroupIdAsDefaultWhenTargetNotSpecified() {
        // Given
        when(documentGroupRepository.existsByIdAndLegalCaseId(GROUP_ID, CASE_ID)).thenReturn(true);
        when(pageGroupMappingRepository.countByIdInAndCaseId(List.of(PAGE_ID), CASE_ID)).thenReturn(1L);

        // Request without targetGroupId - should use path groupId as default
        PageReorderRequest request = PageReorderRequest.builder()
            .pageOrders(List.of(PageReorderRequest.PageOrder.builder()
                .pageId(PAGE_ID)
                .targetGroupId(null) // No target specified
                .newOrderIndex(5)
                .build()))
            .build();

        // When
        documentGroupController.reorderPages(CASE_ID, GROUP_ID, request);

        // Then
        ArgumentCaptor<List<DocumentPageService.PageMoveUpdate>> captor = ArgumentCaptor.forClass(List.class);
        verify(documentPageService).reorderAndMovePages(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        // Should use GROUP_ID (from path) as default targetGroupId
        assertThat(captor.getValue().get(0).targetGroupId()).isEqualTo(GROUP_ID);
    }

    // ========================================================================
    // Cross-Group Page Move Round-Trip Tests
    // ========================================================================

    @Test
    void reorderPages_shouldMovePageFromGroupAToGroupB() {
        // Given: Group A (MERGED status) has a page, Group B (DRAFT status) is empty
        String groupAId = "group-a-id";
        String groupBId = "group-b-id";
        String pageAId = "page-a-id";

        when(documentGroupRepository.existsByIdAndLegalCaseId(groupAId, CASE_ID)).thenReturn(true);
        when(pageGroupMappingRepository.countByIdInAndCaseId(List.of(pageAId), CASE_ID)).thenReturn(1L);
        when(documentGroupRepository.countByIdInAndCaseId(List.of(groupBId), CASE_ID)).thenReturn(1L);

        // Request: Move page from group A to group B at index 0
        PageReorderRequest request = PageReorderRequest.builder()
            .pageOrders(List.of(buildOrder(pageAId, groupBId, 0)))
            .build();

        // When
        ResponseEntity<Void> response = documentGroupController.reorderPages(CASE_ID, groupAId, request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // Verify service is called with correct parameters
        ArgumentCaptor<List<DocumentPageService.PageMoveUpdate>> captor = ArgumentCaptor.forClass(List.class);
        verify(documentPageService).reorderAndMovePages(captor.capture());

        List<DocumentPageService.PageMoveUpdate> updates = captor.getValue();
        assertThat(updates).hasSize(1);
        assertThat(updates.get(0).pageId()).isEqualTo(pageAId);
        assertThat(updates.get(0).targetGroupId()).isEqualTo(groupBId);
        assertThat(updates.get(0).newOrderIndex()).isEqualTo(0);
    }

    @Test
    void reorderPages_shouldMovePageFromGroupBBackToGroupA_RoundTrip() {
        // Given: Page was previously in group A, now in group B, moving back to A
        String groupAId = "group-a-id";
        String groupBId = "group-b-id";
        String pageAId = "page-a-id";

        when(documentGroupRepository.existsByIdAndLegalCaseId(groupBId, CASE_ID)).thenReturn(true);
        when(pageGroupMappingRepository.countByIdInAndCaseId(List.of(pageAId), CASE_ID)).thenReturn(1L);
        when(documentGroupRepository.countByIdInAndCaseId(List.of(groupAId), CASE_ID)).thenReturn(1L);

        // Request: Move page from group B back to group A at index 0
        PageReorderRequest request = PageReorderRequest.builder()
            .pageOrders(List.of(buildOrder(pageAId, groupAId, 0)))
            .build();

        // When
        ResponseEntity<Void> response = documentGroupController.reorderPages(CASE_ID, groupBId, request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // Verify service is called with correct parameters for round-trip
        ArgumentCaptor<List<DocumentPageService.PageMoveUpdate>> captor = ArgumentCaptor.forClass(List.class);
        verify(documentPageService).reorderAndMovePages(captor.capture());

        List<DocumentPageService.PageMoveUpdate> updates = captor.getValue();
        assertThat(updates).hasSize(1);
        assertThat(updates.get(0).pageId()).isEqualTo(pageAId);
        assertThat(updates.get(0).targetGroupId()).isEqualTo(groupAId);
        assertThat(updates.get(0).newOrderIndex()).isEqualTo(0);
    }

    @Test
    void reorderPages_shouldHandleMultiplePagesCrossGroupMoveAndRoundTrip() {
        // Given: Multiple pages being moved between groups
        String groupAId = "group-a-id";
        String groupBId = "group-b-id";
        String page1Id = "page-1-id";
        String page2Id = "page-2-id";

        when(documentGroupRepository.existsByIdAndLegalCaseId(groupAId, CASE_ID)).thenReturn(true);
        when(pageGroupMappingRepository.countByIdInAndCaseId(List.of(page1Id, page2Id), CASE_ID)).thenReturn(2L);
        // 2 unique target groups (groupA and groupB), so count returns 2
        when(documentGroupRepository.countByIdInAndCaseId(anyList(), eq(CASE_ID))).thenReturn(2L);

        // Request: Move page1 to group B, move page2 back to group A (round-trip)
        PageReorderRequest request = PageReorderRequest.builder()
            .pageOrders(List.of(buildOrder(page1Id, groupBId, 0), buildOrder(page2Id, groupAId, 1)))
            .build();

        // When
        ResponseEntity<Void> response = documentGroupController.reorderPages(CASE_ID, groupAId, request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ArgumentCaptor<List<DocumentPageService.PageMoveUpdate>> captor = ArgumentCaptor.forClass(List.class);
        verify(documentPageService).reorderAndMovePages(captor.capture());

        List<DocumentPageService.PageMoveUpdate> updates = captor.getValue();
        assertThat(updates).hasSize(2);

        // Verify both page moves are captured
        assertThat(updates).extracting(DocumentPageService.PageMoveUpdate::pageId)
            .containsExactlyInAnyOrder(page1Id, page2Id);
    }

    // ========================================================================
    // Helper Methods
    // ========================================================================

    private DocumentGroup createGroupWithName(String name, DocumentType.DocumentCategory category) {
        var legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        var group = new DocumentGroup();
        group.setId(name + "-id");
        group.setLegalCase(legalCase);
        group.setGroupName(name);
        group.setConfirmedCategory(category);
        group.setStatus(DocumentGroup.GroupStatus.DRAFT);
        group.setCreatedAt(java.time.LocalDateTime.now());
        return group;
    }

    private PageReorderRequest.PageOrder buildOrder(String pageId, String targetGroupId, int newIndex) {
        return PageReorderRequest.PageOrder.builder()
            .pageId(pageId)
            .targetGroupId(targetGroupId)
            .newOrderIndex(newIndex)
            .build();
    }

    private DocumentPage createPage(String pageId) {
        var legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        var group = new DocumentGroup();
        group.setId(GROUP_ID);
        group.setLegalCase(legalCase);

        var page = new DocumentPage();
        page.setId(pageId);
        page.setAssignedGroup(group);
        page.setPageIndex(0);
        page.setGroupOrderIndex(0);
        page.setMoveStatus(PageMoveStatus.NONE);
        return page;
    }

    private DocumentPage createPageWithStorage(String pageId) {
        var page = createPage(pageId);
        page.setStorageId("storage-" + pageId);
        page.setThumbnailStorageId("thumbnail-" + pageId);
        return page;
    }

    private PageGroupMapping createMapping(DocumentPage page, DocumentGroup group, int orderIndex) {
        return PageGroupMapping.builder()
            .id("mapping-" + page.getId())
            .page(page)
            .group(group)
            .orderIndex(orderIndex)
            .isPrimary(true)
            .moveStatus(PageMoveStatus.NONE)
            .workspaceId("workspace-id")
            .build();
    }

}
