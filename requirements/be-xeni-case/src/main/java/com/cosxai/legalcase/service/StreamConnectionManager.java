package com.cosxai.legalcase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.FluxSink;

import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Manages SSE stream connections for conversation messages.
 * <p>
 * Includes automatic cleanup of stale connections to prevent memory leaks in long-running
 * production environments.
 */
@Service
@Slf4j
public class StreamConnectionManager {

    /**
     * Wrapper to track connection metadata including creation time
     */
    private record StreamConnection(FluxSink<String> sink, Instant createdAt) {
    }

    private final Map<String, StreamConnection> activeStreams = new ConcurrentHashMap<>();

    private final ObjectMapper objectMapper;

    private final ScheduledExecutorService cleanupScheduler;

    /**
     * Maximum connection lifetime in seconds (default: 30 minutes)
     */
    @Value("${sse.connection.max-lifetime-seconds:1800}")
    private long maxConnectionLifetimeSeconds;

    /**
     * Cleanup interval in seconds (default: 60 seconds)
     */
    @Value("${sse.connection.cleanup-interval-seconds:60}")
    private long cleanupIntervalSeconds;

    /**
     * Maximum number of concurrent connections (default: 10000)
     */
    @Value("${sse.connection.max-connections:10000}")
    private int maxConnections;

    public StreamConnectionManager(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.cleanupScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "SSE-StreamConnection-Cleanup");
            t.setDaemon(true);
            return t;
        });
    }

    @PostConstruct
    public void init() {
        // Schedule periodic cleanup of stale connections
        cleanupScheduler.scheduleAtFixedRate(this::cleanupStaleConnections, cleanupIntervalSeconds,
                cleanupIntervalSeconds, TimeUnit.SECONDS);
        log.info("StreamConnectionManager initialized with cleanup interval={}s, maxLifetime={}s, maxConnections={}",
                cleanupIntervalSeconds, maxConnectionLifetimeSeconds, maxConnections);
    }

    @PreDestroy
    public void shutdown() {
        log.info("Shutting down StreamConnectionManager, active connections: {}", activeStreams.size());
        cleanupScheduler.shutdown();
        try {
            if (!cleanupScheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                cleanupScheduler.shutdownNow();
            }
        }
        catch (InterruptedException e) {
            cleanupScheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }

        // Complete all active streams gracefully
        activeStreams.forEach((messageId, conn) -> {
            try {
                if (!conn.sink().isCancelled()) {
                    conn.sink().complete();
                }
            }
            catch (Exception e) {
                log.warn("Error completing stream during shutdown: messageId={}", messageId, e);
            }
        });
        activeStreams.clear();
    }

    /**
     * Register a stream connection for a specific message. Enforces maximum connection
     * limit to prevent resource exhaustion.
     */
    public void registerStream(String messageId, FluxSink<String> sink) {
        // Enforce max connections limit
        if (activeStreams.size() >= maxConnections) {
            log.warn("Max connections limit reached ({}), rejecting new connection: messageId={}", maxConnections,
                    messageId);
            sink.error(new IllegalStateException("Server connection limit reached"));
            return;
        }

        StreamConnection connection = new StreamConnection(sink, Instant.now());
        activeStreams.put(messageId, connection);
        log.debug("Registered stream connection: messageId={}, active connections: {}", messageId,
                activeStreams.size());

        // Set up cancellation callback
        sink.onCancel(() -> {
            activeStreams.remove(messageId);
            log.debug("Stream connection cancelled: messageId={}", messageId);
        });

        sink.onDispose(() -> {
            activeStreams.remove(messageId);
            log.debug("Stream connection disposed: messageId={}", messageId);
        });
    }

    /**
     * Send SSE data to a specific stream. Also removes cancelled/dead connections
     * proactively.
     */
    public boolean sendToStream(String messageId, String eventType, Object data) {
        StreamConnection conn = activeStreams.get(messageId);
        if (conn != null && !conn.sink().isCancelled()) {
            try {
                String sseEvent = createSseEvent(eventType, data);
                conn.sink().next(sseEvent);
                return true;
            }
            catch (Exception e) {
                log.error("Failed to send stream data: messageId={}", messageId, e);
                activeStreams.remove(messageId);
                return false;
            }
        }
        // Proactively remove dead connection
        if (conn != null && conn.sink().isCancelled()) {
            activeStreams.remove(messageId);
            log.debug("Removed cancelled stream during send: messageId={}", messageId);
        }
        return false;
    }

    /**
     * Complete a stream connection
     */
    public void completeStream(String messageId) {
        StreamConnection conn = activeStreams.remove(messageId);
        if (conn != null && !conn.sink().isCancelled()) {
            conn.sink().complete();
            log.debug("Stream completed: messageId={}", messageId);
        }
    }

    /**
     * Send error to stream and close it
     */
    public void errorStream(String messageId, Throwable error) {
        StreamConnection conn = activeStreams.remove(messageId);
        if (conn != null && !conn.sink().isCancelled()) {
            conn.sink().error(error);
            log.debug("Stream errored: messageId={}", messageId);
        }
    }

    /**
     * Get active stream count
     */
    public int getActiveStreamCount() {
        return activeStreams.size();
    }

    /**
     * Get all active message IDs
     */
    public java.util.Set<String> getActiveMessageIds() {
        return activeStreams.keySet();
    }

    /**
     * Cleanup stale connections (cancelled, expired, or dead). Called periodically by the
     * cleanup scheduler.
     */
    private void cleanupStaleConnections() {
        int initialSize = activeStreams.size();
        int removedCancelled = 0;
        int removedExpired = 0;
        Instant now = Instant.now();
        Instant expirationThreshold = now.minusSeconds(maxConnectionLifetimeSeconds);

        Iterator<Map.Entry<String, StreamConnection>> iterator = activeStreams.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, StreamConnection> entry = iterator.next();
            StreamConnection conn = entry.getValue();

            // Remove cancelled connections
            if (conn.sink().isCancelled()) {
                iterator.remove();
                removedCancelled++;
                continue;
            }

            // Remove expired connections (older than maxConnectionLifetimeSeconds)
            if (conn.createdAt().isBefore(expirationThreshold)) {
                try {
                    conn.sink().complete();
                }
                catch (Exception e) {
                    log.warn("Error completing expired stream: messageId={}", entry.getKey(), e);
                }
                iterator.remove();
                removedExpired++;
            }
        }

        if (removedCancelled > 0 || removedExpired > 0) {
            log.info("Cleaned up SSE connections: cancelled={}, expired={}, remaining={} (was {})", removedCancelled,
                    removedExpired, activeStreams.size(), initialSize);
        }
    }

    /**
     * Force cleanup of all stale connections (for testing or manual trigger)
     */
    public void forceCleanup() {
        cleanupStaleConnections();
    }

    /**
     * Create properly formatted SSE event
     */
    private String createSseEvent(String eventType, Object data) {
        try {
            String jsonData = objectMapper.writeValueAsString(data);
            return String.format("event: %s\ndata: %s\n\n", eventType, jsonData);
        }
        catch (Exception e) {
            log.error("Error creating SSE event", e);
            return String.format("event: error\ndata: {\"error\": \"Failed to serialize data\"}\n\n");
        }
    }

}