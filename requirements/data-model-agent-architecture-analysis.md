# Xeni 数据模型 × Agent 架构转型分析

> 基于 `Xeni data model.md` 评估 + 业界 2025 最新工程实践
> Date: 2026-03-20

---

## 1. 当前模型评估：优势与挑战

### 1.1 模型全景

你的数据模型包含 **13 个 Entity + 8 个 Relationship**，共 21 个对象：

**Entity 对象（13）**
| 层 | 对象 | 角色 |
|---|---|---|
| Identity | Person, Organisation, User | 谁 |
| Case | Matter, Application | 什么案子 |
| Knowledge | Fact, FactType, Evidence | 系统知道什么 |
| Rule | RequirementTemplate, RequirementDefinition | 应该满足什么 |
| Form | VisaFormSchema | 政府要什么格式 |
| Communication | Communication, CommunicationThread | 说了什么 |

**Relationship 对象（8）**
| 对象 | 连接 |
|---|---|
| MatterParty | Matter ↔ Person/Org（角色化） |
| ApplicationParty | Application ↔ MatterParty |
| AssertedFact | Fact 的断言事件（谁、何时、可信度） |
| FactProvenance | Fact ↔ Evidence/Communication（溯源） |
| EvidenceLink | Evidence ↔ Person/Org |
| ChecklistItem | RequirementDef → 实例化到 Matter/Application |
| CommunicationParty | Communication ↔ Person/Org |
| FactDiscrepancy | 事实冲突记录 |

### 1.2 核心优势

**1. 认知分层清晰**

模型做了一件非常对的事：**把事实（Fact）和证据（Evidence）分离**，再通过 AssertedFact 和 FactProvenance 建立溯源链。这正好是 agent 架构最需要的——

```
Evidence → 提取 → Fact → 断言 → AssertedFact → 溯源 → FactProvenance
```

这个链条让 agent 可以：
- 追溯任何结论的依据
- 处理同一事实的多个来源
- 通过 FactDiscrepancy 发现冲突
- 通过置信度评估可靠性

这是 **行业领先的设计**，大多数 legal tech 系统直接把数据存在 case 表里，没有这层认知抽象。

**2. 需求可编程化**

RequirementTemplate + RequirementDefinition + ChecklistItem 三层结构支持：
- 法规模板化（规则定义一次，跨 case 复用）
- 自动生成 checklist
- Agent 可以程序化地判断「申请还差什么」

**3. 通信一等公民**

Communication/CommunicationThread 作为一等对象而非附属数据，意味着 agent 可以从通信中提取 candidate facts——这是 **AI-native** 的设计决策。

### 1.3 Agent 转型的挑战

#### 挑战 1：上下文窗口 — 确实过于庞大

让我们做个具体计算：

| 场景 | 涉及对象 | 估算 Token 数 |
|---|---|---|
| 模型 Schema 定义（21 个对象完整描述） | 全部 | ~8,000-12,000 tokens |
| 一个 Matter 的完整数据（1 applicant, 2 dependants, 1 employer） | Person×4, Org×1, Matter×1, App×2, Evidence×15, Fact×80, AssertedFact×80, ChecklistItem×30 | ~25,000-40,000 tokens |
| 加上 Requirement Templates + VisaFormSchema | 模板+schema | ~8,000-15,000 tokens |
| 通信历史（6 个月） | Communication×50, Thread×10 | ~10,000-20,000 tokens |
| **总计（单个 case 全量上下文）** | | **~50,000-85,000 tokens** |

一个 200K 窗口的模型（Claude 3.5/4）能装下，但会遇到 **"Lost in the Middle" 问题**——模型对中间位置信息的注意力会衰减。而且：

- 每次 LLM 调用都要支付 50K+ tokens 的成本
- 多个 case 同时处理时上下文爆炸
- 实时通信触发的 agent 调用需要毫秒级响应

**结论：全量模型作为 agent 上下文是不可行的。**

#### 挑战 2：对象间耦合度高

```
Person ←→ MatterParty ←→ Matter ←→ Application ←→ ApplicationParty
  ↕                                      ↕
EvidenceLink ← Evidence → FactProvenance → AssertedFact → Fact → FactType
  ↕                                                        ↕
Communication → CommunicationParty                   FactDiscrepancy
```

任何 agent 想完成一个看似简单的任务（比如「检查 ILR 是否满足居住要求」），都需要遍历：
- Person → 找到旅行记录相关 Facts
- Matter → Application → RequirementDef → 找到居住要求定义
- Evidence → FactProvenance → 找到旅行记录的来源文档
- FactDiscrepancy → 检查是否有冲突

这意味着 agent 需要**多次查询和跨对象推理**，但如果把所有对象都塞进上下文，又回到挑战 1。

#### 挑战 3：CRM 和 Case Management 的双重身份

Person、Organisation 同时服务 CRM（leads, pipeline）和 Case（applicant, sponsor）。这两个场景的 agent 需求完全不同：

| 维度 | CRM Agent | Case Agent |
|---|---|---|
| 关注范围 | 所有 Persons/Orgs（含潜在客户） | 单个 Matter 内的参与者 |
| 数据量级 | 高（千级 Person） | 低（个位数 Person） |
| 时间视角 | 关系历史（年级） | 当前案件（月级） |
| 操作模式 | 浏览、筛选、批量 | 深度分析、单点操作 |

用同一个模型同时服务两类 agent 会导致 **模型污染**——CRM 的宽度需求和 Case 的深度需求互相干扰。

---

## 2. 两条路线：Agent 模型 vs 业务扩展模型

你的直觉是对的——**应该是两条路线**。这不是权宜之计，而是 2025 年 agent 架构的最佳实践。

### 2.1 行业共识：Minimum Viable Data (MVD)

K2view 提出的 MVD 概念（已入选 2025 Gartner Magic Quadrant）：

> **MVD = 完成一个特定任务所需的最小、最相关的数据集**

核心原则：
- Agent 不需要看到整个数据库
- 每次调用只注入与当前任务相关的数据
- 数据按 entity 聚合，不按表结构查询

### 2.2 Anthropic 的 Context Engineering 四支柱

Anthropic 在 2025 年提出的 agent 上下文管理框架：

| 支柱 | 策略 | Xeni 应用 |
|---|---|---|
| **Write** | 持久化上下文到外部存储 | Agent 把推理结果写入 AssertedFact |
| **Select** | 动态选择相关信息 | 按任务类型选择性加载 Facts/Evidence |
| **Compress** | 压缩历史信息 | 通信历史做摘要而非全文 |
| **Isolate** | 子 agent 隔离上下文 | 每个 agent 有自己的 context boundary |

### 2.3 推荐架构：双模型 + Context Layer

```
┌──────────────────────────────────────────────┐
│              Business Data Model             │
│     (你现在的 21 个对象，完整、规范化)          │
│     服务于：CRM、报表、审计、合规              │
│     数据库：PostgreSQL/关系型                  │
└──────────────┬───────────────────────────────┘
               │
               │  Context Layer（中间层）
               │  按 agent 任务动态组装 MVD
               │
┌──────────────▼───────────────────────────────┐
│           Agent Context Models               │
│     (轻量级、任务特定的视图)                    │
│     服务于：各类 AI Agent                      │
└──────────────────────────────────────────────┘
```

---

## 3. Agent 识别与 Context 设计

### 3.1 Xeni 需要哪些 Agent？

基于业务流程，我识别出 **6 个核心 Agent**：

| Agent | 职责 | 触发方式 |
|---|---|---|
| **Document Intake Agent** | 文档分类、OCR、Fact 提取 | 用户上传文件 |
| **Eligibility Agent** | 判断申请人是否满足签证要求 | 按需调用/checklist 变更 |
| **Form Fill Agent** | 从 Profile → 填写政府表单 | 用户点击「自动填写」 |
| **Discrepancy Agent** | 检测 Fact 冲突、数据不一致 | 新 Fact 写入时 |
| **Communication Agent** | 从通信中提取信息、生成回复 | 新通信到达 |
| **Checklist Agent** | 监控 checklist 进度、提醒 | 定时/事件触发 |

### 3.2 每个 Agent 的 Minimum Viable Context

这是关键——**每个 agent 只需要模型的一个子集**：

#### Document Intake Agent

```json
{
  "需要": [
    "Person（当前 applicant 基本信息）",
    "FactType（该签证相关的 fact 类型目录）",
    "Evidence（已有文档列表，防止重复）"
  ],
  "不需要": [
    "Matter/Application 详情",
    "RequirementTemplate",
    "Communication 历史",
    "其他 Person 的信息"
  ],
  "估算 tokens": "~2,000-3,000"
}
```

#### Eligibility Agent

```json
{
  "需要": [
    "Person（applicant + dependants 关键 facts）",
    "Application（当前申请类型）",
    "RequirementDefinition（该签证路线的要求列表）",
    "ChecklistItem（当前完成状态）",
    "相关 Facts（仅与 requirements 匹配的）"
  ],
  "不需要": [
    "Evidence 原始文档",
    "Communication 历史",
    "Organisation CRM 数据",
    "FactProvenance 完整链条"
  ],
  "估算 tokens": "~4,000-6,000"
}
```

#### Form Fill Agent

```json
{
  "需要": [
    "VisaFormSchema（目标表单结构）",
    "Person/Org（所有参与方的最新 Facts）",
    "Application（当前申请上下文）"
  ],
  "不需要": [
    "Requirement 系统",
    "Communication 历史",
    "FactDiscrepancy",
    "Evidence 原始文件"
  ],
  "估算 tokens": "~5,000-8,000"
}
```

**关键洞察**：每个 agent 需要的上下文只是全量模型的 **5-15%**。

### 3.3 Context Assembly 模式

不是让 agent 自己查数据库，而是由一个 **Context Assembler** 根据 agent 类型和任务参数组装 MVD：

```typescript
interface AgentContext {
  agentType: 'document_intake' | 'eligibility' | 'form_fill' | ...;
  matterId: string;
  applicationId?: string;
  personId?: string;
}

// Context Assembler 伪代码
function assembleContext(request: AgentContext): MVD {
  switch (request.agentType) {
    case 'eligibility':
      return {
        applicant: getPersonFacts(request.personId, { 
          factTypes: getRequiredFactTypes(request.applicationId) 
        }),
        requirements: getRequirements(request.applicationId),
        checklist: getChecklist(request.applicationId),
        // 注意：只获取与 requirements 匹配的 facts，不是全部
      };
    
    case 'document_intake':
      return {
        person: getPersonBasic(request.personId),
        factTypes: getFactTypeCatalog(request.applicationId),
        existingEvidence: getEvidenceIndex(request.matterId),
        // 只返回 evidence 列表（名称+类型），不返回内容
      };
  }
}
```

---

## 4. 双模型详细设计

### 4.1 Business Data Model（你现有的 → 保持不变）

**定位**：Single Source of Truth (SSOT)

- 21 个对象完整保留
- 服务于 CRM、报表、审计、合规、计费
- 关系型数据库，强一致性
- 人类用户通过 UI 直接操作
- Agent 的写入结果最终落到这里

**不变的理由**：
- 法律合规要求完整审计链（AssertedFact + FactProvenance 不能简化）
- CRM 需要跨 case 的关系视图
- 计费需要 Matter + Application 的精确时间线

### 4.2 Agent Context Models（新建 → 任务特定视图）

**定位**：Agent Working Memory

每个 agent 类型定义自己的 **Context Schema**——这不是一个数据库表，而是一个 **JSON view spec**：

```typescript
// Agent Context Schema 示例

// Eligibility Agent 的上下文 schema
interface EligibilityContext {
  applicant: {
    personId: string;
    name: string;
    dateOfBirth: string;
    nationality: string;
    // 只包含 eligibility 相关的 facts
    facts: Array<{
      factType: string;     // e.g., "absence_days"
      value: any;
      confidence: number;   // 从 AssertedFact 取
      hasDiscrepancy: boolean;
    }>;
  };
  
  application: {
    id: string;
    visaRoute: string;
    submissionDate?: string;
  };

  requirements: Array<{
    id: string;
    description: string;
    status: 'met' | 'not_met' | 'pending' | 'needs_review';
    relatedFacts: string[]; // factType references
    evidence: Array<{
      name: string;         // 只是名字
      verified: boolean;
    }>;
  }>;

  // 注意：没有 Communication, 没有 CRM 数据, 
  // 没有 Evidence 文件内容, 没有 Organisation 完整信息
}
```

### 4.3 两条路线的交互

```
用户上传护照
  → Document Intake Agent（MVD: Person + FactTypes）
  → 提取 Facts
  → 写入 Business Data Model（创建 Fact, AssertedFact, FactProvenance）
  → 触发 Discrepancy Agent（MVD: 相关 Facts + 已有断言）
  → 如有冲突 → 创建 FactDiscrepancy
  → 触发 Checklist Agent（MVD: ChecklistItems + 新 Facts）
  → 更新 ChecklistItem 状态
  → UI 从 Business Model 读取最新状态展示
```

Agent 从 Context Layer 读，向 Business Model 写。**读写分离**。

---

## 5. 实施建议

### 5.1 第一步：先界定 Agent，不是先建模型

你的想法完全正确。顺序应该是：

```
1. 识别 Agent（已完成 → 6 个核心 agent）
2. 为每个 Agent 定义 Context Schema（MVD spec）
3. 构建 Context Assembler（从 Business Model 组装 MVD）
4. Business Model 保持现状，按需扩展
```

### 5.2 先做 Document Intake + Form Fill

这两个 agent 的 ROI 最高：
- Document Intake 直接替代人工录入（准确率目标 92%+）
- Form Fill 是 Xeni 的核心价值主张

它们的 Context Schema 也最简单——不需要复杂的跨对象推理。

### 5.3 Business Model 的演进时机

Business Model 的完善可以**延后到有真实 CRM 需求时**。现阶段 B 端的 case 管理用一个简化版就够了（Matter + Application + Person + Evidence + Fact）。

21 个对象的完整模型是**终态设计**，不需要一次性全建。

### 5.4 Context Layer 技术选型

| 方案 | 优点 | 缺点 | 推荐场景 |
|---|---|---|---|
| **数据库视图/API** | 简单、与现有架构一致 | 不够灵活 | 初期 |
| **GraphQL** | 精确按需查询 | 需要额外基础设施 | 中期 |
| **Entity Micro-DB**（K2view 模式） | 最优 agent 性能 | 复杂、成本高 | 规模化后 |
| **MCP Server** | 标准化、工具生态 | 还在早期 | 长期方向 |

**推荐初期方案**：用 Spring Boot Service 实现 Context Assembler，对每个 agent 类型暴露一个端点：

```
GET /api/agent-context/eligibility?matterId=X&applicationId=Y
GET /api/agent-context/document-intake?matterId=X&personId=Y
GET /api/agent-context/form-fill?applicationId=Y&formSchemaId=Z
```

返回预组装好的 MVD JSON，agent 直接使用。

---

## 6. 结论

### 回答你的三个问题

**Q1: 模型是否过于庞大？**

对 CRM/业务来说：不，这是合理的终态设计。
对 Agent 来说：**是的，大约大了 10 倍**。Agent 每次调用只需要 5-15% 的数据。

**Q2: 是不是两条路线？**

是的。这不是妥协，而是 2025 年的行业最佳实践：
- **Business Data Model** = SSOT，服务于 CRM、合规、审计、报表
- **Agent Context Models** = MVD 视图，服务于各类 AI Agent

两条路线通过 **Context Layer** 连接，agent 读 Context、写 Business Model。

**Q3: 先界定 Agent → 再构建 Context → 再扩展 Business Model？**

完全正确。这就是推荐的实施顺序。不要从数据模型出发设计 agent，而是从 agent 的任务需求反推所需数据。Business Model 是终态目标，但可以渐进式构建。

### 一句话总结

> **Agent 需要望远镜（精确聚焦的 MVD），不需要全景图（完整数据模型）。Business Model 是地图，Context Layer 是按需裁剪的导航路线。**
