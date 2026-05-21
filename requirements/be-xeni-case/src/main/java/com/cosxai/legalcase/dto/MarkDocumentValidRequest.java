package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO for marking a document as valid
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarkDocumentValidRequest {

    private String documentId;

    private boolean markAsValid;

    private String reason;

    private String reviewedBy;

}