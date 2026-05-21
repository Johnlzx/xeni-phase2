# E03 Fact Extraction & Quality Control — Story 索引指南

> Epic #786: Fact Extraction and Fact Quality Control
> 21 个 Story (#787–#807)
> 两大能力：事实提取 + 事实质量控制

---

## 快速查找

**我想了解…** → **去看这个 Story**

### 事实提取（Fact Extraction）

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 系统怎么从文档里提取结构化事实？ | US01 | [#787](https://github.com/cosxai/pm-xeni/issues/787) |
| 提取出的事实怎么归属到正确的人/机构？ | US02 | [#788](https://github.com/cosxai/pm-xeni/issues/788) |
| 事实是怎么获得的？（7 种断言方法） | US03 | [#789](https://github.com/cosxai/pm-xeni/issues/789) |
| 提取完之后怎么知道漏了什么？ | US04 | [#790](https://github.com/cosxai/pm-xeni/issues/790) |
| 怎么从客户邮件/消息里提取事实？ | US07 | [#793](https://github.com/cosxai/pm-xeni/issues/793) |
| 不属于任何已知类别的信息怎么处理？ | US21 | [#807](https://github.com/cosxai/pm-xeni/issues/807) |

### 律师审核节点（Human Review Gates）

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 敏感/法律后果类事实什么时候需要律师审核？ | US08 | [#794](https://github.com/cosxai/pm-xeni/issues/794) |
| 低置信度提取什么时候需要律师审核？ | US09 | [#795](https://github.com/cosxai/pm-xeni/issues/795) |
| 法律后果类事实为什么必须律师确认才能升级？ | US17 | [#803](https://github.com/cosxai/pm-xeni/issues/803) |

### 质量评估（Quality Assessment）

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 质量评估的 5 个维度分别是什么？ | US10 | [#796](https://github.com/cosxai/pm-xeni/issues/796) |
| 三个质量等级怎么划分？各自能做什么？ | US11 | [#797](https://github.com/cosxai/pm-xeni/issues/797) |
| 质量评估的审计记录包含什么？ | US12 | [#798](https://github.com/cosxai/pm-xeni/issues/798) |
| 律师可以随时要求重新评估吗？ | US19 | [#805](https://github.com/cosxai/pm-xeni/issues/805) |

### 律师确认队列（Confirmation Queue）

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 「Provisionally Usable」的事实怎么进确认队列？ | US13 | [#799](https://github.com/cosxai/pm-xeni/issues/799) |
| 律师确认/修正/驳回的流程是什么？ | US13 | [#799](https://github.com/cosxai/pm-xeni/issues/799) |
| 被判为 Unreliable 的事实还能找回来吗？ | US20 | [#806](https://github.com/cosxai/pm-xeni/issues/806) |

### 冲突与生命周期

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 两份文档对同一事实给了不同值怎么办？ | US14 | [#800](https://github.com/cosxai/pm-xeni/issues/800) |
| 旧事实被新事实替代时怎么处理？ | US15 | [#801](https://github.com/cosxai/pm-xeni/issues/801) |
| 新证据到了需要重新提取吗？ | US06 | [#792](https://github.com/cosxai/pm-xeni/issues/792) |
| 证据过期了，基于它的事实会怎样？ | US16 | [#802](https://github.com/cosxai/pm-xeni/issues/802) |

### Checklist 联动

| 我想知道 | Story | 链接 |
|---------|-------|------|
| 提取完事实后 checklist 怎么更新？ | US05 | [#791](https://github.com/cosxai/pm-xeni/issues/791) |
| 事实质量等级变了 checklist 怎么跟着变？ | US18 | [#804](https://github.com/cosxai/pm-xeni/issues/804) |

---

## 按主题索引

### 如果你在做提取 agent / OCR pipeline

核心看这 4 个：
- **US01 [#787]** — 从已分类证据自动提取，每个事实带溯源和初始置信度
- **US02 [#788]** — 事实归属消歧（基于 E02 的 Application Party 角色）
- **US03 [#789]** — 7 种断言方法（直接提取、类型推断、上下文推断、计算、客户陈述、初步未验证、人工断言）
- **US07 [#793]** — 从客户通信中提取（模糊/近似表述要保留原文）

### 如果你在做质量评估引擎

核心看这 3 个：
- **US10 [#796]** — 5 个评估维度：来源可靠性、提取质量、佐证、断言方法、内部一致性
- **US11 [#797]** — 三级质量体系：Operationally Reliable / Provisionally Usable / Unreliable
- **US12 [#798]** — 审计记录要求（不可修改、保留完整历史）

### 如果你在做律师工作台 / 审核界面

核心看这 5 个：
- **US08 [#794]** — 敏感事实提取后拦截，必须律师看过才能进质量评估
- **US09 [#795]** — 低置信度提取拦截，律师确认后标记为 Human Asserted
- **US13 [#799]** — 确认队列：律师确认、修正、驳回 Provisional 事实
- **US17 [#803]** — 法律后果类事实的双重关卡（提取时审一次 US08，质量评估后再审一次）
- **US20 [#806]** — Unreliable 事实的手动找回（需要律师主动去找，不在日常视图里）

### 如果你在做 checklist / 需求追踪

核心看这 2 个：
- **US05 [#791]** — checklist 基于质量等级更新（不是提取就算完成，要过质量关）
- **US18 [#804]** — 质量等级变化时 checklist 联动更新（降级会撤回已满足状态）

### 如果你在做数据生命周期 / 证据管理

核心看这 4 个：
- **US06 [#792]** — 事实被替代时重新提取
- **US14 [#800]** — 冲突检测（系统不自动解决，全部交给律师）
- **US15 [#801]** — 替代生命周期（旧事实标记 superseded 而非删除）
- **US16 [#802]** — 证据过期时自动重新评估相关事实

---

## 核心概念速查

### 三级质量体系

| 等级 | 含义 | 能做什么 | 不能做什么 |
|------|------|---------|-----------|
| **Operationally Reliable** | 可信赖 | 填表、分析、提交政府申请 | — |
| **Provisionally Usable** | 暂时可用 | 内部案件准备、分析 | 政府申请提交（需律师确认） |
| **Unreliable** | 不可靠 | 仅审计留存 | 任何操作流程 |

### 7 种断言方法（置信度从高到低）

| 方法 | 说明 | 初始置信度 |
|------|------|-----------|
| Human Asserted | 律师/助理手动录入或修正 | 最高（直接 Operationally Reliable） |
| Direct Extraction | 从文档直接读取 | 高 |
| Inference from Evidence Type | 根据文档类型推断 | 中高 |
| Inference from Context | 根据上下文推断 | 中 |
| Calculation | 从其他事实计算得出 | 中 |
| Client Statement | 客户口头/书面告知 | 低 |
| Preliminary Unverified | 初步提取、未验证 | 最低 |

### 5 个质量评估维度

| 维度 | 评估什么 |
|------|---------|
| **来源可靠性** | 证据本身有多可信？（政府文件 > 客户自述信） |
| **提取质量** | 系统读取的准确程度？（清晰扫描 > 模糊手写） |
| **佐证** | 有其他来源支持还是只有单一来源？ |
| **断言方法** | 怎么获得的？（见上表） |
| **内部一致性** | 跟已知其他事实是否矛盾？ |

### 律师审核的两个关卡

```
提取完成
  │
  ├── 敏感/法律后果类？──→ 关卡 1：律师审核提取准确性 (US08)
  ├── 低置信度？──────→ 关卡 1：律师审核提取准确性 (US09)
  │
  ▼
质量评估（5 维度打分）
  │
  ├── 质量 = Operationally Reliable
  │   └── 法律后果类？──→ 关卡 2：律师必须确认才能保持 OR (US17)
  │
  ├── 质量 = Provisionally Usable ──→ 进确认队列 (US13)
  │
  └── 质量 = Unreliable ──→ 排除在外（可手动找回 US20）
```

---

## Story 一览表

| # | Story | 核心内容 | 所属能力 |
|---|-------|---------|---------|
| US01 | [#787](https://github.com/cosxai/pm-xeni/issues/787) | 从已分类证据自动提取事实 | 提取 |
| US02 | [#788](https://github.com/cosxai/pm-xeni/issues/788) | 事实归属到正确的人/机构 | 提取 |
| US03 | [#789](https://github.com/cosxai/pm-xeni/issues/789) | 记录事实的获取方法（7 种断言方法） | 提取 |
| US04 | [#790](https://github.com/cosxai/pm-xeni/issues/790) | 提取完整性报告 | 提取 |
| US05 | [#791](https://github.com/cosxai/pm-xeni/issues/791) | Checklist 基于质量等级更新 | Checklist 联动 |
| US06 | [#792](https://github.com/cosxai/pm-xeni/issues/792) | 事实被替代时重新提取 | 生命周期 |
| US07 | [#793](https://github.com/cosxai/pm-xeni/issues/793) | 从客户通信提取事实 | 提取 |
| US08 | [#794](https://github.com/cosxai/pm-xeni/issues/794) | 敏感/法律后果类事实律师审核 | 审核关卡 |
| US09 | [#795](https://github.com/cosxai/pm-xeni/issues/795) | 低置信度提取律师审核 | 审核关卡 |
| US10 | [#796](https://github.com/cosxai/pm-xeni/issues/796) | 多维度质量评估（5 维度） | 质量评估 |
| US11 | [#797](https://github.com/cosxai/pm-xeni/issues/797) | 三级质量体系 + 下游门控 | 质量评估 |
| US12 | [#798](https://github.com/cosxai/pm-xeni/issues/798) | 质量评估审计记录 | 质量评估 |
| US13 | [#799](https://github.com/cosxai/pm-xeni/issues/799) | Provisional 事实确认队列 | 确认队列 |
| US14 | [#800](https://github.com/cosxai/pm-xeni/issues/800) | 冲突检测与解决 | 冲突/生命周期 |
| US15 | [#801](https://github.com/cosxai/pm-xeni/issues/801) | 事实替代生命周期（不删除） | 冲突/生命周期 |
| US16 | [#802](https://github.com/cosxai/pm-xeni/issues/802) | 证据过期时自动重新评估 | 生命周期 |
| US17 | [#803](https://github.com/cosxai/pm-xeni/issues/803) | 法律后果类事实必须律师确认 | 审核关卡 |
| US18 | [#804](https://github.com/cosxai/pm-xeni/issues/804) | 质量等级变化时 checklist 联动 | Checklist 联动 |
| US19 | [#805](https://github.com/cosxai/pm-xeni/issues/805) | 按需质量复审 | 质量评估 |
| US20 | [#806](https://github.com/cosxai/pm-xeni/issues/806) | Unreliable 事实手动找回 | 确认队列 |
| US21 | [#807](https://github.com/cosxai/pm-xeni/issues/807) | 未分类信息的非结构化笔记 | 提取 |
