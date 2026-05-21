-- Split legacy case status into:
-- 1) main lifecycle status stored in column `status` (PRE_CREATED, PENDING_ACTIVATION, READY_TO_FILL)
-- 2) documentation workflow status stored in new column `doc_status` (DRAFT, DOCUMENTATION_IN_PROGRESS, ...)

-- 1) Add new doc_status column with a safe default
ALTER TABLE legal_cases
    ADD COLUMN IF NOT EXISTS doc_status VARCHAR(64) NOT NULL DEFAULT 'DOCUMENTATION_COMPLETE';

-- 2) Backfill doc_status from legacy status values when they match old workflow statuses
-- Note: previously the `status` column stored workflow enums like DRAFT, DOCUMENTATION_IN_PROGRESS, etc.
-- Map legacy values to the simplified two-state model
-- Anything considered mid-pipeline becomes DOCUMENTATION_IN_PROGRESS; others become DOCUMENTATION_COMPLETE
UPDATE legal_cases
SET doc_status = 'DOCUMENTATION_IN_PROGRESS'
WHERE status IN (
    'DOCUMENTATION_IN_PROGRESS',
    'REVIEW_PENDING',
    'AUTO_FILLING'
);

UPDATE legal_cases
SET doc_status = 'DOCUMENTATION_COMPLETE'
WHERE status IN (
    'DRAFT',
    'DOCUMENTATION_COMPLETE',
    'FINAL_REVIEW',
    'SUBMITTED',
    'APPROVED',
    'DENIED',
    'ON_HOLD',
    'READY_TO_FILL'
);

-- 3) Initialize main lifecycle status: mark all existing cases as READY_TO_FILL
-- Rationale: all legacy cases were created with full identity and should be listable (C & C+)
UPDATE legal_cases
SET status = 'READY_TO_FILL';

-- 4) Initialize ref_no with id for existing cases that are READY_TO_FILL and have null ref_no
-- This ensures all READY_TO_FILL cases have a valid reference number
UPDATE legal_cases
SET ref_no = id
WHERE ref_no IS NULL AND status = 'READY_TO_FILL';

-- 5) Drop default from doc_status if you prefer application-level defaults only (optional)
-- ALTER TABLE legal_cases ALTER COLUMN doc_status DROP DEFAULT;
