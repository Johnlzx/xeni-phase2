package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface DocumentGroupRepository extends JpaRepository<DocumentGroup, String> {

    @Query("SELECT g FROM DocumentGroup g WHERE g.legalCase.id = :caseId ORDER BY g.createdAt DESC")
    List<DocumentGroup> findByCaseId(@Param("caseId") String caseId);

    /**
     * Find all non-deleted groups for a case. Note: Hibernate's @SoftDelete already
     * filters deleted entities automatically, so this is equivalent to findByCaseId but
     * kept for explicit intent.
     */
    @Query("SELECT g FROM DocumentGroup g WHERE g.legalCase.id = :caseId ORDER BY g.createdAt DESC")
    List<DocumentGroup> findByCaseIdAndDeletedFalse(@Param("caseId") String caseId);

    @Query("SELECT g FROM DocumentGroup g WHERE g.legalCase.id = :caseId AND g.status = :status ORDER BY g.createdAt DESC")
    List<DocumentGroup> findByCaseIdAndStatus(@Param("caseId") String caseId, @Param("status") GroupStatus status);

    @Query("SELECT g FROM DocumentGroup g WHERE g.legalCase.id = :caseId AND g.status = 'DRAFT'")
    List<DocumentGroup> findDraftGroupsByCaseId(@Param("caseId") String caseId);

    @Query("SELECT COUNT(g) FROM DocumentGroup g WHERE g.legalCase.id = :caseId AND g.status = :status")
    long countByCaseIdAndStatus(@Param("caseId") String caseId, @Param("status") GroupStatus status);

    @Query("SELECT COUNT(g) FROM DocumentGroup g WHERE g.id IN :groupIds AND g.legalCase.id = :caseId")
    long countByIdInAndCaseId(@Param("groupIds") List<String> groupIds, @Param("caseId") String caseId);

    boolean existsByIdAndLegalCaseId(String groupId, String caseId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DocumentGroup g SET g.status = :status, g.updatedAt = CURRENT_TIMESTAMP WHERE g.id = :groupId")
    int updateStatus(@Param("groupId") String groupId, @Param("status") GroupStatus status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DocumentGroup g SET g.mergedDocumentId = :mergedDocumentId, g.status = 'MERGED', g.updatedAt = CURRENT_TIMESTAMP WHERE g.id = :groupId")
    int setMergedDocument(@Param("groupId") String groupId, @Param("mergedDocumentId") String mergedDocumentId);

    /**
     * Count groups with the same category for a case. Used for generating sequence
     * numbers when creating duplicate container types.
     */
    @Query("SELECT COUNT(g) FROM DocumentGroup g WHERE g.legalCase.id = :caseId "
            + "AND (g.confirmedCategory = :category OR g.suggestedCategory = :category)")
    long countByCategory(@Param("caseId") String caseId,
            @Param("category") com.cosxai.legalcase.domain.DocumentType.DocumentCategory category);

    /**
     * Find groups by case ID with specific statuses and non-null document type. Used by
     * checklist document matching to associate ready groups with sections.
     */
    @Query("SELECT g FROM DocumentGroup g WHERE g.legalCase.id = :caseId "
            + "AND g.status IN :statuses AND g.documentType IS NOT NULL " + "ORDER BY g.createdAt DESC")
    List<DocumentGroup> findByCaseIdAndStatusIn(@Param("caseId") String caseId,
            @Param("statuses") List<GroupStatus> statuses);

    // === Performance Optimized Queries for listGroups API ===

    /**
     * Find all groups for a case without fetching pages. Use this with batch page loading
     * to avoid N+1 and Cartesian product issues.
     */
    @Query("SELECT g FROM DocumentGroup g WHERE g.legalCase.id = :caseId ORDER BY g.createdAt DESC")
    List<DocumentGroup> findAllByCaseId(@Param("caseId") String caseId);

    /**
     * Batch fetch group names by IDs. Used for resolving targetGroupId to display names
     * without N+1 queries.
     */
    @Query("SELECT g.id, COALESCE(g.confirmedCategory, g.suggestedCategory) FROM DocumentGroup g WHERE g.id IN :groupIds")
    List<Object[]> findCategoriesByIds(@Param("groupIds") java.util.Collection<String> groupIds);

    /**
     * Soft delete a group by ID using native query. This bypasses Hibernate's entity
     * loading and avoids EntityNotFoundException when the group has references to
     * soft-deleted pages in the persistence context.
     * @param groupId Group ID to delete
     * @return Number of rows affected (1 if deleted, 0 if not found)
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE document_groups SET deleted = true WHERE id = :groupId AND deleted = false",
            nativeQuery = true)
    int softDeleteById(@Param("groupId") String groupId);

    // === Timeout Cleanup Methods (lock-free batch updates) ===

    /**
     * Reset stuck CLASSIFYING groups to PENDING_REVIEW (for regular groups). Only affects
     * non-UNCLASSIFIED groups that have been in CLASSIFYING status longer than threshold.
     * Lock-free: uses updatedAt condition to avoid interfering with active processes.
     * Uses PENDING_REVIEW to preserve any partial classification progress.
     * @param threshold Only reset groups with updatedAt before this time
     * @return Number of groups reset
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DocumentGroup g SET g.status = 'PENDING_REVIEW', g.updatedAt = CURRENT_TIMESTAMP "
            + "WHERE g.status = 'CLASSIFYING' AND g.updatedAt < :threshold "
            + "AND (g.isUnclassified IS NULL OR g.isUnclassified = false)")
    int resetStuckClassifyingGroups(@Param("threshold") LocalDateTime threshold);

    /**
     * Reset stuck CLASSIFYING UNCLASSIFIED groups to DRAFT. Only affects UNCLASSIFIED
     * groups that have been in CLASSIFYING status longer than threshold. Lock-free: uses
     * updatedAt condition to avoid interfering with active processes. Uses DRAFT because
     * UNCLASSIFIED group is just a holding area.
     * @param threshold Only reset groups with updatedAt before this time
     * @return Number of groups reset
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DocumentGroup g SET g.status = 'DRAFT', g.updatedAt = CURRENT_TIMESTAMP "
            + "WHERE g.status = 'CLASSIFYING' AND g.updatedAt < :threshold " + "AND g.isUnclassified = true")
    int resetStuckClassifyingUnclassifiedGroups(@Param("threshold") LocalDateTime threshold);

    /**
     * Reset stuck PROCESSING groups to MERGED. Only affects groups that have been in
     * PROCESSING status longer than threshold. Lock-free: uses updatedAt condition to
     * avoid interfering with active processes.
     * @param threshold Only reset groups with updatedAt before this time
     * @return Number of groups reset
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DocumentGroup g SET g.status = 'MERGED', g.updatedAt = CURRENT_TIMESTAMP "
            + "WHERE g.status = 'PROCESSING' AND g.updatedAt < :threshold")
    int resetStuckProcessingGroups(@Param("threshold") LocalDateTime threshold);

    // === Real-time Status Computation Queries ===

    /**
     * Check if any group in the case has CLASSIFYING status. Used for real-time
     * CaseDocumentationStatus computation.
     */
    @Query("SELECT CASE WHEN COUNT(g) > 0 THEN true ELSE false END FROM DocumentGroup g "
            + "WHERE g.legalCase.id = :caseId AND g.status = 'CLASSIFYING'")
    boolean existsClassifyingByCaseId(@Param("caseId") String caseId);

    /**
     * Check if any group in the case has PROCESSING status. Used for real-time
     * CaseDocumentationStatus computation.
     */
    @Query("SELECT CASE WHEN COUNT(g) > 0 THEN true ELSE false END FROM DocumentGroup g "
            + "WHERE g.legalCase.id = :caseId AND g.status = 'PROCESSING'")
    boolean existsProcessingByCaseId(@Param("caseId") String caseId);

}
