# Evidence Documents & Classification Merge Support

**Created:** 2026-01-04  
**Updated:** 2026-01-05  
**Status:** Completed  
**Author:** AI Assistant

## Overview

This task addresses two related features:

1. **Evidence Documents Support** - Support for documents that only need storage without Profile Consolidation
2. **Document Classification & Merge** - Pre-classification, user confirmation, and optional merging of same-type documents

## Problem Statement

Current system limitations:

1. **Context Loss**: 12 monthly bank statements processed separately, AI cannot see full context
2. **Forced Processing**: All documents go through full Pipeline including unnecessary Profile Consolidation
3. **No Merge Capability**: Cannot merge same-type documents before processing

## Design Documents

| Document | Description |
|----------|-------------|
| [EVIDENCE_DOCUMENTS_DESIGN.md](01-Projects/Xeni/be-xeni-case/docs/workdoc/2026-01-04-feature-evidence-document-support/EVIDENCE_DOCUMENTS_DESIGN.md) | Evidence document conceptual design |
| [CLASSIFICATION_MERGE_DESIGN.md](CLASSIFICATION_MERGE_DESIGN.md) | Complete technical design for classification, merge & evidence support |
| [MULTI_TYPE_PDF_SPLIT_DESIGN.md](MULTI_TYPE_PDF_SPLIT_DESIGN.md) | **NEW** Multi-type PDF auto-splitting (Draft) |

## UI Design Reference

| Screenshot | Description |
|------------|-------------|
| `ScreenShot_2026-01-04_231506_155.png` | Document upload and classification flow |
| `ScreenShot_2026-01-04_231528_039.png` | Classification confirmation interface |
| `ScreenShot_2026-01-04_231601_625.png` | Merge and download options |

## Key Design Decisions

| Decision | Rationale |
|----------|-----------|
| User-optional merge | Merge is optional, confirmed via UI |
| Preserve source files | Original files remain viewable and downloadable after merge |
| LLM order suggestion | AI analyzes file content to suggest merge order |
| User confirms classification | AI suggestions confirmed via UI before processing |
| DocumentType defines Evidence | Use DocumentType to determine if document is evidence-only |
| Two-phase stream | `pre_classify` -> `confirm_and_process` for user confirmation |

## Architecture

```
POST /cases/{caseId}/conversation/messages/stream
├── type: "pre_classify"          -> PreClassifyStreamHandler (NEW)
├── type: "confirm_and_process"   -> ConfirmProcessStreamHandler (NEW)
└── type: "file_processing"       -> FileProcessingStreamHandler (existing)
```

## Implementation Phases

| Phase | Task | Duration | Status |
|-------|------|----------|--------|
| 1 | Data Model (DocumentGroup + CaseDocument + Migration) | 1d | ✅ Completed |
| 2 | DocumentGroupService + Repository | 0.5d | ✅ Completed |
| 3 | PdfMergeService | 1d | ✅ Completed |
| 4 | PreClassificationService + LLM Prompt | 1.5d | ✅ Completed |
| 5 | PreClassifyStreamHandler | 1d | ✅ Completed |
| 6 | ConfirmProcessStreamHandler | 1.5d | ✅ Completed |
| 7 | Workflow Modifications (Evidence bypass) | 0.5d | ✅ Completed |
| 8 | DTO Extensions | 0.5d | ✅ Completed |
| 9 | Unit Tests | 2d | ✅ Completed |
| 10 | Documentation | 0.5d | ✅ Completed |

**Total Estimate**: ~10 days

## Todo Checklist

### Phase 1: Data Model
- [x] Create DocumentGroup entity
- [x] Add ClassificationStatus enum to CaseDocument
- [x] Add new fields to CaseDocument (documentGroup, mergeOrderIndex, etc.)
- [x] Extend DocumentStatus enum with DRAFT, MERGED
- [x] Create Flyway migration script
- [x] Create DocumentGroupRepository

### Phase 2: DocumentGroupService
- [x] Implement DocumentGroupService
- [x] Add group CRUD operations
- [x] Add status management methods

### Phase 3: PdfMergeService
- [x] Implement PDF merge using PDFBox
- [x] Handle file download from storage
- [x] Upload merged PDF to storage
- [x] Update source document references

### Phase 4: PreClassificationService
- [x] Design LLM prompt for classification
- [x] Implement lightweight classification (filename + first page)
- [x] Implement order suggestion logic
- [x] Handle unclassified documents

### Phase 5: PreClassifyStreamHandler
- [x] Implement stream handler
- [x] Add SSE events for classification progress
- [x] Create conversation message for UI

### Phase 6: ConfirmProcessStreamHandler
- [x] Implement stream handler
- [x] Add merge phase with progress events
- [x] Integrate with existing document processing
- [x] Handle evidence document flag

### Phase 7: Workflow Modifications
- [x] Modify ProfileConsolidationNode to skip evidence documents
- [x] Modify ClassificationNode to use confirmed classification

### Phase 8: DTO Extensions
- [x] Extend StreamConversationRequest
- [x] Create ClassificationConfirmationPayload
- [x] Create PreClassifyResponse DTOs

### Phase 9: Testing
- [x] Unit tests for DocumentGroupService (13 tests)
- [x] Unit tests for PdfMergeService (8 tests)
- [x] Unit tests for PreClassificationService (8 tests)
- [ ] Integration tests for stream handlers (deferred - requires Spring context)
- [ ] End-to-end flow tests (deferred - requires full environment)

### Phase 10: Documentation
- [x] Update design document with implementation notes
- [x] Update README with completion status

## Technical References

- Stream Handlers: `src/main/java/com/cosxai/legalcase/service/stream/handler/`
- Document Workflow: `src/main/java/com/cosxai/legalcase/service/workflow/node/`
- DocumentType: `src/main/java/com/cosxai/legalcase/domain/DocumentType.java`
- CaseDocument: `src/main/java/com/cosxai/legalcase/domain/CaseDocument.java`
- PDFBox usage: `src/main/java/com/cosxai/legalcase/util/PdfToImageConverter.java`
- StorageClient: `src/main/java/com/cosxai/legalcase/client/storage/StorageClient.java`

## Implementation Files

### New Files Created

| File | Description |
|------|-------------|
| `domain/DocumentGroup.java` | Document group entity for classification grouping |
| `repository/DocumentGroupRepository.java` | JPA repository for DocumentGroup |
| `service/DocumentGroupService.java` | Group CRUD and confirmation operations |
| `service/PdfMergeService.java` | PDF merge using Apache PDFBox |
| `service/PreClassificationService.java` | LLM-based document classification |
| `service/stream/handler/PreClassifyStreamHandler.java` | SSE handler for pre-classification |
| `service/stream/handler/ConfirmProcessStreamHandler.java` | SSE handler for confirm + process |
| `dto/preclassify/*.java` | DTOs for classification workflow |
| `db/migration/V7_17__*.sql` | Database migration for new tables/columns |

### Modified Files

| File | Changes |
|------|---------|
| `domain/CaseDocument.java` | Added `documentGroup`, `mergeOrderIndex`, `mergedIntoDocumentId`, `requiresConsolidation` |
| `controller/ConversationConstants.java` | Added new SSE event types |
| `dto/StreamConversationRequest.java` | Added `classificationConfirmation` field |
| `service/workflow/node/ProfileConsolidationNode.java` | Added `requiresProfileConsolidation()` filter |
| `service/workflow/node/ClassificationNode.java` | Added schema-matching-only mode |

### Test Files

| File | Tests |
|------|-------|
| `PreClassificationServiceTest.java` | 8 tests covering LLM integration, fallback, progress callback |
| `DocumentGroupServiceTest.java` | 13 tests covering CRUD, confirmation, evidence flag |
| `PdfMergeServiceTest.java` | 8 tests covering merge, upload, page counting |

## Key Implementation Details

### Pre-Classification Strategy
- Downloads first page of each PDF at 100 DPI
- Converts to image for LLM vision analysis
- Uses structured outputs (JSON schema) for guaranteed response format
- Falls back to "unclassified" if LLM call fails

### Evidence Document Handling
- `requiresConsolidation=false` flag on CaseDocument
- ProfileConsolidationNode filters out documents where `requiresProfileConsolidation()` returns false
- Set during group confirmation when `isEvidence=true`

### Merged Document Handling
- Source documents marked with `status=MERGED` and `mergedIntoDocumentId`
- Merged document has `sourceType="MERGED"`
- Original files preserved in storage for download

### SSE Event Flow
```
pre_classify:
  classification_started -> classification_progress (per doc) -> classification_complete

confirm_and_process:
  merge_started -> merge_progress (per doc) -> merge_complete
  processing_started -> processing_progress -> processing_complete
```
