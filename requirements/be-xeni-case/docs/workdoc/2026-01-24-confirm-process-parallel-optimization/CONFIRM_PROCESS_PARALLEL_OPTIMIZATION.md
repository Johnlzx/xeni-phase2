# ConfirmProcessStreamHandler Parallel Optimization

## Overview

Applied the `ParallelExecutor` pattern from `PreClassifyStreamHandler` to `ConfirmProcessStreamHandler.processGroups()` to improve processing speed, add rate limiting, and provide better progress tracking.

**Note:** Chunking is NOT needed because `TypedOcrProcessingNode` already handles page-level parallel processing with `ParallelExecutor`.

---

## Changes Made

### 1. New Configuration Class

**File:** `src/main/java/com/cosxai/legalcase/config/GroupProcessingConfig.java`

```java
@Data
@Component
@ConfigurationProperties(prefix = "app.group-processing")
public class GroupProcessingConfig {
    private Parallelism parallelism = new Parallelism();
    private Timeout timeout = new Timeout();

    @Data
    public static class Parallelism {
        private int groups = 5;  // Max concurrent group processing tasks
    }

    @Data
    public static class Timeout {
        private int totalWorkflowSeconds = 600;
        private boolean allowPartialSuccess = true;
    }
}
```

### 2. New SSE Event Constant

**File:** `src/main/java/com/cosxai/legalcase/service/stream/ConversationConstants.java`

```java
public static final String EVENT_GROUP_PROCESSING_PROGRESS = "group_processing_progress";
```

### 3. Refactored processGroups Method

**File:** `src/main/java/com/cosxai/legalcase/service/stream/handler/ConfirmProcessStreamHandler.java`

**Before:**
```java
List<CompletableFuture<DocumentProcessingResponse>> futures = new ArrayList<>();
for (String groupId : groupIds) {
    CompletableFuture<DocumentProcessingResponse> future = support.supplyAsync(() -> {...});
    futures.add(future);
}
CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
```

**After:**
```java
List<ParallelTask<DocumentProcessingResponse>> tasks = groupIds.stream()
    .map(groupId -> ParallelTask.of(groupId, () -> {...}))
    .toList();

ExecutionResult<DocumentProcessingResponse> executionResult = parallelExecutor.executeParallel(
    tasks,
    groupProcessingConfig.getParallelism().getGroups(),
    "GROUP_PROCESSING",
    (done, total) -> support.emitProgress(sink, EVENT_GROUP_PROCESSING_PROGRESS, done, total)
);

if (executionResult.hasFailures()) {
    log.warn("Group processing had {} failures...", executionResult.failureCount());
}
```

### 4. Configuration (application.yaml)

```yaml
app:
  group-processing:
    parallelism:
      groups: ${GROUP_PROCESSING_PARALLELISM:5}
    timeout:
      total-workflow-seconds: ${GROUP_PROCESSING_TIMEOUT_TOTAL:600}
      allow-partial-success: ${GROUP_PROCESSING_ALLOW_PARTIAL:true}
```

---

## Improvements

| Feature | Before | After |
|---------|--------|-------|
| Rate Limiting | None (unbounded) | Semaphore-based (5 permits) |
| Progress Events | Only final summary | Per-group `group_processing_progress` SSE events |
| Error Handling | Try-catch per future | `ExecutionResult` with structured failures |

---

## SSE Event Timeline

```
Time -->
  |
  +-- EVENT_CONVERSATION_MESSAGE (user confirmation)
  |
  +-- EVENT_CONVERSATION_MESSAGE (processing started)
  |
  +-- group_processing_progress (1/5, 2/5, ... 5/5)  [NEW]
  |
  +-- EVENT_CONVERSATION_MESSAGE (profile summary)
  |
  +-- [Stream Complete]
```

---

## Why No Chunking?

The `TypedOcrProcessingNode` already uses `ParallelExecutor` internally for page-level parallel processing:

```java
// TypedOcrProcessingNode.java (lines 315-326)
ExecutionResult<SegmentResult> executionResult = parallelExecutor.executeParallel(
    parallelTasks,
    aiApiRateLimit,  // Rate limit AI API calls
    "OCR_SEGMENTS",
    (done, total) -> log.debug("OCR segment progress: {}/{}", done, total));
```

So chunking at the group level would be redundant - the parallel optimization happens at the segment/page level within each group.

---

## Files Changed

| File | Change |
|------|--------|
| `config/GroupProcessingConfig.java` | **NEW** - Configuration class |
| `stream/ConversationConstants.java` | Added `EVENT_GROUP_PROCESSING_PROGRESS` |
| `stream/handler/ConfirmProcessStreamHandler.java` | Injected ParallelExecutor, refactored processGroups(), fixed group status check |
| `controller/CaseController.java` | Fixed visaType not being passed to createEmptyCase |
| `resources/application.yaml` | Added `app.group-processing` section |
| `be-e2e-test/clients/sse_client.py` | Fixed SSE parser for Spring WebFlux wrapped format |
| `be-e2e-test/tests/streaming/test_confirm_process_parallel.py` | **NEW** - E2E tests for parallel group processing |
| `be-e2e-test/models/legalcase.py` | Added GROUP_PROCESSING_PROGRESS event type |

---

## Bug Fixes (Discovered During E2E Testing)

### 1. CaseController visaType Not Passed

**File:** `controller/CaseController.java`

The `createEmptyCase` endpoint was ignoring the `visaType` field from the request.

**Before:**
```java
String title = request != null ? request.getTitle() : null;
String description = request != null ? request.getDescription() : null;
// visaType was ignored!
```

**After:**
```java
String title = request != null ? request.getTitle() : null;
String description = request != null ? request.getDescription() : null;
VisaType visaType = request != null ? request.getVisaType() : null;
// visaType is now passed to createEmptyCase
```

### 2. ConfirmProcessStreamHandler Wrong Group Status Check

**File:** `stream/handler/ConfirmProcessStreamHandler.java`

The handler was checking for `GroupStatus.MERGED`, but after pre-classification groups have `DRAFT` status.

**Before:**
```java
// Comment said PENDING_REVIEW but code checked MERGED
List<DocumentGroup> pendingGroups = documentGroupRepository.findByCaseIdAndStatus(
        caseId, GroupStatus.MERGED);
```

**After:**
```java
// Fixed to check DRAFT status (groups created by pre-classification)
List<DocumentGroup> pendingGroups = documentGroupRepository.findByCaseIdAndStatus(
        caseId, GroupStatus.DRAFT);
```

### 3. SSE Client Parser Fix (E2E Test Infrastructure)

**File:** `be-e2e-test/clients/sse_client.py`

Spring WebFlux wraps SSE events with extra `data:` prefix, breaking standard parsing.

**Issue:**
```
data:event: stream_connected
data:data: {"timestamp":...}
```

**Fix:** Updated parser to handle wrapped format:
```python
if data_content.startswith("event:"):
    # Wrapped event type: data:event: foo
    current_event.event = data_content[6:].strip()
elif data_content.startswith("data:"):
    # Wrapped data: data:data: {...}
    data_lines.append(data_content[5:].strip())
```

---

## Verification

1. **Compile:** `mvn compile` - SUCCESS
2. **E2E Tests:** `be-e2e-test/tests/streaming/test_confirm_process_parallel.py` - **6 PASSED, 1 SKIPPED**

### E2E Test Coverage

| Test | Description |
|------|-------------|
| `test_group_processing_progress_events_emitted` | Verifies `group_processing_progress` SSE events with current/total/percentage |
| `test_all_groups_processed_successfully` | Verifies all groups reach COMPLETED status |
| `test_parallel_processing_performance` | Tracks duration and verifies completion |
| `test_conversation_message_sequence` | Verifies expected event sequence |
| `test_partial_failure_handling` | Verifies graceful handling of partial failures |
| `test_progress_event_increments_correctly` | Verifies progress increments from 1 to total |

### Running E2E Tests

```bash
cd be-e2e-test
source .venv/bin/activate
pytest tests/streaming/test_confirm_process_parallel.py -v
```

**Test Results (2026-01-24):**
```
6 passed, 1 skipped in 1001.32s (0:16:41)
```

### Manual Verification

Process multiple groups and verify:
- SSE events for `group_processing_progress` are emitted
- Rate limiting respects configured parallelism (default: 5)
- Failures are logged with structured error messages
