-- Add split prompt support to prompt_templates table
-- This enables separation of system prompts (role/rules) from user prompts (task/inputs)
-- for better LLM performance and maintainability

-- Add new columns for split prompt structure
ALTER TABLE prompt_templates
    ADD COLUMN system_prompt TEXT,
    ADD COLUMN user_prompt TEXT,
    ADD COLUMN prompt_structure VARCHAR(20) DEFAULT 'UNIFIED';

-- Add index for prompt_structure for efficient querying
CREATE INDEX idx_prompt_templates_structure ON prompt_templates(prompt_structure);

-- Add comments for documentation
COMMENT ON COLUMN prompt_templates.system_prompt IS 'System prompt defining role, capabilities and universal rules (higher priority in LLM processing)';
COMMENT ON COLUMN prompt_templates.user_prompt IS 'User prompt defining specific task with parameter placeholders {{param_name}}';
COMMENT ON COLUMN prompt_templates.prompt_structure IS 'Prompt structure type: UNIFIED (legacy single content) or SPLIT (separate system/user)';

-- Update existing templates to explicitly use UNIFIED structure
UPDATE prompt_templates
SET prompt_structure = 'UNIFIED'
WHERE prompt_structure IS NULL;

-- Make content nullable for new SPLIT templates
ALTER TABLE prompt_templates
    ALTER COLUMN content DROP NOT NULL;

-- Add constraint: either content OR (system_prompt + user_prompt) must be present
ALTER TABLE prompt_templates
    ADD CONSTRAINT chk_prompt_content CHECK (
        (prompt_structure = 'UNIFIED' AND content IS NOT NULL) OR
        (prompt_structure = 'SPLIT' AND system_prompt IS NOT NULL AND user_prompt IS NOT NULL)
    );

COMMENT ON CONSTRAINT chk_prompt_content ON prompt_templates IS 'Ensure proper content based on prompt structure: UNIFIED requires content, SPLIT requires both system_prompt and user_prompt';
