-- =====================================================
-- Profile Schema Sections Table Creation
-- Version: 7.0
-- Purpose: Support document-type-driven schema resolution
--          to reduce LLM context size by 70-80%
-- =====================================================

-- Create profile_schema_sections table
CREATE TABLE IF NOT EXISTS legalcase.profile_schema_sections (
    id VARCHAR(36) PRIMARY KEY DEFAULT gen_random_uuid()::text,
    
    -- Basic Information
    schema_id VARCHAR(36) NOT NULL REFERENCES legalcase.profile_schemas(id) ON DELETE CASCADE,
    section_code VARCHAR(100) NOT NULL,
    section_path VARCHAR(200) NOT NULL DEFAULT '',
    description VARCHAR(500),
    
    -- Section Schema (trimmed JSON Schema for this section only)
    section_schema JSONB NOT NULL,
    
    -- Document Type Mapping
    doc_types TEXT[] NOT NULL DEFAULT '{}',
    
    -- Dependencies (uses section_code instead of UUID for portability)
    depends_on_sections TEXT[] DEFAULT '{}',
    
    -- Processing Order and Hints
    order_hint INTEGER DEFAULT 0,
    llm_hint TEXT,
    
    -- Special Markers
    is_root BOOLEAN DEFAULT false,
    
    -- Metadata
    is_active BOOLEAN DEFAULT true,
    
    -- Audit Fields
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    
    -- Constraints
    CONSTRAINT unique_schema_section_code UNIQUE(schema_id, section_code),
    CONSTRAINT unique_schema_section_path UNIQUE(schema_id, section_path),
    CONSTRAINT check_root_section CHECK (
        (is_root = true AND section_path = '' AND doc_types = '{}') OR
        (is_root = false)
    ),
    CONSTRAINT check_section_path_not_null CHECK (section_path IS NOT NULL)
);

-- Indexes for performance
CREATE INDEX idx_schema_sections_schema_id ON legalcase.profile_schema_sections(schema_id);
CREATE INDEX idx_schema_sections_doc_types ON legalcase.profile_schema_sections USING GIN(doc_types);
CREATE INDEX idx_schema_sections_active ON legalcase.profile_schema_sections(is_active) WHERE is_active = true;
CREATE INDEX idx_schema_sections_order ON legalcase.profile_schema_sections(order_hint) WHERE is_active = true;
CREATE INDEX idx_schema_sections_root ON legalcase.profile_schema_sections(is_root) WHERE is_root = true;

-- Unique constraint: only one root section per schema
CREATE UNIQUE INDEX idx_one_root_per_schema 
    ON legalcase.profile_schema_sections(schema_id) 
    WHERE is_root = true;

-- Trigger for updated_at
CREATE OR REPLACE FUNCTION legalcase.update_profile_schema_sections_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER update_profile_schema_sections_updated_at
    BEFORE UPDATE ON legalcase.profile_schema_sections
    FOR EACH ROW
    EXECUTE FUNCTION legalcase.update_profile_schema_sections_updated_at();

-- Comments
COMMENT ON TABLE legalcase.profile_schema_sections IS 'Schema sections for document-type-driven OCR processing to reduce LLM context size';
COMMENT ON COLUMN legalcase.profile_schema_sections.section_code IS 'External reference identifier (e.g., PERSONAL_DETAILS, PASSPORT)';
COMMENT ON COLUMN legalcase.profile_schema_sections.section_path IS 'Mount path in the main schema using dot notation. Empty string for root section.';
COMMENT ON COLUMN legalcase.profile_schema_sections.section_schema IS 'Trimmed JSON Schema for this section only (not full subtree)';
COMMENT ON COLUMN legalcase.profile_schema_sections.doc_types IS 'Array of document types that use this section (e.g., {PASSPORT, NATIONAL_ID})';
COMMENT ON COLUMN legalcase.profile_schema_sections.depends_on_sections IS 'Array of section_code dependencies for $ref resolution';
COMMENT ON COLUMN legalcase.profile_schema_sections.order_hint IS 'Loading order hint for topological sorting (lower = earlier)';
COMMENT ON COLUMN legalcase.profile_schema_sections.llm_hint IS 'Optional hint text for LLM prompt context';
COMMENT ON COLUMN legalcase.profile_schema_sections.is_root IS 'True if this is the root schema section (e.g., profileSchemaVisitor.json)';
