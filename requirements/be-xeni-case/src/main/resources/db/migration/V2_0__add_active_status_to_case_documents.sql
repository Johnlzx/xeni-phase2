-- Migration: Add active status to case documents
-- Description: Add is_active field to support document versioning and active/inactive states
-- Author: System Generated
-- Date: 2024

-- Add is_active column to case_documents table
ALTER TABLE case_documents
    ADD is_active BOOLEAN NOT NULL DEFAULT TRUE;

-- Create index for efficient querying of active documents
CREATE INDEX idx_case_documents_active
    ON case_documents (case_id, document_type, is_active);

-- Create index for case and active status combination
CREATE INDEX idx_case_documents_case_active
    ON case_documents (case_id, is_active);

-- Update existing data: For each document_type within a case, 
-- keep only the most recently created document as active
WITH latest_documents AS (SELECT cd.id,
                                 cd.case_id,
                                 cd.document_type,
                                 ROW_NUMBER() OVER (
                                     PARTITION BY cd.case_id, cd.document_type
                                     ORDER BY cd.created_at DESC, cd.id DESC
                                     ) as rn
                          FROM case_documents cd
                          WHERE cd.document_type IS NOT NULL
                            AND cd.status = 'COMPLETED')
UPDATE case_documents
SET is_active = CASE
                    WHEN id IN (SELECT id
                                FROM latest_documents
                                WHERE rn = 1) THEN TRUE
                    ELSE FALSE
    END
WHERE document_type IS NOT NULL;

-- Ensure documents without document_type remain active 
-- (these might be in-progress or OTHER type documents)
UPDATE case_documents
SET is_active = TRUE
WHERE document_type IS NULL;

-- Note: Column added successfully - is_active indicates whether this document is the active version for its document type within the case 