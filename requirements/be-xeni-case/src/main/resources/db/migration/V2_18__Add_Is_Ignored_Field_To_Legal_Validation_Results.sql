-- Add missing is_ignored field to legal_validation_results table
-- This field was defined in the entity but missing from the database schema

-- Add is_ignored boolean field
ALTER TABLE legal_validation_results
    ADD COLUMN is_ignored BOOLEAN DEFAULT false;

-- Add index for ignored status queries
CREATE INDEX idx_legal_validation_results_is_ignored
    ON legal_validation_results (is_ignored); 