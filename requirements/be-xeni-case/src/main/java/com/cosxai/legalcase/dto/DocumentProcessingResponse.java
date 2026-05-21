package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Response DTO for document processing requests
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentProcessingResponse {

    private boolean success;

    private String documentId;

    private String caseId;

    private String message;

    private String filename;

    private Long fileSize;

    private String fileType;

    private String description;

    private LocalDateTime receivedAt;

    private String source;

    // Error information
    private String errorCode;

    private String errorDetails;

    /**
     * Create success response for async processing
     */
    public static DocumentProcessingResponse accepted(String documentId, String caseId, String filename, Long fileSize,
            String fileType, String description) {
        return DocumentProcessingResponse.builder()
            .success(true)
            .documentId(documentId)
            .caseId(caseId)
            .message("Document received and processing started")
            .filename(filename)
            .fileSize(fileSize)
            .fileType(fileType)
            .description(description)
            .receivedAt(LocalDateTime.now())
            .source(determineSource(fileType, filename))
            .build();
    }

    /**
     * Create success response for async processing without description
     */
    public static DocumentProcessingResponse accepted(String documentId, String caseId, String filename, Long fileSize,
            String fileType) {
        return accepted(documentId, caseId, filename, fileSize, fileType, null);
    }

    /**
     * Create error response
     */
    public static DocumentProcessingResponse error(String errorCode, String message, String details,
            String documentId) {
        return DocumentProcessingResponse.builder()
            .success(false)
            .errorCode(errorCode)
            .message(message)
            .errorDetails(details)
            .documentId(documentId)
            .receivedAt(LocalDateTime.now())
            .build();
    }

    private static String determineSource(String fileType, String filename) {
        if (fileType != null && fileType.equalsIgnoreCase("message/rfc822")) {
            return "email";
        }
        if (filename != null && filename.toLowerCase().endsWith(".eml")) {
            return "email";
        }
        return null;
    }

}
