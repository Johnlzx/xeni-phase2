# Document Classification, Merge & Evidence Support Design

> **Status**: Implementation Complete
> **Created**: 2026-01-05
> **Updated**: 2026-01-05
> **Author**: AI Assistant
> **Related**: [EVIDENCE_DOCUMENTS_DESIGN.md](01-Projects/Xeni/be-xeni-case/docs/workdoc/2026-01-04-feature-evidence-document-support/EVIDENCE_DOCUMENTS_DESIGN.md)

## Entity Relationship Diagram

```mermaid
erDiagram
    LegalCase ||--o{ DocumentGroup : "has groups"
    LegalCase ||--o{ CaseDocument : "has documents"
    DocumentGroup ||--o{ CaseDocument : "groups documents"
    DocumentGroup ||--o| CaseDocument : "merged result"

    LegalCase {
        string id PK
        string workspace_id FK
        string case_number
        string client_name
        enum status
    }

    DocumentGroup {
        string id PK
        string case_id FK
        string workspace_id
        string group_name
        enum suggested_document_type
        enum confirmed_document_type
        enum status "DRAFT|CONFIRMED|MERGING|MERGED|PROCESSING|COMPLETED|FAILED"
        double classification_confidence
        string classification_reasoning
        boolean merge_recommended
        string merge_reasoning
        jsonb suggested_order
        jsonb confirmed_order
        string merged_document_id FK "Reference to merged CaseDocument"
        boolean is_evidence_only
    }

    CaseDocument {
        string id PK
        string case_id FK
        string document_group_id FK "Optional group membership"
        string workspace_id
        string title
        string file_path
        string storage_id
        enum document_type
        enum status "SUBMITTED|OCR_PROCESSING|...|COMPLETED"
        integer merge_order_index "Order within group"
        boolean requires_consolidation "false for evidence-only"
        boolean is_active
        jsonb metadata_json
    }
```

### Key Relationships

| Relationship | Description |
|--------------|-------------|
| `LegalCase → DocumentGroup` | One case can have multiple document groups |
| `DocumentGroup → CaseDocument` | One group contains multiple source documents |
| `DocumentGroup.merged_document_id → CaseDocument` | Reference to the merged result document |
| `CaseDocument.document_group_id → DocumentGroup` | Document belongs to a group (optional) |

### Merge Flow Data Model

```mermaid
flowchart LR
    subgraph "Source Documents"
        D1[CaseDocument 1<br/>isMerged=true]
        D2[CaseDocument 2<br/>isMerged=true]
        D3[CaseDocument 3<br/>isMerged=true]
    end

    subgraph "DocumentGroup"
        G[DocumentGroup<br/>status=MERGED<br/>merged_document_id=D4.id]
    end

    subgraph "Result"
        D4[CaseDocument 4<br/>sourceType=MERGED<br/>status=COMPLETED]
    end

    D1 -->|document_group_id| G
    D2 -->|document_group_id| G
    D3 -->|document_group_id| G
    G -->|merged_document_id| D4
```

> **Note**: Source documents don't have a `MERGED` status. The merge state is derived via:
> `document.isMerged() = documentGroup != null && documentGroup.mergedDocumentId != null`

## 1. Problem Statement

### 1.1 Current Limitation

The existing `FileProcessingStreamHandler -> DocumentProcessingWorkflow` pipeline assumes:
- Each uploaded PDF contains a single document type
- All documents require full processing (OCR -> Validation -> Profile Consolidation)

**Real-world scenario**:
- User uploads 12 monthly bank statements as separate PDFs (a1.pdf ~ a12.pdf)
- Each PDF is processed independently, losing cross-document context
- AI cannot see the full 12-month income history, leading to accuracy loss

### 1.2 Requirements

| Requirement | Description |
|-------------|-------------|
| **Pre-Classification** | Classify all uploaded files before processing |
| **User Confirmation** | Allow users to confirm/modify AI classification via UI |
| **Optional Merge** | User can choose to merge same-type documents |
| **LLM Order Suggestion** | AI suggests optimal merge order (e.g., by date) |
| **Evidence Support** | Evidence-only documents skip Profile Consolidation |
| **Merged PDF Download** | Merged PDF stored and downloadable |
| **Source File Preservation** | Original files remain accessible |

## 2. UI Design Reference

Based on Figma designs (screenshots in this directory):

### Document States in UI

| State | Badge | Description |
|-------|-------|-------------|
| DRAFT | Yellow | AI classified, waiting for user confirmation |
| MERGED | Blue | Documents have been merged |
| Ready | Green | Processing completed |
| Unclassified | Warning | AI could not identify, review required |

### Key UI Elements

1. **Reference Sidebar**: Lists all documents grouped by type
2. **Merge Button**: Appears on DRAFT groups with multiple files
3. **Show source files**: Toggle to view original files after merge
4. **Order Adjustment**: Drag-and-drop to reorder files before merge

## 3. Architecture Design

### 3.1 Integration with Conversation Stream

The solution integrates with the existing Conversation Stream architecture:

```
POST /cases/{caseId}/conversation/messages/stream
├── type: "pre_classify"          -> PreClassifyStreamHandler (NEW)
├── type: "confirm_and_process"   -> ConfirmProcessStreamHandler (NEW)
└── type: "file_processing"       -> FileProcessingStreamHandler (existing, backward compatible)
```

### 3.2 Complete Flow Diagram

```
┌─────────────────────────────────────────────────────────────────────────────┐
│  STEP 1: Upload & Pre-Classification                                        │
│                                                                              │
│  POST /messages/stream { type: "pre_classify", storageIds: [...] }          │
│                                                                              │
│  ┌──────────────────────────────────────────────────────────────────────┐   │
│  │ PreClassifyStreamHandler                                              │   │
│  │ 1. Create CaseDocument records (status = DRAFT)                       │   │
│  │ 2. Download first page of each PDF                                    │   │
│  │ 3. Call LLM for classification + grouping + order suggestion          │   │
│  │ 4. Create DocumentGroup records                                       │   │
│  │ 5. Return classification results via SSE                              │   │
│  └──────────────────────────────────────────────────────────────────────┘   │
│                                                                              │
│  SSE Events:                                                                 │
│  -> classification_started  { totalFiles: 13 }                              │
│  -> classification_progress { current: 5, total: 13 }                       │
│  -> classification_complete { groups: [...], unclassified: [...] }          │
│  -> conversation_message    { UI chat message }                             │
└─────────────────────────────────────────────────────────────────────────────┘
                                    │
                                    ▼
                     ┌──────────────────────────────┐
                     │  UI: Display DRAFT Groups     │
                     │  - Confirm/modify type        │
                     │  - Toggle merge option        │
                     │  - Adjust merge order         │
                     │  - Mark as evidence           │
                     └──────────────┬───────────────┘
                                    │
                                    ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│  STEP 2: Confirm & Process                                                   │
│                                                                              │
│  POST /messages/stream {                                                     │
│    type: "confirm_and_process",                                              │
│    classificationConfirmation: {                                             │
│      groups: [                                                               │
│        { groupId, documentIds, confirmedType, shouldMerge, mergeOrder, ... } │
│      ]                                                                       │
│    }                                                                         │
│  }                                                                           │
│                                                                              │
│  ┌──────────────────────────────────────────────────────────────────────┐   │
│  │ ConfirmProcessStreamHandler                                           │   │
│  │                                                                        │   │
│  │ Phase A: Merge (if requested)                                         │   │
│  │ 1. Download PDFs in merge order                                       │   │
│  │ 2. Merge using PDFBox                                                 │   │
│  │ 3. Upload merged PDF to storage                                       │   │
│  │ 4. Create merged CaseDocument (sourceType = MERGED)                   │   │
│  │ 5. Update DocumentGroup (status=MERGED, merged_document_id)           │   │
│  │                                                                        │   │
│  │ Phase B: Process Documents                                            │   │
│  │ 1. Create BatchContext                                                │   │
│  │ 2. Run DocumentProcessingWorkflow for each document                   │   │
│  │ 3. Evidence documents skip ProfileConsolidationNode                   │   │
│  └──────────────────────────────────────────────────────────────────────┘   │
│                                                                              │
│  SSE Events:                                                                 │
│  -> merge_started    { groupId, documentCount }                             │
│  -> merge_progress   { groupId, current, total }                            │
│  -> merge_complete   { groupId, mergedDocumentId, downloadUrl }             │
│  -> processing_started/progress/complete { documentId, ... }                │
│  -> conversation_message { final summary }                                  │
└─────────────────────────────────────────────────────────────────────────────┘
```

## 4. Data Model

### 4.1 New Entity: DocumentGroup

```java
@Entity
@Table(name = "document_groups", schema = "legalcase")
public class DocumentGroup extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "case_id", nullable = false)
    private LegalCase legalCase;

    @Column(name = "group_name", nullable = false)
    private String groupName;

    @Enumerated(EnumType.STRING)
    @Column(name = "suggested_document_type")
    private DocumentType suggestedDocumentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "confirmed_document_type")
    private DocumentType confirmedDocumentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private GroupStatus status = GroupStatus.DRAFT;

    @Column(name = "classification_confidence")
    private Double classificationConfidence;

    @Column(name = "classification_reasoning", length = 1000)
    private String classificationReasoning;

    @Column(name = "merge_recommended")
    @Builder.Default
    private Boolean mergeRecommended = Boolean.FALSE;

    @Column(name = "merge_reasoning", length = 500)
    private String mergeReasoning;

    @Type(JsonType.class)
    @Column(name = "suggested_order", columnDefinition = "jsonb")
    private List<OrderSuggestion> suggestedOrder;

    @Type(JsonType.class)
    @Column(name = "confirmed_order", columnDefinition = "jsonb")
    private List<String> confirmedOrder;

    @Column(name = "merged_document_id")
    private String mergedDocumentId;

    @Column(name = "is_evidence_only")
    @Builder.Default
    private Boolean isEvidenceOnly = Boolean.FALSE;

    @OneToMany(mappedBy = "documentGroup", fetch = FetchType.LAZY)
    @OrderBy("mergeOrderIndex ASC")
    private List<CaseDocument> documents;

    // === Enums ===
    
    public enum GroupStatus {
        DRAFT,       // Waiting for user confirmation
        CONFIRMED,   // User confirmed, ready to process
        MERGING,     // PDF merge in progress
        MERGED,      // Merge complete
        PROCESSING,  // Document workflow running
        COMPLETED,   // All processing done
        FAILED       // Processing failed
    }

    // === Nested Types ===
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderSuggestion {
        private String documentId;
        private Integer position;
        private String reasoning;    // e.g., "January 2025 statement"
        private String extractedDate; // e.g., "2025-01"
    }
}
```

### 4.2 CaseDocument Extensions

```java
@Entity
public class CaseDocument extends BaseMultiTenantEntity {

    // ... existing fields ...

    // === NEW FIELDS ===

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_group_id")
    private DocumentGroup documentGroup;

    @Column(name = "merge_order_index")
    private Integer mergeOrderIndex;

    @Column(name = "requires_consolidation")
    @Builder.Default
    private Boolean requiresConsolidation = Boolean.TRUE;

    // === HELPER METHODS ===

    /**
     * Check if this document has been merged into another document.
     * Uses DocumentGroup.mergedDocumentId instead of redundant field.
     */
    public boolean isMergedIntoAnother() {
        if (DocumentStatus.MERGED.equals(this.status)) {
            return true;
        }
        return documentGroup != null && documentGroup.getMergedDocumentId() != null;
    }

    /**
     * Get merged document ID via DocumentGroup relationship.
     */
    public String getMergedIntoDocumentId() {
        return documentGroup != null ? documentGroup.getMergedDocumentId() : null;
    }
}
```

> **Note**: The `merged_into_document_id` column was removed in V7_19 migration.
> The merge relationship is now tracked via `document_group_id → DocumentGroup.merged_document_id`.

### 4.3 DocumentStatus Extension

```java
public enum DocumentStatus {
    // ... existing statuses ...

    // Merge state is NOT tracked as a status.
    // Use CaseDocument.isMerged() which derives from DocumentGroup relationship.
    // This avoids redundant state and keeps the status enum focused on processing lifecycle.
}
```

> **Design Decision**: `MERGED` was removed from `DocumentStatus` enum. The merge state is derived
> from `documentGroup.mergedDocumentId != null`. This simplifies the model and avoids dual state tracking.

## 5. Database Migration

```sql
-- V7_XX__Add_Document_Classification_And_Merge_Support.sql

-- Create document_groups table
CREATE TABLE document_groups (
    id VARCHAR(36) PRIMARY KEY,
    case_id VARCHAR(36) NOT NULL REFERENCES legal_cases(id),
    tenant_id VARCHAR(36) NOT NULL,
    
    group_name VARCHAR(255) NOT NULL,
    suggested_document_type VARCHAR(50),
    confirmed_document_type VARCHAR(50),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    
    classification_confidence DOUBLE PRECISION,
    classification_reasoning VARCHAR(1000),
    
    merge_recommended BOOLEAN DEFAULT FALSE,
    merge_reasoning VARCHAR(500),
    suggested_order JSONB,
    confirmed_order JSONB,
    
    merged_document_id VARCHAR(36),
    is_evidence_only BOOLEAN DEFAULT FALSE,
    
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    updated_by VARCHAR(255)
);

CREATE INDEX idx_document_groups_case_id ON document_groups(case_id);
CREATE INDEX idx_document_groups_status ON document_groups(status);
CREATE INDEX idx_document_groups_tenant_id ON document_groups(tenant_id);

-- Extend case_documents table
ALTER TABLE case_documents
    ADD COLUMN document_group_id VARCHAR(36) REFERENCES document_groups(id),
    ADD COLUMN merge_order_index INTEGER,
    ADD COLUMN requires_consolidation BOOLEAN DEFAULT TRUE;

CREATE INDEX idx_case_documents_group_id ON case_documents(document_group_id);
```

> **Note**: `merged_into_document_id` column was removed in V7_19.
> Merge relationship is now tracked via `DocumentGroup.merged_document_id`.

## 6. New Service Components

### 6.1 PreClassificationService

```java
@Service
@RequiredArgsConstructor
public class PreClassificationService {
    
    private final StorageFileDownloader storageFileDownloader;
    private final ChatClient chatClient;
    private final PdfToImageConverter pdfToImageConverter;
    
    /**
     * Pre-classify documents using lightweight analysis:
     * - File name patterns
     * - First page content preview
     * - LLM-based grouping and ordering
     */
    public PreClassifyResult preClassify(String caseId, List<String> documentIds,
            BiConsumer<Integer, Integer> progressCallback);
}
```

### 6.2 PdfMergeService

```java
@Service
@RequiredArgsConstructor
public class PdfMergeService {
    
    private final StorageFileDownloader storageFileDownloader;
    private final StorageClient storageClient;
    
    /**
     * Merge multiple PDFs into one using Apache PDFBox
     */
    public CaseDocument mergePdfs(List<String> documentIdsInOrder,
            String caseId, DocumentType documentType, String mergedFileName,
            BiConsumer<Integer, Integer> progressCallback);
}
```

### 6.3 DocumentGroupService

```java
@Service
@RequiredArgsConstructor
public class DocumentGroupService {
    
    /**
     * Create groups from pre-classification result
     */
    public List<DocumentGroup> createGroupsFromClassification(
            String caseId, PreClassifyResult result);
    
    /**
     * Confirm group classification
     */
    public void confirmGroup(String groupId, DocumentType confirmedType, 
            boolean isEvidence);
    
    /**
     * Set merged document reference
     */
    public void setMergedDocument(String groupId, String mergedDocumentId);
}
```

## 7. Stream Handlers

### 7.1 PreClassifyStreamHandler

```java
@Component
@Order(3)
public class PreClassifyStreamHandler implements ConversationStreamHandler {

    private static final String MESSAGE_TYPE = "pre_classify";

    @Override
    public boolean supports(String messageType) {
        return MESSAGE_TYPE.equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId, 
            StreamConversationRequest request) {
        // 1. Create CaseDocument records (DRAFT)
        // 2. Pre-classify with LLM
        // 3. Create DocumentGroup records
        // 4. Return results via SSE
    }
}
```

### 7.2 ConfirmProcessStreamHandler

```java
@Component
@Order(4)
public class ConfirmProcessStreamHandler implements ConversationStreamHandler {

    private static final String MESSAGE_TYPE = "confirm_and_process";

    @Override
    public boolean supports(String messageType) {
        return MESSAGE_TYPE.equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId,
            StreamConversationRequest request) {
        // Phase A: Merge if requested
        // Phase B: Process documents (reuse existing workflow)
    }
}
```

## 8. DTO Extensions

### 8.1 StreamConversationRequest

```java
public class StreamConversationRequest {
    // ... existing fields ...
    
    // NEW
    @Schema(description = "Classification confirmation payload")
    private ClassificationConfirmationPayload classificationConfirmation;
}

@Data
@Builder
public class ClassificationConfirmationPayload {
    private List<GroupConfirmation> groups;
}

@Data
@Builder
public class GroupConfirmation {
    private String groupId;
    private List<String> documentIds;
    private DocumentType confirmedType;
    private boolean shouldMerge;
    private List<String> mergeOrder;
    private boolean isEvidence;
}
```

### 8.2 Pre-Classification Response

```java
@Data
@Builder
public class PreClassifyResponse {
    private List<DocumentGroupResponse> groups;
    private List<UnclassifiedDocumentResponse> unclassified;
}

@Data
@Builder
public class DocumentGroupResponse {
    private String groupId;
    private String groupName;
    private DocumentType suggestedType;
    private Double confidence;
    private String reasoning;
    private GroupStatus status;
    private boolean mergeRecommended;
    private String mergeReasoning;
    private List<DocumentOrderSuggestion> suggestedOrder;
    private List<GroupedDocumentResponse> documents;
}
```

## 9. SSE Event Types

```java
public static final class StreamEventTypes {
    // Pre-classification
    public static final String CLASSIFICATION_STARTED = "classification_started";
    public static final String CLASSIFICATION_PROGRESS = "classification_progress";
    public static final String CLASSIFICATION_COMPLETE = "classification_complete";
    public static final String CLASSIFICATION_ERROR = "classification_error";
    
    // Merge
    public static final String MERGE_STARTED = "merge_started";
    public static final String MERGE_PROGRESS = "merge_progress";
    public static final String MERGE_COMPLETE = "merge_complete";
    public static final String MERGE_ERROR = "merge_error";
    
    // Processing (existing)
    public static final String PROCESSING_STARTED = "processing_started";
    public static final String PROCESSING_PROGRESS = "processing_progress";
    public static final String PROCESSING_COMPLETE = "processing_complete";
    
    // Conversation (existing)
    public static final String CONVERSATION_MESSAGE = "conversation_message";
}
```

## 10. Workflow Modifications

### 10.1 ProfileConsolidationNode

```java
@Override
public boolean canHandle(DocumentContext context) {
    // ... existing checks ...
    
    // NEW: Skip for evidence-only documents
    CaseDocument doc = caseDocumentRepository.findById(context.getDocumentId())
        .orElse(null);
    
    if (doc != null && Boolean.FALSE.equals(doc.getRequiresConsolidation())) {
        log.info("Skipping consolidation for evidence-only document: {}", 
            context.getDocumentId());
        return false;
    }
    
    return true;
}
```

### 10.2 ClassificationNode

```java
@Override
protected void doProcess(DocumentContext context) {
    CaseDocument doc = getCaseDocument(context);
    
    // NEW: Use user-confirmed classification if available
    if (doc.getClassificationStatus() == ClassificationStatus.CONFIRMED) {
        log.info("Using user-confirmed classification: {}", doc.getDocumentType());
        context.setDocumentType(doc.getDocumentType());
        context.setClassificationConfidence(1.0);
        return;
    }
    
    // ... existing AI classification logic ...
}
```

## 11. Implementation Phases

| Phase | Task | Duration | Status |
|-------|------|----------|--------|
| 1 | Data Model (DocumentGroup + CaseDocument + Migration) | 1d | ✅ Complete |
| 2 | DocumentGroupService + Repository | 0.5d | ✅ Complete |
| 3 | PdfMergeService | 1d | ✅ Complete |
| 4 | PreClassificationService + LLM Prompt | 1.5d | ✅ Complete |
| 5 | PreClassifyStreamHandler | 1d | ✅ Complete |
| 6 | ConfirmProcessStreamHandler | 1.5d | ✅ Complete |
| 7 | Workflow Modifications (Evidence bypass) | 0.5d | ✅ Complete |
| 8 | DTO Extensions | 0.5d | ✅ Complete |
| 9 | Unit Tests (29 tests total) | 2d | ✅ Complete |
| 10 | Documentation | 0.5d | ✅ Complete |

**Total Estimate**: ~10 days  
**Actual**: Implementation complete

## 12. Design Decisions

| Decision | Rationale |
|----------|-----------|
| Separate DocumentGroup table | Store group-level metadata (classification, merge info) independently |
| Two-phase stream (pre_classify -> confirm_and_process) | Allows user confirmation before expensive processing |
| User-optional merge | Not all same-type documents need merging |
| LLM order suggestion | AI can detect dates/sequence from content |
| Evidence via DocumentType | Simple initial approach; extensible later |
| Preserve source files | Users may need individual documents |
| Backward compatible | Existing file_processing type still works |

## 13. Future Considerations

1. **Bulk reclassification**: Allow users to move documents between groups
2. **Merge undo**: Allow splitting merged documents back
3. **Evidence validity tracking**: Track statement periods, expiry dates
4. **Auto-suggestions**: Suggest missing evidence based on visa type

## 14. References

- UI Screenshots: `ScreenShot_2026-01-04_*.png` in this directory
- Evidence Design: `EVIDENCE_DOCUMENTS_DESIGN.md`
- Current Workflow: `src/main/java/com/cosxai/legalcase/service/workflow/`
- Stream Handlers: `src/main/java/com/cosxai/legalcase/service/stream/handler/`

---

## 15. Implementation Notes (2026-01-05)

### Files Created

| Location | File | Purpose |
|----------|------|---------|
| `domain/` | `DocumentGroup.java` | Entity for document grouping with classification metadata |
| `repository/` | `DocumentGroupRepository.java` | JPA repository with custom queries |
| `service/` | `DocumentGroupService.java` | Group lifecycle management |
| `service/` | `PdfMergeService.java` | PDF merge using Apache PDFBox |
| `service/` | `PreClassificationService.java` | LLM-based classification with structured outputs |
| `service/stream/handler/` | `PreClassifyStreamHandler.java` | SSE handler for `pre_classify` |
| `service/stream/handler/` | `ConfirmProcessStreamHandler.java` | SSE handler for `confirm_and_process` |
| `dto/preclassify/` | `PreClassifyResult.java` | Internal classification result |
| `dto/preclassify/` | `ClassificationConfirmationPayload.java` | Request DTO |
| `dto/preclassify/` | `GroupConfirmation.java` | Per-group confirmation |
| `dto/preclassify/` | `PreClassifyResponse.java` | SSE response DTO |
| `dto/preclassify/` | `DocumentGroupResponse.java` | Group details for UI |
| `dto/preclassify/` | `DocumentOrderSuggestionResponse.java` | Order suggestion |
| `dto/preclassify/` | `GroupedDocumentResponse.java` | Document within group |
| `dto/preclassify/` | `UnclassifiedDocumentResponse.java` | Unclassified document |
| `db/migration/` | `V7_17__Add_Document_Classification_And_Merge_Support.sql` | Schema migration |
| `db/migration/` | `V7_19__Drop_Merged_Into_Document_Id_Column.sql` | Remove redundant column |

### Files Modified

| File | Changes |
|------|---------|
| `CaseDocument.java` | Added `documentGroup`, `mergeOrderIndex`, `requiresConsolidation`; `isMergedIntoAnother()` now uses DocumentGroup relationship |
| `ConversationConstants.java` | Added `MESSAGE_TYPE_PRE_CLASSIFY`, `MESSAGE_TYPE_CONFIRM_AND_PROCESS`, classification/merge event constants |
| `StreamConversationRequest.java` | Added `classificationConfirmation` field |
| `ProfileConsolidationNode.java` | Added filter for `requiresProfileConsolidation()` in `determineEligibleDocumentIds()` |
| `ClassificationNode.java` | Added schema-matching-only mode support |

### Test Coverage

| Test Class | Tests | Coverage |
|------------|-------|----------|
| `PreClassificationServiceTest` | 8 | LLM integration, fallback, progress, visa type |
| `DocumentGroupServiceTest` | 12 | CRUD, confirmation, evidence flag |
| `PdfMergeServiceTest` | 8 | Merge, upload, progress, error handling |
| **Total** | **28** | All pass ✅ |

> **Note**: `markSourceDocumentsAsMerged` test was removed - merge state now tracked at DocumentGroup level only.

### Key Implementation Decisions

1. **Pre-classification uses first-page preview** at 100 DPI for lightweight analysis
2. **LLM structured outputs** ensure JSON schema compliance
3. **Evidence documents** skip ProfileConsolidation via `requiresConsolidation=false`
4. **Merged documents** get `sourceType="MERGED"`; source docs derive merge state from `documentGroup.mergedDocumentId`
5. **Prompt template** configurable via `app.prompt.templates.pre-classifier`
6. **Merge tracking via DocumentGroup** - `CaseDocument.mergedIntoDocumentId` removed; use `documentGroup.mergedDocumentId` instead
7. **Upload-only documents** skip OCR via `DocumentType.requiresExtraction()` method

### Build Verification

```bash
mvn test-compile -q -DskipTests  # ✅ Compiles
mvn test -Dtest=PreClassificationServiceTest,DocumentGroupServiceTest,PdfMergeServiceTest
# Tests run: 29, Failures: 0, Errors: 0, Skipped: 0 ✅
```
