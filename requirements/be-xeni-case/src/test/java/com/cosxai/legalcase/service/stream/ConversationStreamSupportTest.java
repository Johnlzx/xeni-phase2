package com.cosxai.legalcase.service.stream;

import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.domain.CaseStatus;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.service.CaseService;
import com.cosxai.legalcase.service.ProgressManager;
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

import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ConversationStreamSupport Tests")
class ConversationStreamSupportTest {

    @Mock
    private CaseService caseService;

    @Mock
    private ProgressManager progressManager;

    @Mock
    private FluxSink<String> sink;

    @Captor
    private ArgumentCaptor<Object> dataCaptor;

    @Captor
    private ArgumentCaptor<String> eventNameCaptor;

    private Executor directExecutor;

    private ConversationStreamSupport support;

    private static final String CASE_ID = "test-case-id";

    private static final String WORKSPACE_ID = "workspace-123";

    @BeforeEach
    void setUp() {
        directExecutor = Runnable::run;
        support = new ConversationStreamSupport(caseService, directExecutor, progressManager);
    }

    @Nested
    @DisplayName("Emit")
    class Emit {

        @Test
        @DisplayName("Should serialize and send to sink")
        void emit_shouldSerializeAndSendToSink() {
            // Given
            Map<String, Object> data = Map.of("key", "value");
            when(progressManager.createSseEvent("event", data)).thenReturn("formatted");

            // When
            support.emit(sink, "event", data);

            // Then
            verify(sink).next("formatted");
        }

    }

    @Nested
    @DisplayName("Emit Error")
    class EmitError {

        @Test
        @DisplayName("Should send error event with timestamp")
        @SuppressWarnings("unchecked")
        void emitError_shouldSendErrorEventWithTimestamp() {
            // Given
            when(progressManager.createSseEvent(anyString(), any())).thenReturn("error-event");

            // When
            support.emitError(sink, "error_event", "something failed");

            // Then
            verify(progressManager).createSseEvent(eq("error_event"), dataCaptor.capture());
            Map<String, Object> capturedData = (Map<String, Object>) dataCaptor.getValue();
            assertThat(capturedData).containsKey("error");
            assertThat(capturedData).containsKey("timestamp");
            assertThat(capturedData.get("error")).isEqualTo("something failed");
        }

    }

    @Nested
    @DisplayName("Emit Progress")
    class EmitProgress {

        @Test
        @DisplayName("Should calculate percentage correctly")
        @SuppressWarnings("unchecked")
        void emitProgress_shouldCalculatePercentage() {
            // Given
            when(progressManager.createSseEvent(anyString(), any())).thenReturn("progress-event");

            // When
            support.emitProgress(sink, "progress_event", 3, 10);

            // Then
            verify(progressManager).createSseEvent(eq("progress_event"), dataCaptor.capture());
            Map<String, Object> capturedData = (Map<String, Object>) dataCaptor.getValue();
            assertThat(capturedData.get("current")).isEqualTo(3);
            assertThat(capturedData.get("total")).isEqualTo(10);
            assertThat(capturedData.get("percentage")).isEqualTo(30);
        }

        @Test
        @DisplayName("Should handle zero total gracefully")
        @SuppressWarnings("unchecked")
        void emitProgress_shouldHandleZeroTotal() {
            // Given
            when(progressManager.createSseEvent(anyString(), any())).thenReturn("progress-event");

            // When
            support.emitProgress(sink, "progress_event", 0, 0);

            // Then
            verify(progressManager).createSseEvent(eq("progress_event"), dataCaptor.capture());
            Map<String, Object> capturedData = (Map<String, Object>) dataCaptor.getValue();
            assertThat(capturedData.get("percentage")).isEqualTo(0);
        }

    }

    @Nested
    @DisplayName("Emit Started")
    class EmitStarted {

        @Test
        @DisplayName("Should include totalFiles and caseId")
        @SuppressWarnings("unchecked")
        void emitStarted_shouldIncludeTotalFilesAndCaseId() {
            // Given
            when(progressManager.createSseEvent(anyString(), any())).thenReturn("started-event");

            // When
            support.emitStarted(sink, "started_event", 5, CASE_ID);

            // Then
            verify(progressManager).createSseEvent(eq("started_event"), dataCaptor.capture());
            Map<String, Object> capturedData = (Map<String, Object>) dataCaptor.getValue();
            assertThat(capturedData.get("totalFiles")).isEqualTo(5);
            assertThat(capturedData.get("caseId")).isEqualTo(CASE_ID);
        }

    }

    @Nested
    @DisplayName("Update Case Status")
    class UpdateCaseStatus {

        @Test
        @DisplayName("Should update when case is active")
        void updateCaseStatus_shouldUpdateWhenCaseIsActive() {
            // Given
            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getStatus()).thenReturn(CaseStatus.READY_TO_FILL);
            when(caseService.findLegalCaseByIdAndWorkspaceId(CASE_ID, WORKSPACE_ID)).thenReturn(legalCase);

            // When
            support.updateCaseStatus(CASE_ID, WORKSPACE_ID, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);

            // Then
            verify(caseService).updateCaseStatus(CASE_ID, WORKSPACE_ID, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
        }

        @Test
        @DisplayName("Should skip for PRE_CREATED status")
        void updateCaseStatus_shouldSkipForPreCreatedStatus() {
            // Given
            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getStatus()).thenReturn(CaseStatus.PRE_CREATED);
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);

            // When
            support.updateCaseStatus(CASE_ID, null, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);

            // Then
            verify(caseService, never()).updateCaseStatus(anyString(), anyString(), any(CaseDocumentationStatus.class));
        }

        @Test
        @DisplayName("Should skip for PENDING_ACTIVATION status")
        void updateCaseStatus_shouldSkipForPendingActivationStatus() {
            // Given
            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getStatus()).thenReturn(CaseStatus.PENDING_ACTIVATION);
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);

            // When
            support.updateCaseStatus(CASE_ID, null, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);

            // Then
            verify(caseService, never()).updateCaseStatus(anyString(), anyString(), any(CaseDocumentationStatus.class));
        }

        @Test
        @DisplayName("Should use workspace-aware lookup when workspaceId provided")
        void updateCaseStatus_shouldUseWorkspaceAwareLookup() {
            // Given
            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getStatus()).thenReturn(CaseStatus.READY_TO_FILL);
            when(caseService.findLegalCaseByIdAndWorkspaceId(CASE_ID, WORKSPACE_ID)).thenReturn(legalCase);

            // When
            support.updateCaseStatus(CASE_ID, WORKSPACE_ID, CaseDocumentationStatus.DOCUMENTATION_COMPLETE);

            // Then
            verify(caseService).findLegalCaseByIdAndWorkspaceId(CASE_ID, WORKSPACE_ID);
            verify(caseService, never()).findLegalCaseById(anyString());
        }

    }

    @Nested
    @DisplayName("Validation")
    class Validation {

        @Test
        @DisplayName("Should delegate validation to CaseService without exception")
        void validateCaseNotInProcessing_shouldDelegateToCaseService() {
            // Given
            LegalCase legalCase = mock(LegalCase.class);
            when(legalCase.getDocStatus()).thenReturn(CaseDocumentationStatus.DOCUMENTATION_COMPLETE);
            when(caseService.findLegalCaseById(CASE_ID)).thenReturn(legalCase);

            // When
            support.validateCaseNotInProcessing(CASE_ID);

            // Then
            verify(caseService).findLegalCaseById(CASE_ID);
        }

    }

    @Nested
    @DisplayName("Async Execution")
    class AsyncExecution {

        @Test
        @DisplayName("Should delegate to executor")
        void runAsync_shouldDelegateToExecutor() {
            // Given
            AtomicBoolean taskRan = new AtomicBoolean(false);

            // When
            support.runAsync(() -> taskRan.set(true));

            // Then
            assertThat(taskRan).isTrue();
        }

    }

}
