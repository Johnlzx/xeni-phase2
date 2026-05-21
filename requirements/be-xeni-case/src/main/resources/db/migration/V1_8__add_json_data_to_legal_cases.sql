-- Add additional data field to legal_cases table for storing unstructured information
ALTER TABLE legal_cases
    ADD COLUMN additional_data JSONB;

-- Create index for additional data field to support efficient querying
CREATE INDEX idx_legal_cases_additional_data ON legal_cases USING GIN (additional_data);

-- Add comment to document the purpose of the additional data field
COMMENT ON COLUMN legal_cases.additional_data IS 'Stores unstructured case information as JSON'; 