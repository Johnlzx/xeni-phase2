package com.cosxai.legalcase.service.stream;

import java.time.Duration;

/**
 * Constants for conversation controller to reduce code duplication
 */
public final class ConversationConstants {

    private ConversationConstants() {
        // Utility class
    }

    // SSE Event Names
    public static final String EVENT_STREAM_CONNECTED = "stream_connected";

    public static final String EVENT_ERROR = "error";

    public static final String EVENT_CONVERSATION_MESSAGE = "conversationMessage";

    public static final String EVENT_CASE_CREATED = "case_created";

    public static final String EVENT_ANALYSIS_START = "analysis_start";

    public static final String EVENT_EMAIL_CONTENT_CHUNK = "email_content_chunk";

    public static final String EVENT_EMAIL_DRAFT_CREATED = "email_draft_created";

    public static final String EVENT_EMAIL_CONVERSATION_COMPLETED = "email_conversation_completed";

    public static final String EVENT_AI_RESPONSE_CHUNK = "ai_response_chunk";

    public static final String EVENT_AUTO_FILL_PROGRESS = "auto_fill_progress";

    public static final String EVENT_AUTO_FILL_COMPLETED = "auto_fill_completed";

    public static final String EVENT_MESSAGE_COMPLETED = "messageCompleted";

    public static final String EVENT_MESSAGE_PROCESSING = "messageProcessing";

    public static final String EVENT_MESSAGE_STATUS = "messageStatus";

    public static final String EVENT_MESSAGE_PROGRESS = "messageProgress";

    public static final String EVENT_MESSAGE_FAILED = "messageFailed";

    public static final String EVENT_MESSAGE_TIMEOUT = "messageTimeout";

    // Common Field Names
    public static final String FIELD_CASE_ID = "caseId";

    public static final String FIELD_MESSAGE_ID = "messageId";

    public static final String FIELD_THREAD_ID = "threadId";

    public static final String FIELD_WORKFLOW_ID = "workflowId";

    public static final String FIELD_ERROR = "error";

    public static final String FIELD_STATUS = "status";

    public static final String FIELD_PROGRESS = "progress";

    public static final String FIELD_CONTENT = "content";

    public static final String FIELD_TITLE = "title";

    public static final String FIELD_METADATA = "metadata";

    public static final String FIELD_MESSAGE = "message";

    public static final String FIELD_TIMESTAMP = "timestamp";

    public static final String FIELD_ERROR_TYPE = "errorType";

    // Status Values
    public static final String STATUS_COMPLETED = "completed";

    public static final String STATUS_PROCESSING = "processing";

    public static final String STATUS_FAILED = "failed";

    // Request Types
    public static final String REQUEST_TYPE_EMAIL_DRAFT_CREATION = "email_draft_creation";

    public static final String REQUEST_TYPE_EMAIL_DRAFT_CONVERSATION = "email_draft_conversation";

    public static final String REQUEST_TYPE_DOCUMENTS_SUMMARY = "documents_summary";

    public static final String REQUEST_TYPE_AUTO_FILL = "auto_fill";

    // Pre-classification SSE Events
    public static final String EVENT_CLASSIFICATION_STARTED = "classification_started";

    public static final String EVENT_CLASSIFICATION_PROGRESS = "classification_progress";

    public static final String EVENT_CLASSIFICATION_COMPLETE = "classification_complete";

    public static final String EVENT_CLASSIFICATION_ERROR = "classification_error";

    // Group Processing SSE Events (ConfirmProcessStreamHandler)
    public static final String EVENT_GROUP_PROCESSING_PROGRESS = "group_processing_progress";

    // Merge SSE Events
    public static final String EVENT_MERGE_STARTED = "merge_started";

    public static final String EVENT_MERGE_PROGRESS = "merge_progress";

    public static final String EVENT_MERGE_COMPLETE = "merge_complete";

    public static final String EVENT_MERGE_ERROR = "merge_error";

    // Common Messages
    public static final String ERROR_WORKFLOW_ID_REQUIRED = "Workflow ID is required for auto-fill processing";

    public static final String ERROR_DOCUMENT_IDS_REQUIRED = "Document IDs are required for file processing";

    public static final String ERROR_PROCESSING_FAILED = "Processing failed: Request timed out";

    public static final String ERROR_TYPE_TIMEOUT = "timeoutError";

    public static final String ERROR_TYPE_SYSTEM = "systemError";

    public static final String ERROR_TYPE_OCR_QUALITY = "ocrQualityError";

    public static final long STREAM_TIMEOUT_MINUTES = 5;

    public static final Duration STREAM_TIMEOUT_DURATION = Duration.ofMinutes(STREAM_TIMEOUT_MINUTES);

    // Icons
    public static final String ICON_MAIL = "mail";

    public static final String ICON_BOT = "bot";

    public static final String ICON_FILE_TEXT = "file-text";

    public static final String ICON_MESSAGE_CIRCLE = "message-circle";

    public static final String ICON_SPARKLES = "sparkles";

    public static final String ICON_CLOCK = "clock";

    public static final String ICON_ERROR = "error";

    // Phases for auto-fill progress
    public static final String PHASE_INITIALIZING_WORKFLOW = "initializing_workflow";

    public static final String PHASE_CONNECTING_PORTAL = "connecting_portal";

    public static final String PHASE_FILLING_FORMS = "filling_forms";

    public static final String MESSAGE_PROCESSING_TIMEOUT = ERROR_PROCESSING_FAILED;

    // Case Processing Status SSE Events (kept for backward compatibility)
    public static final String EVENT_STATUS_CONNECTED = "status_connected";

    public static final String EVENT_PROCESSING_STATUS_UPDATE = "processing_status_update";

    public static final String EVENT_PROCESSING_COMPLETED = "processing_completed";

    public static final String EVENT_PROCESSING_ERROR = "processing_error";

    public static final String EVENT_HEARTBEAT = "heartbeat";

    // Case Activity SSE Events
    public static final String EVENT_ACTIVITIES_CONNECTED = "activities_connected";

    public static final String EVENT_ACTIVITY_CREATED = "activity_created";

    // Page Classification SSE Events (for activities stream - real-time page status)
    public static final String EVENT_PAGE_CLASSIFICATION_STARTED = "page_classification_started";

    public static final String EVENT_PAGE_CLASSIFICATION_PROGRESS = "page_classification_progress";

    public static final String EVENT_PAGES_GROUPED = "pages_grouped";

    // Observer-driven timeout event (emitted when SSE observer detects stuck groups)
    public static final String EVENT_PROCESSING_TIMEOUT = "processing_timeout";

    // Processing Stages
    public static final String STAGE_IDLE = "IDLE";

    public static final String STAGE_CLASSIFICATION = "CLASSIFICATION";

    public static final String STAGE_OCR_PROCESSING = "OCR_PROCESSING";

    public static final String STAGE_VALIDATING = "VALIDATING";

    public static final String STAGE_PROFILE_CONSOLIDATING = "PROFILE_CONSOLIDATING";

    public static final String STAGE_COMPLETED = "COMPLETED";

    public static final String STAGE_FAILED = "FAILED";

}
