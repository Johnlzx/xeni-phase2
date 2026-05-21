package com.cosxai.legalcase.service.stream.confirmprocess;

import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.domain.PageMoveStatus;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.repository.PageGroupMappingRepository;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.FluxSink;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConfirmProcessConversationServiceTest {

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private PageGroupMappingRepository pageGroupMappingRepository;

    @Mock
    private CaseMessageFactory caseMessageFactory;

    @Mock
    private ConversationStreamSupport support;

    @Mock
    private FluxSink<String> sink;

    @Captor
    private ArgumentCaptor<Map<String, Object>> metadataCaptor;

    @Captor
    private ArgumentCaptor<Map<String, Object>> variablesCaptor;

    private ConfirmProcessConversationService service;

    @BeforeEach
    void setUp() {
        service = new ConfirmProcessConversationService(documentGroupRepository, pageGroupMappingRepository,
                caseMessageFactory, support);
    }

    @Nested
    @DisplayName("emitUserConfirmationRequest()")
    class EmitUserConfirmationRequest {

        @Test
        @DisplayName("should build metadata and emit message")
        @SuppressWarnings("unchecked")
        void shouldBuildMetadataAndEmitMessage() {
            // Given
            String caseId = "case-1";
            ConfirmProcessWorkflowContext ctx = new ConfirmProcessWorkflowContext(sink, caseId,
                    StreamConversationRequest.builder().build());
            List<String> groupIds = List.of("g1", "g2");
            String userDescription = "Process these documents";

            DocumentGroup group1 = mock(DocumentGroup.class);
            when(group1.getId()).thenReturn("g1");
            when(group1.getConfirmedCategory()).thenReturn(null);
            when(group1.getSuggestedCategory()).thenReturn(DocumentType.DocumentCategory.FINANCIAL);
            when(group1.getStatus()).thenReturn(GroupStatus.PENDING_REVIEW);

            DocumentGroup group2 = mock(DocumentGroup.class);
            when(group2.getId()).thenReturn("g2");
            when(group2.getConfirmedCategory()).thenReturn(DocumentType.DocumentCategory.IDENTITY);
            when(group2.getStatus()).thenReturn(GroupStatus.DRAFT);

            when(documentGroupRepository.findAllById(groupIds)).thenReturn(List.of(group1, group2));
            when(pageGroupMappingRepository.findByGroupIdsOrdered(groupIds))
                .thenReturn(List.of(createMapping("g1", PageMoveStatus.NONE), createMapping("g1", PageMoveStatus.NONE),
                        createMapping("g1", PageMoveStatus.MOVED_OUT)));

            ConversationMessageDto expectedDto = ConversationMessageDto.builder().id("msg-1").build();
            when(caseMessageFactory.buildUserCommandConfirmAndProcess(eq(caseId), eq(userDescription), any(Map.class)))
                .thenReturn(expectedDto);

            // When
            ConversationMessageDto result = service.emitUserConfirmationRequest(ctx, groupIds, userDescription);

            // Then
            verify(support).emit(eq(sink), eq("conversationMessage"), eq(expectedDto));
            assertThat(result).isSameAs(expectedDto);
        }

        @Test
        @DisplayName("should handle empty group ids")
        @SuppressWarnings("unchecked")
        void shouldHandleEmptyGroupIds() {
            // Given
            String caseId = "case-1";
            ConfirmProcessWorkflowContext ctx = new ConfirmProcessWorkflowContext(sink, caseId,
                    StreamConversationRequest.builder().build());
            List<String> groupIds = List.of();
            String userDescription = "Process these";

            ConversationMessageDto expectedDto = ConversationMessageDto.builder().id("msg-2").build();
            when(caseMessageFactory.buildUserCommandConfirmAndProcess(eq(caseId), eq(userDescription),
                    metadataCaptor.capture()))
                .thenReturn(expectedDto);

            // When
            service.emitUserConfirmationRequest(ctx, groupIds, userDescription);

            // Then
            Map<String, Object> capturedMetadata = metadataCaptor.getValue();
            assertThat(capturedMetadata).doesNotContainKey("groups");
            assertThat(capturedMetadata).containsEntry("groupCount", 0);
        }

        @Test
        @DisplayName("should include user description")
        @SuppressWarnings("unchecked")
        void shouldIncludeUserDescription() {
            // Given
            String caseId = "case-1";
            ConfirmProcessWorkflowContext ctx = new ConfirmProcessWorkflowContext(sink, caseId,
                    StreamConversationRequest.builder().build());
            List<String> groupIds = List.of();
            String userDescription = "Process these";

            ConversationMessageDto expectedDto = ConversationMessageDto.builder().id("msg-3").build();
            when(caseMessageFactory.buildUserCommandConfirmAndProcess(eq(caseId), eq("Process these"), any(Map.class)))
                .thenReturn(expectedDto);

            // When
            service.emitUserConfirmationRequest(ctx, groupIds, userDescription);

            // Then
            verify(caseMessageFactory).buildUserCommandConfirmAndProcess(eq(caseId), eq("Process these"),
                    any(Map.class));
        }

    }

    @Nested
    @DisplayName("emitProcessingStarted()")
    class EmitProcessingStarted {

        @Test
        @DisplayName("should build processing variables and emit")
        @SuppressWarnings("unchecked")
        void shouldBuildProcessingVariablesAndEmit() {
            // Given
            String caseId = "case-1";
            ConfirmProcessWorkflowContext ctx = new ConfirmProcessWorkflowContext(sink, caseId,
                    StreamConversationRequest.builder().build());
            List<String> groupIds = List.of("g1");
            String batchId = "batch-1";

            ConversationMessageDto expectedDto = ConversationMessageDto.builder().id("msg-4").build();
            when(caseMessageFactory.buildBatchProcessingStartedMessage(eq(caseId), isNull(), variablesCaptor.capture()))
                .thenReturn(expectedDto);

            // When
            service.emitProcessingStarted(ctx, groupIds, batchId);

            // Then
            Map<String, Object> capturedVariables = variablesCaptor.getValue();
            assertThat(capturedVariables).containsEntry("batchId", "batch-1");
            assertThat(capturedVariables).containsEntry("totalGroups", 1);
            assertThat(capturedVariables).containsEntry("groupIds", List.of("g1"));
            verify(support).emit(eq(sink), eq("conversationMessage"), eq(expectedDto));
        }

        @Test
        @DisplayName("should return created dto")
        @SuppressWarnings("unchecked")
        void shouldReturnCreatedDto() {
            // Given
            String caseId = "case-1";
            ConfirmProcessWorkflowContext ctx = new ConfirmProcessWorkflowContext(sink, caseId,
                    StreamConversationRequest.builder().build());
            List<String> groupIds = List.of("g1");
            String batchId = "batch-1";

            ConversationMessageDto expectedDto = ConversationMessageDto.builder().id("msg-5").build();
            when(caseMessageFactory.buildBatchProcessingStartedMessage(eq(caseId), isNull(), any(Map.class)))
                .thenReturn(expectedDto);

            // When
            ConversationMessageDto result = service.emitProcessingStarted(ctx, groupIds, batchId);

            // Then
            assertThat(result).isSameAs(expectedDto);
        }

    }

    @Nested
    @DisplayName("buildGroupInfo (tested via emitUserConfirmationRequest)")
    class BuildGroupInfo {

        @Test
        @DisplayName("should map group data correctly")
        @SuppressWarnings("unchecked")
        void shouldMapGroupDataCorrectly() {
            // Given
            String caseId = "case-1";
            ConfirmProcessWorkflowContext ctx = new ConfirmProcessWorkflowContext(sink, caseId,
                    StreamConversationRequest.builder().build());
            List<String> groupIds = List.of("g1");

            DocumentGroup group1 = mock(DocumentGroup.class);
            when(group1.getId()).thenReturn("g1");
            when(group1.getConfirmedCategory()).thenReturn(null);
            when(group1.getSuggestedCategory()).thenReturn(DocumentType.DocumentCategory.FINANCIAL);
            when(group1.getStatus()).thenReturn(GroupStatus.COMPLETED);

            when(documentGroupRepository.findAllById(groupIds)).thenReturn(List.of(group1));
            when(pageGroupMappingRepository.findByGroupIdsOrdered(groupIds))
                .thenReturn(List.of(createMapping("g1", PageMoveStatus.NONE), createMapping("g1", PageMoveStatus.NONE),
                        createMapping("g1", PageMoveStatus.PENDING_IN)));

            ConversationMessageDto expectedDto = ConversationMessageDto.builder().id("msg-6").build();
            when(caseMessageFactory.buildUserCommandConfirmAndProcess(eq(caseId), any(), metadataCaptor.capture()))
                .thenReturn(expectedDto);

            // When
            service.emitUserConfirmationRequest(ctx, groupIds, "desc");

            // Then
            Map<String, Object> capturedMetadata = metadataCaptor.getValue();
            assertThat(capturedMetadata).containsKey("groups");
            List<Map<String, Object>> groups = (List<Map<String, Object>>) capturedMetadata.get("groups");
            assertThat(groups).hasSize(1);

            Map<String, Object> groupInfo = groups.get(0);
            assertThat(groupInfo).containsEntry("id", "g1");
            assertThat(groupInfo).containsEntry("category", DocumentType.DocumentCategory.FINANCIAL);
            assertThat(groupInfo).containsEntry("status", "COMPLETED");
            assertThat(groupInfo).containsEntry("pageCount", 3L);
        }

        @Test
        @DisplayName("should skip missing groups")
        @SuppressWarnings("unchecked")
        void shouldSkipMissingGroups() {
            // Given
            String caseId = "case-1";
            ConfirmProcessWorkflowContext ctx = new ConfirmProcessWorkflowContext(sink, caseId,
                    StreamConversationRequest.builder().build());
            List<String> groupIds = List.of("g1", "g2");

            DocumentGroup group1 = mock(DocumentGroup.class);
            when(group1.getId()).thenReturn("g1");
            when(group1.getConfirmedCategory()).thenReturn(DocumentType.DocumentCategory.IDENTITY);
            when(group1.getStatus()).thenReturn(GroupStatus.DRAFT);

            // Repository only returns g1, not g2
            when(documentGroupRepository.findAllById(groupIds)).thenReturn(List.of(group1));
            when(pageGroupMappingRepository.findByGroupIdsOrdered(groupIds)).thenReturn(List.of());

            ConversationMessageDto expectedDto = ConversationMessageDto.builder().id("msg-7").build();
            when(caseMessageFactory.buildUserCommandConfirmAndProcess(eq(caseId), any(), metadataCaptor.capture()))
                .thenReturn(expectedDto);

            // When
            service.emitUserConfirmationRequest(ctx, groupIds, "desc");

            // Then
            Map<String, Object> capturedMetadata = metadataCaptor.getValue();
            List<Map<String, Object>> groups = (List<Map<String, Object>>) capturedMetadata.get("groups");
            assertThat(groups).hasSize(1);
            assertThat(groups.get(0)).containsEntry("id", "g1");
        }

        @Test
        @DisplayName("should use confirmed category over suggested")
        @SuppressWarnings("unchecked")
        void shouldUseConfirmedCategoryOverSuggested() {
            // Given
            String caseId = "case-1";
            ConfirmProcessWorkflowContext ctx = new ConfirmProcessWorkflowContext(sink, caseId,
                    StreamConversationRequest.builder().build());
            List<String> groupIds = List.of("g1");

            DocumentGroup group1 = mock(DocumentGroup.class);
            when(group1.getId()).thenReturn("g1");
            when(group1.getConfirmedCategory()).thenReturn(DocumentType.DocumentCategory.EMPLOYMENT);
            when(group1.getStatus()).thenReturn(GroupStatus.PENDING_REVIEW);

            when(documentGroupRepository.findAllById(groupIds)).thenReturn(List.of(group1));
            when(pageGroupMappingRepository.findByGroupIdsOrdered(groupIds)).thenReturn(List.of());

            ConversationMessageDto expectedDto = ConversationMessageDto.builder().id("msg-8").build();
            when(caseMessageFactory.buildUserCommandConfirmAndProcess(eq(caseId), any(), metadataCaptor.capture()))
                .thenReturn(expectedDto);

            // When
            service.emitUserConfirmationRequest(ctx, groupIds, "desc");

            // Then
            Map<String, Object> capturedMetadata = metadataCaptor.getValue();
            List<Map<String, Object>> groups = (List<Map<String, Object>>) capturedMetadata.get("groups");
            assertThat(groups).hasSize(1);
            // Confirmed category should be used since it is non-null
            assertThat(groups.get(0)).containsEntry("category", DocumentType.DocumentCategory.EMPLOYMENT);
        }

    }

    private PageGroupMapping createMapping(String groupId, PageMoveStatus moveStatus) {
        DocumentGroup group = new DocumentGroup();
        group.setId(groupId);

        PageGroupMapping mapping = new PageGroupMapping();
        mapping.setGroup(group);
        mapping.setMoveStatus(moveStatus);
        return mapping;
    }

}
