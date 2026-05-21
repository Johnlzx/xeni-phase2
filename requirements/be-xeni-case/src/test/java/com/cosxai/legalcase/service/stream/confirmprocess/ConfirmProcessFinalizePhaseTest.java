package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.dto.preclassify.GroupConfirmation;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.FluxSink;

import java.util.List;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
@DisplayName("ConfirmProcessFinalizePhase Tests")
class ConfirmProcessFinalizePhaseTest {

    @Mock
    private DocumentGroupService documentGroupService;

    @Mock
    private ConversationStreamSupport support;

    @Mock
    private FluxSink<String> sink;

    private ConfirmProcessFinalizePhase finalizePhase;

    private static final String CASE_ID = "test-case-id";

    private static final String WORKSPACE_ID = "workspace-id";

    @BeforeEach
    void setUp() {
        finalizePhase = new ConfirmProcessFinalizePhase(documentGroupService, support);
    }

    @Test
    @DisplayName("Should set case status to DOCUMENTATION_COMPLETE and mark groups completed")
    void finalizeCase_shouldSetDocumentationCompleteAndUpdateGroups() {
        // Given
        ConfirmProcessWorkflowContext ctx = new ConfirmProcessWorkflowContext(sink, CASE_ID,
                new StreamConversationRequest());
        LegalCase caseSnapshot = new LegalCase();
        caseSnapshot.setWorkspaceId(WORKSPACE_ID);
        ctx.setCaseSnapshot(caseSnapshot);

        GroupConfirmation first = GroupConfirmation.builder().groupId("group-1").build();
        GroupConfirmation second = GroupConfirmation.builder().groupId("group-2").build();

        // When
        finalizePhase.finalizeCase(ctx, List.of(first, second));

        // Then
        var inOrder = inOrder(support, documentGroupService);
        inOrder.verify(support).updateCaseStatus(CASE_ID, WORKSPACE_ID, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
        inOrder.verify(documentGroupService).updateStatus("group-1", DocumentGroup.GroupStatus.COMPLETED);
        inOrder.verify(documentGroupService).updateStatus("group-2", DocumentGroup.GroupStatus.COMPLETED);

        verifyNoMoreInteractions(support, documentGroupService);
    }

}
