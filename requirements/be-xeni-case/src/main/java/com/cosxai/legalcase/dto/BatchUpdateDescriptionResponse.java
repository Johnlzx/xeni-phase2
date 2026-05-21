package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Response DTO for batch updating document descriptions
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchUpdateDescriptionResponse {

    /**
     * Total number of documents requested for update
     */
    private int totalDocuments;

    /**
     * Number of documents updated successfully
     */
    private int successfulUpdates;

    /**
     * Number of documents that failed to update
     */
    private int failedUpdates;

    /**
     * Map of successfully updated document IDs to their new descriptions
     */
    private Map<String, String> successfulDocuments;

    /**
     * List of failed document updates with error details
     */
    private List<FailedUpdateInfo> failedDocuments;

    /**
     * Time when the batch update was processed
     */
    private LocalDateTime processedAt;

    /**
     * Information about a failed document update
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FailedUpdateInfo {

        /**
         * Document ID that failed to update
         */
        private String documentId;

        /**
         * Error code for the failure
         */
        private String errorCode;

        /**
         * Error message describing the failure
         */
        private String errorMessage;

        /**
         * Additional error details
         */
        private String errorDetails;

    }

}