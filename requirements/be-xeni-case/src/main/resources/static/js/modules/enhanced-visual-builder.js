/**
 * Enhanced Visual Schema Builder inspired by TypeBox
 * Provides a comprehensive visual interface for JSON Schema construction
 */
class EnhancedVisualSchemaBuilder {
  constructor(module) {
    this.module = module;
    this.currentSchema = {
      $schema: 'https://json-schema.org/draft/2020-12/schema',
      type: 'object',
      properties: {},
      required: []
    };
    this.selectedProperty = null;
    this.schemaHistory = [];
    this.currentHistoryIndex = -1;

    // TypeBox-inspired type definitions with comprehensive metadata
    this.typeDefinitions = {
      // Primitive types
      string: {
        type: 'string',
        icon: '📝',
        color: '#3498db',
        properties: ['minLength', 'maxLength', 'pattern', 'format', 'enum', 'const', 'default'],
        formats: ['email', 'date', 'time', 'date-time', 'uri', 'uuid', 'ipv4', 'ipv6', 'hostname', 'json-pointer'],
        description: 'Text data type'
      },
      number: {
        type: 'number',
        icon: '🔢',
        color: '#e74c3c',
        properties: ['minimum', 'maximum', 'exclusiveMinimum', 'exclusiveMaximum', 'multipleOf', 'enum', 'const', 'default'],
        description: 'Floating-point number'
      },
      integer: {
        type: 'integer',
        icon: '🔢',
        color: '#e67e22',
        properties: ['minimum', 'maximum', 'exclusiveMinimum', 'exclusiveMaximum', 'multipleOf', 'enum', 'const', 'default'],
        description: 'Whole number'
      },
      boolean: {
        type: 'boolean',
        icon: '✅',
        color: '#27ae60',
        properties: ['const', 'default'],
        description: 'True/false value'
      },
      null: {
        type: 'null',
        icon: '⚪',
        color: '#95a5a6',
        properties: [],
        description: 'Null value'
      },
      // Complex types
      array: {
        type: 'array',
        icon: '📋',
        color: '#9b59b6',
        properties: ['minItems', 'maxItems', 'uniqueItems', 'contains', 'minContains', 'maxContains'],
        hasItems: true,
        description: 'Ordered list of items'
      },
      object: {
        type: 'object',
        icon: '📁',
        color: '#34495e',
        properties: ['minProperties', 'maxProperties', 'additionalProperties', 'patternProperties', 'propertyNames'],
        hasProperties: true,
        description: 'Key-value pairs'
      },
      // Composite types (TypeBox-inspired)
      anyOf: {
        type: 'anyOf',
        icon: '🔀',
        color: '#f39c12',
        properties: [],
        isComposite: true,
        description: 'Match any of the given schemas'
      },
      oneOf: {
        type: 'oneOf',
        icon: '🎯',
        color: '#d35400',
        properties: [],
        isComposite: true,
        description: 'Match exactly one of the given schemas'
      },
      allOf: {
        type: 'allOf',
        icon: '🔗',
        color: '#16a085',
        properties: [],
        isComposite: true,
        description: 'Match all of the given schemas'
      },
      not: {
        type: 'not',
        icon: '🚫',
        color: '#c0392b',
        properties: [],
        isComposite: true,
        description: 'Must not match the given schema'
      }
    };

    // Common regex patterns for validation
    this.patterns = {
      email: {
        pattern: '^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$',
        description: 'Email address'
      },
      phone: {
        pattern: '^\\+?[1-9]\\d{1,14}$',
        description: 'International phone number'
      },
      url: {
        pattern: '^https?:\\/\\/[\\w\\-]+(\\.[\\w\\-]+)+([\\w\\-\\.,@?^=%&:/~\\+#]*[\\w\\-\\@?^=%&/~\\+#])?$',
        description: 'HTTP/HTTPS URL'
      },
      uuid: {
        pattern: '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$',
        description: 'UUID v4'
      },
      ipv4: {
        pattern: '^(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)$',
        description: 'IPv4 address'
      },
      creditCard: {
        pattern: '^(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14}|3[47][0-9]{13}|3[0-9]{13}|6(?:011|5[0-9]{2})[0-9]{12})$',
        description: 'Credit card number'
      },
      postalCode: {
        pattern: '^[0-9]{5}(-[0-9]{4})?$',
        description: 'US postal code'
      },
      hexColor: {
        pattern: '^#(?:[0-9a-fA-F]{3}){1,2}$',
        description: 'Hex color code'
      }
    };

    // Pre-built templates for common use cases
    this.templates = {
      person: {
        name: 'Person',
        icon: '👤',
        description: 'Personal information schema',
        schema: {
          type: 'object',
          properties: {
            firstName: {type: 'string', minLength: 1, maxLength: 50},
            lastName: {type: 'string', minLength: 1, maxLength: 50},
            fullName: {type: 'string', minLength: 1, maxLength: 100},
            age: {type: 'integer', minimum: 0, maximum: 150},
            email: {type: 'string', format: 'email'},
            phone: {type: 'string', pattern: this.patterns.phone.pattern},
            dateOfBirth: {type: 'string', format: 'date'},
            gender: {type: 'string', enum: ['male', 'female', 'other', 'prefer_not_to_say']}
          },
          required: ['firstName', 'lastName', 'email']
        }
      },
      address: {
        name: 'Address',
        icon: '🏠',
        description: 'Physical address schema',
        schema: {
          type: 'object',
          properties: {
            street: {type: 'string', minLength: 1},
            city: {type: 'string', minLength: 1},
            state: {type: 'string', minLength: 2, maxLength: 2},
            zipCode: {type: 'string', pattern: this.patterns.postalCode.pattern},
            country: {type: 'string', default: 'US'},
            coordinates: {
              type: 'object',
              properties: {
                latitude: {type: 'number', minimum: -90, maximum: 90},
                longitude: {type: 'number', minimum: -180, maximum: 180}
              }
            }
          },
          required: ['street', 'city', 'state', 'zipCode']
        }
      },
      contact: {
        name: 'Contact Info',
        icon: '📞',
        description: 'Contact information schema',
        schema: {
          type: 'object',
          properties: {
            primaryPhone: {type: 'string', pattern: this.patterns.phone.pattern},
            secondaryPhone: {type: 'string', pattern: this.patterns.phone.pattern},
            email: {type: 'string', format: 'email'},
            website: {type: 'string', format: 'uri'},
            socialMedia: {
              type: 'object',
              properties: {
                twitter: {type: 'string'},
                linkedin: {type: 'string', format: 'uri'},
                github: {type: 'string'}
              }
            }
          },
          required: ['email']
        }
      },
      document: {
        name: 'Document',
        icon: '📄',
        description: 'Document metadata schema',
        schema: {
          type: 'object',
          properties: {
            title: {type: 'string', minLength: 1, maxLength: 200},
            content: {type: 'string', minLength: 1},
            author: {type: 'string', minLength: 1},
            createdAt: {type: 'string', format: 'date-time'},
            updatedAt: {type: 'string', format: 'date-time'},
            version: {type: 'string', pattern: '^\\d+\\.\\d+\\.\\d+$'},
            tags: {
              type: 'array',
              items: {type: 'string'},
              uniqueItems: true
            },
            metadata: {
              type: 'object',
              properties: {
                wordCount: {type: 'integer', minimum: 0},
                readingTime: {type: 'integer', minimum: 0},
                language: {type: 'string', pattern: '^[a-z]{2}(-[A-Z]{2})?$'}
              }
            }
          },
          required: ['title', 'content', 'author']
        }
      }
    };
  }

  /**
   * Initialize the enhanced visual builder
   */
  initialize() {
    console.log('🚀 Initializing Enhanced Visual Schema Builder...');
    this.setupEnhancedBuilderInterface();
    this.bindEnhancedBuilderEvents();
    this.renderSchemaTree();
    this.saveToHistory();
    this.updateHistoryButtons();
  }

  /**
   * Setup the enhanced builder interface
   */
  setupEnhancedBuilderInterface() {
    const container = this.module.querySelector('#visualBuilderContainer');
    if (!container) return;

    container.innerHTML = `
      <div class="enhanced-builder-layout">
        <!-- Left Sidebar: Type Library & Templates -->
        <div class="builder-sidebar">
          <div class="sidebar-section">
            <h4>🏗️ Type Library</h4>
            
            <!-- Basic Types -->
            <div class="type-category">
              <h5>🔤 Basic Types</h5>
              <div class="type-grid">
                ${this.renderTypeButtons(['string', 'number', 'integer', 'boolean', 'null'])}
              </div>
            </div>
            
            <!-- Complex Types -->
            <div class="type-category">
              <h5>📦 Complex Types</h5>
              <div class="type-grid">
                ${this.renderTypeButtons(['array', 'object'])}
              </div>
            </div>
            
            <!-- Composite Types -->
            <div class="type-category">
              <h5>🔀 Composite Types</h5>
              <div class="type-grid">
                ${this.renderTypeButtons(['anyOf', 'oneOf', 'allOf', 'not'])}
              </div>
            </div>
          </div>
          
          <!-- Templates Section -->
          <div class="sidebar-section">
            <h4>🚀 Quick Templates</h4>
            <div class="template-grid">
              ${this.renderTemplateButtons()}
            </div>
          </div>

          <!-- Pattern Library -->
          <div class="sidebar-section">
            <h4>🎨 Pattern Library</h4>
            <div class="pattern-list">
              ${this.renderPatternList()}
            </div>
          </div>
        </div>

        <!-- Main Content Area -->
        <div class="builder-main">
          <!-- Top Toolbar -->
          <div class="builder-toolbar">
            <div class="toolbar-section">
              <div class="toolbar-group">
                <button class="btn btn-sm" id="undoSchema" title="Undo (Ctrl+Z)">
                  <span class="btn-icon">↶</span>
                  <span class="btn-text">Undo</span>
                </button>
                <button class="btn btn-sm" id="redoSchema" title="Redo (Ctrl+Y)">
                  <span class="btn-icon">↷</span>
                  <span class="btn-text">Redo</span>
                </button>
              </div>
              
              <div class="toolbar-group">
                <button class="btn btn-sm btn-primary" id="addRootProperty" title="Add Property (Ctrl+N)">
                  <span class="btn-icon">➕</span>
                  <span class="btn-text">Add Property</span>
                </button>
                <button class="btn btn-sm" id="validateSchema" title="Validate Schema">
                  <span class="btn-icon">✅</span>
                  <span class="btn-text">Validate</span>
                </button>
              </div>
            </div>
            
            <div class="toolbar-section">
              <div class="toolbar-group">
                <button class="btn btn-sm" id="importFromJson" title="Import JSON">
                  <span class="btn-icon">📄</span>
                  <span class="btn-text">Import</span>
                </button>
                <button class="btn btn-sm" id="exportSchema" title="Export Schema">
                  <span class="btn-icon">💾</span>
                  <span class="btn-text">Export</span>
                </button>
                <button class="btn btn-sm" id="generateSample" title="Generate Sample Data">
                  <span class="btn-icon">🎲</span>
                  <span class="btn-text">Sample</span>
                </button>
              </div>
            </div>
          </div>

          <!-- Schema Tree View -->
          <div class="schema-tree-container">
            <div class="tree-header">
              <h4>📋 Schema Structure</h4>
              <div class="tree-info">
                <span class="schema-info" id="schemaInfo">0 properties</span>
                <span class="schema-type" id="schemaType">object</span>
              </div>
            </div>
            <div class="schema-tree" id="enhancedSchemaTree">
              <!-- Enhanced schema tree will be rendered here -->
            </div>
          </div>
        </div>

        <!-- Right Sidebar: Property Configuration -->
        <div class="property-config-sidebar">
          <div class="property-config" id="enhancedPropertyConfig">
            <h4>⚙️ Property Configuration</h4>
            <div class="config-content">
              <div class="no-selection">
                <div class="no-selection-icon">🔧</div>
                <p>Select a property to configure its details</p>
                <div class="config-help">
                  <h5>💡 Quick Tips:</h5>
                  <ul>
                    <li>Click any property in the tree to edit</li>
                    <li>Drag types from the left to add properties</li>
                    <li>Use templates for common patterns</li>
                    <li>Keyboard shortcuts: Ctrl+N (Add), Ctrl+Z (Undo)</li>
                  </ul>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    `;
  }

  /**
   * Render type buttons for the type library
   */
  renderTypeButtons(typeNames) {
    return typeNames.map(typeName => {
      const typeDef = this.typeDefinitions[typeName];
      return `
        <button class="type-btn" 
                data-type="${typeName}" 
                draggable="true"
                title="${typeDef.description}">
          <span class="type-icon" style="color: ${typeDef.color}">${typeDef.icon}</span>
          <span class="type-name">${typeName}</span>
        </button>
      `;
    }).join('');
  }

  /**
   * Render template buttons
   */
  renderTemplateButtons() {
    return Object.entries(this.templates).map(([key, template]) => `
      <button class="template-btn" 
              data-template="${key}"
              title="${template.description}">
        <span class="template-icon">${template.icon}</span>
        <span class="template-name">${template.name}</span>
      </button>
    `).join('');
  }

  /**
   * Render pattern list
   */
  renderPatternList() {
    return Object.entries(this.patterns).map(([key, pattern]) => `
      <div class="pattern-item" data-pattern="${key}">
        <div class="pattern-name">${key}</div>
        <div class="pattern-description">${pattern.description}</div>
      </div>
    `).join('');
  }

  /**
   * Bind enhanced builder events
   */
  bindEnhancedBuilderEvents() {
    // Toolbar actions
    this.module.bindEvent('#addRootProperty', 'click', () => this.addRootProperty());
    this.module.bindEvent('#validateSchema', 'click', () => this.validateCurrentSchema());
    this.module.bindEvent('#importFromJson', 'click', () => this.importFromJson());
    this.module.bindEvent('#exportSchema', 'click', () => this.exportBuiltSchema());
    this.module.bindEvent('#generateSample', 'click', () => this.generateSampleData());
    this.module.bindEvent('#undoSchema', 'click', () => this.undoSchema());
    this.module.bindEvent('#redoSchema', 'click', () => this.redoSchema());

    // Type button events
    this.setupTypeButtonEvents();

    // Template button events
    this.setupTemplateEvents();

    // Pattern events
    this.setupPatternEvents();

    // Drag and drop
    this.setupEnhancedDragAndDrop();

    // Keyboard shortcuts
    this.setupKeyboardShortcuts();
  }

  /**
   * Setup keyboard shortcuts
   */
  setupKeyboardShortcuts() {
    document.addEventListener('keydown', (e) => {
      if (e.ctrlKey || e.metaKey) {
        switch (e.key) {
          case 'z':
            if (e.shiftKey) {
              e.preventDefault();
              this.redoSchema();
            } else {
              e.preventDefault();
              this.undoSchema();
            }
            break;
          case 'y':
            e.preventDefault();
            this.redoSchema();
            break;
          case 'n':
            e.preventDefault();
            this.addRootProperty();
            break;
          case 's':
            e.preventDefault();
            this.exportBuiltSchema();
            break;
        }
      }
    });
  }

  /**
   * Setup type button events
   */
  setupTypeButtonEvents() {
    this.module.bindMultipleEvents('.type-btn', 'click', (e) => {
      const type = e.currentTarget.dataset.type;
      this.addPropertyWithType(type);
    });

    this.module.bindMultipleEvents('.type-btn', 'dragstart', (e) => {
      e.dataTransfer.setData('application/json', JSON.stringify({
        type: 'property-type',
        propertyType: e.currentTarget.dataset.type
      }));
      e.dataTransfer.effectAllowed = 'copy';
    });
  }

  /**
   * Setup template events
   */
  setupTemplateEvents() {
    this.module.bindMultipleEvents('.template-btn', 'click', (e) => {
      const template = e.currentTarget.dataset.template;
      this.applyTemplate(template);
    });
  }

  /**
   * Setup pattern events
   */
  setupPatternEvents() {
    this.module.bindMultipleEvents('.pattern-item', 'click', (e) => {
      const patternKey = e.currentTarget.dataset.pattern;
      const pattern = this.patterns[patternKey];

      // Copy pattern to clipboard
      navigator.clipboard.writeText(pattern.pattern).then(() => {
        this.module.showNotification(`Pattern "${patternKey}" copied to clipboard`, 'success');
      });
    });
  }

  /**
   * Setup enhanced drag and drop
   */
  setupEnhancedDragAndDrop() {
    const schemaTree = this.module.querySelector('#enhancedSchemaTree');

    if (schemaTree) {
      schemaTree.addEventListener('dragover', (e) => {
        e.preventDefault();
        e.dataTransfer.dropEffect = 'copy';

        // Add visual feedback
        const dropZone = e.target.closest('.schema-property, .schema-tree');
        if (dropZone) {
          dropZone.classList.add('drag-over');
        }
      });

      schemaTree.addEventListener('dragleave', (e) => {
        const dropZone = e.target.closest('.schema-property, .schema-tree');
        if (dropZone) {
          dropZone.classList.remove('drag-over');
        }
      });

      schemaTree.addEventListener('drop', (e) => {
        e.preventDefault();

        // Remove visual feedback
        this.module.querySelectorAll('.drag-over').forEach(el => {
          el.classList.remove('drag-over');
        });

        try {
          const data = JSON.parse(e.dataTransfer.getData('application/json'));
          if (data.type === 'property-type') {
            this.handlePropertyDrop(data.propertyType, e.target);
          }
        } catch (error) {
          console.error('Drop error:', error);
        }
      });
    }
  }

  /**
   * Handle property drop
   */
  handlePropertyDrop(propertyType, target) {
    const propertyElement = target.closest('.schema-property');
    let path = [];

    if (propertyElement) {
      path = JSON.parse(propertyElement.dataset.path || '[]');
    }

    const name = prompt(`Enter property name for ${propertyType}:`);
    if (name && name.trim()) {
      this.addPropertyToPath(name.trim(), propertyType, path);
      this.renderSchemaTree();
      this.saveToHistory();
    }
  }

  /**
   * Add property with specific type
   */
  addPropertyWithType(type) {
    const name = prompt(`Enter property name for ${type}:`);
    if (name && name.trim()) {
      this.addPropertyToPath(name.trim(), type, []);
      this.renderSchemaTree();
      this.saveToHistory();
    }
  }

  /**
   * Apply predefined template
   */
  applyTemplate(templateName) {
    const template = this.templates[templateName];
    if (template) {
      // Merge with existing schema
      this.currentSchema = {
        ...this.currentSchema,
        ...template.schema,
        properties: {
          ...this.currentSchema.properties,
          ...template.schema.properties
        }
      };

      this.renderSchemaTree();
      this.saveToHistory();
      this.module.showNotification(`Applied ${template.name} template`, 'success');
    }
  }

  /**
   * Save schema state to history
   */
  saveToHistory() {
    // Remove any future history if we're not at the end
    if (this.currentHistoryIndex < this.schemaHistory.length - 1) {
      this.schemaHistory = this.schemaHistory.slice(0, this.currentHistoryIndex + 1);
    }

    // Add current state
    this.schemaHistory.push(JSON.stringify(this.currentSchema));
    this.currentHistoryIndex++;

    // Limit history size
    if (this.schemaHistory.length > 50) {
      this.schemaHistory.shift();
      this.currentHistoryIndex--;
    }

    this.updateHistoryButtons();
  }

  /**
   * Undo schema changes
   */
  undoSchema() {
    if (this.currentHistoryIndex > 0) {
      this.currentHistoryIndex--;
      this.currentSchema = JSON.parse(this.schemaHistory[this.currentHistoryIndex]);
      this.renderSchemaTree();
      this.updateHistoryButtons();
    }
  }

  /**
   * Redo schema changes
   */
  redoSchema() {
    if (this.currentHistoryIndex < this.schemaHistory.length - 1) {
      this.currentHistoryIndex++;
      this.currentSchema = JSON.parse(this.schemaHistory[this.currentHistoryIndex]);
      this.renderSchemaTree();
      this.updateHistoryButtons();
    }
  }

  /**
   * Update history buttons state
   */
  updateHistoryButtons() {
    const undoBtn = this.module.querySelector('#undoSchema');
    const redoBtn = this.module.querySelector('#redoSchema');

    if (undoBtn) {
      undoBtn.disabled = this.currentHistoryIndex <= 0;
    }
    if (redoBtn) {
      redoBtn.disabled = this.currentHistoryIndex >= this.schemaHistory.length - 1;
    }
  }

  /**
   * Validate current schema
   */
  validateCurrentSchema() {
    try {
      // Basic JSON Schema validation
      const errors = this.validateSchemaStructure(this.currentSchema);

      if (errors.length === 0) {
        this.module.showNotification('✅ Schema is valid!', 'success');
      } else {
        this.module.showNotification(`❌ Schema validation failed: ${errors.join(', ')}`, 'error');
      }
    } catch (error) {
      this.module.showNotification(`❌ Schema validation error: ${error.message}`, 'error');
    }
  }

  /**
   * Basic schema structure validation
   */
  validateSchemaStructure(schema) {
    const errors = [];

    if (!schema.type) {
      errors.push('Missing type');
    }

    if (schema.type === 'object' && !schema.properties) {
      errors.push('Object type missing properties');
    }

    if (schema.type === 'array' && !schema.items) {
      errors.push('Array type missing items definition');
    }

    // Validate required fields exist in properties
    if (schema.required && schema.properties) {
      for (const requiredField of schema.required) {
        if (!schema.properties[requiredField]) {
          errors.push(`Required field "${requiredField}" not found in properties`);
        }
      }
    }

    return errors;
  }

  /**
   * Generate sample data from schema
   */
  generateSampleData() {
    try {
      const sampleData = this.generateSampleFromSchema(this.currentSchema);

      // Show in a modal or copy to clipboard
      const jsonString = JSON.stringify(sampleData, null, 2);

      // Create a temporary textarea to copy to clipboard
      const textarea = document.createElement('textarea');
      textarea.value = jsonString;
      document.body.appendChild(textarea);
      textarea.select();
      document.execCommand('copy');
      document.body.removeChild(textarea);

      this.module.showNotification('✅ Sample data generated and copied to clipboard!', 'success');

      // Also show in console for debugging
      console.log('Generated sample data:', sampleData);
    } catch (error) {
      this.module.showNotification(`❌ Failed to generate sample data: ${error.message}`, 'error');
    }
  }

  /**
   * Generate sample data from schema definition
   */
  generateSampleFromSchema(schema) {
    switch (schema.type) {
      case 'string':
        if (schema.format === 'email') return 'user@example.com';
        if (schema.format === 'date') return '2024-01-01';
        if (schema.format === 'date-time') return '2024-01-01T12:00:00Z';
        if (schema.format === 'uri') return 'https://example.com';
        if (schema.format === 'uuid') return '550e8400-e29b-41d4-a716-446655440000';
        if (schema.pattern) return 'example'; // Could be more sophisticated
        return schema.default || 'example string';

      case 'number':
        return schema.default || schema.minimum || 0;

      case 'integer':
        return schema.default || schema.minimum || 0;

      case 'boolean':
        return schema.default || true;

      case 'null':
        return null;

      case 'array':
        const arrayLength = schema.minItems || 2;
        const items = [];
        for (let i = 0; i < arrayLength; i++) {
          items.push(this.generateSampleFromSchema(schema.items));
        }
        return items;

      case 'object':
        const obj = {};
        if (schema.properties) {
          for (const [key, propSchema] of Object.entries(schema.properties)) {
            obj[key] = this.generateSampleFromSchema(propSchema);
          }
        }
        return obj;

      default:
        return null;
    }
  }

  /**
   * Add root property
   */
  addRootProperty() {
    const name = prompt('Property name:');
    if (!name || name.trim() === '') return;

    const type = prompt('Property type (string, number, boolean, object, array):') || 'string';
    if (!Object.keys(this.typeDefinitions).includes(type)) {
      this.module.showNotification('Invalid property type', 'error');
      return;
    }

    this.addPropertyToPath(name.trim(), type, []);
    this.renderSchemaTree();
    this.saveToHistory();
  }

  /**
   * Add property to schema at specific path
   */
  addPropertyToPath(name, type, path) {
    let target = this.currentSchema;

    // Navigate to the target location
    for (const segment of path) {
      if (target.properties && target.properties[segment]) {
        target = target.properties[segment];
      } else if (target.items && target.items.properties && target.items.properties[segment]) {
        target = target.items.properties[segment];
      }
    }

    // Ensure properties object exists
    if (!target.properties) {
      target.properties = {};
    }

    // Add the new property
    target.properties[name] = this.createEnhancedPropertyDefinition(type);
  }

  /**
   * Create enhanced property definition
   */
  createEnhancedPropertyDefinition(type) {
    const typeDef = this.typeDefinitions[type];
    if (!typeDef) return {type: 'string'};

    const definition = {type: typeDef.type};

    // Add type-specific defaults
    switch (type) {
      case 'string':
        // Don't set format by default, let user choose
        break;
      case 'array':
        definition.items = {type: 'string'};
        break;
      case 'object':
        definition.properties = {};
        break;
    }

    return definition;
  }

  /**
   * Render schema tree
   */
  renderSchemaTree() {
    const container = this.module.querySelector('#enhancedSchemaTree');
    if (!container) return;

    container.innerHTML = `
      <div class="schema-root">
        <div class="schema-header">
          <h4>📋 Schema Structure</h4>
          <div class="schema-info">
            <span class="schema-type">${this.currentSchema.type}</span>
            <span class="property-count">${this.countProperties(this.currentSchema)} properties</span>
          </div>
        </div>
        ${this.renderEnhancedSchemaNode(this.currentSchema, 'root', [])}
      </div>
    `;

    // Update tree info
    this.updateTreeInfo();
  }

  /**
   * Update tree info display
   */
  updateTreeInfo() {
    const schemaInfo = this.module.querySelector('#schemaInfo');
    const schemaType = this.module.querySelector('#schemaType');

    if (schemaInfo) {
      schemaInfo.textContent = `${this.countProperties(this.currentSchema)} properties`;
    }
    if (schemaType) {
      schemaType.textContent = this.currentSchema.type;
    }
  }

  /**
   * Render enhanced schema node
   */
  renderEnhancedSchemaNode(node, name, path) {
    const isRoot = name === 'root';
    const typeDef = this.typeDefinitions[node.type] || {icon: '❓'};

    let html = `
      <div class="schema-property ${isRoot ? 'root-property' : ''}" data-path="${JSON.stringify(path)}">
        <div class="property-header" ${!isRoot ? `onclick="schemaManager.visualBuilder.selectProperty('${JSON.stringify(path)}', '${name}')"` : ''}>
          <span class="property-icon">${typeDef.icon}</span>
          <span class="property-name">${isRoot ? 'Root Object' : name}</span>
          <span class="property-type">${node.type}</span>
          ${node.required && node.required.includes(name) ? '<span class="required-badge">*</span>' : ''}
          ${!isRoot ? `<button class="delete-property" onclick="schemaManager.visualBuilder.deleteProperty('${JSON.stringify(path)}', '${name}')" title="Delete property">×</button>` : ''}
        </div>
    `;

    // Render children
    if (node.type === 'object' && node.properties) {
      html += '<div class="property-children">';
      for (const [childName, childSchema] of Object.entries(node.properties)) {
        html += this.renderEnhancedSchemaNode(childSchema, childName, [...path, childName]);
      }
      html += '</div>';
    } else if (node.type === 'array' && node.items) {
      html += '<div class="property-children">';
      html += '<div class="array-items-header">Items:</div>';
      html += this.renderEnhancedSchemaNode(node.items, 'items', [...path, 'items']);
      html += '</div>';
    }

    html += '</div>';
    return html;
  }

  /**
   * Count properties in schema
   */
  countProperties(schema) {
    if (!schema.properties) return 0;
    return Object.keys(schema.properties).length;
  }

  /**
   * Select property for editing
   */
  selectProperty(path, name) {
    this.selectedProperty = {path: JSON.parse(path), name};
    this.renderEnhancedPropertyConfig();
  }

  /**
   * Render enhanced property configuration
   */
  renderEnhancedPropertyConfig() {
    const container = this.module.querySelector('#enhancedPropertyConfig .config-content');
    if (!container || !this.selectedProperty) return;

    const property = this.getPropertyAtPath(this.selectedProperty.path, this.selectedProperty.name);
    if (!property) return;

    const typeDef = this.typeDefinitions[property.type] || {properties: []};

    container.innerHTML = `
      <div class="property-config-form">
        <h5>🔧 ${this.selectedProperty.name}</h5>
        
        <div class="config-section">
          <label>Type:</label>
          <select id="propertyType" onchange="schemaManager.visualBuilder.onTypeChange()">
            ${Object.keys(this.typeDefinitions).map(type =>
        `<option value="${type}" ${property.type === type ? 'selected' : ''}>${type}</option>`
    ).join('')}
          </select>
        </div>

        ${this.renderTypeSpecificConfig(property, typeDef)}

        <div class="config-actions">
          <button class="btn btn-primary" onclick="schemaManager.visualBuilder.updateProperty()">
            Update Property
          </button>
          <button class="btn btn-danger" onclick="schemaManager.visualBuilder.deleteCurrentProperty()">
            Delete Property
          </button>
        </div>
      </div>
    `;
  }

  /**
   * Render type-specific configuration
   */
  renderTypeSpecificConfig(property, typeDef) {
    let html = '';

    // Description
    html += `
      <div class="config-section">
        <label>Description:</label>
        <textarea id="propertyDescription" placeholder="Property description">${property.description || ''}</textarea>
      </div>
    `;

    // Type-specific properties
    if (typeDef.properties) {
      for (const prop of typeDef.properties) {
        switch (prop) {
          case 'minLength':
          case 'maxLength':
          case 'minimum':
          case 'maximum':
          case 'multipleOf':
          case 'minItems':
          case 'maxItems':
          case 'minProperties':
          case 'maxProperties':
            html += `
              <div class="config-section">
                <label>${prop}:</label>
                <input type="number" id="${prop}" value="${property[prop] || ''}" placeholder="${prop}">
              </div>
            `;
            break;
          case 'pattern':
            html += `
              <div class="config-section">
                <label>Pattern:</label>
                <input type="text" id="pattern" value="${property.pattern || ''}" placeholder="Regular expression">
                <div class="pattern-presets">
                  <button type="button" onclick="document.getElementById('pattern').value='${this.patterns.email.pattern}'" class="preset-btn">Email</button>
                  <button type="button" onclick="document.getElementById('pattern').value='${this.patterns.phone.pattern}'" class="preset-btn">Phone</button>
                  <button type="button" onclick="document.getElementById('pattern').value='${this.patterns.url.pattern}'" class="preset-btn">URL</button>
                </div>
              </div>
            `;
            break;
          case 'format':
            html += `
              <div class="config-section">
                <label>Format:</label>
                <select id="format">
                  <option value="">None</option>
                  ${typeDef.formats ? typeDef.formats.map(fmt =>
                `<option value="${fmt}" ${property.format === fmt ? 'selected' : ''}>${fmt}</option>`
            ).join('') : ''}
                </select>
              </div>
            `;
            break;
          case 'uniqueItems':
          case 'additionalProperties':
            html += `
              <div class="config-section">
                <label>
                  <input type="checkbox" id="${prop}" ${property[prop] ? 'checked' : ''}>
                  ${prop}
                </label>
              </div>
            `;
            break;
        }
      }
    }

    return html;
  }

  /**
   * Get property at specific path
   */
  getPropertyAtPath(path, name) {
    let target = this.currentSchema;

    for (const segment of path) {
      if (target.properties && target.properties[segment]) {
        target = target.properties[segment];
      } else if (target.items && target.items.properties && target.items.properties[segment]) {
        target = target.items.properties[segment];
      } else {
        return null;
      }
    }

    return target.properties && target.properties[name] ? target.properties[name] : null;
  }

  /**
   * Handle type change
   */
  onTypeChange() {
    const newType = document.getElementById('propertyType').value;
    const property = this.getPropertyAtPath(this.selectedProperty.path, this.selectedProperty.name);

    if (property && property.type !== newType) {
      // Clear type-specific properties when changing type
      const newProperty = this.createEnhancedPropertyDefinition(newType);

      // Keep common properties
      if (property.description) newProperty.description = property.description;

      // Update the property
      this.setPropertyAtPath(this.selectedProperty.path, this.selectedProperty.name, newProperty);
      this.renderEnhancedPropertyConfig();
    }
  }

  /**
   * Set property at specific path
   */
  setPropertyAtPath(path, name, newProperty) {
    let target = this.currentSchema;

    for (const segment of path) {
      if (target.properties && target.properties[segment]) {
        target = target.properties[segment];
      } else if (target.items && target.items.properties && target.items.properties[segment]) {
        target = target.items.properties[segment];
      }
    }

    if (target.properties) {
      target.properties[name] = newProperty;
    }
  }

  /**
   * Update property from form
   */
  updateProperty() {
    if (!this.selectedProperty) return;

    const property = this.getPropertyAtPath(this.selectedProperty.path, this.selectedProperty.name);
    if (!property) return;

    // Update properties from form
    const form = this.module.querySelector('.property-config-form');
    if (!form) return;

    const inputs = form.querySelectorAll('input, select, textarea');
    inputs.forEach(input => {
      const value = input.type === 'checkbox' ? input.checked : input.value;
      if (value !== '' && value !== false) {
        property[input.id] = input.type === 'number' ? Number(value) : value;
      } else {
        delete property[input.id];
      }
    });

    this.renderSchemaTree();
    this.renderEnhancedPropertyConfig();
    this.saveToHistory();
    this.module.showNotification('Property updated successfully', 'success');
  }

  /**
   * Delete property
   */
  deleteProperty(path, name) {
    if (!confirm(`Are you sure you want to delete property "${name}"?`)) return;

    let target = this.currentSchema;

    for (const segment of JSON.parse(path)) {
      if (target.properties && target.properties[segment]) {
        target = target.properties[segment];
      } else if (target.items && target.items.properties && target.items.properties[segment]) {
        target = target.items.properties[segment];
      }
    }

    if (target.properties && target.properties[name]) {
      delete target.properties[name];

      // Remove from required array if present
      if (target.required) {
        target.required = target.required.filter(req => req !== name);
        if (target.required.length === 0) {
          delete target.required;
        }
      }

      this.renderSchemaTree();
      this.saveToHistory();
      this.module.showNotification(`Property "${name}" deleted successfully`, 'success');
    }
  }

  /**
   * Delete currently selected property
   */
  deleteCurrentProperty() {
    if (this.selectedProperty) {
      this.deleteProperty(JSON.stringify(this.selectedProperty.path), this.selectedProperty.name);
      this.selectedProperty = null;

      // Reset configuration panel
      const container = this.module.querySelector('#enhancedPropertyConfig .config-content');
      if (container) {
        container.innerHTML = `
          <div class="no-selection">
            <div class="no-selection-icon">🔧</div>
            <p>Select a property to configure its details</p>
          </div>
        `;
      }
    }
  }

  /**
   * Import from JSON
   */
  importFromJson() {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = '.json';

    input.onchange = (e) => {
      const file = e.target.files[0];
      if (file) {
        const reader = new FileReader();
        reader.onload = (e) => {
          try {
            const jsonData = JSON.parse(e.target.result);

            // Check if it's a JSON Schema or data
            if (jsonData.type && (jsonData.properties || jsonData.items)) {
              // It's a JSON Schema
              this.currentSchema = jsonData;
            } else {
              // It's data, infer schema
              this.currentSchema = this.inferSchemaFromData(jsonData);
            }

            this.renderSchemaTree();
            this.saveToHistory();
            this.module.showNotification('Schema imported successfully', 'success');
          } catch (error) {
            this.module.showNotification('Failed to import JSON: ' + error.message, 'error');
          }
        };
        reader.readAsText(file);
      }
    };

    input.click();
  }

  /**
   * Infer schema from data
   */
  inferSchemaFromData(data) {
    const inferType = (value) => {
      if (value === null) return {type: 'null'};
      if (typeof value === 'string') return {type: 'string'};
      if (typeof value === 'number') return Number.isInteger(value) ? {type: 'integer'} : {type: 'number'};
      if (typeof value === 'boolean') return {type: 'boolean'};
      if (Array.isArray(value)) {
        return {
          type: 'array',
          items: value.length > 0 ? inferType(value[0]) : {type: 'string'}
        };
      }
      if (typeof value === 'object') {
        const properties = {};
        for (const [key, val] of Object.entries(value)) {
          properties[key] = inferType(val);
        }
        return {type: 'object', properties};
      }
      return {type: 'string'};
    };

    return {
      $schema: 'https://json-schema.org/draft/2020-12/schema',
      ...inferType(data)
    };
  }

  /**
   * Export built schema
   */
  exportBuiltSchema() {
    const schema = JSON.stringify(this.currentSchema, null, 2);
    const blob = new Blob([schema], {type: 'application/json'});
    const url = URL.createObjectURL(blob);

    const a = document.createElement('a');
    a.href = url;
    a.download = 'schema.json';
    a.click();

    URL.revokeObjectURL(url);
    this.module.showNotification('Schema exported successfully', 'success');
  }
}

// Export for module usage
if (typeof module !== 'undefined' && module.exports) {
  module.exports = EnhancedVisualSchemaBuilder;
} else {
  window.EnhancedVisualSchemaBuilder = EnhancedVisualSchemaBuilder;
} 