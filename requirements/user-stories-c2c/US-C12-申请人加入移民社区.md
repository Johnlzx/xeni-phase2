# US-C12: 申请人加入移民社区

> **Epic**: 社区 & 律师对接
> **优先级**: P1
> **来源**: 会议 05:36 — "社区就用 Discord 在上面建一个 Server…这些移民就可以上去自己在上面聊"

## 需求背景

移民是一个孤独的过程。很多人身边没有经历过同样路径的朋友，遇到问题时除了花钱问律师，就是在小红书、论坛上找类似经历的人。Jon 的策略是不自建社区产品（不做论坛、不做发帖），而是利用 Discord Server 作为社区载体——成本低、功能全、用户熟悉。

社区的核心价值：
1. **用户互助**：走过同样路径的人互相解答问题
2. **平台获客**：社区用户 → Xeni 注册用户 → 潜在律师客户
3. **Bot 服务**：Zeni Bot 驻场社区，随时回答移民咨询
4. **用户粘性**：社区归属感让用户持续留在平台生态中

Jon 讨论了 Bot 的部署方式——统一 Bot 识别不同用户身份，为每个人提供个性化服务，同时不泄露其他用户的隐私信息。

## 用户故事

**作为** 移民申请人（小明）
**我想要** 加入 Xeni 移民社区与其他移民交流
**以便** 获取经验分享、结交同路人、获得 AI 即时咨询

## 验收标准 (BDD)

```gherkin
Feature: 申请人加入移民社区

  Background:
    Given Xeni 运营了一个 Discord Server 作为移民社区
    And Server 中有 Zeni Bot 驻场提供咨询
    And Server 有多个频道按话题分类

  Scenario: 从平台引导加入社区
    Given 小明是 Xeni 注册用户
    When 小明在平台上看到 "加入移民社区" 入口
    And 点击后获得 Discord 邀请链接
    Then 小明加入 Discord Server
    And 系统识别小明的 Discord 账号与 Xeni 账号关联

  Scenario: 在公共频道提问并获得 Bot 回答
    Given 小明在 #签证咨询 频道
    When 小明 @Zeni 提问 "工签转 ILR 需要多少年？"
    Then Zeni 在频道内公开回答（基于 RAG 知识库）
    And 回答不包含小明的任何个人信息

  Scenario: 私聊 Bot 获取个性化服务
    Given 小明已关联 Xeni 账号
    When 小明私聊 Zeni "我的离境天数还有多少余量？"
    Then Zeni 识别小明身份
    And 基于小明的 Profile 数据回答离境天数统计
    And 此回答仅小明可见

  Scenario: 社区成员互助
    Given 老王在 #经验分享 频道发帖分享了自己的 ILR 申请经历
    When 小明在帖子下评论提问
    Then 老王可以回复分享经验
    And Zeni 不主动插话（除非被 @）

  Scenario: 未关联账号的游客
    Given 一个 Discord 用户加入了 Server 但未注册 Xeni
    When 该用户 @Zeni 提问
    Then Zeni 正常回答公共知识类问题
    And 提示："注册 Xeni 可以获得个性化的签证监控和路径规划服务哦 💡"
```
