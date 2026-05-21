# 模块化架构指南

## 🎯 项目重构概览

本项目已从单体HTML/JS/CSS文件重构为模块化架构，旨在提高代码可维护性、可扩展性和团队协作效率。

## 📁 新的文件结构

```
static/
├── index.html                 # 新的主入口文件
├── prompt-management.html     # 原始文件(保留兼容性)
├── js/
│   ├── core/
│   │   └── app.js            # 应用主控制器和路由
│   ├── modules/              # 功能模块(待迁移)
│   │   ├── prompt-manager.js
│   │   ├── profile-schema-manager.js
│   │   └── json-schema-builder.js
│   ├── services/             # 服务层
│   │   ├── api-service.js    # API通信服务
│   │   └── notification-service.js # 通知服务
│   ├── utils/                # 工具类
│   │   ├── dom-utils.js      # DOM操作工具
│   │   ├── file-utils.js     # 文件处理工具
│   │   └── validation-utils.js # 验证工具
│   └── config/
│       └── app-config.js     # 应用配置
├── css/
│   ├── base/                 # 基础样式
│   │   ├── variables.css     # CSS变量和设计令牌
│   │   ├── reset.css         # CSS重置
│   │   └── typography.css    # 字体样式
│   ├── components/           # 组件样式
│   │   ├── buttons.css       # 按钮组件
│   │   ├── forms.css         # 表单组件
│   │   └── cards.css         # 卡片组件
│   ├── layouts/              # 布局样式
│   │   ├── grid.css          # 网格布局
│   │   └── header.css        # 头部布局
│   └── modules/              # 模块样式
│       ├── prompt-management.css
│       ├── schema-management.css
│       └── file-upload.css
└── components/               # HTML组件(待创建)
    ├── prompt-management.html
    ├── profile-schema.html
    └── json-builder.html
```

## 🚀 核心特性

### 1. 模块化加载系统

- **懒加载**: 模块按需加载，提高初始加载性能
- **依赖管理**: 自动处理模块间依赖关系
- **热替换**: 支持开发时的模块热替换

### 2. 事件总线架构

```javascript
// 模块间通信示例
window.app.eventBus.emit('data:updated', { id: 123 });
window.app.eventBus.on('data:updated', (data) => {
    // 处理数据更新
});
```

### 3. 统一配置管理

```javascript
// 所有配置集中在 app-config.js
const config = {
  apiBase: '/api/legalcase/v1/prompts',
  features: {
    aiGeneration: true,
    batchProcessing: true
  }
};
```

### 4. 统一服务层

```javascript
// API调用
const response = await window.apiService.get('/templates');

// 通知服务
window.notificationService.success('操作成功!');
```

## 🛠️ 开发指南

### 添加新模块

1. **创建模块类**

```javascript
// js/modules/my-new-module.js
class MyNewModule {
  constructor(options) {
    this.eventBus = options.eventBus;
    this.apiService = options.apiService;
    this.container = options.container;
  }

  init() {
    this.bindEvents();
    this.loadData();
  }

  cleanup() {
    // 清理资源
  }
}
```

2. **注册模块**

```javascript
// 在 app.js 中添加模块配置
const moduleConfigs = [
    { name: 'myNewModule', path: '/js/modules/my-new-module.js', class: 'MyNewModule' }
];
```

3. **创建对应样式**

```css
/* css/modules/my-new-module.css */
.my-module {
    /* 模块特定样式 */
}
```

### CSS架构原则

1. **变量优先**: 使用CSS变量而非硬编码值

```css
.my-component {
    color: var(--text-primary);
    padding: var(--space-4);
    border-radius: var(--radius-md);
}
```

2. **组件化**: 每个组件有独立的CSS文件
3. **响应式**: 使用统一的断点和媒体查询
4. **主题支持**: 支持暗色/高对比度主题

### 事件命名规范

```javascript
// 系统级事件
'app:initialized'
'app:error'

// 模块级事件
'module:loaded'
'module:error'

// 数据级事件
'data:created'
'data:updated'
'data:deleted'

// UI级事件
'ui:modal:opened'
'ui:notification:shown'
```

## 🎨 主题系统

### 使用CSS变量

```css
:root {
    --primary-color: #667eea;
    --text-primary: #1f2937;
    --bg-primary: #ffffff;
}

[data-theme="dark"] {
    --text-primary: #f9fafb;
    --bg-primary: #1f2937;
}
```

### 主题切换

```javascript
// 切换主题
document.documentElement.setAttribute('data-theme', 'dark');
localStorage.setItem('theme', 'dark');
```

## 🔧 工具和实用函数

### DOM工具

```javascript
// 等待元素出现
const element = await DOMUtils.waitForElement('#my-element');

// 创建元素
const button = DOMUtils.createElement('button', {
    className: 'btn btn-primary',
    textContent: 'Click me'
});

// 复制到剪贴板
await DOMUtils.copyToClipboard('Hello World');
```

### API服务

```javascript
// GET请求
const templates = await apiService.getTemplates();

// POST请求带文件
const formData = new FormData();
formData.append('file', file);
const result = await apiService.executePromptWithFiles(formData);

// 拦截器
apiService.addRequestInterceptor(async (config) => {
    config.headers.Authorization = `Bearer ${token}`;
    return config;
});
```

## 📱 响应式设计

### 断点系统

```css
/* 移动设备 */
@media (max-width: 768px) {
    .grid {
        grid-template-columns: 1fr;
    }
}

/* 平板设备 */
@media (min-width: 769px) and (max-width: 1024px) {
    .grid {
        grid-template-columns: repeat(2, 1fr);
    }
}

/* 桌面设备 */
@media (min-width: 1025px) {
    .grid {
        grid-template-columns: repeat(3, 1fr);
    }
}
```

## 🚦 迁移策略

### 第一阶段：基础架构 ✅

- [x] 创建模块化架构
- [x] 实现事件总线
- [x] 统一配置管理
- [x] 创建服务层

### 第二阶段：模块迁移 (进行中)

- [ ] 拆分PromptManager类
- [ ] 拆分ProfileSchemaManager类
- [ ] 拆分JsonSchemaBuilder类
- [ ] 创建HTML组件

### 第三阶段：优化 (计划中)

- [ ] 实现代码分割
- [ ] 添加单元测试
- [ ] 性能优化
- [ ] 文档完善

## 🔍 调试和监控

### 调试面板

点击页面右下角的"Debug Info"按钮可查看：

- 已加载的模块状态
- 性能指标
- 控制台操作

### 开发者工具

```javascript
// 全局访问
console.log(window.app);           // 应用实例
console.log(window.apiService);    // API服务
console.log(window.notificationService); // 通知服务

// 测试事件
window.app.eventBus.emit('test:event', { data: 'test' });

// 查看模块状态
window.app.modules.forEach((module, name) => {
    console.log(`${name}:`, module);
});
```

## 📝 最佳实践

1. **单一职责**: 每个模块只负责一个特定功能
2. **松耦合**: 模块间通过事件总线通信，避免直接依赖
3. **可测试**: 每个模块都应该是可独立测试的
4. **可扩展**: 新功能应该作为新模块添加
5. **向后兼容**: 保持与现有代码的兼容性

## 🚨 注意事项

1. **向后兼容**: 原始的`prompt-management.html`文件仍然保留，确保现有功能正常
2. **渐进迁移**: 模块将逐步从原始文件迁移到新架构
3. **性能监控**: 注意模块加载对性能的影响
4. **浏览器支持**: 确保新功能在目标浏览器中正常工作

## 🎓 学习资源

- [ES6模块](https://developer.mozilla.org/zh-CN/docs/Web/JavaScript/Guide/Modules)
- [CSS自定义属性](https://developer.mozilla.org/zh-CN/docs/Web/CSS/Using_CSS_custom_properties)
- [事件驱动架构](https://en.wikipedia.org/wiki/Event-driven_architecture)
- [模块化CSS](https://css-tricks.com/css-modules-part-1-need/)

---

*本指南将随着项目发展持续更新。如有问题或建议，请联系开发团队。* 