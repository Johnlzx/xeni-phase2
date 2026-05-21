# Prompt: Visa Form Filling Accuracy Test Module

## 背景

你正在为一个签证自动填写系统（Xeni）的运营平台开发一个**填表准确率验证模块**。

### 系统架构

```
用户上传材料 → AI 提取结构化数据 → Profile(JSON) → 浏览器插件自动填表 → gov.uk 在线表单
```

本模块**只验证最后一个环节**：给定一个 Profile JSON，浏览器插件是否能正确地把每个字段填入在线表单。


### Schema 关键特性

1. **条件依赖**：使用 JSON Schema 的 `if/then/allOf` + 自定义 `x-ui:dependencies` 表达字段间条件关系
2. **`$ref` 引用**：visaForm 通过 `$ref` 引用 molecule，molecule 内部也有 `$ref`
3. **`x-section` / `x-sectionOrder`**：标注字段所属页面分区和顺序
4. **`x-llmHint`**：LLM 上下文提示（本模块不需要关注）
5. **`default` 值**：许多字段有预设默认值

## 需求

在运营平台中新增一个「表单填写准确率测试」模块，运营人员可以：

1. 选择一个 Visa Type
2. 查看该 Visa Type 下已配置的测试路径（Test Paths）列表
3. 对选定的路径执行测试
4. 查看测试报告（单路径报告 + Visa Type 整体报告）

## 模块设计要求

### 1. 基准测试数据层 (Test Data)

为每个 Visa Type 的每条测试路径维护一份独立的 dummy data（测试用 Profile JSON）。

**数据生成规则：**
- 读取目标 Visa Type 的 JSON Schema
- 递归解析所有 `$ref` 引用（molecule + common）
- 解析 `if/then/allOf` 条件逻辑，确定当前路径下哪些字段会出现
- 为每个激活字段生成合理的测试值（优先使用 schema 中的 `default` 值；`enum` 字段从选项中选取；文本字段生成符合 `pattern`/`maxLength` 约束的值）
- 输出一份完整的、自洽的 Profile JSON 作为该路径的基准数据

**存储：**
- 位置：`src/main/resources/test-data/{visaType}/{pathId}.json`
- 每个文件是一份完整的 Profile JSON
- 附带元数据文件 `src/main/resources/test-data/{visaType}/_paths.json`，描述该 Visa Type 的所有测试路径

**路径元数据格式示例：**
```json
{
  "visaType": "Visitor",
  "schemaRef": "schemas/visaForms/Visitor.json",
  "paths": [
    {
      "pathId": "standard-tourist-employed",
      "description": "标准旅游签 - 在职申请人，有 UK 旅行历史",
      "weight": 0.6,
      "branchConditions": {
        "employment.currentEmploymentStatus": "Employed",
        "ukTravelHistory.hasVisitedUK": true,
        "immigrationHistory.hasBeenRefused": false
      }
    },
    {
      "pathId": "student-unmarried",
      "description": "学生申请人，未婚，首次赴英",
      "weight": 0.25,
      "branchConditions": {
        "employment.currentEmploymentStatus": "Student",
        "ukTravelHistory.hasVisitedUK": false,
        "immigrationHistory.hasBeenRefused": false
      }
    },
    {
      "pathId": "edge-case-refusal-history",
      "description": "边界场景 - 有拒签历史",
      "weight": 0.15,
      "branchConditions": {
        "immigrationHistory.hasBeenRefused": true,
        "characterAndCriminality.standardWarCrimes.warCrimesInvolved": false
      }
    }
  ]
}
```

### 2. 测试执行层 (Test Execution)

提供 REST API 触发测试执行：

**执行流程：**
1. 加载指定路径的 dummy data（Profile JSON）
2. 调用浏览器插件的填���接口（插件暴露了 API 接口，接收 Profile JSON + 字段映射规则）
3. 插件执行填表后，返回每个字段的实际填入值（`actualValues` map）
4. 将 `actualValues` 传递给比对引擎

**如果插件 API 尚未就绪，先实现 mock 模式：**
- Mock 模式下，模拟插件返回：大部分字段返回正确值，随机引入 5-10% 的偏差（格式差异、值缺失等）
- 这样可以先跑通整个流程，后续接入真实插件时只替换执行层

### 3. 比对引擎 (Comparison Engine)

逐字段比对 `expectedValue`（dummy data 中的值）与 `actualValue`（插件返回的实际填入值）。

**三级判定：**

| 判定 | 得分 | 条件 |
|---|---|---|
| `EXACT_MATCH` | 1.0 | 字符串完全一致 |
| `EQUIVALENT` | 0.8 | 语义等价但格式不同（见等价规则） |
| `MISMATCH` | 0.0 | 值不匹配 |
| `MISSING` | 0.0 | 期望有值但实际为空/null |
| `EXTRA` | -0.5 | 不在当前路径中但实际被填了值 |

**等价规则 (Equivalence Rules)：**
- 大小写不敏感的匹配：`"China"` = `"CHINA"` = `"china"`
- 布尔等价：`true` = `"Yes"` = `"yes"`; `false` = `"No"` = `"no"`
- 日期格式等价：`"15-01-2025"` = `"2025-01-15"` = `"15/01/2025"`（同一天）
- 国家名等价：`"China"` = `"People's Republic of China"` = `"CN"`（建议维护一份国家名映射表）
- 空白差异忽略：`"Room 1801, Building 3"` ≈ `"Room 1801 Building 3"`（标点和多余空格忽略）

**字段权重分级：**

| 级别 | 权重 | 字段举例 |
|---|---|---|
| CRITICAL | 3.0 | 姓名、护照号、出生日期、国籍、签证类型 |
| IMPORTANT | 2.0 | 地址、雇主信息、旅行日期、犯罪记录声明 |
| STANDARD | 1.0 | 电话、邮箱、语言偏好 |
| LOW | 0.5 | 条款确认勾选、默认 boolean 字段 |

字段权重应可在配置中自定义，初始值根据 `x-section` 和字段语义推断。

### 4. 报告层 (Report)

**单路径报告：**
```json
{
  "pathId": "standard-tourist-employed",
  "executedAt": "2026-03-03T17:00:00Z",
  "totalFields": 85,
  "results": {
    "EXACT_MATCH": 72,
    "EQUIVALENT": 6,
    "MISMATCH": 4,
    "MISSING": 3,
    "EXTRA": 0
  },
  "rawAccuracy": 0.918,
  "weightedAccuracy": 0.934,
  "criticalFieldAccuracy": 1.0,
  "failedFields": [
    {
      "fieldPath": "contactInformation.telephones[0].number",
      "expected": "+86-13800138000",
      "actual": "13800138000",
      "verdict": "EQUIVALENT",
      "weight": "STANDARD"
    },
    {
      "fieldPath": "employment.employerAddress.postcode",
      "expected": "100000",
      "actual": null,
      "verdict": "MISSING",
      "weight": "IMPORTANT"
    }
  ]
}
```

**Visa Type 整体报告：**
```json
{
  "visaType": "Visitor",
  "executedAt": "2026-03-03T17:00:00Z",
  "pathCount": 3,
  "overallWeightedAccuracy": 0.941,
  "overallCriticalFieldAccuracy": 0.987,
  "branchCoverage": 0.85,
  "pathResults": [
    {
      "pathId": "standard-tourist-employed",
      "weight": 0.6,
      "weightedAccuracy": 0.934
    },
    {
      "pathId": "student-unmarried",
      "weight": 0.25,
      "weightedAccuracy": 0.956
    },
    {
      "pathId": "edge-case-refusal-history",
      "weight": 0.15,
      "weightedAccuracy": 0.921
    }
  ]
}
```

**`branchCoverage`** = 所有测试路径触达的条件分支数 / Schema 中总条件分支数（通过解析 `if/then/allOf` 统计）
