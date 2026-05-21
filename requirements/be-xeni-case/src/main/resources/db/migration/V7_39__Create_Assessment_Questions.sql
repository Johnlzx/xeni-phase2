-- V7_39__Create_Assessment_Questions.sql
-- Create the assessment_questions table for storing visa assessment questionnaire definitions.

CREATE TABLE IF NOT EXISTS assessment_questions
(
    id             UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id    VARCHAR(16)  NOT NULL UNIQUE,
    question_text  TEXT         NOT NULL,
    category       VARCHAR(128) NOT NULL,
    answer_type    VARCHAR(32)  NOT NULL,
    answer_options JSONB,
    visa_type      VARCHAR(64),
    display_order  INT          NOT NULL DEFAULT 0,
    is_required    BOOLEAN      NOT NULL DEFAULT TRUE,
    rationale      TEXT,
    is_active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP             DEFAULT NOW(),
    updated_at     TIMESTAMP             DEFAULT NOW(),
    created_by     VARCHAR(255),
    updated_by     VARCHAR(255)
);

COMMENT ON TABLE assessment_questions IS 'Stores assessment question definitions for visa eligibility questionnaires';
COMMENT ON COLUMN assessment_questions.question_id IS 'Short unique identifier for the question (e.g. Q001)';
COMMENT ON COLUMN assessment_questions.visa_type IS 'Applicable visa type; NULL indicates a common question shared across all visa types';
COMMENT ON COLUMN assessment_questions.answer_type IS 'Expected answer format (e.g. BOOLEAN, SINGLE_CHOICE, MULTI_CHOICE, TEXT, DATE)';
COMMENT ON COLUMN assessment_questions.answer_options IS 'JSON array of available answer options for choice-based questions';
COMMENT ON COLUMN assessment_questions.display_order IS 'Controls the presentation order of questions within a category';

CREATE INDEX idx_assessment_questions_visa_type
    ON assessment_questions (visa_type);

CREATE INDEX idx_assessment_questions_is_active
    ON assessment_questions (is_active);

CREATE INDEX idx_assessment_questions_visa_active_order
    ON assessment_questions (visa_type, is_active, display_order);
