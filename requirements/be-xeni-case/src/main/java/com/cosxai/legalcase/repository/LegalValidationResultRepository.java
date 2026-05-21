package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.LegalValidationResult;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.enums.ValidationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository for LegalValidationResult entities Provides comprehensive querying
 * capabilities for validation results and analytics
 */
@Repository
public interface LegalValidationResultRepository extends JpaRepository<LegalValidationResult, String> {

    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.profile.legalCase.id = :caseId
            AND lvr.isCurrent = true
            ORDER BY lvr.severity DESC, lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByCaseId(@Param("caseId") String caseId);

    /**
     * Find all validation results for a specific profile
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.isCurrent = true
            ORDER BY lvr.severity DESC, lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByProfileId(@Param("profileId") String profileId);

    /**
     * Find validation results by profile and category
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.category = :category
            AND lvr.isCurrent = true
            ORDER BY lvr.severity DESC, lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByProfileIdAndCategory(@Param("profileId") String profileId,
            @Param("category") LegalRuleCategory category);

    /**
     * Find all validation results for a specific document
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.document.id = :documentId
            AND lvr.isCurrent = true
            ORDER BY lvr.severity DESC, lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByDocumentId(@Param("documentId") String documentId);

    /**
     * Find validation results by document ID and current status
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.document.id = :documentId
            AND lvr.isCurrent = :isCurrent
            ORDER BY lvr.severity DESC, lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByDocumentIdAndIsCurrent(@Param("documentId") String documentId,
            @Param("isCurrent") Boolean isCurrent);

    /**
     * Find validation results by document and status
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.document.id = :documentId
            AND lvr.status = :status
            AND lvr.isCurrent = true
            ORDER BY lvr.severity DESC, lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByDocumentIdAndStatus(@Param("documentId") String documentId,
            @Param("status") ValidationStatus status);

    /**
     * Find validation results for multiple documents
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.document.id IN :documentIds
            AND lvr.isCurrent = true
            ORDER BY lvr.document.id, lvr.severity DESC, lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByDocumentIdIn(@Param("documentIds") List<String> documentIds);

    /**
     * Mark all validation results for a document as non-current (used when document is
     * re-uploaded)
     */
    @Modifying
    @Query("""
            UPDATE LegalValidationResult lvr
            SET lvr.isCurrent = false, lvr.updatedAt = CURRENT_TIMESTAMP
            WHERE lvr.document.id = :documentId
            AND lvr.isCurrent = true
            """)
    int markAsNonCurrentForDocument(@Param("documentId") String documentId);

    /**
     * Find validation results by profile and document type (via category)
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.category = :category
            AND lvr.document.id IS NOT NULL
            AND lvr.isCurrent = true
            ORDER BY lvr.document.id, lvr.severity DESC, lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByProfileIdAndCategoryWithDocument(@Param("profileId") String profileId,
            @Param("category") LegalRuleCategory category);

    /**
     * Find validation results by profile and severity
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.severity = :severity
            AND lvr.isCurrent = true
            ORDER BY lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByProfileIdAndSeverity(@Param("profileId") String profileId,
            @Param("severity") ValidationSeverity severity);

    /**
     * Find validation results by profile and status
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.status = :status
            AND lvr.isCurrent = true
            ORDER BY lvr.severity DESC, lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByProfileIdAndStatus(@Param("profileId") String profileId,
            @Param("status") ValidationStatus status);

    /**
     * Find unresolved critical validation results for a profile
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.severity = 'CRITICAL'
            AND lvr.isResolved = false
            AND lvr.isCurrent = true
            ORDER BY lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findUnresolvedCriticalIssues(@Param("profileId") String profileId);

    /**
     * Find all unresolved validation results requiring attention
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.isResolved = false
            AND lvr.isCurrent = true
            AND (lvr.severity = 'CRITICAL' OR lvr.severity = 'WARNING')
            ORDER BY lvr.severity DESC, lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findUnresolvedIssuesRequiringAttention(@Param("profileId") String profileId);

    /**
     * Find validation results by field path
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.fieldPath = :fieldPath
            AND lvr.isCurrent = true
            ORDER BY lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByProfileIdAndFieldPath(@Param("profileId") String profileId,
            @Param("fieldPath") String fieldPath);

    /**
     * Find the latest validation result for a specific field
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.fieldPath = :fieldPath
            AND lvr.isCurrent = true
            ORDER BY lvr.validatedAt DESC
            LIMIT 1
            """)
    LegalValidationResult findLatestByProfileIdAndFieldPath(@Param("profileId") String profileId,
            @Param("fieldPath") String fieldPath);

    /**
     * Count validation results by profile and severity
     */
    @Query("""
            SELECT lvr.severity, COUNT(lvr) FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.isCurrent = true
            GROUP BY lvr.severity
            """)
    List<Object[]> countByProfileIdAndSeverity(@Param("profileId") String profileId);

    /**
     * Count validation results by profile and status
     */
    @Query("""
            SELECT lvr.status, COUNT(lvr) FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.isCurrent = true
            GROUP BY lvr.status
            """)
    List<Object[]> countByProfileIdAndStatus(@Param("profileId") String profileId);

    /**
     * Count unresolved issues by category for a profile
     */
    @Query("""
            SELECT lvr.category, COUNT(lvr) FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.isResolved = false
            AND lvr.isCurrent = true
            GROUP BY lvr.category
            """)
    List<Object[]> countUnresolvedIssuesByCategory(@Param("profileId") String profileId);

    /**
     * Mark all previous validation results as non-current for a profile
     */
    @Modifying
    @Query("""
            UPDATE LegalValidationResult lvr
            SET lvr.isCurrent = false
            WHERE lvr.profile.id = :profileId
            """)
    void markAllAsNonCurrentForProfile(@Param("profileId") String profileId);

    /**
     * Mark validation results as non-current for a specific field
     */
    @Modifying
    @Query("""
            UPDATE LegalValidationResult lvr
            SET lvr.isCurrent = false
            WHERE lvr.profile.id = :profileId
            AND lvr.fieldPath = :fieldPath
            """)
    void markAsNonCurrentForField(@Param("profileId") String profileId, @Param("fieldPath") String fieldPath);

    /**
     * Mark validation results as non-current for a specific category CRITICAL: Used by
     * DeduplicationNode to clean stale validation data when documents are replaced
     */
    @Modifying
    @Query("""
            UPDATE LegalValidationResult lvr
            SET lvr.isCurrent = false
            WHERE lvr.profile.id = :profileId
            AND lvr.category = :category
            """)
    int markAsNonCurrentForCategory(@Param("profileId") String profileId,
            @Param("category") com.cosxai.legalcase.enums.LegalRuleCategory category);

    /**
     * Mark validation results as non-current for a category and profile, excluding
     * current document This prevents accidentally marking current document's validation
     * results as non-current
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE LegalValidationResult lvr
            SET lvr.isCurrent = false
            WHERE lvr.category = :category
            AND lvr.profile.id = :profileId
            AND lvr.document.id != :excludeDocumentId
            AND lvr.isCurrent = true
            """)
    int markAsNonCurrentForCategoryByDocumentId(@Param("category") LegalRuleCategory category,
            @Param("profileId") String profileId, @Param("excludeDocumentId") String excludeDocumentId);

    /**
     * Delete old validation results (cleanup)
     */
    @Modifying
    @Query("""
            DELETE FROM LegalValidationResult lvr
            WHERE lvr.isCurrent = false
            AND lvr.validatedAt < :cutoffDate
            """)
    void deleteOldResults(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Find validation results for bulk operations (admin/maintenance)
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.validatedAt BETWEEN :startDate AND :endDate
            ORDER BY lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByValidatedAtBetween(@Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /**
     * Find validation results that need attention across all profiles
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.isResolved = false
            AND lvr.isCurrent = true
            AND (lvr.severity = 'CRITICAL' OR lvr.severity = 'WARNING')
            AND lvr.isAcknowledged = false
            ORDER BY lvr.severity DESC, lvr.validatedAt ASC
            """)
    List<LegalValidationResult> findUnacknowledgedIssuesRequiringAttention();

    /**
     * Get validation summary statistics for a profile
     */
    @Query("""
            SELECT
                COUNT(lvr) as totalValidations,
                SUM(CASE WHEN lvr.status = 'PASSED' THEN 1 ELSE 0 END) as passedCount,
                SUM(CASE WHEN lvr.status = 'FAILED' THEN 1 ELSE 0 END) as failedCount,
                SUM(CASE WHEN lvr.status = 'WARNING' THEN 1 ELSE 0 END) as warningCount,
                SUM(CASE WHEN lvr.severity = 'CRITICAL' AND lvr.isResolved = false THEN 1 ELSE 0 END) as criticalUnresolvedCount,
                SUM(CASE WHEN lvr.severity = 'WARNING' AND lvr.isResolved = false THEN 1 ELSE 0 END) as warningUnresolvedCount
            FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.isCurrent = true
            """)
    Object[] getValidationSummaryForProfile(@Param("profileId") String profileId);

    /**
     * Find validation results by legal rule
     */
    @Query("""
            SELECT lvr FROM LegalValidationResult lvr
            WHERE lvr.legalRule.id = :ruleId
            AND lvr.isCurrent = true
            ORDER BY lvr.validatedAt DESC
            """)
    List<LegalValidationResult> findByLegalRuleId(@Param("ruleId") String ruleId);

    /**
     * Check if a profile has any blocking validation issues
     */
    @Query("""
            SELECT COUNT(lvr) > 0 FROM LegalValidationResult lvr
            WHERE lvr.profile.id = :profileId
            AND lvr.severity = 'CRITICAL'
            AND lvr.status = 'FAILED'
            AND lvr.isResolved = false
            AND lvr.isCurrent = true
            """)
    boolean hasBlockingIssues(@Param("profileId") String profileId);

}
