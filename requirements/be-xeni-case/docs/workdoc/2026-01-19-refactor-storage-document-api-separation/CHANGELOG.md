# Storage API Refactoring: Document vs File Separation

**Date**: 2026-01-19
**Author**: Claude
**Status**: Completed

## Summary

Refactored storage service API to clearly separate document processing endpoints (`/v1/documents`) from basic file storage endpoints (`/v1/files`). This provides cleaner API design and better separation of concerns.

## Changes Overview

### be-core-storage

#### StorageController (`/v1/files`) - Simplified

| Endpoint | Before | After |
|----------|--------|-------|
| `POST /v1/files` | Upload with `generateThumbnail`, `enableCompression`, `extractPages`, `dpi` params | Simple upload, only `file` param |
| `POST /v1/files/{fileId}` | Download with `split`, `part`, `maxSizeBytes` params | Simple download |
| `GET /v1/files` | Query with `includePages`, `includeTemporalToken`, `tokenExpirationSeconds` | Simple query, only `fileIds` param |
| `GET /v1/files/{fileId}/split-info` | PDF split info | **Removed** |
| `GET /v1/files/blob/**` | Download with `split`, `part`, `maxSizeBytes`, `token` params | Download with only `token` param |
| `GET /v1/files/blob/{fileName}/split-info` | PDF split info | **Removed** |

#### DocumentController (`/v1/documents`) - Full Featured

| Endpoint | Method | Description |
|----------|--------|-------------|
| `POST /v1/documents` | Upload | Upload document with page extraction |
| `GET /v1/documents` | Query | Get document details with pages and temporal URLs |
| `POST /v1/documents/{documentId}/download` | Download | Download with split support for large PDFs |
| `GET /v1/documents/{documentId}/split-info` | Split Info | Get PDF split information |
| `DELETE /v1/documents/{documentId}` | Delete | Delete single document |
| `DELETE /v1/documents` | Batch Delete | Delete multiple documents |

### be-legal-case

#### StorageClient - Updated

**Removed Methods:**
- `getFileDetailsWithTemporalToken()` - Use `getDocumentDetails()` instead
- `getFileDetailsWithPages()` - Use `getDocumentDetails()` instead

**Updated Methods:**
- `getFileDetails()` - Simplified, now only returns basic file metadata
- `getDocumentDetails()` - New method for document queries with pages and temporal URLs

#### Code Updates

Files updated to use `getDocumentDetails()`:
- `PreClassifyStreamHandler.java:251` - Document initialization
- `PreprocessingNode.java:384` - Temporal URLs for uploaded pages
- `PreprocessingNode.java:802` - Temporal URL for single image
- `PageLevelClassificationService.java:251` - Batch temporal URL fetch

## API Design Principles

### `/v1/files` - Basic File Storage
- Simple upload/download operations
- No document processing (page extraction, split download)
- Basic metadata queries

### `/v1/documents` - Document Processing
- Page extraction during upload
- Split download for large PDFs
- Temporal URLs with configurable expiration
- Full document lifecycle (CRUD)

## Migration Guide

### For Clients

1. **Simple file upload**: Continue using `POST /v1/files`
2. **Document with pages**: Use `POST /v1/documents`
3. **Query with temporal URLs**: Use `GET /v1/documents` instead of `GET /v1/files` with params
4. **Split download**: Use `POST /v1/documents/{id}/download` instead of `POST /v1/files/{id}`

### For Feign Clients

```java
// Before
storageClient.getFileDetailsWithTemporalToken(ids, true, 3600);
storageClient.getFileDetailsWithPages(ids, true, true, 3600);

// After
storageClient.getDocumentDetails(ids, false, true, 3600);  // Only temporal URLs
storageClient.getDocumentDetails(ids, true, true, 3600);   // With pages and temporal URLs
```

## Files Modified

### be-core-storage
- `src/main/java/com/cosxai/controller/StorageController.java`
- `src/main/java/com/cosxai/controller/DocumentController.java`

### be-legal-case
- `src/main/java/com/cosxai/legalcase/client/storage/StorageClient.java`
- `src/main/java/com/cosxai/legalcase/client/storage/dto/PdfPartInfo.java` (new)
- `src/main/java/com/cosxai/legalcase/client/storage/dto/PdfSplitInfoResponse.java` (new)
- `src/main/java/com/cosxai/legalcase/service/stream/handler/PreClassifyStreamHandler.java`
- `src/main/java/com/cosxai/legalcase/service/workflow/node/PreprocessingNode.java`
- `src/main/java/com/cosxai/legalcase/service/PageLevelClassificationService.java`

## StorageClient API Reference

### Document Endpoints (`/v1/documents`)

```java
// Upload document with page extraction
ResponseEntity<CloudFileResponse> uploadDocument(
    MultipartFile file, int dpi, boolean enableCompression);

// Get document details with pages and temporal URLs
ResponseEntity<List<CloudFileResponse>> getDocumentDetails(
    List<String> documentIds, boolean includePages,
    boolean includeTemporalToken, int tokenExpirationSeconds);

// Download document with split support
void downloadDocument(String documentId, HttpServletResponse response,
    boolean split, Integer part, Long maxSizeBytes);

// Get PDF split information
ResponseEntity<PdfSplitInfoResponse> getDocumentSplitInfo(
    String documentId, Long maxSizeBytes);

// Delete single document
ResponseEntity<Void> deleteDocument(String documentId);

// Delete multiple documents
ResponseEntity<Void> deleteDocuments(List<String> documentIds);
```

### File Endpoints (`/v1/files`)

```java
// Basic file upload
ResponseEntity<CloudFileResponse> uploadFile(MultipartFile file);

// Basic file details
ResponseEntity<List<CloudFileResponse>> getFileDetails(List<String> fileIds);

// Simple file download
void downloadFile(String fileId, HttpServletResponse response);

// Delete file
ResponseEntity<Void> deleteFile(String fileId);
ResponseEntity<Void> deleteFiles(List<String> fileIds);

// Pre-signed URLs
ResponseEntity<URL> generatePresignedUrl(String fileName);
ResponseEntity<URL> generatePresignedUrlById(String fileId);
```

## Breaking Changes

**This is a breaking change release.** Frontend must update immediately.

See [FRONTEND_MIGRATION_GUIDE.md](FRONTEND_MIGRATION_GUIDE.md) for detailed migration instructions.

### Removed from `/v1/files`

| Endpoint | Removed Parameters/Features |
|----------|----------------------------|
| `POST /v1/files` | `extractPages`, `dpi`, `enableCompression`, `generateThumbnail` |
| `POST /v1/files/{id}` | `split`, `part`, `maxSizeBytes` |
| `GET /v1/files` | `includePages`, `includeTemporalToken`, `tokenExpirationSeconds` |
| `GET /v1/files/{id}/split-info` | **Entire endpoint removed** |
| `GET /v1/files/blob/{name}/split-info` | **Entire endpoint removed** |
| `GET /v1/files/blob/**` | `split`, `part`, `maxSizeBytes` |

## Data Compatibility

**No data migration required.**

- Existing `CloudFile` records are fully compatible
- Page relationships (parent document → extracted pages) preserved
- Temporal URLs are generated on-the-fly, not stored
- Use `/v1/documents` endpoints to access existing documents with pages

## Testing

Both projects compile successfully after changes.

## Version History

| Version | Date | Author | Changes |
|---------|------|--------|---------|
| 1.0 | 2026-01-19 | Claude | Initial refactoring - separate document and file APIs |
| 1.1 | 2026-01-19 | Claude | Added full document API to StorageClient (download, split-info, delete) |
