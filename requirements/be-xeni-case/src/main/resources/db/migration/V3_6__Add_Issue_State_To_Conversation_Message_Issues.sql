ALTER TABLE conversation_message_issues
    ADD COLUMN status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN acknowledged_at TIMESTAMP,
    ADD COLUMN acknowledged_by VARCHAR(100),
    ADD COLUMN resolved_at TIMESTAMP,
    ADD COLUMN resolved_by VARCHAR(100),
    ADD COLUMN resolution_notes VARCHAR(1000),
    ADD COLUMN ignored_at TIMESTAMP,
    ADD COLUMN ignored_by VARCHAR(100),
    ADD COLUMN ignore_reason VARCHAR(1000);

-- optional: backfill existing rows to pending
UPDATE conversation_message_issues
   SET status = COALESCE(status, 'PENDING');
