-- Create legal_rules table
CREATE TABLE legal_rules
(
    id               VARCHAR(36) PRIMARY KEY,
    rule_title       VARCHAR(500) NOT NULL,
    rule_description VARCHAR(2000),
    category         VARCHAR(50)  NOT NULL,
    severity         VARCHAR(50)  NOT NULL,
    applicable_countries JSONB DEFAULT '[]',
    applicable_visa_types JSONB DEFAULT '[]',
    validation_condition JSONB DEFAULT '{}',
    vector_embedding VARCHAR(2000),
    source_authority VARCHAR(200),
    source_reference VARCHAR(500),
    effective_date   DATE,
    expiration_date  DATE,
    is_active        BOOLEAN   DEFAULT true,
    priority_weight  INTEGER   DEFAULT 100,
    metadata JSONB DEFAULT '{}',
    tags JSONB DEFAULT '[]',

    -- Audit fields
    created_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by       VARCHAR(100),
    last_modified_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    last_modified_by VARCHAR(100),
    version          INTEGER   DEFAULT 0,

    -- Check constraints for enum values
    CONSTRAINT ck_legal_rule_category CHECK (
        category IN ('DOCUMENT_VALIDITY', 'MEDICAL_REQUIREMENTS', 'LANGUAGE_PROFICIENCY',
                     'FINANCIAL_REQUIREMENTS', 'EMPLOYMENT_REQUIREMENTS', 'EDUCATION_REQUIREMENTS',
                     'RELATIONSHIP_REQUIREMENTS', 'RESIDENCE_REQUIREMENTS', 'CHARACTER_REQUIREMENTS',
                     'SPECIAL_CONDITIONS')
        ),
    CONSTRAINT ck_legal_rule_severity CHECK (
        severity IN ('CRITICAL', 'WARNING', 'INFO', 'RECOMMENDATION')
        ),
    CONSTRAINT ck_legal_rule_priority CHECK (priority_weight >= 0 AND priority_weight <= 1000),
    CONSTRAINT ck_legal_rule_dates CHECK (
        effective_date IS NULL OR expiration_date IS NULL OR effective_date <= expiration_date
        )
);

-- Create legal_validation_results table
CREATE TABLE legal_validation_results
(
    id                   VARCHAR(36) PRIMARY KEY,
    profile_id           VARCHAR(36) NOT NULL,
    legal_rule_id        VARCHAR(36) NOT NULL,
    field_path           VARCHAR(500),
    validated_value JSONB,
    status               VARCHAR(50) NOT NULL,
    severity             VARCHAR(50) NOT NULL,
    category             VARCHAR(50) NOT NULL,
    message              VARCHAR(1000),
    detailed_explanation TEXT,
    confidence_score     DECIMAL(5, 4),
    recommended_actions JSONB DEFAULT '[]',
    metadata JSONB DEFAULT '{}',
    is_current           BOOLEAN   DEFAULT true,
    validated_at         TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    is_acknowledged      BOOLEAN   DEFAULT false,
    acknowledged_at      TIMESTAMP,
    acknowledged_by      VARCHAR(100),
    is_resolved          BOOLEAN   DEFAULT false,
    resolved_at          TIMESTAMP,
    resolution_method    VARCHAR(500),

    -- Audit fields
    created_at           TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by           VARCHAR(100),
    last_modified_at     TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    last_modified_by     VARCHAR(100),
    version              INTEGER   DEFAULT 0,

    -- Check constraints for enum values
    CONSTRAINT ck_validation_result_status CHECK (
        status IN ('PASSED', 'FAILED', 'WARNING', 'SKIPPED', 'ERROR')
        ),
    CONSTRAINT ck_validation_result_severity CHECK (
        severity IN ('CRITICAL', 'WARNING', 'INFO', 'RECOMMENDATION')
        ),
    CONSTRAINT ck_validation_result_category CHECK (
        category IN ('DOCUMENT_VALIDITY', 'MEDICAL_REQUIREMENTS', 'LANGUAGE_PROFICIENCY',
                     'FINANCIAL_REQUIREMENTS', 'EMPLOYMENT_REQUIREMENTS', 'EDUCATION_REQUIREMENTS',
                     'RELATIONSHIP_REQUIREMENTS', 'RESIDENCE_REQUIREMENTS', 'CHARACTER_REQUIREMENTS',
                     'SPECIAL_CONDITIONS')
        ),
    CONSTRAINT ck_validation_result_confidence CHECK (
        confidence_score IS NULL OR (confidence_score >= 0.0 AND confidence_score <= 1.0)
        ),
    CONSTRAINT ck_validation_result_acknowledged CHECK (
        (is_acknowledged = false AND acknowledged_at IS NULL AND acknowledged_by IS NULL) OR
        (is_acknowledged = true AND acknowledged_at IS NOT NULL)
        ),
    CONSTRAINT ck_validation_result_resolved CHECK (
        (is_resolved = false AND resolved_at IS NULL) OR
        (is_resolved = true AND resolved_at IS NOT NULL)
        )
);

-- Add foreign key constraints
ALTER TABLE legal_validation_results
    ADD CONSTRAINT fk_legal_validation_results_profile
        FOREIGN KEY (profile_id) REFERENCES profiles (id) ON DELETE CASCADE;

ALTER TABLE legal_validation_results
    ADD CONSTRAINT fk_legal_validation_results_legal_rule
        FOREIGN KEY (legal_rule_id) REFERENCES legal_rules (id) ON DELETE CASCADE;

-- Create indexes for performance
CREATE INDEX idx_legal_rules_category ON legal_rules (category);
CREATE INDEX idx_legal_rules_severity ON legal_rules (severity);
CREATE INDEX idx_legal_rules_active ON legal_rules (is_active);
CREATE INDEX idx_legal_rules_effective_date ON legal_rules (effective_date);
CREATE INDEX idx_legal_rules_expiration_date ON legal_rules (expiration_date);
CREATE INDEX idx_legal_rules_priority ON legal_rules (priority_weight);
CREATE INDEX idx_legal_rules_source_authority ON legal_rules (source_authority);

-- Indexes for JSONB fields using GIN indexes
CREATE INDEX idx_legal_rules_applicable_countries ON legal_rules USING GIN (applicable_countries);
CREATE INDEX idx_legal_rules_applicable_visa_types ON legal_rules USING GIN (applicable_visa_types);
CREATE INDEX idx_legal_rules_validation_condition ON legal_rules USING GIN (validation_condition);
CREATE INDEX idx_legal_rules_metadata ON legal_rules USING GIN (metadata);
CREATE INDEX idx_legal_rules_tags ON legal_rules USING GIN (tags);

-- Indexes for legal_validation_results
CREATE INDEX idx_legal_validation_results_profile_id ON legal_validation_results (profile_id);
CREATE INDEX idx_legal_validation_results_legal_rule_id ON legal_validation_results (legal_rule_id);
CREATE INDEX idx_legal_validation_results_field_path ON legal_validation_results (field_path);
CREATE INDEX idx_legal_validation_results_status ON legal_validation_results (status);
CREATE INDEX idx_legal_validation_results_severity ON legal_validation_results (severity);
CREATE INDEX idx_legal_validation_results_category ON legal_validation_results (category);
CREATE INDEX idx_legal_validation_results_is_current ON legal_validation_results (is_current);
CREATE INDEX idx_legal_validation_results_validated_at ON legal_validation_results (validated_at);
CREATE INDEX idx_legal_validation_results_is_acknowledged ON legal_validation_results (is_acknowledged);
CREATE INDEX idx_legal_validation_results_is_resolved ON legal_validation_results (is_resolved);
CREATE INDEX idx_legal_validation_results_confidence_score ON legal_validation_results (confidence_score);

-- Composite indexes for common queries
CREATE INDEX idx_legal_rules_active_effective ON legal_rules (is_active, effective_date, expiration_date);
CREATE INDEX idx_legal_rules_category_severity ON legal_rules (category, severity);
CREATE INDEX idx_legal_validation_results_profile_current ON legal_validation_results (profile_id, is_current);
CREATE INDEX idx_legal_validation_results_profile_status ON legal_validation_results (profile_id, status);
CREATE INDEX idx_legal_validation_results_profile_severity ON legal_validation_results (profile_id, severity);
CREATE INDEX idx_legal_validation_results_unresolved ON legal_validation_results (profile_id, is_resolved, severity) WHERE is_resolved = false;

-- GIN indexes for JSONB fields in legal_validation_results
CREATE INDEX idx_legal_validation_results_validated_value ON legal_validation_results USING GIN (validated_value);
CREATE INDEX idx_legal_validation_results_recommended_actions ON legal_validation_results USING GIN (recommended_actions);
CREATE INDEX idx_legal_validation_results_metadata ON legal_validation_results USING GIN (metadata);

-- Add comments for documentation
COMMENT ON TABLE legal_rules IS 'Legal rules for visa application validation stored in RAG-based system';
COMMENT ON TABLE legal_validation_results IS 'Results of legal rule validations applied to profile data';

COMMENT ON COLUMN legal_rules.rule_title IS 'Human-readable title of the legal rule';
COMMENT ON COLUMN legal_rules.rule_description IS 'Detailed description of the legal rule';
COMMENT ON COLUMN legal_rules.category IS 'Legal rule category for organization';
COMMENT ON COLUMN legal_rules.severity IS 'Severity level of rule violations';
COMMENT ON COLUMN legal_rules.applicable_countries IS 'JSON array of ISO country codes where this rule applies';
COMMENT ON COLUMN legal_rules.applicable_visa_types IS 'JSON array of visa types where this rule applies';
COMMENT ON COLUMN legal_rules.validation_condition IS 'JSON structure defining validation logic';
COMMENT ON COLUMN legal_rules.vector_embedding IS 'Vector embedding for semantic search (placeholder for future pgvector integration)';
COMMENT ON COLUMN legal_rules.source_authority IS 'Official authority that defines this rule';
COMMENT ON COLUMN legal_rules.source_reference IS 'URL or reference to official source';
COMMENT ON COLUMN legal_rules.effective_date IS 'Date when this rule becomes effective';
COMMENT ON COLUMN legal_rules.expiration_date IS 'Date when this rule expires (null = permanent)';
COMMENT ON COLUMN legal_rules.is_active IS 'Whether this rule is currently active';
COMMENT ON COLUMN legal_rules.priority_weight IS 'Priority weight for rule application (0-1000)';

COMMENT ON COLUMN legal_validation_results.profile_id IS 'Reference to the validated profile';
COMMENT ON COLUMN legal_validation_results.legal_rule_id IS 'Reference to the applied legal rule';
COMMENT ON COLUMN legal_validation_results.field_path IS 'JSON path to the validated field';
COMMENT ON COLUMN legal_validation_results.validated_value IS 'JSON representation of the validated value';
COMMENT ON COLUMN legal_validation_results.status IS 'Validation result status';
COMMENT ON COLUMN legal_validation_results.severity IS 'Severity level of validation result';
COMMENT ON COLUMN legal_validation_results.category IS 'Category of validation (denormalized from rule)';
COMMENT ON COLUMN legal_validation_results.message IS 'User-friendly validation message';
COMMENT ON COLUMN legal_validation_results.detailed_explanation IS 'Detailed explanation of validation result';
COMMENT ON COLUMN legal_validation_results.confidence_score IS 'Confidence score of validation (0.0-1.0)';
COMMENT ON COLUMN legal_validation_results.recommended_actions IS 'JSON array of recommended actions';
COMMENT ON COLUMN legal_validation_results.is_current IS 'Whether this validation result is still current';
COMMENT ON COLUMN legal_validation_results.validated_at IS 'When this validation was performed';
COMMENT ON COLUMN legal_validation_results.is_acknowledged IS 'Whether this issue has been acknowledged';
COMMENT ON COLUMN legal_validation_results.is_resolved IS 'Whether this issue has been resolved'; 