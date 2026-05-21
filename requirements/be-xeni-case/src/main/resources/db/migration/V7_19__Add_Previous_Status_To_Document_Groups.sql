-- Add previous_status and has_order_change columns to document_groups for round-trip status restoration
-- When a page moves out and comes back to the same group, we can restore the original MERGED status

ALTER TABLE legalcase.document_groups
    ADD COLUMN IF NOT EXISTS previous_status VARCHAR(50);

ALTER TABLE legalcase.document_groups
    ADD COLUMN IF NOT EXISTS has_order_change BOOLEAN DEFAULT FALSE;

COMMENT ON COLUMN legalcase.document_groups.previous_status IS 'Previous status before page moves started. Used to restore status when all pending page moves are reverted (round-trip scenario).';
COMMENT ON COLUMN legalcase.document_groups.has_order_change IS 'Whether the group has been reordered since last merge. Set to true when intra-group reorder happens.';
