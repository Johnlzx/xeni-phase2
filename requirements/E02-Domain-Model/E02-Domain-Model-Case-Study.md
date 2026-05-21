# E02 Domain Model — Case Study: Zhang Wei Family Skilled Worker Application

> Illustrative example for Epic #776 (Matter, Application & Party Domain Model)
> Date: 2026-03-27

---

## Background

Zhang Wei, Chinese national, 35, software engineer. Received an offer from TechCorp Ltd in London, salary £45,000. His wife Li Ming (32) and daughter Zhang Xiaohua (7) will accompany as dependants. The case was referred to the firm by GlobalHire Agency.

---

## Step 1: Create the Matter

The Matter is the top-level engagement between the firm and the client.

```
Matter
├── reference: "MTR-2026-0142"
├── caseType: "Skilled Worker"
├── immigrationRoute: "Skilled Worker"
├── status: OPEN
```

Matter-level Party roles — who is involved in this engagement and in what capacity:

| Role | Assigned To | Purpose |
|------|------------|---------|
| PRIMARY_APPLICANT | Zhang Wei (Person) | Whose case this is |
| SPONSOR | TechCorp Ltd (Org) | Employer / sponsoring body |
| SPONSOR_CONTACT | Sarah Jones (Person) | TechCorp HR contact |
| BILLING_CONTACT | TechCorp Ltd (Org) | Who pays legal fees |
| LEGAL_REPRESENTATIVE | James Smith (Person) | Responsible lawyer |
| CASEWORKER | Amy Chen (Person) | Day-to-day case handler |
| REFERRING_AGENT | GlobalHire Agency (Org) | Who referred the client |

Notes:
- TechCorp holds two roles: SPONSOR and BILLING_CONTACT (company pays fees)
- SPONSOR_CONTACT (Sarah Jones) is conditionally available because SPONSOR is an Organisation
- REFERRING_AGENT enables the firm to track the referral source

---

## Step 2: Create Three Applications

Each person files a separate Application with the Home Office. One Matter, three filings.

```
Matter: MTR-2026-0142
│
├── Application 1: "APP-0142-01" — Zhang Wei (lead application)
│   ├── applicationType: INITIAL
│   ├── visaRoute: "Skilled Worker"
│   └── leadApplicationId: null
│
├── Application 2: "APP-0142-02" — Li Ming (dependant)
│   ├── applicationType: INITIAL
│   ├── visaRoute: "Skilled Worker — Dependant"
│   └── leadApplicationId: APP-0142-01
│
└── Application 3: "APP-0142-03" — Zhang Xiaohua (dependant)
    ├── applicationType: INITIAL
    ├── visaRoute: "Skilled Worker — Dependant"
    └── leadApplicationId: APP-0142-01
```

Applications 2 and 3 link to Application 1 via `leadApplicationId`. This relationship is informational — no automatic status propagation, but evidence can be shared across linked Applications.

---

## Step 3: Assign Application-level Party Roles

Application-level roles solve a different problem from Matter-level roles: **document disambiguation** — when a file is uploaded, the system needs to know whose it is.

### Application 1 — Zhang Wei (lead)

| Role | Assigned To | Relationship Type | Evidence Required |
|------|------------|-------------------|-------------------|
| APPLICANT | Zhang Wei (Person) | — | Passport, work history, degree certificates |
| SPONSOR | TechCorp Ltd (Org) | — | CoS, sponsor licence |
| DEPENDANT | Li Ming (Person) | SPOUSE | Passport, marriage certificate |
| DEPENDANT | Zhang Xiaohua (Person) | CHILD_UNDER_18 | Passport, birth certificate |

When caseworker Amy uploads a passport scan to Application 1, the system asks: **whose passport?** Four people are on this Application. The Party role assignment lets her select the owner, and the system tracks:
- Zhang Xiaohua's passport: ✓ received
- Zhang Xiaohua's birth certificate: ✗ still needed

### Application 2 — Li Ming (dependant filing)

| Role | Assigned To | Evidence Required |
|------|------------|-------------------|
| APPLICANT | Li Ming (Person) | Passport, TB test certificate |
| SPONSOR | TechCorp Ltd (Org) | (Same CoS, shared across Applications) |

Li Ming is DEPENDANT on Application 1 but APPLICANT on Application 2. Same person, different role per Application.

### Application 3 — Zhang Xiaohua (dependant filing)

| Role | Assigned To | Evidence Required |
|------|------------|-------------------|
| APPLICANT | Zhang Xiaohua (Person) | Passport, birth certificate |
| SPONSOR | TechCorp Ltd (Org) | (Same CoS, shared across Applications) |

---

## Complete Relationship Map

```
Identity Layer (shared canonical records)
══════════════════════════════════════════
Persons:  Zhang Wei, Li Ming, Zhang Xiaohua, Sarah Jones, Amy Chen, James Smith
Orgs:     TechCorp Ltd, GlobalHire Agency


Matter: MTR-2026-0142
══════════════════════════════════════════
  Matter Parties (engagement & administration)
  ├── PRIMARY_APPLICANT    → Zhang Wei
  ├── SPONSOR              → TechCorp Ltd
  ├── SPONSOR_CONTACT      → Sarah Jones
  ├── BILLING_CONTACT      → TechCorp Ltd
  ├── LEGAL_REPRESENTATIVE → James Smith
  ├── CASEWORKER           → Amy Chen
  └── REFERRING_AGENT      → GlobalHire Agency
  │
  ├── Application 1: Zhang Wei — Skilled Worker (lead)
  │   ├── APPLICANT              → Zhang Wei
  │   ├── SPONSOR                → TechCorp Ltd
  │   ├── DEPENDANT [SPOUSE]     → Li Ming
  │   └── DEPENDANT [CHILD_U18]  → Zhang Xiaohua
  │
  ├── Application 2: Li Ming — Dependant
  │   ├── APPLICANT              → Li Ming
  │   └── SPONSOR                → TechCorp Ltd
  │         ↑ leadApplicationId = APP-0142-01
  │
  └── Application 3: Zhang Xiaohua — Dependant
      ├── APPLICANT              → Zhang Xiaohua
      └── SPONSOR                → TechCorp Ltd
            ↑ leadApplicationId = APP-0142-01
```

---

## Role Distribution Across Levels

| Person / Org | Matter Role | App 1 Role | App 2 Role | App 3 Role |
|---|---|---|---|---|
| Zhang Wei | PRIMARY_APPLICANT | APPLICANT | — | — |
| Li Ming | — | DEPENDANT (SPOUSE) | APPLICANT | — |
| Zhang Xiaohua | — | DEPENDANT (CHILD_U18) | — | APPLICANT |
| TechCorp Ltd | SPONSOR, BILLING_CONTACT | SPONSOR | SPONSOR | SPONSOR |
| Sarah Jones | SPONSOR_CONTACT | — | — | — |
| James Smith | LEGAL_REPRESENTATIVE | — | — | — |
| Amy Chen | CASEWORKER | — | — | — |
| GlobalHire Agency | REFERRING_AGENT | — | — | — |

---

## Design Principles Illustrated

### 1. Matter vs Application role separation

Lawyer (James Smith) and caseworker (Amy Chen) only appear at Matter level — they manage the overall engagement, not individual filings. Conversely, DEPENDANT, FINANCIAL_SPONSOR, HOST, and REFEREE only appear at Application level — they relate to specific filings.

### 2. Cross-level pre-population with independence (US08)

When Application 1 was created, the system pre-filled:
- Matter.PRIMARY_APPLICANT (Zhang Wei) → Application.APPLICANT
- Matter.SPONSOR (TechCorp) → Application.SPONSOR

After creation, the two levels are independent. Changing the Application-level SPONSOR does not change the Matter-level SPONSOR.

### 3. Evidence sharing across linked Applications (US09)

TechCorp's Certificate of Sponsorship covers the entire family. It is linked to Applications 1, 2, and 3 without uploading three times. If the CoS is updated, the change is visible on all linked Applications.

### 4. Conditional roles

SPONSOR_CONTACT (Sarah Jones) only exists because SPONSOR is an Organisation. If the sponsor were an individual, SPONSOR_CONTACT would not be available.

### 5. Change of Employment scenario

Six months later, Zhang Wei changes jobs to NewTech Ltd. The firm creates a new Application under the same Matter:

```
Application 4: "APP-0142-04" — Zhang Wei Change of Employment
├── APPLICANT → Zhang Wei
└── SPONSOR   → NewTech Ltd  ← different from Matter-level TechCorp
```

The Matter-level SPONSOR may remain TechCorp (original engagement context). The Application-level SPONSOR is NewTech. Two levels, independent after creation.
