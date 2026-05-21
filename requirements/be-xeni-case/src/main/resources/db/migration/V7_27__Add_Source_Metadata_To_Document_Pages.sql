-- Add source file metadata to document_pages for AI context analysis and auto-renaming
ALTER TABLE legalcase.document_pages ADD COLUMN IF NOT EXISTS source_original_name VARCHAR(500);
ALTER TABLE legalcase.document_pages ADD COLUMN IF NOT EXISTS source_relative_path VARCHAR(1000);

COMMENT ON COLUMN legalcase.document_pages.source_original_name IS 'Original filename of the uploaded source file';
COMMENT ON COLUMN legalcase.document_pages.source_relative_path IS 'Relative path from folder upload (e.g., subfolder/document.pdf)';
