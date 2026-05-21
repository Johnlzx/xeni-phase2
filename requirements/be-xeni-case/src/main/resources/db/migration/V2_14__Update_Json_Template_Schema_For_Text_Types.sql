-- Drop existing GIN index on json_template (JSONB specific)
DROP INDEX IF EXISTS idx_profile_schemas_json_template_gin;

-- Change json_template column from JSONB to TEXT
ALTER TABLE profile_schemas
    ALTER COLUMN json_template TYPE TEXT;