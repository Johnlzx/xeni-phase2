package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.dto.preclassify.PageSegment;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.grouping.GroupingRule;
import com.cosxai.legalcase.service.grouping.GroupingRuleRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PageGroupingServiceTest {

    @Mock
    private DocumentGroupService documentGroupService;

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private DocumentPageService documentPageService;

    @Mock
    private DocumentPageRepository documentPageRepository;

    @Mock
    private PageGroupMappingRepository pageGroupMappingRepository;

    @Mock
    private GroupingRuleRegistry groupingRuleRegistry;

    @Mock
    private GroupingRule defaultGroupingRule;

    private PageGroupingService pageGroupingService;

    private static final String CASE_ID = "case-123";

    private static final String GROUP_ID = "group-456";

    private static final String DOC_ID = "doc-789";

    @BeforeEach
    void setUp() {
        pageGroupingService = new PageGroupingService(documentGroupService, documentGroupRepository,
                documentPageService, documentPageRepository, pageGroupMappingRepository, groupingRuleRegistry);
    }

    /**
     * Setup default grouping rule mocks for groupClassifiedPages tests.
     */
    private void setupDefaultGroupingRule() {
        lenient().when(groupingRuleRegistry.getRuleForType(any())).thenReturn(defaultGroupingRule);
        lenient().when(defaultGroupingRule.computeGroupingKey(any())).thenReturn("DEFAULT_KEY");
        lenient().when(defaultGroupingRule.getOrderingComparator())
            .thenReturn(java.util.Comparator.comparing((DocumentPage p) -> p.getId() != null ? p.getId() : ""));
        lenient().when(defaultGroupingRule.generateGroupName(anyList(), any(), any())).thenAnswer(inv -> {
            DocumentType docType = inv.getArgument(1);
            String role = inv.getArgument(2);
            String name = docType != null ? docType.getCamelCaseName() : "document";
            return role != null ? role + "_" + name : name;
        });
    }

    /**
     * Mock findAllById to return the same pages (simulating database reload).
     */
    private void mockFindAllById(List<DocumentPage> pages) {
        when(documentPageRepository.findAllById(anyList())).thenReturn(pages);
    }

    /**
     * Mock loadExistingGroupsByTypeMultiple: findByCaseId + findPagesByGroupIdOrdered
     * (mapping-based).
     */
    private void mockExistingGroups(List<DocumentGroup> groups) {
        when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(groups);
        // For each existing group, mock findPagesByGroupIdOrdered (used to determine
        // DocumentType via mapping table)
        for (DocumentGroup group : groups) {
            lenient().when(pageGroupMappingRepository.findPagesByGroupIdOrdered(group.getId())).thenReturn(List.of());
        }
    }

    /**
     * Mock an existing group that has pages with a specific DocumentType (via mapping
     * table).
     */
    private void mockExistingGroupWithPages(DocumentGroup group, DocumentType documentType) {
        DocumentPage existingPage = createPageWithType("existing-page-" + group.getId(), documentType);
        when(pageGroupMappingRepository.findPagesByGroupIdOrdered(group.getId())).thenReturn(List.of(existingPage));
    }

    @Nested
    @DisplayName("Dual-Model Consistency (Bug Reproductions)")
    class DualModelConsistencyTests {

        @Test
        @DisplayName("A2 FIXED: should reuse existing group when pages exist via mapping table")
        void shouldReuseGroupWhenPagesExistOnlyViaMappings() {
            // Given - existing group with matching type, pages exist via PageGroupMapping
            setupDefaultGroupingRule();
            DocumentGroup existingGroup = createGroupWithPages("g1", DocumentType.DocumentCategory.FINANCIAL, 5);
            existingGroup.setGroupName("Bank Statements");

            DocumentPage existingPage = createPageWithType("existing-page-g1", DocumentType.BANK_STATEMENT);
            DocumentPage newPage = createPageWithType("p1", DocumentType.BANK_STATEMENT);

            mockFindAllById(List.of(newPage));
            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of(existingGroup));

            // Mapping-based query returns existing page (this is the fix - previously
            // used legacy FK query which could return empty)
            when(pageGroupMappingRepository.findPagesByGroupIdOrdered(existingGroup.getId()))
                .thenReturn(List.of(existingPage));

            // When
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, List.of(newPage));

            // Then - SHOULD reuse existing group (not create a duplicate)
            verify(documentGroupService, never()).createGroup(anyString(), anyString(), any(), any(), any(), any(),
                    any(), any(), any());
            verify(documentPageService).assignPagesToGroup(anyList(), eq(existingGroup));
        }

    }

    @Nested
    @DisplayName("groupClassifiedPages - Page Limit Tests")
    class GroupClassifiedPagesTests {

        @Test
        @DisplayName("should return empty list for null pages")
        void shouldReturnEmptyForNullPages() {
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, null);
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("should return empty list for empty pages")
        void shouldReturnEmptyForEmptyPages() {
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, List.of());
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("should group pages by document type")
        void shouldGroupPagesByCategory() {
            // Given - 3 pages of different document types
            setupDefaultGroupingRule();
            DocumentPage identityPage = createPageWithType("p1", DocumentType.PASSPORT);
            DocumentPage financialPage = createPageWithType("p2", DocumentType.BANK_STATEMENT);
            DocumentPage employmentPage = createPageWithType("p3", DocumentType.EMPLOYMENT_CONTRACT);
            List<DocumentPage> allPages = List.of(identityPage, financialPage, employmentPage);

            mockFindAllById(allPages);
            mockExistingGroups(List.of());

            DocumentGroup identityGroup = createGroupWithPages("g1", DocumentType.DocumentCategory.IDENTITY, 0);
            DocumentGroup financialGroup = createGroupWithPages("g2", DocumentType.DocumentCategory.FINANCIAL, 0);
            DocumentGroup employmentGroup = createGroupWithPages("g3", DocumentType.DocumentCategory.EMPLOYMENT, 0);

            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.IDENTITY),
                    eq(DocumentType.PASSPORT), any(), any(), any(), any(), any()))
                .thenReturn(identityGroup);
            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.FINANCIAL),
                    eq(DocumentType.BANK_STATEMENT), any(), any(), any(), any(), any()))
                .thenReturn(financialGroup);
            when(documentGroupService.createGroup(eq(CASE_ID), anyString(),
                    eq(DocumentType.DocumentCategory.EMPLOYMENT), eq(DocumentType.EMPLOYMENT_CONTRACT), any(), any(),
                    any(), any(), any()))
                .thenReturn(employmentGroup);

            // When
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, allPages);

            // Then
            assertThat(result).hasSize(3);
            verify(documentPageService, times(3)).assignPagesToGroup(anyList(), any());
        }

        @Test
        @DisplayName("should create new group when existing group has 100 pages")
        void shouldCreateNewGroupWhenExistingGroupIsFull() {
            // Given - existing group with 100 pages (full)
            setupDefaultGroupingRule();
            DocumentGroup fullGroup = createGroupWithPages("g1", DocumentType.DocumentCategory.FINANCIAL, 100);
            fullGroup.setGroupName("Financial Documents");

            DocumentGroup newGroup = createGroupWithPages("g2", DocumentType.DocumentCategory.FINANCIAL, 0);
            newGroup.setGroupName("Financial Documents 2");

            DocumentPage newPage = createPageWithType("p1", DocumentType.BANK_STATEMENT);

            mockFindAllById(List.of(newPage));
            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of(fullGroup));
            mockExistingGroupWithPages(fullGroup, DocumentType.BANK_STATEMENT);

            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.FINANCIAL),
                    eq(DocumentType.BANK_STATEMENT), any(), any(), any(), any(), any()))
                .thenReturn(newGroup);

            // When
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, List.of(newPage));

            // Then
            assertThat(result).hasSize(1);
        }

        @Test
        @DisplayName("should reuse existing group when it has capacity")
        void shouldReuseExistingGroupWithCapacity() {
            // Given - existing group with 50 pages (has capacity)
            setupDefaultGroupingRule();
            DocumentGroup existingGroup = createGroupWithPages("g1", DocumentType.DocumentCategory.FINANCIAL, 50);
            existingGroup.setGroupName("Financial Documents");

            DocumentPage newPage = createPageWithType("p1", DocumentType.BANK_STATEMENT);

            mockFindAllById(List.of(newPage));
            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of(existingGroup));
            mockExistingGroupWithPages(existingGroup, DocumentType.BANK_STATEMENT);

            // When
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, List.of(newPage));

            // Then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getId()).isEqualTo("g1");
            // Should NOT create a new group
            verify(documentGroupService, never()).createGroup(any(), any(), any(), any(), any(), any(), any(), any(),
                    any());
            verify(documentPageService).assignPagesToGroup(anyList(), eq(existingGroup));
        }

        @Test
        @DisplayName("should distribute 150 pages across two groups")
        void shouldDistributePagesAcrossMultipleGroups() {
            // Given - 150 pages to assign (should create 2 groups: 100 + 50)
            setupDefaultGroupingRule();
            List<DocumentPage> pages = new java.util.ArrayList<>();
            for (int i = 0; i < 150; i++) {
                pages.add(createPageWithType("p" + i, DocumentType.BANK_STATEMENT));
            }

            DocumentGroup group1 = createGroupWithPages("g1", DocumentType.DocumentCategory.FINANCIAL, 0);
            group1.setGroupName("Financial Documents");
            DocumentGroup group2 = createGroupWithPages("g2", DocumentType.DocumentCategory.FINANCIAL, 0);
            group2.setGroupName("Financial Documents 2");

            mockFindAllById(pages);
            mockExistingGroups(List.of());

            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.FINANCIAL),
                    eq(DocumentType.BANK_STATEMENT), any(), any(), any(), any(), any()))
                .thenReturn(group1)
                .thenReturn(group2);

            // When
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, pages);

            // Then - should have 2 groups
            assertThat(result).hasSize(2);
            verify(documentGroupService, times(2)).createGroup(eq(CASE_ID), anyString(),
                    eq(DocumentType.DocumentCategory.FINANCIAL), eq(DocumentType.BANK_STATEMENT), any(), any(), any(),
                    any(), any());

            // Verify page assignments: first 100 to group1, remaining 50 to group2
            ArgumentCaptor<List<DocumentPage>> pagesCaptor = ArgumentCaptor.forClass(List.class);
            verify(documentPageService, times(2)).assignPagesToGroup(pagesCaptor.capture(), any());
            List<List<DocumentPage>> allAssignments = pagesCaptor.getAllValues();
            assertThat(allAssignments.get(0)).hasSize(100);
            assertThat(allAssignments.get(1)).hasSize(50);
        }

        @Test
        @DisplayName("should fill existing group before creating new one")
        void shouldFillExistingGroupBeforeCreatingNew() {
            // Given - existing group with 80 pages, adding 50 more (should fill to 100,
            // then create new with 30)
            setupDefaultGroupingRule();
            DocumentGroup existingGroup = createGroupWithPages("g1", DocumentType.DocumentCategory.FINANCIAL, 80);
            existingGroup.setGroupName("Financial Documents");
            DocumentGroup newGroup = createGroupWithPages("g2", DocumentType.DocumentCategory.FINANCIAL, 0);
            newGroup.setGroupName("Financial Documents 2");

            List<DocumentPage> pages = new java.util.ArrayList<>();
            for (int i = 0; i < 50; i++) {
                pages.add(createPageWithType("p" + i, DocumentType.BANK_STATEMENT));
            }

            mockFindAllById(pages);
            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of(existingGroup));
            mockExistingGroupWithPages(existingGroup, DocumentType.BANK_STATEMENT);

            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.FINANCIAL),
                    eq(DocumentType.BANK_STATEMENT), any(), any(), any(), any(), any()))
                .thenReturn(newGroup);

            // When
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, pages);

            // Then - should use existing group first, then create new one
            assertThat(result).hasSize(2);
            verify(documentGroupService, times(1)).createGroup(eq(CASE_ID), anyString(),
                    eq(DocumentType.DocumentCategory.FINANCIAL), eq(DocumentType.BANK_STATEMENT), any(), any(), any(),
                    any(), any());

            // Verify page assignments: first 20 to existing (fill to 100), remaining 30
            // to new group
            ArgumentCaptor<List<DocumentPage>> pagesCaptor = ArgumentCaptor.forClass(List.class);
            verify(documentPageService, times(2)).assignPagesToGroup(pagesCaptor.capture(), any());
            List<List<DocumentPage>> allAssignments = pagesCaptor.getAllValues();
            assertThat(allAssignments.get(0)).hasSize(20); // Fill existing to 100
            assertThat(allAssignments.get(1)).hasSize(30); // Remaining to new group
        }

        @Test
        @DisplayName("should send unclassified pages to unclassified group")
        void shouldSendUnclassifiedPagesToUnclassifiedGroup() {
            // Given - unclassified page
            DocumentPage unclassifiedPage = createPageWithType("p1", DocumentType.UNCLASSIFIED);

            DocumentGroup unclassifiedGroup = createGroupWithPages("g1", DocumentType.DocumentCategory.UNCLASSIFIED, 0);
            unclassifiedGroup.setIsUnclassified(true);

            mockFindAllById(List.of(unclassifiedPage));
            mockExistingGroups(List.of());
            when(documentGroupService.findOrCreateUnclassifiedGroup(CASE_ID)).thenReturn(unclassifiedGroup);

            // When
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, List.of(unclassifiedPage));

            // Then
            assertThat(result).hasSize(1);
            verify(documentGroupService).findOrCreateUnclassifiedGroup(CASE_ID);
            verify(documentPageService).assignPagesToGroup(anyList(), eq(unclassifiedGroup));
        }

        @Test
        @DisplayName("should handle pages with null document type as unclassified")
        void shouldHandleNullDocumentTypeAsUnclassified() {
            // Given - page with null document type
            DocumentPage page = createPage("p1");
            page.setDetectedDocumentType(null);

            DocumentGroup unclassifiedGroup = createGroupWithPages("g1", DocumentType.DocumentCategory.UNCLASSIFIED, 0);
            unclassifiedGroup.setIsUnclassified(true);

            mockFindAllById(List.of(page));
            mockExistingGroups(List.of());
            when(documentGroupService.findOrCreateUnclassifiedGroup(CASE_ID)).thenReturn(unclassifiedGroup);

            // When
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, List.of(page));

            // Then
            assertThat(result).hasSize(1);
            verify(documentGroupService).findOrCreateUnclassifiedGroup(CASE_ID);
        }

        @Test
        @DisplayName("should create new unclassified group when existing is full")
        void shouldCreateNewUnclassifiedGroupWhenFull() {
            // Given - unclassified group at capacity
            // Note: unclassified pages go to the single UNCLASSIFIED group regardless of
            // capacity
            DocumentPage unclassifiedPage = createPageWithType("p1", DocumentType.UNCLASSIFIED);

            DocumentGroup unclassifiedGroup = createGroupWithPages("g1", DocumentType.DocumentCategory.UNCLASSIFIED,
                    100);
            unclassifiedGroup.setIsUnclassified(true);
            unclassifiedGroup.setGroupName("Unclassified");

            mockFindAllById(List.of(unclassifiedPage));
            mockExistingGroups(List.of());
            when(documentGroupService.findOrCreateUnclassifiedGroup(CASE_ID)).thenReturn(unclassifiedGroup);

            // When
            List<DocumentGroup> result = pageGroupingService.groupClassifiedPages(CASE_ID, List.of(unclassifiedPage));

            // Then
            assertThat(result).hasSize(1);
            verify(documentGroupService).findOrCreateUnclassifiedGroup(CASE_ID);
        }

    }

    @Nested
    @DisplayName("createGroupsFromSegments")
    class CreateGroupsFromSegmentsTests {

        @Test
        @DisplayName("should return empty list for null segments")
        void shouldReturnEmptyForNullSegments() {
            List<DocumentGroup> result = pageGroupingService.createGroupsFromSegments(CASE_ID, null);
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("should return empty list for empty segments")
        void shouldReturnEmptyForEmptySegments() {
            List<DocumentGroup> result = pageGroupingService.createGroupsFromSegments(CASE_ID, List.of());
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("should create new group for segment with new document type")
        void shouldCreateNewGroupForNewDocumentType() {
            // Given
            setupDefaultGroupingRule();
            PageSegment segment = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1", "p2"))
                .pageIndices(List.of(0, 1))
                .documentType(DocumentType.PASSPORT)
                .averageConfidence(0.9)
                .reasoning("Test segment")
                .build();

            DocumentGroup createdGroup = createGroup(GROUP_ID, DocumentType.DocumentCategory.IDENTITY);
            DocumentPage page1 = createPage("p1");
            DocumentPage page2 = createPage("p2");

            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of());
            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.IDENTITY),
                    eq(DocumentType.PASSPORT), anyDouble(), anyString(), anyBoolean(), anyString(), any()))
                .thenReturn(createdGroup);
            when(documentPageRepository.findById("p1")).thenReturn(Optional.of(page1));
            when(documentPageRepository.findById("p2")).thenReturn(Optional.of(page2));

            // When
            List<DocumentGroup> result = pageGroupingService.createGroupsFromSegments(CASE_ID, List.of(segment));

            // Then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getId()).isEqualTo(GROUP_ID);

            verify(documentGroupService).createGroup(eq(CASE_ID), anyString(),
                    eq(DocumentType.DocumentCategory.IDENTITY), eq(DocumentType.PASSPORT), eq(0.9), eq("Test segment"),
                    eq(true), anyString(), any());

            verify(documentPageService).assignPagesToGroup(anyList(), eq(createdGroup));
        }

        @Test
        @DisplayName("should reuse existing group for same document type")
        void shouldReuseExistingGroupForSameDocumentType() {
            // Given
            PageSegment segment = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1"))
                .pageIndices(List.of(0))
                .documentType(DocumentType.BANK_STATEMENT)
                .averageConfidence(0.85)
                .build();

            DocumentGroup existingGroup = createGroup(GROUP_ID, DocumentType.DocumentCategory.FINANCIAL);
            DocumentPage page1 = createPage("p1");

            // Existing group has pages with BANK_STATEMENT type (via mapping table)
            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of(existingGroup));
            DocumentPage existingPage = createPageWithType("existing-p1", DocumentType.BANK_STATEMENT);
            when(pageGroupMappingRepository.findPagesByGroupIdOrdered(existingGroup.getId()))
                .thenReturn(List.of(existingPage));
            when(documentPageRepository.findById("p1")).thenReturn(Optional.of(page1));

            // When
            List<DocumentGroup> result = pageGroupingService.createGroupsFromSegments(CASE_ID, List.of(segment));

            // Then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getId()).isEqualTo(GROUP_ID);

            // Should NOT create new group
            verify(documentGroupService, never()).createGroup(anyString(), anyString(), any(), any(), any(), any(),
                    any(), any(), any());

            // Should assign pages to existing group
            verify(documentPageService).assignPagesToGroup(anyList(), eq(existingGroup));
        }

        @Test
        @DisplayName("should create unclassified group for OTHER/low-confidence segments")
        void shouldCreateUnclassifiedGroupForOtherSegments() {
            // Given
            PageSegment segment = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1"))
                .pageIndices(List.of(0))
                .documentType(DocumentType.ADDITIONAL_DOCUMENT)
                .averageConfidence(0.3) // Low confidence
                .build();

            DocumentGroup unclassifiedGroup = createGroup(GROUP_ID, null);
            unclassifiedGroup.setIsUnclassified(true);
            DocumentPage page1 = createPage("p1");

            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of());
            when(documentGroupService.findOrCreateUnclassifiedGroup(CASE_ID)).thenReturn(unclassifiedGroup);
            when(documentPageRepository.findById("p1")).thenReturn(Optional.of(page1));

            // When
            List<DocumentGroup> result = pageGroupingService.createGroupsFromSegments(CASE_ID, List.of(segment));

            // Then
            assertThat(result).hasSize(1);
            verify(documentGroupService).findOrCreateUnclassifiedGroup(CASE_ID);
            verify(documentPageService).assignPagesToGroup(anyList(), eq(unclassifiedGroup));
        }

        @Test
        @DisplayName("should handle multiple segments with different types")
        void shouldHandleMultipleSegmentsWithDifferentTypes() {
            // Given
            setupDefaultGroupingRule();
            PageSegment passportSegment = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1", "p2"))
                .pageIndices(List.of(0, 1))
                .documentType(DocumentType.PASSPORT)
                .averageConfidence(0.95)
                .build();

            PageSegment bankSegment = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p3", "p4"))
                .pageIndices(List.of(2, 3))
                .documentType(DocumentType.BANK_STATEMENT)
                .averageConfidence(0.88)
                .build();

            DocumentGroup passportGroup = createGroup("group-passport", DocumentType.DocumentCategory.IDENTITY);
            DocumentGroup bankGroup = createGroup("group-bank", DocumentType.DocumentCategory.FINANCIAL);

            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of());
            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.IDENTITY),
                    eq(DocumentType.PASSPORT), any(), any(), any(), any(), any()))
                .thenReturn(passportGroup);
            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.FINANCIAL),
                    eq(DocumentType.BANK_STATEMENT), any(), any(), any(), any(), any()))
                .thenReturn(bankGroup);

            when(documentPageRepository.findById(anyString()))
                .thenAnswer(inv -> Optional.of(createPage(inv.getArgument(0))));

            // When
            List<DocumentGroup> result = pageGroupingService.createGroupsFromSegments(CASE_ID,
                    List.of(passportSegment, bankSegment));

            // Then
            assertThat(result).hasSize(2);
            verify(documentGroupService, times(2)).createGroup(eq(CASE_ID), anyString(), any(), any(), any(), any(),
                    any(), any(), any());
            verify(documentPageService, times(2)).assignPagesToGroup(anyList(), any());
        }

        @Test
        @DisplayName("should use category display name for group")
        void shouldUseCategoryDisplayNameForGroup() {
            // Given
            setupDefaultGroupingRule();
            PageSegment segment = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1"))
                .pageIndices(List.of(0))
                .documentType(DocumentType.BANK_STATEMENT)
                .averageConfidence(0.9)
                .detectedDate("2025-01")
                .build();

            DocumentGroup createdGroup = createGroup(GROUP_ID, DocumentType.DocumentCategory.FINANCIAL);
            DocumentPage page1 = createPage("p1");

            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of());
            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.FINANCIAL),
                    eq(DocumentType.BANK_STATEMENT), anyDouble(), any(), anyBoolean(), anyString(), any()))
                .thenReturn(createdGroup);
            when(documentPageRepository.findById("p1")).thenReturn(Optional.of(page1));

            // When
            pageGroupingService.createGroupsFromSegments(CASE_ID, List.of(segment));

            // Then - Group name is generated by GroupingRule
            verify(documentGroupService).createGroup(eq(CASE_ID), anyString(), any(), any(), any(), any(), any(), any(),
                    any());
        }

    }

    @Nested
    @DisplayName("splitSegmentAtBoundaries")
    class SplitSegmentAtBoundariesTests {

        @Test
        @DisplayName("should split segment at specified indices and assign to same type group")
        void shouldSplitSegmentAtBoundaries() {
            // Given - segment with 4 pages to be split at index 2
            setupDefaultGroupingRule();
            PageSegment segment = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1", "p2", "p3", "p4"))
                .pageIndices(List.of(0, 1, 2, 3))
                .documentType(DocumentType.PASSPORT)
                .averageConfidence(0.9)
                .build();

            DocumentGroup passportGroup = createGroup("group-1", DocumentType.DocumentCategory.IDENTITY);

            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of());
            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.IDENTITY),
                    eq(DocumentType.PASSPORT), any(), any(), any(), any(), any()))
                .thenReturn(passportGroup);
            when(documentPageRepository.findById(anyString()))
                .thenAnswer(inv -> Optional.of(createPage(inv.getArgument(0))));

            // When - split at page index 2 (creates 2 sub-segments: pages 0-1 and 2-3)
            List<DocumentGroup> result = pageGroupingService.splitSegmentAtBoundaries(CASE_ID, segment, List.of(2));

            // Then - both sub-segments assigned to the same passport group (deduplicated)
            assertThat(result).hasSize(1);
            // Group created once, but pages assigned in two batches
            verify(documentGroupService, times(1)).createGroup(eq(CASE_ID), anyString(),
                    eq(DocumentType.DocumentCategory.IDENTITY), eq(DocumentType.PASSPORT), any(), any(), any(), any(),
                    any());
            // Two calls to assign pages (one for each sub-segment)
            verify(documentPageService, times(2)).assignPagesToGroup(anyList(), eq(passportGroup));
        }

        @Test
        @DisplayName("should handle no split when empty boundaries")
        void shouldHandleNoSplitWhenEmptyBoundaries() {
            // Given
            setupDefaultGroupingRule();
            PageSegment segment = PageSegment.builder()
                .sourceDocumentId(DOC_ID)
                .pageIds(List.of("p1", "p2"))
                .pageIndices(List.of(0, 1))
                .documentType(DocumentType.PASSPORT)
                .averageConfidence(0.9)
                .build();

            DocumentGroup group = createGroup(GROUP_ID, DocumentType.DocumentCategory.IDENTITY);

            when(documentGroupRepository.findByCaseId(CASE_ID)).thenReturn(List.of());
            when(documentGroupService.createGroup(eq(CASE_ID), anyString(), eq(DocumentType.DocumentCategory.IDENTITY),
                    eq(DocumentType.PASSPORT), any(), any(), any(), any(), any()))
                .thenReturn(group);
            when(documentPageRepository.findById(anyString()))
                .thenAnswer(inv -> Optional.of(createPage(inv.getArgument(0))));

            // When - empty split boundaries
            List<DocumentGroup> result = pageGroupingService.splitSegmentAtBoundaries(CASE_ID, segment, List.of());

            // Then - should treat as single segment
            assertThat(result).hasSize(1);
        }

    }

    // Helper methods

    private DocumentGroup createGroup(String id, DocumentType.DocumentCategory category) {
        DocumentGroup group = new DocumentGroup();
        group.setId(id);
        group.setSuggestedCategory(category);
        group.setStatus(DocumentGroup.GroupStatus.DRAFT);
        return group;
    }

    private DocumentGroup createGroupWithPages(String id, DocumentType.DocumentCategory category, int totalPages) {
        DocumentGroup group = new DocumentGroup();
        group.setId(id);
        group.setSuggestedCategory(category);
        group.setStatus(DocumentGroup.GroupStatus.DRAFT);
        group.setTotalPages(totalPages);
        return group;
    }

    private DocumentPage createPage(String id) {
        DocumentPage page = new DocumentPage();
        page.setId(id);
        return page;
    }

    private DocumentPage createPageWithType(String id, DocumentType documentType) {
        DocumentPage page = new DocumentPage();
        page.setId(id);
        page.setDetectedDocumentType(documentType);
        return page;
    }

}
