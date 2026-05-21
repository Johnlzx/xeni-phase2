package com.cosxai.legalcase.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.FluxSink;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * Tests to verify SSE connection memory leak fixes in ProcessingStatusStreamer.
 * <p>
 * FIXED ISSUES: 1. Now has periodic cleanup of stale connections 2. Now has max
 * connections limit per case and total 3. forceCleanup method available for manual
 * cleanup 4. Empty case entries are properly removed
 */
@DisplayName("ProcessingStatusStreamer Memory Leak Tests")
class ProcessingStatusStreamerMemoryLeakTest {

    private ProcessingStatusStreamer streamer;

    @BeforeEach
    void setUp() {
        streamer = ProcessingStatusStreamer.getInstance();
        streamer.resetForTesting();
    }

    @Nested
    @DisplayName("Fix Validation Tests")
    class FixValidationTests {

        @Test
        @DisplayName("FIXED: forceCleanup removes cancelled sinks")
        void shouldRemoveCancelledSinks_onForceCleanup() {
            String caseId = "test-case";

            // Register some connections, some cancelled
            for (int i = 0; i < 10; i++) {
                FluxSink<String> mockSink = mock(FluxSink.class);
                when(mockSink.isCancelled()).thenReturn(i % 2 == 0); // Half cancelled
                streamer.registerSink(caseId, mockSink);
            }

            assertThat(streamer.getConnectionCount(caseId)).isEqualTo(10);

            // When: Force cleanup
            streamer.forceCleanup();

            // Then: Cancelled connections removed
            assertThat(streamer.getConnectionCount(caseId)).as("FIXED: forceCleanup removes cancelled connections")
                .isEqualTo(5);
        }

        @Test
        @DisplayName("FIXED: Empty case entries are removed during cleanup")
        void shouldRemoveEmptyCaseEntries_onForceCleanup() {
            // Create multiple cases with all cancelled sinks
            for (int i = 0; i < 5; i++) {
                String caseId = "empty-case-" + i;
                FluxSink<String> mockSink = mock(FluxSink.class);
                when(mockSink.isCancelled()).thenReturn(true);
                streamer.registerSink(caseId, mockSink);
            }

            assertThat(streamer.getTotalConnectionCount()).isEqualTo(5);

            // When: Force cleanup
            streamer.forceCleanup();

            // Then: All empty cases removed
            assertThat(streamer.getTotalConnectionCount()).as("FIXED: Empty case entries removed").isEqualTo(0);
        }

    }

    @Nested
    @DisplayName("Broadcast Cleanup Behavior Tests")
    class BroadcastCleanupBehaviorTests {

        @Test
        @DisplayName("broadcastProcessingUpdate removes cancelled sinks")
        void shouldRemoveCancelledSinks_onBroadcast() {
            String caseId = "test-case";

            FluxSink<String> liveSink = mock(FluxSink.class);
            FluxSink<String> deadSink = mock(FluxSink.class);

            when(liveSink.isCancelled()).thenReturn(false);
            when(deadSink.isCancelled()).thenReturn(true);

            streamer.registerSink(caseId, liveSink);
            streamer.registerSink(caseId, deadSink);

            assertThat(streamer.getConnectionCount(caseId)).isEqualTo(2);

            streamer.broadcastProcessingUpdate(caseId, "OCR", true, 50, "Processing");

            assertThat(streamer.getConnectionCount(caseId)).isEqualTo(1);
            verify(liveSink).next(anyString());
            verify(deadSink, never()).next(anyString());
        }

        @Test
        @DisplayName("broadcastProcessingCompleted removes cancelled sinks")
        void shouldRemoveCancelledSinks_onCompleteBroadcast() {
            String caseId = "test-case";

            FluxSink<String> liveSink = mock(FluxSink.class);
            FluxSink<String> deadSink = mock(FluxSink.class);

            when(liveSink.isCancelled()).thenReturn(false);
            when(deadSink.isCancelled()).thenReturn(true);

            streamer.registerSink(caseId, liveSink);
            streamer.registerSink(caseId, deadSink);

            streamer.broadcastProcessingCompleted(caseId, "Done", Map.of());

            assertThat(streamer.getConnectionCount(caseId)).isEqualTo(1);
        }

        @Test
        @DisplayName("broadcastProcessingError removes cancelled sinks")
        void shouldRemoveCancelledSinks_onErrorBroadcast() {
            String caseId = "test-case";

            FluxSink<String> liveSink = mock(FluxSink.class);
            FluxSink<String> deadSink = mock(FluxSink.class);

            when(liveSink.isCancelled()).thenReturn(false);
            when(deadSink.isCancelled()).thenReturn(true);

            streamer.registerSink(caseId, liveSink);
            streamer.registerSink(caseId, deadSink);

            streamer.broadcastProcessingError(caseId, "Error", "Details");

            assertThat(streamer.getConnectionCount(caseId)).isEqualTo(1);
        }

        @Test
        @DisplayName("Broadcast removes sinks that throw exceptions")
        void shouldRemoveSinks_thatThrowExceptions() {
            String caseId = "test-case";

            FluxSink<String> goodSink = mock(FluxSink.class);
            FluxSink<String> badSink = mock(FluxSink.class);

            when(goodSink.isCancelled()).thenReturn(false);
            when(badSink.isCancelled()).thenReturn(false);
            doThrow(new RuntimeException("Connection error")).when(badSink).next(anyString());

            streamer.registerSink(caseId, goodSink);
            streamer.registerSink(caseId, badSink);

            streamer.broadcastProcessingUpdate(caseId, "TEST", true, 50, "Test");

            assertThat(streamer.getConnectionCount(caseId)).isEqualTo(1);
        }

    }

    @Nested
    @DisplayName("Connection Lifecycle Tests")
    class ConnectionLifecycleTests {

        @Test
        @DisplayName("Normal registration and broadcast works correctly")
        void shouldRegisterAndBroadcast() {
            String caseId = "test-case";
            FluxSink<String> mockSink = mock(FluxSink.class);
            when(mockSink.isCancelled()).thenReturn(false);

            streamer.registerSink(caseId, mockSink);

            assertThat(streamer.getConnectionCount(caseId)).isEqualTo(1);

            streamer.broadcastProcessingUpdate(caseId, "OCR", true, 50, "Processing");

            verify(mockSink).next(anyString());
        }

        @Test
        @DisplayName("unregisterSink properly removes all cancelled connections for a case")
        void shouldRemoveCancelledConnections_onUnregister() {
            String caseId = "test-case";

            // Add some cancelled and some live sinks
            FluxSink<String> liveSink = mock(FluxSink.class);
            FluxSink<String> deadSink1 = mock(FluxSink.class);
            FluxSink<String> deadSink2 = mock(FluxSink.class);

            when(liveSink.isCancelled()).thenReturn(false);
            when(deadSink1.isCancelled()).thenReturn(true);
            when(deadSink2.isCancelled()).thenReturn(true);

            streamer.registerSink(caseId, liveSink);
            streamer.registerSink(caseId, deadSink1);
            streamer.registerSink(caseId, deadSink2);

            assertThat(streamer.getConnectionCount(caseId)).isEqualTo(3);

            streamer.unregisterSink(caseId);

            // Only live sink remains
            assertThat(streamer.getConnectionCount(caseId)).isEqualTo(1);
        }

    }

}
