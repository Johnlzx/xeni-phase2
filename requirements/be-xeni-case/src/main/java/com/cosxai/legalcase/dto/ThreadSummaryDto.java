package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO for thread summary information Used to provide thread overview without loading all
 * messages
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ThreadSummaryDto {

    /**
     * Thread unique identifier
     */
    private String threadId;

    /**
     * Thread type (DOCUMENT_VALIDATION, EMAIL_DRAFT, FIELD_CORRECTION, etc.)
     */
    private String threadType;

    /**
     * Number of messages in the thread
     */
    private Integer messageCount;

    /**
     * Number of unread messages
     */
    private Integer unreadCount;

    /**
     * Thread title or subject
     */
    private String title;

    /**
     * Brief description or first message preview
     */
    private String description;

    /**
     * Thread status (active, resolved, pending_action)
     */
    private String status;

    /**
     * Last activity timestamp
     */
    private LocalDateTime lastActivityAt;

    /**
     * Document ID if this is a document-related thread
     */
    private String documentId;

    /**
     * Document name for display
     */
    private String documentName;

    /**
     * Whether thread requires user interaction
     */
    private Boolean requiresUserInteraction;

    /**
     * Priority level (HIGH, NORMAL, LOW)
     */
    private String priority;

    /**
     * Issue count if this is a validation thread
     */
    private Integer issueCount;

    /**
     * Critical issue count
     */
    private Integer criticalIssueCount;

}