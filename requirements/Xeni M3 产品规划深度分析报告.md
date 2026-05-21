# Xeni 第三里程碑：Immigration OS 产品规划深度分析

> **日期**：2026-03-09
> **方法论**：[[高手的黑箱/00-课程概述|高手的黑箱]]认知框架（布鲁姆六层级 × 认知学徒制）
> **核心命题**：从文档处理管道到移民知识系统的范式跃迁

---

## 零、概念地图：先见森林

> [[03-理解-穿透复杂|"知道如何结束 > 知道如何开始"]]——全局技能先于局部技能。在进入任何功能细节之前，先建立整个活动的全景心像。

```
                     Xeni M3 的焦点问题
            "如何从文档处理管道升级为移民知识系统？"
                            │
           ┌────────────────┼────────────────┐
           │                │                │
           ▼                ▼                ▼
      知识提取           知识组织          知识应用
    (Evidence→Fact)   (Person/Matter)   (Requirement→Checklist)
           │                │                │
    ┌──────┤          ┌─────┤          ┌─────┤
    ▼      ▼          ▼     ▼          ▼     ▼
  OCR   Agent       实体   复用     规则   AI评估
  提取   推理       关系   预填     引擎   自动化
  溯源   交叉验证   图谱   匹配     配置   需求判断
```

**这张地图告诉我们**：M3 不是三个独立模块的拼凑，而是一条完整的**知识链路**——从文档中提取结构化事实（Fact），将事实组织在人和案件的关系网络中（Person/Matter），然后用事实去匹配签证要求（Requirement），最终由 AI 评估申请完备性。

**任何功能设计都必须沿着这条链路展开，否则就是没有全局心像的局部优化。**

---

## 一、记忆层：Xeni 应该「记住」什么？

> [[02-记忆与知识管理|记忆的本质不是"记住"，而是"预测"]]。大脑编码的主要是「与预测不同的东西」——意外、差异、预测错误。

### 1.1 当前系统的「记忆」方式：一个大 JSONB

```java
// Profile.java — 当前的「记忆」
Map<String, Object> profileData = new HashMap<>();  // 所有信息的大泥球
Set<String> dummyDataFields;                          // "这个是 AI 编的"
Set<String> manualOverrideFields;                     // "这个是人改的"
```

用[[02-记忆与知识管理|记忆科学的三大新知]]审视这个设计：

**1. 最小记忆策略的违背**：系统试图一次性记住所有东西（500+ 字段），但不标注哪些是新的、哪些是旧的、哪些来自哪里。这就像彩色方块实验中试图一次记住整个棋盘——注定失败。

**2. 预测处理理论的缺失**：系统不记录「意外」。当护照上的 DOB 与银行流水上的 DOB 不一致时——这是一个巨大的预测错误信号——系统应该**优先编码这个差异**。但当前 Profile JSONB 只保留最终合并值，差异信息被丢弃。

**3. 记忆辩证法的体现**：`dummyDataFields` 和 `manualOverrideFields` 恰好是「记忆的辩证法」的活体案例——旧记忆（AI 填的占位数据）妨碍新记忆（真实信息），系统不得不用两个 Set 来区分「什么是真的」和「什么是编的」。

### 1.2 Immigration OS 的记忆升级：Fact + Provenance

Data Model 中的 **Fact / AssertedFact / FactProvenance** 三层结构，本质上就是一个按照预测处理理论设计的记忆系统：

| PP 理论概念 | 在 Immigration OS 中的对应 |
|------------|--------------------------|
| **预测错误**（意外） | Fact 冲突检测：两个 AssertedFact 对同一 FactType 给出不同值 → 标红 |
| **编码强度 ∝ 意外程度** | confidence 字段：交叉验证一致 → 高置信度；矛盾 → 低置信度 + 人工审核 |
| **记忆服务于预测** | 回头客匹配：历史 Facts 预测新申请中 70%+ 的字段值 |
| **前向干扰管理** | ValidFrom/ValidTo：旧护照的 Fact 不应干扰新护照的 Fact |

**记忆原则一（意外）的应用**：系统应特别标注和优先展示**与预期不同的信息**。例如：张三上次申请时月薪 £3000，这次 COS 上写 £4500——这个变化（意外）应该被高亮，因为它很可能是律师需要确认的关键点。

**记忆原则二（回溯）的应用**：不是存储最终结果，而是**回溯信息产生的思境**。一个 Fact 不只是 `annualSalary = £45,000`，而是：

```
我从 offer_letter.pdf 第 2 页第 3 段提取了 £45,000
我从 payslip_jan.pdf 计算了 £3,750 × 12 = £45,000
两个来源一致 → confidence 0.97
```

这就是 FactProvenance 的意义——它记录的不是答案，而是**答案是如何产生的**。

**记忆原则三（具体）的应用**：每个 Fact 都应锚定到一个**具体的物理来源**——文档的哪一页、哪个位置。这对应[[02-记忆与知识管理|"回到空间，使用身体"]]——让律师点击一个字段就能"看到"信息的物理来源，而不是抽象地相信一个数字。

### 1.3 设计方案：ProfileFactRecord（旁路追踪层）

> [[03-理解-穿透复杂|策略二：分割复杂]] — 先提供元素交互性弱的任务，再逐步增加复杂性。

**不替换 Profile JSONB**（那是填表的命脉，元素交互性极高），而是在旁边新增一个低交互性的追踪层：

```sql
CREATE TABLE profile_fact_records (
    id              UUID PRIMARY KEY,
    case_id         UUID REFERENCES legal_cases(id),
    person_id       UUID REFERENCES persons(id),  -- 建立后关联

    -- 什么信息
    field_path      VARCHAR(255),    -- "personalDetails.dateOfBirth"
    fact_type       VARCHAR(64),     -- "DATE_OF_BIRTH"（标准化类型）
    value           TEXT,
    value_type      VARCHAR(16),     -- DATE / STRING / NUMBER

    -- 从哪来（FactProvenance）
    source_document_id  UUID REFERENCES case_documents(id),
    source_page         INTEGER,
    source_location     VARCHAR(255), -- "MRZ line 2, positions 14-19"
    extraction_method   VARCHAR(32),  -- VISION_OCR / MRZ / MANUAL / DUMMY

    -- 多大把握（AssertedFact）
    confidence      DECIMAL(4,3),
    asserted_by     VARCHAR(128),    -- "system:workflow-1.0" / "user:lawyer@"
    asserted_at     TIMESTAMP,

    -- 时间维度
    valid_from      DATE,
    valid_to        DATE,

    -- 版本管理
    is_superseded   BOOLEAN DEFAULT FALSE,
    superseded_by   UUID
);
```

**这个设计的认知负荷分析**：

- 对于**现有系统**：零改动。Profile JSONB 继续作为填表数据源。元素交互性 = 0（完全独立）。
- 对于**写入方**：ProfileConsolidationNode 在写 profileData 时额外写一条记录。元素交互性 = 低（单向附加）。
- 对于**读取方**：新增溯源面板 UI。元素交互性 = 低（独立查询）。

**统一现有三种追踪机制**：

```
Profile.dummyDataFields      → FactRecord(extraction_method = "DUMMY_DATA")
Profile.manualOverrideFields → FactRecord(asserted_by = "user:xxx")
正常 AI 提取                 → FactRecord(asserted_by = "system:workflow-1.0")
Agent 2.0 提取               → FactRecord(asserted_by = "system:agent-2.0")
```

---

## 二、理解层：穿透 Immigration OS Data Model 的复杂性

> [[03-理解-穿透复杂|深度理解 = 分解复杂 + 呈现复杂 + 穿透复杂]]

### 2.1 分解复杂：Data Model 的元素交互性分析

Immigration OS Data Model 有 13 个实体 + 7 个关系对象。如果一次性全部落地，元素交互性极高——每个实体都与多个其他实体有依赖关系。

按照[[03-理解-穿透复杂|认知负荷理论的分割策略]]，我们需要找出**元素交互性最低的切入点**——即可以独立建设、不需要其他实体同时就位的部分。

**交互性分析**：

| 实体 | 依赖的其他实体 | 元素交互性 | 可独立建设？ |
|------|--------------|-----------|------------|
| **Person** | 无（独立身份） | ⬇️ 极低 | ✅ 最佳切入 |
| **FactRecord** | Person(可选), CaseDocument(已有) | ⬇️ 低 | ✅ 优先建设 |
| Organisation | Person(关联), Matter(关联) | ⬆️ 中 | ⚠️ 需 Person 先行 |
| Application | Matter(已有=LegalCase) | ⬆️ 中 | ⚠️ 可延后 |
| RequirementTemplate | 无（独立定义） | ⬇️ 低 | ✅ 可并行 |
| RequirementDefinition | 无（独立定义） | ⬇️ 低 | ✅ 可并行 |
| ChecklistItem | Requirement + Fact + Evidence | ⬆️⬆️ 高 | ❌ 需前述全部 |
| Communication | Person + Matter + Evidence | ⬆️⬆️ 高 | ❌ 最后建设 |

**切入顺序**（交替实例法——先做简单的跑通，再加复杂度）：

```
第一步：Person + FactRecord（交互性低，可独立验证）
第二步：RequirementTemplate/Definition（交互性低，可并行）
第三步：ChecklistItem 2.0（依赖前两步）
第四步：Application（LegalCase 拆分）
第五步：Communication（最高交互性，最后做）
```

### 2.2 呈现复杂：代码现状与 Data Model 的 Gap 地图

> [[03-理解-穿透复杂|概念地图的价值：使思维要素尽可能多地同时在场]]

```
Immigration OS Data Model          当前代码现状
═══════════════════════           ═══════════════
                                  
Person ─────────────────── ❌ ── clientId/Name 散落在 LegalCase
  │                               没有独立实体
  │                              
Organisation ───────────── ❌ ── 雇主信息在 Profile JSONB 里
  │                              
Matter ─────────────────── ✅ ── LegalCase（基本对应）
  │                              
  ├── Application ─────── ❌ ── 1 Case = 1 提交，无多次提交
  │                              
  ├── Evidence ────────── ⚠️ ── CaseDocument（部分对应）
  │     │                         缺少跨 Person 关联（EvidenceLink）
  │     │                        
  │     └── Fact ──────── ❌ ── Profile.profileData JSONB
  │           │                   零类型安全、零溯源
  │           │                  
  │           ├── FactType ── ❌  由 JSON Schema 隐式定义
  │           │                  
  │           ├── AssertedFact ❌  dummyDataFields/manualOverrideFields 是雏形
  │           │                  
  │           └── Provenance ─ ❌  零溯源
  │                              
  ├── RequirementTemplate ─ ⚠️ ── DocumentType.getRequiredDocumentsForVisa()
  │     │                         三��硬编码，互不知晓
  │     │                        
  │     └── RequirementDef ─ ⚠️ ── LegalRule（面向合法性校验，非材料完备性）
  │                              
  ├── ChecklistItem ────── ✅ ── ChecklistSection + SectionEvidence
  │                               （已有，但 Schema 导向非需求导向）
  │                              
  └── Communication ───── ❌ ── sourceType=EMAIL 勉强追踪
                                  沟通本身未建模
```

### 2.3 穿透复杂：三个被代码揭示的「本质」

> [[03-理解-穿透复杂|抽象：化繁为简，将庞杂经验收敛成组块]]

**穿透一：Profile JSONB 的本质不是「数据存储」，而是「语言监狱」**

用[[05-分析-像AI一样周全像哲人一样深入|现象学的悬置]]来看 Profile JSONB——悬置「它是一个数据存储方案」这个自然态度，问：它到底是什么？

它是一个**语言监狱**——把 500 个不同来源、不同置信度、不同时效的信息，强制压缩成一个扁平的 Map。就像把一首交响乐压缩成一个音符——信息的差异性被消灭了。

Data Model 中 Fact/AssertedFact/FactProvenance 的三层结构，本质上是在**恢复被 JSONB 消灭的差异性**——每个信息重新获得了自己的来源、置信度、时间维度。

**穿透二：RequirementTemplate 的三次重复实现，揭示的是「需求 vs 实现」的分裂**

代码中三个 switch（`getRequiredDocumentsForVisa`、`getTemplateCategoriesForVisa`、`AssessmentQuestion`）做的是同一件事的三个侧面：

- 第一个回答：需要什么**文档**？
- 第二个回答：涉及哪些**类别**？
- 第三个回答：需要问客户什么**问题**？

它们本质上是同一个 Requirement 的三种投影。用[[05-分析-像AI一样周全像哲人一样深入|扎根理论]]的编码方法：

```
开放编码：文档要求、类别分组、评估问题
轴向编码：三者都回答「这种签证需要什么」→ 合并为「签证要求」
选择编码：统摄概念 = RequirementTemplate
```

**穿透三：ChecklistSection 的本质不是「进度追踪」，而是律师的「概念地图」**

当前 ChecklistSection 按 Schema molecule 分组——这是一个**表单结构映射**，不是业务意义映射。律师看到「Personal Details: 80%」不知道意味着什么，因为它混合了「已经有且确认的」和「有但不确定的」和「没有的」。

如果用[[03-理解-穿透复杂|概念地图]]的思想重新设计——ChecklistSection 应该是律师的**全局技能先行工具**：

```
律师看到的应该是：

Skilled Worker 申请 — 张三
├── ✅ 身份证明     — 护照已验证（confidence 0.98）
├── ✅ 英语能力     — 曼大硕士学位豁免 IELTS（AI 评估 0.95）
├── 🔄 COS 信息     — CoS 号码已提供，等待交叉验证
├── ⚠️ 薪资证明     — offer £45k vs payslip £3.75k/月 一致 ✓
│                     但低于新政 £38.7k 最低线？需确认行业豁免
├── ❌ TB 测试       — 中国国籍，必须提供，尚未上传
└── ❌ 犯罪记录     — 尚未上传

而不是：
├── Personal Details: 85%
├── Identity Documents: 90%
├── Sponsorship Details: 60%
├── Financial Details: 40%
└── Health & Medical: 0%
```

前者是**需求导向的概念地图**——律师一眼就知道「这个案子还差什么，哪里有风险」。后者是**字段计数的进度条**——律师什么都看不出来。

---

## 三、应用层：知识如何落地为产品功能？

> [[04-应用-知行合一|知识落地有两重含义：技术层面从虚构进入现实；艺术层面穿越知行显隐的屏障。]]

### 3.1 结构化知识（珍珠）→ 产品功能框架

借用[[04-应用-知行合一|珍珠清单]]的方法——为每个产品模块找到对应的经典模型：

| 产品模块 | 适用的经典模型 | 如何应用 |
|---------|-------------|---------|
| Person 匹配 | **实体解析（Entity Resolution）** | 多字段模糊匹配 + 人工确认的两阶段流程 |
| Fact 溯源 | **数据血缘（Data Lineage）** | 每个字段值可追溯到源文档+页码+提取方法 |
| Requirements Engine | **规则引擎（Rule Engine）** | RequirementTemplate = 声明式规则定义 |
| AI 评估 | **ReAct Agent 模式** | 推理 → 行动 → 观察 → 推理循环 |
| 有效期追踪 | **时态数据库（Temporal DB）** | ValidFrom/ValidTo + 自动过期预警 |

### 3.2 菜谱类知识（程序性知识）→ 三个场景的操作手册

> [[04-应用-知行合一|高质量菜谱 = 优秀的程序代码 → 直接编程新手的身体]]

#### 场景一：回头客张三的工签申请

```
步骤 1: 律师在 UI 输入护照号 E12345678
步骤 2: 系统 → persons 表 → 精确匹配 passportNumber + DOB
步骤 3: 匹配到 Person#zhang-san
         → UI 展示：历史 2 个 Matter（学生签 2022、毕业生签 2025）
         → 可复用 Facts: 47 个（姓名、DOB、国籍、地址、英语能力…）
步骤 4: 律师点击「关联此客户」
步骤 5: 系统从 Person.canonicalFacts → 预填 Profile（72%）
         → 每个预填字段标记 extraction_method = "PERSON_REUSE"
步骤 6: 张三上传新文档（COS、银行流水、offer letter）
步骤 7: Agent 提取 → 与预填 Facts 交叉验证
         → DOB 一致 ✓ confidence 提升
         → 地址变了 → 标记为「意外」→ 高亮提醒律师确认
步骤 8: 律师只需处理真正变化的 8 个字段
```

**效果**：2 小时 → 30 分钟。

#### 场景二：律师审查一个字段的信任链

```
步骤 1: 律师在 Profile 页面点击 annualSalary 字段旁的 🔍 图标
步骤 2: 弹出溯源面板：
         ┌──────────────────────────────────────────┐
         │ annualSalary = £45,000                   │
         │                                          │
         │ 📄 来源 1: offer_letter.pdf              │
         │    位置: page 2, paragraph 3             │
         │    方法: TEXT_EXTRACTION                  │
         │    置信度: 0.95                          │
         │    [查看原文 ↗]                          │
         │                                          │
         │ 📄 来源 2: payslip_jan.pdf               │
         │    计算: £3,750 × 12 = £45,000           │
         │    方法: VISION_OCR + CALCULATION         │
         │    置信度: 0.88                          │
         │    [查看原文 ↗]                          │
         │                                          │
         │ ✅ 交叉验证: 2 源一致 → 综合 0.97        │
         │                                          │
         │ [确认 ✓]  [修正 ✎]                       │
         └──────────────────────────────────────────┘
步骤 3: 律师点击「确认」→ 1 秒完成
```

**效果**：单字段审查 8 分钟 → 1 秒。50 个关键字段 6.5 小时 → 5 分钟。

#### 场景三：新签证类型上线

```
步骤 1: 产品经理在管理后台 → 创建 RequirementTemplate "GLOBAL_TALENT"
步骤 2: 从已有 RequirementDefinition 库中勾选：
         ✅ PASSPORT_REQUIRED
         ✅ ENGLISH_LANGUAGE（如适用）
         ✅ TB_TEST（取决于国籍）
         ➕ 新增：ENDORSEMENT_LETTER（GT 特有）
         ➕ 新增：EVIDENCE_OF_EXCEPTIONAL_TALENT
步骤 3: 为新增的 RequirementDefinition 配置：
         - 接受的 DocumentTypes
         - 关联的 FactTypes
         - AI 评估提示词（aiEvaluationHint）
步骤 4: 关联已有的 Visa Form Schema（如果 gov.uk 表单已采集）
步骤 5: 配置 Assessment Questions（从模板库选取 + 定制）
步骤 6: 上线。总耗时 0.5 天，零代码。
```

**效果**：2-3 天工程量 → 0.5 天运营配置。

### 3.3 元认知知识（Prompt）→ 心理对比驱动的行动力

> [[04-应用-知行合一|WOOP 的核心：心理对比制造差异 → 唤起行动力]]

**当前状态的心理对比**：

| 维度 | 愿望（Wish） | 障碍（Obstacle） | 差异产生的行动力 |
|------|-------------|-----------------|----------------|
| 回头客效率 | 30 分钟处理完 | Person 不存在，每次从零开始 | → 建 Person 实体 |
| 审查信任 | 1 秒确认一个字段 | 零溯源，不知道信息从哪来 | → 建 FactRecord 溯源层 |
| 新签证上线 | 0.5 天配置即上线 | 规则硬编码在三个 switch 里 | → 建 RequirementTemplate |
| AI 评估 | Agent 自动评估需求满足度 | Agent 只做文档提取，不做推理 | → 扩展 Agent 能力 |

---

## 四、分析层：像 AI 一样周全，像哲人一样深入

> [[05-分析-像AI一样周全像哲人一样深入|分析的三个功能：区分、组织、归因]]

### 4.1 现象学分析：「签证申请」的本质直观

> [[05-分析-像AI一样周全像哲人一样深入|悬置常识，回到事物自身]]

悬置「签证申请是填表」这个自然态度。用本质变更法：

- 拿掉表单 → 仍然是签证申请吗？→ 是。早期没有在线表单时就有签证申请。
- 拿掉文档 → 仍然是签证申请吗？→ 是。有些简单签证只需口头面试。
- 拿掉申请人的意图 → 还是签证申请吗？→ 不是。没有「我想去那个国家」的意图，就没有申请。
- 拿掉规则/要求 → 还是签证申请吗？→ 不是。如果没有入境门槛，就不存在「申请」。

**本质直观**：签证申请的本质不是「填表」，而是**「一个人向一套规则证明自己有资格」**。

这个「证明」包含三层：
1. **声明**（Claim）：「我是张三，我要来英国工作」
2. **证据**（Evidence）：「这是我的护照、COS、银行流水」
3. **推理**（Reasoning）：「这些证据满足 Skilled Worker 签证的要求」

当前系统只做了第 2 层（文档提取）。M3 的真正跃迁是加上第 3 层（推理）。这就是 Agent 从 Document Processor 升级为 Case Reasoning Engine 的哲学基础。

### 4.2 辩证分析：逆转三个常识性假设

> [[05-分析-像AI一样周全像哲人一样深入|辩证逆转：将认识中的障碍转化为认识的条件]]

**逆转一：「AI 准确率不够高，所以需要更多人工审核」**

常识：AI 提取准确率 85%，所以 15% 需要人工 → 目标是提高准确率到 95%

辩证逆转：**准确率不是问题，可解释性才是**。即使准确率达到 99%，如果律师不知道为什么是对的，他仍然要手动检查每一个字段。反过来，即使准确率只有 85%，如果每个字段都附带溯源（来自哪个文档第几页、置信度多少），律师可以在 1 秒内决定是确认还是修正。

**→ FactProvenance 的价值不在于提高准确率，而在于让审查时间从 O(n) 变成 O(1)。**

**逆转二：「数据模型重构风险大，应该先做小改动」**

常识：Profile JSONB 是系统核心，动它太危险

辩证逆转：**不动 Profile JSONB 才是最大的风险**。因为：
- 没有 Person 实体 → 每个回头客都是「新客户」→ 律所的核心竞争力（客户关系）在系统中不存在
- 没有 FactProvenance → 律师不信任 AI → 手动审查一切 → AI 的价值为零
- 没有 RequirementTemplate → 新签证类型需要写代码 → 永远追不上业务扩张速度

旁路追踪层（FactRecord 在 JSONB 旁边，不替换它）就是辩证的解法——**既不动核心，又获得新能力**。

**逆转三：「先做完功能再考虑 AI」**

常识：先建好数据模型和 API，再让 Agent 用

辩证逆转：**Agent 的能力扩展应该驱动数据模型的设计**。因为：
- Agent 需要「历史 Facts」→ 这逼出了 Person 实体
- Agent 需要「需求清单」→ 这逼出了 RequirementTemplate
- Agent 需要「写入带溯源的 Fact」→ 这逼出了 FactRecord

**Agent 不是数据模型的消费者，它是数据模型的设计理由。** 从 Agent 的工具需求反推数据结构，比从抽象的实体关系图正推更务实。

### 4.3 差异发问：五个尖锐问题

> [[05-分析-像AI一样周全像哲人一样深入|差异性发问信息量大、聚焦、易进入复杂细节]]

| 常规发问 | 差异发问 |
|---------|---------|
| Xeni 应该有什么功能？ | 为什么律师在有 Xeni 的情况下仍然要花 2 小时审查？ |
| 如何提高提取准确率？ | 为什么 85% 准确率的系统和 95% 的系统在律师体验上几乎没有差异？ |
| Person 实体怎么设计？ | 为什么同一个人在同一个律所的第二次签证申请，系统表现得像第一次见到他？ |
| RequirementTemplate 需要什么字段？ | 为什么代码里同一个概念被实现了三次（三个 switch），每次都互不知道对方的存在？ |
| Agent 2.0 应该有什么能力？ | 为什么 Agent 能「提取信息」但不能「判断信息是否满足要求」——这两者的认知差异到底在哪？ |

最后一个问题的答案尤其关键：

**提取 = 感知（记忆层）**：从文档中识别信息
**判断 = 推理（分析层）**：将信息与规则对照，得出结论

当前 Agent 只在布鲁姆的**记忆/理解**层工作。M3 要求它跃升到**分析/评价**层——这正是[[05-分析-像AI一样周全像哲人一样深入|从学习者到思考者到创作者的跃迁]]。

---

## 五、评价层：品味决定产品上限

> [[06-评价-品味与创作|评价即权力。品味 = 知道自己该拒绝什么。]]

### 5.1 评价坐标系应用于功能优先级

> [[06-评价-品味与创作|横轴（异同对比）+ 纵轴（抽象具体）]]

**我们应该拒绝什么？**

| 被拒绝的方向 | 理由 |
|------------|------|
| ❌ 全面重构 Profile JSONB | 风险过高，且填表通道不能断 |
| ❌ M3 同时做 Communication 建模 | 元素交互性太高，依赖太多前置 |
| ❌ 一开始就覆盖所有 5 种签证类型 | 先在 Skilled Worker 上跑通一条线 |
| ❌ 试图让 Agent 的评估替代律师判断 | Agent 是建议者不是决定者，信任需要时间 |
| ❌ 追求 100% 自动化 | 自动化的目标是让人只做需要人判断的事 |

**我们应该坚持什么？**

| 坚持的方向 | 理由 |
|-----------|------|
| ✅ 旁路追踪（不动核心，新增层） | [[05-分析-像AI一样周全像哲人一样深入|辩证解法]]——既不冒险又获新能力 |
| ✅ Person 实体优先于一切 | 商业价值最高（回头客 4x 效率），技术难度最低 |
| ✅ 一个签证类型先跑通 | [[03-理解-穿透复杂|交替实例法]]——先做一个高度相似的，验证后再扩展 |
| ✅ 律师始终有最终决定权 | 信任 = 核心资产，宁可多审核不能出错 |

### 5.2 GANs 隐喻：产品的「生成器」与「判别器」

> [[06-评价-品味与创作|创作 = 头脑中的"画家"与"鉴赏家"左右互搏]]

在产品设计中：
- **生成器** = 功能设计（我们能做什么？）
- **判别器** = 场景验证（律师真的需要这个吗？用了会怎样？）

每个功能都必须经过「判别器」的检验——还原到具体场景，问：

> 一个在忙碌律所工作、每天处理 5 个案子的律师，在时间压力下，会用这个功能吗？

如果答案不是确定的「会」，就砍掉。

### 5.3 三一一原则在产品规划中的应用

> [[06-评价-品味与创作|1:1（写改比）+ 1+1=0.5（少即是多）+ 1对1（对象感）]]

**1:1**：设计一个功能花多少时间 → 至少花同样时间验证它是否真的有价值

**1+1=0.5**：功能越多不代表产品越好。三个 switch 做同一件事 = 冗余。统一为 RequirementTemplate = 少即是多。

**1对1**：这个产品是给谁的？
- 不是给技术人员看的数据模型
- 是给**一个叫 Sarah 的移民律师**——她每天处理 5 个案件，最讨厌的事是「翻回去找文档确认一个数字」，最开心的事是「又一个客户签证批了」

---

## 六、创作层：Xeni 的「绵延性」

> [[07-创作-人的事物化|涟漪性 vs 绵延性：短暂空间性价值 vs 持久时间性价值]]

### 6.1 Xeni M3 的绵延性特征

| 维度 | 涟漪性（要避免的） | 绵延性（要追求的） |
|------|-------------------|-------------------|
| 数据价值 | 每个 Case 数据用完即弃 | Person + Facts 跨 Case 积累，越用越值钱 |
| AI 能力 | 每次从零提取 | 历史 Facts 提供上下文，AI 表现持续提升 |
| 竞争壁垒 | OCR 准确率（任何人都能追上） | 知识图谱深度（时间积累不可逾越） |
| 客户粘性 | 按案付费（随时可换） | 历史数据锁定（迁移成本递增） |

### 6.2 数据飞轮 = 创作的正反馈循环

> [[07-创作-人的事物化|深度创作创造自我增强的反馈循环]]

```
更多案件 → 更多 Facts 积累
                ↓
        Person 信息更完整
                ↓
        回头客处理更快
                ↓
        律所效率更高
                ↓
        处理更多案件 → ...
```

这就是 Immigration OS Data Model 的战略意义——它不是一个技术改进，它是**将 Xeni 从工具变成平台的基础设施**。

### 6.3 Agent 的角色演进 = 人机共创

> [[07-创作-人的事物化|人×AI = 用 AI 撬动 AI = 面向 AI 的"领导力"]]

Agent 2.0 → 3.0 的演进不只是「功能增加」，而是**角色变化**：

```
M1-M2: Agent = 工具（人告诉它做什么，它执行）
M3:    Agent = 思考伙伴（人提供判断，Agent 提供分析和推理）
未来:  Agent = 准自主体（在明确边界内自主工作，遇到不确定性才请人决策）
```

这对应[[07-创作-人的事物化|认知微笑曲线]]——中间的知识处理（提取、验证、匹配）交给 AI，两端的高价值工作（提问：「这个案子能批吗？」 鉴赏：「这个推理靠谱吗？」）由律师守住。

---

## 七、实施路线图

### 7.1 时间线（16 周，分割复杂 + 交替实例）

```
Phase 3a: 基础层 — Person + FactRecord (Weeks 9-11)
┌─────────────────────────────────────────────────────────────┐
│ Week 9:  persons 表 + API + LegalCase.personId 关联         │
│          profile_fact_records 表 + 基础 CRUD                │
│                                                             │
│ Week 10: Person 自动匹配算法（passport+DOB 精确匹配优先）    │
│          FactRecord 写入集成到 ProfileConsolidationNode      │
│                                                             │
│ Week 11: Person 管理 UI + Fact 溯源面板 UI                   │
│                                                             │
│ 验收：回头客自动识别 + 任意字段可溯源                        │
│ 交替实例：只在 Skilled Worker 签证上验证                     │
└─────────────────────────────────────────────────────────────┘

Phase 3b: 需求层 — RequirementTemplate + Agent 升级 (Weeks 11-13)
┌─────────────────────────────────────────────────────────────┐
│ Week 11: requirement_templates + requirement_items 表       │
│          从 DocumentType switch 提取 SW 数据到 DB            │
│                                                             │
│ Week 12: Checklist 2.0 生成逻辑（Template 驱动）            │
│          Assessment Questions 关联到 RequirementItem         │
│                                                             │
│ Week 13: Agent MCP 新工具：assert_fact, get_requirements     │
│          Agent System Prompt 增加 Phase 5: ASSESS            │
│                                                             │
│ 验收：Checklist 从 Template 生成 + Agent 能评估需求          │
│ 交替实例：仍只在 Skilled Worker 上验证                       │
└─────────────────────────────────────────────────────────────┘

Phase 3c: 智能层 — AI 评估 + 跨 Case 复用 (Weeks 13-16)
┌─────────────────────────────────────────────────────────────┐
│ Week 13: Agent evaluate_requirement 能力上线                │
│                                                             │
│ Week 14: Checklist AI 评估 UI（满足/未满足/推理链展示）      │
│          有效期追踪 + 自动预警                               │
│                                                             │
│ Week 15: 跨 Case Fact 复用（创建 Case 时预填历史信息）       │
│          Person.canonicalFacts 自动同步                      │
│                                                             │
│ Week 16: RequirementTemplate 管理后台                       │
│          扩展到 Partner Visa（第二个签证类型——多样性递增）    │
│          端到端集成测试                                      │
│                                                             │
│ 验收：回头客处理时间 ≤ 30min + AI 评估准确率 ≥ 85%          │
└─────────────────────────────────────────────────────────────┘
```

### 7.2 每阶段的「强有力的问题」

> [[04-应用-知行合一|惠特默：不是"盯住球"，而是"球朝哪边旋转？"]]

| 阶段 | 不要问 | 要问 |
|------|--------|------|
| 3a | "Person 实体做好了吗？" | "一个回头客在创建 Case 时，系统在第几秒识别出他？展示了什么信息？律师做了什么操作？" |
| 3b | "RequirementTemplate 表设计好了吗？" | "如果明天要上线 Global Talent 签证，运营人员需要做哪些步骤？需要开发者介入吗？" |
| 3c | "Agent 能评估需求了吗？" | "Agent 判断'英语要求已满足'时，它的推理链是什么？律师看到这个推理链后，做确认决策需要几秒？" |

---

## 八、核心结论

> [[07-创作-人的事物化|活成一个黑箱——不是所有细节都要想清楚才能行动。用输出水平评判意义。]]

### M3 的本质（一句话）

**从「帮律师提取文档信息」到「帮律师证明客户有资格」。**

### 下一步行动

1. **本周**：Person 实体数据模型 + ProfileFactRecord 表结构 → 代码 PR
2. **本周**：Skilled Worker 的 RequirementTemplate 数据梳理（从三个 switch 中提取）
3. **下周**：Agent MCP 新工具 `assert_fact` 原型 → 在 Shadow Mode 验证
4. **下周**：Fact 溯源面板 UI 交互稿 → 和律师做用户测试

### 这份报告本身的方法论自检

| 高手黑箱层级 | 本报告中的应用 |
|-------------|-------------|
| **记忆** | PP 理论分析 Profile JSONB 的缺陷 → 用「意外」「回溯」「具体」三原则设计 FactRecord |
| **理解** | 认知负荷理论分割 Data Model 的复杂性 → 概念地图呈现 Gap → 抽象穿透三个本质 |
| **应用** | 珍珠清单匹配经典模型 → 三个场景的菜谱操作手册 → WOOP 心理对比驱动行动 |
| **分析** | 现象学悬置「签证=填表」→ 辩证逆转三个常识假设 → 差异发问五个尖锐问题 |
| **评价** | 评价坐标系筛选优先级 → GANs 判别器场景验证 → 三一一原则（少即是多 + 对象感） |
| **创作** | 涟漪性 vs 绵延性定位产品战略 → 数据飞轮 = 正反馈循环 → 认知微笑曲线定义人机边界 |

---

> *本报告以 [[高手的黑箱/00-课程概述|高手的黑箱]] 布鲁姆六层级认知框架组织，每一层的分析都植根于课程中的核心概念和方法论。不是借用名字，而是真正运用了差异优先性、现象学悬置、辩证逆转、认知负荷分割、评价坐标系、涟漪性/绵延性等核心工具进行产品分析。*
