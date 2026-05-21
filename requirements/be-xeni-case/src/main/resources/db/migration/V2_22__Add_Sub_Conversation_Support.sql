-- Add sub-conversation support to conversation_messages table
-- This enables hierarchical conversation structure for issue resolution

-- Add parent message ID field for sub-conversation support
ALTER TABLE conversation_messages
    ADD COLUMN parent_message_id VARCHAR(36);

-- Add child message count field for tracking sub-messages
ALTER TABLE conversation_messages
    ADD COLUMN child_message_count INTEGER DEFAULT 0;

-- Add foreign key constraint for parent message relationship
ALTER TABLE conversation_messages
    ADD CONSTRAINT fk_conversation_messages_parent_id
        FOREIGN KEY (parent_message_id) REFERENCES conversation_messages (id) ON DELETE CASCADE;

-- Create indexes for efficient sub-conversation queries
CREATE INDEX idx_conversation_messages_parent_id ON conversation_messages (parent_message_id);
CREATE INDEX idx_conversation_messages_parent_child ON conversation_messages (parent_message_id, created_at ASC);
CREATE INDEX idx_conversation_messages_case_parent ON conversation_messages (case_id, parent_message_id);

-- Add comments for documentation
COMMENT ON COLUMN conversation_messages.parent_message_id IS 'Reference to parent message for sub-conversation support';
COMMENT ON COLUMN conversation_messages.child_message_count IS 'Number of child messages (sub-conversations) for this message'; 