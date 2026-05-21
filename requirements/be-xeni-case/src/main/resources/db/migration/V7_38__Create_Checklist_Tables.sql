-- Create checklist tables for case completion tracking
-- Supports section-based progress tracking with molecule-level granularity
-- and document reference linking per section

-- =============================================================================
-- Table: case_checklist
-- Root checklist entity linked 1:1 with a legal case
-- =============================================================================
CREATE TABLE case_checklist (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    case_id              VARCHAR(255) NOT NULL UNIQUE,
    workspace_id         VARCHAR(36)  NOT NULL,
    overall_completion   DECIMAL(5,2)          DEFAULT 0,
    status               VARCHAR(32)  NOT NULL DEFAULT 'DRAFT',

    -- Audit columns
    created_at           TIMESTAMP             DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP             DEFAULT CURRENT_TIMESTAMP,
    created_by           VARCHAR(255),
    updated_by           VARCHAR(255),

    -- Soft delete columns
    deleted              BOOLEAN               DEFAULT FALSE,
    deleted_at           TIMESTAMP,
    deleted_by           VARCHAR(255),

    CONSTRAINT fk_case_checklist_case_id FOREIGN KEY (case_id) REFERENCES legal_cases(id)
);

CREATE INDEX idx_case_checklist_case_id      ON case_checklist(case_id);
CREATE INDEX idx_case_checklist_workspace_id ON case_checklist(workspace_id);

COMMENT ON TABLE case_checklist IS 'Root checklist entity per legal case, tracks overall completion and status';
COMMENT ON COLUMN case_checklist.overall_completion IS 'Aggregate completion percentage across all sections (0.00 - 100.00)';
COMMENT ON COLUMN case_checklist.status IS 'Checklist lifecycle status: DRAFT, IN_PROGRESS, COMPLETED, etc.';

-- =============================================================================
-- Table: checklist_section
-- Individual section within a checklist, tracks field-level completion
-- =============================================================================
CREATE TABLE checklist_section (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    checklist_id          UUID         NOT NULL,
    section_key           VARCHAR(64)  NOT NULL,
    section_title         VARCHAR(255) NOT NULL,
    section_order         INT          NOT NULL DEFAULT 0,
    molecules             JSONB,
    total_fields          INT                   DEFAULT 0,
    completed_fields      INT                   DEFAULT 0,
    completion_percentage DECIMAL(5,2)          DEFAULT 0,
    document_refs         JSONB,

    -- Audit columns
    created_at            TIMESTAMP             DEFAULT CURRENT_TIMESTAMP,
    updated_at            TIMESTAMP             DEFAULT CURRENT_TIMESTAMP,
    created_by            VARCHAR(255),
    updated_by            VARCHAR(255),

    CONSTRAINT uq_checklist_section_key UNIQUE (checklist_id, section_key),
    CONSTRAINT fk_checklist_section_checklist_id FOREIGN KEY (checklist_id) REFERENCES case_checklist(id) ON DELETE CASCADE
);

CREATE INDEX idx_checklist_section_checklist_id ON checklist_section(checklist_id);

COMMENT ON TABLE checklist_section IS 'Section within a case checklist, tracks per-section field completion and linked documents';
COMMENT ON COLUMN checklist_section.section_key IS 'Unique key identifying the section within a checklist (e.g. personal_details, employment_history)';
COMMENT ON COLUMN checklist_section.molecules IS 'JSONB array of molecule keys belonging to this section';
COMMENT ON COLUMN checklist_section.completion_percentage IS 'Section completion percentage (0.00 - 100.00)';
COMMENT ON COLUMN checklist_section.document_refs IS 'JSONB array of DocumentRef objects linking supporting documents to this section';
