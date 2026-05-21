-- V4_7: Add email source tracking and case number for SendGrid webhook integration
-- Reference: docs/architecture/sendgrid-webhook-integration-design.md

-- ============================================================
-- Part 1: Add source tracking to case_documents
-- ============================================================

ALTER TABLE legalcase.case_documents
    ADD COLUMN IF NOT EXISTS source_type VARCHAR(50),
    ADD COLUMN IF NOT EXISTS source_reference_id VARCHAR(36);
    
ALTER TABLE legalcase.legal_cases
    ADD COLUMN IF NOT EXISTS ref_no VARCHAR(128);

CREATE INDEX IF NOT EXISTS idx_case_documents_source
    ON legalcase.case_documents(source_type, source_reference_id)
    WHERE source_type IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS idx_legal_cases_workspace_ref_no
    ON legalcase.legal_cases(workspace_id, ref_no)
    WHERE deleted = FALSE;

COMMENT ON COLUMN legalcase.case_documents.source_type IS 'Type of source: EMAIL, UPLOAD, GENERATED, etc.';
COMMENT ON COLUMN legalcase.case_documents.source_reference_id IS 'Reference to source record (e.g., messaging.email_inbox.id for EMAIL type)';
