# Assessment Questions Design

## 设计原则

### 为什么需要 Assessment Questions？

签证申请表中有大量字段**无法从上传文档中直接提取**。Assessment Questions 的目标是：**通过最少的问题，显式声明文档无法直接提供的上下文信息，为 Profile 构建和自动填表提供完整输入。**

### 信息来源分类

| 来源 | 例子 | 获取方式 |
|-----|------|---------|
| **文档可提取** | 姓名、护照号、出生日期、签发日期 | OCR + LLM 提取，**不需要问** |
| **文档可推断但需确认** | 国籍（从护照）、婚姻状况（从结婚证） | 提取后在 checklist 中确认，**不需要问** |
| **文档完全无法提供** | 申请意图、dependants 数量、sponsor 身份、收入来源方式 | **必须通过 Assessment 问** |
| **条件分支触发** | 是否在英国境内、是否首次申请 | **必须通过 Assessment 问**，决定后续材料清单和表单结构 |

### 设计约束

1. **只问文档回答不了的** — 能从护照/银行流水/在职证明提取的一律不问
2. **每个问题必须有明确用途** — 要么映射到 schema 字段、要么触发条件分支、要么影响材料清单
3. **问题数量最少化** — 每种签证 6-10 个（含条件展开）
4. **渐进式展开** — 先问核心分流问题，条件满足时再展开子问题
5. **中英双语** — 所有问题和选项提供中英文
6. **答案直接映射 Profile** — 每个答案对应 schema 中的具体字段路径

---

## 1. Skilled Worker 签证

**核心场景**：申请人拿到雇主 sponsor 的 CoS，申请工作签证来英/续签/转签。

### 不可提取字段分析

| Schema 字段路径 | 描述 | 为什么文档无法提供 |
|---|---|---|
| `applicationDetails.applicationLocation` | 申请地点（境内/境外） | 主观状态 |
| `sponsorshipDetails.certificateOfSponsorshipNumber` | CoS 编号 | 口头/邮件告知，无标准文件格式 |
| `sponsorshipDetails.sponsorName` | 雇主名称 | 可从 offer letter 提取，但 CoS 未必有文件 |
| `familyApplication.partnerOrChildrenApplying` | 是否有家属同行 | 主观意图 |
| `familyApplication.membersApplyingWithYou` | 家属详情 | 主观意图 |
| `financialDetails.maintenanceCertification` | 雇主是否担保生活费 | 需明确声明 |
| `healthAndMedical.tuberculosisTest.isRequired` | 是否需要 TB 测试 | 取决于申请地点 |

### Assessment Questions

| # | ID | Question | 问题 | 类型 | 选项 | 映射字段 / 触发逻辑 |
|---|---|---|---|---|---|---|
| 1 | `sw-location` | Are you currently in the UK? | 您目前是否在英国境内？ | boolean | — | → `applicationDetails.applicationLocation`; 触发：决定 new/switch/extend、TB test、BRP 需求 |
| 2 | `sw-app-type` | What type of application is this? | 申请类型？ | single-choice | `new` 首次 / `extension` 续签 / `switch` 转签 | 条件：展示选项受 `sw-location` 影响; → 影响整个表单结构 |
| 3 | `sw-cos-number` | CoS reference number? | CoS 编号？ | text | 格式校验 | → `sponsorshipDetails.certificateOfSponsorshipNumber` |
| 4 | `sw-sponsor-name` | Sponsor (employer) name? | 担保雇主名称？ | text | — | → `sponsorshipDetails.sponsorName`; 用于交叉验证 |
| 5 | `sw-salary` | Gross annual salary (GBP)? | 年薪总额（英镑）？ | number | min: 38700 | → `sponsorshipDetails.grossAnnualSalary`; 预警不达标 |
| 6 | `sw-has-dependants` | Are any dependants applying with you? | 是否有家属一同申请？ | boolean | — | → `familyApplication.partnerOrChildrenApplying`; 触发 dependants 模块 |
| 7 | `sw-dependants-detail` | Dependant details? | 家属信息？ | structured | 姓名 + 关系 + DOB | 条件：`sw-has-dependants = true`; → `familyApplication.membersApplyingWithYou[]` |
| 8 | `sw-maintenance` | Will your employer certify maintenance? | 雇主是否担保生活费？ | boolean | — | → `financialDetails.maintenanceCertification.isCertifiedByCompany`; 决定是否需要 28 天银行流水 |

**问题数**：5-8（含条件展开）

---

## 2. Visitor 签证（Standard Visitor）

**核心场景**：申请人从境外申请短期访问签证。

### 不可提取字段分析

| Schema 字段路径 | 描述 | 为什么文档无法提供 |
|---|---|---|
| `visitPurpose.mainPurpose` | 访问目的 | 纯主观意图 |
| `visitPurpose.visitingOrganisations` | 访问的机构 | 邀请函可能未提供 |
| `travelArrangements.travelCompanions` | 同行人 | 主观计划 |
| `accommodationInUK.stayType` | 住宿类型 | 主观安排 |
| `tripCost.whoIsPaying` | 谁支付费用 | 需明确声明 |
| `immigrationHistory` | 拒签/遣返历史 | 文档不会主动呈现负面历史 |

### Assessment Questions

| # | ID | Question | 问题 | 类型 | 选项 | 映射字段 / 触发逻辑 |
|---|---|---|---|---|---|---|
| 1 | `vis-purpose` | Main purpose of your visit? | 访问英国的主要目的？ | single-choice | `tourism` 旅游探亲 / `business` 商务 / `transit` 过境 / `academic` 学术 / `marriage` 结婚 / `medical` 医疗 / `study` 短期学习 / `other` 其他 | → `visitPurpose.mainPurpose`; 核心分流：决定表单结构和材料类别 |
| 2 | `vis-funding` | Who is funding this trip? | 谁支付旅行费用？ | single-choice | `self` 本人 / `sponsor` 邀请方 / `employer` 雇主 / `other` 其他 | → `tripCost.whoIsPaying`; 决定需要谁的财务证明 |
| 3 | `vis-uk-host` | Do you have a host/inviter in the UK? | 在英国是否有接待人？ | boolean | — | 触发 host 信息模块; → `accommodationInUK.hostDetails` |
| 4 | `vis-host-relationship` | Relationship to UK host? | 与英国接待人的关系？ | single-choice | `family` 家人 / `friend` 朋友 / `business` 商务 / `organisation` 机构 | 条件：`vis-uk-host = true`; → `accommodationInUK.hostRelationship` |
| 5 | `vis-accommodation` | Where will you stay? | 住宿安排？ | single-choice | `host` 接待人家 / `hotel` 酒店 / `other` 其他 | → `accommodationInUK.stayType`; 决定住宿证明类型 |
| 6 | `vis-companions` | Travelling with anyone? | 是否有同行人？ | boolean | — | → `travelArrangements.travelCompanions`; 影响 group application |
| 7 | `vis-previous-refusal` | Ever been refused a UK visa or entry? | 是否曾被拒签或拒绝入境？ | boolean | — | → `immigrationHistory.hasRefusal`; 风险预警，影响申请策略 |
| 8 | `vis-previous-uk-visit` | Have you visited the UK before? | 是否曾访问过英国？ | boolean | — | → `ukTravelHistory.hasVisitedUK`; 旅行历史完整性 |

**问题数**：6-8（含条件展开）

---

## 3. Partner 签证（Outside UK — Appendix FM）

**核心场景**：申请人在英国境外，首次申请与英国公民/永居配偶团聚。

### 不可提取字段分析

| Schema 字段路径 | 描述 | 为什么文档无法提供 |
|---|---|---|
| `sexRelationship.relationshipStatus` | 关系类型 | 结婚证可推断，但 unmarried/fiancée 无标准文件 |
| `sponsor.sponsorImmigrationStatus` | 担保人移民身份 | 需要 sponsor 的文件，申请人上传的材料中不一定有 |
| `sponsor.sponsorName` | 担保人全名 | 核心关联字段 |
| `sponsorFinance.incomeSource` | 收入来源类型 | 决定整个财务材料方向 |
| `sponsorFinance.whoseIncome` | 用谁的收入 | 需明确声明 |
| `familyInformation.dependants` | 随行子女 | 主观意图 |
| `language.evidenceType` | 英语证明方式 | 需提前确认以准备正确材料 |
| `sexRelationship.hasBeenMarriedOrCivilPartner` | 是否有前任配偶 | 文档可能不主动呈现 |
| `sponsor.sponsorPreviousPartners` | 担保人是否有前任 | 担保人的隐私信息 |

### Assessment Questions

| # | ID | Question | 问题 | 类型 | 选项 | 映射字段 / 触发逻辑 |
|---|---|---|---|---|---|---|
| 1 | `fmo-relationship` | Relationship to UK sponsor? | 与英国担保人的关系？ | single-choice | `spouse` 配偶 / `civil-partner` 民事伴侣 / `unmarried` 未婚伴侣(2年+) / `fiancee` 未婚夫/妻 | → `sexRelationship.relationshipStatus`; 核心分流 |
| 2 | `fmo-sponsor-name` | Sponsor's full name? | 担保人全名？ | text | — | → `sponsor.givenName` + `sponsor.familyName` |
| 3 | `fmo-sponsor-status` | Sponsor's immigration status? | 担保人移民身份？ | single-choice | `british` 英国公民 / `ilr` 永居 / `settled` 欧盟定居 / `refugee` 难民 | → `sponsor.sponsorImmigrationStatus` |
| 4 | `fmo-income-source` | How will financial requirement (£29,000/yr) be met? | 如何满足财务要求？ | single-choice | `employment` 工作 / `self-employed` 自雇 / `savings` 存款 / `combined` 混合 / `pension` 养老金 | → `sponsorFinance.incomeTypeSelection` |
| 5 | `fmo-whose-income` | Whose income? | 用谁的收入？ | single-choice | `sponsor` 担保人 / `applicant` 申请人 / `both` 双方 | → 决定需要谁的 payslips + bank statements |
| 6 | `fmo-has-children` | Any children applying as dependants? | 是否有子女随行？ | boolean | — | → `familyInformation.hasDependants`; 影响财务门槛 |
| 7 | `fmo-children-count` | How many dependent children? | 随行子女人数？ | number | 条件：`fmo-has-children = true` | → `familyInformation.dependants[]` 长度 |
| 8 | `fmo-english` | How will English requirement be met? | 如何满足英语要求？ | single-choice | `selt` SELT / `degree` 英语学位 / `exempt-nationality` 国籍豁免 / `exempt-other` 其他豁免 | → `language.evidenceType` |
| 9 | `fmo-previous-partner` | Has applicant or sponsor had previous partners? | 申请人或担保人是否有前任？ | single-choice | `neither` 都没有 / `applicant` 申请人有 / `sponsor` 担保人有 / `both` 都有 | → `sexRelationship.hasBeenMarriedOrCivilPartner` + `sponsor.hasPreviousPartners` |

**问题数**：7-9（含条件展开）

---

## 4. Partner 签证（In UK — FLR(M) 续签/转签）

**核心场景**：申请人已在英国境内，申请配偶签证续签或从其他签证转签到配偶路径。

### 与 Outside UK 的关键差异

| 维度 | Outside UK | In UK |
|-----|-----------|-------|
| 申请类型 | 首次入境 | 续签 (extension) 或转签 (switch) |
| 核心问题 | 关系真实性 + 财务门槛 | 同居持续性 + 续签阶段 + 财务门槛 |
| 财务门槛 | £29,000（新申请） | £29,000（新标准）或 £18,600（2024年4月前首申的续签） |
| 额外字段 | — | `stageOfExtension`、`absences`、`howEnteredUK`、`currentPermission` |
| 住宿 | 境外安排 | 已有住所，需证明 |
| Sponsor benefits | 需提前确认 | 需确认是否领取 permitted benefits（影响财务要求免除） |

### 不可提取字段分析

| Schema 字段路径 | 描述 | 为什么文档无法提供 |
|---|---|---|
| `start.categoryOfLeave` | 申请类别（Partner/Parent/Other） | 主观选择 |
| `application.firstTimeApplyingForPartnerRouteVisa` | 是否首次申请配偶路径 | 决定续签阶段 |
| `application.stageOfExtension` | 续签阶段（第1次/第2次/申请ILR） | 决定后续路径和材料 |
| `application.relationshipToPartner.relationshipType` | 关系类型 | 同 Outside UK |
| `application.partnerInUK.partnerStatus` | 担保人身份 | 同 Outside UK |
| `application.doYouHaveAPreviousPartner` | 是否有前任 | 文档不主动呈现 |
| `application.doYouHaveNonApplicantChildrenFamily` | 是否有未随行子女 | 主观声明 |
| `finance.permittedBenefits` | 担保人是否领取特定残疾/护理津贴 | 决定是否免除财务门槛 |
| `finance.incomeTypeSelection` | 收入来源类型 | 同 Outside UK |
| `finance.homeDetails.homeOwnership` | 住房所有权 | 需声明 |

### Assessment Questions

| # | ID | Question | 问题 | 类型 | 选项 | 映射字段 / 触发逻辑 |
|---|---|---|---|---|---|---|
| 1 | `fmi-app-type` | First application or extension on partner route? | 首次申请还是续签？ | single-choice | `first` 首次（转签）/ `extension` 续签 | → `application.firstTimeApplyingForPartnerRouteVisa`; 核心分流 |
| 2 | `fmi-extension-stage` | Which stage of extension? | 续签阶段？ | single-choice | `first-ext` 第1次续签 / `second-ext-5yr` 第2次(5年) / `second-ext-ilr` 第2次申请ILR / `third-ext-10yr` 第3次(10年) / `third-ext-ilr` 第3次申请ILR | 条件：`fmi-app-type = extension`; → `application.stageOfExtension` |
| 3 | `fmi-relationship` | Relationship to partner? | 与伴侣的关系？ | single-choice | `spouse` 配偶 / `civil-partner` 民事伴侣 / `unmarried` 未婚伴侣 / `fiancee` 未婚夫/妻 | → `application.relationshipToPartner.relationshipType` |
| 4 | `fmi-sponsor-name` | Partner/sponsor's full name? | 伴侣全名？ | text | — | → `application.partnerNameList` |
| 5 | `fmi-sponsor-status` | Partner's immigration status? | 伴侣移民身份？ | single-choice | `british` 英国公民 / `settled` 永居/定居 / `refugee` 难民 / `other` 其他 | → `application.partnerInUK.partnerStatus` |
| 6 | `fmi-permitted-benefits` | Does partner receive disability/carer's benefits? | 伴侣是否领取残疾/护理津贴？ | boolean | — | → `finance.permittedBenefits`; yes → 免除财务门槛 |
| 7 | `fmi-income-source` | How will financial requirement be met? | 如何满足财务要求？ | single-choice | `employment` 工作 / `self-employed` 自雇 / `savings` 存款 / `combined` 混合 / `pension` 养老金 | 条件：`fmi-permitted-benefits = false`; → `finance.incomeTypeSelection` |
| 8 | `fmi-has-children` | Do you have children (applying or not)? | 是否有子女？ | boolean | — | → `application.doYouHaveNonApplicantChildrenFamily`; 影响财务门槛和住房 |
| 9 | `fmi-previous-partner` | Has applicant or partner had previous partners? | 是否有前任？ | boolean | — | → `application.doYouHaveAPreviousPartner`; 触发前任详情 |
| 10 | `fmi-housing` | Do you own or rent your home? | 住房产权？ | single-choice | `own` 自有 / `rent` 租赁 / `neither` 都不是 | → `finance.homeDetails.homeOwnership` |

**问题数**：7-10（含条件展开）

---

## 5. 入籍（Naturalisation — Form AN）

**核心场景**：已持永居 12 个月+，在英国居住满 5 年（或配偶为英国公民则 3 年），申请英国国籍。

### 不可提取字段分析

| Schema 字段路径 | 描述 | 为什么文档无法提供 |
|---|---|---|
| `indefiniteLeave.basisOfSettlement` | 永居基础 | ILR letter 可推断，但需确认具体类别 |
| `indefiniteLeave.dateGranted` | 获得永居日期 | BRP/ILR letter 可提取，但作为资格校验需提前确认 |
| `relationship.maritalStatus` | 婚姻状况（是否与英国公民结婚） | 决定 3 年 vs 5 年居住要求 |
| `residenceRequirements.absences` | 离境天数 | 无法从文档提取，需自行申报 |
| `lifeInUKTest.hasPassed` | 是否通过 Life in UK | 前置条件，证书可提取但需确认 |
| `referees` | 推荐人信息 | 完全无文档来源 |
| `criminalityAndCharacter` | 犯罪记录 | 文档不主动呈现 |
| `knowledgeOfEnglish.evidenceType` | 英语证明方式 | 需提前确认 |

### Assessment Questions

| # | ID | Question | 问题 | 类型 | 选项 | 映射字段 / 触发逻辑 |
|---|---|---|---|---|---|---|
| 1 | `nat-basis` | Basis for naturalisation? | 入籍基础？ | single-choice | `ilr` 永居 / `settled-status` 欧盟定居 / `spouse-of-british` 英国公民配偶 | → `indefiniteLeave.basisOfSettlement` |
| 2 | `nat-ilr-date` | When granted ILR/Settled Status? | 何时获得永居？ | date | DD-MM-YYYY | → `indefiniteLeave.dateGranted` |
| 3 | `nat-marital-status` | Current marital status? | 婚姻状况？ | single-choice | `married-british` 与英国公民结婚 / `married-non-british` 其他 / `civil-partner` 民事伴侣 / `single` 单身 / `divorced` 离异 / `widowed` 丧偶 | → `relationship.maritalStatus` |
| 4 | `nat-absences` | Absent >450 days (5yr) or >90 days (12mo)? | 离境是否超标？ | boolean | — | → `residenceRequirements.absences` |
| 5 | `nat-life-in-uk` | Passed Life in the UK test? | 是否通过 Life in UK？ | boolean | — | → `lifeInUKTest.hasPassed` |
| 6 | `nat-english` | How will English requirement be met? | 如何满足英语要求？ | single-choice | `selt` SELT / `degree` 英语学位 / `exempt` 豁免 | → `knowledgeOfEnglish.evidenceType` |
| 7 | `nat-referees` | Do you have two referees? | 是否有两名推荐人？ | boolean | — | → `referees` |
| 8 | `nat-criminal` | Any criminal convictions? | 是否有犯罪记录？ | boolean | — | → `criminalityAndCharacter` |

**问题数**：8

---

## 数据结构设计

```typescript
interface AssessmentQuestion {
  id: string;                        // 唯一标识，格式：{visa-prefix}-{field}
  visaTypes: VisaType[];             // 适用的签证类型
  question: string;                  // 英文问题
  questionZh: string;                // 中文问题
  type: 'boolean' | 'single-choice' | 'text' | 'number' | 'date' | 'structured';
  options?: AssessmentOption[];       // type = single-choice 时
  pattern?: string;                  // type = text 时的正则校验
  min?: number;                      // type = number 时
  required: boolean;

  // 条件显示：父问题答案满足条件时才展示
  dependsOn?: {
    questionId: string;
    value: any;
    operator?: 'eq' | 'neq' | 'in';  // 默认 eq
  };

  // Profile 映射：答案直接写入 profile 的哪个字段
  mapsTo?: string[];                 // schema 字段路径

  // 材料清单影响：答案决定需要哪些 evidence module
  affectsModules?: string[];

  // 预警规则：答案触发风险提示
  warnings?: AssessmentWarning[];

  order: number;                     // 显示顺序
}

interface AssessmentOption {
  value: string;
  label: string;
  labelZh: string;
}

interface AssessmentWarning {
  condition: any;                    // 触发条件
  message: string;
  messageZh: string;
  severity: 'info' | 'warning' | 'blocker';
}

type VisaType = 'skilled-worker' | 'visitor' | 'partner-outside-uk' | 'partner-in-uk' | 'naturalisation';
```

---

## 问题总量统计

| 签证类型 | 必答 | 条件展开 | 合计 | 不可提取字段覆盖 |
|---------|-----|---------|-----|----------------|
| Skilled Worker | 5 | 3 | **8** | 7 |
| Visitor | 6 | 2 | **8** | 6 |
| Partner (Outside UK) | 7 | 2 | **9** | 9 |
| Partner (In UK) | 7 | 3 | **10** | 10 |
| Naturalisation | 8 | 0 | **8** | 8 |
| **总计** | **33** | **10** | **43** | — |

---

## 与 Retainer #1828 的对照验证

以 Retainer #1828（Ali Khan — Spouse Visa Extension, In UK）验证 **Partner In UK** 问卷：

### 文档可提取（不需要问）

| 信息 | 来源 | Schema 字段 |
|------|------|------------|
| 姓名：Ali Khan | 护照 | `personalDetails.fullNameAsOnPassport` |
| 国籍：Pakistani | 护照 | `personalDetails.countryOfNationality` |
| 地址：123 High Road, London | 在职证明/银行流水 | `standardCorrespondenceAddress` |
| 年薪：£40,000 | payslips / employer letter | `finance.employmentIncomeList` |
| 当前签证到期：07/03/2026 | BRP | `currentUKImmigrationStatusDates.expiryDate` |
| 英语水平：B1 SELT | SELT 证书 | `englishLanguageTestCertificate` |

### 必须通过 Assessment 获取（文档无法提供）

| 问题 ID | 答案（从 retainer 推断） | 验证 |
|---------|------------------------|------|
| `fmi-app-type` | `extension` | ✅ "Spouse Visa extension" |
| `fmi-extension-stage` | `first-ext` | ✅ 首次续签（2023→2026） |
| `fmi-relationship` | `spouse` | ✅ "British wife, Hannah Khan" |
| `fmi-sponsor-name` | "Hannah Khan" | ✅ 核心字段 |
| `fmi-sponsor-status` | `british` | ✅ "British wife" |
| `fmi-permitted-benefits` | `false` | 未提及 → 需问 |
| `fmi-income-source` | `employment` | ✅ "current employer since January 2022" |
| `fmi-has-children` | **?** | ⚠️ Retainer 完全未提及 → **必须问** |
| `fmi-previous-partner` | **?** | ⚠️ Retainer 未提及 → **必须问** |
| `fmi-housing` | **?** | ⚠️ 住址有但产权类型未知 → **必须问** |

**结论**：问卷能完整覆盖 retainer 中"文档无法回答"的所有关键信息，特别是子女、前任、住房产权等 retainer 完全没有提到的字段。
