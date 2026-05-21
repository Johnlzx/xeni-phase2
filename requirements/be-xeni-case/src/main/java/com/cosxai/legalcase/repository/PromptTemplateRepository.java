package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.prompt.PromptTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository interface for PromptTemplate entity operations Supports advanced querying
 * for prompt-oriented programming needs
 */
@Repository
public interface PromptTemplateRepository extends JpaRepository<PromptTemplate, String> {

    /**
     * Find template by unique name
     */
    Optional<PromptTemplate> findByName(String name);

    /**
     * Find active templates by category
     */
    List<PromptTemplate> findByCategoryAndStatus(PromptTemplate.PromptCategory category,
            PromptTemplate.PromptStatus status);

    /**
     * Find templates by status with pagination
     */
    Page<PromptTemplate> findByStatus(PromptTemplate.PromptStatus status, Pageable pageable);

    /**
     * Find templates by category with pagination
     */
    Page<PromptTemplate> findByCategory(PromptTemplate.PromptCategory category, Pageable pageable);

    /**
     * Search templates by name or title containing keywords
     */
    @Query("SELECT pt FROM PromptTemplate pt WHERE " + "LOWER(pt.name) LIKE LOWER(CONCAT('%', :keyword, '%')) OR "
            + "LOWER(pt.title) LIKE LOWER(CONCAT('%', :keyword, '%')) OR "
            + "LOWER(pt.description) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    Page<PromptTemplate> searchByKeyword(@Param("keyword") String keyword, Pageable pageable);

    /**
     * Find the latest version of a template by parent template ID or name
     */
    @Query("SELECT pt FROM PromptTemplate pt WHERE " + "(pt.parentTemplateId = :templateId OR pt.name = :name) "
            + "ORDER BY pt.version DESC")
    List<PromptTemplate> findVersionHistory(@Param("templateId") String templateId, @Param("name") String name);

    /**
     * Find the latest active version of a template
     */
    @Query("SELECT pt FROM PromptTemplate pt WHERE " + "pt.name = :name " + "ORDER BY pt.version DESC")
    Optional<PromptTemplate> findLatestActiveVersion(@Param("name") String name);

    /**
     * Find most frequently used templates
     */
    @Query("SELECT pt FROM PromptTemplate pt WHERE pt.status = 'ACTIVE' " + "ORDER BY pt.metrics.executionCount DESC")
    List<PromptTemplate> findMostUsedTemplates(Pageable pageable);

    /**
     * Find templates with highest success rate
     */
    @Query("SELECT pt FROM PromptTemplate pt WHERE pt.status = 'ACTIVE' " + "AND pt.metrics.executionCount > 10 "
            + "ORDER BY pt.metrics.successRate DESC")
    List<PromptTemplate> findHighestSuccessRateTemplates(Pageable pageable);

    /**
     * Count templates by status
     */
    long countByStatus(PromptTemplate.PromptStatus status);

    /**
     * Count templates by category
     */
    long countByCategory(PromptTemplate.PromptCategory category);

    /**
     * Find templates that need performance review (high usage, low success rate)
     */
    @Query("SELECT pt FROM PromptTemplate pt WHERE " + "pt.metrics.executionCount > :minExecutions AND "
            + "pt.metrics.successRate < :maxSuccessRate")
    List<PromptTemplate> findTemplatesNeedingReview(@Param("minExecutions") Long minExecutions,
            @Param("maxSuccessRate") Double maxSuccessRate);

    /**
     * Find duplicate template names (for validation)
     */
    @Query("SELECT pt.name FROM PromptTemplate pt GROUP BY pt.name HAVING COUNT(pt) > 1")
    List<String> findDuplicateNames();

    /**
     * Check if template name exists (excluding specific ID)
     */
    boolean existsByNameAndIdNot(String name, String id);

    /**
     * Find templates created by a specific user
     */
    List<PromptTemplate> findByCreatedByOrderByCreatedAtDesc(String createdBy);

    /**
     * Find recently updated templates
     */
    @Query("SELECT pt FROM PromptTemplate pt ORDER BY pt.updatedAt DESC")
    List<PromptTemplate> findRecentlyUpdated(Pageable pageable);

}