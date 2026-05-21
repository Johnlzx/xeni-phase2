# AI-Native Chat Field Correction Examples

## 🎯 功能概述

通过自然语言聊天自动修复Profile字段的AI原生功能。用户只需要用自然语言描述，系统会智能识别并自动更新相关字段。

## 📋 API使用方式

### 端点

```
POST /cases/{caseId}/conversation/messages
```

### 请求格式

```json
{
  "content": "I was born in Jiangsu, China",
  "type": "field_correction",
  "userId": "user@example.com"
}
```

### 请求参数说明

| 字段         | 类型     | 必填 | 默认值         | 说明                             |
|------------|--------|----|-------------|--------------------------------|
| `content`  | String | ✅  | -           | 用户消息内容                         |
| `type`     | String | ❌  | "general"   | 消息类型（field_correction/general） |
| `userId`   | String | ❌  | "anonymous" | 用户标识                           |
| `threadId` | String | ❌  | null        | 会话线程ID                         |

### 最简请求示例

```json
{
  "content": "My name is John Smith"
}
```

### 文件处理请求示例

```json
{
    "content": "Please process these uploaded documents",
    "type": "file_processing",
    "documentIds": [
        "doc-uuid-1",
        "doc-uuid-2"
    ],
    "batchDescription": "Contract and identity documents",
    "userId": "user@example.com"
}
```

## 🗣️ 用户输入示例

### 1. 出生地修正

```
用户输入: "I was born in Jiangsu, China"
AI响应: "✅ I've updated your place of birth to 'Jiangsu, China'. This resolves the conflict between 'Hyderabad' and 'Secunderabad'."
字段更新: personalDetails.placeOfBirth = "Jiangsu, China"
```

### 2. 姓名修正

```
用户输入: "My name is John Smith"
AI响应: "✅ I've updated your name information."
字段更新: 
- personalDetails.givenName = "John"
- personalDetails.familyName = "Smith"
```

### 3. 联系信息修正

```
用户输入: "My email is john.smith@example.com"
AI响应: "✅ I've updated your email address."
字段更新: contactInformation.email = "john.smith@example.com"
```

### 4. 居住地址修正

```
用户输入: "I live in Beijing now"
AI响应: "✅ I've updated your current address to Beijing."
字段更新: personalDetails.address.city = "Beijing"
```

### 5. 文件处理（新功能）

```
用户输入: "Please process these uploaded documents"
请求参数: {
  "type": "file_processing",
  "documentIds": ["doc-uuid-1", "doc-uuid-2"],
  "batchDescription": "Contract and identity documents"
}
AI响应: "✅ Started processing 2 documents. Processing results will be sent via notifications."
```

### 5. 多字段修正

```
用户输入: "My name is Zhang Wei and I live in Shanghai"
AI响应: "✅ I've updated your name and residence information."
字段更新:
- personalDetails.givenName = "Zhang"
- personalDetails.familyName = "Wei"  
- personalDetails.address.city = "Shanghai"
```

## 🤖 AI智能处理

### 高置信度自动处理

```json
{
  "isFieldCorrection": true,
  "confidence": 0.95,
  "responseMessage": "I've updated your place of birth to 'Jiangsu, China'.",
  "corrections": [
    {
      "fieldPath": "personalDetails.placeOfBirth",
      "fieldName": "Place of Birth",
      "oldValue": "Hyderabad",
      "newValue": "Jiangsu, China",
      "reason": "User specified birth location"
    }
  ]
}
```

### 需要确认的情况

```json
{
  "isFieldCorrection": true,
  "confidence": 0.6,
  "responseMessage": "I think you want to update your address. Could you confirm if you mean:",
  "corrections": [
    {
      "fieldPath": "personalDetails.address.city",
      "fieldName": "Current City",
      "newValue": "Beijing",
      "status": "PENDING_CONFIRMATION"
    }
  ]
}
```

### 非字段修正处理

```json
{
  "isFieldCorrection": false,
  "confidence": 0.9,
  "responseMessage": "You're asking about application status. Let me help you with that.",
  "corrections": []
}
```

## 🔄 前端集成示例

### JavaScript使用

```javascript
// 发送字段修正消息
async function sendFieldCorrection(caseId, message) {
  const response = await fetch(`/cases/${caseId}/conversation/messages`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json'
    },
    body: JSON.stringify({
      content: message,
      type: 'field_correction',  // 可选，系统会自动检测
      userId: getCurrentUser().id
    })
  });

  const result = await response.json();

  if (result.messageType === 'FIELD_CORRECTION_RESULT') {
    // 显示成功反馈
    showSuccessMessage(result.content);

    // 可选：刷新Profile数据
    refreshProfile();
  }

  return result;
}

// 使用示例
sendFieldCorrection('case-123', 'I was born in Jiangsu, China');

// 发送文件处理消息
async function sendFileProcessing(caseId, documentIds, description) {
  const response = await fetch(`/cases/${caseId}/conversation/messages`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json'
    },
    body: JSON.stringify({
      content: 'Please process these uploaded documents',
      type: 'file_processing',
      documentIds: documentIds,
      batchDescription: description,
      userId: getCurrentUser().id
    })
  });

  const result = await response.json();

  if (result.messageType === 'FILE_PROCESSING_STARTED') {
    // 显示成功反馈
    showSuccessMessage(result.content);

    // 监听SSE事件获取处理结果
    // documentProcessingCompleted 事件会推送最终结果
  }

  return result;
}

// 使用示例
sendFileProcessing('case-123', ['doc-uuid-1', 'doc-uuid-2'], 'Contract documents');
```

### SSE消息监听

```javascript
// 监听实时响应
eventSource.addEventListener('conversationMessage', (event) => {
    const message = JSON.parse(event.data);
    
    if (message.messageType === 'FIELD_CORRECTION_RESULT') {
        // 处理字段修正结果
        handleFieldCorrectionResult(message);
    }
});

function handleFieldCorrectionResult(message) {
    // 显示AI响应
    addMessageToChat(message);
    
    // 如果有字段更新，显示更新反馈
    if (message.metadata && message.metadata.appliedCorrections) {
        showFieldUpdateNotifications(message.metadata.appliedCorrections);
    }
}
```

## ⚡ 特性优势

### 1. **智能意图识别**

- 自动识别用户是否想要修正字段
- 支持各种自然语言表达方式
- 无需特定格式或关键词

### 2. **精确字段映射**

- AI智能映射自然语言到具体字段路径
- 支持复杂嵌套字段结构
- 处理模糊表达和同义词

### 3. **冲突智能解决**

- 自动识别并解决数据冲突
- 提供冲突解决的上下文信息
- 智能选择最合适的值

### 4. **自动验证触发**

- 字段更新后自动重新验证
- 实时反馈验证结果
- 无缝集成现有验证流程

### 5. **统一文件处理接口**

- 支持通过聊天方式触发文件处理
- 复用现有的文档处理流程
- 完整的批处理和进度跟踪

## 📋 消息类型说明

| 类型                 | 描述     | 用法                           |
|--------------------|--------|------------------------------|
| `general`          | 普通聊天消息 | 默认类型，系统会自动检测是否包含字段修正意图       |
| `field_correction` | 字段修正消息 | 明确指定为字段修正，优先使用字段修正处理逻辑       |
| `file_processing`  | 文件处理消息 | 触发已上传文档的批量处理，需要提供documentIds |

### 5. **零学习成本**

- 用户用自然语言交流
- 无需学习特定命令格式
- 直观的对话式体验

## 🔧 技术实现

### 核心组件

1. **ChatFieldCorrectionService** - 核心处理服务
2. **AI Prompt Template** - 智能分析提示模板
3. **ConversationController** - 统一API入口
4. **自动验证集成** - 无缝触发重新验证

### 数据流程

```
用户消息 → AI分析 → 字段映射 → 自动更新 → 重新验证 → SSE响应
```

### 复用现有基础设施

- ✅ ProfileService - 字段更新
- ✅ LegalValidationEngine - 重新验证
- ✅ PromptExecutionService - AI调用
- ✅ ConversationService - 消息管理
- ✅ SSE推送 - 实时响应

## 📈 扩展可能

### 未来增强

1. **多语言支持** - 支持中文、英文等多种语言
2. **语音输入** - 集成语音识别功能
3. **图像OCR** - 从图片中提取字段信息
4. **智能建议** - 主动建议字段优化
5. **批量处理** - 一次性处理多个字段修正

这个AI原生方案真正实现了"用最自然的方式修正数据"的目标，为用户提供了极致简洁的体验！ 