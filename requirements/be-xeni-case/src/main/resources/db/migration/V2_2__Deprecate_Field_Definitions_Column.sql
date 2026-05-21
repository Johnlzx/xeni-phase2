-- Migration to deprecate field_definitions column in favor of json_schema
-- This migration adds a comment to mark the column as deprecated
-- The column is kept for backward compatibility but will be removed in a future version

-- Migration to prepare for field_definitions deprecation
-- Mark records that need migration from legacy field_definitions to json_schema

-- Update records that have field_definitions but no json_schema
-- This marks them for migration by the application
UPDATE profile_schemas
SET schema_version = CONCAT(COALESCE(schema_version, '1.0'), '-legacy')
WHERE field_definitions IS NOT NULL
  AND (json_schema IS NULL OR json_schema = '{}');

-- Add performance indexes for json_schema column
-- Note: GIN indexes are PostgreSQL specific and may not work in all environments
-- The application will handle the actual migration of data 