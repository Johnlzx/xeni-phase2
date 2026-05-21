-- Case-level daily token usage tracking
-- Replaces ai_daily_token_usage with case granularity
-- Can aggregate by: case, date, provider, model or any combination
-- Includes cache hit statistics for token savings analysis

CREATE TABLE IF NOT EXISTS case_token_usage (
    usage_date DATE NOT NULL,
    case_id VARCHAR(36) NOT NULL,
    provider VARCHAR(50) NOT NULL,
    model VARCHAR(100) NOT NULL,
    -- Actual API calls
    prompt_tokens BIGINT NOT NULL DEFAULT 0,
    completion_tokens BIGINT NOT NULL DEFAULT 0,
    call_count BIGINT NOT NULL DEFAULT 0,
    -- Cache hits (tokens saved)
    cached_prompt_tokens BIGINT NOT NULL DEFAULT 0,
    cached_completion_tokens BIGINT NOT NULL DEFAULT 0,
    cache_hit_count BIGINT NOT NULL DEFAULT 0,
    last_updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (usage_date, case_id, provider, model)
);

CREATE INDEX IF NOT EXISTS idx_case_token_usage_case_id ON case_token_usage (case_id);
CREATE INDEX IF NOT EXISTS idx_case_token_usage_date ON case_token_usage (usage_date DESC);

