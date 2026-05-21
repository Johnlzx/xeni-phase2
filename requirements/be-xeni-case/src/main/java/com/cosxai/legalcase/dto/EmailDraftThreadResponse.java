package com.cosxai.legalcase.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO for email draft thread creation response
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailDraftThreadResponse {

    /**
     * Thread ID for the email draft conversation
     */
    private String threadId;

    /**
     * Case ID
     */
    private String caseId;

    /**
     * Email type
     */
    private String emailType;

    /**
     * Whether this is a newly created thread (true) or existing thread (false)
     */
    private boolean isNew;

    /**
     * Initial system message for the email draft thread (if newly created)
     */
    private ConversationMessageDto initialMessage;

    /**
     * Client name extracted from case
     */
    private String clientName;

    /**
     * Thread creation timestamp
     */
    private LocalDateTime createdAt;

    /**
     * Thread status Values: 'active', 'draft', 'completed'
     */
    @Builder.Default
    private String status = "active";

    /**
     * Number of messages in the thread
     */
    @Builder.Default
    private int messageCount = 0;

    /**
     * Whether the thread requires user interaction
     */
    @Builder.Default
    private boolean requiresUserInteraction = true;

}