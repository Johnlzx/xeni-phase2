-- Add indexes to optimize thread and conversation message queries
-- These indexes will significantly improve performance for thread-based operations

-- Index for finding messages by threadId (fixes full table scan issue)
CREATE INDEX IF NOT EXISTS idx_conversation_messages_thread_id
    ON conversation_messages(thread_id)
    WHERE is_deleted = false;

-- Composite index for case + thread queries (common query pattern)
CREATE INDEX IF NOT EXISTS idx_conversation_messages_case_thread
    ON conversation_messages(case_id, thread_id)
    WHERE is_deleted = false;

-- Index for parent-child message relationships
CREATE INDEX IF NOT EXISTS idx_conversation_messages_parent_id
    ON conversation_messages(parent_message_id)
    WHERE is_deleted = false AND parent_message_id IS NOT NULL;

-- Composite index for case + parent queries (for sub-thread detection)
CREATE INDEX IF NOT EXISTS idx_conversation_messages_case_parent
    ON conversation_messages(case_id, parent_message_id)
    WHERE is_deleted = false;

-- Index for finding top-level messages efficiently
CREATE INDEX IF NOT EXISTS idx_conversation_messages_case_toplevel
    ON conversation_messages(case_id, created_at)
    WHERE is_deleted = false AND parent_message_id IS NULL;

-- Index for message status queries (for processing status checks)
CREATE INDEX IF NOT EXISTS idx_conversation_messages_case_status
    ON conversation_messages(case_id, status)
    WHERE is_deleted = false;

-- Index for unread message queries
CREATE INDEX IF NOT EXISTS idx_conversation_messages_case_unread
    ON conversation_messages(case_id, is_read)
    WHERE is_deleted = false AND is_read = false;

-- Comment on indexes for documentation
COMMENT ON INDEX idx_conversation_messages_thread_id IS 'Optimizes thread lookup queries and prevents full table scans';
COMMENT ON INDEX idx_conversation_messages_case_thread IS 'Optimizes combined case and thread queries';
COMMENT ON INDEX idx_conversation_messages_parent_id IS 'Optimizes parent-child message relationship queries';
COMMENT ON INDEX idx_conversation_messages_case_parent IS 'Optimizes sub-thread detection queries';
COMMENT ON INDEX idx_conversation_messages_case_toplevel IS 'Optimizes main conversation flow queries';
COMMENT ON INDEX idx_conversation_messages_case_status IS 'Optimizes message status filtering';
COMMENT ON INDEX idx_conversation_messages_case_unread IS 'Optimizes unread message queries';