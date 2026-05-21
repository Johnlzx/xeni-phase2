# Evidence Documents System Design

> **Status**: Draft
> **Created**: 2026-01-04
> **Last Updated**: 2026-01-04

## 1. Problem Statement

### 1.1 Current Architecture

The current document workflow is designed for **questionnaire-style documents** that contain complete context (e.g., visa application forms, structured surveys). This works well because:

- Each document maps to a single `DocumentType`
- Each `DocumentType` maps to specific schema sections via `x-docTypes` annotations
- Data flows: `Document → OCR → Profile Consolidation → Form Fields`

### 1.2 The Gap

**Evidence documents** (bank statements, payslips, employment letters) don't fit this model:

| Document | Potential Purposes |
|----------|-------------------|
| Bank Statement | Income proof, Address proof, Employment proof, Savings proof |
| Payslip | Income proof, Employment proof |
| P60 Form | Income proof, Employment proof, Tax records |
| Tenancy Agreement | Address proof |
| Employment Letter | Employment proof, Income proof |

**Key Issues:**

1. **Multi-purpose nature**: A single bank statement can serve as evidence for income, address, AND employment
2. **Not form-filling data**: Evidence documents are often uploaded as supporting documents to uk.gov without populating form fields
3. **Current 1:1 mapping**: System forces `1 Document = 1 Type = 1 Purpose = 1 Schema Section`

### 1.3 Real-World Scenario

```
UK Visa Application Process:
├── Form Fields (populated from questionnaires/structured docs)
│   ├── Personal Details ← from Passport OCR
│   ├── Employment History ← from questionnaire
│   └── Address History ← from questionnaire
│
└── Supporting Evidence (uploaded independently)
    ├── Bank Statements (last 6 months) → proves income + savings
    ├── Payslips (last 3 months) → proves employment + income
    ├── Tenancy Agreement → proves address
    └── Employment Letter → proves current employment
```

---

## 2. Design Goals

### 2.1 Primary Goals

1. **Support evidence documents** that don't fit the questionnaire model
2. **Configurable processing**: Some evidence needs OCR extraction, some only needs upload
3. **Single purpose per document**: Avoid complexity of multi-purpose tracking
4. **Simple categorization**: No strict visa-type requirements mapping

### 2.2 Non-Goals

- Multi-purpose tracking per document (user uploads same doc multiple times if needed)
- Strict visa requirements enforcement (lawyers decide what evidence is sufficient)
- Complex evidence validation rules

---

## 3. Proposed Architecture

### 3.1 Conceptual Model

```
┌─────────────────────────────────────────────────────────────────┐
│                    DOCUMENT CLASSIFICATION                       │
├─────────────────────────────────────────────────────────────────┤
│                                                                  │
│  ┌─────────────────────┐    ┌─────────────────────┐             │
│  │  FORM DOCUMENTS     │    │  EVIDENCE DOCUMENTS  │             │
│  │  (Current Model)    │    │  (New Model)         │             │
│  ├─────────────────────┤    ├─────────────────────┤             │
│  │ • Questionnaires    │    │ • Bank Statements   │             │
│  │ • Passport          │    │ • Payslips          │             │
│  │ • ID Cards          │    │ • P60/P45 Forms     │             │
│  │ • BRP               │    │ • Employment Letters│             │
│  │ • Certificates      │    │ • Tax Documents     │             │
│  ├─────────────────────┤    │ • Tenancy Agreements│             │
│  │ Always OCR Extract  │    ├─────────────────────┤             │
│  │ → Profile Fields    │    │ Configurable:       │             │
│  └─────────────────────┘    │ • OCR + Extract     │             │
│                              │ • Upload Only       │             │
│                              └─────────────────────┘             │
└─────────────────────────────────────────────────────────────────┘
```

### 3.2 Evidence Document Flow

```
Evidence Document Upload
         │
         ▼
┌─────────────────────────┐
│   Classification Node    │
│   ├─ Identify as EVIDENCE│
│   └─ Apply EvidenceConfig│
└───────────┬─────────────┘
            │
            ▼
    ┌───────────────────┐
    │ requiresExtraction?│
    └───────┬───────────┘
            │
     ┌──────┴──────┐
     │             │
     ▼             ▼
  [true]        [false]
     │             │
     ▼             ▼
┌─────────┐   ┌─────────┐
│ OCR +   │   │ Storage │
│ Extract │   │  Only   │
└────┬────┘   └────┬────┘
     │             │
     ▼             ▼
┌─────────────────────────┐
│  COMPLETED (as evidence) │
└─────────────────────────┘
```

---

## 4. Data Model Design

### 4.1 New Enum: EvidencePurpose

```java
public enum EvidencePurpose {
    INCOME_PROOF("Income Proof", "Evidence of regular income"),
    SAVINGS_PROOF("Savings Proof", "Evidence of savings/funds"),
    EMPLOYMENT_PROOF("Employment Proof", "Evidence of current/past employment"),
    ADDRESS_PROOF("Address Proof", "Evidence of residential address"),
    IDENTITY_PROOF("Identity Proof", "Evidence of identity"),
    RELATIONSHIP_PROOF("Relationship Proof", "Evidence of relationship"),
    GENERAL_SUPPORTING("General Supporting", "Other supporting evidence"),
    NONE("None", "Document for record-keeping only");
}
```

### 4.2 Extended DocumentType

```java
public enum DocumentType {
    // ... existing types ...

    // NEW: Evidence Documents Group
    BANK_STATEMENT("Bank Statement", DocumentGroup.EVIDENCE),
    PAYSLIP("Payslip", DocumentGroup.EVIDENCE),
    P60_FORM("P60 Form", DocumentGroup.EVIDENCE),
    P45_FORM("P45 Form", DocumentGroup.EVIDENCE),
    EMPLOYMENT_CONTRACT("Employment Contract", DocumentGroup.EVIDENCE),
    EMPLOYMENT_LETTER("Employment Letter", DocumentGroup.EVIDENCE),
    TAX_RETURN("Tax Return", DocumentGroup.EVIDENCE),
    SELF_ASSESSMENT("Self Assessment", DocumentGroup.EVIDENCE),
    COUNCIL_TAX_BILL("Council Tax Bill", DocumentGroup.EVIDENCE),
    TENANCY_AGREEMENT("Tenancy Agreement", DocumentGroup.EVIDENCE),
    MORTGAGE_STATEMENT("Mortgage Statement", DocumentGroup.EVIDENCE),
    PENSION_STATEMENT("Pension Statement", DocumentGroup.EVIDENCE),
    BENEFIT_LETTER("Benefit Letter", DocumentGroup.EVIDENCE);

    public enum DocumentGroup {
        IDENTITY("Identity Documents"),
        VISA_SPECIFIC("Visa Specific Documents"),
        SUPPORTING("Supporting Documents"),
        EVIDENCE("Evidence Documents"),  // NEW
        OTHER("Other Documents");
    }
}
```

### 4.3 CaseDocument Extensions

```java
@Entity
public class CaseDocument extends BaseMultiTenantEntity {
    // ... existing fields ...

    /**
     * Primary evidence purpose for this document.
     * Only applicable when documentType.group == EVIDENCE.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "evidence_purpose")
    private EvidencePurpose evidencePurpose;

    /**
     * Whether this document requires OCR extraction.
     * When false, document is stored without processing.
     */
    @Column(name = "requires_extraction")
    @Builder.Default
    private Boolean requiresExtraction = Boolean.TRUE;

    /**
     * Target schema section for extracted data.
     * Uses dot notation: "finance.savings", "employment.currentEmployer"
     * Only used when requiresExtraction = true.
     */
    @Column(name = "extraction_mount_path", length = 255)
    private String extractionMountPath;
}
```

### 4.4 Evidence Type Configuration

```java
public final class EvidenceTypeConfig {

    public record EvidenceTypeMeta(
        boolean defaultRequiresExtraction,
        Set<EvidencePurpose> allowedPurposes,
        String defaultMountPath
    ) {}

    private static final Map<DocumentType, EvidenceTypeMeta> CONFIG = Map.ofEntries(
        // Bank Statement: Flexible, can prove multiple things
        Map.entry(DocumentType.BANK_STATEMENT, new EvidenceTypeMeta(
            true,  // Default: extract data
            Set.of(INCOME_PROOF, SAVINGS_PROOF, ADDRESS_PROOF),
            "finance.incomeAndSavings"
        )),

        // Payslip: Income/Employment evidence
        Map.entry(DocumentType.PAYSLIP, new EvidenceTypeMeta(
            true,
            Set.of(INCOME_PROOF, EMPLOYMENT_PROOF),
            "employment.currentEmployment"
        )),

        // P60: Annual tax summary
        Map.entry(DocumentType.P60_FORM, new EvidenceTypeMeta(
            true,
            Set.of(INCOME_PROOF, EMPLOYMENT_PROOF),
            "employment.taxRecords"
        )),

        // Tenancy Agreement: Usually just needs upload
        Map.entry(DocumentType.TENANCY_AGREEMENT, new EvidenceTypeMeta(
            false,  // No extraction needed
            Set.of(ADDRESS_PROOF),
            null
        )),

        // Council Tax Bill: Address proof
        Map.entry(DocumentType.COUNCIL_TAX_BILL, new EvidenceTypeMeta(
            true,
            Set.of(ADDRESS_PROOF),
            "accommodation.currentAddress"
        )),

        // Employment Letter: Employment proof
        Map.entry(DocumentType.EMPLOYMENT_LETTER, new EvidenceTypeMeta(
            true,
            Set.of(EMPLOYMENT_PROOF, INCOME_PROOF),
            "employment.currentEmployment"
        ))
    );

    public static boolean isEvidenceType(DocumentType type) {
        return type != null && type.getGroup() == DocumentGroup.EVIDENCE;
    }

    public static EvidenceTypeMeta getConfig(DocumentType type) {
        return CONFIG.get(type);
    }
}
```

---

## 5. Workflow Changes

### 5.1 Classification Node

When a document is classified as an EVIDENCE type:

1. Apply `EvidenceTypeConfig` defaults
2. Set `requiresExtraction` based on config
3. Set `extractionMountPath` if extraction is enabled
4. Store allowed purposes in metadata

### 5.2 TypedOCR Processing Node

Add extraction bypass logic:

```java
@Override
public boolean canHandle(DocumentContext context) {
    // Skip OCR for documents that don't require extraction
    if (Boolean.FALSE.equals(context.getRequiresExtraction())) {
        log.info("Skipping OCR for evidence document {} - extraction not required",
            context.getDocumentId());
        return false;
    }
    // ... existing checks ...
}
```

### 5.3 New Node: EvidenceStorageOnlyNode (Optional)

For evidence documents with `requiresExtraction = false`:

- Skip all processing nodes
- Transition directly: `SUBMITTED → COMPLETED`
- Mark as active

---

## 6. Schema Extensions

### 6.1 Evidence Schema Molecule

New file: `schemas/molecules/Evidence.json`

```json
{
  "$schema": "https://json-schema.org/draft/2019-09/schema",
  "$id": "https://api.cosxai.com/schemas/molecules/evidence/v1.0.0",
  "title": "Evidence Documents Schema",
  "x-llmHint": "Extract key information from evidence documents...",

  "definitions": {
    "BankStatementExtract": {
      "type": "object",
      "x-docTypes": ["BANK_STATEMENT"],
      "properties": {
        "accountHolder": { "type": "string" },
        "bankName": { "type": "string" },
        "accountNumber": { "type": "string" },
        "sortCode": { "type": "string" },
        "statementPeriod": {
          "type": "object",
          "properties": {
            "from": { "$ref": "../common/Common.json#/definitions/DateField" },
            "to": { "$ref": "../common/Common.json#/definitions/DateField" }
          }
        },
        "closingBalance": { "$ref": "../common/Common.json#/definitions/CurrencyAmount" },
        "address": { "$ref": "../common/Common.json#/definitions/UKAddress" }
      }
    },

    "PayslipExtract": {
      "type": "object",
      "x-docTypes": ["PAYSLIP"],
      "properties": {
        "employeeName": { "type": "string" },
        "employerName": { "type": "string" },
        "payPeriod": { ... },
        "grossPay": { "$ref": "CurrencyAmount" },
        "netPay": { "$ref": "CurrencyAmount" },
        "taxDeducted": { "$ref": "CurrencyAmount" },
        "niNumber": { "$ref": "UKNationalInsuranceNumber" }
      }
    },

    "P60Extract": {
      "type": "object",
      "x-docTypes": ["P60_FORM"],
      "properties": {
        "taxYear": { "type": "string" },
        "employeeName": { "type": "string" },
        "employerName": { "type": "string" },
        "totalPay": { "$ref": "CurrencyAmount" },
        "totalTaxDeducted": { "$ref": "CurrencyAmount" }
      }
    },

    "EmploymentLetterExtract": {
      "type": "object",
      "x-docTypes": ["EMPLOYMENT_LETTER", "EMPLOYMENT_CONTRACT"],
      "properties": {
        "employeeName": { "type": "string" },
        "employerName": { "type": "string" },
        "jobTitle": { "type": "string" },
        "startDate": { "$ref": "DateField" },
        "salary": { "$ref": "CurrencyAmount" },
        "salaryPeriod": { "enum": ["Weekly", "Monthly", "Annually"] },
        "employmentType": { "enum": ["Full-time", "Part-time", "Contract"] }
      }
    }
  }
}
```

---

## 7. API Design

### 7.1 Evidence Upload Endpoint

```
POST /api/legalcase/cases/{caseId}/evidence
```

Request:
```json
{
  "storageId": "file-uuid",
  "documentType": "BANK_STATEMENT",
  "evidencePurpose": "INCOME_PROOF",
  "requiresExtraction": true,
  "extractionMountPath": "finance.incomeAndSavings"
}
```

### 7.2 Get Evidence by Purpose

```
GET /api/legalcase/cases/{caseId}/evidence
```

Response:
```json
{
  "INCOME_PROOF": [
    { "id": "doc-1", "documentType": "BANK_STATEMENT", ... },
    { "id": "doc-2", "documentType": "PAYSLIP", ... }
  ],
  "ADDRESS_PROOF": [
    { "id": "doc-3", "documentType": "COUNCIL_TAX_BILL", ... }
  ]
}
```

### 7.3 Get Evidence Type Configurations

```
GET /api/legalcase/evidence/types
```

Response:
```json
[
  {
    "documentType": "BANK_STATEMENT",
    "displayName": "Bank Statement",
    "defaultRequiresExtraction": true,
    "allowedPurposes": ["INCOME_PROOF", "SAVINGS_PROOF", "ADDRESS_PROOF"],
    "defaultMountPath": "finance.incomeAndSavings"
  },
  ...
]
```

---

## 8. Database Migration

```sql
-- V7_XX__Add_Evidence_Documents_Support.sql

ALTER TABLE case_documents
    ADD COLUMN evidence_purpose VARCHAR(50),
    ADD COLUMN requires_extraction BOOLEAN DEFAULT TRUE,
    ADD COLUMN extraction_mount_path VARCHAR(255);

CREATE INDEX idx_case_documents_evidence_purpose
    ON case_documents (evidence_purpose);

CREATE INDEX idx_case_documents_requires_extraction
    ON case_documents (requires_extraction);

COMMENT ON COLUMN case_documents.evidence_purpose IS
    'Primary purpose for evidence documents (INCOME_PROOF, ADDRESS_PROOF, etc.)';
COMMENT ON COLUMN case_documents.requires_extraction IS
    'Whether OCR extraction is required for this document';
COMMENT ON COLUMN case_documents.extraction_mount_path IS
    'Target schema path for extracted data (e.g., finance.savings)';
```

---

## 9. Key Design Decisions

| Decision | Rationale |
|----------|-----------|
| Single purpose per document | Avoids M:N complexity; users upload same doc multiple times if needed for different purposes |
| Configurable extraction | Some evidence only needs upload (tenancy agreement), some needs OCR (bank statement) |
| Mount path targeting | Extracted data goes to specific schema section, not whole profile |
| No visa requirements mapping | Simple categorization; lawyers decide what evidence is sufficient |
| Backward compatible | New fields have defaults; existing documents unaffected |

---

## 10. Future Considerations

### 10.1 Potential Enhancements

1. **Evidence validity tracking**: Track statement periods, expiry dates
2. **Document linking**: Link related evidence documents (e.g., 6 months of bank statements)
3. **Evidence quality scoring**: AI-based assessment of evidence quality
4. **Auto-suggestions**: Suggest missing evidence based on visa type

### 10.2 Out of Scope

- Multi-purpose tracking per document
- Strict visa evidence requirements enforcement
- Evidence verification against external sources

---

## 11. Implementation Phases

| Phase | Scope | Dependencies |
|-------|-------|--------------|
| 1 | Data Model (Enums, Entity, Migration) | None |
| 2 | Configuration System (EvidenceTypeConfig) | Phase 1 |
| 3 | Workflow Modifications | Phase 2 |
| 4 | Schema Extensions | Phase 1 |
| 5 | API Endpoints | Phase 3, 4 |
| 6 | Testing & Documentation | All |

---

## Appendix A: Comparison with Current System

| Aspect | Current System | With Evidence Support |
|--------|----------------|----------------------|
| Document → Purpose | 1:1 (implicit via DocumentType) | 1:1 (explicit via EvidencePurpose) |
| Processing | Always OCR + Profile | Configurable (OCR or Upload-only) |
| Schema Mapping | Via x-docTypes | Via x-docTypes + extractionMountPath |
| Document Categories | REFERENCE, SUPPORTING | REFERENCE, SUPPORTING, EVIDENCE |
| Visa Requirements | Per DocumentType | Not mapped (lawyer's discretion) |
