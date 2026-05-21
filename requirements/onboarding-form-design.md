# Onboarding 表单设计 — AI 路径分析的数据基础

> **设计原则**：收集 AI 做路径分析的**最小必要数据**，同时确保用户不因表单过长而流失
> **核心问题**：收集什么信息，才能让 AI 匹配到正确的移民知识库条目，给出个性化路径分析？

---

## 1. 设计思路：AI 需要什么才能分析？

AI 匹配签证/移民知识库，本质上是一个**条件路由**问题。英国移民体系的规则树大致是：

```
你是谁（国籍 × 年龄 × 学历）
  × 你怎么来的（当前签证类型）
  × 你待了多久（在英时长 × 连续性）
  × 你的家庭状况（配偶国籍 × 子女）
  × 你想达到什么（目标：留下 / 入籍 / 回国）
  → 可选路径 1, 2, 3...
  → 每条路径的条件检查清单
```

**因此 Onboarding 的字段不是随意选的，每个字段都对应知识库路由的一个维度。**

---

## 2. 表单分步设计

### 设计约束

- **渐进引导**：分 4 步，每步 3-5 个字段，≤ 2 分钟完成
- **先易后难**：从基本信息到签证细节，逐步建立信任
- **即时价值**：每一步完成后给一个小的即时反馈（如「我们已识别到 3 条可能的路径」）
- **允许跳过**：非核心字段可跳过，后续补充
- **中英双语**：签证术语必须中英对照

---

### Step 1: 你是谁 (About You)

> **AI 路由作用**：国籍决定签证选项（如英联邦国家有特殊通道），年龄影响 New Entrant rate、Youth Mobility 资格

| 字段 | 类型 | 必填 | AI 路由作用 | 说明 |
|------|------|------|-------------|------|
| 英文姓名 (Full Name) | Text | ✅ | 身份标识 | Given name + Family name |
| 中文姓名 | Text | ❌ | 显示用 | 可选，提升亲切感 |
| 国籍 (Nationality) | Picker | ✅ | **核心路由** | 决定可申请的签证类型、是否需要签证才能入境、是否有英联邦特殊通道 |
| 出生日期 (Date of Birth) | Date | ✅ | **核心路由** | Youth Mobility (18-30)、New Entrant rate (<26)、退休签证等 |
| 当前所在地 (Current Location) | Picker | ✅ | **核心路由** | 境内 (In UK) vs 境外 (Outside UK) — 决定是否需要 Entry Clearance vs 签证变更/续签 |

**即时反馈**：
> ✅ 基本信息已保存。接下来告诉我你在英国的签证情况。

**设计注意**：
- 国籍不用 200 国全列出，按常见移民来源国排序：中国、印度、巴基斯坦、尼日利亚、菲律宾、美国、加拿大、澳大利亚… + 搜索
- 「当前所在地」不是城市，而是**境内/境外**二选一 — 这比城市名更有路由价值
- 如果选「In UK」，追问「在英国哪个城市」（次要字段）

---

### Step 2: 你的签证 (Your Visa)

> **AI 路由作用**：当前签证类型是路径分析的起点，决定了能转换到哪些路径

| 字段 | 类型 | 必填 | AI 路由作用 | 说明 |
|------|------|------|-------------|------|
| 当前签证状态 | Segment | ✅ | **核心路由** | 三选一：① 有签证在英国 ② 在英国但签证已过期 ③ 还没有英国签证（境外） |
| 签证类型 (Visa Type) | Picker | ✅* | **核心路由** | Skilled Worker / Student / Graduate / Spouse / Visitor / BNO / 其他... + "不确定" |
| 签证起始日期 | Date | ✅* | 时长计算 | 用于计算累计居留时间 |
| 签证到期日期 | Date | ✅* | **到期监控** | 触发到期提醒体系 |
| 之前是否持有过其他英国签证 | Toggle | ❌ | 居留连续性 | 如果 Yes，后续可补充历史签证 |

> `*` 仅在选择「有签证在英国」时必填

**签证类型列表**（按使用频率排序）：

```
工作类
├── Skilled Worker Visa (工作签证)
├── Health & Care Worker Visa (医护工签)
├── Global Talent Visa (全球人才签证)
├── Innovator Founder Visa (创新创始人签证)
├── Scale-up Visa
├── Graduate Visa (毕业生签证)

学生类
├── Student Visa (学生签证)
├── Child Student Visa

家庭类
├── Spouse/Partner Visa (配偶签证)
├── Parent Visa
├── UK Ancestry Visa

其他
├── Youth Mobility Scheme (青年交流计划)
├── BNO Visa (英国国民(海外)签证)
├── Visitor (访问签证)
├── Asylum/Humanitarian
├── EU Settlement Scheme (欧盟定居计划)
├── 不确定 / 其他
```

**即时反馈**：
> 🛂 Skilled Worker Visa，2024 年 6 月签发。剩余约 462 天。

**设计注意**：
- 「不确定」选项很重要 — 有些人真不知道自己什么签证（尤其是通过中介办的）
- 选「不确定」时提示「你可以拍一张 BRP 卡的照片，我们帮你识别」（预留 OCR 入口）
- 签证已过期是一个敏感状态，用**不带惊吓感**的措辞处理：「没关系，我们来看看你的选项」

---

### Step 3: 你的生活 (Your Situation)

> **AI 路由作用**：家庭状况影响签证路径（配偶签证通道）、收入门槛（家庭成员越多门槛越高）、申请费用计算

| 字段 | 类型 | 必填 | AI 路由作用 | 说明 |
|------|------|------|-------------|------|
| 婚姻状况 | Picker | ✅ | **核心路由** | 单身 / 已婚 / 同居伴侣 / 离异 — 决定配偶签证通道是否可用 |
| 配偶/伴侣国籍 | Picker | 条件必填 | **核心路由** | 仅婚姻/伴侣状态时显示。配偶是 British Citizen / ILR holder → 可走配偶签证路线 |
| 配偶/伴侣是否在英国 | Toggle | 条件必填 | 路径判断 | 决定 Partner Visa (in UK) vs Partner Entry Clearance (outside UK) |
| 子女数 | Stepper (0-10) | ✅ | 费用+门槛 | 影响 IHS 费用、收入门槛（每多一个 dependant，最低工资要求增加）|
| 当前职业状态 | Picker | ✅ | **核心路由** | 全职工作 / 兼职 / 学生 / 自雇 / 未就业 / 其他 — 影响签证类型适配 |
| 年收入（大约） | Segment | ❌ | 资格预判 | <£26k / £26k-£38.7k / £38.7k-£50k / £50k+ / 不方便透露。用区间而非精确数字降低抗拒感 |

**即时反馈**：
> 👨‍👩‍👧 了解了！你的家庭情况会影响签证的收入要求和费用计算，我们已记录。

**设计注意**：
- 年收入用**区间**而非精确数字 — 用户对金钱敏感，区间大幅降低拒答率
- £38,700 是 Skilled Worker 的关键分水岭，这个分界点必须体现在区间设计中
- 婚姻状况选「已婚/同居」后动态展开配偶字段 — 渐进展示，不一次堆太多

---

### Step 4: 你的目标 (Your Goal)

> **AI 路由作用**：目标决定了分析方向 — 不同目标对应完全不同的条件检查清单

| 字段 | 类型 | 必填 | AI 路由作用 | 说明 |
|------|------|------|-------------|------|
| 移民目标 | Card 选择 | ✅ | **决定分析方向** | 见下方目标卡片设计 |
| 最关心的问题 | Multi-select Tags | ❌ | 优先级排序 | 帮 AI 确定分析报告中优先展示哪些内容 |

**目标卡片设计**（每个目标一张卡片，带图标+简短描述）：

```
┌─────────────────────────────────┐
│ 🏡 永久居留 (ILR)               │
│ 获得在英国无限期居留的权利       │
│ 通常需要连续合法居留 5 年        │
└─────────────────────────────────┘

┌─────────────────────────────────┐
│ 🇬🇧 英国国籍 (British Citizen)  │
│ 成为英国公民，获得英国护照       │
│ 通常需要先获得 ILR + 额外 1 年  │
└─────────────────────────────────┘

┌─────────────────────────────────┐
│ 🔄 续签当前签证                  │
│ 延长当前签证的有效期             │
│ 通常需要在签证到期前 28 天内申请 │
└─────────────────────────────────┘

┌─────────────────────────────────┐
│ 💼 换工作 / 换雇主               │
│ 在英国更换雇主或工作             │
│ Skilled Worker 需要新的 CoS     │
└─────────────────────────────────┘

┌─────────────────────────────────┐
│ 🎓 毕业后留英                    │
│ 学生签证结束后继续留在英国       │
│ Graduate Visa 或转 Skilled Worker│
└─────────────────────────────────┘

┌─────────────────────────────────┐
│ 👨‍👩‍👧 家人来英国                    │
│ 为配偶/子女/父母申请来英国       │
│ 需要满足收入和住房要求           │
└─────────────────────────────────┘

┌─────────────────────────────────┐
│ 🤔 我还不确定                    │
│ 先了解我有哪些选项               │
│ 系统会基于你的情况推荐路径       │
└─────────────────────────────────┘
```

**「最关心的问题」标签**（可多选，可跳过）：

```
[ 签证快到期了 ]  [ 想换工作 ]  [ 离境天数 ]
[ 英语考试 ]      [ 费用预算 ]  [ 家人签证 ]
[ 不知道怎么开始 ] [ 拒签风险 ]  [ 时间规划 ]
```

**即时反馈**（提交后进入 AI 分析 loading 态）：
> 🔍 正在分析你的移民路径...
> 基于你的国籍、签证类型和目标，我们正在匹配最相关的移民规则和路径。

---

## 3. AI 路由匹配逻辑

Onboarding 数据收集完成后，AI 基于以下维度匹配知识库：

```
输入向量:
{
  nationality: "Chinese",
  age: 28,
  location: "in_uk",
  visaType: "skilled_worker",
  visaStart: "2024-06-15",
  visaEnd: "2027-06-14",
  maritalStatus: "married",
  partnerNationality: "Chinese",
  partnerInUK: true,
  children: 0,
  employmentStatus: "full_time",
  incomeRange: "38.7k-50k",
  goal: "ilr",
  concerns: ["departure_days", "english_test"]
}
```

**AI 匹配输出**：

```
{
  eligiblePathways: [
    {
      name: "Skilled Worker → ILR",
      confidence: 0.95,
      timelineYears: 5,
      conditions: [
        { name: "连续居留 5 年", status: "in_progress", current: "2y", target: "5y" },
        { name: "年收入 ≥ £38,700", status: "likely_met", note: "income range suggests met" },
        { name: "离境 ≤ 180天/年", status: "unknown", note: "no travel data yet" },
        { name: "英语 B1+", status: "unknown", note: "not provided" },
      ],
      nextSteps: ["录入出入境记录", "上传英语成绩"]
    },
    {
      name: "Skilled Worker → ILR → 入籍",
      confidence: 0.90,
      timelineYears: 7,
      additionalConditions: [
        { name: "Life in the UK 考试", status: "not_started" },
        { name: "品格要求", status: "unknown" }
      ]
    }
  ],
  risks: [
    { level: "info", message: "配偶也持签证，建议同步规划" },
    { level: "action", message: "尚未录入出入境记录，无法评估离境天数" }
  ],
  knowledgeBaseRefs: [
    "Continuous_Residence.pdf",
    "English_Language_PBS.pdf",
    "Skilled_Worker_guidance.pdf"
  ]
}
```

---

## 4. 字段与知识库路由映射表

| 字段 | 匹配的知识库维度 | 影响的分析结果 |
|------|----------------|---------------|
| **国籍** | Immigration Rules Appendix: Nationals | 可申请签证类型、是否免签入境、英联邦特殊通道 |
| **年龄** | Youth Mobility (18-30)、New Entrant (<26) | 工资门槛折扣、YMS 资格 |
| **境内/境外** | Switch vs Entry Clearance rules | 申请方式（境内变更 vs 境外申请） |
| **签证类型** | 各签证 Policy Guidance | 当前权利、限制、可转换路径 |
| **签证日期** | Continuous Residence guidance | 累计居留时长、到期预警 |
| **婚姻 + 配偶国籍** | Family route guidance | 配偶签证通道是否可用（英国公民配偶 = 快速路径） |
| **子女数** | Immigration & Nationality fees | IHS 费用计算、收入门槛加成 |
| **职业状态** | Skilled Worker / Student guidance | 当前签证合规性、可选路径 |
| **年收入区间** | Salary threshold tables | ILR/续签是否达标、New Entrant 适用性 |
| **目标** | 路径选择 | 条件检查清单、时间线规划 |
| **关心的问题** | 分析报告优先级 | 优先展示哪些条件和风险 |

---

## 5. 表单交互设计要点

### 渐进引导 vs 一次收集

```
Step 1 (30秒)     Step 2 (45秒)      Step 3 (45秒)      Step 4 (30秒)
你是谁 ──────────→ 你的签证 ─────────→ 你的生活 ─────────→ 你的目标
  姓名               签证状态            婚姻状况             目标卡片
  国籍               签证类型            配偶信息             关心的问题
  生日               起止日期            子女数
  所在地                                 职业
                                        收入（可跳过）

                    总计 ≈ 2.5 分钟
```

### 条件展开（Progressive Disclosure）

- 「当前所在地 = In UK」→ 展开「在英国哪个城市」
- 「签证状态 = 有签证」→ 展开签证类型 + 日期
- 「签证状态 = 已过期」→ 展开「过期多久了」+ 温和引导
- 「签证类型 = 不确定」→ 展开「上传 BRP 照片」入口
- 「婚姻 = 已婚/同居」→ 展开配偶国籍 + 是否在英国
- 「目标 = 我不确定」→ 不展开条件清单，AI 自动推荐

### 跳过机制

- Step 1, 2: 不可跳过（最小必要数据）
- Step 3: 年收入可跳过
- Step 4: 「关心的问题」可跳过

### 错误状态

- 到期日期早于起始日期 → inline 提示
- 年龄 < 16 → 提示「未满 16 岁可能需要不同的签证路径」
- 签证过期 + 境内 → 温和提示，不恐吓

---

## 6. 数据模型（与 App 对接）

```swift
struct OnboardingProfile {
    // Step 1
    var givenName: String
    var familyName: String
    var chineseName: String?
    var nationality: String           // ISO 3166-1 alpha-2
    var dateOfBirth: Date
    var isInUK: Bool
    var cityInUK: String?

    // Step 2
    var visaStatus: VisaStatus        // .hasVisa / .expired / .noVisa
    var visaType: VisaType?
    var visaStartDate: Date?
    var visaEndDate: Date?
    var hadPreviousVisa: Bool?

    // Step 3
    var maritalStatus: MaritalStatus  // .single / .married / .partner / .divorced
    var partnerNationality: String?
    var partnerInUK: Bool?
    var numberOfChildren: Int
    var employmentStatus: EmploymentStatus
    var incomeRange: IncomeRange?     // optional

    // Step 4
    var immigrationGoal: ImmigrationGoal
    var concerns: [Concern]
}

enum VisaStatus { case hasVisa, expired, noVisa }
enum MaritalStatus { case single, married, civilPartner, divorced, widowed }
enum EmploymentStatus { case fullTime, partTime, student, selfEmployed, unemployed, other }
enum IncomeRange { case under26k, range26to38, range38to50, over50k, preferNotToSay }
enum ImmigrationGoal { case ilr, citizenship, renewal, changeEmployer, postStudy, familyReunion, unsure }
enum Concern: String, CaseIterable {
    case visaExpiring, changeJob, departureDays, englishTest
    case budget, familyVisa, dontKnowWhereToStart, refusalRisk, timeline
}
```

---

## 7. 与现有 App 的差异

当前 App (OnboardingFlow.swift) 只有 3 步：Welcome → 姓名/国籍/城市 → 签证类型/目标。

**需要增强的部分**：

| 维度 | 当前 | 设计目标 | 差距 |
|------|------|---------|------|
| 字段数 | ~6 | ~16 (含条件字段) | 需扩充 |
| 签证状态处理 | 只有「有签证」 | 有签证 / 过期 / 无签证 三态 | 需新增 |
| 家庭信息 | 无 | 婚姻 + 配偶 + 子女 | 需新增 |
| 职业/收入 | 无 | 职业状态 + 收入区间 | 需新增 |
| 目标设计 | 3 个文字选项 | 7 张目标卡片 | 需重做 |
| 即时反馈 | 无 | 每步 AI 反馈 | 需新增 |
| 条件展开 | 无 | 6 个动态展开 | 需新增 |
| AI 分析 | 无 | 路径匹配 + 条件检查 | 核心新功能 |
