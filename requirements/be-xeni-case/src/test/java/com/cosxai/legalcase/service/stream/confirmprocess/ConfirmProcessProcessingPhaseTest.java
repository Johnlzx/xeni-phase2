package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.GroupBatchProcessingService;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.FluxSink;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConfirmProcessProcessingPhaseTest {

    @Mock
    private GroupBatchProcessingService groupBatchProcessingService;

    @Mock
    private ProfileService profileService;

    @Mock
    private CaseService caseService;

    @Mock
    private ConversationStreamSupport support;

    @Mock
    private CaseMessageFactory caseMessageFactory;

    @Mock
    private ConfirmProcessConversationService confirmProcessConversationService;

    @Mock
    private FluxSink<String> sink;

    private ConfirmProcessProcessingPhase processingPhase;

    private static final String CASE_ID = "test-case-id";

    private static final String GROUP_ID_1 = "group-1";

    private static final String GROUP_ID_2 = "group-2";

    @BeforeEach
    void setUp() {
        processingPhase = new ConfirmProcessProcessingPhase(groupBatchProcessingService, profileService, caseService,
                support, caseMessageFactory, confirmProcessConversationService);
    }

    @Nested
    @DisplayName("Group processing")
    class GroupProcessing {

        @Test
        @DisplayName("should process groups and emit profile summary")
        void shouldProcessGroupsAndEmitProfileSummary() {
            // Given
            List<String> groupIds = List.of(GROUP_ID_1, GROUP_ID_2);
            ConfirmProcessWorkflowContext ctx = createContext();
            setupBasicMocks(groupIds);

            // When
            processingPhase.processGroups(ctx, groupIds);

            // Then - verify key interactions
            verify(groupBatchProcessingService).processAndConsolidate(eq(CASE_ID), eq(groupIds), eq(sink), any());
            verify(confirmProcessConversationService).emitProcessingStarted(any(), anyList(), anyString());
            verify(profileService).generateProfileSummaryResponse(eq(CASE_ID));
        }

        @Test
        @DisplayName("should handle empty group list gracefully")
        void shouldHandleEmptyGroupListGracefully() {
            // Given
            ConfirmProcessWorkflowContext ctx = createContext();

            // When
            processingPhase.processGroups(ctx, List.of());

            // Then - no processing should occur
            verifyNoInteractions(groupBatchProcessingService);
        }

        @Test
        @DisplayName("should handle null group list gracefully")
        void shouldHandleNullGroupListGracefully() {
            // Given
            ConfirmProcessWorkflowContext ctx = createContext();

            // When
            processingPhase.processGroups(ctx, null);

            // Then - no processing should occur
            verifyNoInteractions(groupBatchProcessingService);
        }

    }

    private void setupBasicMocks(List<String> groupIds) {
        DocumentContext batchContext = new DocumentContext();
        batchContext.setCaseId(CASE_ID);
        batchContext.setBatchId("batch-1");

        when(groupBatchProcessingService.processAndConsolidate(eq(CASE_ID), eq(groupIds), eq(sink), any()))
            .thenReturn(batchContext);

        ConversationMessageDto messageDto = ConversationMessageDto.builder().id("msg-1").build();
        when(confirmProcessConversationService.emitProcessingStarted(any(), anyList(), anyString()))
            .thenReturn(messageDto);

        when(profileService.generateProfileSummaryResponse(eq(CASE_ID)))
            .thenReturn(ConversationMessageDto.builder().build());

        // Mock LegalCase for conversation summary
        LegalCase legalCase = new LegalCase();
        legalCase.setId(CASE_ID);
        legalCase.setClientName("Test Client");
        legalCase.setDocStatus(CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS);
        when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
        when(profileService.calculateProfileCompletionPercentage(CASE_ID)).thenReturn(50);
    }

    private ConfirmProcessWorkflowContext createContext() {
        StreamConversationRequest request = new StreamConversationRequest();
        return new ConfirmProcessWorkflowContext(sink, CASE_ID, request);
    }

}
