# E06 Application Risk Agent — Story 索引指南

> Epic #819: Application Risk Agent
> 12 个 Story (#820–#831，无 US11)
> 核心能力：基于已有事实评估申请风险、分类分级、律师审核、filing 门控

---

## 这个 Epic 做什么 vs 不做什么

| 做 | 不做 |
|----|------|
| 分析系统**已知的事实**是否存在风险 | 标记**缺失的信息**（那是 E05 Checklist 的事） |
| 工资 £32,000 但要求 £38,700 → 标记差距 | 还没上传工资单 → 不管（E05 管） |
| 非结构化内容里发现潜在风险信号 | 事实提取本身（那是 E03 的事） |

---

## 快速查找

**我想了解…** → **去看这个 Story**

### 风险识别

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 系统怎么自动评估已有事实的风险？ | US01 | [#820](https://github.com/cosxai/pm-xeni/issues/820) |
| 风险有哪些类型？怎么分级（Critical/Significant/Advisory）？ | US02 | [#821](https://github.com/cosxai/pm-xeni/issues/821) |
| 非结构化内容（邮件、笔记）里的风险信号怎么识别？ | US13 | [#831](https://github.com/cosxai/pm-xeni/issues/831) |
| 基于 Provisional 事实的风险怎么标注？ | US10 | [#829](https://github.com/cosxai/pm-xeni/issues/829) |

### 风险展示

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 风险汇总视图长什么样？ | US03 | [#822](https://github.com/cosxai/pm-xeni/issues/822) |
| 按严重程度的风险计数摘要？ | US08 | [#827](https://github.com/cosxai/pm-xeni/issues/827) |
| 每个风险的建议处理方案？ | US04 | [#823](https://github.com/cosxai/pm-xeni/issues/823) |
| Critical/Significant 风险的通知机制？ | US07 | [#826](https://github.com/cosxai/pm-xeni/issues/826) |

### 律师处理

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 律师怎么处理风险？（Resolve/Accept/Dismiss） | US05 | [#824](https://github.com/cosxai/pm-xeni/issues/824) |
| 风险评估结果能不能直接给客户看？ | US12 | [#830](https://github.com/cosxai/pm-xeni/issues/830) |

### Filing 门控

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 有未处理风险能不能提交申请？ | US09 | [#828](https://github.com/cosxai/pm-xeni/issues/828) |

### 持续更新

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 事实变了风险怎么自动重新评估？ | US06 | [#825](https://github.com/cosxai/pm-xeni/issues/825) |
| Provisional 事实确认后风险记录怎么更新？ | US10 | [#829](https://github.com/cosxai/pm-xeni/issues/829) |

---

## 按主题索引

### 如果你在做风险评估引擎

核心看这 4 个：
- **US01 [#820]** — 将 OR/Provisional 事实与签证路线要求对比，识别差距（如工资低于阈值）
- **US02 [#821]** — 7 种风险类型 + 3 级严重程度的分类逻辑
- **US06 [#825]** — 重新评估的触发条件（事实确认、冲突解决、证据更新、新 Application、新非结构化内容）
- **US13 [#831]** — 非结构化内容的风险信号扫描（依赖 E03-US21 的 unstructured notes）

### 如果你在做律师工作台 / 风险审核界面

核心看这 5 个：
- **US03 [#822]** — 按类型和严重程度分组的风险汇总视图
- **US08 [#827]** — 风险计数摘要（Critical x个、Significant x个、Advisory x个，不给主观标签）
- **US04 [#823]** — 每个风险的建议处理方案（明确标注是建议不是指令）
- **US05 [#824]** — 处理流程：Resolved / Accepted / Dismissed / Superseded（前三个律师操作，最后一个系统自动）
- **US07 [#826]** — Critical/Significant 风险的实时通知

### 如果你在做提交流程 / Filing 门控

核心看这 2 个：
- **US09 [#828]** — 硬门控：有 Open 风险就不能提交，系统级强制（不是流程建议）
- **US12 [#830]** — 监管护栏：风险评估结果不能在律师审核前给客户看

### 如果你在做与 E03/E05 的集成

- E03（Fact Extraction）→ 提取事实 → E06 拿来评估
- E03-US21（Unstructured Notes）→ E06-**US13** 扫描风险信号
- E05（Checklist）→ checklist 状态变化 → E06-**US06** 触发重新评估
- E05 管"缺什么"，E06 管"有的东西有没有问题"

---

## 核心概念速查

### 7 种风险类型

| 类型 | 含义 | 举例 |
|------|------|------|
| **Requirement Threshold Not Met** | 已知事实值未达到要求阈值 | 工资 £32,000，要求 £38,700 |
| **Factual Uncertainty** | 事实存在但质量为 Provisional | 工资来自客户口述，未经文档验证 |
| **Evidentiary Weakness** | 证据存在但不足以证明要求 | 只有一份银行流水，要求连续 6 个月 |
| **Regulatory Risk** | 已知事实引发合规问题 | 申请人有被拒签历史 |
| **Timing Risk** | 时间节点/截止日期/顺序问题 | 签证 28 天后过期，但申请还没准备好 |
| **Discretionary Risk** | 需要签证官自由裁量，结果不确定 | 在英时间刚好在居住要求边界 |
| **Unstructured Risk Signal** | 非结构化内容中发现的潜在风险 | 客户邮件提到"之前被拒过一次" |

### 3 级严重程度

| 级别 | 含义 |
|------|------|
| **Critical** | 很可能导致申请被拒 |
| **Significant** | 需要律师关注和策略调整 |
| **Advisory** | 值得知道但不太可能影响结果 |

### 风险的 4 种终态

| 状态 | 谁操作 | 含义 |
|------|--------|------|
| **Resolved** | 律师 | 问题已解决（补了材料、改了事实） |
| **Accepted** | 律师 | 承认是风险但决定继续申请（记录理由） |
| **Dismissed** | 律师 | 系统判断错了，这不是真正的风险（记录理由） |
| **Superseded** | 系统 | 事实变了，旧风险被新评估结果替代 |

### 依赖关系

```
签证路线知识库（前置依赖，尚未建设）
  │ 每条路线的要求、阈值、条件
  │
  ▼
E03 Fact Extraction → 提供结构化事实
E03-US21 Unstructured Notes → 提供非结构化内容
E05 Checklist → 提供完整度信号（触发评估时机）
  │
  ▼
E06 Risk Agent
  │ 评估已知事实 vs 要求
  │ 产出分类分级的风险记录
  │
  ▼
Filing 门控 (US09)
  所有风险必须处理后才能提交
```

**关键前置依赖**：签证路线要求知识库（Visa Route Requirement Knowledge Base）——没有它，Risk Agent 没东西可以评估。Epic 描述中明确说了这是一个需要单独建设的 Epic。

---

## Story 一览表

| # | Story | 核心内容 | 所属能力 |
|---|-------|---------|---------|
| US01 | [#820](https://github.com/cosxai/pm-xeni/issues/820) | 自动评估已有事实 vs 签证要求 | 风险识别 |
| US02 | [#821](https://github.com/cosxai/pm-xeni/issues/821) | 7 种风险类型 + 3 级严重程度分类 | 风险识别 |
| US03 | [#822](https://github.com/cosxai/pm-xeni/issues/822) | 按类型和严重程度分组的风险汇总 | 风险展示 |
| US04 | [#823](https://github.com/cosxai/pm-xeni/issues/823) | 每个风险的建议处理方案 | 风险展示 |
| US05 | [#824](https://github.com/cosxai/pm-xeni/issues/824) | 律师处理风险（Resolve/Accept/Dismiss）+ 审计 | 律师处理 |
| US06 | [#825](https://github.com/cosxai/pm-xeni/issues/825) | 事实变化时自动重新评估 | 持续更新 |
| US07 | [#826](https://github.com/cosxai/pm-xeni/issues/826) | Critical/Significant 风险实时通知 | 风险展示 |
| US08 | [#827](https://github.com/cosxai/pm-xeni/issues/827) | 按严重程度的风险计数摘要 | 风险展示 |
| US09 | [#828](https://github.com/cosxai/pm-xeni/issues/828) | Filing 硬门控：Open 风险 = 不能提交 | Filing 门控 |
| US10 | [#829](https://github.com/cosxai/pm-xeni/issues/829) | Provisional 事实的风险标注与联动 | 持续更新 |
| US12 | [#830](https://github.com/cosxai/pm-xeni/issues/830) | 监管护栏：律师审核前不能给客户看 | Filing 门控 |
| US13 | [#831](https://github.com/cosxai/pm-xeni/issues/831) | 非结构化内容中的风险信号识别 | 风险识别 |
