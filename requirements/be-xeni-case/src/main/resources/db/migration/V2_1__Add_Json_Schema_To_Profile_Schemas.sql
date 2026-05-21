-- Migration to add json_schema column to profile_schemas table
-- This supports standard JSON Schema format with $ref, definitions, etc.

ALTER TABLE profile_schemas
    ADD COLUMN json_schema JSONB;

-- Add comment explaining the new column
COMMENT ON COLUMN profile_schemas.json_schema IS 'Standard JSON Schema definition supporting $schema, $ref, definitions, validation rules, etc.';

-- Create an index on json_schema for better query performance
CREATE INDEX idx_profile_schemas_json_schema_gin ON profile_schemas USING GIN (json_schema);

-- Update schema version for existing schemas to maintain compatibility
UPDATE profile_schemas
SET schema_version = '2.0'
WHERE schema_version IS NULL
   OR schema_version = ''; 