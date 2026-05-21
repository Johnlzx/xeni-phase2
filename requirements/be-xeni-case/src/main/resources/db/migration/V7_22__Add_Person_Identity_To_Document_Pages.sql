-- V7_22__Add_Person_Identity_To_Document_Pages.sql
-- Add person identity fields for IDENTITY category document disambiguation
-- This enables separation of different persons' passports/IDs into distinct groups

-- Add person identity columns to document_pages table
ALTER TABLE legalcase.document_pages
ADD COLUMN IF NOT EXISTS person_name VARCHAR(255),
ADD COLUMN IF NOT EXISTS person_document_number VARCHAR(50),
ADD COLUMN IF NOT EXISTS person_date_of_birth VARCHAR(20),
ADD COLUMN IF NOT EXISTS person_nationality VARCHAR(100);

-- Create index for efficient person lookup by document number
-- Partial index only on non-null values for efficiency
CREATE INDEX IF NOT EXISTS idx_document_pages_person_doc_number
    ON legalcase.document_pages(person_document_number)
    WHERE person_document_number IS NOT NULL;

-- Add column comments for documentation
COMMENT ON COLUMN legalcase.document_pages.person_name IS 'Full name of the person on this identity document (e.g., ZHANG XUN)';
COMMENT ON COLUMN legalcase.document_pages.person_document_number IS 'Document number (passport/ID) for person disambiguation';
COMMENT ON COLUMN legalcase.document_pages.person_date_of_birth IS 'Date of birth from identity document (DD-MM-YYYY format)';
COMMENT ON COLUMN legalcase.document_pages.person_nationality IS 'Nationality from identity document (e.g., British Citizen, China)';
