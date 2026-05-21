package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentContext;

import java.util.Map;

/**
 * Progress callback interface for streaming document processing updates Replaces the SSE
 * event-driven progress reporting mechanism
 */
public interface ProgressCallback {

    /**
     * Report processing progress for a document or batch
     * @param progressType Type of progress event (start, processing, completed, error)
     * @param documentId Document ID being processed (null for batch operations)
     * @param caseId Case ID
     * @param message Progress message
     * @param data Additional progress data
     */
    void onProgress(String progressType, String documentId, String caseId, String message, Map<String, Object> data);

    /**
     * Report processing step progress
     * @param documentId Document ID
     * @param stepName Processing step name
     * @param status Step status (started, completed, failed)
     * @param message Step message
     * @param data Additional step data
     */
    default void onStepProgress(String documentId, String stepName, String status, String message,
            Map<String, Object> data) {
        Map<String, Object> stepData = Map.of("step", stepName, "status", status, "stepMessage", message);
        if (data != null) {
            stepData = new java.util.HashMap<>(stepData);
            stepData.putAll(data);
        }

        // Get caseId from current DocumentContext ThreadLocal
        String caseId = getCaseIdFromContext();

        onProgress("step_progress", documentId, caseId, message, stepData);
    }

    /**
     * Report processing error
     * @param documentId Document ID
     * @param caseId Case ID
     * @param error Error message
     * @param details Error details
     */
    default void onError(String documentId, String caseId, String error, String details) {
        onProgress("error", documentId, caseId, error, Map.of("details", details));
    }

    /**
     * Report processing completion
     * @param documentId Document ID
     * @param caseId Case ID
     * @param message Completion message
     * @param result Processing result data
     */
    default void onCompleted(String documentId, String caseId, String message, Map<String, Object> result) {
        onProgress("completed", documentId, caseId, message, result != null ? result : Map.of());
    }

    /**
     * Report processing start
     * @param documentId Document ID
     * @param caseId Case ID
     * @param message Start message
     */
    default void onStarted(String documentId, String caseId, String message) {
        onProgress("started", documentId, caseId, message, Map.of());
    }

    /**
     * Report domain event-compatible progress - matches original event format exactly
     * This method ensures ProgressCallback outputs are identical to domain events
     * @param eventName Exact event name (e.g., "ocrProcessingStarted",
     * "validationCompleted")
     * @param eventData Event data in exact format as domain events
     */
    default void onEventProgress(String eventName, Map<String, Object> eventData) {
        // Default implementation delegates to onProgress with special event type
        String caseId = eventData != null ? (String) eventData.get("caseId") : getCaseIdFromContext();
        String documentId = eventData != null ? (String) eventData.get("documentId") : null;
        String message = "Domain event: " + eventName;

        Map<String, Object> wrappedData = new java.util.HashMap<>();
        wrappedData.put("eventName", eventName);
        wrappedData.put("eventData", eventData);

        onProgress("domain_event", documentId, caseId, message, wrappedData);
    }

    /**
     * Helper method to safely get caseId from DocumentContext ThreadLocal Used internally
     * by default methods when caseId is not provided
     */
    default String getCaseIdFromContext() {
        try {
            DocumentContext context = DocumentContext.getExistingContext();
            if (context != null) {
                return context.getCaseId();
            }
        }
        catch (Exception e) {
            // Log warning but don't fail processing
            System.err.println("Warning: Could not get caseId from DocumentContext: " + e.getMessage());
        }
        return null;
    }

}