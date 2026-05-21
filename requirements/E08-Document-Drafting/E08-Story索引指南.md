# E08 Document Drafting Agent — Story 索引指南

> Epic #857: Document Drafting Agent
> 8 个 Story (#858–#865)
> 核心能力：模板管理 + 自动起草 + 律师审核 + 完整审计链

---

## 快速查找

**我想了解…** → **去看这个 Story**

### 模板管理

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 文档模板怎么版本控制和审批？ | US01 | [#858](https://github.com/cosxai/pm-xeni/issues/858) |
| 模板怎么按文档类型和签证路线分类？ | US02 | [#859](https://github.com/cosxai/pm-xeni/issues/859) |

### 自动起草

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 系统怎么从模板和案件数据自动起草文档？ | US03 | [#860](https://github.com/cosxai/pm-xeni/issues/860) |
| 无法填充的字段怎么标识和报告？ | US04 | [#861](https://github.com/cosxai/pm-xeni/issues/861) |
| Client Care Letter 怎么包含费用安排信息？ | US05 | [#862](https://github.com/cosxai/pm-xeni/issues/862) |
| Representations 怎么包含 Application Risk 信息？ | US06 | [#863](https://github.com/cosxai/pm-xeni/issues/863) |

### 审核与审计

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 律师怎么审核和批准起草的文档？ | US07 | [#864](https://github.com/cosxai/pm-xeni/issues/864) |
| 文档起草的审计记录包含什么？ | US08 | [#865](https://github.com/cosxai/pm-xeni/issues/865) |

---

## 按主题索引

### 如果你在做模板管理系统

核心看这 2 个：
- **US01 [#858]** — 版本控制（多版本保存、审批跟踪、生效日期范围、只有一个当前版本、起草时自动选择当前版本）
- **US02 [#859]** — 分类体系（按文档类型分类、可选按签证路线分类、自动选择合适模板、有路线特定模板优先，没有就用通用模板）

### 如果你在做文档起草引擎

核心看这 4 个：
- **US03 [#860]** — 起草流程（选择正确模板 → 填充 Party 详情 → 填充已验证事实 → 只用 Operationally Reliable 级事实）
- **US04 [#861]** — 缺口识别（无法填充的字段标记 → 解释原因 → 缺口摘要 → 区分无数据 vs 质量不够 → 律师可直接处理缺口）
- **US05 [#862]** — Client Care Letter 特殊处理（费用基础、预估成本、付款条件、第三方费用）
- **US06 [#863]** — Representations 特殊处理（包含已接受的 Application Risk + 律师推理、开放未审核的 Risk 标记为需要注意、已驳回的 Risk 不包含）

### 如果你在做律师工作台 / 审核界面

核心看这 2 个：
- **US07 [#864]** — 审核工作流（律师可编辑、解决缺口、正式批准 → 可退回重新准备并记录原因 → 只有批准的文档可以发给客户 → 通过 E07 统一审核队列露出）
- **US08 [#865]** — 审计要求（使用的模板版本 + 数据来源 + 识别的缺口 + 完整审核批准链 → 永久不可更改记录 → 授权用户可查看）

### 如果你在做数据集成

**依赖的其他 Epic**：
- **E02** — Party 详情来源（姓名、地址、角色、关系）
- **E03** — 事实来源（只用 Operationally Reliable 级事实填充，Provisional/Unreliable 标记为缺口）
- **E06** — Application Risk 信息（用于 Representations）
- **E07** — 统一审核队列（文档审批进入统一队列）

**尚未定义的依赖**：
- **费用安排数据** — Client Care Letter 需要费用基础、预估成本、付款条件等，但这些数据的来源在现有 Epic 中未定义

---

## 三类文档的不同处理

| 文档类型 | 数据来源 | 特殊处理 | 典型内容 |
|---------|---------|---------|---------|
| **Client Care Letter** | Party 详情 + 费用安排 | 包含费用基础、预估成本、付款条件（US05） | 委托条款、服务范围、费用说明 |
| **Covering Letter** | Party 详情 + Application 信息 | 标准模板填充 | 提交信、说明申请类型和背景 |
| **Representations** | Party 详情 + Application Risk 记录 | 包含已接受的风险和律师推理（US06） | 申请论证、风险应对、法律分析 |

---

## 质量门控：只有 OR 级事实能进文档

```
事实质量等级在文档起草中的处理：

Operationally Reliable  → 正常填充到文档字段
Provisionally Usable    → 标记为缺口，需律师确认
Unreliable              → 标记为缺口，视同无数据
Missing                 → 标记为缺口
```

这确保了客户收到的文档中的所有事实都是已验证的，避免了未确认信息的外泄。

---

## 文档生命周期

```
需要起草文档
  │
  ▼
选择模板 (US01, US02)
  │ 根据文档类型 + 签证路线
  │ 选择当前批准版本
  │
  ▼
自动起草 (US03)
  │ 填充 Party 详情
  │ 填充 OR 级事实
  │ 特殊处理：
  │   ├── Client Care → 费用信息 (US05)
  │   └── Representations → Risk 信息 (US06)
  │
  ▼
缺口识别 (US04)
  │ 无法填充的字段标记
  │ 生成缺口摘要报告
  │ 区分原因（无数据 vs 质量不够）
  │
  ▼
律师审核 (US07)
  │ 通过 E07 统一审核队列
  │ 律师可：
  │   ├── 编辑内容
  │   ├── 解决缺口
  │   ├── 正式批准
  │   └── 退回重新准备
  │
  ▼
审计记录 (US08)
  │ 模板版本 + 数据来源
  │ 缺口识别 + 解决方式
  │ 审核批准链
  │ 永久不可更改
  │
  ▼
批准后可发给客户
```

---

## Story 一览表

| # | Story | 核心内容 | 所属能力 |
|---|-------|---------|---------|
| US01 | [#858](https://github.com/cosxai/pm-xeni/issues/858) | 模板版本控制和审批跟踪 | 模板管理 |
| US02 | [#859](https://github.com/cosxai/pm-xeni/issues/859) | 模板按文档类型和路线分类 | 模板管理 |
| US03 | [#860](https://github.com/cosxai/pm-xeni/issues/860) | 从模板和案件数据自动起草 | 自动起草 |
| US04 | [#861](https://github.com/cosxai/pm-xeni/issues/861) | 缺口识别和报告 | 自动起草 |
| US05 | [#862](https://github.com/cosxai/pm-xeni/issues/862) | Client Care Letter 费用信息集成 | 自动起草 |
| US06 | [#863](https://github.com/cosxai/pm-xeni/issues/863) | Representations 风险信息集成 | 自动起草 |
| US07 | [#864](https://github.com/cosxai/pm-xeni/issues/864) | 律师审核和批准工作流 | 审核审计 |
| US08 | [#865](https://github.com/cosxai/pm-xeni/issues/865) | 完整文档起草审计记录 | 审核审计 |