package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Processing task status information
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProcessingTaskStatus {

    public enum Status {

        PENDING, // Task is queued
        PROCESSING, // Task is being processed
        COMPLETED, // Task completed successfully
        FAILED, // Task failed with errors
        CANCELLED // Task was cancelled

    }

    private String taskId;

    private String caseId;

    private Status status;

    private String filename;

    private String currentStep;

    private int progress; // 0-100

    private String message;

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    private Long processingTimeMs;

    // Success results
    private String documentId;

    private String documentTitle;

    private String documentType;

    private String documentStatus;

    private String documentCategory;

    private String storageId;

    private String classificationConfidence;

    private Map<String, Object> extractedData;

    // Error information
    private List<String> errors;

    private String errorMessage;

}