ALTER TABLE legal_cases
	ADD COLUMN advisor_member_id VARCHAR(36),
	ADD COLUMN assistant_member_id VARCHAR(36);

CREATE INDEX idx_legal_cases_advisor_member ON legal_cases (advisor_member_id);
CREATE INDEX idx_legal_cases_assistant_member ON legal_cases (assistant_member_id);

COMMENT ON COLUMN legal_cases.advisor_member_id IS 'Workspace member ID for the assigned advisor';
COMMENT ON COLUMN legal_cases.assistant_member_id IS 'Workspace member ID for the assigned assistant';
