-- Create page-group mapping table for 1:N relationship (a page can belong to multiple groups)
-- Primary group: isPrimary = true (the page's main classification group)
-- Secondary references: isPrimary = false (e.g., compound document references)
-- Move status: Tracks cross-group move workflow at mapping level

CREATE TABLE IF NOT EXISTS legalcase.page_group_mappings (
    id VARCHAR(36) PRIMARY KEY DEFAULT gen_random_uuid(),
    page_id VARCHAR(36) NOT NULL,
    group_id VARCHAR(36) NOT NULL,
    order_index INTEGER NOT NULL DEFAULT 0,
    is_primary BOOLEAN NOT NULL DEFAULT TRUE,
    workspace_id VARCHAR(36) NOT NULL,

    -- Move status fields for cross-group move workflow
    move_status VARCHAR(20) NOT NULL DEFAULT 'NONE',
    previous_order_index INTEGER,
    source_mapping_id VARCHAR(36),

    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_by VARCHAR(255),

    CONSTRAINT fk_pgm_page FOREIGN KEY (page_id)
        REFERENCES legalcase.document_pages(id) ON DELETE CASCADE,
    CONSTRAINT fk_pgm_group FOREIGN KEY (group_id)
        REFERENCES legalcase.document_groups(id) ON DELETE CASCADE,
    CONSTRAINT fk_pgm_source_mapping FOREIGN KEY (source_mapping_id)
        REFERENCES legalcase.page_group_mappings(id) ON DELETE SET NULL,
    CONSTRAINT uk_page_group_mapping UNIQUE (page_id, group_id)
);

-- Indexes for efficient querying
CREATE INDEX idx_pgm_page_id ON legalcase.page_group_mappings(page_id);
CREATE INDEX idx_pgm_group_id ON legalcase.page_group_mappings(group_id);
CREATE INDEX idx_pgm_group_order ON legalcase.page_group_mappings(group_id, order_index);
CREATE INDEX idx_pgm_primary ON legalcase.page_group_mappings(page_id) WHERE is_primary = true;
CREATE INDEX idx_pgm_workspace ON legalcase.page_group_mappings(workspace_id);

-- Move status indexes for pending move workflow
CREATE INDEX idx_pgm_move_status ON legalcase.page_group_mappings(group_id, move_status);
CREATE INDEX idx_pgm_source_mapping ON legalcase.page_group_mappings(source_mapping_id);
CREATE INDEX idx_pgm_pending ON legalcase.page_group_mappings(group_id) WHERE move_status = 'PENDING';

-- Migrate existing data: document_group_id FK -> PageGroupMapping rows
-- This preserves all existing page-group assignments
-- Only migrates NONE status pages (confirmed assignments)
INSERT INTO legalcase.page_group_mappings (page_id, group_id, order_index, is_primary, workspace_id, move_status, created_at, created_by)
SELECT
    dp.id,
    dp.document_group_id,
    COALESCE(dp.group_order_index, 0),
    TRUE,
    dp.workspace_id,
    dp.move_status,
    CURRENT_TIMESTAMP,
    'MIGRATION_V7_30'
FROM legalcase.document_pages dp
WHERE dp.document_group_id IS NOT NULL
  AND dp.deleted = false;

-- Add composite document fields to document_groups
ALTER TABLE legalcase.document_groups ADD COLUMN IF NOT EXISTS is_composite BOOLEAN DEFAULT FALSE;
ALTER TABLE legalcase.document_groups ADD COLUMN IF NOT EXISTS source_group_ids JSONB;

COMMENT ON TABLE legalcase.page_group_mappings IS 'Maps pages to groups, supporting 1:N (a page can belong to multiple groups). Move workflow tracked at mapping level.';
COMMENT ON COLUMN legalcase.page_group_mappings.is_primary IS 'TRUE for main classification group, FALSE for compound document references';
COMMENT ON COLUMN legalcase.page_group_mappings.order_index IS 'Position of the page within the group for merge ordering';
COMMENT ON COLUMN legalcase.page_group_mappings.move_status IS 'NONE for confirmed, PENDING for cross-group moves awaiting confirmation';
COMMENT ON COLUMN legalcase.page_group_mappings.previous_order_index IS 'Original order index before move (for round-trip detection)';
COMMENT ON COLUMN legalcase.page_group_mappings.source_mapping_id IS 'Reference to original mapping in source group (for revert)';
COMMENT ON COLUMN legalcase.document_groups.is_composite IS 'TRUE if this is a compound group referencing pages from other groups';
COMMENT ON COLUMN legalcase.document_groups.source_group_ids IS 'For composite groups: IDs of source groups whose pages are referenced';
