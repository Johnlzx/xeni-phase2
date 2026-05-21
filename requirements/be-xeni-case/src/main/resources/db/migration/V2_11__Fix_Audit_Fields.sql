-- Fix audit field names in legal_rules and legal_validation_results tables
-- to match the naming convention used in BaseAuditableEntity (updated_at, updated_by)

-- Fix legal_rules table
ALTER TABLE legal_rules RENAME COLUMN last_modified_at TO updated_at;
ALTER TABLE legal_rules RENAME COLUMN last_modified_by TO updated_by;

-- Fix legal_validation_results table
ALTER TABLE legal_validation_results RENAME COLUMN last_modified_at TO updated_at;
ALTER TABLE legal_validation_results RENAME COLUMN last_modified_by TO updated_by;

-- Update column comments to reflect the new naming
COMMENT ON COLUMN legal_rules.updated_at IS 'When this rule was last updated';
COMMENT ON COLUMN legal_rules.updated_by IS 'Who last updated this rule';

COMMENT ON COLUMN legal_validation_results.updated_at IS 'When this validation result was last updated';
COMMENT ON COLUMN legal_validation_results.updated_by IS 'Who last updated this validation result'; 