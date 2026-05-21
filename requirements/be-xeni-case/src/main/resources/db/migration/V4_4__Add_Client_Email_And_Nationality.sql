-- Add client email and nationality columns to legal_cases table
-- V4.4: Support for client contact information and nationality selection in case creation

-- Add client email column
ALTER TABLE legal_cases
ADD COLUMN client_email VARCHAR(255);

-- Add client nationality column (ISO 3166-1 Alpha-3 standard)
ALTER TABLE legal_cases
ADD COLUMN client_nationality VARCHAR(128);

-- Add comment for documentation
COMMENT ON COLUMN legal_cases.client_email IS 'Client email address for communication';
COMMENT ON COLUMN legal_cases.client_nationality IS 'Client nationality using ISO 3166-1 Alpha-3 code (e.g., GBR, USA, CHN)';

-- Create index on nationality for filtering queries
CREATE INDEX idx_legal_cases_client_nationality ON legal_cases(client_nationality);

-- Create index on email for lookup queries
CREATE INDEX idx_legal_cases_client_email ON legal_cases(client_email);