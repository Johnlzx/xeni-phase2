package com.cosxai.legalcase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.Disposable;
import reactor.core.publisher.FluxSink;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * Tests to verify SSE connection memory leak fixes in StreamConnectionManager.
 * <p>
 * FIXED ISSUES: 1. Now has periodic cleanup of stale/cancelled connections 2. Now has max
 * connection limit 3. Proactively removes cancelled connections during sendToStream 4.
 * Connection TTL (time-to-live) prevents infinite lifetime
 */
@DisplayName("StreamConnectionManager Memory Leak Tests")
class StreamConnectionManagerMemoryLeakTest {

    private StreamConnectionManager streamConnectionManager;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        streamConnectionManager = new StreamConnectionManager(objectMapper);
        // Set test values via reflection since @Value won't work in unit tests
        ReflectionTestUtils.setField(streamConnectionManager, "maxConnectionLifetimeSeconds", 1800L);
        ReflectionTestUtils.setField(streamConnectionManager, "cleanupIntervalSeconds", 60L);
        ReflectionTestUtils.setField(streamConnectionManager, "maxConnections", 10000);
    }

    @Nested
    @DisplayName("Fix Validation Tests")
    class FixValidationTests {

        @Test
        @DisplayName("FIXED: forceCleanup removes cancelled connections")
        void shouldRemoveCancelledConnections_onForceCleanup() {
            // Given: Multiple connections, some cancelled
            for (int i = 0; i < 10; i++) {
                FluxSink<String> mockSink = mock(FluxSink.class);
                // Half are cancelled
                when(mockSink.isCancelled()).thenReturn(i % 2 == 0);
                streamConnectionManager.registerStream("message-" + i, mockSink);
            }

            assertThat(streamConnectionManager.getActiveStreamCount()).isEqualTo(10);

            // When: Force cleanup
            streamConnectionManager.forceCleanup();

            // Then: Cancelled connections are removed
            assertThat(streamConnectionManager.getActiveStreamCount())
                .as("FIXED: forceCleanup removes cancelled connections")
                .isEqualTo(5);
        }

        @Test
        @DisplayName("FIXED: sendToStream proactively removes cancelled connections")
        void shouldRemoveCancelledConnection_onSendToStream() {
            FluxSink<String> mockSink = mock(FluxSink.class);
            when(mockSink.isCancelled()).thenReturn(false);

            String messageId = "dead-connection";
            streamConnectionManager.registerStream(messageId, mockSink);

            assertThat(streamConnectionManager.getActiveStreamCount()).isEqualTo(1);

            // Simulate connection becoming cancelled
            when(mockSink.isCancelled()).thenReturn(true);

            // When: Try to send - should proactively remove the cancelled connection
            boolean sent = streamConnectionManager.sendToStream(messageId, "test", Map.of("data", "value"));

            assertThat(sent).isFalse();

            // FIXED: Connection removed during send
            assertThat(streamConnectionManager.getActiveStreamCount())
                .as("FIXED: Cancelled connection removed during send attempt")
                .isEqualTo(0);
        }

        @Test
        @DisplayName("FIXED: Max connection limit is enforced")
        void shouldEnforceMaxConnectionLimit() {
            // Set a small limit for testing
            ReflectionTestUtils.setField(streamConnectionManager, "maxConnections", 100);

            // Try to add more than the limit
            for (int i = 0; i < 150; i++) {
                FluxSink<String> mockSink = mock(FluxSink.class);
                when(mockSink.isCancelled()).thenReturn(false);
                streamConnectionManager.registerStream("msg-" + i, mockSink);
            }

            // FIXED: Only 100 connections accepted
            assertThat(streamConnectionManager.getActiveStreamCount()).as("FIXED: Max connection limit enforced")
                .isEqualTo(100);
        }

        @Test
        @DisplayName("onCancel callback properly removes connection")
        void shouldRemoveConnection_whenOnCancelTriggered() {
            AtomicReference<Disposable> cancelCallback = new AtomicReference<>();
            FluxSink<String> mockSink = mock(FluxSink.class);
            when(mockSink.isCancelled()).thenReturn(false);

            doAnswer(invocation -> {
                cancelCallback.set(invocation.getArgument(0));
                return null;
            }).when(mockSink).onCancel(any(Disposable.class));

            streamConnectionManager.registerStream("cancellable-connection", mockSink);
            assertThat(streamConnectionManager.getActiveStreamCount()).isEqualTo(1);

            // When: onCancel is triggered
            if (cancelCallback.get() != null) {
                cancelCallback.get().dispose();
            }

            assertThat(streamConnectionManager.getActiveStreamCount()).isEqualTo(0);
        }

        @Test
        @DisplayName("completeStream properly removes connection")
        void shouldRemoveConnection_whenCompleteStreamCalled() {
            FluxSink<String> mockSink = mock(FluxSink.class);
            when(mockSink.isCancelled()).thenReturn(false);

            streamConnectionManager.registerStream("completable-connection", mockSink);
            assertThat(streamConnectionManager.getActiveStreamCount()).isEqualTo(1);

            streamConnectionManager.completeStream("completable-connection");

            assertThat(streamConnectionManager.getActiveStreamCount()).isEqualTo(0);
            verify(mockSink).complete();
        }

    }

    @Nested
    @DisplayName("Connection Lifecycle Tests")
    class ConnectionLifecycleTests {

        @Test
        @DisplayName("Normal registration and send works correctly")
        void shouldRegisterAndSend() {
            FluxSink<String> mockSink = mock(FluxSink.class);
            when(mockSink.isCancelled()).thenReturn(false);

            streamConnectionManager.registerStream("test-msg", mockSink);

            boolean sent = streamConnectionManager.sendToStream("test-msg", "event", Map.of("key", "value"));

            assertThat(sent).isTrue();
            verify(mockSink).next(anyString());
        }

        @Test
        @DisplayName("errorStream removes connection")
        void shouldRemoveConnection_whenErrorStreamCalled() {
            FluxSink<String> mockSink = mock(FluxSink.class);
            when(mockSink.isCancelled()).thenReturn(false);

            streamConnectionManager.registerStream("error-connection", mockSink);
            assertThat(streamConnectionManager.getActiveStreamCount()).isEqualTo(1);

            streamConnectionManager.errorStream("error-connection", new RuntimeException("Test error"));

            assertThat(streamConnectionManager.getActiveStreamCount()).isEqualTo(0);
            verify(mockSink).error(any(RuntimeException.class));
        }

        @Test
        @DisplayName("Exception during send removes connection")
        void shouldRemoveConnection_whenSendThrowsException() {
            FluxSink<String> mockSink = mock(FluxSink.class);
            when(mockSink.isCancelled()).thenReturn(false);
            doThrow(new RuntimeException("Send failed")).when(mockSink).next(anyString());

            streamConnectionManager.registerStream("bad-connection", mockSink);

            boolean sent = streamConnectionManager.sendToStream("bad-connection", "test", Map.of());

            assertThat(sent).isFalse();
            assertThat(streamConnectionManager.getActiveStreamCount()).isEqualTo(0);
        }

    }

}
