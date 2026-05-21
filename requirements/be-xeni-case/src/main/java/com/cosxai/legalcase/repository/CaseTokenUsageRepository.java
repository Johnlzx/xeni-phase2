package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.dto.CaseTokenUsageRow;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class CaseTokenUsageRepository {

    private final JdbcTemplate jdbcTemplate;

    @Transactional
    public void upsertIncrement(LocalDate usageDate, String caseId, String provider, String model, long promptTokens,
            long completionTokens, long callCount) {

        // Try UPDATE first (99% case - avoids index insertion deadlock)
        int updated = jdbcTemplate.update("""
                UPDATE case_token_usage SET
                  prompt_tokens = prompt_tokens + ?,
                  completion_tokens = completion_tokens + ?,
                  call_count = call_count + ?,
                  last_updated_at = NOW()
                WHERE usage_date = ? AND case_id = ? AND provider = ? AND model = ?
                """, promptTokens, completionTokens, callCount, Date.valueOf(usageDate), caseId, provider, model);

        // If row doesn't exist, INSERT (rare case - only first time for this key)
        if (updated == 0) {
            try {
                jdbcTemplate.update(
                        """
                                INSERT INTO case_token_usage
                                  (usage_date, case_id, provider, model, prompt_tokens, completion_tokens, call_count, last_updated_at)
                                VALUES
                                  (?, ?, ?, ?, ?, ?, ?, NOW())
                                """,
                        Date.valueOf(usageDate), caseId, provider, model, promptTokens, completionTokens, callCount);
            }
            catch (org.springframework.dao.DuplicateKeyException e) {
                // Concurrent INSERT - row now exists, retry UPDATE
                jdbcTemplate.update("""
                        UPDATE case_token_usage SET
                          prompt_tokens = prompt_tokens + ?,
                          completion_tokens = completion_tokens + ?,
                          call_count = call_count + ?,
                          last_updated_at = NOW()
                        WHERE usage_date = ? AND case_id = ? AND provider = ? AND model = ?
                        """, promptTokens, completionTokens, callCount, Date.valueOf(usageDate), caseId, provider,
                        model);
            }
        }
    }

    /**
     * Get usage for a specific case (all dates, all models)
     */
    public List<CaseTokenUsageRow> findByCase(String caseId) {
        return jdbcTemplate.query("""
                SELECT usage_date, case_id, provider, model,
                       prompt_tokens, completion_tokens, call_count,
                       cached_prompt_tokens, cached_completion_tokens, cache_hit_count
                FROM case_token_usage
                WHERE case_id = ?
                ORDER BY usage_date DESC, prompt_tokens + completion_tokens DESC
                """, this::mapRow, caseId);
    }

    /**
     * Get aggregated usage per case (sum across all dates/models)
     */
    public List<CaseTokenUsageRow> findAggregatedByCase(LocalDate startDate) {
        return jdbcTemplate.query("""
                SELECT NULL as usage_date, case_id, 'ALL' as provider, 'ALL' as model,
                       SUM(prompt_tokens) as prompt_tokens, SUM(completion_tokens) as completion_tokens,
                       SUM(call_count) as call_count,
                       SUM(cached_prompt_tokens) as cached_prompt_tokens,
                       SUM(cached_completion_tokens) as cached_completion_tokens,
                       SUM(cache_hit_count) as cache_hit_count
                FROM case_token_usage
                WHERE usage_date >= ?
                GROUP BY case_id
                ORDER BY SUM(prompt_tokens + completion_tokens) DESC
                """, this::mapRow, Date.valueOf(startDate));
    }

    /**
     * Get daily usage (aggregated across all cases) - replaces old ai_daily_token_usage
     * query
     */
    public List<CaseTokenUsageRow> findDailyUsage(LocalDate startDate) {
        return jdbcTemplate.query("""
                SELECT usage_date, 'ALL' as case_id, provider, model,
                       SUM(prompt_tokens) as prompt_tokens, SUM(completion_tokens) as completion_tokens,
                       SUM(call_count) as call_count,
                       SUM(cached_prompt_tokens) as cached_prompt_tokens,
                       SUM(cached_completion_tokens) as cached_completion_tokens,
                       SUM(cache_hit_count) as cache_hit_count
                FROM case_token_usage
                WHERE usage_date >= ?
                GROUP BY usage_date, provider, model
                ORDER BY usage_date DESC, SUM(prompt_tokens + completion_tokens) DESC
                """, this::mapRow, Date.valueOf(startDate));
    }

    private CaseTokenUsageRow mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        Date usageDate = rs.getDate("usage_date");
        return CaseTokenUsageRow.builder()
            .date(usageDate != null ? usageDate.toLocalDate() : null)
            .caseId(rs.getString("case_id"))
            .provider(rs.getString("provider"))
            .model(rs.getString("model"))
            .promptTokens(rs.getLong("prompt_tokens"))
            .completionTokens(rs.getLong("completion_tokens"))
            .callCount(rs.getLong("call_count"))
            .cachedPromptTokens(rs.getLong("cached_prompt_tokens"))
            .cachedCompletionTokens(rs.getLong("cached_completion_tokens"))
            .cacheHitCount(rs.getLong("cache_hit_count"))
            .build();
    }

}
