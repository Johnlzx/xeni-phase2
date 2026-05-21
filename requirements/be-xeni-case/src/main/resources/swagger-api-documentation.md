# CaseController API Documentation Summary

## 📋 API 端点完善总结

CaseController 是对前端暴露的主要接口，已完善所有 Swagger 注解，包括详细的请求/响应文档。

## 🔧 已完善的端点

### 1. **案例管理基础功能**

#### `POST /cases` - 创建案例

- ✅ **请求**: `CreateLegalCaseRequest` - 完整的案例创建信息
- ✅ **响应**: `201` - `LegalCaseResponse` - 创建成功的案例详情
- ✅ **错误处理**: `400` 验证错误, `500` 服务器错误

#### `GET /cases/{id}` - 获取案例详情

- ✅ **参数**: `id` - 案例唯一标识符 (示例: `case-123-uuid`)
- ✅ **响应**: `200` - `LegalCaseResponse` - 包含完整的 profile 数据、profile 清单和文档状态
- ✅ **新增**: `profileData` - 当前 profile 的实际数据内容
- ✅ **错误处理**: `404` 案例未找到, `500` 服务器错误

#### `PUT /cases/{id}` - 更新案例

- ✅ **参数**: `id` - 案例唯一标识符
- ✅ **请求**: `UpdateLegalCaseRequest` - 更新的案例信息
- ✅ **响应**: `200` - `LegalCaseResponse` - 更新后的案例详情
- ✅ **错误处理**: `400` 验证错误, `404` 案例未找到, `500` 服务器错误

#### `DELETE /cases/{id}` - 删除案例

- ✅ **参数**: `id` - 案例唯一标识符
- ✅ **响应**: `204` - 无内容返回
- ✅ **错误处理**: `404` 案例未找到, `500` 服务器错误

#### `GET /cases` - 搜索案例

- ✅ **参数**: `q` - 搜索关键词 (可选，示例: `Ahmed Hassan`)
- ✅ **参数**: `Pageable` - 分页参数 (示例: `page=0&size=10&sort=createdAt,desc`)
- ✅ **响应**: `200` - `Page<SimpleLegalCaseResponse>` - 分页搜索结果
- ✅ **错误处理**: `400` 分页参数错误, `500` 服务器错误

### 2. **文档管理功能**

#### `POST /cases/documents/{documentId}/mark-valid` - 标记文档状态

- ✅ **参数**: `documentId` - 文档唯一标识符 (示例: `doc-123-uuid`)
- ✅ **请求**: `MarkDocumentValidRequest` - 文档验证请求
- ✅ **响应**: `200` - `Map<String, String>` - 验证状态更新结果
- ✅ **错误处理**: `400` 请求数据无效, `404` 文档未找到, `500` 服务器错误

### 3. **Profile 手动填写功能** (新增)

#### `POST /cases/{caseId}/profile/apply-dummy-data` - 应用虚拟数据

- ✅ **参数**: `caseId` - 案例唯一标识符 (示例: `case-123-uuid`)
- ✅ **响应**: `200` - `Map<String, Object>` - 应用结果和完成度统计
- ✅ **错误处理**: `400` 案例状态无效, `404` 案例未找到, `500` 服务器错误

#### `PUT /cases/{caseId}/profile/fields/{fieldPath}` - 更新单个字段

- ✅ **参数**: `caseId` - 案例唯一标识符
- ✅ **参数**: `fieldPath` - 字段路径 (示例: `personalDetails.firstName`)
- ✅ **请求**: `ProfileFieldUpdateRequest` - 字段更新请求
- ✅ **响应**: `200` - `ProfileFieldUpdateResponse` - 更新结果和完成度
- ✅ **错误处理**: `400` 字段路径或值无效, `404` 案例未找到, `500` 服务器错误

#### `PUT /cases/{caseId}/profile/fields` - 批量更新字段

- ✅ **参数**: `caseId` - 案例唯一标识符
- ✅ **请求**: `ProfileBulkUpdateRequest` - 批量更新请求
- ✅ **响应**: `200/207/400` - `ProfileBulkUpdateResponse` - 批量更新结果
    - `200`: 全部成功
    - `207`: 部分成功 (Multi-Status)
    - `400`: 全部失败
- ✅ **错误处理**: `404` 案例未找到, `500` 服务器错误

#### `GET /cases/{caseId}/profile/summary` - 获取 Profile 完成度概览

- ✅ **参数**: `caseId` - 案例唯一标识符
- ✅ **响应**: `200` - `ProfileCompletionSummary` - 完成度统计和状态
- ✅ **错误处理**: `404` 案例未找到, `500` 服务器错误

#### `GET /cases/{caseId}/profile/empty-fields` - 获取空字段列表

- ✅ **参数**: `caseId` - 案例唯一标识符
- ✅ **响应**: `200` - `List<EmptyFieldInfo>` - 需要填写的字段列表
- ✅ **错误处理**: `404` 案例未找到, `500` 服务器错误

## 🎯 Swagger 注解完善内容

### ✅ 已完善的注解类型：

1. **@Operation** - 所有端点都有清晰的摘要和详细描述
2. **@ApiResponses** - 完整的响应状态码和内容类型定义
3. **@Parameter** - 所有路径参数和查询参数都有描述和示例
4. **@RequestBody** - 所有请求体都有详细说明和 Schema 定义
5. **@Schema** - 所有响应对象都有正确的 Schema 实现类引用

### ✅ 统一的错误处理文档：

- **400**: 输入验证错误或业务逻辑错误
- **404**: 资源未找到 (案例、文档等)
- **500**: 内部服务器错误
- **207**: 部分成功 (仅批量操作)

### ✅ 统一的参数命名和示例：

- 所有 ID 参数都使用 `xxx-123-uuid` 格式示例
- 字段路径使用点号分隔格式 (如: `personalDetails.firstName`)
- 搜索参数提供真实的搜索示例
- 分页参数包含完整的格式说明

## 🚀 前端集成指南

### Profile Vault 集成流程：

1. **加载页面**: `GET /cases/{caseId}` - 获取案例和 Profile 状态
2. **获取空字段**: `GET /cases/{caseId}/profile/empty-fields` - 显示需要填写的字段
3. **实时保存**: `PUT /cases/{caseId}/profile/fields/{fieldPath}` - 用户输入时保存
4. **批量保存**: `PUT /cases/{caseId}/profile/fields` - 表单提交时批量保存
5. **一键填充**: `POST /cases/{caseId}/profile/apply-dummy-data` - 自动填充虚拟数据

### API 调用示例：

```typescript
// 获取空字段列表
const emptyFields = await api.get(`/cases/${caseId}/profile/empty-fields`);

// 遍历字段并显示在界面上
emptyFields.forEach(field => {
  displayField(field.fieldPath, field.displayName, field.fieldType);
});

// 保存单个字段
await api.put(`/cases/${caseId}/profile/fields/personalDetails.firstName`, {
  value: "Ahmed"
});

// 批量保存
await api.put(`/cases/${caseId}/profile/fields`, {
  fieldUpdates: {
    "personalDetails.firstName": "Ahmed",
    "personalDetails.lastName": "Hassan",
    "personalDetails.dateOfBirth": "1985-07-15"
  }
});
```

所有端点现在都有完整、统一、详细的 Swagger 文档，为前端开发和 API 测试提供完整支持！🎉

## 📊 案例详情响应结构更新

### 新增 `profileData` 字段

`GET /cases/{id}` 现在返回完整的 profile 数据：

```json
{
  "id": "case-123-uuid",
  "title": "Ahmed Hassan - Skilled Worker Visa",
  "profileData": {
    "personalDetails": {
      "firstName": "Ahmed",
      "lastName": "Hassan", 
      "dateOfBirth": "1985-07-15",
      "jobTitle": "Software Engineer",
      "annualSalary": 75000,
      "bankBalance": 25000,
      "address": {
        "streetAddress": "45 Sheldon Street",
        "city": "London",
        "fromDate": "2022-12-12",
        "toDate": "2025-12-12"
      }
    }
  },
  "profileChecklist": {
    "completionPercentage": 80,
    "missingFields": [
      {
        "fieldPath": "personalDetails.passport.number",
        "displayName": "Passport Number",
        "isRequired": true
      }
    ]
  }
}
```

### 前端使用方式

```javascript
// 获取案例详情
const caseData = await api.get(`/cases/${caseId}`);

// 直接访问 profile 数据
const firstName = caseData.profileData?.personalDetails?.firstName;
const address = caseData.profileData?.personalDetails?.address;

// 检查完成度
const completion = caseData.profileChecklist?.completionPercentage;

// 获取缺失字段
const missingFields = caseData.profileChecklist?.missingFields || [];
```

这样，Profile Vault 界面可以：

1. **显示现有数据**: 从 `profileData` 中预填充表单
2. **显示进度**: 从 `profileChecklist.completionPercentage` 获取完成度
3. **显示待填写字段**: 从 `profileChecklist.missingFields` 获取空字段列表 