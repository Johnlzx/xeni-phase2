-- Add missing audit fields to conversation_messages table
-- These fields are required by BaseAuditableEntity

ALTER TABLE conversation_messages
    ADD created_by VARCHAR(255);

ALTER TABLE conversation_messages
    ADD updated_by VARCHAR(255); 