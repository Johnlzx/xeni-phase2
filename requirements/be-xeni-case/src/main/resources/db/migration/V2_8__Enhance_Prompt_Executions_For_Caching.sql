-- Enhanced prompt executions table for caching and cost tracking
-- Combines changes from V2_8, V2_9, and V3_0 migrations
-- Made idempotent for safe re-execution

-- Fix estimated_cost column type for monetary precision
-- Drop constraint if exists (PostgreSQL 9.2+)
ALTER TABLE prompt_executions
    DROP CONSTRAINT IF EXISTS chk_cost_positive;

-- Change column type (will succeed even if already correct type)
ALTER TABLE prompt_executions
    ALTER COLUMN estimated_cost TYPE DECIMAL (10,6);

-- Update null values (safe to run multiple times)
UPDATE prompt_executions
SET estimated_cost = 0.0
WHERE estimated_cost IS NULL;

-- Add constraint (will fail if exists, but that's expected behavior)
-- Use DO block only for this specific case
DO $$
BEGIN IF NOT EXISTS (
        SELECT 1 FROM information_schema.table_constraints 
        WHERE table_name = 'prompt_executions' 
        AND constraint_name = 'chk_cost_positive'
    ) THEN
ALTER TABLE prompt_executions
    ADD CONSTRAINT chk_cost_positive CHECK (estimated_cost >= 0.0);
END IF;
END $$;

-- Add columns with IF NOT EXISTS (PostgreSQL 9.6+)
ALTER TABLE prompt_executions
    ADD COLUMN IF NOT EXISTS from_cache BOOLEAN DEFAULT FALSE;
ALTER TABLE prompt_executions
    ADD COLUMN IF NOT EXISTS original_execution_id VARCHAR (36);

-- Create indexes with IF NOT EXISTS (PostgreSQL 9.5+)
CREATE INDEX IF NOT EXISTS idx_prompt_executions_from_cache ON prompt_executions (from_cache);
CREATE INDEX IF NOT EXISTS idx_prompt_executions_original_execution_id ON prompt_executions (original_execution_id);

-- Update existing records (safe to run multiple times)
UPDATE prompt_executions
SET from_cache = FALSE
WHERE from_cache IS NULL;

-- Note: cost_saved and cache_hit_count fields are intentionally NOT added
-- as they violate immutability principles and can be calculated via queries
