# 🚀 Legacy to Modular Architecture Migration Plan

## 📊 Current State Analysis

### Legacy Code Structure (5538 lines total)

```
src/main/resources/static/js/prompt-management.js
├── PromptManager (Lines 1-2133)        - 2133 lines
├── ProfileSchemaManager (Lines 2134-4378) - 2245 lines  
└── JsonSchemaBuilder (Lines 4379-5538)    - 1160 lines
```

### Target Modular Structure

```
src/main/resources/static/js/modules/
├── prompt-manager.js           - Extracted PromptManager
├── schema-workspace.js         - Unified ProfileSchemaManager + JsonSchemaBuilder
└── shared/
    ├── base-module.js          - Common base class
    ├── api-client.js           - Unified API handling
    ├── validators.js           - Validation utilities
    └── ui-helpers.js           - Common UI functions
```

## 🎯 Migration Strategy

### Phase 1: Foundation & Infrastructure (Week 1)

- [ ] Create base module architecture
- [ ] Extract shared utilities
- [ ] Establish module communication patterns
- [ ] Set up backward compatibility layer

### Phase 2: Prompt Manager Migration (Week 2)

- [ ] Extract PromptManager class
- [ ] Refactor to new module pattern
- [ ] Implement new API integration
- [ ] Add comprehensive testing

### Phase 3: Schema Workspace Unification (Week 3-4)

- [ ] Merge ProfileSchemaManager + JsonSchemaBuilder
- [ ] Create unified schema workspace
- [ ] Implement tab-based interface
- [ ] Migrate all schema functionality

### Phase 4: Testing & Cleanup (Week 5)

- [ ] Comprehensive testing
- [ ] Performance optimization
- [ ] Documentation update
- [ ] Legacy code removal

## 📝 Detailed Task Breakdown

### 🏗️ Phase 1: Foundation & Infrastructure

#### 1.1 Create Base Module Class

```javascript
// js/modules/shared/base-module.js
class BaseModule {
  constructor(options = {}) {
    this.eventBus = options.eventBus;
    this.apiService = options.apiService;
    this.notificationService = options.notificationService;
    this.container = options.container;
  }

  async init() { /* Base initialization */
  }

  destroy() { /* Cleanup */
  }

  emit(event, data) { /* Event emission */
  }

  on(event, callback) { /* Event subscription */
  }
}
```

#### 1.2 Extract Common Utilities

- [ ] **API Client** (`api-client.js`)
    - Unified request handling
    - Error management
    - Response processing

- [ ] **Validators** (`validators.js`)
    - JSON schema validation
    - File validation
    - Form validation

- [ ] **UI Helpers** (`ui-helpers.js`)
    - Notification system
    - Animation helpers
    - DOM manipulation utilities

#### 1.3 Backward Compatibility Layer

```javascript
// Maintain global instances for legacy code
window.promptManager = new PromptManager();
window.profileSchemaManager = new ProfileSchemaManager(); 
window.jsonSchemaBuilder = new JsonSchemaBuilder();
```

### 📝 Phase 2: Prompt Manager Migration

#### 2.1 Core Features to Extract

- [ ] **Prompt Execution** (Lines 94-201)
    - Template processing
    - Parameter management
    - Multi-part file upload

- [ ] **Template Management** (Lines 977-1448)
    - CRUD operations
    - Template library
    - Search and filtering

- [ ] **File Upload System** (Lines 1454-1823)
    - Drag & drop interface
    - File validation
    - Progress tracking

- [ ] **Model Configuration** (Lines 1824-2133)
    - Advanced settings
    - Runtime configuration
    - Preset management

#### 2.2 New Module Structure

```javascript
// js/modules/prompt-manager.js
class PromptManagerModule extends BaseModule {
  constructor(options) {
    super(options);
    this.templates = new TemplateLibrary();
    this.fileUploader = new FileUploader();
    this.executor = new PromptExecutor();
  }
}
```

### 📋 Phase 3: Schema Workspace Unification

#### 3.1 Merge Strategy

```
ProfileSchemaManager (2245 lines) + JsonSchemaBuilder (1160 lines)
                    ↓
    SchemaWorkspace (Unified ~2000 lines)
```

#### 3.2 Unified Interface Design

```javascript
// js/modules/schema-workspace.js
class SchemaWorkspaceModule extends BaseModule {
  constructor(options) {
    super(options);
    this.library = new SchemaLibrary();      // From ProfileSchemaManager
    this.builder = new VisualBuilder();      // From JsonSchemaBuilder  
    this.validator = new SchemaValidator();  // New component
    this.templates = new TemplateManager();  // New component
  }
}
```

#### 3.3 Tab-based Architecture

- **📚 Schema Library Tab**
    - Migrate ProfileSchemaManager CRUD (Lines 2134-3448)
    - Schema listing and management
    - Status toggles and operations

- **🔧 Visual Builder Tab**
    - Migrate JsonSchemaBuilder (Lines 4379-5538)
    - Drag & drop interface
    - Field property editing

- **✅ Validator Tab**
    - New JSON schema validation tool
    - Test data validation
    - Error reporting

- **📄 Templates Tab**
    - Legal entity templates
    - Document metadata schemas
    - Case analytics structures

## 🔧 Implementation Details

### Module Communication Pattern

```javascript
// Event-driven communication
eventBus.emit('schema:created', schemaData);
eventBus.emit('template:selected', templateId);
eventBus.emit('validation:completed', results);
```

### API Integration Strategy

```javascript
// Unified API client
const apiClient = new ApiClient({
  baseUrl: '/api/legalcase',
  retry: { attempts: 3, delay: 1000 },
  timeout: 30000
});
```

### State Management

```javascript
// Module state isolation
class ModuleState {
  constructor(moduleId) {
    this.moduleId = moduleId;
    this.data = new Map();
  }

  get(key) {
    return this.data.get(key);
  }

  set(key, value) {
    this.data.set(key, value);
  }

  clear() {
    this.data.clear();
  }
}
```

## 📊 Migration Metrics & Success Criteria

### Code Quality Metrics

- [ ] **Lines of Code**: Reduce from 5538 to ~3000 total
- [ ] **Cyclomatic Complexity**: Max 10 per function
- [ ] **File Size**: Max 500 lines per module
- [ ] **Duplication**: <5% code duplication

### Performance Metrics

- [ ] **Load Time**: <2s for initial load
- [ ] **Memory Usage**: <50MB total
- [ ] **Bundle Size**: <1MB compressed
- [ ] **First Paint**: <1s

### User Experience Metrics

- [ ] **Feature Parity**: 100% functionality preserved
- [ ] **Response Time**: <200ms for UI interactions
- [ ] **Error Rate**: <1% for common operations
- [ ] **Accessibility**: WCAG 2.1 AA compliance

## 🚀 Migration Execution

### Week 1: Foundation

```bash
# Create base architecture
mkdir -p js/modules/shared
touch js/modules/shared/{base-module,api-client,validators,ui-helpers}.js

# Set up testing framework
npm install --save-dev jest @testing-library/dom
```

### Week 2: Prompt Manager

```bash
# Extract and refactor prompt manager
touch js/modules/prompt-manager.js
# Move lines 1-2133 from legacy file
# Refactor to new module pattern
```

### Week 3-4: Schema Workspace

```bash
# Create unified schema workspace
touch js/modules/schema-workspace.js
# Merge ProfileSchemaManager + JsonSchemaBuilder
# Implement tab-based interface
```

### Week 5: Testing & Cleanup

```bash
# Run comprehensive tests
npm test

# Performance optimization
npm run build:optimize

# Remove legacy code
rm js/prompt-management.js
```

## 🔍 Testing Strategy

### Unit Tests

- [ ] Each module class
- [ ] Utility functions
- [ ] API integrations
- [ ] Event handling

### Integration Tests

- [ ] Module communication
- [ ] API workflows
- [ ] File upload process
- [ ] Schema operations

### E2E Tests

- [ ] Complete user workflows
- [ ] Cross-module interactions
- [ ] Error scenarios
- [ ] Performance benchmarks

## 📚 Documentation Updates

### Developer Documentation

- [ ] Module architecture guide
- [ ] API reference documentation
- [ ] Migration troubleshooting
- [ ] Performance optimization guide

### User Documentation

- [ ] Feature comparison guide
- [ ] New interface walkthrough
- [ ] Keyboard shortcuts reference
- [ ] FAQ and common issues

## 🎯 Risk Mitigation

### Rollback Strategy

- [ ] Feature flag implementation
- [ ] Legacy code preservation
- [ ] Database migration scripts
- [ ] User notification system

### Compatibility Maintenance

- [ ] Legacy API endpoints
- [ ] Browser compatibility testing
- [ ] Mobile responsiveness
- [ ] Accessibility validation

## ✅ Definition of Done

### Technical Criteria

- [ ] All tests passing
- [ ] Code review completed
- [ ] Performance benchmarks met
- [ ] Security audit passed

### Business Criteria

- [ ] Feature parity achieved
- [ ] User acceptance testing completed
- [ ] Documentation updated
- [ ] Training materials prepared

### Deployment Criteria

- [ ] Staging environment validated
- [ ] Production deployment plan
- [ ] Monitoring and alerting setup
- [ ] Rollback procedures tested

---

**Migration Lead**: Assistant AI  
**Timeline**: 5 weeks  
**Status**: Planning Phase  
**Last Updated**: Current Date 