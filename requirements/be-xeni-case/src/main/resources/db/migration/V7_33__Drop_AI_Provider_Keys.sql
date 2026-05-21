-- Drop AI Provider Keys Table
-- This table is no longer needed as API key management has moved to environment configuration

-- Drop index first
DROP INDEX IF EXISTS idx_ai_provider_keys_provider_enabled;

-- Drop the table
DROP TABLE IF EXISTS ai_provider_keys;

-- V7_27: Add request_id column for LiteLLM/Langfuse observability integration
-- This replaces the need to store full rendered_prompt and raw_response in the database.
-- Use request_id (response ID like "chatcmpl-xxx") to look up full request/response details in Langfuse.

-- Add request_id column to prompt_executions table
ALTER TABLE legalcase.prompt_executions
    ADD COLUMN IF NOT EXISTS request_id VARCHAR(64);

-- Add index for request_id lookups
CREATE INDEX IF NOT EXISTS idx_prompt_executions_request_id
    ON legalcase.prompt_executions(request_id);
