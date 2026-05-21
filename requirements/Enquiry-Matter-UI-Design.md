# Enquiry & Matter — UI Design Specification

> Phase 1: CRUD + Agent Assist
> Date: 2026-04-01
> Based on: E01 Intake Agent, E02 Domain Model, Agent-Native UI Strategy

---

## 1. Navigation Structure

当前系统只有 `Cases` 一个导航项。引入 Enquiry 和 Matter 后，侧边栏更新为：

```
┌──────────────────────┐
│  X E N I        [≡]  │
│                      │
│  ◉ Inbox         12  │  ← Enquiries（对律所来说更像"收件箱"）
│  ◈ Matters        3  │  ← 替代原来的 Cases
│                      │
│  ─ ─ ─ ─ ─ ─ ─ ─ ─  │
│  ◇ Contacts          │  ← 未来：Person/Organisation 浏览
│  ◇ Settings          │  ← 系统配置
│                      │
│                      │
│                      │
│                      │
│                      │
│  [☰]            [N]  │  ← 底部：菜单 + 用户头像
└──────────────────────┘
```

**设计决策**：
- `Inbox` 而不是 `Enquiries` — 律师的心智模型是"收件箱"，不是"询问管理"
- 数字 badge 显示待处理数量（Inbox = 待筛选 + 待审阅；Matters = active matters）
- `Cases` 重命名为 `Matters` — 更准确的法律术语
- `Contacts` 作为 Phase 2 预留位，初期可隐藏

---

## 2. Inbox（Enquiry 列表视图）

### 2.1 有数据状态

```
┌──────────────────────────────────────────────────────────────────────────┐
│  Inbox                                                    [🔍] [⚙ Filter]│
│                                                                          │
│  ┌─ Tabs ──────────────────────────────────────────────────────────────┐ │
│  │  All (12)  │  Needs Review (5)  │  Awaiting Reply (4)  │  Done (3) │ │
│  └─────────────────────────────────────────────────────────────────────┘ │
│                                                                          │
│  ┌──────────────────────────────────────────────────────────────────────┐│
│  │ ● ENQ-001   Zhang Wei                           2 hours ago        ││
│  │   📧 Email  Skilled Worker visa enquiry                            ││
│  │   ┌─────────────────────────────────────────┐                      ││
│  │   │ 🟢 ESCALATED — Ready for lawyer review  │                      ││
│  │   └─────────────────────────────────────────┘                      ││
│  ├──────────────────────────────────────────────────────────────────────┤│
│  │ ○ ENQ-002   Maria Garcia                        5 hours ago        ││
│  │   💬 WhatsApp  Student visa extension question                     ││
│  │   ┌──────────────────────────────────────────┐                     ││
│  │   │ 🟡 SCREENING — Agent evaluating...       │                     ││
│  │   └──────────────────────────────────────────┘                     ││
│  ├──────────────────────────────────────────────────────────────────────┤│
│  │ ○ ENQ-003   Ahmed Hassan                        1 day ago          ││
│  │   📧 Email  Family visa enquiry                                    ││
│  │   ┌────────────────────────────────────────────┐                   ││
│  │   │ 🟠 AWAITING CLARIFICATION — Reply needed   │                   ││
│  │   └────────────────────────────────────────────┘                   ││
│  ├──────────────────────────────────────────────────────────────────────┤│
│  │ ○ ENQ-004   Li Jing                             2 days ago         ││
│  │   🌐 Web Form  Tourist visa question                               ││
│  │   ┌──────────────────────────────────────────┐                     ││
│  │   │ 🔴 REJECTED — Out of scope               │                     ││
│  │   └──────────────────────────────────────────┘                     ││
│  └──────────────────────────────────────────────────────────────────────┘│
└──────────────────────────────────────────────────────────────────────────┘
```

**列表项信息层级**：
1. **第一行**: 状态指示器 (●/○) + 编号 + 名字 + 时间
2. **第二行**: 渠道图标 + 摘要（来自 enquiry 的第一条消息）
3. **第三行**: 状态 badge（颜色编码）

**状态颜色映射**：

| 状态 | 颜色 | 含义 |
|---|---|---|
| `ESCALATED` | 🟢 绿色 | Agent 已完成筛选，建议创建 Matter，等律师审阅 |
| `SCREENING` | 🟡 黄色 | Agent 正在评估 |
| `AWAITING_CLARIFICATION` | 🟠 橙色 | Agent 已发送澄清请求，等待回复 |
| `REJECTED` | 🔴 红色 | Agent 已拒绝（不在服务范围内） |
| `PENDING_CONSENT` | ⚪ 灰色 | 等待 disclosure 同意 |
| `EXPIRED` | ⚫ 深灰 | 超过澄清截止日期，已过期 |

**Tab 筛选逻辑**：
- `All` — 全部 enquiries
- `Needs Review` — 状态为 ESCALATED 的（需要律师决策）
- `Awaiting Reply` — 状态为 AWAITING_CLARIFICATION 的
- `Done` — REJECTED + EXPIRED（已处理完毕）

### 2.2 空状态

```
┌──────────────────────────────────────────────────────────────────────────┐
│  Inbox                                                                   │
│                                                                          │
│                                                                          │
│                         ┌─────────┐                                      │
│                         │  📬     │                                      │
│                         └─────────┘                                      │
│                                                                          │
│                      No enquiries yet                                    │
│                                                                          │
│            Enquiries from email, web forms, and WhatsApp                 │
│            will appear here once the intake agent is active.             │
│                                                                          │
│                                                                          │
└──────────────────────────────────────────────────────────────────────────┘
```

---

## 3. Enquiry Detail（Enquiry 详情视图）

点击 Inbox 中的任意 enquiry 进入详情。这是一个 **split-panel** 布局。

### 3.1 已 Escalate 的 Enquiry（需要律师审阅）

```
┌──────────────────────────────────────────────────────────────────────────┐
│  ← Inbox    ENQ-001                                                      │
│                                                                          │
│  ┌─ Left Panel (60%) ─────────────────┐  ┌─ Right Panel (40%) ─────────┐│
│  │                                     │  │                             ││
│  │  Zhang Wei                          │  │  Agent Screening Summary    ││
│  │  📧 zhang.wei@email.com             │  │                             ││
│  │  Received: 1 Apr 2026, 10:23        │  │  ┌─────────────────────┐   ││
│  │                                     │  │  │ 🟢 ESCALATED        │   ││
│  │  ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─   │  │  └─────────────────────┘   ││
│  │                                     │  │                             ││
│  │  Conversation                       │  │  Screening Criteria         ││
│  │                                     │  │                             ││
│  │  ┌─ Zhang Wei ──────────────────┐   │  │  ✅ Goal identified         ││
│  │  │ Hi, I received a job offer   │   │  │     Skilled Worker visa     ││
│  │  │ from TechCorp Ltd in London. │   │  │                             ││
│  │  │ Salary is £45,000. I need    │   │  │  ✅ Within firm scope       ││
│  │  │ a Skilled Worker visa for    │   │  │     Skilled Worker route    ││
│  │  │ myself and my wife and       │   │  │                             ││
│  │  │ daughter.                    │   │  │  ✅ Eligible, manageable    ││
│  │  └──────────────────────────────┘   │  │     Standard complexity     ││
│  │                                     │  │                             ││
│  │  ┌─ Intake Agent ───────────────┐   │  │  ✅ Fee qualified           ││
│  │  │ Thank you. I've noted your   │   │  │     Accepted paid service   ││
│  │  │ details. A lawyer will call  │   │  │                             ││
│  │  │ within 2 working days for a  │   │  │  ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─   ││
│  │  │ free consultation.           │   │  │                             ││
│  │  └──────────────────────────────┘   │  │  Preliminary Facts          ││
│  │                                     │  │                             ││
│  │                                     │  │  Name: Zhang Wei            ││
│  │                                     │  │  Nationality: Chinese       ││
│  │                                     │  │  Employer: TechCorp Ltd     ││
│  │                                     │  │  Salary: £45,000            ││
│  │                                     │  │  Dependants: 2 (wife,       ││
│  │                                     │  │    daughter)                ││
│  │                                     │  │  Confidence: Low            ││
│  │                                     │  │                             ││
│  │                                     │  │  ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─   ││
│  │                                     │  │                             ││
│  │                                     │  │  ⚠ No vulnerability         ││
│  │                                     │  │    indicators detected      ││
│  │                                     │  │                             ││
│  └─────────────────────────────────────┘  └─────────────────────────────┘│
│                                                                          │
│  ┌──────────────────────────────────────────────────────────────────────┐│
│  │                                                                      ││
│  │  [Create Matter]                [Reject]           [Request Info]    ││
│  │   ▲ Primary action               ▲ Destructive      ▲ Secondary     ││
│  │   深色填充按钮                     红色描边按钮        灰色描边按钮     ││
│  └──────────────────────────────────────────────────────────────────────┘│
└──────────────────────────────────────────────────────────────────────────┘
```

**左面板 (Conversation)**:
- 显示完整的对话线程（enquirer ↔ agent）
- 消息按时间排列，包含发送者标签
- 渠道指示器（📧 Email / 💬 WhatsApp / 🌐 Web Form）

**右面板 (Agent Summary)**:
- 筛选状态 badge
- 4 项筛选标准结果（✅ pass / ❌ fail / ⚠️ unclear）
- Agent 提取的初步 facts（全部 low confidence）
- 脆弱性指标（如果有）
- Agent 的推理摘要

**底部操作栏**:
- `Create Matter` — 主操作，基于 agent 的建议创建 Draft Matter
- `Reject` — 律师手动否决 agent 的 escalation 建议
- `Request Info` — 律师手动发送追加问题

### 3.2 Create Matter Flow（从 Enquiry 创建 Matter）

点击 `Create Matter` 后弹出确认面板（不是 modal，是右侧 panel 的内容更新）：

```
┌─ Right Panel — Create Matter ──────────┐
│                                         │
│  Create Matter from ENQ-001             │
│                                         │
│  The following will be pre-filled       │
│  from the agent screening:             │
│                                         │
│  ┌─────────────────────────────────┐   │
│  │ Immigration route               │   │
│  │ Skilled Worker          [Edit]  │   │
│  ├─────────────────────────────────┤   │
│  │ Primary applicant               │   │
│  │ Zhang Wei               [Edit]  │   │
│  ├─────────────────────────────────┤   │
│  │ Dependants                      │   │
│  │ Wife (name TBC)         [Edit]  │   │
│  │ Daughter (name TBC)     [Edit]  │   │
│  ├─────────────────────────────────┤   │
│  │ Sponsor                         │   │
│  │ TechCorp Ltd            [Edit]  │   │
│  ├─────────────────────────────────┤   │
│  │ Advisor                         │   │
│  │ [Select advisor ▾]              │   │
│  ├─────────────────────────────────┤   │
│  │ Caseworker                      │   │
│  │ [Select caseworker ▾]           │   │
│  └─────────────────────────────────┘   │
│                                         │
│  Agent confidence: Low                  │
│  All facts will need verification       │
│  during the first consultation.         │
│                                         │
│  [Confirm & Create]    [Cancel]         │
│                                         │
└─────────────────────────────────────────┘
```

**关键设计决策**：
- Agent 预填了大部分信息（从 preliminary facts），但全部可编辑
- Advisor 和 Caseworker 是律师必须手动选择的（agent 不分配内部人员）
- 底部提示 "Agent confidence: Low" — 所有信息需要在 consultation 中验证
- 创建后：Enquiry 状态变为 `ESCALATED`（已处理），新 Matter 出现在 Matters 列表中，状态为 `DRAFT`

---

## 4. Matters 列表视图（替代原 Cases）

### 4.1 有数据状态

```
┌──────────────────────────────────────────────────────────────────────────┐
│  Matters                                              [🔍] [+ New Matter]│
│                                                                          │
│  ┌─ Tabs ──────────────────────────────────────────────────────────────┐ │
│  │  All (8)  │  Draft (2)  │  Open (4)  │  On Hold (1)  │  Closed (1) │ │
│  └─────────────────────────────────────────────────────────────────────┘ │
│                                                                          │
│  ┌──────────────────────────────────────────────────────────────────────┐│
│  │                                                                      ││
│  │  MTR-2026-0142                                        DRAFT  🤖     ││
│  │  Zhang Wei — Skilled Worker                                         ││
│  │  TechCorp Ltd  ·  3 applicants  ·  Created 2h ago                   ││
│  │  Advisor: —  ·  Caseworker: —                                       ││
│  │  ⚠ Needs advisor assignment                                         ││
│  │                                                                      ││
│  ├──────────────────────────────────────────────────────────────────────┤│
│  │                                                                      ││
│  │  MTR-2026-0138                                        OPEN          ││
│  │  Sarah Johnson — Spouse Visa                                        ││
│  │  —  ·  1 applicant  ·  Created 5 days ago                           ││
│  │  Advisor: James Smith  ·  Caseworker: Amy Chen                      ││
│  │  📋 12/18 checklist items complete                                   ││
│  │                                                                      ││
│  ├──────────────────────────────────────────────────────────────────────┤│
│  │                                                                      ││
│  │  MTR-2026-0135                                        OPEN          ││
│  │  Raj Patel — Global Talent                                          ││
│  │  —  ·  1 applicant  ·  Created 2 weeks ago                          ││
│  │  Advisor: James Smith  ·  Caseworker: Amy Chen                      ││
│  │  📋 8/15 checklist items complete                                    ││
│  │                                                                      ││
│  └──────────────────────────────────────────────────────────────────────┘│
└──────────────────────────────────────────────────────────────────────────┘
```

**列表项信息层级**：
1. **第一行**: 编号 + 状态 badge + 🤖 标记（如果是 agent 创建的）
2. **第二行**: 主申请人姓名 + 移民路线
3. **第三行**: Sponsor + 申请人数量 + 创建时间
4. **第四行**: Advisor + Caseworker
5. **第五行**: 进度指示（checklist）或告警（需要操作）

**状态 badge 颜色**：

| 状态 | 样式 | 含义 |
|---|---|---|
| `DRAFT` | 浅蓝描边 | Agent 创建的草稿，等待律师审阅和补充 |
| `OPEN` | 绿色填充 | 正式开案，工作进行中 |
| `ON_HOLD` | 黄色填充 | 暂停（等待客户回复/外部流程） |
| `CLOSED` | 灰色填充 | 已结案 |
| `ARCHIVED` | 深灰色填充 | 已归档 |

**🤖 Agent 标记**：仅在 agent 创建的 Draft Matter 上显示，让律师一眼区分手动创建和 agent 创建的 matter。

### 4.2 空状态

```
┌──────────────────────────────────────────────────────────────────────────┐
│  Matters                                              [+ New Matter]     │
│                                                                          │
│                                                                          │
│                         ┌─────────┐                                      │
│                         │  📁  +  │                                      │
│                         └─────────┘                                      │
│                                                                          │
│                      No matters yet                                      │
│                                                                          │
│          Matters are created when enquiries are escalated                 │
│          by the intake agent, or you can create one manually.            │
│                                                                          │
│                      [+ New Matter]                                      │
│                                                                          │
└──────────────────────────────────────────────────────────────────────────┘
```

**设计决策**：空状态文案强调 agent-first 路径（"enquiries are escalated"），手动创建作为备选。

---

## 5. Matter 手动创建流程（+ New Matter）

替代当前的 "Create a New Case" modal。简化字段，对齐 E02 Domain Model。

### 5.1 Step 1: Basic Information

```
┌──────────────────────────────────────────────────────────────┐
│                                                    [✕]       │
│  New Matter                                                  │
│                                                              │
│  Immigration route                                           │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 🌐  Select a route...                           [▾]  │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  Primary applicant                                           │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 👤  Search or enter name...                          │   │
│  └──────────────────────────────────────────────────────┘   │
│  ↳ 搜索已有 Person 记录，如没有则输入姓名自动创建             │
│                                                              │
│  Reference number (optional)                                 │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ #   Enter reference number...                        │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  ── Team Assignment ──────────────────────────────────────   │
│                                                              │
│  Advisor                          Caseworker                 │
│  ┌────────────────────────┐      ┌────────────────────────┐ │
│  │ 👤 Select advisor [▾]  │      │ 👤 Select caseworker[▾]│ │
│  └────────────────────────┘      └────────────────────────┘ │
│                                                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │                    Create Matter                      │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

**与当前 "Create a New Case" 的对比**：

| 当前 | 新设计 | 理由 |
|---|---|---|
| Case Notes upload (required) | 移除 | 文档上传移到 Matter 详情页，不在创建时强制 |
| Passport upload (required) | 移除 | 同上；Agent 会在后续提示需要什么文档 |
| Visa type dropdown | → Immigration route | 更准确的术语 |
| Reference number | 保留，改为 optional | 有些 case 在创建时没有 reference |
| Advisor | 保留 | 团队分配是人类决策 |
| Assistant | → Caseworker | 更准确的术语（匹配 E02 Party 角色） |

**关键简化**：
- 去掉文档上传 — 这是 Phase 1 最重要的 UI 改变。创建 Matter 应该极快（10 秒），文档收集是后续工作。
- Primary applicant 使用 **搜索优先** 的输入框 — 输入时搜索已有 Person 记录（agent 可能已经创建过），搜索不到则创建新 Person。

---

## 6. Matter Detail（Matter 详情视图）

### 6.1 布局结构

```
┌──────────────────────────────────────────────────────────────────────────┐
│  ← Matters    MTR-2026-0142                            DRAFT  🤖        │
│                                                                          │
│  Zhang Wei — Skilled Worker                                              │
│  TechCorp Ltd                                                            │
│                                                                          │
│  ┌─ Tabs ──────────────────────────────────────────────────────────────┐ │
│  │  Overview  │  Applications (3)  │  Documents  │  Timeline           │ │
│  └─────────────────────────────────────────────────────────────────────┘ │
│                                                                          │
│  ┌─ Main Content (65%) ───────────────┐  ┌─ Agent Panel (35%) ────────┐│
│  │                                     │  │                            ││
│  │  ┌─ Parties ──────────────────┐    │  │  🤖 Agent Summary          ││
│  │  │                            │    │  │                            ││
│  │  │  PRIMARY APPLICANT         │    │  │  Created from ENQ-001      ││
│  │  │  Zhang Wei     🇨🇳         │    │  │  Screening: All 4 criteria ││
│  │  │  zhang.wei@email.com       │    │  │  passed ✅                  ││
│  │  │                            │    │  │                            ││
│  │  │  SPONSOR                   │    │  │  ─ ─ ─ ─ ─ ─ ─ ─ ─ ─     ││
│  │  │  TechCorp Ltd 🏢           │    │  │                            ││
│  │  │                            │    │  │  Suggested next steps:     ││
│  │  │  DEPENDANTS                │    │  │                            ││
│  │  │  Wife (name TBC)           │    │  │  1. Assign advisor &       ││
│  │  │  Daughter (name TBC)       │    │  │     caseworker             ││
│  │  │                            │    │  │  2. Schedule consultation  ││
│  │  │  ADVISOR         —         │    │  │     with Zhang Wei         ││
│  │  │  CASEWORKER      —         │    │  │  3. Request passport       ││
│  │  │                            │    │  │     copies for all 3       ││
│  │  └────────────────────────────┘    │  │     applicants             ││
│  │                                     │  │  4. Obtain Certificate    ││
│  │  ┌─ Key Facts ────────────────┐    │  │     of Sponsorship from   ││
│  │  │                            │    │  │     TechCorp              ││
│  │  │  Nationality    Chinese    │    │  │                            ││
│  │  │  Salary         £45,000    │    │  │  ─ ─ ─ ─ ─ ─ ─ ─ ─ ─     ││
│  │  │  Employer       TechCorp   │    │  │                            ││
│  │  │  Route          Skilled    │    │  │  Preliminary Facts         ││
│  │  │                 Worker     │    │  │  ⚠ Low confidence —        ││
│  │  │                            │    │  │  verify in consultation    ││
│  │  │  ⚠ All facts are           │    │  │                            ││
│  │  │    preliminary (low        │    │  │  Source: ENQ-001           ││
│  │  │    confidence)             │    │  │  Extracted: 1 Apr 2026     ││
│  │  │                            │    │  │                            ││
│  │  └────────────────────────────┘    │  │                            ││
│  │                                     │  │                            ││
│  └─────────────────────────────────────┘  └────────────────────────────┘│
│                                                                          │
│  ┌──────────────────────────────────────────────────────────────────────┐│
│  │  [Open Matter]                                   [Archive]           ││
│  │   ▲ 将 DRAFT 转为 OPEN                            ▲ 归档/放弃        ││
│  └──────────────────────────────────────────────────────────────────────┘│
└──────────────────────────────────────────────────────────────────────────┘
```

### 6.2 Tab 内容说明

**Overview（默认）**：
- Parties 卡片 — 参与人员和角色（对应 E02 MatterParty）
- Key Facts 卡片 — agent 提取的关键事实（对应 E03 Fact）
- Agent Panel — agent 的筛选摘要和建议下一步

**Applications**：
- 每个 Application 一张卡片，显示申请人、visa route、状态
- 如果是 Draft Matter，Applications 可能还是空的或 agent 预填的

**Documents**：
- drag-and-drop 上传区
- 已上传文档列表，按 Party 分组
- Agent 会标注"还需要什么文档"（基于 Checklist）

**Timeline**：
- 完整审计日志：谁做了什么、什么时候
- 包括 agent 动作和人类动作
- 关联的 communication thread

### 6.3 Agent Panel 设计原则

Agent Panel 是 Phase 1 的核心创新。它不是聊天窗口，而是**结构化的 agent 状态面板**。

```
┌─ Agent Panel ────────────────────────┐
│                                       │
│  🤖 Agent Summary                     │
│  ─────────────────                    │
│  Structured summary of agent's        │
│  work on this matter.                 │
│                                       │
│  Source                               │
│  Shows where this matter came from    │
│  (enquiry, manual, referral).         │
│                                       │
│  Suggested Actions                    │
│  Numbered list of what needs to       │
│  happen next, based on agent          │
│  analysis.                            │
│                                       │
│  Extracted Facts                      │
│  Facts the agent found, with          │
│  confidence levels.                   │
│                                       │
│  ⚠ Discrepancies                      │
│  If agent found conflicting info,     │
│  highlighted here for review.         │
│                                       │
│  ─────────────────                    │
│  [View full screening report]         │
│                                       │
└───────────────────────────────────────┘
```

**为什么不是聊天窗口**：
- Phase 1 的 agent 是后台处理，不是实时对话
- 律师需要结构化信息（facts、actions、status），不是对话式交互
- 聊天窗口适合 C2C（申请人端），不适合 B2B（律所端）
- Phase 2+ 可以增加对话能力

---

## 7. 完整用户流程

### 7.1 Agent Intake Flow（主路径）

```
Enquiry 到达（email/WhatsApp/web form）
  │
  ▼
Inbox 中出现新条目（状态：SCREENING）
  │
  ▼
Agent 自动筛选（后台运行）
  │
  ├── REJECT → 律师在 Inbox 看到已拒绝的条目
  │              可以 override 如果不同意
  │
  ├── CLARIFY → Agent 发送澄清请求
  │              等待回复
  │              回复后 re-screen
  │
  └── ESCALATE → Inbox 中标记 "Needs Review"
                  │
                  ▼
                律师点击查看 Enquiry 详情
                  │
                  ▼
                审阅 agent 的筛选结果和初步 facts
                  │
                  ├── [Create Matter] → 确认 agent 预填信息
                  │                      选择 Advisor/Caseworker
                  │                      创建 Draft Matter
                  │                      │
                  │                      ▼
                  │                    Matter 出现在 Matters 列表
                  │                    状态：DRAFT 🤖
                  │                      │
                  │                      ▼
                  │                    律师补充信息、安排 consultation
                  │                    将 Matter 从 DRAFT 改为 OPEN
                  │
                  ├── [Reject] → 律师否决 agent 的建议
                  │               记录拒绝原因
                  │
                  └── [Request Info] → 律师手动发送追加问题
```

### 7.2 Manual Creation Flow（备选路径）

```
律师点击 [+ New Matter]
  │
  ▼
填写：Immigration route, Primary applicant, Reference, Advisor, Caseworker
  │
  ▼
Matter 创建，状态：OPEN（直接跳过 DRAFT，因为是人类决策）
  │
  ▼
在 Matter 详情页上传文档、添加信息
```

---

## 8. 交互细节

### 8.1 Inbox Badge（导航栏数字）

```
Inbox  12  ← 只计算需要人类操作的 enquiries
            = ESCALATED (needs review)
            + AWAITING_CLARIFICATION (超过 7 天的)
            不包括 SCREENING（agent 在处理）
            不包括 REJECTED/EXPIRED（已处理）
```

### 8.2 Enquiry → Matter 关联

创建 Matter 后：
- Enquiry 状态保持 `ESCALATED`，但标注 "→ MTR-2026-0142"
- Matter 详情页显示 "Source: ENQ-001" 链接
- 双向可导航

### 8.3 Draft Matter 提示

Draft Matter 在详情页顶部显示黄色提示条：

```
┌──────────────────────────────────────────────────────────────────┐
│ ⚠ This matter was created by the intake agent from ENQ-001.     │
│   All information is preliminary and needs verification.         │
│   [Assign Advisor & Open]                           [Dismiss]   │
└──────────────────────────────────────────────────────────────────┘
```

### 8.4 Person 搜索行为（创建 Matter 时）

```
用户输入 "Zhang"
  │
  ▼
┌──────────────────────────────────────┐
│ 👤 Zhang Wei                         │  ← 已有记录（agent 创建的）
│    Chinese · zhang.wei@email.com     │
│    From ENQ-001                      │
├──────────────────────────────────────┤
│ 👤 Zhang Li                          │  ← 已有记录
│    Chinese · zhang.li@email.com      │
├──────────────────────────────────────┤
│ + Create new person "Zhang"          │  ← 创建新记录
└──────────────────────────────────────┘
```

---

## 9. 状态机总结

### Enquiry 状态

```
received → pending_consent → pending_screening → ┬→ escalated
                                                  ├→ awaiting_clarification → pending_screening (loop)
                                                  ├→ rejected
                                                  └→ expired (deadline passed)
```

### Matter 状态

```
DRAFT → OPEN → ┬→ ON_HOLD → OPEN (可恢复)
                ├→ CLOSED
                └→ ARCHIVED

手动创建的 Matter 跳过 DRAFT，直接 OPEN。
Agent 创建的 Matter 始终从 DRAFT 开始。
```

---

## 10. 设计系统扩展

基于现有截图中的设计语言，需要新增的组件：

| 组件 | 用途 |
|---|---|
| **StatusBadge** | DRAFT / OPEN / ESCALATED 等状态标签（颜色编码） |
| **EnquiryCard** | Inbox 列表中的 enquiry 条目 |
| **MatterCard** | Matters 列表中的 matter 条目 |
| **AgentPanel** | Matter 详情页右侧的 agent 信息面板 |
| **PersonSearch** | 带搜索和自动补全的 person 选择器 |
| **ConversationThread** | 对话线程组件（用于 Enquiry 详情） |
| **ScreeningCriteria** | 4 项筛选标准的结果展示 |
| **FactList** | Preliminary facts 的只读列表 |
| **DraftBanner** | Draft Matter 顶部的黄色提示条 |
| **ChannelIcon** | 📧/💬/🌐 渠道指示器 |
