-- Add original_page_order column to document_groups for round-trip detection
-- This stores a snapshot of page order before any reordering occurs
-- Format: JSON array of page IDs, e.g., ["page1-id", "page2-id", ...]

ALTER TABLE legalcase.document_groups
ADD COLUMN IF NOT EXISTS original_page_order JSONB;

COMMENT ON COLUMN legalcase.document_groups.original_page_order IS
    'Snapshot of page order before reordering. Used for round-trip detection. Cleared after merge.';
