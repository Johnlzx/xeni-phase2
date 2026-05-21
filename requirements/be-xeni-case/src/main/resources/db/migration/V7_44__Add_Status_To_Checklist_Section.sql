-- Add persisted status column to checklist_section for transient ANALYZING state
ALTER TABLE legalcase.checklist_section ADD COLUMN status VARCHAR(32);
