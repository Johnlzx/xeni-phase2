-- Add document_id column to prompt_executions for document-level traceability
-- Links AI processing to specific documents

ALTER TABLE legalcase.prompt_executions
    ADD COLUMN document_id varchar(36);

-- Index for querying executions by document
CREATE INDEX idx_prompt_executions_document_id
    ON legalcase.prompt_executions (document_id);

COMMENT ON COLUMN legalcase.prompt_executions.document_id
    IS 'Document ID that triggered this prompt execution';
