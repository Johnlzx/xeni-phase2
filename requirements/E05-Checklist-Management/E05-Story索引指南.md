# E05 Checklist Management — Story 索引指南

> Epic #808: Checklist Management
> 10 个 Story (#809–#818)
> 核心能力：需求追踪、完整性评估、动态重算、表单字段级差距视图

---

## 快速查找

**我想了解…** → **去看这个 Story**

### Checklist 创建与初始化

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 新 Application 创建时 checklist 怎么自动生成？ | US01 | [#809](https://github.com/cosxai/pm-xeni/issues/809) |
| 回头客的 checklist 怎么用历史材料预填？ | US05 | [#813](https://github.com/cosxai/pm-xeni/issues/813) |

### 实时状态追踪

| 我想知道 | Story | 链接 |
|---------|-------|------|
| Checklist 怎么跟随证据收集和质量评估实时更新？ | US02 | [#810](https://github.com/cosxai/pm-xeni/issues/810) |
| 完整度指标怎么计算？Provisional 算不算完成？ | US02 | [#810](https://github.com/cosxai/pm-xeni/issues/810) |
| 超期未完成的项怎么标记？ | US03 | [#811](https://github.com/cosxai/pm-xeni/issues/811) |
| 证据过期或即将过期怎么提醒？ | US06 | [#814](https://github.com/cosxai/pm-xeni/issues/814) |

### 就绪评估

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 系统怎么判断一个 Application 可以开始填表了？ | US04 | [#812](https://github.com/cosxai/pm-xeni/issues/812) |
| 就绪信号是自动触发还是需要律师确认？ | US04 | [#812](https://github.com/cosxai/pm-xeni/issues/812) |
| 哪些事实差距在阻塞就绪？ | US04 | [#812](https://github.com/cosxai/pm-xeni/issues/812) |

### 动态变化

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 签证类型/路线变了 checklist 怎么调整？ | US07 | [#815](https://github.com/cosxai/pm-xeni/issues/815) |
| 条件性需求（不确定是否适用）怎么处理？ | US08 | [#816](https://github.com/cosxai/pm-xeni/issues/816) |
| 新事实出现后 checklist 怎么自动重算？ | US09 | [#817](https://github.com/cosxai/pm-xeni/issues/817) |

### 表单字段级视图

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 怎么看到表单每个字段还缺什么事实？ | US10 | [#818](https://github.com/cosxai/pm-xeni/issues/818) |
| 字段级的质量等级怎么展示？ | US10 | [#818](https://github.com/cosxai/pm-xeni/issues/818) |

---

## 按主题索引

### 如果你在做 Checklist 引擎 / 后端逻辑

核心看这 4 个：
- **US01 [#809]** — 根据签证类型和路线从模板自动生成 checklist
- **US08 [#816]** — 条件性需求的处理（无法判定时挂起，等事实明确后重新评估）
- **US09 [#817]** — 事实库变化时动态重算（新增/移除/替换需求项，通知律师）
- **US07 [#815]** — 路线变更时的 checklist 修订（差异报告 + 律师确认后才生效）

### 如果你在做律师工作台 / Dashboard

核心看这 4 个：
- **US02 [#810]** — 实时完整度指标（总项数、已验证、Provisional、缺失、超期、完成百分比）
- **US03 [#811]** — 超期标记（可按需求类型和 Matter 优先级配置阈值）
- **US04 [#812]** — 就绪信号（所有必填项满足 + 所有表单字段有 OR 级事实 → 推荐进入填表阶段，律师确认）
- **US10 [#818]** — 表单字段级差距视图（逐字段看有没有对应事实、什么质量等级）

### 如果你在做客户沟通 / 催件功能

核心看这 3 个：
- **US03 [#811]** — 超期项可用于触发催件动作
- **US06 [#814]** — 证据即将过期提醒（老客户历史材料可能快过期了）
- **US10 [#818]** — 字段级缺口视图告诉你具体还差什么，方便生成催件清单

### 如果你在做回头客 / 复购体验

核心看这 2 个：
- **US05 [#813]** — 识别回头客，用历史 Matter 的证据和事实预填 checklist（律师确认后才正式关联）
- **US06 [#814]** — 历史材料的过期检测（已过期的不预填，即将过期的标记警告）

### 如果你在做 E03（Fact Extraction）的下游集成

E03 和 E05 的联动点：
- E03 提取完事实 → **US02 [#810]** checklist 实时更新
- E03 质量等级变化 → **US02 [#810]** checklist 状态跟随变化
- E03 新事实改变条件 → **US09 [#817]** checklist 动态重算
- E03 证据过期 → **US06 [#814]** checklist 标记过期

---

## Checklist Item 的 5 种状态

| 状态 | 含义 | 在完整度计算中算完成吗？ |
|------|------|----------------------|
| **Missing** | 没有任何对应的证据或事实 | 否 |
| **Present — Provisional** | 有事实但质量等级为 Provisionally Usable | 否（显示「待确认」） |
| **Present — Verified** | 有事实且质量等级为 Operationally Reliable | 是 |
| **Overdue** | 超过配置的时间阈值仍未完成 | 否（叠加在 Missing 或 Provisional 上） |
| **Not Applicable** | 条件性需求经评估不适用 | 不计入总数 |

---

## Checklist 的动态性

```
创建 Application
  │
  ▼
自动生成 Checklist (US01)
  │ 基于签证类型 + 路线的需求模板
  │ 回头客 → 预填历史材料 (US05)
  │
  ▼
实时追踪 (US02)
  │ 证据到达 → 更新状态
  │ 事实提取 → 更新状态
  │ 质量评估 → 更新状态
  │
  ├── 新事实改变条件 → 动态重算 (US09)
  │   可能增减需求项
  │
  ├── 路线变更 → Checklist 修订 (US07)
  │   差异报告 → 律师确认
  │
  ├── 条件性需求无法判定 → 挂起 (US08)
  │   等事实明确后重新评估
  │
  ├── 超期 → 标记 (US03)
  ├── 证据过期 → 标记 (US06)
  │
  ▼
就绪评估 (US04)
  │ 所有必填项 = Verified
  │ 所有表单字段有 OR 级事实
  │ → 推荐进入填表阶段
  │ → 律师确认后执行
  │
  ▼
字段级差距视图 (US10)
  随时可查，逐字段看缺口
```

---

## Story 一览表

| # | Story | 核心内容 | 所属能力 |
|---|-------|---------|---------|
| US01 | [#809](https://github.com/cosxai/pm-xeni/issues/809) | 新 Application 自动生成 checklist | 初始化 |
| US02 | [#810](https://github.com/cosxai/pm-xeni/issues/810) | 实时完整度 + 质量等级追踪 | 状态追踪 |
| US03 | [#811](https://github.com/cosxai/pm-xeni/issues/811) | 超期/停滞项标记 | 状态追踪 |
| US04 | [#812](https://github.com/cosxai/pm-xeni/issues/812) | Application 就绪信号 | 就绪评估 |
| US05 | [#813](https://github.com/cosxai/pm-xeni/issues/813) | 回头客历史材料预填 | 初始化 |
| US06 | [#814](https://github.com/cosxai/pm-xeni/issues/814) | 证据过期/即将过期标记 | 状态追踪 |
| US07 | [#815](https://github.com/cosxai/pm-xeni/issues/815) | 路线变更时 checklist 修订 | 动态变化 |
| US08 | [#816](https://github.com/cosxai/pm-xeni/issues/816) | 条件性需求处理 | 动态变化 |
| US09 | [#817](https://github.com/cosxai/pm-xeni/issues/817) | 事实库变化时动态重算 | 动态变化 |
| US10 | [#818](https://github.com/cosxai/pm-xeni/issues/818) | 表单字段级差距视图 | 就绪评估 |
