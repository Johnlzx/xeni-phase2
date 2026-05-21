-- =====================================================
-- Drop Profile Schema Sections Table
-- Version: 7.5
-- Purpose: Remove profile_schema_sections table as schema
--          composition now uses file-based resolution only.
--          Schema files contain x-llmHint for document matching.
-- =====================================================

-- Drop trigger first
DROP TRIGGER IF EXISTS update_profile_schema_sections_updated_at ON legalcase.profile_schema_sections;

-- Drop function
DROP FUNCTION IF EXISTS legalcase.update_profile_schema_sections_updated_at();

-- Drop the table (CASCADE will remove all indexes and constraints)
DROP TABLE IF EXISTS legalcase.profile_schema_sections CASCADE;

-- Add comment to profile_schemas table documenting the new architecture
COMMENT ON TABLE legalcase.profile_schemas IS 'Profile schemas for UK immigration applications. Schema definitions are loaded from classpath:schemas/ directory at runtime. Root schema stored in json_schema column, with definitions composed from common/, molecules/, and visaForms/{type}/ directories.';
