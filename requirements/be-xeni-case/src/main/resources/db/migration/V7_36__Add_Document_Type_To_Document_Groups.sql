ALTER TABLE legalcase.document_groups ADD COLUMN document_type VARCHAR(255) DEFAULT 'ADDITIONAL_DOCUMENT';

UPDATE legalcase.document_groups SET document_type = 'UNCLASSIFIED' WHERE suggested_category = 'UNCLASSIFIED';
UPDATE legalcase.document_groups SET document_type = 'CASE_NOTE' WHERE suggested_category = 'CASE_NOTES';
