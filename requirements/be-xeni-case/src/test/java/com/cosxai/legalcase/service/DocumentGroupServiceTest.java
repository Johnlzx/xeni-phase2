package com.cosxai.legalcase.service;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.domain.DocumentGroup.OrderSuggestion;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.dto.documentpage.AppendPagesResponse;
import com.cosxai.legalcase.dto.documentpage.MultiSelectCombineRequest;
import com.cosxai.legalcase.dto.documentpage.MultiSelectCombineResponse;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class DocumentGroupServiceTest {

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private DocumentPageRepository documentPageRepository;

    @Mock
    private PageGroupMappingRepository pageGroupMappingRepository;

    @Mock
    private LegalCaseRepository legalCaseRepository;

    @Mock
    private DocumentPageService documentPageService;

    @Mock
    private PdfMergeService pdfMergeService;

    @Mock
    private StorageClient storageClient;

    private DocumentGroupService documentGroupService;

    private static final String CASE_ID = "test-case-id";

    private static final String GROUP_ID = "test-group-id";

    private static final String DOC_ID_1 = "doc-1";

    private static final String DOC_ID_2 = "doc-2";

    private static final String PAGE_ID_1 = "page-1";

    private static final String PAGE_ID_2 = "page-2";

    @BeforeEach
    void setUp() {
        documentGroupService = new DocumentGroupService(documentGroupRepository, documentPageRepository,
                pageGroupMappingRepository, legalCaseRepository, documentPageService, pdfMergeService, storageClient);
    }

    @Test
    void createGroup_shouldCreateAndSaveGroup_whenCaseExists() {
        // Given
        LegalCase legalCase = new LegalCase();
        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(invocation -> {
            DocumentGroup group = invocation.getArgument(0);
            group.setId(GROUP_ID);
            return group;
        });

        List<OrderSuggestion> suggestedOrder = List
            .of(OrderSuggestion.builder().documentId(DOC_ID_1).position(1).reasoning("First document").build());

        // When
        DocumentGroup result = documentGroupService.createGroup(CASE_ID, "Bank Statements",
                DocumentType.DocumentCategory.ACCOMMODATION, null, 0.9, "Financial documents", true,
                "Sequential statements", suggestedOrder);

        // Then
        assertThat(result.getId()).isEqualTo(GROUP_ID);
        assertThat(result.getGroupName()).isEqualTo("Bank_Statements");
        assertThat(result.getSuggestedCategory()).isEqualTo(DocumentType.DocumentCategory.ACCOMMODATION);
        assertThat(result.getClassificationConfidence()).isEqualTo(0.9);
        assertThat(result.getMergeRecommended()).isTrue();
        assertThat(result.getStatus()).isEqualTo(GroupStatus.DRAFT);

        verify(documentGroupRepository).save(any(DocumentGroup.class));
    }

    @Test
    void createGroup_shouldThrowException_whenCaseNotFound() {
        // Given
        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> documentGroupService.createGroup(CASE_ID, "Test",
                DocumentType.DocumentCategory.ADDITIONAL, null, 0.5, null, false, null, null))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void confirmGroup_shouldUpdateGroup_whenGroupIsDraft() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .status(GroupStatus.DRAFT)
            .legalCase(legalCase)
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .build();
        group.setPages(new ArrayList<>());

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentGroupRepository.save(any(DocumentGroup.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        // When
        DocumentGroup result = documentGroupService.confirmGroup(GROUP_ID, DocumentType.DocumentCategory.IDENTITY,
                false, List.of(DOC_ID_2, DOC_ID_1));

        // Then - confirmGroup sets category and order but doesn't change status
        assertThat(result.getConfirmedCategory()).isEqualTo(DocumentType.DocumentCategory.IDENTITY);
        assertThat(result.getIsEvidenceOnly()).isFalse();
        assertThat(result.getConfirmedOrder()).containsExactly(DOC_ID_2, DOC_ID_1);

        verify(documentGroupRepository).save(group);
    }

    @Test
    void confirmGroup_shouldThrowException_whenGroupIsProcessing() {
        // Given - PROCESSING status should block confirmation (operation in progress)
        DocumentGroup group = DocumentGroup.builder().id(GROUP_ID).status(GroupStatus.PROCESSING).build();
        group.setPages(new ArrayList<>());

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));

        // When & Then
        assertThatThrownBy(() -> documentGroupService.confirmGroup(GROUP_ID, DocumentType.DocumentCategory.IDENTITY,
                false, List.of(DOC_ID_1)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("cannot confirm while in progress");
    }

    @Test
    void confirmGroup_shouldAllowFromPendingReview() {
        // Given - PENDING_REVIEW is the status from pre-classification
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .status(GroupStatus.PENDING_REVIEW)
            .legalCase(legalCase)
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .build();
        group.setPages(new ArrayList<>());

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        DocumentGroup result = documentGroupService.confirmGroup(GROUP_ID, null, false, null);

        // Then - should succeed and use suggested category as default
        assertThat(result.getConfirmedCategory()).isEqualTo(DocumentType.DocumentCategory.IDENTITY);
    }

    @Test
    void confirmGroup_shouldAllowRetryFromMerged() {
        // Given - MERGED status should allow re-confirmation (retry after failure)
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .status(GroupStatus.MERGED)
            .legalCase(legalCase)
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();
        group.setPages(new ArrayList<>());

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        DocumentGroup result = documentGroupService.confirmGroup(GROUP_ID, null, false, null);

        // Then - Uses suggested category when no override provided
        assertThat(result.getConfirmedCategory()).isEqualTo(DocumentType.DocumentCategory.FINANCIAL);
    }

    @Test
    void setMergedDocument_shouldDelegateToRepository() {
        // Given
        String mergedDocId = "merged-doc-id";

        // When
        documentGroupService.setMergedDocument(GROUP_ID, mergedDocId);

        // Then
        verify(documentGroupRepository).setMergedDocument(GROUP_ID, mergedDocId);
    }

    @Test
    void updateStatus_shouldDelegateToRepository() {
        // When
        documentGroupService.updateStatus(GROUP_ID, GroupStatus.PROCESSING);

        // Then
        verify(documentGroupRepository).updateStatus(GROUP_ID, GroupStatus.PROCESSING);
    }

    @Test
    void findById_shouldDelegateToRepository() {
        // When
        documentGroupService.findById(GROUP_ID);

        // Then
        verify(documentGroupRepository).findById(GROUP_ID);
    }

    @Test
    void findByCaseId_shouldDelegateToRepository() {
        // When
        documentGroupService.findByCaseId(CASE_ID);

        // Then
        verify(documentGroupRepository).findByCaseId(CASE_ID);
    }

    @Test
    void countDraftGroupsByCaseId_shouldDelegateToRepository() {
        // Given
        when(documentGroupRepository.countByCaseIdAndStatus(CASE_ID, GroupStatus.DRAFT)).thenReturn(5L);

        // When
        long count = documentGroupService.countDraftGroupsByCaseId(CASE_ID);

        // Then
        assertThat(count).isEqualTo(5L);
        verify(documentGroupRepository).countByCaseIdAndStatus(CASE_ID, GroupStatus.DRAFT);
    }

    @Test
    void renameMergedDocumentFilename_shouldUpdateFilename_whenFilenameIsValid() {
        // Given
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Financial_Documents")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();
        String validFilename = "financial-documents_2026.pdf";

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentGroupRepository.save(any(DocumentGroup.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        // When
        DocumentGroup result = documentGroupService.renameMergedDocumentFilename(GROUP_ID, validFilename);

        // Then
        assertThat(result.getMergedDocumentFilename()).isEqualTo(validFilename);
        verify(documentGroupRepository).save(group);
    }

    @Test
    void renameMergedDocumentFilename_shouldAcceptMixedCaseFilename() {
        // Given
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Financial_Documents")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentGroupRepository.save(any(DocumentGroup.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        // When / Then - all mixed-case variants should be accepted
        List<String> validMixedCaseFilenames = List.of("Financial-Documents.pdf", "FINANCIAL-DOCUMENTS.PDF",
                "Financial-Documents.PDF", "bank-Statement_2026.Pdf");

        validMixedCaseFilenames.forEach(filename -> {
            DocumentGroup result = documentGroupService.renameMergedDocumentFilename(GROUP_ID, filename);
            assertThat(result.getMergedDocumentFilename()).isEqualTo(filename);
        });
    }

    @Test
    void renameMergedDocumentFilename_shouldAcceptFilenameWithSpaces() {
        // Given
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Financial_Documents")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentGroupRepository.save(any(DocumentGroup.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        // When / Then - filenames with spaces should be accepted
        List<String> validSpaceFilenames = List.of("financial documents.pdf", "Bank Statements Jan 2025.pdf",
                "my file.pdf", "Financial Documents 2026.pdf");

        validSpaceFilenames.forEach(filename -> {
            DocumentGroup result = documentGroupService.renameMergedDocumentFilename(GROUP_ID, filename);
            assertThat(result.getMergedDocumentFilename()).isEqualTo(filename);
        });
    }

    @Test
    void renameMergedDocumentFilename_shouldAllow255CharacterFilename() {
        // Given: 251 + ".pdf" = 255
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Financial_Documents")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();
        String maxLengthFilename = "a".repeat(251) + ".pdf";

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(documentGroupRepository.save(any(DocumentGroup.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        // When
        DocumentGroup result = documentGroupService.renameMergedDocumentFilename(GROUP_ID, maxLengthFilename);

        // Then
        assertThat(result.getMergedDocumentFilename()).isEqualTo(maxLengthFilename);
    }

    @Test
    void renameMergedDocumentFilename_shouldThrowException_whenFilenameFormatIsInvalid() {
        // Given
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Financial_Documents")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));

        List<String> invalidFilenames = List.of("financial-documents", // missing .pdf
                "financial  documents.pdf", // consecutive spaces not allowed
                "financial__documents.pdf", // consecutive separators not allowed
                "financial--documents.pdf", // consecutive separators not allowed
                ".financial-documents.pdf", // starts with dot before extension
                "-financial-documents.pdf", // starts with separator
                " financial-documents.pdf", // starts with space
                "financial-documents-.pdf", // ends with separator before extension
                "financial-documents .pdf", // ends with space before extension
                "financial.documents.pdf", // extra dot not allowed
                "a".repeat(252) + ".pdf" // length 256
        );

        // When / Then
        invalidFilenames.forEach(filename -> assertThatThrownBy(
                () -> documentGroupService.renameMergedDocumentFilename(GROUP_ID, filename))
            .isInstanceOf(IllegalArgumentException.class));

        verify(documentGroupRepository, never()).save(any(DocumentGroup.class));
    }

    // ========== deleteGroup Tests ==========

    @Test
    void deleteGroup_shouldDeleteEmptyGroup() {
        // Given
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();
        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_ID)).thenReturn(0L);

        // When
        documentGroupService.deleteGroup(GROUP_ID);

        // Then
        verify(pageGroupMappingRepository).deleteByGroup_Id(GROUP_ID);
        verify(documentGroupRepository).softDeleteById(GROUP_ID);
    }

    @Test
    void deleteGroup_shouldDeleteGroupWithOnlyMovedOutMappings() {
        // Given - group has only MOVED_OUT mappings (visible count is 0)
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Source Group")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();
        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_ID)).thenReturn(0L);
        when(pageGroupMappingRepository.confirmPendingMappingsFromSourceGroup(GROUP_ID)).thenReturn(1);

        // When
        documentGroupService.deleteGroup(GROUP_ID);

        // Then
        verify(pageGroupMappingRepository).confirmPendingMappingsFromSourceGroup(GROUP_ID);
        verify(pageGroupMappingRepository).deleteByGroup_Id(GROUP_ID);
        verify(documentGroupRepository).softDeleteById(GROUP_ID);
    }

    @Test
    void deleteGroup_shouldThrowException_whenGroupHasVisibleMappings() {
        // Given - group has visible mappings (NONE or PENDING_IN status)
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();
        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_ID)).thenReturn(1L);

        // When & Then
        assertThatThrownBy(() -> documentGroupService.deleteGroup(GROUP_ID)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("visible pages");
    }

    @Test
    void deleteGroup_shouldThrowException_whenGroupHasPendingInMappings() {
        // Given - group has PENDING_IN mappings (visible count > 0)
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();
        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_ID)).thenReturn(2L);

        // When & Then
        assertThatThrownBy(() -> documentGroupService.deleteGroup(GROUP_ID)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("visible pages");
    }

    @Test
    void deleteGroup_shouldThrowException_forUnclassifiedGroup() {
        // Given - Unclassified groups cannot be deleted
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Unclassified")
            .suggestedCategory(DocumentType.DocumentCategory.UNCLASSIFIED)
            .isUnclassified(true)
            .build();
        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));

        // When & Then
        assertThatThrownBy(() -> documentGroupService.deleteGroup(GROUP_ID)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Unclassified group");
    }

    @Test
    void deleteGroup_shouldAllowMixedMovedOutAndVisibleMappings_toFail() {
        // Given - group has both MOVED_OUT and visible mappings
        // Mapping-based: visible count is 1 (one NONE mapping, MOVED_OUT mappings are
        // excluded)
        DocumentGroup group = DocumentGroup.builder()
            .id(GROUP_ID)
            .groupName("Test Group")
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .build();
        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));
        when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_ID)).thenReturn(1L);

        // When & Then - should fail because there's still a visible mapping
        assertThatThrownBy(() -> documentGroupService.deleteGroup(GROUP_ID)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("1 visible pages");
    }

    @Test
    void combineMultipleGroups_shouldDeduplicateSourceGroupIds() {
        // Given — duplicate IDs should be silently deduped, not rejected
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group1 = buildGroup("group-1", legalCase, "ws-1");
        DocumentPage page1 = buildPage("page-1");

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(documentGroupRepository.findById("group-1")).thenReturn(Optional.of(group1));
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(invocation -> {
            DocumentGroup saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId("combined-group-id");
            }
            saved.setWorkspaceId("ws-1");
            return saved;
        });
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("group-1"))
            .thenReturn(List.of(buildMapping(group1, page1, 0)));

        MultiSelectCombineRequest request = MultiSelectCombineRequest.builder()
            .sourceGroupIds(List.of("group-1", "group-1"))
            .build();

        // When
        MultiSelectCombineResponse response = documentGroupService.combineMultipleGroups(CASE_ID, request);

        // Then — deduped to single group, single page
        assertThat(response.getSourceGroupIds()).containsExactly("group-1");
        assertThat(response.getPageCount()).isEqualTo(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void combineMultipleGroups_shouldUseMappingsAndPreserveDefaultOrder() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group1 = buildGroup("group-1", legalCase, "ws-1");
        DocumentGroup group2 = buildGroup("group-2", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");
        DocumentPage page2 = buildPage("page-2");
        DocumentPage page3 = buildPage("page-3");

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(documentGroupRepository.findById("group-1")).thenReturn(Optional.of(group1));
        when(documentGroupRepository.findById("group-2")).thenReturn(Optional.of(group2));
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(invocation -> {
            DocumentGroup saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId("combined-group-id");
            }
            saved.setWorkspaceId("ws-1");
            return saved;
        });

        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("group-1"))
            .thenReturn(List.of(buildMapping(group1, page1, 0), buildMapping(group1, page2, 1)));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("group-2"))
            .thenReturn(List.of(buildMapping(group2, page2, 0), buildMapping(group2, page3, 1)));

        MultiSelectCombineRequest request = MultiSelectCombineRequest.builder()
            .sourceGroupIds(List.of("group-1", "group-2"))
            .build();

        // When
        documentGroupService.combineMultipleGroups(CASE_ID, request);

        // Then - page-2 appears in both groups, so it appears twice (duplicates allowed)
        ArgumentCaptor<List<PageGroupMapping>> captor = ArgumentCaptor.forClass(List.class);
        verify(pageGroupMappingRepository).saveAll(captor.capture());
        List<PageGroupMapping> savedMappings = captor.getValue();
        assertThat(savedMappings).extracting(m -> m.getPage().getId())
            .containsExactly("page-1", "page-2", "page-2", "page-3");
        assertThat(savedMappings).extracting(PageGroupMapping::getOrderIndex).containsExactly(0, 1, 2, 3);
    }

    @Test
    void combineMultipleGroups_shouldThrowException_whenTotalPagesExceedLimit() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group1 = buildGroup("group-1", legalCase, "ws-1");
        DocumentGroup group2 = buildGroup("group-2", legalCase, "ws-1");

        List<PageGroupMapping> group1Mappings = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            group1Mappings.add(buildMapping(group1, buildPage("g1-page-" + i), i));
        }

        List<PageGroupMapping> group2Mappings = new ArrayList<>();
        for (int i = 0; i < 41; i++) {
            group2Mappings.add(buildMapping(group2, buildPage("g2-page-" + i), i));
        }

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(documentGroupRepository.findById("group-1")).thenReturn(Optional.of(group1));
        when(documentGroupRepository.findById("group-2")).thenReturn(Optional.of(group2));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("group-1")).thenReturn(group1Mappings);
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("group-2")).thenReturn(group2Mappings);

        MultiSelectCombineRequest request = MultiSelectCombineRequest.builder()
            .sourceGroupIds(List.of("group-1", "group-2"))
            .build();

        // When & Then
        assertThatThrownBy(() -> documentGroupService.combineMultipleGroups(CASE_ID, request))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Let's keep it under 100. The current selection exceeds our single-merge capacity.");

        verify(documentGroupRepository, never()).save(any(DocumentGroup.class));
        verify(pageGroupMappingRepository, never()).saveAll(any());
    }

    @Test
    void combineMultipleGroups_shouldAllowWhenTotalPagesEqualsLimit() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group1 = buildGroup("group-1", legalCase, "ws-1");
        DocumentGroup group2 = buildGroup("group-2", legalCase, "ws-1");

        List<PageGroupMapping> group1Mappings = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            group1Mappings.add(buildMapping(group1, buildPage("g1-page-" + i), i));
        }

        List<PageGroupMapping> group2Mappings = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            group2Mappings.add(buildMapping(group2, buildPage("g2-page-" + i), i));
        }

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(documentGroupRepository.findById("group-1")).thenReturn(Optional.of(group1));
        when(documentGroupRepository.findById("group-2")).thenReturn(Optional.of(group2));
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(invocation -> {
            DocumentGroup saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId("combined-group-id");
            }
            saved.setWorkspaceId("ws-1");
            return saved;
        });
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("group-1")).thenReturn(group1Mappings);
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("group-2")).thenReturn(group2Mappings);

        MultiSelectCombineRequest request = MultiSelectCombineRequest.builder()
            .sourceGroupIds(List.of("group-1", "group-2"))
            .build();

        // When
        MultiSelectCombineResponse response = documentGroupService.combineMultipleGroups(CASE_ID, request);

        // Then
        assertThat(response.getPageCount()).isEqualTo(100);
        verify(documentGroupRepository).save(any(DocumentGroup.class));
        verify(pageGroupMappingRepository).saveAll(any());
    }

    @Test
    void validateGroupPageCapacity_shouldSkipLimit_forUnclassifiedGroup() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup unclassifiedGroup = DocumentGroup.builder()
            .id("unclassified-group")
            .legalCase(legalCase)
            .suggestedCategory(DocumentType.DocumentCategory.UNCLASSIFIED)
            .isUnclassified(true)
            .build();

        when(documentGroupRepository.findById("unclassified-group")).thenReturn(Optional.of(unclassifiedGroup));

        // When / Then
        documentGroupService.validateGroupPageCapacity("unclassified-group", 999, "append pages");
        verify(pageGroupMappingRepository, never()).countVisibleByGroupId(any());
    }

    // ========== appendGroupToGroup Tests ==========

    @Test
    void appendGroupToGroup_shouldAppendPagesFromSourceGroupToTarget() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");
        DocumentPage page2 = buildPage("page-2");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group"))
            .thenReturn(List.of(buildMapping(sourceGroup, page1, 0), buildMapping(sourceGroup, page2, 1)));
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(-1));
        when(pageGroupMappingRepository.countByGroup_Id("target-group")).thenReturn(2L);
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-group"), null);

        // Then
        assertThat(response.getAppendedCount()).isEqualTo(2);
        assertThat(response.getTotalPages()).isEqualTo(2);
        assertThat(response.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW.name());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PageGroupMapping>> captor = ArgumentCaptor.forClass(List.class);
        verify(pageGroupMappingRepository).saveAll(captor.capture());
        List<PageGroupMapping> savedMappings = captor.getValue();
        assertThat(savedMappings).hasSize(2);
        assertThat(savedMappings).extracting(m -> m.getPage().getId()).containsExactly("page-1", "page-2");
        assertThat(savedMappings).extracting(PageGroupMapping::getOrderIndex).containsExactly(0, 1);
        assertThat(savedMappings).allMatch(m -> Boolean.FALSE.equals(m.getIsPrimary()));
    }

    @Test
    void appendGroupToGroup_shouldUseMappingsNotLegacyAssignedGroup() {
        // Given - pages exist in PageGroupMapping but NOT in legacy assignedGroup FK
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");
        // page1 has NO assignedGroup set (legacy field is null) — only exists via mapping

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group"))
            .thenReturn(List.of(buildMapping(sourceGroup, page1, 0)));
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(-1));
        when(pageGroupMappingRepository.countByGroup_Id("target-group")).thenReturn(1L);
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-group"), null);

        // Then - should find page via mapping, not via legacy assignedGroup
        assertThat(response.getAppendedCount()).isEqualTo(1);
        assertThat(response.getTotalPages()).isEqualTo(1);
    }

    @Test
    void appendGroupToGroup_shouldAllowDuplicatePages() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");
        DocumentPage page2 = buildPage("page-2");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group"))
            .thenReturn(List.of(buildMapping(sourceGroup, page1, 0), buildMapping(sourceGroup, page2, 1)));
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(2));
        when(pageGroupMappingRepository.countByGroup_Id("target-group")).thenReturn(5L);
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-group"), null);

        // Then - both pages should be appended even if page-1 already exists in target
        assertThat(response.getAppendedCount()).isEqualTo(2);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PageGroupMapping>> captor = ArgumentCaptor.forClass(List.class);
        verify(pageGroupMappingRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(m -> m.getPage().getId()).containsExactly("page-1", "page-2");
        assertThat(captor.getValue()).extracting(PageGroupMapping::getOrderIndex).containsExactly(3, 4);
    }

    @Test
    void appendGroupToGroup_shouldReturnZeroWhenSourceHasNoVisiblePages() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        targetGroup.setTotalPages(3);
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group")).thenReturn(List.of());

        // When
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-group"), null);

        // Then
        assertThat(response.getAppendedCount()).isEqualTo(0);
        assertThat(response.getTotalPages()).isEqualTo(3);
    }

    @Test
    void appendGroupToGroup_shouldRejectWhenBothFieldsEmpty() {
        // When & Then — both null
        assertThatThrownBy(() -> documentGroupService.appendGroupToGroup("target-group", null, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Either sourceGroupIds or pageIds must be provided");

        // When & Then — both empty lists
        assertThatThrownBy(() -> documentGroupService.appendGroupToGroup("target-group", List.of(), List.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Either sourceGroupIds or pageIds must be provided");
    }

    @Test
    void appendGroupToGroup_shouldRejectAppendToSelf() {
        // When & Then — validation happens before any DB call
        assertThatThrownBy(() -> documentGroupService.appendGroupToGroup("group-1", List.of("group-1"), null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Cannot append a group to itself");
    }

    @Test
    @SuppressWarnings("unchecked")
    void appendGroupToGroup_shouldAppendPagesByMappingIdsWithoutSourceGroups() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        targetGroup.setStatus(GroupStatus.PENDING_REVIEW);
        targetGroup.setTotalPages(0);

        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");
        DocumentPage page1 = buildPage("page-1");
        DocumentPage page2 = buildPage("page-2");

        PageGroupMapping mapping1 = buildMappingWithId("mapping-1", sourceGroup, page1, 0);
        PageGroupMapping mapping2 = buildMappingWithId("mapping-2", sourceGroup, page2, 1);

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(pageGroupMappingRepository.findMappingsByIds(List.of("mapping-1", "mapping-2")))
            .thenReturn(List.of(mapping1, mapping2));
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(-1));
        when(pageGroupMappingRepository.countByGroup_Id("target-group")).thenReturn(2L);
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When - pageIds (mapping IDs) only, no sourceGroupIds
        var response = documentGroupService.appendGroupToGroup("target-group", null, List.of("mapping-1", "mapping-2"));

        // Then
        assertThat(response.getAppendedCount()).isEqualTo(2);
        // Even with null sourceGroupIds param, source groups are discovered from mappings
        assertThat(response.getSourceGroupIds()).containsExactly("source-group");

        ArgumentCaptor<List<PageGroupMapping>> captor = ArgumentCaptor.forClass(List.class);
        verify(pageGroupMappingRepository).saveAll(captor.capture());
        List<PageGroupMapping> savedMappings = captor.getValue();
        assertThat(savedMappings).hasSize(2);
        assertThat(savedMappings).extracting(m -> m.getPage().getId()).containsExactly("page-1", "page-2");
    }

    @Test
    void appendGroupToGroup_shouldRejectUnclassifiedTarget() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = DocumentGroup.builder()
            .id("unclassified-group")
            .legalCase(legalCase)
            .suggestedCategory(DocumentType.DocumentCategory.UNCLASSIFIED)
            .isUnclassified(true)
            .status(GroupStatus.DRAFT)
            .build();
        targetGroup.setWorkspaceId("ws-1");

        when(documentGroupRepository.findById("unclassified-group")).thenReturn(Optional.of(targetGroup));

        // When & Then
        assertThatThrownBy(
                () -> documentGroupService.appendGroupToGroup("unclassified-group", List.of("source-group"), null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Unclassified");
    }

    @Test
    void appendGroupToGroup_shouldRejectProcessingTarget() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        targetGroup.setStatus(GroupStatus.PROCESSING);

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));

        // When & Then
        assertThatThrownBy(() -> documentGroupService.appendGroupToGroup("target-group", List.of("source-group"), null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("PROCESSING");
    }

    @Test
    void appendGroupToGroup_shouldThrowException_whenTargetExceedsPageLimit() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");
        DocumentPage page2 = buildPage("page-2");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group"))
            .thenReturn(List.of(buildMapping(sourceGroup, page1, 0), buildMapping(sourceGroup, page2, 1)));
        when(pageGroupMappingRepository.countVisibleByGroupId("target-group")).thenReturn(99L);

        // When & Then
        assertThatThrownBy(() -> documentGroupService.appendGroupToGroup("target-group", List.of("source-group"), null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Let's keep it under 100. The current selection exceeds our single-merge capacity.");

        verify(pageGroupMappingRepository, never()).saveAll(any());
    }

    @Test
    void appendGroupToGroup_shouldAllowWhenTargetReachesPageLimitExactly() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");
        DocumentPage page2 = buildPage("page-2");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group"))
            .thenReturn(List.of(buildMapping(sourceGroup, page1, 0), buildMapping(sourceGroup, page2, 1)));
        when(pageGroupMappingRepository.countVisibleByGroupId("target-group")).thenReturn(98L, 100L);
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(97));
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-group"), null);

        // Then
        assertThat(response.getAppendedCount()).isEqualTo(2);
        assertThat(response.getTotalPages()).isEqualTo(100);
        verify(pageGroupMappingRepository).saveAll(any());
    }

    @Test
    void appendGroupToGroup_shouldAppendFromMultipleSources() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup source1 = buildGroup("source-1", legalCase, "ws-1");
        DocumentGroup source2 = buildGroup("source-2", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");
        DocumentPage page2 = buildPage("page-2");
        DocumentPage page3 = buildPage("page-3");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-1")).thenReturn(Optional.of(source1));
        when(documentGroupRepository.findById("source-2")).thenReturn(Optional.of(source2));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-1"))
            .thenReturn(List.of(buildMapping(source1, page1, 0)));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-2"))
            .thenReturn(List.of(buildMapping(source2, page2, 0), buildMapping(source2, page3, 1)));
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(0));
        when(pageGroupMappingRepository.countByGroup_Id("target-group")).thenReturn(4L);
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-1", "source-2"), null);

        // Then
        assertThat(response.getAppendedCount()).isEqualTo(3);
        assertThat(response.getTotalPages()).isEqualTo(4);
        assertThat(response.getSourceGroupIds()).containsExactly("source-1", "source-2");
    }

    @Test
    void appendGroupToGroup_shouldAppendOnlySpecificMappingsWhenPageIdsProvided() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");
        DocumentPage page2 = buildPage("page-2");
        DocumentPage page3 = buildPage("page-3");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group"))
            .thenReturn(List.of(buildMappingWithId("mapping-1", sourceGroup, page1, 0),
                    buildMappingWithId("mapping-2", sourceGroup, page2, 1),
                    buildMappingWithId("mapping-3", sourceGroup, page3, 2)));
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(-1));
        when(pageGroupMappingRepository.countByGroup_Id("target-group")).thenReturn(2L);
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When - only request mapping-1 and mapping-3 (pageIds are mapping IDs)
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-group"),
                List.of("mapping-1", "mapping-3"));

        // Then
        assertThat(response.getAppendedCount()).isEqualTo(2);
        assertThat(response.getSkippedCount()).isEqualTo(0);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PageGroupMapping>> captor = ArgumentCaptor.forClass(List.class);
        verify(pageGroupMappingRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(m -> m.getPage().getId()).containsExactly("page-1", "page-3");
    }

    @Test
    void appendGroupToGroup_shouldSkipMappingsNotInSourceWhenPageIdsProvided() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group"))
            .thenReturn(List.of(buildMappingWithId("mapping-1", sourceGroup, page1, 0)));
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(-1));
        when(pageGroupMappingRepository.countByGroup_Id("target-group")).thenReturn(1L);
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When - request mapping-1 (exists) and mapping-99 (not in source)
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-group"),
                List.of("mapping-1", "mapping-99"));

        // Then
        assertThat(response.getAppendedCount()).isEqualTo(1);
        assertThat(response.getSkippedCount()).isEqualTo(1); // mapping-99 not found in
                                                             // source
    }

    @Test
    void appendGroupToGroup_shouldReturnZeroWhenNoMappingIdsMatchInSource() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        targetGroup.setTotalPages(3);
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group"))
            .thenReturn(List.of(buildMappingWithId("mapping-1", sourceGroup, page1, 0)));

        // When - request only mapping-99 which doesn't exist in source
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-group"),
                List.of("mapping-99"));

        // Then
        assertThat(response.getAppendedCount()).isEqualTo(0);
        assertThat(response.getSkippedCount()).isEqualTo(1);
        assertThat(response.getTotalPages()).isEqualTo(3);
    }

    @Test
    void appendGroupToGroup_shouldDeduplicateMappingIds() {
        // Given
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group"))
            .thenReturn(List.of(buildMappingWithId("mapping-1", sourceGroup, page1, 0)));
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(-1));
        when(pageGroupMappingRepository.countByGroup_Id("target-group")).thenReturn(1L);
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When - request mapping-1 twice (duplicate in request)
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-group"),
                List.of("mapping-1", "mapping-1"));

        // Then - should deduplicate and only append once
        assertThat(response.getAppendedCount()).isEqualTo(1);
        assertThat(response.getSkippedCount()).isEqualTo(0);
    }

    @Test
    @SuppressWarnings("unchecked")
    void appendGroupToGroup_shouldAllowSamePageFromMultipleSources() {
        // Given - page-1 appears in both source groups
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup source1 = buildGroup("source-1", legalCase, "ws-1");
        DocumentGroup source2 = buildGroup("source-2", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-1")).thenReturn(Optional.of(source1));
        when(documentGroupRepository.findById("source-2")).thenReturn(Optional.of(source2));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-1"))
            .thenReturn(List.of(buildMapping(source1, page1, 0)));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-2"))
            .thenReturn(List.of(buildMapping(source2, page1, 0)));
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(-1));
        when(pageGroupMappingRepository.countByGroup_Id("target-group")).thenReturn(2L);
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-1", "source-2"), null);

        // Then - page-1 should appear twice (once from each source)
        assertThat(response.getAppendedCount()).isEqualTo(2);

        ArgumentCaptor<List<PageGroupMapping>> captor = ArgumentCaptor.forClass(List.class);
        verify(pageGroupMappingRepository).saveAll(captor.capture());
        List<PageGroupMapping> saved = captor.getValue();
        assertThat(saved).hasSize(2);
        assertThat(saved).extracting(m -> m.getPage().getId()).containsExactly("page-1", "page-1");
        assertThat(saved).extracting(PageGroupMapping::getOrderIndex).containsExactly(0, 1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void combineMultipleGroups_shouldAllowSamePageFromMultipleSources() {
        // Given - page-1 appears in all three source groups
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup group1 = buildGroup("group-1", legalCase, "ws-1");
        DocumentGroup group2 = buildGroup("group-2", legalCase, "ws-1");
        DocumentGroup group3 = buildGroup("group-3", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");

        when(legalCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(legalCase));
        when(documentGroupRepository.findById("group-1")).thenReturn(Optional.of(group1));
        when(documentGroupRepository.findById("group-2")).thenReturn(Optional.of(group2));
        when(documentGroupRepository.findById("group-3")).thenReturn(Optional.of(group3));
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(invocation -> {
            DocumentGroup saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId("combined-group-id");
            }
            saved.setWorkspaceId("ws-1");
            return saved;
        });

        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("group-1"))
            .thenReturn(List.of(buildMapping(group1, page1, 0)));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("group-2"))
            .thenReturn(List.of(buildMapping(group2, page1, 0)));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("group-3"))
            .thenReturn(List.of(buildMapping(group3, page1, 0)));

        MultiSelectCombineRequest request = MultiSelectCombineRequest.builder()
            .sourceGroupIds(List.of("group-1", "group-2", "group-3"))
            .build();

        // When
        MultiSelectCombineResponse response = documentGroupService.combineMultipleGroups(CASE_ID, request);

        // Then - page-1 should appear 3 times (once per source group)
        assertThat(response.getPageCount()).isEqualTo(3);

        ArgumentCaptor<List<PageGroupMapping>> captor = ArgumentCaptor.forClass(List.class);
        verify(pageGroupMappingRepository).saveAll(captor.capture());
        List<PageGroupMapping> saved = captor.getValue();
        assertThat(saved).hasSize(3);
        assertThat(saved).extracting(m -> m.getPage().getId()).containsExactly("page-1", "page-1", "page-1");
        assertThat(saved).extracting(PageGroupMapping::getOrderIndex).containsExactly(0, 1, 2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void appendGroupToGroup_shouldPreserveOrderWhenAppendingDuplicates() {
        // Given - target already has page-1 at order 0, appending page-1 and page-2
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup targetGroup = buildGroup("target-group", legalCase, "ws-1");
        DocumentGroup sourceGroup = buildGroup("source-group", legalCase, "ws-1");

        DocumentPage page1 = buildPage("page-1");
        DocumentPage page2 = buildPage("page-2");

        when(documentGroupRepository.findById("target-group")).thenReturn(Optional.of(targetGroup));
        when(documentGroupRepository.findById("source-group")).thenReturn(Optional.of(sourceGroup));
        when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered("source-group"))
            .thenReturn(List.of(buildMapping(sourceGroup, page1, 0), buildMapping(sourceGroup, page2, 1)));
        when(pageGroupMappingRepository.findMaxOrderIndexByGroupId("target-group")).thenReturn(Optional.of(0));
        when(pageGroupMappingRepository.countByGroup_Id("target-group")).thenReturn(3L);
        when(documentGroupRepository.save(any(DocumentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        // When
        var response = documentGroupService.appendGroupToGroup("target-group", List.of("source-group"), null);

        // Then - both pages appended with correct order indexes starting after existing
        // max
        assertThat(response.getAppendedCount()).isEqualTo(2);

        ArgumentCaptor<List<PageGroupMapping>> captor = ArgumentCaptor.forClass(List.class);
        verify(pageGroupMappingRepository).saveAll(captor.capture());
        List<PageGroupMapping> saved = captor.getValue();
        assertThat(saved).extracting(m -> m.getPage().getId()).containsExactly("page-1", "page-2");
        assertThat(saved).extracting(PageGroupMapping::getOrderIndex).containsExactly(1, 2);
    }

    @Test
    void mergeGroup_shouldNotCancelOutgoingPendingMoves_whenSourceGroupHasPagesMovedToUnclassified() {
        // Bug reproduction for #669:
        // Merging source group B must not cancel pending mappings that are currently
        // shown in
        // Unclassified.
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);

        DocumentGroup sourceGroup = DocumentGroup.builder()
            .id(GROUP_ID)
            .legalCase(legalCase)
            .status(GroupStatus.PENDING_REVIEW)
            .suggestedCategory(DocumentType.DocumentCategory.IDENTITY)
            .isUnclassified(false)
            .build();

        DocumentPage visiblePage = DocumentPage.builder().id(PAGE_ID_1).storageId("storage-page-1").build();
        CloudFileResponse uploadResponse = CloudFileResponse.builder().id("merged-storage-id").fileSize(1024L).build();

        when(documentGroupRepository.findById(GROUP_ID)).thenReturn(Optional.of(sourceGroup));
        when(documentPageService.confirmPendingPagesInGroup(GROUP_ID)).thenReturn(0);
        when(documentPageService.getVisiblePagesInGroup(GROUP_ID)).thenReturn(List.of(visiblePage));
        when(pdfMergeService.generateConsolidatedFilename(DocumentType.DocumentCategory.IDENTITY))
            .thenReturn("Identity_Consolidated.pdf");
        when(pdfMergeService.mergePageImagesAndUpload(any(), any(), any(), any())).thenReturn(uploadResponse);
        when(documentGroupRepository.save(any(DocumentGroup.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        documentGroupService.mergeGroup(GROUP_ID, null, false);

        verify(documentPageService).confirmPendingPagesInGroup(GROUP_ID);
        verify(documentPageService).finalizeOutgoingPendingMovesFromGroup(GROUP_ID);
    }

    private DocumentGroup buildGroup(String groupId, LegalCase legalCase, String workspaceId) {
        DocumentGroup group = DocumentGroup.builder()
            .id(groupId)
            .legalCase(legalCase)
            .suggestedCategory(DocumentType.DocumentCategory.FINANCIAL)
            .status(GroupStatus.DRAFT)
            .isUnclassified(false)
            .build();
        group.setWorkspaceId(workspaceId);
        return group;
    }

    private DocumentPage buildPage(String pageId) {
        return DocumentPage.builder().id(pageId).build();
    }

    private PageGroupMapping buildMapping(DocumentGroup group, DocumentPage page, int orderIndex) {
        return PageGroupMapping.builder().group(group).page(page).orderIndex(orderIndex).build();
    }

    private PageGroupMapping buildMappingWithId(String id, DocumentGroup group, DocumentPage page, int orderIndex) {
        return PageGroupMapping.builder().id(id).group(group).page(page).orderIndex(orderIndex).build();
    }

    private CaseDocument buildDocumentWithCase(LegalCase legalCase) {
        return CaseDocument.builder().legalCase(legalCase).build();
    }

}
