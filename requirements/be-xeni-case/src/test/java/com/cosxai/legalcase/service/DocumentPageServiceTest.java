package com.cosxai.legalcase.service;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DocumentPageServiceTest {

    @Mock
    private DocumentPageRepository documentPageRepository;

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private PageGroupMappingRepository pageGroupMappingRepository;

    @Mock
    private PageOrderingService pageOrderingService;

    @Mock
    private StorageClient storageClient;

    private DocumentPageService documentPageService;

    private static final String GROUP_A_ID = "group-a-id";

    private static final String GROUP_B_ID = "group-b-id";

    private static final String PAGE_1_ID = "page-1-id";

    private static final String PAGE_2_ID = "page-2-id";

    private static final String PAGE_3_ID = "page-3-id";

    private static final String DOC_ID = "doc-id";

    private static final String CASE_ID = "case-id";

    private static final String CASE_ID_OTHER = "case-id-other";

    @BeforeEach
    void setUp() {
        documentPageService = new DocumentPageService(documentPageRepository, documentGroupRepository,
                pageGroupMappingRepository, pageOrderingService, storageClient);
    }

    @Nested
    @DisplayName("reorderAndMovePages")
    class ReorderAndMovePagesTests {

        @Test
        @DisplayName("should reorder pages within same group using final-position semantics")
        void shouldReorderPagesWithinSameGroup() {
            // Given: a(0), b(1)
            // Operation: move b to final position 0
            // Expected result: b(0), a(1)
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentPage pageA = createPage(PAGE_1_ID, groupA, 0);
            DocumentPage pageB = createPage(PAGE_2_ID, groupA, 1);

            // Mock mapping resolution (pageId is now a mapping ID)
            PageGroupMapping pageBMapping = createMapping(PAGE_2_ID, pageB, groupA, 1);
            when(pageGroupMappingRepository.findMappingById(PAGE_2_ID)).thenReturn(Optional.of(pageBMapping));

            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_A_ID)).thenReturn(2L);
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            // Mock mapping-based query for intra-group reorder
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_A_ID))
                .thenReturn(createMappingsForPages(List.of(pageA, pageB), groupA));

            // Move pageB from index 1 to insert at index 0
            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_2_ID, GROUP_A_ID, 0));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then - intra-group reorder uses saveAll batch
            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<DocumentPage>> pagesCaptor = ArgumentCaptor.forClass(List.class);
            verify(documentPageRepository).saveAll(pagesCaptor.capture());

            List<DocumentPage> savedPages = pagesCaptor.getValue();
            DocumentPage savedPageB = savedPages.stream()
                .filter(page -> PAGE_2_ID.equals(page.getId()))
                .findFirst()
                .orElseThrow();
            assertThat(savedPageB.getId()).isEqualTo(PAGE_2_ID);
            assertThat(savedPageB.getGroupOrderIndex()).isEqualTo(0);

            // Verify page stayed in same group
            assertThat(savedPageB.getAssignedGroup().getId()).isEqualTo(GROUP_A_ID);
        }

        @Test
        @DisplayName("should create PENDING mapping for cross-group move (no page duplication)")
        void shouldMovePageToDifferentGroup() {
            // Given
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, groupA, 0, sourceDoc);

            // Source mapping exists for the page
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page1, groupA, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(sourceMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countVisibleByGroupId(anyString())).thenReturn(1L);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then - Cross-group move: 1) marks source as MOVED_OUT, 2) creates PENDING
            // mapping
            ArgumentCaptor<PageGroupMapping> mappingCaptor = ArgumentCaptor.forClass(PageGroupMapping.class);
            verify(pageGroupMappingRepository, times(2)).save(mappingCaptor.capture());

            List<PageGroupMapping> savedMappings = mappingCaptor.getAllValues();
            // First save: source mapping marked as MOVED_OUT
            assertThat(savedMappings.get(0).getMoveStatus()).isEqualTo(PageMoveStatus.MOVED_OUT);

            // Second save: PENDING mapping in target group
            PageGroupMapping pendingMapping = savedMappings.get(1);
            assertThat(pendingMapping.getPage().getId()).isEqualTo(PAGE_1_ID); // Same
                                                                               // page,
                                                                               // not a
                                                                               // copy
            assertThat(pendingMapping.getGroup().getId()).isEqualTo(GROUP_B_ID);
            assertThat(pendingMapping.getMoveStatus()).isEqualTo(PageMoveStatus.PENDING_IN);
            assertThat(pendingMapping.getSourceMapping()).isEqualTo(sourceMapping);
            assertThat(pendingMapping.getIsPrimary()).isFalse(); // Will become primary on
                                                                 // confirm

            // Move status is single-written on mappings only.
            verify(documentPageRepository, never()).updateMoveStatus(anyString(), any());
        }

        @Test
        @DisplayName("should transition MERGED group to PENDING_REVIEW on cross-group move")
        void shouldTransitionMergedGroupToPendingReviewOnCrossGroupMove() {
            // Given
            DocumentGroup sourceGroup = createGroup(GROUP_A_ID, GroupStatus.MERGED);
            DocumentGroup targetGroup = createGroup(GROUP_B_ID, GroupStatus.MERGED);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, sourceGroup, 0, sourceDoc);

            // Source mapping exists for the page
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page1, sourceGroup, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(sourceMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(targetGroup));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(sourceGroup));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(0L);
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.countVisibleByGroupId(anyString())).thenReturn(1L);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // Mock for recalculateGroupStatus - mapping-based checks
            // Source group has pending mappings OUT (page moved to target)
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(1L);
            // Target group has pending mappings IN
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_B_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_B_ID)).thenReturn(0L);

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then
            // Verify both groups transitioned to PENDING_REVIEW
            assertThat(sourceGroup.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(targetGroup.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);

            // Verify save was called for group status transitions
            verify(documentGroupRepository, atLeast(2)).save(any(DocumentGroup.class));
        }

        @Test
        @DisplayName("should transition COMPLETED group to PENDING_REVIEW on cross-group move")
        void shouldTransitionCompletedGroupToPendingReviewOnCrossGroupMove() {
            // Given
            DocumentGroup sourceGroup = createGroup(GROUP_A_ID, GroupStatus.COMPLETED);
            DocumentGroup targetGroup = createGroup(GROUP_B_ID, GroupStatus.COMPLETED);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, sourceGroup, 0, sourceDoc);

            // Source mapping exists for the page
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page1, sourceGroup, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(sourceMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(targetGroup));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(sourceGroup));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(0L);
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.countVisibleByGroupId(anyString())).thenReturn(1L);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // Mock for recalculateGroupStatus - mapping-based checks
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_B_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_B_ID)).thenReturn(0L);

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then
            // Verify both COMPLETED groups transitioned to PENDING_REVIEW
            assertThat(sourceGroup.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(targetGroup.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);

            // Verify save was called for group status transitions
            verify(documentGroupRepository, atLeast(2)).save(any(DocumentGroup.class));
        }

        @Test
        @DisplayName("should throw exception when source group is in PROCESSING status")
        void shouldThrowExceptionWhenSourceGroupIsProcessing() {
            // Given
            DocumentGroup sourceGroup = createGroup(GROUP_A_ID, GroupStatus.PROCESSING);
            DocumentGroup targetGroup = createGroup(GROUP_B_ID, GroupStatus.DRAFT);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, sourceGroup, 0, sourceDoc);

            // Source mapping exists
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page1, sourceGroup, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(sourceMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(targetGroup));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(sourceGroup));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When & Then
            assertThatThrownBy(() -> documentPageService.reorderAndMovePages(updates))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Cannot move pages from group in PROCESSING status");
        }

        @Test
        @DisplayName("should throw exception when target group is in PROCESSING status")
        void shouldThrowExceptionWhenTargetGroupIsProcessing() {
            // Given
            DocumentGroup sourceGroup = createGroup(GROUP_A_ID, GroupStatus.DRAFT);
            DocumentGroup targetGroup = createGroup(GROUP_B_ID, GroupStatus.PROCESSING);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, sourceGroup, 0, sourceDoc);

            // Source mapping exists
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page1, sourceGroup, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(sourceMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(targetGroup));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(sourceGroup));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When & Then
            assertThatThrownBy(() -> documentPageService.reorderAndMovePages(updates))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Cannot move pages to group in PROCESSING status");
        }

        @Test
        @DisplayName("should throw exception when target group would exceed 100 pages")
        void shouldThrowExceptionWhenTargetGroupExceedsPageLimit() {
            // Given
            DocumentGroup sourceGroup = createGroup(GROUP_A_ID, GroupStatus.DRAFT);
            DocumentGroup targetGroup = createGroup(GROUP_B_ID, GroupStatus.DRAFT);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, sourceGroup, 0, sourceDoc);

            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page1, sourceGroup, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_B_ID)).thenReturn(List.of());
            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(targetGroup));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(sourceGroup));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(100L);
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_B_ID)).thenReturn(100L);

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When & Then
            assertThatThrownBy(() -> documentPageService.reorderAndMovePages(updates))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(
                        "Let's keep it under 100. The current selection exceeds our single-merge capacity.");
        }

        @Test
        @DisplayName("should allow move to unclassified group even when it already has 100 pages")
        void shouldAllowMoveToUnclassifiedGroupAtLimit() {
            // Given
            DocumentGroup sourceGroup = createGroup(GROUP_A_ID, GroupStatus.DRAFT);
            DocumentGroup unclassifiedTarget = createGroup(GROUP_B_ID, GroupStatus.DRAFT);
            unclassifiedTarget.setIsUnclassified(true);

            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, sourceGroup, 0, sourceDoc);

            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page1, sourceGroup, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_B_ID)).thenReturn(List.of());
            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(unclassifiedTarget));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(sourceGroup));
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(100L);
            when(pageGroupMappingRepository.countVisibleByGroupId(anyString())).thenReturn(100L);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then
            verify(pageGroupMappingRepository, atLeastOnce()).save(any(PageGroupMapping.class));
        }

        @Test
        @DisplayName("should preserve original status for both groups after full round-trip (A->B->A)")
        void shouldPreserveOriginalStatusAfterFullRoundTrip() {
            // Scenario:
            // 1. Group A (MERGED) has page, Group B (MERGED) is empty
            // 2. Move page from A to B -> both groups become PENDING_REVIEW
            // 3. Move page from B back to A -> both groups return to MERGED

            // Given - Setup groups with MERGED status
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.MERGED);
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.MERGED);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page = createPageWithDocument(PAGE_1_ID, groupA, 0, sourceDoc);

            // Source mapping in group A (initial state)
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page, groupA, 0);
            // Pre-create pending mapping for the round-trip (second call)
            PageGroupMapping pendingMappingForRoundTrip = createPendingMapping("pending-mapping-id", page, groupB, 0,
                    sourceMapping);

            // Step 1: Setup mocks for forward move (A -> B)
            // First call returns sourceMapping (page in groupA), second returns
            // pendingMapping (page in groupB)
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping))
                .thenReturn(Optional.of(pendingMappingForRoundTrip));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(sourceMapping));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countVisibleByGroupId(anyString())).thenReturn(1L);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // After forward move: both groups have pending mappings
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_B_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_B_ID)).thenReturn(0L);

            // When - Forward move: A -> B
            List<DocumentPageService.PageMoveUpdate> forwardMove = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));
            documentPageService.reorderAndMovePages(forwardMove);

            // Then - After forward move: both groups should be PENDING_REVIEW with
            // previousStatus = MERGED
            assertThat(groupA.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(groupA.getPreviousStatus()).isEqualTo(GroupStatus.MERGED);
            assertThat(groupB.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(groupB.getPreviousStatus()).isEqualTo(GroupStatus.MERGED);

            // Step 2: Setup mocks for round-trip move (B -> A)
            // Page is now conceptually in B (pending mapping)
            page.setAssignedGroup(groupB);
            PageGroupMapping pendingMapping = createPendingMapping("pending-mapping-id", page, groupB, 0,
                    sourceMapping);

            // Round-trip detection: pending mapping in B points to source in A
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_B_ID))
                .thenReturn(List.of(pendingMapping));

            // After round-trip: no pending mappings remain
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_B_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_B_ID)).thenReturn(0L);

            // When - Round-trip move: B -> A
            List<DocumentPageService.PageMoveUpdate> roundTripMove = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_A_ID, 0));
            documentPageService.reorderAndMovePages(roundTripMove);

            // Then - After round-trip: both groups should be restored to MERGED
            assertThat(groupA.getStatus()).isEqualTo(GroupStatus.MERGED);
            assertThat(groupA.getPreviousStatus()).isNull();
            assertThat(groupB.getStatus()).isEqualTo(GroupStatus.MERGED);
            assertThat(groupB.getPreviousStatus()).isNull();

            // Verify round-trip handling: source mapping restored, pending mapping
            // deleted
            verify(pageGroupMappingRepository).delete(pendingMapping);
        }

        @Test
        @DisplayName("should handle round-trip move by deleting pending mapping")
        void shouldHandleRoundTripMoveByDeletingPendingMapping() {
            // Given - Page has a PENDING mapping in groupB, source mapping in groupA
            // Round-trip: moving page back to groupA deletes the pending mapping
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            groupA.setPreviousStatus(GroupStatus.MERGED);
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            groupB.setPreviousStatus(GroupStatus.MERGED);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            // Page's assignedGroup is groupB (where PENDING mapping is)
            DocumentPage page = createPageWithDocument(PAGE_1_ID, groupB, 0, sourceDoc);

            // Source mapping in groupA (original location)
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page, groupA, 0);
            // Pending mapping in groupB (current pending location)
            PageGroupMapping pendingMapping = createPendingMapping("pending-mapping-id", page, groupB, 0,
                    sourceMapping);

            // Mock mapping resolution - page is in groupB (pending mapping)
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(pendingMapping));

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_A_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countVisibleByGroupId(anyString())).thenReturn(1L);

            // Round-trip detection: page has pending mapping in groupB pointing to source
            // in groupA
            // The key is that the page is currently in groupB (pending) and target is
            // groupA (where source is)
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_B_ID))
                .thenReturn(List.of(pendingMapping));

            // After round-trip: no pending mappings remain
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_B_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_B_ID)).thenReturn(0L);

            // Round-trip move: B -> A (detected because pending mapping's source is in A)
            List<DocumentPageService.PageMoveUpdate> roundTripMove = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_A_ID, 0));
            documentPageService.reorderAndMovePages(roundTripMove);

            // Then - Source mapping should be restored to NONE, pending mapping deleted
            ArgumentCaptor<PageGroupMapping> saveCaptor = ArgumentCaptor.forClass(PageGroupMapping.class);
            verify(pageGroupMappingRepository).save(saveCaptor.capture());
            PageGroupMapping restoredMapping = saveCaptor.getValue();
            assertThat(restoredMapping.getId()).isEqualTo("source-mapping-id");
            assertThat(restoredMapping.getMoveStatus()).isEqualTo(PageMoveStatus.NONE);

            // Pending mapping should be deleted
            verify(pageGroupMappingRepository).delete(pendingMapping);

            // Both groups should be restored to MERGED (no pending changes)
            assertThat(groupA.getStatus()).isEqualTo(GroupStatus.MERGED);
            assertThat(groupB.getStatus()).isEqualTo(GroupStatus.MERGED);
            assertThat(groupA.getPreviousStatus()).isNull();
            assertThat(groupB.getPreviousStatus()).isNull();
        }

        @Test
        @DisplayName("should handle mixed operations - reorder and move")
        void shouldHandleMixedOperations() {
            // Given
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPage(PAGE_1_ID, groupA, 0);
            DocumentPage page2 = createPageWithDocument(PAGE_2_ID, groupA, 1, sourceDoc);
            DocumentPage page3 = createPage(PAGE_3_ID, groupA, 2);

            // Source mapping exists for cross-group move
            PageGroupMapping page1Mapping = createMapping(PAGE_1_ID, page1, groupA, 0);
            PageGroupMapping page2Mapping = createMapping("page2-mapping-id", page2, groupA, 1);
            PageGroupMapping page3Mapping = createMapping(PAGE_3_ID, page3, groupA, 2);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(page1Mapping));
            when(pageGroupMappingRepository.findMappingById(PAGE_2_ID)).thenReturn(Optional.of(page2Mapping));
            when(pageGroupMappingRepository.findMappingById(PAGE_3_ID)).thenReturn(Optional.of(page3Mapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_2_ID, GROUP_A_ID))
                .thenReturn(List.of(page2Mapping));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            // Mock mapping-based query for intra-group operations
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_A_ID))
                .thenReturn(createMappingsForPages(List.of(page1, page2, page3), groupA));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countVisibleByGroupId(anyString())).thenReturn(2L);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // page1 stays in groupA at index 0 (no change, skipped)
            // page2 moves to groupB at index 0 (creates PENDING mapping)
            // page3 moves from index 2 to index 1 (intra-group reorder)
            List<DocumentPageService.PageMoveUpdate> updates = List.of(
                    new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_A_ID, 0),
                    new DocumentPageService.PageMoveUpdate(PAGE_2_ID, GROUP_B_ID, 0),
                    new DocumentPageService.PageMoveUpdate(PAGE_3_ID, GROUP_A_ID, 1));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then - Verify mappings were saved (cross-group creates PENDING +
            // intra-group syncs)
            ArgumentCaptor<PageGroupMapping> mappingCaptor = ArgumentCaptor.forClass(PageGroupMapping.class);
            verify(pageGroupMappingRepository, atLeast(1)).save(mappingCaptor.capture());

            // Find the PENDING mapping from cross-group move
            PageGroupMapping pendingMapping = mappingCaptor.getAllValues()
                .stream()
                .filter(m -> m.getMoveStatus() == PageMoveStatus.PENDING_IN)
                .findFirst()
                .orElseThrow(() -> new AssertionError("No PENDING mapping created for cross-group move"));

            assertThat(pendingMapping.getPage().getId()).isEqualTo(PAGE_2_ID);
            assertThat(pendingMapping.getGroup().getId()).isEqualTo(GROUP_B_ID);

            // Verify page counts updated for both groups (via mapping-based count)
            verify(pageGroupMappingRepository, atLeastOnce()).countVisibleByGroupId(GROUP_A_ID);
            verify(pageGroupMappingRepository, atLeastOnce()).countVisibleByGroupId(GROUP_B_ID);
        }

        @Test
        @DisplayName("should mark MERGED group hasOrderChange when intra-group reorder")
        void shouldMarkMergedGroupHasOrderChangeOnIntraGroupReorder() {
            // Given: a(0), b(1) in MERGED group
            // Operation: move b to final position 0
            // Expected result: b(0), a(1) and group marked with hasOrderChange
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.MERGED);
            DocumentPage pageA = createPage(PAGE_1_ID, groupA, 0);
            DocumentPage pageB = createPage(PAGE_2_ID, groupA, 1);

            // Mock mapping resolution
            PageGroupMapping pageBMapping = createMapping(PAGE_2_ID, pageB, groupA, 1);
            when(pageGroupMappingRepository.findMappingById(PAGE_2_ID)).thenReturn(Optional.of(pageBMapping));

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(documentPageRepository.save(any(DocumentPage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_A_ID)).thenReturn(2L);
            // Mock mapping-based query for intra-group reorder
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_A_ID))
                .thenReturn(createMappingsForPages(List.of(pageA, pageB), groupA));
            // After reorder: hasOrderChange = true
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);

            // Move pageB from index 1 to insert at position 0
            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_2_ID, GROUP_A_ID, 0));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then - group should have hasOrderChange = true and status PENDING_REVIEW
            assertThat(groupA.getHasOrderChange()).isTrue();
            assertThat(groupA.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(groupA.getPreviousStatus()).isEqualTo(GroupStatus.MERGED);

            // Page order index should be updated (final-position: targetIdx=0)
            assertThat(pageB.getGroupOrderIndex()).isEqualTo(0);

            // Page should NOT have move status set (intra-group doesn't set page-level
            // status)
            assertThat(pageB.getMoveStatus()).isEqualTo(PageMoveStatus.NONE);
        }

        @Test
        @DisplayName("should restore MERGED status when intra-group round-trip detected")
        void shouldRestoreMergedStatusWhenIntraGroupRoundTripDetected() {
            // Given: passport(0), bank1(1), bank2(2) in MERGED group
            // Move 1: passport from 0 to final position 2
            // Result: bank1(0), bank2(1), passport(2), status -> PENDING_REVIEW
            // Move 2: passport from 2 to final position 0
            // Result: passport(0), bank1(1), bank2(2), status -> MERGED (round-trip)
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.MERGED);
            DocumentPage passport = createPage("passport-id", groupA, 0);
            DocumentPage bank1 = createPage("bank1-id", groupA, 1);
            DocumentPage bank2 = createPage("bank2-id", groupA, 2);

            // Mock mapping resolution for passport page
            PageGroupMapping passportMapping = createMapping("passport-id", passport, groupA, 0);
            when(pageGroupMappingRepository.findMappingById("passport-id")).thenReturn(Optional.of(passportMapping));

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(documentPageRepository.save(any(DocumentPage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_A_ID)).thenReturn(3L);
            // Mock mapping-based queries for intra-group reorder (returns different
            // orders for each call)
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_A_ID))
                .thenReturn(createMappingsForPages(List.of(passport, bank1, bank2), groupA))
                .thenReturn(createMappingsForPages(List.of(bank1, bank2, passport), groupA));
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);

            // Move 1: passport(0) -> final position 2
            List<DocumentPageService.PageMoveUpdate> move1 = List
                .of(new DocumentPageService.PageMoveUpdate("passport-id", GROUP_A_ID, 2));
            documentPageService.reorderAndMovePages(move1);

            // After move 1: passport should be at index 2, group should be PENDING_REVIEW
            assertThat(passport.getGroupOrderIndex()).isEqualTo(2);
            // Snapshot-based approach: original order is captured at group level, not
            // page level
            assertThat(groupA.getOriginalPageOrder()).isNotNull();
            assertThat(groupA.getOriginalPageOrder()).containsExactly("passport-id", "bank1-id", "bank2-id");
            assertThat(groupA.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(groupA.getHasOrderChange()).isTrue();
            assertThat(groupA.getPreviousStatus()).isEqualTo(GroupStatus.MERGED);

            // Move 2: passport(2) -> final position 0
            List<DocumentPageService.PageMoveUpdate> move2 = List
                .of(new DocumentPageService.PageMoveUpdate("passport-id", GROUP_A_ID, 0));
            documentPageService.reorderAndMovePages(move2);

            // After move 2: passport should be at index 0 (original), group should be
            // MERGED
            assertThat(passport.getGroupOrderIndex()).isEqualTo(0);
            // Snapshot-based approach: snapshot is cleared on round-trip
            assertThat(groupA.getOriginalPageOrder()).isNull();
            assertThat(groupA.getStatus()).isEqualTo(GroupStatus.MERGED);
            assertThat(groupA.getHasOrderChange()).isFalse();
            assertThat(groupA.getPreviousStatus()).isNull(); // Cleared after restoration
        }

        @Test
        @DisplayName("should handle round-trip with gaps in order indices")
        void shouldHandleRoundTripWithGapsInOrderIndices() {
            // Scenario: Pages have gaps in groupOrderIndex (0, 1, 3 instead of 0, 1, 2)
            // This can happen after pages are deleted or moved out
            // The round-trip should still work correctly using snapshot-based detection
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.MERGED);
            DocumentPage page1 = createPage(PAGE_1_ID, groupA, 0);
            DocumentPage page2 = createPage(PAGE_2_ID, groupA, 1);
            DocumentPage page3 = createPage(PAGE_3_ID, groupA, 3); // Gap: 0, 1, 3

            // Mock mapping resolution
            PageGroupMapping page1Mapping = createMapping(PAGE_1_ID, page1, groupA, 0);
            PageGroupMapping page2Mapping = createMapping(PAGE_2_ID, page2, groupA, 1);
            when(pageGroupMappingRepository.findMappingById(PAGE_2_ID)).thenReturn(Optional.of(page2Mapping));
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(page1Mapping));

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(documentPageRepository.save(any(DocumentPage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_A_ID)).thenReturn(3L);

            // Mock mapping-based queries (returns different orders for each call)
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_A_ID))
                .thenReturn(createMappingsForPages(List.of(page1, page2, page3), groupA))
                .thenReturn(createMappingsForPages(List.of(page2, page1, page3), groupA));
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);

            // Move 1: page2 from index 1 to index 0
            List<DocumentPageService.PageMoveUpdate> move1 = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_2_ID, GROUP_A_ID, 0));
            documentPageService.reorderAndMovePages(move1);

            // After move 1: all indices normalized (0, 1, 2), page2 at 0, group
            // PENDING_REVIEW
            assertThat(page2.getGroupOrderIndex()).isEqualTo(0);
            assertThat(page1.getGroupOrderIndex()).isEqualTo(1);
            assertThat(page3.getGroupOrderIndex()).isEqualTo(2); // Normalized from 3 to 2

            // Snapshot-based approach: original order captured at group level
            // The snapshot captures page IDs in their original LIST order (handles index
            // gaps naturally)
            assertThat(groupA.getOriginalPageOrder()).isNotNull();
            assertThat(groupA.getOriginalPageOrder()).containsExactly(PAGE_1_ID, PAGE_2_ID, PAGE_3_ID);
            assertThat(groupA.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(groupA.getHasOrderChange()).isTrue();

            // Move 2: page1 from index 1 back to index 0
            List<DocumentPageService.PageMoveUpdate> move2 = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_A_ID, 0));
            documentPageService.reorderAndMovePages(move2);

            // After move 2: all pages back to original list positions
            assertThat(page1.getGroupOrderIndex()).isEqualTo(0);
            assertThat(page2.getGroupOrderIndex()).isEqualTo(1);
            assertThat(page3.getGroupOrderIndex()).isEqualTo(2);

            // Snapshot-based approach: snapshot cleared on round-trip
            assertThat(groupA.getOriginalPageOrder()).isNull();

            // Group should be restored to MERGED
            assertThat(groupA.getStatus()).isEqualTo(GroupStatus.MERGED);
            assertThat(groupA.getHasOrderChange()).isFalse();
            assertThat(groupA.getPreviousStatus()).isNull();
        }

        @Test
        @DisplayName("should skip save when page position unchanged")
        void shouldSkipSaveWhenPagePositionUnchanged() {
            // Given
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.MERGED);
            DocumentPage page1 = createPage(PAGE_1_ID, groupA, 0);

            // Mock mapping resolution
            PageGroupMapping page1Mapping = createMapping(PAGE_1_ID, page1, groupA, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(page1Mapping));

            // Mock mapping-based query for intra-group reorder
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_A_ID))
                .thenReturn(createMappingsForPages(List.of(page1), groupA));
            // Note: other stubs not needed since handleIntraGroupReorder returns early
            // when oldIndex == newIndex

            // Same position: 0 -> 0
            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_A_ID, 0));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then - no page save should happen (position unchanged)
            verify(documentPageRepository, never()).save(any(DocumentPage.class));

            // Group should NOT have hasOrderChange set (unchanged, remains false)
            assertThat(groupA.getHasOrderChange()).isFalse();
            assertThat(groupA.getStatus()).isEqualTo(GroupStatus.MERGED);
        }

        @Test
        @DisplayName("should throw exception when mapping not found")
        void shouldThrowExceptionWhenPageNotFound() {
            // Given - mapping ID not found
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.empty());

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_A_ID, 0));

            // When & Then
            assertThatThrownBy(() -> documentPageService.reorderAndMovePages(updates))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Page group mapping not found");
        }

        @Test
        @DisplayName("should throw exception when target group not found")
        void shouldThrowExceptionWhenTargetGroupNotFound() {
            // Given
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentPage page1 = createPage(PAGE_1_ID, groupA, 0);

            // Mock mapping resolution - page is in groupA, moving to non-existent groupB
            PageGroupMapping page1Mapping = createMapping(PAGE_1_ID, page1, groupA, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(page1Mapping));
            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.empty());

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When & Then
            assertThatThrownBy(() -> documentPageService.reorderAndMovePages(updates))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Target group not found");
        }

        @Test
        @DisplayName("should throw exception when intra-group order index is out of bounds")
        void shouldThrowExceptionWhenOrderIndexOutOfBounds() {
            // Given
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentPage page1 = createPage(PAGE_1_ID, groupA, 0);
            DocumentPage page2 = createPage(PAGE_2_ID, groupA, 1);

            // Mock mapping resolution
            PageGroupMapping page1Mapping = createMapping(PAGE_1_ID, page1, groupA, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(page1Mapping));
            // Mock mapping-based query for intra-group reorder
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_A_ID))
                .thenReturn(createMappingsForPages(List.of(page1, page2), groupA));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_A_ID, 3));

            // When & Then
            assertThatThrownBy(() -> documentPageService.reorderAndMovePages(updates))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid order index");
        }

        @Test
        @DisplayName("should allow intra-group order index equal to group size and append to end")
        void shouldAllowIntraGroupOrderIndexEqualToGroupSize() {
            // Given
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentPage page1 = createPage(PAGE_1_ID, groupA, 0);
            DocumentPage page2 = createPage(PAGE_2_ID, groupA, 1);

            // Mock mapping resolution
            PageGroupMapping page1Mapping = createMapping(PAGE_1_ID, page1, groupA, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(page1Mapping));

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_A_ID))
                .thenReturn(createMappingsForPages(List.of(page1, page2), groupA));
            when(documentPageRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_A_ID, 2));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then
            assertThat(page2.getGroupOrderIndex()).isEqualTo(0);
            assertThat(page1.getGroupOrderIndex()).isEqualTo(1);
            verify(documentPageRepository).saveAll(anyList());
        }

        @Test
        @DisplayName("should throw exception when cross-group order index is out of bounds")
        void shouldThrowExceptionWhenCrossGroupOrderIndexOutOfBounds() {
            // Given
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, groupA, 0, sourceDoc);

            // Mock mapping resolution (pageId is now a mapping ID)
            PageGroupMapping page1Mapping = createMapping(PAGE_1_ID, page1, groupA, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(page1Mapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(page1Mapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(1L);

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 2));

            // When & Then
            assertThatThrownBy(() -> documentPageService.reorderAndMovePages(updates))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid order index");
        }

        @Test
        @DisplayName("should block cross-case page moves")
        void shouldBlockCrossCasePageMoves() {
            // Given
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW, CASE_ID);
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW, CASE_ID_OTHER);
            CaseDocument sourceDoc = createDocument(DOC_ID, CASE_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, groupA, 0, sourceDoc);

            // Mock mapping resolution
            PageGroupMapping page1Mapping = createMapping(PAGE_1_ID, page1, groupA, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(page1Mapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(0L);

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When & Then
            assertThatThrownBy(() -> documentPageService.reorderAndMovePages(updates))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Page move across different cases");
        }

        @Test
        @DisplayName("should assign unassigned page into target group")
        void shouldAssignUnassignedPageIntoTargetGroup() {
            // Given
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = new DocumentPage();
            page1.setId(PAGE_1_ID);
            page1.setSourceDocument(sourceDoc);
            page1.setPageIndex(0);
            page1.setMoveStatus(PageMoveStatus.NONE);

            // Mock mapping resolution - unassigned page has mapping with null group
            PageGroupMapping unassignedMapping = createMapping(PAGE_1_ID, page1, null, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(unassignedMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(0L);
            when(documentPageRepository.save(any(DocumentPage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then
            ArgumentCaptor<DocumentPage> pageCaptor = ArgumentCaptor.forClass(DocumentPage.class);
            verify(documentPageRepository).save(pageCaptor.capture());
            DocumentPage savedPage = pageCaptor.getValue();
            assertThat(savedPage.getAssignedGroup().getId()).isEqualTo(GROUP_B_ID);
            assertThat(savedPage.getGroupOrderIndex()).isEqualTo(0);
        }

        @Test
        @DisplayName("should shift existing mappings when inserting at specific position")
        void shouldShiftExistingPagesWhenInsertingAtSpecificPosition() {
            // Given - groupB has mappings at positions 0, 1, 2
            // Moving page from groupA to groupB at position 1 should shift mappings at 1,
            // 2 to 2, 3
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage pageToMove = createPageWithDocument(PAGE_1_ID, groupA, 0, sourceDoc);

            // Source mapping exists
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", pageToMove, groupA, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(sourceMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(3L);
            when(pageGroupMappingRepository.countVisibleByGroupId(anyString())).thenReturn(3L);
            when(pageGroupMappingRepository.shiftOrderIndicesUp(GROUP_B_ID, 1)).thenReturn(2);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 1));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then - verify shift was called for target group mappings at the insertion
            // position
            verify(pageGroupMappingRepository).shiftOrderIndicesUp(GROUP_B_ID, 1);

            // Verify saves: 1) source mapping marked as MOVED_OUT, 2) PENDING mapping
            // created
            ArgumentCaptor<PageGroupMapping> mappingCaptor = ArgumentCaptor.forClass(PageGroupMapping.class);
            verify(pageGroupMappingRepository, times(2)).save(mappingCaptor.capture());

            List<PageGroupMapping> savedMappings = mappingCaptor.getAllValues();
            // First save: source mapping marked as MOVED_OUT
            assertThat(savedMappings.get(0).getMoveStatus()).isEqualTo(PageMoveStatus.MOVED_OUT);
            // Second save: PENDING mapping at position 1
            PageGroupMapping pendingMapping = savedMappings.get(1);
            assertThat(pendingMapping.getMoveStatus()).isEqualTo(PageMoveStatus.PENDING_IN);
            assertThat(pendingMapping.getOrderIndex()).isEqualTo(1);
        }

        @Test
        @DisplayName("should not shift mappings when inserting at the end")
        void shouldNotShiftPagesWhenInsertingAtEnd() {
            // Given - groupB has 2 mappings (positions 0, 1)
            // Moving page to position 2 (end) should not shift any existing mappings
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage pageToMove = createPageWithDocument(PAGE_1_ID, groupA, 0, sourceDoc);

            // Source mapping exists
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", pageToMove, groupA, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(sourceMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(2L);
            when(pageGroupMappingRepository.countVisibleByGroupId(anyString())).thenReturn(3L);
            when(pageGroupMappingRepository.shiftOrderIndicesUp(GROUP_B_ID, 2)).thenReturn(0); // No
                                                                                               // mappings
                                                                                               // shifted
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 2));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then - shift was called but returned 0 (no mappings shifted)
            verify(pageGroupMappingRepository).shiftOrderIndicesUp(GROUP_B_ID, 2);
        }

        @Test
        @DisplayName("should update PENDING_IN mapping order when page already pending in target group (unclassify reorder fix)")
        void shouldUpdatePendingInMappingOrderWhenAlreadyPendingInTargetGroup() {
            // Bug scenario (Issue #664):
            // 1. Page in Passport group (GROUP_A) was previously moved to Unclassified
            // (GROUP_B)
            // 2. Page has a PENDING_IN mapping in GROUP_B
            // 3. Front-end sends unclassify with newOrderIndex = groupSize (append to
            // end)
            // 4. Before fix: effectiveCurrentGroupId == targetGroupId (both GROUP_B),
            // routed to intra-group reorder, which throws "Invalid order index 15
            // for group ... (size 15)" because of strict validation (targetIndex >=
            // groupSize)
            // 5. After fix: detected as PENDING_IN update, directly updates the
            // mapping's order index

            // Given - Page assigned to Passport group (FK), but has PENDING_IN
            // mapping in Unclassified group
            DocumentGroup passportGroup = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup unclassifiedGroup = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            DocumentPage page = createPage(PAGE_1_ID, passportGroup, 0);

            // Primary mapping in passportGroup (source of truth)
            PageGroupMapping primaryMapping = createMapping(PAGE_1_ID, page, passportGroup, 0);
            // The PENDING_IN mapping in the unclassified group (from a previous
            // unclassify operation)
            PageGroupMapping pendingMapping = createPendingMapping("pending-mapping-id", page, unclassifiedGroup, 5,
                    primaryMapping);

            // Mock mapping resolution - resolves to primary mapping in passport group
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(primaryMapping));
            // Cross-group validation uses countByGroup_Id for target size
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(15L);
            // Cross-group move detects existing PENDING_IN in target group
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_B_ID))
                .thenReturn(List.of(pendingMapping));
            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(unclassifiedGroup));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(passportGroup));
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_B_ID)).thenReturn(15L);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            // For recalculateGroupStatus
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_B_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_B_ID)).thenReturn(0L);

            // Front-end sends newOrderIndex = 15 (groupSize, append to end)
            // Before fix, this would throw: "Invalid order index 15 for group
            // group-b-id (size 15)"
            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 15));

            // When - should NOT throw
            documentPageService.reorderAndMovePages(updates);

            // Then - PENDING_IN mapping's orderIndex should be updated directly
            ArgumentCaptor<PageGroupMapping> mappingCaptor = ArgumentCaptor.forClass(PageGroupMapping.class);
            verify(pageGroupMappingRepository).save(mappingCaptor.capture());

            PageGroupMapping savedMapping = mappingCaptor.getValue();
            assertThat(savedMapping.getId()).isEqualTo("pending-mapping-id");
            assertThat(savedMapping.getMoveStatus()).isEqualTo(PageMoveStatus.PENDING_IN);
            assertThat(savedMapping.getOrderIndex()).isEqualTo(15);

            // Should NOT route through intra-group reorder (no saveAll on pages)
            verify(documentPageRepository, never()).saveAll(anyList());
        }

        @Test
        @DisplayName("should prefer pending mapping in target group when multiple pending mappings exist")
        void shouldPreferPendingMappingInTargetGroupWhenMultiplePendingMappingsExist() {
            // Given
            String groupCId = "group-c-id";
            DocumentGroup passportGroup = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup unclassifiedGroup = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup otherGroup = createGroup(groupCId, GroupStatus.PENDING_REVIEW);
            DocumentPage page = createPage(PAGE_1_ID, passportGroup, 0);

            // Primary mapping in passportGroup
            PageGroupMapping primaryMapping = createMapping(PAGE_1_ID, page, passportGroup, 0);
            // Same page has multiple pending mappings; target-group mapping should win.
            PageGroupMapping pendingInOtherGroup = createPendingMapping("pending-other", page, otherGroup, 2,
                    primaryMapping);
            PageGroupMapping pendingInTargetGroup = createPendingMapping("pending-target", page, unclassifiedGroup, 5,
                    primaryMapping);

            // Mock mapping resolution - resolves to primary mapping
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(primaryMapping));
            // Cross-group validation uses countByGroup_Id for target size
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(15L);
            // Cross-group move finds existing PENDING_IN in target group
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_B_ID))
                .thenReturn(List.of(pendingInTargetGroup));
            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(unclassifiedGroup));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(passportGroup));
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_B_ID)).thenReturn(15L);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 15));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then
            ArgumentCaptor<PageGroupMapping> mappingCaptor = ArgumentCaptor.forClass(PageGroupMapping.class);
            verify(pageGroupMappingRepository).save(mappingCaptor.capture());

            PageGroupMapping savedMapping = mappingCaptor.getValue();
            assertThat(savedMapping.getId()).isEqualTo("pending-target");
            assertThat(savedMapping.getOrderIndex()).isEqualTo(15);

            // Should not perform intra-group batch reorder
            verify(documentPageRepository, never()).saveAll(anyList());
        }

        @Test
        @DisplayName("should update total pages for affected groups using visible count")
        void shouldUpdateTotalPagesForAffectedGroups() {
            // Given
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, groupA, 0, sourceDoc);

            // Source mapping exists
            PageGroupMapping sourceMapping = createMapping(PAGE_1_ID, page1, groupA, 0);
            // Mock mapping resolution (pageId is now a mapping ID)
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(sourceMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_B_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then - uses mapping-based countVisibleByGroupId (not legacy
            // countVisibleByAssignedGroupId)
            verify(pageGroupMappingRepository, atLeastOnce()).countVisibleByGroupId(GROUP_A_ID);
            verify(pageGroupMappingRepository, atLeastOnce()).countVisibleByGroupId(GROUP_B_ID);
            verify(documentGroupRepository, atLeastOnce()).findById(GROUP_A_ID);
            verify(documentGroupRepository, atLeastOnce()).findById(GROUP_B_ID);
        }

    }

    @Nested
    @DisplayName("Dual-Model Consistency (Bug Reproductions)")
    class DualModelConsistencyTests {

        @Test
        @DisplayName("BUG A1: handleUnassignedMove should only shift via mapping table, not legacy FK table")
        void shouldOnlyShiftViaMappingTableForUnassignedMove() {
            // Given - an unassigned page being moved into a group with existing pages
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = new DocumentPage();
            page1.setId(PAGE_1_ID);
            page1.setSourceDocument(sourceDoc);
            page1.setPageIndex(0);
            page1.setMoveStatus(PageMoveStatus.NONE);

            // Unassigned page has mapping with null group
            PageGroupMapping unassignedMapping = createMapping(PAGE_1_ID, page1, null, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(unassignedMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(3L);
            when(documentPageRepository.save(any(DocumentPage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_B_ID)).thenReturn(4L);

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 1));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then - mapping-based shift should be used
            verify(pageGroupMappingRepository).shiftOrderIndicesUp(GROUP_B_ID, 1);
        }

        @Test
        @DisplayName("BUG C3: cross-group move should not dual-write page.moveStatus")
        void shouldNotDualWritePageMoveStatusAfterCrossGroupMove() {
            // Given - page in groupA being moved to groupB
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup groupB = createGroup(GROUP_B_ID, GroupStatus.PENDING_REVIEW);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page1 = createPageWithDocument(PAGE_1_ID, groupA, 0, sourceDoc);

            // Source mapping exists for the page
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page1, groupA, 0);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(sourceMapping));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_A_ID))
                .thenReturn(List.of(sourceMapping));

            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(groupB));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            when(pageGroupMappingRepository.countByGroup_Id(GROUP_B_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countVisibleByGroupId(anyString())).thenReturn(1L);
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            List<DocumentPageService.PageMoveUpdate> updates = List
                .of(new DocumentPageService.PageMoveUpdate(PAGE_1_ID, GROUP_B_ID, 0));

            // When
            documentPageService.reorderAndMovePages(updates);

            // Then - After cross-group move, source mapping is marked MOVED_OUT
            assertThat(sourceMapping.getMoveStatus()).isEqualTo(PageMoveStatus.MOVED_OUT);

            // Single-write: page-level moveStatus remains untouched.
            assertThat(page1.getMoveStatus()).isEqualTo(PageMoveStatus.NONE);
        }

    }

    @Nested
    @DisplayName("Single-Write MoveStatus")
    class SingleWriteMoveStatusTests {

        @Test
        @DisplayName("assignPagesToGroup should update existing UNCLASSIFIED mappings from CLASSIFYING to NONE")
        void assignPagesToGroupShouldSetExistingUnclassifiedMappingsToNone() {
            DocumentGroup unclassifiedGroup = createGroup(GROUP_A_ID, GroupStatus.DRAFT);
            unclassifiedGroup.setIsUnclassified(true);
            DocumentPage page = createPage(PAGE_1_ID, unclassifiedGroup, 0);
            PageGroupMapping mapping = createMapping("mapping-1", page, unclassifiedGroup, 0);
            mapping.setMoveStatus(PageMoveStatus.CLASSIFYING);

            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_A_ID))
                .thenReturn(List.of(mapping));
            when(pageGroupMappingRepository.updateMoveStatusByGroupIdAndPageIdsWithOldStatus(eq(GROUP_A_ID), anyList(),
                    eq(PageMoveStatus.CLASSIFYING), eq(PageMoveStatus.NONE)))
                .thenReturn(1);
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_A_ID)).thenReturn(1L);
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(unclassifiedGroup));
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            documentPageService.assignPagesToGroup(List.of(page), unclassifiedGroup);

            verify(pageGroupMappingRepository).updateMoveStatusByGroupIdAndPageIdsWithOldStatus(eq(GROUP_A_ID),
                    eq(List.of(PAGE_1_ID)), eq(PageMoveStatus.CLASSIFYING), eq(PageMoveStatus.NONE));
            verify(documentPageRepository, never()).updateMoveStatus(anyString(), any());
            verify(documentPageRepository, never()).updateMoveStatus(anyList(), any());
        }

        @Test
        @DisplayName("assignPagesToGroup should create new mapping as PENDING_IN for non-unclassified group")
        void assignPagesToGroupShouldCreatePendingMappingForNonUnclassifiedGroup() {
            DocumentGroup sourceGroup = createGroup(GROUP_A_ID, GroupStatus.DRAFT);
            sourceGroup.setIsUnclassified(true);
            DocumentGroup targetGroup = createGroup(GROUP_B_ID, GroupStatus.DRAFT);
            CaseDocument sourceDoc = createDocument(DOC_ID);
            DocumentPage page = createPageWithDocument(PAGE_1_ID, sourceGroup, 0, sourceDoc);

            PageGroupMapping stalePrimary = createMapping("stale-primary", page, sourceGroup, 0);

            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_B_ID)).thenReturn(List.of());
            when(pageOrderingService.orderPages(anyList(), any())).thenAnswer(invocation -> invocation.getArgument(0));
            when(documentPageRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.findAllByPage_IdAndGroup_Id(PAGE_1_ID, GROUP_B_ID)).thenReturn(List.of());
            when(pageGroupMappingRepository.findPrimaryMappingByPageId(PAGE_1_ID))
                .thenReturn(Optional.of(stalePrimary));
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_B_ID)).thenReturn(1L);
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(sourceGroup));
            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(targetGroup));
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            documentPageService.assignPagesToGroup(List.of(page), targetGroup);

            ArgumentCaptor<PageGroupMapping> mappingCaptor = ArgumentCaptor.forClass(PageGroupMapping.class);
            verify(pageGroupMappingRepository).save(mappingCaptor.capture());
            assertThat(mappingCaptor.getValue().getMoveStatus()).isEqualTo(PageMoveStatus.PENDING_IN);
            assertThat(targetGroup.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(targetGroup.getPreviousStatus()).isNull();
            verify(documentPageRepository, never()).updateMoveStatus(anyString(), any());
            verify(documentPageRepository, never()).updateMoveStatus(anyList(), any());
        }

        @Test
        @DisplayName("updateMoveStatusForPages should update mapping status only")
        void updateMoveStatusForPagesShouldUpdateMappingsOnly() {
            DocumentGroup group = createGroup(GROUP_A_ID, GroupStatus.DRAFT);
            DocumentPage page1 = createPage(PAGE_1_ID, group, 0);
            DocumentPage page2 = createPage(PAGE_2_ID, group, 1);

            when(pageGroupMappingRepository.updateMoveStatusByGroupIdAndPageIds(eq(GROUP_A_ID), anyList(),
                    eq(PageMoveStatus.PENDING_IN)))
                .thenReturn(2);

            documentPageService.updateMoveStatusForPages(List.of(page1, page2), PageMoveStatus.PENDING_IN);

            verify(pageGroupMappingRepository).updateMoveStatusByGroupIdAndPageIds(eq(GROUP_A_ID),
                    eq(List.of(PAGE_1_ID, PAGE_2_ID)), eq(PageMoveStatus.PENDING_IN));
            verify(documentPageRepository, never()).updateMoveStatus(anyString(), any());
            verify(documentPageRepository, never()).updateMoveStatus(anyList(), any());
        }

    }

    @Nested
    @DisplayName("reorderPagesInGroup (legacy)")
    class ReorderPagesInGroupTests {

        @Test
        @DisplayName("should delegate to reorderAndMovePages")
        void shouldDelegateToReorderAndMovePages() {
            // Given
            DocumentGroup groupA = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentPage page1 = createPage(PAGE_1_ID, groupA, 0);
            DocumentPage page2 = createPage(PAGE_2_ID, groupA, 1);

            // Mock mapping resolution (pageId is now a mapping ID)
            PageGroupMapping page1Mapping = createMapping(PAGE_1_ID, page1, groupA, 0);
            PageGroupMapping page2Mapping = createMapping(PAGE_2_ID, page2, groupA, 1);
            when(pageGroupMappingRepository.findMappingById(PAGE_1_ID)).thenReturn(Optional.of(page1Mapping));
            when(pageGroupMappingRepository.findMappingById(PAGE_2_ID)).thenReturn(Optional.of(page2Mapping));
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_A_ID)).thenReturn(2L);
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(groupA));
            // Mock mapping-based query for intra-group reorder
            when(pageGroupMappingRepository.findVisibleMappingsByGroupIdOrdered(GROUP_A_ID))
                .thenReturn(createMappingsForPages(List.of(page1, page2), groupA));

            List<DocumentPageService.PageOrderUpdate> updates = List.of(
                    new DocumentPageService.PageOrderUpdate(PAGE_1_ID, 1),
                    new DocumentPageService.PageOrderUpdate(PAGE_2_ID, 0));

            // When
            documentPageService.reorderPagesInGroup(GROUP_A_ID, updates);

            // Then - intra-group reorder uses saveAll batch
            verify(documentPageRepository).saveAll(anyList());
        }

    }

    @Nested
    @DisplayName("recalculateGroupStatus")
    class RecalculateGroupStatusTests {

        @Test
        @DisplayName("should transition MERGED group to PENDING_REVIEW when has pending mappings IN")
        void shouldTransitionMergedToPendingReviewWhenHasPendingMappingsIn() {
            // Given
            DocumentGroup group = createGroup(GROUP_A_ID, GroupStatus.MERGED);

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(group));
            // Mapping-based checks
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // When
            documentPageService.recalculateGroupStatus(GROUP_A_ID);

            // Then
            assertThat(group.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            verify(documentGroupRepository).save(group);
        }

        @Test
        @DisplayName("should transition MERGED group to PENDING_REVIEW when has pending mappings OUT")
        void shouldTransitionMergedToPendingReviewWhenHasPendingMappingsOut() {
            // Given
            DocumentGroup group = createGroup(GROUP_A_ID, GroupStatus.MERGED);

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(group));
            // Mapping-based checks: pages moved OUT from this group
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(2L);
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // When
            documentPageService.recalculateGroupStatus(GROUP_A_ID);

            // Then
            assertThat(group.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            verify(documentGroupRepository).save(group);
        }

        @Test
        @DisplayName("should transition COMPLETED group to PENDING_REVIEW when has pending mappings")
        void shouldTransitionCompletedToPendingReviewWhenHasPendingMappings() {
            // Given
            DocumentGroup group = createGroup(GROUP_A_ID, GroupStatus.COMPLETED);

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(group));
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // When
            documentPageService.recalculateGroupStatus(GROUP_A_ID);

            // Then
            assertThat(group.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            verify(documentGroupRepository).save(group);
        }

        @Test
        @DisplayName("should transition DRAFT status to PENDING_REVIEW when has pending mappings")
        void shouldTransitionDraftToPendingReviewWithPendingMappings() {
            // Given - DRAFT groups should transition to PENDING_REVIEW when pages are
            // moved in
            DocumentGroup group = createGroup(GROUP_A_ID, GroupStatus.DRAFT);

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(group));
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // When
            documentPageService.recalculateGroupStatus(GROUP_A_ID);

            // Then - DRAFT transitions to PENDING_REVIEW
            assertThat(group.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(group.getPreviousStatus()).isNull();
            verify(documentGroupRepository).save(group);
        }

        @Test
        @DisplayName("should not change MERGED status when no pending mappings")
        void shouldNotChangeMergedStatusWhenNoPendingMappings() {
            // Given
            DocumentGroup group = createGroup(GROUP_A_ID, GroupStatus.MERGED);

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(group));
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);

            // When
            documentPageService.recalculateGroupStatus(GROUP_A_ID);

            // Then - MERGED stays MERGED
            assertThat(group.getStatus()).isEqualTo(GroupStatus.MERGED);
            verify(documentGroupRepository, never()).save(any(DocumentGroup.class));
        }

        @Test
        @DisplayName("should restore previousStatus when PENDING_REVIEW and no pending mappings remain")
        void shouldRestorePreviousStatusWhenNoPendingMappingsRemain() {
            // Given - Group was MERGED, transitioned to PENDING_REVIEW due to page moves
            DocumentGroup group = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            group.setPreviousStatus(GroupStatus.MERGED); // Was MERGED before page moves

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(group));
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // When - all pending changes reverted (round-trip complete)
            documentPageService.recalculateGroupStatus(GROUP_A_ID);

            // Then - should restore to MERGED
            assertThat(group.getStatus()).isEqualTo(GroupStatus.MERGED);
            assertThat(group.getPreviousStatus()).isNull(); // Should be cleared
            verify(documentGroupRepository).save(group);
        }

        @Test
        @DisplayName("should keep PENDING_REVIEW and clear previousStatus when previousStatus is DRAFT")
        void shouldKeepPendingReviewWhenPreviousStatusIsDraftAndNoPendingMappingsRemain() {
            // Given - legacy/stale data where previousStatus was saved as DRAFT
            DocumentGroup group = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            group.setPreviousStatus(GroupStatus.DRAFT);

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(group));
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // When
            documentPageService.recalculateGroupStatus(GROUP_A_ID);

            // Then - do not restore to DRAFT
            assertThat(group.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(group.getPreviousStatus()).isNull();
            verify(documentGroupRepository).save(group);
        }

        @Test
        @DisplayName("should restore MERGED when PENDING_REVIEW and merged document exists")
        void shouldRestoreMergedWhenPendingReviewAndMergedDocumentExists() {
            // Given
            DocumentGroup group = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            group.setMergedDocumentStorageId("merged-doc");

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(group));
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // When
            documentPageService.recalculateGroupStatus(GROUP_A_ID);

            // Then
            assertThat(group.getStatus()).isEqualTo(GroupStatus.MERGED);
            assertThat(group.getPreviousStatus()).isNull();
            verify(documentGroupRepository).save(group);
        }

        @Test
        @DisplayName("should save previousStatus when transitioning from MERGED to PENDING_REVIEW")
        void shouldSavePreviousStatusWhenTransitioningFromMergedToPendingReview() {
            // Given
            DocumentGroup group = createGroup(GROUP_A_ID, GroupStatus.MERGED);
            assertThat(group.getPreviousStatus()).isNull(); // No previous status
                                                            // initially

            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(group));
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);
            when(documentGroupRepository.save(any(DocumentGroup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

            // When
            documentPageService.recalculateGroupStatus(GROUP_A_ID);

            // Then
            assertThat(group.getStatus()).isEqualTo(GroupStatus.PENDING_REVIEW);
            assertThat(group.getPreviousStatus()).isEqualTo(GroupStatus.MERGED); // Should
                                                                                 // track
                                                                                 // previous
                                                                                 // status
            verify(documentGroupRepository).save(group);
        }

    }

    @Nested
    @DisplayName("finalizeOutgoingPendingMovesFromGroup")
    class FinalizeOutgoingPendingMovesTests {

        @Test
        @DisplayName("should finalize outgoing pending moves and keep page in target group")
        void shouldFinalizeOutgoingPendingMovesAndKeepPageInTargetGroup() {
            // Given
            DocumentGroup sourceGroup = createGroup(GROUP_A_ID, GroupStatus.PENDING_REVIEW);
            DocumentGroup targetGroup = createGroup(GROUP_B_ID, GroupStatus.DRAFT);
            targetGroup.setSuggestedCategory(com.cosxai.legalcase.domain.DocumentType.DocumentCategory.UNCLASSIFIED);

            DocumentPage page = createPage(PAGE_1_ID, sourceGroup, 2);
            PageGroupMapping sourceMapping = createMapping("source-mapping-id", page, sourceGroup, 2);
            sourceMapping.setMoveStatus(PageMoveStatus.MOVED_OUT);
            sourceMapping.setIsPrimary(true);

            PageGroupMapping pendingMapping = createPendingMapping("pending-mapping-id", page, targetGroup, 5,
                    sourceMapping);

            when(pageGroupMappingRepository.findPendingMappingsFromSourceGroup(GROUP_A_ID))
                .thenReturn(List.of(pendingMapping));
            when(pageGroupMappingRepository.save(any(PageGroupMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
            when(documentGroupRepository.findById(GROUP_A_ID)).thenReturn(Optional.of(sourceGroup));
            when(documentGroupRepository.findById(GROUP_B_ID)).thenReturn(Optional.of(targetGroup));
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countVisibleByGroupId(GROUP_B_ID)).thenReturn(1L);
            when(pageGroupMappingRepository.countPendingByGroupId(GROUP_A_ID)).thenReturn(0L);
            when(pageGroupMappingRepository.countPendingMappingsFromSourceGroup(GROUP_A_ID)).thenReturn(0L);

            // When
            int finalized = documentPageService.finalizeOutgoingPendingMovesFromGroup(GROUP_A_ID);

            // Then
            assertThat(finalized).isEqualTo(1);
            assertThat(pendingMapping.getMoveStatus()).isEqualTo(PageMoveStatus.NONE);
            assertThat(pendingMapping.getIsPrimary()).isTrue();
            assertThat(pendingMapping.getSourceMapping()).isNull();
            assertThat(pendingMapping.getPreviousOrderIndex()).isNull();
            assertThat(page.getAssignedGroup()).isEqualTo(targetGroup);
            assertThat(page.getGroupOrderIndex()).isEqualTo(5);

            verify(pageGroupMappingRepository).delete(sourceMapping);
            verify(pageGroupMappingRepository).save(pendingMapping);
            verify(documentPageRepository).saveAll(any());
            verify(pageGroupMappingRepository).compactOrderIndices(GROUP_A_ID);
        }

    }

    // Helper methods

    private DocumentGroup createGroup(String id, GroupStatus status) {
        return createGroup(id, status, CASE_ID);
    }

    private DocumentGroup createGroup(String id, GroupStatus status, String caseId) {
        LegalCase legalCase = new LegalCase();
        legalCase.setId(caseId);

        DocumentGroup group = new DocumentGroup();
        group.setId(id);
        group.setStatus(status);
        group.setLegalCase(legalCase);
        return group;
    }

    private CaseDocument createDocument(String id) {
        return createDocument(id, CASE_ID);
    }

    private CaseDocument createDocument(String id, String caseId) {
        LegalCase legalCase = new LegalCase();
        legalCase.setId(caseId);

        CaseDocument document = new CaseDocument();
        document.setId(id);
        document.setTitle("Test Document");
        document.setLegalCase(legalCase);
        return document;
    }

    private DocumentPage createPage(String id, DocumentGroup group, int orderIndex) {
        DocumentPage page = new DocumentPage();
        page.setId(id);
        page.setAssignedGroup(group);
        page.setGroupOrderIndex(orderIndex);
        page.setMoveStatus(PageMoveStatus.NONE);
        page.setPageIndex(orderIndex);
        return page;
    }

    private DocumentPage createPageWithDocument(String id, DocumentGroup group, int orderIndex, CaseDocument document) {
        DocumentPage page = createPage(id, group, orderIndex);
        page.setSourceDocument(document);
        return page;
    }

    private PageGroupMapping createMapping(String id, DocumentPage page, DocumentGroup group, int orderIndex) {
        PageGroupMapping mapping = new PageGroupMapping();
        mapping.setId(id);
        mapping.setPage(page);
        mapping.setGroup(group);
        mapping.setOrderIndex(orderIndex);
        mapping.setIsPrimary(true);
        mapping.setMoveStatus(PageMoveStatus.NONE);
        mapping.setWorkspaceId("test-workspace");
        return mapping;
    }

    private PageGroupMapping createPendingMapping(String id, DocumentPage page, DocumentGroup group, int orderIndex,
            PageGroupMapping sourceMapping) {
        PageGroupMapping mapping = createMapping(id, page, group, orderIndex);
        mapping.setIsPrimary(false);
        mapping.setMoveStatus(PageMoveStatus.PENDING_IN);
        mapping.setSourceMapping(sourceMapping);
        mapping.setPreviousOrderIndex(sourceMapping != null ? sourceMapping.getOrderIndex() : null);
        return mapping;
    }

    /**
     * Helper to create mappings for a list of pages in a group. Used to mock
     * findVisibleMappingsByGroupIdOrdered for intra-group reorder tests.
     */
    private List<PageGroupMapping> createMappingsForPages(List<DocumentPage> pages, DocumentGroup group) {
        return pages.stream()
            .map(page -> createMapping(page.getId(), page, group,
                    page.getGroupOrderIndex() != null ? page.getGroupOrderIndex() : 0))
            .toList();
    }

}
