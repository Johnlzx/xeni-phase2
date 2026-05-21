package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.domain.CaseActivity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * DTO for case activity responses. Used for both individual activity records and activity
 * lists.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CaseActivityDto {

    /**
     * Activity ID
     */
    private String id;

    /**
     * The case ID
     */
    private String caseId;

    /**
     * The document ID (null for case-level activities)
     */
    private String documentId;

    /**
     * Activity type
     */
    private CaseActivity.ActivityType activityType;

    /**
     * Previous status (for status change activities)
     */
    private String previousStatus;

    /**
     * Current status
     */
    private String currentStatus;

    /**
     * Processing stage
     */
    private String stage;

    /**
     * Progress percentage (0-100)
     */
    private Integer progress;

    /**
     * Human-readable message
     */
    private String message;

    /**
     * Additional metadata
     */
    private Map<String, Object> metadata;

    /**
     * Target resource type
     */
    private CaseActivity.TargetType targetType;

    /**
     * Target resource ID
     */
    private String targetId;

    /**
     * Actor member ID
     */
    private String actorMemberId;

    /**
     * Actor display name
     */
    private String actorName;

    /**
     * When the activity was created
     */
    private LocalDateTime createdAt;

    /**
     * Convert from entity to DTO
     */
    public static CaseActivityDto fromEntity(CaseActivity activity) {
        if (activity == null) {
            return null;
        }
        return CaseActivityDto.builder()
            .id(activity.getId())
            .caseId(activity.getCaseId())
            .documentId(activity.getDocumentId())
            .activityType(activity.getActivityType())
            .previousStatus(activity.getPreviousStatus())
            .currentStatus(activity.getCurrentStatus())
            .stage(activity.getStage())
            .progress(activity.getProgress())
            .message(activity.getMessage())
            .metadata(activity.getMetadata())
            .targetType(activity.getTargetType())
            .targetId(activity.getTargetId())
            .actorMemberId(activity.getActorMemberId())
            .actorName(activity.getActorName())
            .createdAt(activity.getCreatedAt())
            .build();
    }

    /**
     * Processing status response (for SSE streaming)
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProcessingStatus {

        /**
         * The case ID
         */
        private String caseId;

        /**
         * Whether any group is currently being processed (has *ING status). SSE
         * connection should stay open while this is true.
         */
        private boolean isProcessing;

        /**
         * Current processing stage (IDLE, CLASSIFYING, PROCESSING)
         */
        private String currentStage;

        /**
         * Overall completeness percentage (0-100)
         */
        private int completeness;

        /**
         * List of document group status summaries
         */
        private List<GroupStatusSummary> groups;

        /**
         * Summary statistics for the Documents card
         */
        private GroupsSummary summary;

        /**
         * Timestamp when this status was generated
         */
        private long timestamp;

    }

    /**
     * Summary of individual document group status (for UI Documents card)
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GroupStatusSummary {

        /**
         * Group ID
         */
        private String groupId;

        /**
         * Group display name (e.g., "Financial Documents")
         */
        private String groupName;

        /**
         * Group status enum value
         */
        private String status;

        /**
         * Human-readable status display name
         */
        private String statusDisplayName;

        /**
         * Whether this group is currently processing (show spinner)
         */
        private boolean isProcessing;

        /**
         * Whether this group needs user review
         */
        private boolean needsReview;

        /**
         * Document category
         */
        private String category;

        /**
         * Number of pages in this group
         */
        private int pageCount;

        /**
         * Number of pages with CLASSIFYING status (for UNCLASSIFIED group)
         */
        private int classifyingPageCount;

    }

    /**
     * Summary statistics for document groups (for "X / Y ready" display)
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GroupsSummary {

        /**
         * Total number of groups
         */
        private int total;

        /**
         * Number of groups ready (COMPLETED)
         */
        private int ready;

        /**
         * Number of groups needing review (DRAFT, PENDING_REVIEW)
         */
        private int needReview;

        /**
         * Number of groups currently processing (CLASSIFYING, PROCESSING)
         */
        private int processing;

    }

    /**
     * Summary of individual document status
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DocumentStatusSummary {

        /**
         * Document ID
         */
        private String documentId;

        /**
         * Document title
         */
        private String title;

        /**
         * Document status enum value
         */
        private String status;

        /**
         * Human-readable status display name
         */
        private String statusDisplayName;

        /**
         * Whether this document is currently being processed
         */
        private boolean isProcessing;

    }

    /**
     * Summary of case-level statistics
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CaseStatusSummary {

        /**
         * Case status (e.g., READY_TO_FILL)
         */
        private String status;

        /**
         * Documentation status (e.g., DOCUMENTATION_IN_PROGRESS)
         */
        private String docStatus;

        /**
         * Total number of documents in the case
         */
        private int totalDocuments;

        /**
         * Number of completed documents
         */
        private int completedDocuments;

        /**
         * Number of documents currently being processed
         */
        private int processingDocuments;

        /**
         * Number of failed documents
         */
        private int failedDocuments;

        /**
         * Number of pending documents (not yet started processing)
         */
        private int pendingDocuments;

    }

    /**
     * Page status during classification for SSE notifications. Used to provide real-time
     * feedback when pages are being classified.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PageClassificationInfo {

        /**
         * Page ID
         */
        private String pageId;

        /**
         * Source file name
         */
        private String sourceFileName;

        /**
         * Page index within source document
         */
        private int pageIndex;

        /**
         * Thumbnail storage ID for preview
         */
        private String thumbnailStorageId;

        /**
         * Current group ID
         */
        private String groupId;

        /**
         * Current group name
         */
        private String groupName;

        /**
         * Move status (CLASSIFYING, NONE, PENDING_IN)
         */
        private String moveStatus;

        /**
         * Detected document type after classification
         */
        private String detectedDocumentType;

        /**
         * Classification confidence (0.0-1.0)
         */
        private Double confidence;

        /**
         * Brief summary of page content
         */
        private String briefSummary;

    }

    /**
     * Page movement event when page moves from UNCLASSIFIED to target group. Used for SSE
     * notifications during page grouping.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PageMovement {

        /**
         * Page ID
         */
        private String pageId;

        /**
         * Source group ID (typically UNCLASSIFIED)
         */
        private String sourceGroupId;

        /**
         * Source group name
         */
        private String sourceGroupName;

        /**
         * Target group ID
         */
        private String targetGroupId;

        /**
         * Target group name
         */
        private String targetGroupName;

        /**
         * Detected document type
         */
        private String detectedDocumentType;

    }

}
