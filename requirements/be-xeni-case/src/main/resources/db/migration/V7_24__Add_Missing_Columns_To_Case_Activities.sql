-- Add missing audit columns to case_activities table
-- These columns are required by BaseLogicalDeleteEntity (deleted_at, deleted_by)
-- and BaseAuditableEntity (updated_at, updated_by)

-- Add updated_at column for tracking last modification time
ALTER TABLE case_activities
ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

-- Add updated_by column for tracking who made the last modification
ALTER TABLE case_activities
ADD COLUMN IF NOT EXISTS updated_by VARCHAR(36);

-- Add deleted_at column for soft delete timestamp
ALTER TABLE case_activities
ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP;

-- Add deleted_by column for tracking who performed the soft delete
ALTER TABLE case_activities
ADD COLUMN IF NOT EXISTS deleted_by VARCHAR(36);

COMMENT ON COLUMN case_activities.updated_at IS 'Timestamp of last modification';
COMMENT ON COLUMN case_activities.updated_by IS 'User ID who made the last modification';
COMMENT ON COLUMN case_activities.deleted_at IS 'Soft delete timestamp';
COMMENT ON COLUMN case_activities.deleted_by IS 'User ID who performed the soft delete';
