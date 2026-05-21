# Page-Level Document Management Design

**Created:** 2026-01-07
**Updated:** 2026-01-08
**Status:** Draft
**Author:** AI Assistant
**Related:** [CLASSIFICATION_MERGE_DESIGN.md](CLASSIFICATION_MERGE_DESIGN.md)

## UI Reference

| Screenshot | Description |
|------------|-------------|
| `document-classification-group.png` | Reference panel with document groups, status badges, consolidated files |
| `user-reorder-confirm.png` | Page review modal with drag-drop reordering and version comparison |
| `user-add-group.png` | Add Group from Template dropdown menu |

## Problem Statement

When users upload multi-page documents (PDF/Word/Excel), the current system:
- Only analyzes the **first page** for classification
- Cannot handle documents with multiple types (e.g., passport + bank statement scanned together)
- No page-level management for reordering within groups

## Goals

1. **Page-level image storage** - Every page of multi-page documents stored as image
2. **Automatic classification** - LLM classifies documents and assigns to appropriate groups
3. **Unclassified handling** - Unknown or multi-type documents go to "Unclassified" group
4. **User flexibility** - Reorder pages within groups, drag documents between groups

---

## Approved Approach: DocumentPage Entity with Page-Level Storage

### Core Architecture

```
┌─────────────────────────────────────────────────────────────────────┐
│                         Upload Flow                                  │
├─────────────────────────────────────────────────────────────────────┤
│                                                                     │
│  Upload File (PDF/Word/Excel)                                       │
│       ↓                                                             │
│  Convert to Page Images → Store each as DocumentPage                │
│       ↓                                                             │
│  LLM Classify Document                                              │
│       ↓                                                             │
│  ┌─────────────────────┬────────────────────────────┐               │
│  │ Single Type         │ Unknown / Multi-Type       │               │
│  │ (e.g., all PASSPORT)│ (mixed or unrecognized)    │               │
│  ├─────────────────────┼────────────────────────────┤               │
│  │ Assign to matching  │ Assign to "Unclassified"   │               │
│  │ DocumentGroup       │ group                      │               │
│  └─────────────────────┴────────────────────────────┘               │
│                                                                     │
└─────────────────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────────────────┐
│                         User Operations                              │
├─────────────────────────────────────────────────────────────────────┤
│                                                                     │
│  Within Group:                                                      │
│    - Reorder pages (drag-drop)                                      │
│    - View page thumbnails                                           │
│                                                                     │
│  Between Groups:                                                    │
│    - Drag document to another group                                 │
│    - Move from "Unclassified" to target group                       │
│                                                                     │
│  On Submission:                                                     │
│    - Merge pages in order → single PDF → compress → UK gov          │
│                                                                     │
└─────────────────────────────────────────────────────────────────────┘
```

### Key Principles

1. **Page Images Are Persistent**
   - Every page stored as image in storage
   - Enables page-level reordering and preview
   - Images used for merge to PDF on submission

2. **Document-Level Classification**
   - LLM classifies the whole document (not per-page)
   - Single type → assign to matching group
   - Unknown/multi-type → "Unclassified" group

3. **User-Driven Organization**
   - Pages can be reordered within groups
   - Documents can be moved between groups
   - User resolves "Unclassified" items manually

### Supported File Types

| Source | Page Extraction | Storage |
|--------|-----------------|---------|
| PDF | Each page → image | DocumentPage per page |
| Word (.docx/.doc) | Each page → image | DocumentPage per page |
| Excel (.xlsx/.xls) | Each sheet → image | DocumentPage per sheet |
| Image (jpg/png) | Use directly | Single DocumentPage |

---

## Use Cases

### UC1: Upload Single-Type Document
```
User uploads: passport.pdf (2 pages)
   ↓
System extracts pages → stores as DocumentPage:
  - DocumentPage { pageIndex: 0, storageId: img-001 }
  - DocumentPage { pageIndex: 1, storageId: img-002 }
   ↓
LLM classifies document: PASSPORT (single type detected)
   ↓
Auto-assign to "Passport" DocumentGroup
   ↓
User can reorder pages within group
```

### UC2: Upload Multi-Type Document → Unclassified
```
User uploads: combined.pdf (10 pages with mixed content)
   ↓
System extracts pages → stores 10 DocumentPage records
   ↓
LLM classifies: Multiple types detected (PASSPORT + BANK_STATEMENT + OTHER)
   ↓
Auto-assign to "Unclassified" DocumentGroup
   ↓
User manually drags document to appropriate group(s)
```

### UC3: Upload Unknown Document → Unclassified
```
User uploads: misc.pdf (5 pages, unclear content)
   ↓
System extracts pages → stores 5 DocumentPage records
   ↓
LLM classifies: Unknown (low confidence)
   ↓
Auto-assign to "Unclassified" DocumentGroup
   ↓
User reviews and manually assigns to correct group
```

### UC4: User Reorders Pages Within Group
```
"Bank Statements" group contains 3 documents:
  - Document A (3 pages): page 0, 1, 2
  - Document B (2 pages): page 0, 1
  - Document C (1 page): page 0
   ↓
User drags pages to reorder:
  - New order: B-page0, A-page0, A-page1, C-page0, B-page1, A-page2
   ↓
System updates groupOrderIndex for each DocumentPage
```

### UC5: User Moves Document Between Groups
```
Document in "Unclassified" group:
  - misc_scan.pdf (detected as multi-type)
   ↓
User drags document to "Bank Statements" group
   ↓
All pages of document move together
   ↓
Pages appended to end of target group
```

### UC6: Group Merge for UK Gov Submission
```
"Bank Statements" group contains pages (ordered by user):
  - [pages from 3 different source documents, reordered]
   ↓
User clicks "Merge & Submit"
   ↓
System: Page images → single PDF → compress (≤6MB) → UK gov
```

---

## Implementation Design

### Phase 1: DocumentPage Entity

**New entity**: `DocumentPage.java` - Represents a single page stored as image

```java
@Entity
@Table(name = "document_pages")
public class DocumentPage extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_document_id", nullable = false)
    private CaseDocument sourceDocument;  // Original uploaded file

    @Column(name = "page_index", nullable = false)
    private Integer pageIndex;  // 0-indexed position in source file

    @Column(name = "storage_id", nullable = false)
    private String storageId;  // Page image in storage

    @Column(name = "thumbnail_storage_id")
    private String thumbnailStorageId;  // Small preview for UI

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type")
    private SourceType sourceType;  // PDF_PAGE, WORD_PAGE, EXCEL_SHEET, IMAGE

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_group_id")
    private DocumentGroup assignedGroup;  // Which group this page belongs to

    @Column(name = "group_order_index")
    private Integer groupOrderIndex;  // Position within group for merge ordering

    public enum SourceType {
        PDF_PAGE, WORD_PAGE, EXCEL_SHEET, STANDALONE_IMAGE
    }
}
```

**Location**: `src/main/java/com/cosxai/legalcase/domain/DocumentPage.java`

---

### Phase 2: Page Extraction Service

**New service**: `PageExtractionService.java` - Extracts and stores page images

```java
@Service
@RequiredArgsConstructor
public class PageExtractionService {

    private final StorageClient storageClient;
    private final DocumentPageRepository documentPageRepository;

    /**
     * Extracts all pages from document and stores as images.
     * Returns list of created DocumentPage entities.
     */
    public List<DocumentPage> extractAndStorePages(CaseDocument document, byte[] fileContent) {
        String fileType = document.getFileType();
        List<PageImage> pageImages = convertToPageImages(fileContent, fileType);

        List<DocumentPage> pages = new ArrayList<>();
        for (int i = 0; i < pageImages.size(); i++) {
            PageImage img = pageImages.get(i);

            // Upload full-size image
            String storageId = storageClient.upload(img.bytes(), generatePageFilename(document, i));

            // Upload thumbnail
            String thumbnailId = storageClient.upload(
                createThumbnail(img.bytes()), generateThumbnailFilename(document, i));

            DocumentPage page = DocumentPage.builder()
                .sourceDocument(document)
                .pageIndex(i)
                .storageId(storageId)
                .thumbnailStorageId(thumbnailId)
                .sourceType(detectSourceType(fileType))
                .build();

            pages.add(documentPageRepository.save(page));
        }

        return pages;
    }

    private List<PageImage> convertToPageImages(byte[] content, String fileType) {
        return switch (detectFileCategory(fileType)) {
            case PDF -> PdfToImageConverter.convertPdfToImages(content, DPI, Integer.MAX_VALUE);
            case WORD -> convertWordToImages(content);
            case EXCEL -> convertExcelSheetsToImages(content);
            case IMAGE -> List.of(new PageImage(0, content));
        };
    }
}
```

---

### Phase 3: Document Classification Service

**Modify**: `PreClassificationService.java` - Document-level classification

```java
public ClassificationResult classifyDocument(CaseDocument document, List<DocumentPage> pages) {
    // Use first few pages for classification (not all pages)
    List<String> previewImages = pages.stream()
        .limit(3)  // First 3 pages for classification
        .map(p -> storageClient.downloadAsBase64(p.getStorageId()))
        .toList();

    // LLM classifies the document
    LlmClassificationResponse response = callLlmForClassification(previewImages);

    if (response.isMultipleTypesDetected() || response.getConfidence() < THRESHOLD) {
        // Unknown or multi-type → Unclassified
        return ClassificationResult.unclassified(response.getReasoning());
    }

    return ClassificationResult.classified(response.getDocumentType(), response.getConfidence());
}

record ClassificationResult(
    boolean isClassified,
    DocumentType documentType,
    double confidence,
    String reasoning
) {
    static ClassificationResult unclassified(String reason) {
        return new ClassificationResult(false, null, 0, reason);
    }
    static ClassificationResult classified(DocumentType type, double conf) {
        return new ClassificationResult(true, type, conf, null);
    }
}
```

---

### Phase 4: CaseDocument Updates

**Modify**: `CaseDocument.java` - Add pages relationship

```java
@OneToMany(mappedBy = "sourceDocument", fetch = FetchType.LAZY)
@OrderBy("pageIndex ASC")
private List<DocumentPage> pages = new ArrayList<>();

@Column(name = "page_count")
private Integer pageCount;

@Column(name = "pages_extracted")
private Boolean pagesExtracted = false;  // True after page images created

@Enumerated(EnumType.STRING)
@Column(name = "classification_status")
private ClassificationStatus classificationStatus;  // PENDING, CLASSIFIED, UNCLASSIFIED

public enum ClassificationStatus {
    PENDING, CLASSIFIED, UNCLASSIFIED
}
```

---

### Phase 5: Database Migration

**Migration**: `V7_20__Add_Document_Pages.sql`

```sql
-- Document pages table
CREATE TABLE document_pages (
    id VARCHAR(36) PRIMARY KEY,
    source_document_id VARCHAR(36) NOT NULL REFERENCES case_documents(id),
    page_index INTEGER NOT NULL,
    storage_id VARCHAR(255) NOT NULL,
    thumbnail_storage_id VARCHAR(255),
    source_type VARCHAR(20) NOT NULL,
    document_group_id VARCHAR(36) REFERENCES document_groups(id),
    group_order_index INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    updated_by VARCHAR(255)
);

CREATE INDEX idx_document_pages_source ON document_pages(source_document_id);
CREATE INDEX idx_document_pages_group ON document_pages(document_group_id);
CREATE INDEX idx_document_pages_order ON document_pages(document_group_id, group_order_index);

-- CaseDocument updates
ALTER TABLE case_documents ADD COLUMN page_count INTEGER;
ALTER TABLE case_documents ADD COLUMN pages_extracted BOOLEAN DEFAULT FALSE;
ALTER TABLE case_documents ADD COLUMN classification_status VARCHAR(20) DEFAULT 'PENDING';
```

---

### Phase 6: Page Ordering Service

**New service**: `DocumentPageService.java` - Manages page ordering within groups

```java
@Service
@RequiredArgsConstructor
public class DocumentPageService {

    private final DocumentPageRepository documentPageRepository;

    /**
     * Reorder pages within a group.
     * @param groupId Target group
     * @param pageOrders List of (pageId, newOrderIndex) pairs
     */
    public void reorderPagesInGroup(String groupId, List<PageOrderUpdate> pageOrders) {
        for (PageOrderUpdate update : pageOrders) {
            DocumentPage page = documentPageRepository.findById(update.pageId()).orElseThrow();
            page.setGroupOrderIndex(update.newOrderIndex());
            documentPageRepository.save(page);
        }
    }

    /**
     * Move all pages of a document to a different group.
     * @param documentId Source document
     * @param targetGroupId Target group
     */
    public void moveDocumentToGroup(String documentId, String targetGroupId) {
        List<DocumentPage> pages = documentPageRepository.findBySourceDocumentId(documentId);

        // Get max order index in target group
        Integer maxOrder = documentPageRepository.findMaxOrderIndexByGroupId(targetGroupId);
        int nextOrder = (maxOrder != null ? maxOrder : -1) + 1;

        for (DocumentPage page : pages) {
            page.setAssignedGroup(new DocumentGroup(targetGroupId));
            page.setGroupOrderIndex(nextOrder++);
            documentPageRepository.save(page);
        }
    }

    record PageOrderUpdate(String pageId, int newOrderIndex) {}
}
```

---

### Phase 7: Upload Flow Integration

**Modify**: `PreClassifyStreamHandler.java`

```java
private void processPreClassification(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
    List<String> storageIds = request.getStorageIds();

    for (String storageId : storageIds) {
        // Step 1: Create CaseDocument
        CaseDocument document = createDocument(caseId, storageId);
        byte[] fileContent = storageFileDownloader.downloadFileAsBytes(storageId);

        // Step 2: Extract and store all pages as images
        List<DocumentPage> pages = pageExtractionService.extractAndStorePages(document, fileContent);
        document.setPageCount(pages.size());
        document.setPagesExtracted(true);
        emitPagesExtracted(sink, document.getId(), pages.size());

        // Step 3: Classify document (using first few page images)
        ClassificationResult result = preClassificationService.classifyDocument(document, pages);

        // Step 4: Assign to group
        DocumentGroup targetGroup;
        if (result.isClassified()) {
            // Find or create group for this document type
            targetGroup = findOrCreateGroup(caseId, result.documentType());
            document.setClassificationStatus(ClassificationStatus.CLASSIFIED);
        } else {
            // Unclassified group
            targetGroup = findOrCreateUnclassifiedGroup(caseId);
            document.setClassificationStatus(ClassificationStatus.UNCLASSIFIED);
        }

        // Step 5: Assign pages to group
        assignPagesToGroup(pages, targetGroup);

        caseDocumentRepository.save(document);
        emitDocumentClassified(sink, document.getId(), targetGroup.getId(), result);
    }
}

private void assignPagesToGroup(List<DocumentPage> pages, DocumentGroup group) {
    Integer maxOrder = documentPageRepository.findMaxOrderIndexByGroupId(group.getId());
    int nextOrder = (maxOrder != null ? maxOrder : -1) + 1;

    for (DocumentPage page : pages) {
        page.setAssignedGroup(group);
        page.setGroupOrderIndex(nextOrder++);
        documentPageRepository.save(page);
    }
}
```

---

### Phase 8: Document Classifier Prompt

**New prompt template**: "Document Classifier"

```yaml
name: Document Classifier
description: Classifies document type from page images
system_prompt: |
  You are analyzing document pages to determine the document type.
  Images of the first few pages are provided.

  Determine:
  1. Is this a single document type or multiple types mixed together?
  2. If single type, what is the document type?
  3. Your confidence level (0-1)

  Common UK visa documents:
  - PASSPORT: Passport bio pages, visa stamps
  - BANK_STATEMENT: Bank account statements
  - EMPLOYMENT_LETTER: Employment letters, contracts
  - PAYSLIP: Salary slips
  - UTILITY_BILL: Utility bills
  - etc.

  If you detect multiple different document types (e.g., passport mixed with bank statement),
  or if you cannot confidently identify the type, return is_classified: false.

output_schema:
  type: object
  properties:
    is_classified:
      type: boolean
      description: True if single document type detected with high confidence
    document_type:
      type: string
      enum: [PASSPORT, BANK_STATEMENT, EMPLOYMENT_LETTER, ...]
    confidence:
      type: number
      minimum: 0
      maximum: 1
    multiple_types_detected:
      type: boolean
    reasoning:
      type: string
```

---

### Phase 9: API Endpoints

**New controller**: `DocumentPageController.java`

```java
@RestController
@RequestMapping("/api/cases/{caseId}/documents")
@RequiredArgsConstructor
public class DocumentPageController {

    private final DocumentPageService documentPageService;

    // Reorder pages within a group
    @PutMapping("/groups/{groupId}/pages/order")
    public ResponseEntity<Void> reorderPages(
        @PathVariable String groupId,
        @RequestBody List<PageOrderUpdate> pageOrders) {
        documentPageService.reorderPagesInGroup(groupId, pageOrders);
        return ResponseEntity.ok().build();
    }

    // Move document to different group
    @PutMapping("/{documentId}/group")
    public ResponseEntity<Void> moveDocumentToGroup(
        @PathVariable String documentId,
        @RequestBody MoveToGroupRequest request) {
        documentPageService.moveDocumentToGroup(documentId, request.targetGroupId());
        return ResponseEntity.ok().build();
    }

    // Get page thumbnails for a document
    @GetMapping("/{documentId}/pages")
    public ResponseEntity<List<PageThumbnailResponse>> getPageThumbnails(
        @PathVariable String documentId) {
        // Return list of page info with thumbnail URLs
    }

    // Get all pages in a group (ordered)
    @GetMapping("/groups/{groupId}/pages")
    public ResponseEntity<List<PageThumbnailResponse>> getGroupPages(
        @PathVariable String groupId) {
        // Return ordered list of pages in group
    }
}
```

---

### Phase 10: Confirm & Merge → DocumentProcessingWorkflow

**Key Flow**: After user confirms group, merge page images → trigger DocumentProcessingWorkflow on raw documents

```
┌─────────────────────────────────────────────────────────────────────┐
│                    Confirm & Process Flow                            │
├─────────────────────────────────────────────────────────────────────┤
│                                                                     │
│  User reviews groups in UI                                          │
│       ↓                                                             │
│  User confirms group (clicks "Confirm & Process")                   │
│       ↓                                                             │
│  ┌─────────────────────────────────────────────────────────────┐    │
│  │ 1. Merge: Page images → single PDF (ordered by groupOrderIndex) │
│  │ 2. Compress: Ensure ≤6MB for UK gov                             │
│  │ 3. Store: Upload merged PDF, link to group                      │
│  └─────────────────────────────────────────────────────────────┘    │
│       ↓                                                             │
│  ┌─────────────────────────────────────────────────────────────┐    │
│  │ 4. Trigger DocumentProcessingWorkflow for RAW documents         │
│  │    - Process each source CaseDocument in the group              │
│  │    - OCR/extraction on ORIGINAL files (not merged PDF)          │
│  │    - Profile consolidation uses original document data          │
│  └─────────────────────────────────────────────────────────────┘    │
│                                                                     │
└─────────────────────────────────────────────────────────────────────┘
```

**Modify**: `ConfirmProcessStreamHandler.java`

```java
@Override
public void handleStream(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
    ClassificationConfirmationPayload confirmation = request.getClassificationConfirmation();

    for (GroupConfirmation groupConf : confirmation.getGroups()) {
        DocumentGroup group = documentGroupRepository.findById(groupConf.getGroupId()).orElseThrow();

        // Step 1: Merge page images → PDF
        if (groupConf.isMergeRequested()) {
            byte[] mergedPdf = mergeGroupPages(group);
            String mergedStorageId = storageClient.upload(mergedPdf, generateMergedFilename(group));
            group.setMergedDocumentStorageId(mergedStorageId);
            documentGroupRepository.save(group);
            emitMergeComplete(sink, group.getId(), mergedStorageId);
        }

        // Step 2: Get all RAW documents in this group
        List<CaseDocument> rawDocuments = getDistinctSourceDocuments(group);

        // Step 3: Trigger DocumentProcessingWorkflow for each raw document
        for (CaseDocument doc : rawDocuments) {
            if (!doc.isProcessed()) {
                // Start DocumentProcessingWorkflow on ORIGINAL document
                documentProcessingWorkflow.startProcessing(doc.getId());
                emitProcessingStarted(sink, doc.getId());
            }
        }

        group.setStatus(GroupStatus.CONFIRMED);
        documentGroupRepository.save(group);
    }
}

/**
 * Merge all pages in group into single PDF.
 * Pages are ordered by groupOrderIndex.
 */
private byte[] mergeGroupPages(DocumentGroup group) {
    List<DocumentPage> orderedPages = documentPageRepository
        .findByAssignedGroupIdOrderByGroupOrderIndex(group.getId());

    List<byte[]> pageImages = orderedPages.stream()
        .map(p -> storageClient.downloadAsBytes(p.getStorageId()))
        .toList();

    // Use PdfMergeService to merge images → PDF with compression
    return pdfMergeService.mergeImagesIntoPdf(pageImages);
}

/**
 * Get distinct source documents from group's pages.
 */
private List<CaseDocument> getDistinctSourceDocuments(DocumentGroup group) {
    return documentPageRepository.findByAssignedGroupId(group.getId()).stream()
        .map(DocumentPage::getSourceDocument)
        .distinct()
        .toList();
}
```

**Update**: `PdfMergeService.java` - Add image-to-PDF merge

```java
/**
 * Merge multiple page images into a single PDF.
 * Applies compression to meet UK gov 6MB limit.
 */
public byte[] mergeImagesIntoPdf(List<byte[]> pageImages) {
    try (PDDocument document = new PDDocument()) {
        for (byte[] imageBytes : pageImages) {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));

            // Create page with image dimensions
            PDPage page = new PDPage(new PDRectangle(image.getWidth(), image.getHeight()));
            document.addPage(page);

            // Add image to page
            PDImageXObject pdImage = LosslessFactory.createFromImage(document, image);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                contentStream.drawImage(pdImage, 0, 0);
            }
        }

        // Compress if needed
        return compressIfNeeded(document);
    }
}
```

**Key Points**:

1. **Merged PDF** = Page images in user-defined order → for UK gov submission
2. **Raw Documents** = Original uploaded files → for DocumentProcessingWorkflow
3. **Processing uses originals** → preserves text layer, better OCR quality
4. **Merged PDF is separate** → only for submission, not for processing

---

## Files to Modify

| File | Changes |
|------|---------|
| **Domain** | |
| `domain/DocumentPage.java` | **NEW** - Page entity with image storage |
| `domain/CaseDocument.java` | Add `pages`, `pageCount`, `pagesExtracted`, `classificationStatus` |
| `domain/DocumentGroup.java` | Add `mergedDocumentStorageId` for UK gov submission |
| **Repository** | |
| `repository/DocumentPageRepository.java` | **NEW** - Page queries, ordering |
| **Services** | |
| `service/PageExtractionService.java` | **NEW** - Extract pages, store as images |
| `service/DocumentPageService.java` | **NEW** - Page reordering, document movement |
| `service/PreClassificationService.java` | Add document-level classification (not page-level) |
| `service/PdfMergeService.java` | Add `mergeImagesIntoPdf()` method |
| `service/stream/handler/PreClassifyStreamHandler.java` | Extract pages, classify, assign to groups |
| `service/stream/handler/ConfirmProcessStreamHandler.java` | Merge pages, trigger DocumentProcessingWorkflow |
| **Controller** | |
| `controller/DocumentPageController.java` | **NEW** - Page reorder, document move APIs |
| **Database** | |
| `db/migration/V7_20__Add_Document_Pages.sql` | **NEW** - document_pages table, CaseDocument updates |
| **Prompts** | |
| `resources/prompts/Document Classifier.json` | **NEW** - Document type classification prompt |

---

## Implementation Steps

### Backend (Priority Order)

1. **Database migration** - Create `document_pages` table, update `case_documents`
2. **DocumentPage entity** - Page entity with image storage references
3. **DocumentPageRepository** - Queries for pages by document, group, ordering
4. **PageExtractionService** - Extract pages from PDF/Word/Excel, store as images
5. **CaseDocument updates** - Add pages relationship, classification status
6. **DocumentGroup updates** - Add merged document storage ID
7. **PreClassificationService update** - Document-level classification
8. **Document Classifier prompt** - LLM template for document classification
9. **PreClassifyStreamHandler update** - Extract pages, classify, assign to groups
10. **DocumentPageService** - Page reordering, document movement between groups
11. **DocumentPageController** - API endpoints for page/document management
12. **PdfMergeService update** - Add `mergeImagesIntoPdf()` for page merge
13. **ConfirmProcessStreamHandler update** - Merge pages, trigger DocumentProcessingWorkflow
14. **SSE events** - Page extraction, classification, merge progress
15. **Tests** - Unit + integration tests

### Frontend (Separate Scope)

- Page thumbnail grid within groups
- Drag-drop page reordering within group
- Drag document to different group
- Unclassified group with manual assignment
- Merge preview before submission

---

## UI Specification (from Figma)

### Reference Panel - Page Thumbnail Grid View

**Key Change (2026-01-07):** Groups now directly display page thumbnails instead of document file lists.
This provides immediate visual feedback and enables drag-drop page reordering directly in the panel.

```
┌─────────────────────────────────────────────────────────┐
│ Reference  (10 pages)                         [+]  [×]  │
├─────────────────────────────────────────────────────────┤
│ ┌─────────────────────────────────────────────────────┐ │
│ │ Bank Statement              [MERGED]            [⋮] │ │
│ │ 3 pages from 2 documents                            │ │
│ │ ┌───────┐ ┌───────┐ ┌───────┐                       │ │
│ │ │ ┌───┐ │ │ ┌───┐ │ │ ┌───┐ │                       │ │
│ │ │ │ 1 │ │ │ │ 2 │ │ │ │ 3 │ │  ← Page thumbnails    │ │
│ │ │ └───┘ │ │ └───┘ │ │ └───┘ │                       │ │
│ │ │ NEW   │ │       │ │       │  ← NEW badge          │ │
│ │ └───────┘ └───────┘ └───────┘                       │ │
│ └─────────────────────────────────────────────────────┘ │
│                                                         │
│ ┌─────────────────────────────────────────────────────┐ │
│ │ Passport                [PENDING_REVIEW]        [⋮] │ │
│ │ 2 pages from 1 document                             │ │
│ │ ┌───────┐ ┌───────┐                                 │ │
│ │ │ ┌───┐ │ │ ┌───┐ │                                 │ │
│ │ │ │ 1 │ │ │ │ 2 │ │                                 │ │
│ │ │ └───┘ │ │ └───┘ │                                 │ │
│ │ └───────┘ └───────┘                                 │ │
│ └─────────────────────────────────────────────────────┘ │
│                                                         │
│ ┌ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ┐ │
│   Unclassified                                          │
│ │ 5 pages from 1 document                             │ │
│   ┌───────┐ ┌───────┐ ┌───────┐ ┌───────┐ ┌───────┐     │
│ │ │ ┌───┐ │ │ ┌───┐ │ │ ┌───┐ │ │ ┌───┐ │ │ ┌───┐ │ │ │
│   │ │ 1 │ │ │ │ 2 │ │ │ │ 3 │ │ │ │ 4 │ │ │ │ 5 │ │   │
│ │ │ └───┘ │ │ └───┘ │ │ └───┘ │ │ └───┘ │ │ └───┘ │ │ │
│   │ NEW   │ │ NEW   │ │ NEW   │ │ NEW   │ │ NEW   │     │
│ │ └───────┘ └───────┘ └───────┘ └───────┘ └───────┘ │ │
│ └ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ┘ │
└─────────────────────────────────────────────────────────┘
```

**UI Elements:**
| Element | Description | Backend Field |
|---------|-------------|---------------|
| Group header | Document type name | `DocumentGroup.displayName` |
| Status badge | MERGED / PENDING_REVIEW | `DocumentGroup.status` |
| Page count summary | "3 pages from 2 documents" | `totalPages`, `documentCount` |
| Page thumbnails | Grid of page preview images | `DocumentPage.thumbnailStorageId` |
| Page number | 1-indexed display number | `DocumentPage.groupOrderIndex + 1` |
| NEW badge | Yellow badge on new pages | `DocumentPage.isNew` |
| Unclassified border | Dashed border style | `DocumentGroup.isUnclassified` |
| Drag-drop | Reorder pages within group | Updates `groupOrderIndex` |

**Interaction:**
- Click thumbnail → Open page in full-size preview modal
- Drag thumbnail → Reorder pages within group (updates `groupOrderIndex`)
- Click group menu [⋮] → Actions: Merge, Delete, Move documents

### Page Review Modal (user-reorder-confirm.png)

```
┌──────────────────────────────────────────────────────────────────┐
│ Review Document                                              [×] │
│ Review and organize pages before finalizing.                     │
├──────────────────────────────────────────────────────────────────┤
│ [Current Version] [Previous Version]                             │
├──────────┬───────────────────────────────────────────────────────┤
│ ┌──────┐ │                                                       │
│ │  📄  │ │           ┌───────────────────────┐                   │
│ │  1   │ │           │                       │                   │
│ └──────┘ │           │    [Page Preview]     │                   │
│ ┌──────┐ │           │                       │                   │
│ │  📄  │ │           └───────────────────────┘                   │
│ │  2   │ │                                                       │
│ └──────┘ │           File: UtilityBill_1.PDF                     │
│ ┌──────┐ │                                                       │
│ │  📄  │ │                                                       │
│ │  3   │ │                                                       │
│ └──────┘ │                                                       │
├──────────┴───────────────────────────────────────────────────────┤
│ Drag pages in the sidebar to reorder.                            │
│                                     [Cancel]  [Confirm & Complete]│
└──────────────────────────────────────────────────────────────────┘
```

**UI Elements:**
| Element | Description | Backend Field |
|---------|-------------|---------------|
| Modal title | "Review Document" | Static |
| Version tabs | "Current Version" / "Previous Version" | `DocumentGroup.previousPageOrder` (optional) |
| Page thumbnails | Numbered thumbnails in sidebar | `DocumentPage.thumbnailStorageId`, `pageIndex` |
| Large preview | Selected page full view | `DocumentPage.storageId` |
| Source file label | "File: UtilityBill_1.PDF" | `DocumentPage.sourceDocument.fileName` |
| Drag instruction | "Drag pages in the sidebar to reorder." | Static |
| Confirm action | "Confirm & Complete" button | Triggers `ConfirmProcessStreamHandler` |

### GroupStatus Enum Update

```java
public enum GroupStatus {
    DRAFT,           // Initial state after classification
    PENDING_REVIEW,  // User has merged, pending final review
    CONFIRMED,       // User confirmed, processing started
    COMPLETED        // Processing complete
}
```

### Consolidated File Naming Convention

```java
/**
 * Generate merged document filename.
 * Format: {DocumentType}_Consolidated.pdf
 * Example: UtilityBills_Consolidated.pdf, BankStatements_Consolidated.pdf
 */
private String generateMergedFilename(DocumentGroup group) {
    String typeName = group.getDocumentType().getDisplayName()
        .replaceAll("\\s+", "")  // Remove spaces
        + "s";                    // Pluralize
    return typeName + "_Consolidated.pdf";
}
```

### API Response DTOs

**Key Change (2026-01-07):** `DocumentGroupResponse` now includes `pages` array for direct thumbnail display.
Frontend can render page thumbnails immediately without additional API calls.

```java
// Group list response for Reference panel - includes pages for direct display
record DocumentGroupResponse(
    String id,
    String documentType,           // e.g., "BANK_STATEMENT"
    String displayName,            // e.g., "Bank Statement" or custom name
    GroupStatus status,            // PENDING_REVIEW, MERGED, CONFIRMED
    String mergedDocumentFilename, // e.g., "BankStatements_Consolidated.pdf"
    String mergedDocumentStorageId,// Storage ID for merged PDF download
    Long mergedDocumentSize,       // Size in bytes
    Integer totalPages,            // Total page count
    Integer documentCount,         // Number of source documents
    List<PageThumbnailResponse> pages,  // ← NEW: Direct page list for thumbnail display
    List<DocumentSummary> sourceDocuments,  // Source document metadata
    boolean isUnclassified,
    boolean isEvidenceOnly,
    Double classificationConfidence,
    Integer newDocumentCount,      // Count of documents with isNew=true
    Integer newPageCount           // ← NEW: Count of pages with isNew=true
) {}

// Page info for thumbnail grid and review modal
record PageThumbnailResponse(
    String pageId,
    Integer pageIndex,             // 0-indexed position in source document
    Integer groupOrderIndex,       // Position in group (user-reorderable)
    String thumbnailStorageId,     // Storage ID for thumbnail (authenticated access)
    String storageId,              // Storage ID for full-size image (authenticated access)
    String sourceDocumentId,
    String sourceFileName,         // e.g., "passport.pdf"
    String displayLabel,           // e.g., "Page 1 of passport.pdf"
    Boolean isNew                  // Shows NEW badge if true
) {}

// Note: Frontend uses storage IDs with authenticated storage API
// (e.g., GET /storage/{storageId}/download with Bearer token)
// No pre-signed URLs needed - access is controlled via authentication

// Source document summary (for expandable "Show source files")
record DocumentSummary(
    String id,
    String title,                  // Original filename
    String fileType,               // MIME type
    Long fileSize,
    Integer pageCount,
    String storageId,
    Boolean isNew
) {}
```

### API Endpoints for Page-Level Display

```
GET /cases/{caseId}/document-groups
    → Returns List<DocumentGroupResponse> with pages included
    → Frontend renders page thumbnail grid directly

GET /cases/{caseId}/document-groups/{groupId}/pages
    → Returns List<PageThumbnailResponse> ordered by groupOrderIndex
    → Used for refresh or when group is expanded

PUT /cases/{caseId}/document-groups/{groupId}/pages/reorder
    → Body: List<PageOrderUpdate> { pageId, newOrderIndex }
    → Reorders pages within group

GET /cases/{caseId}/document-pages/{pageId}
    → Returns single PageThumbnailResponse with full-size URL
    → Used when user clicks thumbnail for preview

GET /cases/{caseId}/document-pages?documentId=xxx
    → Returns pages for a specific document
    → Used for document-level operations
```

---

## Confirmed Decisions

| Decision | Choice | Reason |
|----------|--------|--------|
| **Design approach** | `DocumentPage` entity | Page-level image storage for reordering and merge |
| **Page images** | Persistent (stored in storage) | Enable page reordering, thumbnails, merge |
| **Classification level** | Document-level (not per-page) | Simpler, matches user mental model |
| **Unclassified handling** | Unknown OR multi-type → "Unclassified" group | User manually resolves |
| **Page reordering** | Within group via `groupOrderIndex` | User controls merge order |
| **Document movement** | Move all pages of document together | Maintain document integrity |
| **Merged PDF** | Page images → single PDF for UK gov | Separate from processing |
| **Processing target** | DocumentProcessingWorkflow uses RAW documents | Preserve text layer, better quality |
| **Merge timing** | On user confirm | User controls when to merge |
| **Supported file types** | PDF, Word, Excel, Images | User requirement |
| **Failure handling** | Classify as Unclassified if LLM fails | User manually assigns |

---

## Expected Behavior

### Single-Type Document
```
User uploads: passport.pdf (2 pages)
   ↓
System: Extract pages → store as DocumentPage images
   ↓
LLM classifies: PASSPORT (single type, high confidence)
   ↓
Auto-assign to "Passport" group
   ↓
User confirms → Merge pages → UK gov submission
   ↓
DocumentProcessingWorkflow: Process ORIGINAL passport.pdf
```

### Multi-Type Document → Unclassified
```
User uploads: combined.pdf (10 pages, mixed types)
   ↓
System: Extract 10 pages → store as DocumentPage images
   ↓
LLM classifies: Multiple types detected (low confidence)
   ↓
Auto-assign to "Unclassified" group
   ↓
User drags document to appropriate group
   ↓
User reorders pages within group as needed
   ↓
User confirms → Merge pages → UK gov submission
   ↓
DocumentProcessingWorkflow: Process ORIGINAL combined.pdf
```

### Complete Flow Summary
```
┌──────────────────────────────────────────────────────────────────┐
│ Upload → Extract Pages → Store as Images → LLM Classify         │
│                                    ↓                             │
│              ┌─────────────────────┴──────────────────┐          │
│              │ Single Type        │ Unknown/Multi     │          │
│              │ → Matching Group   │ → Unclassified    │          │
│              └─────────────────────────────────────────┘          │
│                                    ↓                             │
│              User: Reorder pages, Move documents                 │
│                                    ↓                             │
│              Confirm & Merge → UK gov PDF (from page images)     │
│                                    ↓                             │
│              DocumentProcessingWorkflow → Process RAW documents  │
│              (preserves text layer, better OCR quality)          │
└──────────────────────────────────────────────────────────────────┘
```

### Key Benefits

1. **Page-level control** - Reorder pages, view thumbnails
2. **Document-level classification** - Simple, matches user mental model
3. **Processing uses originals** - Preserves text layer, no OCR degradation
4. **Merge is separate** - User-ordered pages → UK gov PDF
5. **User flexibility** - Move documents between groups as needed

---

## Page Movement with Pending Confirmation

**Added:** 2026-01-08

### Overview

Page moves between groups now use a two-phase confirmation workflow:
1. **Pending state**: Page shows as placeholder in source, NEW in target
2. **Confirm/Revert**: User can confirm (on group merge) or revert the move

### Benefits

- **Reversible moves**: Users can undo accidental page moves
- **No re-confirm needed**: Removing a PENDING_IN page doesn't invalidate target group
- **Clear visual feedback**: Source shows "moved to [target]", target shows NEW badge

### PageMoveStatus Enum

```java
public enum PageMoveStatus {
    NONE,           // Normal state - page is in its confirmed position
    MOVED_OUT,      // Placeholder in source group (grayed out, shows target)
    PENDING_IN      // Pending confirmation in target group (shows NEW badge)
}
```

### State Flow

```
┌─────────────────────────────────────────────────────────────────────┐
│                      Page Move State Machine                         │
├─────────────────────────────────────────────────────────────────────┤
│                                                                     │
│  [Normal State]                                                     │
│      │                                                              │
│      │ User drags page to another group                             │
│      ▼                                                              │
│  ┌─────────────────────────────────────────────────────────────┐    │
│  │ Source Group:                │ Target Group:                │    │
│  │ - Original stays, marked     │ - Copy created with          │    │
│  │   moveStatus = MOVED_OUT     │   moveStatus = PENDING_IN    │    │
│  │ - Shows: grayed placeholder  │ - previousGroupId = source   │    │
│  │   "Moved to [target name]"   │ - Shows: NEW badge           │    │
│  └─────────────────────────────────────────────────────────────┘    │
│      │                                    │                         │
│      │ User clicks "Revert"               │ Group Confirm           │
│      ▼                                    ▼                         │
│  [Restore Original]                   [Finalize Move]               │
│  - Delete PENDING_IN copy             - Clear PENDING_IN status     │
│  - Clear MOVED_OUT on source          - Delete MOVED_OUT placeholder│
│  - Source page restored               - Move confirmed              │
│                                                                     │
└─────────────────────────────────────────────────────────────────────┘
```

### Database Fields

| Field | Type | Description |
|-------|------|-------------|
| `move_status` | VARCHAR(20) | NONE, MOVED_OUT, PENDING_IN |
| `previous_group_id` | VARCHAR(36) | Source group for revert |
| `previous_order_index` | INTEGER | Original position for revert |
| `target_group_id` | VARCHAR(36) | Target group (for MOVED_OUT display) |

### API Changes

#### Revert Page Move
```
POST /cases/{caseId}/document-groups/pages/{pageId}/revert
```
Reverts a PENDING_IN page to its original location.

#### List Group Pages with Placeholders
```
GET /cases/{caseId}/document-groups/{groupId}/pages?includePlaceholders=true
```
- `false` (default): Returns visible pages only (NONE + PENDING_IN)
- `true`: Includes MOVED_OUT placeholders for detailed view

### PageThumbnailResponse Updates

```java
record PageThumbnailResponse(
    // ... existing fields ...
    PageMoveStatus moveStatus,    // Move status for UI styling
    String targetGroupName,       // For MOVED_OUT: "Moved to [name]"
    String targetGroupId,         // For navigation
    Boolean canRevert             // True for PENDING_IN pages
) {}
```

### UI Display Rules

| moveStatus | Groups List | Group Pages Detail | Visual |
|------------|-------------|-------------------|--------|
| NONE | ✅ Normal | ✅ Normal | Standard thumbnail |
| MOVED_OUT | ❌ Hidden | ✅ Placeholder | Gray, "Moved to [target]" |
| PENDING_IN | ✅ Shows | ✅ Shows | NEW badge, revert button |

### GroupStatus 与 PageMoveStatus 联动

页面移动会触发 DocumentGroup.status 的自动转换：

```
┌─────────────────────────────────────────────────────────────────────┐
│                    GroupStatus 状态联动                               │
├─────────────────────────────────────────────────────────────────────┤
│                                                                     │
│  页面移动触发 (MOVED_OUT/PENDING_IN 创建):                            │
│  ┌─────────────────────────────────────────────────────────────┐    │
│  │ Source/Target Group 原状态    │ 转换后状态                   │    │
│  ├─────────────────────────────────────────────────────────────┤    │
│  │ MERGED                        │ → PENDING_REVIEW            │    │
│  │ COMPLETED                     │ → PENDING_REVIEW            │    │
│  │ DRAFT / PENDING_REVIEW        │ → 无变化 (尚未合并)          │    │
│  └─────────────────────────────────────────────────────────────┘    │
│                                                                     │
│  合并文件引用保留:                                                    │
│  - mergedDocumentStorageId 保持不变 (用户仍可查看旧版本)              │
│  - 重新确认合并时才会覆盖旧引用                                        │
│                                                                     │
├─────────────────────────────────────────────────────────────────────┤
│                                                                     │
│  撤销移动 (Revert):                                                  │
│  ┌─────────────────────────────────────────────────────────────┐    │
│  │ Source Group (页面恢复处)    │ 如果是 MERGED/COMPLETED       │    │
│  │                              │ → PENDING_REVIEW (需重新合并) │    │
│  ├─────────────────────────────────────────────────────────────┤    │
│  │ Target Group (移除 PENDING)  │ → 无变化                      │    │
│  │                              │ (PENDING_IN 不影响已确认内容)  │    │
│  └─────────────────────────────────────────────────────────────┘    │
│                                                                     │
├─────────────────────────────────────────────────────────────────────┤
│                                                                     │
│  确认合并 (Group Confirm):                                           │
│  ┌─────────────────────────────────────────────────────────────┐    │
│  │ Target Group                 │ 保持当前状态 → MERGED         │    │
│  │ (PENDING_IN → NONE)          │ (由 merge 流程设置)           │    │
│  ├─────────────────────────────────────────────────────────────┤    │
│  │ Source Groups                │ → 无状态变化                  │    │
│  │ (删除 MOVED_OUT 占位符)       │ (已在移动时转为 PENDING)      │    │
│  └─────────────────────────────────────────────────────────────┘    │
│                                                                     │
└─────────────────────────────────────────────────────────────────────┘
```

**关键规则:**
1. **PENDING_IN 页面移除不会使 Target Group 失效** - 这是设计的核心优势
2. **MOVED_OUT 页面不计入 totalPages** - 只计算可见页面
3. **合并文件引用保留** - 状态变为 PENDING_REVIEW 但旧合并 PDF 仍可访问，重新合并时才覆盖

### Auto-Confirm on Group Merge

When user confirms a group (triggers merge):
1. All PENDING_IN pages in group are confirmed (status → NONE)
2. Corresponding MOVED_OUT placeholders are deleted from source groups
3. Source group page counts are updated

### Implementation Files

| File | Changes |
|------|---------|
| `domain/PageMoveStatus.java` | **NEW** - Enum for move states |
| `domain/DocumentPage.java` | Add move status fields and helpers |
| `repository/DocumentPageRepository.java` | Add move status queries |
| `service/DocumentPageService.java` | Add revert, confirm methods |
| `dto/documentpage/PageThumbnailResponse.java` | Add move status fields |
| `controller/DocumentGroupController.java` | Add revert API, filtering |
| `service/stream/handler/ConfirmProcessStreamHandler.java` | Auto-confirm on merge |
| `db/migration/V7_25__Add_Page_Move_Status.sql` | Database changes |

---

## Technical References

- PreClassificationService: `src/main/java/com/cosxai/legalcase/service/PreClassificationService.java`
- PdfToImageConverter: `src/main/java/com/cosxai/legalcase/util/PdfToImageConverter.java`
- PreClassifyStreamHandler: `src/main/java/com/cosxai/legalcase/service/stream/handler/PreClassifyStreamHandler.java`
- CaseDocument: `src/main/java/com/cosxai/legalcase/domain/CaseDocument.java`
- DocumentGroup: `src/main/java/com/cosxai/legalcase/domain/DocumentGroup.java`
- PageMoveStatus: `src/main/java/com/cosxai/legalcase/domain/PageMoveStatus.java`
- DocumentPageService: `src/main/java/com/cosxai/legalcase/service/DocumentPageService.java`
