-- Add financial and employment metadata fields for fine-grained grouping rules
ALTER TABLE legalcase.document_pages ADD COLUMN IF NOT EXISTS account_holder_name VARCHAR(255);
ALTER TABLE legalcase.document_pages ADD COLUMN IF NOT EXISTS account_number VARCHAR(100);
ALTER TABLE legalcase.document_pages ADD COLUMN IF NOT EXISTS bank_name VARCHAR(255);
ALTER TABLE legalcase.document_pages ADD COLUMN IF NOT EXISTS employer_name VARCHAR(255);
ALTER TABLE legalcase.document_pages ADD COLUMN IF NOT EXISTS employee_name VARCHAR(255);

-- Index for bank statement grouping (account number is key discriminator)
CREATE INDEX IF NOT EXISTS idx_document_pages_account_number
    ON legalcase.document_pages(account_number)
    WHERE account_number IS NOT NULL AND deleted = false;

COMMENT ON COLUMN legalcase.document_pages.account_holder_name IS 'Account holder name from bank statements';
COMMENT ON COLUMN legalcase.document_pages.account_number IS 'Account number from bank statements (full or partial)';
COMMENT ON COLUMN legalcase.document_pages.bank_name IS 'Issuing bank or building society name';
COMMENT ON COLUMN legalcase.document_pages.employer_name IS 'Employer/company name from payslips';
COMMENT ON COLUMN legalcase.document_pages.employee_name IS 'Employee name from payslips';
