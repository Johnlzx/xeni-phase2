ALTER TABLE conversation_messages
    ADD deleted_at TIMESTAMP;

ALTER TABLE conversation_messages
    ADD deleted BOOLEAN DEFAULT FALSE;

ALTER TABLE conversation_messages
    ADD deleted_by VARCHAR(36);
