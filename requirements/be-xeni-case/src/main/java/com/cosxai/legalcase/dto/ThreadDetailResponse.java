package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response DTO for thread detail information
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Thread detail response containing comprehensive thread information")
public class ThreadDetailResponse {

    @Schema(description = "Thread unique identifier", example = "cd2b82d5-3c5c-3e6c-8df0-07b97a96202e")
    private String threadId;

    @Schema(description = "Associated case ID", example = "44c6cd75-b7c4-4e27-b643-ab14c15ee3a0")
    private String caseId;

    @Schema(description = "Thread title", example = "Passport Issues")
    private String title;

    @Schema(description = "Thread description", example = "Validation issues for passport document")
    private String description;

    @Schema(description = "Thread type", example = "DOCUMENT_ISSUE")
    private String type;

    @Schema(description = "Thread status", example = "active")
    private String status;

    @Schema(description = "Total message count in thread")
    private int messageCount;

    @Schema(description = "Unread message count")
    private int unreadCount;

    @Schema(description = "Thread participants")
    private List<String> participants;

    @Schema(description = "Thread creation time")
    private LocalDateTime createdAt;

    @Schema(description = "Last activity time")
    private LocalDateTime lastActivity;

    @Schema(description = "Associated document ID", example = "doc-passport-123")
    private String documentId;

    @Schema(description = "Associated document type", example = "Passport")
    private String documentType;

    @Schema(description = "Whether thread requires user interaction")
    private boolean requiresUserInteraction;

    @Schema(description = "Thread priority", example = "HIGH")
    private String priority;

    @Schema(description = "Additional metadata")
    private java.util.Map<String, Object> metadata;

    @Schema(description = "Recent messages preview (last 3 messages)")
    private List<ConversationMessageDto> recentMessages;

}