-- Add system-generated and user-custom name fields for group rename functionality
ALTER TABLE legalcase.document_groups ADD COLUMN IF NOT EXISTS system_generated_name VARCHAR(255);
ALTER TABLE legalcase.document_groups ADD COLUMN IF NOT EXISTS user_custom_name VARCHAR(255);

-- Backfill: copy current group_name into system_generated_name
UPDATE legalcase.document_groups SET system_generated_name = merged_document_filename WHERE deleted = false;

COMMENT ON COLUMN legalcase.document_groups.system_generated_name IS 'Auto-generated name from classification, preserved as default';
COMMENT ON COLUMN legalcase.document_groups.user_custom_name IS 'User-overridden display name, nullable. Shown in UI when set.';
