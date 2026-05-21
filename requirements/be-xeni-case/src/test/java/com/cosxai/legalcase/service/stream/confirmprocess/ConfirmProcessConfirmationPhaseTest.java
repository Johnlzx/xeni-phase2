package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.domain.DocumentType.DocumentCategory;
import com.cosxai.legalcase.dto.preclassify.GroupConfirmation;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.DocumentPageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConfirmProcessConfirmationPhaseTest {

    @Mock
    private DocumentGroupService documentGroupService;

    @Mock
    private DocumentPageService documentPageService;

    private ConfirmProcessConfirmationPhase confirmationPhase;

    private static final String GROUP_ID_1 = "group-1";

    private static final String GROUP_ID_2 = "group-2";

    @BeforeEach
    void setUp() {
        confirmationPhase = new ConfirmProcessConfirmationPhase(documentGroupService, documentPageService);
    }

    @Nested
    @DisplayName("PageGroupMapping confirmation")
    class PageGroupMappingConfirmation {

        @Test
        @DisplayName("should confirm pending page mappings before confirming group")
        void shouldConfirmPendingPageMappingsBeforeConfirmingGroup() {
            // Given
            GroupConfirmation confirmation = GroupConfirmation.builder()
                .groupId(GROUP_ID_1)
                .confirmedCategory(DocumentCategory.IDENTITY)
                .isEvidence(false)
                .build();

            DocumentGroup group = createDocumentGroup(GROUP_ID_1, GroupStatus.MERGED);
            when(documentPageService.confirmPendingPagesInGroup(GROUP_ID_1)).thenReturn(3);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_1), any(), anyBoolean(), any())).thenReturn(group);

            // When
            confirmationPhase.confirmGroups(List.of(confirmation));

            // Then - verify order: confirm pending mappings, then confirm group
            InOrder inOrder = inOrder(documentPageService, documentGroupService);
            inOrder.verify(documentPageService).confirmPendingPagesInGroup(GROUP_ID_1);
            inOrder.verify(documentGroupService).confirmGroup(eq(GROUP_ID_1), any(), anyBoolean(), any());
        }

        @Test
        @DisplayName("should handle zero pending mappings gracefully")
        void shouldHandleZeroPendingMappingsGracefully() {
            // Given
            GroupConfirmation confirmation = GroupConfirmation.builder().groupId(GROUP_ID_1).isEvidence(false).build();

            DocumentGroup group = createDocumentGroup(GROUP_ID_1, GroupStatus.MERGED);
            when(documentPageService.confirmPendingPagesInGroup(GROUP_ID_1)).thenReturn(0);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_1), any(), anyBoolean(), any())).thenReturn(group);

            // When
            ConfirmProcessConfirmationPhase.ConfirmationResult result = confirmationPhase
                .confirmGroups(List.of(confirmation));

            // Then
            assertThat(result.groupsToProcess()).containsExactly(GROUP_ID_1);
            verify(documentPageService).confirmPendingPagesInGroup(GROUP_ID_1);
        }

        @Test
        @DisplayName("should not finalize outgoing pending moves during confirmation")
        void shouldNotFinalizeOutgoingPendingMovesDuringConfirmation() {
            // Given
            GroupConfirmation confirmation = GroupConfirmation.builder().groupId(GROUP_ID_1).isEvidence(false).build();

            DocumentGroup group = createDocumentGroup(GROUP_ID_1, GroupStatus.MERGED);
            when(documentPageService.confirmPendingPagesInGroup(GROUP_ID_1)).thenReturn(0);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_1), any(), anyBoolean(), any())).thenReturn(group);

            // When
            confirmationPhase.confirmGroups(List.of(confirmation));

            // Then
            verify(documentPageService, never()).finalizeOutgoingPendingMovesFromGroup(GROUP_ID_1);
        }

        @Test
        @DisplayName("should confirm pending mappings for each group in batch")
        void shouldConfirmPendingMappingsForEachGroupInBatch() {
            // Given
            GroupConfirmation confirmation1 = GroupConfirmation.builder().groupId(GROUP_ID_1).isEvidence(false).build();
            GroupConfirmation confirmation2 = GroupConfirmation.builder().groupId(GROUP_ID_2).isEvidence(false).build();

            DocumentGroup group1 = createDocumentGroup(GROUP_ID_1, GroupStatus.MERGED);
            DocumentGroup group2 = createDocumentGroup(GROUP_ID_2, GroupStatus.MERGED);

            when(documentPageService.confirmPendingPagesInGroup(anyString())).thenReturn(2);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_1), any(), anyBoolean(), any())).thenReturn(group1);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_2), any(), anyBoolean(), any())).thenReturn(group2);

            // When
            ConfirmProcessConfirmationPhase.ConfirmationResult result = confirmationPhase
                .confirmGroups(List.of(confirmation1, confirmation2));

            // Then
            assertThat(result.groupsToProcess()).containsExactly(GROUP_ID_1, GROUP_ID_2);
            verify(documentPageService).confirmPendingPagesInGroup(GROUP_ID_1);
            verify(documentPageService).confirmPendingPagesInGroup(GROUP_ID_2);
        }

    }

    @Nested
    @DisplayName("Evidence-only groups")
    class EvidenceOnlyGroups {

        @Test
        @DisplayName("should mark evidence-only group as COMPLETED and exclude from processing")
        void shouldMarkEvidenceOnlyGroupAsCompletedAndExcludeFromProcessing() {
            // Given
            GroupConfirmation confirmation = GroupConfirmation.builder().groupId(GROUP_ID_1).isEvidence(true).build();

            DocumentGroup group = createDocumentGroup(GROUP_ID_1, GroupStatus.MERGED);
            when(documentPageService.confirmPendingPagesInGroup(GROUP_ID_1)).thenReturn(0);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_1), any(), eq(true), any())).thenReturn(group);

            // When
            ConfirmProcessConfirmationPhase.ConfirmationResult result = confirmationPhase
                .confirmGroups(List.of(confirmation));

            // Then
            assertThat(result.groupsToProcess()).isEmpty();
            verify(documentGroupService).updateStatus(GROUP_ID_1, GroupStatus.COMPLETED);
        }

        @Test
        @DisplayName("should still confirm pending mappings for evidence-only groups")
        void shouldStillConfirmPendingMappingsForEvidenceOnlyGroups() {
            // Given
            GroupConfirmation confirmation = GroupConfirmation.builder().groupId(GROUP_ID_1).isEvidence(true).build();

            DocumentGroup group = createDocumentGroup(GROUP_ID_1, GroupStatus.MERGED);
            when(documentPageService.confirmPendingPagesInGroup(GROUP_ID_1)).thenReturn(2);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_1), any(), eq(true), any())).thenReturn(group);

            // When
            confirmationPhase.confirmGroups(List.of(confirmation));

            // Then - pending mappings should still be confirmed even for evidence-only
            // groups
            verify(documentPageService).confirmPendingPagesInGroup(GROUP_ID_1);
        }

    }

    @Nested
    @DisplayName("Mixed groups")
    class MixedGroups {

        @Test
        @DisplayName("should handle mix of regular and evidence-only groups")
        void shouldHandleMixOfRegularAndEvidenceOnlyGroups() {
            // Given
            GroupConfirmation regularGroup = GroupConfirmation.builder().groupId(GROUP_ID_1).isEvidence(false).build();
            GroupConfirmation evidenceGroup = GroupConfirmation.builder().groupId(GROUP_ID_2).isEvidence(true).build();

            DocumentGroup group1 = createDocumentGroup(GROUP_ID_1, GroupStatus.MERGED);
            DocumentGroup group2 = createDocumentGroup(GROUP_ID_2, GroupStatus.MERGED);

            when(documentPageService.confirmPendingPagesInGroup(anyString())).thenReturn(0);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_1), any(), eq(false), any())).thenReturn(group1);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_2), any(), eq(true), any())).thenReturn(group2);

            // When
            ConfirmProcessConfirmationPhase.ConfirmationResult result = confirmationPhase
                .confirmGroups(List.of(regularGroup, evidenceGroup));

            // Then
            assertThat(result.groupsToProcess()).containsExactly(GROUP_ID_1);
            verify(documentGroupService).updateStatus(GROUP_ID_2, GroupStatus.COMPLETED);
            verify(documentGroupService, never()).updateStatus(eq(GROUP_ID_1), any());
        }

    }

    @Nested
    @DisplayName("Category confirmation")
    class CategoryConfirmation {

        @Test
        @DisplayName("should pass confirmed category to group service")
        void shouldPassConfirmedCategoryToGroupService() {
            // Given
            GroupConfirmation confirmation = GroupConfirmation.builder()
                .groupId(GROUP_ID_1)
                .confirmedCategory(DocumentCategory.FINANCIAL)
                .isEvidence(false)
                .build();

            DocumentGroup group = createDocumentGroup(GROUP_ID_1, GroupStatus.MERGED);
            when(documentPageService.confirmPendingPagesInGroup(GROUP_ID_1)).thenReturn(0);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_1), eq(DocumentCategory.FINANCIAL), eq(false), any()))
                .thenReturn(group);

            // When
            confirmationPhase.confirmGroups(List.of(confirmation));

            // Then
            verify(documentGroupService).confirmGroup(GROUP_ID_1, DocumentCategory.FINANCIAL, false, null);
        }

        @Test
        @DisplayName("should pass merge order to group service")
        void shouldPassMergeOrderToGroupService() {
            // Given
            List<String> mergeOrder = List.of("page-1", "page-3", "page-2");
            GroupConfirmation confirmation = GroupConfirmation.builder()
                .groupId(GROUP_ID_1)
                .mergeOrder(mergeOrder)
                .isEvidence(false)
                .build();

            DocumentGroup group = createDocumentGroup(GROUP_ID_1, GroupStatus.MERGED);
            when(documentPageService.confirmPendingPagesInGroup(GROUP_ID_1)).thenReturn(0);
            when(documentGroupService.confirmGroup(eq(GROUP_ID_1), any(), eq(false), eq(mergeOrder))).thenReturn(group);

            // When
            confirmationPhase.confirmGroups(List.of(confirmation));

            // Then
            verify(documentGroupService).confirmGroup(GROUP_ID_1, null, false, mergeOrder);
        }

    }

    private DocumentGroup createDocumentGroup(String groupId, GroupStatus status) {
        return DocumentGroup.builder().id(groupId).groupName("Test Group " + groupId).status(status).build();
    }

}
