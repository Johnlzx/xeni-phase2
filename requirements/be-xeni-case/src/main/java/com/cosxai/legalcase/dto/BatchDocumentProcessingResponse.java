package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response DTO for batch document processing requests
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchDocumentProcessingResponse {

    private boolean success;

    private String caseId;

    private String message;

    private int totalFiles;

    private int acceptedFiles;

    private int rejectedFiles;

    private LocalDateTime receivedAt;

    // Lists of results
    private List<DocumentProcessingResponse> acceptedDocuments;

    private List<DocumentProcessingResponse> rejectedDocuments;

    /**
     * Create success response for batch processing
     */
    public static BatchDocumentProcessingResponse success(String caseId, List<DocumentProcessingResponse> accepted,
            List<DocumentProcessingResponse> rejected) {
        return BatchDocumentProcessingResponse.builder()
            .success(true)
            .caseId(caseId)
            .message(String.format("Batch processing completed: %d accepted, %d rejected", accepted.size(),
                    rejected.size()))
            .totalFiles(accepted.size() + rejected.size())
            .acceptedFiles(accepted.size())
            .rejectedFiles(rejected.size())
            .acceptedDocuments(accepted)
            .rejectedDocuments(rejected)
            .receivedAt(LocalDateTime.now())
            .build();
    }

    /**
     * Create error response for batch processing
     */
    public static BatchDocumentProcessingResponse error(String caseId, String errorMessage) {
        return BatchDocumentProcessingResponse.builder()
            .success(false)
            .caseId(caseId)
            .message(errorMessage)
            .totalFiles(0)
            .acceptedFiles(0)
            .rejectedFiles(0)
            .receivedAt(LocalDateTime.now())
            .build();
    }

}