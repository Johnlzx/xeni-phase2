-- V7_17__Add_Document_Groups_And_Pages.sql
-- Consolidated migration for document groups and page-level management
-- (Merged from V7_17 through V7_28)

-- =============================================================================
-- Part 1: Create document_groups table
-- =============================================================================
CREATE TABLE IF NOT EXISTS legalcase.document_groups (
    id VARCHAR(36) PRIMARY KEY,
    case_id VARCHAR(36) NOT NULL REFERENCES legalcase.legal_cases(id),
    workspace_id VARCHAR(36) NOT NULL,

    -- Group identification
    group_name VARCHAR(255) NOT NULL,
    suggested_category VARCHAR(50),
    confirmed_category VARCHAR(50),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',

    -- Classification metadata
    classification_confidence DOUBLE PRECISION,
    classification_reasoning VARCHAR(1000),

    -- Merge configuration
    merge_recommended BOOLEAN DEFAULT FALSE,
    merge_reasoning VARCHAR(500),
    suggested_order JSONB,
    confirmed_order JSONB,

    -- Merged document reference
    merged_document_id VARCHAR(36),
    merged_document_storage_id VARCHAR(255),
    merged_document_filename VARCHAR(255),
    merged_document_size BIGINT,

    -- Group flags
    is_evidence_only BOOLEAN DEFAULT FALSE,
    is_unclassified BOOLEAN DEFAULT FALSE,
    total_pages INTEGER,

    -- OCR extracted data (analogous to case_documents.metadata_json)
    metadata_json TEXT,

    -- Soft delete support
    deleted BOOLEAN DEFAULT FALSE,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by VARCHAR(255),

    -- Audit columns
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    updated_by VARCHAR(255)
);

-- Indexes for document_groups
CREATE INDEX IF NOT EXISTS idx_document_groups_case_id ON legalcase.document_groups(case_id);
CREATE INDEX IF NOT EXISTS idx_document_groups_status ON legalcase.document_groups(status);
CREATE INDEX IF NOT EXISTS idx_document_groups_workspace_id ON legalcase.document_groups(workspace_id);

-- Comments for document_groups
COMMENT ON TABLE legalcase.document_groups IS 'Groups of document pages for organization, classification, and merging';
COMMENT ON COLUMN legalcase.document_groups.suggested_category IS 'AI suggested category for document organization';
COMMENT ON COLUMN legalcase.document_groups.confirmed_category IS 'User confirmed category after review or template selection';
COMMENT ON COLUMN legalcase.document_groups.merged_document_storage_id IS 'Storage ID of the merged PDF for UK gov submission';
COMMENT ON COLUMN legalcase.document_groups.merged_document_filename IS 'Filename of the merged document (e.g., BankStatements_Consolidated.pdf)';
COMMENT ON COLUMN legalcase.document_groups.is_unclassified IS 'Whether this is the Unclassified group for unknown documents';
COMMENT ON COLUMN legalcase.document_groups.metadata_json IS 'OCR extracted data as JSON string, analogous to case_documents.metadata_json';

-- =============================================================================
-- Part 2: Create document_pages table
-- =============================================================================
CREATE TABLE IF NOT EXISTS legalcase.document_pages (
    id VARCHAR(36) PRIMARY KEY,
    source_document_id VARCHAR(36) NOT NULL REFERENCES legalcase.case_documents(id) ON DELETE CASCADE,
    page_index INTEGER NOT NULL,
    storage_id VARCHAR(255) NOT NULL,
    thumbnail_storage_id VARCHAR(255),
    source_type VARCHAR(30) NOT NULL,
    document_group_id VARCHAR(36) REFERENCES legalcase.document_groups(id) ON DELETE SET NULL,
    group_order_index INTEGER,
    workspace_id VARCHAR(36) NOT NULL,

    -- Page-level classification fields
    detected_document_type VARCHAR(50),
    classification_confidence DOUBLE PRECISION,
    classification_reasoning VARCHAR(500),
    is_document_boundary BOOLEAN DEFAULT FALSE,
    detected_date VARCHAR(50),

    -- Page move status for pending confirmation workflow
    move_status VARCHAR(20) DEFAULT 'NONE' NOT NULL,
    previous_group_id VARCHAR(36),
    previous_order_index INTEGER,
    target_group_id VARCHAR(36),

    -- Soft delete support
    deleted BOOLEAN DEFAULT FALSE,
    deleted_at TIMESTAMP,
    deleted_by VARCHAR(255),

    -- Audit columns
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    updated_by VARCHAR(255)
);

-- Indexes for document_pages
CREATE INDEX IF NOT EXISTS idx_document_pages_source ON legalcase.document_pages(source_document_id);
CREATE INDEX IF NOT EXISTS idx_document_pages_group ON legalcase.document_pages(document_group_id);
CREATE INDEX IF NOT EXISTS idx_document_pages_order ON legalcase.document_pages(document_group_id, group_order_index);
CREATE INDEX IF NOT EXISTS idx_document_pages_workspace ON legalcase.document_pages(workspace_id);
CREATE INDEX IF NOT EXISTS idx_document_pages_deleted ON legalcase.document_pages(deleted);

-- Index for querying pages by detected type
CREATE INDEX IF NOT EXISTS idx_document_pages_detected_type
    ON legalcase.document_pages(detected_document_type)
    WHERE detected_document_type IS NOT NULL;

-- Index for document boundary detection queries
CREATE INDEX IF NOT EXISTS idx_document_pages_boundary
    ON legalcase.document_pages(source_document_id, is_document_boundary)
    WHERE is_document_boundary = TRUE;

-- Index for finding pages by move status (partial index for non-NONE statuses)
CREATE INDEX IF NOT EXISTS idx_document_pages_move_status
    ON legalcase.document_pages(move_status)
    WHERE move_status != 'NONE';

-- Index for finding MOVED_OUT pages by target group
CREATE INDEX IF NOT EXISTS idx_document_pages_target_group
    ON legalcase.document_pages(target_group_id)
    WHERE target_group_id IS NOT NULL;

-- Foreign keys for move tracking
ALTER TABLE legalcase.document_pages
    ADD CONSTRAINT fk_document_pages_previous_group
    FOREIGN KEY (previous_group_id) REFERENCES legalcase.document_groups(id) ON DELETE SET NULL;

ALTER TABLE legalcase.document_pages
    ADD CONSTRAINT fk_document_pages_target_group
    FOREIGN KEY (target_group_id) REFERENCES legalcase.document_groups(id) ON DELETE SET NULL;

-- Comments for document_pages
COMMENT ON TABLE legalcase.document_pages IS 'Stores individual page images extracted from multi-page documents for preview and merge';
COMMENT ON COLUMN legalcase.document_pages.source_document_id IS 'Reference to the original uploaded document';
COMMENT ON COLUMN legalcase.document_pages.page_index IS '0-indexed position in the source file';
COMMENT ON COLUMN legalcase.document_pages.storage_id IS 'Storage ID for the full-size page image';
COMMENT ON COLUMN legalcase.document_pages.thumbnail_storage_id IS 'Storage ID for the thumbnail image';
COMMENT ON COLUMN legalcase.document_pages.source_type IS 'Type of source: PDF_PAGE, WORD_PAGE, EXCEL_SHEET, STANDALONE_IMAGE';
COMMENT ON COLUMN legalcase.document_pages.group_order_index IS 'Position within the group for merge ordering';
COMMENT ON COLUMN legalcase.document_pages.detected_document_type IS 'Page-level document type from AI classification (may differ from source document for multi-type PDFs)';
COMMENT ON COLUMN legalcase.document_pages.classification_confidence IS 'AI classification confidence score (0.0-1.0)';
COMMENT ON COLUMN legalcase.document_pages.classification_reasoning IS 'AI reasoning for the classification decision';
COMMENT ON COLUMN legalcase.document_pages.is_document_boundary IS 'True if this page starts a new document within a multi-document PDF';
COMMENT ON COLUMN legalcase.document_pages.detected_date IS 'Date or period detected on the page (for ordering, e.g., "2025-01")';
COMMENT ON COLUMN legalcase.document_pages.move_status IS 'Page move status: NONE (normal), MOVED_OUT (placeholder in source), PENDING_IN (pending in target)';
COMMENT ON COLUMN legalcase.document_pages.previous_group_id IS 'Original group ID before move, used for revert';
COMMENT ON COLUMN legalcase.document_pages.previous_order_index IS 'Original order index before move, used for revert';
COMMENT ON COLUMN legalcase.document_pages.target_group_id IS 'Target group ID for MOVED_OUT pages, shows where page was moved to';
COMMENT ON COLUMN legalcase.document_pages.deleted IS 'Soft delete flag';
COMMENT ON COLUMN legalcase.document_pages.deleted_at IS 'Timestamp when the record was soft deleted';
COMMENT ON COLUMN legalcase.document_pages.deleted_by IS 'User ID who deleted the record';

-- =============================================================================
-- Part 3: Data migrations
-- =============================================================================
-- Migrate DocumentType.OTHER to ADDITIONAL_DOCUMENT
UPDATE legalcase.case_documents
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type = 'OTHER';

UPDATE legalcase.document_pages
SET detected_document_type = 'ADDITIONAL_DOCUMENT'
WHERE detected_document_type = 'OTHER';
