package com.cosxai.legalcase.service.workflow.node;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.ProcessingError;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Advanced abstract base class for all workflow processing nodes Provides high-level
 * abstractions to eliminate code duplication: - Event publishing templates - Metadata
 * management utilities - Complete processing workflows with automatic timing and error
 * handling - Status management with automatic rollback
 */
@Slf4j
public abstract class AbstractWorkflowNode implements ProcessingNode {

    @Autowired
    protected CaseDocumentRepository caseDocumentRepository;

    @Autowired
    protected com.cosxai.legalcase.service.DocumentStatusManager documentStatusManager;

    /**
     * TEMPLATE METHOD PATTERN - Complete processing with automatic: - Status management
     * (start → success/failure) - Timing calculation - Event publishing
     * (start/success/failure) - Error handling and rollback - Metadata management
     */
    public void processWithCompleteManagement(DocumentContext context, ProcessingConfiguration config) {
        long startTime = System.currentTimeMillis();
        boolean processingStarted = false;

        try {
            // 1. Update to start status
            if (config.startStatus != null) {
                updateDocumentStatus(context, config.startStatus);
                processingStarted = true;
            }

            // 2. Execute node-specific logic
            doProcess(context);

            // 4. Determine success/failure and update status
            boolean success = !context.hasErrors();
            if (success && config.successStatus != null) {
                updateDocumentStatus(context, config.successStatus);
            }
            else if (!success && config.failureStatus != null) {
                updateDocumentStatus(context, config.failureStatus);
            }

            log.info("{} completed {} for case: {}", getClass().getSimpleName(),
                    success ? "successfully" : "with errors", context.getCaseId());

        }
        catch (Exception e) {
            log.error("{} failed for case: {}", getClass().getSimpleName(), context.getCaseId(), e);

            // Rollback status if processing had started
            if (processingStarted && config.failureStatus != null) {
                updateDocumentStatus(context, config.failureStatus);
            }

            // Add error to context
            context.addError(new ProcessingError(getClass().getSimpleName().toUpperCase() + "_ERROR", e.getMessage()));

            // Re-throw to maintain error propagation
            throw e;
        }
        finally {
            // Always add current document's errors to batch collection for
            // ProfileConsolidationNode to see
            if (context.isBatchProcessing()) {
                context.addCurrentDocumentErrorsToBatch();
            }
        }
    }

    /**
     * METADATA UTILITIES - Simplified metadata operations
     */
    protected void setMetadata(DocumentContext context, String key, Object value) {
        context.getMetadata().put(key, value);
    }

    protected void setMetadata(DocumentContext context, Map<String, Object> metadata) {
        context.getMetadata().putAll(metadata);
    }

    protected <T> T getMetadata(DocumentContext context, String key, Class<T> type, T defaultValue) {
        Object value = context.getMetadata().get(key);
        if (type.isInstance(value)) {
            return type.cast(value);
        }
        return defaultValue;
    }

    protected void setCompletionMetadata(DocumentContext context, boolean success, String operation) {
        setMetadata(context, operation + "_completed", success);
        setMetadata(context, operation + "_timestamp", System.currentTimeMillis());
    }

    /**
     * CONDITIONAL PROCESSING - Execute logic only if condition is met
     */
    protected void processIf(boolean condition, Runnable action) {
        if (condition) {
            action.run();
        }
    }

    protected <T> void processIf(T value, Consumer<T> action) {
        if (value != null) {
            action.accept(value);
        }
    }

    /**
     * Update document status - delegated to DocumentStatusManager for proper transaction
     * handling
     */
    protected void updateDocumentStatus(DocumentContext context, CaseDocument.DocumentStatus newStatus) {
        if (context.getDocumentId() == null) {
            log.warn("Cannot update document status - no document ID in context");
            return;
        }

        try {
            boolean updated = documentStatusManager.updateStatus(context.getDocumentId(), newStatus);
            if (!updated) {
                log.warn("Failed to update document status to {} for document {}", newStatus, context.getDocumentId());
            }
        }
        catch (Exception e) {
            log.error("Failed to update document status for document {}: {}", context.getDocumentId(), e.getMessage(),
                    e);
        }
    }

    /**
     * Get current document status - common implementation
     */
    protected CaseDocument.DocumentStatus getCurrentDocumentStatus(String documentId) {
        if (documentId == null) {
            return null;
        }

        try {
            return caseDocumentRepository.findById(documentId).map(CaseDocument::getStatus).orElse(null);
        }
        catch (Exception e) {
            log.error("Failed to get document status for document {}: {}", documentId, e.getMessage(), e);
            return null;
        }
    }

    /**
     * Update document status with error message - delegated to DocumentStatusManager for
     * proper transaction handling
     */
    protected void updateDocumentStatusWithError(DocumentContext context, CaseDocument.DocumentStatus newStatus,
            String errorMessage) {
        if (context.getDocumentId() == null) {
            log.warn("Cannot update document status - no document ID in context");
            return;
        }

        try {
            boolean updated = documentStatusManager.updateStatus(context.getDocumentId(), newStatus, errorMessage);
            if (!updated) {
                log.warn("Failed to update document status to {} with error for document {}: {}", newStatus,
                        context.getDocumentId(), errorMessage);
            }
        }
        catch (Exception e) {
            log.error("Failed to update document status with error for document {}: {}", context.getDocumentId(),
                    e.getMessage(), e);
        }
    }

    /**
     * Node-specific processing logic - to be implemented by subclasses
     */
    protected abstract void doProcess(DocumentContext context);

    /**
     * Check if the document exists and is accessible
     */
    protected boolean documentExists(String documentId) {
        if (documentId == null) {
            return false;
        }

        try {
            return caseDocumentRepository.existsById(documentId);
        }
        catch (Exception e) {
            log.error("Failed to check document existence for {}: {}", documentId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * Configuration class for processing templates
     */
    public static class ProcessingConfiguration {

        public final CaseDocument.DocumentStatus startStatus;

        public final CaseDocument.DocumentStatus successStatus;

        public final CaseDocument.DocumentStatus failureStatus;

        public final String eventType;

        private ProcessingConfiguration(Builder builder) {
            this.startStatus = builder.startStatus;
            this.successStatus = builder.successStatus;
            this.failureStatus = builder.failureStatus;
            this.eventType = builder.eventType;
        }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {

            private CaseDocument.DocumentStatus startStatus;

            private CaseDocument.DocumentStatus successStatus;

            private CaseDocument.DocumentStatus failureStatus;

            private String eventType;

            public Builder startStatus(CaseDocument.DocumentStatus startStatus) {
                this.startStatus = startStatus;
                return this;
            }

            public Builder successStatus(CaseDocument.DocumentStatus successStatus) {
                this.successStatus = successStatus;
                return this;
            }

            public Builder failureStatus(CaseDocument.DocumentStatus failureStatus) {
                this.failureStatus = failureStatus;
                return this;
            }

            public Builder eventType(String eventType) {
                this.eventType = eventType;
                return this;
            }

            public ProcessingConfiguration build() {
                return new ProcessingConfiguration(this);
            }

        }

    }

}