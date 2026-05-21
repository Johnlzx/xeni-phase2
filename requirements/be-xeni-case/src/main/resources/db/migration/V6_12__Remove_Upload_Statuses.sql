-- V6_12__Remove_Upload_Statuses.sql
-- Migrate documents from deprecated upload statuses to appropriate new statuses
-- Upload phase is now managed by storage service, documents start in SUBMITTED status

-- Transition UPLOAD_COMPLETED documents to SUBMITTED status
UPDATE legalcase.case_documents
SET status = 'SUBMITTED',
    description = COALESCE(description || ' ', '') || '[Migrated from UPLOAD_COMPLETED]'
WHERE status = 'UPLOAD_COMPLETED';

-- Transition UPLOADING documents to SUBMITTED status
-- These are incomplete uploads, but we'll mark them submitted for consistency
UPDATE legalcase.case_documents
SET status = 'SUBMITTED',
    description = COALESCE(description || ' ', '') || '[Migrated from UPLOADING - verify upload completion]'
WHERE status = 'UPLOADING';

-- Transition UPLOAD_FAILED documents to REJECTED status
UPDATE legalcase.case_documents
SET status = 'REJECTED',
    description = COALESCE(description || ' ', '') || '[Migrated from UPLOAD_FAILED]'
WHERE status = 'UPLOAD_FAILED';

-- Add migration comments
COMMENT ON COLUMN legalcase.case_documents.status IS 'Document processing status. Upload phase removed in V6.12 - documents now start in SUBMITTED status (upload managed by storage service)';
