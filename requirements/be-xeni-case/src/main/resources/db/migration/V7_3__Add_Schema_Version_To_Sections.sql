-- Add schema_version column to profile_schema_sections for version-based updates
-- This allows tracking changes and avoiding unnecessary re-initialization

ALTER TABLE legalcase.profile_schema_sections 
ADD COLUMN schema_version VARCHAR(20);

-- Set default version for existing sections based on parent schema version
UPDATE legalcase.profile_schema_sections pss
SET schema_version = ps.schema_version
FROM legalcase.profile_schemas ps
WHERE pss.schema_id = ps.id
AND pss.schema_version IS NULL;

-- Add comment
COMMENT ON COLUMN legalcase.profile_schema_sections.schema_version IS 
'Section schema version (e.g., "1.0.0"). Derived from the parent ProfileSchema version. Used to track changes and avoid unnecessary re-initialization.';

-- Create index for version-based queries
CREATE INDEX idx_profile_schema_sections_version 
ON legalcase.profile_schema_sections(schema_id, schema_version);
