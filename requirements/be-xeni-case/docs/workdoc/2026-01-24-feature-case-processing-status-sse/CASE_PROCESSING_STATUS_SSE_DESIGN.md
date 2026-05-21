# Case Activity Tracking - Technical Design

## Overview

This document describes the technical design for the Case Activity tracking system, which provides a generic activity log for all case-related events with real-time SSE streaming and REST API endpoints.

---

## API Design

### 1. SSE Endpoint (Real-time)
```
GET /cases/{caseId}/activities/stream
Content-Type: text/event-stream
```

**Event Types:**
| Event | Description |
|-------|-------------|
| `activities_connected` | Initial snapshot on connect |
| `processing_status_update` | Real-time updates during processing |
| `processing_completed` | Processing finished |
| `processing_error` | Processing error |
| `activity_created` | New activity recorded |
| `heartbeat` | Keep-alive (every 30s) |

### 2. REST Endpoint (Paginated)
```
GET /cases/{caseId}/activities
GET /cases/{caseId}/activities?types=DOCUMENT_STATUS_CHANGED
Content-Type: application/json
```

### 3. Processing Status Endpoint
```
GET /cases/{caseId}/activities/status
Content-Type: application/json
```

### Activity Response Payload
```json
{
  "id": "activity-uuid",
  "caseId": "case-uuid",
  "documentId": "doc-uuid",
  "activityType": "DOCUMENT_STATUS_CHANGED",
  "previousStatus": "OCR_PROCESSING",
  "currentStatus": "OCR_COMPLETED",
  "stage": "OCR_PROCESSING",
  "progress": 50,
  "message": "OCR processing completed",
  "metadata": {},
  "targetType": "DOCUMENT",
  "targetId": "doc-uuid",
  "actorMemberId": "member-uuid",
  "actorName": "John Doe",
  "createdAt": "2026-01-24T10:30:00"
}
```

### Processing Status Response Payload
```json
{
  "caseId": "uuid",
  "isProcessing": true,
  "currentStage": "OCR_PROCESSING",
  "progressPercentage": 45,
  "currentDocumentId": "doc-uuid",
  "currentDocumentTitle": "Passport.pdf",
  "documents": [
    {
      "documentId": "doc-uuid",
      "title": "Passport.pdf",
      "status": "OCR_PROCESSING",
      "statusDisplayName": "OCR Processing",
      "isProcessing": true
    }
  ],
  "caseSummary": {
    "status": "READY_TO_FILL",
    "docStatus": "DOCUMENTATION_IN_PROGRESS",
    "totalDocuments": 5,
    "completedDocuments": 2,
    "processingDocuments": 1,
    "failedDocuments": 0,
    "pendingDocuments": 2
  },
  "timestamp": 1706094600000
}
```

---

## Database Schema: `case_activities`

```sql
CREATE TABLE case_activities (
    id              VARCHAR(36) PRIMARY KEY,
    case_id         VARCHAR(36) NOT NULL,
    document_id     VARCHAR(36),              -- NULL for case-level activities
    activity_type   VARCHAR(50) NOT NULL,     -- CASE_CREATED, DOCUMENT_STATUS_CHANGED, etc.
    previous_status VARCHAR(50),              -- Previous status (for status change activities)
    current_status  VARCHAR(50),              -- Current status
    stage           VARCHAR(50),              -- Processing stage (CLASSIFICATION, OCR_PROCESSING, etc.)
    progress        INTEGER,                  -- Progress percentage (0-100)
    message         TEXT,                     -- Human-readable message
    metadata        JSONB,                    -- Additional activity data
    -- New columns for expanded activity tracking
    target_type     VARCHAR(50),              -- CASE, DOCUMENT, PROFILE, VALIDATION_ISSUE
    target_id       VARCHAR(36),              -- ID of the target resource
    actor_member_id VARCHAR(36),              -- Who performed the action
    actor_name      VARCHAR(255),             -- Display name of actor
    workspace_id    VARCHAR(36) NOT NULL,
    created_by      VARCHAR(36),
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         BOOLEAN NOT NULL DEFAULT FALSE,

    CONSTRAINT fk_ca_case_id FOREIGN KEY (case_id) REFERENCES legal_cases(id) ON DELETE CASCADE,
    CONSTRAINT fk_ca_document_id FOREIGN KEY (document_id) REFERENCES case_documents(id) ON DELETE CASCADE
);

-- Indexes
CREATE INDEX idx_ca_case_id ON case_activities(case_id);
CREATE INDEX idx_ca_document_id ON case_activities(document_id);
CREATE INDEX idx_ca_workspace_id ON case_activities(workspace_id);
CREATE INDEX idx_ca_activity_type ON case_activities(activity_type);
CREATE INDEX idx_ca_created_at ON case_activities(created_at);
CREATE INDEX idx_ca_target_type ON case_activities(target_type);
CREATE INDEX idx_ca_case_created ON case_activities(case_id, created_at);
```

---

## Activity Types

| Category | Activity Type | Description | Document ID | Target Type |
|----------|--------------|-------------|-------------|-------------|
| **Case Lifecycle** | `CASE_CREATED` | Case was created | NULL | CASE |
| | `CASE_ACTIVATED` | Case was activated | NULL | CASE |
| | `CASE_UPDATED` | Case details updated | NULL | CASE |
| | `CASE_STATUS_CHANGED` | Case status changed | NULL | CASE |
| | `CASE_DELETED` | Case was deleted | NULL | CASE |
| **Document Processing** | `CASE_PROCESSING_STARTED` | Batch processing started | NULL | CASE |
| | `DOCUMENT_PROCESSING_STARTED` | Document processing started | Required | DOCUMENT |
| | `DOCUMENT_STATUS_CHANGED` | Document status transition | Required | DOCUMENT |
| | `DOCUMENT_PROCESSING_COMPLETED` | Document finished | Required | DOCUMENT |
| | `DOCUMENT_PROCESSING_FAILED` | Document failed | Required | DOCUMENT |
| | `CASE_PROCESSING_COMPLETED` | All documents processed | NULL | CASE |
| **Document Management** | `DOCUMENT_UPLOADED` | Document uploaded | Required | DOCUMENT |
| | `DOCUMENT_DELETED` | Document deleted | Required | DOCUMENT |
| **Profile** | `PROFILE_FIELD_UPDATED` | Profile field updated | Optional | PROFILE |
| | `PROFILE_CONSOLIDATED` | Profile consolidated | NULL | PROFILE |
| **Validation** | `VALIDATION_ISSUE_DETECTED` | Issue detected | Optional | VALIDATION_ISSUE |
| | `VALIDATION_ISSUE_RESOLVED` | Issue resolved | Optional | VALIDATION_ISSUE |
| | `VALIDATION_ISSUE_IGNORED` | Issue ignored | Optional | VALIDATION_ISSUE |
| **Team Assignment** | `ADVISOR_ASSIGNED` | Advisor assigned | NULL | CASE |
| | `ASSISTANT_ASSIGNED` | Assistant assigned | NULL | CASE |

---

## Entity Design

### `CaseActivity.java`

**Path:** `src/main/java/com/cosxai/legalcase/domain/CaseActivity.java`

```java
@Entity
@Table(name = "case_activities")
@Getter @Setter @Builder
@NoArgsConstructor @AllArgsConstructor
public class CaseActivity extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "case_id", nullable = false)
    private String caseId;

    @Column(name = "document_id")
    private String documentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false)
    private ActivityType activityType;

    @Column(name = "previous_status")
    private String previousStatus;

    @Column(name = "current_status")
    private String currentStatus;

    @Column(name = "stage")
    private String stage;

    @Column(name = "progress")
    private Integer progress;

    @Column(name = "message")
    private String message;

    @Type(JsonType.class)
    @Column(name = "metadata", columnDefinition = "jsonb")
    private Map<String, Object> metadata;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type")
    private TargetType targetType;

    @Column(name = "target_id")
    private String targetId;

    @Column(name = "actor_member_id")
    private String actorMemberId;

    @Column(name = "actor_name")
    private String actorName;

    public enum ActivityType {
        // Case Lifecycle
        CASE_CREATED, CASE_ACTIVATED, CASE_UPDATED, CASE_STATUS_CHANGED, CASE_DELETED,
        // Document Processing
        CASE_PROCESSING_STARTED, DOCUMENT_PROCESSING_STARTED, DOCUMENT_STATUS_CHANGED,
        DOCUMENT_PROCESSING_COMPLETED, DOCUMENT_PROCESSING_FAILED, CASE_PROCESSING_COMPLETED,
        // Document Management
        DOCUMENT_UPLOADED, DOCUMENT_DELETED,
        // Profile
        PROFILE_FIELD_UPDATED, PROFILE_CONSOLIDATED,
        // Validation
        VALIDATION_ISSUE_DETECTED, VALIDATION_ISSUE_RESOLVED, VALIDATION_ISSUE_IGNORED,
        // Team Assignment
        ADVISOR_ASSIGNED, ASSISTANT_ASSIGNED
    }

    public enum TargetType {
        CASE, DOCUMENT, PROFILE, VALIDATION_ISSUE
    }

    public static final class Stage {
        public static final String IDLE = "IDLE";
        public static final String CLASSIFICATION = "CLASSIFICATION";
        public static final String OCR_PROCESSING = "OCR_PROCESSING";
        public static final String VALIDATING = "VALIDATING";
        public static final String PROFILE_CONSOLIDATING = "PROFILE_CONSOLIDATING";
        public static final String COMPLETED = "COMPLETED";
        public static final String FAILED = "FAILED";
    }
}
```

---

## Repository Design

### `CaseActivityRepository.java`

```java
@Repository
public interface CaseActivityRepository extends JpaRepository<CaseActivity, String> {

    // Paginated activities for REST API
    @Query("SELECT a FROM CaseActivity a WHERE a.caseId = :caseId AND a.deleted = false ORDER BY a.createdAt DESC")
    Page<CaseActivity> findByCaseIdPaged(@Param("caseId") String caseId, Pageable pageable);

    // Filtered by activity types
    @Query("SELECT a FROM CaseActivity a WHERE a.caseId = :caseId AND a.activityType IN :activityTypes AND a.deleted = false ORDER BY a.createdAt DESC")
    Page<CaseActivity> findByCaseIdAndActivityTypesIn(@Param("caseId") String caseId,
            @Param("activityTypes") List<CaseActivity.ActivityType> activityTypes, Pageable pageable);

    // Get activities since timestamp (for SSE reconnection)
    @Query("SELECT a FROM CaseActivity a WHERE a.caseId = :caseId AND a.createdAt > :since AND a.deleted = false ORDER BY a.createdAt ASC")
    List<CaseActivity> findByCaseIdAndCreatedAtAfter(@Param("caseId") String caseId, @Param("since") LocalDateTime since);

    // Check if case has active processing
    @Query("""
        SELECT COUNT(a) > 0 FROM CaseActivity a WHERE a.caseId = :caseId
        AND a.activityType = 'CASE_PROCESSING_STARTED'
        AND NOT EXISTS (
            SELECT 1 FROM CaseActivity a2
            WHERE a2.caseId = :caseId
            AND a2.activityType = 'CASE_PROCESSING_COMPLETED'
            AND a2.createdAt > a.createdAt
        )
        """)
    boolean isProcessingActive(@Param("caseId") String caseId);
}
```

---

## Service Design

### `CaseActivityService.java`

```java
public interface CaseActivityService {

    // Record activities
    void recordCaseProcessingStarted(String caseId, int totalDocuments);
    void recordDocumentStatusChange(String caseId, String documentId,
        String previousStatus, String currentStatus, String stage, Integer progress, String message);
    void recordDocumentCompleted(String caseId, String documentId, String finalStatus);
    void recordDocumentFailed(String caseId, String documentId, String error);
    void recordCaseProcessingCompleted(String caseId);
    CaseActivity recordActivity(CaseActivity activity);

    // Query activities
    List<CaseActivity> getRecentActivities(String caseId, int limit);
    List<CaseActivity> getActivitiesSince(String caseId, LocalDateTime since);
    boolean isProcessingActive(String caseId);
    Page<CaseActivityDto> getActivities(String caseId, Pageable pageable);
    Page<CaseActivityDto> getActivitiesByTypes(String caseId, List<CaseActivity.ActivityType> activityTypes, Pageable pageable);

    // Build current status
    CaseActivityDto.ProcessingStatus buildCurrentStatus(String caseId);
}
```

---

## Controller Design

### `CaseActivityController.java`

```java
@RestController
@RequestMapping("/cases/{caseId}/activities")
@RequiredArgsConstructor
@Tag(name = "Case Activities", description = "Case activity tracking and streaming endpoints")
public class CaseActivityController {

    private final CaseActivityService activityService;
    private final CaseActivityStreamService streamService;

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamActivities(@PathVariable String caseId) {
        return streamService.streamCaseActivities(caseId);
    }

    @GetMapping
    public Page<CaseActivityDto> getActivities(
            @PathVariable String caseId,
            @RequestParam(required = false) List<CaseActivity.ActivityType> types,
            Pageable pageable) {
        if (types != null && !types.isEmpty()) {
            return activityService.getActivitiesByTypes(caseId, types, pageable);
        }
        return activityService.getActivities(caseId, pageable);
    }

    @GetMapping("/status")
    public CaseActivityDto.ProcessingStatus getProcessingStatus(@PathVariable String caseId) {
        return activityService.buildCurrentStatus(caseId);
    }
}
```

---

## Event Emission Points

Modify the following processing nodes to emit activities:

| Node/Service | Activity to Emit |
|--------------|-----------------|
| `DocumentProcessingWorkflow.execute()` | `CASE_PROCESSING_STARTED` |
| `PreprocessingNode.process()` | `DOCUMENT_PROCESSING_STARTED` |
| `ClassificationNode.process()` | `DOCUMENT_STATUS_CHANGED` (PENDING_CLASSIFICATION) |
| `TypedOcrProcessingNode.process()` | `DOCUMENT_STATUS_CHANGED` (OCR_PROCESSING -> OCR_COMPLETED/FAILED) |
| `ValidationNode.process()` | `DOCUMENT_STATUS_CHANGED` (VALIDATING -> VALIDATION_COMPLETED) |
| `ProfileConsolidationNode.process()` | `DOCUMENT_STATUS_CHANGED` (PROFILE_CONSOLIDATING -> COMPLETED) |
| `DocumentProcessingWorkflow.complete()` | `CASE_PROCESSING_COMPLETED` |

---

## Progress Calculation Logic

### Stage Priority (highest first)
```java
1. PENDING_CLASSIFICATION -> Stage: CLASSIFICATION
2. OCR_PROCESSING -> Stage: OCR_PROCESSING
3. VALIDATING -> Stage: VALIDATING
4. PROFILE_CONSOLIDATING -> Stage: PROFILE_CONSOLIDATING
5. All completed -> Stage: IDLE
```

### Progress Ranges

| Stage | Progress Range |
|-------|---------------|
| CLASSIFICATION | 0-10% |
| OCR_PROCESSING | 10-50% |
| VALIDATING | 50-80% |
| PROFILE_CONSOLIDATING | 80-100% |
| COMPLETED/IDLE | 100% |

---

## Configuration

### `application.yaml`

```yaml
sse:
  activities:
    heartbeat-interval-seconds: 30
    timeout-minutes: 60
```

### Constants (`ConversationConstants.java`)

```java
// Case Activity SSE Events
public static final String EVENT_ACTIVITIES_CONNECTED = "activities_connected";
public static final String EVENT_ACTIVITY_CREATED = "activity_created";

// Processing Status SSE Events (backward compatibility)
public static final String EVENT_STATUS_CONNECTED = "status_connected";
public static final String EVENT_PROCESSING_STATUS_UPDATE = "processing_status_update";
public static final String EVENT_PROCESSING_COMPLETED = "processing_completed";
public static final String EVENT_PROCESSING_ERROR = "processing_error";
public static final String EVENT_HEARTBEAT = "heartbeat";

// Processing Stages
public static final String STAGE_IDLE = "IDLE";
public static final String STAGE_CLASSIFICATION = "CLASSIFICATION";
public static final String STAGE_OCR_PROCESSING = "OCR_PROCESSING";
public static final String STAGE_VALIDATING = "VALIDATING";
public static final String STAGE_PROFILE_CONSOLIDATING = "PROFILE_CONSOLIDATING";
```

---

## Integration with Existing Infrastructure

| Component | Existing Class | Purpose |
|-----------|---------------|---------|
| SSE Event Creation | `SseEventUtils.createSseEvent()` | Format SSE events |
| Status Broadcasting | `ProcessingStatusStreamer` | Broadcast to connected clients |
| Document Repository | `CaseDocumentRepository` | Query document statuses |
| Case Repository | `LegalCaseRepository` | Query case details |
| Context Utils | `ContextUtils` | Workspace/member context handling |
| Reactor Context | `ReactorTenantContext` | Context propagation in Flux |

---

## Analytics Capabilities (Future)

With activity logs, the following analytics become possible:
- **Average processing time** per document type
- **Bottleneck identification** - which stage takes longest
- **Failure rate tracking** - by stage, document type
- **Processing throughput** - documents/hour
- **User activity patterns** - peak processing times
- **Audit trail** - who did what and when
- **Activity feed** - real-time case activity timeline
