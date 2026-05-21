# Case Activity Tracking & SSE Endpoint

**Branch:** `feature/case-processing-status-sse`
**Created:** 2026-01-24
**Updated:** 2026-01-24 (Integrated event emission into GroupProcessingService)
**Status:** Implementation Completed - Tests pending
**Author:** AI Assistant

---

## Overview

Generic case activity tracking system that provides real-time SSE streaming and REST API for all case-related activities including:
- Case lifecycle (creation, activation, status changes)
- Document processing events
- Profile updates
- Validation issues
- Team assignments
- Future extensibility

### Architecture Decision: Event Log Based

**Rationale:** Using event logs (case activities) provides a complete audit trail of all case-related changes, enables "time to process" analytics, and allows history reconstruction after SSE disconnection.

---

## Design Documents

| Document | Description |
|----------|-------------|
| [CASE_PROCESSING_STATUS_SSE_DESIGN.md](CASE_PROCESSING_STATUS_SSE_DESIGN.md) | Complete technical design document |

---

## API Endpoints

### 1. SSE Endpoint (Real-time)
```
GET /cases/{caseId}/activities/stream
Content-Type: text/event-stream
```

### 2. REST Endpoint (Paginated)
```
GET /cases/{caseId}/activities
GET /cases/{caseId}/activities?types=DOCUMENT_STATUS_CHANGED,CASE_PROCESSING_COMPLETED
Content-Type: application/json
```

### 3. Processing Status (Quick Check)
```
GET /cases/{caseId}/activities/status
Content-Type: application/json
```

---

## Implementation Status

| Phase | Task | Status |
|-------|------|--------|
| 1 | Database Migration & Entity | [x] Completed |
| 2 | Repository with Pagination & Filtering | [x] Completed |
| 3 | Service Layer (merged) | [x] Completed |
| 4 | Controller with REST + SSE | [x] Completed |
| 5 | Event Emission in Processing Pipeline | [x] Completed |
| 6 | Tests | [ ] Pending |

---

## Files Created/Modified

### New Files (Refactored from DocumentProcessingEvent)

| File | Path | Description |
|------|------|-------------|
| Migration | `db/migration/V7_23__Create_Case_Activities.sql` | Create `case_activities` table |
| Entity | `domain/CaseActivity.java` | Activity entity with expanded ActivityType enum |
| Repository | `repository/CaseActivityRepository.java` | Activity queries with pagination |
| Service Interface | `service/CaseActivityService.java` | Combined event recording + status building |
| Service Impl | `service/impl/CaseActivityServiceImpl.java` | Full implementation |
| Stream Service | `service/CaseActivityStreamService.java` | SSE streaming |
| Controller | `controller/CaseActivityController.java` | REST + SSE endpoints |
| DTO | `dto/CaseActivityDto.java` | Response DTO with inner classes |

### Modified Files

| File | Path | Changes |
|------|------|---------|
| Constants | `service/stream/ConversationConstants.java` | Added `EVENT_ACTIVITIES_CONNECTED`, `EVENT_ACTIVITY_CREATED` |
| Config | `resources/application.yaml` | Renamed `sse.status` to `sse.activities` |

### Removed Files (Replaced)

| File | Replaced By |
|------|-------------|
| `DocumentProcessingEvent.java` | `CaseActivity.java` |
| `DocumentProcessingEventRepository.java` | `CaseActivityRepository.java` |
| `DocumentProcessingEventService.java` | `CaseActivityService.java` |
| `DocumentProcessingEventServiceImpl.java` | `CaseActivityServiceImpl.java` |
| `CaseProcessingStatusService.java` | Merged into `CaseActivityService.java` |
| `CaseProcessingStatusServiceImpl.java` | Merged into `CaseActivityServiceImpl.java` |
| `CaseProcessingStatusStreamService.java` | `CaseActivityStreamService.java` |
| `CaseStatusStreamController.java` | `CaseActivityController.java` |
| `CaseProcessingStatusResponse.java` | `CaseActivityDto.java` |

---

## Activity Types

```java
// Case Lifecycle
CASE_CREATED, CASE_ACTIVATED, CASE_UPDATED, CASE_STATUS_CHANGED, CASE_DELETED

// Document Processing
CASE_PROCESSING_STARTED, DOCUMENT_PROCESSING_STARTED, DOCUMENT_STATUS_CHANGED,
DOCUMENT_PROCESSING_COMPLETED, DOCUMENT_PROCESSING_FAILED, CASE_PROCESSING_COMPLETED

// Document Management
DOCUMENT_UPLOADED, DOCUMENT_DELETED

// Profile
PROFILE_FIELD_UPDATED, PROFILE_CONSOLIDATED

// Validation
VALIDATION_ISSUE_DETECTED, VALIDATION_ISSUE_RESOLVED, VALIDATION_ISSUE_IGNORED

// Team Assignment
ADVISOR_ASSIGNED, ASSISTANT_ASSIGNED
```

## Target Types

```java
CASE, DOCUMENT, PROFILE, VALIDATION_ISSUE
```

## Group Status Flow

```
DRAFT → CLASSIFYING → PENDING_REVIEW → MERGED → PROCESSING → COMPLETED
        (ING)                                    (ING)
```

**Processing States (*ING):** `CLASSIFYING`, `PROCESSING`
- SSE connection stays open while any group is in a processing state
- SSE auto-closes when no group is processing

## SSE Response Payload

```json
{
  "caseId": "uuid",
  "isProcessing": true,
  "currentStage": "CLASSIFYING",
  "completeness": 33,
  "groups": [
    {
      "groupId": "...",
      "groupName": "Financial Documents",
      "status": "CLASSIFYING",
      "statusDisplayName": "Classifying",
      "isProcessing": true,
      "needsReview": false,
      "category": "FINANCIAL",
      "pageCount": 5
    }
  ],
  "summary": {
    "total": 3,
    "ready": 1,
    "needReview": 1,
    "processing": 1
  },
  "timestamp": 1706094600000
}
```

---

## Progress Calculation Logic

| Stage | Progress Range |
|-------|---------------|
| CLASSIFICATION | 0-10% |
| OCR_PROCESSING | 10-50% |
| VALIDATING | 50-80% |
| PROFILE_CONSOLIDATING | 80-100% |
| COMPLETED/IDLE | 100% |

---

## Manual Testing

```bash
# Connect to SSE activity stream
curl -N "http://localhost:8087/cases/{caseId}/activities/stream" \
  -H "Authorization: Bearer {token}"

# Get paginated activities
curl "http://localhost:8087/cases/{caseId}/activities?page=0&size=20" \
  -H "Authorization: Bearer {token}"

# Get activities filtered by type
curl "http://localhost:8087/cases/{caseId}/activities?types=DOCUMENT_STATUS_CHANGED" \
  -H "Authorization: Bearer {token}"

# Get current processing status
curl "http://localhost:8087/cases/{caseId}/activities/status" \
  -H "Authorization: Bearer {token}"
```

## E2E Tests

E2E tests are located in `be-e2e-test/tests/streaming/test_case_activities_stream.py`:

```bash
# Run from be-e2e-test directory
cd be-e2e-test
source .venv/bin/activate

# Run activities stream tests
pytest tests/streaming/test_case_activities_stream.py -v

# Run all streaming tests
pytest tests/streaming/ -v -m streaming
```

**Test Classes:**
- `TestCaseActivitiesStream` - Basic SSE connection and status tests
- `TestCaseActivitiesEventTypes` - Event type validation
- `TestCaseActivitiesRestEndpoints` - REST API tests
- `TestCaseActivitiesWithProcessing` - Integration with processing workflow
- `TestCaseActivitiesEdgeCases` - Error handling and edge cases

---

## References

- Existing SSE infrastructure: `ConversationStreamController.java`
- Status broadcasting: `ProcessingStatusStreamer.java`
- Event utilities: `SseEventUtils.java`
- Document status: `CaseDocument.DocumentStatus`
