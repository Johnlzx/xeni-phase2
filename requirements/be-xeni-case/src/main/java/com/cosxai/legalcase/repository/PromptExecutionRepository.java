package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.domain.prompt.PromptTemplate;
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
 * Repository interface for PromptExecution entity operations Supports analytics and audit
 * trail for prompt executions
 */
@Repository
public interface PromptExecutionRepository extends JpaRepository<PromptExecution, String> {

    /**
     * Find executions by status
     */
    Page<PromptExecution> findByStatus(PromptExecution.ExecutionStatus status, Pageable pageable);

    /**
     * Find executions within date range
     */
    @Query("SELECT pe FROM PromptExecution pe WHERE " + "pe.startedAt >= :startDate AND pe.startedAt <= :endDate "
            + "ORDER BY pe.startedAt DESC")
    List<PromptExecution> findByDateRange(@Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /**
     * Find recent executions for a specific template
     */
    @Query("SELECT pe FROM PromptExecution pe WHERE " + "pe.templateName = :templateName "
            + "ORDER BY pe.startedAt DESC")
    List<PromptExecution> findRecentExecutions(@Param("templateName") String templateName, Pageable pageable);

    /**
     * Find failed executions for debugging
     */
    @Query("SELECT pe FROM PromptExecution pe WHERE " + "pe.status = 'FAILED' " + "ORDER BY pe.startedAt DESC")
    List<PromptExecution> findFailedExecutions(Pageable pageable);

    /**
     * Get execution statistics by template
     */
    @Query("SELECT pe.templateName, " + "COUNT(pe) as totalExecutions, " + "AVG(pe.durationMs) as avgDuration, "
            + "AVG((pe.tokenUsage.promptTokens + pe.tokenUsage.completionTokens)) as avgTokens, "
            + "SUM(CASE WHEN pe.status = 'COMPLETED' THEN 1 ELSE 0 END) as successCount " + "FROM PromptExecution pe "
            + "WHERE pe.startedAt >= :startDate " + "GROUP BY pe.templateName " + "ORDER BY totalExecutions DESC")
    List<Object[]> getExecutionStatistics(@Param("startDate") LocalDateTime startDate);

    /**
     * Count executions by status in date range
     */
    @Query("SELECT pe.status, COUNT(pe) FROM PromptExecution pe WHERE "
            + "pe.startedAt >= :startDate AND pe.startedAt <= :endDate " + "GROUP BY pe.status")
    List<Object[]> countExecutionsByStatus(@Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /**
     * Get average execution metrics for a template
     */
    @Query("SELECT AVG(pe.durationMs), AVG((pe.tokenUsage.promptTokens + pe.tokenUsage.completionTokens)) "
            + "FROM PromptExecution pe WHERE pe.templateName = :templateName AND pe.status = 'COMPLETED'")
    Optional<Object[]> getAverageMetrics(@Param("templateName") String templateName);

    /**
     * Get total token usage by template in date range
     */
    @Query("SELECT pe.templateName, SUM((pe.tokenUsage.promptTokens + pe.tokenUsage.completionTokens)) "
            + "FROM PromptExecution pe WHERE " + "pe.startedAt >= :startDate AND pe.startedAt <= :endDate "
            + "GROUP BY pe.templateName "
            + "ORDER BY SUM((pe.tokenUsage.promptTokens + pe.tokenUsage.completionTokens)) DESC")
    List<Object[]> getTokenUsageByTemplate(@Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /**
     * Find executions by source
     */
    List<PromptExecution> findByExecutionSourceOrderByStartedAtDesc(PromptExecution.ExecutionSource source);

    /**
     * Delete old executions in batches (cleanup). Deletes up to batchSize records per
     * call to avoid large transactions. Uses subquery for PostgreSQL compatibility (no
     * LIMIT in DELETE).
     * @param cutoffDate delete records created before this date
     * @param batchSize maximum records to delete per batch
     * @return number of deleted records in this batch
     */
    @Modifying
    @Query(value = "DELETE FROM prompt_executions WHERE id IN "
            + "(SELECT id FROM prompt_executions WHERE started_at < :cutoffDate LIMIT :batchSize)", nativeQuery = true)
    int deleteOldExecutionsBatch(@Param("cutoffDate") LocalDateTime cutoffDate, @Param("batchSize") int batchSize);

    /**
     * Calculate total token usage for dashboard metrics
     */
    @Query("SELECT SUM((pe.tokenUsage.promptTokens + pe.tokenUsage.completionTokens)) as totalTokens "
            + "FROM PromptExecution pe WHERE pe.startedAt >= :startDate AND pe.startedAt <= :endDate")
    Optional<Long> getTotalTokens(@Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

}
