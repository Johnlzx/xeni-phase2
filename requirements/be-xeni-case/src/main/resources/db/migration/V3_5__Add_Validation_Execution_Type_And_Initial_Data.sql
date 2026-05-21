-- =============================================================================
-- Add validation_execution_type to legal_rules and insert initial data
-- =============================================================================

-- 1. Add validation_execution_type column to legal_rules table
ALTER TABLE legal_rules
    ADD COLUMN validation_execution_type VARCHAR(50) NOT NULL DEFAULT 'LLM_BASED';

-- 3. Create index for validation_execution_type
CREATE INDEX idx_legal_rules_validation_execution_type ON legal_rules (validation_execution_type);

-- 4. Add comment for documentation
COMMENT ON COLUMN legal_rules.validation_execution_type IS 'How this rule should be validated (CODE_BASED, LLM_BASED, or HYBRID)';

-- 5. Insert the missing initial data for Document Content Relevance Validation
INSERT INTO legal_rules (
    id,
    rule_title,
    rule_description,
    category,
    severity,
    applicable_countries,
    applicable_visa_types,
    validation_condition,
    vector_embedding,
    source_authority,
    source_reference,
    effective_date,
    expiration_date,
    is_active,
    priority_weight,
    metadata,
    tags,
    created_at,
    created_by,
    updated_at,
    updated_by,
    version,
    workspace_id,
    validation_execution_type,
    deleted,
    deleted_at,
    deleted_by
) VALUES (
    '710e8400-e29b-41d4-a716-446655440000',
    'Document Content Relevance Validation',
    'Validates that OTHER type documents contain meaningful extracted data relevant to legal case processing. Prevents irrelevant content such as personal photos, landscape images, or non-legal documents from being processed.',
    'OTHER_DOCUMENT_VALIDATION',
    'CRITICAL',
    '["GB"]',
    '["SKILLED_WORKER"]',
    '{"exclusions": ["personal_photos", "landscape_images", "flowers", "grass", "non_document_images"], "validation_type": "document_relevance", "validation_rules": [{"rule": "extracted_data_not_empty", "severity": "CRITICAL", "description": "Document must contain meaningful extracted data"}, {"rule": "has_textual_content", "severity": "WARNING", "description": "Document should contain readable text content"}], "check_extracted_data": true, "applicable_document_types": ["OTHER"], "minimum_meaningful_fields": 1}',
    null,
    'System',
    'Internal document processing requirements',
    null,
    null,
    true,
    100,
    '{}',
    '[]',
    '2025-09-10 02:19:57.702370',
    'system',
    '2025-09-10 02:19:57.702370',
    'system',
    0,
    'default-workspace',
    'CODE_BASED',
    false,
    null,
    null
) ON CONFLICT (id) DO NOTHING;