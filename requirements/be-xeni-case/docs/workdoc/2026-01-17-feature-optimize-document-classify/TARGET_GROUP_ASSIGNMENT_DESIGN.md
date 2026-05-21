# Target Group Assignment Design

## Overview

Enable users to specify a target `DocumentGroup` when uploading files via pre-classification. When a `targetGroupId` is provided, the system still performs AI classification (for document type detection and sorting metadata) but skips automatic grouping and assigns all pages directly to the specified group.

## Why AI Classification Cannot Be Skipped

1. **Document Type Detection**: The `documentType` field on each page is unknown until AI classification. This is essential for:
   - Proper document categorization
   - Group naming and metadata
   - Profile consolidation downstream

2. **Page Sorting**: The `PageOrderingService` relies on classification results for intelligent sorting:
   - `detectedDate` - for chronological ordering (e.g., bank statements)
   - `isDocumentBoundary` - for document boundary detection
   - `briefSummary` - for context-aware ordering

## Use Cases

1. **Known document category**: User knows the document category (e.g., uploading more bank statements to existing "Bank Statements" group)
2. **Manual organization**: User wants control over which group documents go to
3. **Batch addition**: Adding multiple files to a pre-existing group efficiently
4. **Override automatic grouping**: When AI might group documents differently than user intends

## API Changes

### StreamConversationRequest

Add new optional field:

```java
@Schema(description = "Target document group ID. When provided, pages will be directly assigned to this group without AI classification",
        example = "group-uuid-123")
private String targetGroupId;
```

### Request Example

```json
{
  "type": "PRE_CLASSIFY",
  "storageIds": ["storage-uuid-1", "storage-uuid-2"],
  "targetGroupId": "group-uuid-123"
}
```

## Flow Comparison

### Standard Flow (no targetGroupId)

```
Phase 1: INIT           - Create pending documents from storage IDs
Phase 2: EXTRACTION     - Extract pages from documents (parallel)
Phase 3: CLASSIFICATION - Classify pages with LLM (parallel, cross-document batches)
Phase 4: GROUPING       - Group pages by category (automatic)
Phase 5: FINALIZE       - Build response and complete
```

### Targeted Flow (with targetGroupId)

```
Phase 1: INIT           - Create pending documents from storage IDs
Phase 2: EXTRACTION     - Extract pages from documents (parallel)
Phase 3: CLASSIFICATION - Classify pages with LLM (STILL REQUIRED for sorting & metadata)
Phase 4: GROUPING       - Assign all pages to target group (SKIP automatic grouping)
Phase 5: FINALIZE       - Build response with target group
```

**Key Difference**: Phase 4 assigns all classified pages to the user-specified group instead of using `pageGroupingService.groupClassifiedPages()` for automatic category-based grouping.

## Validation Rules

When `targetGroupId` is provided:

| Condition | Behavior |
|-----------|----------|
| Group not found | Return error: "Target group not found: {groupId}" |
| Group belongs to different case | Return error: "Target group does not belong to this case" |
| Group is in PROCESSING status | Return error: "Cannot add files to a group that is currently processing" |
| Valid group | Skip AI classification, assign pages directly |

## Implementation Details

### PreClassifyStreamHandler Changes

```java
/**
 * Validates target group if specified. Returns the group if valid.
 * @throws IllegalArgumentException if targetGroupId is provided but invalid
 */
private DocumentGroup validateTargetGroup(String caseId, String targetGroupId) {
    if (targetGroupId == null || targetGroupId.isBlank()) {
        return null; // No target group specified - use standard flow
    }

    DocumentGroup group = documentGroupService.findById(targetGroupId)
            .orElseThrow(() -> new IllegalArgumentException(
                    "Target group not found: " + targetGroupId));

    // Verify group belongs to the same case
    if (!caseId.equals(group.getLegalCase().getId())) {
        throw new IllegalArgumentException(
                "Target group does not belong to this case");
    }

    // Verify group is not in PROCESSING status
    if (group.getStatus() == DocumentGroup.GroupStatus.PROCESSING) {
        throw new IllegalArgumentException(
                "Cannot add files to a group that is currently processing");
    }

    return group;
}
```

### Workflow Modification

In `processPreClassification()`:

```java
// After Phase 2 (EXTRACTION)

// Phase 3: CLASSIFICATION - Always required for document type detection and sorting
ctx.enterPhase(Phase.CLASSIFICATION);
VisaType visaType = getVisaType(caseId);
classifyPages(ctx, allPages, visaType);

// Check if user specified a target group (throws if invalid)
DocumentGroup targetGroup = validateTargetGroup(caseId, request.getTargetGroupId());

// Phase 4: GROUPING
ctx.enterPhase(Phase.GROUPING);
List<DocumentGroup> groups;
if (targetGroup != null) {
    // User specified a group - assign all classified pages to target group
    log.info("Target group specified: {}. Assigning all {} pages directly.",
            targetGroup.getId(), allPages.size());
    documentPageService.assignPagesToGroup(allPages, targetGroup);
    groups = List.of(targetGroup);
} else {
    // Standard flow - group pages by category automatically
    groups = pageGroupingService.groupClassifiedPages(caseId, allPages);
}

// Phase 5: Finalize (same for both flows)
ctx.enterPhase(Phase.FINALIZE);
PreClassifyResponse response = buildResponse(groups, allPages, documentMap);
```

## Response Format

The response format remains unchanged. When using targeted flow:

```json
{
  "groups": [
    {
      "groupId": "target-group-uuid",
      "groupName": "Bank Statements",
      "status": "PENDING_REVIEW",
      "documents": [
        {
          "documentId": "doc-1",
          "storageId": "storage-uuid-1",
          "filename": "statement_jan.pdf"
        },
        {
          "documentId": "doc-2",
          "storageId": "storage-uuid-2",
          "filename": "statement_feb.pdf"
        }
      ]
    }
  ],
  "totalDocuments": 2,
  "classifiedCount": 2,
  "unclassifiedCount": 0
}
```

## Files Modified

| File | Change |
|------|--------|
| `StreamConversationRequest.java` | Add `targetGroupId` field |
| `PreClassifyStreamHandler.java` | Add validation method and conditional flow logic |

## Testing

### Unit Tests

1. **Happy path with targetGroupId**: Provide valid group ID - pages assigned directly, AI classification skipped
2. **Happy path without targetGroupId**: No group ID - standard AI classification flow executes
3. **Error: Non-existent group ID**: Provide invalid UUID - error message returned via SSE
4. **Error: Group from different case**: Provide group ID from another case - error message returned
5. **Error: Group in PROCESSING status**: Provide group that's processing - error message returned

### Integration Test

1. Create a case with an existing DocumentGroup (e.g., "Bank Statements")
2. Upload new files via pre-classify endpoint with `targetGroupId` set to that group's ID
3. Verify:
   - No AI classification calls are made (check logs)
   - Pages are assigned to the target group with correct ordering
   - Group status transitions to PENDING_REVIEW
   - SSE response contains the target group with the new pages
