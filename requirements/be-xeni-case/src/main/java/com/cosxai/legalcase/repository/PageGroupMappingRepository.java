package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.PageGroupMapping;
import com.cosxai.legalcase.domain.PageMoveStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository for PageGroupMapping entity.
 *
 * <p>
 * This repository provides methods for managing page-to-group relationships, replacing
 * the direct FK approach (DocumentPage.assignedGroup) with a mapping table that supports
 * 1:N relationships (a page can belong to multiple groups).
 *
 * <p>
 * Key concepts:
 * <ul>
 * <li>Primary mapping (isPrimary=true): The page's main classification group</li>
 * <li>Secondary mapping (isPrimary=false): Compound document references</li>
 * </ul>
 */
@Repository
public interface PageGroupMappingRepository extends JpaRepository<PageGroupMapping, String> {

    // ===== Mapping-Based Lookups (pageId = mapping ID) =====
    // NOTE: Do NOT use inherited findById/findAllById on this repository.
    // PageGroupMapping does not extend BaseMultiTenantEntity, so the
    // WorkspaceAwareRepositoryImpl.findById() will throw ClassCastException.
    // Always use these explicit JPQL queries instead.

    /**
     * Find mapping by ID with page eagerly loaded. Bypasses WorkspaceAware filter since
     * PageGroupMapping is not a multi-tenant entity.
     */
    @Query("SELECT m FROM PageGroupMapping m " + "JOIN FETCH m.page " + "JOIN FETCH m.group "
            + "WHERE m.id = :mappingId")
    Optional<PageGroupMapping> findMappingById(@Param("mappingId") String mappingId);

    /**
     * Find multiple mappings by IDs. Bypasses WorkspaceAware filter.
     */
    @Query("SELECT m FROM PageGroupMapping m " + "JOIN FETCH m.page " + "JOIN FETCH m.group "
            + "WHERE m.id IN :mappingIds")
    List<PageGroupMapping> findMappingsByIds(@Param("mappingIds") List<String> mappingIds);

    /**
     * Find mapping by ID with page and source document eagerly loaded. Used by getPage
     * endpoint when pageId is a mapping ID.
     */
    @Query("SELECT m FROM PageGroupMapping m " + "JOIN FETCH m.page p " + "JOIN FETCH p.sourceDocument "
            + "JOIN FETCH m.group " + "WHERE m.id = :mappingId")
    Optional<PageGroupMapping> findByIdWithPageAndSourceDocument(@Param("mappingId") String mappingId);

    /**
     * Count mappings by IDs within a case. Used by reorder validation when pageIds are
     * mapping IDs.
     */
    @Query("SELECT COUNT(m) FROM PageGroupMapping m " + "WHERE m.id IN :mappingIds "
            + "AND m.group.legalCase.id = :caseId")
    long countByIdInAndCaseId(@Param("mappingIds") List<String> mappingIds, @Param("caseId") String caseId);

    /**
     * Find mappings for a list of physical page IDs, ordered to prefer primary mappings
     * first for each page.
     */
    @Query("SELECT m FROM PageGroupMapping m " + "JOIN FETCH m.page p " + "LEFT JOIN FETCH m.sourceMapping "
            + "WHERE p.id IN :pageIds "
            + "ORDER BY p.id ASC, CASE WHEN m.isPrimary = true THEN 0 ELSE 1 END ASC, m.orderIndex ASC, m.createdAt ASC")
    List<PageGroupMapping> findMappingsByPageIdsPreferPrimary(@Param("pageIds") List<String> pageIds);

    // ===== Basic Lookups =====

    /**
     * Find all mappings for a group, ordered by orderIndex.
     */
    @Query("SELECT m FROM PageGroupMapping m WHERE m.group.id = :groupId ORDER BY m.orderIndex ASC")
    List<PageGroupMapping> findByGroupIdOrdered(@Param("groupId") String groupId);

    /**
     * Find all mappings for a group (unordered).
     */
    List<PageGroupMapping> findByGroup_Id(String groupId);

    /**
     * Find all pages for a group, ordered by orderIndex. Fetches the page entity eagerly.
     */
    @Query("SELECT m.page FROM PageGroupMapping m WHERE m.group.id = :groupId ORDER BY m.orderIndex ASC")
    List<DocumentPage> findPagesByGroupIdOrdered(@Param("groupId") String groupId);

    /**
     * Find all mappings for a page within a specific group. A page may have multiple
     * mappings in the same group (e.g., primary + secondary from append, or MOVED_OUT +
     * PENDING_IN during cross-group moves).
     */
    List<PageGroupMapping> findAllByPage_IdAndGroup_Id(String pageId, String groupId);

    /**
     * Find the primary mapping for a page.
     */
    @Query("SELECT m FROM PageGroupMapping m WHERE m.page.id = :pageId AND m.isPrimary = true")
    Optional<PageGroupMapping> findPrimaryMappingByPageId(@Param("pageId") String pageId);

    /**
     * Find all mappings for a page.
     */
    List<PageGroupMapping> findByPage_Id(String pageId);

    // ===== Count Queries =====

    /**
     * Count total pages in a group.
     */
    long countByGroup_Id(String groupId);

    /**
     * Count primary mappings in a group.
     */
    @Query("SELECT COUNT(m) FROM PageGroupMapping m WHERE m.group.id = :groupId AND m.isPrimary = true")
    long countPrimaryByGroupId(@Param("groupId") String groupId);

    /**
     * Find max order index for a group.
     */
    @Query("SELECT MAX(m.orderIndex) FROM PageGroupMapping m WHERE m.group.id = :groupId")
    Optional<Integer> findMaxOrderIndexByGroupId(@Param("groupId") String groupId);

    // ===== Visible Pages (respecting moveStatus) =====

    /**
     * Find visible mappings for a group with page eagerly fetched. Excludes MOVED_OUT
     * mappings (pages that have been moved to another group).
     */
    @Query("SELECT m FROM PageGroupMapping m " + "JOIN FETCH m.page "
            + "WHERE m.group.id = :groupId AND m.moveStatus != 'MOVED_OUT' " + "ORDER BY m.orderIndex ASC")
    List<PageGroupMapping> findVisibleMappingsByGroupIdOrdered(@Param("groupId") String groupId);

    /**
     * Count visible pages in a group. Excludes MOVED_OUT mappings.
     */
    @Query("SELECT COUNT(m) FROM PageGroupMapping m " + "WHERE m.group.id = :groupId AND m.moveStatus != 'MOVED_OUT'")
    long countVisibleByGroupId(@Param("groupId") String groupId);

    // ===== Move Status Queries (mapping-level) =====

    /**
     * Count mappings with specific move status.
     */
    @Query("SELECT COUNT(m) FROM PageGroupMapping m " + "WHERE m.group.id = :groupId AND m.moveStatus = :moveStatus")
    long countByGroupIdAndMoveStatus(@Param("groupId") String groupId, @Param("moveStatus") PageMoveStatus moveStatus);

    // ===== Batch Lookups =====

    /**
     * Find all mappings for multiple groups.
     */
    @Query("SELECT m FROM PageGroupMapping m " + "JOIN FETCH m.page " + "WHERE m.group.id IN :groupIds "
            + "ORDER BY m.group.id, m.orderIndex ASC")
    List<PageGroupMapping> findByGroupIdsOrdered(@Param("groupIds") List<String> groupIds);

    /**
     * Find all pages for multiple groups with source documents.
     */
    @Query("SELECT m FROM PageGroupMapping m " + "JOIN FETCH m.page p " + "JOIN FETCH p.sourceDocument "
            + "WHERE m.group.id IN :groupIds " + "ORDER BY m.group.id, m.orderIndex ASC")
    List<PageGroupMapping> findByGroupIdsWithSourceDocumentOrdered(@Param("groupIds") List<String> groupIds);

    /**
     * Find visible mappings for display across multiple groups. Excludes MOVED_OUT
     * mappings (pages that have been moved to another group). Fetches sourceMapping and
     * its group for PENDING_IN mappings to avoid LazyInitializationException.
     */
    @Query("SELECT m FROM PageGroupMapping m " + "JOIN FETCH m.page p " + "JOIN FETCH p.sourceDocument "
            + "JOIN FETCH m.group " + "LEFT JOIN FETCH m.sourceMapping sm " + "LEFT JOIN FETCH sm.group "
            + "WHERE m.group.id IN :groupIds AND m.moveStatus != 'MOVED_OUT' "
            + "ORDER BY m.group.id, m.orderIndex ASC")
    List<PageGroupMapping> findVisibleMappingsForDisplayByGroupIds(@Param("groupIds") List<String> groupIds);

    // ===== Order Index Management =====

    /**
     * Shift order indices up (increment) from a given index. Used when inserting a page
     * at a specific position.
     */
    @Modifying
    @Query("UPDATE PageGroupMapping m SET m.orderIndex = m.orderIndex + 1 "
            + "WHERE m.group.id = :groupId AND m.orderIndex >= :fromIndex")
    int shiftOrderIndicesUp(@Param("groupId") String groupId, @Param("fromIndex") int fromIndex);

    /**
     * Shift order indices down (decrement) in a range. Used during reorder operations.
     */
    @Modifying
    @Query("UPDATE PageGroupMapping m SET m.orderIndex = m.orderIndex - 1 " + "WHERE m.group.id = :groupId "
            + "AND m.orderIndex > :fromIndex AND m.orderIndex < :toIndex")
    int shiftOrderIndicesDownInRange(@Param("groupId") String groupId, @Param("fromIndex") int fromIndex,
            @Param("toIndex") int toIndex);

    /**
     * Shift order indices up (increment) in a range.
     */
    @Modifying
    @Query("UPDATE PageGroupMapping m SET m.orderIndex = m.orderIndex + 1 " + "WHERE m.group.id = :groupId "
            + "AND m.orderIndex >= :fromIndex AND m.orderIndex < :toIndex")
    int shiftOrderIndicesUpInRange(@Param("groupId") String groupId, @Param("fromIndex") int fromIndex,
            @Param("toIndex") int toIndex);

    /**
     * Update order index for a specific mapping.
     */
    @Modifying
    @Query("UPDATE PageGroupMapping m SET m.orderIndex = :orderIndex WHERE m.id = :mappingId")
    int updateOrderIndex(@Param("mappingId") String mappingId, @Param("orderIndex") int orderIndex);

    /**
     * Compact order indices to eliminate gaps after deleting pages. Uses native query
     * with ROW_NUMBER() for efficient reindexing.
     */
    @Modifying
    @Query(value = """
            WITH ordered AS (
                SELECT id, ROW_NUMBER() OVER (ORDER BY order_index) - 1 AS new_index
                FROM legalcase.page_group_mappings
                WHERE group_id = :groupId
            )
            UPDATE legalcase.page_group_mappings m
            SET order_index = ordered.new_index
            FROM ordered
            WHERE m.id = ordered.id
            """, nativeQuery = true)
    void compactOrderIndices(@Param("groupId") String groupId);

    // ===== Deletion =====

    /**
     * Delete all mappings for a group.
     */
    @Modifying
    void deleteByGroup_Id(String groupId);

    /**
     * Delete all mappings for a page.
     */
    @Modifying
    void deleteByPage_Id(String pageId);

    /**
     * Delete a specific mapping.
     */
    @Modifying
    @Query("DELETE FROM PageGroupMapping m WHERE m.page.id = :pageId AND m.group.id = :groupId")
    int deleteByPageIdAndGroupId(@Param("pageId") String pageId, @Param("groupId") String groupId);

    /**
     * Delete all secondary (non-primary) mappings for a page.
     */
    @Modifying
    @Query("DELETE FROM PageGroupMapping m WHERE m.page.id = :pageId AND m.isPrimary = false")
    int deleteSecondaryMappingsByPageId(@Param("pageId") String pageId);

    // ===== Compound Group Support =====

    /**
     * Find all secondary (compound) mappings for a group.
     */
    @Query("SELECT m FROM PageGroupMapping m WHERE m.group.id = :groupId AND m.isPrimary = false ORDER BY m.orderIndex ASC")
    List<PageGroupMapping> findSecondaryMappingsByGroupId(@Param("groupId") String groupId);

    /**
     * Check if a page has any secondary mappings.
     */
    @Query("SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END FROM PageGroupMapping m "
            + "WHERE m.page.id = :pageId AND m.isPrimary = false")
    boolean hasSecondaryMappings(@Param("pageId") String pageId);

    /**
     * Find groups that reference a page (either primary or secondary).
     */
    @Query("SELECT m.group.id FROM PageGroupMapping m WHERE m.page.id = :pageId")
    List<String> findGroupIdsByPageId(@Param("pageId") String pageId);

    // ===== Workspace Scoped Queries =====

    /**
     * Find all mappings for a workspace.
     */
    List<PageGroupMapping> findByWorkspaceId(String workspaceId);

    /**
     * Count mappings for a workspace.
     */
    long countByWorkspaceId(String workspaceId);

    // ===== Existence Checks =====

    /**
     * Check if a page belongs to a specific group.
     */
    boolean existsByPage_IdAndGroup_Id(String pageId, String groupId);

    /**
     * Check if a page has a primary mapping.
     */
    @Query("SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END FROM PageGroupMapping m "
            + "WHERE m.page.id = :pageId AND m.isPrimary = true")
    boolean hasPrimaryMapping(@Param("pageId") String pageId);

    // ===== Mapping-Level Move Status Queries =====

    /**
     * Find mappings by group and move status.
     */
    @Query("SELECT m FROM PageGroupMapping m WHERE m.group.id = :groupId AND m.moveStatus = :moveStatus ORDER BY m.orderIndex ASC")
    List<PageGroupMapping> findByGroupIdAndMoveStatus(@Param("groupId") String groupId,
            @Param("moveStatus") PageMoveStatus moveStatus);

    /**
     * Find pending mappings with source mapping loaded (for revert operations).
     */
    @Query("SELECT m FROM PageGroupMapping m " + "LEFT JOIN FETCH m.sourceMapping "
            + "WHERE m.group.id = :groupId AND m.moveStatus = 'PENDING_IN' " + "ORDER BY m.orderIndex ASC")
    List<PageGroupMapping> findPendingMappingsWithSourceByGroupId(@Param("groupId") String groupId);

    /**
     * Find confirmed (non-pending) mappings for a group.
     */
    @Query("SELECT m FROM PageGroupMapping m WHERE m.group.id = :groupId AND m.moveStatus = 'NONE' ORDER BY m.orderIndex ASC")
    List<PageGroupMapping> findConfirmedMappingsByGroupIdOrdered(@Param("groupId") String groupId);

    /**
     * Count pending mappings in a group.
     */
    @Query("SELECT COUNT(m) FROM PageGroupMapping m WHERE m.group.id = :groupId AND m.moveStatus = 'PENDING_IN'")
    long countPendingByGroupId(@Param("groupId") String groupId);

    /**
     * Count confirmed mappings in a group.
     */
    @Query("SELECT COUNT(m) FROM PageGroupMapping m WHERE m.group.id = :groupId AND m.moveStatus = 'NONE'")
    long countConfirmedByGroupId(@Param("groupId") String groupId);

    /**
     * Update move status for all mappings in a group.
     */
    @Modifying
    @Query("UPDATE PageGroupMapping m SET m.moveStatus = :newStatus "
            + "WHERE m.group.id = :groupId AND m.moveStatus = :oldStatus")
    int updateMoveStatusByGroupId(@Param("groupId") String groupId, @Param("oldStatus") PageMoveStatus oldStatus,
            @Param("newStatus") PageMoveStatus newStatus);

    /**
     * Update move status for specific pages in a group.
     */
    @Modifying
    @Query("UPDATE PageGroupMapping m SET m.moveStatus = :newStatus "
            + "WHERE m.group.id = :groupId AND m.page.id IN :pageIds")
    int updateMoveStatusByGroupIdAndPageIds(@Param("groupId") String groupId, @Param("pageIds") List<String> pageIds,
            @Param("newStatus") PageMoveStatus newStatus);

    /**
     * Update move status for specific pages in a group when current status matches.
     */
    @Modifying
    @Query("UPDATE PageGroupMapping m SET m.moveStatus = :newStatus "
            + "WHERE m.group.id = :groupId AND m.page.id IN :pageIds AND m.moveStatus = :oldStatus")
    int updateMoveStatusByGroupIdAndPageIdsWithOldStatus(@Param("groupId") String groupId,
            @Param("pageIds") List<String> pageIds, @Param("oldStatus") PageMoveStatus oldStatus,
            @Param("newStatus") PageMoveStatus newStatus);

    /**
     * Confirm all pending mappings in a group (set status to NONE, clear source
     * reference).
     */
    @Modifying
    @Query("UPDATE PageGroupMapping m SET m.moveStatus = 'NONE', m.sourceMapping = null, m.previousOrderIndex = null "
            + "WHERE m.group.id = :groupId AND m.moveStatus = 'PENDING_IN'")
    int confirmPendingMappingsInGroup(@Param("groupId") String groupId);

    /**
     * Delete pending mappings for a group (used when canceling all pending moves).
     */
    @Modifying
    @Query("DELETE FROM PageGroupMapping m WHERE m.group.id = :groupId AND m.moveStatus = 'PENDING_IN'")
    int deletePendingMappingsByGroupId(@Param("groupId") String groupId);

    /**
     * Find mappings that reference a specific source mapping (for cascade cleanup).
     */
    @Query("SELECT m FROM PageGroupMapping m WHERE m.sourceMapping.id = :sourceMappingId")
    List<PageGroupMapping> findBySourceMappingId(@Param("sourceMappingId") String sourceMappingId);

    /**
     * Find all mappings that have this group as source (via sourceMapping). Used to
     * detect if any pending moves originated from this group.
     */
    @Query("SELECT m FROM PageGroupMapping m " + "JOIN m.sourceMapping sm "
            + "WHERE sm.group.id = :sourceGroupId AND m.moveStatus = 'PENDING_IN'")
    List<PageGroupMapping> findPendingMappingsFromSourceGroup(@Param("sourceGroupId") String sourceGroupId);

    /**
     * Count pending mappings that originated from a source group.
     */
    @Query("SELECT COUNT(m) FROM PageGroupMapping m " + "JOIN m.sourceMapping sm "
            + "WHERE sm.group.id = :sourceGroupId AND m.moveStatus = 'PENDING_IN'")
    long countPendingMappingsFromSourceGroup(@Param("sourceGroupId") String sourceGroupId);

    /**
     * Confirm (auto-finalize) all PENDING_IN mappings that originated from a source
     * group. Used when the source group is being deleted - makes pending moves
     * non-revertable. Sets moveStatus to NONE and clears sourceMapping reference.
     * @param sourceGroupId The source group being deleted
     * @return Number of mappings confirmed
     */
    @Modifying
    @Query("UPDATE PageGroupMapping m SET m.moveStatus = 'NONE', m.sourceMapping = null, m.previousOrderIndex = null "
            + "WHERE m.sourceMapping.id IN (SELECT sm.id FROM PageGroupMapping sm WHERE sm.group.id = :sourceGroupId) "
            + "AND m.moveStatus = 'PENDING_IN'")
    int confirmPendingMappingsFromSourceGroup(@Param("sourceGroupId") String sourceGroupId);

    /**
     * Reset mappings stuck in CLASSIFYING status to NONE.
     */
    @Modifying
    @Query("UPDATE PageGroupMapping m SET m.moveStatus = 'NONE' "
            + "WHERE m.moveStatus = 'CLASSIFYING' AND m.updatedAt < :threshold")
    int resetStuckClassifyingMappings(@Param("threshold") LocalDateTime threshold);

    /**
     * Find mapping by page ID and pending status (for round-trip detection).
     */
    @Query("SELECT m FROM PageGroupMapping m WHERE m.page.id = :pageId AND m.moveStatus = 'PENDING_IN'")
    Optional<PageGroupMapping> findPendingMappingByPageId(@Param("pageId") String pageId);

    /**
     * Find all pending mappings for a page, ordered by latest first.
     *
     * This is safer than single-result lookup when historical/legacy data may contain
     * multiple pending rows for the same page.
     */
    @Query("SELECT m FROM PageGroupMapping m " + "WHERE m.page.id = :pageId AND m.moveStatus = 'PENDING_IN' "
            + "ORDER BY m.createdAt DESC")
    List<PageGroupMapping> findPendingMappingsByPageId(@Param("pageId") String pageId);

    /**
     * Find confirmed mapping for a page in a specific group.
     */
    @Query("SELECT m FROM PageGroupMapping m WHERE m.page.id = :pageId AND m.group.id = :groupId AND m.moveStatus = 'NONE'")
    Optional<PageGroupMapping> findConfirmedMappingByPageIdAndGroupId(@Param("pageId") String pageId,
            @Param("groupId") String groupId);

}
