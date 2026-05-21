# Agent-Native UI Strategy — Xeni Platform

> Product strategy for transitioning from CRUD-centric to agent-native UI
> Date: 2026-04-01
> Context: Analysis of E01 (Intake Agent) and E02 (Domain Model)

---

## 1. Problem Statement

Xeni's data model (E02) defines a rich domain hierarchy: **Person → Matter → Application → Party**. Traditional case management systems expose this hierarchy as CRUD interfaces — lawyers manually create Matters, fill in Person details, assign Party roles, and manage Applications through forms.

However, Xeni's agent architecture (E01 onwards) fundamentally changes who creates and manages these objects. The Intake Screening Agent automatically creates Person records, draft Matters, and Party assignments as byproducts of its screening workflow. Subsequent agents (Fact Extraction, Risk Assessment, Checklist Management) further automate the creation and maintenance of domain objects.

**The core question**: If agents are creating and managing these objects, should the UI still be built around CRUD operations on them?

**The answer**: Not entirely — but the transition must be progressive, not abrupt.

---

## 2. Core Analysis: Do Matter and Person Need UI Creation Flows?

### Person — Agent-created, not user-created

In an agent-native system, Person records emerge from:

| Source | Agent Responsibility |
|---|---|
| Inbound enquiry | E01 Intake Agent detects enquirer, does duplicate matching (`POST /api/persons/match`), creates or reuses Person record |
| Document upload | E03 Fact Extraction Agent identifies individuals from evidence (passport scans, employment contracts) |
| Conversation | Agent identifies dependants, sponsors, referees mentioned in dialogue |
| Referral | Agent parses referral information and creates Organisation + Person records |

**UI implication**: Person does not need an independent creation form. Users need:
- **Search and browse** — find existing Person records across matters
- **View and verify** — see what the agent extracted, correct errors
- **Merge** — handle duplicates the agent missed

But **not** a "New Person" wizard with name/DOB/nationality fields. That information enters the system through documents and conversations, not forms.

### Matter — Dual-path creation with agent as primary

E01 defines Matter creation as the outcome of agent escalation:

```
Enquiry → Agent screening → ESCALATE → Draft Matter created automatically
```

This covers the highest-volume intake channel. However, other Matter creation paths exist that agents don't yet handle:

| Scenario | Currently | Agent-native |
|---|---|---|
| Enquiry escalation | Manual | **Agent-created** (E01 Phase 2) |
| Phone consultation | Manual | Manual (no agent involved) |
| Referral from another firm | Manual | Manual (structured data, doesn't need AI) |
| Existing client new matter | Manual | Could be agent-assisted in future |
| Walk-in | Manual | Manual |

**UI implication**: Matter needs **both** paths:
1. Agent-created Draft Matter (primary path, scales with volume)
2. Manual creation (fallback for phone/walk-in/referral scenarios)

Over time, the manual path should be de-emphasised but never removed, because:
- Legal compliance (SRA) requires firms to control engagement creation
- Edge cases always exist
- Agent trust takes time to establish

### Application — Fully agent-managed

Applications are created within the context of a Matter when the agent identifies the filing structure (e.g., main applicant + 2 dependants = 3 Applications). Users should see Applications within a Matter but not manage them as standalone entities.

### Party — Invisible to users

Party role assignments (MatterParty, ApplicationParty) are implementation details that enable document disambiguation and role-based logic. Users should never interact with Party objects directly. The UI should show "who is involved in this matter" as a simple participant list, not as a role assignment interface.

---

## 3. Progressive Adoption Path

The transition from CRUD-centric to agent-native happens in four phases. Each phase maintains backward compatibility while shifting the default interaction pattern.

### Phase 0: CRUD-Only (Current State)

```
User manually creates everything:
  Matter → Person → Application → Party → Evidence → Facts
```

- All entity management through forms
- No agent involvement
- Standard case management UI

### Phase 1: CRUD + Agent Assist (Target with E01)

```
Agent creates draft objects ←→ User reviews, confirms, supplements
CRUD still available as fallback for all operations
```

**Key characteristics**:
- Agent creates Draft Matters on escalation, but lawyers can also create manually
- Agent matches/creates Person records, but manual creation still available
- Agent pre-fills Party roles (US08 pre-population), but lawyers can adjust
- Agent extracts Facts, but lawyers review and confirm
- CRUD interfaces remain the primary navigation paradigm
- Agent appears as an **assistant panel** alongside existing views

**What changes in the UI**:

| Component | Change |
|---|---|
| Matter list | Add a "Draft" status badge for agent-created matters; add filter for "needs review" |
| Matter creation | Keep "New Matter" button; add "Agent Intake" as a second entry point |
| Person management | Add agent-suggested matches when creating; show "auto-created" badge |
| Matter detail | Add an agent sidebar showing extracted facts, screening summary, suggested actions |
| Navigation | Add an agent conversation panel (collapsible sidebar or bottom sheet) |
| Notifications | Add agent-generated notifications ("New draft matter requires review") |

### Phase 2: Agent-Primary + CRUD Fallback (Post-E01 maturity)

```
Agent handles most creation and management
CRUD available but de-emphasised (hidden behind "Advanced" or "+" menu)
```

**Key characteristics**:
- Default "new matter" flow starts with agent conversation, not a form
- Manual creation moved to a secondary menu ("Create manually")
- Agent manages Person lifecycle, manual editing only for corrections
- Dashboard becomes the primary overview, not entity lists
- Review queues (E07) become the primary lawyer workflow

**What changes in the UI**:

| Component | Change |
|---|---|
| Primary navigation | Agent conversation becomes the default view |
| Matter creation | Agent conversation is the default; "Create manually" becomes a secondary option |
| Person management | Replaced by a search/directory view; creation hidden |
| Work management | Review queues and agent-generated tasks replace manual CRUD |
| Matter detail | Agent-enriched view with minimal manual editing |

### Phase 3: Intent-Centric (Long-term vision)

```
User expresses intents through conversation
Agent orchestrates all entity management
CRUD exists only as edge-case escape hatch
```

**Key characteristics**:
- Agent conversation is the entire application
- Matter/Person/Application are backend concepts, not UI concepts
- Users see "cases" and "people" as conversation context, not as objects to manage
- CRUD surfaces only when agent capabilities are insufficient
- The UI is primarily: conversation + dashboard + review queue + audit trail

---

## 4. Phase 1 Detailed Design Decisions

### Matter

| Decision | Rationale |
|---|---|
| Keep "New Matter" button | Lawyers need manual creation for phone/walk-in/referral cases |
| Add "Agent Intake" pathway | E01 escalation creates Draft Matters automatically |
| Show Draft Matters in a distinct section | Lawyers must review and approve before they become OPEN |
| Agent-created Matters include a briefing pack | Screening summary, preliminary facts, and evidence from the enquiry |
| Allow editing all fields on agent-created Matters | Trust-building: lawyers need to feel they can correct the agent |

### Person

| Decision | Rationale |
|---|---|
| Keep manual Person creation | Needed for phone/walk-in scenarios where agent isn't involved |
| Add agent-suggested matching | When creating manually, show "Did you mean…?" suggestions |
| Show provenance on Person records | Badge: "Created by Intake Agent" vs "Created by [User]" |
| No standalone Person management page in primary nav | People are accessed through Matter context or search |

### Application

| Decision | Rationale |
|---|---|
| No standalone Application creation | Applications only exist within a Matter; agent creates them based on filing structure |
| Show Applications as tabs/sections within Matter detail | Lawyers need to see the filing structure but not manage Applications independently |
| Agent pre-populates Party roles per US08 | Cross-level pre-population with independence |

### Evidence

| Decision | Rationale |
|---|---|
| Simple drag-and-drop upload within Matter context | Not a file manager; Evidence enters through conversation or direct upload |
| Agent prompts for missing documents | Based on Checklist (E05), agent tells lawyer "I still need Zhang Wei's passport" |
| Show extraction results on Evidence | After upload, agent shows what Facts it extracted from the document |

### Fact

| Decision | Rationale |
|---|---|
| No direct Fact editing interface | Facts are agent-managed; humans interact through discrepancy review |
| Show Facts as read-only in Matter context | Grouped by category (identity, employment, financial, etc.) |
| FactDiscrepancy triggers review queue item | When agent detects conflicting facts, route to lawyer for resolution |

---

## 5. B2B vs C2C Differentiation

### B2B (Law Firm — Lawyer/Caseworker)

**UI paradigm**: Co-pilot

The lawyer remains in control. The agent accelerates and automates, but the lawyer makes final decisions on all case-affecting actions.

```
┌─────────────────────────────────────────────────┐
│  Xeni — Law Firm Dashboard                      │
│                                                 │
│  ┌──────────┐  ┌────────────────────────────┐  │
│  │ Nav      │  │ Main Content               │  │
│  │          │  │                            │  │
│  │ Dashboard│  │ [Matter List / Detail /    │  │
│  │ Matters  │  │  Review Queue / etc.]      │  │
│  │ Intake   │  │                            │  │
│  │ Reviews  │  │                            │  │
│  │ Settings │  │                            │  │
│  │          │  │                            │  │
│  └──────────┘  └────────────────────────────┘  │
│                                                 │
│  ┌─────────────────────────────────────────────┐│
│  │ Agent Panel (collapsible)                   ││
│  │ "Zhang Wei's passport has been processed.   ││
│  │  I found 3 new facts. Review?"              ││
│  └─────────────────────────────────────────────┘│
└─────────────────────────────────────────────────┘
```

**Key principle**: Agent suggests, lawyer decides. Matter and Person are visible entities with CRUD capabilities, augmented by agent automation.

### C2C (Applicant — Immigration Client)

**UI paradigm**: Full agent-native

The applicant has zero awareness of Matter, Person, Application, or any domain entity. Their experience is purely conversational and task-oriented.

```
┌─────────────────────────────────────────────────┐
│  Xeni — 你的移民助手                              │
│                                                 │
│  ┌─────────────────────────────────────────────┐│
│  │                                             ││
│  │  Zeni: 你好！我是 Zeni，你的移民助手。        ││
│  │        你目前持什么签证在英国？               ││
│  │                                             ││
│  │  You:  我是 Skilled Worker 签证，            ││
│  │        明年3月到期                           ││
│  │                                             ││
│  │  Zeni: 收到！你的签证将于 2027年3月 到期。    ││
│  │        我会在到期前 90 天提醒你开始准备续签。  ││
│  │        你想设定什么移民目标？                  ││
│  │                                             ││
│  └─────────────────────────────────────────────┘│
│                                                 │
│  ┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐          │
│  │ 对话  │ │ 状态  │ │ 文档  │ │ 律师  │          │
│  └──────┘ └──────┘ └──────┘ └──────┘          │
└─────────────────────────────────────────────────┘
```

**Key principle**: No CRUD, no entities, no forms. Everything happens through conversation. Behind the scenes, the agent creates Person records, tracks visa status as Facts, and generates ChecklistItems — but the user only sees a chat interface with a few status views.

---

## 6. Migration Risk Mitigation

| Risk | Mitigation |
|---|---|
| Agent creates incorrect Matter/Person records | All agent-created objects start as "Draft" requiring lawyer review |
| Lawyers resist losing CRUD control | Phase 1 adds agent capabilities without removing any existing features |
| Agent downtime blocks case creation | Manual CRUD always available as fallback |
| Duplicate Person records from agent | Duplicate detection (`POST /api/persons/match`) runs before creation; merge UI for handling misses |
| SRA compliance gaps | Audit trail records whether each action was agent-initiated or human-initiated; full communication history preserved |
| Agent hallucination in fact extraction | All agent-extracted facts are "Provisionally Usable" (E03 quality tiers) until human-verified |

---

## 7. Success Metrics for Phase 1

| Metric | Target | Measurement |
|---|---|---|
| Agent-created Draft Matters accepted without major edits | > 80% | Diff between agent draft and final OPEN Matter |
| Person duplicate detection accuracy | > 95% | False positive and false negative rates |
| Lawyer time to process inbound enquiry | 50% reduction | Before/after comparison |
| CRUD fallback usage rate | Declining month over month | Percentage of Matters created manually vs agent-created |
| Agent trust score (lawyer survey) | Increasing over time | Quarterly NPS-style survey |

---

## 8. Relationship to Existing Epics

| Epic | Relevance to This Strategy |
|---|---|
| **E01 — Intake Agent** | Implements Phase 1 agent-created Matter pathway; first agent writing to the data model |
| **E02 — Domain Model** | Defines the entities; this strategy determines how they surface in UI |
| **E03 — Fact Extraction** | Agent-managed Facts; UI shows read-only with discrepancy review |
| **E05 — Checklist Management** | Agent generates checklists; UI shows progress, not CRUD |
| **E06 — Risk Assessment** | Agent flags risks; UI routes to review queue |
| **E07 — Review Queues** | Primary lawyer workflow in Phase 2+; replaces CRUD as main interaction |
| **C2C Epics 1-2** | Full agent-native from day one; no CRUD ever exposed to applicants |
