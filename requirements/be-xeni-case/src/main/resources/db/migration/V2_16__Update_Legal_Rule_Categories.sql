-- Update legal_rules table to support new simplified categories
-- Drop the old constraint
ALTER TABLE legal_rules
    DROP CONSTRAINT IF EXISTS ck_legal_rule_category;

-- Add new constraint with updated category values
ALTER TABLE legal_rules
    ADD CONSTRAINT ck_legal_rule_category CHECK (
        category IN (
            -- New document-specific validation categories
                     'PASSPORT_VALIDATION',
                     'NATIONAL_ID_VALIDATION',
                     'COS_VALIDATION',
                     'ENGLISH_LANGUAGE_VALIDATION',
                     'TB_CERTIFICATE_VALIDATION',
                     'CRIMINAL_RECORD_VALIDATION',
                     'OTHER_DOCUMENT_VALIDATION',

            -- Cross-document conflict detection
                     'CROSS_DOCUMENT_CONFLICTS',

            -- Legacy categories (deprecated but still supported)
                     'DOCUMENT_REQUIREMENTS',
                     'ELIGIBILITY_CRITERIA',
                     'VALIDITY_PERIODS',
                     'FINANCIAL_REQUIREMENTS',
                     'PROCESSING_RULES',
                     'COMPLIANCE_RULES',
                     'DOCUMENT_VALIDITY',
                     'MEDICAL_REQUIREMENTS',
                     'LANGUAGE_PROFICIENCY',
                     'EMPLOYMENT_REQUIREMENTS',
                     'EDUCATION_REQUIREMENTS',
                     'RELATIONSHIP_REQUIREMENTS',
                     'RESIDENCE_REQUIREMENTS',
                     'CHARACTER_REQUIREMENTS',
                     'SPECIAL_CONDITIONS'
            )
        );

-- Note: Legal rule category is now organized by document types for single-document validation 
-- and cross-document conflicts for multi-document validation. 
-- Legacy categories are deprecated but maintained for backward compatibility.

-- Optionally migrate existing data to new categories (example migration)
-- Update existing DOCUMENT_VALIDITY rules to appropriate document-specific categories
UPDATE legal_rules
SET category = 'PASSPORT_VALIDATION'
WHERE category = 'DOCUMENT_VALIDITY'
  AND (LOWER(rule_title) LIKE '%passport%' OR LOWER(rule_description) LIKE '%passport%');

UPDATE legal_rules
SET category = 'TB_CERTIFICATE_VALIDATION'
WHERE category = 'MEDICAL_REQUIREMENTS'
  AND (LOWER(rule_title) LIKE '%tuberculosis%' OR LOWER(rule_title) LIKE '%tb%'
    OR LOWER(rule_description) LIKE '%tuberculosis%' OR LOWER(rule_description) LIKE '%tb%');

UPDATE legal_rules
SET category = 'ENGLISH_LANGUAGE_VALIDATION'
WHERE category = 'LANGUAGE_PROFICIENCY'
  AND (LOWER(rule_title) LIKE '%english%' OR LOWER(rule_description) LIKE '%english%'
    OR LOWER(rule_title) LIKE '%ielts%' OR LOWER(rule_description) LIKE '%ielts%');

UPDATE legal_rules
SET category = 'CRIMINAL_RECORD_VALIDATION'
WHERE category = 'CHARACTER_REQUIREMENTS'
  AND (LOWER(rule_title) LIKE '%criminal%' OR LOWER(rule_description) LIKE '%criminal%'
    OR LOWER(rule_title) LIKE '%police%' OR LOWER(rule_description) LIKE '%police%'); 