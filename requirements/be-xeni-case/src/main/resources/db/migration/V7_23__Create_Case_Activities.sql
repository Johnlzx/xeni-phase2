-- Create case_activities table for tracking all case-related activities
-- This table stores activity logs for various case events to support:
-- 1. Real-time SSE streaming for case activity updates
-- 2. Activity history and audit trail
-- 3. Processing time analytics
-- 4. History reconstruction after SSE disconnection

CREATE TABLE case_activities (
    id              VARCHAR(36) PRIMARY KEY,
    case_id         VARCHAR(36) NOT NULL,
    document_id     VARCHAR(36),              -- NULL for case-level activities
    activity_type   VARCHAR(50) NOT NULL,     -- CASE_CREATED, DOCUMENT_STATUS_CHANGED, etc.
    previous_status VARCHAR(50),              -- Previous status (for status change activities)
    current_status  VARCHAR(50),              -- Current status
    stage           VARCHAR(50),              -- Processing stage (CLASSIFICATION, OCR_PROCESSING, etc.)
    progress        INTEGER,                  -- Progress percentage (0-100)
    message         TEXT,                     -- Human-readable message
    metadata        JSONB,                    -- Additional activity data
    -- New columns for expanded activity tracking
    target_type     VARCHAR(50),              -- CASE, DOCUMENT, PROFILE, VALIDATION_ISSUE
    target_id       VARCHAR(36),              -- ID of the target resource
    actor_member_id VARCHAR(36),              -- Who performed the action
    actor_name      VARCHAR(255),             -- Display name of actor
    workspace_id    VARCHAR(36) NOT NULL,
    created_by      VARCHAR(36),
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         BOOLEAN NOT NULL DEFAULT FALSE,

    CONSTRAINT fk_ca_case_id FOREIGN KEY (case_id) REFERENCES legal_cases(id) ON DELETE CASCADE,
    CONSTRAINT fk_ca_document_id FOREIGN KEY (document_id) REFERENCES case_documents(id) ON DELETE CASCADE
);

-- Indexes for efficient querying
CREATE INDEX idx_ca_case_id ON case_activities(case_id);
CREATE INDEX idx_ca_document_id ON case_activities(document_id);
CREATE INDEX idx_ca_workspace_id ON case_activities(workspace_id);
CREATE INDEX idx_ca_activity_type ON case_activities(activity_type);
CREATE INDEX idx_ca_created_at ON case_activities(created_at);
CREATE INDEX idx_ca_target_type ON case_activities(target_type);

-- Composite index for SSE reconnection query (activities since timestamp for a case)
CREATE INDEX idx_ca_case_created ON case_activities(case_id, created_at);

COMMENT ON TABLE case_activities IS 'Activity log for case-related events, enabling SSE streaming, audit trails, and analytics';
COMMENT ON COLUMN case_activities.activity_type IS 'Activity type: CASE_CREATED, CASE_ACTIVATED, DOCUMENT_UPLOADED, DOCUMENT_STATUS_CHANGED, PROFILE_FIELD_UPDATED, VALIDATION_ISSUE_DETECTED, etc.';
COMMENT ON COLUMN case_activities.stage IS 'Processing stage: CLASSIFICATION, OCR_PROCESSING, VALIDATING, PROFILE_CONSOLIDATING';
COMMENT ON COLUMN case_activities.target_type IS 'Target resource type: CASE, DOCUMENT, PROFILE, VALIDATION_ISSUE';
