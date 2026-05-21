-- Add profiles table for storing consolidated visa application data
CREATE TABLE profiles
(
    id                         VARCHAR(36) PRIMARY KEY,
    case_id                    VARCHAR(36) NOT NULL UNIQUE,
    profile_name               VARCHAR(255),
    profile_status             VARCHAR(50) NOT NULL DEFAULT 'EMPTY',
    completion_percentage      INTEGER              DEFAULT 0,
    profile_data JSONB,
    schema_version             VARCHAR(20)          DEFAULT '1.0',
    last_updated_from_document VARCHAR(100),
    last_consolidation_at      TIMESTAMP,
    data_quality_score         DECIMAL(3, 2),
    total_validation_issues    INTEGER              DEFAULT 0,
    critical_validation_issues INTEGER              DEFAULT 0,
    fields_populated           INTEGER              DEFAULT 0,
    fields_remaining_empty     INTEGER              DEFAULT 0,
    consolidation_summary JSONB,
    validation_summary JSONB,
    created_by                 VARCHAR(36),
    updated_by                 VARCHAR(36),
    created_at                 TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                 TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                    BOOLEAN              DEFAULT FALSE,
    deleted_at                 TIMESTAMP,
    deleted_by                 VARCHAR(36),

    CONSTRAINT fk_profiles_case_id FOREIGN KEY (case_id) REFERENCES legal_cases (id) ON DELETE CASCADE
);

-- Create indexes for profiles
CREATE INDEX idx_profiles_case_id ON profiles (case_id);
CREATE INDEX idx_profiles_status ON profiles (profile_status);
CREATE INDEX idx_profiles_completion ON profiles (completion_percentage);
CREATE INDEX idx_profiles_last_consolidation ON profiles (last_consolidation_at);
CREATE INDEX idx_profiles_quality_score ON profiles (data_quality_score);
CREATE INDEX idx_profiles_validation_issues ON profiles (total_validation_issues);
CREATE INDEX idx_profiles_critical_issues ON profiles (critical_validation_issues);
CREATE INDEX idx_profiles_fields_populated ON profiles (fields_populated);
CREATE INDEX idx_profiles_fields_empty ON profiles (fields_remaining_empty);

 