-- Add reference_id column to prompt_executions table for tracking external business reference

ALTER TABLE prompt_executions ADD COLUMN reference_id VARCHAR(255);

CREATE INDEX idx_prompt_executions_reference_id ON prompt_executions(reference_id);
