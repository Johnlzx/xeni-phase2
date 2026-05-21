# PRD: Immigration Status Tracker MVP

> Xeni C-end — First product release
> Date: 2026-03-25
> Status: Draft

---

## 1. Product Vision

A personal immigration status management tool for people living in the UK on a visa. Not a legal case management system — a simple, private, secure place to track "where am I, what do I need to watch out for, and what's changing."

**One-liner**: Know your immigration status. Stay on track. Never miss a deadline.

### Target Users

| User | Scenario |
|------|----------|
| Skilled Worker visa holder | 3 years left, wants countdown + absence tracking for future ILR |
| Student visa holder | Graduating soon, needs to understand next steps |
| Graduate visa holder | 2-year clock ticking, exploring Skilled Worker switch |
| Spouse visa holder | Tracking residence requirement for ILR |
| Anyone with UK immigration status | Wants a single place to see their situation |

### What This Is NOT

- Not a visa application tool (no form filling, no submission)
- Not a legal advice tool (no eligibility assessment)
- Not a CRM or case management system
- Not a document processing pipeline

These capabilities may come later, but this MVP is strictly: **status tracking + secure document vault**.

---

## 2. Core Features

### 2.1 Immigration Status Record

**User story**: As a visa holder, I want to record my current immigration status so I can see my situation at a glance.

**Data captured**:

| Field | Type | Required | Example |
|-------|------|----------|---------|
| Visa type | Select | Yes | Skilled Worker, Student, Graduate, Spouse, ILR, etc. |
| Start date | Date | Yes | 2023-04-15 |
| Expiry date | Date | Yes | 2026-04-15 |
| Visa reference / BRP number | Text | No | BRP-XXXXXX |
| Sponsor name | Text | Conditional (work visas) | Company ABC Ltd |
| CoS reference | Text | No | COS-XXXXXX |
| Key conditions | Auto-populated based on visa type | — | No public funds, max absence days, etc. |

**Behaviour**:
- On creation, system auto-generates relevant reminders and tracking rules based on visa type
- Visa type selection drives which fields appear (e.g., Sponsor only shows for sponsored routes)
- Conditions are pre-populated from a rule set per visa type, user can acknowledge/review but not edit

### 2.2 Countdown & Reminders

**User story**: As a visa holder, I want to know how long until my visa expires and receive reminders at key milestones.

**Auto-generated reminders** (based on visa type):

| Trigger | Reminder |
|---------|----------|
| 6 months before expiry | "Your visa expires in 6 months. Start thinking about your next step." |
| 3 months before expiry | "Your visa expires in 3 months. If you plan to extend or switch, now is the time to prepare." |
| 28 days before expiry | "You can now submit a renewal/extension application (28-day window)." |
| 14 days before expiry | "Urgent: Your visa expires in 2 weeks." |
| Expiry day | "Your visa has expired today." |

**Display**:
- Dashboard card showing days remaining (large, prominent number)
- Visual indicator: green (>6m) → amber (3-6m) → red (<3m)
- Push notification support (future: mobile)

### 2.3 Goal Setting & Requirement Tracking

**User story**: As a visa holder with a long-term goal (e.g., ILR or citizenship), I want to track my progress toward that goal.

**Supported goals** (MVP):

| Goal | Key Requirement | Tracking |
|------|----------------|----------|
| ILR (via Skilled Worker) | 5 years continuous residence, max 180 days absence/year | Absence counter, timeline to eligibility |
| ILR (via Spouse) | 5 years, max 180 days absence/year | Same |
| British Citizenship | 5 years residence since ILR, max 450 days absence in 5 years, max 90 days in last year | Multi-year absence tracking |

**Behaviour**:
- User optionally sets a goal
- System calculates earliest eligible date
- System shows progress bar (e.g., "3 of 5 qualifying years completed")
- Absence tracking links directly to goal requirements (see 2.4)

### 2.4 Absence Tracker

**User story**: As someone working toward ILR/citizenship, I want to log my trips abroad so I know if I'm within the allowed absence limits.

**Input**: 
- Departure date + return date (or "currently abroad")
- Destination (optional)
- Purpose (optional: holiday, work, family)

**Output**:
- Total days absent in current qualifying year
- Total days absent across full qualifying period
- Days remaining before hitting limit
- Warning when approaching threshold (e.g., >150 of 180 days used)

**Behaviour**:
- Manual entry (MVP)
- Future: passport scan to auto-detect travel stamps
- Calendar year vs visa year calculation (configurable per goal type)

### 2.5 Event Timeline

**User story**: As a visa holder, I want to record significant changes that affect my immigration status.

**Event types**:

| Event | Impact | System Response |
|-------|--------|----------------|
| Job change | Sponsor changes, may need new CoS | Update sponsor info, prompt: "You may need to apply for a Change of Employment. This should be done before starting your new role or as soon as possible after." |
| Employer sponsor licence revoked | Visa validity at risk | Alert: "Your sponsor's licence status has changed. Seek legal advice immediately." |
| Salary change | May affect visa conditions | Check against minimum salary threshold, warn if below |
| Relationship change (spouse route) | May affect visa validity | Prompt relevant guidance |
| Address change | Must notify Home Office | Reminder: "You must update your address with the Home Office." |
| Child born | May add dependant | Guidance on dependant visa options |
| Travel recorded | Absence tracking updated | Auto-update absence counter |

**Behaviour**:
- User selects event type → fills relevant fields → system records and applies consequences
- Timeline view shows all events chronologically
- Each event can have notes attached

### 2.6 Secure Document Vault

**User story**: As a visa holder, I want to store my immigration documents securely, knowing that even the service provider cannot access them.

This is both a **functional requirement** (documents needed for status tracking and future features) and a **trust/security requirement** (immigration documents are extremely sensitive).

#### 2.6.1 Security Model — Client-Side Encryption

Inspired by 1Password's security architecture. The goal is **zero-knowledge encryption** — Xeni servers never see plaintext documents or the keys to decrypt them.

**Key architecture**:

```
┌─────────────────────────────────────────────────┐
│                  User's Device                   │
│                                                  │
│  Account Password ──┐                            │
│                     ├──→ Master Key (derived)     │
│  Secret Key ────────┘    (never leaves device)   │
│  (generated locally,                             │
│   user downloads &                               │
│   stores offline)        Master Key              │
│                            │                     │
│                            ▼                     │
│                     Vault Key (encrypted)         │
│                            │                     │
│                            ▼                     │
│                     Document encrypted            │
│                     locally before upload         │
│                                                  │
└─────────────────────────────────────────────────┘
                         │
                         ▼ (encrypted blob only)
                ┌─────────────────┐
                │   Xeni Server   │
                │                 │
                │  Stores only:   │
                │  - encrypted    │
                │    blobs        │
                │  - encrypted    │
                │    vault key    │
                │  - metadata     │
                │    (filename,   │
                │     type, date) │
                │                 │
                │  CANNOT decrypt │
                │  without user's │
                │  Master Key     │
                └─────────────────┘
```

**Key components**:

| Component | Description |
|-----------|-------------|
| **Account Password** | User-chosen password, used for login and key derivation |
| **Secret Key** | 128-bit random key, generated locally on first setup. Format: `A3-XXXXXX-XXXXXX-XXXXXX-XXXXXX-XXXXXX-XXXXXX` (human-readable, grouped). Never sent to server. |
| **Master Key** | Derived from Account Password + Secret Key via SRP / HKDF. This is the key that encrypts/decrypts the Vault Key. |
| **Vault Key** | AES-256-GCM symmetric key that encrypts all documents. Vault Key itself is encrypted by the Master Key and stored on server. |
| **Document Encryption** | Each document encrypted with Vault Key + unique IV client-side before upload. Only encrypted blob reaches the server. |

#### 2.6.2 Secret Key Setup Flow

This is a **critical onboarding moment** — it must communicate security clearly while being simple to complete.

**Step 1: Account Creation**
```
Create your Xeni account
  Email: [____________]
  Password: [____________]
  [Continue]
```

**Step 2: Secret Key Generation**
```
┌──────────────────────────────────────────────┐
│                                              │
│  Your Secret Key                             │
│                                              │
│  This key was just generated on your device. │
│  Xeni does not have a copy.                  │
│                                              │
│  ┌────────────────────────────────────────┐  │
│  │ A3-RKDM4H-8VN6TP-JQ2WX9-FL7YCE-...  │  │
│  └────────────────────────────────────────┘  │
│                                              │
│  You'll need this key + your password to     │
│  access your vault on a new device.          │
│                                              │
│  If you lose both, your documents cannot     │
│  be recovered. Not even by us.               │
│                                              │
│  [Download Emergency Kit (PDF)]              │
│  [Copy to clipboard]                         │
│                                              │
│  ☐ I have saved my Secret Key securely       │
│                                              │
│  [Continue]                                  │
│                                              │
└──────────────────────────────────────────────┘
```

**Step 3: Emergency Kit PDF**

A downloadable PDF containing:
- User's email
- Secret Key
- Date created
- Instructions: "Store this in a safe place (password manager, printed in a safe, etc.). You will need this to set up Xeni on a new device."
- QR code encoding the Secret Key (for easy device setup)

**Step 4: Confirmation**
```
Before we continue — where did you save your Secret Key?

  ○ Password manager (1Password, Bitwarden, etc.)
  ○ Printed and stored physically
  ○ Saved the Emergency Kit PDF
  ○ Other secure location

This isn't stored — it's just to make sure you have a plan.

[I've secured my Secret Key — Enter Vault]
```

#### 2.6.3 New Device Login

```
Sign in to Xeni
  Email: [____________]
  Password: [____________]
  Secret Key: [____________] or [Scan QR from Emergency Kit]
  [Sign In]
```

Both password AND Secret Key are required. Server cannot derive Master Key without both.

#### 2.6.4 Document Categories

| Category | Examples |
|----------|---------|
| Identity | Passport, BRP, national ID |
| Visa & Immigration | Visa vignette, entry clearance, CoS, decision letters |
| Employment | Employment contract, payslips, P60, employer letter |
| Financial | Bank statements, savings evidence, tax returns |
| Accommodation | Tenancy agreement, mortgage statement, utility bills |
| Education | Degree certificates, IELTS/English test results, transcripts |
| Relationship | Marriage certificate, civil partnership, cohabitation evidence |
| Other | Any document user wants to store |

**Behaviour**:
- User uploads file → file encrypted locally → encrypted blob uploaded
- Metadata (filename, category, upload date) stored server-side for listing/search (metadata is NOT encrypted in MVP — simplifies UX; future: encrypt metadata too)
- Preview/download: blob downloaded → decrypted locally → displayed
- Supported formats: PDF, JPG, PNG, HEIC (with local conversion)
- Per-file size limit: 20MB
- Storage quota: 1GB free tier

#### 2.6.5 Trust Indicators in UI

Throughout the app, reinforce the security model:

| Location | Indicator |
|----------|-----------|
| Vault page header | 🔒 "End-to-end encrypted. Only you can access your documents." |
| Upload flow | "This file will be encrypted on your device before upload." |
| Document viewer | "Decrypted locally on your device." |
| Settings > Security | Show Secret Key status, last key verification, active sessions |

---

## 3. Information Architecture

```
Xeni App
├── Dashboard
│   ├── Status card (visa type, days remaining, colour indicator)
│   ├── Goal progress (if set)
│   ├── Absence summary (days used / limit)
│   └── Recent events
│
├── Status
│   ├── Current visa details
│   ├── Conditions & restrictions
│   └── Edit / Update status
│
├── Goal (optional)
│   ├── Target selection
│   ├── Progress tracker
│   ├── Requirement checklist
│   └── Projected eligibility date
│
├── Absences
│   ├── Log trip
│   ├── Calendar view
│   ├── Year-by-year summary
│   └── Remaining allowance
│
├── Timeline
│   ├── All events chronologically
│   ├── Add event
│   └── Event detail / impact
│
├── Vault
│   ├── Document list by category
│   ├── Upload (encrypt + upload)
│   ├── View / Download (download + decrypt)
│   ├── Security info
│   └── Secret Key management
│
└── Settings
    ├── Profile
    ├── Security (Secret Key, sessions, password change)
    ├── Notifications preferences
    └── Export data
```

---

## 4. Data Model (MVP — Minimal)

```typescript
interface User {
  id: string;
  email: string;
  // encrypted_vault_key stored server-side (encrypted by Master Key)
  // Secret Key NEVER stored server-side
}

interface ImmigrationStatus {
  id: string;
  userId: string;
  visaType: VisaType;
  startDate: string;       // ISO date
  expiryDate: string;      // ISO date
  brpNumber?: string;
  sponsorName?: string;
  cosReference?: string;
  conditions: Condition[];  // auto-populated from visa type rules
  createdAt: string;
  updatedAt: string;
}

interface Goal {
  id: string;
  userId: string;
  targetType: 'ILR' | 'citizenship' | 'other';
  targetRoute?: string;    // e.g., "ILR via Skilled Worker"
  eligibleDate?: string;   // calculated
  createdAt: string;
}

interface Absence {
  id: string;
  userId: string;
  departureDate: string;
  returnDate?: string;     // null = currently abroad
  days: number;            // calculated
  destination?: string;
  purpose?: 'holiday' | 'work' | 'family' | 'other';
}

interface Event {
  id: string;
  userId: string;
  date: string;
  type: EventType;
  detail: Record<string, any>;  // structured per event type
  notes?: string;
  impact?: string;         // system-generated description of consequences
}

interface VaultDocument {
  id: string;
  userId: string;
  filename: string;        // original filename
  category: DocumentCategory;
  mimeType: string;
  sizeBytes: number;
  encryptedBlobRef: string; // reference to encrypted storage
  iv: string;              // initialisation vector for this file's encryption
  uploadedAt: string;
  // NOTE: actual file content is encrypted client-side, server only stores blob
}

type VisaType = 
  | 'skilled_worker'
  | 'student'
  | 'graduate'
  | 'spouse'
  | 'ilr'
  | 'british_citizen'
  | 'global_talent'
  | 'innovator_founder'
  | 'other';

type EventType =
  | 'job_change'
  | 'salary_change'
  | 'sponsor_change'
  | 'address_change'
  | 'relationship_change'
  | 'child_born'
  | 'travel'
  | 'visa_decision'
  | 'other';

type DocumentCategory =
  | 'identity'
  | 'visa_immigration'
  | 'employment'
  | 'financial'
  | 'accommodation'
  | 'education'
  | 'relationship'
  | 'other';
```

6 objects total. Compare with the full business data model's 21.

---

## 5. What's Deliberately Out of Scope

| Feature | Why Not Now | When |
|---------|------------|------|
| Visa application / form filling | Needs agent infrastructure, document processing | Phase 2 |
| Eligibility assessment | Needs legal rule engine + validation | Phase 2 |
| Document data extraction (OCR/AI) | Needs agent + eval infrastructure | Phase 2 |
| Lawyer / firm connection (B2C2B) | Needs B-side integration | Phase 2-3 |
| Ask Xeni AI Q&A | Needs RAG + legal knowledge base | Phase 2 |
| Multi-applicant / dependant tracking | Adds complexity | Phase 2 |
| Automated travel detection | Needs passport scan or API integration | Phase 3 |
| Metadata encryption | Adds UX complexity | Phase 2 |

---

## 6. Success Metrics

| Metric | Target | Measurement |
|--------|--------|-------------|
| Onboarding completion (status recorded) | >70% of signups | Funnel analytics |
| Secret Key setup completion | >85% of account creators | Track step 2-4 completion |
| Weekly active users | Growth month over month | DAU/WAU |
| Documents uploaded per user | >3 within first month | Average per user |
| Absence entries per qualifying user | >2 within first 3 months | Users with ILR/citizenship goal |
| Retention (30-day) | >40% | Standard cohort retention |

---

## 7. Open Questions

1. **Metadata encryption**: MVP stores filename and category in plaintext for UX (listing, search). Should we encrypt metadata from day 1 for maximum trust, accepting the UX tradeoff (no server-side search)?

2. **Secret Key recovery**: If user loses both password AND Secret Key, data is unrecoverable (by design). Do we need a social recovery option (e.g., trusted contact) or is "unrecoverable" the right trust signal?

3. **Visa type rules**: The auto-populated conditions and reminder timings need a curated rule set per visa type. Who maintains this — hardcoded for MVP, or admin-configurable?

4. **Event consequences**: When user logs a job change, the "impact" text (e.g., "you may need to apply for Change of Employment") needs to be accurate. Source these from UKVI guidance? Legal review required?

5. **Free vs paid boundary**: Status tracking + vault free forever? Or storage limit as the monetisation lever?
