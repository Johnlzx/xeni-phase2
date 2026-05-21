-- Drop conversation_message_issues first (has FK to conversation_messages)
DROP TABLE IF EXISTS conversation_message_issues CASCADE;

-- Drop conversation_messages
DROP TABLE IF EXISTS conversation_messages CASCADE;
