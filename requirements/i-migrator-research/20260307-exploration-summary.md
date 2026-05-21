# i-migrator.com Exploration Summary

**Date:** 2026-03-07
**Paths explored:** 8
**Coverage:** 27% of estimated total

---

## Decision Tree Structure

```
Outside UK
├── Visit (15 sub-reasons)
│   ├── Tourism
│   │   ├── China (visa-required) → Tourist Visit Visa ✅
│   │   │   └── Eligibility: 11 questions (age, nationality, criminal, refusal, partner, duration, funding, income)
│   │   ├── France (ETA-eligible) → Tourism ETA ✅
│   │   │   └── Eligibility: 6 questions (simpler, no funding/income)
│   │   ├── Nigeria (visa-required) → Tourist Visit Visa ✅ (same path as China)
│   │   ├── USA → [not tested]
│   │   └── Hong Kong SAR → [not tested]
│   ├── See family/friends → [not tested]
│   ├── Business activities → [not tested]
│   ├── Volunteer (≤30 days) → [not tested]
│   ├── Transit → [not tested]
│   ├── Paid engagement → [not tested]
│   ├── School exchange → [not tested]
│   ├── Recreational course → [not tested]
│   ├── Study/placement/exam → [not tested]
│   ├── Academic/doctor/dentist → [not tested]
│   ├── Medical → [not tested]
│   ├── See partner → [not tested]
│   ├── Professional sports → [not tested]
│   ├── Creative arts → [not tested]
│   └── Marriage/civil partnership → [not tested]
├── Work
│   ├── Employer-based
│   │   ├── UK employer → New job → Has sponsor licence → Skilled Worker Visa ✅
│   │   ├── UK employer → New job → No sponsor licence → [not tested]
│   │   ├── UK employer → Transfer → [not tested]
│   │   └── Overseas employer → [not tested]
│   └── Independent → [not tested]
├── Live with partner
│   ├── Spouse → Spouse Visa ✅
│   ├── Civil partner → [not tested]
│   ├── Fiancé(e) → [not tested]
│   └── Unmarried partner → [not tested]
├── Live with family → ❌ NOT IMPLEMENTED
├── Study → ❌ NOT IMPLEMENTED
└── Business/Invest → ❌ NOT IMPLEMENTED

Inside UK → [not tested - different flow entirely]
```

## Key Findings

### 1. Nationality determines Visa vs ETA
- **Visa-required** (China, Nigeria, etc.) → `/visas/eligibility_tourism/eligibility` (11 questions)
- **ETA-eligible** (France, EU, etc.) → `/visas/eligibility_ETA_tourism/eligibility` (6 questions, simpler)
- HK/Macao SAR passport holders get a special follow-up question (only for China/related nationals)

### 2. Three routes are fully implemented
| Route | Status | Eligibility Quiz |
|-------|--------|-----------------|
| Tourist Visit (Visa) | ✅ Full flow | /visas/eligibility_tourism/ |
| Tourist Visit (ETA) | ✅ Full flow | /visas/eligibility_ETA_tourism/ |
| Skilled Worker | ✅ Full flow | /visas/skilledw_eligibility/ |
| Spouse Visa | ✅ Full flow | /visas/spouse_visa_eligibility/ |

### 3. Three routes are NOT implemented
| Route | Response |
|-------|----------|
| Study | "Whoops! Still updating forms" → contact email |
| Family | "Whoops! Still updating forms" → contact email |
| Business/Invest | "Contact us" |

### 4. Document checklist is behind registration wall
All completed paths end with "Sign up to get your documents list!" — free account required at `/visas/register-scr/kyc-o-...`

### 5. Eligibility questions differ by visa type
- Tourist Visa: 11 questions (criminal, funding, income evidence)
- Tourist ETA: 6 questions (no funding/income — makes sense, ETA is simpler)
- Work: 6 questions in Find My Visa stage, then separate eligibility quiz
- Partner: 3 questions in Find My Visa, then separate eligibility quiz

## Technical Notes

- Session state is server-side → must replay from start URL to backtrack
- Large nationality dropdown (220 options) → `agent-browser select` works but `eval` more reliable
- Some comboboxes have no visible label in accessibility tree → use `eval` to manipulate
- Cookie banner on first load → dismiss with accept button
- Rate limiting: no issues observed with 1-2s delays between actions

## Files Generated

| File | Content |
|------|---------|
| `site-map.md` | Full site navigation structure |
| `20260307-1400-tourism-china-self-funded.md` | Complete China tourist visa path (15 questions) |
| `20260307-1420-tourism-france-eta.md` | France ETA path + comparison table |
| `20260307-1440-work-employer-skilled-worker.md` | Skilled Worker via employer route |
| `20260307-1445-partner-spouse-visa.md` | Spouse visa path |
| `progress.json` | Checkpoint state for resume |
