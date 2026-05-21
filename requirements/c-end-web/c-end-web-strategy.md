# Xeni C 端 Web 产品策略

> 基于 B 端已有能力 + 19 个用户故事 + 产品规划会议讨论的综合分析

---

## 1. 战略定位：从「签证工具」到「移民入口」

### 1.1 核心洞察

会议中 Boss 说得很清楚：**掌握 C 端就掌握主动权**。

当前 Xeni B 端的业务链是：
```
律师获客（律师自己搞定）→ 材料收集（律师通过邮件/WhatsApp）→ Xeni 提取+填表 → 律师审核
```

C 端插入后变成：
```
Xeni C 端获客 → 用户自助建档 → 需要律师时 Xeni 推荐 → Xeni B 端自动填表 → 律师审核
```

**关键转变**：Xeni 从律师的「乙方工具」变成了「客户入口的甲方平台」。

### 1.2 B 端技术复用分析

| B 端已有能力 | C 端复用场景 | 复用难度 |
|-------------|-------------|---------|
| OCR + LLM 文档提取 | BRP 拍照识别签证信息、Offer 解读、文档分类 | ⭐ 低（核心能力直接复用） |
| JSON Schema 签证表单结构 | 生成个性化 checklist、条件校验 | ⭐ 低（已有 UK 全套 Schema） |
| Profile → 表单字段映射 | 用户 Profile → 律师 Case 数据无缝流转 | ⭐ 低（Layer 2 直接用） |
| LLM 结构化提取 | 对话式信息采集、邮件解读 | ⭐⭐ 中（需适配对话场景） |
| 签证条件/规则知识 | 路径规划、资格检查、风险预警 | ⭐⭐ 中（需构建规则引擎/RAG） |
| 浏览器自动填表插件 | C 端不直接使用 | — 不复用 |

**结论**：Xeni B 端 ~60% 的核心技术可以直接或低成本复用到 C 端。最大的新建投入在「规则引擎 / RAG 知识库」和「前端交互层」。

---

## 2. 优先级矩阵：19 个用户故事评估

### 2.1 评估框架

四个维度：
- **用户价值**：解决多痛的问题？频率多高？
- **获客能力**：能不能让人主动分享、自传播？
- **技术复用**：B 端已有能力能复用多少？
- **变现路径**：离「推荐律师赚钱」有多近？

### 2.2 优先级排序

#### 🔴 P0 — MVP 必须有（第一版就要上线）

| #         | 故事      | 理由                                                           |
| --------- | ------- | ------------------------------------------------------------ |
| **US-01** | 注册+建档   | 没有 Profile 什么都做不了。但注意：**用对话而不是表单**。                          |
| **US-02** | 签证状态录入  | 签证信息是一切监控的基础。BRP 拍照识别是杀手级入口——B 端 OCR 直接复用。                   |
| **US-05** | 签证到期提醒  | **最硬的刚需**。每个签证持有人都怕忘。免费提供 → 注册理由 → 留存理由。                     |
| **US-06** | 出入境追踪   | 离境天数计算器 = **独立引流工具**。可以单独做成小工具推广。会议里说「应该有人会上来 calculate 一下」。 |
| **US-10** | 对话式状态更新 | Xeni 的核心交互范式。WhatsApp/Web Chat 随时更新，不需要填表。                   |
| **US-11** | 移民问题咨询 | **最强获客入口**。签证问题是最急迫的需求——用户行为是「先搜问题 → 发现工具好用 → 再注册」，而不是「先注册 → 再找咨询」。B 端 RAG 已验证比通用 AI 准，复用成本低。可做成免费无需登录的「Ask Xeni」入口，SEO 价值极高。 |

**P0 的产品形态**：「签证状态追踪器」+「离境天数计算器」+「移民问答 AI」+ 对话式助手。三个免费钩子 + 一个注册后的管理平台。

#### 🟡 P1 — 第二版迭代（验证 P0 后的 2-4 周）

> P1 仍然是纯 ToC 服务，不涉及变现。分两条线并行推进：**路径规划** + **数据积累**。
> 文档/邮件是数据飞轮的燃料——用户持续上传 → AI 自动充实 Profile → 回答更精准、预警更准确 → 信任加深 → 上传更多。这是 B 端已验证的核心能力（文档进来 → 结构化数据出去），C 端必须尽早复用。

| #         | 故事     | 分组 | 理由                                               |
| --------- | ------ | --- | ------------------------------------------------ |
| **US-03** | 设定移民目标 | 路径 | 有了目标才有路径。P0 之后自然延伸。 |
| **US-07** | 风险预警   | 路径 | 从「被动提醒到期」进化到「主动预警风险」。需要规则引擎。 |
| **US-08** | 路径可视化  | 路径 | Journey 页面的核心。需要规则引擎支撑。 |
| **US-04** | 文档保险柜  | 数据 | **数据飞轮的入口**。用户上传 bank statement / payslip / BRP → AI 自动提取充实 Profile。B 端 OCR+LLM 直接复用，是最大的技术杠杆。没有文档积累，Profile 就是个静态表单。 |
| **US-12** | 文档解读   | 数据 | 上传 Offer / Home Office 信件 → AI 即时解读 + 提取关键信息存入 Profile。复用 B 端能力，边际成本低。 |
| **US-09** | 里程碑提醒  | 路径 | 路径规划的自然延伸。 |
| **US-13** | 邮件助理   | 数据 | 邮箱 = 被动数据收集管道。用户授权后，AI 自动扫描移民相关邮件 → 提取信息 → 充实 Profile。技术集成较重（Gmail/Outlook OAuth），但数据价值极高。 |

#### 🟢 P2 — C→B 闭环（ToC 跑通 PMF 后）

> 变现意味着新的商业模式——需要谨慎验证。等需求从用户端自然长出来再做。

| # | 故事 | 理由 |
|---|------|------|
| **US-16** | 匹配律师 | C→B 变现入口。需先有用户量和信任基础，且涉及 SRA referral fee 合规、律师期望管理等新问题。 |
| **US-17** | 提交材料给律师 | C → B 的闭环。用户 Profile + 文档保险柜里积累的数据 → 一键打包发给律师。**P1 的数据积累是这一步的前提**。 |

#### ⚪ P3 — 远期规划

| # | 故事 | 理由 |
|---|------|------|
| **US-14** | 报税工具 | 高频刚需但超出移民核心场景——可以作为独立产品线或合作方式。 |
| **US-15** | 生活问答 | 增加粘性但非核心差异化——通用 AI 能做 80%。 |
| **US-18** | 会计师等服务 | 平台化扩展——需要先验证律师推荐模式。 |
| **US-19** | 社区 | 用 Discord 低成本验证即可，不需要自建。 |

---

## 3. MVP 切入策略：「三个钩子 + 一个平台」

### 3.1 产品架构

```
┌──────────────────────────────────────────────────────┐
│                      Xeni Web                         │
│                                                       │
│  ┌────────────┐  ┌────────────┐  ┌────────────────┐  │
│  │ 🪝 Hook 1  │  │ 🪝 Hook 2  │  │  🪝 Hook 3    │  │
│  │ 签证倒计时 │  │ 离境天数   │  │  Ask Xeni     │  │
│  │ 计算器     │  │ 计算器     │  │  移民问答 AI  │  │
│  └─────┬──────┘  └─────┬──────┘  └──────┬─────────┘  │
│        │               │                │   ← 免费    │
│        │               │                │     引流    │
│        ▼               ▼                ▼             │
│  ┌───────────────────────────────────────────────┐    │
│  │  📝 注册 → 对话式 Onboarding                  │    │
│  │  (Xeni AI 引导建档，对话自然延续)              │    │
│  └──────────────────────┬────────────────────────┘    │
│                         ▼                             │
│  ┌───────────────────────────────────────────────┐    │
│  │  🏠 Dashboard                                  │    │
│  │  ┌──────┐ ┌──────┐ ┌─────────┐ ┌──────────┐  │    │
│  │  │ 签证 │ │ 离境 │ │ Action  │ │ 📄 文件  │  │    │
│  │  │ 状态 │ │ 统计 │ │ Items   │ │ 保险柜   │  │    │
│  │  └──────┘ └──────┘ └─────────┘ └──────────┘  │    │
│  │                                                │    │
│  │  💬 Xeni AI (浮动入口，基于页面 context)       │    │
│  └──────────────────────┬────────────────────────┘    │
│                         ▼                             │
│  ┌───────────────────────────────────────────────┐    │
│  │  👨‍⚖️ 推荐律师 → Profile 直传 → B 端自动填表   │    │
│  └───────────────────────────────────────────────┘    │
└──────────────────────────────────────────────────────┘
```

### 3.2 三个引流钩子（可独立使用，无需注册）

#### Hook 1：签证倒计时

```
┌─────────────────────────────────────┐
│  🛂 UK Visa Countdown               │
│                                     │
│  Select your visa type:             │
│  [Skilled Worker ▾]                 │
│                                     │
│  Visa expiry date:                  │
│  [14 / 06 / 2027]                   │
│                                     │
│         462 days                     │
│         remaining                    │
│                                     │
│  ━━━━━━━━━━━━░░░░░ 62%             │
│                                     │
│  ⚡ Sign up for smart reminders     │
│  (6mo / 3mo / 30d before expiry)   │
│                                     │
│  [Create Free Account →]            │
└─────────────────────────────────────┘
```

- 无需注册即可使用
- 计算结果页引导注册：「想在到期前收到提醒？免费注册」
- 可嵌入小红书文章、Discord Bot 输出

#### Hook 2：离境天数计算器

```
┌─────────────────────────────────────┐
│  ✈️ UK Absence Day Calculator        │
│                                     │
│  I'm applying for: [ILR ▾]         │
│  Limit: 180 days per 12 months      │
│                                     │
│  My trips outside the UK:           │
│  + China    21 days  (Dec 2025)     │
│  + France    5 days  (Mar 2026)     │
│  + [Add trip]                       │
│                                     │
│  ───────────────────────────────    │
│  Total: 26 / 180 days used          │
│  Remaining: 154 days  ✅ Safe       │
│                                     │
│  ⚡ Sign up to track automatically  │
│  [Create Free Account →]            │
└─────────────────────────────────────┘
```

- 独立小工具，可以在小红书/Twitter 推广
- 使用后引导注册：「注册后每次出行自动计算，还会在接近上限时预警」

#### Hook 3：Ask Xeni — 移民问答 AI（最强获客入口）

```
┌─────────────────────────────────────┐
│  💬 Ask Xeni                         │
│  UK Immigration AI — trained on      │
│  real immigration rules              │
│                                     │
│  ┌─────────────────────────────┐    │
│  │ What's the minimum salary   │    │
│  │ for a Software Engineer on  │    │
│  │ Skilled Worker visa?        │    │
│  └─────────────────────────────┘    │
│                                     │
│  Xeni:                               │
│  Based on SOC Code 2134 (Software   │
│  Developer), the requirement is:     │
│                                     │
│  📋 General: £38,700/yr or going    │
│     rate (£42,100), whichever is    │
│     higher → **£42,100/yr**         │
│                                     │
│  ⚡ New Entrant (70%): £29,470/yr   │
│     If: first visa / under 26 /     │
│     professional training           │
│                                     │
│  Source: Immigration Rules Appendix  │
│  Skilled Worker (Feb 2026 update)   │
│  ⚖️ This is not legal advice        │
│                                     │
│  ─────────────────────────────────  │
│  ⚡ Want personalised tracking?     │
│  Sign up to monitor your visa,      │
│  track absence days, and get        │
│  alerts when rules change.          │
│  [Create Free Account →]            │
└─────────────────────────────────────┘
```

- **SEO 价值极高**：「uk skilled worker visa salary 2026」搜索量巨大
- 无需注册，直接问——降到零的使用门槛
- 回答精准度 > ChatGPT（B 端 RAG 已验证）
- 每次回答后引导注册：「想要个性化追踪？注册后结合你的 Profile 回答更准」
- 对话有上下文记忆 → 连续追问 → 自然转化为 Onboarding 对话
- 已有用户登录后，回答可结合 Profile context 给出个性化答案
- **关键**：这是用户最急迫的场景——「我现在就有个签证问题要问」

**为什么 Hook 3 可能是最强的**：
- Hook 1/2 是「我主动想检查」→ 低频、计划性行为
- Hook 3 是「我有个问题急着要答案」→ 高频、即时性需求
- 签证问题的搜索量远大于「签证计算器」的搜索量
- 一个好的回答就能建立信任，信任是注册的前提

### 3.3 为什么是 Web 而不是 APP

会议中也讨论了这个问题。结论：

| 维度 | APP | Web |
|------|-----|-----|
| 获客成本 | 高（下载 → 安装 → 打开） | 低（点链接就到） |
| 分享性 | 差（分享链接还要下 APP） | 好（直接打开） |
| 开发成本 | 高（iOS + Android） | 低（一套代码） |
| 推广渠道 | 应用商店 SEO | 小红书/Twitter/Discord 直接链接 |
| 审核风险 | 苹果审核、需要开发者账号 | 无审核 |
| 功能限制 | 推送通知更强 | 可用 WhatsApp/Email 替代推送 |

**MVP 阶段 Web 绝对优先**。等验证 PMF 后，再做 PWA 或 native APP。

### 3.4 信息架构（Web 版）

```
Xeni Web
├── / (Landing page)
│
├── 🪝 免费工具（无需登录）
│   ├── /countdown — 签证倒计时计算器
│   ├── /calculator — 离境天数计算器
│   └── /ask — Ask Xeni 移民问答 AI ← 最强引流入口
│
├── /chat (登录后)
│   └── Xeni AI 全屏对话（包括 Onboarding）
│   └── /ask 的对话可无缝延续为注册后的 Onboarding
│
├── /dashboard (登录后)
│   ├── 签证状态卡
│   ├── 离境天数统计
│   ├── Action Items
│   └── 文件保险柜（P2）
│
├── /journey (登录后，P1)
│   ├── 路径可视化
│   └── 条件检查
│
└── /profile (登录后)
    ├── 个人信息
    ├── 签证历史
    └── 设置
```

### 3.5 Onboarding = 对话（不是表单）

会议中 Boss 明确说：「我偏向于你进来的 onboarding 是一个对话」。

```
用户注册 → 进入 Xeni AI 全屏对话

Xeni: "Welcome to Xeni! 🌏 I'm here to help you
navigate your immigration journey in the UK.

Let's start with the basics — what visa are you
currently on?"

User: "Skilled Worker"

Xeni: "Got it! When does your visa expire?"

User: "June 2027"

Xeni: "Great — you've got about 462 days left.
That's a comfortable position. 

What's your long-term goal? Are you thinking about
ILR, citizenship, or just keeping your options open?"

User: "I want to get ILR eventually"

Xeni: "Perfect! Based on your Skilled Worker visa,
the earliest you could apply for ILR is around
June 2029 — after 5 years of continuous residence.

I've set up your profile. Here's what I'll track
for you:
✅ Visa expiry countdown (462 days)
🔵 Absence days (need your travel history)
⚠️ Income requirement (£38,700+ — not yet entered)
⚠️ English language (B1 — not yet entered)

Would you like to switch to your Dashboard to see
everything at a glance? Or keep chatting?"
```

对话自然引导建档，结束后切到 Dashboard 看结果。之后用户可以随时从 Dashboard 拉起聊天。

---

## 4. 技术方案概要

### 4.1 前端
- **框架**: Next.js（SSR 对 SEO 友好，Landing page 和 Hook 工具需要被搜索到）
- **UI 库**: Tailwind + shadcn/ui（快速出 Dashboard）
- **Chat**: 自建 Chat UI（SSE streaming）
- **Auth**: NextAuth（支持 Email / Apple / Google / WeChat OAuth）

### 4.2 后端复用
- **Profile 存储**: 复用 B 端用户数据模型，新增 C 端字段
- **文档 AI**: 复用 OCR + LLM 提取流水线（BRP 识别、Offer 解读）
- **Schema 系统**: 复用签证 JSON Schema 做条件检查和 checklist 生成
- **Chat AI**: 新建——基于 LLM + 移民知识 RAG + 用户 Profile context

### 4.3 新建组件
- **规则引擎**: 签证条件检查、离境天数计算、路径生成（基于 Schema + 规则配置）
- **通知系统**: Email / WhatsApp integration（定时检查 + 触发提醒）
- **C → B 桥接**: 用户授权 → Profile 转 Case 数据 → 律师端接收

---

## 5. 上线路径

### Phase 0: 引流工具（2-3 周）
- 签证倒计时计算器（静态页，无需后端）
- 离境天数计算器（静态页，本地计算）
- **Ask Xeni 移民问答 AI**（需后端 — 接 B 端 RAG，加 Chat UI + streaming + disclaimer）
- Landing page + SEO（尤其优化 /ask 页面的长尾关键词）
- 小红书 / Twitter / Discord 推广
- **目标**: 验证流量和问答质量，收集邮箱，监控 /ask 的问题分布

### Phase 1: MVP — 对话+监控（4 周）
- 注册 + 对话式 Onboarding（/ask 的对话可直接延续为 Onboarding）
- 签证状态 Dashboard（倒计时 + 到期提醒）
- 出入境记录 + 离境天数统计
- Xeni AI Chat 升级（RAG + Profile context → 个性化回答）
- Email 提醒通知
- **目标**: 100 注册用户，日活 20+

### Phase 2: 路径规划 + 数据飞轮（4-6 周，两条线并行）

**路径线：**
- 移民目标设定
- 移民路径可视化（Journey 页）
- 条件检查清单
- 风险预警系统
- 里程碑提醒

**数据线：**
- 文档保险柜（上传 + AI 自动分类 + 结构化提取 → 充实 Profile）
- 文档解读（Offer / Home Office 信件 → AI 即时解读）
- BRP 拍照识别（复用 B 端 OCR）
- 邮件助理（Gmail/Outlook OAuth → 扫描移民相关邮件 → 提取入 Profile）

- **目标**: 500 注册用户，周活 100+，人均上传 3+ 文档

### Phase 3: C→B 闭环（ToC PMF 验证后，4 周）
- 律师推荐页（需求从用户端自然长出来后再做）
- Profile + 文档保险柜 → Case 数据一键打包
- 用户授权 + 律师端接收
- **目标**: 首个自然转化的律师对接，验证 C→B 数据桥接

---

## 6. 法律合规红线

会议中 Boss 明确提醒：**在英国，非法提供 immigration advice 属于刑事犯罪**。

### 必须遵守
1. **AI 回答限定为事实性信息**，不提供个案法律建议
2. 每条 AI 回答底部注明 *"This is not legal advice"*
3. 涉及个案判断的问题 → 引导联系律师
4. 不做 「你应该申请 X 签证」的推荐，只做「你的条件满足/不满足 X 签证的要求」的信息展示
5. 考虑注册 OISC（Office of the Immigration Services Commissioner）Level 1

### 安全措施
- 端到端加密（用户文档）
- GDPR 合规（数据处理声明、删除权）
- 宣传「Wallet 加密」概念——用户数据只有本人可访问

---

## 总结

**一句话策略**：用三个免费工具（计算器 × 2 + AI 问答）获客 → 对话式 AI 建档 → Dashboard 留存 → 需要律师时变现。

**最强入口是「Ask Xeni」移民问答**——签证问题是最急迫的需求，搜索量最大，B 端 RAG 已经验证精准度优于通用 AI。用户路径是「有问题 → 搜到 Xeni → 问一下 → 答得准 → 信任 → 注册 → 留下来」。

**最大杠杆**：B 端已有的 OCR、Schema、Profile 映射、RAG 知识库能力，在 C 端复用成本极低。C 端积累的用户和数据，反过来成为 B 端的获客渠道。这是一个**飞轮**，不是两个独立产品。
