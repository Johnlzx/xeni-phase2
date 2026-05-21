package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for document status
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentStatusResponse {

    /**
     * Document ID
     */
    private String documentId;

    /**
     * Document title
     */
    private String title;

    /**
     * Document description
     */
    private String description;

    /**
     * Document status (PENDING, INCOMPLETE, COMPLETE, REJECTED, EXPIRED)
     */
    private String status;

    /**
     * Document type (IDENTITY, FINANCIAL, etc.)
     */
    private String documentType;

    /**
     * Document category (QUESTIONNAIRE, PROFILE, SUPPORTING_DOCUMENT)
     */
    private String documentCategory;

    /**
     * Whether the document is complete
     */
    private boolean isComplete;

    /**
     * Whether the document is currently active for its document type
     */
    private boolean isActive;

    /**
     * Public URL to access the document (if available)
     */
    private String publicUrl;

    /**
     * Error message (if applicable)
     */
    private String errorMessage;

}