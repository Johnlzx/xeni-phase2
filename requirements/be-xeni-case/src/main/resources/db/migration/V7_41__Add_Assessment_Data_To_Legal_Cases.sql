-- Add assessment_data JSONB column to legal_cases for storing pre-assessment questionnaire answers
ALTER TABLE legal_cases ADD COLUMN IF NOT EXISTS assessment_data JSONB;
