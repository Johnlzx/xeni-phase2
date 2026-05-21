package com.cosxai.legalcase.service.workflow;

import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.service.ProgressCallback;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Progress reporter for document processing workflows Provides consistent data structure
 * for progress reporting
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProgressReporter {

    /**
     * Report OCR processing completed
     */
    public static void reportOcrCompleted(DocumentContext context, String documentName, boolean success,
            String errorMessage, long processingDurationMs, String errorType) {
        ProgressCallback callback = context.getProgressCallbackSafe();

        Map<String, Object> data = new HashMap<>();
        data.put("success", success);
        data.put("caseId", context.getCaseId());
        data.put("documentId", context.getDocumentId());
        data.put("documentName", documentName);
        data.put("processingDurationMs", processingDurationMs);
        data.put("timestamp", java.time.Instant.now().toString());

        if (success) {
            // Success data format
            Map<String, Object> summary = new HashMap<>();
            summary.put("documentType",
                    context.getDocumentType() != null ? context.getDocumentType().name() : "UNKNOWN");
            summary.put("classificationConfidence", context.getClassificationConfidence());
            summary.put("extractedFieldsCount",
                    context.getExtractedData() != null ? context.getExtractedData().size() : 0);
            summary.put("extractionConfidence", context.getExtractionConfidence());
            summary.put("workflowType",
                    context.getWorkflowType() != null ? context.getWorkflowType().name() : "UNKNOWN");
            summary.put("profileUpdated", context.getProfile() != null);

            data.put("summary", summary);
            data.put("documentType", summary.get("documentType"));
            data.put("classificationConfidence", summary.get("classificationConfidence"));
            data.put("extractedFieldsCount", summary.get("extractedFieldsCount"));
        }
        else {
            // Failure data
            data.put("errorMessage", errorMessage);
            if (errorType != null) {
                data.put("errorType", errorType);
            }
            data.put("documentType", "UNKNOWN");
            data.put("extractedFieldsCount", 0);
        }

        // Report OCR processing completed progress
        callback.onEventProgress("ocrProcessingCompleted", data);
    }

    /**
     * Report validation started
     */
    public static void reportValidationStarted(DocumentContext context, String documentType, String validationMode) {
        ProgressCallback callback = context.getProgressCallbackSafe();

        Map<String, Object> data = new HashMap<>();
        data.put("caseId", context.getCaseId());
        data.put("documentId", context.getDocumentId());
        data.put("documentType", documentType);
        data.put("validationMode", validationMode);
        data.put("timestamp", java.time.Instant.now().toString());
        data.put("status", "STARTED");

        // Report validation started progress
        callback.onEventProgress("validationStarted", data);
    }

    /**
     * Report validation completed
     */
    public static void reportValidationCompleted(DocumentContext context, String documentType, boolean success,
            String errorMessage, long processingDurationMs, Map<String, Object> validationSummary) {
        ProgressCallback callback = context.getProgressCallbackSafe();

        Map<String, Object> data = new HashMap<>();
        data.put("success", success);
        data.put("caseId", context.getCaseId());
        data.put("documentId", context.getDocumentId());
        data.put("documentType", documentType);
        data.put("processingDurationMs", processingDurationMs);
        data.put("timestamp", java.time.Instant.now().toString());

        if (success && validationSummary != null) {
            // Success data format
            data.put("summary", validationSummary);
            data.put("validationIssues", validationSummary.get("validationIssues") != null
                    ? validationSummary.get("validationIssues") : new java.util.ArrayList<>());
            data.put("hasIssues", validationSummary.get("hasIssues"));
            data.put("issueCount", validationSummary.get("issueCount"));
        }
        else {
            // Failure data
            data.put("errorMessage", errorMessage);
            data.put("validationIssues", new java.util.ArrayList<>());
        }

        // Report validation completed progress
        callback.onEventProgress("validationCompleted", data);
    }

    /**
     * Report profile consolidation started
     */
    public static void reportProfileConsolidationStarted(DocumentContext context, String profileId, int documentCount,
            String consolidationStrategy) {
        ProgressCallback callback = context.getProgressCallbackSafe();

        Map<String, Object> data = new HashMap<>();
        data.put("caseId", context.getCaseId());
        data.put("profileId", profileId);
        data.put("documentCount", documentCount);
        data.put("consolidationStrategy", consolidationStrategy);
        data.put("timestamp", java.time.Instant.now().toString());
        data.put("status", "STARTED");
        data.put("eventType", "PROFILE_CONSOLIDATION_STARTED");

        // Report profile consolidation started progress
        callback.onEventProgress("profileConsolidationStarted", data);
    }

    /**
     * Report profile consolidation completed
     */
    public static void reportProfileConsolidationCompleted(DocumentContext context, String profileId, boolean success,
            String errorMessage, Map<String, Object> consolidationMetadata) {
        ProgressCallback callback = context.getProgressCallbackSafe();

        Map<String, Object> data = new HashMap<>();
        data.put("eventType", "PROFILE_CONSOLIDATION_COMPLETED");
        data.put("caseId", context.getCaseId());
        data.put("profileId", profileId);
        data.put("success", success);
        data.put("timestamp", java.time.Instant.now().toString());

        if (!success && errorMessage != null) {
            data.put("errorMessage", errorMessage);
        }

        // Add basic consolidation stats
        if (consolidationMetadata != null) {
            data.put("batchDocumentCount", consolidationMetadata.get("batch_documents_updated"));
            data.put("consolidationConfidence", consolidationMetadata.get("consolidation_confidence"));
            data.put("fieldsUpdated", consolidationMetadata.get("fields_updated"));
            data.put("processingScope", consolidationMetadata.get("processing_scope"));
        }

        // Report profile consolidation completed progress
        callback.onEventProgress("profileConsolidationCompleted", data);
    }

    /**
     * Generic progress reporting with automatic data structure formatting
     */
    public static void reportGenericProgress(DocumentContext context, String stepName, String status, String message,
            String eventType, Map<String, Object> additionalData) {
        ProgressCallback callback = context.getProgressCallbackSafe();

        Map<String, Object> data = new HashMap<>();
        data.put("caseId", context.getCaseId());
        data.put("documentId", context.getDocumentId());
        data.put("timestamp", System.currentTimeMillis());
        data.put("eventType", eventType);

        if (additionalData != null) {
            data.putAll(additionalData);
        }

        callback.onStepProgress(context.getDocumentId(), stepName, status, message, data);
    }

}
