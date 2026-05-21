# Implementation Plan: Memory Optimization via Page Conversion Offloading

## Version: 1.0.0-memory-optimization
**Created**: 2026-01-17
**Status**: Planning
**Priority**: High

---

## Executive Summary

This version optimizes memory consumption in the `be-legal-case` service by:
1. **Offloading page conversion** (PDF/Word/Excel/CSV/Image → PNG images) to `be-core-storage`
2. **Using temporal URLs** instead of base64-encoded images when calling LLM

### Expected Memory Reduction

| Component | Current | After Optimization |
|-----------|---------|-------------------|
| Page extraction (10 pages) | ~290MB peak | 0 MB (in storage) |
| Classification batch (10 images) | ~150MB (base64 in heap) | ~10MB (URL refs only) |
| **Total reduction** | **~440MB** | **~10MB** |

---

## Current Architecture

```
┌─────────────────────────────────────────────────────────────────────────┐
│                            be-legal-case                                 │
├─────────────────────────────────────────────────────────────────────────┤
│                                                                          │
│  ┌──────────────────┐    ┌───────────────────────────────┐              │
│  │  Document Upload │───▶│   PageExtractionService       │              │
│  └──────────────────┘    │   - PDF → PNG (PDFBox)        │              │
│                          │   - DOCX → PDF → PNG          │              │
│                          │   - XLSX → PNG sheets         │ ◀── HIGH MEM│
│                          │   - CSV → PNG tables          │              │
│                          │   - Image normalization       │              │
│                          └──────────────┬────────────────┘              │
│                                         │                               │
│                                         ▼                               │
│  ┌───────────────────────────────────────────────────────┐              │
│  │           PageLevelClassificationService               │              │
│  │   ┌─────────────────────────────────────────────┐      │              │
│  │   │  for each page:                             │      │              │
│  │   │    1. Download bytes from storage           │      │              │
│  │   │    2. Base64.encode() ◀── MEMORY SPIKE     │      │              │
│  │   │    3. Add to FileAttachmentDTO.contentBase64│      │              │
│  │   └─────────────────────────────────────────────┘      │              │
│  │                         │                               │              │
│  │                         ▼                               │              │
│  │   ┌─────────────────────────────────────────────┐      │              │
│  │   │  UnifiedAIExecutor.buildMediaList()         │      │              │
│  │   │    - Decode base64 → byte[]                 │      │              │
│  │   │    - Create ByteArrayResource              │      │              │
│  │   │    - Build Media objects                   │ ◀── HIGH MEM      │
│  │   └─────────────────────────────────────────────┘      │              │
│  └───────────────────────────────────────────────────────┘              │
│                                                                          │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## Target Architecture

```
┌──────────────────────────┐         ┌──────────────────────────────────────┐
│     be-legal-case        │         │          be-core-storage              │
├──────────────────────────┤         ├──────────────────────────────────────┤
│                          │         │                                       │
│  Document Upload ────────┼────────▶│  uploadFile(extractPages=true)        │
│    (extractPages=true)   │         │     - Store original file             │
│                          │         │     - PageConversionService (NEW)     │
│                          │         │       - PDF → PNG pages               │
│                          │         │       - DOCX → PNG pages              │
│                          │         │       - XLSX → PNG sheets             │
│                          │         │       - CSV → PNG tables              │
│                          │         │     - Store page images               │
│  ◀───────────────────────┼─────────┤     - Return CloudFileResponse with   │
│                          │         │       pageStorageIds list             │
│                          │         │                                       │
│  Classification:         │         │                                       │
│  1. Get file details     │         │                                       │
│     with temporalToken ──┼────────▶│  getFileDetails(includeTemporalToken) │
│                          │         │  - Uses existing API                  │
│  2. Build request with   │◀────────┼── Return CloudFileResponse.temporalUrl│
│     URLs (not base64)    │         │                                       │
│                          │         │                                       │
│  3. LLM fetches images   │         │                                       │
│     directly from URLs ──┼────────▶│  Serve images via temporal URLs       │
│                          │         │                                       │
└──────────────────────────┘         └──────────────────────────────────────┘
```

---

## Existing Infrastructure (No Changes Needed)

### StorageClient Already Supports Temporal URLs

```java
// StorageClient.java - EXISTING METHOD (line 33-37)
@GetMapping("/v1/files")
ResponseEntity<List<CloudFileResponse>> getFileDetailsWithTemporalToken(
    @RequestParam List<String> fileIds,
    @RequestParam(value = "includeTemporalToken", defaultValue = "false") boolean includeTemporalToken,
    @RequestParam(value = "tokenExpirationSeconds", defaultValue = "3600") int tokenExpirationSeconds);
```

### CloudFileResponse Already Has temporalUrl

```java
// CloudFileResponse.java - EXISTING FIELD (line 48-49)
@Schema(description = "Temporal download URL with embedded access token (null if not requested)")
private String temporalUrl;
```

### FileAttachmentDTO Already Has url Field

```java
// FileAttachmentDTO.java - EXISTING FIELD (line 35)
private String url; // For file access URL if stored externally
```

---

## Implementation Tasks

### Phase 1: Storage Service - Page Conversion (be-core-storage)

#### Task 1.1: Create PageConversionService

**New Files:**
- `be-core-storage/src/main/java/com/cosxai/service/PageConversionService.java`
- `be-core-storage/src/main/java/com/cosxai/service/impl/PageConversionServiceImpl.java`
- `be-core-storage/src/main/java/com/cosxai/dto/PageConversionResult.java`
- `be-core-storage/src/main/java/com/cosxai/dto/PageConversionOptions.java`
- `be-core-storage/src/main/java/com/cosxai/dto/PageConversionResponse.java`

**Dependencies to Add (pom.xml):**
```xml
<!-- PDF Processing -->
<dependency>
    <groupId>org.apache.pdfbox</groupId>
    <artifactId>pdfbox</artifactId>
    <version>3.0.3</version>
</dependency>

<!-- Word to PDF -->
<dependency>
    <groupId>org.docx4j</groupId>
    <artifactId>docx4j-JAXB-ReferenceImpl</artifactId>
    <version>11.5.0</version>
</dependency>

<!-- Excel rendering (Apache POI already present) -->
```

**Interface (Internal Service - called by StorageService during upload):**
```java
public interface PageConversionService {
    /**
     * Convert a document to page images and store them.
     * Called internally by StorageService when extractPages=true.
     *
     * @param cloudFile The uploaded CloudFile entity
     * @param dpi Resolution for page images
     * @return List of PageInfo with storage IDs
     */
    List<PageInfo> convertAndStore(CloudFile cloudFile, int dpi);
}
```

**DTOs:**
```java
@Data
@Builder
public class PageInfo {
    private String storageId;      // Storage ID of page image
    private int pageIndex;         // 0-based page index
    private int width;
    private int height;
}

@Data
@Builder
public class UploadOptions {
    @Builder.Default
    private boolean extractPages = false;
    @Builder.Default
    private int dpi = 150;
}
```

**Migrate Logic From:**
| Source File (be-legal-case) | Lines | Target |
|----------------------------|-------|--------|
| `PageExtractionService.java` | 241-285 | PDF streaming extraction |
| `util/WordToPdfConverter.java` | All | Word to PDF conversion |
| `util/ExcelSheetConverter.java` | All | Excel sheet rendering |
| `PageExtractionService.java` | 368-418 | CSV to paginated tables |
| `PageExtractionService.java` | 492-534 | Email (EML) extraction |

---

#### Task 1.2: Enhance Upload Endpoint with Page Extraction

**Modified Files:**
- `be-core-storage/src/main/java/com/cosxai/controller/FileController.java`
- `be-core-storage/src/main/java/com/cosxai/service/StorageService.java`
- `be-core-storage/src/main/java/com/cosxai/dto/CloudFileResponse.java`

**Enhance Existing Upload Endpoint:**
```java
@PostMapping(value = "/v1/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
@Operation(summary = "Upload file with optional page extraction")
public ResponseEntity<CloudFileResponse> uploadFile(
    @RequestPart("file") MultipartFile file,
    @RequestParam(value = "extractPages", defaultValue = "false") boolean extractPages,
    @RequestParam(value = "dpi", defaultValue = "150") int dpi
) {
    CloudFileResponse response = storageService.uploadFileWithOptions(
        file,
        UploadOptions.builder()
            .extractPages(extractPages)
            .dpi(dpi)
            .build()
    );
    return ResponseEntity.ok(response);
}
```

**Extend CloudFileResponse:**
```java
@Data
@Builder
public class CloudFileResponse {
    // Existing fields...
    private String id;
    private String originalName;
    private String storageName;
    private Integer pageCount;
    private String temporalUrl;

    // NEW: Page extraction results
    @Schema(description = "List of page storage IDs (null if extractPages=false)")
    private List<PageInfo> pages;
}

@Data
@Builder
public class PageInfo {
    private String storageId;    // Storage ID of page image
    private int pageIndex;       // 0-based page index
    private int width;
    private int height;
}
```

**Service Enhancement:**
```java
public CloudFileResponse uploadFileWithOptions(MultipartFile file, UploadOptions options) {
    // 1. Store original file
    CloudFile cloudFile = saveFile(file);

    // 2. Extract pages if requested
    List<PageInfo> pages = null;
    if (options.isExtractPages()) {
        pages = pageConversionService.convertAndStore(cloudFile, options.getDpi());
    }

    // 3. Build response
    return CloudFileResponse.builder()
        .id(cloudFile.getId())
        .originalName(cloudFile.getOriginalName())
        .pageCount(cloudFile.getPageCount())
        .pages(pages)  // NEW
        .build();
}
```

---

### Phase 2: Legal Case Service - Client Updates (be-legal-case)

#### Task 2.1: Update CloudFileResponse DTO

**Modified Files:**
- `be-legal-case/src/main/java/com/cosxai/legalcase/client/storage/dto/CloudFileResponse.java`

```java
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CloudFileResponse {
    // Existing fields...
    private String id;
    private String originalName;
    private Integer pageCount;
    private String temporalUrl;

    // NEW: Page extraction results
    private List<PageInfo> pages;
}

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageInfo {
    private String storageId;
    private int pageIndex;
    private int width;
    private int height;
}
```

#### Task 2.2: Update StorageClient Interface

**Modified Files:**
- `be-legal-case/src/main/java/com/cosxai/legalcase/client/storage/StorageClient.java`

**Add Overloaded Upload Method:**
```java
/**
 * Upload file with page extraction (offloads conversion to storage service).
 */
@PostMapping(value = "/v1/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
ResponseEntity<CloudFileResponse> uploadFileWithPageExtraction(
    @RequestPart("file") MultipartFile file,
    @RequestParam(value = "extractPages", defaultValue = "true") boolean extractPages,
    @RequestParam(value = "dpi", defaultValue = "150") int dpi
);
```

---

### Phase 3: Classification Service - URL-Based Processing

#### Task 3.1: Update PageLevelClassificationService

**Modified Files:**
- `be-legal-case/src/main/java/com/cosxai/legalcase/service/PageLevelClassificationService.java`

**Current Code (lines 174-209):**
```java
private List<PageClassificationResult> classifyBatch(List<DocumentPage> pages, ...) {
    List<FileAttachmentDTO> attachments = new ArrayList<>();

    for (DocumentPage page : pages) {
        // CURRENT: Download and base64 encode (HIGH MEMORY)
        byte[] imageBytes = storageFileDownloader.downloadFileAsBytes(page.getStorageId());
        String base64Content = Base64.getEncoder().encodeToString(imageBytes);

        attachments.add(FileAttachmentDTO.builder()
            .contentBase64(base64Content)  // ← MEMORY SPIKE
            .build());
    }
}
```

**Optimized Code:**
```java
private List<PageClassificationResult> classifyBatch(List<DocumentPage> pages, ...) {
    List<FileAttachmentDTO> attachments = new ArrayList<>();

    // Get temporal URLs for all pages in batch (single API call)
    List<String> storageIds = pages.stream()
        .map(DocumentPage::getStorageId)
        .toList();

    // Use existing getFileDetailsWithTemporalToken API
    List<CloudFileResponse> fileDetails = storageClient.getFileDetailsWithTemporalToken(
        storageIds,
        true,  // includeTemporalToken
        3600   // 1 hour expiration
    ).getBody();

    // Build map for quick lookup
    Map<String, String> temporalUrlMap = fileDetails.stream()
        .collect(Collectors.toMap(CloudFileResponse::getId, CloudFileResponse::getTemporalUrl));

    for (DocumentPage page : pages) {
        String temporalUrl = temporalUrlMap.get(page.getStorageId());

        attachments.add(FileAttachmentDTO.builder()
            .id(page.getId())
            .name(page.getDisplayLabel())
            .type("image/png")
            .url(temporalUrl)        // ← LOW MEMORY - just URL string
            .contentBase64(null)     // Not used
            .pageIndex(page.getPageIndex())
            .build());
    }
    // ... rest of method
}
```

---

#### Task 3.2: Update UnifiedAIExecutor to Support URLs

**Modified Files:**
- `be-legal-case/src/main/java/com/cosxai/legalcase/service/ai/executor/UnifiedAIExecutor.java`

**Current Code (lines 651-671):**
```java
private List<Media> buildMediaList(List<FileAttachmentDTO> attachments) {
    List<Media> mediaList = new ArrayList<>();

    for (FileAttachmentDTO attachment : attachments) {
        if (attachment.getType() != null && attachment.getType().startsWith("image/")) {
            if (attachment.getContentBase64() != null) {
                byte[] imageBytes = Base64.getDecoder().decode(attachment.getContentBase64());
                ByteArrayResource imageResource = new ByteArrayResource(imageBytes);
                Media media = new Media(MimeTypeUtils.parseMimeType(attachment.getType()), imageResource);
                mediaList.add(media);
            }
        }
    }
    return mediaList;
}
```

**Optimized Code:**
```java
private List<Media> buildMediaList(List<FileAttachmentDTO> attachments) {
    List<Media> mediaList = new ArrayList<>();

    for (FileAttachmentDTO attachment : attachments) {
        if (attachment.getType() != null && attachment.getType().startsWith("image/")) {
            Media media = null;

            // PREFER URL-based (low memory) - NEW
            if (attachment.getUrl() != null && !attachment.getUrl().isEmpty()) {
                try {
                    URI imageUri = URI.create(attachment.getUrl());
                    media = new Media(
                        MimeTypeUtils.parseMimeType(attachment.getType()),
                        imageUri
                    );
                    log.debug("Created URL-based media for: {}", attachment.getName());
                } catch (Exception e) {
                    log.warn("Failed to create URL-based media for {}: {}",
                        attachment.getName(), e.getMessage());
                }
            }
            // Fallback to base64 (legacy support)
            else if (attachment.getContentBase64() != null) {
                try {
                    byte[] imageBytes = Base64.getDecoder().decode(attachment.getContentBase64());
                    ByteArrayResource imageResource = new ByteArrayResource(imageBytes);
                    media = new Media(
                        MimeTypeUtils.parseMimeType(attachment.getType()),
                        imageResource
                    );
                } catch (Exception e) {
                    log.warn("Failed to process base64 image {}: {}",
                        attachment.getName(), e.getMessage());
                }
            }

            if (media != null) {
                mediaList.add(media);
            }
        }
    }
    return mediaList;
}
```

---

### Phase 4: Simplify PageExtractionService

#### Task 4.1: Delegate to Storage Service

**Modified Files:**
- `be-legal-case/src/main/java/com/cosxai/legalcase/service/PageExtractionService.java`

**Changes:**
1. Remove local PDF/Word/Excel/CSV conversion logic (~1000 lines)
2. Delegate to storage service via StorageClient
3. Keep feature flag for gradual rollout

```java
@Service
@Slf4j
public class PageExtractionService {

    @Value("${page.extraction.use-storage-service:false}")
    private boolean useStorageService;

    private final StorageClient storageClient;
    private final DocumentPageRepository documentPageRepository;

    /**
     * Extract pages from document.
     * When useStorageService=true, delegates to storage service.
     * Otherwise, uses local extraction (legacy).
     */
    public List<DocumentPage> extractAndStorePages(CaseDocument document) {
        if (useStorageService) {
            return extractViaStorageService(document);
        } else {
            return extractLocally(document);  // Legacy path
        }
    }

    /**
     * When useStorageService=true, pages are already extracted during upload.
     * This method retrieves the page info from CloudFileResponse.pages
     * which was returned when file was uploaded with extractPages=true.
     */
    private List<DocumentPage> extractViaStorageService(CaseDocument document) {
        // Pages were extracted during upload - retrieve from CloudFileResponse
        CloudFileResponse fileResponse = storageClient.getFileDetails(
            List.of(document.getStorageId())
        ).getBody().get(0);

        if (fileResponse.getPages() == null || fileResponse.getPages().isEmpty()) {
            throw new IllegalStateException(
                "No pages found for document: " + document.getId() +
                ". Was file uploaded with extractPages=true?");
        }

        // Create DocumentPage entities from pre-extracted pages
        List<DocumentPage> pages = new ArrayList<>();
        for (PageInfo pageInfo : fileResponse.getPages()) {
            DocumentPage page = DocumentPage.builder()
                .caseDocument(document)
                .storageId(pageInfo.getStorageId())
                .pageIndex(pageInfo.getPageIndex())
                .width(pageInfo.getWidth())
                .height(pageInfo.getHeight())
                .mimeType("image/png")
                .sourceFileName(document.getOriginalFilename())
                .build();
            pages.add(page);
        }

        return documentPageRepository.saveAll(pages);
    }

    // Legacy method - keep for rollback
    private List<DocumentPage> extractLocally(CaseDocument document) {
        // ... existing implementation
    }
}
```

---

### Phase 5: Update Other Consumers

#### Task 5.1: Update GroupPreloadNode

**Modified Files:**
- `be-legal-case/src/main/java/com/cosxai/legalcase/service/workflow/node/GroupPreloadNode.java`

**Current Code (lines 142-170):**
```java
private FileAttachmentDTO loadPageAsAttachment(DocumentPage page, int orderIndex) {
    byte[] imageBytes = storageFileDownloader.downloadFileAsBytes(page.getStorageId());
    String base64Content = Base64.getEncoder().encodeToString(imageBytes);

    return FileAttachmentDTO.builder()
        .contentBase64(base64Content)  // ← HIGH MEMORY
        .build();
}
```

**Optimized Code:**
```java
private FileAttachmentDTO loadPageAsAttachment(DocumentPage page, int orderIndex,
                                                Map<String, String> temporalUrlMap) {
    String temporalUrl = temporalUrlMap.get(page.getStorageId());

    return FileAttachmentDTO.builder()
        .id(page.getId())
        .name(page.getDisplayLabel())
        .type("image/png")
        .url(temporalUrl)           // ← LOW MEMORY
        .contentBase64(null)
        .pageIndex(page.getPageIndex())
        .build();
}
```

---

### Phase 6: Cleanup and Testing

#### Task 6.1: Remove Unused Dependencies (After Full Rollout)

**Modified Files:**
- `be-legal-case/pom.xml`

**Dependencies to Remove:**
```xml
<!-- Remove after confirming storage service handles all conversions -->
<dependency>
    <groupId>org.apache.pdfbox</groupId>
    <artifactId>pdfbox</artifactId>
    <!-- REMOVE -->
</dependency>

<dependency>
    <groupId>org.docx4j</groupId>
    <artifactId>docx4j-JAXB-ReferenceImpl</artifactId>
    <!-- REMOVE -->
</dependency>
```

**Note:** Keep dependencies during transition period. Remove only after:
- Feature flag enabled in production
- Monitoring confirms no issues
- Legacy code path no longer used

---

## Configuration

### New Properties (be-legal-case)

```yaml
# application.yaml
page:
  extraction:
    use-storage-service: false  # Enable after testing
    dpi: 150
    format: png

storage:
  temporal-token:
    expiration-seconds: 3600   # 1 hour for LLM processing
```

### New Properties (be-core-storage)

```yaml
# application.yaml
page:
  conversion:
    enabled: true
    max-concurrent: 4          # Parallel page processing
    streaming-mode: true       # Process one page at a time
    cleanup-temp-files: true
    default-dpi: 150
```

---

## Files Modified Summary

### be-core-storage (New/Modified)

| File | Action | Description |
|------|--------|-------------|
| `pom.xml` | Modified | Add PDFBox, docx4j dependencies |
| `PageConversionService.java` | New | Interface for page conversion |
| `PageConversionServiceImpl.java` | New | Implementation (~800 lines) |
| `dto/PageInfo.java` | New | Page info DTO |
| `dto/UploadOptions.java` | New | Upload options DTO |
| `dto/CloudFileResponse.java` | Modified | Add `pages` field |
| `service/StorageService.java` | Modified | Add `uploadFileWithOptions()` |
| `controller/FileController.java` | Modified | Add `extractPages`, `dpi` params |

### be-legal-case (Modified)

| File | Action | Description |
|------|--------|-------------|
| `client/storage/dto/CloudFileResponse.java` | Modified | Add `pages` field |
| `client/storage/dto/PageInfo.java` | New | Page info DTO |
| `client/storage/StorageClient.java` | Modified | Add upload with extractPages |
| `service/PageExtractionService.java` | Modified | Delegate to storage, add feature flag |
| `service/PageLevelClassificationService.java` | Modified | Use temporal URLs |
| `service/ai/executor/UnifiedAIExecutor.java` | Modified | Support URL-based Media |
| `service/workflow/node/GroupPreloadNode.java` | Modified | Use temporal URLs |

---

## Migration Strategy

### Step 1: Parallel Implementation (Week 1-2)
- Implement PageConversionService in storage
- Keep existing PageExtractionService in legal-case
- Add feature flag: `page.extraction.use-storage-service=false`

### Step 2: Gradual Rollout (Week 3)
- Enable for new uploads: `page.extraction.use-storage-service=true`
- Monitor memory metrics and error rates
- A/B test between old and new paths

### Step 3: Full Migration (Week 4)
- Enable for all workspaces
- Monitor for 1 week
- Remove legacy code and dependencies

---

## Rollback Plan

If issues arise:
1. Set `page.extraction.use-storage-service=false`
2. Legal-case uses local PageExtractionService
3. Investigate and fix storage service issues
4. Re-enable when fixed

---

## Risk Assessment

| Risk | Probability | Impact | Mitigation |
|------|-------------|--------|------------|
| LLM provider doesn't support URLs | Low | High | OpenAI/Anthropic/Gemini all support URLs; test before migration |
| Network latency between services | Medium | Medium | Services are co-located; monitor latency |
| Temporal URL expiration during processing | Low | Medium | Use 1-hour expiration; retry with new token |
| Storage service overload | Medium | Medium | Add rate limiting; horizontal scaling |

---

## Success Criteria

1. Memory consumption reduced by >80% during page extraction
2. Memory consumption reduced by >90% during classification
3. No increase in end-to-end processing time
4. All existing tests pass
5. New integration tests pass
6. Zero data loss during migration

---

## Timeline Estimate

| Phase | Duration |
|-------|----------|
| Phase 1: Storage Service | 3-4 days |
| Phase 2: Client Updates | 1-2 days |
| Phase 3: Classification | 2-3 days |
| Phase 4: PageExtractionService | 1 day |
| Phase 5: Other Consumers | 1-2 days |
| Phase 6: Testing & Cleanup | 2-3 days |
| **Total** | **~2 weeks** |

---

## Document History

| Version | Date | Author | Changes |
|---------|------|--------|---------|
| 1.0 | 2026-01-17 | Claude | Initial plan |
| 1.1 | 2026-01-17 | Claude | Removed redundant getTemporalUrls endpoint - use existing getFileDetailsWithTemporalToken |
| 1.2 | 2026-01-17 | Claude | Removed separate /pages endpoint - use existing uploadFile with extractPages param |
| 1.3 | 2026-01-17 | Claude | Updated PageExtractionService to use pre-extracted pages from upload response |
