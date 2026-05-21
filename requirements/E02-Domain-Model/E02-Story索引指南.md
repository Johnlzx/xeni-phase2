# E02 领域模型 — Story 索引指南

> Epic #776: Define the Matter, Application, and Party Domain Model
> 9 个 Story (#777–#785)，涵盖 Matter、Application、Party 三层领域模型的完整定义

---

## 快速查找

**我想了解…** → **去看这个 Story**

### Matter 相关

| 我想知道 | Story | 链接 |
|---------|-------|------|
| Matter 是什么？代表什么概念？ | US01 | [#777](https://github.com/cosxai/pm-xeni/issues/777) |
| Matter 上有哪些角色？每个角色什么意思？ | US02 | [#778](https://github.com/cosxai/pm-xeni/issues/778) |
| 每个 Matter 角色是必填还是可选？最多几个？ | US03 | [#779](https://github.com/cosxai/pm-xeni/issues/779) |

### Application 相关

| 我想知道 | Story | 链接 |
|---------|-------|------|
| Application 是什么？跟 Matter 什么关系？ | US04 | [#780](https://github.com/cosxai/pm-xeni/issues/780) |
| Application 上有哪些角色？为什么需要这些角色？ | US05 | [#781](https://github.com/cosxai/pm-xeni/issues/781) |
| 每个 Application 角色是必填还是可选？最多几个？ | US06 | [#782](https://github.com/cosxai/pm-xeni/issues/782) |

### 跨层关系

| 我想知道 | Story | 链接 |
|---------|-------|------|
| Matter 和 Application 之间的层级关系规则 | US07 | [#783](https://github.com/cosxai/pm-xeni/issues/783) |
| Matter 角色和 Application 角色怎么对应？哪些会预填？ | US08 | [#784](https://github.com/cosxai/pm-xeni/issues/784) |
| Dependant 的申请跟主申请人的申请怎么关联？ | US09 | [#785](https://github.com/cosxai/pm-xeni/issues/785) |

---

## 按主题索引

### 如果你在做角色相关的设计

**Matter 级 7 个角色的完整定义**（每个角色是什么、为什么存在、适用场景）：
→ **US02 [#778](https://github.com/cosxai/pm-xeni/issues/778)**

包含：PRIMARY_APPLICANT、SPONSOR、BILLING_CONTACT、LEGAL_REPRESENTATIVE、CASEWORKER、REFERRING_AGENT、SPONSOR_CONTACT

**Application 级 6 个角色的完整定义**（核心目的：文档归属消歧）：
→ **US05 [#781](https://github.com/cosxai/pm-xeni/issues/781)**

包含：APPLICANT、SPONSOR、DEPENDANT、FINANCIAL_SPONSOR、HOST、REFEREE

### 如果你在做表单验证 / 必填校验

**Matter 级角色的基数约束表**（必填/可选、最大数量、条件依赖）：
→ **US03 [#779](https://github.com/cosxai/pm-xeni/issues/779)**

**Application 级角色的基数约束表**（按签证路线区分）：
→ **US06 [#782](https://github.com/cosxai/pm-xeni/issues/782)**

### 如果你在做 Dependant / 家属相关功能

**Dependant 的关系类型完整列表**（SPOUSE、CIVIL_PARTNER、CHILD_UNDER_18 等，按路线分组）：
→ **US05 [#781](https://github.com/cosxai/pm-xeni/issues/781)** — Dependant 角色定义部分

**不同签证路线可用的 Dependant 关系类型对照表**：
→ **US06 [#782](https://github.com/cosxai/pm-xeni/issues/782)** — 按路线约束

**Dependant 申请与主申请的关联方式**（leadApplicationId、证据共享）：
→ **US09 [#785](https://github.com/cosxai/pm-xeni/issues/785)**

### 如果你在做 Sponsor 相关功能

**Sponsor 在不同路线下的含义**（工作路线=雇主、学生路线=学校、家庭路线=英国亲属）：
→ **US05 [#781](https://github.com/cosxai/pm-xeni/issues/781)** — Sponsor 角色定义部分

**SPONSOR_CONTACT 的条件依赖**（只有当 SPONSOR 是组织时才可用）：
→ **US03 [#779](https://github.com/cosxai/pm-xeni/issues/779)**

**Matter 级 Sponsor 和 Application 级 Sponsor 的关系**（预填但独立，换工作场景）：
→ **US08 [#784](https://github.com/cosxai/pm-xeni/issues/784)**

### 如果你在做证据 / 文档上传功能

**为什么 Application 需要 Party 角色**（文档归属消歧的核心设计动机）：
→ **US05 [#781](https://github.com/cosxai/pm-xeni/issues/781)** — 开头的 Detailed Description

**跨申请的证据共享规则**（CoS 覆盖全家的场景）：
→ **US09 [#785](https://github.com/cosxai/pm-xeni/issues/785)**

### 如果你在做导航 / 状态管理

**Matter 和 Application 的生命周期独立性**（Matter 可以在 Application 都结案后仍然 open）：
→ **US07 [#783](https://github.com/cosxai/pm-xeni/issues/783)**

**Application 不能在 Matter 之间移动**：
→ **US07 [#783](https://github.com/cosxai/pm-xeni/issues/783)**

---

## Story 一览表

| # | Story | 核心内容 | 关键产出 |
|---|-------|---------|---------|
| US01 | [#777](https://github.com/cosxai/pm-xeni/issues/777) 定义 Matter | Matter = 委托的顶层工作单元 | Matter 的概念定义 |
| US02 | [#778](https://github.com/cosxai/pm-xeni/issues/778) Matter 级角色定义 | 7 个角色的完整描述和适用场景 | 角色词汇表 |
| US03 | [#779](https://github.com/cosxai/pm-xeni/issues/779) Matter 级角色约束 | 每个角色的必填/可选、基数、条件依赖 | 基数约束表 |
| US04 | [#780](https://github.com/cosxai/pm-xeni/issues/780) 定义 Application | Application = Matter 下的单次 filing | Application 的概念定义 |
| US05 | [#781](https://github.com/cosxai/pm-xeni/issues/781) Application 级角色定义 | 6 个角色 + Dependant 关系类型完整列表 | 角色词汇表 + 关系类型表 |
| US06 | [#782](https://github.com/cosxai/pm-xeni/issues/782) Application 级角色约束 | 每个角色的必填/可选、基数、路线关联 | 基数约束表 |
| US07 | [#783](https://github.com/cosxai/pm-xeni/issues/783) Matter↔Application 关系 | 层级结构、生命周期独立、不可移动 | 关系规则 |
| US08 | [#784](https://github.com/cosxai/pm-xeni/issues/784) 跨层角色映射 | 预填规则、独立性、哪些角色只在哪一级 | 映射规则表 |
| US09 | [#785](https://github.com/cosxai/pm-xeni/issues/785) Dependant 申请关联 | leadApplicationId、证据共享、状态独立 | 关联规则 |

---

## 配套文档

| 文档 | 位置 |
|------|------|
| PlantUML 类图 | `E02-Domain-Model-Class-Diagram.puml` |
| 英文案例说明（张伟一家） | `E02-Domain-Model-Case-Study.md` |
| 中文案例说明（张伟一家） | `E02-领域模型案例说明.md` |
