-- Add client_name, travel_date and visa_type fields to legal_cases table
ALTER TABLE legal_cases
    ADD COLUMN client_name VARCHAR(255),
    ADD COLUMN travel_date TIMESTAMP,
    ADD COLUMN visa_type   VARCHAR(50);

-- Add indexes for the new fields to support efficient querying
CREATE INDEX idx_legal_cases_client_name ON legal_cases (client_name);
CREATE INDEX idx_legal_cases_travel_date ON legal_cases (travel_date);
CREATE INDEX idx_legal_cases_visa_type ON legal_cases (visa_type);

-- Create profile_schemas table
CREATE TABLE profile_schemas
(
    id             VARCHAR(36) PRIMARY KEY,
    name           VARCHAR(255) NOT NULL UNIQUE,
    description    TEXT,
    visa_type      VARCHAR(50),
    schema_version VARCHAR(50),
    required_fields JSONB,
    dummy_data JSONB,
    field_definitions JSONB,
    is_active      BOOLEAN               DEFAULT TRUE,
    created_by     VARCHAR(36),
    updated_by     VARCHAR(36),
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        BOOLEAN               DEFAULT FALSE,
    deleted_at     TIMESTAMP,
    deleted_by     VARCHAR(36)
);

-- Add indexes for profile_schemas
CREATE INDEX idx_profile_schemas_visa_type ON profile_schemas (visa_type);
CREATE INDEX idx_profile_schemas_is_active ON profile_schemas (is_active);
CREATE INDEX idx_profile_schemas_required_fields ON profile_schemas USING GIN (required_fields);
CREATE INDEX idx_profile_schemas_dummy_data ON profile_schemas USING GIN (dummy_data);

-- Add comments to document the purpose of the new fields
COMMENT ON COLUMN legal_cases.client_name IS 'Client name for the legal case';
COMMENT ON COLUMN legal_cases.travel_date IS 'Travel date related to the legal case';
COMMENT ON COLUMN legal_cases.visa_type IS 'Type of visa for the legal case';
COMMENT ON TABLE profile_schemas IS 'Schema definitions and dummy data for different visa types';

-- Insert default profile schema for skilled worker visa with nested structure
INSERT INTO profile_schemas (id, name, description, visa_type, schema_version, required_fields, dummy_data,
                             field_definitions, is_active, created_at, updated_at)
VALUES (gen_random_uuid(),
        'Skilled Worker Visa Profile',
        'Default profile schema for Skilled Worker visa applications with nested structure',
        'SKILLED_WORKER',
        '2.0',
        '{"applicationDetails": {"intendedArrivalDate": true, "visaLength": true, "applicationLocation": true}, "personalDetails": {"title": true, "givenName": true, "familyName": true, "fullNameAsOnPassport": true, "hasOtherNames": false, "sex": true, "relationshipStatus": true, "nationality": true, "countryOfBirth": true, "placeOfBirth": true, "dateOfBirth": true}, "employmentDetails": {"jobTitle": true, "employer": true, "startDate": true, "contract": true, "annualSalary": true, "jobCode": true}}',
        '{"applicationDetails": {"intendedArrivalDate": "2024-09-15", "visaLength": "3 years", "applicationLocation": "London"}, "personalDetails": {"title": "Mr", "givenName": "Ahmed", "familyName": "Hassan", "fullNameAsOnPassport": "Ahmed Hassan", "hasOtherNames": false, "otherNames": [], "sex": "Male", "relationshipStatus": "Single", "nationality": "Egyptian", "countryOfBirth": "Egypt", "placeOfBirth": "Cairo", "dateOfBirth": "1988-04-15"}, "employmentDetails": {"jobTitle": "Senior Software Engineer", "employer": "TechSolutions UK Ltd", "startDate": "2023-09-01", "contract": "Permanent", "annualSalary": "£55,000 per annum", "jobCode": "2136 -Programmer/Software Developer"}}',
        '{"applicationDetails": {"intendedArrivalDate": {"type": "date", "category": "Application Details", "displayName": "Intended Arrival Date"}, "visaLength": {"type": "string", "category": "Application Details", "displayName": "Visa Length"}, "applicationLocation": {"type": "string", "category": "Application Details", "displayName": "Application Location"}}, "personalDetails": {"title": {"type": "select", "category": "Personal Information", "displayName": "Title", "options": ["Mr", "Mrs", "Miss", "Ms", "Dr"]}, "givenName": {"type": "string", "maxLength": 255, "category": "Personal Information", "displayName": "Given Name"}, "familyName": {"type": "string", "maxLength": 255, "category": "Personal Information", "displayName": "Family Name"}, "fullNameAsOnPassport": {"type": "string", "maxLength": 255, "category": "Personal Information", "displayName": "Full Name as on Passport"}, "hasOtherNames": {"type": "boolean", "category": "Personal Information", "displayName": "Has Other Names"}, "sex": {"type": "select", "category": "Personal Information", "displayName": "Sex", "options": ["Male", "Female"]}, "relationshipStatus": {"type": "select", "category": "Personal Information", "displayName": "Relationship Status", "options": ["Single", "Married", "Divorced", "Widowed"]}, "nationality": {"type": "string", "category": "Personal Information", "displayName": "Nationality"}, "countryOfBirth": {"type": "string", "category": "Personal Information", "displayName": "Country of Birth"}, "placeOfBirth": {"type": "string", "category": "Personal Information", "displayName": "Place of Birth"}, "dateOfBirth": {"type": "date", "category": "Personal Information", "displayName": "Date of Birth"}}, "employmentDetails": {"jobTitle": {"type": "string", "category": "Employment Details", "displayName": "Job Title"}, "employer": {"type": "string", "category": "Employment Details", "displayName": "Employer"}, "startDate": {"type": "date", "category": "Employment Details", "displayName": "Start Date"}, "contract": {"type": "select", "category": "Employment Details", "displayName": "Contract Type", "options": ["Permanent", "Fixed-term", "Contract"]}, "annualSalary": {"type": "currency", "category": "Employment Details", "displayName": "Annual Salary"}, "jobCode": {"type": "string", "category": "Employment Details", "displayName": "Job Code"}}}',
        true,
        CURRENT_TIMESTAMP,
        CURRENT_TIMESTAMP);