-- Add composite index to speed up adviser-context sync lookups
CREATE INDEX IF NOT EXISTS idx_legal_cases_ws_advisor
ON legal_cases (workspace_id, advisor_member_id);

