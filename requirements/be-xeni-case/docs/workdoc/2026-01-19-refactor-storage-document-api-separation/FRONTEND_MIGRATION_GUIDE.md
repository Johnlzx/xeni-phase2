# Frontend Migration Guide: Storage API Changes

**Date**: 2026-01-19
**Migration Type**: Breaking Changes - Immediate Update Required

## Overview

The storage API has been refactored to separate document processing from basic file storage:
- `/v1/documents` - Document processing with page extraction, split download support
- `/v1/files` - Basic file storage (simple upload/download, no processing)

**Note**: Page thumbnails and full images are accessed via the Legal Case API (`/legalcase/cases/:caseId/document-groups`), not the Storage API.

## Breaking Changes Summary

| Old API | New API |
|---------|---------|
| `POST /v1/files` | `POST /v1/documents` |
| `POST /v2/files` (batch) | `POST /v1/documents` (single upload, batch removed) |
| `GET /v1/files/:fileId/split-info` | `GET /v1/documents/:documentId/split-info` |
| `POST /v1/files/:fileId` (download) | `POST /v1/documents/:documentId/download` |
| `POST /v1/files/:fileId?split=true&part=N` | `POST /v1/documents/:documentId/download?split=true&part=N` |

**Note**: Batch upload (`/v2/files`) is no longer supported. Use single document upload (`POST /v1/documents`) for each file.

## Migration Steps

### 1. Update API Endpoint Constants

**In `packages/service/lib/services/file.ts`:**

**Before:**
```typescript
const FileApi = {
  file: "/storage/v1/files",
  files: "/storage/v2/files",  // Remove - batch upload no longer supported
  splitInfo: "/storage/v1/files/:fileId/split-info",
};
```

**After:**
```typescript
const FileApi = {
  document: "/storage/v1/documents",
  splitInfo: "/storage/v1/documents/:documentId/split-info",
  download: "/storage/v1/documents/:documentId/download",
};
```

---

### 2. Document Upload

**Before:**
```typescript
// Single file upload
POST /api/storage/v1/files?enableCompression=true
Content-Type: multipart/form-data

file: [binary]
```

**After:**
```typescript
// Single file upload
POST /api/storage/v1/documents?enableCompression=true
Content-Type: multipart/form-data

file: [binary]
```

**Response structure remains the same** - `CloudFileResponse` with document metadata.

---

### 3. Get Split Download Info

**Before:**
```typescript
GET /api/storage/v1/files/{fileId}/split-info?maxSizeBytes=4194304
```

**After:**
```typescript
GET /api/storage/v1/documents/{documentId}/split-info?maxSizeBytes=4194304
```

---

### 4. Download Document

**Simple download:**

**Before:**
```typescript
POST /api/storage/v1/files/{fileId}
```

**After:**
```typescript
POST /api/storage/v1/documents/{documentId}/download
```

**Split download (large files):**

**Before:**
```typescript
POST /api/storage/v1/files/{fileId}?split=true&part=1&maxSizeBytes=4194304
POST /api/storage/v1/files/{fileId}?split=true&part=2&maxSizeBytes=4194304
```

**After:**
```typescript
POST /api/storage/v1/documents/{documentId}/download?split=true&part=1&maxSizeBytes=4194304
POST /api/storage/v1/documents/{documentId}/download?split=true&part=2&maxSizeBytes=4194304
```

---

## API Quick Reference

### Document Endpoints (Updated)

| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/v1/documents` | Upload single document |
| `POST` | `/v1/documents/{id}/download` | Download document (supports split) |
| `GET` | `/v1/documents/{id}/split-info` | Get PDF split info for large files |
| `DELETE` | `/v1/documents/{id}` | Delete document |

### File Endpoints (Basic Storage)

| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/v1/files` | Simple upload (no processing) |
| `POST` | `/v1/files/{id}` | Simple download |
| `DELETE` | `/v1/files/{id}` | Delete file |

## Page and Thumbnail Access

**Important**: Document pages and thumbnails are accessed through the Legal Case API, not the Storage API:

```typescript
// Pages come from document-groups response
GET /api/legalcase/cases/{caseId}/document-groups

// Response includes:
// - ISourceDocument.thumbnailUrl
// - ISourceDocument.fullImageUrl
```

The Storage API no longer handles page-level queries directly. Page information is managed by the Legal Case service.

## Data Compatibility

**No data migration required.** Existing documents are fully compatible with the new endpoints.

## Migration Checklist

- [ ] Update `FileApi.file` to `FileApi.document` → `/storage/v1/documents`
- [ ] Remove `FileApi.files` (batch upload no longer supported)
- [ ] Update `FileApi.splitInfo` path → `/storage/v1/documents/:documentId/split-info`
- [ ] Add `FileApi.download` → `/storage/v1/documents/:documentId/download`
- [ ] Update download function to use `/download` path suffix
- [ ] Rename `fileId` parameters to `documentId` where applicable
- [ ] Refactor batch upload to use single document upload in a loop
- [ ] Test upload workflow
- [ ] Test download workflow (both simple and split)

## Questions?

Contact backend team for assistance with migration.
