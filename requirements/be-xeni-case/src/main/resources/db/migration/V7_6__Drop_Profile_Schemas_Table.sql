-- Migration: Drop profile_schemas table
-- Date: 2025-12-10
-- Description: ProfileSchema entity has been removed in favor of static VisaProfileSchemaRegistry.
--              Schema data is now loaded from file system at application startup, eliminating
--              the need for database storage. This improves performance (O(1) memory access)
--              and simplifies maintenance (single source of truth in files).

-- Drop the profile_schemas table if it exists
-- All schema data is now managed by VisaProfileSchemaRegistry singleton
DROP TABLE IF EXISTS legalcase.profile_schemas CASCADE;

-- Note: Related tables (profile_schema_sections) were already dropped in V7_5
