-- Add document_id field to legal_validation_results table
-- This field will directly associate validation results with specific documents

-- Add document_id column
ALTER TABLE legal_validation_results
    ADD COLUMN document_id VARCHAR(36);

-- Add foreign key constraint to case_documents table
ALTER TABLE legal_validation_results
    ADD CONSTRAINT fk_legal_validation_results_document
        FOREIGN KEY (document_id) REFERENCES case_documents (id)
            ON DELETE CASCADE;

-- Create index for better query performance
CREATE INDEX idx_legal_validation_results_document_id
    ON legal_validation_results (document_id);

-- Create composite index for common queries
CREATE INDEX idx_legal_validation_results_profile_document
    ON legal_validation_results (profile_id, document_id);

-- Create index for document-based queries
CREATE INDEX idx_legal_validation_results_document_current
    ON legal_validation_results (document_id, is_current);

-- Add comment
COMMENT ON COLUMN legal_validation_results.document_id IS 'Reference to the specific document that was validated';

-- Note: This field can be NULL for existing records until a data migration is performed
-- New validation results should always include a document_id 