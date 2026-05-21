-- Create conversation_messages table for optimized conversation queries
CREATE TABLE conversation_messages
(
    id                        VARCHAR(36) PRIMARY KEY,
    case_id                   VARCHAR(36) NOT NULL,
    event_id                  VARCHAR(36) NOT NULL,
    thread_id                 VARCHAR(36),
    message_type              VARCHAR(50) NOT NULL,
    title                     VARCHAR(500),
    content                   TEXT        NOT NULL,
    icon                      VARCHAR(50),
    status                    VARCHAR(50),
    progress                  INTEGER,
    dismissible               BOOLEAN              DEFAULT TRUE,
    requires_user_interaction BOOLEAN              DEFAULT FALSE,
    metadata JSONB,
    actions JSONB,
    created_at                TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    is_read                   BOOLEAN              DEFAULT FALSE,
    is_deleted                BOOLEAN              DEFAULT FALSE,

    CONSTRAINT fk_conversation_messages_case_id FOREIGN KEY (case_id) REFERENCES legal_cases (id) ON DELETE CASCADE
);

-- Create indexes for efficient queries
CREATE INDEX idx_conversation_messages_case_id ON conversation_messages (case_id);
CREATE INDEX idx_conversation_messages_thread_id ON conversation_messages (thread_id);
CREATE INDEX idx_conversation_messages_created_at ON conversation_messages (created_at);
CREATE INDEX idx_conversation_messages_message_type ON conversation_messages (message_type);
CREATE INDEX idx_conversation_messages_requires_interaction ON conversation_messages (requires_user_interaction);
CREATE INDEX idx_conversation_messages_is_read ON conversation_messages (is_read);
CREATE INDEX idx_conversation_messages_case_created ON conversation_messages (case_id, created_at DESC);
CREATE INDEX idx_conversation_messages_unread_interaction ON conversation_messages (case_id, requires_user_interaction, is_read); 