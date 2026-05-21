-- Add document sync tracking fields to legal_cases table
-- Used by desktop sync app to detect when case documents have changed

-- Add version counter for document changes
ALTER TABLE legal_cases
ADD COLUMN documents_version BIGINT NOT NULL DEFAULT 0;

-- Add timestamp for last document modification
ALTER TABLE legal_cases
ADD COLUMN documents_last_modified_at TIMESTAMP;

-- Create index for efficient sync status queries
CREATE INDEX idx_legal_cases_documents_version
ON legal_cases(documents_version, documents_last_modified_at);

-- Initialize existing cases with documents
-- Set version = 1 and last_modified_at = case updated_at for cases that have documents
UPDATE legal_cases lc
SET documents_version = 1,
    documents_last_modified_at = lc.updated_at
WHERE EXISTS (
    SELECT 1 FROM case_documents cd
    WHERE cd.case_id = lc.id AND cd.deleted = false
);

-- Add comment for documentation
COMMENT ON COLUMN legal_cases.documents_version IS 'Version counter incremented when documents are added/removed/updated. Used by desktop sync app.';
COMMENT ON COLUMN legal_cases.documents_last_modified_at IS 'Timestamp of last document change. Null if no documents exist.';