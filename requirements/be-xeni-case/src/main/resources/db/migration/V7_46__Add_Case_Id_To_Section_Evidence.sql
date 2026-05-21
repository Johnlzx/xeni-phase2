-- Extend section_evidence to support assessment-level evidence (case_id owner).
-- section_id becomes nullable so evidence can belong to either a section or a case directly.

ALTER TABLE section_evidence ALTER COLUMN section_id DROP NOT NULL;

ALTER TABLE section_evidence ADD COLUMN case_id VARCHAR(36);

ALTER TABLE section_evidence ADD CONSTRAINT fk_evidence_case
    FOREIGN KEY (case_id) REFERENCES legal_cases(id) ON DELETE CASCADE;

-- Ensure every evidence record belongs to either a section or a case
ALTER TABLE section_evidence ADD CONSTRAINT chk_evidence_owner
    CHECK (section_id IS NOT NULL OR case_id IS NOT NULL);

CREATE INDEX idx_evidence_case_id ON section_evidence(case_id);
CREATE INDEX idx_evidence_case_status ON section_evidence(case_id, analysis_status);
