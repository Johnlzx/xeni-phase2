package com.cosxai.legalcase.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request DTO for processing previously uploaded files (second interaction) This request
 * represents a batch of files that share common descriptions
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProcessUploadedFilesRequest {

    /**
     * List of document IDs to be processed
     */
    @NotNull(message = "Document IDs list is required")
    @NotEmpty(message = "At least one document must be specified for processing")
    private List<String> documentIds;

    /**
     * Shared descriptions for this batch of files These descriptions apply to all
     * documents in the batch
     */
    private String description;

    /**
     * User who initiated the processing
     */
    private String updatedBy;

    /**
     * Optional processing options
     */
    private ProcessingOptions options;

    /**
     * Optional batch description for the entire group
     */
    private String batchDescription;

    /**
     * Processing options for document processing
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProcessingOptions {

        /**
         * Processing priority (HIGH, NORMAL, LOW)
         */
        private String priority = "NORMAL";

        /**
         * Whether to skip duplicate detection
         */
        private boolean skipDuplicateDetection = false;

        /**
         * Whether to enable legal validation
         */
        private boolean enableLegalValidation = true;

        /**
         * Processing mode (FAST, COMPREHENSIVE)
         */
        private String processingMode = "COMPREHENSIVE";

    }

}