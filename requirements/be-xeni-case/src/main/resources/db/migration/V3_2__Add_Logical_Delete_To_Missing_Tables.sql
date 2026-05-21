-- Add logical delete columns to legal_rules table
ALTER TABLE legal_rules
    ADD COLUMN deleted BOOLEAN DEFAULT FALSE,
    ADD COLUMN deleted_at TIMESTAMP,
    ADD COLUMN deleted_by VARCHAR(36);

-- Add logical delete columns to legal_validation_results table
ALTER TABLE legal_validation_results
    ADD COLUMN deleted BOOLEAN DEFAULT FALSE,
    ADD COLUMN deleted_at TIMESTAMP,
    ADD COLUMN deleted_by VARCHAR(36);

-- Create index for legal_rules to improve query performance on non-deleted records
CREATE INDEX idx_legal_rules_deleted ON legal_rules (deleted);
CREATE INDEX idx_legal_rules_workspace_deleted ON legal_rules (workspace_id, deleted);

-- Create index for legal_validation_results to improve query performance on non-deleted records
CREATE INDEX idx_legal_validation_results_deleted ON legal_validation_results (deleted);
CREATE INDEX idx_legal_validation_results_workspace_deleted ON legal_validation_results (workspace_id, deleted);

-- Update existing records to ensure deleted field is false (in case of null values)
UPDATE legal_rules SET deleted = FALSE WHERE deleted IS NULL;
UPDATE legal_validation_results SET deleted = FALSE WHERE deleted IS NULL;

-- Add comments for documentation
COMMENT ON COLUMN legal_rules.deleted IS 'Soft delete flag';
COMMENT ON COLUMN legal_rules.deleted_at IS 'Timestamp when the record was soft deleted';
COMMENT ON COLUMN legal_rules.deleted_by IS 'User ID who soft deleted the record';

COMMENT ON COLUMN legal_validation_results.deleted IS 'Soft delete flag';
COMMENT ON COLUMN legal_validation_results.deleted_at IS 'Timestamp when the record was soft deleted';
COMMENT ON COLUMN legal_validation_results.deleted_by IS 'User ID who soft deleted the record';