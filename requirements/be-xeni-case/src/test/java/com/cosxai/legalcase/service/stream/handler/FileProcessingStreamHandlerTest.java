package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.DocumentProcessingResponse;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.repository.DocumentGroupRepository;
import com.cosxai.legalcase.service.AssessmentService;
import com.cosxai.legalcase.service.BatchDocumentContextManager;
import com.cosxai.legalcase.service.CaseDocumentService;
import com.cosxai.legalcase.service.CaseMessageFactory;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.DocumentProcessingService;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.service.ProgressManager;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.FluxSink;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileProcessingStreamHandlerTest {

    @Mock
    private DocumentProcessingService documentProcessingService;

    @Mock
    private ProfileService profileService;

    @Mock
    private CaseDocumentService caseDocumentService;

    @Mock
    private DocumentGroupRepository documentGroupRepository;

    @Mock
    private AssessmentService assessmentService;

    @Mock
    private BatchDocumentContextManager batchContextManager;

    @Mock
    private ProgressManager progressManager;

    @Mock
    private CaseService caseService;

    @Mock
    private CaseMessageFactory caseMessageFactory;

    @Mock
    private ConversationStreamSupport support;

    @Mock
    private FluxSink<String> sink;

    private FileProcessingStreamHandler handler;

    private static final String CASE_ID = "case-123";

    private static final String WORKSPACE_ID = "ws-1";

    @BeforeEach
    void setUp() {
        handler = new FileProcessingStreamHandler(documentProcessingService, profileService, caseDocumentService,
                documentGroupRepository, assessmentService, batchContextManager, progressManager, caseService,
                caseMessageFactory, support);
    }

    @Nested
    @DisplayName("Supports")
    class Supports {

        @Test
        @DisplayName("should support file_processing type")
        void shouldSupportFileProcessingType() {
            // Given
            String messageType = "file_processing";

            // When
            boolean result = handler.supports(messageType);

            // Then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("should support FILE_PROCESSING type case insensitive")
        void shouldSupportCaseInsensitive() {
            // Given
            String messageType = "FILE_PROCESSING";

            // When
            boolean result = handler.supports(messageType);

            // Then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("should not support other types")
        void shouldNotSupportOtherTypes() {
            // Given
            String messageType = "email_draft";

            // When
            boolean result = handler.supports(messageType);

            // Then
            assertThat(result).isFalse();
        }

    }

    @Nested
    @DisplayName("ResolveDocumentIds")
    class ResolveDocumentIds {

        @Test
        @DisplayName("should use storage IDs when provided")
        void shouldUseStorageIdsWhenProvided() {
            // Given
            mockRunAsyncSynchronous();
            List<String> storageIds = List.of("s1", "s2");
            List<String> documentIds = List.of("d1", "d2");
            StreamConversationRequest request = StreamConversationRequest.builder()
                .storageIds(storageIds)
                .isCreateCase(false)
                .build();

            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            when(legalCase.getWorkspaceId()).thenReturn(WORKSPACE_ID);
            when(legalCase.getClientName()).thenReturn("John");
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
            when(caseDocumentService.createDocumentsFromStorageIds(CASE_ID, storageIds)).thenReturn(documentIds);
            stubCommonProcessingChain(legalCase, documentIds);

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            verify(caseDocumentService).createDocumentsFromStorageIds(CASE_ID, storageIds);
        }

        @Test
        @DisplayName("should fallback to document IDs when storage IDs are null")
        void shouldFallbackToDocumentIds() {
            // Given
            mockRunAsyncSynchronous();
            List<String> documentIds = List.of("d1");
            StreamConversationRequest request = StreamConversationRequest.builder()
                .storageIds(null)
                .documentIds(documentIds)
                .isCreateCase(false)
                .build();

            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            when(legalCase.getWorkspaceId()).thenReturn(WORKSPACE_ID);
            when(legalCase.getClientName()).thenReturn("John");
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
            stubCommonProcessingChain(legalCase, documentIds);

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            verify(caseDocumentService, never()).createDocumentsFromStorageIds(anyString(), any());
        }

        @Test
        @DisplayName("should emit error when both storage IDs and document IDs are empty")
        void shouldThrowWhenBothEmpty() {
            // Given
            mockRunAsyncSynchronous();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .storageIds(null)
                .documentIds(null)
                .isCreateCase(false)
                .build();

            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            when(legalCase.getWorkspaceId()).thenReturn(WORKSPACE_ID);
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
            when(progressManager.createSseEvent(eq("fileProcessingError"), any())).thenReturn("error-event");

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            verify(sink).next("error-event");
            verify(sink).complete();
        }

    }

    @Nested
    @DisplayName("HappyPath")
    class HappyPath {

        @Test
        @DisplayName("should process documents and emit profile summary")
        void shouldProcessDocumentsAndEmitProfileSummary() {
            // Given
            mockRunAsyncSynchronous();
            mockSupplyAsyncSynchronous();
            List<String> storageIds = List.of("s1");
            List<String> documentIds = List.of("d1");
            StreamConversationRequest request = StreamConversationRequest.builder()
                .storageIds(storageIds)
                .isCreateCase(false)
                .build();

            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            when(legalCase.getWorkspaceId()).thenReturn(WORKSPACE_ID);
            when(legalCase.getClientName()).thenReturn("John");
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
            when(caseDocumentService.createDocumentsFromStorageIds(CASE_ID, storageIds)).thenReturn(documentIds);

            Profile profile = mock(Profile.class);
            when(profile.getId()).thenReturn("p1");
            when(profileService.getOrCreateProfile(CASE_ID)).thenReturn(profile);

            DocumentContext batchContext = mock(DocumentContext.class);
            when(batchContext.getBatchId()).thenReturn("batch-1");
            when(batchContextManager.createBatchContext(eq(CASE_ID), eq("p1"), eq(documentIds), any()))
                .thenReturn(batchContext);

            DocumentProcessingResponse processingResponse = mock(DocumentProcessingResponse.class);
            when(processingResponse.isSuccess()).thenReturn(true);
            when(documentProcessingService.processDocumentWithStreaming(eq(CASE_ID), eq("p1"), eq("d1"), any(), any(),
                    any()))
                .thenReturn(processingResponse);

            ConversationMessageDto userMessage = ConversationMessageDto.builder().id("usr-1").build();
            when(caseMessageFactory.buildUserCommandAdditionalDocuments(eq(CASE_ID), any())).thenReturn(userMessage);

            ConversationMessageDto batchStartedMessage = ConversationMessageDto.builder().id("msg1").build();
            when(caseMessageFactory.buildBatchProcessingStartedMessage(eq(CASE_ID), any(), any()))
                .thenReturn(batchStartedMessage);

            ConversationMessageDto profileSummary = ConversationMessageDto.builder().id("summary-1").build();
            when(profileService.generateProfileSummaryResponse(CASE_ID)).thenReturn(profileSummary);
            when(caseMessageFactory.processTemplate(anyString(), any())).thenReturn("Summary content");
            when(profileService.calculateProfileCompletionPercentage(CASE_ID)).thenReturn(80);

            when(progressManager.createSseEvent(anyString(), any())).thenReturn("event-data");

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            verify(sink, atLeast(3)).next(anyString());
            verify(sink).complete();
            verify(support).updateCaseStatus(CASE_ID, WORKSPACE_ID, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
        }

    }

    @Nested
    @DisplayName("StatusManagement")
    class StatusManagement {

        @Test
        @DisplayName("should set status to IN_PROGRESS during processing")
        void shouldSetStatusToInProgressDuringProcessing() {
            // Given
            mockRunAsyncSynchronous();
            List<String> storageIds = List.of("s1");
            List<String> documentIds = List.of("d1");
            StreamConversationRequest request = StreamConversationRequest.builder()
                .storageIds(storageIds)
                .isCreateCase(false)
                .build();

            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            when(legalCase.getWorkspaceId()).thenReturn(WORKSPACE_ID);
            when(legalCase.getClientName()).thenReturn("John");
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
            when(caseDocumentService.createDocumentsFromStorageIds(CASE_ID, storageIds)).thenReturn(documentIds);
            stubCommonProcessingChain(legalCase, documentIds);

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            verify(support).updateCaseStatus(CASE_ID, WORKSPACE_ID, CaseDocumentationStatus.DOCUMENTATION_IN_PROGRESS);
        }

        @Test
        @DisplayName("should restore status on error")
        void shouldRestoreStatusOnError() {
            // Given
            mockRunAsyncSynchronous();
            StreamConversationRequest request = StreamConversationRequest.builder()
                .storageIds(List.of("s1"))
                .isCreateCase(false)
                .build();

            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            when(legalCase.getWorkspaceId()).thenReturn(WORKSPACE_ID);
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
            when(caseDocumentService.createDocumentsFromStorageIds(eq(CASE_ID), any())).thenReturn(List.of("d1"));

            // Stub buildRequestProcessingMessage dependencies to avoid NPE before
            // getOrCreateProfile
            ConversationMessageDto userMsg = ConversationMessageDto.builder().id("usr-msg").build();
            when(caseMessageFactory.buildUserCommandAdditionalDocuments(eq(CASE_ID), any())).thenReturn(userMsg);
            when(progressManager.createSseEvent(anyString(), any())).thenReturn("event-data");

            when(profileService.getOrCreateProfile(CASE_ID)).thenThrow(new RuntimeException("Profile error"));

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            verify(support).updateCaseStatus(CASE_ID, WORKSPACE_ID, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
        }

    }

    @Nested
    @DisplayName("WorkflowType")
    class WorkflowTypeTests {

        @Test
        @DisplayName("should use PROFILE_COLLECTION for multiple documents")
        void shouldUseProfileCollectionForMultipleDocuments() {
            // Given
            mockRunAsyncSynchronous();
            List<String> storageIds = List.of("s1", "s2");
            List<String> documentIds = List.of("d1", "d2");
            StreamConversationRequest request = StreamConversationRequest.builder()
                .storageIds(storageIds)
                .isCreateCase(false)
                .build();

            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            when(legalCase.getWorkspaceId()).thenReturn(WORKSPACE_ID);
            when(legalCase.getClientName()).thenReturn("John");
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);
            when(caseDocumentService.createDocumentsFromStorageIds(CASE_ID, storageIds)).thenReturn(documentIds);

            DocumentContext batchContext = mock(DocumentContext.class);
            when(batchContext.getBatchId()).thenReturn("batch-1");
            stubCommonProcessingChainWithContext(legalCase, documentIds, batchContext);

            // When
            handler.handle(sink, CASE_ID, request);

            // Then
            verify(batchContext, atLeast(1)).setWorkflowType(WorkflowType.PROFILE_COLLECTION);
        }

    }

    // ===== Helper Methods =====

    private void mockRunAsyncSynchronous() {
        doAnswer(inv -> {
            inv.<Runnable>getArgument(0).run();
            return null;
        }).when(support).runAsync(any());
    }

    @SuppressWarnings("unchecked")
    private void mockSupplyAsyncSynchronous() {
        doAnswer(inv -> {
            Supplier<?> s = inv.getArgument(0);
            return CompletableFuture.completedFuture(s.get());
        }).when(support).supplyAsync(any());
    }

    private void stubCommonProcessingChain(LegalCase legalCase, List<String> documentIds) {
        Profile profile = mock(Profile.class);
        when(profile.getId()).thenReturn("p1");
        when(profileService.getOrCreateProfile(CASE_ID)).thenReturn(profile);

        DocumentContext batchContext = mock(DocumentContext.class);
        when(batchContext.getBatchId()).thenReturn("batch-1");
        when(batchContextManager.createBatchContext(eq(CASE_ID), eq("p1"), eq(documentIds), any()))
            .thenReturn(batchContext);

        DocumentProcessingResponse processingResponse = mock(DocumentProcessingResponse.class);
        when(processingResponse.isSuccess()).thenReturn(true);
        when(documentProcessingService.processDocumentWithStreaming(eq(CASE_ID), eq("p1"), anyString(), any(), any(),
                any()))
            .thenReturn(processingResponse);

        mockSupplyAsyncSynchronous();

        ConversationMessageDto userMsg = ConversationMessageDto.builder().id("usr-msg").build();
        when(caseMessageFactory.buildUserCommandAdditionalDocuments(eq(CASE_ID), any())).thenReturn(userMsg);

        ConversationMessageDto batchMsg = ConversationMessageDto.builder().id("batch-msg").build();
        when(caseMessageFactory.buildBatchProcessingStartedMessage(eq(CASE_ID), any(), any())).thenReturn(batchMsg);

        ConversationMessageDto summaryMsg = ConversationMessageDto.builder().id("summary-msg").build();
        when(profileService.generateProfileSummaryResponse(CASE_ID)).thenReturn(summaryMsg);
        when(caseMessageFactory.processTemplate(anyString(), any())).thenReturn("Summary");
        when(profileService.calculateProfileCompletionPercentage(CASE_ID)).thenReturn(75);

        when(progressManager.createSseEvent(anyString(), any())).thenReturn("event-data");
    }

    private void stubCommonProcessingChainWithContext(LegalCase legalCase, List<String> documentIds,
            DocumentContext batchContext) {
        Profile profile = mock(Profile.class);
        when(profile.getId()).thenReturn("p1");
        when(profileService.getOrCreateProfile(CASE_ID)).thenReturn(profile);

        when(batchContextManager.createBatchContext(eq(CASE_ID), eq("p1"), eq(documentIds), any()))
            .thenReturn(batchContext);

        DocumentProcessingResponse processingResponse = mock(DocumentProcessingResponse.class);
        when(processingResponse.isSuccess()).thenReturn(true);
        when(documentProcessingService.processDocumentWithStreaming(eq(CASE_ID), eq("p1"), anyString(), any(), any(),
                any()))
            .thenReturn(processingResponse);

        mockSupplyAsyncSynchronous();

        ConversationMessageDto userMsg = ConversationMessageDto.builder().id("usr-msg").build();
        when(caseMessageFactory.buildUserCommandAdditionalDocuments(eq(CASE_ID), any())).thenReturn(userMsg);

        ConversationMessageDto batchMsg = ConversationMessageDto.builder().id("batch-msg").build();
        when(caseMessageFactory.buildBatchProcessingStartedMessage(eq(CASE_ID), any(), any())).thenReturn(batchMsg);

        ConversationMessageDto summaryMsg = ConversationMessageDto.builder().id("summary-msg").build();
        when(profileService.generateProfileSummaryResponse(CASE_ID)).thenReturn(summaryMsg);
        when(caseMessageFactory.processTemplate(anyString(), any())).thenReturn("Summary");
        when(profileService.calculateProfileCompletionPercentage(CASE_ID)).thenReturn(75);

        when(progressManager.createSseEvent(anyString(), any())).thenReturn("event-data");
    }

}
