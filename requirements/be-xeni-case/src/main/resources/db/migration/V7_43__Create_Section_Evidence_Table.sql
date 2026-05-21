-- Create section_evidence table to replace JSONB document_refs in checklist_section.
-- Each row represents a document linked as evidence to a checklist section,
-- enabling independent status updates and database-level queries.

CREATE TABLE section_evidence (
    id                VARCHAR(36) PRIMARY KEY DEFAULT gen_random_uuid()::text,
    section_id        VARCHAR(36)  NOT NULL,
    document_id       VARCHAR(255) NOT NULL,
    document_name     VARCHAR(512),
    document_type     VARCHAR(64),
    analysis_status   VARCHAR(32)  NOT NULL DEFAULT 'PENDING',
    uploaded_at       TIMESTAMP,
    analyzed_at       TIMESTAMP,
    created_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by        VARCHAR(255),
    updated_by        VARCHAR(255),
    CONSTRAINT fk_section_evidence_section FOREIGN KEY (section_id)
        REFERENCES checklist_section(id) ON DELETE CASCADE
);

CREATE INDEX idx_section_evidence_section_id ON section_evidence(section_id);
CREATE INDEX idx_section_evidence_document_id ON section_evidence(document_id);
CREATE INDEX idx_section_evidence_status ON section_evidence(section_id, analysis_status);
