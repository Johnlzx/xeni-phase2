/**
 * PromptManagerModule - Modern prompt management system
 * Extracted and refactored from legacy prompt-management.js (lines 1-2133)
 */
class PromptManagerModule extends BaseModule {
  constructor(options = {}) {
    super({
      moduleId: 'prompt-manager',
      ...options
    });

    // Core components
    this.templateLibrary = null;
    this.promptExecutor = null;
    this.fileUploader = null;
    this.modelConfiguration = null;
    this.parameterManager = null;

    // State management
    this.currentTemplate = null;
    this.executionHistory = [];
    this.uploadedFiles = [];
    this.parameters = [];

    // Configuration
    this.config = {
      maxFileSize: 10 * 1024 * 1024, // 10MB
      allowedFileTypes: [
        'application/pdf',
        'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
        'application/msword',
        'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
        'application/vnd.ms-excel',
        'text/csv',
        'image/png',
        'image/jpeg',
        'image/jpg',
        'image/gif'
      ],
      ...options.config
    };
  }

  /**
   * Initialize the prompt manager module
   */
  async onInit() {
    console.log('🚀 Initializing PromptManager module...');

    // Initialize core components
    this.initializeComponents();

    // Bind UI events
    this.bindUIEvents();

    // Load initial data
    await this.loadInitialData();

    // Setup keyboard shortcuts
    this.setupKeyboardShortcuts();

    console.log('✅ PromptManager module initialized');
  }

  /**
   * Initialize core components
   */
  initializeComponents() {
    this.templateLibrary = new TemplateLibrary(this);
    this.promptExecutor = new PromptExecutor(this);
    this.fileUploader = new FileUploader(this);
    this.modelConfiguration = new ModelConfiguration(this);
    this.parameterManager = new ParameterManager(this);

    // Initialize enhanced features
    this.initializeEnhancedFeatures();
  }

  /**
   * Initialize enhanced prompt management features
   */
  initializeEnhancedFeatures() {
    // Initialize template comparison
    if (this.templateLibrary.initializeTemplateComparison) {
      this.templateLibrary.initializeTemplateComparison();
    }

    // Initialize parameter testing
    if (this.parameterManager.initializeParameterTesting) {
      this.parameterManager.initializeParameterTesting();
    }

    // Initialize markdown editors for template content
    setTimeout(() => {
      this.initializeMarkdownEditors();
    }, 100);

    console.log('✅ Enhanced prompt management features initialized');
  }

  /**
   * Bind UI events
   */
  bindUIEvents() {
    // Template form submission
    this.bindEvent('#promptForm', 'submit', (e) => {
      e.preventDefault();
      this.executePrompt();
    });

    // Parameter management
    this.bindEvent('#addParameter', 'click', () => {
      this.parameterManager.addParameter();
    });

    // Preview functionality
    this.bindEvent('#previewPrompt', 'click', () => {
      this.previewPrompt();
    });

    // Template selection
    this.bindEvent('#templateName', 'change', (e) => {
      this.onTemplateChange(e.target.value);
    });

    // Real-time preview updates
    this.bindEvent('#templateContent', 'input', () => {
      this.updatePreview();
    });



    console.log('🔗 UI events bound');
  }

  /**
   * Load initial data
   */
  async loadInitialData() {
    try {
      console.log('📚 Loading initial data...');

      // Load templates first, then populate dropdown
      await this.templateLibrary.loadTemplates();

      // Ensure dropdown is populated after templates are loaded
      setTimeout(() => {
        console.log('🔄 Populating template dropdown after load...');
        this.templateLibrary.loadTemplateOptions();
      }, 500);

      // Load other data
      await Promise.all([
        this.updateStatistics()
      ]);

      console.log('✅ Initial data loaded successfully');
    } catch (error) {
      console.error('❌ Failed to load initial data:', error);
      this.showNotification('Failed to load initial data', 'error');
    }
  }

  /**
   * Setup keyboard shortcuts
   */
  setupKeyboardShortcuts() {
    document.addEventListener('keydown', (event) => {
      if (event.ctrlKey || event.metaKey) {
        switch (event.key) {
          case 'Enter':
            event.preventDefault();
            this.executePrompt();
            break;
          case 'p':
            event.preventDefault();
            this.previewPrompt();
            break;
          case 'r':
            event.preventDefault();
            this.clearForm();
            break;
        }
      }
    });
  }

  /**
   * Enhanced Execute Prompt - Advanced debugging and testing tool
   */
  async executePrompt() {
    try {
      // Pre-execution validation and setup
      const executionData = await this.prepareExecutionData();
      if (!executionData) return;

      // Show debug info before execution
      this.showExecutionDebugInfo(executionData);

      // Create execution session for tracking
      const executionSession = this.createExecutionSession(executionData);

      // Execute with enhanced monitoring
      const result = await this.executeWithDebugging(executionData, executionSession);

      // Enhanced result handling with debugging features
      await this.handleExecutionSuccessWithDebugging(result, executionSession);

    } catch (error) {
      console.error('❌ Prompt execution failed:', error);
      this.handleExecutionErrorWithDebugging(error);
    }
  }

  /**
   * Prepare and validate execution data
   */
  async prepareExecutionData() {
    const templateName = this.querySelector('#templateName')?.value;
    const templateContent = this.getMarkdownEditorValue('main');
    const overrideModel = this.querySelector('#overrideModel')?.value;

    // Enhanced validation
    const validationResult = this.validateExecutionInput(templateName, templateContent);
    if (!validationResult.valid) {
      this.showValidationErrors(validationResult.errors);
      return null;
    }

    // Collect parameters with validation
    const parameters = this.parameterManager.collectParameters();
    const parameterValidation = await this.validateParameters(templateName, parameters);
    if (!parameterValidation.valid) {
      this.showParameterValidationErrors(parameterValidation.errors);
      return null;
    }

    // Build execution data with debugging info
    const executionData = {
      templateName: templateName || 'Custom Template',
      customContent: templateContent && templateContent.trim() !== '' ? templateContent : null,
      parameters,
      modelOverride: overrideModel || null,
      files: this.fileUploader.getUploadedFiles(),
      executionOptions: {
        includeMetrics: true,
        trackPerformance: true,
        debugMode: true,
        validateBeforeExecution: true
      },
      // Debug metadata
      debugInfo: {
        timestamp: new Date().toISOString(),
        userAgent: navigator.userAgent,
        parameterCount: Object.keys(parameters).length,
        hasCustomContent: !!(templateContent && templateContent.trim()),
        fileCount: this.fileUploader.getUploadedFiles().length
      }
    };

    return executionData;
  }

  /**
   * Enhanced validation for execution input
   */
  validateExecutionInput(templateName, templateContent) {
    const errors = [];

    if (!templateName && (!templateContent || templateContent.trim() === '')) {
      errors.push('Please select a template or provide custom content');
    }

    if (templateContent && templateContent.trim().length > 10000) {
      errors.push('Template content exceeds maximum length (10,000 characters)');
    }

    // Check for required parameters
    const requiredParams = this.parameterManager.getRequiredParameters();
    const missingParams = requiredParams.filter(param => !param.value);
    if (missingParams.length > 0) {
      errors.push(`Missing required parameters: ${missingParams.map(p => p.name).join(', ')}`);
    }

    return {
      valid: errors.length === 0,
      errors
    };
  }

  /**
   * Validate parameters locally (frontend validation)
   */
  async validateParameters(templateName, parameters) {
    if (!templateName) return {valid: true, errors: []};

    const errors = [];

    try {
      // Basic parameter validation
      if (typeof parameters !== 'object' || parameters === null) {
        errors.push('Parameters must be an object');
        return {valid: false, errors};
      }

      // Check for empty parameter values
      const emptyParams = Object.entries(parameters)
          .filter(([key, value]) => {
            if (typeof value === 'string') {
              return value.trim() === '';
            }
            return value === null || value === undefined;
          })
          .map(([key]) => key);

      if (emptyParams.length > 0) {
        errors.push(`Empty parameter values: ${emptyParams.join(', ')}`);
      }

      // Check for parameter names containing special characters that could cause issues
      const invalidParamNames = Object.keys(parameters)
          .filter(key => /[<>{}\\|^~[\]`]/.test(key));

      if (invalidParamNames.length > 0) {
        errors.push(`Invalid parameter names (contain special characters): ${invalidParamNames.join(', ')}`);
      }

      // Check for extremely long parameter values that might cause issues
      const longParams = Object.entries(parameters)
          .filter(([key, value]) => typeof value === 'string' && value.length > 10000)
          .map(([key]) => key);

      if (longParams.length > 0) {
        errors.push(`Parameter values too long (>10k chars): ${longParams.join(', ')}`);
      }

      console.log(`✅ Parameter validation completed for ${templateName}:`, {
        valid: errors.length === 0,
        errorCount: errors.length,
        parameterCount: Object.keys(parameters).length
      });

      return {
        valid: errors.length === 0,
        errors
      };
    } catch (error) {
      console.warn('Parameter validation error:', error);
      errors.push('Parameter validation failed due to unexpected error');
      return {valid: false, errors};
    }
  }

  /**
   * Show execution debug information
   */
  showExecutionDebugInfo(executionData) {
    const debugContainer = this.querySelector('#executionDebugInfo');
    if (!debugContainer) return;

    const debugInfo = `
      <div class="debug-info">
        <h4>🔍 Execution Debug Info</h4>
        <div class="debug-grid">
          <div class="debug-item">
            <label>Template:</label>
            <span>${executionData.templateName}</span>
          </div>
          <div class="debug-item">
            <label>Parameters:</label>
            <span>${Object.keys(executionData.parameters).length} parameters</span>
          </div>
          <div class="debug-item">
            <label>Model:</label>
            <span>${executionData.modelOverride || 'Default'}</span>
          </div>
          <div class="debug-item">
            <label>Files:</label>
            <span>${executionData.files.length} files</span>
          </div>
          <div class="debug-item">
            <label>Custom Content:</label>
            <span>${executionData.customContent ? 'Yes' : 'No'}</span>
          </div>
        </div>
      </div>
    `;

    debugContainer.innerHTML = debugInfo;
    this.showElement(debugContainer);
  }

  /**
   * Create execution session for tracking
   */
  createExecutionSession(executionData) {
    const sessionId = 'exec_' + Date.now() + '_' + Math.random().toString(36).substr(2, 9);

    const session = {
      id: sessionId,
      startTime: performance.now(),
      templateName: executionData.templateName,
      parameters: {...executionData.parameters},
      debugLogs: [],
      metrics: {
        validationTime: 0,
        executionTime: 0,
        renderTime: 0,
        totalTime: 0
      }
    };

    // Store session for later reference
    this.currentExecutionSession = session;
    this.addExecutionToHistory(session);

    return session;
  }

  /**
   * Execute with enhanced debugging
   */
  async executeWithDebugging(executionData, session) {
    // Add debug logging
    session.debugLogs.push({
      timestamp: performance.now() - session.startTime,
      level: 'info',
      message: 'Starting execution',
      data: {parameterCount: Object.keys(executionData.parameters).length}
    });

    try {
      // Execute with timing
      const result = await this.promptExecutor.execute(executionData);

      session.debugLogs.push({
        timestamp: performance.now() - session.startTime,
        level: 'success',
        message: 'Execution completed successfully',
        data: {
          executionId: result.executionId,
          duration: result.performanceMetrics?.duration
        }
      });

      return result;

    } catch (error) {
      session.debugLogs.push({
        timestamp: performance.now() - session.startTime,
        level: 'error',
        message: 'Execution failed',
        data: {error: error.message}
      });
      throw error;
    }
  }

  /**
   * Enhanced success handling with debugging
   */
  async handleExecutionSuccessWithDebugging(result, session) {
    // Update session with results
    session.endTime = performance.now();
    session.totalTime = session.endTime - session.startTime;
    session.result = result;

    // Standard success handling
    this.handleExecutionSuccess(result);

    // Enhanced debugging features
    this.showExecutionAnalysis(result, session);
    this.updateExecutionHistory(session);
    this.saveParameterCombination(session);

    // Auto-suggestions for next steps
    this.showExecutionSuggestions(result, session);
  }

  /**
   * Show execution analysis
   */
  showExecutionAnalysis(result, session) {
    const analysisContainer = this.querySelector('#executionAnalysis');
    if (!analysisContainer) return;

    const analysis = this.analyzeExecution(result, session);
    const analysisHTML = this.renderExecutionAnalysis(analysis);

    analysisContainer.innerHTML = analysisHTML;
    this.showElement(analysisContainer);
  }

  /**
   * Analyze execution for insights
   */
  analyzeExecution(result, session) {
    const analysis = {
      performance: this.analyzePerformance(result, session),
      parameters: this.analyzeParameters(session),
      suggestions: this.generateSuggestions(result, session)
    };

    return analysis;
  }

  /**
   * Show validation errors
   */
  showValidationErrors(errors) {
    const errorHTML = errors.map(error => `<li>${error}</li>`).join('');
    this.showNotification(
        `<strong>Validation Errors:</strong><ul>${errorHTML}</ul>`,
        'error',
        null,
        8000
    );
  }

  /**
   * Show parameter validation errors
   */
  showParameterValidationErrors(errors) {
    const errorHTML = errors.map(error => `<li>${error}</li>`).join('');
    this.showNotification(
        `<strong>Parameter Validation:</strong><ul>${errorHTML}</ul>`,
        'warning',
        null,
        6000
    );
  }

  /**
   * Enhanced error handling with debugging
   */
  handleExecutionErrorWithDebugging(error) {
    // Standard error handling
    this.handleExecutionError(error);

    // Enhanced debugging
    this.showErrorAnalysis(error);
    this.logExecutionError(error);

    // Error recovery suggestions
    this.showErrorRecoverySuggestions(error);
  }

  /**
   * Show error analysis and diagnostics
   */
  showErrorAnalysis(error) {
    console.group('🔍 Execution Error Analysis');
    console.error('Error details:', error);
    console.log('Current session:', this.currentExecutionSession);
    console.log('Parameter state:', this.parameterManager.collectParameters());
    console.groupEnd();

    // Show user-friendly error analysis
    const errorType = this.categorizeError(error);
    const suggestions = this.getErrorSuggestions(errorType, error);

    this.showNotificationWithActions(
        `❌ Execution failed: ${error.message}`,
        'error',
        suggestions,
        10000
    );
  }

  /**
   * Add execution to history
   */
  addExecutionToHistory(session) {
    const history = this.getExecutionHistory();
    history.unshift(session);

    // Keep only last 20 executions
    if (history.length > 20) {
      history.splice(20);
    }

    localStorage.setItem('promptExecutionHistory', JSON.stringify(history));
    this.updateExecutionHistoryUI();
  }

  /**
   * Get execution history
   */
  getExecutionHistory() {
    try {
      return JSON.parse(localStorage.getItem('promptExecutionHistory') || '[]');
    } catch (error) {
      return [];
    }
  }

  /**
   * Preview prompt with current parameters
   */
  async previewPrompt() {
    try {
      const templateName = this.querySelector('#templateName')?.value;
      const templateContent = this.getMarkdownEditorValue('main');
      const parameters = this.parameterManager.collectParameters();

      if (!templateName && (!templateContent || templateContent.trim() === '')) {
        this.showNotification('Please select a template or provide content to preview', 'warning');
        return;
      }

      const previewData = {
        templateName: templateName || 'Custom Template',
        customContent: templateContent,
        parameters
      };

      const result = await this.apiService.post('/prompts/preview', previewData);

      if (result.success) {
        this.showPreviewResult(result.data.renderedPrompt);
      } else {
        throw new Error(result.message || 'Preview failed');
      }

    } catch (error) {
      console.error('❌ Preview failed:', error);
      this.showNotification('Preview failed: ' + error.message, 'error');
    }
  }

  /**
   * Handle template selection change
   */
  async onTemplateChange(templateName) {
    if (!templateName) {
      this.clearTemplateContent();
      return;
    }

    try {
      const template = await this.templateLibrary.getTemplate(templateName);
      if (template) {
        this.loadTemplateContent(template);
        this.parameterManager.extractParameters(template.content);
      }
    } catch (error) {
      console.error('❌ Failed to load template:', error);
      this.showNotification('Failed to load template', 'error');
    }
  }

  /**
   * Load template content into editor
   */
  loadTemplateContent(template) {
    const contentField = this.querySelector('#templateContent');
    if (contentField) {
      contentField.value = template.content || '';
      this.updatePreview();
    }

    // Update UI with template info
    this.displayTemplateInfo(template);
  }

  /**
   * Update preview in real-time
   */
  updatePreview() {
    const content = this.getMarkdownEditorValue('main') || '';
    const parameters = this.parameterManager.collectParameters();

    // Simple parameter replacement for preview
    let preview = content;
    Object.entries(parameters).forEach(([key, value]) => {
      const placeholder = `{{${key}}}`;
      preview = preview.replace(new RegExp(placeholder, 'g'), value || `[${key}]`);
    });

    const previewElement = this.querySelector('#previewContent');
    if (previewElement) {
      previewElement.textContent = preview;
    }
  }



  /**
   * Update statistics display
   */
  async updateStatistics() {
    try {
      const stats = await this.apiService.get('/prompts/statistics');

      if (stats.success) {
        this.displayStatistics(stats.data);
      }
    } catch (error) {
      console.warn('⚠️ Failed to load statistics:', error);
      // Use default stats
      this.displayStatistics({
        totalExecutions: 0,
        successRate: 0,
        avgDuration: 0,
        recentExecutions: []
      });
    }
  }

  /**
   * Display statistics in UI
   */
  displayStatistics(stats) {
    const elements = {
      totalExecutions: this.querySelector('#totalExecutions'),
      successRate: this.querySelector('#successRate'),
      avgDuration: this.querySelector('#avgDuration')
    };

    Object.entries(elements).forEach(([key, element]) => {
      if (element && stats[key] !== undefined) {
        const value = key === 'successRate' ? `${stats[key]}%` : stats[key];
        this.animateCounter(element, value);
      }
    });
  }

  /**
   * Animate counter to target value
   */
  animateCounter(element, targetValue) {
    const current = parseInt(element.textContent) || 0;
    const target = parseInt(targetValue) || 0;
    const duration = 1000;
    const steps = 50;
    const increment = (target - current) / steps;
    let step = 0;

    const timer = setInterval(() => {
      step++;
      const value = Math.round(current + (increment * step));
      element.textContent = value;

      if (step >= steps) {
        clearInterval(timer);
        element.textContent = targetValue;
      }
    }, duration / steps);
  }

  /**
   * Handle successful execution
   */
  handleExecutionSuccess(result) {
    console.log('✅ Prompt execution successful:', result);

    // Update execution history
    this.executionHistory.unshift({
      id: result.executionId,
      timestamp: Date.now(),
      result: result.result,
      metrics: result.performanceMetrics
    });

    // Keep only last 10 executions
    this.executionHistory = this.executionHistory.slice(0, 10);

    // Display result
    this.displayExecutionResult(result);

    // Update statistics
    this.updateStatistics();

    // Show success notification
    this.showNotification('Prompt executed successfully', 'success');

    // Emit event
    this.emit('prompt:executed', result);
  }

  /**
   * Handle execution error
   */
  handleExecutionError(error) {
    console.error('❌ Prompt execution error:', error);

    this.showNotification(`Execution failed: ${error.message}`, 'error');

    // Emit event
    this.emit('prompt:error', error);
  }

  /**
   * Format cost value with user-friendly display
   */
  formatCost(cost) {
    const numCost = parseFloat(cost) || 0;

    if (numCost === 0) return '$0.00';

    // For costs >= $1
    if (numCost >= 1) {
      return `$${numCost.toFixed(2)}`;
    }

    // For costs >= 1 cent
    if (numCost >= 0.01) {
      return `$${numCost.toFixed(3)}`;
    }

    // For costs >= 0.1 cent (1 mill)
    if (numCost >= 0.001) {
      return `$${numCost.toFixed(4)}`;
    }

    // For very small amounts, use micro-units
    if (numCost >= 0.000001) {
      const microCents = Math.round(numCost * 1000000);
      return `${microCents}μ¢`;
    }

    // For extremely small amounts, use nano-units
    if (numCost >= 0.000000001) {
      const nanoCents = Math.round(numCost * 1000000000);
      return `${nanoCents}n¢`;
    }

    // For negligible amounts
    return '< 0.001n¢';
  }

  /**
   * Get cost comparison for context
   */
  getCostComparison(cost) {
    const numCost = parseFloat(cost) || 0;

    // Cost references (approximate values)
    const references = [
      {threshold: 1.00, description: "premium API call"},
      {threshold: 0.10, description: "standard API call"},
      {threshold: 0.01, description: "basic API call"},
      {threshold: 0.001, description: "simple query"},
      {threshold: 0.0001, description: "token generation"}
    ];

    for (const ref of references) {
      if (numCost >= ref.threshold) {
        const times = Math.round(numCost / ref.threshold * 10) / 10;
        return times >= 1
            ? `≈ ${times}× ${ref.description}${times > 1 ? 's' : ''}`
            : `< 1× ${ref.description}`;
      }
    }

    // For very small costs
    const basicCallCost = 0.0001;
    const percentage = (numCost / basicCallCost * 100).toFixed(2);
    return `${percentage}% of a basic call`;
  }

  /**
   * Get cost display with tooltip explanation
   */
  getCostDisplayWithTooltip(cost) {
    const numCost = parseFloat(cost) || 0;
    const displayCost = this.formatCost(cost);
    const comparison = this.getCostComparison(cost);

    let tooltip = '';
    let cssClass = '';

    if (numCost >= 1) {
      tooltip = `💰 High Cost: $${numCost.toFixed(6)}\n🔄 ${comparison}`;
      cssClass = 'cost-standard';
    } else if (numCost >= 0.01) {
      tooltip = `💸 Medium Cost: $${numCost.toFixed(6)}\n🔄 ${comparison}`;
      cssClass = 'cost-cents';
    } else if (numCost >= 0.000001) {
      const microCents = Math.round(numCost * 1000000);
      tooltip = `🪙 Micro-cost: $${numCost.toFixed(8)}\n📊 ${microCents} micro-cents\n🔄 ${comparison}`;
      cssClass = 'cost-micro';
    } else if (numCost >= 0.000000001) {
      const nanoCents = Math.round(numCost * 1000000000);
      tooltip = `⚡ Nano-cost: $${numCost.toFixed(10)}\n📊 ${nanoCents} nano-cents\n🔄 ${comparison}`;
      cssClass = 'cost-nano';
    } else {
      tooltip = `✨ Negligible: Less than 1 nano-cent\n🔄 Essentially free`;
      cssClass = 'cost-negligible';
    }

    return {
      display: displayCost,
      tooltip: tooltip.replace(/\n/g, ' • '),
      cssClass: cssClass,
      originalValue: numCost,
      comparison: comparison
    };
  }

  /**
   * Format duration with appropriate units
   */
  formatDuration(ms) {
    const duration = parseInt(ms) || 0;

    if (duration < 1000) return `${duration}ms`;
    if (duration < 60000) return `${(duration / 1000).toFixed(1)}s`;

    const minutes = Math.floor(duration / 60000);
    const seconds = ((duration % 60000) / 1000).toFixed(0);
    return `${minutes}m ${seconds}s`;
  }

  /**
   * Format token count with commas for large numbers
   */
  formatTokens(tokens) {
    const tokenCount = parseInt(tokens) || 0;
    return tokenCount.toLocaleString();
  }

  /**
   * Render markdown content to HTML
   */
  renderMarkdown(content) {
    // Check if marked library is available
    if (typeof marked !== 'undefined') {
      // Configure marked options for security and better rendering
      marked.setOptions({
        breaks: true,           // Convert \n to <br>
        gfm: true,             // Use GitHub Flavored Markdown
        tables: true,          // Enable tables
        sanitize: false,       // We'll handle sanitization separately if needed
        smartLists: true,      // Use smarter list behavior
        smartypants: true,     // Use "smart" typographic punctuation
        highlight: function(code, lang) {
          // Basic syntax highlighting support
          return `<code class="language-${lang}">${this.escapeHtml(code)}</code>`;
        }.bind(this)
      });

      try {
        // Parse the markdown content
        return marked.parse(content);
      } catch (error) {
        console.error('Markdown parsing error:', error);
        // Fallback to escaped HTML if parsing fails
        return `<pre>${this.escapeHtml(content)}</pre>`;
      }
    } else {
      // Fallback if marked library is not loaded
      console.warn('Marked library not loaded, falling back to plain text');
      return `<pre>${this.escapeHtml(content)}</pre>`;
    }
  }

  /**
   * Toggle between markdown and raw view
   */
  toggleMarkdownView(executionId) {
    const resultContainer = this.querySelector('#executionResult');
    if (!resultContainer) return;

    const markdownContent = resultContainer.querySelector('.markdown-content');
    const rawContent = resultContainer.querySelector('.raw-content');
    const toggleButton = resultContainer.querySelector('[onclick*="toggleMarkdownView"]');

    if (markdownContent && rawContent) {
      const isMarkdownVisible = markdownContent.style.display !== 'none';
      markdownContent.style.display = isMarkdownVisible ? 'none' : 'block';
      rawContent.style.display = isMarkdownVisible ? 'block' : 'none';

      // Update toggle button tooltip
      if (toggleButton) {
        toggleButton.title = isMarkdownVisible ? 'Show Markdown' : 'Show Raw Text';
      }
    }
  }

  /**
   * Initialize markdown editors using EasyMDE
   */
  initializeMarkdownEditors() {
    // Store editor instances
    this.markdownEditors = {};

    // Initialize main template content editor
    const mainTextarea = document.getElementById('templateContent');
    if (mainTextarea && typeof EasyMDE !== 'undefined') {
      this.markdownEditors.main = new EasyMDE({
        element: mainTextarea,
        autoDownloadFontAwesome: true,
        placeholder: "Enter your prompt template here... Use {{parameter_name}} for dynamic parameters.",
        spellChecker: false,
        toolbar: [
          "bold", "italic", "heading", "|",
          "quote", "unordered-list", "ordered-list", "|",
          "link", "image", "table", "|",
          "preview", "side-by-side", "fullscreen", "|",
          "guide",
          {
            name: "custom-help",
            action: function(editor) {
              alert('Use {{parameter_name}} syntax for dynamic parameters in your templates.');
            },
            className: "fa fa-question-circle",
            title: "Template Parameters Help"
          }
        ],
        renderingConfig: {
          singleLineBreaks: false,
          codeSyntaxHighlighting: true,
        },
        status: ["autosave", "lines", "words", "cursor"],
        previewRender: (plainText, preview) => {
          // Custom preview render to handle {{parameters}}
          return this.renderMarkdownWithParameters(plainText);
        },
        minHeight: "300px",
        maxHeight: "600px"
      });

      // Set initial value if exists
      const currentValue = mainTextarea.getAttribute('data-initial-value');
      if (currentValue) {
        this.markdownEditors.main.value(currentValue);
      }
    }

    // Initialize template form content editor
    const formTextarea = document.getElementById('templateFormContent');
    if (formTextarea && typeof EasyMDE !== 'undefined') {
      this.markdownEditors.form = new EasyMDE({
        element: formTextarea,
        autoDownloadFontAwesome: true,
        placeholder: "Enter your prompt template here... Use {{parameter_name}} for dynamic parameters.",
        spellChecker: false,
        toolbar: [
          "bold", "italic", "heading", "|",
          "quote", "unordered-list", "ordered-list", "|",
          "link", "image", "table", "|",
          "preview", "side-by-side", "fullscreen", "|",
          "guide",
          {
            name: "custom-help",
            action: function(editor) {
              alert('Use {{parameter_name}} syntax for dynamic parameters in your templates.');
            },
            className: "fa fa-question-circle",
            title: "Template Parameters Help"
          }
        ],
        renderingConfig: {
          singleLineBreaks: false,
          codeSyntaxHighlighting: true,
        },
        status: ["autosave", "lines", "words", "cursor"],
        previewRender: (plainText, preview) => {
          // Custom preview render to handle {{parameters}}
          return this.renderMarkdownWithParameters(plainText);
        },
        minHeight: "400px",
        maxHeight: "800px"
      });

      // Set initial value if exists
      const currentFormValue = formTextarea.getAttribute('data-initial-value');
      if (currentFormValue) {
        this.markdownEditors.form.value(currentFormValue);
      }
    }

    console.log('✅ Markdown editors initialized');
  }

  /**
   * Render markdown while preserving parameter placeholders
   */
  renderMarkdownWithParameters(content) {
    if (!content) {
      return '<p class="text-muted">No content to preview</p>';
    }

    // Temporarily replace {{parameters}} with a special marker
    const paramPattern = /\{\{([^}]+)\}\}/g;
    const markers = [];
    let markedContent = content;

    // Replace parameters with markers
    markedContent = markedContent.replace(paramPattern, (match, param) => {
      const marker = `__PARAM_${markers.length}__`;
      markers.push({ marker, original: match, param: param.trim() });
      return marker;
    });

    // Render markdown
    let rendered = this.renderMarkdown(markedContent);

    // Replace markers back with styled parameters
    markers.forEach(({ marker, original, param }) => {
      const paramHtml = `<span class="template-parameter" title="Template parameter: ${param}">${original}</span>`;
      rendered = rendered.replace(marker, paramHtml);
    });

    return rendered;
  }

  /**
   * Get markdown editor value
   */
  getMarkdownEditorValue(editorName) {
    if (this.markdownEditors && this.markdownEditors[editorName]) {
      return this.markdownEditors[editorName].value();
    }
    // Fallback to direct textarea value
    const textarea = editorName === 'main'
      ? document.getElementById('templateContent')
      : document.getElementById('templateFormContent');
    return textarea ? textarea.value : '';
  }

  /**
   * Set markdown editor value
   */
  setMarkdownEditorValue(editorName, value) {
    if (this.markdownEditors && this.markdownEditors[editorName]) {
      this.markdownEditors[editorName].value(value);
    } else {
      // Fallback to direct textarea value
      const textarea = editorName === 'main'
        ? document.getElementById('templateContent')
        : document.getElementById('templateFormContent');
      if (textarea) {
        textarea.value = value;
      }
    }
  }

  /**
   * Display execution result with enhanced formatting and markdown support
   */
  displayExecutionResult(result) {
    const resultContainer = this.querySelector('#executionResult');
    if (!resultContainer) return;

    // Determine success status for styling
    const isSuccess = result.success !== false;
    const statusClass = isSuccess ? 'success' : 'error';
    const statusIcon = isSuccess ? '✅' : '❌';

    // Store the result for later use
    this.lastExecutionResult = result;

    // Render markdown content
    const markdownContent = this.renderMarkdown(result.result || 'No result content');
    const rawContent = this.escapeHtml(result.result || 'No result content');

    const resultHTML = `
      <div class="execution-result ${statusClass}">
        <div class="result-header">
          <div class="result-title">
            <span class="status-icon">${statusIcon}</span>
          <h3>Execution Result</h3>
        </div>
          <div class="result-meta">
            <span class="execution-id" title="Execution ID">${result.executionId}</span>
            <span class="execution-time">${new Date().toLocaleTimeString()}</span>
          </div>
        </div>

        <div class="result-content">
          <div class="content-header">
            <h4>Response</h4>
            <div class="content-actions">
              <button class="btn btn-sm" onclick="promptManager.toggleMarkdownView('${result.executionId}')" title="Toggle Markdown/Raw">📝</button>
              <button class="btn btn-sm" onclick="promptManager.copyResult('${result.executionId}')" title="Copy result">📋</button>
              <button class="btn btn-sm" onclick="promptManager.shareResult('${result.executionId}')" title="Share result">🔗</button>
        </div>
          </div>
          <div class="content-body">
            <div class="markdown-content">${markdownContent}</div>
            <div class="raw-content" style="display: none;">
              <pre class="result-text">${rawContent}</pre>
            </div>
          </div>
        </div>
        
        ${result.performanceMetrics ? `
          <div class="result-metrics">
            <div class="metrics-header">
              <h4>Performance Metrics</h4>
            </div>
            <div class="metrics-grid">
              <div class="metric-item duration">
                <div class="metric-icon">⏱️</div>
                <div class="metric-content">
                  <span class="metric-label">Duration</span>
                  <span class="metric-value">${this.formatDuration(result.performanceMetrics.duration)}</span>
            </div>
              </div>
              <div class="metric-item tokens">
                <div class="metric-icon">🔢</div>
                <div class="metric-content">
                  <span class="metric-label">Tokens</span>
                  <span class="metric-value">${this.formatTokens(result.performanceMetrics.tokenUsage)}</span>
                </div>
              </div>
            </div>
          </div>
        ` : ''}
        
        <div class="result-actions">
          <button class="btn btn-sm btn-outline" onclick="promptManager.rerunExecution('${result.executionId}')">
            🔄 Re-run
          </button>
          <button class="btn btn-sm btn-outline" onclick="promptManager.saveAsTemplate('${result.executionId}')">
            💾 Save as Template
          </button>
          <button class="btn btn-sm btn-outline" onclick="promptManager.analyzeResult('${result.executionId}')">
            📊 Analyze
          </button>
        </div>
      </div>
    `;

    resultContainer.innerHTML = resultHTML;

    // Add fade-in animation
    resultContainer.classList.add('result-updated');
    setTimeout(() => resultContainer.classList.remove('result-updated'), 300);
  }

  /**
   * Copy result to clipboard
   */
  copyResult(executionId) {
    const resultElement = this.querySelector('.result-text');
    if (resultElement) {
      navigator.clipboard.writeText(resultElement.textContent)
          .then(() => this.showNotification('Result copied to clipboard', 'success'))
          .catch(() => this.showNotification('Failed to copy result', 'error'));
    }
  }

  /**
   * Share result (placeholder for future implementation)
   */
  shareResult(executionId) {
    this.showNotification('Share functionality coming soon', 'info');
  }

  /**
   * Re-run execution with same parameters
   */
  rerunExecution(executionId) {
    this.showNotification('Re-running execution...', 'info');
    this.executePrompt();
  }

  /**
   * Save execution as template
   */
  saveAsTemplate(executionId) {
    this.templateLibrary.showNewTemplateForm();
    this.showNotification('Template creation form opened', 'info');
  }

  /**
   * Analyze execution result
   */
  analyzeResult(executionId) {
    this.showNotification('Result analysis coming soon', 'info');
  }

  /**
   * Show detailed cost insights
   */
  showCostInsights(cost, executionId) {
    const costInfo = this.getCostDisplayWithTooltip(cost);
    const numCost = parseFloat(cost) || 0;

    // Calculate various cost perspectives
    const dailyCost = (numCost * 100).toFixed(8); // 100 calls per day
    const monthlyCost = (numCost * 3000).toFixed(6); // 3000 calls per month
    const yearlyCost = (numCost * 36500).toFixed(4); // 36500 calls per year

    const modalHTML = `
      <div class="modal-overlay" id="costInsightsModal" onclick="this.style.display='none'">
        <div class="modal-dialog cost-insights-dialog" onclick="event.stopPropagation()">
          <div class="modal-header">
            <h3>💰 Cost Insights</h3>
            <button class="btn-close" onclick="document.getElementById('costInsightsModal').style.display='none'">×</button>
          </div>
          
          <div class="modal-body">
            <div class="cost-overview">
              <div class="current-cost">
                <span class="cost-amount ${costInfo.cssClass}">${costInfo.display}</span>
                <span class="cost-context">${costInfo.comparison}</span>
              </div>
            </div>
            
            <div class="cost-breakdown">
              <h4>📊 Cost Breakdown</h4>
              <div class="breakdown-grid">
                <div class="breakdown-item">
                  <span class="breakdown-label">Exact Amount</span>
                  <span class="breakdown-value">$${numCost.toFixed(10)}</span>
                </div>
                <div class="breakdown-item">
                  <span class="breakdown-label">Scientific Notation</span>
                  <span class="breakdown-value">${numCost.toExponential(3)}</span>
                </div>
                <div class="breakdown-item">
                  <span class="breakdown-label">Percentage of $1</span>
                  <span class="breakdown-value">${(numCost * 100).toFixed(6)}%</span>
                </div>
              </div>
            </div>
            
            <div class="cost-projections">
              <h4>📈 Usage Projections</h4>
              <div class="projection-grid">
                <div class="projection-item">
                  <span class="projection-period">Daily (100 calls)</span>
                  <span class="projection-cost">$${dailyCost}</span>
                </div>
                <div class="projection-item">
                  <span class="projection-period">Monthly (3K calls)</span>
                  <span class="projection-cost">$${monthlyCost}</span>
                </div>
                <div class="projection-item">
                  <span class="projection-period">Yearly (36.5K calls)</span>
                  <span class="projection-cost">$${yearlyCost}</span>
                </div>
              </div>
            </div>
            
            <div class="cost-tips">
              <h4>💡 Cost Optimization Tips</h4>
              <ul class="tips-list">
                ${this.getCostOptimizationTips(numCost).map(tip => `<li>${tip}</li>`).join('')}
              </ul>
            </div>
          </div>
          
          <div class="modal-actions">
            <button class="btn btn-secondary" onclick="document.getElementById('costInsightsModal').style.display='none'">Close</button>
            <button class="btn btn-primary" onclick="promptManager.saveCostReport('${executionId}')">Save Report</button>
          </div>
        </div>
      </div>
    `;

    // Remove existing modal if present
    const existingModal = document.getElementById('costInsightsModal');
    if (existingModal) existingModal.remove();

    // Add new modal to DOM
    document.body.insertAdjacentHTML('beforeend', modalHTML);

    // Show modal
    document.getElementById('costInsightsModal').style.display = 'block';
  }

  /**
   * Get cost optimization tips based on cost level
   */
  getCostOptimizationTips(cost) {
    const tips = [];

    if (cost >= 0.01) {
      tips.push('Consider using a more efficient model for this task type');
      tips.push('Review prompt length - shorter prompts reduce token usage');
      tips.push('Use batch processing for multiple similar requests');
    } else if (cost >= 0.001) {
      tips.push('This is reasonable cost for the complexity');
      tips.push('Monitor usage patterns for scaling decisions');
      tips.push('Consider caching results for repeated queries');
    } else {
      tips.push('✅ Excellent cost efficiency!');
      tips.push('This model choice is optimal for your use case');
      tips.push('Current usage pattern is very cost-effective');
    }

    tips.push('Track costs over time to identify trends');
    tips.push('Set up alerts for unusual cost spikes');

    return tips;
  }

  /**
   * Save cost report (placeholder)
   */
  saveCostReport(executionId) {
    this.showNotification('Cost report saved to execution history', 'success');
    document.getElementById('costInsightsModal').style.display = 'none';
  }

  /**
   * Escape HTML to prevent XSS
   */
  escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
  }

  /**
   * Show preview result
   */
  showPreviewResult(renderedPrompt) {
    const previewModal = this.querySelector('#previewModal');
    const previewContent = this.querySelector('#previewModalContent');

    if (previewContent) {
      previewContent.textContent = renderedPrompt;
    }

    if (previewModal) {
      previewModal.style.display = 'block';
    }
  }

  /**
   * Display template information
   */
  displayTemplateInfo(template) {
    const infoContainer = this.querySelector('#templateInfo');
    if (!infoContainer) return;

    const infoHTML = `
      <div class="template-info">
        <h4>${template.title || template.name}</h4>
        <p>${template.description || 'No description available'}</p>
        <div class="template-meta">
          <span class="category">${template.category}</span>
          <span class="version">v${template.version || 1}</span>
          <span class="model">${template.defaultModel || 'Auto'}</span>
        </div>
      </div>
    `;

    infoContainer.innerHTML = infoHTML;
  }

  /**
   * Clear template content
   */
  clearTemplateContent() {
    const contentField = this.querySelector('#templateContent');
    if (contentField) {
      contentField.value = '';
    }

    this.parameterManager.clearParameters();
    this.updatePreview();
  }

  /**
   * Clear form
   */
  clearForm() {
    const form = this.querySelector('#promptForm');
    if (form) {
      form.reset();
    }

    this.parameterManager.clearParameters();
    this.fileUploader.clearFiles();
    this.clearTemplateContent();

    this.showNotification('Form cleared', 'info');
  }

  /**
   * Module cleanup
   */
  onDestroy() {
    // Clean up components
    if (this.templateLibrary) this.templateLibrary.destroy();
    if (this.promptExecutor) this.promptExecutor.destroy();
    if (this.fileUploader) this.fileUploader.destroy();
    if (this.modelConfiguration) this.modelConfiguration.destroy();
    if (this.parameterManager) this.parameterManager.destroy();

    console.log('🗑️ PromptManager module cleaned up');
  }

  /**
   * Get module status
   */
  getStatus() {
    return {
      ...super.getInfo(),
      executionHistory: this.executionHistory.length,
      uploadedFiles: this.uploadedFiles.length,
      parameters: this.parameters.length,
      currentTemplate: this.currentTemplate?.name || null,
      components: {
        templateLibrary: !!this.templateLibrary,
        promptExecutor: !!this.promptExecutor,
        fileUploader: !!this.fileUploader,
        modelConfiguration: !!this.modelConfiguration,
        parameterManager: !!this.parameterManager
      }
    };
  }

  /**
   * Show notification with action buttons
   */
  showNotificationWithActions(message, type, actions = [], duration = 5000) {
    if (!actions || actions.length === 0) {
      return this.showNotification(message, type, null, duration);
    }

    const actionButtons = actions.map(action =>
        `<button class="notification-action-btn" onclick="${action.action}">${action.label}</button>`
    ).join('');

    const notificationHTML = `
      <div class="notification-content">
        <div class="notification-message">${message}</div>
        <div class="notification-actions">${actionButtons}</div>
      </div>
    `;

    this.showNotification(notificationHTML, type, null, duration);
  }

  /**
   * Show element with animation
   */
  showElement(element) {
    if (element) {
      element.style.display = 'block';
      element.classList.add('fade-in');
    }
  }

  /**
   * Analyze execution performance
   */
  analyzePerformance(result, session) {
    const performance = result.performanceMetrics || {};

    return {
      duration: performance.duration || (session.totalTime ? Math.round(session.totalTime) : 0),
      tokenUsage: performance.tokenUsage || 0,
      efficiency: this.calculateEfficiency(performance, session),
      comparison: this.compareWithHistory(performance, session.templateName)
    };
  }

  /**
   * Analyze parameters used
   */
  analyzeParameters(session) {
    const params = session.parameters || {};

    return {
      count: Object.keys(params).length,
      types: this.categorizeParameters(params),
      complexity: this.calculateParameterComplexity(params),
      suggestions: this.getParameterSuggestions(params, session.templateName)
    };
  }

  /**
   * Generate execution suggestions
   */
  generateSuggestions(result, session) {
    const suggestions = [];

    // Performance suggestions
    if (session.totalTime > 5000) {
      suggestions.push({
        type: 'performance',
        message: 'Consider simplifying parameters or content for faster execution',
        action: () => this.showPerformanceTips()
      });
    }

    // Parameter suggestions
    const emptyParams = Object.entries(session.parameters)
        .filter(([key, value]) => !value || value.toString().trim() === '')
        .map(([key]) => key);

    if (emptyParams.length > 0) {
      suggestions.push({
        type: 'parameters',
        message: `Consider providing values for: ${emptyParams.join(', ')}`,
        action: () => this.highlightParameters(emptyParams)
      });
    }

    // Template suggestions
    if (result.result && result.result.length < 50) {
      suggestions.push({
        type: 'template',
        message: 'Result seems short. Consider refining your prompt for more detailed output',
        action: () => this.showTemplateImprovementTips()
      });
    }

    return suggestions;
  }

  /**
   * Render execution analysis
   */
  renderExecutionAnalysis(analysis) {
    return `
      <div class="execution-analysis">
        <h4>📊 Execution Analysis</h4>
        
        <div class="analysis-section">
          <h5>Performance</h5>
          <div class="performance-metrics">
            <div class="metric">
              <label>Duration:</label>
              <span>${analysis.performance.duration}ms</span>
            </div>
            <div class="metric">
              <label>Tokens:</label>
              <span>${analysis.performance.tokenUsage}</span>
            </div>
            <div class="metric">
              <label>Efficiency:</label>
              <span class="efficiency-${analysis.performance.efficiency.level}">
                ${analysis.performance.efficiency.score}%
              </span>
            </div>
          </div>
        </div>

        <div class="analysis-section">
          <h5>Parameters</h5>
          <div class="parameter-analysis">
            <p>${analysis.parameters.count} parameters used</p>
            <p>Complexity: ${analysis.parameters.complexity}</p>
          </div>
        </div>

        ${analysis.suggestions.length > 0 ? `
          <div class="analysis-section">
            <h5>Suggestions</h5>
            <ul class="suggestions-list">
              ${analysis.suggestions.map(s => `
                <li class="suggestion-${s.type}">
                  ${s.message}
                  ${s.action ? '<button onclick="' + s.action + '">Apply</button>' : ''}
                </li>
              `).join('')}
            </ul>
          </div>
        ` : ''}
      </div>
    `;
  }

  /**
   * Update execution history UI
   */
  updateExecutionHistoryUI() {
    const historyContainer = this.querySelector('#executionHistory');
    if (!historyContainer) return;

    const history = this.getExecutionHistory();
    const historyHTML = this.renderExecutionHistory(history.slice(0, 10));

    historyContainer.innerHTML = historyHTML;
  }

  /**
   * Render execution history
   */
  renderExecutionHistory(history) {
    if (history.length === 0) {
      return '<p class="no-history">No execution history available</p>';
    }

    return `
      <div class="execution-history">
        <h4>📝 Recent Executions</h4>
        <div class="history-list">
          ${history.map(session => `
            <div class="history-item" data-session-id="${session.id}">
              <div class="history-header">
                <span class="template-name">${session.templateName}</span>
                <span class="execution-time">${new Date(session.startTime).toLocaleTimeString()}</span>
              </div>
              <div class="history-details">
                <span class="param-count">${Object.keys(session.parameters || {}).length} params</span>
                ${session.totalTime ? `<span class="duration">${Math.round(session.totalTime)}ms</span>` : ''}
                <div class="history-actions">
                  <button class="btn-small" onclick="promptManager.replayExecution('${session.id}')">
                    🔄 Replay
                  </button>
                  <button class="btn-small" onclick="promptManager.viewExecutionDetails('${session.id}')">
                    👁️ Details
                  </button>
                </div>
              </div>
            </div>
          `).join('')}
        </div>
      </div>
    `;
  }

  /**
   * Save parameter combination for future use
   */
  saveParameterCombination(session) {
    const templateName = session.templateName;
    const parameters = session.parameters;

    if (!templateName || !parameters || Object.keys(parameters).length === 0) return;

    const savedCombinations = this.getSavedParameterCombinations(templateName);
    const combination = {
      id: 'combo_' + Date.now(),
      parameters,
      createdAt: new Date().toISOString(),
      executionId: session.id
    };

    savedCombinations.unshift(combination);

    // Keep only last 10 combinations per template
    if (savedCombinations.length > 10) {
      savedCombinations.splice(10);
    }

    localStorage.setItem(`paramCombinations_${templateName}`, JSON.stringify(savedCombinations));
  }

  /**
   * Get saved parameter combinations for template
   */
  getSavedParameterCombinations(templateName) {
    try {
      return JSON.parse(localStorage.getItem(`paramCombinations_${templateName}`) || '[]');
    } catch (error) {
      return [];
    }
  }

  /**
   * Categorize error for better handling
   */
  categorizeError(error) {
    const message = error.message.toLowerCase();

    if (message.includes('parameter') || message.includes('validation')) {
      return 'parameter_error';
    }
    if (message.includes('network') || message.includes('connection')) {
      return 'network_error';
    }
    if (message.includes('timeout')) {
      return 'timeout_error';
    }
    if (message.includes('template') || message.includes('not found')) {
      return 'template_error';
    }

    return 'unknown_error';
  }

  /**
   * Get error-specific suggestions
   */
  getErrorSuggestions(errorType, error) {
    const suggestions = [];

    switch (errorType) {
      case 'parameter_error':
        suggestions.push({
          label: '🔧 Check Parameters',
          action: () => this.highlightParameterErrors()
        });
        suggestions.push({
          label: '📋 Load Example',
          action: () => this.loadParameterExample()
        });
        break;

      case 'network_error':
        suggestions.push({
          label: '🔄 Retry',
          action: () => this.executePrompt()
        });
        suggestions.push({
          label: '🌐 Check Connection',
          action: () => this.checkNetworkStatus()
        });
        break;

      case 'template_error':
        suggestions.push({
          label: '📝 Select Template',
          action: () => this.focusTemplateSelector()
        });
        suggestions.push({
          label: '🔍 Browse Templates',
          action: () => this.showTemplateLibrary()
        });
        break;

      default:
        suggestions.push({
          label: '📞 Report Issue',
          action: () => this.reportError(error)
        });
    }

    return suggestions;
  }

  /**
   * Show execution suggestions
   */
  showExecutionSuggestions(result, session) {
    const suggestions = this.generateSuggestions(result, session);

    if (suggestions.length > 0) {
      const suggestionActions = suggestions.map(s => ({
        label: s.message,
        action: s.action
      }));

      this.showNotificationWithActions(
          '💡 Suggestions for improvement:',
          'info',
          suggestionActions.slice(0, 2), // Show max 2 suggestions
          8000
      );
    }
  }

  /**
   * Calculate execution efficiency
   */
  calculateEfficiency(performance, session) {
    // Simple efficiency calculation based on duration and result quality
    const duration = performance.duration || session.totalTime || 1000;
    const baseline = 2000; // 2 seconds baseline

    let score = Math.max(0, Math.min(100, ((baseline - duration) / baseline) * 100 + 50));

    let level = 'good';
    if (score > 80) level = 'excellent';
    else if (score < 40) level = 'poor';

    return {score: Math.round(score), level};
  }

  /**
   * Compare performance with history
   */
  compareWithHistory(performance, templateName) {
    const history = this.getExecutionHistory()
        .filter(session => session.templateName === templateName && session.totalTime)
        .slice(0, 10);

    if (history.length < 2) return null;

    const avgTime = history.reduce((sum, session) => sum + session.totalTime, 0) / history.length;
    const currentTime = performance.duration || 0;

    const improvement = ((avgTime - currentTime) / avgTime) * 100;

    return {
      avgTime: Math.round(avgTime),
      improvement: Math.round(improvement),
      trend: improvement > 5 ? 'improving' : improvement < -5 ? 'degrading' : 'stable'
    };
  }

  /**
   * Calculate parameter complexity
   */
  calculateParameterComplexity(parameters) {
    let complexity = 'Simple';
    const paramCount = Object.keys(parameters).length;
    const avgLength = Object.values(parameters).reduce((sum, val) => {
      return sum + (val ? val.toString().length : 0);
    }, 0) / paramCount;

    if (paramCount > 5 || avgLength > 100) {
      complexity = 'Complex';
    } else if (paramCount > 2 || avgLength > 50) {
      complexity = 'Moderate';
    }

    return complexity;
  }

  /**
   * Replay execution with same parameters
   */
  replayExecution(sessionId) {
    const history = this.getExecutionHistory();
    const session = history.find(s => s.id === sessionId);

    if (!session) {
      this.showNotification('Execution session not found', 'error');
      return;
    }

    // Load template and parameters
    const templateSelect = this.querySelector('#templateName');
    if (templateSelect) {
      templateSelect.value = session.templateName;
      templateSelect.dispatchEvent(new Event('change'));
    }

    // Set parameters
    setTimeout(() => {
      this.parameterManager.setParameters(session.parameters);
      this.showNotification(`🔄 Replaying execution from ${new Date(session.startTime).toLocaleString()}`, 'info');
    }, 500);
  }

  /**
   * View detailed execution information
   */
  viewExecutionDetails(sessionId) {
    const history = this.getExecutionHistory();
    const session = history.find(s => s.id === sessionId);

    if (!session) {
      this.showNotification('Execution session not found', 'error');
      return;
    }

    // Show modal with detailed information
    this.showExecutionDetailModal(session);
  }

  /**
   * Template Comparison and Quick Switch functionality
   */

  /**
   * Initialize template comparison
   */
  initializeTemplateComparison() {
    this.comparisonTemplates = new Map(); // Store templates for comparison
    this.activeComparisonSlots = 3; // Max 3 templates for comparison
    this.comparisonHistory = []; // Track comparison history

    this.bindComparisonEvents();
  }

  /**
   * Add template to comparison
   */
  async addToComparison(templateName) {
    try {
      if (this.comparisonTemplates.size >= this.activeComparisonSlots) {
        this.module.showNotification('Maximum 3 templates can be compared simultaneously', 'warning');
        return;
      }

      const template = await this.getTemplate(templateName);
      this.comparisonTemplates.set(templateName, {
        ...template,
        addedAt: new Date(),
        usageCount: 0
      });

      this.renderComparisonView();
      this.module.showNotification(`📋 Added "${template.title}" to comparison list`, 'success');

      console.log(`📋 Template added to comparison: ${templateName}`);

    } catch (error) {
      console.error('❌ Failed to add template to comparison:', error);
      this.module.showNotification(`❌ Failed to add template: ${error.message}`, 'error');
    }
  }

  /**
   * Remove template from comparison
   */
  removeFromComparison(templateName) {
    if (this.comparisonTemplates.has(templateName)) {
      this.comparisonTemplates.delete(templateName);
      this.renderComparisonView();
      this.module.showNotification(`🗑️ Template removed from comparison list`, 'info');
    }
  }

  /**
   * Quick switch to template (use directly from comparison)
   */
  async quickSwitchToTemplate(templateName) {
    try {
      const comparisonTemplate = this.comparisonTemplates.get(templateName);
      if (!comparisonTemplate) {
        this.module.showNotification('Template not found in comparison list', 'error');
        return;
      }

      // Increment usage count
      comparisonTemplate.usageCount++;

      // Use the template
      await this.useTemplate(templateName);

      // Update comparison view to show usage
      this.renderComparisonView();

      // Add to comparison history
      this.addToComparisonHistory(templateName);

      console.log(`⚡ Quick switched to template: ${templateName}`);

    } catch (error) {
      console.error('❌ Quick switch failed:', error);
      this.module.showNotification(`❌ Quick switch failed: ${error.message}`, 'error');
    }
  }

  /**
   * Render comparison view
   */
  renderComparisonView() {
    const comparisonContainer = this.module.querySelector('#templateComparison');
    if (!comparisonContainer) return;

    if (this.comparisonTemplates.size === 0) {
      comparisonContainer.innerHTML = `
        <div class="comparison-empty">
          <div class="comparison-empty-icon">🔍</div>
          <p>No templates in comparison</p>
          <p class="text-muted">Click the "📋 Compare" button on template cards to add templates</p>
        </div>
      `;
      return;
    }

    const templatesArray = Array.from(this.comparisonTemplates.entries());

    const comparisonHTML = `
      <div class="template-comparison">
        <div class="comparison-header">
          <h4>🔍 Template Comparison (${this.comparisonTemplates.size}/${this.activeComparisonSlots})</h4>
          <div class="comparison-actions">
            <button class="btn btn-secondary btn-small" onclick="promptManager.templateLibrary.clearComparison()">
              🗑️ Clear
            </button>
            <button class="btn btn-primary btn-small" onclick="promptManager.templateLibrary.showDetailedComparison()">
              📊 Detailed Comparison
            </button>
          </div>
        </div>
        
        <div class="comparison-grid">
          ${templatesArray.map(([name, template]) => this.renderComparisonCard(name, template)).join('')}
        </div>
        
        ${this.comparisonHistory.length > 0 ? this.renderComparisonHistory() : ''}
      </div>
    `;

    comparisonContainer.innerHTML = comparisonHTML;
  }

  /**
   * Render individual comparison card
   */
  renderComparisonCard(templateName, template) {
    const timeAgo = this.getTimeAgo(template.addedAt);

    return `
      <div class="comparison-card" data-template="${templateName}">
        <div class="comparison-card-header">
          <h5 class="template-title">${template.title}</h5>
          <button class="btn-close" onclick="promptManager.templateLibrary.removeFromComparison('${templateName}')">&times;</button>
        </div>
        
        <div class="comparison-card-content">
          <div class="template-meta">
            <span class="category">${template.category}</span>
            <span class="version">v${template.version}</span>
            <span class="model">${template.defaultModel || 'Auto'}</span>
          </div>
          
          <div class="template-description">
            ${template.description ? template.description.substring(0, 100) + '...' : 'No description'}
          </div>
          
          <div class="template-stats">
            <div class="stat">
              <span class="stat-label">Params:</span>
              <span class="stat-value">${this.getTemplateParameterCount(template)}</span>
            </div>
            <div class="stat">
              <span class="stat-label">Usage:</span>
              <span class="stat-value">${template.usageCount} times</span>
            </div>
            <div class="stat">
              <span class="stat-label">Added:</span>
              <span class="stat-value">${timeAgo}</span>
            </div>
          </div>
        </div>
        
        <div class="comparison-card-actions">
          <button class="btn btn-primary btn-block" onclick="promptManager.templateLibrary.quickSwitchToTemplate('${templateName}')">
            ⚡ Quick Use
          </button>
          <div class="quick-actions">
            <button class="btn btn-small" onclick="promptManager.templateLibrary.previewTemplateInComparison('${templateName}')" title="Preview">
              🔍
            </button>
            <button class="btn btn-small" onclick="promptManager.templateLibrary.duplicateTemplate('${templateName}')" title="Duplicate">
              📋
            </button>
            <button class="btn btn-small" onclick="promptManager.templateLibrary.showTemplateInfo('${templateName}')" title="Details">
              ℹ️
            </button>
          </div>
        </div>
      </div>
    `;
  }

  /**
   * Render comparison history
   */
  renderComparisonHistory() {
    if (this.comparisonHistory.length === 0) return '';

    const recentHistory = this.comparisonHistory.slice(0, 5);

    return `
      <div class="comparison-history">
        <h5>📝 Recent Usage</h5>
        <div class="history-timeline">
          ${recentHistory.map(entry => `
            <div class="history-entry" onclick="promptManager.templateLibrary.quickSwitchToTemplate('${entry.templateName}')">
              <div class="history-time">${this.getTimeAgo(entry.usedAt)}</div>
              <div class="history-template">${entry.templateTitle}</div>
              <div class="history-action">⚡</div>
            </div>
          `).join('')}
        </div>
      </div>
    `;
  }

  /**
   * Clear all comparison templates
   */
  clearComparison() {
    if (this.comparisonTemplates.size === 0) {
      this.module.showNotification('Comparison list is already empty', 'info');
      return;
    }

    this.comparisonTemplates.clear();
    this.renderComparisonView();
    this.module.showNotification('🗑️ Comparison list cleared', 'info');
  }

  /**
   * Show detailed comparison modal
   */
  showDetailedComparison() {
    if (this.comparisonTemplates.size < 2) {
      this.module.showNotification('At least 2 templates are required for detailed comparison', 'warning');
      return;
    }

    const templates = Array.from(this.comparisonTemplates.values());
    const comparisonData = this.analyzeTemplatesForComparison(templates);

    this.showComparisonModal(comparisonData);
  }

  /**
   * Analyze templates for detailed comparison
   */
  analyzeTemplatesForComparison(templates) {
    return {
      templates: templates.map(template => ({
        name: template.name,
        title: template.title,
        category: template.category,
        model: template.defaultModel,
        parameterCount: this.getTemplateParameterCount(template),
        contentLength: template.content ? template.content.length : 0,
        complexity: this.calculateTemplateComplexity(template),
        tags: template.tags || [],
        usageCount: template.usageCount
      })),
      comparison: {
        categories: this.compareCategories(templates),
        models: this.compareModels(templates),
        complexity: this.compareComplexity(templates),
        parameters: this.compareParameters(templates)
      }
    };
  }

  /**
   * Add to comparison history
   */
  addToComparisonHistory(templateName) {
    const template = this.comparisonTemplates.get(templateName);
    if (!template) return;

    const historyEntry = {
      templateName,
      templateTitle: template.title,
      usedAt: new Date(),
      sessionId: this.module.currentExecutionSession?.id
    };

    this.comparisonHistory.unshift(historyEntry);

    // Keep only last 20 entries
    if (this.comparisonHistory.length > 20) {
      this.comparisonHistory.splice(20);
    }

    // Save to localStorage
    localStorage.setItem('templateComparisonHistory', JSON.stringify(this.comparisonHistory));
  }

  /**
   * Load comparison history from localStorage
   */
  loadComparisonHistory() {
    try {
      const saved = localStorage.getItem('templateComparisonHistory');
      if (saved) {
        this.comparisonHistory = JSON.parse(saved);
      }
    } catch (error) {
      console.warn('Failed to load comparison history:', error);
      this.comparisonHistory = [];
    }
  }

  /**
   * Get template parameter count
   */
  getTemplateParameterCount(template) {
    if (!template.content) return 0;

    const matches = template.content.match(/\{\{[^}]+\}\}/g);
    return matches ? new Set(matches).size : 0;
  }

  /**
   * Calculate template complexity score
   */
  calculateTemplateComplexity(template) {
    let score = 0;

    // Content length factor
    const contentLength = template.content ? template.content.length : 0;
    score += Math.min(contentLength / 100, 10);

    // Parameter count factor
    const paramCount = this.getTemplateParameterCount(template);
    score += paramCount * 2;

    // Model complexity factor
    const modelComplexity = {
      'OPENAI_GPT4': 10,
      'OPENAI_GPT35': 7,
      'GEMINI_PRO': 8,
      'CLAUDE_3': 9
    };
    score += modelComplexity[template.defaultModel] || 5;

    return Math.round(score);
  }

  /**
   * Compare template categories
   */
  compareCategories(templates) {
    const categories = templates.map(t => t.category);
    const unique = [...new Set(categories)];

    return {
      total: categories.length,
      unique: unique.length,
      distribution: unique.map(cat => ({
        category: cat,
        count: categories.filter(c => c === cat).length
      }))
    };
  }

  /**
   * Compare template models
   */
  compareModels(templates) {
    const models = templates.map(t => t.defaultModel);
    const unique = [...new Set(models)];

    return {
      total: models.length,
      unique: unique.length,
      distribution: unique.map(model => ({
        model: model,
        count: models.filter(m => m === model).length
      }))
    };
  }

  /**
   * Get time ago string
   */
  getTimeAgo(date) {
    const now = new Date();
    const diffMs = now - new Date(date);
    const diffMins = Math.floor(diffMs / 60000);
    const diffHours = Math.floor(diffMs / 3600000);
    const diffDays = Math.floor(diffMs / 86400000);

    if (diffMins < 1) return 'just now';
    if (diffMins < 60) return `${diffMins} minutes ago`;
    if (diffHours < 24) return `${diffHours} hours ago`;
    if (diffDays < 7) return `${diffDays} days ago`;

    return new Date(date).toLocaleDateString();
  }

  /**
   * Bind comparison events
   */
  bindComparisonEvents() {
    // Initialize on module load
    this.loadComparisonHistory();
    this.initializeComparisonUI();
  }

  /**
   * Initialize comparison UI
   */
  initializeComparisonUI() {
    // Add comparison buttons to template cards
    const templateCards = this.module.querySelectorAll('.template-card');
    templateCards.forEach(card => {
      this.addComparisonButtonToCard(card);
    });
  }

  /**
   * Add comparison button to template card
   */
  addComparisonButtonToCard(card) {
    const templateId = card.dataset.templateId;
    const templateName = card.querySelector('.template-title')?.textContent;

    if (!templateName) return;

    const actionsContainer = card.querySelector('.template-actions-bottom');
    if (actionsContainer && !actionsContainer.querySelector('.btn-comparison')) {
      const comparisonBtn = document.createElement('button');
      comparisonBtn.className = 'btn btn-secondary btn-comparison';
      comparisonBtn.innerHTML = '📋 Compare';
      comparisonBtn.onclick = () => this.addToComparison(templateName);

      actionsContainer.appendChild(comparisonBtn);
    }
  }
}

class TemplateLibrary {
  constructor(module) {
    this.module = module;

    // State management
    this.templates = [];
    this.currentPage = 0;
    this.pageSize = 12;
    this.totalPages = 0;
    this.currentFilters = {
      keyword: '',
      category: '',
      status: ''
    };
    this.editingTemplate = null;

    // UI elements cache
    this.elements = {};

    // Mock templates for demo purposes
    this.mockTemplates = [
      {
        id: 'tpl_001',
        name: 'Passport OCR Processing',
        title: 'Passport OCR Processing',
        description: 'Extract data from passport images using AI vision capabilities',
        category: 'OCR_PROCESSING',
        status: 'ACTIVE',
        version: 1,
        defaultModel: 'GEMINI_PRO',
        content: 'Extract the following information from this passport image: {{image_url}}\n\nPlease provide:\n- Full name\n- Passport number\n- Date of birth\n- Expiry date\n- Country of issue',
        tags: ['ocr', 'passport', 'document'],
        active: true,
        createdAt: '2024-01-15T10:30:00Z',
        updatedAt: '2024-01-15T10:30:00Z'
      },
      {
        id: 'tpl_002',
        name: 'Visa Data Cleaning',
        title: 'Visa Data Cleaning',
        description: 'Clean and standardize visa application data',
        category: 'DATA_CLEANING',
        status: 'ACTIVE',
        version: 2,
        defaultModel: 'OPENAI_GPT4O_MINI',
        content: 'Clean and standardize the following visa application data: {{raw_data}}\n\nEnsure:\n- Consistent date formats\n- Proper name capitalization\n- Valid country codes\n- Clean address formats',
        tags: ['cleaning', 'visa', 'data'],
        active: true,
        createdAt: '2024-01-10T14:20:00Z',
        updatedAt: '2024-01-20T09:15:00Z'
      },
      {
        id: 'tpl_003',
        name: 'Quality Assessment',
        title: 'Quality Assessment',
        description: 'Assess the quality and confidence of extracted data',
        category: 'QUALITY_ASSESSMENT',
        status: 'TESTING',
        version: 1,
        defaultModel: 'AUTO_SELECT',
        content: 'Assess the quality of this extracted data: {{extracted_data}}\n\nProvide:\n- Confidence score (0-100)\n- Quality issues found\n- Recommendations for improvement',
        tags: ['quality', 'assessment', 'validation'],
        active: true,
        createdAt: '2024-01-25T16:45:00Z',
        updatedAt: '2024-01-25T16:45:00Z'
      },
      {
        id: 'tpl_004',
        name: 'Document Classification',
        title: 'Document Classification',
        description: 'Classify documents by type and purpose',
        category: 'CLASSIFICATION',
        status: 'ACTIVE',
        version: 1,
        defaultModel: 'OPENAI_GPT4O_MINI',
        content: 'Classify the following document: {{document_content}}\n\nDetermine:\n- Document type\n- Purpose\n- Confidence level\n- Key features',
        tags: ['classification', 'document', 'analysis'],
        active: true,
        createdAt: '2024-01-20T12:00:00Z',
        updatedAt: '2024-01-20T12:00:00Z'
      },
      {
        id: 'tpl_005',
        name: 'Text Summarization',
        title: 'Text Summarization',
        description: 'Generate concise summaries of text content',
        category: 'SUMMARIZATION',
        status: 'ACTIVE',
        version: 1,
        defaultModel: 'GEMINI_PRO',
        content: 'Summarize the following text: {{text_content}}\n\nProvide:\n- Main points\n- Key insights\n- Conclusion\n- Word count: {{target_length}} words',
        tags: ['summarization', 'text', 'analysis'],
        active: true,
        createdAt: '2024-01-22T15:30:00Z',
        updatedAt: '2024-01-22T15:30:00Z'
      }
    ];

    this.initializeElements();
    this.bindEvents();
  }

  /**
   * Initialize UI elements cache
   */
  initializeElements() {
    this.elements = {
      templateSelect: () => this.module.querySelector('#templateName'),
      templatesGrid: () => this.module.querySelector('#templatesGrid'),
      templateSearch: () => this.module.querySelector('#templateSearch'),
      categoryFilter: () => this.module.querySelector('#categoryFilter'),
      statusFilter: () => this.module.querySelector('#statusFilter'),
      pagination: () => this.module.querySelector('#templatePagination'),
      templateForm: () => this.module.querySelector('#templateForm'),
      templateCreationPanel: () => this.module.querySelector('#templateCreationPanel')
    };
  }

  /**
   * Bind template-related events
   */
  bindEvents() {
    // Search functionality
    this.module.bindEvent('#templateSearch', 'input',
        DOMUtils.debounce(() => this.searchTemplates(), 300));

    // Filter changes
    this.module.bindEvent('#categoryFilter', 'change', () => this.filterTemplates());
    this.module.bindEvent('#statusFilter', 'change', () => this.filterTemplates());

    // Template management actions
    this.module.bindEvent('#createTemplate', 'click', () => this.showNewTemplateForm());
    this.module.bindEvent('#refreshTemplates', 'click', () => this.refreshTemplateList());

    // Template form submission
    this.module.bindEvent('#templateForm', 'submit', (e) => {
      e.preventDefault();
      this.handleTemplateFormSubmit();
    });
  }

  /**
   * Load templates with pagination and filters
   */
  async loadTemplates() {
    try {
      console.log('📚 Loading templates...');

      const queryParams = new URLSearchParams({
        page: this.currentPage,
        size: this.pageSize
      });

      // Add filters
      if (this.currentFilters.keyword) {
        queryParams.append('keyword', this.currentFilters.keyword);
      }
      if (this.currentFilters.category) {
        queryParams.append('category', this.currentFilters.category);
      }
      if (this.currentFilters.status) {
        queryParams.append('status', this.currentFilters.status);
      }

      // Convert URLSearchParams to plain object for ApiService
      const params = Object.fromEntries(queryParams.entries());

      let response;
      try {
        response = await this.module.apiService.getTemplates(params);
      } catch (error) {
        console.warn('API request failed, using mock data:', error);
        response = this.getMockTemplateResponse();
      }

      this.templates = response.content || [];
      this.totalPages = response.totalPages || 0;

      this.renderTemplatesGrid();
      this.updatePagination();
      this.loadTemplateOptions();

      console.log('✅ Templates loaded successfully:', this.templates.length);

    } catch (error) {
      console.error('❌ Failed to load templates:', error);
      this.renderEmptyState('Failed to load templates');
    }
  }

  /**
   * Get mock template response for demo purposes
   */
  getMockTemplateResponse() {
    let filteredTemplates = [...this.mockTemplates];

    // Apply keyword filter
    if (this.currentFilters.keyword) {
      const keyword = this.currentFilters.keyword.toLowerCase();
      filteredTemplates = filteredTemplates.filter(t =>
          t.name.toLowerCase().includes(keyword) ||
          t.title.toLowerCase().includes(keyword) ||
          t.description.toLowerCase().includes(keyword) ||
          (t.tags && t.tags.some(tag => tag.toLowerCase().includes(keyword)))
      );
    }

    // Apply category filter
    if (this.currentFilters.category) {
      filteredTemplates = filteredTemplates.filter(t => t.category === this.currentFilters.category);
    }

    // Apply status filter
    if (this.currentFilters.status) {
      filteredTemplates = filteredTemplates.filter(t => t.status === this.currentFilters.status);
    }

    // Apply pagination
    const start = this.currentPage * this.pageSize;
    const end = start + this.pageSize;
    const pageTemplates = filteredTemplates.slice(start, end);

    return {
      content: pageTemplates,
      totalPages: Math.ceil(filteredTemplates.length / this.pageSize),
      totalElements: filteredTemplates.length,
      size: this.pageSize,
      number: this.currentPage
    };
  }

  /**
   * Get template by name
   */
  async getTemplate(name) {
    try {
      const response = await this.module.apiService.get(`/prompts/templates/by-name/${encodeURIComponent(name)}`);
      return response;
    } catch (error) {
      // Fallback to mock data
      const template = this.mockTemplates.find(t => t.name === name || t.title === name);
      if (template) {
        return template;
      }
      throw new Error(`Template "${name}" not found`);
    }
  }

  /**
   * Render templates grid
   */
  renderTemplatesGrid() {
    const grid = this.elements.templatesGrid();
    if (!grid) return;

    if (this.templates.length === 0) {
      this.renderEmptyState();
      return;
    }

    grid.innerHTML = this.templates.map(template => this.renderTemplateCard(template)).join('');

    // Bind card events
    this.bindTemplateCardEvents();
  }

  /**
   * Render individual template card
   */
  renderTemplateCard(template) {
    const tagsHtml = template.tags && template.tags.length > 0 ?
        template.tags.slice(0, 4).map(tag =>
            `<span class="template-tag">${this.escapeHtml(tag)}</span>`
        ).join('') : '';

    const moreTagsCount = template.tags && template.tags.length > 4 ?
        `<span class="template-tag">+${template.tags.length - 4}</span>` : '';

    // Check if template is featured (e.g., frequently used or recommended)
    const isFeatured = template.featured || template.category === 'OCR_PROCESSING';
    const featuredAttr = isFeatured ? 'data-featured="true"' : '';

    // Format creation/update date
    const updatedDate = template.updatedAt ?
        new Date(template.updatedAt).toLocaleDateString('en-US', {
          month: 'short',
          day: 'numeric',
          year: 'numeric'
        }) : '';

    return `
      <div class="template-card" data-template-id="${template.id}" ${featuredAttr}>
        <div class="template-header">
          <h4 class="template-title">${this.escapeHtml(template.title)}</h4>
          <span class="template-category">${this.formatCategory(template.category)}</span>
        </div>
        
        <div class="template-description">
          ${this.escapeHtml(template.description || 'No description available')}
        </div>
        
        <div class="template-meta">
          <div class="template-status-group">
            <span class="template-status ${template.status.toLowerCase()}">
              ${template.status}
            </span>
            <span class="template-version">v${template.version || 1}</span>
          </div>
          ${updatedDate ? `<span class="template-date">${updatedDate}</span>` : ''}
        </div>
        
        <div class="template-tags">
          ${tagsHtml}
          ${moreTagsCount}
        </div>
        
        <div class="template-actions-bottom">
          <button class="btn btn-primary" data-action="use" data-template-name="${template.name}" title="Use this template">
            🚀 Use
          </button>
          <button class="btn btn-secondary" data-action="edit" data-template-id="${template.id}" title="Edit template">
            ✏️ Edit
          </button>
          <button class="btn btn-secondary" data-action="clone" data-template-id="${template.id}" title="Clone template">
            📋 Clone
          </button>
          <button class="btn btn-danger" data-action="delete" data-template-id="${template.id}" title="Delete template">
            🗑️ Delete
          </button>
        </div>
      </div>
    `;
  }

  /**
   * Bind template card events
   */
  bindTemplateCardEvents() {
    const grid = this.elements.templatesGrid();
    if (!grid) return;

    grid.addEventListener('click', (e) => {
      const action = e.target.dataset.action;
      const templateId = e.target.dataset.templateId;
      const templateName = e.target.dataset.templateName;

      switch (action) {
        case 'use':
          this.useTemplate(templateName);
          break;
        case 'edit':
          this.editTemplate(templateId);
          break;
        case 'clone':
          this.cloneTemplate(templateId);
          break;
        case 'delete':
          this.deleteTemplate(templateId);
          break;
      }
    });
  }

  /**
   * Search templates
   */
  searchTemplates() {
    const searchInput = this.elements.templateSearch();
    if (!searchInput) return;

    const keyword = searchInput.value.trim();
    this.currentFilters.keyword = keyword;
    this.currentPage = 0;
    this.loadTemplates();
  }

  /**
   * Filter templates
   */
  filterTemplates() {
    const categoryFilter = this.elements.categoryFilter();
    const statusFilter = this.elements.statusFilter();

    this.currentFilters.category = categoryFilter?.value || '';
    this.currentFilters.status = statusFilter?.value || '';
    this.currentPage = 0;
    this.loadTemplates();
  }

  /**
   * Clear all filters
   */
  clearFilters() {
    const searchInput = this.elements.templateSearch();
    const categoryFilter = this.elements.categoryFilter();
    const statusFilter = this.elements.statusFilter();

    if (searchInput) searchInput.value = '';
    if (categoryFilter) categoryFilter.value = '';
    if (statusFilter) statusFilter.value = '';

    this.currentFilters = {
      keyword: '',
      category: '',
      status: ''
    };
    this.currentPage = 0;
    this.loadTemplates();

    this.module.showNotification('🔄 Filters cleared', 'info');
  }

  /**
   * Enhanced Use Template - Complete template loading for execution
   */
  async useTemplate(templateName) {
    try {
      console.log(`🚀 Loading template for execution: ${templateName}`);
      const template = await this.getTemplate(templateName);

      // Create loading state
      this.setTemplateLoadingState(templateName, true);

      // 1. Update main form controls
      this.loadTemplateToExecutionForm(template);

      // 2. Extract and setup parameters
      await this.setupTemplateParameters(template);

      // 3. Load model configuration
      this.loadTemplateModelConfig(template);

      // 4. Update execution context
      this.updateExecutionContext(template);

      // 5. Show enhanced success notification with quick actions
      this.showTemplateLoadedNotification(template);

      // 6. Smooth scroll to execution area with focus
      this.focusExecutionArea();

      console.log(`✅ Template "${template.title}" successfully loaded for execution`);

    } catch (error) {
      console.error('❌ Failed to use template:', error);
      this.module.showNotification(`❌ Failed to load template: ${error.message}`, 'error');
    } finally {
      this.setTemplateLoadingState(templateName, false);
    }
  }

  /**
   * Load template into execution form
   */
  loadTemplateToExecutionForm(template) {
    const templateSelect = this.elements.templateSelect();
    const templateContent = this.module.querySelector('#templateContent');

    if (templateSelect) {
      templateSelect.value = template.name;
      // Trigger change event to update dependent UI
      templateSelect.dispatchEvent(new Event('change'));
    }

    if (templateContent) {
      // Use markdown editor API if available
      this.setMarkdownEditorValue('main', template.content || '');
      // Auto-resize textarea if needed
      this.autoResizeTextarea(templateContent);
    }
  }

  /**
   * Setup template parameters for execution
   */
  async setupTemplateParameters(template) {
    // Clear existing parameters
    this.module.parameterManager.clearParameters();

    // Extract parameters from content
    this.module.parameterManager.extractParameters(template.content);

    // Load parameter definitions if available
    if (template.parameterDefinitions && Object.keys(template.parameterDefinitions).length > 0) {
      this.loadParameterDefinitions(template.parameterDefinitions);
    }

    // Load parameter presets/history for this template
    await this.loadParameterHistory(template.name);
  }

  /**
   * Load template model configuration
   */
  loadTemplateModelConfig(template) {
    const modelSelect = this.module.querySelector('#overrideModel');
    if (modelSelect && template.defaultModel) {
      modelSelect.value = template.defaultModel;
    }

    // Load model configuration if available
    if (template.modelConfig && this.module.modelConfiguration) {
      this.module.modelConfiguration.setConfig('template', template.modelConfig);
    }
  }

  /**
   * Update execution context with template info
   */
  updateExecutionContext(template) {
    // Update preview
    this.module.updatePreview();

    // Display detailed template information
    this.module.displayTemplateInfo(template);

    // Update execution statistics for this template
    this.updateTemplateExecutionStats(template.name);

    // Set execution title
    this.setExecutionTitle(template);
  }

  /**
   * Show enhanced notification with quick actions
   */
  showTemplateLoadedNotification(template) {
    const quickActions = [
      {
        label: '🔍 Preview',
        action: () => this.module.previewPrompt()
      },
      {
        label: '⚡ Quick Execute',
        action: () => this.module.executePrompt()
      },
      {
        label: '📊 View Stats',
        action: () => this.showTemplateStats(template.name)
      }
    ];

    this.module.showNotificationWithActions(
        `✅ Template "${template.title}" loaded and ready for execution`,
        'success',
        quickActions,
        5000 // 5 seconds
    );
  }

  /**
   * Focus execution area with smooth scroll
   */
  focusExecutionArea() {
    const promptForm = this.module.querySelector('#promptForm');
    if (promptForm) {
      promptForm.scrollIntoView({
        behavior: 'smooth',
        block: 'start'
      });

      // Focus on first parameter input if available
      setTimeout(() => {
        const firstParamInput = promptForm.querySelector('input[type="text"], textarea');
        if (firstParamInput) {
          firstParamInput.focus();
        }
      }, 500);
    }
  }

  /**
   * Set template loading state
   */
  setTemplateLoadingState(templateName, loading) {
    const useButtons = this.module.querySelectorAll(`[onclick*="useTemplate('${templateName}')"]`);
    useButtons.forEach(button => {
      if (loading) {
        button.disabled = true;
        button.innerHTML = '⏳ Loading...';
      } else {
        button.disabled = false;
        button.innerHTML = '🚀 Use';
      }
    });
  }

  /**
   * Auto-resize textarea
   */
  autoResizeTextarea(textarea) {
    textarea.style.height = 'auto';
    textarea.style.height = Math.max(textarea.scrollHeight, 100) + 'px';
  }

  /**
   * Load parameter definitions into parameter manager
   */
  loadParameterDefinitions(parameterDefinitions) {
    Object.entries(parameterDefinitions).forEach(([name, definition]) => {
      this.module.parameterManager.addParameter({
        name: definition.name,
        displayName: definition.displayName,
        description: definition.description,
        type: definition.type.toLowerCase(),
        required: definition.required,
        defaultValue: definition.defaultValue
      });
    });
  }

  /**
   * Load parameter history for template
   */
  async loadParameterHistory(templateName) {
    try {
      // This would load recent parameter combinations used with this template
      const response = await this.module.apiService.get(`/prompts/executions?templateName=${encodeURIComponent(templateName)}&limit=5`);
      if (response && response.length > 0) {
        this.displayParameterSuggestions(response);
      }
    } catch (error) {
      console.warn('Could not load parameter history:', error);
    }
  }

  /**
   * Display parameter suggestions from history
   */
  displayParameterSuggestions(executions) {
    const suggestionsContainer = this.module.querySelector('#parameterSuggestions');
    if (!suggestionsContainer) return;

    const suggestions = executions
        .filter(exec => exec.inputParameters && Object.keys(exec.inputParameters).length > 0)
        .slice(0, 3)
        .map(exec => ({
          id: exec.id,
          parameters: exec.inputParameters,
          createdAt: exec.createdAt
        }));

    if (suggestions.length > 0) {
      this.renderParameterSuggestions(suggestions);
    }
  }

  /**
   * Update template execution statistics
   */
  async updateTemplateExecutionStats(templateName) {
    try {
      const stats = await this.module.apiService.get(`/prompts/templates/${encodeURIComponent(templateName)}/statistics`);
      this.displayExecutionStats(stats);
    } catch (error) {
      console.warn('Could not load template statistics:', error);
    }
  }

  /**
   * Set execution title
   */
  setExecutionTitle(template) {
    const titleElement = this.module.querySelector('#executionTitle');
    if (titleElement) {
      titleElement.textContent = `Execute: ${template.title}`;
    }
  }

  /**
   * Edit template
   */
  async editTemplate(templateId) {
    try {
      const template = await this.getTemplateById(templateId);
      this.editingTemplate = template;

      // Populate form
      const form = this.elements.templateForm();
      if (!form) return;

      this.populateTemplateForm(template);
      this.showTemplateCreationForm();

      this.module.showNotification(`✏️ Editing template "${template.title}"`, 'info');

    } catch (error) {
      console.error('❌ Failed to load template for editing:', error);
      this.module.showNotification(`❌ Failed to load template: ${error.message}`, 'error');
    }
  }

  /**
   * Clone template
   */
  async cloneTemplate(templateId) {
    try {
      const originalTemplate = this.templates.find(t => t.id === templateId);
      if (!originalTemplate) return;

      const newName = prompt(`Enter name for cloned template:`, `${originalTemplate.name} - Copy`);
      if (!newName || newName.trim() === '') return;

      const clonedTemplate = {
        ...originalTemplate,
        id: 'tpl_' + Date.now(),
        name: newName.trim(),
        title: `${originalTemplate.title} - Copy`,
        status: 'DRAFT',
        version: 1,
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString()
      };

      try {
        await this.module.apiService.post(`/prompts/templates/${templateId}/clone`, {newName: newName.trim()});
      } catch (error) {
        // Fallback to mock operation
        this.mockTemplates.push(clonedTemplate);
      }

      this.module.showNotification('✅ Template cloned successfully', 'success');
      this.loadTemplates();

    } catch (error) {
      console.error('❌ Failed to clone template:', error);
      this.module.showNotification(`❌ Failed to clone template: ${error.message}`, 'error');
    }
  }

  /**
   * Delete template
   */
  async deleteTemplate(templateId) {
    const template = this.templates.find(t => t.id === templateId);
    if (!template) return;

    if (!confirm(`Are you sure you want to delete "${template.title}"? This action cannot be undone.`)) {
      return;
    }

    try {
      try {
        await this.module.apiService.deleteTemplate(templateId);
      } catch (error) {
        // Fallback to mock operation
        const index = this.mockTemplates.findIndex(t => t.id === templateId);
        if (index > -1) {
          this.mockTemplates.splice(index, 1);
        }
      }

      this.module.showNotification('✅ Template deleted successfully', 'success');
      this.loadTemplates();

    } catch (error) {
      console.error('❌ Failed to delete template:', error);
      this.module.showNotification(`❌ Failed to delete template: ${error.message}`, 'error');
    }
  }

  /**
   * Show new template form
   */
  showNewTemplateForm() {
    this.editingTemplate = null;
    this.clearTemplateForm();
    this.showTemplateCreationForm();
  }

  /**
   * Show template creation form
   */
  showTemplateCreationForm() {
    const panel = this.elements.templateCreationPanel();
    if (panel) {
      panel.style.display = 'block';
      panel.classList.add('show');
      panel.scrollIntoView({behavior: 'smooth'});
    }
  }

  /**
   * Hide template creation form
   */
  hideTemplateCreationForm() {
    const panel = this.elements.templateCreationPanel();
    if (panel) {
      panel.style.display = 'none';
      panel.classList.remove('show');
    }
  }

  /**
   * Handle template form submission
   */
  async handleTemplateFormSubmit() {
    try {
      const templateData = this.collectTemplateFormData();
      if (!templateData) return;

      if (this.editingTemplate) {
        // Update existing template - only send editable fields
        const updateData = this.prepareUpdateData(templateData);

        try {
          await this.module.apiService.updateTemplate(this.editingTemplate.id, updateData);
        } catch (error) {
          // Fallback to mock operation
          const index = this.mockTemplates.findIndex(t => t.id === this.editingTemplate.id);
          if (index > -1) {
            this.mockTemplates[index] = {...this.editingTemplate, ...updateData};
          }
        }

        this.module.showNotification('✅ Template updated successfully', 'success');
      } else {
        // Create new template - exclude system-managed fields for create too
        const createData = this.prepareCreateData(templateData);

        try {
          await this.module.apiService.createTemplate(createData);
        } catch (error) {
          // Fallback to mock operation
          createData.id = 'tpl_' + Date.now();
          createData.version = 1;
          createData.createdAt = new Date().toISOString();
          createData.updatedAt = new Date().toISOString();
          this.mockTemplates.push(createData);
        }

        this.module.showNotification('✅ Template created successfully', 'success');
      }

      this.hideTemplateCreationForm();
      this.loadTemplates();

    } catch (error) {
      console.error('❌ Failed to save template:', error);
      this.module.showNotification(`❌ Failed to save template: ${error.message}`, 'error');
    }
  }

  /**
   * Prepare data for template update (exclude system-managed fields)
   */
  prepareUpdateData(templateData) {
    // Only include fields that should be updated by user
    const updateData = {
      name: templateData.name,
      title: templateData.title,
      description: templateData.description,
      content: templateData.content,
      category: templateData.category,
      defaultModel: templateData.defaultModel,
      tags: templateData.tags,
      status: templateData.status,
      active: templateData.active,
      parameterDefinitions: templateData.parameterDefinitions,
      metadata: templateData.metadata || {}
    };

    // Include model configuration if editing template had it
    if (this.editingTemplate && this.editingTemplate.modelConfig) {
      updateData.modelConfig = this.editingTemplate.modelConfig;
    }

    return updateData;
  }

  /**
   * Prepare data for template creation (exclude system-managed fields)
   */
  prepareCreateData(templateData) {
    // For creation, exclude system-managed fields that backend sets
    const createData = {
      name: templateData.name,
      title: templateData.title,
      description: templateData.description,
      content: templateData.content,
      category: templateData.category,
      defaultModel: templateData.defaultModel,
      tags: templateData.tags,
      status: templateData.status,
      active: templateData.active,
      parameterDefinitions: templateData.parameterDefinitions,
      metadata: templateData.metadata || {}
    };

    return createData;
  }

  /**
   * Collect template form data
   */
  collectTemplateFormData() {
    const name = this.module.querySelector('#templateFormName')?.value?.trim();
    const title = this.module.querySelector('#templateFormTitle')?.value?.trim();
    const description = this.module.querySelector('#templateFormDescription')?.value?.trim();
    const category = this.module.querySelector('#templateFormCategory')?.value;
    const defaultModel = this.module.querySelector('#templateFormModel')?.value;
    const content = this.module.getMarkdownEditorValue('form')?.trim();
    const tagsInput = this.module.querySelector('#templateFormTags')?.value?.trim();

    // Validation
    if (!name || !title || !category || !content) {
      this.module.showNotification('❌ Please fill in all required fields', 'error');
      return null;
    }

    // Parse tags
    const tags = tagsInput ? tagsInput.split(',').map(tag => tag.trim()).filter(tag => tag) : [];

    return {
      name,
      title,
      description,
      category,
      defaultModel: defaultModel || 'AUTO_SELECT',
      content,
      tags: tags,
      status: 'DRAFT',
      active: true,
      parameterDefinitions: this.extractParametersFromContent(content),
      metadata: {}
    };
  }

  /**
   * Populate template form with data
   */
  populateTemplateForm(template) {
    const form = this.elements.templateForm();
    if (!form) return;

    const fields = {
      '#templateFormName': template.name,
      '#templateFormTitle': template.title,
      '#templateFormDescription': template.description,
      '#templateFormCategory': template.category,
      '#templateFormModel': template.defaultModel,
      '#templateFormContent': template.content,
      '#templateFormTags': template.tags ? (Array.isArray(template.tags) ? template.tags.join(', ') : Array.from(template.tags).join(', ')) : ''
    };

    Object.entries(fields).forEach(([selector, value]) => {
      const element = this.module.querySelector(selector);
      if (element && value !== undefined && value !== null) {
        // Special handling for markdown editor
        if (selector === '#templateFormContent') {
          this.module.setMarkdownEditorValue('form', value);
        } else {
          element.value = value;
        }
      }
    });
  }

  /**
   * Clear template form
   */
  clearTemplateForm() {
    const form = this.elements.templateForm();
    if (form) {
      form.reset();
    }
  }

  /**
   * Load template options for dropdown
   */
  async loadTemplateOptions() {
    try {
      const select = this.elements.templateSelect();
      if (!select) {
        console.warn('⚠️ Template select element not found');
        return;
      }

      // Clear existing options except first one (preserve "Select a template...")
      while (select.children.length > 1) {
        select.removeChild(select.lastChild);
      }

      // Add all active templates
      const activeTemplates = this.templates.filter(t => t.status === 'ACTIVE' || t.active === true);
      console.log(`📝 Loading ${activeTemplates.length} active templates into dropdown`);

      if (activeTemplates.length === 0) {
        // Add a message indicating no templates available
        const option = document.createElement('option');
        option.value = '';
        option.textContent = 'No templates available';
        option.disabled = true;
        select.appendChild(option);
        console.warn('⚠️ No active templates found');
        return;
      }

      activeTemplates.forEach((template, index) => {
        const option = document.createElement('option');
        option.value = template.name;
        option.textContent = template.title || template.name;
        option.title = template.description || template.title; // Add tooltip
        select.appendChild(option);
        console.log(`  ${index + 1}. ${template.title} (${template.name})`);
      });

      console.log(`✅ Successfully loaded ${activeTemplates.length} templates into dropdown`);

    } catch (error) {
      console.error('❌ Failed to load template options:', error);
      // Add error option to inform user
      const select = this.elements.templateSelect();
      if (select) {
        const option = document.createElement('option');
        option.value = '';
        option.textContent = 'Error loading templates';
        option.disabled = true;
        select.appendChild(option);
      }
    }
  }

  /**
   * Refresh template list
   */
  refreshTemplateList() {
    this.currentPage = 0;
    this.loadTemplates();
    this.module.showNotification('🔄 Templates refreshed', 'success');
  }

  /**
   * Update pagination
   */
  updatePagination() {
    const pagination = this.elements.pagination();
    if (!pagination) return;

    const prevButton = pagination.querySelector('#prevPage');
    const nextButton = pagination.querySelector('#nextPage');
    const pageInfo = pagination.querySelector('#pageInfo');

    if (prevButton) {
      prevButton.disabled = this.currentPage === 0;
      prevButton.onclick = () => this.goToPage(this.currentPage - 1);
    }

    if (nextButton) {
      nextButton.disabled = this.currentPage >= this.totalPages - 1;
      nextButton.onclick = () => this.goToPage(this.currentPage + 1);
    }

    if (pageInfo) {
      const totalPages = Math.max(this.totalPages, 1);
      const currentPage = Math.min(this.currentPage + 1, totalPages);
      pageInfo.textContent = `Page ${currentPage} of ${totalPages}`;
    }

    // Show/hide pagination if only one page
    if (this.totalPages <= 1) {
      pagination.style.display = 'none';
    } else {
      pagination.style.display = 'flex';
    }
  }

  /**
   * Go to specific page
   */
  goToPage(page) {
    if (page >= 0 && page < this.totalPages) {
      this.currentPage = page;
      this.loadTemplates();
    }
  }

  /**
   * Render empty state
   */
  renderEmptyState(message = 'No templates found') {
    const grid = this.elements.templatesGrid();
    if (!grid) return;

    const isFiltered = this.currentFilters.keyword || this.currentFilters.category || this.currentFilters.status;
    const emptyMessage = isFiltered ?
        'No templates match your current filters' :
        'No templates found';

    const actionButton = isFiltered ?
        `<button class="btn btn-outline" onclick="promptManager.templateLibrary.clearFilters()">
        🔄 Clear Filters
      </button>` :
        `<button class="btn btn-primary" onclick="promptManager.templateLibrary.showNewTemplateForm()">
        ➕ Create First Template
      </button>`;

    grid.innerHTML = `
      <div class="empty-state">
        <div class="empty-state-icon">📄</div>
        <p>${emptyMessage}</p>
        <p class="text-muted">
          ${isFiltered ?
        'Try adjusting your search criteria or clear the filters to see all templates.' :
        'Get started by creating your first prompt template to streamline your workflow.'
    }
        </p>
        ${actionButton}
      </div>
    `;
  }

  /**
   * Get template by ID
   */
  async getTemplateById(templateId) {
    try {
      const response = await this.module.apiService.getTemplate(templateId);
      return response;
    } catch (error) {
      // Fallback to mock data
      const template = this.mockTemplates.find(t => t.id === templateId);
      if (template) {
        return template;
      }
      throw new Error(`Template with ID "${templateId}" not found`);
    }
  }

  /**
   * Extract parameters from template content
   * Returns Map<String, ParameterDefinition> format expected by backend
   */
  extractParametersFromContent(content) {
    const paramRegex = /\{\{(\w+)\}\}/g;
    const parameters = {}; // Change to object format
    let match;

    while ((match = paramRegex.exec(content)) !== null) {
      const paramName = match[1];
      if (!parameters[paramName]) { // Check if key exists
        parameters[paramName] = {
          name: paramName,
          displayName: this.capitalizeWords(paramName),
          description: `Auto-extracted parameter: ${paramName}`,
          type: 'STRING', // Backend expects uppercase enum values
          required: true,
          defaultValue: null,
          validation: null,
          allowedValues: null
        };
      }
    }

    return parameters; // Return object instead of array
  }

  /**
   * Helper method to capitalize words (convert camelCase/snake_case to readable format)
   */
  capitalizeWords(str) {
    return str
        .replace(/([A-Z])/g, ' $1') // Insert space before capital letters
        .replace(/_/g, ' ') // Replace underscores with spaces
        .replace(/\b\w/g, l => l.toUpperCase()) // Capitalize first letter of each word
        .trim();
  }

  /**
   * Format category for display
   */
  formatCategory(category) {
    return category ? category.replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, l => l.toUpperCase()) : 'Uncategorized';
  }

  /**
   * Escape HTML to prevent XSS
   */
  escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
  }

  destroy() {
    this.templates = [];
    this.editingTemplate = null;
    this.elements = {};
  }
}

class PromptExecutor {
  constructor(module) {
    this.module = module;
    this.currentExecution = null;
    this.executionQueue = [];
    this.maxConcurrentExecutions = 3;
    this.activeExecutions = new Map();
  }

  /**
   * Execute prompt with comprehensive handling
   * @param {Object} executionData - Execution configuration
   * @returns {Promise<Object>} Execution result
   */
  async execute(executionData) {
    const executionId = this.generateExecutionId();

    console.log(`🚀 Starting prompt execution [${executionId}]:`, {
      templateName: executionData.templateName,
      hasCustomContent: !!executionData.customContent,
      parameterCount: Object.keys(executionData.parameters || {}).length,
      fileCount: executionData.files?.length || 0,
      modelOverride: executionData.modelOverride
    });

    // Track execution start
    const startTime = performance.now();
    this.activeExecutions.set(executionId, {
      id: executionId,
      startTime,
      data: executionData
    });

    try {
      // Set loading state
      this.setLoadingState(true, executionId);

      // Validate execution data
      this.validateExecutionData(executionData);

      // Prepare request
      const requestData = this.prepareRequestData(executionData, executionId);

      // Execute based on file presence
      let result;
      if (executionData.files && executionData.files.length > 0) {
        result = await this.executeWithFiles(requestData, executionData.files);
      } else {
        result = await this.executeWithoutFiles(requestData);
      }

      // Process result
      const processedResult = this.processExecutionResult(result, executionId, startTime);

      console.log(`✅ Prompt execution completed [${executionId}]:`, {
        duration: processedResult.performanceMetrics?.duration,
        success: true
      });

      return processedResult;

    } catch (error) {
      const duration = performance.now() - startTime;
      console.error(`❌ Prompt execution failed [${executionId}]:`, error);

      const errorResult = {
        executionId,
        success: false,
        error: error.message,
        performanceMetrics: {
          duration: Math.round(duration),
          success: false
        }
      };

      throw new ExecutionError(error.message, errorResult);
    } finally {
      // Clean up
      this.setLoadingState(false, executionId);
      this.activeExecutions.delete(executionId);
    }
  }

  /**
   * Validate execution data
   * @param {Object} data - Execution data
   */
  validateExecutionData(data) {
    if (!data.templateName && !data.customContent) {
      throw new Error('Either template name or custom content must be provided');
    }

    if (data.templateName && typeof data.templateName !== 'string') {
      throw new Error('Template name must be a string');
    }

    if (data.customContent && typeof data.customContent !== 'string') {
      throw new Error('Custom content must be a string');
    }

    if (data.parameters && typeof data.parameters !== 'object') {
      throw new Error('Parameters must be an object');
    }

    if (data.files && !Array.isArray(data.files)) {
      throw new Error('Files must be an array');
    }

    // Validate file sizes and types
    if (data.files && data.files.length > 0) {
      data.files.forEach((file, index) => {
        const validation = Validators.validateFile(file, this.module.config);
        if (!validation.isValid) {
          throw new Error(`File ${index + 1}: ${validation.error}`);
        }
      });
    }
  }

  /**
   * Prepare request data
   * @param {Object} executionData - Execution data
   * @param {string} executionId - Execution ID
   * @returns {Object} Request data
   */
  prepareRequestData(executionData, executionId) {
    const requestData = {
      executionId,
      templateName: executionData.templateName || 'Custom Template',
      parameters: executionData.parameters || {},
      executionOptions: {
        includeMetrics: true,
        trackPerformance: true,
        ...executionData.executionOptions
      }
    };

    // Add custom content if provided
    if (executionData.customContent && executionData.customContent.trim() !== '') {
      requestData.customContent = executionData.customContent;
    }

    // Add model override if specified
    if (executionData.modelOverride) {
      requestData.modelOverride = executionData.modelOverride;
    }

    return requestData;
  }

  /**
   * Execute prompt with files using multipart form
   * @param {Object} requestData - Request data
   * @param {Array} files - Files to upload
   * @returns {Promise<Object>} Response
   */
  async executeWithFiles(requestData, files) {
    console.log(`📎 Executing with ${files.length} file(s) using multipart endpoint`);

    const formData = new FormData();

    // Add basic data
    formData.append('templateName', requestData.templateName);
    formData.append('executionId', requestData.executionId);

    // Add custom content if provided
    if (requestData.customContent) {
      formData.append('customContent', requestData.customContent);
    }

    // Add parameters
    Object.entries(requestData.parameters).forEach(([key, value]) => {
      formData.append(key, this.serializeParameterValue(value));
    });

    // Add model override if specified
    if (requestData.modelOverride) {
      formData.append('modelOverride', requestData.modelOverride);
    }

    // Add execution options
    formData.append('executionOptions', JSON.stringify(requestData.executionOptions));

    // Add files
    files.forEach((fileInfo, index) => {
      if (fileInfo.file) {
        formData.append('files', fileInfo.file);
      } else {
        console.warn(`⚠️ File ${index} is missing file data`);
      }
    });

    // Make request using ApiService
    return await this.module.apiService.executePromptWithFiles(formData);
  }

  /**
   * Execute prompt without files using JSON endpoint
   * @param {Object} requestData - Request data
   * @returns {Promise<Object>} Response
   */
  async executeWithoutFiles(requestData) {
    console.log('📝 Executing without files using JSON endpoint');

    return await this.module.apiService.executePrompt(requestData);
  }

  /**
   * Process execution result
   * @param {Object} result - Raw result
   * @param {string} executionId - Execution ID
   * @param {number} startTime - Start time
   * @returns {Object} Processed result
   */
  processExecutionResult(result, executionId, startTime) {
    const duration = Math.round(performance.now() - startTime);

    // Handle different response formats
    let processedResult;

    if (result.success) {
      processedResult = {
        executionId,
        success: true,
        result: result.data?.result || result.result,
        performanceMetrics: {
          duration,
          tokenUsage: result.data?.performanceMetrics?.tokenUsage || 0,
          ...result.data?.performanceMetrics
        },
        ...result.data
      };
    } else {
      throw new Error(result.message || 'Execution failed');
    }

    // Validate result
    if (!processedResult.result) {
      console.warn('⚠️ Execution completed but no result content returned');
      processedResult.result = 'Execution completed successfully but no content was returned.';
    }

    return processedResult;
  }

  /**
   * Serialize parameter value for transmission
   * @param {*} value - Parameter value
   * @returns {string} Serialized value
   */
  serializeParameterValue(value) {
    if (typeof value === 'object') {
      return JSON.stringify(value);
    }
    return String(value);
  }

  /**
   * Set loading state for execution
   * @param {boolean} loading - Loading state
   * @param {string} executionId - Execution ID
   */
  setLoadingState(loading, executionId) {
    const executeButton = this.module.querySelector('#promptForm button[type="submit"]');

    if (executeButton) {
      if (loading) {
        DOMUtils.setLoadingState(executeButton, '⏳ Processing...');
        executeButton.classList.add('executing');
        executeButton.dataset.executionId = executionId;
      } else {
        DOMUtils.removeLoadingState(executeButton);
        executeButton.classList.remove('executing');
        delete executeButton.dataset.executionId;
      }
    }

    // Update execution indicator
    this.updateExecutionIndicator(loading, executionId);
  }

  /**
   * Update execution indicator in UI
   * @param {boolean} active - Is execution active
   * @param {string} executionId - Execution ID
   */
  updateExecutionIndicator(active, executionId) {
    const indicator = this.module.querySelector('#executionIndicator');
    if (!indicator) return;

    if (active) {
      indicator.innerHTML = `
        <div class="execution-status active">
          <div class="spinner"></div>
          <span>Executing prompt...</span>
          <small>ID: ${executionId}</small>
        </div>
      `;
      indicator.style.display = 'block';
    } else {
      indicator.style.display = 'none';
    }
  }

  /**
   * Generate unique execution ID
   * @returns {string} Execution ID
   */
  generateExecutionId() {
    return `exec_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`;
  }

  /**
   * Cancel active execution
   * @param {string} executionId - Execution ID
   */
  async cancelExecution(executionId) {
    const execution = this.activeExecutions.get(executionId);
    if (!execution) {
      console.warn(`⚠️ No active execution found: ${executionId}`);
      return;
    }

    try {
      // Attempt to cancel on server
      await this.module.apiService.post(`/prompts/cancel/${executionId}`);

      console.log(`🛑 Execution cancelled: ${executionId}`);
      this.module.showNotification('Execution cancelled', 'info');

    } catch (error) {
      console.error(`❌ Failed to cancel execution ${executionId}:`, error);
      this.module.showNotification('Failed to cancel execution', 'error');
    } finally {
      // Clean up local state
      this.activeExecutions.delete(executionId);
      this.setLoadingState(false, executionId);
    }
  }

  /**
   * Get active executions
   * @returns {Array} Active executions
   */
  getActiveExecutions() {
    return Array.from(this.activeExecutions.values());
  }

  /**
   * Get execution statistics
   * @returns {Object} Statistics
   */
  getStatistics() {
    return {
      activeExecutions: this.activeExecutions.size,
      queuedExecutions: this.executionQueue.length,
      maxConcurrent: this.maxConcurrentExecutions
    };
  }

  /**
   * Clean up executor
   */
  destroy() {
    // Cancel all active executions
    this.activeExecutions.forEach((execution, id) => {
      this.cancelExecution(id);
    });

    // Clear queue
    this.executionQueue = [];

    console.log('🗑️ PromptExecutor destroyed');
  }
}

/**
 * Custom error class for execution errors
 */
class ExecutionError extends Error {
  constructor(message, executionResult) {
    super(message);
    this.name = 'ExecutionError';
    this.executionResult = executionResult;
  }
}

class FileUploader {
  constructor(module) {
    this.module = module;

    // State management
    this.uploadedFiles = [];
    this.activeUploads = new Map(); // Track active uploads
    this.maxFileSize = this.module.config.maxFileSize || 10 * 1024 * 1024; // 10MB
    this.allowedTypes = this.module.config.allowedFileTypes || [
      'application/pdf',
      'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
      'application/msword',
      'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      'application/vnd.ms-excel',
      'text/csv',
      'image/png',
      'image/jpeg',
      'image/jpg',
      'image/gif'
    ];

    // UI elements cache
    this.elements = {};

    this.initializeElements();
    this.setupFileUpload();
    this.bindEvents();
  }

  /**
   * Initialize UI elements cache
   */
  initializeElements() {
    this.elements = {
      fileInput: () => this.module.querySelector('#fileInput'),
      dropZone: () => this.module.querySelector('#fileDropZone'),
      fileList: () => this.module.querySelector('#uploadedFilesList'),
      uploadProgress: () => this.module.querySelector('#uploadProgress'),
      uploadButton: () => this.module.querySelector('#uploadFiles'),
      clearFilesButton: () => this.module.querySelector('#clearFiles')
    };
  }

  /**
   * Setup file upload functionality
   */
  setupFileUpload() {
    const fileInput = this.elements.fileInput();
    const dropZone = this.elements.dropZone();

    // Setup file input
    if (fileInput) {
      fileInput.multiple = true;
      fileInput.accept = this.allowedTypes.join(',');
    }

    // Setup drop zone
    if (dropZone) {
      this.setupDragAndDrop(dropZone);
    }

    // Create drop zone if it doesn't exist
    if (!dropZone && this.module.querySelector('#fileUploadSection')) {
      this.createDropZone();
    }
  }

  /**
   * Create drop zone if not exists
   */
  createDropZone() {
    const section = this.module.querySelector('#fileUploadSection');
    if (!section) return;

    const dropZoneHtml = `
      <div id="fileDropZone" class="file-drop-zone">
        <div class="file-drop-content">
          <div class="file-drop-icon">📁</div>
          <p class="file-drop-text">Drag & drop files here or <button type="button" class="file-select-btn" onclick="document.getElementById('fileInput').click()">Browse</button></p>
          <p class="file-drop-hint">Supported: PDF, Word, Excel, Images (Max ${this.formatFileSize(this.maxFileSize)})</p>
        </div>
        <input type="file" id="fileInput" style="display: none;" multiple>
      </div>
      <div id="uploadedFilesList" class="uploaded-files-list"></div>
      <div id="uploadProgress" class="upload-progress" style="display: none;"></div>
    `;

    section.innerHTML = dropZoneHtml;
    this.setupFileUpload();
  }

  /**
   * Setup drag and drop functionality
   */
  setupDragAndDrop(dropZone) {
    // Prevent default drag behaviors
    ['dragenter', 'dragover', 'dragleave', 'drop'].forEach(eventName => {
      dropZone.addEventListener(eventName, this.preventDefaults.bind(this), false);
    });

    // Highlight drop zone when item is dragged over it
    ['dragenter', 'dragover'].forEach(eventName => {
      dropZone.addEventListener(eventName, () => this.highlight(dropZone), false);
    });

    ['dragleave', 'drop'].forEach(eventName => {
      dropZone.addEventListener(eventName, () => this.unhighlight(dropZone), false);
    });

    // Handle dropped files
    dropZone.addEventListener('drop', this.handleDrop.bind(this), false);
  }

  /**
   * Bind file upload events
   */
  bindEvents() {
    // File input change
    this.module.bindEvent('#fileInput', 'change', (e) => {
      this.handleFileSelect(e.target.files);
    });

    // Clear files button
    this.module.bindEvent('#clearFiles', 'click', () => {
      this.clearFiles();
    });

    // Upload files button (if exists)
    this.module.bindEvent('#uploadFiles', 'click', () => {
      this.uploadFiles();
    });
  }

  /**
   * Prevent default drag behaviors
   */
  preventDefaults(e) {
    e.preventDefault();
    e.stopPropagation();
  }

  /**
   * Highlight drop zone
   */
  highlight(dropZone) {
    dropZone.classList.add('file-drop-highlight');
  }

  /**
   * Remove highlight from drop zone
   */
  unhighlight(dropZone) {
    dropZone.classList.remove('file-drop-highlight');
  }

  /**
   * Handle file drop
   */
  handleDrop(e) {
    const files = e.dataTransfer.files;
    this.handleFileSelect(files);
  }

  /**
   * Handle file selection
   */
  async handleFileSelect(files) {
    if (!files || files.length === 0) return;

    const validFiles = [];
    const errors = [];

    // Validate each file
    Array.from(files).forEach((file, index) => {
      const validation = this.validateFile(file);
      if (validation.isValid) {
        validFiles.push(file);
      } else {
        errors.push(`File ${index + 1} (${file.name}): ${validation.error}`);
      }
    });

    // Show validation errors
    if (errors.length > 0) {
      this.module.showNotification(`⚠️ File validation errors:\n${errors.join('\n')}`, 'warning');
    }

    // Process valid files
    if (validFiles.length > 0) {
      await this.addFiles(validFiles);
      this.module.showNotification(`✅ ${validFiles.length} file(s) added successfully`, 'success');
    }
  }

  /**
   * Validate a single file
   */
  validateFile(file) {
    // Check file size
    if (file.size > this.maxFileSize) {
      return {
        isValid: false,
        error: `File too large (${this.formatFileSize(file.size)}). Maximum size: ${this.formatFileSize(this.maxFileSize)}`
      };
    }

    // Check file type
    if (!this.allowedTypes.includes(file.type)) {
      return {
        isValid: false,
        error: `Unsupported file type: ${file.type || 'unknown'}`
      };
    }

    // Check filename
    if (!file.name || file.name.trim() === '') {
      return {
        isValid: false,
        error: 'Invalid filename'
      };
    }

    return {isValid: true};
  }

  /**
   * Add files to the upload list
   */
  async addFiles(files) {
    for (const file of files) {
      // Check for duplicates
      const isDuplicate = this.uploadedFiles.some(f =>
          f.name === file.name && f.size === file.size && f.lastModified === file.lastModified
      );

      if (isDuplicate) {
        console.warn(`⚠️ Duplicate file ignored: ${file.name}`);
        continue;
      }

      // Create file object
      const fileObj = {
        id: `file_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`,
        file: file,
        name: file.name,
        size: file.size,
        type: file.type,
        lastModified: file.lastModified,
        uploadStatus: 'pending',
        uploadProgress: 0,
        preview: null,
        addedAt: new Date()
      };

      // Generate preview for images
      if (file.type.startsWith('image/')) {
        fileObj.preview = await this.generatePreview(file);
      }

      this.uploadedFiles.push(fileObj);
    }

    this.renderFileList();
    this.updateFileCount();
  }

  /**
   * Generate preview for image files
   */
  generatePreview(file) {
    return new Promise((resolve) => {
      const reader = new FileReader();
      reader.onload = (e) => resolve(e.target.result);
      reader.onerror = () => resolve(null);
      reader.readAsDataURL(file);
    });
  }

  /**
   * Render file list
   */
  renderFileList() {
    const fileList = this.elements.fileList();
    if (!fileList) return;

    if (this.uploadedFiles.length === 0) {
      fileList.innerHTML = '<p class="no-files">No files selected</p>';
      return;
    }

    fileList.innerHTML = this.uploadedFiles.map(fileObj => this.renderFileItem(fileObj)).join('');
    this.bindFileItemEvents();
  }

  /**
   * Render individual file item
   */
  renderFileItem(fileObj) {
    const preview = fileObj.preview ?
        `<img src="${fileObj.preview}" alt="Preview" class="file-preview-thumb">` :
        '<div class="file-icon">📄</div>';

    const statusIcon = this.getStatusIcon(fileObj.uploadStatus);
    const progressBar = fileObj.uploadStatus === 'uploading' ?
        `<div class="file-progress">
        <div class="file-progress-bar" style="width: ${fileObj.uploadProgress}%"></div>
      </div>` : '';

    return `
      <div class="file-item" data-file-id="${fileObj.id}">
        <div class="file-preview">
          ${preview}
        </div>
        <div class="file-info">
          <div class="file-name" title="${fileObj.name}">${fileObj.name}</div>
          <div class="file-meta">
            <span class="file-size">${this.formatFileSize(fileObj.size)}</span>
            <span class="file-type">${fileObj.type || 'Unknown'}</span>
          </div>
          ${progressBar}
        </div>
        <div class="file-status">
          <span class="file-status-icon">${statusIcon}</span>
        </div>
        <div class="file-actions">
          <button type="button" class="btn btn-sm btn-danger" data-action="remove" data-file-id="${fileObj.id}">
            🗑️ Remove
          </button>
        </div>
      </div>
    `;
  }

  /**
   * Get status icon for file
   */
  getStatusIcon(status) {
    switch (status) {
      case 'pending':
        return '⏳';
      case 'uploading':
        return '📤';
      case 'completed':
        return '✅';
      case 'error':
        return '❌';
      default:
        return '❓';
    }
  }

  /**
   * Bind file item events
   */
  bindFileItemEvents() {
    const fileList = this.elements.fileList();
    if (!fileList) return;

    fileList.addEventListener('click', (e) => {
      const action = e.target.dataset.action;
      const fileId = e.target.dataset.fileId;

      switch (action) {
        case 'remove':
          this.removeFile(fileId);
          break;
      }
    });
  }

  /**
   * Remove file from upload list
   */
  removeFile(fileId) {
    const index = this.uploadedFiles.findIndex(f => f.id === fileId);
    if (index > -1) {
      const file = this.uploadedFiles[index];

      // Cancel upload if in progress
      if (this.activeUploads.has(fileId)) {
        this.cancelUpload(fileId);
      }

      this.uploadedFiles.splice(index, 1);
      this.renderFileList();
      this.updateFileCount();

      this.module.showNotification(`🗑️ File "${file.name}" removed`, 'info');
    }
  }

  /**
   * Upload all pending files
   */
  async uploadFiles() {
    const pendingFiles = this.uploadedFiles.filter(f => f.uploadStatus === 'pending');

    if (pendingFiles.length === 0) {
      this.module.showNotification('No files to upload', 'info');
      return;
    }

    console.log(`📤 Starting upload of ${pendingFiles.length} file(s)`);

    const uploadPromises = pendingFiles.map(fileObj => this.uploadFile(fileObj));

    try {
      await Promise.all(uploadPromises);
      this.module.showNotification(`✅ All files uploaded successfully`, 'success');
    } catch (error) {
      console.error('❌ Upload error:', error);
      this.module.showNotification(`❌ Upload failed: ${error.message}`, 'error');
    }
  }

  /**
   * Upload a single file
   */
  async uploadFile(fileObj) {
    fileObj.uploadStatus = 'uploading';
    fileObj.uploadProgress = 0;
    this.renderFileList();

    const formData = new FormData();
    formData.append('file', fileObj.file);
    formData.append('fileId', fileObj.id);

    try {
      // Simulate upload progress (replace with real upload)
      const uploadPromise = this.simulateUpload(fileObj);
      this.activeUploads.set(fileObj.id, uploadPromise);

      await uploadPromise;

      fileObj.uploadStatus = 'completed';
      fileObj.uploadProgress = 100;
      this.activeUploads.delete(fileObj.id);
      this.renderFileList();

    } catch (error) {
      fileObj.uploadStatus = 'error';
      this.activeUploads.delete(fileObj.id);
      this.renderFileList();
      throw error;
    }
  }

  /**
   * Simulate upload progress (replace with real implementation)
   */
  async simulateUpload(fileObj) {
    return new Promise((resolve, reject) => {
      let progress = 0;
      const interval = setInterval(() => {
        progress += Math.random() * 20;
        if (progress >= 100) {
          progress = 100;
          fileObj.uploadProgress = progress;
          this.updateFileProgress(fileObj.id, progress);
          clearInterval(interval);
          resolve();
        } else {
          fileObj.uploadProgress = progress;
          this.updateFileProgress(fileObj.id, progress);
        }
      }, 200);

      // Store interval for cancellation
      this.activeUploads.set(fileObj.id, {interval, resolve, reject});
    });
  }

  /**
   * Update file upload progress
   */
  updateFileProgress(fileId, progress) {
    const fileItem = this.module.querySelector(`[data-file-id="${fileId}"]`);
    if (!fileItem) return;

    const progressBar = fileItem.querySelector('.file-progress-bar');
    if (progressBar) {
      progressBar.style.width = `${progress}%`;
    }
  }

  /**
   * Cancel file upload
   */
  cancelUpload(fileId) {
    const upload = this.activeUploads.get(fileId);
    if (upload && upload.interval) {
      clearInterval(upload.interval);
      upload.reject(new Error('Upload cancelled'));
    }
    this.activeUploads.delete(fileId);
  }

  /**
   * Get uploaded files
   */
  getUploadedFiles() {
    return this.uploadedFiles.filter(f => f.uploadStatus === 'completed').map(f => f.file);
  }

  /**
   * Clear all files
   */
  clearFiles() {
    // Cancel all active uploads
    this.activeUploads.forEach((upload, fileId) => {
      this.cancelUpload(fileId);
    });

    this.uploadedFiles = [];
    this.renderFileList();
    this.updateFileCount();

    // Clear file input
    const fileInput = this.elements.fileInput();
    if (fileInput) {
      fileInput.value = '';
    }

    this.module.showNotification('🗑️ All files cleared', 'info');
  }

  /**
   * Update file count display
   */
  updateFileCount() {
    const counter = this.module.querySelector('#fileCount');
    if (counter) {
      const count = this.uploadedFiles.length;
      counter.textContent = count > 0 ? `${count} file${count !== 1 ? 's' : ''}` : 'No files';
    }
  }

  /**
   * Format file size for display
   */
  formatFileSize(bytes) {
    if (bytes === 0) return '0 Bytes';

    const k = 1024;
    const sizes = ['Bytes', 'KB', 'MB', 'GB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));

    return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i];
  }

  /**
   * Get upload statistics
   */
  getStatistics() {
    return {
      totalFiles: this.uploadedFiles.length,
      pendingFiles: this.uploadedFiles.filter(f => f.uploadStatus === 'pending').length,
      uploadingFiles: this.uploadedFiles.filter(f => f.uploadStatus === 'uploading').length,
      completedFiles: this.uploadedFiles.filter(f => f.uploadStatus === 'completed').length,
      errorFiles: this.uploadedFiles.filter(f => f.uploadStatus === 'error').length,
      activeUploads: this.activeUploads.size
    };
  }

  destroy() {
    // Cancel all active uploads
    this.activeUploads.forEach((upload, fileId) => {
      this.cancelUpload(fileId);
    });

    this.uploadedFiles = [];
    this.activeUploads.clear();
    this.elements = {};

    console.log('🗑️ FileUploader destroyed');
  }
}

class ModelConfiguration {
  constructor(module) {
    this.module = module;

    // Default configuration presets
    this.presets = {
      creative: {
        temperature: 1.2,
        topP: 0.9,
        frequencyPenalty: 0.2,
        presencePenalty: 0.1,
        maxTokens: 1500,
        responseFormat: 'AUTO'
      },
      balanced: {
        temperature: 0.7,
        topP: 0.9,
        frequencyPenalty: 0,
        presencePenalty: 0,
        maxTokens: 1000,
        responseFormat: 'AUTO'
      },
      precise: {
        temperature: 0.2,
        topP: 0.8,
        frequencyPenalty: -0.1,
        presencePenalty: -0.1,
        maxTokens: 800,
        responseFormat: 'JSON'
      },
      analytical: {
        temperature: 0.3,
        topP: 0.85,
        frequencyPenalty: 0,
        presencePenalty: 0.1,
        maxTokens: 2000,
        responseFormat: 'MARKDOWN'
      }
    };

    // UI elements cache
    this.elements = {};

    this.initializeElements();
    this.bindEvents();
    this.initializeRangeSliders();
  }

  /**
   * Initialize UI elements cache
   */
  initializeElements() {
    this.elements = {
      // Advanced config toggle
      advancedToggle: () => this.module.querySelector('#advancedConfigToggle'),
      advancedPanel: () => this.module.querySelector('#advancedConfigPanel'),
      advancedToggleText: () => this.module.querySelector('#advancedToggleText'),

      // Runtime config toggle
      runtimeToggle: () => this.module.querySelector('#runtimeConfigToggle'),
      runtimePanel: () => this.module.querySelector('#runtimeConfigPanel'),
      runtimeToggleText: () => this.module.querySelector('#runtimeToggleText'),

      // Preset buttons
      presetButtons: () => this.module.querySelectorAll('[data-preset]'),
      copyFromTemplateBtn: () => this.module.querySelector('#copyFromTemplate')
    };
  }

  /**
   * Bind model configuration events
   */
  bindEvents() {
    // Advanced configuration toggle
    this.module.bindEvent('#advancedConfigToggle', 'click', () => {
      this.toggleAdvancedConfig();
    });

    // Runtime configuration toggle
    this.module.bindEvent('#runtimeConfigToggle', 'click', () => {
      this.toggleRuntimeConfig();
    });

    // Preset buttons
    this.module.querySelector('#modelConfigSection')?.addEventListener('click', (e) => {
      const preset = e.target.dataset.preset;
      if (preset) {
        this.applyPreset(preset, e.target);
      }
    });

    // Copy from template button
    this.module.bindEvent('#copyFromTemplate', 'click', () => {
      this.copyFromTemplate();
    });

    // Reset to defaults buttons
    this.module.bindEvent('#resetTemplateConfig', 'click', () => {
      this.resetToDefaults('template');
    });

    this.module.bindEvent('#resetRuntimeConfig', 'click', () => {
      this.resetToDefaults('runtime');
    });
  }

  /**
   * Initialize range sliders
   */
  initializeRangeSliders() {
    // Add event listeners for range sliders to update values
    const rangeSliders = this.module.querySelectorAll('.form-range');
    rangeSliders.forEach(slider => {
      slider.addEventListener('input', (e) => {
        const valueSpan = e.target.nextElementSibling;
        if (valueSpan && valueSpan.classList.contains('range-value')) {
          valueSpan.textContent = e.target.value;
        }
      });
    });

    console.log('🎛️ Range sliders initialized');
  }

  /**
   * Toggle advanced configuration panel
   */
  toggleAdvancedConfig() {
    const panel = this.elements.advancedPanel();
    const toggleText = this.elements.advancedToggleText();

    if (!panel || !toggleText) return;

    if (panel.style.display === 'none' || !panel.style.display) {
      panel.style.display = 'block';
      toggleText.textContent = '⚙️ Hide Advanced Configuration';
      DOMUtils.animateElement(panel, 'slideInDown');
    } else {
      panel.style.display = 'none';
      toggleText.textContent = '⚙️ Show Advanced Configuration';
    }
  }

  /**
   * Toggle runtime configuration panel
   */
  toggleRuntimeConfig() {
    const panel = this.elements.runtimePanel();
    const toggleText = this.elements.runtimeToggleText();

    if (!panel || !toggleText) return;

    if (panel.style.display === 'none' || !panel.style.display) {
      panel.style.display = 'block';
      toggleText.textContent = '⚙️ Hide Runtime Settings';
      DOMUtils.animateElement(panel, 'slideInDown');
    } else {
      panel.style.display = 'none';
      toggleText.textContent = '⚙️ Override Model Settings';
    }
  }

  /**
   * Apply model configuration preset
   */
  applyPreset(presetType, buttonElement = null) {
    const preset = this.presets[presetType];
    if (!preset) {
      console.warn(`Unknown preset type: ${presetType}`);
      return;
    }

    // Apply preset values to template form
    this.setConfig('template', preset);

    // Show notification
    this.module.showNotification(`Applied ${presetType} preset configuration`, 'success');

    // Animate the preset button
    if (buttonElement) {
      buttonElement.style.transform = 'scale(0.95)';
      setTimeout(() => {
        buttonElement.style.transform = 'scale(1)';
      }, 150);
    }

    console.log(`🎯 Applied ${presetType} preset:`, preset);
  }

  /**
   * Set model configuration values
   */
  setConfig(prefix, config) {
    console.log(`🎛️ Setting ${prefix} configuration:`, config);

    // Update temperature
    if (config.temperature !== undefined) {
      this.setSliderValue(`${prefix}Temperature`, config.temperature);
    }

    // Update top P
    if (config.topP !== undefined) {
      this.setSliderValue(`${prefix}TopP`, config.topP);
    }

    // Update frequency penalty
    if (config.frequencyPenalty !== undefined) {
      this.setSliderValue(`${prefix}FrequencyPenalty`, config.frequencyPenalty);
    }

    // Update presence penalty
    if (config.presencePenalty !== undefined) {
      this.setSliderValue(`${prefix}PresencePenalty`, config.presencePenalty);
    }

    // Update max tokens
    if (config.maxTokens !== undefined) {
      const maxTokensInput = this.module.querySelector(`#${prefix}MaxTokens`);
      if (maxTokensInput) {
        maxTokensInput.value = config.maxTokens;
      }
    }

    // Update response format
    if (config.responseFormat !== undefined) {
      const responseFormatSelect = this.module.querySelector(`#${prefix}ResponseFormat`);
      if (responseFormatSelect) {
        responseFormatSelect.value = config.responseFormat;
      }
    }

    // Update stop sequences
    if (config.stopSequences !== undefined) {
      const stopSequencesInput = this.module.querySelector(`#${prefix}StopSequences`);
      if (stopSequencesInput) {
        stopSequencesInput.value = Array.isArray(config.stopSequences) ?
            config.stopSequences.join(', ') : config.stopSequences;
      }
    }

    // Update system message
    if (config.systemMessage !== undefined) {
      const systemMessageInput = this.module.querySelector(`#${prefix}SystemMessage`);
      if (systemMessageInput) {
        systemMessageInput.value = config.systemMessage;
      }
    }

    // Update advanced configuration
    if (config.timeout !== undefined) {
      const timeoutInput = this.module.querySelector(`#${prefix}Timeout`);
      if (timeoutInput) {
        timeoutInput.value = config.timeout;
      }
    }

    if (config.retryAttempts !== undefined) {
      const retryInput = this.module.querySelector(`#${prefix}RetryAttempts`);
      if (retryInput) {
        retryInput.value = config.retryAttempts;
      }
    }

    if (config.seed !== undefined) {
      const seedInput = this.module.querySelector(`#${prefix}Seed`);
      if (seedInput) {
        seedInput.value = config.seed;
      }
    }

    if (config.logitBias !== undefined) {
      const logitBiasInput = this.module.querySelector(`#${prefix}LogitBias`);
      if (logitBiasInput) {
        logitBiasInput.value = typeof config.logitBias === 'object' ?
            JSON.stringify(config.logitBias) : config.logitBias;
      }
    }

    // Update checkboxes
    if (config.stream !== undefined) {
      const streamCheckbox = this.module.querySelector(`#${prefix}StreamResponse`);
      if (streamCheckbox) {
        streamCheckbox.checked = config.stream;
      }
    }

    if (config.logProbs !== undefined) {
      const logProbsCheckbox = this.module.querySelector(`#${prefix}LogProbs`);
      if (logProbsCheckbox) {
        logProbsCheckbox.checked = config.logProbs;
      }
    }
  }

  /**
   * Set slider value and update display
   */
  setSliderValue(sliderId, value) {
    const slider = this.module.querySelector(`#${sliderId}`);
    const valueSpan = slider?.nextElementSibling;

    if (slider) {
      slider.value = value;
      if (valueSpan && valueSpan.classList.contains('range-value')) {
        valueSpan.textContent = value;
      }
    }
  }

  /**
   * Get model configuration from form
   */
  getConfig(prefix) {
    const config = {};

    // Get temperature
    const tempSlider = this.module.querySelector(`#${prefix}Temperature`);
    if (tempSlider && tempSlider.value) {
      config.temperature = parseFloat(tempSlider.value);
    }

    // Get top P
    const topPSlider = this.module.querySelector(`#${prefix}TopP`);
    if (topPSlider && topPSlider.value) {
      config.topP = parseFloat(topPSlider.value);
    }

    // Get frequency penalty
    const freqSlider = this.module.querySelector(`#${prefix}FrequencyPenalty`);
    if (freqSlider && freqSlider.value) {
      config.frequencyPenalty = parseFloat(freqSlider.value);
    }

    // Get presence penalty
    const presSlider = this.module.querySelector(`#${prefix}PresencePenalty`);
    if (presSlider && presSlider.value) {
      config.presencePenalty = parseFloat(presSlider.value);
    }

    // Get max tokens
    const maxTokensInput = this.module.querySelector(`#${prefix}MaxTokens`);
    if (maxTokensInput && maxTokensInput.value) {
      config.maxTokens = parseInt(maxTokensInput.value);
    }

    // Get response format
    const responseFormatSelect = this.module.querySelector(`#${prefix}ResponseFormat`);
    if (responseFormatSelect && responseFormatSelect.value) {
      config.responseFormat = responseFormatSelect.value;
    }

    // Get stop sequences
    const stopSequencesInput = this.module.querySelector(`#${prefix}StopSequences`);
    if (stopSequencesInput && stopSequencesInput.value) {
      config.stopSequences = stopSequencesInput.value.split(',').map(s => s.trim()).filter(s => s);
    }

    // Get system message
    const systemMessageInput = this.module.querySelector(`#${prefix}SystemMessage`);
    if (systemMessageInput && systemMessageInput.value) {
      config.systemMessage = systemMessageInput.value;
    }

    // Get advanced configuration
    const timeoutInput = this.module.querySelector(`#${prefix}Timeout`);
    if (timeoutInput && timeoutInput.value) {
      config.timeout = parseInt(timeoutInput.value);
    }

    const retryInput = this.module.querySelector(`#${prefix}RetryAttempts`);
    if (retryInput && retryInput.value) {
      config.retryAttempts = parseInt(retryInput.value);
    }

    const seedInput = this.module.querySelector(`#${prefix}Seed`);
    if (seedInput && seedInput.value) {
      config.seed = parseInt(seedInput.value);
    }

    const logitBiasInput = this.module.querySelector(`#${prefix}LogitBias`);
    if (logitBiasInput && logitBiasInput.value) {
      try {
        config.logitBias = JSON.parse(logitBiasInput.value);
      } catch (e) {
        console.warn('Invalid logit bias JSON:', e);
      }
    }

    // Get checkboxes
    const streamCheckbox = this.module.querySelector(`#${prefix}StreamResponse`);
    if (streamCheckbox) {
      config.stream = streamCheckbox.checked;
    }

    const logProbsCheckbox = this.module.querySelector(`#${prefix}LogProbs`);
    if (logProbsCheckbox) {
      config.logProbs = logProbsCheckbox.checked;
    }

    return config;
  }

  /**
   * Copy configuration from template to runtime
   */
  copyFromTemplate() {
    const templateConfig = this.getConfig('template');
    this.setConfig('runtime', templateConfig);

    this.module.showNotification('Template configuration copied to runtime settings', 'success');
    console.log('📋 Configuration copied from template to runtime:', templateConfig);
  }

  /**
   * Reset configuration to defaults
   */
  resetToDefaults(prefix) {
    const defaults = {
      temperature: 0.7,
      topP: 0.9,
      frequencyPenalty: 0,
      presencePenalty: 0,
      maxTokens: 1000,
      responseFormat: 'AUTO',
      stopSequences: '',
      systemMessage: '',
      timeout: 30,
      retryAttempts: 3,
      seed: '',
      logitBias: '',
      stream: false,
      logProbs: false
    };

    this.setConfig(prefix, defaults);
    this.module.showNotification(`${prefix} configuration reset to defaults`, 'info');
    console.log(`🔄 ${prefix} configuration reset to defaults`);
  }

  /**
   * Validate configuration values
   */
  validateConfig(config) {
    const errors = [];

    // Validate temperature
    if (config.temperature !== undefined) {
      if (config.temperature < 0 || config.temperature > 2) {
        errors.push('Temperature must be between 0 and 2');
      }
    }

    // Validate topP
    if (config.topP !== undefined) {
      if (config.topP < 0 || config.topP > 1) {
        errors.push('Top P must be between 0 and 1');
      }
    }

    // Validate frequency penalty
    if (config.frequencyPenalty !== undefined) {
      if (config.frequencyPenalty < -2 || config.frequencyPenalty > 2) {
        errors.push('Frequency penalty must be between -2 and 2');
      }
    }

    // Validate presence penalty
    if (config.presencePenalty !== undefined) {
      if (config.presencePenalty < -2 || config.presencePenalty > 2) {
        errors.push('Presence penalty must be between -2 and 2');
      }
    }

    // Validate max tokens
    if (config.maxTokens !== undefined) {
      if (config.maxTokens < 1 || config.maxTokens > 100000) {
        errors.push('Max tokens must be between 1 and 100,000');
      }
    }

    // Validate timeout
    if (config.timeout !== undefined) {
      if (config.timeout < 5 || config.timeout > 300) {
        errors.push('Timeout must be between 5 and 300 seconds');
      }
    }

    // Validate retry attempts
    if (config.retryAttempts !== undefined) {
      if (config.retryAttempts < 0 || config.retryAttempts > 10) {
        errors.push('Retry attempts must be between 0 and 10');
      }
    }

    return {
      isValid: errors.length === 0,
      errors: errors
    };
  }

  /**
   * Get runtime configuration with template defaults
   */
  getMergedConfig() {
    const templateConfig = this.getConfig('template');
    const runtimeConfig = this.getConfig('runtime');

    // Runtime config overrides template config
    const mergedConfig = {...templateConfig};

    // Only include non-empty runtime values
    Object.entries(runtimeConfig).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') {
        mergedConfig[key] = value;
      }
    });

    return mergedConfig;
  }

  /**
   * Export configuration as JSON
   */
  exportConfig(prefix = 'template') {
    const config = this.getConfig(prefix);
    const validation = this.validateConfig(config);

    if (!validation.isValid) {
      this.module.showNotification(`❌ Configuration validation failed:\n${validation.errors.join('\n')}`, 'error');
      return null;
    }

    const configJson = JSON.stringify(config, null, 2);

    // Create download link
    const blob = new Blob([configJson], {type: 'application/json'});
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `model-config-${prefix}-${Date.now()}.json`;
    link.click();
    URL.revokeObjectURL(url);

    this.module.showNotification('✅ Configuration exported successfully', 'success');
    return config;
  }

  /**
   * Import configuration from JSON
   */
  async importConfig(file, prefix = 'template') {
    try {
      const text = await file.text();
      const config = JSON.parse(text);

      const validation = this.validateConfig(config);
      if (!validation.isValid) {
        this.module.showNotification(`❌ Invalid configuration:\n${validation.errors.join('\n')}`, 'error');
        return false;
      }

      this.setConfig(prefix, config);
      this.module.showNotification('✅ Configuration imported successfully', 'success');
      return true;

    } catch (error) {
      console.error('❌ Failed to import configuration:', error);
      this.module.showNotification(`❌ Failed to import configuration: ${error.message}`, 'error');
      return false;
    }
  }

  /**
   * Get available presets
   */
  getAvailablePresets() {
    return Object.keys(this.presets);
  }

  /**
   * Add custom preset
   */
  addCustomPreset(name, config) {
    const validation = this.validateConfig(config);
    if (!validation.isValid) {
      throw new Error(`Invalid configuration: ${validation.errors.join(', ')}`);
    }

    this.presets[name] = {...config};
    console.log(`➕ Added custom preset: ${name}`, config);
  }

  /**
   * Remove custom preset
   */
  removeCustomPreset(name) {
    if (this.presets[name]) {
      delete this.presets[name];
      console.log(`🗑️ Removed custom preset: ${name}`);
    }
  }

  /**
   * Get configuration statistics
   */
  getStatistics() {
    const templateConfig = this.getConfig('template');
    const runtimeConfig = this.getConfig('runtime');

    return {
      templateConfigParams: Object.keys(templateConfig).length,
      runtimeConfigParams: Object.keys(runtimeConfig).length,
      hasRuntimeOverrides: Object.keys(runtimeConfig).length > 0,
      availablePresets: Object.keys(this.presets).length
    };
  }

  destroy() {
    this.presets = {};
    this.elements = {};
    console.log('🗑️ ModelConfiguration destroyed');
  }
}

class ParameterManager {
  constructor(module) {
    this.module = module;

    // Parameter storage
    this.parameters = [];
    this.parameterValues = {};

    // Parameter types and their configurations
    this.parameterTypes = {
      'string': {
        icon: '📝',
        validation: (value) => typeof value === 'string',
        defaultValue: '',
        inputType: 'text'
      },
      'number': {
        icon: '🔢',
        validation: (value) => !isNaN(value) && isFinite(value),
        defaultValue: 0,
        inputType: 'number'
      },
      'boolean': {
        icon: '✅',
        validation: (value) => typeof value === 'boolean',
        defaultValue: false,
        inputType: 'checkbox'
      },
      'email': {
        icon: '📧',
        validation: (value) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value),
        defaultValue: '',
        inputType: 'email'
      },
      'url': {
        icon: '🔗',
        validation: (value) => {
          try {
            new URL(value);
            return true;
          } catch {
            return false;
          }
        },
        defaultValue: '',
        inputType: 'url'
      },
      'date': {
        icon: '📅',
        validation: (value) => !isNaN(Date.parse(value)),
        defaultValue: new Date().toISOString().split('T')[0],
        inputType: 'date'
      },
      'textarea': {
        icon: '📄',
        validation: (value) => typeof value === 'string',
        defaultValue: '',
        inputType: 'textarea'
      },
      'select': {
        icon: '📋',
        validation: (value, options) => options && options.includes(value),
        defaultValue: '',
        inputType: 'select'
      }
    };

    // UI elements cache
    this.elements = {};

    this.initializeElements();
    this.bindEvents();
  }

  /**
   * Initialize UI elements cache
   */
  initializeElements() {
    this.elements = {
      parameterContainer: () => this.module.querySelector('#parametersContainer'),
      addParameterBtn: () => this.module.querySelector('#addParameter'),
      clearParametersBtn: () => this.module.querySelector('#clearParameters'),
      parameterCount: () => this.module.querySelector('#parameterCount'),
      bulkParameterInput: () => this.module.querySelector('#bulkParameterInput'),
      importParametersBtn: () => this.module.querySelector('#importParameters'),
      exportParametersBtn: () => this.module.querySelector('#exportParameters')
    };
  }

  /**
   * Bind parameter management events
   */
  bindEvents() {
    // Add parameter button
    this.module.bindEvent('#addParameter', 'click', () => {
      this.addParameter();
    });

    // Clear all parameters
    this.module.bindEvent('#clearParameters', 'click', () => {
      this.clearParameters();
    });

    // Import parameters
    this.module.bindEvent('#importParameters', 'click', () => {
      this.importParameters();
    });

    // Export parameters
    this.module.bindEvent('#exportParameters', 'click', () => {
      this.exportParameters();
    });

    // Bulk parameter input
    this.module.bindEvent('#bulkParameterInput', 'change', (e) => {
      this.processBulkParameters(e.target.value);
    });
  }

  /**
   * Add a new parameter
   */
  addParameter(paramConfig = null) {
    const parameter = paramConfig || {
      id: `param_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`,
      name: '',
      type: 'string',
      value: '',
      required: true,
      description: '',
      placeholder: '',
      options: [], // For select type
      validation: null,
      order: this.parameters.length
    };

    this.parameters.push(parameter);
    this.renderParameters();
    this.updateParameterCount();

    console.log('➕ Parameter added:', parameter);

    // Focus on the new parameter name input
    setTimeout(() => {
      const nameInput = this.module.querySelector(`#param_name_${parameter.id}`);
      if (nameInput) {
        nameInput.focus();
      }
    }, 100);
  }

  /**
   * Remove a parameter
   */
  removeParameter(parameterId) {
    const index = this.parameters.findIndex(p => p.id === parameterId);
    if (index > -1) {
      const parameter = this.parameters[index];
      this.parameters.splice(index, 1);
      delete this.parameterValues[parameter.name];

      this.renderParameters();
      this.updateParameterCount();

      this.module.showNotification(`🗑️ Parameter "${parameter.name || 'Unnamed'}" removed`, 'info');
      console.log('🗑️ Parameter removed:', parameter);
    }
  }

  /**
   * Update a parameter
   */
  updateParameter(parameterId, updates) {
    const parameter = this.parameters.find(p => p.id === parameterId);
    if (parameter) {
      const oldName = parameter.name;
      Object.assign(parameter, updates);

      // Update value storage if name changed
      if (oldName !== parameter.name && oldName) {
        this.parameterValues[parameter.name] = this.parameterValues[oldName];
        delete this.parameterValues[oldName];
      }

      this.renderParameters();
      console.log('🔄 Parameter updated:', parameter);
    }
  }

  /**
   * Extract parameters from template content
   */
  extractParameters(content) {
    if (!content) return;

    const regex = /\{\{([^}]+)\}\}/g;
    const extractedParams = new Set();
    let match;

    // Extract parameter names from template
    while ((match = regex.exec(content)) !== null) {
      const paramName = match[1].trim();
      extractedParams.add(paramName);
    }

    // Add missing parameters
    extractedParams.forEach(paramName => {
      if (!this.parameters.find(p => p.name === paramName)) {
        this.addParameter({
          id: `param_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`,
          name: paramName,
          type: this.inferParameterType(paramName),
          value: '',
          required: true,
          description: `Auto-extracted parameter: ${paramName}`,
          placeholder: `Enter ${paramName}...`,
          options: [],
          validation: null,
          order: this.parameters.length
        });
      }
    });

    // Remove parameters not in template
    this.parameters = this.parameters.filter(param => {
      if (extractedParams.has(param.name)) {
        return true;
      } else {
        delete this.parameterValues[param.name];
        return false;
      }
    });

    this.renderParameters();
    this.updateParameterCount();

    if (extractedParams.size > 0) {
      this.module.showNotification(`🔍 Extracted ${extractedParams.size} parameter(s) from template`, 'success');
    }

    console.log('🔍 Parameters extracted:', Array.from(extractedParams));
  }

  /**
   * Infer parameter type from name
   */
  inferParameterType(paramName) {
    const name = paramName.toLowerCase();

    if (name.includes('email')) return 'email';
    if (name.includes('url') || name.includes('link') || name.includes('website')) return 'url';
    if (name.includes('date') || name.includes('time')) return 'date';
    if (name.includes('number') || name.includes('count') || name.includes('amount') || name.includes('quantity')) return 'number';
    if (name.includes('text') || name.includes('content') || name.includes('description') || name.includes('message')) return 'textarea';
    if (name.includes('enable') || name.includes('disable') || name.includes('is') || name.includes('has')) return 'boolean';

    return 'string';
  }

  /**
   * Render parameters UI
   */
  renderParameters() {
    const container = this.elements.parameterContainer();
    if (!container) return;

    if (this.parameters.length === 0) {
      container.innerHTML = `
        <div class="no-parameters">
          <div class="no-parameters-icon">📝</div>
          <p>No parameters defined</p>
          <p class="text-muted">Parameters will be auto-extracted from your template or you can add them manually.</p>
        </div>
      `;
      return;
    }

    // Sort parameters by order
    const sortedParameters = [...this.parameters].sort((a, b) => a.order - b.order);

    container.innerHTML = sortedParameters.map(param => this.renderParameterItem(param)).join('');
    this.bindParameterEvents();
  }

  /**
   * Render individual parameter item
   */
  renderParameterItem(parameter) {
    const typeConfig = this.parameterTypes[parameter.type] || this.parameterTypes.string;
    const value = this.parameterValues[parameter.name] || parameter.value || typeConfig.defaultValue;

    return `
      <div class="parameter-item" data-param-id="${parameter.id}">
        <div class="parameter-header">
          <div class="parameter-info">
            <span class="parameter-type-icon">${typeConfig.icon}</span>
            <input type="text" 
                   id="param_name_${parameter.id}" 
                   class="parameter-name-input" 
                   value="${parameter.name || ''}" 
                   placeholder="Parameter name"
                   data-param-id="${parameter.id}"
                   data-field="name">
            <select class="parameter-type-select" 
                    data-param-id="${parameter.id}" 
                    data-field="type">
              ${Object.entries(this.parameterTypes).map(([type, config]) =>
        `<option value="${type}" ${parameter.type === type ? 'selected' : ''}>${config.icon} ${type}</option>`
    ).join('')}
            </select>
          </div>
          <div class="parameter-actions">
            <button type="button" class="btn btn-sm btn-secondary" 
                    onclick="promptManager.parameterManager.moveParameter('${parameter.id}', 'up')">↑</button>
            <button type="button" class="btn btn-sm btn-secondary" 
                    onclick="promptManager.parameterManager.moveParameter('${parameter.id}', 'down')">↓</button>
            <button type="button" class="btn btn-sm btn-danger" 
                    onclick="promptManager.parameterManager.removeParameter('${parameter.id}')">🗑️</button>
          </div>
        </div>
        
        <div class="parameter-config">
          <div class="parameter-field">
            <label class="parameter-label">Description</label>
            <input type="text" 
                   class="parameter-description-input" 
                   value="${parameter.description || ''}" 
                   placeholder="Parameter description"
                   data-param-id="${parameter.id}"
                   data-field="description">
          </div>
          
          <div class="parameter-field">
            <label class="parameter-label">Placeholder</label>
            <input type="text" 
                   class="parameter-placeholder-input" 
                   value="${parameter.placeholder || ''}" 
                   placeholder="Input placeholder text"
                   data-param-id="${parameter.id}"
                   data-field="placeholder">
          </div>
          
          ${parameter.type === 'select' ? this.renderSelectOptions(parameter) : ''}
          
          <div class="parameter-validation">
            <label>
              <input type="checkbox" 
                     ${parameter.required ? 'checked' : ''} 
                     data-param-id="${parameter.id}"
                     data-field="required"> Required
            </label>
          </div>
        </div>
        
        <div class="parameter-value">
          <label class="parameter-label">Current Value</label>
          ${this.renderParameterInput(parameter, value)}
        </div>
      </div>
    `;
  }

  /**
   * Render select options for select type parameters
   */
  renderSelectOptions(parameter) {
    const options = parameter.options || [];

    return `
      <div class="parameter-field">
        <label class="parameter-label">Options (one per line)</label>
        <textarea class="parameter-options-input" 
                  placeholder="Option 1&#10;Option 2&#10;Option 3"
                  data-param-id="${parameter.id}"
                  data-field="options">${options.join('\n')}</textarea>
      </div>
    `;
  }

  /**
   * Render parameter input based on type
   */
  renderParameterInput(parameter, value) {
    const typeConfig = this.parameterTypes[parameter.type] || this.parameterTypes.string;

    switch (parameter.type) {
      case 'textarea':
        return `
          <textarea class="parameter-value-input" 
                    placeholder="${parameter.placeholder || 'Enter value...'}"
                    data-param-name="${parameter.name}"
                    rows="3">${value}</textarea>
        `;

      case 'boolean':
        return `
          <div class="parameter-checkbox">
            <label>
              <input type="checkbox" 
                     class="parameter-value-input" 
                     data-param-name="${parameter.name}"
                     ${value ? 'checked' : ''}> 
              ${parameter.description || 'Enable this option'}
            </label>
          </div>
        `;

      case 'select':
        const options = parameter.options || [];
        return `
          <select class="parameter-value-input" data-param-name="${parameter.name}">
            <option value="">Select an option...</option>
            ${options.map(option =>
            `<option value="${option}" ${value === option ? 'selected' : ''}>${option}</option>`
        ).join('')}
          </select>
        `;

      default:
        return `
          <input type="${typeConfig.inputType}" 
                 class="parameter-value-input" 
                 value="${value}"
                 placeholder="${parameter.placeholder || 'Enter value...'}"
                 data-param-name="${parameter.name}"
                 ${parameter.required ? 'required' : ''}>
        `;
    }
  }

  /**
   * Bind parameter-specific events
   */
  bindParameterEvents() {
    const container = this.elements.parameterContainer();
    if (!container) return;

    // Parameter configuration changes
    container.addEventListener('input', (e) => {
      const target = e.target;
      const parameterId = target.dataset.paramId;
      const field = target.dataset.field;
      const paramName = target.dataset.paramName;

      if (parameterId && field) {
        // Update parameter configuration
        let value = target.value;

        if (field === 'required') {
          value = target.checked;
        } else if (field === 'options') {
          value = target.value.split('\n').map(s => s.trim()).filter(s => s);
        }

        this.updateParameter(parameterId, {[field]: value});
      } else if (paramName) {
        // Update parameter value
        let value = target.value;

        if (target.type === 'checkbox') {
          value = target.checked;
        } else if (target.type === 'number') {
          value = parseFloat(target.value) || 0;
        }

        this.parameterValues[paramName] = value;
        console.log(`📝 Parameter value updated: ${paramName} = ${value}`);
      }
    });

    // Parameter type changes
    container.addEventListener('change', (e) => {
      if (e.target.classList.contains('parameter-type-select')) {
        const parameterId = e.target.dataset.paramId;
        const newType = e.target.value;
        this.updateParameter(parameterId, {type: newType});
      }
    });
  }

  /**
   * Move parameter up or down
   */
  moveParameter(parameterId, direction) {
    const currentIndex = this.parameters.findIndex(p => p.id === parameterId);
    if (currentIndex === -1) return;

    const newIndex = direction === 'up' ? currentIndex - 1 : currentIndex + 1;

    if (newIndex >= 0 && newIndex < this.parameters.length) {
      // Swap parameters
      [this.parameters[currentIndex], this.parameters[newIndex]] =
          [this.parameters[newIndex], this.parameters[currentIndex]];

      // Update order values
      this.parameters.forEach((param, index) => {
        param.order = index;
      });

      this.renderParameters();
      console.log(`🔄 Parameter moved ${direction}:`, this.parameters[newIndex].name);
    }
  }

  /**
   * Collect all parameter values
   */
  collectParameters() {
    const collectedParams = {};

    this.parameters.forEach(parameter => {
      const input = this.getParameterInput(parameter);
      if (input) {
        let value;

        if (parameter.type === 'boolean') {
          value = input.checked;
        } else if (parameter.type === 'number') {
          value = parseFloat(input.value) || 0;
        } else {
          value = input.value;
        }

        collectedParams[parameter.name] = value;
      }
    });

    return collectedParams;
  }

  /**
   * Get required parameters that are missing values
   */
  getRequiredParameters() {
    return this.parameters.filter(param => param.required).map(param => ({
      name: param.name,
      value: this.parameterValues[param.name] || '',
      hasValue: !!(this.parameterValues[param.name] && this.parameterValues[param.name].toString().trim())
    }));
  }

  /**
   * Set parameter values programmatically
   */
  setParameters(parameters) {
    Object.entries(parameters).forEach(([name, value]) => {
      this.parameterValues[name] = value;

      // Update UI input if it exists
      const param = this.parameters.find(p => p.name === name);
      if (param) {
        const input = this.getParameterInput(param);
        if (input) {
          if (param.type === 'boolean') {
            input.checked = !!value;
          } else {
            input.value = value;
          }
        }
      }
    });

    this.updatePreview();
  }

  /**
   * Add parameter with definition
   */
  addParameterWithDefinition(definition) {
    const parameter = {
      id: `param_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`,
      name: definition.name,
      displayName: definition.displayName || definition.name,
      type: definition.type.toLowerCase(),
      value: definition.defaultValue || '',
      required: definition.required || false,
      description: definition.description || '',
      placeholder: definition.placeholder || `Enter ${definition.name}...`,
      options: definition.allowedValues || [],
      validation: definition.validation || null,
      order: this.parameters.length
    };

    this.parameters.push(parameter);
    this.renderParameters();
    this.updateParameterCount();

    return parameter;
  }

  /**
   * Get parameter input element
   */
  getParameterInput(parameter) {
    return this.module.querySelector(`#param_value_${parameter.id}`);
  }

  /**
   * Update parameter count display
   */
  updateParameterCount() {
    const countElement = this.elements.parameterCount();
    if (countElement) {
      countElement.textContent = this.parameters.length;
    }
  }

  /**
   * Clear all parameters
   */
  clearParameters() {
    this.parameters = [];
    this.parameterValues = {};
    this.renderParameters();
    this.updateParameterCount();

    this.module.showNotification('🗑️ All parameters cleared', 'info');
  }

  /**
   * Update preview when parameters change
   */
  updatePreview() {
    // Trigger preview update in the main module
    if (this.module.updatePreview) {
      this.module.updatePreview();
    }
  }

  /**
   * Validate all parameters
   */
  validateAllParameters() {
    const errors = [];

    this.parameters.forEach(parameter => {
      const value = this.parameterValues[parameter.name];

      // Check required parameters
      if (parameter.required && (!value || value.toString().trim() === '')) {
        errors.push(`${parameter.displayName || parameter.name} is required`);
        return;
      }

      // Type validation
      if (value && value.toString().trim() !== '') {
        const typeConfig = this.parameterTypes[parameter.type];
        if (typeConfig && typeConfig.validation) {
          const isValid = parameter.type === 'select'
              ? typeConfig.validation(value, parameter.options)
              : typeConfig.validation(value);

          if (!isValid) {
            errors.push(`${parameter.displayName || parameter.name} has an invalid ${parameter.type} value`);
          }
        }
      }

      // Custom validation
      if (parameter.validation && value) {
        try {
          const validationResult = parameter.validation(value);
          if (!validationResult) {
            errors.push(`${parameter.displayName || parameter.name} failed custom validation`);
          }
        } catch (error) {
          errors.push(`${parameter.displayName || parameter.name} validation error: ${error.message}`);
        }
      }
    });

    return {
      valid: errors.length === 0,
      errors
    };
  }

  /**
   * Get parameter suggestions based on history
   */
  getParameterSuggestions(parameters, templateName) {
    // This would analyze parameter usage patterns and suggest improvements
    const suggestions = [];

    // Check for common parameter naming patterns
    Object.keys(parameters).forEach(paramName => {
      if (paramName.length < 3) {
        suggestions.push(`Consider using a more descriptive name for parameter '${paramName}'`);
      }
    });

    // Check for empty values
    const emptyParams = Object.entries(parameters)
        .filter(([key, value]) => !value || value.toString().trim() === '')
        .map(([key]) => key);

    if (emptyParams.length > 0) {
      suggestions.push(`Consider providing values for: ${emptyParams.join(', ')}`);
    }

    return suggestions;
  }

  /**
   * Categorize parameters by type
   */
  categorizeParameters(parameters) {
    const categories = {};

    Object.entries(parameters).forEach(([name, value]) => {
      const param = this.parameters.find(p => p.name === name);
      const type = param ? param.type : 'string';

      if (!categories[type]) {
        categories[type] = [];
      }

      categories[type].push({name, value});
    });

    return categories;
  }

  /**
   * Export parameters to JSON
   */
  exportParameters() {
    const exportData = {
      parameters: this.parameters.map(param => ({
        name: param.name,
        displayName: param.displayName,
        type: param.type,
        required: param.required,
        description: param.description,
        defaultValue: param.value,
        options: param.options
      })),
      values: this.parameterValues,
      exportedAt: new Date().toISOString()
    };

    const blob = new Blob([JSON.stringify(exportData, null, 2)], {type: 'application/json'});
    const url = URL.createObjectURL(blob);

    const a = document.createElement('a');
    a.href = url;
    a.download = `parameters_${Date.now()}.json`;
    a.click();

    URL.revokeObjectURL(url);

    this.module.showNotification('📥 Parameters exported successfully', 'success');
  }

  /**
   * Import parameters from JSON
   */
  importParameters() {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = '.json';

    input.onchange = (e) => {
      const file = e.target.files[0];
      if (!file) return;

      const reader = new FileReader();
      reader.onload = (e) => {
        try {
          const importData = JSON.parse(e.target.result);

          if (importData.parameters) {
            this.parameters = importData.parameters.map(param => ({
              ...param,
              id: `param_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`,
              order: this.parameters.length
            }));
          }

          if (importData.values) {
            this.parameterValues = {...importData.values};
          }

          this.renderParameters();
          this.updateParameterCount();

          this.module.showNotification('📤 Parameters imported successfully', 'success');

        } catch (error) {
          this.module.showNotification(`❌ Failed to import parameters: ${error.message}`, 'error');
        }
      };

      reader.readAsText(file);
    };

    input.click();
  }

  /**
   * Process bulk parameter input
   */
  processBulkParameters(text) {
    if (!text.trim()) return;

    const lines = text.split('\n').map(line => line.trim()).filter(line => line);

    lines.forEach(line => {
      const [name, type = 'string', description = ''] = line.split(',').map(s => s.trim());

      if (name && !this.parameters.find(p => p.name === name)) {
        this.addParameter({
          id: `param_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`,
          name,
          type: this.parameterTypes[type] ? type : 'string',
          value: '',
          required: true,
          description,
          placeholder: `Enter ${name}...`,
          options: [],
          validation: null,
          order: this.parameters.length
        });
      }
    });

    this.module.showNotification(`✅ Added ${lines.length} parameter(s) from bulk input`, 'success');
  }

  // ===============================================
  // Parameter Testing and Preset Features
  // ===============================================

  /**
   * Initialize parameter testing features
   */
  initializeParameterTesting() {
    this.parameterPresets = new Map();
    this.parameterTestHistory = [];
    this.savedParameterCombinations = new Map();

    this.loadParameterPresets();
    this.loadParameterTestHistory();
    this.bindParameterTestingEvents();
  }

  /**
   * Create parameter preset from current values
   */
  saveAsPreset(presetName, description = '') {
    if (!presetName.trim()) {
      this.module.showNotification('Preset name cannot be empty', 'warning');
      return;
    }

    const currentValues = this.collectParameters();

    if (Object.keys(currentValues).length === 0) {
      this.module.showNotification('No parameters available to save as preset', 'warning');
      return;
    }

    const preset = {
      name: presetName,
      description: description,
      parameters: {...currentValues},
      createdAt: new Date().toISOString(),
      usageCount: 0,
      templateName: this.module.querySelector('#templateName')?.value || 'Custom'
    };

    this.parameterPresets.set(presetName, preset);
    this.saveParameterPresets();
    this.renderParameterPresets();

    this.module.showNotification(`📋 Parameter preset "${presetName}" saved`, 'success');
  }

  /**
   * Load parameter preset
   */
  loadPreset(presetName) {
    const preset = this.parameterPresets.get(presetName);

    if (!preset) {
      this.module.showNotification('Preset does not exist', 'error');
      return;
    }

    // Update usage count
    preset.usageCount++;
    preset.lastUsed = new Date().toISOString();

    // Load parameters
    this.setParameters(preset.parameters);

    // Save updated preset
    this.saveParameterPresets();
    this.renderParameterPresets();

    // Add to test history
    this.addToParameterTestHistory({
      action: 'preset_loaded',
      presetName: presetName,
      parameters: preset.parameters,
      timestamp: new Date().toISOString()
    });

    this.module.showNotification(`✅ Preset "${presetName}" loaded`, 'success');
  }

  /**
   * Delete parameter preset
   */
  deletePreset(presetName) {
    if (!this.parameterPresets.has(presetName)) {
      this.module.showNotification('Preset does not exist', 'error');
      return;
    }

    if (confirm('Are you sure you want to delete preset "' + presetName + '"?')) {
      this.parameterPresets.delete(presetName);
      this.saveParameterPresets();
      this.renderParameterPresets();

      this.module.showNotification(`🗑️ Preset "${presetName}" deleted`, 'info');
    }
  }

  /**
   * Render parameter presets UI
   */
  renderParameterPresets() {
    const presetsContainer = this.module.querySelector('#parameterPresets');
    if (!presetsContainer) return;

    if (this.parameterPresets.size === 0) {
      presetsContainer.innerHTML = `
        <div class="presets-empty">
          <div class="presets-empty-icon">📋</div>
          <p>No parameter presets</p>
          <p class="text-muted">Fill in parameters and click "Save Preset" to create</p>
        </div>
      `;
      return;
    }

    const presets = Array.from(this.parameterPresets.values())
        .sort((a, b) => new Date(b.lastUsed || b.createdAt) - new Date(a.lastUsed || a.createdAt));

    const presetsHTML = `
      <div class="parameter-presets">
        <div class="presets-header">
          <h4>📋 Parameter Presets</h4>
          <button class="btn btn-primary btn-small" onclick="promptManager.parameterManager.showCreatePresetModal()">
            ➕ New Preset
          </button>
        </div>
        
        <div class="presets-list">
          ${presets.map(preset => this.renderPresetCard(preset)).join('')}
        </div>
      </div>
    `;

    presetsContainer.innerHTML = presetsHTML;
  }

  /**
   * Render individual preset card
   */
  renderPresetCard(preset) {
    const paramCount = Object.keys(preset.parameters).length;
    const timeAgo = this.getTimeAgo(preset.lastUsed || preset.createdAt);

    return `
      <div class="preset-card" data-preset="${preset.name}">
        <div class="preset-header">
          <h5 class="preset-name">${preset.name}</h5>
          <div class="preset-actions">
            <button class="btn btn-small" onclick="promptManager.parameterManager.loadPreset('${preset.name}')" title="Load Preset">
              ⚡
            </button>
            <button class="btn btn-small" onclick="promptManager.parameterManager.duplicatePreset('${preset.name}')" title="Duplicate Preset">
              📋
            </button>
            <button class="btn btn-small btn-danger" onclick="promptManager.parameterManager.deletePreset('${preset.name}')" title="Delete Preset">
              🗑️
            </button>
          </div>
        </div>
        
        <div class="preset-content">
          <div class="preset-description">
            ${preset.description || 'No description'}
          </div>
          
          <div class="preset-meta">
            <div class="preset-stat">
              <span class="stat-label">Params:</span>
              <span class="stat-value">${paramCount} items</span>
            </div>
            <div class="preset-stat">
              <span class="stat-label">Usage:</span>
              <span class="stat-value">${preset.usageCount} times</span>
            </div>
            <div class="preset-stat">
              <span class="stat-label">Template:</span>
              <span class="stat-value">${preset.templateName}</span>
            </div>
            <div class="preset-stat">
              <span class="stat-label">Updated:</span>
              <span class="stat-value">${timeAgo}</span>
            </div>
          </div>
          
          <div class="preset-parameters">
            ${this.renderPresetParameters(preset.parameters)}
          </div>
        </div>
      </div>
    `;
  }

  /**
   * Render preset parameters preview
   */
  renderPresetParameters(parameters) {
    const entries = Object.entries(parameters).slice(0, 3);
    const remaining = Math.max(0, Object.keys(parameters).length - 3);

    return `
      <div class="preset-params-preview">
        ${entries.map(([key, value]) => `
          <span class="param-preview" title="${key}: ${value}">
            ${key}: ${String(value).substring(0, 20)}${String(value).length > 20 ? '...' : ''}
          </span>
        `).join('')}
        ${remaining > 0 ? `<span class="param-more">+${remaining} more</span>` : ''}
      </div>
    `;
  }

  /**
   * Show create preset modal
   */
  showCreatePresetModal() {
    const currentParams = this.collectParameters();

    if (Object.keys(currentParams).length === 0) {
      this.module.showNotification('No parameters available to save as preset', 'warning');
      return;
    }

    const modal = this.createModal('Create Parameter Preset', `
      <form id="createPresetForm">
        <div class="form-group">
          <label for="presetName">Preset Name *</label>
          <input type="text" id="presetName" class="form-control" required 
                 placeholder="For example: Test Dataset 1" maxlength="50">
        </div>
        
        <div class="form-group">
          <label for="presetDescription">Description</label>
          <textarea id="presetDescription" class="form-control" rows="3" 
                    placeholder="Describe the purpose of this preset..."></textarea>
        </div>
        
        <div class="form-group">
          <label>Current Parameters Preview:</label>
          <div class="current-params-preview">
            ${Object.entries(currentParams).map(([key, value]) => `
              <div class="param-item">
                <strong>${key}:</strong> ${String(value).substring(0, 50)}${String(value).length > 50 ? '...' : ''}
              </div>
            `).join('')}
          </div>
        </div>
        
        <div class="modal-actions">
          <button type="button" class="btn btn-secondary" onclick="this.closest('.modal').remove()">
            Cancel
          </button>
          <button type="submit" class="btn btn-primary">
            💾 Save Preset
          </button>
        </div>
      </form>
    `);

    // Bind form submission
    modal.querySelector('#createPresetForm').onsubmit = (e) => {
      e.preventDefault();

      const name = modal.querySelector('#presetName').value.trim();
      const description = modal.querySelector('#presetDescription').value.trim();

      if (!name) {
        this.module.showNotification('Preset name cannot be empty', 'warning');
        return;
      }

      if (this.parameterPresets.has(name)) {
        if (!confirm('Preset "' + name + '" already exists, do you want to overwrite?')) {
          return;
        }
      }

      this.saveAsPreset(name, description);
      modal.remove();
    };

    document.body.appendChild(modal);
    modal.querySelector('#presetName').focus();
  }

  /**
   * Duplicate preset
   */
  duplicatePreset(presetName) {
    const preset = this.parameterPresets.get(presetName);
    if (!preset) return;

    const newName = `${presetName} (Copy)`;
    let counter = 1;
    let finalName = newName;

    while (this.parameterPresets.has(finalName)) {
      finalName = `${presetName} (Copy${counter})`;
      counter++;
    }

    const duplicatedPreset = {
      ...preset,
      name: finalName,
      createdAt: new Date().toISOString(),
      usageCount: 0,
      lastUsed: undefined
    };

    this.parameterPresets.set(finalName, duplicatedPreset);
    this.saveParameterPresets();
    this.renderParameterPresets();

    this.module.showNotification(`📋 Preset duplicated as "${finalName}"`, 'success');
  }

  /**
   * Add to parameter test history
   */
  addToParameterTestHistory(entry) {
    this.parameterTestHistory.unshift({
      id: `test_${Date.now()}`,
      ...entry
    });

    // Keep only last 50 entries
    if (this.parameterTestHistory.length > 50) {
      this.parameterTestHistory.splice(50);
    }

    this.saveParameterTestHistory();
  }

  /**
   * Render parameter test history
   */
  renderParameterTestHistory() {
    const historyContainer = this.module.querySelector('#parameterTestHistory');
    if (!historyContainer) return;

    if (this.parameterTestHistory.length === 0) {
      historyContainer.innerHTML = `
        <div class="history-empty">
          <div class="history-empty-icon">📝</div>
          <p>No test history</p>
        </div>
      `;
      return;
    }

    const recent = this.parameterTestHistory.slice(0, 10);

    const historyHTML = `
      <div class="parameter-test-history">
        <div class="history-header">
          <h4>📝 Test History</h4>
          <button class="btn btn-secondary btn-small" onclick="promptManager.parameterManager.clearTestHistory()">
            🗑️ Clear
          </button>
        </div>
        
        <div class="history-timeline">
          ${recent.map(entry => this.renderHistoryEntry(entry)).join('')}
        </div>
        
        ${this.parameterTestHistory.length > 10 ? `
          <div class="history-footer">
            <button class="btn btn-secondary btn-small" onclick="promptManager.parameterManager.showFullHistory()">
              View all ${this.parameterTestHistory.length} records
            </button>
          </div>
        ` : ''}
      </div>
    `;

    historyContainer.innerHTML = historyHTML;
  }

  /**
   * Render history entry
   */
  renderHistoryEntry(entry) {
    const timeAgo = this.getTimeAgo(entry.timestamp);
    const actionIcons = {
      'preset_loaded': '⚡',
      'parameters_validated': '✅',
      'execution_started': '🚀',
      'execution_completed': '✅',
      'execution_failed': '❌'
    };

    return `
      <div class="history-entry" data-entry-id="${entry.id}">
        <div class="history-icon">
          ${actionIcons[entry.action] || '📝'}
        </div>
        <div class="history-content">
          <div class="history-action">
            ${this.getActionDescription(entry)}
          </div>
          <div class="history-time">${timeAgo}</div>
          ${entry.parameters ? `
            <div class="history-params">
              ${Object.keys(entry.parameters).length} parameters
            </div>
          ` : ''}
        </div>
        <div class="history-actions">
          <button class="btn btn-small" onclick="promptManager.parameterManager.replayHistoryEntry('${entry.id}')" title="Replay">
            ��
          </button>
        </div>
      </div>
    `;
  }

  /**
   * Get action description
   */
  getActionDescription(entry) {
    const descriptions = {
      'preset_loaded': `Loading preset: ${entry.presetName}`,
      'parameters_validated': 'Parameters validated',
      'execution_started': 'Execution started',
      'execution_completed': 'Execution completed',
      'execution_failed': `Execution failed: ${entry.error}`
    };

    return descriptions[entry.action] || entry.action;
  }

  /**
   * Replay history entry
   */
  replayHistoryEntry(entryId) {
    const entry = this.parameterTestHistory.find(e => e.id === entryId);
    if (!entry || !entry.parameters) {
      this.module.showNotification('Unable to replay history entry', 'error');
      return;
    }

    this.setParameters(entry.parameters);
    this.module.showNotification(`🔄 History entry replayed: ${this.getActionDescription(entry)}`, 'success');
  }

  /**
   * Clear test history
   */
  clearTestHistory() {
    if (this.parameterTestHistory.length === 0) {
      this.module.showNotification('Test history is already empty', 'info');
      return;
    }

    if (confirm('Are you sure you want to clear all test history?')) {
      this.parameterTestHistory = [];
      this.saveParameterTestHistory();
      this.renderParameterTestHistory();

      this.module.showNotification('🗑️ Test history cleared', 'info');
    }
  }

  /**
   * Enhanced parameter validation with suggestions
   */
  validateParametersWithSuggestions() {
    const validation = this.validateAllParameters();
    const suggestions = this.generateParameterSuggestions();

    return {
      ...validation,
      suggestions
    };
  }

  /**
   * Generate parameter improvement suggestions
   */
  generateParameterSuggestions() {
    const suggestions = [];
    const currentValues = this.collectParameters();

    // Check for common issues
    Object.entries(currentValues).forEach(([key, value]) => {
      const param = this.parameters.find(p => p.name === key);

      // Empty required parameters
      if (param?.required && (!value || value.toString().trim() === '')) {
        suggestions.push({
          type: 'error',
          parameter: key,
          message: `Required parameter "${key}" is empty`,
          suggestion: 'Please provide a valid value',
          action: () => this.focusParameter(key)
        });
      }

      // Value too short for text types
      if (value && typeof value === 'string' && value.length < 3 && param?.type === 'textarea') {
        suggestions.push({
          type: 'warning',
          parameter: key,
          message: `Parameter "${key}" content is too short`,
          suggestion: 'Consider providing more detailed content for better results',
          action: () => this.focusParameter(key)
        });
      }

      // URL validation
      if (param?.type === 'url' && value) {
        try {
          new URL(value);
        } catch {
          suggestions.push({
            type: 'error',
            parameter: key,
            message: `Parameter "${key}" is not a valid URL`,
            suggestion: 'Please check if the URL format is correct',
            action: () => this.focusParameter(key)
          });
        }
      }

      // Email validation
      if (param?.type === 'email' && value && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)) {
        suggestions.push({
          type: 'error',
          parameter: key,
          message: `Parameter "${key}" is not a valid email address`,
          suggestion: 'Please check if the email format is correct',
          action: () => this.focusParameter(key)
        });
      }
    });

    return suggestions;
  }

  /**
   * Focus on specific parameter
   */
  focusParameter(parameterName) {
    const param = this.parameters.find(p => p.name === parameterName);
    if (param) {
      const input = this.getParameterInput(param);
      if (input) {
        input.focus();
        input.scrollIntoView({behavior: 'smooth', block: 'center'});
      }
    }
  }

  /**
   * Save parameter presets to localStorage
   */
  saveParameterPresets() {
    const presetsData = Array.from(this.parameterPresets.entries());
    localStorage.setItem('parameterPresets', JSON.stringify(presetsData));
  }

  /**
   * Load parameter presets from localStorage
   */
  loadParameterPresets() {
    try {
      const saved = localStorage.getItem('parameterPresets');
      if (saved) {
        const presetsData = JSON.parse(saved);
        this.parameterPresets = new Map(presetsData);
      }
    } catch (error) {
      console.warn('Failed to load parameter presets:', error);
      this.parameterPresets = new Map();
    }
  }

  /**
   * Save parameter test history to localStorage
   */
  saveParameterTestHistory() {
    localStorage.setItem('parameterTestHistory', JSON.stringify(this.parameterTestHistory));
  }

  /**
   * Load parameter test history from localStorage
   */
  loadParameterTestHistory() {
    try {
      const saved = localStorage.getItem('parameterTestHistory');
      if (saved) {
        this.parameterTestHistory = JSON.parse(saved);
      }
    } catch (error) {
      console.warn('Failed to load parameter test history:', error);
      this.parameterTestHistory = [];
    }
  }

  /**
   * Bind parameter testing events
   */
  bindParameterTestingEvents() {
    // Initialize testing features when module loads
    setTimeout(() => {
      this.renderParameterPresets();
      this.renderParameterTestHistory();
    }, 100);
  }

  /**
   * Create modal helper
   */
  createModal(title, content) {
    const modal = document.createElement('div');
    modal.className = 'modal modal-overlay';
    modal.innerHTML = `
      <div class="modal-dialog">
        <div class="modal-content">
          <div class="modal-header">
            <h4 class="modal-title">${title}</h4>
            <button type="button" class="btn-close" onclick="this.closest('.modal').remove()">&times;</button>
          </div>
          <div class="modal-body">
            ${content}
          </div>
        </div>
      </div>
    `;

    return modal;
  }

  /**
   * Get time ago helper
   */
  getTimeAgo(dateString) {
    const now = new Date();
    const date = new Date(dateString);
    const diffMs = now - date;
    const diffMins = Math.floor(diffMs / 60000);
    const diffHours = Math.floor(diffMs / 3600000);
    const diffDays = Math.floor(diffMs / 86400000);

    if (diffMins < 1) return 'just now';
    if (diffMins < 60) return `${diffMins} minutes ago`;
    if (diffHours < 24) return `${diffHours} hours ago`;
    if (diffDays < 7) return `${diffDays} days ago`;

    return date.toLocaleDateString();
  }

  /**
   * Validate all parameters
   */
  validateParameters() {
    const errors = [];

    this.parameters.forEach(param => {
      if (!param.name) {
        errors.push(`Parameter ${param.id} is missing a name`);
        return;
      }

      const value = this.parameterValues[param.name];

      if (param.required && (value === undefined || value === null || value === '')) {
        errors.push(`Required parameter "${param.name}" is missing`);
      }

      if (value !== undefined && value !== null && value !== '') {
        const typeConfig = this.parameterTypes[param.type];
        if (typeConfig && !typeConfig.validation(value, param.options)) {
          errors.push(`Invalid value for parameter "${param.name}": expected ${param.type}`);
        }
      }
    });

    return {
      isValid: errors.length === 0,
      errors: errors
    };
  }

  /**
   * Get parameter statistics
   */
  getStatistics() {
    const typeCount = {};
    this.parameters.forEach(param => {
      typeCount[param.type] = (typeCount[param.type] || 0) + 1;
    });

    return {
      totalParameters: this.parameters.length,
      requiredParameters: this.parameters.filter(p => p.required).length,
      filledParameters: Object.keys(this.parameterValues).length,
      typeDistribution: typeCount
    };
  }

  destroy() {
    this.parameters = [];
    this.parameterValues = {};
    this.elements = {};
    console.log('🗑️ ParameterManager destroyed');
  }
}

// Export for ES6 modules
if (typeof module !== 'undefined' && module.exports) {
  module.exports = PromptManagerModule;
}

// Global assignment for legacy compatibility  
window.PromptManagerModule = PromptManagerModule; 
