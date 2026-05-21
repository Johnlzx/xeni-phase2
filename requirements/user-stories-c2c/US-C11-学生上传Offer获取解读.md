# US-C11: 学生上传 Offer 获取解读

> **Epic**: 文档理解
> **优先级**: P2
> **来源**: 会议 03:53 — "比如说你是一个学生…有的人连 offer 都看不懂…有些学校给的 offer 是 conditional 的 offer…在这一块 AI 其实也能帮上挺多忙的"

## 需求背景

国际学生收到的学校 Offer 并不都是直接可入学的——很多是 Conditional Offer（有条件录取），需要满足语言成绩、学历认证、保证金等条件后才能转为 Unconditional Offer，进而申请 CAS（Confirmation of Acceptance for Studies）来办学生签证。

Jon 在会议中提到「小红书上有大量的需求」——很多学生看不懂 Offer 上的条件到底意味着什么，需要逐条翻译和解读。这是一个高频、标准化、AI 能做得很好的场景。

Xeni 已有的文档 AI 提取能力（OCR + LLM）可以直接复用——从「提取签证文档中的结构化信息」扩展到「提取和解读 Offer 中的关键条件」。

## 用户故事

**作为** 国际学生（小红）
**我想要** 上传学校 Offer 并获得 AI 解读
**以便** 了解 Offer 的类型、条件要求和下一步行动

## 验收标准 (BDD)

```gherkin
Feature: 学生上传 Offer 获取解读

  Background:
    Given 小红是一个中国留学生
    And 小红收到了一封英国大学的 Offer Letter

  Scenario: 解读 Conditional Offer
    When 小红上传 Offer Letter PDF
    Then 系统识别并提取关键信息：
      | 字段           | 值                                     |
      | 学校           | University of Manchester               |
      | 专业           | MSc Computer Science                   |
      | 录取类型       | Conditional Offer                      |
      | 开学日期       | September 2026                         |
    And 系统列出需满足的条件：
      """
      📋 你的 Offer 条件（需全部满足后转为 Unconditional）：
      
      1. 🎓 学历：本科学位证 + 成绩单（均分 80% 以上）
         → 状态：待提交
      
      2. 🗣️ 语言：IELTS 6.5（小分不低于 6.0）
         → 状态：待考试。建议在 6 月前完成。
      
      3. 💰 押金：£2,000 tuition deposit
         → 截止日期：2026-04-30
         → 注意：逾期可能导致 Offer 被撤销
      """

  Scenario: 解读 Unconditional Offer
    When 小红上传一个 Unconditional Offer
    Then 系统提示下一步：
      """
      ✅ 这是一个无条件录取（Unconditional Offer），恭喜！
      
      接下来你需要：
      1. 接受 Offer（通常在学校系统中操作）
      2. 等学校签发 CAS（用于签证申请）
      3. 准备学生签证材料（护照、CAS、资金证明、肺结核检测）
      
      需要了解学生签证申请流程吗？
      """

  Scenario: 识别风险条款
    When Offer 中包含 "This offer is subject to satisfactory ATAS clearance"
    Then 系统特别标注：
      """
      ⚠️ 你的专业需要 ATAS 安全审查
      ATAS (Academic Technology Approval Scheme) 审查通常需要 4-8 周。
      建议收到 Offer 后立即申请，以免耽误签证时间。
      申请入口：https://www.gov.uk/guidance/academic-technology-approval-scheme
      """
```
