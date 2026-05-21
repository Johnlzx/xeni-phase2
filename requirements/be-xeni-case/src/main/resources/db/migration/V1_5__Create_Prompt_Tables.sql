-- Create prompt templates table
CREATE TABLE prompt_templates
(
    id                    VARCHAR(36) PRIMARY KEY,
    name                  VARCHAR(100) NOT NULL UNIQUE,
    title                 VARCHAR(200) NOT NULL,
    description           VARCHAR(1000),
    content               TEXT         NOT NULL,
    category              VARCHAR(50)  NOT NULL,
    status                VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    version               INTEGER      NOT NULL DEFAULT 1,
    parent_template_id    VARCHAR(36),
    default_model         VARCHAR(20),
    model_config          TEXT,
    parameter_definitions TEXT,
    output_schema         TEXT,
    metadata              TEXT,

    -- Embedded metrics
    execution_count       BIGINT                DEFAULT 0,
    success_count         BIGINT                DEFAULT 0,
    avg_execution_time    DOUBLE PRECISION      DEFAULT 0.0,
    avg_token_usage       DOUBLE PRECISION      DEFAULT 0.0,
    avg_cost              DOUBLE PRECISION      DEFAULT 0.0,
    success_rate          DOUBLE PRECISION      DEFAULT 1.0,

    -- Audit fields
    created_at            TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at            TIMESTAMP             DEFAULT CURRENT_TIMESTAMP,
    created_by            VARCHAR(255),
    updated_by            VARCHAR(255),

    CONSTRAINT fk_parent_template FOREIGN KEY (parent_template_id) REFERENCES prompt_templates (id),
    CONSTRAINT chk_version_positive CHECK (version > 0),
    CONSTRAINT chk_success_rate_range CHECK (success_rate >= 0.0 AND success_rate <= 1.0)
);

-- Create prompt template tags table
CREATE TABLE prompt_template_tags
(
    template_id VARCHAR(36)  NOT NULL,
    tag         VARCHAR(100) NOT NULL,
    PRIMARY KEY (template_id, tag),
    CONSTRAINT fk_template_tags FOREIGN KEY (template_id) REFERENCES prompt_templates (id) ON DELETE CASCADE
);

-- Create prompt executions table
CREATE TABLE prompt_executions
(
    id                VARCHAR(36) PRIMARY KEY,
    template_id       VARCHAR(36)  NOT NULL,
    template_name     VARCHAR(100) NOT NULL,
    template_version  INTEGER      NOT NULL,
    status            VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    ai_model          VARCHAR(20),
    input_parameters  TEXT,
    rendered_prompt   TEXT,
    raw_response      TEXT,
    processed_result  TEXT,
    error_message     TEXT,
    started_at        TIMESTAMP,
    completed_at      TIMESTAMP,
    duration_ms       BIGINT,

    -- Embedded token usage
    prompt_tokens     INTEGER               DEFAULT 0,
    completion_tokens INTEGER               DEFAULT 0,
    total_tokens      INTEGER               DEFAULT 0,

    -- Embedded cost info
    estimated_cost    DOUBLE PRECISION      DEFAULT 0.0,
    currency          VARCHAR(10)           DEFAULT 'USD',
    pricing_model     VARCHAR(50),

    -- Additional metadata
    metadata          TEXT,
    execution_context TEXT,
    executed_by       VARCHAR(255),
    execution_source  VARCHAR(20)           DEFAULT 'API',

    -- Audit fields
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP             DEFAULT CURRENT_TIMESTAMP,
    created_by        VARCHAR(255),
    updated_by        VARCHAR(255),

    CONSTRAINT fk_template_execution FOREIGN KEY (template_id) REFERENCES prompt_templates (id),
    CONSTRAINT chk_duration_positive CHECK (duration_ms >= 0),
    CONSTRAINT chk_tokens_positive CHECK (total_tokens >= 0),
    CONSTRAINT chk_cost_positive CHECK (estimated_cost >= 0.0)
);

-- Create indexes for performance optimization

-- Prompt templates indexes
CREATE INDEX idx_prompt_templates_name ON prompt_templates (name);
CREATE INDEX idx_prompt_templates_category ON prompt_templates (category);
CREATE INDEX idx_prompt_templates_status ON prompt_templates (status);
CREATE INDEX idx_prompt_templates_created_by ON prompt_templates (created_by);
CREATE INDEX idx_prompt_templates_created_at ON prompt_templates (created_at DESC);
CREATE INDEX idx_prompt_templates_usage ON prompt_templates (execution_count DESC, success_rate DESC);
CREATE INDEX idx_prompt_templates_parent ON prompt_templates (parent_template_id);

-- Prompt template tags indexes
CREATE INDEX idx_prompt_template_tags_tag ON prompt_template_tags (tag);

-- Prompt executions indexes
CREATE INDEX idx_prompt_executions_template_id ON prompt_executions (template_id);
CREATE INDEX idx_prompt_executions_template_name ON prompt_executions (template_name);
CREATE INDEX idx_prompt_executions_status ON prompt_executions (status);
CREATE INDEX idx_prompt_executions_executed_by ON prompt_executions (executed_by);
CREATE INDEX idx_prompt_executions_created_at ON prompt_executions (created_at DESC);
CREATE INDEX idx_prompt_executions_ai_model ON prompt_executions (ai_model);
CREATE INDEX idx_prompt_executions_duration ON prompt_executions (duration_ms DESC);
CREATE INDEX idx_prompt_executions_tokens ON prompt_executions (total_tokens DESC);
CREATE INDEX idx_prompt_executions_cost ON prompt_executions (estimated_cost DESC);
CREATE INDEX idx_prompt_executions_source ON prompt_executions (execution_source);

-- Composite indexes for common queries
CREATE INDEX idx_prompt_templates_status_category ON prompt_templates (status, category);
CREATE INDEX idx_prompt_executions_template_status ON prompt_executions (template_name, status);
CREATE INDEX idx_prompt_executions_date_range ON prompt_executions (created_at, template_name);

-- Note: Triggers will be handled by JPA @PreUpdate annotations

-- Insert some default prompt templates for legal case processing
INSERT INTO prompt_templates (id, name, title, description, content, category, status, default_model,
                              parameter_definitions, created_by)
VALUES ('550e8400-e29b-41d4-a716-446655440001',
        'passport-ocr-processing',
        'Passport OCR Processing',
        'Extract structured data from passport images using OCR',
        'Extract the following information from the passport image: {{extractedText}}
    
    Please provide the following information in JSON format:
    - fullName: Complete name as shown on passport
    - passportNumber: Passport number
    - dateOfBirth: Date of birth (YYYY-MM-DD format)
    - expiryDate: Passport expiry date (YYYY-MM-DD format)
    - nationality: Country of nationality
    - issuingCountry: Country that issued the passport
    - gender: Gender (M/F)
    
    Ensure all dates are in ISO format and validate that the passport is not expired.',
        'OCR_PROCESSING',
        'ACTIVE',
        'GEMINI_PRO',
        '{"extractedText": {"name": "extractedText", "displayName": "Extracted Text", "description": "OCR extracted text from passport image", "type": "STRING", "required": true}}',
        'system'),
       ('550e8400-e29b-41d4-a716-446655440002',
        'visa-data-cleaning',
        'Visa Data Cleaning',
        'Clean and standardize visa application data',
        'Clean and standardize the following visa application data: {{rawData}}
    
    Please:
    1. Standardize date formats to YYYY-MM-DD
    2. Proper name capitalization (Title Case)
    3. Validate and format application IDs
    4. Correct visa type classifications
    5. Ensure consistent country name formats
    
    Return the cleaned data in the same structure but with standardized values.',
        'DATA_CLEANING',
        'ACTIVE',
        'GEMINI_PRO',
        '{"rawData": {"name": "rawData", "displayName": "Raw Data", "description": "Raw visa application data to be cleaned", "type": "JSON", "required": true}}',
        'system'),
       ('550e8400-e29b-41d4-a716-446655440003',
        'quality-assessment',
        'Quality Assessment',
        'Assess data quality and provide confidence scores',
        'Assess the quality of the following extracted data: {{extractedData}}
    
    Please provide:
    1. Overall confidence score (0.0 to 1.0)
    2. Field-by-field confidence scores
    3. Issues identified (missing data, formatting problems, inconsistencies)
    4. Suggestions for improvement
    5. Recommendation (ACCEPT/REVIEW/REJECT)
    
    Format the response as JSON with the structure:
    {
      "overallConfidence": 0.95,
      "fieldConfidence": {...},
      "issues": [...],
      "suggestions": [...],
      "recommendation": "ACCEPT"
    }',
        'QUALITY_ASSESSMENT',
        'ACTIVE',
        'GEMINI_PRO',
        '{"extractedData": {"name": "extractedData", "displayName": "Extracted Data", "description": "Data to assess quality for", "type": "JSON", "required": true}}',
        'system'),
       ('550e8400-e29b-41d4-a716-446655440004',
        'document-classification',
        'Document Classification',
        'Classify uploaded documents by type and category',
        'Classify the following document based on its content: {{documentContent}}
    
    Analyze the content and determine:
    1. Document type (passport, utility_bill, bank_statement, etc.)
    2. Document category (PROFILE, SUPPORTING_DOCUMENT, QUESTIONNAIRE)
    3. Confidence level (0.0 to 1.0)
    4. Key identifying features
    5. Any quality issues or concerns
    
    Return as JSON:
    {
      "documentType": "passport",
      "category": "PROFILE", 
      "confidence": 0.95,
      "identifyingFeatures": [...],
      "qualityIssues": [...]
    }',
        'CLASSIFICATION',
        'ACTIVE',
        'GEMINI_PRO',
        '{"documentContent": {"name": "documentContent", "displayName": "Document Content", "description": "Text content of document to classify", "type": "STRING", "required": true}}',
        'system');

-- Table comments:
-- prompt_templates: Stores reusable AI prompt templates for document processing workflows  
-- prompt_template_tags: Tags for categorizing and searching prompt templates
-- prompt_executions: Audit trail and results of prompt template executions 