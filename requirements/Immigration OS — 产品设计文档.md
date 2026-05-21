# Immigration OS — 产品设计文档

> **Status**: Living Document — 统领 M3 及后续开发的顶层设计
> **Version**: 1.0.0
> **Created**: 2026-03-09
> **Owner**: Jon (Product & Tech Lead)
> **Companion**: [[Xeni M3 产品规划深度分析报告]] — 分析依据与方法论

---

## 目录

1. [产品愿景与战略定位](#1-产品愿景与战略定位)
2. [用户与角色](#2-用户与角色)
3. [核心概念模型](#3-核心概念模型)
4. [功能模块设计](#4-功能模块设计)
   - 4.1 [Person 管理](#41-person-管理--客户身份中枢)
   - 4.2 [Fact Engine](#42-fact-engine--知识提取与溯源)
   - 4.3 [Requirements Engine](#43-requirements-engine--声明式规则系统)
   - 4.4 [Checklist 2.0](#44-checklist-20--需求导向的进度管理)
   - 4.5 [Evidence Intelligence](#45-evidence-intelligence--文档生命周期增强)
   - 4.6 [Agent Reasoning](#46-agent-reasoning--从提取到推理)
5. [数据模型](#5-数据模型)
6. [API 设计](#6-api-设计)
7. [前端交互设计](#7-前端交互设计)
8. [迁移策略](#8-迁移策略)
9. [实施路线图](#9-实施路线图)
10. [度量体系](#10-度量体系)
11. [风险登记簿](#11-风险登记簿)
12. [附录](#12-附录)

---

## 1. 产品愿景与战略定位

### 1.1 一句话愿景

> **从「帮律师提取文档信息」到「帮律师证明客户有资格」。**

### 1.2 当前产品定位（M1-M2）

```
Document Processing Pipeline
文档上传 → AI 分类 → OCR 提取 → Profile 合并 → 浏览器插件填表
```

系统角色：**智能文档处理引擎**。价值在于「提取速度和准确率」。

### 1.3 目标产品定位（M3: Immigration OS）

```
Immigration Knowledge System
         ┌──────────────────────────────────────────────┐
         │                                              │
文档上传 → Fact 提取 + 溯源 → 知识图谱（Person/Facts）   │
         │         ↓              ↓                     │
         │    交叉验证      需求匹配（Requirements）      │
         │         ↓              ↓                     │
         │    冲突标记      Checklist 自动评估            │
         │         ↓              ↓                     │
         │    律师确认      缺失清单 → 客户通知           │
         │                        ↓                     │
         │               Profile → 浏览器插件填表        │
         └──────────────────────────────────────────────┘
```

系统角色：**移民案件操作系统**。价值在于「知识积累 × 推理能力 × 效率提升」。

### 1.4 战略护城河

| 维度 | Pipeline 模式（可被追赶） | Knowledge System 模式（难以逾越） |
|------|------------------------|--------------------------------|
| 数据 | 每个 Case 用完即弃 | Person + Facts 跨 Case 积累 |
| AI | 每次从零提取 | 历史 Facts 提供上下文，AI 表现持续提升 |
| 竞争 | OCR 准确率（技术平权） | 知识图谱深度（时间积累） |
| 粘性 | 按案付费，随时可换 | 历史数据锁定，迁移成本递增 |

### 1.5 核心设计原则

| 原则 | 描述 | 约束 |
|------|------|------|
| **旁路增强** | 不替换现有核心通道（Profile → 填表），在旁边新增能力层 | Profile JSONB 不可动 |
| **渐进交付** | 每个模块可独立上线并交付价值，不存在「全做完才有用」 | 避免 Big Bang |
| **一线跑通** | 先在 Skilled Worker 一种签证上端到端验证，再横向扩展 | 复杂性递增 |
| **律师决定** | AI 是建议者不是决定者，律师始终有最终确认权 | 信任 > 自动化 |
| **Agent 驱动** | 数据模型的设计应由 Agent 的能力需求反推 | 不做无 Agent 用途的抽象 |

---

## 2. 用户与角色

### 2.1 主要用户画像

#### Sarah — 移民律师（Primary User）

```
身份: 英国移民律所合伙人，OISC Level 3
日常: 每天处理 4-6 个活跃案件
痛点:
  - 每个案件审查 Profile 需要 2+ 小时（不信任 AI 提取结果，逐字段核对）
  - 回头客的信息重新提取一遍（明明去年已经办过签证）
  - 新签证类型上线要等开发团队 2-3 天
  - 不确定客户提交的材料是否完整，来回邮件 3-4 轮
目标:
  - 30 分钟内完成案件审查（有溯源可快速确认）
  - 系统自动告诉她「还缺什么」和「什么有风险」
  - 能一眼看到案件是否 ready to submit
```

#### 王助理 — 律所运营（Secondary User）

```
身份: 律所中方运营，负责中国客户沟通和文档收集
日常: 每天与 10+ 客户沟通材料准备
痛点:
  - 不确定客户还需要提供什么文档
  - 客户发来的材料放在系统里但不知道 cover 了哪些要求
  - 手动检查文档有效期（护照、IELTS、TB 测试是否过期）
目标:
  - 系统生成清晰的「缺失材料清单」直接发给客户
  - 材料有效期自动追踪，不再手动计算日期
```

#### Admin — 系统管理员（Tertiary User）

```
身份: 律所 IT 管理或产品运营
日常: 配置签证类型、管理规则、监控系统
痛点:
  - 新签证类型上线需要开发者写代码
  - 规则变更（如薪资门槛调整）需要改 Java enum 和重新部署
目标:
  - 管理后台配置 RequirementTemplate，无需代码
  - 规则变更时更新配置即生效
```

### 2.2 角色权限矩阵

| 功能 | Lawyer | Assistant | Admin |
|------|--------|-----------|-------|
| 查看 Case / Profile | ✅ | ✅ | ✅ |
| 确认 / 修正 Fact | ✅ | ❌ | ❌ |
| 审查 AI 评估结果 | ✅ | 只读 | ❌ |
| 上传文档 | ✅ | ✅ | ❌ |
| Person 匹配确认 | ✅ | ❌ | ❌ |
| 管理 RequirementTemplate | ❌ | ❌ | ✅ |
| 配置 FactType / DocumentType | ❌ | ❌ | ✅ |

---

## 3. 核心概念模型

### 3.1 实体关系概览

```
Person ──────── 1:N ──────── Matter (LegalCase)
  │                            │
  │                            ├── 1:1 ── Profile
  │                            │            └── profileData (JSONB) → 填表通道（不变）
  │                            │
  │                            ├── 1:N ── Application（P2，当前 1:1）
  │                            │
  │                            ├── 1:N ── Evidence (CaseDocument)
  │                            │            └── EvidenceLink → Person / Organisation
  │                            │
  │                            ├── 1:N ── FactRecord（新增旁路层）
  │                            │            ├── fieldPath
  │                            │            ├── value + confidence
  │                            │            └── source → Evidence + page + location
  │                            │
  │                            ├── 1:1 ── CaseChecklist
  │                            │            └── 1:N ChecklistItem（从 Template 生成）
  │                            │                  └── AI 评估结果 + 律师确认
  │                            │
  │                            └── 1:N ── Assessment (问卷答案)
  │
  └── canonicalFacts (聚合) ── 跨 Case 复用
```

### 3.2 Immigration OS 与当前代码的映射

| Immigration OS 概念 | 当前代码 | M3 改动 |
|--------------------|---------|---------| 
| Person | ❌ clientId/Name in LegalCase | **新建 `persons` 表 + 实体** |
| Organisation | ❌ Profile JSONB | P2，暂不建 |
| Matter | ✅ LegalCase | 增加 `person_id` FK |
| Application | ❌ (1 Case = 1 提交) | P2，暂不拆分 |
| Evidence | ✅ CaseDocument | 增强有效期追踪 |
| EvidenceLink | ❌ | P2，暂不建 |
| Fact / AssertedFact / FactProvenance | ❌ Profile JSONB | **新建 `profile_fact_records` 表** |
| FactType | ❌ Schema 隐式定义 | **新建 `fact_types` 注册表** |
| RequirementTemplate | ⚠️ 三个 switch 硬编码 | **新建 `requirement_templates` + `requirement_items` 表** |
| RequirementDefinition | ⚠️ LegalRule 部分对应 | **扩展 LegalRule 或新建** |
| ChecklistItem | ✅ ChecklistSection + SectionEvidence | **增强：Template 驱动 + AI 评估** |
| Communication | ❌ | P3，暂不建 |

---

## 4. 功能模块设计

### 4.1 Person 管理 — 客户身份中枢

#### 4.1.1 问题定义

当前系统中，同一个人的多次签证申请是完全孤立的 LegalCase。客户信息（姓名、护照号、DOB、国籍）散落在 LegalCase 的字段中，没有独立的 Person 实体。

**直接后果**：
- 回头客（约 30% 的案件）每次都要重新提取所有信息
- 律所无法查看客户的完整签证历史
- 依赖人关联的信息（如跨 Case 的 Travel History）无法自动聚合

#### 4.1.2 功能描述

**F-PER-01: Person 自动匹配**

当律师创建新 Case 并输入客户信息时，系统自动在已有 Person 库中匹配：

```
匹配规则（优先级递减）：
1. 精确匹配: passportNumber + dateOfBirth → 唯一命中
2. 模糊匹配: fullName(normalized) + dateOfBirth → 候选列表
3. Email 匹配: email → 候选列表
4. 无匹配 → 创建新 Person
```

**匹配结果展示**：

```
┌──────────────────────────────────────────────────────┐
│  🔍 客户匹配                                         │
│                                                      │
│  护照号: E12345678                                    │
│                                                      │
│  ✅ 精确匹配:                                         │
│  ┌────────────────────────────────────────────────┐  │
│  │ 张三 (Zhang San)                               │  │
│  │ DOB: 1995-03-15 | 国籍: Chinese               │  │
│  │                                                │  │
│  │ 📋 历史案件：                                   │  │
│  │ ├── Student Visa (2022-09) ✅ Granted           │  │
│  │ └── Graduate Route (2025-06) ✅ Granted         │  │
│  │                                                │  │
│  │ 📊 可复用信息: 47 个字段 (预估 72%)              │  │
│  │                                                │  │
│  │ [关联此客户]    [创建新客户]                     │  │
│  └────────────────────────────────────────────────┘  │
│                                                      │
│  ⚠️ 注意事项:                                        │
│  │  护照到期: 2026-06-30 (距今 113 天)               │
│  │  上次地址: 15 Oxford Road, Manchester              │
│  │  (2025-06 更新，需确认是否仍有效)                  │
│                                                      │
└──────────────────────────────────────────────────────┘
```

**F-PER-02: 信息预填**

关联 Person 后，系统从 `Person.canonicalFacts` 预填 Profile：

- 预填字段标记 `extraction_method = "PERSON_REUSE"`
- 有 `validTo` 且已过期的字段标记为「需重新提供」
- 地址等时效性信息标记为「需确认是否仍有效」

**F-PER-03: Person 概览页**

独立的 Person 详情页面，展示：

- 基本信息（Canonical Facts）
- 所有关联 Matter 及其状态
- 关键文档的有效期状态
- 历史签证时间线

#### 4.1.3 业务规则

| 规则 | 描述 |
|------|------|
| BR-PER-01 | 精确匹配（passport+DOB 双字段）直接关联，无需律师确认 |
| BR-PER-02 | 模糊匹配必须律师确认，展示候选列表 |
| BR-PER-03 | Person 合并操作需 Lawyer 角色权限 |
| BR-PER-04 | Person 数据按 workspace 隔离（多租户） |
| BR-PER-05 | 预填的字段律师可一键 reject，恢复为空 |

#### 4.1.4 验收标准

- [ ] 创建 Case 时输入护照号，3 秒内返回匹配结果
- [ ] 精确匹配准确率 ≥ 99%（无误匹配不同人）
- [ ] 关联 Person 后，Profile 预填 ≥ 60% 的历史字段
- [ ] 过期字段（validTo < now）自动标记，不预填为有效值

---

### 4.2 Fact Engine — 知识提取与溯源

#### 4.2.1 问题定义

当前 Profile.profileData (JSONB) 是一个「大泥球」：
- **零溯源**：不知道 `dateOfBirth` 来自护照还是银行流水
- **零置信度**：不知道 AI 对这个值有多确定
- **零时效**：不知道护照是否已过期
- **零复用**：同一人的信息不能跨 Case 使用

现有的 `dummyDataFields` 和 `manualOverrideFields` 是应急方案——本质上在做 AssertedFact 该做的事。

#### 4.2.2 架构决策：旁路追踪层

**决策**：不替换 Profile JSONB，在旁边新增 `profile_fact_records` 表。

**理由**：
1. Profile JSONB 是浏览器插件填表的数据源（核心输出通道），动它风险极高
2. 旁路层实现 100% 向后兼容——所有现有 API、插件、前端零改动
3. 渐进积累——每次文档处理额外写 FactRecord，逐步建立溯源数据

**数据流**：

```
文档处理 Workflow
     │
     ├── (现有) → profileData JSONB → 浏览器插件填表（不变）
     │
     └── (新增) → profile_fact_records → 溯源面板 UI
                                       → Person.canonicalFacts 同步
                                       → 跨 Case 复用
                                       → Checklist AI 评估
```

#### 4.2.3 功能描述

**F-FACT-01: 自动写入 FactRecord**

ProfileConsolidationNode / DirectProfileConsolidationNode 在写入 profileData 的同时，为每个提取的字段写入一条 FactRecord。

写入内容：
- `fieldPath`: Schema 中的字段路径（如 `personalDetails.dateOfBirth`）
- `factType`: 标准化类型（如 `DATE_OF_BIRTH`）
- `value`: 提取值
- `sourceDocumentId`: 来源 CaseDocument
- `sourcePage`: 来源页码
- `sourceLocation`: 在文档中的位置描述
- `extractionMethod`: `VISION_OCR` / `MRZ` / `TEXT_EXTRACTION` / `MANUAL` / `DUMMY_DATA` / `PERSON_REUSE`
- `confidence`: 0.0 - 1.0
- `assertedBy`: `system:workflow-1.0` / `system:agent-2.0` / `user:<email>`
- `validFrom` / `validTo`: 文档有效期（如适用）

**F-FACT-02: 溯源面板**

律师在 Profile 页面点击任意字段旁的 🔍 图标，弹出溯源面板：

```
┌────────────────────────────────────────────────────┐
│ 📋 annualSalary = £45,000                          │
│                                                    │
│ 📄 来源 1: offer_letter.pdf                        │
│    位置: page 2, paragraph 3                       │
│    方法: TEXT_EXTRACTION                            │
│    置信度: 0.95                                    │
│    时间: 2026-03-08 14:30                          │
│    [查看原文 ↗]                                    │
│                                                    │
│ 📄 来源 2: payslip_jan_2026.pdf                    │
│    计算: £3,750 × 12 = £45,000                     │
│    方法: VISION_OCR + CALCULATION                   │
│    置信度: 0.88                                    │
│    时间: 2026-03-08 14:32                          │
│    [查看原文 ↗]                                    │
│                                                    │
│ ✅ 交叉验证: 2 个独立来源一致                       │
│    综合置信度: 0.97                                │
│                                                    │
│ [确认 ✓]   [修正 ✎]   [标记问题 ⚠️]               │
└────────────────────────────────────────────────────┘
```

**F-FACT-03: Fact 冲突检测**

当多个 FactRecord 对同一 `fieldPath` 给出不同 `value` 时，自动触发冲突检测：

```
⚠️ 冲突检测: dateOfBirth
├── offer_letter.pdf: 1995-03-15 (confidence 0.92)
├── passport.pdf (MRZ): 1995-03-15 (confidence 0.98) ✓
└── bank_statement.pdf: 1995-15-03 (confidence 0.65) ← 疑似日月颠倒

建议: 采用护照 MRZ 值（最高置信度 + 标准格式）
[采纳建议]   [手动选择]   [忽略]
```

**F-FACT-04: 有效期追踪与预警**

对于有 `validFrom` / `validTo` 的 FactRecord，系统自动追踪有效期：

```
有效期预警规则：
├── 红色 🔴: 已过期 或 提交日前剩余 < 所需有效期
│   例: 护照有效期 < 提交日后 6 个月
├── 黄色 🟡: 30 天内将过期
├── 绿色 🟢: 有效期充足
```

对应文档类型的有效期规则：

| 文档 | 有效期要求 | 来源 |
|------|-----------|------|
| Passport | 提交日后 ≥ 6 个月 | Immigration Rules |
| IELTS/SELT | 考试日起 2 年内 | UKVI SELT policy |
| TB Test | 签发日起 6 个月内 | Appendix T |
| BRP | 未过期 | — |
| Bank Statement | 签发日起 31 天内 | Appendix Finance |

**F-FACT-05: 统一现有追踪机制**

将 `Profile.dummyDataFields` 和 `Profile.manualOverrideFields` 的语义迁移到 FactRecord：

| 现有机制 | FactRecord 对应 |
|---------|----------------|
| `dummyDataFields` 中的字段 | `extraction_method = "DUMMY_DATA"` |
| `manualOverrideFields` 中的字段 | `asserted_by = "user:<email>"` |
| 正常 AI 提取 | `asserted_by = "system:workflow-1.0"` |
| Agent 2.0 提取 | `asserted_by = "system:agent-2.0"` |

> ⚠️ 迁移策略：保留现有两个 Set 字段作为向后兼容，FactRecord 作为权威数据源。详见 [§8 迁移策略](#8-迁移策略)。

#### 4.2.4 验收标准

- [ ] 新提取的字段 100% 有对应 FactRecord
- [ ] 溯源面板可在 500ms 内加载任意字段的来源列表
- [ ] 多来源一致时，综合置信度自动计算
- [ ] 矛盾来源自动高亮并生成冲突报告
- [ ] 有效期过期/即将过期的文档自动预警通知

---

### 4.3 Requirements Engine — 声明式规则系统

#### 4.3.1 问题定义

「这种签证需要什么」的知识当前散落在代码中三个地方：

| 现有位置 | 回答的问题 | 形式 |
|---------|-----------|------|
| `DocumentType.getRequiredDocumentsForVisa()` | 需要什么文档？ | Java switch，60+ enum 值 |
| `DocumentCategory.getTemplateCategoriesForVisa()` | 涉及哪些文档类别？ | Java switch |
| `AssessmentQuestion` (DB + JSON) | 需要问客户什么？ | JSON 配置 + 数据库 |

三者互不知晓，增加新签证类型需要改三个地方 + 部署。

#### 4.3.2 设计方案

统一为两层结构：

```
RequirementTemplate（签证路线级别）
  "SKILLED_WORKER_INITIAL"
  "SKILLED_WORKER_EXTENSION"
  "PARTNER_OUTSIDE_UK_INITIAL"
  ...

RequirementItem（原子需求级别）
  "IDENTITY_PROOF"
  "ENGLISH_LANGUAGE_ABILITY"
  "FINANCIAL_MAINTENANCE"
  "SPONSORSHIP_VALIDITY"
  ...
```

#### 4.3.3 功能描述

**F-REQ-01: RequirementTemplate 管理**

Admin 在管理后台创建/编辑 RequirementTemplate：

```yaml
# 示例: Skilled Worker 初次申请
template:
  key: "SKILLED_WORKER_INITIAL"
  visaType: SKILLED_WORKER
  applicationType: INITIAL
  displayName: "Skilled Worker — 首次申请（境外）"
  items:
    - requirementKey: "IDENTITY_PROOF"
      required: true
      displayOrder: 1

    - requirementKey: "ENGLISH_LANGUAGE"
      required: true
      conditionalOn: null  # 所有人都需要
      displayOrder: 2

    - requirementKey: "SPONSORSHIP_COS"
      required: true
      displayOrder: 3

    - requirementKey: "SALARY_THRESHOLD"
      required: true
      displayOrder: 4

    - requirementKey: "FINANCIAL_MAINTENANCE"
      required: true
      conditionalOn: "assessment.SW-05 != 'Sponsor has certified maintenance on the CoS'"
      displayOrder: 5

    - requirementKey: "TB_TEST"
      required: true
      conditionalOn: "person.nationality IN TB_REQUIRED_COUNTRIES"
      displayOrder: 6

    - requirementKey: "CRIMINAL_RECORD"
      required: false  # 部分国籍需要
      conditionalOn: "person.nationality IN CRC_REQUIRED_COUNTRIES"
      displayOrder: 7
```

**F-REQ-02: RequirementItem 定义**

每个原子需求定义包含：

```yaml
# 示例: 英语能力需求
requirement:
  key: "ENGLISH_LANGUAGE"
  displayName: "English Language Requirement"
  displayNameZh: "英语语言能力"
  description: "Applicant must demonstrate English language ability at CEFR B1 level"

  # 满足条件（OR 关系，任一满足即可）
  satisfactionRules:
    - ruleKey: "SELT_PASS"
      description: "Approved SELT test at B1+ level, within validity"
      requiredFacts:
        - factType: "ENGLISH_TEST_TYPE"
          condition: "IN approved_selt_list"
        - factType: "ENGLISH_TEST_SCORE"
          condition: ">= B1"
        - factType: "ENGLISH_TEST_DATE"
          condition: "within 2 years"

    - ruleKey: "UK_DEGREE"
      description: "Degree from UK university (taught in English)"
      requiredFacts:
        - factType: "DEGREE_INSTITUTION"
          condition: "is_uk_institution"
        - factType: "DEGREE_LEVEL"
          condition: "IN [Bachelor, Master, PhD]"

    - ruleKey: "ENGLISH_SPEAKING_COUNTRY"
      description: "National of majority English-speaking country"
      requiredFacts:
        - factType: "NATIONALITY"
          condition: "IN english_speaking_countries"

    - ruleKey: "PREVIOUS_VISA_MET"
      description: "Previously met requirement in successful UK visa"
      requiredFacts:
        - factType: "PREVIOUS_VISA_ENGLISH_MET"
          condition: "== true"

  # 接受的文档类型
  acceptedDocumentTypes:
    - ENGLISH_LANGUAGE_CERTIFICATE
    - DEGREE_CERTIFICATE
    - GCSE_A_LEVEL_CERTIFICATE

  # 关联的评估问题
  assessmentQuestionIds:
    - "SW-07"

  # AI 评估提示
  aiEvaluationHint: |
    Evaluate whether the applicant's English language evidence satisfies 
    the CEFR B1 requirement under Part 6A of the Immigration Rules.
    Consider: SELT tests (check provider and validity), UK degrees, 
    nationality exemptions, and previous visa exemptions.
```

**F-REQ-03: Assessment Questions 关联**

现有的 `AssessmentQuestion` 实体关联到 `RequirementItem`：

```
RequirementItem: "SPONSORSHIP_COS"
├── assessmentQuestionIds: ["SW-02"]  # CoS 状态
└── RequirementItem: "SALARY_THRESHOLD"
    └── assessmentQuestionIds: ["SW-03"]  # 薪资达标情况

RequirementItem: "FINANCIAL_MAINTENANCE"  
├── assessmentQuestionIds: ["SW-05"]  # 谁提供生活费
└── conditionalOn: SW-05 answer != sponsor_certified
```

这让 Assessment Questions 不再是独立的问卷，而是 Requirement 评估的输入。

**F-REQ-04: 条件依赖引擎**

部分 RequirementItem 有条件依赖：

```
条件依赖类型：
1. 基于 Assessment 答案: "SW-05 != sponsor_certified" → ��要 FINANCIAL_MAINTENANCE
2. 基于 Person 属性: "nationality IN TB_REQUIRED_COUNTRIES" → 需要 TB_TEST
3. 基于 Fact 值: "age < 26" → 可用 new_entrant_salary_rate
```

条件引擎在 Checklist 生成时评估，决定哪些 RequirementItem 实际生效。

#### 4.3.4 验收标准

- [ ] 新签证类型（如 Global Talent）可通过管理后台配置 RequirementTemplate，无需写代码
- [ ] RequirementItem 的条件依赖正确评估（Assessment 答案变更时 Checklist 动态更新）
- [ ] 现有 `getRequiredDocumentsForVisa()` 的逻辑 100% 可通过 RequirementTemplate 表达

---

### 4.4 Checklist 2.0 — 需求导向的进度管理

#### 4.4.1 当前 vs 目标

| 维度 | Checklist 1.0 (当前) | Checklist 2.0 |
|------|---------------------|---------------|
| 组织方式 | Schema section（表单分组） | RequirementItem（业务需求） |
| 驱动逻辑 | `x-section` 注解硬编码 | RequirementTemplate 动态生成 |
| 完成度 | 字段计数（50/80 = 62%） | 需求满足度（6/8 requirements met） |
| 评估者 | 代码（字段非空检查） | AI Agent（语义理解 + 规则推理） |
| 展示 | "Personal Details: 85%" | "English Language: ✅ Satisfied (曼大硕士)" |

#### 4.4.2 功能描述

**F-CKL-01: Template 驱动的 Checklist 生成**

Case 创建 + Assessment 完成后，系统自动生成 Checklist：

```
1. 根据 visaType + applicationType 匹配 RequirementTemplate
2. 评估每个 RequirementItem 的条件依赖
3. 生效的 RequirementItem → 创建 ChecklistItem
4. 匹配已有 Evidence (CaseDocument) → 关联到 ChecklistItem
5. 如果 Person 有历史 Facts → 预评估已满足的项
```

**F-CKL-02: ChecklistItem 状态机**

```
                    ┌──────────────┐
                    │   PENDING    │ ← 初始状态
                    └──────┬───────┘
                           │ 文档上传 / Facts 可用
                           ▼
                ┌────────────────────┐
                │ EVIDENCE_AVAILABLE │
                └──────────┬─────────┘
                           │ Agent 评估触发
              ┌────────────┴────────────┐
              ▼                         ▼
    ┌──────────────────┐     ┌───────────────────┐
    │  AI_SATISFIED    │     │    AI_FLAGGED      │
    │  (Agent 评估通过) │     │ (Agent 发现问题)   │
    └────────┬─────────┘     └─────────┬──────────┘
             │ 律师确认                 │ 律师处理
             ▼                         ▼
    ┌──────────────────┐     ┌───────────────────┐
    │ HUMAN_CONFIRMED  │     │  HUMAN_RESOLVED   │
    └────────┬─────────┘     └─────────┬──────────┘
             │                         │
             └────────────┬────────────┘
                          ▼
                 ┌────────────────┐
                 │   COMPLETED    │
                 └────────────────┘
```

**F-CKL-03: 缺失材料清单生成**

基于 Checklist 中 `PENDING` 状态的 Items，自动生成客户面向的清单：

```
📋 Skilled Worker 签证 — 材料清单

✅ 已完成:
   • 护照（已上传，已验证）
   • 英语能力（曼大硕士学位，符合豁免条件）
   • 雇佣合同（已上传）

🔄 处理中:
   • COS 信息（CoS 号码已提供，等待系统交叉验证）

❌ 待提供:
   • TB 测试证明 — 中国国籍申请人必须提供
     有效期要求：签发日起 6 个月内
   • 犯罪记录证明 — 请提供中国无犯罪证明公证件
   • 银行流水 — 需最近 28 天余额 ≥ £1,270
     (因雇主未在 CoS 上认证生活费)
```

**F-CKL-04: Checklist 概览 UI**

```
┌──────────────────────────────────────────────────────────┐
│ Skilled Worker — 张三                                     │
│ 申请就绪度: 62% (5/8 需求已满足)                          │
├──────────────────────────────────────────────────────────┤
│                                                          │
│ ✅ 身份证明          护照已验证 (confidence 0.98)          │
│                      [查看详情]                           │
│                                                          │
│ ✅ 英语能力          曼大 MSc → Part 6A 豁免              │
│                      AI 评估: 0.95 | 律师已确认           │
│                      [查看推理链]                         │
│                                                          │
│ ✅ COS              CoS# ABC123456 | Sponsor: Acme Ltd   │
│                      [查看详情]                           │
│                                                          │
│ ✅ 薪资达标          £45,000 ≥ £38,700 ✓                  │
│                      Going rate for SOC 2135: £36,900 ✓  │
│                      [查看详情]                           │
│                                                          │
│ ✅ 生活费担保        雇主已在 CoS 上认证 (Cert A)          │
│                      [查看详情]                           │
│                                                          │
│ 🔴 TB 测试          中国国籍 → 必须提供                   │
│                      尚未上传                             │
│                      [上传文档]  [发提醒给客户]            │
│                                                          │
│ 🔴 犯罪记录证明      中国 → 需提供公证件                   │
│                      尚未上传                             │
│                      [上传文档]  [发提醒给客户]            │
│                                                          │
│ ⚠️ 移民历史          Assessment 显示无问题                 │
│                      AI 评估: 需确认无 overstay 记录       │
│                      [确认 ✓]  [标记问题 ⚠️]              │
│                                                          │
└──────────────────────────────────────────────────────────┘
```

#### 4.4.3 与现有 ChecklistSection 的关系

**迁移策略**：Checklist 2.0 的 ChecklistItem 与现有 ChecklistSection 共存。

- ChecklistSection 继续按 Schema x-section 生成（表单分组视图）
- ChecklistItem 从 RequirementTemplate 生成（需求视图）
- 两者共享 SectionEvidence 关联

律师可以在两个视图间切换：
- **需求视图**：「还缺什么才能提交？」→ ChecklistItem
- **表单视图**：「哪些表单字段还没填？」→ ChecklistSection

#### 4.4.4 验收标准

- [ ] Case 创建 + Assessment 完成后，Checklist 在 2 秒内自动生成
- [ ] Assessment 答案变更时，条件依赖的 ChecklistItem 动态添加/移除
- [ ] 缺失材料清单可导出为 PDF 或通过邮件发送
- [ ] 需求视图和表单视图可一键切换

---

### 4.5 Evidence Intelligence — 文档生命周期增强

#### 4.5.1 功能描述

在现有 CaseDocument 基础上增强：

**F-EVI-01: 有效期自动追踪**

文档处理完成后，从 FactRecord 中提取有效期信息，写入 CaseDocument 级别的元数据：

```java
// CaseDocument 扩展字段
private LocalDate documentValidFrom;   // 文档/证件签发日
private LocalDate documentValidTo;     // 文档/证件到期日
private String validityRule;           // 适用的有效期规则 key
```

系统后台定时任务每日检查即将过期的文档，生成预警。

**F-EVI-02: 跨 Case 文档复用（P2）**

新 Case 关联已有 Person 后，展示该 Person 历史 Case 中的文档列表，律师可选择复用（创建引用关系，不复制文件）。

复用规则：
- 护照：如未换新 → 可复用
- 学位证：永久有效 → 可复用
- 银行流水：时效性强 → 不可复用，需重新上传
- 在职证明：可能变更 → 标记「需确认是否仍有效」

**F-EVI-03: 版本管理**

同类型文档的更新版本关系：

```
passport_2020.pdf (E12345678, valid to 2025-06)
  └── superseded_by → passport_2025.pdf (E98765432, valid to 2035-06)
```

#### 4.5.2 验收标准

- [ ] 有日期属性的文档 100% 自动追踪有效期
- [ ] 过期/即将过期文档在 Case ��页和 Checklist 中高亮展示
- [ ] 预警通知通过系统消息推送给 assigned 律师

---

### 4.6 Agent Reasoning — 从提取到推理

#### 4.6.1 Agent 角色演进

```
M2 Agent: Document Processor
  输入: 文档
  输出: Profile JSON 片段
  工具: get_schema, correct_mrz, run_validation

M3 Agent: Case Reasoning Engine
  输入: 文档 + 已有 Facts + Requirements + Person 历史
  输出: FactRecords + Checklist 评估 + 缺失项分析 + 风险提示
  工具:
    保留: get_schema, correct_mrz, run_validation
    新增: assert_fact, get_person_facts, get_requirements,
          evaluate_requirement, get_case_history
```

#### 4.6.2 新 MCP 工具定义

**Tool: `assert_fact`**

```json
{
  "name": "assert_fact",
  "description": "Write an extracted fact with provenance to the Fact Engine",
  "parameters": {
    "fieldPath": "personalDetails.dateOfBirth",
    "factType": "DATE_OF_BIRTH",
    "value": "1995-03-15",
    "confidence": 0.98,
    "sourceDocumentId": "doc-uuid-123",
    "sourcePage": 1,
    "sourceLocation": "MRZ line 2, positions 14-19",
    "extractionMethod": "MRZ",
    "validFrom": null,
    "validTo": null
  }
}
```

**Tool: `get_person_facts`**

```json
{
  "name": "get_person_facts",
  "description": "Retrieve historical facts for a person across all their matters",
  "parameters": {
    "personId": "person-uuid-456",
    "factTypes": ["DATE_OF_BIRTH", "NATIONALITY", "FULL_NAME"],
    "includeSuperseded": false
  },
  "returns": [
    {
      "factType": "DATE_OF_BIRTH",
      "value": "1995-03-15",
      "confidence": 0.98,
      "source": "passport.pdf from Matter#student-visa-2022",
      "validFrom": null,
      "validTo": null
    }
  ]
}
```

**Tool: `get_requirements`**

```json
{
  "name": "get_requirements",
  "description": "Get applicable requirements for the current case",
  "parameters": {
    "caseId": "case-uuid-789"
  },
  "returns": {
    "templateKey": "SKILLED_WORKER_INITIAL",
    "items": [
      {
        "key": "ENGLISH_LANGUAGE",
        "status": "PENDING",
        "satisfactionRules": ["SELT_PASS", "UK_DEGREE", "NATIONALITY_EXEMPT"],
        "availableFacts": ["DEGREE_INSTITUTION=University of Manchester", "DEGREE_LEVEL=MSc"],
        "aiEvaluationHint": "..."
      }
    ]
  }
}
```

**Tool: `evaluate_requirement`**

```json
{
  "name": "evaluate_requirement",
  "description": "AI evaluates whether a requirement is satisfied based on available facts",
  "parameters": {
    "requirementKey": "ENGLISH_LANGUAGE",
    "availableFacts": [
      {"factType": "DEGREE_INSTITUTION", "value": "University of Manchester"},
      {"factType": "DEGREE_LEVEL", "value": "MSc"},
      {"factType": "DEGREE_LANGUAGE", "value": "English"}
    ]
  },
  "returns": {
    "status": "SATISFIED",
    "satisfiedByRule": "UK_DEGREE",
    "confidence": 0.95,
    "reasoning": "University of Manchester is a UK institution. MSc is a postgraduate degree. UK degrees taught in English satisfy the English language requirement under Part 6A of the Immigration Rules, paragraph 6.3.",
    "evidenceRefs": ["degree_certificate.pdf, page 1"]
  }
}
```

#### 4.6.3 Agent System Prompt 升级

在现有 Phase 1-4 (Classify → Extract → Validate → Consolidate) 后增加:

```markdown
## Phase 5: ASSESS (New in M3)

After extraction and consolidation, evaluate application readiness:

1. Use `assert_fact` to write each extracted value with full provenance
2. Use `get_person_facts` to check for historical facts that may satisfy requirements
3. Use `get_requirements` to retrieve the requirement checklist
4. For each unfulfilled requirement:
   a. Check if available facts (new + historical) can satisfy any rule
   b. Use `evaluate_requirement` for complex reasoning (e.g., English exemptions)
   c. If facts are insufficient, note what's missing
5. Generate assessment summary:
   - Requirements satisfied (with reasoning chain)
   - Requirements not met (with specific missing items)
   - Risk flags (expiring documents, conflicting facts)
   - Overall readiness score
```

#### 4.6.4 验收标准

- [ ] Agent 在处理文档时为每个提取值调用 `assert_fact`
- [ ] Agent 使用 `evaluate_requirement` 的评估结果与律师判断一致率 ≥ 85%
- [ ] Agent 的推理链清晰、可审计（律师可理解 why）
- [ ] Agent ���做最终决定——所有评估标记为 `AI_SATISFIED` / `AI_FLAGGED`，等待律师确认

---

## 5. 数据模型

### 5.1 新增表

#### `persons`

```sql
CREATE TABLE persons (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id        VARCHAR(64) NOT NULL,  -- 多租户

    -- 正式法律名称（从 Passport MRZ 提取）
    canonical_full_name VARCHAR(255),
    given_names         VARCHAR(255),
    family_name         VARCHAR(128),

    -- 识别索引
    primary_email       VARCHAR(255),
    passport_number     VARCHAR(32),    -- INDEX
    date_of_birth       DATE,           -- INDEX
    nationality         VARCHAR(8),     -- ISO 3166-1 Alpha-3

    -- Canonical Facts 聚合（从最新最高置信度 FactRecord 同步）
    canonical_facts     JSONB DEFAULT '{}'::jsonb,

    -- 审计
    created_at          TIMESTAMP DEFAULT now(),
    updated_at          TIMESTAMP DEFAULT now(),
    created_by          VARCHAR(128),

    CONSTRAINT uq_person_passport_dob UNIQUE (workspace_id, passport_number, date_of_birth)
);

CREATE INDEX idx_persons_email ON persons(workspace_id, primary_email);
CREATE INDEX idx_persons_name_dob ON persons(workspace_id, family_name, date_of_birth);
```

#### `profile_fact_records`

```sql
CREATE TABLE profile_fact_records (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id        VARCHAR(64) NOT NULL,
    case_id             UUID NOT NULL REFERENCES legal_cases(id),
    person_id           UUID REFERENCES persons(id),

    -- 什么信息
    field_path          VARCHAR(255) NOT NULL,  -- "personalDetails.dateOfBirth"
    fact_type           VARCHAR(64) NOT NULL,   -- "DATE_OF_BIRTH"
    value               TEXT,
    value_type          VARCHAR(16) NOT NULL DEFAULT 'STRING', -- STRING/DATE/NUMBER/BOOLEAN

    -- 从哪来（Provenance）
    source_document_id  UUID REFERENCES case_documents(id),
    source_page         INTEGER,
    source_location     VARCHAR(255),
    extraction_method   VARCHAR(32) NOT NULL,   -- VISION_OCR/MRZ/TEXT/MANUAL/DUMMY/PERSON_REUSE

    -- 多大把握
    confidence          DECIMAL(4,3) DEFAULT 0.000,
    asserted_by         VARCHAR(128) NOT NULL,
    asserted_at         TIMESTAMP NOT NULL DEFAULT now(),

    -- 时间维度
    valid_from          DATE,
    valid_to            DATE,

    -- 版本管理
    is_superseded       BOOLEAN DEFAULT FALSE,
    superseded_by       UUID REFERENCES profile_fact_records(id),

    -- 审计
    created_at          TIMESTAMP DEFAULT now()
);

CREATE INDEX idx_fact_records_case ON profile_fact_records(case_id, field_path);
CREATE INDEX idx_fact_records_person ON profile_fact_records(person_id, fact_type);
CREATE INDEX idx_fact_records_expiry ON profile_fact_records(valid_to) WHERE valid_to IS NOT NULL;
```

#### `requirement_templates`

```sql
CREATE TABLE requirement_templates (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id    VARCHAR(64),  -- NULL = 系统级模板
    template_key    VARCHAR(64) NOT NULL UNIQUE,
    visa_type       VARCHAR(32) NOT NULL,
    application_type VARCHAR(32),  -- INITIAL/EXTENSION/SWITCH
    display_name    VARCHAR(255) NOT NULL,
    display_name_zh VARCHAR(255),
    description     TEXT,
    is_active       BOOLEAN DEFAULT TRUE,
    created_at      TIMESTAMP DEFAULT now(),
    updated_at      TIMESTAMP DEFAULT now()
);
```

#### `requirement_items`

```sql
CREATE TABLE requirement_items (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    template_id         UUID NOT NULL REFERENCES requirement_templates(id),
    requirement_key     VARCHAR(64) NOT NULL,
    display_name        VARCHAR(255) NOT NULL,
    display_name_zh     VARCHAR(255),
    description         TEXT,
    is_required         BOOLEAN DEFAULT TRUE,
    display_order       INTEGER NOT NULL,

    -- 条件依赖
    conditional_on      VARCHAR(255),  -- 表达式: "assessment.SW-05 != 'xxx'"

    -- 满足规则（JSONB: 数组，OR 关系）
    satisfaction_rules  JSONB DEFAULT '[]'::jsonb,

    -- 接受的文档类型
    accepted_doc_types  JSONB DEFAULT '[]'::jsonb,  -- ["PASSPORT", "NATIONAL_IDENTIFICATION_CARD"]

    -- 需要的 Fact 类型
    required_fact_types JSONB DEFAULT '[]'::jsonb,  -- ["DATE_OF_BIRTH", "NATIONALITY"]

    -- 关联的 Assessment 问题
    assessment_question_ids JSONB DEFAULT '[]'::jsonb,

    -- AI 评估提示
    ai_evaluation_hint  TEXT,

    created_at          TIMESTAMP DEFAULT now(),
    updated_at          TIMESTAMP DEFAULT now(),

    CONSTRAINT uq_requirement_item UNIQUE (template_id, requirement_key)
);
```

#### `checklist_items`（增强现有 `checklist_section`）

```sql
-- 新增列到 checklist_section 或新建关联表
ALTER TABLE checklist_section ADD COLUMN IF NOT EXISTS requirement_key VARCHAR(64);
ALTER TABLE checklist_section ADD COLUMN IF NOT EXISTS ai_status VARCHAR(32);  -- AI_SATISFIED/AI_FLAGGED
ALTER TABLE checklist_section ADD COLUMN IF NOT EXISTS ai_confidence DECIMAL(4,3);
ALTER TABLE checklist_section ADD COLUMN IF NOT EXISTS ai_reasoning TEXT;
ALTER TABLE checklist_section ADD COLUMN IF NOT EXISTS ai_evaluated_at TIMESTAMP;
ALTER TABLE checklist_section ADD COLUMN IF NOT EXISTS human_confirmed_by VARCHAR(128);
ALTER TABLE checklist_section ADD COLUMN IF NOT EXISTS human_confirmed_at TIMESTAMP;
```

### 5.2 现有表变更

#### `legal_cases` — 增加 Person 关联

```sql
ALTER TABLE legal_cases ADD COLUMN IF NOT EXISTS person_id UUID REFERENCES persons(id);
CREATE INDEX idx_cases_person ON legal_cases(person_id);
```

#### `case_documents` — 增加有效期追踪

```sql
ALTER TABLE case_documents ADD COLUMN IF NOT EXISTS document_valid_from DATE;
ALTER TABLE case_documents ADD COLUMN IF NOT EXISTS document_valid_to DATE;
ALTER TABLE case_documents ADD COLUMN IF NOT EXISTS validity_rule VARCHAR(64);
```

---

## 6. API 设计

### 6.1 Person API

| Method | Path | 描述 |
|--------|------|------|
| `POST` | `/api/v1/persons/match` | 匹配已有 Person（输入 passport/DOB/email） |
| `POST` | `/api/v1/persons` | 创建新 Person |
| `GET` | `/api/v1/persons/{id}` | 获取 Person 详情 + 历史 Matters |
| `PUT` | `/api/v1/persons/{id}` | 更新 Person 基本信息 |
| `POST` | `/api/v1/persons/{id}/link-case/{caseId}` | 关联 Person 到 Case |
| `GET` | `/api/v1/persons/{id}/facts` | 获取 Person 的 Canonical Facts |
| `GET` | `/api/v1/persons/{id}/timeline` | 获取签证历史时间线 |

### 6.2 Fact API

| Method | Path | 描述 |
|--------|------|------|
| `GET` | `/api/v1/cases/{caseId}/facts` | 获取 Case 的所有 FactRecords |
| `GET` | `/api/v1/cases/{caseId}/facts/{fieldPath}` | 获取特定字段的溯源信息 |
| `POST` | `/api/v1/cases/{caseId}/facts` | 写入 FactRecord（Agent/Workflow 使用） |
| `PUT` | `/api/v1/cases/{caseId}/facts/{id}/confirm` | 律师确认 Fact |
| `PUT` | `/api/v1/cases/{caseId}/facts/{id}/correct` | 律师修正 Fact |
| `GET` | `/api/v1/cases/{caseId}/facts/conflicts` | 获取冲突列表 |
| `GET` | `/api/v1/cases/{caseId}/facts/expiring` | 获取即将过期的 Facts |

### 6.3 Requirements API

| Method | Path | 描述 |
|--------|------|------|
| `GET` | `/api/v1/requirement-templates` | 列出所有模板 |
| `GET` | `/api/v1/requirement-templates/{key}` | 获取模板详情 |
| `POST` | `/api/v1/requirement-templates` | 创建模板（Admin） |
| `PUT` | `/api/v1/requirement-templates/{key}` | 更新模板（Admin） |
| `GET` | `/api/v1/cases/{caseId}/requirements` | 获取 Case 适用的需求列表（含条件评估结果） |

### 6.4 Checklist 2.0 API

| Method | Path | 描述 |
|--------|------|------|
| `POST` | `/api/v1/cases/{caseId}/checklist/generate` | 从 Template 生成 Checklist |
| `GET` | `/api/v1/cases/{caseId}/checklist/requirements-view` | 需求视图 |
| `GET` | `/api/v1/cases/{caseId}/checklist/form-view` | 表单视图（现有） |
| `PUT` | `/api/v1/cases/{caseId}/checklist/items/{key}/confirm` | 律师确认 AI 评估 |
| `PUT` | `/api/v1/cases/{caseId}/checklist/items/{key}/flag` | 律师标记问题 |
| `GET` | `/api/v1/cases/{caseId}/checklist/missing-items` | 缺失材料清单 |
| `GET` | `/api/v1/cases/{caseId}/checklist/missing-items/export` | 导出 PDF |

---

## 7. 前端交互设计

### 7.1 新增页面/组件

| 页面/组件 | 位置 | 描述 |
|---------|------|------|
| **Person 匹配弹窗** | Case 创建流程 | 输入护照号时自动触发匹配 |
| **Person 概览页** | 左侧导航新增入口 | 客户 360° 视图 |
| **Fact 溯源面板** | Profile 页面字段旁 | 点击 🔍 弹出来源列表 |
| **Fact 冲突面板** | Profile 页面顶部提醒 | 矛盾信息高亮展示 |
| **有效期预警条** | Case 首页顶部 | 即将过期材料提醒 |
| **需求视图 Checklist** | Checklist 页面新 Tab | 按 Requirement 分组 |
| **AI 推理链弹窗** | Checklist 条目旁 | 展示 Agent 的评估推理 |
| **缺失材料清单页** | Case 详情新入口 | 面向客户的材料指引 |
| **RequirementTemplate 管理** | Admin 后台 | Template 的 CRUD |

### 7.2 交互原则

1. **渐进披露**：默认展示结果（✅/❌），点击展开推理链
2. **双视图切换**：需求视图 / 表单视图 一键切换
3. **AI 评估标记**：所有 AI 生成的评估用 🤖 图标标注，与人工确认 ✅ 明确区分
4. **操作极简**：律师的核心操作是「确认 / 修正 / 标记问题」三选一
5. **可导出**：缺失材料清单支持 PDF 导出 + 邮件发送

---

## 8. 迁移策略

### 8.1 核心原则：双写 → 渐进切换

```
阶段 1（上线）：双写
  ├── Profile JSONB（写入，继续作为填表数据源）
  └── FactRecord（写入，作为溯源+复用数据源）

阶段 2（稳定后）：FactRecord 成为权威源
  ├── Profile JSONB（从 FactRecord 生成，保持向后兼容）
  └── FactRecord（读写，权威数据源）

阶段 3（远期）：评估是否可以废弃 Profile JSONB
  └── 取决于浏览器插件是否可改为直接读 FactRecord
```

### 8.2 现有数据回填

对于已有的 Case，可选择：
- **不回填**：历史 Case 不生成 FactRecord（成本最低）
- **按需回填**：当历史 Case 关联到 Person 时，触发回填
- **批量回填**：后台任务从 profileData 反向生成 FactRecord（无 source 溯源）

**建议**：采用「按需回填」——只有当历史 Person 被匹配到新 Case 时才回填，避免无意义的批量处理。

### 8.3 RequirementTemplate 数据迁移

从代码中提取已有的硬编码规则：

```
Step 1: 从 DocumentType.getRequiredDocumentsForVisa(SKILLED_WORKER) 提取文档清单
Step 2: 从 DocumentCategory.getTemplateCategoriesForVisa(SKILLED_WORKER) 提取类别
Step 3: 从 assessment-questionnaires/SkilledWorker.json 提取问题映射
Step 4: 整合为一个 RequirementTemplate JSON → 写入数据库
Step 5: 验证新 Template 与原有 switch 逻辑的输出一致性
Step 6: 一致后标记 switch 为 @Deprecated，但不删除（回退保障）
```

首批迁移签证类型（按覆盖率优先）：

| 优先级 | 签证类型 | 现有 Assessment Questions | 迁移复杂度 |
|--------|---------|--------------------------|-----------|
| P0 | Skilled Worker | ✅ 10 题 (SW-01 ~ SW-10) | 中 |
| P1 | Partner (Outside UK) | ✅ 有 | 中 |
| P1 | Visitor | ✅ 有 | 低 |
| P2 | Naturalisation | ✅ 有 | 高（Travel History 特殊逻辑） |
| P2 | Partner (In UK) | ✅ 有 | 低（复用 Outside UK 大部分） |

---

## 9. 实施路线图

### 9.1 Phase 3a: 数据基础层 (Weeks 9-11)

**目标**：Person 实体 + FactRecord 旁路层上线

| Week | 交付物 | Owner | 依赖 |
|------|--------|-------|------|
| 9 | `persons` 表 + Person 实体 + CRUD API | Backend | — |
| 9 | `profile_fact_records` 表 + 实体 + 写入 API | Backend | — |
| 9 | `legal_cases.person_id` FK + 迁移脚本 | Backend | — |
| 10 | Person 自动匹配算法 + `/persons/match` API | Backend | persons 表 |
| 10 | FactRecord 写入集成到 ProfileConsolidationNode | Backend | fact_records 表 |
| 10 | FactRecord 写入集成到 DirectProfileConsolidationNode | Backend | fact_records 表 |
| 11 | Person 匹配弹窗 UI | Frontend | match API |
| 11 | Fact 溯源面板 UI | Frontend | facts API |
| 11 | Person 概览页 UI | Frontend | person API |

**验收 Checklist**:
- [ ] 回头客自动识别 + 信息预填（端到端 demo）
- [ ] 任意 Profile 字段可点击查看来源文档+页码
- [ ] 多来源一致时综合置信度自动计算
- [ ] 矛盾来源自动高亮
- [ ] 所有功能仅在 Skilled Worker 签证上验证

### 9.2 Phase 3b: 需求引擎层 (Weeks 11-13)

**目标**：RequirementTemplate 配置化 + Checklist 2.0 + Agent 升级

| Week | 交付物 | Owner | 依赖 |
|------|--------|-------|------|
| 11 | `requirement_templates` + `requirement_items` 表 | Backend | — |
| 11 | Skilled Worker RequirementTemplate 数据从 switch 提取 | Product | — |
| 12 | Checklist 2.0 生成逻辑（Template 驱动） | Backend | Template 表 |
| 12 | AssessmentQuestion ↔ RequirementItem 关联 | Backend | Template 表 |
| 12 | 条件依赖引擎（Assessment 答案驱动） | Backend | Assessment |
| 13 | Agent MCP 新工具: `assert_fact`, `get_requirements` | Backend/AI | fact_records, Template |
| 13 | Agent System Prompt Phase 5: ASSESS | AI | MCP 工具 |
| 13 | 需求视图 Checklist UI | Frontend | Checklist API |

**验收 Checklist**:
- [ ] Skilled Worker Checklist 从 Template 自动生成
- [ ] Assessment 答案变更时 Checklist 动态更新（如 SW-05 改变 → 银行流水需求变化）
- [ ] Agent 在处理文档时调用 `assert_fact` 写入带溯源的 Fact
- [ ] Agent 使用 `get_requirements` 获取需求清单

### 9.3 Phase 3c: 智能评估层 (Weeks 13-16)

**目标**：AI 自动评估 + 跨 Case 复用 + 扩展到更多签证类型

| Week | 交付物 | Owner | 依赖 |
|------|--------|-------|------|
| 13 | Agent MCP: `evaluate_requirement`, `get_person_facts` | Backend/AI | 前置工具 |
| 14 | AI 推理链展示 UI | Frontend | evaluate API |
| 14 | 有效期追踪引擎 + 预警通知 | Backend | CaseDocument 扩展 |
| 15 | 跨 Case Fact 复用（Person 关联时预填） | Backend | Person + FactRecord |
| 15 | Person.canonicalFacts 同步逻辑 | Backend | FactRecord |
| 15 | 缺失材料清单生成 + PDF 导出 | Backend/Frontend | Checklist |
| 16 | Partner Visa RequirementTemplate（第二种签证） | Product | Template 框架 |
| 16 | RequirementTemplate 管理后台 UI | Frontend | Template API |
| 16 | 端到端集成测试 | QA | All |

**验收 Checklist**:
- [ ] Agent 评估 Requirement 与律师判断一致率 ≥ 85%
- [ ] 回头客创建 Case 时 Profile 预填 ≥ 60%
- [ ] 过期材料自动预警（100% 有日期的文档被追踪）
- [ ] 缺失材料清单可导出 PDF
- [ ] Partner Visa 上线无需写代码（纯配置）

---

## 10. 度量体系

### 10.1 效率指标

| 指标 | 当前基线 | M3 目标 | 测量方式 |
|------|---------|---------|---------|
| 回头客 Profile 预填率 | 0% | ≥ 60% | 预填字段数 / 总字段数 |
| Case 审查时间（律师） | ~120 min | ≤ 30 min | 从 Case 打开到标记 READY_TO_FILL |
| 单字段审查时间 | ~5 min（无溯源） | ≤ 10 sec（有溯源） | 溯源面板打开到确认 |
| 新签证类型上线时间 | 2-3 天（工程） | ≤ 0.5 天（配置） | 从需求到 Checklist 可用 |

### 10.2 质量指标

| 指标 | 当前基线 | M3 目标 | 测量方式 |
|------|---------|---------|---------|
| FactRecord 覆盖率 | 0% | 100%（新提取） | 有 FactRecord 的字段 / 所有非空字段 |
| Person 匹配准确率 | — | ≥ 99% | 无误合并不同人 |
| AI 需求评估准确率 | — | ≥ 85% | vs 律师判断（样本测试） |
| 有效期追踪覆盖率 | 0% | 100%（有日期文档） | 有有效期字段的文档 / 所有有日期属性的文档 |

### 10.3 业务指标

| 指标 | 当前基线 | M3 目标 | 测量方式 |
|------|---------|---------|---------|
| 客户材料补充轮次 | 3-4 轮 | ≤ 2 轮 | 邮件/消息交互次数 |
| 因材料过期导致的返工率 | ~5% | ≤ 1% | 过期材料导致的案件延迟 |
| 律师每日处理案件数 | 4-6 件 | 8-10 件 | 完成审查的案件数 |

---

## 11. 风险登记簿

| ID | 风险 | 可能性 | 影响 | 缓解策略 | Owner |
|----|------|--------|------|---------|-------|
| R-01 | Person 匹配误判（不同人被合并） | 中 | 🔴 高 | 精确匹配需 passport+DOB 双字段；模糊匹配必须律师确认；合并操作可撤销 | Backend |
| R-02 | Profile JSONB 与 FactRecord 数据不一致 | 中 | 🟡 中 | Profile 始终为填表 source of truth；FactRecord 为溯源层；定期一致性校验任务 | Backend |
| R-03 | Agent 需求评估产生幻觉 | 中 | 🟡 中 | 评估结果标记 confidence；< 0.8 强制人工审核；所有评估可审计 | AI |
| R-04 | RequirementTemplate 数据迁移遗漏 | 低 | 🟡 中 | 先做 SW 一种签证跑通；与现有 switch 输出做 diff ��证；switch 保留为 fallback | Product |
| R-05 | FactRecord 表数据量膨胀 | 低 | 🟡 中 | 每 Case 约 200-500 条，可控；加索引+按 workspace 分区；old superseded 记录可归档 | Backend |
| R-06 | 律师不信任 AI 评估结果 | 高 | 🟡 中 | 渐进上线：先只展示溯源（无评估）→ 建立信任后再展示 AI 评估；推理链透明展示 | Product |
| R-07 | Agent context window 溢出 | 中 | 🟡 中 | Person 历史 Facts 按相关性排序，只传最相关的；使用 context compaction | AI |
| R-08 | 多租户数据隔离风险 | 低 | 🔴 高 | 所有新表继承 `BaseMultiTenantEntity`；RLS 策略覆盖新表 | Backend |

---

## 12. 附录

### 12.1 FactType 注册表（初始版本 — Skilled Worker）

| FactType | 描述 | 典型来源文档 | 值类型 |
|----------|------|------------|--------|
| FULL_NAME | 全名 | Passport (MRZ) | STRING |
| GIVEN_NAMES | 名 | Passport (MRZ) | STRING |
| FAMILY_NAME | 姓 | Passport (MRZ) | STRING |
| DATE_OF_BIRTH | 出生日期 | Passport (MRZ) | DATE |
| NATIONALITY | 国籍 | Passport (MRZ) | STRING |
| PASSPORT_NUMBER | 护照号 | Passport (MRZ) | STRING |
| PASSPORT_ISSUE_DATE | 护照签发日 | Passport | DATE |
| PASSPORT_EXPIRY_DATE | 护照到期日 | Passport (MRZ) | DATE |
| ANNUAL_SALARY | 年薪 | Offer Letter / Contract | NUMBER |
| MONTHLY_SALARY | 月薪 | Payslip | NUMBER |
| EMPLOYER_NAME | 雇主名称 | Offer Letter / Contract | STRING |
| JOB_TITLE | 职位 | Offer Letter / COS | STRING |
| SOC_CODE | SOC 代码 | COS | STRING |
| COS_NUMBER | CoS 编号 | Assessment Answer | STRING |
| ENGLISH_TEST_TYPE | 英语考试类型 | IELTS Certificate | STRING |
| ENGLISH_TEST_SCORE | 英语考试成绩 | IELTS Certificate | STRING |
| ENGLISH_TEST_DATE | 英语考试日期 | IELTS Certificate | DATE |
| DEGREE_INSTITUTION | 学位授予机构 | Degree Certificate | STRING |
| DEGREE_LEVEL | 学位等级 | Degree Certificate | STRING |
| DEGREE_LANGUAGE | 授课语言 | Degree Certificate | STRING |
| BANK_BALANCE | 银行余额 | Bank Statement | NUMBER |
| BANK_STATEMENT_DATE | 流水日期 | Bank Statement | DATE |
| ADDRESS_LINE_1 | 地址第 1 行 | Utility Bill / Bank Statement | STRING |
| ADDRESS_POSTCODE | 邮编 | Utility Bill / Bank Statement | STRING |

### 12.2 有效期规则表

| 规则 Key | 文档类型 | 有效期计算 | 预警阈值 |
|---------|---------|-----------|---------|
| PASSPORT_6M | PASSPORT | expiryDate - submissionDate ≥ 6 months | 红: < 6 months; 黄: < 9 months |
| SELT_2Y | ENGLISH_LANGUAGE_CERTIFICATE | testDate + 2 years | 红: expired; 黄: < 3 months |
| TB_6M | TUBERCULOSIS_TEST_CERTIFICATE | issueDate + 6 months | 红: expired; 黄: < 1 month |
| BANK_31D | BANK_STATEMENT | issueDate + 31 days | 红: expired; 黄: < 7 days |
| BRP_VALID | BIOMETRIC_RESIDENCE_PERMIT | expiryDate ≥ now | 红: expired |

### 12.3 相关文档索引

| 文档 | 路径 | 描述 |
|------|------|------|
| 2.0 Roadmap | `be-xeni-case/docs/AI-SAAS-ARCHITECTURE-2.0-ROADMAP.md` | Agent 2.0 架构路线图 |
| Data Model | `Immigration OS Data Model.md` | 完整实体关系定义 |
| Analysis Report | `Xeni M3 产品规划深度分析报告.md` | 高手黑箱认知框架分析 |
| Assessment Design | `assessment-questions-design.md` | 评估问卷设计文档 |
| SW Questionnaire | `assessment-questionnaires/SkilledWorker.json` | Skilled Worker 问卷定义 |
| Evidence Design | `be-xeni-case/docs/design/EVIDENCE_DOCUMENTS_DESIGN.md` | 证据文档系统设计 |
| Form Accuracy Test | `form-accuracy-test-module.md` | 表单准确率测试设计 |

---

> **更新日志**
> 
> | 日期 | 版本 | 变更 |
> |------|------|------|
> | 2026-03-09 | 1.0.0 | 初始版本，覆盖 M3 全部 6 个功能模块 |