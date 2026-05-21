-- Remove foreign key constraints from conversation_messages table
-- This allows for better performance and flexibility in conversation message management

-- Remove foreign key constraint for case_id reference to legal_cases
ALTER TABLE conversation_messages
    DROP CONSTRAINT IF EXISTS fk_conversation_messages_case_id;

-- Remove foreign key constraint for parent_message_id self-reference  
ALTER TABLE conversation_messages
    DROP CONSTRAINT IF EXISTS fk_conversation_messages_parent_id;

-- Note: The columns themselves remain intact, only the foreign key constraints are removed
-- This provides better flexibility for conversation management while maintaining data integrity at application level 