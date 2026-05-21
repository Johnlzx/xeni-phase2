-- V5_7__Fix_Email_Document_File_Paths.sql
-- Fix file paths for email documents and update conversation message metadata

-- Step 1: Fix case_documents file_path for email documents (message/rfc822)
-- Find a valid https:// prefix from existing documents and update UUID-only paths
WITH valid_prefix AS (
    -- Find a valid file path prefix from existing documents
    SELECT DISTINCT
        SUBSTRING(file_path FROM 1 FOR POSITION('/blob/' IN file_path) + 5) as prefix
    FROM legalcase.case_documents
    WHERE file_path LIKE 'https://%/blob/%'
    LIMIT 1
)
UPDATE legalcase.case_documents cd
SET file_path = vp.prefix || cd.file_path || '.eml',
    updated_at = CURRENT_TIMESTAMP
FROM valid_prefix vp
WHERE cd.file_type = 'message/rfc822'
  AND cd.file_path ~ '^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$'  -- UUID pattern only
  AND vp.prefix IS NOT NULL;

-- Step 2: Update conversation_messages metadata to add missing 'path' field in attachments
-- This updates the JSONB metadata field for messages that have attachments without path
UPDATE legalcase.conversation_messages cm
SET metadata = jsonb_set(
    metadata,
    '{attachments}',
    (
        SELECT jsonb_agg(
            CASE
                -- If attachment already has 'path', keep it as is
                WHEN attachment ? 'path' THEN attachment
                -- Otherwise, add 'path' from case_documents
                ELSE attachment || jsonb_build_object(
                    'path',
                    COALESCE(
                        (
                            SELECT cd.file_path
                            FROM legalcase.case_documents cd
                            WHERE cd.id = (attachment->>'id')::text
                        ),
                        attachment->>'id'  -- Fallback to id if document not found
                    )
                )
            END
        )
        FROM jsonb_array_elements(metadata->'attachments') AS attachment
    )
),
updated_at = CURRENT_TIMESTAMP
WHERE metadata ? 'attachments'
  AND metadata->'attachments' IS NOT NULL
  AND jsonb_typeof(metadata->'attachments') = 'array'
  AND EXISTS (
      -- Only update if there are attachments without 'path' field
      SELECT 1
      FROM jsonb_array_elements(metadata->'attachments') AS attachment
      WHERE NOT (attachment ? 'path')
  );