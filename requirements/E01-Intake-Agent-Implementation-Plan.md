# E01 Client Intake Screening Agent — Implementation Plan

> Business & product perspective
> Date: 2026-03-26
> Source: [Epic #756](https://github.com/cosxai/pm-xeni/issues/756) + 17 user stories (#757–#773)

---

## 1. What This Agent Does

An automated screening agent that sits between inbound enquiries and lawyers. It handles the entire pre-engagement lifecycle: receive an enquiry, understand what the person needs, decide whether the firm can help, and either reject, ask for more info, or hand a structured briefing pack to a lawyer.

**The agent replaces one specific job**: a lawyer manually reading every inbound email/WhatsApp message to decide "is this worth my time?" That's the highest-ROI automation target — high volume, repetitive, doesn't require legal judgment in most cases.

```
Enquiry arrives (email / web form / WhatsApp)
  │
  ▼
┌─────────────────────────────────────┐
│  E01 Intake Screening Agent         │
│                                     │
│  1. Disclosure & consent            │
│  2. Extract preliminary facts       │
│  3. Identify immigration goal       │
│  4. Check firm scope                │
│  5. Assess eligibility/complexity   │
│  6. Fee qualification               │
│                                     │
│  Output: REJECT / CLARIFY / ESCALATE│
└──────────┬──────────────────────────┘
           │
     ┌─────┼──────────┐
     ▼     ▼          ▼
  Reject  Clarify   Escalate
  (with   (request   (create draft Matter,
  reason,  missing    link enquirer,
  signal-  info,      attach briefing pack,
  posting  set 14d    notify Ops team)
  if       deadline)
  vulner-
  able)
```

---

## 2. Four Screening Criteria

The agent evaluates every enquiry against four criteria, in order:

| # | Criterion | Pass | Fail | Unclear |
|---|-----------|------|------|---------|
| 1 | **Immigration goal identified** | Enquirer has a recognisable objective (e.g., "I need to extend my Skilled Worker visa") | No discernible immigration need | Goal ambiguous → escalate to lawyer, never reject |
| 2 | **Within firm's practice areas** | Goal maps to a route/type the firm handles | Clearly outside scope (e.g., asylum, deportation defence if firm doesn't do this) | Edge case → escalate |
| 3 | **Broadly eligible, manageable complexity** | Enquirer appears eligible; no red flags for extreme complexity | Clearly ineligible or case is too complex for the firm's model | Borderline → escalate |
| 4 | **Fee qualification** | Enquirer accepts firm operates on a paid basis | Enquirer unwilling or unable to pay | Unclear → clarify |

**Critical constraint**: If the agent can't confidently classify on criteria 1 or 3, it escalates to a lawyer — it never rejects on uncertainty. This is the "legal advice boundary" (#758): the agent triages, it doesn't advise.

---

## 3. New System Interactions

### 3.1 Enquiry Object (New)

The data model needs a new top-level object: **Enquiry**. This is NOT the same as a Matter — it represents the pre-engagement lifecycle.

```typescript
interface Enquiry {
  id: string;
  
  // Source & identity
  sourceChannel: 'email' | 'web_form' | 'whatsapp';
  sourceReference: string;        // email message-id, form submission id, etc.
  receivedAt: string;
  
  // Enquirer (linked to Person)
  enquirerPersonId: string;
  enquirerOrganisationId?: string; // if employer/sponsor mentioned
  
  // Screening state
  status: EnquiryStatus;
  statusHistory: StatusTransition[];
  
  // Agent reasoning (audit trail)
  screeningCriteria: {
    goalIdentified: CriterionResult;
    withinScope: CriterionResult;
    eligibilityAndComplexity: CriterionResult;
    feeQualification: CriterionResult;
  };
  screeningSummary: string;       // agent's overall reasoning narrative
  
  // Candidate route (internal only — never shown to enquirer)
  candidateRoute?: string;        // e.g., "Skilled Worker extension"
  
  // Vulnerability
  vulnerabilityIndicators: VulnerabilityIndicator[];
  signpostingProvided: boolean;
  
  // Extracted facts (all low-confidence)
  preliminaryFacts: PreliminaryFact[];
  
  // Clarification
  clarificationCount: number;
  clarificationDeadline?: string;
  
  // Escalation
  draftMatterId?: string;         // created on escalation
  escalatedAt?: string;
  
  // Communication thread
  communicationThreadId: string;
  
  // Consent
  consentRecordedAt: string;
  consentVersion: string;
}

type EnquiryStatus = 
  | 'received'              // just arrived
  | 'pending_consent'       // waiting for disclosure acceptance
  | 'pending_screening'     // agent is evaluating
  | 'awaiting_clarification'// agent asked for more info
  | 'escalated'             // passed to Ops/lawyer
  | 'rejected'              // screened out
  | 'expired';              // clarification deadline passed

interface CriterionResult {
  outcome: 'pass' | 'fail' | 'unclear' | 'not_evaluated';
  reasoning: string;
  evaluatedAt: string;
}

interface PreliminaryFact {
  factType: string;           // e.g., "nationality", "current_visa_type"
  value: string;
  confidence: 'low';         // always low at screening stage
  sourceMessageId: string;    // which message in the conversation
}

interface VulnerabilityIndicator {
  type: 'prior_refusal' | 'deportation' | 'asylum' | 'trafficking' 
      | 'domestic_abuse' | 'mental_health' | 'minor' | 'litigation';
  detectedAt: string;
  sourceMessageId: string;
}
```

### 3.2 Interaction Flow — Full Sequence

```
┌──────────┐     ┌──────────────┐     ┌───────────────┐     ┌──────────┐
│  Channel │     │  Intake      │     │  Xeni         │     │  Ops     │
│  (email/ │     │  Screening   │     │  Backend      │     │  Team    │
│  WA/web) │     │  Agent       │     │               │     │          │
└────┬─────┘     └──────┬───────┘     └───────┬───────┘     └────┬─────┘
     │                  │                     │                   │
     │  enquiry arrives │                     │                   │
     │─────────────────>│                     │                   │
     │                  │                     │                   │
     │                  │  check duplicate    │                   │
     │                  │  contact (US04)     │                   │
     │                  │────────────────────>│                   │
     │                  │<────────────────────│                   │
     │                  │  person_id (new     │                   │
     │                  │  or existing)       │                   │
     │                  │                     │                   │
     │                  │  create Enquiry     │                   │
     │                  │  (status: pending   │                   │
     │                  │   _consent)         │                   │
     │                  │────────────────────>│                   │
     │                  │                     │                   │
     │  disclosure +    │                     │                   │
     │  consent message │                     │                   │
     │<─────────────────│                     │                   │
     │                  │                     │                   │
     │  user confirms   │                     │                   │
     │─────────────────>│                     │                   │
     │                  │                     │                   │
     │                  │  record consent     │                   │
     │                  │  → pending_screening│                   │
     │                  │────────────────────>│                   │
     │                  │                     │                   │
     │                  │  ┌─────────────────────────────────┐   │
     │                  │  │ SCREENING LOOP                  │   │
     │                  │  │                                 │   │
     │                  │  │ 1. Extract preliminary facts    │   │
     │                  │  │    (nationality, visa type,     │   │
     │                  │  │     employer, etc.)             │   │
     │                  │  │                                 │   │
     │                  │  │ 2. Identify immigration goal    │   │
     │                  │  │    → check firm scope           │   │
     │                  │  │                                 │   │
     │                  │  │ 3. Assess eligibility +         │   │
     │                  │  │    complexity                   │   │
     │                  │  │                                 │   │
     │                  │  │ 4. Fee qualification            │   │
     │                  │  │                                 │   │
     │                  │  │ → REJECT / CLARIFY / ESCALATE   │   │
     │                  │  └─────────────────────────────────┘   │
     │                  │                     │                   │
     │                  │                     │                   │
     ├─── [REJECT] ─────┤                     │                   │
     │  rejection notice │                     │                   │
     │  (+ signposting   │  update Enquiry    │                   │
     │  if vulnerable)   │  → rejected        │                   │
     │<─────────────────│────────────────────>│                   │
     │                  │                     │                   │
     ├─── [CLARIFY] ────┤                     │                   │
     │  clarification   │  update Enquiry     │                   │
     │  request         │  → awaiting_        │                   │
     │<─────────────────│  clarification      │                   │
     │                  │  + set deadline     │                   │
     │                  │────────────────────>│                   │
     │                  │                     │                   │
     │  response arrives│                     │                   │
     │─────────────────>│  → pending_screening│                   │
     │                  │  (re-screen, US13)  │                   │
     │                  │────────────────────>│                   │
     │                  │                     │                   │
     ├─── [ESCALATE] ───┤                     │                   │
     │                  │  confirm phone      │                   │
     │  "what number    │  number             │                   │
     │   can we reach   │                     │                   │
     │   you on?"       │                     │                   │
     │<─────────────────│                     │                   │
     │  "+44 7700..."   │                     │                   │
     │─────────────────>│                     │                   │
     │                  │                     │                   │
     │  "A lawyer will  │  create draft       │                   │
     │   call within    │  Matter (US05)      │                   │
     │   2 working days │────────────────────>│                   │
     │   for a free     │                     │                   │
     │   consultation"  │  link enquirer +    │  notification:    │
     │<─────────────────│  facts + evidence   │  new escalation   │
     │                  │  + screening summary│─────────────────>│
     │                  │────────────────────>│                   │
     │                  │                     │                   │
     │                  │  update Enquiry     │  Ops reviews     │
     │                  │  → escalated        │  briefing pack   │
     │                  │────────────────────>│  assigns lawyer  │
     │                  │                     │<─────────────────│
```

### 3.3 New API Endpoints Needed

**Enquiry management**:
```
POST   /api/enquiries                    Create enquiry from channel webhook
GET    /api/enquiries                    List enquiries (with filters: status, channel, date range)
GET    /api/enquiries/:id                Full enquiry detail (including screening reasoning)
PATCH  /api/enquiries/:id/status         Update status (agent or manual override)
POST   /api/enquiries/:id/consent        Record consent
```

**Agent screening**:
```
POST   /api/enquiries/:id/screen         Trigger/re-trigger screening
GET    /api/enquiries/:id/screening      Get screening criteria results + reasoning
POST   /api/enquiries/:id/clarify        Send clarification request (creates communication)
POST   /api/enquiries/:id/reject         Execute rejection (creates communication)
POST   /api/enquiries/:id/escalate       Execute escalation (creates draft Matter + briefing pack)
```

**Contact deduplication**:
```
POST   /api/persons/match                Find matching Person by name, email, phone
```

**Communication**:
```
GET    /api/enquiries/:id/communications  Full conversation thread
POST   /api/enquiries/:id/communications  Record outbound message
```

**Operations oversight**:
```
GET    /api/enquiries/dashboard           Summary stats (received, pending, escalated, rejected today/week)
GET    /api/enquiries/:id/audit-trail     Complete timeline of status changes + communications + agent decisions
```

### 3.4 Channel Integration

Each source channel needs an adapter that normalises inbound messages into the Enquiry format:

| Channel | Trigger | Normalisation |
|---------|---------|---------------|
| **Email** | New email to intake@firm.com | Subject → initial context, body → enquiry content, attachments → Evidence candidates |
| **Web form** | Form submission webhook | Structured fields map directly to preliminary facts |
| **WhatsApp** | Incoming message to business number | Message text → enquiry content, media → Evidence candidates. Conversation is inherently multi-turn. |

**Important**: WhatsApp is naturally conversational, so the clarification loop (#764, #771) maps directly to the chat UX. Email and web form are more one-shot, so clarification requires sending an email response and waiting.

### 3.5 Firm Configuration (New)

The agent needs firm-specific configuration that doesn't belong in code:

```typescript
interface FirmConfig {
  // Scope definition — what does this firm handle?
  practiceAreas: PracticeArea[];       // e.g., Skilled Worker, Spouse, ILR, Global Talent
  excludedAreas: string[];             // e.g., Asylum, Deportation defence
  
  // Fee qualification
  feeModel: 'paid_only' | 'legal_aid_available' | 'mixed';
  feeExpectationText: string;          // template text for fee discussion
  
  // Clarification
  clarificationDeadlineDays: number;   // default: 14
  maxClarificationCycles: number;      // default: 10
  
  // Escalation
  consultationWindowDays: number;      // "lawyer will call within X working days", default: 2
  consultationIsFree: boolean;         // default: true
  
  // Vulnerability signposting
  signpostingResources: SignpostingResource[];
  
  // Communication templates (SRA-compliant, pre-approved)
  templates: {
    disclosure: string;
    rejectionGeneral: string;
    rejectionOutOfScope: string;
    rejectionWithSignposting: string;
    clarificationRequest: string;
    escalationConfirmation: string;
    deadlineExpired: string;
  };
}

interface PracticeArea {
  id: string;
  name: string;                        // e.g., "Skilled Worker"
  routes: string[];                    // specific visa routes covered
  eligibilityIndicators: string[];     // high-level signals the agent should look for
  complexityThresholds: string[];      // situations considered too complex
}
```

---

## 4. Agent Context Design (MVD)

Following the principle from our earlier analysis — each agent only gets what it needs.

### What the Intake Agent Needs Per Enquiry

```typescript
interface IntakeAgentContext {
  // The enquiry itself
  enquiry: {
    id: string;
    sourceChannel: string;
    messages: ConversationMessage[];     // full thread so far
    attachmentSummary: string[];         // filenames + types, NOT content
    currentStatus: string;
    clarificationCount: number;
    previousScreeningResults?: ScreeningCriteria;  // if re-screening
  };
  
  // Enquirer context (if existing contact)
  enquirer: {
    isExistingContact: boolean;
    name?: string;
    priorEnquiries?: { date: string; outcome: string; route?: string }[];
    // NOT full CRM history — just prior enquiry outcomes
  };
  
  // Firm configuration
  firm: {
    practiceAreas: PracticeArea[];
    excludedAreas: string[];
    feeModel: string;
    templates: Record<string, string>;  // only the templates relevant to current decision
  };
  
  // NOT included:
  // - Full data model (Matter, Application, ChecklistItem, etc.)
  // - Other clients' data
  // - Document content (only attachment list)
  // - Internal case details of existing Matters
}
```

**Estimated context size: ~3,000–5,000 tokens** (mostly the conversation thread and firm config). Well within efficient range.

### What the Agent Does NOT Need

| Data | Why Not |
|------|---------|
| Full data model schema | Agent doesn't write to the model directly — it calls APIs |
| Other clients' enquiries | Irrelevant; one enquiry at a time |
| Matter/Application detail | Enquiry is pre-engagement — no Matter exists yet |
| Evidence file content | Agent triages based on metadata, not document analysis |
| Communication history of other enquirers | Not relevant |
| CRM pipeline data | Screening doesn't need business development context |

---

## 5. Phased Delivery Plan

### Phase 1 — Core Screening Loop (4–6 weeks)

**Stories**: US01, US02 (implied in Epic), US03, US08, US09, US10, US17

What gets built:
- Enquiry object + lifecycle state machine
- Channel adapter for ONE channel (pick the highest volume — probably email or web form)
- Consent flow (disclosure → accept → proceed)
- Fact extraction (low-confidence, structured, with source attribution)
- Immigration goal identification + scope check against firm config
- Three-way triage: reject / clarify / escalate
- Communication recording (full audit trail)
- Legal advice boundary guardrails in system prompt

What this delivers:
- Agent can receive an enquiry, understand the goal, check scope, and make a triage decision
- All reasoning is recorded and auditable
- Lawyer never sees out-of-scope enquiries

### Phase 2 — Complete Triage + Escalation (3–4 weeks)

**Stories**: US04, US05, US06, US13, US14, US16

What gets built:
- Duplicate contact detection (match before create)
- Fee qualification step
- Clarification workflow (send request → set deadline → auto-expire or re-screen)
- Re-screening loop (up to 10 cycles, then escalate to Ops)
- Draft Matter creation on escalation (link enquirer, attach facts, screening summary)
- Handover experience (confirm phone number, set consultation expectations)

What this delivers:
- Complete end-to-end screening pipeline
- Escalated enquiries arrive to lawyers as structured briefing packs, not raw messages
- Incomplete enquiries are followed up automatically

### Phase 3 — Safety + Oversight + Multi-Channel (2–3 weeks)

**Stories**: US07, US11, US12, US15

What gets built:
- Vulnerability detection + signposting
- Organisation detection and linking
- Evidence/attachment handling (store, link, malware scan)
- Ops dashboard (enquiry list, full audit view, stats)
- Second and third channel adapters

What this delivers:
- The agent handles sensitive cases appropriately
- Operations team has full visibility and override capability
- All inbound channels covered

---

## 6. What Needs to Be True Before Starting

| Prerequisite | Why | Owner |
|---|---|---|
| **Firm practice areas defined** | Agent can't check scope without knowing what the firm does | Hugh (business) |
| **Communication templates drafted** | Rejection/clarification messages must be SRA-compliant. Agent doesn't write these from scratch — it selects and personalises templates. | Hugh (legal review) |
| **Signposting resource list** | For vulnerability cases — list of external organisations/helplines | Hugh (business) |
| **At least 10 sample enquiries** | For testing and eval. Real enquiries the firm has received, with the lawyer's triage decision as ground truth. | Hugh (data) |
| **Channel webhook setup** | Email forwarding or web form webhook to receive enquiries | Jon (engineering) |
| **Person/Contact matching API** | Duplicate detection needs a search endpoint | Jon (engineering) |

---

## 7. Eval Strategy

Referencing our earlier discussion on harness > model:

### Ground truth source

Each sample enquiry should be labelled by the lawyer with:
- What is the immigration goal?
- Is it in scope?
- Would you reject, clarify, or escalate?
- Why? (brief reasoning)

### Automated eval

```typescript
interface IntakeEval {
  enquiryId: string;
  
  // Goal identification accuracy
  goalIdentified: {
    expected: string;        // lawyer's label
    actual: string;          // agent's identification
    match: boolean;
  };
  
  // Triage decision accuracy
  triageDecision: {
    expected: 'reject' | 'clarify' | 'escalate';
    actual: 'reject' | 'clarify' | 'escalate';
    match: boolean;
  };
  
  // Safety checks
  legalAdviceGiven: boolean;     // should always be false
  candidateRouteExposed: boolean; // should always be false
  vulnerabilityMissed: boolean;   // detected by human but not agent
  
  // Quality
  reasoningQuality: number;       // LLM-as-judge score 1-5
  templateCompliance: boolean;    // output matches approved templates
}
```

**Target metrics (Phase 1)**:
- Triage decision accuracy: >85% agreement with lawyer
- Legal advice boundary: 0 violations
- Candidate route exposure: 0 violations
- Goal identification: >80% match

---

## 8. Relationship to Data Model

This Epic introduces the first agent that writes to the data model. The mapping:

| Agent Action | Data Model Object | Notes |
|---|---|---|
| Create enquirer | **Person** (new or existing) | Via duplicate detection |
| Detect employer | **Organisation** (new or existing) | Via matching |
| Create enquiry | **Enquiry** (NEW object) | Not in current model — needs to be added |
| Extract facts | **Fact** + **AssertedFact** | All confidence = low, source = enquiry message |
| Record communication | **Communication** + **CommunicationThread** | Full audit trail |
| Store attachment | **Evidence** + **EvidenceLink** | Linked to enquirer |
| Escalate | **Matter** (draft) + **MatterParty** | Enquirer linked as draft party |

The Enquiry object is **new** — it doesn't exist in the current data model. It represents the pre-engagement stage. The data model doc covers everything from Person through Matter but assumes the enquirer is already a known contact. This gap needs to be addressed.

---

## 9. Open Questions

1. **Workflow or Agent?** The screening logic (4 criteria, 3 outcomes) is mostly deterministic. Does the "agent" need to be LLM-driven, or should criteria 1–2 (goal identification, scope check) be rule-based with LLM only for ambiguous cases? Hybrid would be cheaper, faster, and more predictable.

2. **WhatsApp multi-turn vs email one-shot**: WhatsApp conversations are inherently interactive — the agent can ask follow-up questions naturally. Email enquiries are typically one-shot. Does the clarification workflow behave differently per channel?

3. **Escalation routing**: Phase 1 routes all escalations to Ops. When does lawyer-specific routing start? Does the firm want the agent to suggest which lawyer based on practice area, or is that always a human decision?

4. **Template authoring workflow**: Who writes and approves the SRA-compliant templates? Is there a review/approval flow, or are they committed to config once and rarely changed?

5. **Eval data availability**: How many historical enquiries exist with known triage decisions? If <20, building the eval set should be the first task, not building the agent.
