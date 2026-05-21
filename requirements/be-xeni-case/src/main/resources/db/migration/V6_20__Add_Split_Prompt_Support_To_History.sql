-- Add split prompt support to prompt_templates_history table
-- This aligns the history table structure with the main prompt_templates table
-- to properly support SPLIT prompt structure archival and rollback

-- Add new columns for split prompt structure
ALTER TABLE prompt_templates_history
    ADD COLUMN system_prompt TEXT,
    ADD COLUMN user_prompt TEXT,
    ADD COLUMN prompt_structure VARCHAR(20) DEFAULT 'UNIFIED';

-- Make content nullable since SPLIT templates don't use the content field
ALTER TABLE prompt_templates_history
    ALTER COLUMN content DROP NOT NULL;

-- Add index for prompt_structure for efficient querying
CREATE INDEX idx_prompt_templates_history_structure ON prompt_templates_history(prompt_structure);

-- Add comments for documentation
COMMENT ON COLUMN prompt_templates_history.system_prompt IS 'Archived system prompt defining role, capabilities and universal rules';
COMMENT ON COLUMN prompt_templates_history.user_prompt IS 'Archived user prompt defining specific task with parameter placeholders';
COMMENT ON COLUMN prompt_templates_history.prompt_structure IS 'Archived prompt structure type: UNIFIED (legacy single content) or SPLIT (separate system/user)';

-- Update existing history records to explicitly use UNIFIED structure
UPDATE prompt_templates_history
SET prompt_structure = 'UNIFIED'
WHERE prompt_structure IS NULL;

-- Add constraint: either content OR (system_prompt + user_prompt) must be present
ALTER TABLE prompt_templates_history
    ADD CONSTRAINT chk_history_prompt_content CHECK (
        (prompt_structure = 'UNIFIED' AND content IS NOT NULL) OR
        (prompt_structure = 'SPLIT' AND system_prompt IS NOT NULL AND user_prompt IS NOT NULL) OR
        (content IS NOT NULL)  -- Fallback for legacy data
    );

COMMENT ON CONSTRAINT chk_history_prompt_content ON prompt_templates_history IS 'Ensure proper content based on archived prompt structure';
