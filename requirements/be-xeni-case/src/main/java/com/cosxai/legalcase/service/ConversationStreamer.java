package com.cosxai.legalcase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.FluxSink;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Unified conversation streaming service for managing all conversation-related SSE
 * streams Handles conversation messages, processing status, validation updates, and new
 * message notifications
 */
@Service
@Slf4j
public class ConversationStreamer {

    private static final ConversationStreamer INSTANCE = new ConversationStreamer();

    // Map of caseId to list of FluxSink connections
    private final Map<String, CopyOnWriteArrayList<FluxSink<String>>> connections = new ConcurrentHashMap<>();

    private final ObjectMapper objectMapper = new ObjectMapper();

    private ConversationStreamer() {
        // Singleton constructor
    }

    public static ConversationStreamer getInstance() {
        return INSTANCE;
    }

    /**
     * Register a new SSE sink for a case Thread-safe operation that allows multiple
     * concurrent connections per case
     */
    public void registerSink(String caseId, FluxSink<String> sink) {
        connections.computeIfAbsent(caseId, _key -> new CopyOnWriteArrayList<>()).add(sink);
        log.trace("Registered conversation SSE sink for case: {}, total connections: {}", caseId,
                connections.get(caseId).size());
    }

    /**
     * Unregister SSE sink for a case Cleans up closed/cancelled connections
     */
    public void unregisterSink(String caseId) {
        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        if (sinks != null) {
            // Remove cancelled or completed sinks
            sinks.removeIf(FluxSink::isCancelled);

            // Remove empty lists
            if (sinks.isEmpty()) {
                connections.remove(caseId);
                log.debug("Removed all conversation connections for case: {}", caseId);
            }
            else {
                log.debug("Cleaned up conversation connections for case: {}, remaining: {}", caseId, sinks.size());
            }
        }
    }

    /**
     * Broadcast new conversation message to all connected clients
     */
    public void broadcastNewMessage(String caseId, ConversationMessageDto message) {
        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        if (sinks == null || sinks.isEmpty()) {
            log.trace("No SSE connections for case: {}, skipping message broadcast", caseId);
            return;
        }

        String sseEvent = createSseEvent("new_message", message);

        // Broadcast to all connections, removing failed ones
        sinks.removeIf(sink -> {
            try {
                if (sink.isCancelled()) {
                    return true; // Remove cancelled sinks
                }
                sink.next(sseEvent);
                return false; // Keep successful sinks
            }
            catch (Exception e) {
                log.warn("Failed to send new message to client for case: {}, removing connection", caseId, e);
                return true; // Remove failed sinks
            }
        });

        log.trace("Broadcasted new message to {} connections for case: {}", sinks.size(), caseId);
    }

    /**
     * Broadcast conversation error to all connected clients
     */
    public void broadcastError(String caseId, String error, String details) {
        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        if (sinks == null || sinks.isEmpty()) {
            return;
        }

        Map<String, Object> errorData = Map.of("error", error, "details", details != null ? details : "", "timestamp",
                System.currentTimeMillis(), "caseId", caseId);

        String sseEvent = createSseEvent("error", errorData);

        sinks.removeIf(sink -> {
            try {
                if (sink.isCancelled()) {
                    return true;
                }
                sink.next(sseEvent);
                return false;
            }
            catch (Exception e) {
                log.warn("Failed to send error event to client for case: {}", caseId, e);
                return true;
            }
        });

        log.error("Broadcasted error to {} connections for case: {}", sinks.size(), caseId);
    }

    /**
     * Broadcast custom notification to all connected clients
     */
    public void broadcastNotification(String caseId, String type, Object data) {
        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        if (sinks == null || sinks.isEmpty()) {
            log.trace("No SSE connections for case: {}, skipping notification broadcast", caseId);
            return;
        }

        String sseEvent = createSseEvent(type, data);

        sinks.removeIf(sink -> {
            try {
                if (sink.isCancelled()) {
                    return true;
                }
                sink.next(sseEvent);
                return false;
            }
            catch (Exception e) {
                log.warn("Failed to send notification to client for case: {}", caseId, e);
                return true;
            }
        });

        log.trace("Broadcasted {} notification to {} connections for case: {}", type, sinks.size(), caseId);
    }

    /**
     * Get count of active connections for a case
     */
    public int getConnectionCount(String caseId) {
        CopyOnWriteArrayList<FluxSink<String>> sinks = connections.get(caseId);
        return sinks != null ? sinks.size() : 0;
    }

    /**
     * Get total active connections across all cases
     */
    public int getTotalConnectionCount() {
        return connections.values().stream().mapToInt(CopyOnWriteArrayList::size).sum();
    }

    /**
     * Create SSE event in proper format
     */
    private String createSseEvent(String eventName, Object data) {
        try {
            String jsonData = objectMapper.writeValueAsString(data);
            return String.format("event: %s\ndata: %s\n\n", eventName, jsonData);
        }
        catch (Exception e) {
            log.error("Error creating SSE event", e);
            return String.format("event: error\ndata: {\"error\": \"Failed to serialize data\"}\n\n");
        }
    }

    /**
     * Clean up all connections (for shutdown)
     */
    public void shutdown() {
        log.info("Shutting down ConversationStreamer, total connections: {}", getTotalConnectionCount());

        connections.values().forEach(sinks -> {
            sinks.forEach(sink -> {
                try {
                    if (!sink.isCancelled()) {
                        sink.next(createSseEvent("server_shutdown", Map.of("message", "Server is shutting down")));
                        sink.complete();
                    }
                }
                catch (Exception e) {
                    log.warn("Error closing conversation SSE connection during shutdown", e);
                }
            });
        });

        connections.clear();
    }

}