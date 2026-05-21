-- Migration to add json_template column to profile_schemas table
-- This supports storing user-defined JSON templates for data structure

ALTER TABLE profile_schemas
    ADD COLUMN json_template JSONB;

-- Add comment explaining the new column
COMMENT ON COLUMN profile_schemas.json_template IS 'JSON template defining data structure with empty values, used for AI generation and form building';

-- Create an index on json_template for better query performance
CREATE INDEX idx_profile_schemas_json_template_gin ON profile_schemas USING GIN (json_template);

-- Set default empty template for existing records
UPDATE profile_schemas
SET json_template = '{}'
WHERE json_template IS NULL; 