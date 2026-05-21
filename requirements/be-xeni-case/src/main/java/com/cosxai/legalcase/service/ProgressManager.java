package com.cosxai.legalcase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.FluxSink;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unified service for managing progress callbacks and SSE broadcasting Centralizes all
 * progress reporting logic to avoid duplication across layers
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProgressManager {

    private final ProcessingStatusStreamer processingStatusStreamer;

    private final ObjectMapper objectMapper; // Use Spring configured ObjectMapper with
                                             // JavaTimeModule

    private final StreamConnectionManager streamConnectionManager;

    // Track active progress callbacks per case
    private final Map<String, ProgressCallback> activeCallbacks = new ConcurrentHashMap<>();

    public String createSseEvent(String eventName, Object data) {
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
     * Create an enhanced progress callback that handles both direct callbacks and SSE
     * broadcasting
     */
    public ProgressCallback createEnhancedCallback(String caseId, String documentId, ProgressCallback baseCallback) {
        return new EnhancedProgressCallback(caseId, documentId, baseCallback);
    }

    /**
     * Create a streaming progress callback for SSE with StreamConnectionManager
     * integration
     */
    public ProgressCallback createStreamingCallback(String caseId, String documentId, FluxSink<String> sink) {
        return new StreamingProgressCallback(caseId, documentId, sink);
    }

    /**
     * Create a progress callback that integrates with StreamConnectionManager
     */
    public ProgressCallback createStreamManagerCallback(String caseId, String messageId) {
        return new StreamManagerProgressCallback(caseId, messageId);
    }

    /**
     * Register an active callback for a case
     */
    public void registerCallback(String caseId, ProgressCallback callback) {
        activeCallbacks.put(caseId, callback);
    }

    /**
     * Unregister callback when processing completes
     */
    public void unregisterCallback(String caseId) {
        activeCallbacks.remove(caseId);
    }

    /**
     * Report progress for a case
     */
    public void reportProgress(String caseId, String progressType, String documentId, String message,
            Map<String, Object> data) {
        // Report to registered callback if exists
        ProgressCallback callback = activeCallbacks.get(caseId);
        if (callback != null) {
            callback.onProgress(progressType, documentId, caseId, message, data);
        }

        // Always broadcast via SSE
        broadcastProgress(caseId, progressType, message, data);
    }

    /**
     * Broadcast progress via SSE
     */
    private void broadcastProgress(String caseId, String progressType, String message, Map<String, Object> data) {
        String stage = mapProgressTypeToStage(progressType);
        Integer progress = extractProgressPercentage(progressType, data);
        processingStatusStreamer.broadcastProcessingUpdate(caseId, stage, true, progress, message);
    }

    /**
     * Map progress type to conversation stage
     */
    private String mapProgressTypeToStage(String progressType) {
        if (progressType == null) {
            return "PROCESSING";
        }

        return switch (progressType.toLowerCase()) {
            case "validation", "validating" -> "VALIDATING";
            case "downloading", "download" -> "DOWNLOADING";
            case "ocr_processing", "ocr" -> "OCR_PROCESSING";
            case "pipeline_start", "processing" -> "PROCESSING";
            case "profile_consolidating", "consolidating" -> "CONSOLIDATING";
            case "completed", "success" -> "COMPLETED";
            case "error", "failed" -> "FAILED";
            default -> "PROCESSING";
        };
    }

    /**
     * Extract progress percentage from data
     */
    private Integer extractProgressPercentage(String progressType, Map<String, Object> data) {
        if (data != null && data.containsKey("progress")) {
            try {
                Object progress = data.get("progress");
                if (progress instanceof Number) {
                    return ((Number) progress).intValue();
                }
                else if (progress instanceof String) {
                    return Integer.parseInt((String) progress);
                }
            }
            catch (Exception e) {
                log.debug("Failed to extract progress percentage", e);
            }
        }

        // Default progress based on type
        return switch (progressType != null ? progressType.toLowerCase() : "") {
            case "validation", "validating" -> 10;
            case "downloading", "download" -> 20;
            case "pipeline_start", "processing" -> 30;
            case "ocr_processing", "ocr" -> 50;
            case "profile_consolidating", "consolidating" -> 85;
            case "completed", "success" -> 100;
            case "error", "failed" -> null;
            default -> 50;
        };
    }

    /**
     * Enhanced callback that handles both direct callbacks and SSE broadcasting
     */
    private class EnhancedProgressCallback implements ProgressCallback {

        private final String caseId;

        private final String documentId;

        private final ProgressCallback baseCallback;

        public EnhancedProgressCallback(String caseId, String documentId, ProgressCallback baseCallback) {
            this.caseId = caseId;
            this.documentId = documentId;
            this.baseCallback = baseCallback;
        }

        @Override
        public void onProgress(String progressType, String docId, String caseId, String message,
                Map<String, Object> data) {
            // Call base callback
            if (baseCallback != null) {
                baseCallback.onProgress(progressType, docId, caseId, message, data);
            }

            // Broadcast via SSE
            broadcastProgress(this.caseId, progressType, message, data);
        }

        @Override
        public void onStarted(String docId, String caseId, String message) {
            if (baseCallback != null) {
                baseCallback.onStarted(docId, caseId, message);
            }
            processingStatusStreamer.broadcastProcessingUpdate(this.caseId, "STARTED", true, 0, message);
        }

        @Override
        public void onCompleted(String docId, String caseId, String message, Map<String, Object> data) {
            if (baseCallback != null) {
                baseCallback.onCompleted(docId, caseId, message, data);
            }
            processingStatusStreamer.broadcastProcessingCompleted(this.caseId, message, data);
        }

        @Override
        public void onError(String docId, String caseId, String message, String error) {
            if (baseCallback != null) {
                baseCallback.onError(docId, caseId, message, error);
            }
            processingStatusStreamer.broadcastProcessingError(this.caseId, message, error);
        }

        @Override
        public void onEventProgress(String eventName, Map<String, Object> eventData) {
            // Call base callback if exists
            if (baseCallback != null) {
                baseCallback.onEventProgress(eventName, eventData);
            }

            // Also broadcast via ProcessingStatusStreamer for unified SSE
            String stage = mapEventNameToStage(eventName);
            boolean isProcessing = !eventName.contains("Completed");
            Integer progress = extractProgressFromEventData(eventData);
            String message = extractMessageFromEventData(eventName, eventData);

            processingStatusStreamer.broadcastProcessingUpdate(this.caseId, stage, isProcessing, progress, message);
        }

        private String mapEventNameToStage(String eventName) {
            return switch (eventName) {
                case "ocrProcessingStarted", "ocrProcessingCompleted" -> "OCR_PROCESSING";
                case "validationStarted", "validationCompleted" -> "VALIDATION";
                case "profileConsolidationStarted", "profileConsolidationCompleted" -> "PROFILE_CONSOLIDATION";
                default -> "PROCESSING";
            };
        }

        private Integer extractProgressFromEventData(Map<String, Object> eventData) {
            if (eventData != null && eventData.containsKey("processingDurationMs")) {
                return 50; // Assume 50% progress during processing
            }
            return null;
        }

        private String extractMessageFromEventData(String eventName, Map<String, Object> eventData) {
            if (eventData != null && eventData.containsKey("documentName")) {
                return eventName + ": " + eventData.get("documentName");
            }
            return "Processing: " + eventName;
        }

    }

    /**
     * Streaming callback for SSE
     */
    private class StreamingProgressCallback implements ProgressCallback {

        private final String caseId;

        private final String documentId;

        private final FluxSink<String> sink;

        public StreamingProgressCallback(String caseId, String documentId, FluxSink<String> sink) {
            this.caseId = caseId;
            this.documentId = documentId;
            this.sink = sink;
        }

        @Override
        public void onProgress(String progressType, String docId, String caseId, String message,
                Map<String, Object> data) {
            try {
                Map<String, Object> eventData = new ConcurrentHashMap<>();
                eventData.put("type", progressType);
                eventData.put("documentId", docId != null ? docId : documentId);
                eventData.put("caseId", caseId != null ? caseId : this.caseId);
                eventData.put("message", message);
                eventData.put("timestamp", System.currentTimeMillis());
                if (data != null && !data.isEmpty()) {
                    eventData.put("data", data);
                }

                String eventName = mapProgressTypeToEventName(progressType);

                // Check if sink is still available before sending
                if (sink != null && !sink.isCancelled()) {
                    String sseEvent = createSseEvent(eventName, eventData);
                    sink.next(sseEvent);
                    log.trace("Sent SSE progress event: {} for document: {}", eventName, docId);
                }
                else {
                    log.debug("SSE sink is cancelled or null, cannot send progress: {} for document: {}", progressType,
                            docId);
                }

                // Also broadcast via SSE streamer (separate mechanism)
                broadcastProgress(this.caseId, progressType, message, data);

            }
            catch (Exception e) {
                log.error("Error sending progress update via SSE for document: {}, type: {}, message: {}", docId,
                        progressType, message, e);
            }
        }

        @Override
        public void onStarted(String docId, String caseId, String message) {
            onProgress("started", docId, caseId, message, Map.of());
        }

        @Override
        public void onCompleted(String docId, String caseId, String message, Map<String, Object> data) {
            onProgress("completed", docId, caseId, message, data);
        }

        @Override
        public void onError(String docId, String caseId, String message, String error) {
            onProgress("error", docId, caseId, message, Map.of("error", error));
        }

        @Override
        public void onEventProgress(String eventName, Map<String, Object> eventData) {
            try {
                // Check if sink is still available before sending
                if (sink != null && !sink.isCancelled()) {
                    // Create SSE event with exact format matching domain events
                    String sseEvent = createDirectSseEvent(eventName, eventData);
                    sink.next(sseEvent);
                    log.trace("Sent domain event via SSE: {} for case: {}", eventName, eventData.get("caseId"));
                }
                else {
                    log.debug("SSE sink is cancelled or null, cannot send domain event: {} for case: {}", eventName,
                            eventData.get("caseId"));
                }
            }
            catch (Exception e) {
                log.error("Error sending domain event via SSE: {}, event: {}", eventName, eventData, e);
            }
        }

        private String mapProgressTypeToEventName(String progressType) {
            if (progressType == null) {
                return "document_progress";
            }

            return switch (progressType.toLowerCase()) {
                case "step_progress" -> "document_step_progress";
                case "error", "failed" -> "document_progress_error";
                case "completed", "success" -> "document_progress_completed";
                default -> "document_progress";
            };
        }

        /**
         * Create SSE event in exact domain event format - no wrapper event names This
         * creates events that match the original CASE SSE format exactly
         */
        private String createDirectSseEvent(String eventName, Map<String, Object> eventData) {
            try {
                com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                String jsonData = mapper.writeValueAsString(eventData);
                // Format: eventName\n{data}\n (no "event:" prefix, direct format like
                // domain events)
                return String.format("%s\n%s\n\n", eventName, jsonData);
            }
            catch (Exception e) {
                log.error("Error creating direct SSE event for {}", eventName, e);
                return String.format("error\n{\"error\": \"Failed to serialize event data for %s\"}\n\n", eventName);
            }
        }

    }

    /**
     * Progress callback that integrates with StreamConnectionManager for message-based
     * streaming
     */
    private class StreamManagerProgressCallback implements ProgressCallback {

        private final String caseId;

        private final String messageId;

        public StreamManagerProgressCallback(String caseId, String messageId) {
            this.caseId = caseId;
            this.messageId = messageId;
        }

        @Override
        public void onProgress(String progressType, String docId, String caseId, String message,
                Map<String, Object> data) {
            try {
                // Update cached progress in StreamConnectionManager
                Integer progress = extractProgressPercentage(progressType, data);
                String status = mapProgressTypeToStatus(progressType);
                // Progress now tracked in database via ConversationMessage.progress field

                // Send to active stream if available
                Map<String, Object> eventData = new ConcurrentHashMap<>();
                eventData.put("type", progressType);
                eventData.put("documentId", docId);
                eventData.put("caseId", this.caseId);
                eventData.put("messageId", messageId);
                eventData.put("message", message);
                eventData.put("progress", progress != null ? progress : 0);
                eventData.put("status", status);
                eventData.put("timestamp", System.currentTimeMillis());
                if (data != null && !data.isEmpty()) {
                    eventData.put("data", data);
                }

                String eventName = mapProgressTypeToEventName(progressType);
                streamConnectionManager.sendToStream(messageId, eventName, eventData);

                // Also broadcast via traditional SSE
                broadcastProgress(this.caseId, progressType, message, data);

            }
            catch (Exception e) {
                log.error("Error in StreamManagerProgressCallback for message: {}, type: {}", messageId, progressType,
                        e);
            }
        }

        @Override
        public void onStarted(String docId, String caseId, String message) {
            onProgress("started", docId, caseId, message, Map.of("progress", 0));
        }

        @Override
        public void onCompleted(String docId, String caseId, String message, Map<String, Object> data) {
            onProgress("completed", docId, caseId, message, data != null ? data : Map.of("progress", 100));

            // Clear processing status
            // Processing status cleared via database update
        }

        @Override
        public void onError(String docId, String caseId, String message, String error) {
            onProgress("error", docId, caseId, message, Map.of("error", error));

            // Clear processing status on error
            // Processing status cleared via database update
        }

        @Override
        public void onEventProgress(String eventName, Map<String, Object> eventData) {
            try {
                // Send event to active stream
                streamConnectionManager.sendToStream(messageId, eventName, eventData);

                String broadcastMessage = eventData != null && eventData.containsKey("message")
                        ? String.valueOf(eventData.get("message")) : eventName;
                broadcastProgress(this.caseId, eventName, broadcastMessage, eventData);
            }
            catch (Exception e) {
                log.error("Error sending event progress for message: {}, event: {}", messageId, eventName, e);
            }
        }

        private String mapProgressTypeToStatus(String progressType) {
            return switch (progressType != null ? progressType.toLowerCase() : "unknown") {
                case "started", "processing", "step_progress" -> "processing";
                case "completed", "success" -> "completed";
                case "error", "failed" -> "error";
                default -> "processing";
            };
        }

        private String mapProgressTypeToEventName(String progressType) {
            return switch (progressType != null ? progressType.toLowerCase() : "unknown") {
                case "started" -> "document_progress_started";
                case "step_progress" -> "document_step_progress";
                case "error", "failed" -> "document_progress_error";
                case "completed", "success" -> "document_progress_completed";
                default -> "document_progress";
            };
        }

    }

}
