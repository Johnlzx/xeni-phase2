# i-migrator.com 平台研究报告

> 日期：2026-03-07
> 方法：agent-browser 自动化遍历 + 注册账号突破付费墙
> 账号：lancet.lzx@gmail.com / Xeni2026Mig!

---

## 1. 平台概览

i-migrator.com 是一个英国签证自助指导平台，由 SRA 注册律师提供法律支持。核心功能是通过问卷引导用户找到适合的签证类型，评估资格，生成个性化文档清单。

### 平台架构（用户视角）

```
首页
├── For Individuals（6 大签证类别）
│   ├── Family and Settlement Visas
│   ├── Other and Special Route Visas
│   ├── Schengen Visas
│   ├── Study Visas
│   ├── Visit Visas
│   └── Work and Business Visas
├── For Businesses
│   ├── Sponsor Licence
│   ├── Employee Visa Management
│   ├── Skilled Worker Visa
│   └── Travel Agents
├── Free Tools
│   ├── Find My Visa（核心问卷入口）
│   ├── Eligibility Checker
│   ├── Processing Times
│   └── Salary Calculator
└── Dashboard（登录后）
    ├── Stage 1: Find My Visa
    ├── Stage 2: Check your eligibility
    ├── Stage 3: Document Assessment
    ├── Stage 4: Document Checklist and Upload（付费墙）
    ├── Stage 5: Feedback
    ├── Stage 6: Questionnaire
    ├── Stage 7: Letter of Representation
    └── Stage 8: Submit your application
```

---

## 2. 决策树结构

### Find My Visa 主问卷（Stage 1）

```
Q1: In/out of UK?
└── Outside UK
    └── Q2: Why come to UK?（6 选项）
        ├── Visit → Q3: When? → Q4: Visit reason?（15 选项）
        │   ├── Tourism → Tourist Visit ✅
        │   ├── See family/friends → [未测试]
        │   ├── Business activities → [未测试]
        │   ├── Volunteer → [未测试]
        │   ├── Transit → [未测试]
        │   ├── Paid engagement → [未测试]
        │   ├── School exchange → [未测试]
        │   ├── Recreational course → [未测试]
        │   ├── Study/placement/exam → [未测试]
        │   ├── Academic/doctor/dentist → [未测试]
        │   ├── Medical → [未测试]
        │   ├── See partner → [未测试]
        │   ├── Professional sports → [未测试]
        │   ├── Creative arts → [未测试]
        │   └── Marriage/civil partnership → [未测试]
        ├── Work → Q3: Employer or independent?
        │   ├── Employer → Q4: Employer outside UK?
        │   │   ├── No (UK) → Q5: New job or transfer?
        │   │   │   ├── New job → Q6: Has Sponsor Licence?
        │   │   │   │   ├── Yes → Skilled Worker Visa ✅
        │   │   │   │   └── No → [未测试]
        │   │   │   └── Transfer → [未测试]
        │   │   └── Yes (overseas) → [未测试]
        │   └── Independent → [未测试]
        ├── Live with partner → Q3: Relationship type?
        │   ├── Spouse → Spouse Visa ✅
        │   ├── Civil partner → [未测试]
        │   ├── Fiancé(e) → [未测试]
        │   └── Unmarried partner → [未测试]
        ├── Live with family → ❌ 未上线
        ├── Study → ❌ 未上线
        └── Business/Invest → ❌ 未上线
└── Inside UK → [未测试]
```

### Nationality Quiz（Stage 2）

国籍决定签证 vs ETA：

| 国籍类型 | 结果 | Eligibility URL |
|---------|------|----------------|
| 签证国（China, Nigeria...） | Tourist Visit Visa | /visas/eligibility_tourism/ |
| ETA 国（France, EU...） | Tourism (ETA) | /visas/eligibility_ETA_tourism/ |

特殊处理：
- China → 追加问 "是否持有港澳 SAR 护照"
- France → 无此追问
- 所有国籍 → 问 "是否有其他国籍"

### Eligibility Quiz（Stage 3）

**Visa 路径（11 题）：**

| # | 问题 | 分支影响 |
|---|------|---------|
| 1 | 是否年满 18 岁 | No → 未成年流程 |
| 2 | 是否在申请国公民 | No → 可能需要另行安排 |
| 3 | 是否有驱逐/排除/恐怖主义相关记录 | Yes → 可能不合格 |
| 4 | 是否有刑事/民事处罚记录 | Yes → 可能影响资格 |
| 5 | 是否有英国签证拒签记录 | Yes → 可能需要额外解释 |
| 6 | 是否有伴侣在英国 | Yes → 可能转向伴侣签证 |
| 7 | 停留时长 | >6 个月 → 不同签证类别 |
| 8 | 短期还是长期签证 | 长期 → 2/5/10 年签 |
| 9 | 旅游还是探访 | 探访 → 不同文档要求 |
| 10 | 资金来源（7 选项） | 影响文档清单 |
| 11 | 能否提供收入证明 | No → 可能触发风险警告 |

**ETA 路径（6 题）：** 无年龄、资金、收入证明问题，更简化。

---

## 3. Document Assessment 问卷与文档清单逻辑

### 问卷结构（~23 题 Yes/No）

每个 Yes 都会向文档清单中添加对应的材料要求：

| 问题类别 | Yes 对应的文档 |
|---------|-------------|
| 能否提供行程 | 旅行行程单 |
| 是否在读 | 学生在读证明 |
| 是否已订住宿 | 住宿预订证明 |
| 是否有子女 | 出生证明、同意书 |
| 是否有伴侣 | 关系证明材料 |
| 是否有本国家人 | 家庭关系证明（牵绊） |
| 是否有旅行保险 | 保险证明 |
| 是否有资产 | 房产/企业所有权证明 |
| 是否有工作 | 雇主信、工资单 |
| 是否自雇 | 营业执照、账目 |
| 是否有信托收入 | 信托文件 |
| 是否有养老金 | 养老金账单 |
| 是否有法院裁定收入 | 法院裁定书 |
| 是否有经济支持 | 支持协议 |
| 是否有股息分红 | 股票证书、分红记录 |
| 是否有助学金 | 大学资助信 |
| 是否有租金收入 | 租赁合同、租金流水 |
| 是否有现金存款 | 银行流水（6 个月） |
| 是否有保险理赔 | 保险文件 |
| 是否有失业/福利金 | 福利证明 |
| 是否有儿童福利 | 福利账单 |
| 是否有残障补贴 | 残障福利信 |
| 是否有产假补贴 | 产假福利信 |

### 推断的文档清单（中国籍、受雇、自费旅游 profile）

**必备：**
1. 有效护照
2. 证件照
3. 旅行行程单
4. 银行流水（6 个月）

**根据个人情况：**
5. 住宿预订（酒店或房东邀请信）
6. 家庭关系证明
7. 旅行保险
8. 资产证明（房产/企业）
9. 雇主信
10. 工资单（6 个月）
11. 存款证明

### ⚠️ 付费墙

详细的格式化清单（每个文件的具体要求说明）需要购买 Package 才能查看。但问卷问题本身已完整揭示了清单生成逻辑。

---

## 4. 对 Xeni 的价值

### 可直接使用的数据
- **决策树结构**：Find My Visa 的问卷流程可以映射到 Xeni 的签证选择引导
- **Document Assessment 逻辑**：23 个 Yes/No 问题决定文档清单的规则，可直接编码到 Xeni 的 assessment 系统
- **Eligibility 问题**：资格审查问题可以映射到 Xeni 的 case risk assessment

### 与现有 assessment-questionnaires 的关系
- 现有的 `Visitor.json` 是 **Xeni 自己设计的** pre-assessment 问卷（10 题，关注风险评估）
- i-migrator 的问卷是 **用户引导型**（30+ 题，关注文档生成）
- 两者互补：Xeni 评估风险，i-migrator 补充文档清单生成逻辑

### 未获取的数据
- Visit 下 14 个其他目的的决策树（business/transit/medical 等）
- Work → Independent 路径（可能是 Global Talent 等）
- Partner → Fiancé/Unmarried 路径
- Inside UK 的完整流程
- 付费墙后的格式化文档清单详情

---

## 5. 技术备忘

- Session state 服务端管理，回溯必须从 start URL 重新 replay
- 国籍下拉 220 个选项，`agent-browser select` 可能超时，用 `eval` 更可靠
- 部分 combobox 无 accessible label，需要用 eval 操作
- Dashboard 版问卷 URL 格式：`/dashboard/screening_advance/<quiz-slug>`
- 公开版问卷 URL：`/visas/<quiz-slug>/eligibility`
- 登录后公开版 URL 会被重定向到 `/accounts/overview`
