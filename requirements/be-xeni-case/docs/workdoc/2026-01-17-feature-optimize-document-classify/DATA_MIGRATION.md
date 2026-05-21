# Data Migration Plan: Page Conversion Offloading

**Created**: 2026-01-17
**Status**: Planning
**Related**: [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md)

---

## Overview

This document describes the data migration strategy for transitioning from local page extraction (in `be-legal-case`) to storage-based page conversion (in `be-core-storage`).

### Migration Scope

| Data Type | Current Location | Target Location | Migration Needed |
|-----------|------------------|-----------------|------------------|
| Original documents | storage service | storage service | No change |
| Page images (PNG) | storage service | storage service | No change |
| DocumentPage entities | legal-case DB | legal-case DB | **Schema update** |
| Page conversion logic | legal-case code | storage code | Code migration |

**Key Insight**: Page images are already stored in the storage service. Only the *conversion process* is moving. Existing `DocumentPage.storageId` references remain valid.

---

## Database Schema Changes

### Existing Schema (DocumentPage)

```sql
-- Current schema in legal-case
CREATE TABLE document_page (
    id UUID PRIMARY KEY,
    case_document_id UUID NOT NULL REFERENCES case_document(id),
    storage_id VARCHAR(255) NOT NULL,      -- Points to storage service
    page_index INTEGER NOT NULL,
    width INTEGER,
    height INTEGER,
    mime_type VARCHAR(100),
    source_file_name VARCHAR(500),
    display_label VARCHAR(500),
    document_type VARCHAR(100),
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);
```

### New Fields (Optional Enhancement)

```sql
-- Migration: V7_XX__add_page_conversion_metadata.sql
ALTER TABLE document_page
    ADD COLUMN IF NOT EXISTS file_size BIGINT,
    ADD COLUMN IF NOT EXISTS conversion_source VARCHAR(50) DEFAULT 'LEGACY';

COMMENT ON COLUMN document_page.conversion_source IS
    'Indicates where page conversion happened: LEGACY (local), STORAGE_SERVICE';
```

**conversion_source values:**
- `LEGACY` - Converted by legal-case (before migration)
- `STORAGE_SERVICE` - Converted by storage service (after migration)

---

## Migration Scenarios

### Scenario 1: New Documents (Post-Migration)

**Flow:**
```
1. Document uploaded to storage service
2. Storage service converts to page images (NEW)
3. Storage service stores page images
4. Legal-case receives page storageIds
5. Legal-case creates DocumentPage entities with conversion_source='STORAGE_SERVICE'
```

**No data migration needed** - new flow handles new documents.

---

### Scenario 2: Existing Documents with Pages

**Status:** Pages already extracted and stored. **No migration needed.**

Existing `DocumentPage` records:
- `storageId` points to valid page images in storage
- Page images accessible via temporal URLs
- Only need to update `conversion_source` to 'LEGACY' (optional, for tracking)

**Optional Backfill Script:**
```sql
-- Mark existing pages as legacy-converted
UPDATE document_page
SET conversion_source = 'LEGACY'
WHERE conversion_source IS NULL;
```

---

### Scenario 3: Existing Documents WITHOUT Pages (Pending Processing)

**Status:** Original document uploaded but pages not yet extracted.

**Cases:**
1. Documents with `status = 'PENDING_CLASSIFICATION'`
2. Documents with `status = 'UPLOADED'` but no DocumentPage records
3. Failed extractions that need retry

**Migration Strategy:**

For these documents, when processing resumes:
- If `page.extraction.use-storage-service=true` → Use new storage flow
- If `page.extraction.use-storage-service=false` → Use legacy flow

**No explicit data migration needed** - feature flag controls behavior.

---

### Scenario 4: Re-processing Existing Documents

**Use Case:** User requests re-classification of existing document.

**Current Behavior:**
1. Delete existing DocumentPage records
2. Re-extract pages from original document
3. Create new DocumentPage records

**Post-Migration Behavior:**
1. Delete existing DocumentPage records
2. Call storage service to convert pages (NEW)
3. Create new DocumentPage records with `conversion_source='STORAGE_SERVICE'`

**No data migration needed** - new processing uses new flow.

---

## Storage Service Data

### Page Images Already in Storage

Page images are stored as regular files in the storage service:
- Each page is a separate file with unique `storageId`
- Files stored in cloud storage (Azure Blob / R2)
- `DocumentPage.storageId` is the reference

**Key Point:** The storage location doesn't change. Only the *conversion process* moves from legal-case to storage service.

### Temporal URL Support

Storage service already supports temporal URLs:
```java
// Existing API
GET /v1/files?fileIds=xxx,yyy&includeTemporalToken=true&tokenExpirationSeconds=3600

// Response includes
{
  "id": "xxx",
  "temporalUrl": "https://storage.example.com/api/storage/v1/files/blob/xxx?token=..."
}
```

---

## Feature Flag Rollout Strategy

### Phase 1: Development/Staging

```yaml
# application-dev.yaml / application-staging.yaml
page:
  extraction:
    use-storage-service: true
```

**Verification:**
1. Upload new documents
2. Verify pages extracted via storage service
3. Verify classification works with temporal URLs
4. Monitor memory usage

---

### Phase 2: Production Canary (10%)

```yaml
# Option A: Environment variable per instance
PAGE_EXTRACTION_USE_STORAGE_SERVICE=true  # On canary instances

# Option B: Workspace-based rollout
page:
  extraction:
    use-storage-service: false
    enabled-workspaces:
      - "workspace-123"  # Beta testers
      - "workspace-456"
```

**Monitoring:**
- Memory usage comparison
- Error rates
- Processing latency
- LLM response quality

---

### Phase 3: Full Production Rollout

```yaml
# application-prod.yaml
page:
  extraction:
    use-storage-service: true
```

**Post-Rollout:**
1. Monitor for 1 week
2. No errors → Proceed to cleanup
3. Errors → Rollback to `use-storage-service: false`

---

## Data Integrity Verification

### Pre-Migration Checks

```sql
-- Count existing documents and pages
SELECT
    COUNT(DISTINCT cd.id) as total_documents,
    COUNT(dp.id) as total_pages,
    COUNT(DISTINCT dp.storage_id) as unique_storage_ids
FROM case_document cd
LEFT JOIN document_page dp ON dp.case_document_id = cd.id;

-- Documents pending page extraction
SELECT COUNT(*)
FROM case_document
WHERE status IN ('PENDING_CLASSIFICATION', 'UPLOADED')
AND id NOT IN (SELECT DISTINCT case_document_id FROM document_page);
```

### Post-Migration Verification

```sql
-- Compare conversion sources
SELECT
    conversion_source,
    COUNT(*) as page_count,
    COUNT(DISTINCT case_document_id) as document_count
FROM document_page
GROUP BY conversion_source;

-- Verify all pages have valid storage IDs
SELECT COUNT(*)
FROM document_page
WHERE storage_id IS NULL OR storage_id = '';

-- Check for orphaned pages (document deleted but pages remain)
SELECT dp.id, dp.storage_id
FROM document_page dp
LEFT JOIN case_document cd ON dp.case_document_id = cd.id
WHERE cd.id IS NULL;
```

---

## Rollback Procedures

### Immediate Rollback (No Data Changes)

```yaml
# Set feature flag
page:
  extraction:
    use-storage-service: false
```

Legal-case resumes local page extraction. No data migration needed.

### If Storage Service Pages Need Deletion

```sql
-- Identify pages created by storage service (if tracking enabled)
SELECT storage_id
FROM document_page
WHERE conversion_source = 'STORAGE_SERVICE';

-- Delete via storage service API
-- For each storage_id:
DELETE /api/storage/v1/files/{storageId}
```

**Note:** This is rarely needed. Both conversion methods produce equivalent PNG files.

---

## Storage Cleanup (Post-Migration)

### Duplicate Detection

After migration stabilizes, check for duplicate page conversions:

```sql
-- Find documents with both LEGACY and STORAGE_SERVICE pages
SELECT case_document_id,
       COUNT(*) FILTER (WHERE conversion_source = 'LEGACY') as legacy_pages,
       COUNT(*) FILTER (WHERE conversion_source = 'STORAGE_SERVICE') as new_pages
FROM document_page
GROUP BY case_document_id
HAVING COUNT(DISTINCT conversion_source) > 1;
```

### Legacy Page Cleanup (Optional)

If document was re-processed after migration, old pages can be cleaned:

```sql
-- Find legacy pages for re-processed documents
WITH reprocessed AS (
    SELECT case_document_id
    FROM document_page
    WHERE conversion_source = 'STORAGE_SERVICE'
)
SELECT dp.id, dp.storage_id
FROM document_page dp
JOIN reprocessed r ON dp.case_document_id = r.case_document_id
WHERE dp.conversion_source = 'LEGACY';

-- Clean up storage service (call API for each)
-- Clean up database
DELETE FROM document_page
WHERE id IN (/* ids from above query */);
```

---

## Migration Timeline

| Day | Activity | Verification |
|-----|----------|--------------|
| D+0 | Deploy storage service with PageConversionService | Smoke tests pass |
| D+0 | Deploy legal-case with feature flag=false | No behavior change |
| D+1 | Enable feature flag in staging | Process test documents |
| D+2 | Enable for 10% production traffic | Monitor metrics |
| D+5 | Enable for 50% production traffic | Compare memory usage |
| D+7 | Enable for 100% production traffic | Full monitoring |
| D+14 | Remove legacy code (optional) | All tests pass |

---

## Metrics to Monitor During Migration

### Memory Metrics

```bash
# JVM heap usage - before vs after
kubectl top pods -n legal-case --containers

# GC metrics
jstat -gcutil <pid> 1000
```

### Application Metrics

```sql
-- Page extraction success rate
SELECT
    DATE(created_at) as date,
    conversion_source,
    COUNT(*) as pages_created,
    COUNT(*) FILTER (WHERE storage_id IS NOT NULL) as successful
FROM document_page
WHERE created_at > NOW() - INTERVAL '7 days'
GROUP BY DATE(created_at), conversion_source
ORDER BY date DESC;
```

### Storage Service Metrics

```bash
# API response times for upload with page extraction
curl -w "@curl-format.txt" \
  -X POST "http://storage-service/v1/files?extractPages=true&dpi=150" \
  -F "file=@document.pdf"

# Conversion duration (from logs)
grep "Page conversion completed" logs.txt | \
  awk '{print $NF}' | \
  awk '{sum+=$1; count++} END {print "avg:", sum/count, "ms"}'
```

---

## Emergency Procedures

### High Error Rate

1. Check storage service health
2. Check network connectivity between services
3. Disable feature flag: `use-storage-service=false`
4. Investigate logs
5. Re-enable after fix

### Memory Issues Persist

1. Verify feature flag is enabled
2. Check that classification uses temporal URLs (not base64)
3. Review UnifiedAIExecutor.buildMediaList() for URL preference
4. Check for base64 fallback triggers

### Storage Service Overload

1. Reduce `max-concurrent` in storage config
2. Add rate limiting on page conversion endpoint
3. Scale storage service horizontally
4. Consider queue-based conversion for large batches

---

## Appendix: Migration Scripts

### A. Schema Migration

```sql
-- V7_XX__add_page_conversion_metadata.sql
-- Run before enabling feature flag

ALTER TABLE document_page
    ADD COLUMN IF NOT EXISTS file_size BIGINT,
    ADD COLUMN IF NOT EXISTS conversion_source VARCHAR(50) DEFAULT 'LEGACY';

-- Backfill existing records
UPDATE document_page
SET conversion_source = 'LEGACY'
WHERE conversion_source IS NULL;

-- Add index for monitoring queries
CREATE INDEX IF NOT EXISTS idx_document_page_conversion_source
ON document_page(conversion_source);
```

### B. Verification Queries

```sql
-- Pre-migration baseline
SELECT
    'pre_migration' as checkpoint,
    NOW() as timestamp,
    (SELECT COUNT(*) FROM case_document) as total_documents,
    (SELECT COUNT(*) FROM document_page) as total_pages,
    (SELECT COUNT(DISTINCT case_document_id) FROM document_page) as documents_with_pages;

-- Post-migration comparison
SELECT
    'post_migration' as checkpoint,
    NOW() as timestamp,
    (SELECT COUNT(*) FROM case_document) as total_documents,
    (SELECT COUNT(*) FROM document_page) as total_pages,
    (SELECT COUNT(DISTINCT case_document_id) FROM document_page) as documents_with_pages,
    (SELECT COUNT(*) FROM document_page WHERE conversion_source = 'STORAGE_SERVICE') as new_pages;
```

### C. Rollback Script

```sql
-- If needed: Remove new columns (destructive)
-- Only run if completely reverting the feature

ALTER TABLE document_page
    DROP COLUMN IF EXISTS file_size,
    DROP COLUMN IF EXISTS conversion_source;

DROP INDEX IF EXISTS idx_document_page_conversion_source;
```

---

## Document History

| Version | Date | Author | Changes |
|---------|------|--------|---------|
| 1.0 | 2026-01-17 | Claude | Initial migration plan |
