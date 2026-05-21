-- Add conversation_type column to conversation_messages table
-- This field categorizes conversations into different types: GENERAL, ISSUE, EMAIL, VALIDATION, PROCESSING

ALTER TABLE conversation_messages
    ADD conversation_type VARCHAR(20);

-- Set default value for existing records
UPDATE conversation_messages
SET conversation_type = 'GENERAL'
WHERE conversation_type IS NULL; 