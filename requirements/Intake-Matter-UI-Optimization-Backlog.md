# Intake & Matter UI 优化项 Backlog

> 基于 requirements/ 需求文档对标分析，P0 项已实施，以下为 P1-P3 待审核优化项。

---

## P1 — Agent Panel（体现 agent-native 核心）

### 4. Matter 详情页 Agent Panel

**现状：** Properties Sidebar 只展示静态属性（状态、日期、角色）
**目标：** 在 Matter 详情页右侧增加独立的 Agent Summary Panel

**功能：**
- 🤖 来源标识："Created from ENQ-001"（可点击跳转回 enquiry）
- Screening 状态摘要："All 4 criteria passed ✅"
- **Agent 建议的下一步操作**（编号列表），例如：
  1. Assign advisor & caseworker
  2. Schedule consultation with Zhang Wei
  3. Request passport copies for all 3 applicants
  4. Obtain Certificate of Sponsorship from TechCorp
- Preliminary Facts 展示（标注 "⚠ Low confidence — verify in consultation"）
- 链接到完整 screening report

**交互：** Agent Panel 仅在 agent 创建的 Matter（DRAFT 来源）上显示。手动创建的 Matter 不显示。

### 5. Inbox Tab 标签重构

**现状：** `All | Pending | Clarifying | Overdue`
**目标：** 改为匹配律师心智模型：`All | Needs Review | Awaiting Reply | Done`

**映射：**
- Needs Review = `escalated` 状态
- Awaiting Reply = `awaiting_clarification` 状态
- Done = `rejected` + `expired` + 已转换的 enquiry

### 6. Vulnerability Indicators Section

**现状：** 完全缺失
**目标：** Enquiry 详情中增加独立的 Vulnerability Indicators 区块

**功能：**
- Agent 检测的脆弱性标记：prior_refusal, deportation, asylum, trafficking, domestic_abuse, mental_health, minor, litigation
- 如果检测到：红色警告 banner + 具体标记列表
- 如果未检测到：灰色提示 "No vulnerability indicators detected"
- 标记存在时影响 agent 行为：不能自动 reject，必须 escalate

---

## P2 — 流程完善

### 7. Clarification 截止日期 + 计数器

**现状：** `requestClarification()` 只改状态，无截止日期
**目标：** 完善 clarification 工作流

**功能：**
- Enquiry 数据增加 `clarificationDeadline`（默认 14 天后）和 `clarificationCount`（已澄清次数）
- UI 展示："Awaiting response by: 2026-04-14"（2/10 clarifications used）
- 超过截止日期自动标记 `expired`
- 客户回复后触发 agent 重新筛选

### 8. Consent 流程 UI

**现状：** 完全缺失
**目标：** 展示客户同意隐私披露的状态

**功能：**
- Enquiry 新增 `consentRecordedAt` 和 `consentVersion` 字段
- Enquiry 详情中展示 consent 状态 badge
- 未同意的 enquiry 显示 "⏳ Awaiting consent" 且不能进入 screening
- consent 状态变更记录在 timeline 中

### 9. Person Search / Match UI

**现状：** CreateMatterModal 只有简单文本输入
**目标：** 创建 Matter 时搜索匹配已有 Person 记录

**功能：**
- 输入 applicant name 时弹出搜索下拉
- 候选匹配展示：名字、来源（"From ENQ-001"）、历史案件数
- "Create new person" 选项
- 选择已有 Person 自动关联，预填已有 facts

### 10. Matter 详情页新增 Documents + Timeline Tabs

**现状：** 只有 Overview 和 Applications 两个 tab
**目标：** 增加 Documents 和 Timeline

**Documents Tab：**
- Matter 级别的文档管理（非 Application 级别）
- 文档分类列表（按 Party 角色或文档类型分组）
- 上传、预览、删除操作

**Timeline Tab：**
- 完整的活动历史记录
- 事件类型：创建、状态变更、文档上传、Party 变更、agent 操作
- 每条记录显示：时间、操作者（user / agent）、操作内容

---

## P3 — M3 架构预留

### 11. Fact Provenance 层升级

**现状：** ExtractedFact 只有 `label, value, confidence, source`
**目标：** 升级为完整的 FactRecord 模型

**变更：**
- 增加 `sourceDocumentId`, `sourcePage`, `sourceLocation`
- `confidence` 从 enum 改为 0-1 数值
- 增加 `extractionMethod` (VISION_OCR / MRZ / MANUAL / PERSON_REUSE)
- 增加 `validFrom` / `validTo`（有效期追踪）
- 增加 `assertedBy`（谁提取的）

**UI 影响：**
- Profile 字段旁增加 🔍 图标
- 点击弹出 Provenance Panel 展示来源详情
- 冲突检测：同一字段多个来源值不同时展示冲突 UI

### 12. Checklist 2.0 挂载到 Application

**现状：** Checklist 在 case-detail 模块中，与 matter/application 无关联
**目标：** 将 RequirementTemplate 驱动的 Checklist 挂载到每个 Application

**架构变更：**
- Application 增加 `checklistItems[]` 字段
- 每个 ChecklistItem 对应一个 RequirementItem
- 状态流：`PENDING → EVIDENCE_AVAILABLE → AI_SATISFIED → HUMAN_CONFIRMED`
- "Missing Materials List" 生成功能

---

## 参考文档

- `requirements/Enquiry-Matter-UI-Design.md`
- `requirements/Agent-Native-UI-Strategy-整合版.md`
- `requirements/E01-Intake-Agent-Implementation-Plan.md`
- `requirements/Immigration OS — 产品设计文档.md`
