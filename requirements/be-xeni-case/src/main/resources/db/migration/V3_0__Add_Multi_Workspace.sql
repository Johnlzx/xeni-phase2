-- =============================================================================
-- Multi-tenant support migration
-- Adds workspace_id field to all core tables for tenant isolation
-- =============================================================================

-- 1. Add workspace_id column to all core tables
-- Legal Cases
ALTER TABLE legal_cases ADD COLUMN workspace_id VARCHAR(36) NOT NULL DEFAULT 'default-workspace';

-- Case Documents  
ALTER TABLE case_documents ADD COLUMN workspace_id VARCHAR(36) NOT NULL DEFAULT 'default-workspace';

-- Profiles
ALTER TABLE profiles ADD COLUMN workspace_id VARCHAR(36) NOT NULL DEFAULT 'default-workspace';

-- Conversation Messages
ALTER TABLE conversation_messages ADD COLUMN workspace_id VARCHAR(36) NOT NULL DEFAULT 'default-workspace';

-- Legal Rules
ALTER TABLE legal_rules ADD COLUMN workspace_id VARCHAR(36) NOT NULL DEFAULT 'default-workspace';

-- Legal Validation Results
ALTER TABLE legal_validation_results ADD COLUMN workspace_id VARCHAR(36) NOT NULL DEFAULT 'default-workspace';

-- 2. Create indexes for tenant isolation and query performance
CREATE INDEX idx_legal_cases_workspace_id ON legal_cases (workspace_id);
CREATE INDEX idx_case_documents_workspace_id ON case_documents (workspace_id);
CREATE INDEX idx_profiles_workspace_id ON profiles (workspace_id);
CREATE INDEX idx_conversation_messages_workspace_id ON conversation_messages (workspace_id);
CREATE INDEX idx_legal_rules_workspace_id ON legal_rules (workspace_id);
CREATE INDEX idx_legal_validation_results_workspace_id ON legal_validation_results (workspace_id);


-- 3. Create composite indexes for optimized queries
CREATE INDEX idx_legal_cases_workspace_status ON legal_cases (workspace_id, status);
CREATE INDEX idx_legal_cases_workspace_client ON legal_cases (workspace_id, client_id);
CREATE INDEX idx_case_documents_workspace_case ON case_documents (workspace_id, case_id);
CREATE INDEX idx_case_documents_workspace_type ON case_documents (workspace_id, document_type);
CREATE INDEX idx_profiles_workspace_case ON profiles (workspace_id, case_id);
CREATE INDEX idx_conversation_messages_workspace_case ON conversation_messages (workspace_id, case_id);
CREATE INDEX idx_conversation_messages_workspace_thread ON conversation_messages (workspace_id, thread_id);
CREATE INDEX idx_legal_rules_workspace_category ON legal_rules (workspace_id, category);
CREATE INDEX idx_legal_validation_results_workspace_profile ON legal_validation_results (workspace_id, profile_id);

-- 4. Add unique constraints for tenant-scoped uniqueness
-- Update existing unique constraints to include workspace_id

-- Legal cases - ensure unique title per client per workspace  
ALTER TABLE legal_cases DROP CONSTRAINT IF EXISTS uk_legal_cases_workspace_title;
CREATE UNIQUE INDEX uk_legal_cases_workspace_title_client ON legal_cases (workspace_id, title, client_id) WHERE deleted = false;

-- Profiles - ensure one profile per case per workspace
ALTER TABLE profiles DROP CONSTRAINT IF EXISTS fk_profiles_case_id;
ALTER TABLE profiles DROP CONSTRAINT IF EXISTS uk_profiles_workspace_case;
CREATE UNIQUE INDEX uk_profiles_workspace_case ON profiles (workspace_id, case_id) WHERE deleted = false;

-- 5. Update comments for documentation
COMMENT ON COLUMN legal_cases.workspace_id IS 'Workspace ID for tenant isolation';
COMMENT ON COLUMN case_documents.workspace_id IS 'Workspace ID for tenant isolation';
COMMENT ON COLUMN profiles.workspace_id IS 'Workspace ID for tenant isolation';
COMMENT ON COLUMN conversation_messages.workspace_id IS 'Workspace ID for tenant isolation';
COMMENT ON COLUMN legal_rules.workspace_id IS 'Workspace ID for tenant isolation';
COMMENT ON COLUMN legal_validation_results.workspace_id IS 'Workspace ID for tenant isolation';
