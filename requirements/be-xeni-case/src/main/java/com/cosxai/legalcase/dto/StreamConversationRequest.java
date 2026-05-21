package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.dto.preclassify.ClassificationConfirmationPayload;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * Request DTO for streaming conversation
 */
@lombok.Data
@lombok.Builder
@lombok.NoArgsConstructor
@lombok.AllArgsConstructor
public class StreamConversationRequest {

    @Parameter(description = "User message content", required = true, example = "My email is john@example.com")
    private String message;

    @Schema(description = "Message type determining the processing workflow. See ConversationMessageType enum for all valid values.",
            example = "file_processing")
    @lombok.Builder.Default
    private ConversationMessageType type = ConversationMessageType.GENERAL;

    @Parameter(description = "User ID", example = "user123")
    @lombok.Builder.Default
    private String userId = "anonymous";

    @Parameter(description = "Thread ID for conversation context (required for email_draft type)",
            example = "thread-abc-123")
    private String threadId;

    @Parameter(description = "Additional metadata")
    private Map<String, Object> metadata;

    @Schema(description = "Case creation command payload for orchestrating new case creation or appending messages")
    private CaseCreationCommandRequest caseCreation;

    // File processing fields (optional)
    @Schema(description = "List of document IDs to process (for file_processing type) - DEPRECATED: Use storageIds instead",
            example = "[\"doc-uuid-1\", \"doc-uuid-2\"]", deprecated = true)
    @Deprecated(since = "2.0.0", forRemoval = false)
    @Size(max = 100, message = "Maximum 100 document IDs allowed per request")
    private List<String> documentIds;

    private Boolean isCreateCase = false;

    @Schema(description = "List of storage IDs from file upload service to process (for file_processing type)",
            example = "[\"storage-uuid-1\", \"storage-uuid-2\"]")
    @Size(max = 100, message = "Maximum 100 storage IDs allowed per request")
    private List<String> storageIds;

    @Schema(description = "Explicit document type hint for uploaded files (e.g. PASSPORT)", example = "PASSPORT")
    private String documentType;

    // Auto-fill fields (optional)
    @Schema(description = "Workflow ID for auto-fill processing (for auto_fill type)", example = "workflow_123")
    private String workflowId;

    @Schema(description = "Additional context for auto-fill workflow", example = "Additional context or parameters")
    private String context;

    @Schema(description = "Missing fields info about email draft conversation",
            example = "[\"applicationDetails.intendedArrivalDate\"]")
    private List<String> fields;

    @Schema(description = "Classification confirmation payload for confirm_and_process type")
    private ClassificationConfirmationPayload classificationConfirmation;

    @Schema(description = "Target document group ID. When provided, pages will be directly assigned to this group without AI grouping",
            example = "group-uuid-123")
    private String targetGroupId;

    @Schema(description = "Source service that triggered the upload (e.g. be-core-storage, be-core-messaging). "
            + "Used to stamp DocumentGroups with their origin.", example = "be-core-messaging")
    @Size(max = 50, message = "Source service identifier must not exceed 50 characters")
    private String sourceService;

}
