# Epic Gap Analysis: Agent-Native System

> 对标 E03–E08 + Immigration OS 产品文档 vs 当前系统实现
> Date: 2026-04-01

---

## 当前系统已实现

| 模块 | 状态 | 描述 |
|------|------|------|
| E01 Intake Agent | ✅ 部分 | Intake Queue 两栏布局、Agent screening 展示、WhatsApp 对话线程、Matter 转换流程 |
| E02 Domain Model | ✅ 核心 | Matter → Application → Party 三层模型、7 种 Matter Party + 6 种 App Party |
| 导航 | ✅ 完整 | Intake Queue / Matters / Applications 三级导航 + Application 详情接入 Case 层 |
| Agent Chat | ✅ 基础 | Floating dot → Chat window、上下文感知（当前 matter/application） |

## 未实现 Epic 详解

---

### E03: Fact Extraction & Quality Control

**核心价值：** 从"提取数据"升级为"构建知识"——每个 fact 都有来源、置信度、质量等级、有效期

**当前 vs 目标：**

```
当前 ExtractedFact:
  { label, value, confidence: "high"|"medium"|"low"|"missing", source: string }

目标 FactRecord:
  { fieldPath, factType, value,
    sourceDocumentId, sourcePage, sourceLocation,    ← 精确来源
    extractionMethod: 7 types,                        ← 提取方式
    confidence: 0-1,                                  ← 数值置信度
    qualityTier: OR | PU | Unreliable,               ← 三级质量
    assertedBy: system | user,                        ← 谁断言的
    validFrom, validTo,                               ← 有效期
    auditTrail: immutable[] }                         ← 审计历史
```

**缺失的 UI 组件：**

| 组件 | 描述 | 优先级 |
|------|------|--------|
| Provenance Panel | 点击 🔍 弹出 fact 来源详情（文档、页码、位置、提取方式、置信度） | P1 |
| Quality Tier Badge | OR (绿) / PU (黄) / Unreliable (红) 标记 | P1 |
| Conflict Resolution Panel | 同一 fact 多源冲突时并列展示，律师选择 | P2 |
| Fact Confirmation Queue | Provisional facts 列表，律师 confirm/correct/reject | P2 |
| Sensitive Fact Review Gate | 敏感 facts (犯罪/健康/移民执法) 自动进入律师审核 | P2 |
| Evidence Expiry Tracker | 证据过期倒计时 + 自动重评估触发 | P3 |

**Agent 工具链需要：**
- `assert_fact` — 写入 fact 带完整来源
- `get_person_facts` — 跨 matter 检索历史 facts
- `evaluate_quality` — 5 维度质量评估

---

### E05: Checklist Management

**核心价值：** 从"表单字段完成度 62%"升级为"签证需求满足度 6/8 met"

**当前 vs 目标：**

```
当前 ChecklistSection:
  - 按 schema section 分组（Personal Details: 85%）
  - 静态字段计数

目标 Checklist 2.0:
  - 按 RequirementItem 分组（English Language: ✅ Satisfied）
  - RequirementTemplate 驱动生成
  - 动态 fact→checklist 链接
  - 5 状态: Missing → Present-Provisional → Present-Verified → Overdue → N/A
  - AI 评估 + 律师确认二级流程
```

**缺失的 UI 组件：**

| 组件 | 描述 | 优先级 |
|------|------|--------|
| Requirement-Driven Checklist | 每项对应一个签证需求，非表单字段 | P1 |
| Readiness Signal | "Ready to File" 信号 + blockers 列表 | P1 |
| Missing Materials List | 自动生成客户可读的缺失材料清单（可导出 PDF） | P1 |
| Form Field Gap View | 每个表单字段→缺失 fact 映射 | P2 |
| Route Change Diff | 签证路线变更时 checklist 差异报告 | P3 |
| Conditional Requirements | 依赖评估答案的条件性需求 (如 TB test 只对特定国籍) | P2 |

**依赖：** E03 FactRecord (fact 质量变化驱动 checklist 状态变化)

---

### E06: Application Risk Agent

**核心价值：** Agent 自动回答"这个案子可能被拒吗？为什么？怎么办？"

**完全未实现。需要：**

**7 种风险类型：**

| 类型 | 示例 | 当前状态 |
|------|------|---------|
| Requirement Threshold Not Met | 工资 £32K < 要求 £38.7K | ❌ |
| Factual Uncertainty | Provisional quality fact 用于关键判断 | ❌ |
| Evidentiary Weakness | 只有 1 个月银行流水，要求 6 个月 | ❌ |
| Regulatory Risk | 有过签证拒签历史 | ❌ |
| Timing Risk | 签证 28 天后过期但申请还没准备好 | ❌ |
| Discretionary Risk | 居住要求边界情况 | ❌ |
| Unstructured Risk Signal | 客户邮件中提到"被拒过" | ❌ |

**3 级严重性：** Critical (可能被拒) / Significant (需关注) / Advisory (参考)

**缺失的 UI 组件：**

| 组件 | 描述 | 优先级 |
|------|------|--------|
| Risk Summary Dashboard | 按类型/严重性分组的风险概览 | P1 |
| Risk Detail Panel | 单个风险：来源 facts、建议缓解措施 | P1 |
| Risk Resolution Workflow | Resolve/Accept/Dismiss + 必填推理记录 | P1 |
| Filing Gate | 有未解决 Critical risk 时禁止提交 (硬性阻止) | P2 |
| Risk Count Widget | Application/Matter 级别的风险统计 (Critical: 2, Significant: 3) | P1 |

**依赖：** E03 FactRecord + 签证路线知识库 (salary thresholds, English requirements, etc.)

---

### E07: Review Queues & Lawyer-in-the-Loop

**核心价值：** "AI 建议，人类决定"的落地——所有 agent 产出最终都流入统一审核队列

**完全未实现。这是 agent-native 架构的核心 hub。**

**8 种审核项类型：**

| 类型 | 来源 Epic | 默认分配 |
|------|-----------|---------|
| Enquiry Screening | E01 | Operations team |
| Evidence Review | E04 | Qualified lawyer |
| Fact Verification | E03 | Qualified lawyer |
| Fact Confirmation | E03 | Qualified lawyer |
| Conflict Resolution | E03 | Qualified lawyer |
| Eligibility Determination | E06 | Qualified lawyer (enhanced audit) |
| Risk Resolution | E06 | Qualified lawyer |
| Checklist Decision | E05 | Qualified lawyer |

**缺失的 UI 组件：**

| 组件 | 描述 | 优先级 |
|------|------|--------|
| Unified Review Queue | 所有决策项的统一列表视图（优先级排序） | P1 |
| Review Item Detail | 上下文面板 + 证据 + 可用操作 | P1 |
| Decision Recording Form | 必填推理字段 + 不可变记录 | P1 |
| Queue Filters | 类型/优先级/matter/assignee/age 多维筛选 | P1 |
| Auto-Assignment | 按角色和类型自动分配审核人 | P2 |
| Escalation | 超时未处理自动升级 | P2 |
| Ops Dashboard | 公司级队列指标（数量、aging、工作量分布） | P3 |

**关键设计原则：**
- 律师在一个地方处理所有需要决策的事项
- 每个决策都有推理记录（审计合规）
- Eligibility 相关决策需记录审核人专业资质（SRA 合规）

---

### E08: Document Drafting Agent

**核心价值：** 从 facts 自动生成法律文件——Client Care Letter、Covering Letter、Representations

**完全未实现。需要：**

**缺失的 UI 组件：**

| 组件 | 描述 | 优先级 |
|------|------|--------|
| Template Management | 版本控制、审批状态、按签证路线分类 | P2 |
| Document Draft Panel | Gaps 高亮、可编辑、fact 来源标注 | P2 |
| Gap Summary | 无法填充的字段→原因分组报告 | P2 |
| Approval Workflow | 通过 E07 统一队列审批 | P2 |

**依赖：** E03 OR-level facts + E06 accepted risks + E07 approval queue

---

## 依赖关系图

```
数据层:
  E03 Fact Engine ────────────────────────── 所有 Epic 的上游
       │
       ├───→ E05 Checklist ──→ E06 Risk ──→ E08 Drafting
       │          │                │
       │          └────────────────┴───→ E07 Review Queue (Hub)
       │                                       ↑
       └───────────────────────────────────────┘

UI 层:
  Intake Queue ──→ Matters ──→ Applications
       │               │            │
       │               │            ├── Checklist 2.0 (E05)
       │               │            ├── Risk Dashboard (E06)
       │               │            └── Document Drafts (E08)
       │               │
       │               └── Agent Panel (E03 facts + E06 risks + suggested actions)
       │
       └── Review Queue (E07) — 跨切所有模块的统一决策入口
```

## 建议实施路径

| Phase | Epic | 范围 | 价值 |
|-------|------|------|------|
| **Phase 1** | E03 核心 | FactRecord 模型 + Provenance Panel + Quality Tier | Agent 从提取器升级为知识引擎 |
| **Phase 2** | E05 核心 | RequirementTemplate + Checklist 2.0 + Missing Materials | Agent 回答"还缺什么" |
| **Phase 3** | E06 核心 | Risk 类型/严重性 + Dashboard + Resolution workflow | Agent 回答"会不会被拒" |
| **Phase 4** | E07 | Unified Review Queue + Decision recording | "AI 建议，人类决定"闭环 |
| **Phase 5** | E08 | Template + Facts 填充 + Gap 识别 | Agent 自动生成法律文件 |

**关键原则：** 每个 Phase 独立交付价值，但数据流向是 E03 → E05 → E06 → E07 → E08。E03 是一切的基础。
