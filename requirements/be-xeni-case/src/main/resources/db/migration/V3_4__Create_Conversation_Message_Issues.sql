CREATE TABLE conversation_message_issues
(
    id                          VARCHAR(36) PRIMARY KEY,
    message_id                  VARCHAR(36) NOT NULL,
    case_id                     VARCHAR(36) NOT NULL,
    profile_id                  VARCHAR(36),
    document_id                 VARCHAR(36),
    document_name               VARCHAR(300),
    document_type               VARCHAR(120),
    document_key                VARCHAR(255),
    document_thread_id          VARCHAR(36),
    issue_key                   VARCHAR(255) NOT NULL,
    category                    VARCHAR(100),
    validation_result_ids       JSONB       NOT NULL,
    is_active                   BOOLEAN     NOT NULL DEFAULT TRUE,
    workspace_id                VARCHAR(36) NOT NULL,
    created_at                  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by                  VARCHAR(100),
    updated_by                  VARCHAR(100),
    deleted                     BOOLEAN              DEFAULT FALSE,
    deleted_at                  TIMESTAMP,
    deleted_by                  VARCHAR(100)
);

ALTER TABLE conversation_message_issues
    ADD CONSTRAINT fk_message_issues_message FOREIGN KEY (message_id) REFERENCES conversation_messages (id) ON DELETE CASCADE;

CREATE INDEX idx_message_issues_message ON conversation_message_issues (message_id);
CREATE INDEX idx_message_issues_document ON conversation_message_issues (document_id);
CREATE INDEX idx_message_issues_case_message ON conversation_message_issues (case_id, message_id);
CREATE INDEX idx_message_issues_workspace_deleted ON conversation_message_issues (workspace_id, deleted);

COMMENT ON TABLE conversation_message_issues IS 'Links conversation messages to grouped validation results for a specific document';
COMMENT ON COLUMN conversation_message_issues.issue_key IS 'Deterministic key combining case/document grouping';
COMMENT ON COLUMN conversation_message_issues.validation_result_ids IS 'List of validation_result IDs associated with this document issue group';
