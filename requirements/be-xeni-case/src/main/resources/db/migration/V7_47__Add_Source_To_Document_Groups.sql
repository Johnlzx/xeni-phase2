-- Add source column to document_groups to track where the document originated from.
-- Values: 'UPLOAD' (UI upload), 'EMAIL' (inbound email via be-core-messaging), etc.
-- Existing rows remain NULL (source unknown for legacy data).
-- Rollback: ALTER TABLE document_groups DROP COLUMN IF EXISTS source;

SET search_path TO legalcase;

ALTER TABLE document_groups
    ADD COLUMN IF NOT EXISTS source VARCHAR(50);

COMMENT ON COLUMN document_groups.source IS 'Origin of the document group: UPLOAD, EMAIL, API, etc.';
