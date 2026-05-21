-- Migration: Add JSON columns for classification metadata (backward compatible)
-- Existing columns are preserved for read compatibility; new data writes to JSON.

-- 1. Add JSON column to document_pages for page-level classification metadata
ALTER TABLE legalcase.document_pages
ADD COLUMN IF NOT EXISTS classification_metadata JSONB;

-- 2. Add JSON column to document_groups for group-level metadata
ALTER TABLE legalcase.document_groups
ADD COLUMN IF NOT EXISTS group_metadata JSONB;

-- 3. Migrate existing data to JSON (preserves original columns)
-- Only migrates pages that have financial or employment metadata
UPDATE legalcase.document_pages
SET classification_metadata = jsonb_strip_nulls(jsonb_build_object(
    'accountHolderName', account_holder_name,
    'accountNumber', account_number,
    'bankName', bank_name,
    'employerName', employer_name,
    'employeeName', employee_name
))
WHERE classification_metadata IS NULL
  AND deleted = false
  AND (account_holder_name IS NOT NULL
       OR account_number IS NOT NULL
       OR bank_name IS NOT NULL
       OR employer_name IS NOT NULL
       OR employee_name IS NOT NULL);

-- 4. Add GIN index for JSON queries (optional, for performance)
CREATE INDEX IF NOT EXISTS idx_document_pages_classification_metadata
ON legalcase.document_pages USING gin (classification_metadata);

CREATE INDEX IF NOT EXISTS idx_document_groups_group_metadata
ON legalcase.document_groups USING gin (group_metadata);

-- Comments
COMMENT ON COLUMN legalcase.document_pages.classification_metadata IS
'JSON classification metadata: who, accountHolderName, accountNumber, bankName, employerName, employeeName';

COMMENT ON COLUMN legalcase.document_groups.group_metadata IS
'JSON group-level metadata: role (applicant, sponsor, dependant, adviser)';
