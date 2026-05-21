/**
 * Legal Rule Manager Module
 * Handles CRUD operations for legal rules, search, filtering, and validation
 */
class LegalRuleManagerModule extends BaseModule {
  constructor(options = {}) {
    super(options);
    this.moduleName = 'LegalRuleManager';
    this.container = options.container || document.getElementById('legal-rule-workspace');
    this.rules = [];
    this.filteredRules = [];
    this.currentPage = 1;
    this.pageSize = 12;
    this.totalPages = 1;
    this.currentRule = null;
    this.searchDebounceTimer = null;

    // Tab management
    this.currentTab = 'list';
    this.tabContents = {};
    this.tabButtons = {};

    // Form state
    this.formData = {};
    this.isDirty = false;

    // Validation condition editor state
    this.conditionEditorMode = 'simple';

    this.initializeEventListeners();
    this.loadInitialData();
  }

  /**
   * Initialize module-specific event listeners
   */
  initializeEventListeners() {
    if (!this.container) return;

    // Tab switching with better event handling
    this.container.addEventListener('click', (e) => {
      // Stop propagation to prevent conflicts with other modules
      const tabButton = e.target.closest('[data-legal-rule-tab]');
      if (tabButton && this.container.contains(tabButton)) {
        e.preventDefault();
        e.stopPropagation();
        const tabName = tabButton.getAttribute('data-legal-rule-tab');

        this.switchTab(tabName);
      }
    });

    // Search and filters
    this.setupSearchAndFilters();

    // Form handling
    this.setupFormHandlers();

    // Validation condition editor
    this.setupValidationConditionEditor();

    // Action buttons
    this.setupActionHandlers();
  }

  /**
   * Setup search and filter functionality
   */
  setupSearchAndFilters() {
    const searchInput = this.container.querySelector('#ruleSearch');
    const categoryFilter = this.container.querySelector('#ruleCategoryFilter');
    const severityFilter = this.container.querySelector('#ruleSeverityFilter');
    const countryFilter = this.container.querySelector('#ruleCountryFilter');
    const activeFilter = this.container.querySelector('#ruleActiveFilter');

    // Search with debouncing
    if (searchInput) {
      searchInput.addEventListener('input', (e) => {
        clearTimeout(this.searchDebounceTimer);
        this.searchDebounceTimer = setTimeout(() => {
          this.performSearch(e.target.value);
        }, 300);
      });
    }

    // Filter handlers
    [categoryFilter, severityFilter, countryFilter, activeFilter].forEach(filter => {
      if (filter) {
        filter.addEventListener('change', () => {
          this.applyFilters();
        });
      }
    });
  }

  /**
   * Setup form handlers
   */
  setupFormHandlers() {
    const form = this.container.querySelector('#legalRuleForm');
    if (form) {
      form.addEventListener('submit', (e) => {
        e.preventDefault();
        this.saveRule();
      });

      // Track form changes
      form.addEventListener('input', () => {
        this.isDirty = true;
      });

      form.addEventListener('change', () => {
        this.isDirty = true;
      });
    }
  }

  /**
   * Setup validation condition editor
   */
  setupValidationConditionEditor() {
    const conditionTabs = this.container.querySelectorAll('[data-condition-tab]');

    conditionTabs.forEach(tab => {
      tab.addEventListener('click', (e) => {
        e.preventDefault();
        const mode = tab.getAttribute('data-condition-tab');
        this.switchConditionEditorMode(mode);
      });
    });

    // Sync between simple and advanced modes
    this.syncConditionEditorModes();
  }

  /**
   * Setup action handlers
   */
  setupActionHandlers() {
    const actionHandlers = {
      'newLegalRule': () => this.createNewRule(),
      'importLegalRules': () => this.importRules(),
      'exportLegalRules': () => this.exportRules(),
      'saveRule': () => this.saveRule(),
      'clearRuleForm': () => this.clearForm(),
      'previewRule': () => this.previewRule(),
      'testRule': () => this.testRule(),
      'runValidationTest': () => this.runValidationTest(),
      'clearTestData': () => this.clearTestData(),
      'refreshRules': () => this.loadRules(),
      'bulkActions': () => this.showBulkActions()
    };

    Object.entries(actionHandlers).forEach(([id, handler]) => {
      const element = this.container.querySelector(`#${id}`);
      if (element) {
        element.addEventListener('click', handler);
      }
    });
  }

  /**
   * Switch between tabs
   */
  switchTab(tabName) {
    // Validate tabName
    if (!tabName || typeof tabName !== 'string') {
      console.error('❌ Invalid Legal Rule tab name:', tabName);
      return;
    }

    // Prevent switching to the same tab
    if (this.currentTab === tabName) {
      return;
    }

    // Update tab buttons (only within Legal Rules workspace)
    const tabButtons = this.container.querySelectorAll('.workspace-tabs [data-legal-rule-tab]');
    tabButtons.forEach(btn => {
      btn.classList.remove('active');
    });

    const activeBtn = this.container.querySelector(`.workspace-tabs [data-legal-rule-tab="${tabName}"]`);
    if (activeBtn) {
      activeBtn.classList.add('active');
    } else {
      console.error(`❌ Legal Rule tab button not found: ${tabName}`);
      return;
    }

    // Update tab contents (only within Legal Rules workspace)
    const tabContents = this.container.querySelectorAll('.workspace-content [data-tab-content]');
    tabContents.forEach(content => {
      content.style.display = 'none';
    });

    const activeContent = this.container.querySelector(`.workspace-content [data-tab-content="${tabName}"]`);
    if (activeContent) {
      activeContent.style.display = 'block';
    } else {
      console.error(`❌ Legal Rule tab content not found: ${tabName}`);
      return;
    }

    this.currentTab = tabName;

    // Load data for specific tabs
    if (tabName === 'list') {
      this.loadRules();
    } else if (tabName === 'validator') {
      this.loadRulesForValidator();
    }
  }

  /**
   * Load initial data
   */
  async loadInitialData() {
    try {
      await this.loadRules();
      await this.loadStatistics();
    } catch (error) {
      console.error('Error loading initial data:', error);
      this.showError('Failed to load initial data');
    }
  }

  /**
   * Load rules from API
   */
  async loadRules() {
    try {
      this.showLoading(true);

      const response = await this.apiService.get('/legal-rules');

      // Handle different response formats
      let rulesData = [];
      if (response.content && Array.isArray(response.content)) {
        // Spring Data pageable response format
        rulesData = response.content;
      } else if (response.data && Array.isArray(response.data)) {
        // Standard { data: [...] } format
        rulesData = response.data;
      } else if (Array.isArray(response)) {
        // Direct array response
        rulesData = response;
      } else if (response.success && response.data) {
        // Success wrapper format
        rulesData = response.data;
      }

      this.rules = rulesData;
      this.filteredRules = [...this.rules];

      this.renderRules();
      this.updatePagination();

    } catch (error) {
      console.error('Error loading rules:', error);
      this.showError('Failed to load legal rules');
    } finally {
      this.showLoading(false);
    }
  }

  /**
   * Load statistics
   */
  async loadStatistics() {
    try {
      const response = await this.apiService.get('/legal-rules/statistics');
      const stats = response.data || {};

      this.updateStatistics(stats);

    } catch (error) {
      console.error('Error loading statistics:', error);
      // Use default statistics if API fails
      this.updateStatistics({
        total: this.rules.length,
        active: this.rules.filter(r => r.isActive).length,
        critical: this.rules.filter(r => r.severity === 'CRITICAL').length,
        countries: new Set(this.rules.flatMap(r => r.applicableCountries || [])).size
      });
    }
  }

  /**
   * Update statistics display
   */
  updateStatistics(stats) {
    const elements = {
      totalRulesCount: stats.total || 0,
      activeRulesCount: stats.active || 0,
      criticalRulesCount: stats.critical || 0,
      countriesCount: stats.countries || 0
    };

    Object.entries(elements).forEach(([id, value]) => {
      const element = this.container.querySelector(`#${id}`);
      if (element) {
        element.textContent = value;
      }
    });
  }

  /**
   * Render rules grid
   */
  renderRules() {
    const rulesGrid = this.container.querySelector('#rulesGrid');
    if (!rulesGrid) return;

    // Calculate pagination
    const startIndex = (this.currentPage - 1) * this.pageSize;
    const endIndex = startIndex + this.pageSize;
    const paginatedRules = this.filteredRules.slice(startIndex, endIndex);

    if (paginatedRules.length === 0) {
      rulesGrid.innerHTML = this.renderEmptyState();
      return;
    }

    const rulesHtml = paginatedRules.map(rule => this.renderRuleCard(rule)).join('');
    rulesGrid.innerHTML = rulesHtml;

    // Add event listeners to rule cards
    this.attachRuleCardListeners();
  }

  /**
   * Render a single rule card
   */
  renderRuleCard(rule) {
    const severityClass = rule.severity ? rule.severity.toLowerCase() : 'info';
    const isActive = rule.isActive !== false;
    const countries = (rule.applicableCountries || []).slice(0, 3);
    const tags = (rule.tags || []).slice(0, 3);

    const countriesHtml = countries.map(country => {
      const flagEmoji = this.getCountryFlag(country);
      return `<span class="country-flag" title="${country}">${flagEmoji}</span>`;
    }).join('');

    const tagsHtml = tags.map(tag =>
        `<span class="rule-tag">${tag}</span>`
    ).join('');

    return `
            <div class="rule-card ${isActive ? '' : 'inactive'} severity-${severityClass}" data-rule-id="${rule.id}">
                <div class="rule-card-header">
                    <h4 class="rule-title">${rule.ruleTitle || 'Untitled Rule'}</h4>
                    <span class="rule-severity ${severityClass}">
                        ${this.getSeverityIcon(rule.severity)} ${rule.severity || 'INFO'}
                    </span>
                </div>
                
                <div class="rule-category">${this.formatCategory(rule.category)}</div>
                
                <div class="rule-description">${rule.ruleDescription || 'No description available'}</div>
                
                <div class="rule-countries">${countriesHtml}</div>
                
                <div class="rule-tags">${tagsHtml}</div>
                
                <div class="rule-meta">
                    <span class="rule-priority">Priority: ${rule.priorityWeight || 100}</span>
                    <span class="rule-status">
                        <span class="status-indicator ${isActive ? 'active' : 'inactive'}">
                            ${isActive ? '✅' : '⏸️'} ${isActive ? 'Active' : 'Inactive'}
                        </span>
                    </span>
                </div>
                
                <div class="rule-actions">
                    <button class="btn btn-sm btn-outline edit-rule" data-rule-id="${rule.id}">
                        ✏️ Edit
                    </button>
                    <button class="btn btn-sm btn-outline test-rule" data-rule-id="${rule.id}">
                        🧪 Test
                    </button>
                    <button class="btn btn-sm btn-outline ${isActive ? 'deactivate' : 'activate'}-rule" data-rule-id="${rule.id}">
                        ${isActive ? '⏸️ Deactivate' : '▶️ Activate'}
                    </button>
                </div>
            </div>
        `;
  }

  /**
   * Render empty state
   */
  renderEmptyState() {
    return `
            <div class="empty-state">
                <div class="empty-icon">⚖️</div>
                <h3>No Legal Rules Found</h3>
                <p>Start by creating your first legal rule or adjust your search criteria.</p>
                <button class="btn btn-primary" onclick="window.legalRuleManager.createNewRule()">
                    ➕ Create First Rule
                </button>
            </div>
        `;
  }

  /**
   * Attach event listeners to rule cards
   */
  attachRuleCardListeners() {
    const rulesGrid = this.container.querySelector('#rulesGrid');
    if (!rulesGrid) return;

    rulesGrid.addEventListener('click', (e) => {
      const ruleId = e.target.getAttribute('data-rule-id');
      if (!ruleId) return;

      if (e.target.classList.contains('edit-rule')) {
        this.editRule(ruleId);
      } else if (e.target.classList.contains('test-rule')) {
        this.testRule(ruleId);
      } else if (e.target.classList.contains('activate-rule')) {
        this.activateRule(ruleId);
      } else if (e.target.classList.contains('deactivate-rule')) {
        this.deactivateRule(ruleId);
      }
    });
  }

  /**
   * Perform search
   */
  performSearch(query) {
    if (!query.trim()) {
      this.filteredRules = [...this.rules];
    } else {
      const searchTerm = query.toLowerCase();
      this.filteredRules = this.rules.filter(rule =>
          rule.ruleTitle?.toLowerCase().includes(searchTerm) ||
          rule.ruleDescription?.toLowerCase().includes(searchTerm) ||
          rule.category?.toLowerCase().includes(searchTerm) ||
          (rule.tags || []).some(tag => tag.toLowerCase().includes(searchTerm))
      );
    }

    this.currentPage = 1;
    this.renderRules();
    this.updatePagination();
  }

  /**
   * Apply filters
   */
  applyFilters() {
    const filters = {
      category: this.container.querySelector('#ruleCategoryFilter')?.value,
      severity: this.container.querySelector('#ruleSeverityFilter')?.value,
      country: this.container.querySelector('#ruleCountryFilter')?.value,
      active: this.container.querySelector('#ruleActiveFilter')?.value
    };

    this.filteredRules = this.rules.filter(rule => {
      if (filters.category && rule.category !== filters.category) return false;
      if (filters.severity && rule.severity !== filters.severity) return false;
      if (filters.country && !(rule.applicableCountries || []).includes(filters.country)) return false;
      if (filters.active !== '' && rule.isActive !== (filters.active === 'true')) return false;
      return true;
    });

    this.currentPage = 1;
    this.renderRules();
    this.updatePagination();
  }

  /**
   * Create new rule
   */
  createNewRule() {
    this.currentRule = null;
    this.clearForm();
    this.switchTab('create');
  }

  /**
   * Edit existing rule
   */
  async editRule(ruleId) {
    try {
      const rule = this.rules.find(r => r.id === ruleId);
      if (!rule) {
        this.showError('Rule not found');
        return;
      }

      this.currentRule = rule;
      this.populateForm(rule);
      this.switchTab('create');

    } catch (error) {
      console.error('Error editing rule:', error);
      this.showError('Failed to load rule for editing');
    }
  }

  /**
   * Save rule
   */
  async saveRule() {
    try {
      const formData = this.collectFormData();

      // Validate form data
      if (!this.validateForm(formData)) {
        return;
      }

      this.showLoading(true);

      let response;
      if (this.currentRule) {
        // Update existing rule
        response = await this.apiService.put(`/legal-rules/${this.currentRule.id}`, formData);
      } else {
        // Create new rule
        response = await this.apiService.post('/legal-rules', formData);
      }

      this.showSuccess(this.currentRule ? 'Rule updated successfully' : 'Rule created successfully');
      this.isDirty = false;

      // Refresh rules list
      await this.loadRules();

      // Switch back to list view
      this.switchTab('list');

    } catch (error) {
      console.error('Error saving rule:', error);
      this.showError('Failed to save rule');
    } finally {
      this.showLoading(false);
    }
  }

  /**
   * Collect form data
   */
  collectFormData() {
    const form = this.container.querySelector('#legalRuleForm');
    if (!form) return {};

    const formData = new FormData(form);
    const data = {};

    // Basic fields
    data.ruleTitle = form.querySelector('#ruleTitle')?.value || '';
    data.ruleDescription = form.querySelector('#ruleDescription')?.value || '';
    data.category = form.querySelector('#ruleCategory')?.value || '';
    data.severity = form.querySelector('#ruleSeverity')?.value || '';
    data.sourceAuthority = form.querySelector('#sourceAuthority')?.value || '';
    data.sourceReference = form.querySelector('#sourceReference')?.value || '';
    data.effectiveDate = form.querySelector('#effectiveDate')?.value || null;
    data.expirationDate = form.querySelector('#expirationDate')?.value || null;
    data.priorityWeight = parseInt(form.querySelector('#priorityWeight')?.value) || 100;
    data.isActive = form.querySelector('#ruleIsActive')?.checked || false;

    // Applicable countries (multi-select)
    const countriesSelect = form.querySelector('#applicableCountries');
    data.applicableCountries = Array.from(countriesSelect.selectedOptions).map(option => option.value);

    // Applicable visa types (multi-select)
    const visaTypesSelect = form.querySelector('#applicableVisaTypes');
    data.applicableVisaTypes = Array.from(visaTypesSelect.selectedOptions).map(option => option.value);

    // Tags
    const tagsInput = form.querySelector('#ruleTags')?.value || '';
    data.tags = tagsInput.split(',').map(tag => tag.trim()).filter(tag => tag);

    // Validation condition
    data.validationCondition = this.collectValidationCondition();

    return data;
  }

  /**
   * Collect validation condition data
   */
  collectValidationCondition() {
    if (this.conditionEditorMode === 'simple') {
      const fieldPath = this.container.querySelector('#validationFieldPath')?.value || '';
      const conditionType = this.container.querySelector('#validationConditionType')?.value || '';
      const value = this.container.querySelector('#validationValue')?.value || '';

      if (fieldPath && conditionType) {
        return {
          field_path: fieldPath,
          condition: conditionType,
          value: value
        };
      }
    } else {
      const jsonInput = this.container.querySelector('#validationConditionJson')?.value || '';
      try {
        return JSON.parse(jsonInput);
      } catch (error) {
        console.warn('Invalid JSON in validation condition:', error);
        return {};
      }
    }

    return {};
  }

  /**
   * Populate form with rule data
   */
  populateForm(rule) {
    const form = this.container.querySelector('#legalRuleForm');
    if (!form) return;

    // Basic fields
    form.querySelector('#ruleTitle').value = rule.ruleTitle || '';
    form.querySelector('#ruleDescription').value = rule.ruleDescription || '';
    form.querySelector('#ruleCategory').value = rule.category || '';
    form.querySelector('#ruleSeverity').value = rule.severity || '';
    form.querySelector('#sourceAuthority').value = rule.sourceAuthority || '';
    form.querySelector('#sourceReference').value = rule.sourceReference || '';
    form.querySelector('#effectiveDate').value = rule.effectiveDate || '';
    form.querySelector('#expirationDate').value = rule.expirationDate || '';
    form.querySelector('#priorityWeight').value = rule.priorityWeight || 100;
    form.querySelector('#ruleIsActive').checked = rule.isActive !== false;

    // Multi-select fields
    const countriesSelect = form.querySelector('#applicableCountries');
    Array.from(countriesSelect.options).forEach(option => {
      option.selected = (rule.applicableCountries || []).includes(option.value);
    });

    const visaTypesSelect = form.querySelector('#applicableVisaTypes');
    Array.from(visaTypesSelect.options).forEach(option => {
      option.selected = (rule.applicableVisaTypes || []).includes(option.value);
    });

    // Tags
    form.querySelector('#ruleTags').value = (rule.tags || []).join(', ');

    // Validation condition
    this.populateValidationCondition(rule.validationCondition || {});
  }

  /**
   * Populate validation condition fields
   */
  populateValidationCondition(condition) {
    // Simple mode
    this.container.querySelector('#validationFieldPath').value = condition.field_path || '';
    this.container.querySelector('#validationConditionType').value = condition.condition || '';
    this.container.querySelector('#validationValue').value = condition.value || '';

    // Advanced mode
    this.container.querySelector('#validationConditionJson').value = JSON.stringify(condition, null, 2);
  }

  /**
   * Clear form
   */
  clearForm() {
    const form = this.container.querySelector('#legalRuleForm');
    if (form) {
      form.reset();

      // Reset multi-select fields
      const multiSelects = form.querySelectorAll('select[multiple]');
      multiSelects.forEach(select => {
        Array.from(select.options).forEach(option => {
          option.selected = false;
        });
      });

      // Reset validation condition
      this.container.querySelector('#validationConditionJson').value = '';
    }

    this.currentRule = null;
    this.isDirty = false;
  }

  /**
   * Validate form
   */
  validateForm(data) {
    const errors = [];

    if (!data.ruleTitle?.trim()) {
      errors.push('Rule title is required');
    }

    if (!data.category) {
      errors.push('Category is required');
    }

    if (!data.severity) {
      errors.push('Severity is required');
    }

    if (errors.length > 0) {
      this.showError('Please correct the following errors:\n' + errors.join('\n'));
      return false;
    }

    return true;
  }

  /**
   * Switch validation condition editor mode
   */
  switchConditionEditorMode(mode) {
    this.conditionEditorMode = mode;

    // Update tab buttons
    this.container.querySelectorAll('[data-condition-tab]').forEach(btn => {
      btn.classList.remove('active');
    });

    const activeBtn = this.container.querySelector(`[data-condition-tab="${mode}"]`);
    if (activeBtn) {
      activeBtn.classList.add('active');
    }

    // Update tab contents
    this.container.querySelectorAll('[data-condition-content]').forEach(content => {
      content.classList.remove('active');
    });

    const activeContent = this.container.querySelector(`[data-condition-content="${mode}"]`);
    if (activeContent) {
      activeContent.classList.add('active');
    }
  }

  /**
   * Sync between simple and advanced validation condition modes
   */
  syncConditionEditorModes() {
    const fieldPath = this.container.querySelector('#validationFieldPath');
    const conditionType = this.container.querySelector('#validationConditionType');
    const value = this.container.querySelector('#validationValue');
    const jsonInput = this.container.querySelector('#validationConditionJson');

    // Sync from simple to advanced
    [fieldPath, conditionType, value].forEach(input => {
      if (input) {
        input.addEventListener('input', () => {
          if (this.conditionEditorMode === 'simple') {
            const condition = {
              field_path: fieldPath.value,
              condition: conditionType.value,
              value: value.value
            };
            jsonInput.value = JSON.stringify(condition, null, 2);
          }
        });
      }
    });

    // Sync from advanced to simple
    if (jsonInput) {
      jsonInput.addEventListener('input', () => {
        if (this.conditionEditorMode === 'advanced') {
          try {
            const condition = JSON.parse(jsonInput.value);
            fieldPath.value = condition.field_path || '';
            conditionType.value = condition.condition || '';
            value.value = condition.value || '';
          } catch (error) {
            // Invalid JSON, don't sync
          }
        }
      });
    }
  }

  /**
   * Update pagination
   */
  updatePagination() {
    this.totalPages = Math.ceil(this.filteredRules.length / this.pageSize);

    const paginationContainer = this.container.querySelector('#rulesPagination');
    if (!paginationContainer) return;

    const paginationHtml = this.renderPagination();
    paginationContainer.innerHTML = paginationHtml;

    // Add event listeners
    paginationContainer.addEventListener('click', (e) => {
      if (e.target.classList.contains('page-btn')) {
        const page = parseInt(e.target.getAttribute('data-page'));
        this.goToPage(page);
      }
    });
  }

  /**
   * Render pagination
   */
  renderPagination() {
    if (this.totalPages <= 1) return '';

    const pages = [];
    const maxVisiblePages = 5;
    const startPage = Math.max(1, this.currentPage - Math.floor(maxVisiblePages / 2));
    const endPage = Math.min(this.totalPages, startPage + maxVisiblePages - 1);

    // Previous button
    if (this.currentPage > 1) {
      pages.push(`<button class="btn btn-outline btn-sm page-btn" data-page="${this.currentPage - 1}">← Previous</button>`);
    }

    // Page numbers
    for (let i = startPage; i <= endPage; i++) {
      const isActive = i === this.currentPage;
      pages.push(`
                <button class="btn ${isActive ? 'btn-primary' : 'btn-outline'} btn-sm page-btn" 
                        data-page="${i}" ${isActive ? 'disabled' : ''}>${i}</button>
            `);
    }

    // Next button
    if (this.currentPage < this.totalPages) {
      pages.push(`<button class="btn btn-outline btn-sm page-btn" data-page="${this.currentPage + 1}">Next →</button>`);
    }

    return `
            <div class="pagination-info">
                Showing ${((this.currentPage - 1) * this.pageSize) + 1} - ${Math.min(this.currentPage * this.pageSize, this.filteredRules.length)} 
                of ${this.filteredRules.length} rules
            </div>
            <div class="pagination-controls">
                ${pages.join('')}
            </div>
        `;
  }

  /**
   * Go to specific page
   */
  goToPage(page) {
    if (page >= 1 && page <= this.totalPages) {
      this.currentPage = page;
      this.renderRules();
      this.updatePagination();
    }
  }

  /**
   * Load rules for validator
   */
  async loadRulesForValidator() {
    const select = this.container.querySelector('#testRuleSelect');
    if (!select) return;

    select.innerHTML = '<option value="">Select a rule to test...</option>';

    this.rules.forEach(rule => {
      const option = document.createElement('option');
      option.value = rule.id;
      option.textContent = rule.ruleTitle || 'Untitled Rule';
      select.appendChild(option);
    });
  }

  /**
   * Run validation test
   */
  async runValidationTest() {
    const ruleId = this.container.querySelector('#testRuleSelect')?.value;
    const testData = this.container.querySelector('#testDataJson')?.value;

    if (!ruleId) {
      this.showError('Please select a rule to test');
      return;
    }

    if (!testData) {
      this.showError('Please provide test data');
      return;
    }

    try {
      const data = JSON.parse(testData);

      this.showLoading(true);

      const response = await this.apiService.post(`/legal-rules/${ruleId}/validate`, data);

      this.displayValidationResults(response.data);

    } catch (error) {
      console.error('Error running validation test:', error);
      this.showError('Failed to run validation test');
    } finally {
      this.showLoading(false);
    }
  }

  /**
   * Display validation results
   */
  displayValidationResults(results) {
    const container = this.container.querySelector('#validationResults');
    if (!container) return;

    const resultsHtml = results.map(result => {
      const resultClass = result.valid ? 'success' : 'error';
      return `
                <div class="validation-result ${resultClass}">
                    <div class="result-header">
                        <strong>${result.valid ? '✅ Valid' : '❌ Invalid'}</strong>
                    </div>
                    <div class="result-message">${result.message}</div>
                    ${result.details ? `<div class="result-details">${result.details}</div>` : ''}
                </div>
            `;
    }).join('');

    container.innerHTML = resultsHtml;
    container.scrollIntoView({behavior: 'smooth'});
  }

  /**
   * Clear test data
   */
  clearTestData() {
    this.container.querySelector('#testDataJson').value = '';
    this.container.querySelector('#validationResults').innerHTML = '';
  }

  /**
   * Utility methods
   */
  getCountryFlag(countryCode) {
    const flags = {
      'US': '🇺🇸',
      'CA': '🇨🇦',
      'UK': '🇬🇧',
      'AU': '🇦🇺',
      'DE': '🇩🇪',
      'FR': '🇫🇷',
      'JP': '🇯🇵',
      'CN': '🇨🇳'
    };
    return flags[countryCode] || '🌍';
  }

  getSeverityIcon(severity) {
    const icons = {
      'CRITICAL': '🔴',
      'HIGH': '🟠',
      'MEDIUM': '🟡',
      'LOW': '🟢',
      'INFO': '🔵'
    };
    return icons[severity] || '🔵';
  }

  formatCategory(category) {
    if (!category) return 'Uncategorized';
    return category.replace(/_/g, ' ').replace(/\b\w/g, l => l.toUpperCase());
  }

  /**
   * Show loading state
   */
  showLoading(show) {
    const loadingElements = this.container.querySelectorAll('.loading-placeholder');
    loadingElements.forEach(el => {
      el.style.display = show ? 'flex' : 'none';
    });
  }

  /**
   * Show error message
   */
  showError(message) {
    if (this.notificationService) {
      this.notificationService.error(message);
    } else {
      console.error(message);
      alert(message);
    }
  }

  /**
   * Show success message
   */
  showSuccess(message) {
    if (this.notificationService) {
      this.notificationService.success(message);
    } else {
      console.log(message);
      alert(message);
    }
  }
}

// Export for global use
window.LegalRuleManagerModule = LegalRuleManagerModule; 