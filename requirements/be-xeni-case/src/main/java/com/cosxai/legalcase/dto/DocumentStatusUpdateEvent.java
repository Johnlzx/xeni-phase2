package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Simplified document status update event for SSE
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentStatusUpdateEvent {

    /**
     * Case ID
     */
    private String caseId;

    /**
     * Document ID
     */
    private String documentId;

    /**
     * Filename
     */
    private String filename;

    /**
     * File type
     */
    private String fileType;

    /**
     * Simple status string (SUBMITTED, PROCESSING, COMPLETED, FAILED) Note: Upload phase
     * removed - documents start in SUBMITTED status
     */
    private String status;

    /**
     * Status message for display
     */
    private String message;

    /**
     * Error message (only when status is FAILED)
     */
    private String errorMessage;

    /**
     * Event timestamp
     */
    private LocalDateTime timestamp;

    /**
     * Create processing completed event
     */
    public static DocumentStatusUpdateEvent processingCompleted(String caseId, String documentId, String filename,
            String fileType) {
        return DocumentStatusUpdateEvent.builder()
            .caseId(caseId)
            .documentId(documentId)
            .filename(filename)
            .fileType(fileType)
            .status("COMPLETED")
            .message("Document processing completed successfully")
            .timestamp(LocalDateTime.now())
            .build();
    }

    /**
     * Create failure event
     */
    public static DocumentStatusUpdateEvent failed(String caseId, String documentId, String filename, String fileType,
            String errorMessage) {
        return DocumentStatusUpdateEvent.builder()
            .caseId(caseId)
            .documentId(documentId)
            .filename(filename)
            .fileType(fileType)
            .status("FAILED")
            .message("Processing failed")
            .errorMessage(errorMessage)
            .timestamp(LocalDateTime.now())
            .build();
    }

}