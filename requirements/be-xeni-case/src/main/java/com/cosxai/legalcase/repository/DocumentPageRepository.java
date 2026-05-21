package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.PageMoveStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentPageRepository extends JpaRepository<DocumentPage, String> {

    /**
     * Find all pages for a source document, ordered by page index
     */
    @Query("SELECT p FROM DocumentPage p WHERE p.sourceDocument.id = :documentId ORDER BY p.pageIndex ASC")
    List<DocumentPage> findBySourceDocumentId(@Param("documentId") String documentId);

    /**
     * Find all pages for a source document with source document loaded, ordered by page
     * index
     */
    @Query("SELECT p FROM DocumentPage p JOIN FETCH p.sourceDocument WHERE p.sourceDocument.id = :documentId ORDER BY p.pageIndex ASC")
    List<DocumentPage> findBySourceDocumentIdWithSourceDocument(@Param("documentId") String documentId);

    /**
     * Find page by source document and page index
     */
    @Query("SELECT p FROM DocumentPage p WHERE p.sourceDocument.id = :documentId AND p.pageIndex = :pageIndex")
    Optional<DocumentPage> findBySourceDocumentIdAndPageIndex(@Param("documentId") String documentId,
            @Param("pageIndex") Integer pageIndex);

    /**
     * Delete all pages for a source document. Uses native query because JPQL DELETE with
     * relationship navigation generates invalid SQL.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE document_pages SET deleted = true WHERE source_document_id = :documentId AND deleted = false",
            nativeQuery = true)
    int deleteBySourceDocumentId(@Param("documentId") String documentId);

    /**
     * Update move status for a page.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DocumentPage p SET p.moveStatus = :moveStatus, p.updatedAt = CURRENT_TIMESTAMP WHERE p.id = :pageId")
    int updateMoveStatus(@Param("pageId") String pageId, @Param("moveStatus") PageMoveStatus moveStatus);

    /**
     * Batch update move status for multiple pages.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DocumentPage p SET p.moveStatus = :moveStatus, p.updatedAt = CURRENT_TIMESTAMP WHERE p.id IN :pageIds")
    int updateMoveStatus(@Param("pageIds") List<String> pageIds, @Param("moveStatus") PageMoveStatus moveStatus);

    // === Intra-group Reorder Methods (Insert-point semantics) ===

    /**
     * Shift pages up (decrease index) for moving down scenario. When a page moves from
     * oldIdx to targetIdx (where oldIdx < targetIdx), pages in range (oldIdx, targetIdx)
     * need to shift up by 1. Note: MOVED_OUT placeholders are included because they still
     * occupy index positions.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DocumentPage p SET p.groupOrderIndex = p.groupOrderIndex - 1 "
            + "WHERE p.assignedGroup.id = :groupId "
            + "AND p.groupOrderIndex > :fromIndex AND p.groupOrderIndex < :toIndex")
    int shiftOrderIndicesUp(@Param("groupId") String groupId, @Param("fromIndex") int fromIndex,
            @Param("toIndex") int toIndex);

    /**
     * Shift pages down (increase index) for moving up scenario. When a page moves from
     * oldIdx to targetIdx (where oldIdx > targetIdx), pages in range [targetIdx, oldIdx)
     * need to shift down by 1. Note: MOVED_OUT placeholders are included because they
     * still occupy index positions.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DocumentPage p SET p.groupOrderIndex = p.groupOrderIndex + 1 "
            + "WHERE p.assignedGroup.id = :groupId "
            + "AND p.groupOrderIndex >= :fromIndex AND p.groupOrderIndex < :toIndex")
    int shiftOrderIndicesDown(@Param("groupId") String groupId, @Param("fromIndex") int fromIndex,
            @Param("toIndex") int toIndex);

    // === Storage Deletion Cleanup Methods ===

    /**
     * Find pages by storage ID or thumbnail storage ID. Used for storage deletion event
     * cleanup.
     * @param storageId Storage ID to match
     * @return List of pages with matching storage ID or thumbnail storage ID
     */
    @Query("SELECT p FROM DocumentPage p WHERE p.storageId = :storageId OR p.thumbnailStorageId = :storageId")
    List<DocumentPage> findByStorageIdOrThumbnailStorageId(@Param("storageId") String storageId);

    /**
     * Delete pages by storage ID. Uses native query with soft delete for consistency.
     * @param storageId Storage ID
     * @return Number of pages deleted
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE document_pages SET deleted = true WHERE storage_id = :storageId AND deleted = false",
            nativeQuery = true)
    int deleteByStorageId(@Param("storageId") String storageId);

    /**
     * Delete pages by thumbnail storage ID. Uses native query with soft delete for
     * consistency.
     * @param thumbnailStorageId Thumbnail storage ID
     * @return Number of pages deleted
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE document_pages SET deleted = true WHERE thumbnail_storage_id = :thumbnailStorageId AND deleted = false",
            nativeQuery = true)
    int deleteByThumbnailStorageId(@Param("thumbnailStorageId") String thumbnailStorageId);

    // === Pre-classification Status Methods ===

    // === Timeout Cleanup Methods (lock-free batch updates) ===

    /**
     * Reset stuck CLASSIFYING pages to NONE. Only affects pages that have been in
     * CLASSIFYING status longer than threshold. Lock-free: uses updatedAt condition to
     * avoid interfering with active processes.
     * @param threshold Only reset pages with updatedAt before this time
     * @return Number of pages reset
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DocumentPage p SET p.moveStatus = 'NONE', p.updatedAt = CURRENT_TIMESTAMP "
            + "WHERE p.moveStatus = 'CLASSIFYING' AND p.updatedAt < :threshold")
    int resetStuckClassifyingPages(@Param("threshold") LocalDateTime threshold);

}
