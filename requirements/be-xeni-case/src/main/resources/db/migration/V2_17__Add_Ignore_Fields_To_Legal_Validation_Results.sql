-- Add ignore-related fields to legal_validation_results table
-- These fields support the user ignore functionality for validation issues

-- Add ignore reason field
ALTER TABLE legal_validation_results
    ADD COLUMN ignore_reason VARCHAR(1000) NULL;

-- Add ignored by field  
ALTER TABLE legal_validation_results
    ADD COLUMN ignored_by VARCHAR(100) NULL;

-- Add ignored at timestamp field
ALTER TABLE legal_validation_results
    ADD COLUMN ignored_at TIMESTAMP NULL;

-- Add check constraint to ensure ignore fields consistency
-- If resolution_method is 'ignored', then ignored_by should be set
ALTER TABLE legal_validation_results
    ADD CONSTRAINT ck_validation_result_ignored CHECK (
        (resolution_method != 'ignored') OR
        (resolution_method = 'ignored' AND ignored_by IS NOT NULL AND ignored_at IS NOT NULL)
        );

-- Update existing resolution_method constraint to include 'ignored'
ALTER TABLE legal_validation_results
    DROP CONSTRAINT IF EXISTS ck_validation_result_resolution_method;

-- Note: We don't add a constraint for resolution_method values as it's stored as text
-- The application layer will handle validation

-- Add index for ignored status queries
CREATE INDEX idx_legal_validation_results_ignored_status
    ON legal_validation_results (resolution_method, ignored_at) WHERE resolution_method = 'ignored';

-- Add index for ignored_by field for audit queries
CREATE INDEX idx_legal_validation_results_ignored_by
    ON legal_validation_results (ignored_by, ignored_at) WHERE ignored_by IS NOT NULL;

-- Add comments for the new fields
COMMENT ON COLUMN legal_validation_results.ignore_reason IS 'Reason provided by user for ignoring this validation issue';
COMMENT ON COLUMN legal_validation_results.ignored_by IS 'User who ignored this validation issue';
COMMENT ON COLUMN legal_validation_results.ignored_at IS 'When this validation issue was ignored'; 