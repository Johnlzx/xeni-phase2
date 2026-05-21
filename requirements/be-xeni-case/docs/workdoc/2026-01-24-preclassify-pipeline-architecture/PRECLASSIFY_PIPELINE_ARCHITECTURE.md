# PreClassifyStreamHandler Pipeline Architecture

## Overview

The `PreClassifyStreamHandler` implements a sophisticated multi-phase pipeline for document pre-classification with parallel processing, chunking support, and async persistence. This document provides comprehensive diagrams and explanations of the pipeline flow.

---

## High-Level Pipeline Flow

```
                         +-------------------+
                         |   User Request    |
                         |  (Storage IDs)    |
                         +--------+----------+
                                  |
                                  v
                    +-------------+-------------+
                    |    Check File Count       |
                    |  >= minFilesForChunking?  |
                    +-------------+-------------+
                           |            |
                     YES   |            |   NO
                           v            v
              +------------+--+    +---+-----------+
              |   CHUNKED     |    |   STANDARD    |
              |  PROCESSING   |    |  PROCESSING   |
              +---------------+    +---------------+
                           \        /
                            \      /
                             v    v
                    +--------+----+--------+
                    |  Final Response &    |
                    |  Stream Complete     |
                    +----------------------+
```

---

## 5-Phase Workflow Model

```
+===========================================================================+
|                        PreClassifyStreamHandler                            |
+===========================================================================+

  PHASE 1          PHASE 2           PHASE 3          PHASE 4       PHASE 5
    INIT          EXTRACTION      CLASSIFICATION     GROUPING      FINALIZE
   (0%)            (20%)             (60%)            (90%)         (100%)
     |               |                 |                |              |
     v               v                 v                v              v
+---------+    +-----------+    +-------------+    +----------+    +--------+
| Create  |    | Extract   |    | Classify    |    | Group    |    | Build  |
| Pending | -> | Pages     | -> | Pages with  | -> | Pages by | -> |Response|
| Docs    |    | (Parallel)|    | LLM (Batch) |    | Category |    | & Emit |
+---------+    +-----------+    +-------------+    +----------+    +--------+
     |               |                 |                |              |
     v               v                 v                v              v
  Storage         PageInfo         DocumentType      Assign to     Complete
  -> Docs       -> DocPages       + Confidence     DocumentGroup    Stream
```

---

## Standard Processing Flow (Small File Sets)

```
+------------------------------------------------------------------+
|                    STANDARD PROCESSING                            |
|                    (< minFilesForChunking)                        |
+------------------------------------------------------------------+

     +------------------+
     | Phase 1: INIT    |
     +--------+---------+
              |
              v
    +--------------------+
    | Find/Create        |
    | UNCLASSIFIED Group |
    +--------------------+
              |
              v
    +--------------------+
    | Fetch CloudFiles   |
    | from Storage API   |
    | (with pre-extracted|
    |  pages + URLs)     |
    +--------------------+
              |
              v
    +--------------------+
    | Create CaseDocument|
    | entities (PENDING) |
    +--------------------+
              |
              v
    +--------------------+
    | Emit Conversation  |
    | Messages (SSE)     |
    +--------------------+
              |
              v
     +--------+---------+
     | Phase 2: EXTRACT |
     +--------+---------+
              |
              v
   +----------------------+
   |   PARALLEL TASKS     |
   |   (ParallelExecutor) |
   +----------------------+
   |                      |
   |  +-------+  +-------+
   |  | Doc 1 |  | Doc 2 | ...
   |  +---+---+  +---+---+
   |      |          |
   |      v          v
   |  +---------+ +---------+
   |  | Create  | | Create  |
   |  | Pages   | | Pages   |
   |  | from    | | from    |
   |  | PageInfo| | PageInfo|
   |  +---------+ +---------+
   +----------------------+
              |
              v
    +--------------------+
    | Batch Save All     |
    | DocumentPage       |
    +--------------------+
              |
              v
     +--------+----------+
     | Phase 3: CLASSIFY |
     +--------+----------+
              |
              v
    +------------------------+
    | Sort Pages by:         |
    | 1. Document CreatedAt  |
    | 2. Page Index          |
    +------------------------+
              |
              v
    +------------------------+
    | Partition into Batches |
    | (batchSize from config)|
    +------------------------+
              |
              v
   +----------------------+
   |   PARALLEL BATCHES   |
   |   (Cross-Document)   |
   +----------------------+
   |                      |
   |  +--------+ +--------+
   |  |Batch 1 | |Batch 2 | ...
   |  | 15 pgs | | 15 pgs |
   |  +---+----+ +---+----+
   |      |          |
   |      v          v
   |  +----------+ +----------+
   |  | LLM Call | | LLM Call |
   |  | Classify | | Classify |
   |  +----------+ +----------+
   +----------------------+
              |
              v
    +--------------------+
    | Persist Results    |
    | (Synchronous)      |
    +--------------------+
              |
              v
     +--------+----------+
     | Phase 4: GROUPING |
     +--------+----------+
              |
              v
    +------------------------+
    | PageGroupingService    |
    | .groupClassifiedPages()|
    +------------------------+
              |
              v
     +--------+----------+
     | Phase 5: FINALIZE |
     +--------+----------+
              |
              v
    +--------------------+
    | Build Response     |
    | Update Conversation|
    | Emit Complete Event|
    | sink.complete()    |
    +--------------------+
```

---

## Chunked Processing Flow (Large File Sets)

```
+------------------------------------------------------------------+
|                    CHUNKED PROCESSING                             |
|                    (>= minFilesForChunking)                       |
+------------------------------------------------------------------+

     +------------------+
     | Phase 1: INIT    |
     +--------+---------+
              |
              v
    +------------------------+
    | Partition Storage IDs  |
    | into Chunks            |
    | (chunkSize from config)|
    +------------------------+
              |
              v
    +------------------------+
    | Initialize:            |
    | - allDocuments = []    |
    | - allPages = []        |
    | - pendingPersistence   |
    |   = ConcurrentQueue    |
    +------------------------+
              |
              v
+-------------+---------------+
|        FOR EACH CHUNK       |
|      (chunkIndex = 0..N)    |
+-----------------------------+
              |
              v
    +------------------------+
    | Check Workflow Timeout |
    | (totalWorkflowSeconds) |
    +----------+-------------+
         |           |
      TIMEOUT     CONTINUE
         |           |
         v           v
    +--------+  +-----------+
    | BREAK  |  | Process   |
    | (early)|  | Chunk     |
    +--------+  +-----+-----+
                      |
                      v
           +--------------------+
           | processChunk()     |
           +--------------------+
           |                    |
           | +----------------+ |
           | | Init Documents | |
           | | for Chunk      | |
           | +-------+--------+ |
           |         |          |
           |         v          |
           | +----------------+ |
           | | Phase 2:       | |
           | | EXTRACTION     | |
           | | (Parallel)     | |
           | +-------+--------+ |
           |         |          |
           |         v          |
           | +----------------+ |
           | | Phase 3:       | |
           | | CLASSIFICATION | |
           | | (Async Persist)| |
           | +-------+--------+ |
           |         |          |
           +--------------------+
                      |
                      v
           +--------------------+
           | Accumulate Results |
           | allDocuments.addAll|
           | allPages.addAll    |
           +--------------------+
                      |
                      v
           +--------------------+
           | Emit Chunk Progress|
           | (chunkProgress SSE)|
           +--------------------+
                      |
                      v
              [Next Chunk Loop]
                      |
+---------------------+--------------------+
|            ALL CHUNKS COMPLETE           |
+------------------------------------------+
              |
              v
    +------------------------+
    | Emit Conversation Msgs |
    | for All Documents      |
    +------------------------+
              |
              v
    +------------------------+
    | Wait for Pending       |
    | Async Persistence      |
    | (with timeout)         |
    +------------------------+
              |
              v
     +--------+----------+
     | Phase 4: GROUPING |
     +--------+----------+
              |
              v
    +------------------------+
    | Group ALL Pages        |
    | (cross-chunk grouping) |
    +------------------------+
              |
              v
     +--------+----------+
     | Phase 5: FINALIZE |
     +--------+----------+
```

---

## Async Persistence Pattern (Chunked Mode)

```
+------------------------------------------------------------------+
|                  ASYNC PERSISTENCE FLOW                           |
+------------------------------------------------------------------+

                    Classification Task
                           |
                           v
              +------------------------+
              | classifyPageBatch()    |
              | (returns results)      |
              +------------------------+
                           |
                           v
              +------------------------+
              | isAsyncPersistence?    |
              +----------+-------------+
                    YES  |       NO
                         |        |
          +--------------+        +-------------+
          v                                     v
   +----------------+                  +----------------+
   | persistResults |                  | persistResults |
   | Async()        |                  | (Synchronous)  |
   +-------+--------+                  +----------------+
           |
           v
   +-------------------+
   | CompletableFuture |
   | (runs on virtual  |
   |  thread executor) |
   +-------------------+
           |
           v
   +-------------------+
   | Add to pending    |
   | Queue             |
   +-------------------+
           |
           v
   [Continue with next batch - no waiting]

                    ...

   After ALL Chunks Complete:
           |
           v
   +------------------------+
   | waitForPendingPersist()|
   +------------------------+
           |
           v
   +------------------------+
   | CompletableFuture      |
   | .allOf().get(timeout)  |
   +------------------------+
           |
      +----+----+
      |         |
   SUCCESS   TIMEOUT
      |         |
      v         v
   [Continue] [Log Warning]
              [Continue with
               partial data]
```

---

## ParallelExecutor Integration

```
+------------------------------------------------------------------+
|                  ParallelExecutor Usage                           |
+------------------------------------------------------------------+

+----------------------------+
| Input: List<ParallelTask>  |
+----------------------------+
            |
            v
+----------------------------+
| Create VirtualThread       |
| Executor (unlimited)       |
+----------------------------+
            |
            v
+----------------------------+
| Create Semaphore           |
| (if rateLimitPermits > 0)  |
+----------------------------+
            |
            v
+-----------------------------------+
|     PARALLEL EXECUTION            |
|                                   |
|  +--------+  +--------+  +------+ |
|  | Task 1 |  | Task 2 |  | ...  | |
|  +---+----+  +---+----+  +--+---+ |
|      |           |          |     |
|      v           v          v     |
|  [Acquire Semaphore Permit]       |
|      |           |          |     |
|      v           v          v     |
|  [Execute on Virtual Thread]      |
|      |           |          |     |
|      v           v          v     |
|  [Release Semaphore]              |
|      |           |          |     |
|      v           v          v     |
|  [Invoke Progress Callback]       |
|                                   |
+-----------------------------------+
            |
            v
+----------------------------+
| Collect Results            |
| - successes: List<T>       |
| - failures: List<TaskFail> |
+----------------------------+
            |
            v
+----------------------------+
| Return ExecutionResult<T>  |
+----------------------------+
```

---

## Cross-Document Page Classification

```
+------------------------------------------------------------------+
|              CROSS-DOCUMENT BATCH CLASSIFICATION                  |
+------------------------------------------------------------------+

Before Sorting:
+----------+  +----------+  +----------+
|  Doc A   |  |  Doc B   |  |  Doc C   |
| (newer)  |  | (oldest) |  | (middle) |
+----------+  +----------+  +----------+
| Page 0   |  | Page 0   |  | Page 0   |
| Page 1   |  | Page 1   |  | Page 1   |
| Page 2   |  | Page 2   |  | Page 2   |
+----------+  +----------+  +----------+

After Sorting (by doc.createdAt, then pageIndex):
+--------------------------------------------------+
| B-0 | B-1 | B-2 | C-0 | C-1 | C-2 | A-0 | A-1 | A-2 |
+--------------------------------------------------+
  |     |     |     |     |     |     |     |     |
  +-----+-----+     +-----+-----+     +-----+-----+
        |                 |                 |
        v                 v                 v
   +---------+       +---------+       +---------+
   | Batch 1 |       | Batch 2 |       | Batch 3 |
   | (15 pgs)|       | (15 pgs)|       | (15 pgs)|
   +---------+       +---------+       +---------+
        |                 |                 |
        +--------+--------+                 |
                 |                          |
                 v                          v
         [PARALLEL LLM CALLS]
```

---

## WorkflowContext State Machine

```
+------------------------------------------------------------------+
|                    WorkflowContext State                          |
+------------------------------------------------------------------+

+---------------------------+
| WorkflowContext           |
+---------------------------+
| - sink: FluxSink<String>  |
| - caseId: String          |
| - currentPhase: Phase     |
| - phaseFailures: Map      |
| - currentMessageId: String|
+---------------------------+

State Transitions:
                         enterPhase(INIT)
           +------------------+------------------+
           |                  |                  |
           v                  v                  v
     +----------+       +----------+       +----------+
     |   INIT   |  -->  |EXTRACTION|  -->  |CLASSIFIC.|
     |   (0%)   |       |  (20%)   |       |  (60%)   |
     +----------+       +----------+       +----------+
           |                  |                  |
           |   recordFailures |   recordFailures |
           |        |         |        |         |
           v        v         v        v         v
     +----------+       +----------+       +----------+
     | phaseFailures[INIT]      | phaseFailures[EXTRACT] |
     +----------+       +----------+       +----------+
                                                 |
                         +------------------------+
                         |
                         v
                   +----------+       +----------+
              -->  | GROUPING |  -->  | FINALIZE |
                   |  (90%)   |       |  (100%)  |
                   +----------+       +----------+
                         |                  |
                         v                  v
                   [Group Pages]      [sink.complete()]

Error Path:
           +----------+
           |  fail()  |
           +----------+
                |
                v
      +--------------------+
      | emitError(sink,    |
      |   message)         |
      +--------------------+
                |
                v
      +--------------------+
      | sink.complete()    |
      +--------------------+
```

---

## Configuration Hierarchy

```
+------------------------------------------------------------------+
|                    PreClassifyConfig                              |
+------------------------------------------------------------------+

app:
  preclassify:
    +-- parallelism:
    |     +-- extraction: 8        # Max concurrent page extraction
    |     +-- classification: 5    # Max concurrent LLM calls
    |     +-- persistence: 8       # Max async persistence ops
    |
    +-- classification:
    |     +-- batch-size: 15       # Pages per LLM batch
    |     +-- async-persistence: true
    |
    +-- chunking:
    |     +-- enabled: true
    |     +-- chunk-size: 20       # Files per chunk
    |     +-- min-files-for-chunking: 10
    |
    +-- timeout:
          +-- total-workflow-seconds: 600  # 10 min
          +-- single-task-seconds: 90
          +-- allow-partial-success: true
```

---

## SSE Event Timeline

```
+------------------------------------------------------------------+
|                    SSE Event Stream                               |
+------------------------------------------------------------------+

Time -->
  |
  v
  +-- EVENT_CONVERSATION_MESSAGE (user msg with attachments)
  |
  +-- EVENT_CONVERSATION_MESSAGE (processing started msg)
  |
  +-- EVENT_CLASSIFICATION_STARTED (documentCount, caseId)
  |
  +-- pageExtractionProgress (1/N, 2/N, ... N/N)
  |       |
  |       +-- (Phase 2: Extraction progress)
  |
  +-- classificationProgress (1/M, 2/M, ... M/M)
  |       |
  |       +-- (Phase 3: Classification progress per batch)
  |
  +-- chunkProgress (1/K, 2/K, ... K/K)  [Chunked mode only]
  |       |
  |       +-- (Overall chunk progress)
  |
  +-- EVENT_CONVERSATION_MESSAGE (final result msg)
  |
  +-- EVENT_CLASSIFICATION_COMPLETE (PreClassifyResponse)
  |
  +-- [Stream Complete]
```

---

## Comparison: Standard vs Chunked Processing

```
+------------------------------------------------------------------+
|              PROCESSING MODE COMPARISON                           |
+------------------------------------------------------------------+

                    STANDARD                    CHUNKED
                    --------                    -------
File Count:         < 10 files                  >= 10 files

Memory Profile:
  +----------+                      +----------+
  | All docs |                      | Chunk 1  | -> Release
  | in memory|                      +----------+
  | at once  |                      | Chunk 2  | -> Release
  +----------+                      +----------+
                                    | Chunk 3  | -> Release
                                    +----------+

Persistence:
  +----------------+                +----------------+
  | Synchronous    |                | Async (virtual |
  | (wait for all) |                |  threads)      |
  +----------------+                +----------------+

Progress:
  +----------------+                +----------------+
  | Per-batch      |                | Per-batch +    |
  | progress only  |                | per-chunk      |
  +----------------+                +----------------+

Timeout:
  +----------------+                +----------------+
  | Task-level     |                | Task-level +   |
  | only           |                | workflow-level |
  +----------------+                +----------------+

Error Handling:
  +----------------+                +----------------+
  | All or nothing |                | Partial success|
  | (on failure)   |                | (continue on   |
  +----------------+                |  chunk failure)|
                                    +----------------+
```

---

## Key Design Decisions

1. **Cross-Document Batching**: Pages from different documents are batched together for LLM classification, sorted by document creation time. This improves throughput and allows the LLM to see related pages together.

2. **Virtual Threads**: Uses JDK 21+ virtual threads for unlimited concurrency without queue rejection. Semaphore-based rate limiting controls API call frequency.

3. **Async Persistence in Chunked Mode**: Classification results are persisted in background threads, allowing the next chunk to start processing immediately.

4. **Timeout Protection**: Workflow-level timeout prevents infinite processing. Partial success mode returns whatever was processed before timeout.

5. **Pre-extracted Pages**: Relies on storage service to pre-extract pages from PDFs/documents, eliminating local extraction overhead.

---

## Enhancement: Parallel Chunks + Concurrent Sessions

### Architecture

```
Session 1:
  ┌─ Chunk1 ─┐
  ├─ Chunk2 ─┼─→ [Wait All] ─→ GROUPING (@Lock) ─→ Done
  └─ Chunk3 ─┘
     (并行)

Session 2:
  ┌─ Chunk1 ─┐
  ├─ Chunk2 ─┼─→ [Wait All] ─→ GROUPING (wait for lock) ─→ Done
  └─ Chunk3 ─┘
     (并行)
```

**Parallel Execution Flow**:
```
Time →
Session 1:  [Chunk1]────────┐
            [Chunk2]────────┼─→ GROUPING ───────────────────→ Done
            [Chunk3]────────┘   (@Lock)

Session 2:  [Chunk1]────────┐
            [Chunk2]────────┼─→ ─ ─ ─ wait ─ ─ ─ → GROUPING → Done
            [Chunk3]────────┘                      (got lock)
```

**Design Principles**:
1. **Chunks parallel within session** - ParallelExecutor + thread-safe collections
2. **GROUPING executes once per session** - After all chunks complete
3. **Distributed lock on GROUPING** - Prevents concurrent sessions from corrupting data

### Implementation

#### 1. Add Distributed Lock to PageGroupingService

```java
@DistributedLock(key = "'grouping:' + #caseId", waitTime = 120, leaseTime = 180)
@Transactional
public List<DocumentGroup> groupClassifiedPages(String caseId, List<DocumentPage> allPages)
```

Lock protects:
- `generateGroupName()` - prevents duplicate "Identity Documents 2"
- `findGroupWithCapacity()` - prevents capacity miscalculation
- `assignPagesWithLimit()` - prevents exceeding MAX_PAGES_PER_GROUP

#### 2. Parallel Chunk Processing

```java
// Thread-safe collections
ConcurrentLinkedQueue<CaseDocument> allDocuments = new ConcurrentLinkedQueue<>();
ConcurrentLinkedQueue<DocumentPage> allPages = new ConcurrentLinkedQueue<>();
ConcurrentHashMap<String, CaseDocument> documentMap = new ConcurrentHashMap<>();

// ParallelExecutor for chunks
ExecutionResult<ChunkResult> result = parallelExecutor.executeParallel(
    chunkTasks,
    config.getChunking().getParallelChunks(),  // default: 3
    "CHUNK_PROCESSING",
    progressCallback
);
```

### Race Condition Prevention

```
Before (No Lock):
Session 1: capacity=90 → assign 15 ─┐
Session 2: capacity=90 → assign 15 ─┤ Result: 120 pages (exceeds 100!)
                                    ↓
After (With Lock):
Session 1: [LOCK] capacity=90 → assign 15 → save [UNLOCK]
Session 2: [WAIT] ─────────────────────────────────────────
                  [LOCK] capacity=105 → new group → save [UNLOCK]
```

### Performance

| Scenario | Before | After |
|----------|--------|-------|
| 60 files, 3 chunks | ~60s | ~25s (3x faster) |
| 2 concurrent sessions | Data corruption | Safe (lock serializes grouping) |

---

## File References

- Handler: `service/stream/handler/PreClassifyStreamHandler.java`
- Config: `config/PreClassifyConfig.java`
- ParallelExecutor: `be-core-common/.../concurrent/ParallelExecutor.java`
- Classification Service: `service/PageLevelClassificationService.java`
- Grouping Service: `service/PageGroupingService.java`
