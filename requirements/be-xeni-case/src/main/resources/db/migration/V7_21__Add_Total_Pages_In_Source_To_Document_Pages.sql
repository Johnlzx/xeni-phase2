-- Add total_pages_in_source column to document_pages table
-- Used to determine if page suffix should be added to display label
-- Single-page documents (total_pages_in_source=1) don't need "_001" suffix

ALTER TABLE legalcase.document_pages
ADD COLUMN IF NOT EXISTS total_pages_in_source INTEGER DEFAULT 1;

COMMENT ON COLUMN legalcase.document_pages.total_pages_in_source IS 'Total pages in source document, used for display label formatting';
