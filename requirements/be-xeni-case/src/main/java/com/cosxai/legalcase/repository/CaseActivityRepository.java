package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.CaseActivity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository for case activities. Provides queries for: - SSE streaming: current status,
 * activities since timestamp - Activity history with pagination and filtering -
 * Analytics: processing time calculations
 */
@Repository
public interface CaseActivityRepository extends JpaRepository<CaseActivity, String> {

    /**
     * Get recent activities for a case, ordered by creation time (newest first)
     * @param caseId The case ID
     * @param pageable Pagination parameters
     * @return List of recent activities
     */
    @Query("SELECT a FROM CaseActivity a WHERE a.caseId = :caseId ORDER BY a.createdAt DESC")
    List<CaseActivity> findByCaseIdOrderByCreatedAtDesc(@Param("caseId") String caseId, Pageable pageable);

    /**
     * Get activities for a case with pagination (for REST API)
     * @param caseId The case ID
     * @param pageable Pagination parameters
     * @return Page of activities
     */
    @Query("SELECT a FROM CaseActivity a WHERE a.caseId = :caseId ORDER BY a.createdAt DESC")
    Page<CaseActivity> findByCaseIdPaged(@Param("caseId") String caseId, Pageable pageable);

    /**
     * Get activities for a case filtered by activity types with pagination
     * @param caseId The case ID
     * @param activityTypes List of activity types to filter by
     * @param pageable Pagination parameters
     * @return Page of activities
     */
    @Query("SELECT a FROM CaseActivity a WHERE a.caseId = :caseId AND a.activityType IN :activityTypes ORDER BY a.createdAt DESC")
    Page<CaseActivity> findByCaseIdAndActivityTypesIn(@Param("caseId") String caseId,
            @Param("activityTypes") List<CaseActivity.ActivityType> activityTypes, Pageable pageable);

    /**
     * Get the latest activity for each document in a case. Used to reconstruct current
     * status snapshot.
     * @param caseId The case ID
     * @return List of latest activities per document
     */
    @Query(value = """
            SELECT DISTINCT ON (document_id) *
            FROM case_activities
            WHERE case_id = :caseId AND document_id IS NOT NULL
            ORDER BY document_id, created_at DESC
            """, nativeQuery = true)
    List<CaseActivity> findLatestActivityPerDocument(@Param("caseId") String caseId);

    /**
     * Get activities since a specific timestamp for SSE reconnection. Returns activities
     * in chronological order.
     * @param caseId The case ID
     * @param since The timestamp to query from
     * @return List of activities since the timestamp
     */
    @Query("SELECT a FROM CaseActivity a WHERE a.caseId = :caseId AND a.createdAt > :since ORDER BY a.createdAt ASC")
    List<CaseActivity> findByCaseIdAndCreatedAtAfter(@Param("caseId") String caseId,
            @Param("since") LocalDateTime since);

    /**
     * Check if case has any active processing. A case is considered actively processing
     * if there's a CASE_PROCESSING_STARTED activity without a corresponding
     * CASE_PROCESSING_COMPLETED activity after it.
     * @param caseId The case ID
     * @return true if processing is active
     */
    @Query("""
            SELECT COUNT(a) > 0 FROM CaseActivity a WHERE a.caseId = :caseId
            AND a.activityType = 'CASE_PROCESSING_STARTED'
            AND NOT EXISTS (
                SELECT 1 FROM CaseActivity a2
                WHERE a2.caseId = :caseId
                AND a2.activityType = 'CASE_PROCESSING_COMPLETED'
                AND a2.createdAt > a.createdAt
            )
            """)
    boolean isProcessingActive(@Param("caseId") String caseId);

    /**
     * Get the latest case-level activity (CASE_PROCESSING_STARTED or
     * CASE_PROCESSING_COMPLETED)
     * @param caseId The case ID
     * @return The latest case-level activity
     */
    @Query("""
            SELECT a FROM CaseActivity a
            WHERE a.caseId = :caseId AND a.documentId IS NULL             ORDER BY a.createdAt DESC
            LIMIT 1
            """)
    Optional<CaseActivity> findLatestCaseLevelActivity(@Param("caseId") String caseId);

    /**
     * Get all activities for a specific document, ordered by creation time
     * @param documentId The document ID
     * @return List of activities for the document
     */
    @Query("SELECT a FROM CaseActivity a WHERE a.documentId = :documentId ORDER BY a.createdAt ASC")
    List<CaseActivity> findByDocumentIdOrderByCreatedAtAsc(@Param("documentId") String documentId);

    /**
     * Count activities for a case (for analytics)
     * @param caseId The case ID
     * @return Number of activities
     */
    @Query("SELECT COUNT(a) FROM CaseActivity a WHERE a.caseId = :caseId")
    long countByCaseId(@Param("caseId") String caseId);

    /**
     * Find the most recent DOCUMENT_STATUS_CHANGED activity for a document
     * @param documentId The document ID
     * @return The latest status change activity
     */
    @Query("""
            SELECT a FROM CaseActivity a
            WHERE a.documentId = :documentId AND a.activityType = 'DOCUMENT_STATUS_CHANGED'             ORDER BY a.createdAt DESC
            LIMIT 1
            """)
    Optional<CaseActivity> findLatestStatusChangeForDocument(@Param("documentId") String documentId);

    /**
     * Delete all activities for a case (for cleanup/testing)
     * @param caseId The case ID
     * @return Number of deleted activities
     */
    @Modifying
    @Query("DELETE FROM CaseActivity a WHERE a.caseId = :caseId")
    int deleteByCaseId(@Param("caseId") String caseId);

    /**
     * Find activities by target type for a case
     * @param caseId The case ID
     * @param targetType The target type
     * @param pageable Pagination parameters
     * @return Page of activities
     */
    @Query("SELECT a FROM CaseActivity a WHERE a.caseId = :caseId AND a.targetType = :targetType ORDER BY a.createdAt DESC")
    Page<CaseActivity> findByCaseIdAndTargetType(@Param("caseId") String caseId,
            @Param("targetType") CaseActivity.TargetType targetType, Pageable pageable);

}
