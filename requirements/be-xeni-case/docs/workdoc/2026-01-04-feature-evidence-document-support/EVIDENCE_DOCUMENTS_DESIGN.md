# Evidence Documents 支持 - 概要设计

> **文档状态**: Draft  
> **创建日期**: 2026-01-04  
> **目标读者**: Tech Board  
> **设计范围**: 基于 V1 Document Workflow，不涉及 MCP 和 Agent Orchestrator

---

## 1. 背景与问题陈述

### 1.1 当前架构概述

系统采用 **Document Workflow Pipeline** 处理上传的文档，核心流程如下：

```mermaid
flowchart LR
    subgraph Pipeline["Document Processing Pipeline"]
        A[PreprocessingNode] --> B[ClassificationNode]
        B --> C[TypedOcrProcessingNode]
        C --> D[ValidationNode]
        D --> E[ProfileConsolidationNode]
        E --> F[PostConsolidationCleanupNode]
    end
    
    Upload([Document Upload]) --> A
    F --> Profile[(Profile JSON)]
    
    subgraph Schema["Schema System"]
        S1[visaForms/*.json]
        S2[molecules/*.json]
        S3[common/*.json]
    end
    
    B -.->|x-llmHint matching| Schema
    C -.->|Schema Resolution| Schema
```

**核心设计理念**：Form-centric（表单中心）

- **Schema 结构**：`visaForms/` 定义签证申请表单结构，`molecules/` 提供可复用的字段定义
- **处理目标**：从文档中提取数据，填充到 Profile JSON，最终用于 UK.gov 表单提交
- **分类机制**：通过 `x-llmHint` 注解匹配文档到 Schema 的特定 section

### 1.2 Form-centric 设计的优势

| 优势 | 说明 |
|------|------|
| **结构化输出** | 提取的数据直接映射到表单字段，无需二次转换 |
| **问卷文档友好** | 问卷类文档（如 COS）包含完整上下文，提取准确率高 |
| **Schema 驱动** | 通过 JSON Schema 定义期望结构，便于验证和 LLM 结构化输出 |
| **增量整合** | ProfileConsolidationNode 智能合并多文档数据 |

### 1.3 问题场景：多用途文档

以 **bank_statement**（银行对账单）为例：

#### 文档的多重用途

```mermaid
flowchart TB
    BS[Bank Statement] --> IC[收入证明<br/>Income Proof]
    BS --> EC[工作证明<br/>Employment Proof]
    BS --> AC[地址证明<br/>Address Proof]
    BS --> EV[独立证据<br/>Evidence for UK.gov]
    
    IC -.->|当前支持| FIN[Finance Schema<br/>savings.amount]
    EC -.->|不支持| EMP[Employment Schema<br/>employer name from salary]
    AC -.->|不支持| ADDR[Address Schema<br/>address from statement]
    EV -.->|不支持| UPLOAD[UK.gov 附件上传]
```

#### 当前处理结果 vs 期望结果

| 维度 | 当前处理结果 | 期望结果 |
|------|-------------|----------|
| **数据提取** | 仅提取 `savings.amount`、`additionalIncome.totalAmount` | 同时提取地址、雇主名称、账户持有人等 |
| **Schema 映射** | 单一映射到 Finance.json | 多重映射到 Finance + Address + Employment |
| **Evidence 记录** | 无 | 记录为可用于 UK.gov 上传的证据文档 |
| **用途追踪** | 无 | 标记该文档可用于哪些证明用途 |

---

## 2. 问题分析

### 2.1 根因分析

```mermaid
flowchart TD
    ROOT[多用途文档支持不足] --> C1[Schema 设计面向表单填充]
    ROOT --> C2[DocumentType 枚举不完整]
    ROOT --> C3[单一处理路径]
    
    C1 --> D1[Finance.json 只定义金额字段<br/>不关心证据元数据]
    C2 --> D2[无 BANK_STATEMENT<br/>PAYSLIP 等类型]
    C3 --> D3[所有文档走同一 Pipeline<br/>无 Evidence-only 分支]
```

**根因 1: Schema 设计面向表单填充**

当前 `molecules/Finance.json` 的 `x-llmHint`:
```
"Extract financial information from documents. Match: bank statements, 
savings account statements... Key fields: monthly/yearly income amounts, 
savings balances..."
```

Schema 只关心**金额数值**，不关心：
- 账户持有人姓名（可用于身份验证）
- 账单地址（可用于地址证明）
- 雇主名称（从工资发放方推断）
- 对账单覆盖的时间范围（证据有效性）

**根因 2: DocumentType 枚举不完整**

当前 `DocumentType` 枚举缺少常见证据文档类型：
- ❌ `BANK_STATEMENT`
- ❌ `PAYSLIP`
- ❌ `TAX_RETURN` (P60/P45)
- ❌ `EMPLOYMENT_CONTRACT`
- ❌ `TENANCY_AGREEMENT`

这些文档会被归类为 `OTHER` 或通过 `x-llmHint` 模糊匹配。

**根因 3: 单一处理路径**

所有文档都经过相同的 Pipeline：
```
Classification → OCR Extraction → Validation → Profile Consolidation
```

没有针对「纯证据文档」的处理分支，即：
- 需要保留但不需要提取表单数据的文档
- 需要提取证据元数据但不填充表单的文档

### 2.2 当前系统能力 vs 需求差距

| 能力维度 | 当前状态 | 需求 | 差距 |
|---------|---------|------|------|
| 文档分类 | 支持 14 种 DocumentType | 需要更细粒度的证据文档类型 | 中 |
| 单文档多用途 | 不支持 | 一份文档映射到多个 Schema section | 高 |
| Evidence 元数据 | 不支持 | 提取并存储证据特有属性 | 高 |
| Evidence 追踪 | 不支持 | 记录文档可用于哪些证明用途 | 中 |
| UK.gov 附件管理 | 不支持 | 管理待上传的证据文档清单 | 中 |

---

## 3. 设计目标与约束

### 3.1 功能目标

1. **支持多用途文档识别**：识别文档可用于哪些证明用途（收入/地址/工作等）
2. **支持多视图数据提取**：从同一文档提取多个 Schema section 的数据
3. **支持 Evidence 元数据**：提取并存储证据特有属性（时间范围、签发方等）
4. **支持 Evidence 追踪**：记录每份文档的证据用途，便于 UK.gov 上传管理

### 3.2 非功能目标

1. **最小侵入性**：尽量复用现有 Workflow 和 Schema 基础设施
2. **向后兼容**：不破坏现有的表单数据提取流程
3. **可扩展性**：设计应支持未来新增证据类型

### 3.3 约束条件

- 基于 V1 Document Workflow 实现
- 不依赖 MCP Server 和 Agent Orchestrator
- 不涉及前端 UI 变更（仅后端设计）

---

## 4. 方案设计

### 4.1 Option A: 扩展现有 Schema 体系（增量改进）

#### 设计思路

在现有 Form Schema 基础上，新增 `EvidenceMetadata` molecule，将证据元数据作为 Profile 的附加信息存储。

#### 数据模型变更

```java
// Profile.java 新增字段
@Type(JsonType.class)
@Column(columnDefinition = "jsonb", name = "evidence_metadata")
private Map<String, Object> evidenceMetadata = new HashMap<>();
```

#### Schema 扩展

新增 `schemas/molecules/EvidenceMetadata.json`:

```json
{
  "$schema": "https://json-schema.org/draft/2019-09/schema",
  "$id": "https://api.cosxai.com/schemas/molecules/evidence-metadata/v1.0.0",
  "title": "Evidence Metadata Schema",
  "definitions": {
    "EvidenceRecord": {
      "type": "object",
      "properties": {
        "documentId": { "type": "string" },
        "documentType": { "type": "string" },
        "evidenceCategories": {
          "type": "array",
          "items": {
            "enum": ["INCOME_PROOF", "ADDRESS_PROOF", "EMPLOYMENT_PROOF", 
                     "IDENTITY_PROOF", "RELATIONSHIP_PROOF", "TRAVEL_PROOF"]
          }
        },
        "validFrom": { "$ref": "../common/Common.json#/definitions/DateField" },
        "validTo": { "$ref": "../common/Common.json#/definitions/DateField" },
        "issuer": { "type": "string" },
        "extractedAddress": { "$ref": "../common/Common.json#/definitions/AddressBase" },
        "extractedNames": {
          "type": "array",
          "items": { "type": "string" }
        }
      }
    },
    "EvidenceMetadata": {
      "type": "object",
      "properties": {
        "evidenceRecords": {
          "type": "array",
          "items": { "$ref": "#/definitions/EvidenceRecord" }
        }
      }
    }
  }
}
```

#### 处理流程变更

```mermaid
flowchart LR
    A[Classification] --> B[TypedOCR]
    B --> C{Has Evidence<br/>Potential?}
    C -->|Yes| D[Extract Evidence<br/>Metadata]
    C -->|No| E[Validation]
    D --> E
    E --> F[Profile Consolidation]
    F --> G[Evidence Metadata<br/>Consolidation]
```

仅在 `ProfileConsolidationNode` 后增加一个轻量级的 Evidence Metadata 整合步骤。

#### 优缺点分析

| 维度 | 评价 |
|------|------|
| **优点** | 改动最小，复用现有基础设施；Evidence 与 Profile 统一管理 |
| **缺点** | Evidence 仍依附于 Form Schema 体系；难以支持「纯证据」文档；元数据结构受限 |
| **适用场景** | 快速迭代，验证 Evidence 概念可行性 |
| **实现复杂度** | 低 |

---

### 4.2 Option B: 双轨架构（Evidence Registry + Form Profile）

#### 设计思路

引入独立的 **Evidence Registry** 系统，与 Form Profile 并行运作。文档在分类后根据类型分流到不同的处理路径。

#### 架构图

```mermaid
flowchart TB
    subgraph Upload["Document Upload"]
        U[Upload Document]
    end
    
    subgraph Classification["Classification Layer"]
        C[ClassificationNode]
        C --> DEC{Document<br/>Purpose?}
    end
    
    subgraph FormPath["Form Data Path"]
        FO[TypedOcrProcessingNode]
        FV[ValidationNode]
        FP[ProfileConsolidationNode]
        FO --> FV --> FP
    end
    
    subgraph EvidencePath["Evidence Path"]
        EE[EvidenceExtractionNode]
        ER[EvidenceRegistryNode]
        EE --> ER
    end
    
    U --> C
    DEC -->|Form-linked| FormPath
    DEC -->|Evidence-only| EvidencePath
    DEC -->|Dual-purpose| FormPath
    DEC -->|Dual-purpose| EvidencePath
    
    FP --> Profile[(Profile<br/>profileData)]
    ER --> Evidence[(Evidence<br/>Registry)]
```

#### 新增实体设计

```java
@Entity
@Table(name = "evidence_documents", schema = "legalcase")
@Getter @Setter
@Builder
@NoArgsConstructor @AllArgsConstructor
public class Evidence extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "case_id", nullable = false)
    private LegalCase legalCase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id", nullable = false)
    private CaseDocument sourceDocument;

    @Enumerated(EnumType.STRING)
    @Column(name = "evidence_type")
    private EvidenceType evidenceType;  // BANK_STATEMENT, PAYSLIP, etc.

    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "evidence_categories")
    private Set<EvidenceCategory> categories;  // INCOME_PROOF, ADDRESS_PROOF, etc.

    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "metadata")
    private Map<String, Object> metadata;  // 自由结构，存储证据特有信息

    @Column(name = "valid_from")
    private LocalDate validFrom;

    @Column(name = "valid_to")
    private LocalDate validTo;

    @Column(name = "issuer")
    private String issuer;

    @Enumerated(EnumType.STRING)
    @Column(name = "quality")
    private EvidenceQuality quality;  // HIGH, MEDIUM, LOW

    @Column(name = "is_verified")
    private Boolean isVerified = false;
}

public enum EvidenceType {
    BANK_STATEMENT,
    PAYSLIP,
    TAX_RETURN_P60,
    TAX_RETURN_P45,
    EMPLOYMENT_CONTRACT,
    EMPLOYMENT_LETTER,
    TENANCY_AGREEMENT,
    UTILITY_BILL,
    COUNCIL_TAX_BILL,
    OTHER
}

public enum EvidenceCategory {
    INCOME_PROOF,
    ADDRESS_PROOF,
    EMPLOYMENT_PROOF,
    IDENTITY_PROOF,
    RELATIONSHIP_PROOF,
    TRAVEL_PROOF,
    ACCOMMODATION_PROOF,
    FINANCIAL_PROOF
}
```

#### 新增 Schema 目录

```
schemas/
├── visaForms/          # 现有：表单 Schema
├── molecules/          # 现有：可复用组件
├── common/             # 现有：公共定义
└── evidence/           # 新增：证据 Schema
    ├── BankStatement.json
    ├── Payslip.json
    ├── TaxReturn.json
    └── EmploymentLetter.json
```

`schemas/evidence/BankStatement.json` 示例:

```json
{
  "$schema": "https://json-schema.org/draft/2019-09/schema",
  "$id": "https://api.cosxai.com/schemas/evidence/bank-statement/v1.0.0",
  "title": "Bank Statement Evidence Schema",
  "type": "object",
  "properties": {
    "accountHolder": {
      "type": "string",
      "description": "Name of the account holder"
    },
    "bankName": {
      "type": "string",
      "description": "Name of the bank"
    },
    "accountNumber": {
      "type": "string",
      "description": "Account number (masked)"
    },
    "sortCode": {
      "type": "string",
      "description": "Sort code"
    },
    "statementAddress": {
      "$ref": "../common/Common.json#/definitions/AddressBase",
      "description": "Address on the statement"
    },
    "statementPeriod": {
      "type": "object",
      "properties": {
        "from": { "$ref": "../common/Common.json#/definitions/DateField" },
        "to": { "$ref": "../common/Common.json#/definitions/DateField" }
      }
    },
    "openingBalance": {
      "$ref": "../common/Common.json#/definitions/CurrencyAmount"
    },
    "closingBalance": {
      "$ref": "../common/Common.json#/definitions/CurrencyAmount"
    },
    "salaryCredits": {
      "type": "array",
      "description": "Identified salary/wage credits",
      "items": {
        "type": "object",
        "properties": {
          "date": { "$ref": "../common/Common.json#/definitions/DateField" },
          "amount": { "type": "number" },
          "payer": { "type": "string" }
        }
      }
    },
    "evidenceCapabilities": {
      "type": "array",
      "description": "What this document can prove",
      "items": {
        "enum": ["INCOME_PROOF", "ADDRESS_PROOF", "EMPLOYMENT_PROOF", "FINANCIAL_PROOF"]
      }
    }
  }
}
```

#### 优缺点分析

| 维度 | 评价 |
|------|------|
| **优点** | 关注点分离清晰；Evidence 有独立的数据模型和生命周期；支持纯证据文档；可扩展性强 |
| **缺点** | 实现复杂度高；需要新增 Workflow Node；数据分散在两个地方 |
| **适用场景** | 需要完整 Evidence 管理能力，包括 Evidence Checklist |
| **实现复杂度** | 高 |

---

### 4.3 Option C: 多视图 Schema（Multi-View Schema）

#### 设计思路

为每种文档类型定义多个「视图」（View），每个视图映射到不同的 Schema section。一次文档处理可以产生多个视图的数据，分别 consolidate 到对应的 mountPath。

#### 核心概念

```mermaid
flowchart LR
    subgraph Document["Bank Statement Document"]
        DOC[bank_statement.pdf]
    end
    
    subgraph Views["Document Views"]
        V1[Finance View]
        V2[Address View]
        V3[Employment View]
        V4[Evidence View]
    end
    
    subgraph Targets["Target Schemas"]
        T1[finance.savings]
        T2[contact.currentAddress]
        T3[employment.salaryEvidence]
        T4[evidenceRegistry.bankStatements]
    end
    
    DOC --> V1 --> T1
    DOC --> V2 --> T2
    DOC --> V3 --> T3
    DOC --> V4 --> T4
```

#### DocumentView 映射设计

新增 `schemas/documentViews/` 目录：

```json
// schemas/documentViews/BankStatement.json
{
  "$schema": "https://json-schema.org/draft/2019-09/schema",
  "$id": "https://api.cosxai.com/schemas/document-views/bank-statement/v1.0.0",
  "title": "Bank Statement Document Views",
  "documentType": "BANK_STATEMENT",
  "views": [
    {
      "viewId": "finance",
      "description": "Extract financial amounts for Finance schema",
      "mountPath": "finance.incomeAndSavings",
      "schema": { "$ref": "../molecules/Finance.json#/definitions/IncomeAndSavings" },
      "extractionHint": "Extract savings balance and income amounts"
    },
    {
      "viewId": "address",
      "description": "Extract address for contact information",
      "mountPath": "contactInformation.correspondenceAddress",
      "schema": { "$ref": "../common/Common.json#/definitions/AddressBase" },
      "extractionHint": "Extract the postal address shown on the statement header"
    },
    {
      "viewId": "employment",
      "description": "Extract employer info from salary credits",
      "mountPath": "employment.currentEmployment.employerDetails",
      "schema": {
        "type": "object",
        "properties": {
          "employerName": { "type": "string" },
          "monthlySalary": { "$ref": "../common/Common.json#/definitions/CurrencyAmount" }
        }
      },
      "extractionHint": "Identify salary/wage credits and extract payer name as employer"
    },
    {
      "viewId": "evidence",
      "description": "Extract evidence metadata",
      "mountPath": "evidenceRegistry.financialDocuments[]",
      "schema": { "$ref": "../evidence/BankStatementEvidence.json" },
      "extractionHint": "Extract full evidence metadata including date range and account holder"
    }
  ]
}
```

#### 处理流程变更

```mermaid
flowchart TB
    subgraph Classification
        C[ClassificationNode]
        C --> DT[Identify DocumentType]
    end
    
    subgraph ViewResolution["View Resolution"]
        DT --> VR[Load DocumentView<br/>Definition]
        VR --> VIEWS[Get All Views]
    end
    
    subgraph MultiViewOCR["Multi-View OCR"]
        VIEWS --> V1[View 1: Finance]
        VIEWS --> V2[View 2: Address]
        VIEWS --> V3[View 3: Employment]
        VIEWS --> V4[View 4: Evidence]
        
        V1 --> E1[Extract with<br/>Finance Schema]
        V2 --> E2[Extract with<br/>Address Schema]
        V3 --> E3[Extract with<br/>Employment Schema]
        V4 --> E4[Extract with<br/>Evidence Schema]
    end
    
    subgraph Consolidation["Multi-Path Consolidation"]
        E1 --> M1[Mount to<br/>finance.incomeAndSavings]
        E2 --> M2[Mount to<br/>contactInformation.correspondenceAddress]
        E3 --> M3[Mount to<br/>employment.currentEmployment]
        E4 --> M4[Mount to<br/>evidenceRegistry.financialDocuments]
        
        M1 --> P[Profile]
        M2 --> P
        M3 --> P
        M4 --> P
    end
```

#### TypedOcrProcessingNode 变更

```java
// 伪代码：Multi-View OCR 处理逻辑
public void processWithMultiView(DocumentContext context) {
    DocumentType docType = context.getDocumentType();
    
    // 1. 加载 DocumentView 定义
    DocumentViewDefinition viewDef = documentViewRegistry.getViewDefinition(docType);
    if (viewDef == null) {
        // 回退到现有单视图逻辑
        processSingleView(context);
        return;
    }
    
    // 2. 对每个 View 执行提取
    Map<String, Map<String, Object>> viewResults = new HashMap<>();
    for (ViewDefinition view : viewDef.getViews()) {
        Map<String, Object> extracted = extractWithSchema(
            context.getProcessedAttachments(),
            view.getSchema(),
            view.getExtractionHint()
        );
        viewResults.put(view.getViewId(), extracted);
    }
    
    // 3. 存储多视图结果供 Consolidation 使用
    context.setMultiViewExtractedData(viewResults);
    context.setViewDefinition(viewDef);
}
```

#### 优缺点分析

| 维度 | 评价 |
|------|------|
| **优点** | 最大程度复用现有基础设施；一次处理多处受益；Schema 驱动，易于配置新视图 |
| **缺点** | 需要修改 OcrSchemaResolver 和 ProfileConsolidationNode；多次 LLM 调用可能增加成本；视图定义维护成本 |
| **适用场景** | 需要从同一文档提取多维度数据，且希望复用现有 Schema 体系 |
| **实现复杂度** | 中 |

---

## 5. 方案对比矩阵

| 评估维度 | Option A<br/>扩展 Schema | Option B<br/>双轨架构 | Option C<br/>多视图 Schema |
|---------|------------------------|---------------------|--------------------------|
| **实现复杂度** | 低 | 高 | 中 |
| **代码侵入性** | 低（仅新增字段和 Schema） | 高（新增实体、Node、Repository） | 中（修改现有 Node 逻辑） |
| **功能覆盖** | 部分（Evidence 元数据） | 完整（独立 Evidence 体系） | 大部分（多视图提取） |
| **可扩展性** | 低 | 高 | 中 |
| **数据一致性** | 高（单一 Profile） | 中（数据分散） | 高（单一 Profile） |
| **LLM 调用成本** | 低（无额外调用） | 中（Evidence 提取） | 中-高（多视图提取） |
| **向后兼容性** | 高 | 高 | 高 |
| **适用场景** | 快速验证 | 完整 Evidence 管理 | 多维度数据提取 |

### 推荐考虑因素

1. **如果优先验证概念可行性** → Option A
2. **如果需要完整的 Evidence 管理和 Checklist** → Option B
3. **如果需要最大化文档数据利用率** → Option C
4. **如果资源有限但需要中等功能** → Option C（可渐进实施）

---

## 6. 开放问题（待 Tech Board 讨论）

### 6.1 Evidence 的核心用途定义

> **问题**：Evidence 的主要用途是什么？
>
> - A) 仅用于 UK.gov 上传时的附件清单管理
> - B) 需要从 Evidence 中提取数据用于表单填充
> - C) 两者兼具

这个问题的答案将直接影响方案选择：
- 如果是 A → Option A 或 B 均可
- 如果是 B → Option C 更合适
- 如果是 C → 需要 Option B + C 的混合方案

### 6.2 是否需要 Evidence Checklist 功能

> **问题**：是否需要基于 Visa Type 自动生成「还缺少哪些证据」的清单？

**注意**：这需要可靠的 UK.gov 证据要求数据源。目前没有确认的官方 API 或结构化数据可用。

如需此功能：
- 需要维护每种 Visa Type 的证据要求列表
- 需要将用户上传的文档与要求列表进行匹配
- 推荐采用 Option B 架构

### 6.3 多视图提取的成本考量

> **问题**：Option C 的多视图提取会增加 LLM 调用次数，成本是否可接受？

可能的优化策略：
- 单次 LLM 调用提取所有视图数据（需要更复杂的 Schema 合并）
- 仅对高置信度文档类型启用多视图
- 按需启用视图（用户配置）

### 6.4 实施优先级与路线图

> **问题**：如果选择渐进实施，建议的优先级是什么？

建议的渐进路线：
1. **Phase 1**：扩展 `DocumentType` 枚举，增加常见证据文档类型
2. **Phase 2**：实现 Option A，验证 Evidence Metadata 概念
3. **Phase 3**：根据需求评估是否升级到 Option B 或 C

### 6.5 与现有系统的集成

> **问题**：Evidence 数据如何与现有的 Validation 和 Conversation 系统集成？

待讨论：
- Evidence 是否需要参与 Legal Validation？
- Evidence 状态变更是否需要触发 SSE 通知？
- Conversation 中是否需要展示 Evidence 信息？

---

## 7. 附录

### A. 当前 DocumentType 枚举

```java
public enum DocumentType {
    // Identity Documents
    PASSPORT, NATIONAL_IDENTIFICATION_CARD, BIOMETRIC_RESIDENCE_PERMIT, BIRTH_CERTIFICATE,
    
    // Visa-specific documents
    CERTIFICATE_OF_SPONSORSHIP, ENGLISH_LANGUAGE_EVIDENCE, TUBERCULOSIS_TEST_CERTIFICATE,
    CRIMINAL_RECORD_CERTIFICATE, LIFE_IN_UK_TEST_CERTIFICATE, INDEFINITE_LEAVE_DOCUMENT,
    CITIZENSHIP_CEREMONY_CONFIRMATION, REFEREE_STATEMENT,
    
    // Supporting evidence
    TRAVEL_HISTORY, ACADEMIC_CERTIFICATE, UTILITY_BILL,
    
    // Fallback
    OTHER
}
```

**建议新增**：
```java
// Financial evidence
BANK_STATEMENT, PAYSLIP, TAX_RETURN_P60, TAX_RETURN_P45,

// Employment evidence  
EMPLOYMENT_CONTRACT, EMPLOYMENT_LETTER,

// Accommodation evidence
TENANCY_AGREEMENT, MORTGAGE_STATEMENT, COUNCIL_TAX_BILL
```

### B. 现有 Schema 结构示意

```
schemas/
├── visaForms/
│   ├── Naturalisation.json      # 入籍申请表单
│   ├── SkilledWorker.json       # 技术工签表单
│   ├── Visitor.json             # 访问签证表单
│   └── ...
├── molecules/
│   ├── Base.json                # 基础个人信息
│   ├── Finance.json             # 财务信息
│   ├── Employment.json          # 工作信息
│   ├── Address.json             # 地址信息
│   ├── Travel.json              # 旅行历史
│   └── ...
└── common/
    └── Common.json              # 公共类型定义
```

### C. 相关代码引用

| 组件 | 文件路径 |
|------|---------|
| Document Workflow | `service/workflow/node/*.java` |
| ClassificationNode | `service/workflow/node/ClassificationNode.java` |
| TypedOcrProcessingNode | `service/workflow/node/TypedOcrProcessingNode.java` |
| OcrSchemaResolver | `service/workflow/node/ocr/OcrSchemaResolver.java` |
| ProfileConsolidationNode | `service/workflow/node/ProfileConsolidationNode.java` |
| Profile Entity | `domain/Profile.java` |
| CaseDocument Entity | `domain/CaseDocument.java` |
| DocumentType Enum | `domain/DocumentType.java` |
| VisaProfileSchemaRegistry | `schema/VisaProfileSchemaRegistry.java` |

---

*文档结束*
