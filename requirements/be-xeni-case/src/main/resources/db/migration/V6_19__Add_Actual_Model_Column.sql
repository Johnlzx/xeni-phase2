-- Add actual_model and actual_provider columns to track resolved model from AUTO_SELECT
-- This helps with accurate cost tracking and analytics

ALTER TABLE prompt_executions
ADD COLUMN actual_model VARCHAR(100),
ADD COLUMN actual_provider VARCHAR(50);

-- Add indexes for analytics queries
CREATE INDEX idx_prompt_executions_actual_model ON prompt_executions(actual_model);
CREATE INDEX idx_prompt_executions_actual_provider ON prompt_executions(actual_provider);

-- Add comments
COMMENT ON COLUMN prompt_executions.actual_model IS 'Actual model enum name (resolved from AUTO_SELECT). Example: AZURE_GPT5, GEMINI_FLASH, OPENAI_GPT41';
COMMENT ON COLUMN prompt_executions.actual_provider IS 'Actual provider used (resolved from AUTO_SELECT). Example: AZURE_OPENAI, OPENROUTER, OPENAI';
