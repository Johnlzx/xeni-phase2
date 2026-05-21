/**
 * SchemaManagerModule - Unified schema management workspace
 * Combines ProfileSchemaManager and JsonSchemaBuilder functionality
 * Extracted and refactored from legacy prompt-management.js (lines 2134-5313)
 */
class SchemaManagerModule extends BaseModule {
  constructor(options = {}) {
    super({
      moduleId: 'schema-manager',
      ...options
    });

    // Core components
    this.schemaLibrary = null;
    this.visualBuilder = null;
    this.schemaValidator = null;
    this.schemaTemplates = null;
    this.jsonEditorManager = null;

    // State management
    this.currentSchema = null;
    this.activeTab = 'library';
    this.schemas = [];
    this.validationResults = [];

    // Configuration
    this.config = {
      visaTypes: [
        'SKILLED_WORKER',
        'STUDENT_VISA',
        'TOURIST_VISA',
        'BUSINESS_VISA',
        'FAMILY_REUNION',
        'WORK_PERMIT'
      ],
      schemaVersions: ['1.0', '1.1', '2.0'],
      defaultSchemaVersion: '2.0',
      ...options.config
    };

    // JSON Editor instances
    this.jsonEditors = {
      template: null,
      schema: null,
      dummy: null,
      validation: null
    };
  }

  /**
   * Initialize the module
   */
  async onInit() {
    console.log('🎯 Initializing Schema Manager Module...');

    try {
      this.initializeComponents();
      this.setupEventListeners();
      await this.loadInitialData();
      this.setupTabNavigation();

      // Initialize JSON editors after DOM is ready
      setTimeout(() => {
        this.jsonEditorManager.initializeEditors();
      }, 300);

      console.log('✅ Schema Manager Module initialized successfully');
    } catch (error) {
      console.error('❌ Schema Manager initialization failed:', error);
      throw error;
    }
  }

  /**
   * Initialize core components
   */
  initializeComponents() {
    this.schemaLibrary = new SchemaLibrary(this);
    // Use enhanced visual builder if available, fallback to basic one
    if (typeof EnhancedVisualSchemaBuilder !== 'undefined') {
      this.visualBuilder = new EnhancedVisualSchemaBuilder(this);
      console.log('✅ Using Enhanced Visual Schema Builder');
    } else {
      this.visualBuilder = new VisualSchemaBuilder(this);
      console.log('⚠️ Using Basic Visual Schema Builder');
    }
    this.schemaValidator = new SchemaValidator(this);
    this.schemaTemplates = new SchemaTemplates(this);
    this.jsonEditorManager = new JsonEditorManager(this);
  }

  /**
   * Setup event listeners
   */
  setupEventListeners() {
    // Event delegation for all tab navigation
    if (this.container) {
      this.container.addEventListener('click', (e) => {
        // Handle workspace tabs (data-schema-tab)
        const schemaTabButton = e.target.closest('[data-schema-tab]');
        if (schemaTabButton) {
          e.preventDefault();
          const tab = schemaTabButton.dataset.schemaTab;
          console.log(`🔄 Schema tab button clicked: ${tab}`);
          if (tab) {
            this.switchTab(tab);
            console.log(`📋 Switched to schema ${tab} tab`);
          }
        }

        // Handle JSON Editor tabs (data-json-tab)
        const jsonTabButton = e.target.closest('[data-json-tab]');
        if (jsonTabButton) {
          e.preventDefault();
          const jsonTab = jsonTabButton.dataset.jsonTab;
          console.log(`🔄 JSON tab button clicked: ${jsonTab}`);
          if (jsonTab && this.jsonEditorManager) {
            this.jsonEditorManager.switchJsonTab(jsonTab);
            console.log(`📋 Switched to JSON ${jsonTab} tab`);
          }
        }
      });
      console.log('✅ Tab event delegation set up for both schema and JSON tabs');
    }

    // JSON Editor toolbar buttons
    this.bindEvent('[onclick*="formatJson"]', 'click', (e) => {
      e.preventDefault();
      const editorType = e.currentTarget.onclick.toString().match(/formatJson\('([^']+)'\)/)[1];
      this.jsonEditorManager.formatJson(editorType);
    });

    this.bindEvent('[onclick*="validateJson"]', 'click', (e) => {
      e.preventDefault();
      const editorType = e.currentTarget.onclick.toString().match(/validateJson\('([^']+)'\)/)[1];
      this.jsonEditorManager.validateJson(editorType);
    });

    this.bindEvent('[onclick*="toggleFullscreen"]', 'click', (e) => {
      e.preventDefault();
      const editorType = e.currentTarget.onclick.toString().match(/toggleFullscreen\('([^']+)'\)/)[1];
      this.jsonEditorManager.toggleFullscreen(editorType);
    });

    // Schema form submission
    this.bindEvent('#schemaForm', 'submit', (e) => {
      e.preventDefault();
      this.handleSchemaFormSubmit();
    });

    // Search functionality
    this.bindEvent('#schemaSearch', 'input',
        DOMUtils.debounce(() => this.searchSchemas(), 300));

    // Filter functionality
    this.bindEvent('#schemaVisaTypeFilter', 'change', () => this.filterSchemas());
    this.bindEvent('#schemaStatusFilter', 'change', () => this.filterSchemas());

    // Quick actions
    this.bindEvent('#newSchema', 'click', () => this.showNewSchemaForm());
    this.bindEvent('#importSchema', 'click', () => this.importSchema());
    this.bindEvent('#exportSchema', 'click', () => this.exportCurrentSchema());
  }

  /**
   * Load initial data
   */
  async loadInitialData() {
    try {
      await Promise.all([
        this.schemaLibrary.loadSchemas(),
        this.schemaTemplates.loadTemplates(),
        this.updateStatistics()
      ]);
    } catch (error) {
      console.error('❌ Failed to load initial data:', error);
      this.showNotification('Failed to load initial data', 'error');
    }
  }

  /**
   * Setup tab navigation system
   */
  setupTabNavigation() {
    // Initialize with library tab active
    this.switchTab('library');

    // Add keyboard shortcuts
    this.addKeyboardShortcuts();
  }

  /**
   * Switch between schema workspace tabs
   */
  switchTab(tabName) {
    // Validate tabName
    if (!tabName || typeof tabName !== 'string') {
      console.error('❌ Invalid tab name:', tabName);
      return;
    }

    if (this.activeTab === tabName) return;

    console.log(`📋 Switching to ${tabName} tab`);

    // Hide all tab contents
    this.querySelectorAll('[data-tab-content]').forEach(content => {
      content.style.display = 'none';
    });

    // Remove active state from all tabs
    this.querySelectorAll('[data-schema-tab]').forEach(tab => {
      tab.classList.remove('active');
    });

    // Show selected tab content
    const targetContent = this.querySelector(`[data-tab-content="${tabName}"]`);
    const targetTab = this.querySelector(`[data-schema-tab="${tabName}"]`);

    if (targetContent && targetTab) {
      targetContent.style.display = 'block';
      targetTab.classList.add('active');
      this.activeTab = tabName;

      // Initialize tab-specific functionality
      this.initializeTabContent(tabName);

      // Emit tab change event
      this.emit('schema:tab-changed', {
        from: this.activeTab,
        to: tabName
      });
    }
  }

  /**
   * Initialize content for specific tab
   */
  initializeTabContent(tabName) {
    switch (tabName) {
      case 'library':
        this.schemaLibrary.refresh();
        // Initialize JSON editors when library tab is active
        setTimeout(() => {
          this.jsonEditorManager.initializeEditors();
        }, 100);
        break;
      case 'builder':
        this.visualBuilder.initialize();
        break;
      case 'validator':
        this.schemaValidator.initialize();
        break;
      case 'templates':
        this.schemaTemplates.refresh();
        break;
    }
  }


  /**
   * Add keyboard shortcuts
   */
  addKeyboardShortcuts() {
    document.addEventListener('keydown', (e) => {
      if (e.ctrlKey || e.metaKey) {
        switch (e.key) {
          case '1':
            e.preventDefault();
            this.switchTab('library');
            break;
          case '2':
            e.preventDefault();
            this.switchTab('builder');
            break;
          case '3':
            e.preventDefault();
            this.switchTab('validator');
            break;
          case '4':
            e.preventDefault();
            this.switchTab('templates');
            break;
          case 's':
            e.preventDefault();
            this.saveCurrentSchema();
            break;
          case 'n':
            e.preventDefault();
            this.showNewSchemaForm();
            break;
        }
      }
    });
  }

  /**
   * Handle schema form submission
   */
  async handleSchemaFormSubmit() {
    try {
      const schemaData = this.collectSchemaFormData();
      if (!schemaData) return;

      if (this.currentSchema) {
        await this.updateSchema(this.currentSchema.id, schemaData);
      } else {
        await this.createSchema(schemaData);
      }
    } catch (error) {
      console.error('❌ Failed to save schema:', error);
      this.showNotification('Failed to save schema', 'error');
    }
  }

  /**
   * Collect schema form data
   */
  collectSchemaFormData() {
    const formData = {
      name: this.querySelector('#schemaFormName')?.value?.trim(),
      description: this.querySelector('#schemaFormDescription')?.value?.trim(),
      visaType: this.querySelector('#schemaFormVisaType')?.value,
      version: this.querySelector('#schemaFormVersion')?.value?.trim(),
      isActive: this.querySelector('#schemaFormActive')?.checked || false
    };

    // Validation
    if (!formData.name || !formData.visaType || !formData.version) {
      this.showNotification('Please fill in all required fields', 'warning');
      return null;
    }

    // Collect JSON data from editors
    const jsonData = this.jsonEditorManager.collectAllData();

    return {
      ...formData,
      ...jsonData,
      schemaVersion: formData.version,
      updatedAt: new Date().toISOString()
    };
  }

  /**
   * Create new schema
   */
  async createSchema(schemaData) {
    try {
      const newSchema = {
        ...schemaData,
        id: 'schema_' + Date.now(),
        createdAt: new Date().toISOString(),
        version: 1
      };

      // API call with fallback to mock
      try {
        await this.apiService.createSchema(newSchema);
      } catch (error) {
        this.schemaLibrary.addMockSchema(newSchema);
      }

      this.showNotification('✅ Schema created successfully', 'success');
      this.schemaLibrary.refresh();
      this.clearSchemaForm();

    } catch (error) {
      console.error('❌ Failed to create schema:', error);
      throw error;
    }
  }

  /**
   * Update existing schema
   */
  async updateSchema(schemaId, schemaData) {
    try {
      const updatedSchema = {
        ...schemaData,
        id: schemaId,
        version: (this.currentSchema.version || 1) + 1
      };

      // API call with fallback to mock
      try {
        await this.apiService.updateSchema(schemaId, updatedSchema);
      } catch (error) {
        this.schemaLibrary.updateMockSchema(schemaId, updatedSchema);
      }

      this.showNotification('✅ Schema updated successfully', 'success');
      this.schemaLibrary.refresh();

    } catch (error) {
      console.error('❌ Failed to update schema:', error);
      throw error;
    }
  }

  /**
   * Search schemas
   */
  searchSchemas() {
    const query = this.querySelector('#schemaSearch')?.value?.trim();
    this.schemaLibrary.search(query);
  }

  /**
   * Filter schemas
   */
  filterSchemas() {
    const visaType = this.querySelector('#schemaVisaTypeFilter')?.value || '';
    const status = this.querySelector('#schemaStatusFilter')?.value || '';
    this.schemaLibrary.updateFilters({
      visaType: visaType,
      status: status
    });
  }

  /**
   * Show new schema form
   */
  showNewSchemaForm() {
    this.currentSchema = null;
    this.clearSchemaForm();
    this.switchTab('library');

    // Focus on form
    const nameField = this.querySelector('#schemaFormName');
    if (nameField) nameField.focus();
  }

  /**
   * Clear schema form
   */
  clearSchemaForm() {
    const form = this.querySelector('#schemaForm');
    if (form) form.reset();

    this.jsonEditorManager.clearAllEditors();
    this.currentSchema = null;
  }

  /**
   * Save current schema
   */
  async saveCurrentSchema() {
    if (this.activeTab === 'builder') {
      await this.visualBuilder.saveSchema();
    } else {
      await this.handleSchemaFormSubmit();
    }
  }

  /**
   * Import schema from file
   */
  async importSchema() {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = '.json';

    input.onchange = async (e) => {
      const file = e.target.files[0];
      if (file) {
        try {
          const content = await file.text();
          const schemaData = JSON.parse(content);

          // Validate imported schema
          const validation = this.schemaValidator.validateSchema(schemaData);
          if (!validation.isValid) {
            this.showNotification('Invalid schema format', 'error');
            return;
          }

          await this.createSchema(schemaData);
        } catch (error) {
          this.showNotification('Failed to import schema', 'error');
        }
      }
    };

    input.click();
  }

  /**
   * Export current schema
   */
  exportCurrentSchema() {
    if (!this.currentSchema) {
      this.showNotification('No schema selected for export', 'warning');
      return;
    }

    const dataStr = JSON.stringify(this.currentSchema, null, 2);
    const dataBlob = new Blob([dataStr], {type: 'application/json'});

    const link = document.createElement('a');
    link.href = URL.createObjectURL(dataBlob);
    link.download = `${this.currentSchema.name.replace(/\s+/g, '_')}.json`;
    link.click();

    this.showNotification('✅ Schema exported successfully', 'success');
  }

  /**
   * Update statistics
   */
  async updateStatistics() {
    const stats = {
      totalSchemas: this.schemas.length,
      activeSchemas: this.schemas.filter(s => s.isActive).length,
      visaTypes: [...new Set(this.schemas.map(s => s.visaType))].length,
      lastUpdated: new Date().toISOString()
    };

    this.emit('schema:stats-updated', stats);
  }

  /**
   * Get module status
   */
  getStatus() {
    return {
      ...super.getInfo(),
      activeTab: this.activeTab,
      schemasLoaded: this.schemas.length,
      currentSchema: this.currentSchema?.name || null,
      jsonEditorsActive: Object.values(this.jsonEditors).filter(e => e !== null).length,
      components: {
        schemaLibrary: !!this.schemaLibrary,
        visualBuilder: !!this.visualBuilder,
        schemaValidator: !!this.schemaValidator,
        schemaTemplates: !!this.schemaTemplates,
        jsonEditorManager: !!this.jsonEditorManager
      }
    };
  }
}

/**
 * Schema Library Component - Manages schema CRUD operations
 */
class SchemaLibrary {
  constructor(module) {
    this.module = module;
    this.schemas = [];
    this.currentPage = 0;
    this.pageSize = 12;
    this.currentFilters = {
      keyword: '',
      visaType: '',
      status: ''
    };

    // Mock data for demonstration
    this.mockSchemas = [
      {
        id: 'schema_001',
        name: 'Skilled Worker Application',
        description: 'Complete schema for skilled worker visa applications',
        visaType: 'SKILLED_WORKER',
        schemaVersion: '2.0',
        isActive: true,
        version: 3,
        createdAt: '2024-01-15T10:30:00Z',
        updatedAt: '2024-01-20T14:20:00Z',
        jsonTemplate: {
          personalDetails: {
            title: "",
            givenName: "",
            familyName: "",
            dateOfBirth: "",
            nationality: "",
            passportNumber: ""
          },
          employmentDetails: {
            jobTitle: "",
            employer: "",
            startDate: "",
            annualSalary: "",
            contract: ""
          },
          applicationDetails: {
            intendedArrivalDate: "",
            visaLength: "",
            applicationLocation: ""
          }
        },
        jsonSchema: {
          "$schema": "http://json-schema.org/draft-07/schema#",
          "type": "object",
          "properties": {
            "personalDetails": {
              "type": "object",
              "properties": {
                "title": {"type": "string", "enum": ["Mr", "Mrs", "Ms", "Dr"]},
                "givenName": {"type": "string", "minLength": 1},
                "familyName": {"type": "string", "minLength": 1},
                "dateOfBirth": {"type": "string", "format": "date"},
                "nationality": {"type": "string"},
                "passportNumber": {"type": "string", "minLength": 5}
              },
              "required": ["title", "givenName", "familyName", "dateOfBirth", "nationality", "passportNumber"]
            },
            "employmentDetails": {
              "type": "object",
              "properties": {
                "jobTitle": {"type": "string", "minLength": 1},
                "employer": {"type": "string", "minLength": 1},
                "startDate": {"type": "string", "format": "date"},
                "annualSalary": {"type": "number", "minimum": 20000},
                "contract": {"type": "string", "enum": ["PERMANENT", "TEMPORARY", "CONTRACT"]}
              },
              "required": ["jobTitle", "employer", "startDate", "annualSalary", "contract"]
            }
          },
          "required": ["personalDetails", "employmentDetails"]
        },
        dummyData: {
          personalDetails: {
            title: "Mr",
            givenName: "John",
            familyName: "Smith",
            dateOfBirth: "1985-06-15",
            nationality: "Canadian",
            passportNumber: "CA123456789"
          },
          employmentDetails: {
            jobTitle: "Software Engineer",
            employer: "Tech Corp Ltd",
            startDate: "2024-03-01",
            annualSalary: 65000,
            contract: "PERMANENT"
          }
        }
      },
      {
        id: 'schema_002',
        name: 'Student Visa Application',
        description: 'Schema for student visa applications',
        visaType: 'STUDENT_VISA',
        schemaVersion: '1.1',
        isActive: false,
        version: 2,
        createdAt: '2024-01-10T09:15:00Z',
        updatedAt: '2024-01-18T16:30:00Z',
        jsonTemplate: {
          personalDetails: {
            givenName: "",
            familyName: "",
            dateOfBirth: "",
            nationality: ""
          },
          educationDetails: {
            institution: "",
            course: "",
            startDate: "",
            duration: "",
            tuitionFees: ""
          }
        },
        jsonSchema: {
          "$schema": "http://json-schema.org/draft-07/schema#",
          "type": "object",
          "properties": {
            "personalDetails": {
              "type": "object",
              "properties": {
                "givenName": {"type": "string", "minLength": 1},
                "familyName": {"type": "string", "minLength": 1},
                "dateOfBirth": {"type": "string", "format": "date"},
                "nationality": {"type": "string"}
              },
              "required": ["givenName", "familyName", "dateOfBirth", "nationality"]
            },
            "educationDetails": {
              "type": "object",
              "properties": {
                "institution": {"type": "string", "minLength": 1},
                "course": {"type": "string", "minLength": 1},
                "startDate": {"type": "string", "format": "date"},
                "duration": {"type": "string"},
                "tuitionFees": {"type": "number", "minimum": 0}
              },
              "required": ["institution", "course", "startDate", "duration"]
            }
          },
          "required": ["personalDetails", "educationDetails"]
        },
        dummyData: {
          personalDetails: {
            givenName: "Alice",
            familyName: "Johnson",
            dateOfBirth: "1998-03-22",
            nationality: "American"
          },
          educationDetails: {
            institution: "University of Oxford",
            course: "Computer Science MSc",
            startDate: "2024-09-01",
            duration: "12 months",
            tuitionFees: 28000
          }
        }
      },
      {
        id: 'schema_003',
        name: 'Tourist Visa Profile',
        description: 'Schema for tourist visa applications with basic requirements',
        visaType: 'TOURIST_VISA',
        schemaVersion: '1.0',
        isActive: false,
        version: 1,
        createdAt: '2024-01-05T16:45:00Z',
        updatedAt: '2024-01-12T11:20:00Z',
        jsonTemplate: {
          personalDetails: {
            firstName: "",
            lastName: "",
            dateOfBirth: "",
            nationality: "",
            passportNumber: ""
          }
        },
        jsonSchema: {
          "$schema": "http://json-schema.org/draft-07/schema#",
          "type": "object"
        },
        dummyData: {
          personalDetails: {
            firstName: "Maria",
            lastName: "Garcia",
            dateOfBirth: "1992-08-10",
            nationality: "Spanish",
            passportNumber: "ES987654321"
          }
        }
      }
    ];
  }

  /**
   * Load schemas from API or mock data
   */
  async loadSchemas() {
    try {
      console.log('📚 Loading schemas...');

      try {
        // Use API service to call all schemas (including inactive ones)
        const response = await this.module.apiService.getSchemas();

        console.log('📚 API Response:', response);

        // Handle different response formats
        if (Array.isArray(response)) {
          // Direct array response
          this.schemas = response;
        } else if (response && response.content && Array.isArray(response.content)) {
          // Paginated response with content property
          this.schemas = response.content;
        } else if (response && Array.isArray(response.data)) {
          // Response with data property
          this.schemas = response.data;
        } else {
          // Fallback to empty array
          console.warn('⚠️ Unexpected response format:', response);
          this.schemas = [];
        }

        console.log('📚 Processed schemas:', this.schemas);
      } catch (error) {
        console.error('❌ Failed to load schemas from API:', error);
        console.log('📚 Using mock schema data');
        this.schemas = [...this.mockSchemas];
      }

      this.renderSchemaGrid();
      this.updateSchemaDropdown();

      console.log(`✅ Loaded ${this.schemas.length} schemas`);
    } catch (error) {
      console.error('❌ Failed to load schemas:', error);
      this.module.showNotification('Failed to load schemas', 'error');
    }
  }

  /**
   * Render schema grid
   */
  renderSchemaGrid() {
    const container = this.module.querySelector('#schemasGrid');
    if (!container) {
      console.error('❌ Schema grid container not found');
      return;
    }

    console.log('🔍 Rendering schema grid, total schemas:', this.schemas.length);
    console.log('📋 Current schemas:', this.schemas);

    if (this.schemas.length === 0) {
      container.innerHTML = `
        <div class="empty-state">
          <div class="empty-icon">📄</div>
          <h3>No Schemas Found</h3>
          <p>Create your first schema to get started</p>
          <button class="btn btn-primary" onclick="window.schemaManager.showNewSchemaForm()">
            Create Schema
          </button>
        </div>
      `;
      this.renderSchemaStats();
      return;
    }

    const filteredSchemas = this.getFilteredSchemas();
    console.log('🔍 Filtered schemas:', filteredSchemas.length, filteredSchemas);

    if (filteredSchemas.length === 0) {
      container.innerHTML = `
        <div class="empty-state">
          <div class="empty-icon">🔍</div>
          <h3>No Schemas Match Your Filters</h3>
          <p>Try adjusting your search criteria or filters</p>
          <button class="btn btn-outline" onclick="window.schemaManager.schemaLibrary.clearFilters()">
            Clear Filters
          </button>
        </div>
      `;
      this.renderSchemaStats();
      return;
    }

    const startIndex = this.currentPage * this.pageSize;
    const endIndex = startIndex + this.pageSize;
    const pageSchemas = filteredSchemas.slice(startIndex, endIndex);

    console.log('📄 Page schemas to render:', pageSchemas.length, pageSchemas);

    const gridHTML = pageSchemas.map(schema => this.createSchemaCard(schema)).join('');
    console.log('🎨 Generated HTML length:', gridHTML.length);
    
    container.innerHTML = gridHTML;

    this.renderPagination(filteredSchemas.length);
    this.renderSchemaStats();
  }

  /**
   * Render schema statistics
   */
  renderSchemaStats() {
    const statsContainer = this.module.querySelector('#schemaStats');
    if (!statsContainer) return;

    const totalSchemas = this.schemas.length;
    const activeSchemas = this.schemas.filter(s => s.isActive).length;
    const inactiveSchemas = totalSchemas - activeSchemas;
    const filteredSchemas = this.getFilteredSchemas();

    statsContainer.innerHTML = `
      <div class="schema-stats">
        <div class="stat-item">
          <span class="stat-value">${totalSchemas}</span>
          <span class="stat-label">Total Schemas</span>
        </div>
        <div class="stat-item">
          <span class="stat-value">${activeSchemas}</span>
          <span class="stat-label">✅ Active</span>
        </div>
        <div class="stat-item">
          <span class="stat-value">${inactiveSchemas}</span>
          <span class="stat-label">⏸️ Inactive</span>
        </div>
        <div class="stat-item">
          <span class="stat-value">${filteredSchemas.length}</span>
          <span class="stat-label">Filtered Results</span>
        </div>
      </div>
    `;
  }

  /**
   * Clear all filters
   */
  clearFilters() {
    this.currentFilters = {
      keyword: '',
      visaType: '',
      status: ''
    };
    this.currentPage = 0;

    // Reset form fields
    const searchInput = this.module.querySelector('#schemaSearch');
    const visaTypeFilter = this.module.querySelector('#schemaVisaTypeFilter');
    const statusFilter = this.module.querySelector('#schemaStatusFilter');

    if (searchInput) searchInput.value = '';
    if (visaTypeFilter) visaTypeFilter.value = '';
    if (statusFilter) statusFilter.value = '';

    this.renderSchemaGrid();
  }

  /**
   * Create schema card HTML
   */
  createSchemaCard(schema) {
    const statusClass = schema.isActive ? 'active' : 'inactive';
    const statusIcon = schema.isActive ? '✅' : '⏸️';
    const cardClass = schema.isActive ? '' : 'inactive';

    // Format visa type for display
    const visaTypeFormatted = schema.visaType ?
        schema.visaType.replace(/_/g, ' ').replace(/\b\w/g, l => l.toUpperCase()) :
        'Unknown';

    // Format date for display
    const updatedDate = schema.updatedAt ?
        new Date(schema.updatedAt).toLocaleDateString('en-US', {
          year: 'numeric',
          month: 'short',
          day: 'numeric'
        }) :
        'Unknown';

    return `
      <div class="schema-card ${cardClass}" data-schema-id="${schema.id}">
        <div class="schema-header">
          <h4 class="schema-title">${schema.name}</h4>
          <div class="schema-status ${statusClass}">
            ${statusIcon} ${schema.isActive ? 'Active' : 'Inactive'}
          </div>
        </div>
        
        <div class="schema-meta">
          <div class="meta-item">
            <span class="meta-label">Visa Type:</span>
            <span class="meta-value">${visaTypeFormatted}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">Version:</span>
            <span class="meta-value">v${schema.version || schema.schemaVersion || '1.0'}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">Updated:</span>
            <span class="meta-value">${updatedDate}</span>
          </div>
        </div>
        
        <div class="schema-description">
          ${schema.description || 'No description provided'}
        </div>
        
        <div class="schema-actions">
          <button class="btn btn-sm btn-outline" onclick="window.schemaManager.schemaLibrary.editSchema('${schema.id}')" title="Edit schema">
            ✏️ Edit
          </button>
          <button class="btn btn-sm btn-outline" onclick="window.schemaManager.schemaLibrary.cloneSchema('${schema.id}')" title="Clone schema">
            📋 Clone
          </button>
          <button class="btn btn-sm btn-outline" onclick="window.schemaManager.schemaLibrary.validateSchema('${schema.id}')" title="Validate schema">
            ✅ Validate
          </button>
          ${schema.isActive ? `
          <button class="btn btn-sm btn-outline" onclick="window.schemaManager.schemaLibrary.toggleSchemaStatus('${schema.id}')" title="Deactivate schema">
            ⏸️ Deactivate
          </button>
          ` : `
          <button class="btn btn-sm btn-success" onclick="window.schemaManager.schemaLibrary.toggleSchemaStatus('${schema.id}')" title="Activate schema">
            ✅ Activate
          </button>
          `}
          <button class="btn btn-sm btn-danger" onclick="window.schemaManager.schemaLibrary.deleteSchema('${schema.id}')" title="Delete schema">
            🗑️ Delete
          </button>
        </div>
      </div>
    `;
  }

  /**
   * Get filtered schemas based on current filters
   */
  getFilteredSchemas() {
    return this.schemas.filter(schema => {
      const matchesKeyword = !this.currentFilters.keyword ||
          schema.name.toLowerCase().includes(this.currentFilters.keyword.toLowerCase()) ||
          (schema.description && schema.description.toLowerCase().includes(this.currentFilters.keyword.toLowerCase()));

      const matchesVisaType = !this.currentFilters.visaType ||
          schema.visaType === this.currentFilters.visaType;

      const matchesStatus = !this.currentFilters.status ||
          (this.currentFilters.status === 'active' && schema.isActive) ||
          (this.currentFilters.status === 'inactive' && !schema.isActive);

      return matchesKeyword && matchesVisaType && matchesStatus;
    });
  }

  /**
   * Render pagination
   */
  renderPagination(totalItems) {
    const container = this.module.querySelector('#schemaPagination');
    if (!container) return;

    const totalPages = Math.ceil(totalItems / this.pageSize);
    if (totalPages <= 1) {
      container.innerHTML = '';
      return;
    }

    let paginationHTML = `
      <div class="pagination">
        <button class="btn btn-sm" ${this.currentPage === 0 ? 'disabled' : ''} 
                onclick="window.schemaManager.schemaLibrary.goToPage(${this.currentPage - 1})">
          ← Previous
        </button>
    `;

    for (let i = 0; i < totalPages; i++) {
      const isActive = i === this.currentPage ? 'active' : '';
      paginationHTML += `
        <button class="btn btn-sm ${isActive}" onclick="window.schemaManager.schemaLibrary.goToPage(${i})">
          ${i + 1}
        </button>
      `;
    }

    paginationHTML += `
        <button class="btn btn-sm" ${this.currentPage >= totalPages - 1 ? 'disabled' : ''} 
                onclick="window.schemaManager.schemaLibrary.goToPage(${this.currentPage + 1})">
          Next →
        </button>
      </div>
    `;

    container.innerHTML = paginationHTML;
  }

  /**
   * Go to specific page
   */
  goToPage(page) {
    if (page < 0 || page >= Math.ceil(this.getFilteredSchemas().length / this.pageSize)) return;
    this.currentPage = page;
    this.renderSchemaGrid();
  }

  /**
   * Search schemas
   */
  search(query) {
    this.currentFilters.keyword = query;
    this.currentPage = 0;
    this.renderSchemaGrid();
  }

  /**
   * Update filters
   */
  updateFilters(filters) {
    this.currentFilters = {...this.currentFilters, ...filters};
    this.currentPage = 0;
    this.renderSchemaGrid();
  }

  /**
   * Edit schema
   */
  editSchema(schemaId) {
    const schema = this.schemas.find(s => s.id === schemaId);
    if (!schema) return;

    this.module.currentSchema = schema;
    this.populateSchemaForm(schema);
    this.module.switchTab('library');
  }

  /**
   * Populate schema form with data
   */
  populateSchemaForm(schema) {
    const form = this.module.querySelector('#schemaForm');
    if (!form) return;

    // Populate basic fields
    this.setFieldValue('#schemaFormName', schema.name);
    this.setFieldValue('#schemaFormDescription', schema.description);
    this.setFieldValue('#schemaFormVisaType', schema.visaType);
    this.setFieldValue('#schemaFormVersion', schema.schemaVersion);
    this.setFieldValue('#schemaFormActive', schema.isActive, 'checkbox');

    // Load JSON data into editors
    setTimeout(() => {
      this.module.jsonEditorManager.loadSchemaData(schema);
    }, 100);
  }

  /**
   * Helper to set field value
   */
  setFieldValue(selector, value, type = 'text') {
    const field = this.module.querySelector(selector);
    if (!field) return;

    if (type === 'checkbox') {
      field.checked = value;
    } else {
      field.value = value || '';
    }
  }

  /**
   * Clone schema
   */
  async cloneSchema(schemaId) {
    const schema = this.schemas.find(s => s.id === schemaId);
    if (!schema) return;

    const newName = prompt(`Enter name for cloned schema:`, `${schema.name} - Copy`);
    if (!newName || newName.trim() === '') return;

    const clonedSchema = {
      ...schema,
      id: 'schema_' + Date.now(),
      name: newName.trim(),
      version: 1,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString()
    };

    try {
      await this.module.apiService.createSchema(clonedSchema);
    } catch (error) {
      this.addMockSchema(clonedSchema);
    }

    this.module.showNotification('✅ Schema cloned successfully', 'success');
    this.loadSchemas();
  }

  /**
   * Validate schema
   */
  validateSchema(schemaId) {
    const schema = this.schemas.find(s => s.id === schemaId);
    if (!schema) return;

    this.module.currentSchema = schema;
    this.module.switchTab('validator');
    this.module.schemaValidator.validateSchemaData(schema);
  }

  /**
   * Delete schema
   */
  async deleteSchema(schemaId) {
    if (!confirm('Are you sure you want to delete this schema?')) return;

    try {
      await this.module.apiService.deleteSchema(schemaId);
    } catch (error) {
      this.removeMockSchema(schemaId);
    }

    this.module.showNotification('✅ Schema deleted successfully', 'success');
    this.loadSchemas();
  }

  /**
   * Toggle schema active/inactive status
   */
  async toggleSchemaStatus(schemaId) {
    const schema = this.schemas.find(s => s.id === schemaId);
    if (!schema) return;

    const action = schema.isActive ? 'deactivate' : 'activate';
    const confirmMessage = `Are you sure you want to ${action} this schema?`;

    if (!confirm(confirmMessage)) return;

    try {
      await this.module.apiService.setSchemaActive(schemaId, !schema.isActive);

      // Update local schema data
      schema.isActive = !schema.isActive;

      this.module.showNotification(`✅ Schema ${action}d successfully`, 'success');
      this.renderSchemaGrid();
    } catch (error) {
      console.error(`❌ Failed to ${action} schema:`, error);
      this.module.showNotification(`Failed to ${action} schema`, 'error');
    }
  }

  /**
   * Update schema dropdown
   */
  updateSchemaDropdown() {
    const dropdown = this.module.querySelector('#schemaSelect');
    if (!dropdown) return;

    const options = this.schemas.map(schema =>
        `<option value="${schema.id}">${schema.name}</option>`
    ).join('');

    dropdown.innerHTML = `<option value="">Select a schema...</option>${options}`;
  }

  /**
   * Refresh schema list
   */
  refresh() {
    this.loadSchemas();
  }

  /**
   * Add mock schema (for demo purposes)
   */
  addMockSchema(schema) {
    this.mockSchemas.push(schema);
    this.schemas = [...this.mockSchemas];
  }

  /**
   * Update mock schema
   */
  updateMockSchema(schemaId, updatedSchema) {
    const index = this.mockSchemas.findIndex(s => s.id === schemaId);
    if (index > -1) {
      this.mockSchemas[index] = updatedSchema;
      this.schemas = [...this.mockSchemas];
    }
  }

  /**
   * Remove mock schema
   */
  removeMockSchema(schemaId) {
    this.mockSchemas = this.mockSchemas.filter(s => s.id !== schemaId);
    this.schemas = [...this.mockSchemas];
  }
}

/**
 * Visual Schema Builder Component - Interactive schema construction
 */
class VisualSchemaBuilder {
  constructor(module) {
    this.module = module;
    this.currentSchema = {
      type: 'object',
      properties: {}
    };
    this.selectedProperty = null;
    this.propertyTypes = ['string', 'number', 'integer', 'boolean', 'array', 'object'];
    this.formats = ['date', 'time', 'date-time', 'email', 'uri', 'ipv4', 'ipv6'];
  }

  /**
   * Initialize the visual builder
   */
  initialize() {
    console.log('🔧 Initializing Visual Schema Builder...');
    this.setupBuilderInterface();
    this.bindBuilderEvents();
    this.renderSchemaTree();
  }

  /**
   * Setup builder interface
   */
  setupBuilderInterface() {
    const container = this.module.querySelector('#visualBuilderContainer');
    if (!container) return;

    container.innerHTML = `
      <div class="builder-layout">
        <div class="builder-sidebar">
          <div class="property-types">
            <h4>Property Types</h4>
            ${this.propertyTypes.map(type => `
              <div class="property-type" draggable="true" data-type="${type}">
                ${this.getTypeIcon(type)} ${type}
              </div>
            `).join('')}
          </div>
          
          <div class="property-config" id="propertyConfig">
            <h4>Property Configuration</h4>
            <div class="config-content">
              <p>Select a property to configure</p>
            </div>
          </div>
        </div>
        
        <div class="builder-main">
          <div class="builder-toolbar">
            <button class="btn btn-sm" id="addRootProperty">➕ Add Property</button>
            <button class="btn btn-sm" id="importFromJson">📄 Import JSON</button>
            <button class="btn btn-sm" id="exportSchema">💾 Export Schema</button>
            <button class="btn btn-sm" id="previewSchema">👁️ Preview</button>
          </div>
          
          <div class="schema-tree" id="schemaTree">
            <!-- Schema tree will be rendered here -->
          </div>
        </div>
      </div>
    `;
  }

  /**
   * Bind builder events
   */
  bindBuilderEvents() {
    // Property type drag and drop
    this.setupDragAndDrop();

    // Toolbar actions
    this.module.bindEvent('#addRootProperty', 'click', () => this.addRootProperty());
    this.module.bindEvent('#importFromJson', 'click', () => this.importFromJson());
    this.module.bindEvent('#exportSchema', 'click', () => this.exportBuiltSchema());
    this.module.bindEvent('#previewSchema', 'click', () => this.previewSchema());
  }

  /**
   * Setup drag and drop functionality
   */
  setupDragAndDrop() {
    const propertyTypes = this.module.querySelectorAll('.property-type');
    const schemaTree = this.module.querySelector('#schemaTree');

    propertyTypes.forEach(type => {
      type.addEventListener('dragstart', (e) => {
        e.dataTransfer.setData('text/plain', e.target.dataset.type);
      });
    });

    if (schemaTree) {
      schemaTree.addEventListener('dragover', (e) => {
        e.preventDefault();
      });

      schemaTree.addEventListener('drop', (e) => {
        e.preventDefault();
        const propertyType = e.dataTransfer.getData('text/plain');
        this.addPropertyToSchema(propertyType, e.target);
      });
    }
  }

  /**
   * Get icon for property type
   */
  getTypeIcon(type) {
    const icons = {
      string: '📝',
      number: '🔢',
      integer: '🔢',
      boolean: '✅',
      array: '📋',
      object: '📁'
    };
    return icons[type] || '❓';
  }

  /**
   * Add root property
   */
  addRootProperty() {
    const name = prompt('Property name:');
    if (!name || name.trim() === '') return;

    const type = prompt('Property type (string, number, boolean, object, array):') || 'string';
    if (!this.propertyTypes.includes(type)) {
      this.module.showNotification('Invalid property type', 'error');
      return;
    }

    this.addPropertyToPath(name.trim(), type, []);
    this.renderSchemaTree();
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
      }
    }

    // Ensure properties object exists
    if (!target.properties) {
      target.properties = {};
    }

    // Add the new property
    target.properties[name] = this.createPropertyDefinition(type);
  }

  /**
   * Create property definition for type
   */
  createPropertyDefinition(type) {
    const definitions = {
      string: {type: 'string'},
      number: {type: 'number'},
      integer: {type: 'integer'},
      boolean: {type: 'boolean'},
      array: {
        type: 'array',
        items: {type: 'string'}
      },
      object: {
        type: 'object',
        properties: {}
      }
    };

    return definitions[type] || {type: 'string'};
  }

  /**
   * Render schema tree
   */
  renderSchemaTree() {
    const container = this.module.querySelector('#schemaTree');
    if (!container) return;

    container.innerHTML = this.renderSchemaNode(this.currentSchema, 'root', []);
  }

  /**
   * Render individual schema node
   */
  renderSchemaNode(node, name, path) {
    const nodeId = `node-${path.join('-')}-${name}`;
    let html = `<div class="schema-node" data-path="${path.join('.')}" data-name="${name}">`;

    html += `
      <div class="node-header" onclick="window.schemaManager.visualBuilder.selectProperty('${path.join('.')}', '${name}')">
        <span class="node-name">${name}</span>
        <span class="node-type">${node.type || 'object'}</span>
        <div class="node-actions">
          <button onclick="window.schemaManager.visualBuilder.editProperty('${path.join('.')}', '${name}')" title="Edit">✏️</button>
          <button onclick="window.schemaManager.visualBuilder.deleteProperty('${path.join('.')}', '${name}')" title="Delete">🗑️</button>
        </div>
      </div>
    `;

    if (node.properties) {
      html += '<div class="node-children">';
      Object.entries(node.properties).forEach(([propName, propDef]) => {
        const childPath = [...path, propName];
        html += this.renderSchemaNode(propDef, propName, childPath);
      });
      html += '</div>';
    }

    html += '</div>';
    return html;
  }

  /**
   * Select property for editing
   */
  selectProperty(path, name) {
    this.selectedProperty = {path: path.split('.').filter(p => p), name};
    this.renderPropertyConfig();
  }

  /**
   * Render property configuration panel
   */
  renderPropertyConfig() {
    const container = this.module.querySelector('#propertyConfig .config-content');
    if (!container || !this.selectedProperty) return;

    const property = this.getPropertyAtPath(this.selectedProperty.path, this.selectedProperty.name);
    if (!property) return;

    container.innerHTML = `
      <div class="property-form">
        <div class="form-group">
          <label>Property Name:</label>
          <input type="text" id="propName" value="${this.selectedProperty.name}">
        </div>
        
        <div class="form-group">
          <label>Type:</label>
          <select id="propType" onchange="window.schemaManager.visualBuilder.onTypeChange()">
            ${this.propertyTypes.map(type =>
        `<option value="${type}" ${property.type === type ? 'selected' : ''}>${type}</option>`
    ).join('')}
          </select>
        </div>
        
        <div class="form-group" id="stringOptions" style="${property.type === 'string' ? '' : 'display:none'}">
          <label>Format:</label>
          <select id="propFormat">
            <option value="">None</option>
            ${this.formats.map(format =>
        `<option value="${format}" ${property.format === format ? 'selected' : ''}>${format}</option>`
    ).join('')}
          </select>
        </div>
        
        <div class="form-group">
          <label>Description:</label>
          <textarea id="propDescription" rows="2">${property.description || ''}</textarea>
        </div>
        
        <div class="form-group">
          <label>
            <input type="checkbox" id="propRequired" ${property.required ? 'checked' : ''}> Required
          </label>
        </div>
        
        <div class="form-actions">
          <button class="btn btn-sm btn-primary" onclick="window.schemaManager.visualBuilder.updateProperty()">
            Update Property
          </button>
          <button class="btn btn-sm btn-danger" onclick="window.schemaManager.visualBuilder.deleteCurrentProperty()">
            Delete Property
          </button>
        </div>
      </div>
    `;
  }

  /**
   * Get property at specific path
   */
  getPropertyAtPath(path, name) {
    let target = this.currentSchema;

    for (const segment of path) {
      if (target.properties && target.properties[segment]) {
        target = target.properties[segment];
      } else {
        return null;
      }
    }

    return target.properties ? target.properties[name] : null;
  }

  /**
   * Handle type change in property config
   */
  onTypeChange() {
    const typeSelect = this.module.querySelector('#propType');
    const stringOptions = this.module.querySelector('#stringOptions');

    if (typeSelect && stringOptions) {
      stringOptions.style.display = typeSelect.value === 'string' ? 'block' : 'none';
    }
  }

  /**
   * Update current property
   */
  updateProperty() {
    if (!this.selectedProperty) return;

    const name = this.module.querySelector('#propName')?.value?.trim();
    const type = this.module.querySelector('#propType')?.value;
    const format = this.module.querySelector('#propFormat')?.value;
    const description = this.module.querySelector('#propDescription')?.value?.trim();
    const required = this.module.querySelector('#propRequired')?.checked;

    if (!name || !type) {
      this.module.showNotification('Name and type are required', 'error');
      return;
    }

    // Update property
    const property = this.getPropertyAtPath(this.selectedProperty.path, this.selectedProperty.name);
    if (property) {
      property.type = type;
      if (format) property.format = format;
      if (description) property.description = description;
      // Handle required at parent level
    }

    this.renderSchemaTree();
    this.module.showNotification('✅ Property updated', 'success');
  }

  /**
   * Delete current property
   */
  deleteCurrentProperty() {
    if (!this.selectedProperty) return;

    if (confirm('Are you sure you want to delete this property?')) {
      this.deleteProperty(this.selectedProperty.path.join('.'), this.selectedProperty.name);
      this.selectedProperty = null;
      this.renderPropertyConfig();
    }
  }

  /**
   * Delete property
   */
  deleteProperty(path, name) {
    const pathArray = path ? path.split('.').filter(p => p) : [];
    let target = this.currentSchema;

    for (const segment of pathArray) {
      if (target.properties && target.properties[segment]) {
        target = target.properties[segment];
      } else {
        return;
      }
    }

    if (target.properties && target.properties[name]) {
      delete target.properties[name];
      this.renderSchemaTree();
      this.module.showNotification('✅ Property deleted', 'success');
    }
  }

  /**
   * Import schema from JSON
   */
  importFromJson() {
    const jsonInput = prompt('Paste JSON Schema:');
    if (!jsonInput) return;

    try {
      const schema = JSON.parse(jsonInput);
      this.currentSchema = schema;
      this.renderSchemaTree();
      this.module.showNotification('✅ Schema imported successfully', 'success');
    } catch (error) {
      this.module.showNotification('❌ Invalid JSON', 'error');
    }
  }

  /**
   * Export built schema
   */
  exportBuiltSchema() {
    const schemaJson = JSON.stringify(this.currentSchema, null, 2);
    const blob = new Blob([schemaJson], {type: 'application/json'});
    const url = URL.createObjectURL(blob);

    const link = document.createElement('a');
    link.href = url;
    link.download = 'schema.json';
    link.click();

    URL.revokeObjectURL(url);
    this.module.showNotification('✅ Schema exported', 'success');
  }

  /**
   * Preview schema
   */
  previewSchema() {
    const preview = JSON.stringify(this.currentSchema, null, 2);
    const modal = document.createElement('div');
    modal.innerHTML = `
      <div class="modal-overlay" onclick="this.parentElement.remove()">
        <div class="modal-content" onclick="event.stopPropagation()">
          <div class="modal-header">
            <h3>Schema Preview</h3>
            <button onclick="this.closest('.modal-overlay').parentElement.remove()">✕</button>
          </div>
          <div class="modal-body">
            <pre><code>${preview}</code></pre>
          </div>
        </div>
      </div>
    `;
    document.body.appendChild(modal);
  }

  /**
   * Load schema from data
   */
  loadSchemaFromData(schemaData) {
    this.currentSchema = schemaData || {type: 'object', properties: {}};
    this.renderSchemaTree();
  }

  /**
   * Save current schema
   */
  async saveSchema() {
    const schemaData = {
      jsonSchema: this.currentSchema,
      name: prompt('Schema name:') || 'Untitled Schema',
      description: prompt('Schema description:') || '',
      visaType: 'CUSTOM',
      schemaVersion: '1.0',
      isActive: true
    };

    if (schemaData.name !== 'Untitled Schema') {
      await this.module.createSchema(schemaData);
    }
  }
}

/**
 * Schema Validator Component - Comprehensive schema validation
 */
class SchemaValidator {
  constructor(module) {
    this.module = module;
    this.validationHistory = [];
    this.currentValidation = null;
  }

  /**
   * Initialize the validator
   */
  initialize() {
    console.log('✅ Initializing Schema Validator...');
    this.setupValidatorInterface();
    this.bindValidatorEvents();
  }

  /**
   * Setup validator interface
   */
  setupValidatorInterface() {
    const container = this.module.querySelector('#schemaValidatorContainer');
    if (!container) return;

    container.innerHTML = `
      <div class="validator-layout">
        <div class="validator-input">
          <div class="input-section">
            <h4>JSON Schema to Validate</h4>
            <textarea id="schemaToValidate" rows="12" placeholder="Paste your JSON Schema here..."></textarea>
            <div class="input-actions">
              <button class="btn btn-primary" id="validateSchema">🔍 Validate Schema</button>
              <button class="btn btn-outline" id="loadFromLibrary">📚 Load from Library</button>
              <button class="btn btn-outline" id="loadSampleSchema">📄 Load Sample</button>
            </div>
          </div>
          
          <div class="test-data-section">
            <h4>Test Data (Optional)</h4>
            <textarea id="testDataInput" rows="8" placeholder="Paste test data to validate against schema..."></textarea>
            <div class="input-actions">
              <button class="btn btn-outline" id="validateTestData">✅ Validate Test Data</button>
              <button class="btn btn-outline" id="generateSampleData">🎲 Generate Sample</button>
            </div>
          </div>
        </div>
        
        <div class="validator-results">
          <div class="results-header">
            <h4>Validation Results</h4>
            <div class="results-actions">
              <button class="btn btn-sm" id="clearResults">🗑️ Clear</button>
              <button class="btn btn-sm" id="exportResults">💾 Export</button>
            </div>
          </div>
          
          <div class="results-content" id="validationResults">
            <div class="no-results">
              <p>No validation results yet. Enter a schema and click "Validate Schema" to start.</p>
            </div>
          </div>
        </div>
      </div>
    `;
  }

  /**
   * Bind validator events
   */
  bindValidatorEvents() {
    this.module.bindEvent('#validateSchema', 'click', () => this.validateCurrentSchema());
    this.module.bindEvent('#validateTestData', 'click', () => this.validateTestData());
    this.module.bindEvent('#loadFromLibrary', 'click', () => this.loadFromLibrary());
    this.module.bindEvent('#loadSampleSchema', 'click', () => this.loadSampleSchema());
    this.module.bindEvent('#generateSampleData', 'click', () => this.generateSampleData());
    this.module.bindEvent('#clearResults', 'click', () => this.clearResults());
    this.module.bindEvent('#exportResults', 'click', () => this.exportResults());
  }

  /**
   * Validate current schema
   */
  validateCurrentSchema() {
    const schemaText = this.module.querySelector('#schemaToValidate')?.value?.trim();
    if (!schemaText) {
      this.module.showNotification('Please enter a schema to validate', 'warning');
      return;
    }

    let schema;
    try {
      schema = JSON.parse(schemaText);
    } catch (error) {
      this.showValidationResult({
        isValid: false,
        error: 'Invalid JSON format',
        details: error.message,
        timestamp: new Date().toISOString()
      });
      return;
    }

    this.validateSchemaObject(schema);
  }

  /**
   * Validate schema object
   */
  validateSchemaObject(schema) {
    const validation = Validators.validateJsonSchema(schema);

    const result = {
      isValid: validation.isValid,
      error: validation.error,
      issues: validation.issues,
      schema: schema,
      timestamp: new Date().toISOString(),
      type: 'schema'
    };

    this.currentValidation = result;
    this.validationHistory.push(result);
    this.showValidationResult(result);
  }

  /**
   * Validate test data against schema
   */
  validateTestData() {
    const schemaText = this.module.querySelector('#schemaToValidate')?.value?.trim();
    const testDataText = this.module.querySelector('#testDataInput')?.value?.trim();

    if (!schemaText || !testDataText) {
      this.module.showNotification('Please enter both schema and test data', 'warning');
      return;
    }

    let schema, testData;
    try {
      schema = JSON.parse(schemaText);
      testData = JSON.parse(testDataText);
    } catch (error) {
      this.module.showNotification('Invalid JSON format', 'error');
      return;
    }

    const validation = this.validateDataAgainstSchema(testData, schema);

    const result = {
      ...validation,
      schema: schema,
      testData: testData,
      timestamp: new Date().toISOString(),
      type: 'data'
    };

    this.validationHistory.push(result);
    this.showValidationResult(result);
  }

  /**
   * Validate data against schema
   */
  validateDataAgainstSchema(data, schema) {
    // Basic validation implementation
    const errors = [];

    if (schema.type === 'object' && typeof data !== 'object') {
      errors.push('Data must be an object');
    }

    if (schema.properties) {
      Object.entries(schema.properties).forEach(([propName, propSchema]) => {
        if (data[propName] !== undefined) {
          const propErrors = this.validateProperty(data[propName], propSchema, propName);
          errors.push(...propErrors);
        }
      });

      // Check required properties
      if (schema.required) {
        schema.required.forEach(requiredProp => {
          if (data[requiredProp] === undefined) {
            errors.push(`Required property "${requiredProp}" is missing`);
          }
        });
      }
    }

    return {
      isValid: errors.length === 0,
      errors: errors,
      issues: errors
    };
  }

  /**
   * Validate individual property
   */
  validateProperty(value, schema, propName) {
    const errors = [];

    if (schema.type && typeof value !== schema.type) {
      if (!(schema.type === 'number' && typeof value === 'number')) {
        errors.push(`Property "${propName}" should be ${schema.type}, got ${typeof value}`);
      }
    }

    if (schema.minLength && typeof value === 'string' && value.length < schema.minLength) {
      errors.push(`Property "${propName}" should have minimum length ${schema.minLength}`);
    }

    if (schema.minimum && typeof value === 'number' && value < schema.minimum) {
      errors.push(`Property "${propName}" should be >= ${schema.minimum}`);
    }

    return errors;
  }

  /**
   * Show validation result
   */
  showValidationResult(result) {
    const container = this.module.querySelector('#validationResults');
    if (!container) return;

    const statusIcon = result.isValid ? '✅' : '❌';
    const statusClass = result.isValid ? 'success' : 'error';
    const statusText = result.isValid ? 'Valid' : 'Invalid';

    let html = `
      <div class="validation-result ${statusClass}">
        <div class="result-header">
          <div class="result-status">
            ${statusIcon} ${statusText} ${result.type === 'data' ? 'Data' : 'Schema'}
          </div>
          <div class="result-timestamp">
            ${new Date(result.timestamp).toLocaleString()}
          </div>
        </div>
    `;

    if (!result.isValid) {
      html += `
        <div class="result-errors">
          <h5>Issues Found:</h5>
          <ul>
            ${(result.issues || result.errors || []).map(issue => `<li>${issue}</li>`).join('')}
          </ul>
        </div>
      `;
    } else {
      html += `
        <div class="result-success">
          <p>✅ ${result.type === 'data' ? 'Data validates successfully against the schema' : 'Schema is valid and well-formed'}</p>
        </div>
      `;
    }

    html += '</div>';
    container.innerHTML = html;
  }

  /**
   * Load schema from library
   */
  loadFromLibrary() {
    const schemas = this.module.schemaLibrary.schemas;
    if (schemas.length === 0) {
      this.module.showNotification('No schemas available in library', 'info');
      return;
    }

    const schemaList = schemas.map((schema, index) => `${index + 1}. ${schema.name}`).join('\n');
    const selection = prompt(`Select a schema to load:\n\n${schemaList}\n\nEnter number:`);

    if (selection) {
      const index = parseInt(selection) - 1;
      if (index >= 0 && index < schemas.length) {
        const schema = schemas[index];
        this.module.querySelector('#schemaToValidate').value = JSON.stringify(schema.jsonSchema, null, 2);
        this.module.showNotification(`✅ Loaded schema: ${schema.name}`, 'success');
      }
    }
  }

  /**
   * Load sample schema
   */
  loadSampleSchema() {
    const sampleSchema = {
      "$schema": "http://json-schema.org/draft-07/schema#",
      "type": "object",
      "properties": {
        "name": {
          "type": "string",
          "minLength": 1
        },
        "age": {
          "type": "number",
          "minimum": 0,
          "maximum": 120
        },
        "email": {
          "type": "string",
          "format": "email"
        },
        "active": {
          "type": "boolean"
        }
      },
      "required": ["name", "email"]
    };

    this.module.querySelector('#schemaToValidate').value = JSON.stringify(sampleSchema, null, 2);
    this.module.showNotification('✅ Sample schema loaded', 'success');
  }

  /**
   * Generate sample data
   */
  generateSampleData() {
    const schemaText = this.module.querySelector('#schemaToValidate')?.value?.trim();
    if (!schemaText) {
      this.module.showNotification('Please enter a schema first', 'warning');
      return;
    }

    try {
      const schema = JSON.parse(schemaText);
      const sampleData = this.generateSampleFromSchema(schema);
      this.module.querySelector('#testDataInput').value = JSON.stringify(sampleData, null, 2);
      this.module.showNotification('✅ Sample data generated', 'success');
    } catch (error) {
      this.module.showNotification('Failed to generate sample data', 'error');
    }
  }

  /**
   * Generate sample data from schema
   */
  generateSampleFromSchema(schema) {
    if (schema.type === 'object' && schema.properties) {
      const sample = {};
      Object.entries(schema.properties).forEach(([propName, propSchema]) => {
        sample[propName] = this.generateSampleValue(propSchema);
      });
      return sample;
    }

    return this.generateSampleValue(schema);
  }

  /**
   * Generate sample value for schema type
   */
  generateSampleValue(schema) {
    switch (schema.type) {
      case 'string':
        if (schema.format === 'email') return 'example@email.com';
        if (schema.format === 'date') return '2024-01-01';
        return 'sample text';
      case 'number':
      case 'integer':
        return schema.minimum || 42;
      case 'boolean':
        return true;
      case 'array':
        return [this.generateSampleValue(schema.items || {type: 'string'})];
      case 'object':
        return this.generateSampleFromSchema(schema);
      default:
        return null;
    }
  }

  /**
   * Clear validation results
   */
  clearResults() {
    const container = this.module.querySelector('#validationResults');
    if (container) {
      container.innerHTML = `
        <div class="no-results">
          <p>No validation results yet. Enter a schema and click "Validate Schema" to start.</p>
        </div>
      `;
    }
    this.validationHistory = [];
    this.currentValidation = null;
  }

  /**
   * Export validation results
   */
  exportResults() {
    if (this.validationHistory.length === 0) {
      this.module.showNotification('No validation results to export', 'warning');
      return;
    }

    const exportData = {
      validationHistory: this.validationHistory,
      exportedAt: new Date().toISOString(),
      summary: {
        totalValidations: this.validationHistory.length,
        successful: this.validationHistory.filter(v => v.isValid).length,
        failed: this.validationHistory.filter(v => !v.isValid).length
      }
    };

    const dataStr = JSON.stringify(exportData, null, 2);
    const blob = new Blob([dataStr], {type: 'application/json'});
    const url = URL.createObjectURL(blob);

    const link = document.createElement('a');
    link.href = url;
    link.download = `validation-results-${Date.now()}.json`;
    link.click();

    URL.revokeObjectURL(url);
    this.module.showNotification('✅ Validation results exported', 'success');
  }

  /**
   * Validate schema data (external method)
   */
  validateSchemaData(schemaData) {
    this.module.querySelector('#schemaToValidate').value = JSON.stringify(schemaData.jsonSchema, null, 2);
    if (schemaData.dummyData) {
      this.module.querySelector('#testDataInput').value = JSON.stringify(schemaData.dummyData, null, 2);
    }
    this.validateCurrentSchema();
  }
}

/**
 * Schema Templates Component - Preset schema templates management
 */
class SchemaTemplates {
  constructor(module) {
    this.module = module;
    this.templates = [];
    this.templateCategories = [
      'SKILLED_WORKER',
      'STUDENT_VISA',
      'TOURIST_VISA',
      'BUSINESS_VISA',
      'FAMILY_REUNION',
      'WORK_PERMIT'
    ];

    // Predefined templates
    this.defaultTemplates = [
      {
        id: 'template_skilled_worker',
        name: 'Skilled Worker Visa',
        category: 'SKILLED_WORKER',
        description: 'Complete schema template for skilled worker visa applications',
        jsonTemplate: {
          personalDetails: {
            title: "",
            givenName: "",
            familyName: "",
            fullNameAsOnPassport: "",
            sex: "",
            relationshipStatus: "",
            nationality: "",
            countryOfBirth: "",
            placeOfBirth: "",
            dateOfBirth: ""
          },
          employmentDetails: {
            jobTitle: "",
            employer: "",
            startDate: "",
            contract: "",
            annualSalary: "",
            jobCode: ""
          },
          applicationDetails: {
            intendedArrivalDate: "",
            visaLength: "",
            applicationLocation: ""
          }
        },
        jsonSchema: {
          "$schema": "http://json-schema.org/draft-07/schema#",
          "type": "object",
          "properties": {
            "personalDetails": {
              "type": "object",
              "properties": {
                "title": {"type": "string", "enum": ["Mr", "Mrs", "Ms", "Dr"]},
                "givenName": {"type": "string", "minLength": 1},
                "familyName": {"type": "string", "minLength": 1},
                "fullNameAsOnPassport": {"type": "string", "minLength": 1},
                "sex": {"type": "string", "enum": ["Male", "Female", "Other"]},
                "relationshipStatus": {"type": "string", "enum": ["Single", "Married", "Divorced", "Widowed"]},
                "nationality": {"type": "string"},
                "countryOfBirth": {"type": "string"},
                "placeOfBirth": {"type": "string"},
                "dateOfBirth": {"type": "string", "format": "date"}
              },
              "required": ["title", "givenName", "familyName", "fullNameAsOnPassport", "sex", "relationshipStatus", "nationality", "countryOfBirth", "placeOfBirth", "dateOfBirth"]
            },
            "employmentDetails": {
              "type": "object",
              "properties": {
                "jobTitle": {"type": "string", "minLength": 1},
                "employer": {"type": "string", "minLength": 1},
                "startDate": {"type": "string", "format": "date"},
                "contract": {"type": "string", "enum": ["PERMANENT", "TEMPORARY", "CONTRACT"]},
                "annualSalary": {"type": "number", "minimum": 20000},
                "jobCode": {"type": "string"}
              },
              "required": ["jobTitle", "employer", "startDate", "contract", "annualSalary", "jobCode"]
            },
            "applicationDetails": {
              "type": "object",
              "properties": {
                "intendedArrivalDate": {"type": "string", "format": "date"},
                "visaLength": {"type": "string", "enum": ["6 months", "1 year", "2 years", "3 years", "5 years"]},
                "applicationLocation": {"type": "string"}
              },
              "required": ["intendedArrivalDate", "visaLength", "applicationLocation"]
            }
          },
          "required": ["personalDetails", "employmentDetails", "applicationDetails"]
        },
        dummyData: {
          personalDetails: {
            title: "Mr",
            givenName: "John",
            familyName: "Smith",
            fullNameAsOnPassport: "John Alexander Smith",
            sex: "Male",
            relationshipStatus: "Married",
            nationality: "Canadian",
            countryOfBirth: "Canada",
            placeOfBirth: "Toronto",
            dateOfBirth: "1985-06-15"
          },
          employmentDetails: {
            jobTitle: "Software Engineer",
            employer: "Tech Corp Ltd",
            startDate: "2024-03-01",
            contract: "PERMANENT",
            annualSalary: 65000,
            jobCode: "2173"
          },
          applicationDetails: {
            intendedArrivalDate: "2024-04-01",
            visaLength: "3 years",
            applicationLocation: "London"
          }
        }
      },
      {
        id: 'template_student_visa',
        name: 'Student Visa',
        category: 'STUDENT_VISA',
        description: 'Schema template for student visa applications',
        jsonTemplate: {
          personalDetails: {
            givenName: "",
            familyName: "",
            dateOfBirth: "",
            nationality: "",
            passportNumber: ""
          },
          educationDetails: {
            institution: "",
            course: "",
            startDate: "",
            duration: "",
            tuitionFees: "",
            accommodationType: ""
          },
          financialDetails: {
            financialSupport: "",
            bankBalance: "",
            scholarships: ""
          }
        },
        jsonSchema: {
          "$schema": "http://json-schema.org/draft-07/schema#",
          "type": "object",
          "properties": {
            "personalDetails": {
              "type": "object",
              "properties": {
                "givenName": {"type": "string", "minLength": 1},
                "familyName": {"type": "string", "minLength": 1},
                "dateOfBirth": {"type": "string", "format": "date"},
                "nationality": {"type": "string"},
                "passportNumber": {"type": "string", "minLength": 5}
              },
              "required": ["givenName", "familyName", "dateOfBirth", "nationality", "passportNumber"]
            },
            "educationDetails": {
              "type": "object",
              "properties": {
                "institution": {"type": "string", "minLength": 1},
                "course": {"type": "string", "minLength": 1},
                "startDate": {"type": "string", "format": "date"},
                "duration": {"type": "string"},
                "tuitionFees": {"type": "number", "minimum": 0},
                "accommodationType": {"type": "string", "enum": ["University", "Private", "Homestay", "Other"]}
              },
              "required": ["institution", "course", "startDate", "duration", "tuitionFees"]
            },
            "financialDetails": {
              "type": "object",
              "properties": {
                "financialSupport": {"type": "string", "enum": ["Self", "Family", "Sponsor", "Government"]},
                "bankBalance": {"type": "number", "minimum": 0},
                "scholarships": {"type": "string"}
              },
              "required": ["financialSupport", "bankBalance"]
            }
          },
          "required": ["personalDetails", "educationDetails", "financialDetails"]
        },
        dummyData: {
          personalDetails: {
            givenName: "Alice",
            familyName: "Johnson",
            dateOfBirth: "1998-03-22",
            nationality: "American",
            passportNumber: "US123456789"
          },
          educationDetails: {
            institution: "University of Oxford",
            course: "Computer Science MSc",
            startDate: "2024-09-01",
            duration: "12 months",
            tuitionFees: 28000,
            accommodationType: "University"
          },
          financialDetails: {
            financialSupport: "Family",
            bankBalance: 35000,
            scholarships: "Merit Scholarship - £5000"
          }
        }
      },
      {
        id: 'template_tourist_visa',
        name: 'Tourist Visa',
        category: 'TOURIST_VISA',
        description: 'Simple schema template for tourist visa applications',
        jsonTemplate: {
          personalDetails: {
            givenName: "",
            familyName: "",
            dateOfBirth: "",
            nationality: "",
            passportNumber: ""
          },
          travelDetails: {
            purposeOfVisit: "",
            intendedArrivalDate: "",
            intendedDepartureDate: "",
            accommodationAddress: "",
            travelItinerary: ""
          }
        },
        jsonSchema: {
          "$schema": "http://json-schema.org/draft-07/schema#",
          "type": "object",
          "properties": {
            "personalDetails": {
              "type": "object",
              "properties": {
                "givenName": {"type": "string", "minLength": 1},
                "familyName": {"type": "string", "minLength": 1},
                "dateOfBirth": {"type": "string", "format": "date"},
                "nationality": {"type": "string"},
                "passportNumber": {"type": "string", "minLength": 5}
              },
              "required": ["givenName", "familyName", "dateOfBirth", "nationality", "passportNumber"]
            },
            "travelDetails": {
              "type": "object",
              "properties": {
                "purposeOfVisit": {
                  "type": "string",
                  "enum": ["Tourism", "Business", "Family Visit", "Medical", "Other"]
                },
                "intendedArrivalDate": {"type": "string", "format": "date"},
                "intendedDepartureDate": {"type": "string", "format": "date"},
                "accommodationAddress": {"type": "string"},
                "travelItinerary": {"type": "string"}
              },
              "required": ["purposeOfVisit", "intendedArrivalDate", "intendedDepartureDate", "accommodationAddress"]
            }
          },
          "required": ["personalDetails", "travelDetails"]
        },
        dummyData: {
          personalDetails: {
            givenName: "Maria",
            familyName: "Garcia",
            dateOfBirth: "1992-11-08",
            nationality: "Spanish",
            passportNumber: "ES987654321"
          },
          travelDetails: {
            purposeOfVisit: "Tourism",
            intendedArrivalDate: "2024-06-15",
            intendedDepartureDate: "2024-06-30",
            accommodationAddress: "Hotel Britannia, London",
            travelItinerary: "London (5 days), Edinburgh (3 days), Bath (2 days)"
          }
        }
      }
    ];
  }

  /**
   * Load templates
   */
  async loadTemplates() {
    console.log('📄 Loading schema templates...');

    try {
      // Use default template temporarily, can filter template types from schemas API later
      // Or wait for backend to provide dedicated templates endpoint
      console.log('📄 Using default templates (API endpoint not available yet)');
      this.templates = [...this.defaultTemplates];
    } catch (error) {
      console.error('❌ Error loading templates:', error);
      console.log('📄 Using default templates');
      this.templates = [...this.defaultTemplates];
    }

    this.renderTemplates();
    console.log(`✅ Loaded ${this.templates.length} templates`);
  }

  /**
   * Render templates grid
   */
  renderTemplates() {
    const container = this.module.querySelector('#schemaTemplatesContainer');
    if (!container) return;

    if (this.templates.length === 0) {
      container.innerHTML = `
        <div class="empty-state">
          <div class="empty-icon">📄</div>
          <h3>No Templates Available</h3>
          <p>Templates will be loaded automatically</p>
        </div>
      `;
      return;
    }

    const templatesHTML = this.templates.map(template => this.createTemplateCard(template)).join('');

    container.innerHTML = `
      <div class="templates-header">
        <h4>Schema Templates</h4>
        <div class="templates-actions">
          <button class="btn btn-sm" id="refreshTemplates">🔄 Refresh</button>
          <button class="btn btn-sm btn-primary" id="createTemplate">➕ Create Template</button>
        </div>
      </div>
      
      <div class="templates-grid">
        ${templatesHTML}
      </div>
    `;

    // Bind events
    this.module.bindEvent('#refreshTemplates', 'click', () => this.refresh());
    this.module.bindEvent('#createTemplate', 'click', () => this.createNewTemplate());
  }

  /**
   * Create template card HTML
   */
  createTemplateCard(template) {
    return `
      <div class="template-card" data-template-id="${template.id}">
        <div class="template-header">
          <h5 class="template-name">${template.name}</h5>
          <div class="template-category">${template.category.replace('_', ' ')}</div>
        </div>
        
        <div class="template-description">
          ${template.description}
        </div>
        
        <div class="template-stats">
          <div class="stat-item">
            <span class="stat-label">Properties:</span>
            <span class="stat-value">${this.countSchemaProperties(template.jsonSchema)}</span>
          </div>
          <div class="stat-item">
            <span class="stat-label">Required:</span>
            <span class="stat-value">${this.countRequiredProperties(template.jsonSchema)}</span>
          </div>
        </div>
        
        <div class="template-actions">
          <button class="btn btn-sm btn-primary" onclick="window.schemaManager.schemaTemplates.useTemplate('${template.id}')">
            🎯 Use Template
          </button>
          <button class="btn btn-sm btn-outline" onclick="window.schemaManager.schemaTemplates.previewTemplate('${template.id}')">
            👁️ Preview
          </button>
          <button class="btn btn-sm btn-outline" onclick="window.schemaManager.schemaTemplates.editTemplate('${template.id}')">
            ✏️ Edit
          </button>
        </div>
      </div>
    `;
  }

  /**
   * Count schema properties recursively
   */
  countSchemaProperties(schema) {
    if (!schema || !schema.properties) return 0;

    let count = Object.keys(schema.properties).length;
    Object.values(schema.properties).forEach(prop => {
      if (prop.type === 'object' && prop.properties) {
        count += this.countSchemaProperties(prop);
      }
    });

    return count;
  }

  /**
   * Count required properties
   */
  countRequiredProperties(schema) {
    if (!schema || !schema.required) return 0;

    let count = schema.required.length;
    if (schema.properties) {
      Object.values(schema.properties).forEach(prop => {
        if (prop.type === 'object') {
          count += this.countRequiredProperties(prop);
        }
      });
    }

    return count;
  }

  /**
   * Use template
   */
  useTemplate(templateId) {
    const template = this.templates.find(t => t.id === templateId);
    if (!template) return;

    // Switch to library tab and populate form
    this.module.switchTab('library');

    // Populate schema form with template data
    this.module.querySelector('#schemaFormName').value = template.name + ' - Copy';
    this.module.querySelector('#schemaFormDescription').value = template.description;
    this.module.querySelector('#schemaFormVisaType').value = template.category;
    this.module.querySelector('#schemaFormVersion').value = '1.0';
    this.module.querySelector('#schemaFormActive').checked = true;

    // Load template data into JSON editors
    setTimeout(() => {
      this.module.jsonEditorManager.loadTemplateData(template);
    }, 100);

    this.module.showNotification(`✅ Template "${template.name}" loaded`, 'success');
  }

  /**
   * Preview template
   */
  previewTemplate(templateId) {
    const template = this.templates.find(t => t.id === templateId);
    if (!template) return;

    const modal = document.createElement('div');
    modal.innerHTML = `
      <div class="modal-overlay" onclick="this.parentElement.remove()">
        <div class="modal-content large" onclick="event.stopPropagation()">
          <div class="modal-header">
            <h3>Template Preview: ${template.name}</h3>
            <button onclick="this.closest('.modal-overlay').parentElement.remove()">✕</button>
          </div>
          <div class="modal-body">
            <div class="template-preview">
              <div class="preview-section">
                <h4>📄 JSON Template</h4>
                <pre><code>${JSON.stringify(template.jsonTemplate, null, 2)}</code></pre>
              </div>
              
              <div class="preview-section">
                <h4>📋 JSON Schema</h4>
                <pre><code>${JSON.stringify(template.jsonSchema, null, 2)}</code></pre>
              </div>
              
              <div class="preview-section">
                <h4>🎲 Dummy Data</h4>
                <pre><code>${JSON.stringify(template.dummyData, null, 2)}</code></pre>
              </div>
            </div>
          </div>
          <div class="modal-actions">
            <button class="btn btn-primary" onclick="window.schemaManager.schemaTemplates.useTemplate('${template.id}'); this.closest('.modal-overlay').parentElement.remove();">
              🎯 Use This Template
            </button>
          </div>
        </div>
      </div>
    `;
    document.body.appendChild(modal);
  }

  /**
   * Edit template
   */
  editTemplate(templateId) {
    const template = this.templates.find(t => t.id === templateId);
    if (!template) return;

    // For now, just use the template (editing functionality can be extended)
    this.useTemplate(templateId);
    this.module.showNotification('Template loaded for editing', 'info');
  }

  /**
   * Create new template
   */
  createNewTemplate() {
    const name = prompt('Template name:');
    if (!name || name.trim() === '') return;

    const category = prompt('Template category (SKILLED_WORKER, STUDENT_VISA, etc.):') || 'CUSTOM';
    const description = prompt('Template description:') || '';

    const newTemplate = {
      id: 'template_' + Date.now(),
      name: name.trim(),
      category: category.toUpperCase(),
      description: description,
      jsonTemplate: {
        personalDetails: {
          givenName: "",
          familyName: "",
          dateOfBirth: ""
        }
      },
      jsonSchema: {
        "$schema": "http://json-schema.org/draft-07/schema#",
        "type": "object",
        "properties": {
          "personalDetails": {
            "type": "object",
            "properties": {
              "givenName": {"type": "string", "minLength": 1},
              "familyName": {"type": "string", "minLength": 1},
              "dateOfBirth": {"type": "string", "format": "date"}
            },
            "required": ["givenName", "familyName", "dateOfBirth"]
          }
        },
        "required": ["personalDetails"]
      },
      dummyData: {
        personalDetails: {
          givenName: "John",
          familyName: "Doe",
          dateOfBirth: "1990-01-01"
        }
      }
    };

    this.templates.push(newTemplate);
    this.renderTemplates();
    this.module.showNotification('✅ Template created successfully', 'success');
  }

  /**
   * Refresh templates
   */
  refresh() {
    this.loadTemplates();
  }

  /**
   * Get template by category
   */
  getTemplatesByCategory(category) {
    return this.templates.filter(t => t.category === category);
  }

  /**
   * Get default template for visa type
   */
  getDefaultTemplate(visaType) {
    return this.templates.find(t => t.category === visaType) || this.templates[0];
  }
}

/**
 * JSON Editor Manager - Manages JSON editor lifecycle and integration
 */
class JsonEditorManager {
  constructor(module) {
    this.module = module;
    this.editors = {
      template: null,
      schema: null,
      dummy: null
    };
    this.editorConfigs = {
      template: {
        mode: 'code', // Use code mode for better stability
        placeholder: 'JSON Template structure...'
      },
      schema: {
        mode: 'code', // Always use code mode for schema to avoid $ref issues
        placeholder: 'JSON Schema definition...'
      },
      dummy: {
        mode: 'code', // Use code mode for consistency
        placeholder: 'Sample data...'
      }
    };
  }

  /**
   * Initialize JSON editors
   */
  initializeEditors() {
    console.log('📝 Initializing JSON editors...');

    try {
      Object.keys(this.editors).forEach(editorType => {
        try {
          this.initializeEditor(editorType);
        } catch (error) {
          console.error(`Failed to initialize ${editorType} editor:`, error);
          // Ensure fallback is available
          this.fallbackToTextarea(editorType, error);
        }
      });

      // Setup textarea listeners for stats and enhanced features
      this.setupTextareaListeners();

      // Initialize the default tab (template)
      setTimeout(() => {
        this.switchJsonTab('template');

        // Debug: Check if tab buttons exist
        const tabButtons = this.module.querySelectorAll('[data-json-tab]');
        console.log(`🔍 Found ${tabButtons.length} JSON tab buttons after initialization`);
        tabButtons.forEach(btn => {
          console.log(`  - Tab button: ${btn.dataset.jsonTab}`);
        });
      }, 100);

      console.log('✅ JSON editors initialization completed');
    } catch (error) {
      console.error('❌ Critical error during JSON editors initialization:', error);
      // Fallback all editors to textarea mode
      Object.keys(this.editors).forEach(editorType => {
        this.fallbackToTextarea(editorType, error);
      });
    }
  }

  /**
   * Initialize specific editor - Using textarea mode for stability
   */
  initializeEditor(editorType) {
    const container = this.module.querySelector(`#${editorType}EditorContainer`);
    const textarea = this.module.querySelector(`#${editorType}JsonTextarea`);

    if (!container || !textarea) {
      console.warn(`Editor elements not found for ${editorType}`);
      return;
    }

    // For better stability and to avoid $ref issues, use textarea mode only
    console.log(`📝 Initializing ${editorType} editor in textarea mode for stability`);

    // Ensure container is visible for textarea display
    container.style.display = 'block';

    // Setup enhanced textarea
    this.setupEnhancedTextarea(editorType, textarea);

    // Add some default content to make textarea visible
    if (!textarea.value.trim()) {
      textarea.value = this.getDefaultContent(editorType);
    }

    // Mark editor as textarea-based
    this.editors[editorType] = null;

    console.log(`✅ ${editorType} editor initialized in enhanced textarea mode`);
  }

  /**
   * Get default content for editor type
   */
  getDefaultContent(editorType) {
    switch (editorType) {
      case 'template':
        return `{
  "personalInfo": {
    "firstName": "string",
    "lastName": "string",
    "dateOfBirth": "date",
    "passport": {
      "number": "string",
      "expiryDate": "date"
    }
  },
  "visaInfo": {
    "type": "string",
    "purpose": "string",
    "duration": "string"
  }
}`;
      case 'schema':
        return `{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "type": "object",
  "properties": {
    "personalInfo": {
      "type": "object",
      "properties": {
        "firstName": { "type": "string" },
        "lastName": { "type": "string" },
        "dateOfBirth": { "type": "string", "format": "date" }
      },
      "required": ["firstName", "lastName"]
    }
  },
  "required": ["personalInfo"]
}`;
      case 'dummy':
        return `{
  "personalInfo": {
    "firstName": "John",
    "lastName": "Doe",
    "dateOfBirth": "1990-01-01",
    "passport": {
      "number": "AB123456",
      "expiryDate": "2030-12-31"
    }
  },
  "visaInfo": {
    "type": "SKILLED_WORKER",
    "purpose": "Employment",
    "duration": "2 years"
  }
}`;
      default:
        return '{}';
    }
  }

  /**
   * Fallback to textarea (No longer needed - already using textarea mode)
   */
  fallbackToTextarea(editorType, error) {
    console.log(`Already using textarea mode for ${editorType}, no fallback needed`);
  }

  /**
   * Setup enhanced textarea with better features
   */
  setupEnhancedTextarea(editorType, textarea) {
    textarea.style.display = 'block';
    textarea.placeholder = this.editorConfigs[editorType].placeholder;

    // Add CSS class for better styling
    textarea.classList.add('json-enhanced-textarea');

    // Add JSON-specific features
    this.addTextareaFeatures(editorType, textarea);

    // Add validation
    textarea.addEventListener('blur', () => {
      this.validateTextareaJson(editorType, textarea);
    });

    // Add input event for real-time features
    textarea.addEventListener('input', () => {
      this.updateEditorStats(editorType);
      this.addAutoIndentation(textarea);
    });

    console.log(`📝 Enhanced textarea setup completed for ${editorType}`);
  }

  /**
   * Setup textarea fallback when JSON editor fails
   */
  setupTextareaFallback(editorType, textarea) {
    // Use the same enhanced setup
    this.setupEnhancedTextarea(editorType, textarea);
  }

  /**
   * Add enhanced features to textarea
   */
  addTextareaFeatures(editorType, textarea) {
    // Tab key handling for proper indentation
    textarea.addEventListener('keydown', (e) => {
      if (e.key === 'Tab') {
        e.preventDefault();
        const start = textarea.selectionStart;
        const end = textarea.selectionEnd;

        // Insert 2 spaces for tab
        const spaces = '  ';
        textarea.value = textarea.value.substring(0, start) + spaces + textarea.value.substring(end);
        textarea.selectionStart = textarea.selectionEnd = start + spaces.length;
      }

      // Auto-close brackets and quotes
      if (e.key === '{') {
        this.autoCloseBrackets(textarea, '{', '}');
      } else if (e.key === '[') {
        this.autoCloseBrackets(textarea, '[', ']');
      } else if (e.key === '"') {
        this.autoCloseQuotes(textarea);
      }
    });

    // Auto-save functionality
    let saveTimeout;
    textarea.addEventListener('input', () => {
      clearTimeout(saveTimeout);
      saveTimeout = setTimeout(() => {
        // Auto-save functionality could be added here
        console.log(`Auto-save triggered for ${editorType}`);
      }, 2000);
    });
  }

  /**
   * Auto-close brackets
   */
  autoCloseBrackets(textarea, openChar, closeChar) {
    const start = textarea.selectionStart;
    const end = textarea.selectionEnd;

    setTimeout(() => {
      if (textarea.value[start] === openChar) {
        textarea.value = textarea.value.substring(0, start + 1) + closeChar + textarea.value.substring(start + 1);
        textarea.selectionStart = textarea.selectionEnd = start + 1;
      }
    }, 0);
  }

  /**
   * Auto-close quotes
   */
  autoCloseQuotes(textarea) {
    const start = textarea.selectionStart;

    setTimeout(() => {
      if (textarea.value[start] === '"') {
        textarea.value = textarea.value.substring(0, start + 1) + '"' + textarea.value.substring(start + 1);
        textarea.selectionStart = textarea.selectionEnd = start + 1;
      }
    }, 0);
  }

  /**
   * Add auto-indentation
   */
  addAutoIndentation(textarea) {
    // Simple auto-indentation logic
    const lines = textarea.value.split('\n');
    const currentLineIndex = textarea.value.substring(0, textarea.selectionStart).split('\n').length - 1;

    if (currentLineIndex > 0) {
      const currentLine = lines[currentLineIndex];
      const previousLine = lines[currentLineIndex - 1];

      // If previous line ends with { or [, add indentation
      if (previousLine.trim().endsWith('{') || previousLine.trim().endsWith('[')) {
        const indentation = this.getIndentation(previousLine) + '  ';
        if (!currentLine.startsWith(indentation)) {
          // Auto-indent current line
          lines[currentLineIndex] = indentation + currentLine.trimStart();
          textarea.value = lines.join('\n');
        }
      }
    }
  }

  /**
   * Get indentation from a line
   */
  getIndentation(line) {
    const match = line.match(/^(\s*)/);
    return match ? match[1] : '';
  }

  /**
   * Validate JSON in textarea
   */
  validateTextareaJson(editorType, textarea) {
    const value = textarea.value.trim();
    if (!value) return;

    try {
      JSON.parse(value);
      textarea.classList.remove('json-error');
    } catch (error) {
      textarea.classList.add('json-error');
      this.module.showNotification(`Invalid JSON in ${editorType} editor`, 'warning');
    }
  }

  /**
   * Sync editor content to textarea (No longer needed - keeping for compatibility)
   */
  syncEditorToTextarea(editorType) {
    // No-op since we're using textarea mode only
    console.log(`Sync not needed for ${editorType} - using textarea mode`);
  }

  /**
   * Load data into specific editor
   */
  loadDataIntoEditor(editorType, data) {
    const textarea = this.module.querySelector(`#${editorType}JsonTextarea`);

    if (!textarea) {
      console.warn(`Textarea not found for ${editorType}`);
      return;
    }

    // Clean data to prevent any issues
    const cleanData = this.cleanDataForEditor(data);

    try {
      // Since we're using textarea mode, directly set the value
      textarea.value = JSON.stringify(cleanData, null, 2);
      textarea.style.display = 'block';

      // Update stats
      this.updateEditorStats(editorType);

      console.log(`✅ Data loaded into ${editorType} textarea`);
    } catch (error) {
      console.warn(`Failed to load data into ${editorType} textarea:`, error);
      // Set empty object as fallback
      textarea.value = '{}';
    }
  }

  /**
   * Clean data for textarea display (simplified for textarea mode)
   */
  cleanDataForEditor(data) {
    if (!data || typeof data !== 'object') {
      return data;
    }

    try {
      // Simple validation - just ensure it's valid JSON
      const jsonString = JSON.stringify(data);
      return JSON.parse(jsonString);
    } catch (error) {
      console.warn('Failed to clean data:', error);
      return {};
    }
  }

  /**
   * Get data from specific editor
   */
  getDataFromEditor(editorType) {
    const textarea = this.module.querySelector(`#${editorType}JsonTextarea`);

    if (!textarea) {
      console.warn(`Textarea not found for ${editorType}`);
      return null;
    }

    // Since we're using textarea mode, get data from textarea
    if (textarea.value.trim()) {
      try {
        return JSON.parse(textarea.value);
      } catch (error) {
        console.warn(`Invalid JSON in ${editorType} textarea:`, error);
        return null;
      }
    }

    return null;
  }

  /**
   * Clear specific editor
   */
  clearEditor(editorType) {
    const textarea = this.module.querySelector(`#${editorType}JsonTextarea`);

    if (textarea) {
      textarea.value = '';
      textarea.classList.remove('json-error');
      this.updateEditorStats(editorType);
      console.log(`✅ ${editorType} editor cleared`);
    } else {
      console.warn(`Textarea not found for ${editorType}`);
    }
  }

  /**
   * Clear all editors
   */
  clearAllEditors() {
    Object.keys(this.editors).forEach(editorType => {
      this.clearEditor(editorType);
    });
  }

  /**
   * Collect data from all editors
   */
  collectAllData() {
    const data = {};

    Object.keys(this.editors).forEach(editorType => {
      const editorData = this.getDataFromEditor(editorType);
      if (editorData) {
        data[`json${editorType.charAt(0).toUpperCase() + editorType.slice(1)}`] = editorData;
      }
    });

    return data;
  }

  /**
   * Load schema data into all editors
   */
  loadSchemaData(schemaData) {
    if (schemaData.jsonTemplate) {
      this.loadDataIntoEditor('template', schemaData.jsonTemplate);
    }

    if (schemaData.jsonSchema) {
      this.loadDataIntoEditor('schema', schemaData.jsonSchema);
    }

    if (schemaData.dummyData) {
      this.loadDataIntoEditor('dummy', schemaData.dummyData);
    }
  }

  /**
   * Load template data (for schema templates)
   */
  loadTemplateData(templateData) {
    this.loadSchemaData(templateData);
  }

  /**
   * Set editor mode
   */
  setEditorMode(editorType, mode) {
    const editor = this.editors[editorType];
    if (editor && editor.setMode) {
      try {
        editor.setMode(mode);
        console.log(`✅ ${editorType} editor mode set to ${mode}`);
      } catch (error) {
        console.warn(`Failed to set ${editorType} editor mode:`, error);
      }
    }
  }

  /**
   * Destroy all editors (No-op for textarea mode)
   */
  destroyEditors() {
    // Since we're using textarea mode, just clear references
    this.editors = {
      template: null,
      schema: null,
      dummy: null
    };

    console.log('✅ Editor references cleared');
  }

  /**
   * Reinitialize editors (useful after DOM changes)
   */
  reinitializeEditors() {
    console.log('🔄 Reinitializing editors...');
    this.destroyEditors();
    setTimeout(() => {
      this.initializeEditors();
    }, 100);
  }

  /**
   * Update editor statistics
   */
  updateEditorStats(editorType) {
    const textarea = this.module.querySelector(`#${editorType}JsonTextarea`);
    if (!textarea) return;

    const content = textarea.value || '';
    const lineCount = content.split('\n').length;
    const charCount = content.length;

    // Update stats display
    const lineCountSpan = this.module.querySelector(`#${editorType}LineCount`);
    const sizeSpan = this.module.querySelector(`#${editorType}Size`);

    if (lineCountSpan) lineCountSpan.textContent = lineCount;
    if (sizeSpan) sizeSpan.textContent = charCount;
  }

  /**
   * Setup textarea listeners for stats update
   */
  setupTextareaListeners() {
    ['template', 'schema', 'dummy'].forEach(editorType => {
      const textarea = this.module.querySelector(`#${editorType}JsonTextarea`);
      if (textarea) {
        textarea.addEventListener('input', () => {
          this.updateEditorStats(editorType);
        });
        textarea.addEventListener('keyup', () => {
          this.updateEditorStats(editorType);
        });
        // Initial update
        this.updateEditorStats(editorType);
      }
    });
  }

  /**
   * Format JSON content
   */
  formatJson(editorType) {
    const textarea = this.module.querySelector(`#${editorType}JsonTextarea`);
    if (!textarea) return;

    const content = textarea.value.trim();
    if (!content) return;

    try {
      const parsed = JSON.parse(content);
      const formatted = JSON.stringify(parsed, null, 2);
      textarea.value = formatted;
      this.updateEditorStats(editorType);
      this.module.showNotification(`✅ ${editorType} JSON formatted successfully`, 'success');
    } catch (error) {
      this.module.showNotification(`❌ Invalid JSON in ${editorType} editor`, 'error');
      console.error('JSON format error:', error);
    }
  }

  /**
   * Validate JSON content
   */
  validateJson(editorType) {
    const textarea = this.module.querySelector(`#${editorType}JsonTextarea`);
    if (!textarea) return;

    const content = textarea.value.trim();
    if (!content) {
      this.module.showNotification(`⚠️ ${editorType} editor is empty`, 'warning');
      return;
    }

    try {
      const parsed = JSON.parse(content);

      // Additional validation for schema type
      if (editorType === 'schema') {
        this.validateJsonSchema(parsed);
      }

      this.module.showNotification(`✅ ${editorType} JSON is valid`, 'success');
    } catch (error) {
      this.module.showNotification(`❌ Invalid JSON in ${editorType} editor: ${error.message}`, 'error');
      console.error('JSON validation error:', error);
    }
  }

  /**
   * Validate JSON Schema structure
   */
  validateJsonSchema(schema) {
    const requiredFields = ['type'];
    const missingFields = requiredFields.filter(field => !schema.hasOwnProperty(field));

    if (missingFields.length > 0) {
      throw new Error(`Missing required fields: ${missingFields.join(', ')}`);
    }

    if (schema.type === 'object' && schema.properties) {
      // Validate properties structure
      Object.keys(schema.properties).forEach(key => {
        const prop = schema.properties[key];
        if (typeof prop !== 'object' || !prop.type) {
          throw new Error(`Invalid property definition for '${key}'`);
        }
      });
    }
  }

  /**
   * Toggle fullscreen mode
   */
  toggleFullscreen(editorType) {
    const container = this.module.querySelector('.json-editors-section');
    if (!container) return;

    if (container.classList.contains('json-editor-fullscreen')) {
      this.exitFullscreen(container);
    } else {
      this.enterFullscreen(container, editorType);
    }
  }

  /**
   * Enter fullscreen mode
   */
  enterFullscreen(container, editorType) {
    // Switch to the target editor tab
    this.switchJsonTab(editorType);

    // Add fullscreen class
    container.classList.add('json-editor-fullscreen');

    // Add escape key listener
    this.fullscreenKeyListener = (e) => {
      if (e.key === 'Escape') {
        this.exitFullscreen(container);
      }
    };
    document.addEventListener('keydown', this.fullscreenKeyListener);

    // Update button text
    const button = container.querySelector(`[data-json-content="${editorType}"] .json-control-btn[onclick*="toggleFullscreen"]`);
    if (button) {
      button.innerHTML = '🔙 Exit Fullscreen';
    }

    this.module.showNotification(`📺 Entered fullscreen mode for ${editorType} editor`, 'info');
  }

  /**
   * Exit fullscreen mode
   */
  exitFullscreen(container) {
    container.classList.remove('json-editor-fullscreen');

    // Remove escape key listener
    if (this.fullscreenKeyListener) {
      document.removeEventListener('keydown', this.fullscreenKeyListener);
      this.fullscreenKeyListener = null;
    }

    // Reset button text
    const buttons = container.querySelectorAll('.json-control-btn[onclick*="toggleFullscreen"]');
    buttons.forEach(button => {
      button.innerHTML = '🔍 Fullscreen';
    });

    this.module.showNotification('📺 Exited fullscreen mode', 'info');
  }

  /**
   * Switch JSON tab
   */
  switchJsonTab(tabName) {
    console.log(`🔄 Switching JSON tab to: ${tabName}`);

    const tabButtons = this.module.querySelectorAll('.json-tab-btn');
    const tabPanes = this.module.querySelectorAll('.json-tab-pane');

    console.log(`Found ${tabButtons.length} tab buttons and ${tabPanes.length} tab panes`);

    if (tabButtons.length === 0 || tabPanes.length === 0) {
      console.error('❌ JSON tab elements not found');
      return;
    }

    // Update tab buttons
    let activeButtonFound = false;
    tabButtons.forEach(btn => {
      btn.classList.remove('active');
      if (btn.dataset.jsonTab === tabName) {
        btn.classList.add('active');
        activeButtonFound = true;
        console.log(`✅ Activated button for ${tabName}`);
      }
    });

    // Update tab panes and ensure proper display
    let activePaneFound = false;
    tabPanes.forEach(pane => {
      pane.classList.remove('active');
      pane.style.display = 'none'; // Explicitly hide all panes

      if (pane.dataset.jsonContent === tabName) {
        pane.classList.add('active');
        pane.style.display = 'block'; // Explicitly show active pane
        activePaneFound = true;
        console.log(`✅ Activated pane for ${tabName}`);

        // Ensure the textarea in this pane is visible
        const textarea = pane.querySelector('.json-textarea');
        const container = pane.querySelector('.json-editor-container');

        if (textarea) {
          textarea.style.display = 'block';
          console.log(`✅ Textarea visible for ${tabName}`);
        }

        if (container) {
          container.style.display = 'block';
          console.log(`✅ Container visible for ${tabName}`);
        }
      }
    });

    if (!activeButtonFound) {
      console.error(`❌ No button found for tab: ${tabName}`);
    }
    if (!activePaneFound) {
      console.error(`❌ No pane found for tab: ${tabName}`);
    }

    // Update editor stats for the new active tab
    setTimeout(() => {
      this.updateEditorStats(tabName);
    }, 50);

    console.log(`✅ JSON tab switch to ${tabName} completed`);
  }
}

// Global JSON Editor Functions
window.formatJson = function (editorType) {
  if (window.schemaManager && window.schemaManager.jsonEditorManager) {
    window.schemaManager.jsonEditorManager.formatJson(editorType);
  }
};

window.validateJson = function (editorType) {
  if (window.schemaManager && window.schemaManager.jsonEditorManager) {
    window.schemaManager.jsonEditorManager.validateJson(editorType);
  }
};

window.toggleFullscreen = function (editorType) {
  if (window.schemaManager && window.schemaManager.jsonEditorManager) {
    window.schemaManager.jsonEditorManager.toggleFullscreen(editorType);
  }
};

// Global registration
window.SchemaManagerModule = SchemaManagerModule; 