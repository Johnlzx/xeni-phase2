package com.cosxai.legalcase.service.processing.node;

import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.service.DocumentStatusManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Abstract base class for all ProcessingNodes Provides common status management
 * functionality to eliminate code duplication
 */
@Slf4j
public abstract class AbstractProcessingNode implements ProcessingNode {

    @Autowired
    protected DocumentStatusManager statusManager;

    /**
     * Template method pattern - defines the processing flow with status management
     */
    @Override
    public final void process(DocumentContext context) {
        String nodeName = getClass().getSimpleName();
        String documentId = context.getDocumentId();

        log.debug("Starting {} for document: {}", nodeName, documentId);

        try {
            // Mark processing started
            if (getProcessingStatus() != null) {
                markProcessingStarted(context);
            }

            // Execute node-specific processing
            doProcess(context);

            // Mark processing completed
            if (getCompletedStatus() != null) {
                markProcessingCompleted(context);
            }

            log.debug("Completed {} for document: {}", nodeName, documentId);

        }
        catch (Exception e) {
            log.error("{} failed for document: {}", nodeName, documentId, e);
            markProcessingFailed(context, e.getMessage());

            // Re-throw to maintain error propagation
            if (e instanceof RuntimeException) {
                throw (RuntimeException) e;
            }
            else {
                throw new RuntimeException(e);
            }
        }
    }

    /**
     * Node-specific processing logic - to be implemented by subclasses
     */
    protected abstract void doProcess(DocumentContext context);

    /**
     * Get the status to set when processing starts Return null if no status update needed
     * at start
     */
    protected abstract CaseDocument.DocumentStatus getProcessingStatus();

    /**
     * Get the status to set when processing completes successfully Return null if no
     * status update needed at completion
     */
    protected abstract CaseDocument.DocumentStatus getCompletedStatus();

    /**
     * Get the status to set when processing fails Default implementation returns REJECTED
     */
    protected CaseDocument.DocumentStatus getFailedStatus() {
        return CaseDocument.DocumentStatus.REJECTED;
    }

    // ========== Protected Helper Methods ==========

    /**
     * Mark processing as started
     */
    protected final void markProcessingStarted(DocumentContext context) {
        CaseDocument.DocumentStatus status = getProcessingStatus();
        if (status != null && context.getDocumentId() != null) {
            statusManager.updateStatus(context.getDocumentId(), status);
        }
    }

    /**
     * Mark processing as completed
     */
    protected final void markProcessingCompleted(DocumentContext context) {
        CaseDocument.DocumentStatus status = getCompletedStatus();
        if (status != null && context.getDocumentId() != null) {
            statusManager.updateStatus(context.getDocumentId(), status);
        }
    }

    /**
     * Mark processing as failed
     */
    protected final void markProcessingFailed(DocumentContext context, String errorMessage) {
        CaseDocument.DocumentStatus status = getFailedStatus();
        if (status != null && context.getDocumentId() != null) {
            statusManager.updateStatus(context.getDocumentId(), status, errorMessage);
        }
    }

    /**
     * Update status directly (for complex status transitions)
     */
    protected final void updateStatus(DocumentContext context, CaseDocument.DocumentStatus status) {
        if (context.getDocumentId() != null) {
            statusManager.updateStatus(context.getDocumentId(), status);
        }
    }

    /**
     * Update status with error message
     */
    protected final void updateStatus(DocumentContext context, CaseDocument.DocumentStatus status,
            String errorMessage) {
        if (context.getDocumentId() != null) {
            statusManager.updateStatus(context.getDocumentId(), status, errorMessage);
        }
    }

    /**
     * Get current document status
     */
    protected final CaseDocument.DocumentStatus getCurrentStatus(String documentId) {
        return statusManager.getCurrentStatus(documentId);
    }

    /**
     * Check if document status allows this node to execute
     */
    protected final boolean isStatusReady(String documentId, CaseDocument.DocumentStatus... allowedStatuses) {
        if (documentId == null || allowedStatuses == null || allowedStatuses.length == 0) {
            return true;
        }

        CaseDocument.DocumentStatus currentStatus = getCurrentStatus(documentId);
        if (currentStatus == null) {
            return true; // Allow if no status set
        }

        for (CaseDocument.DocumentStatus allowed : allowedStatuses) {
            if (currentStatus == allowed) {
                return true;
            }
        }

        log.debug("Node {} cannot execute - current status: {}, allowed: {}", getClass().getSimpleName(), currentStatus,
                java.util.Arrays.toString(allowedStatuses));
        return false;
    }

    // ========== Abstract Methods to be Implemented by Subclasses ==========

    /**
     * Check if this node can handle the current context Default implementation checks
     * status readiness
     */
    @Override
    public boolean canHandle(DocumentContext context) {
        // Default implementation - subclasses should override for specific logic
        return true;
    }

    /**
     * Get the processing order - must be implemented by subclasses
     */
    @Override
    public abstract int getOrder();

}