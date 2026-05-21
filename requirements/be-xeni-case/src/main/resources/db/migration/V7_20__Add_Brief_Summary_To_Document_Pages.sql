-- Add brief_summary column to document_pages for LLM-based sorting
-- This field contains a short description of the page content for intelligent ordering

ALTER TABLE legalcase.document_pages
ADD COLUMN brief_summary VARCHAR(200);

COMMENT ON COLUMN legalcase.document_pages.brief_summary IS 'Brief summary of page content for LLM-based sorting (e.g., "Barclays Bank Statement, January 2025, page 1 of 3")';
