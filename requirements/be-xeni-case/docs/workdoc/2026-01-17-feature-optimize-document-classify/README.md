# Memory Optimization: Document Classification Offloading

**Branch:** `feature/optimize-document-classify`
**Created:** 2026-01-17
**Status:** Planning
**Author:** AI Assistant

---

## Overview

This task optimizes memory consumption in `be-legal-case` by:

1. **Offloading page conversion** (PDF/Word/Excel/CSV/Image → PNG) from `be-legal-case` to `be-core-storage`
2. **Using temporal URLs** instead of base64-encoded images when calling LLM for classification

### Memory Impact

| Scenario | Current | After Optimization | Reduction |
|----------|---------|-------------------|-----------|
| Page extraction (10 pages) | ~290MB | 0 MB | 100% |
| Classification batch (10 images) | ~150MB | ~10MB | 93% |
| **Total per batch** | **~440MB** | **~10MB** | **97%** |

---

## Problem Statement

Current implementation has two memory bottlenecks:

### Bottleneck 1: Page Extraction in legal-case

```
PageExtractionService.java:241-285
  - Loads full PDF into memory
  - Renders each page to BufferedImage (high resolution)
  - Converts to byte[] and stores
```

### Bottleneck 2: Base64 Encoding for LLM

```
PageLevelClassificationService.java:182-189
  - Downloads image bytes from storage
  - Base64 encodes (adds ~33% overhead)
  - Holds all batch images in heap simultaneously
```

---

## Design Documents

| Document | Description |
|----------|-------------|
| [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md) | Complete technical implementation plan |
| [DATA_MIGRATION.md](DATA_MIGRATION.md) | Data migration strategy and scripts |

---

## Architecture Change

### Before

```
┌───────────────────────────────────────────────────────────┐
│                      be-legal-case                         │
│  ┌──────────────┐   ┌─────────────────────────────────┐   │
│  │ Upload       │──▶│ PageExtractionService           │   │
│  └──────────────┘   │   PDF/Word/Excel/CSV → PNG     │   │
│                     │   (HIGH MEMORY ~290MB)          │   │
│                     └─────────────┬───────────────────┘   │
│                                   ▼                       │
│                     ┌─────────────────────────────────┐   │
│                     │ ClassificationService           │   │
│                     │   Download + Base64 encode     │   │
│                     │   (HIGH MEMORY ~150MB)          │   │
│                     └─────────────────────────────────┘   │
└───────────────────────────────────────────────────────────┘
```

### After

```
┌─────────────────────┐     ┌────────────────────────────────┐
│   be-legal-case     │     │       be-core-storage          │
│                     │     │                                │
│  Upload ────────────┼────▶│  uploadFile(                   │
│    (extractPages    │     │    extractPages=true,          │
│     =true)          │     │    dpi=150)                    │
│                     │     │    - Store original file       │
│                     │     │    - PDF/Word/Excel/CSV → PNG  │
│                     │     │    - Store page images         │
│  ◀──────────────────┼─────┤    - Return pageStorageIds     │
│                     │     │                                │
│  Classification:    │     │                                │
│  1. Get file details│     │                                │
│     with temporal   │     │                                │
│     token ──────────┼────▶│  getFileDetails(               │
│                     │     │    includeTemporalToken=true)  │
│  2. Pass URLs to    │◀────┼─── Return temporalUrl          │
│     LLM (not base64)│     │                                │
│                     │     │                                │
│  3. LLM fetches     │     │                                │
│     images ─────────┼────▶│  Serve via temporal URLs       │
└─────────────────────┘     └────────────────────────────────┘
```

---

## Implementation Phases

| Phase | Task | Duration | Status |
|-------|------|----------|--------|
| 1 | Storage Service - PageConversionService | 3-4 days | [ ] Pending |
| 2 | Legal Case - StorageClient updates | 1-2 days | [ ] Pending |
| 3 | Classification - URL-based processing | 2-3 days | [ ] Pending |
| 4 | Simplify PageExtractionService | 1 day | [ ] Pending |
| 5 | Update other consumers (GroupPreloadNode, etc.) | 1-2 days | [ ] Pending |
| 6 | Data Migration & Feature Flag Rollout | 1 day | [ ] Pending |
| 7 | Testing & Cleanup | 2-3 days | [ ] Pending |

**Total Estimate**: ~2 weeks

---

## Todo Checklist

### Phase 1: Storage Service - Page Conversion
- [ ] Add PDFBox, docx4j dependencies to be-core-storage
- [ ] Create PageConversionService interface
- [ ] Implement PageConversionServiceImpl
- [ ] Migrate PDF extraction logic from PageExtractionService
- [ ] Migrate Word conversion from WordToPdfConverter
- [ ] Migrate Excel conversion from ExcelSheetConverter
- [ ] Migrate CSV conversion logic
- [ ] Enhance uploadFile endpoint: add `extractPages`, `dpi` params
- [ ] Extend CloudFileResponse: add `pages` (List<PageInfo>) field
- [ ] Unit tests for PageConversionService

### Phase 2: Legal Case - Storage Client Updates
- [ ] Update CloudFileResponse DTO: add `pages` field
- [ ] Create PageInfo DTO
- [ ] Add uploadFileWithPageExtraction() method to StorageClient
- [ ] Integration tests for enhanced upload

### Phase 3: Classification - URL-Based Processing
- [ ] Update PageLevelClassificationService to use temporal URLs
- [ ] Update UnifiedAIExecutor.buildMediaList() to support URL-based Media
- [ ] Add feature flag for gradual rollout
- [ ] Unit tests for URL-based classification

### Phase 4: Update Other Consumers
- [ ] Update GroupPreloadNode to use URLs
- [ ] Update PreprocessingNode to use URLs
- [ ] Update any other base64 consumers

### Phase 5: Data Migration
- [ ] Create migration script for existing DocumentPages
- [ ] Backfill page conversion for existing documents
- [ ] Verify data integrity after migration

### Phase 6: Cleanup & Testing
- [ ] Remove PDFBox from be-legal-case pom.xml
- [ ] Remove docx4j from be-legal-case pom.xml
- [ ] Remove legacy conversion code from PageExtractionService
- [ ] Integration tests for full flow
- [ ] Performance/memory testing
- [ ] Documentation updates

---

## Key Files

### To Be Modified (be-legal-case)

| File | Changes |
|------|---------|
| `service/PageExtractionService.java` | Delegate to storage service, remove local conversion |
| `service/PageLevelClassificationService.java` | Use URLs instead of base64 |
| `service/ai/executor/UnifiedAIExecutor.java` | Support URL-based Media |
| `service/workflow/node/GroupPreloadNode.java` | Use URLs instead of base64 |
| `client/storage/StorageClient.java` | Add new Feign methods |

### To Be Created (be-core-storage)

| File | Description |
|------|-------------|
| `service/PageConversionService.java` | Interface for page conversion |
| `service/impl/PageConversionServiceImpl.java` | Implementation (~800 lines) |
| `dto/PageConversionResult.java` | Result DTO |
| `dto/PageConversionResponse.java` | Response DTO |

---

## Configuration

### Feature Flag (be-legal-case)

```yaml
page:
  extraction:
    use-storage-service: false  # Enable after testing
```

### New Config (be-core-storage)

```yaml
page:
  conversion:
    enabled: true
    dpi: 150
    max-concurrent: 4
```

---

## Testing Strategy

1. **Unit Tests**: Each service in isolation
2. **Integration Tests**: Feign client to storage service
3. **Memory Tests**: JVM heap monitoring during batch processing
4. **Load Tests**: 250 documents with 10 pages each

---

## Rollback Plan

1. Set `page.extraction.use-storage-service: false`
2. Legal-case uses local PageExtractionService
3. Investigate and fix storage service issues
4. Re-enable when stable

---

## Related Issues

- Memory spikes during document processing
- OOM errors with large batch uploads
- Base64 overhead in LLM requests

---

## References

- `PageExtractionService.java:241-285` - Current PDF extraction
- `PageLevelClassificationService.java:174-230` - Current classification
- `TemporalAccessTokenService.java` - Existing token service in storage
- `CloudFileResponse.temporalUrl` - Already defined field
