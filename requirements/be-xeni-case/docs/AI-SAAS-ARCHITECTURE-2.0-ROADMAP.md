# AI SaaS Architecture 2.0 Roadmap

## Executive Summary

**Strategic Decision**: Evolve from workflow-based (1.0) to hybrid workflow-agent architecture (2.0) to address scalability and adaptability limitations while preserving deterministic validation guarantees.

**Key Insight**: Not all problems need agents. This roadmap defines a **mixed architecture** where workflows handle predictable extraction paths, and agents tackle document complexity, quality recovery, and cross-document reasoning.

**Business Impact**:
- **Extraction accuracy**: 85% → 92%+ (especially complex/degraded documents)
- **Manual review rate**: 15% → 8% (reducing lawyer workload)
- **Error recovery**: 30% → 75%+ (self-healing vs manual intervention)
- **New capabilities**: Multi-jurisdiction analysis, strategy advisory (future revenue streams)

---

## Current Architecture Pain Points

### 1. Static Pipeline Inflexibility

**Problem**: Fixed node sequence cannot adapt to document variability

**Real-world scenario**:
```
Document: Blurry passport + handwritten employment letter + scanned bank statements

Current 1.0 Workflow:
├── ClassificationNode: Detects PASSPORT (page 0-1)
├── TypedOcrProcessingNode: Uses passport schema → 60% accuracy (blurry!)
├── ValidationNode: Fails due to missing fields
└── Manual Review: Lawyer spends 15 minutes correcting

What we NEED (Agent capability):
├── Agent detects image quality issue → switches to enhanced OCR mode
├── Agent tries MRZ extraction → partial success
├── Agent cross-references with other docs to fill gaps
├── Agent asks human only for genuinely ambiguous fields
└── Manual Review: Lawyer validates 3 fields in 2 minutes
```

**Impact**: 40% of complex documents (5+ pages, multi-type, low quality) require extensive manual correction.

### 2. Context Engineering Burden

**Problem**: Manual schema subsetting (x-llmHint system) requires ongoing maintenance

**Current situation**:
- 46 schema files with x-llmHint annotations
- Adding new visa type = writing annotations for 10-15 schema sections
- Edge cases require manual prompt tuning (e.g., "CRITICAL: Naturalisation requires TWO types of travel records...")

**What Agent SDK provides**:
- Automatic context compaction (no manual subsetting)
- Send entire 2000+ field schema → SDK compresses to relevant ~100 fields
- No x-llmHint maintenance burden

**Cost**: 2-3 days engineering time per new visa type → Agent reduces to schema registration only.

### 3. Error Recovery Limitations

**Problem**: Retry logic is generic (exponential backoff), not diagnostic

**Current 1.0 approach**:
```java
// OcrQualityAssessor - lines 531-567
for (int attempt = 1; attempt <= maxAttempts; attempt++) {
    response = executeOcr(image, schema);
    if (qualityAssessment.acceptable()) break;
    log.warn("OCR quality failed, attempt {}/{}", attempt, maxAttempts);
}
// Same strategy every retry! No diagnosis of WHY it failed.
```

**Agent approach (ReAct pattern)**:
```
Agent thinks: "Confidence 0.4 on dateOfBirth extraction - let me check MRZ..."
Agent acts: Calls correct_mrz tool
Agent observes: "MRZ shows 1985-03-15, but OCR said 1985-08-15 (8 vs 3 confusion)"
Agent reflects: "This is a common OCR error, use MRZ value"
Agent decides: Overrides OCR with MRZ data, confidence → 0.95
```

**Impact**: 30% of failed extractions are recoverable with smart retry vs 70% manual review.

### 4. Cross-Document Reasoning Gap

**Problem**: Each document processes independently; consolidation is late-stage code merge

**Scenario**: Applicant submits passport showing "John Smith" but bank statements show "J. Smith" and employment letter shows "Jonathan Smith"

**Current 1.0**:
```
ProfileConsolidationNode (lines 1362-1382):
├── Merges all extracted "fullName" fields
├── Code logic: Use highest confidence value → "John Smith" (passport)
└── Result: Inconsistency warnings, manual review needed
```

**Agent 2.0**:
```
Agent reasoning:
"I see three name variations. Let me check passport MRZ (legal name),
 cross-reference with previous applications in case history,
 and understand UK legal name rules (middle name vs initial).
 Decision: All variants valid, use passport for legal, note aliases."

Result: Auto-resolved with reasoning trail, no manual review.
```

**Impact**: 20% of consolidation warnings are false positives requiring lawyer time.

### 5. Complex Document Structure Handling

**Problem**: Fixed segmentation logic breaks with unusual document layouts

**Example**:
```
15-page PDF with:
- Pages 0-2: Passport (standard)
- Pages 3-10: Bank statements (6 months, 2 accounts interleaved!)
- Pages 11-14: Travel itinerary (timeline format, not tabular)

Current workflow:
├── Segments by document type change (page boundaries)
├── Bank statements: Tries to extract from interleaved pages → confusion
├── Travel itinerary: Uses standard schema → misses timeline data
└── Accuracy: 65%

Agent approach:
├── Analyzes full document structure first
├── Detects interleaving pattern → regroups bank statements by account
├── Recognizes timeline format → adapts extraction strategy
└── Accuracy: 88%
```

**Impact**: 15% of documents have non-standard structures that confuse fixed segmentation.

---

## Architecture Evolution: Why Agents Now?

### Technology Maturity Assessment

| Capability | 2023 (Workflow Era) | 2026 (Agent Era) | Impact |
|------------|---------------------|------------------|--------|
| **Context window** | 8K-32K tokens | 200K tokens (Claude 4.5) | Can handle full document + schema |
| **Tool calling** | Function calling (unstable) | MCP protocol (standardized) | Reliable tool integration |
| **Context management** | Manual engineering | Automatic compaction | Removes x-llmHint burden |
| **Multi-modal** | Text + vision separate | Unified multi-modal | Seamless PDF processing |
| **Cost** | $0.03/1K tokens | $0.003/1K (Haiku 4.5) | 10x cheaper for routing |
| **Reliability** | 70-80% consistent | 95%+ with structured outputs | Production-ready |

**Conclusion**: Agent architectures were **premature in 2023** (high cost, low reliability, manual context engineering). With Claude 4.5 (January 2026), they're now **production-ready** with 95%+ reliability and enterprise-grade tool integration.

---

## From Workflow to Agent-Based Architecture

### Technology Decision

| Option | Decision | Rationale |
|--------|----------|-----------|
| Spring AI 2.0 | ❌ | Less mature agent support |
| LangGraph (Python) | ❌ | Requires separate RAG pipeline for context |
| **Claude Agent SDK** | ✅ | Automatic context compaction, native subagents, MCP tools |

**Why Claude Agent SDK**:
- Automatic context compaction (solves schema size problem: 12,582 lines, 532KB)
- Native subagents for parallel document segment processing
- MCP-based tool integration with Java services
- Built-in agentic loop (gather context → act → verify → repeat)

### Agent Architecture Benefits: Pain Point → Solution Mapping

| Pain Point | 1.0 Workflow Limitation | 2.0 Agent Solution | Business Value |
|------------|------------------------|--------------------|-----------------|
| **Static Pipeline** | Fixed node sequence | Dynamic strategy selection based on document complexity | 40% reduction in manual corrections for complex docs |
| **Context Engineering** | Manual x-llmHint maintenance (46 files) | Automatic context compaction | 2-3 days saved per new visa type |
| **Error Recovery** | Generic retry (same strategy) | ReAct pattern: diagnose → adapt → retry | 70% → 75% self-recovery rate |
| **Cross-Doc Reasoning** | Late-stage code merge | Multi-document context reasoning | 20% fewer false-positive warnings |
| **Complex Structures** | Fixed segmentation breaks | Adaptive document structure analysis | 65% → 88% accuracy for non-standard layouts |

### Hybrid Architecture Strategy

**Critical insight**: Not everything needs an agent!

| Document Complexity | Processing Strategy | Rationale |
|---------------------|---------------------|-----------|
| **Simple** (1-3 pages, standard format, clear quality) | **Workflow 1.0** | Deterministic, fast, predictable cost |
| **Complex** (5+ pages, multi-type, low quality, unusual structure) | **Agent 2.0** | Adaptive, self-healing, cross-doc reasoning |
| **Edge cases** (partial docs, mixed languages, ambiguous data) | **Agent 2.0 + Human-in-loop** | Agent narrows uncertainty, human decides |

**Routing decision tree**:
```
Document upload
    │
    ├─► Quality score >0.8 & Standard format & <3 pages?
    │       └─► YES → Workflow 1.0 (85% of cases, $0.05/doc)
    │
    └─► Complex/degraded/multi-source?
            └─► YES → Agent 2.0 ($0.13/doc, 92% accuracy)
```

---

## Target Architecture

### 2-Service Topology

```
┌──────────────────────────────────────────────────────────────────────────────┐
│                         2-Service Architecture                                │
├──────────────────────────────────────────────────────────────────────────────┤
│                                                                              │
│  ┌────────────────────────────────────────────────────────────────────────┐  │
│  │  be-legal-case (Java + Spring Boot) - 1.0 Workflow + Routing          │  │
│  │                                                                        │  │
│  │  Responsibilities:                                                     │  │
│  │  • 1.0 Workflow: Process 85% simple documents (existing pipeline)     │  │
│  │  • Routing Logic: Decide workflow (1.0) vs agent (2.0)                │  │
│  │  • File Pre-processing: PDF split, quality assessment, text extract   │  │
│  │  • MCP Server: Expose 6 tools for agent to use                        │  │
│  │                                                                        │  │
│  │  Entry Points:                                                         │  │
│  │  • POST /api/v1/documents/{id}/process     → 1.0 Workflow             │  │
│  │  • POST /api/v2/documents/{id}/process     → Routing + delegation     │  │
│  │                                                                        │  │
│  │  Routing Logic (DocumentProcessingService):                           │  │
│  │  if (doc.pageCount > 5 || doc.quality < 0.7 ||                        │  │
│  │      doc.hasMultipleTypes || workflow1Failed) {                       │  │
│  │      callDocumentAgent();  // Delegate to 2.0                         │  │
│  │  } else {                                                              │  │
│  │      processWithWorkflow();  // Use 1.0                               │  │
│  │  }                                                                     │  │
│  │                                                                        │  │
│  │  MCP Server (embedded):                                               │  │
│  │  • get_schema, correct_mrz, run_validation                            │  │
│  │  • update_document, update_profile, get_case_context                  │  │
│  └────────────────────────────────────────────────────────────────────────┘  │
│                              │                                                │
│                              │ HTTP POST /api/v2/process-complex-document     │
│                              │ (pre-processed attachments as JSON)            │
│                              ▼                                                │
│  ┌────────────────────────────────────────────────────────────────────────┐  │
│  │  be-document-agent (Python + Claude Agent SDK) - 2.0 Pure Agent       │  │
│  │                                                                        │  │
│  │  Responsibilities:                                                     │  │
│  │  • Process 15% complex documents that 1.0 cannot handle               │  │
│  │  • Autonomous reasoning with ReAct pattern                            │  │
│  │  • Cross-document consolidation with conflict resolution              │  │
│  │  • Self-healing extraction (error recovery)                           │  │
│  │                                                                        │  │
│  │  Architecture:                                                         │  │
│  │  • Main Agent (Opus 4.5): Overall strategy + orchestration            │  │
│  │  • Subagents (Haiku 4.5): Parallel segment extraction                 │  │
│  │  • Consolidator (Opus 4.5): Merge with reasoning                      │  │
│  │                                                                        │  │
│  │  Connects to be-legal-case MCP Server:                                │  │
│  │  ├── get_schema → Get extraction schemas (can try multiple)           │  │
│  │  ├── correct_mrz → Validate MRZ with ICAO algorithm                   │  │
│  │  ├── run_validation → Execute legal validation rules                  │  │
│  │  ├── update_document → Persist extraction results                     │  │
│  │  ├── update_profile → Persist consolidated profile                    │  │
│  │  └── get_case_context → Get other docs for cross-reference            │  │
│  └────────────────────────────────────────────────────────────────────────┘  │
│                                                                              │
└──────────────────────────────────────────────────────────────────────────────┘
```

**Data Flow**:
```
1. User uploads document → be-legal-case receives
2. be-legal-case pre-processes:
   - PDF → images/text
   - Quality assessment
   - Complexity scoring
3. Routing decision:
   - Simple (85%) → 1.0 Workflow (Java pipeline)
   - Complex (15%) → HTTP call to be-document-agent
4. be-document-agent:
   - Agent analyzes document (ReAct: Analyze)
   - Decides strategy (sequential vs parallel)
   - Calls MCP tools (get_schema, extract, validate)
   - Returns ExtractionResult to be-legal-case
5. be-legal-case persists results (both paths converge)
```

---

## Architecture 2.0: Pure Agent System

### Why 2.0 Focuses Exclusively on Agent (Not Workflow)

**Critical distinction** ([Building Effective Agents](https://www.anthropic.com/engineering/building-effective-agents)):

```
Workflows = "LLMs and tools orchestrated through predefined code paths"
Agents   = "LLMs dynamically direct their own processes and tool usage"
```

**Strategic positioning**:
- **Architecture 1.0 (existing)**: Workflow system (Java) - Handles 85% simple documents perfectly
- **Architecture 2.0 (new)**: Pure Agent system (Python) - Solves workflow's limitations for 15% complex cases

**Why not rebuild workflow in 2.0?**
1. ✅ **1.0 Workflow is production-ready**: 88% accuracy, $0.05/doc, 15-20s latency
2. ✅ **No need to migrate simple docs**: Workflow pattern is optimal for predictable extraction
3. ✅ **Focus engineering resources**: Build agent capabilities that 1.0 cannot do

**2.0's mission**: Handle the **15% of documents where workflow fails**

### Agent 2.0 Architecture

**System boundary**:
```
┌──────────────────────────────────────────────────────────────────────────┐
│                    Architecture 1.0 vs 2.0 Comparison                     │
├──────────────────────────────────────────────────────────────────────────┤
│                                                                          │
│  ┌────────────────────────────────────────────────────────────────┐     │
│  │  1.0 WORKFLOW (Java + Spring Boot) - 85% documents            │     │
│  │                                                                 │     │
│  │  Fixed pipeline: Classify → Extract → Validate → Consolidate   │     │
│  │                                                                 │     │
│  │  Strengths:                                                     │     │
│  │  ✓ Fast: 15-20s latency                                        │     │
│  │  ✓ Cheap: $0.05/doc                                            │     │
│  │  ✓ Predictable: Same path for all docs                         │     │
│  │  ✓ Production-ready: 88% accuracy, 2 years in production       │     │
│  │                                                                 │     │
│  │  Limitations (where 2.0 comes in):                             │     │
│  │  ✗ Cannot adapt to unusual document structures                 │     │
│  │  ✗ No cross-document reasoning (each doc processed separately) │     │
│  │  ✗ Blind retry logic (confidence < 0.7 → retry, no analysis)   │     │
│  │  ✗ Cannot recover from classification errors                   │     │
│  └────────────────────────────────────────────────────────────────┘     │
│                                    │                                     │
│                                    │ Routing (Java)                      │
│                                    │                                     │
│  ┌────────────────────────────────────────────────────────────────┐     │
│  │  2.0 AGENT (Python + Claude Agent SDK) - 15% complex docs     │     │
│  │                                                                 │     │
│  │  Dynamic processing controlled by LLM reasoning (ReAct pattern)│     │
│  │                                                                 │     │
│  │  Agent Capabilities (what workflow cannot do):                 │     │
│  │                                                                 │     │
│  │  1. Adaptive Strategy Selection                                │     │
│  │     Agent analyzes document and decides:                       │     │
│  │     - Which pages to process together vs separately            │     │
│  │     - Whether to use standard or enhanced OCR mode             │     │
│  │     - When to cross-reference with other documents             │     │
│  │                                                                 │     │
│  │  2. Cross-Document Reasoning                                   │     │
│  │     Example: Passport says "John Smith", bank statement says   │     │
│  │     "Smith, John R." → Agent reasons these are same person     │     │
│  │     based on DOB, address consistency                          │     │
│  │                                                                 │     │
│  │  3. Intelligent Error Recovery                                 │     │
│  │     When extraction fails:                                     │     │
│  │     - Agent analyzes WHY (blurry image? wrong schema? format?) │     │
│  │     - Decides: retry with different approach vs flag for review│     │
│  │     - Can request different schemas if classification was wrong│     │
│  │                                                                 │     │
│  │  4. Multi-Type Document Handling                               │     │
│  │     15-page PDF with passport + bank statements + letters:     │     │
│  │     - Agent segments into logical groups                       │     │
│  │     - Processes segments in parallel (subagents)               │     │
│  │     - Consolidates with conflict resolution reasoning          │     │
│  │                                                                 │     │
│  │  5. Self-Healing Extraction                                    │     │
│  │     If OCR misses a field:                                     │     │
│  │     - Agent checks other documents for same information        │     │
│  │     - Infers from related fields (e.g., MRZ → DOB)             │     │
│  │     - Documents confidence level and reasoning                 │     │
│  │                                                                 │     │
│  │  Cost: ~$0.13/doc | Latency: 25-40s (variable) | Accuracy: 92%│     │
│  └────────────────────────────────────────────────────────────────┘     │
│                                    │                                     │
│                                    │ MCP Tools                           │
│                                    ▼                                     │
│  ┌────────────────────────────────────────────────────────────────┐     │
│  │  MCP TOOLS (Java) - Shared by both 1.0 and 2.0                │     │
│  │                                                                 │     │
│  │  Pure IO operations (no decision logic):                       │     │
│  │                                                                 │     │
│  │  • get_schema(visa_type, doc_type?) → Schema JSON             │     │
│  │  • correct_mrz(mrz_lines) → Validated MRZ data                │     │
│  │  • run_validation(data, rules?) → Validation results          │     │
│  │  • update_document(id, data) → Updated document               │     │
│  │  • get_case_context(case_id) → Other processed docs           │     │
│  │                                                                 │     │
│  │  Total: 6 tools (agent decides WHEN and HOW to use them)      │     │
│  └────────────────────────────────────────────────────────────────┘     │
│                                                                          │
└──────────────────────────────────────────────────────────────────────────┘
```

### Agent 2.0 Core Design: System Prompt as Reasoning Engine

**Key insight**: Agent capabilities come from **system prompt reasoning framework**, not separate "skills"

```python
# be-agent-orchestrator/agent/system_prompt.py

AGENT_SYSTEM_PROMPT = """
You are an expert UK visa document processing agent specialized in handling
COMPLEX cases that the standard workflow (Architecture 1.0) cannot process.

## Your Mission

You receive documents that have been flagged as complex due to:
- Multiple document types in one PDF (5+ pages)
- Low image quality (quality_score < 0.7)
- Handwritten or unusual formats
- Previous workflow processing failures

## Adaptive Processing Framework (ReAct Pattern)

### Phase 1: ANALYZE
Before processing, assess the document:

1. **Quality Assessment**
   - Check image clarity, text readability
   - Identify degraded sections requiring special handling
   - Estimate confidence for standard OCR vs enhanced mode

2. **Structure Analysis**
   - How many distinct document types? (passport, bank statement, etc.)
   - Are pages logically grouped or mixed?
   - Any unusual formats not in standard schemas?

3. **Strategy Decision**
   Based on analysis, decide:
   - Sequential processing (simple multi-type) vs Parallel subagents (complex)
   - Standard OCR (clear images) vs Enhanced mode (degraded)
   - Schema request strategy (specific types vs full schema as safety net)

### Phase 2: EXTRACT (Adaptive Execution)

#### Schema Selection (Context-Aware)
Available tool: `get_schema(visa_type, doc_type?)`

**Workflow limitation**: Calls once with classified doc_type, fails if wrong
**Your capability**:
- Start with most likely doc_type
- If extraction quality is poor, REQUEST DIFFERENT SCHEMA
- For multi-type docs, call multiple times per segment
- Use full schema as fallback if uncertain

Example reasoning:
```
Document appears to be passport, but OCR quality poor (confidence 0.6).
Trying enhanced mode... still poor. Checking if misclassified.
Requesting get_schema("SKILLED_WORKER", "NATIONAL_ID") as alternative.
Match found! This is actually a national ID card, not passport.
```

#### OCR Extraction (Quality-Adaptive)
For each document segment:

**Clear sections** (quality > 0.8):
- Use standard OCR
- Expect high confidence extraction

**Degraded sections** (quality 0.5-0.8):
- Use enhanced OCR mode
- Cross-reference with clearer pages
- If person's name blurry on page 1, check if appears clearly on page 5

**Handwritten content**:
- Focus on KEY fields only (name, signature, date)
- Use higher confidence thresholds for acceptance
- Flag non-critical fields for manual review

**Multi-language content**:
- Detect language per segment
- Request appropriate schema hints
- Transliterate if needed (e.g., Chinese names → Latin)

### Phase 3: CONSOLIDATE (Reasoning-Based)

#### Cross-Document Conflict Resolution
When merging multiple documents, you must REASON about conflicts.

**Example scenario**:
```
Passport:       fullName = "John Robert Smith", DOB = 1985-03-15
Bank Statement: fullName = "Smith, John R.",   DOB = 1985-03-14
Letter:         fullName = "J.R. Smith",       DOB = 1985-03-15
```

**Workflow approach** (1.0): Pick highest confidence → fails with format differences
**Your approach** (2.0):
```
Reasoning:
1. "John Robert Smith" vs "Smith, John R." - semantic equivalence (name order)
2. "J.R. Smith" - abbreviation of Robert → confirmed by middle initial
3. DOB discrepancy: 2 sources say 03-15, 1 says 03-14
   - Bank statement quality score: 0.7 (OCR error likely)
   - Passport quality: 0.95 (official document, high trust)
   → Choose 1985-03-15

Decision: fullName = "John Robert Smith" (passport format), DOB = 1985-03-15
Confidence: 0.92 (semantic normalization + multi-source validation)
```

Document your reasoning for audit trail!

#### Completeness Validation
Available tool: `run_validation(data, rules?)`

**Workflow approach**: Run validation, if fails → manual review
**Your approach**:
1. Run validation
2. If fails, ANALYZE why:
   - Missing field? → Check other documents for this info
   - Format error? → Check if schema mismatch
   - Logical error? → Cross-reference for inference
3. Attempt self-healing:
   - Example: Missing nationality → extract from passport MRZ
   - Example: Missing address → check bank statement for same
4. If cannot self-heal, flag specific fields for review (not entire doc)

### Phase 4: REFLECT (Quality Assurance)

Before returning results:

1. **Confidence Calibration**
   - Are confidence scores realistic?
   - Did you flag low-confidence fields for review?

2. **Completeness Check**
   - Are all required fields populated?
   - Did you document reasoning for conflicts?

3. **Escalation Decision**
   - Can you achieve >90% confidence? → Return results
   - Stuck at 70-90% confidence? → Flag specific uncertain fields
   - Below 70%? → Recommend full manual review with analysis notes

## Available Tools

Use these tools strategically (you decide WHEN and WHY):

- `get_schema(visa_type, doc_type?)` - Get extraction schema
- `correct_mrz(mrz_lines)` - Validate MRZ with ICAO algorithm
- `run_validation(data, rules?)` - Execute legal validation rules
- `update_document(id, data)` - Persist extraction results
- `get_case_context(case_id)` - Get other processed documents

## Critical Success Factors

1. **Document your reasoning** - Every decision must be auditable
2. **Know when to escalate** - Don't force low-confidence extractions
3. **Use cross-document context** - Leverage all available information
4. **Adapt your strategy** - One approach doesn't fit all complex docs
5. **Preserve compliance** - Legal validation rules are absolute

## Example Processing Flow

Input: 15-page PDF (passport + 8 bank statements + 3 employment letters)

Your execution:
1. Analyze: 3 doc types, mixed quality, needs parallel processing
2. Spawn 3 subagents:
   - Subagent A: Pages 0-1 (passport, high quality) → standard OCR
   - Subagent B: Pages 2-9 (bank statements, medium quality) → enhanced OCR
   - Subagent C: Pages 10-14 (letters, handwritten) → focus key fields
3. Consolidate: Merge results with conflict resolution reasoning
4. Validate: run_validation → missing employment start date
5. Self-heal: Cross-reference letter content → extract date → re-validate → pass
6. Return: 92% confidence, 2 fields flagged for review (handwritten signatures)

Processing time: 38 seconds (vs 15s workflow, but 92% vs 75% accuracy)
"""
```

### Why This Aligns with Anthropic Framework

| Anthropic Principle | 2.0 Implementation |
|---------------------|-------------------|
| "Workflows for predictable tasks" | 1.0 handles 85% simple docs (keep as-is) |
| "Agents for open-ended problems" | 2.0 handles 15% complex docs (unpredictable steps) |
| "Start simple" | Use 1.0 first, route to 2.0 only if needed |
| "Add complexity when measured" | Shadow mode proves 2.0 accuracy > 1.0 for complex docs |
| "Tools need good prompts" | MCP tools are pure IO (agent reasons about WHEN to use) |
| "Agents dynamically direct process" | Agent chooses: sequential vs parallel, schemas, retry strategies |

---

## File Context Access Strategy

### Design Decision

| Strategy | Pros | Cons | Decision |
|----------|------|------|----------|
| **Pre-fetch (Java → Python)** | No MCP for large files, Java handles preprocessing | Single large request | ✅ Selected |
| On-demand via MCP | Lazy loading | File bytes too large for tool responses | ❌ |
| Signed URLs | Orchestrator fetches directly | Adds storage coupling | ❌ |

### Data Flow

```
┌─────────────────────────────────────────────────────────────────────────┐
│                    File Context Flow                                     │
├─────────────────────────────────────────────────────────────────────────┤
│                                                                         │
│  1. TRIGGER: POST /api/v2/documents/{id}/process-agent                  │
│                                                                         │
│     be-legal-case (Java) prepares COMPLETE context:                     │
│     ┌────────────────────────────────────────────────────────────────┐  │
│     │ DocumentProcessingRequest {                                    │  │
│     │   document_id, case_id, visa_type, file_name, file_type        │  │
│     │                                                                │  │
│     │   // Pre-processed attachments (ready for LLM)                 │  │
│     │   attachments: [                                               │  │
│     │     { page: 0, mode: "VISION_OCR", content_base64: "..." },    │  │
│     │     { page: 1, mode: "TEXT_EXTRACTION", extracted_text: "..." }│  │
│     │   ]                                                            │  │
│     │                                                                │  │
│     │   // Case context (for cross-doc validation)                   │  │
│     │   existing_profile: {...},                                     │  │
│     │   processed_documents: [...]                                   │  │
│     │ }                                                              │  │
│     └────────────────────────────────────────────────────────────────┘  │
│                              │                                          │
│                              ▼                                          │
│  2. be-agent-orchestrator receives complete file context                │
│     • File bytes already pre-processed (no storage access needed)       │
│     • Uses MCP Tools for schema lookup, validation, profile updates     │
│     • Returns extraction results                                        │
│                                                                         │
│  3. MCP Tools for METADATA only (not file bytes):                       │
│     • get_schema(visa_type, doc_type) → Schema subset                   │
│     • get_case_context(case_id) → Other processed docs summaries        │
│     • update_document(id, data) → Persist results                       │
│     • update_profile(id, data) → Persist profile                        │
│                                                                         │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## Multi-Modal File Processing

### File Type Strategy (from PreprocessingNode)

```
┌─────────────────────────────────────────────────────────────────────────┐
│                    File Type Processing Strategy                         │
├─────────────────────────────────────────────────────────────────────────┤
│                                                                         │
│  Input File                                                             │
│      │                                                                  │
│      ├── PDF ──────────┬─► Electronic PDF ─► TEXT_EXTRACTION            │
│      │                 │   (has text)        • Direct text extract      │
│      │                 │                     • Text chunking if >10K    │
│      │                 │                     • No vision needed         │
│      │                 │                                                │
│      │                 └─► Scanned PDF ────► VISION_OCR                 │
│      │                     (images only)     • Convert to images        │
│      │                                       • Vision model OCR         │
│      │                                                                  │
│      ├── Office (Word/Excel/PPT/CSV) ──────► TEXT_EXTRACTION            │
│      │                                       • Tika extraction          │
│      │                                       • Text chunking if large   │
│      │                                                                  │
│      ├── Email (.eml) ─────────────────────► TEXT_EXTRACTION            │
│      │                                       • MIME parsing             │
│      │                                       • Headers + body           │
│      │                                                                  │
│      └── Image (PNG/JPG/etc) ──────────────► VISION_OCR                 │
│                                              • Direct base64            │
│                                              • Vision model             │
│                                                                         │
└─────────────────────────────────────────────────────────────────────────┘
```

**Cost Optimization**: Not all documents need Vision OCR!

| File Type | Processing Mode | Context Size | Cost |
|-----------|-----------------|--------------|------|
| Electronic PDF | Text extraction | Low (text) | $0.001 |
| Scanned PDF | Vision OCR | High (images) | $0.05 |
| Word/Excel | Tika extraction | Low (text) | $0.001 |
| Images | Vision OCR | High (images) | $0.05 |

---

## Subagent Design

### Parallel Document Processing with Subagents

```
┌─────────────────────────────────────────────────────────────────────────┐
│                    Document Processing with Subagents                    │
├─────────────────────────────────────────────────────────────────────────┤
│                                                                         │
│  Main Orchestrator (Opus)                                               │
│  ├── Analyze document complexity                                        │
│  ├── Decide processing strategy                                         │
│  └── Coordinate Subagents                                               │
│                                                                         │
│       │                                                                  │
│       ├──────────────────┬──────────────────┬──────────────────┐        │
│       ▼                  ▼                  ▼                  ▼        │
│  ┌─────────────┐   ┌─────────────┐   ┌─────────────┐   ┌─────────────┐ │
│  │ Segment-1   │   │ Segment-2   │   │ Segment-3   │   │ Segment-N   │ │
│  │ Processor   │   │ Processor   │   │ Processor   │   │ Processor   │ │
│  │ (Haiku)     │   │ (Haiku)     │   │ (Haiku)     │   │ (Haiku)     │ │
│  │             │   │             │   │             │   │             │ │
│  │ Pages 0-1   │   │ Pages 2-7   │   │ Pages 8-14  │   │ ...         │ │
│  │ PASSPORT    │   │ BANK_STMT   │   │ EMPLOYMENT  │   │             │ │
│  └─────────────┘   └─────────────┘   └─────────────┘   └─────────────┘ │
│       │                  │                  │                  │        │
│       └──────────────────┴──────────────────┴──────────────────┘        │
│                                    │                                    │
│                                    ▼                                    │
│                    ┌─────────────────────────────┐                      │
│                    │   Consolidator (Opus)       │                      │
│                    │   Merge all segment results │                      │
│                    │   Resolve conflicts         │                      │
│                    └─────────────────────────────┘                      │
│                                                                         │
└─────────────────────────────────────────────────────────────────────────┘
```

### Subagent Definitions

| Subagent | Model | Tools | Purpose |
|----------|-------|-------|---------|
| **classifier** | Haiku | document_classify, schema_hints | Page-level classification and segmentation |
| **segment-extractor** | Haiku | schema_lookup, extract_from_text, extract_from_image, correct_mrz | Extract structured data from segments |
| **validator** | Sonnet | validate_rules, validate_crossdoc | Legal validation with reasoning |
| **consolidator** | Opus | profile_merge, profile_apply_dummy | Merge extractions with conflict resolution |

---

## Model Selection Strategy

### Haiku + Sonnet + Opus Hybrid

| Task Type | Model | Reason |
|-----------|-------|--------|
| Document classification | Haiku 4.5 | Fast, low-cost, pattern matching |
| OCR extraction (standard) | Haiku 4.5 | Structured output, schema-guided |
| OCR extraction (complex) | Sonnet 4.5 | Low-quality images, unusual formats |
| Rule validation | Sonnet 4.5 | Requires legal reasoning |
| Conflict resolution | Opus 4.5 | Complex decisions, multi-source merge |
| Main orchestrator | Opus 4.5 | Global planning, strategy adaptation |

### Cost Estimate

```
Per-document processing cost (15-page mixed document):
├── Classification: ~$0.01 (Haiku × 1)
├── Extraction: ~$0.05 (Haiku × 3 segments parallel)
├── Validation: ~$0.02 (Sonnet × 1)
├── Consolidation: ~$0.03 (Opus × 1)
└── Orchestration: ~$0.02 (Opus overhead)
─────────────────────────────────
Total: ~$0.13/document (vs GPT-4.1 ~$0.15)
```

---

## Evolution Strategy & ROI Analysis

### Phased Migration Approach

**Principle**: Incremental value delivery, not big-bang replacement

```
┌─────────────────────────────────────────────────────────────────────────┐
│                    3-Stage Evolution Strategy                            │
├─────────────────────────────────────────────────────────────────────────┤
│                                                                         │
│  Stage 1: Shadow Mode (Weeks 1-4)                                      │
│  ┌────────────────────────────────────────────────────────────────┐    │
│  │ Goal: Validate agent accuracy without production risk          │    │
│  │                                                                 │    │
│  │ • Both 1.0 and 2.0 process same documents in parallel          │    │
│  │ • Agent results logged but NOT persisted                       │    │
│  │ • Compare extraction accuracy, cost, latency                   │    │
│  │ • Identify failure modes                                       │    │
│  │                                                                 │    │
│  │ Success criteria:                                              │    │
│  │   - Agent accuracy ≥ Workflow for simple docs (85%)            │    │
│  │   - Agent accuracy > Workflow for complex docs (+7% delta)     │    │
│  │   - No regression in simple doc processing time                │    │
│  └────────────────────────────────────────────────────────────────┘    │
│          │                                                              │
│          ▼                                                              │
│  Stage 2: Selective Routing (Weeks 5-8)                                │
│  ┌────────────────────────────────────────────────────────────────┐    │
│  │ Goal: Route complex documents to agent, simple to workflow     │    │
│  │                                                                 │    │
│  │ Routing logic (implemented in DocumentProcessingService):      │    │
│  │                                                                 │    │
│  │ if (document.pageCount > 5 ||                                  │    │
│  │     document.qualityScore < 0.7 ||                             │    │
│  │     document.hasMultipleTypes ||                               │    │
│  │     document.containsHandwriting) {                            │    │
│  │     processWithAgent();  // 15% of documents                   │    │
│  │ } else {                                                        │    │
│  │     processWithWorkflow();  // 85% of documents                │    │
│  │ }                                                               │    │
│  │                                                                 │    │
│  │ Success criteria:                                              │    │
│  │   - Complex doc accuracy ≥ 90% (agent-processed)               │    │
│  │   - Simple doc cost unchanged ($0.05/doc)                      │    │
│  │   - Manual review rate ≤ 10% (vs 15% baseline)                 │    │
│  └────────────────────────────────────────────────────────────────┘    │
│          │                                                              │
│          ▼                                                              │
│  Stage 3: Gradual Expansion (Weeks 9-16)                               │
│  ┌────────────────────────────────────────────────────────────────┐    │
│  │ Goal: Expand agent coverage based on validated performance     │    │
│  │                                                                 │    │
│  │ Week 9-10:  Agent threshold: >5 pages → >3 pages               │    │
│  │ Week 11-12: Agent threshold: quality <0.7 → <0.8               │    │
│  │ Week 13-14: Add new capabilities (cross-doc reasoning)         │    │
│  │ Week 15-16: Optimize costs (Haiku for more tasks)              │    │
│  │                                                                 │    │
│  │ Final state:                                                    │    │
│  │   - Agent: 30-40% of documents (complex, degraded, multi-type) │    │
│  │   - Workflow: 60-70% of documents (simple, standard)           │    │
│  │   - Hybrid architecture stable                                 │    │
│  └────────────────────────────────────────────────────────────────┘    │
│                                                                         │
└─────────────────────────────────────────────────────────────────────────┘
```

### ROI Calculation (Annual, based on 10,000 documents/year)

**Current 1.0 Workflow Costs**:
```
Processing costs:
├── LLM API costs: 10,000 docs × $0.05/doc = $500/year
├── Manual review: 1,500 docs × 15 min × $50/hr = $18,750/year
├── Engineering maintenance: x-llmHint updates = $12,000/year (0.5 FTE)
└── Total 1.0 costs: $31,250/year
```

**Projected 2.0 Hybrid Costs**:
```
Processing costs:
├── Simple docs (7,000): 7,000 × $0.05 = $350/year (unchanged)
├── Complex docs (3,000): 3,000 × $0.13 = $390/year (+$150)
├── Manual review: 800 docs × 15 min × $50/hr = $10,000/year (47% reduction!)
├── Engineering: Reduced maintenance = $6,000/year (no x-llmHint burden)
└── Total 2.0 costs: $16,740/year

Net savings: $31,250 - $16,740 = $14,510/year (46% cost reduction)
```

**Additional value (not quantified)**:
- Faster time-to-market for new visa types (2-3 days → 0.5 days)
- Improved client satisfaction (92% vs 85% accuracy)
- Enables premium tier pricing (AI-powered complex case handling)
- Foundation for future agent capabilities (multi-jurisdiction, advisory)

### Risk Mitigation & Rollback Strategy

| Risk | Likelihood | Impact | Mitigation |
|------|------------|--------|------------|
| **Agent accuracy regression** | Medium | High | Shadow mode validates before production; automatic fallback to 1.0 if accuracy <85% |
| **Claude API outage** | Low | High | Circuit breaker pattern: 3 failures → auto-fallback to 1.0 for 30 min |
| **Cost overrun** | Medium | Medium | Per-doc cost monitoring; alert if >$0.15/doc; throttle agent routing if budget exceeded |
| **Compliance audit failure** | Low | Critical | Agent maintains full reasoning trail (MCP calls logged); deterministic validation layer unchanged |
| **Model behavior drift** | Medium | Medium | Weekly accuracy benchmarks on golden dataset; alert if <90% on test suite |

**Rollback procedure**:
```java
// Feature flag controlled rollback
if (featureFlags.isAgentProcessingEnabled() &&
    agentMetrics.getAccuracy() > 0.85 &&
    agentMetrics.getAvailability() > 0.99) {
    processWithAgent(document);
} else {
    log.warn("Agent metrics degraded, falling back to 1.0");
    processWithWorkflow(document);  // Instant rollback
}
```

---

## Implementation Roadmap

### Technical Implementation Phases

These phases run **in parallel** with the business evolution stages (Shadow → Selective Routing → Expansion):

**Phase 1: MCP Tools Implementation (Week 1)**

**Goal**: Expose 6 tools (reduced from original 13 due to eliminating decision logic)

| Tool Name | Java Service | Input | Output |
|-----------|--------------|-------|--------|
| `get_schema` | VisaProfileSchemaRegistry | visa_type, doc_type? | Full or subset schema |
| `correct_mrz` | MrzCorrector | mrz_lines | Corrected data |
| `update_document` | CaseDocumentService | document_id, updates | Updated document |
| `update_profile` | ProfileService | profile_id, profile_data | Updated profile |
| `run_validation` | LegalValidationEngine | data, rule_ids? | Validation results |
| `get_case_context` | CaseService | case_id | Case metadata + processed docs |

**Critical Design Principle**: These tools contain **ZERO decision logic**!
- ✅ Pure IO operations (get, update, validate)
- ✅ Deterministic algorithms (MRZ correction uses ICAO standard)
- ❌ No "when to call" logic (Workflow controls, or Agent decides)
- ❌ No "which schema to use" logic (caller provides parameters)
- ❌ No "whether to retry" logic (Workflow retry decorator, or Agent reasoning)

**Where decision logic lives**:
- **1.0 Workflow (Java)**: Hardcoded in existing Java code (ClassificationNode, OcrSchemaResolver, etc.)
- **2.0 Agent (Python)**: LLM reasoning in system prompt (analyzes document, decides strategy dynamically)

### Phase 2: be-document-agent Service (Weeks 2-3)

**Goal**: Build pure Agent system using Claude Agent SDK for complex document processing

**Project Structure**:
```
be-document-agent/                         # New Python service (2.0)
├── pyproject.toml
├── README.md
│
├── src/document_agent/
│   ├── __init__.py
│   ├── main.py                            # FastAPI application entry point
│   ├── config.py                          # Configuration (API keys, MCP connection)
│   │
│   ├── agent/                             # Agent core (Claude Agent SDK)
│   │   ├── __init__.py
│   │   ├── document_processor_agent.py    # Main agent class
│   │   ├── system_prompts.py              # Agent reasoning framework (ReAct)
│   │   └── subagents.py                   # Parallel segment processing agents
│   │
│   ├── mcp/                               # MCP client integration
│   │   ├── __init__.py
│   │   ├── client.py                      # Connect to be-legal-case MCP server
│   │   └── tool_schemas.py                # MCP tool definitions
│   │
│   ├── hooks/                             # Claude Agent SDK hooks
│   │   ├── __init__.py
│   │   ├── validation_hook.py             # Pre/post tool call validation
│   │   ├── audit_hook.py                  # Logging for compliance audit trail
│   │   └── cost_tracking_hook.py          # Track LLM API costs per document
│   │
│   ├── models/                            # Data models
│   │   ├── __init__.py
│   │   ├── request.py                     # ProcessingRequest (from be-legal-case)
│   │   ├── response.py                    # ExtractionResult (to be-legal-case)
│   │   └── agent_state.py                 # Agent internal state tracking
│   │
│   └── api/                               # FastAPI endpoints
│       ├── __init__.py
│       ├── endpoints.py                   # POST /api/v2/process-complex-document
│       └── health.py                      # Health check endpoint
│
├── tests/
│   ├── test_agent_reasoning.py            # Test agent decision-making
│   ├── test_cross_doc_consolidation.py    # Test conflict resolution
│   ├── test_self_healing.py               # Test error recovery capabilities
│   ├── test_mcp_integration.py            # Test MCP tools connectivity
│   └── fixtures/                          # Test documents (complex cases)
│       ├── multi_type_15page.pdf
│       ├── degraded_passport.pdf
│       └── handwritten_letter.pdf
│
└── Dockerfile                             # Container for deployment
```

**Key Implementation Details**:

**1. Main Agent** (`agent/document_processor_agent.py`):
```python
from claude_agent_sdk import Agent
from .system_prompts import AGENT_SYSTEM_PROMPT

class DocumentProcessorAgent(Agent):
    """
    Pure agent system for complex UK visa document processing.

    This agent handles the 15% of documents that 1.0 workflow cannot process:
    - Multi-type documents (5+ pages)
    - Low quality images (quality < 0.7)
    - Handwritten content
    - Classification errors requiring recovery
    """

    def __init__(self, mcp_client, model="claude-opus-4-5-20251101"):
        super().__init__(
            model=model,
            system_prompt=AGENT_SYSTEM_PROMPT,
            tools=mcp_client.get_tools(),  # 6 MCP tools from be-legal-case
            hooks=[
                ValidationHook(),
                AuditHook(),
                CostTrackingHook()
            ]
        )
        self.mcp = mcp_client

    async def process_complex_document(
        self,
        request: ProcessingRequest
    ) -> ExtractionResult:
        """
        Entry point for agent processing.

        Agent autonomously decides:
        - Processing strategy (sequential vs parallel subagents)
        - Schema selection (can try multiple if first fails)
        - Retry strategies (analyzes WHY extraction failed)
        - Consolidation approach (cross-document reasoning)
        """

        # Agent SDK handles the ReAct loop:
        # 1. ANALYZE: Assess document complexity
        # 2. EXTRACT: Dynamic schema selection + OCR
        # 3. CONSOLIDATE: Cross-doc conflict resolution
        # 4. REFLECT: Quality check + escalation decision

        result = await self.run(
            input_data={
                "document_id": request.document_id,
                "case_id": request.case_id,
                "visa_type": request.visa_type,
                "attachments": request.attachments,  # Pre-processed by be-legal-case
                "existing_profile": request.existing_profile
            }
        )

        return ExtractionResult.from_agent_output(result)
```

**2. Subagents for Parallel Processing** (`agent/subagents.py`):
```python
class SegmentExtractorAgent(Agent):
    """
    Subagent for processing individual document segments in parallel.

    Main agent spawns multiple instances for:
    - Segment 1: Passport pages (0-1)
    - Segment 2: Bank statements (2-9)
    - Segment 3: Employment letters (10-14)

    Each subagent uses Haiku for cost efficiency.
    """

    def __init__(self, mcp_client):
        super().__init__(
            model="claude-haiku-4-5-20250110",  # Fast + cheap for segments
            system_prompt=SEGMENT_EXTRACTOR_PROMPT,
            tools=["get_schema", "correct_mrz"]  # Limited tool set
        )


class ConsolidatorAgent(Agent):
    """
    Subagent for merging segment results with conflict resolution.

    Uses Opus for complex reasoning:
    - Semantic equivalence ("John Smith" vs "Smith, John")
    - Confidence-based prioritization (passport > bank > letters)
    - Cross-field inference (MRZ → DOB, address consistency)
    """

    def __init__(self, mcp_client):
        super().__init__(
            model="claude-opus-4-5-20251101",  # Best reasoning for conflicts
            system_prompt=CONSOLIDATOR_PROMPT,
            tools=["run_validation", "update_profile"]
        )
```

**3. MCP Client** (`mcp/client.py`):
```python
from mcp import MCPClient

class LegalCaseMCPClient:
    """
    Connect to be-legal-case MCP server for 6 tools.

    Tools are pure IO operations (no decision logic):
    - get_schema, correct_mrz, run_validation
    - update_document, update_profile, get_case_context
    """

    def __init__(self, mcp_server_url: str):
        self.client = MCPClient(mcp_server_url)

    def get_tools(self) -> list:
        """Return MCP tools for agent to use"""
        return [
            self.client.get_tool("get_schema"),
            self.client.get_tool("correct_mrz"),
            self.client.get_tool("run_validation"),
            self.client.get_tool("update_document"),
            self.client.get_tool("update_profile"),
            self.client.get_tool("get_case_context")
        ]
```

**4. API Endpoint** (`api/endpoints.py`):
```python
from fastapi import FastAPI, HTTPException
from document_agent.agent import DocumentProcessorAgent
from document_agent.mcp import LegalCaseMCPClient

app = FastAPI(title="Document Agent 2.0")

# Initialize once at startup
mcp_client = LegalCaseMCPClient(settings.MCP_SERVER_URL)
agent = DocumentProcessorAgent(mcp_client)

@app.post("/api/v2/process-complex-document")
async def process_complex_document(request: ProcessingRequest):
    """
    Process complex documents that 1.0 workflow cannot handle.

    Called by be-legal-case routing logic when:
    - document.page_count > 5
    - document.quality_score < 0.7
    - document.has_multiple_types == true
    - workflow processing failed
    """
    try:
        result = await agent.process_complex_document(request)
        return result
    except Exception as e:
        # Log error, return to be-legal-case for fallback handling
        raise HTTPException(status_code=500, detail=str(e))
```

### Phase 4: Integration & Testing (Weeks 3-4)

**Deliverables**:
- Integration tests for Java ↔ Python communication
- MCP tool reliability tests (success rate >99%)
- Agent accuracy benchmarks on golden dataset
- Shadow mode deployment infrastructure

**Key milestones**:
```
✓ Single passport document: Agent accuracy = 89% (target: 85%+)
✓ Multi-document case: Agent accuracy = 91% (target: 87%+)
✓ Complex degraded doc: Agent accuracy = 86% vs Workflow 72%
✓ Latency: Agent 38s vs Workflow 42s (acceptable)
```

---

## Operational Metrics & Monitoring

### Success Metrics (updated from original targets)

| Metric | 1.0 Baseline | 2.0 Target (Hybrid) | Measurement Method |
|--------|--------------|---------------------|---------------------|
| **Simple doc accuracy** | 88% | 88%+ (no regression) | Weekly test suite (100 docs) |
| **Complex doc accuracy** | 75% | 92%+ | Manual review audit sampling |
| **Error self-recovery** | 30% | 75%+ | Retry success rate / total errors |
| **Manual review rate** | 15% | 8% | Reviews requested / total docs |
| **Avg processing time** | 42s | 35s (agent parallelization) | p50 latency monitoring |
| **Engineering velocity** | 2-3 days/visa | 0.5 days/visa | Time to add new visa type |

### Monitoring Dashboard

**Real-time metrics**:
```
Agent Health:
├── Accuracy (rolling 24h): 91.2% ✅ (target: 90%+)
├── Availability: 99.8% ✅ (target: 99%+)
├── Avg latency: 36s ✅ (target: <40s)
├── Cost per doc: $0.11 ✅ (target: <$0.15)
└── Fallback rate: 2.1% ✅ (target: <5%)

Document Routing:
├── Workflow 1.0: 6,834 docs (68%)
├── Agent 2.0: 3,166 docs (32%)
└── Manual review: 752 docs (7.5%)
```

**Alerting thresholds**:
| Condition | Alert Level | Action |
|-----------|-------------|--------|
| Accuracy <85% for 1 hour | Critical | Auto-fallback to 1.0, page oncall |
| Cost >$0.20/doc for 100 docs | Warning | Throttle agent routing, investigate |
| Latency >60s p95 | Warning | Scale Python service, check MCP latency |
| Fallback rate >10% | Critical | Disable agent routing, investigate |

---

## Architecture Decision Record (ADR)

### When to Use Workflow vs Agent

**Decision tree for new features**:

```
New feature requirement
    │
    ├─► Is the task enumerable (fixed steps, known inputs)?
    │       └─► YES → Use Workflow 1.0
    │           Examples: Standard form extraction, MRZ validation
    │
    ├─► Does it require cross-document reasoning or context awareness?
    │       └─► YES → Use Agent 2.0
    │           Examples: Name variant resolution, timeline construction
    │
    ├─► Does quality vary significantly across documents?
    │       └─► YES → Use Agent 2.0
    │           Examples: Handwritten notes, degraded scans
    │
    ├─► Is deterministic validation required for compliance?
    │       └─► YES → Use Workflow 1.0 (or Agent + Workflow validation layer)
    │           Examples: Legal rule validation, statutory checks
    │
    └─► Is the task exploratory or advisory?
            └─► YES → Agent-only (future capability)
                Examples: Multi-jurisdiction analysis, application strategy
```

**Example applications**:

| Feature | Chosen Approach | Rationale |
|---------|----------------|-----------|
| Passport MRZ extraction | **Workflow** | Fixed format, deterministic, fast |
| Bank statement parsing (6-month history) | **Agent** | Variable formats, cross-month reasoning |
| Legal validation (visa requirements) | **Workflow** | Deterministic rules, compliance critical |
| Name discrepancy resolution | **Agent** | Requires context (multiple docs, legal rules) |
| Travel history timeline construction | **Agent** | Variable sources, reasoning required |
| Dummy data generation | **Workflow** | Template-based, no reasoning needed |

---

## Next Steps & Milestones

**Immediate (Weeks 1-4)**: Foundation + Shadow Mode
```
✅ Week 1: Skills definition + MCP tools implementation
✅ Week 2: Python orchestrator + integration tests
□ Week 3: Shadow mode deployment + monitoring dashboard
□ Week 4: Accuracy validation on 1000-doc test set
```

**Short-term (Weeks 5-8)**: Selective Routing
```
□ Week 5: Implement routing logic in DocumentProcessingService
□ Week 6: Deploy to staging with 15% agent routing
□ Week 7: Production deployment with monitoring
□ Week 8: Optimize costs (Haiku substitution where possible)
```

**Medium-term (Weeks 9-16)**: Expansion & Optimization
```
□ Week 9-10: Expand agent coverage (>5 pages → >3 pages)
□ Week 11-12: Add cross-doc reasoning capabilities
□ Week 13-14: Optimize parallel segment processing
□ Week 15-16: Performance tuning, cost optimization
```

**Long-term (Q2-Q3)**: New Capabilities
```
□ Multi-jurisdiction case analysis (requires new agent skills)
□ Immigration strategy advisory (conversational agent)
□ Predictive case outcome modeling (LLM + case history)
□ Automated document remediation suggestions
```

**Success gate criteria** (must pass before next phase):
- Shadow mode → Routing: Agent accuracy ≥85% on simple, ≥90% on complex
- Routing → Expansion: Manual review rate ≤10%, no P0 incidents
- Expansion → New capabilities: Hybrid architecture stable for 4 weeks
