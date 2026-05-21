package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.CaseActivity;
import com.cosxai.legalcase.dto.CaseActivityDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Service for managing case activities. Provides functionality to: 1. Record activities
 * at various stages 2. Query activities for SSE streaming and history 3. Build current
 * processing status from activities
 */
public interface CaseActivityService {

    // ==================== Activity Recording Methods ====================

    /**
     * Record that case processing has started. This is a case-level activity (documentId
     * is null).
     * @param caseId The case ID
     * @param totalDocuments Number of documents to be processed
     */
    void recordCaseProcessingStarted(String caseId, int totalDocuments);

    /**
     * Record that individual document processing has started.
     * @param caseId The case ID
     * @param documentId The document ID
     * @param stage Initial processing stage
     */
    void recordDocumentProcessingStarted(String caseId, String documentId, String stage);

    /**
     * Record a document status change.
     * @param caseId The case ID
     * @param documentId The document ID
     * @param previousStatus Previous document status
     * @param currentStatus New document status
     * @param stage Processing stage
     * @param progress Progress percentage (0-100)
     * @param message Human-readable message
     */
    void recordDocumentStatusChange(String caseId, String documentId, String previousStatus, String currentStatus,
            String stage, Integer progress, String message);

    /**
     * Record that document processing completed successfully.
     * @param caseId The case ID
     * @param documentId The document ID
     * @param finalStatus Final document status
     */
    void recordDocumentCompleted(String caseId, String documentId, String finalStatus);

    /**
     * Record that document processing failed.
     * @param caseId The case ID
     * @param documentId The document ID
     * @param error Error message
     */
    void recordDocumentFailed(String caseId, String documentId, String error);

    /**
     * Record that case processing has completed (all documents processed). This is a
     * case-level activity (documentId is null).
     * @param caseId The case ID
     */
    void recordCaseProcessingCompleted(String caseId);

    // ==================== Group Activity Recording Methods ====================

    /**
     * Record that group processing has started.
     * @param caseId The case ID
     * @param groupId The group ID
     * @param groupName The group display name
     * @param pageCount Number of pages in the group
     */
    void recordGroupProcessingStarted(String caseId, String groupId, String groupName, int pageCount);

    /**
     * Record a group status change.
     * @param caseId The case ID
     * @param groupId The group ID
     * @param groupName The group display name
     * @param previousStatus Previous group status
     * @param currentStatus New group status
     * @param message Human-readable message
     */
    void recordGroupStatusChange(String caseId, String groupId, String groupName, String previousStatus,
            String currentStatus, String message);

    /**
     * Record that group processing completed successfully.
     * @param caseId The case ID
     * @param groupId The group ID
     * @param groupName The group display name
     */
    void recordGroupProcessingCompleted(String caseId, String groupId, String groupName);

    /**
     * Record that group processing failed.
     * @param caseId The case ID
     * @param groupId The group ID
     * @param groupName The group display name
     * @param error Error message
     */
    void recordGroupProcessingFailed(String caseId, String groupId, String groupName, String error);

    /**
     * Record a generic case activity.
     * @param activity The activity to record
     * @return The saved activity
     */
    CaseActivity recordActivity(CaseActivity activity);

    // ==================== Query Methods ====================

    /**
     * Get recent activities for a case.
     * @param caseId The case ID
     * @param limit Maximum number of activities to return
     * @return List of recent activities, newest first
     */
    List<CaseActivity> getRecentActivities(String caseId, int limit);

    /**
     * Get activities since a specific timestamp. Used for SSE reconnection to catch up on
     * missed activities.
     * @param caseId The case ID
     * @param since Timestamp to query from
     * @return List of activities since the timestamp, oldest first
     */
    List<CaseActivity> getActivitiesSince(String caseId, LocalDateTime since);

    /**
     * Check if case has any active processing.
     * @param caseId The case ID
     * @return true if processing is active
     */
    boolean isProcessingActive(String caseId);

    /**
     * Get paginated activities for a case (REST API).
     * @param caseId The case ID
     * @param pageable Pagination parameters
     * @return Page of activity DTOs
     */
    Page<CaseActivityDto> getActivities(String caseId, Pageable pageable);

    /**
     * Get paginated activities for a case filtered by activity types.
     * @param caseId The case ID
     * @param activityTypes List of activity types to filter by
     * @param pageable Pagination parameters
     * @return Page of activity DTOs
     */
    Page<CaseActivityDto> getActivitiesByTypes(String caseId, List<CaseActivity.ActivityType> activityTypes,
            Pageable pageable);

    // ==================== Status Building ====================

    /**
     * Build current processing status from activities and document states. This is the
     * primary method used by the SSE streaming service.
     * @param caseId The case ID
     * @return Current processing status response
     */
    CaseActivityDto.ProcessingStatus buildCurrentStatus(String caseId);

}
