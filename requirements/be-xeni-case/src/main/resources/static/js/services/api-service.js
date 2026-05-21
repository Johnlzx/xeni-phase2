/**
 * ApiService - Unified API client with advanced features
 * Extracted and enhanced from legacy prompt-management.js
 */
class ApiService {
  constructor(config = {}) {
    // For API calls, don't use UI baseUrl - call backend directly
    this.baseUrl = config.apiBaseUrl || '';
    this.timeout = config.timeout || 30000;
    this.retryConfig = {
      attempts: config.retryAttempts || 3,
      delay: config.retryDelay || 1000,
      backoff: config.retryBackoff || 2,
      ...config.retry
    };

    // Request/Response interceptors
    this.requestInterceptors = [];
    this.responseInterceptors = [];
    this.errorInterceptors = [];

    // Development mode with mock responses
    this.developmentMode = config.developmentMode || false;
    this.mockEnabled = config.mockEnabled || false;

    // Performance tracking
    this.requestMetrics = new Map();

    console.log('🌐 ApiService initialized', {
      baseUrl: this.baseUrl,
      timeout: this.timeout,
      retryAttempts: this.retryConfig.attempts,
      developmentMode: this.developmentMode
    });
  }

  /**
   * Main request method with retry logic and interceptors
   * @param {string} method - HTTP method
   * @param {string} endpoint - API endpoint
   * @param {*} data - Request data
   * @param {Object} options - Request options
   * @returns {Promise<*>} Response data
   */
  async request(method, endpoint, data = null, options = {}) {
    const requestId = `req_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`;
    const startTime = performance.now();

    // Build request configuration
    const config = {
      method: method.toUpperCase(),
      url: this.buildUrl(endpoint),
      data,
      headers: {
        'Accept': 'application/json',
        ...options.headers
      },
      timeout: options.timeout || this.timeout,
      moduleId: options.moduleId,
      requestId,
      ...options
    };

    // Set content type for JSON data
    if (data && !(data instanceof FormData)) {
      config.headers['Content-Type'] = 'application/json';
    }

    // Add authentication headers if authService is available
    if (window.authService && !options.skipAuth) {
      config.headers = window.authService.addWorkspaceHeader(config.headers);
    }

    console.log(`📤 API Request [${requestId}]:`, {
      method: config.method,
      url: config.url,
      moduleId: config.moduleId,
      hasData: !!data,
      dataType: data instanceof FormData ? 'FormData' : typeof data
    });

    // Apply request interceptors
    const processedConfig = await this.applyRequestInterceptors(config);

    // Execute request with retry logic
    try {
      const response = await this.executeWithRetry(processedConfig);

      // Record metrics
      const duration = performance.now() - startTime;
      this.recordMetrics(requestId, config.method, endpoint, duration, true);

      // Apply response interceptors
      const processedResponse = await this.applyResponseInterceptors(response, processedConfig);

      console.log(`📥 API Response [${requestId}]:`, {
        status: 'success',
        duration: Math.round(duration),
        size: JSON.stringify(processedResponse).length
      });

      return processedResponse;

    } catch (error) {
      const duration = performance.now() - startTime;
      this.recordMetrics(requestId, config.method, endpoint, duration, false);

      console.error(`❌ API Error [${requestId}]:`, {
        error: error.message,
        duration: Math.round(duration),
        url: config.url
      });

      // Apply error interceptors
      const processedError = await this.applyErrorInterceptors(error, processedConfig);
      throw processedError;
    }
  }

  /**
   * Build full URL from endpoint
   * @param {string} endpoint - API endpoint
   * @returns {string} Full URL
   */
  buildUrl(endpoint) {
    const url = endpoint.startsWith('http') ? endpoint : `${this.baseUrl}${endpoint}`;
    return url;
  }

  /**
   * Execute request with retry logic
   * @param {Object} config - Request configuration
   * @returns {Promise<*>} Response data
   */
  async executeWithRetry(config) {
    let lastError;
    let delay = this.retryConfig.delay;

    for (let attempt = 1; attempt <= this.retryConfig.attempts; attempt++) {
      try {
        // Check if we should use mock response
        if (this.shouldUseMock(config)) {
          return await this.getMockResponse(config);
        }

        // Execute real request
        return await this.executeRequest(config);

      } catch (error) {
        lastError = error;

        console.warn(`🔄 Request failed, attempt ${attempt}/${this.retryConfig.attempts}:`, {
          url: config.url,
          error: error.message,
          willRetry: attempt < this.retryConfig.attempts
        });

        // Don't retry on certain errors
        if (!this.shouldRetry(error) || attempt === this.retryConfig.attempts) {
          break;
        }

        // Wait before next attempt
        await this.sleep(delay);
        delay *= this.retryConfig.backoff;
      }
    }

    throw lastError;
  }

  /**
   * Execute actual HTTP request
   * @param {Object} config - Request configuration
   * @returns {Promise<*>} Response data
   */
  async executeRequest(config) {
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), config.timeout);

    try {
      const fetchConfig = {
        method: config.method,
        headers: config.headers,
        signal: controller.signal
      };

      // Add body for non-GET requests
      if (config.data && config.method !== 'GET') {
        if (config.data instanceof FormData) {
          fetchConfig.body = config.data;
          // Remove Content-Type header for FormData (browser sets it with boundary)
          delete fetchConfig.headers['Content-Type'];
        } else {
          fetchConfig.body = JSON.stringify(config.data);
        }
      }

      const response = await fetch(config.url, fetchConfig);

      clearTimeout(timeoutId);

      // Handle HTTP errors
      if (!response.ok) {
        const error = new ApiError(
            `HTTP ${response.status}: ${response.statusText}`,
            response.status,
            config.url,
            config.method
        );

        // Handle authentication errors
        if (window.authService) {
          window.authService.handleAuthError(error);
        }

        throw error;
      }

      // Parse response
      const contentType = response.headers.get('content-type');
      if (contentType && contentType.includes('application/json')) {
        return await response.json();
      } else {
        return await response.text();
      }

    } finally {
      clearTimeout(timeoutId);
    }
  }

  /**
   * Check if request should be retried
   * @param {Error} error - Request error
   * @returns {boolean} Should retry
   */
  shouldRetry(error) {
    // Don't retry client errors (4xx)
    if (error.status >= 400 && error.status < 500) {
      return false;
    }

    // Retry network errors and server errors (5xx)
    return error.status >= 500 || error.name === 'AbortError' || error.code === 'NETWORK_ERROR';
  }

  /**
   * Check if mock response should be used
   * @param {Object} config - Request configuration
   * @returns {boolean} Should use mock
   */
  shouldUseMock(config) {
    return this.mockEnabled || (this.developmentMode && Math.random() < 0.3); // 30% chance in dev mode
  }

  /**
   * Get mock response for development/testing
   * @param {Object} config - Request configuration
   * @returns {Promise<*>} Mock response
   */
  async getMockResponse(config) {
    // Simulate network delay
    await this.sleep(100 + Math.random() * 200);

    const endpoint = config.url.replace(this.baseUrl, '');
    const method = config.method;
    const data = config.data;

    console.log(`🎭 Using mock response for: ${method} ${endpoint}`);

    // Route to appropriate mock response
    if (endpoint.includes('/prompts')) {
      return this.getPromptMockResponse(endpoint, method, data);
    } else if (endpoint.includes('/profile-schemas')) {
      return this.getSchemaMockResponse(endpoint, method, data);
    } else if (endpoint.includes('/cases') && endpoint.includes('/profile')) {
      return this.getCaseProfileMockResponse(endpoint, method, data);
    } else if (endpoint.includes('/templates')) {
      return this.getTemplateMockResponse(endpoint, method, data);
    } else if (endpoint.includes('/legal-rules')) {
      return this.getLegalRuleMockResponse(endpoint, method, data);
    }

    // Default mock response
    return {
      success: true,
      message: 'Mock operation completed',
      data: {mockResponse: true, endpoint, method},
      timestamp: new Date().toISOString()
    };
  }

  /**
   * Get mock response for prompt endpoints
   * @param {string} endpoint - API endpoint
   * @param {string} method - HTTP method
   * @param {*} data - Request data
   * @returns {Object} Mock response
   */
  getPromptMockResponse(endpoint, method, data) {
    if (endpoint.includes('/execute')) {
      return {
        success: true,
        data: {
          executionId: 'exec_' + Date.now(),
          result: `Mock execution result for: ${data?.templateName || 'Custom Template'}`,
          performanceMetrics: {
            duration: Math.floor(Math.random() * 1000) + 500,
            tokenUsage: Math.floor(Math.random() * 100) + 50
          }
        }
      };
    }

    if (endpoint.includes('/preview')) {
      return {
        success: true,
        data: {
          renderedPrompt: `Rendered prompt with parameters: ${JSON.stringify(data?.parameters || {}, null, 2)}`
        }
      };
    }

    return {success: true, message: 'Prompt operation completed'};
  }

  /**
   * Get mock response for schema endpoints
   * @param {string} endpoint - API endpoint
   * @param {string} method - HTTP method
   * @param {*} data - Request data
   * @returns {Object} Mock response
   */
  getSchemaMockResponse(endpoint, method, data) {
    const mockSchemas = [
      {
        id: 'schema_001',
        name: 'Skilled Worker Visa',
        visaType: 'SKILLED_WORKER',
        description: 'Schema for skilled worker visa applications',
        isActive: true,
        fieldCount: 25,
        schemaVersion: '1.0',
        createdAt: '2024-01-15T10:00:00Z'
      },
      {
        id: 'schema_002',
        name: 'Student Visa',
        visaType: 'STUDENT',
        description: 'Schema for student visa applications',
        isActive: true,
        fieldCount: 18,
        schemaVersion: '1.2',
        createdAt: '2024-01-20T14:00:00Z'
      }
    ];

    if (method === 'GET' && !endpoint.includes('/')) {
      return {
        content: mockSchemas,
        totalPages: 1,
        totalElements: mockSchemas.length,
        size: 10,
        number: 0
      };
    }

    if (method === 'POST') {
      return {
        ...data,
        id: 'schema_' + Date.now(),
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString()
      };
    }

    return {success: true, message: 'Schema operation completed'};
  }

  /**
   * Get mock response for legal rule endpoints
   * @param {string} endpoint - API endpoint
   * @param {string} method - HTTP method
   * @param {*} data - Request data
   * @returns {Object} Mock response
   */
  getLegalRuleMockResponse(endpoint, method, data) {
    // Handle different legal rule endpoints
    if (endpoint.includes('/statistics')) {
      return {
        success: true,
        data: {
          total: 42,
          active: 38,
          critical: 8,
          countries: 15,
          byCategory: {
            'DOCUMENT_REQUIREMENTS': 12,
            'ELIGIBILITY_CRITERIA': 8,
            'VALIDITY_PERIODS': 6,
            'FINANCIAL_REQUIREMENTS': 5,
            'PROCESSING_RULES': 7,
            'COMPLIANCE_RULES': 4
          },
          bySeverity: {
            'CRITICAL': 8,
            'HIGH': 12,
            'MEDIUM': 15,
            'LOW': 5,
            'INFO': 2
          }
        }
      };
    }

    if (endpoint.includes('/validate')) {
      return {
        success: true,
        data: [
          {
            ruleId: 'rule_001',
            ruleTitle: 'Passport Validity Check',
            isValid: Math.random() > 0.3,
            message: Math.random() > 0.3 ? 'Validation passed' : 'Passport expires within 6 months',
            extractedValue: '2025-12-31',
            fieldPath: 'passport.expiryDate',
            severity: 'CRITICAL'
          }
        ]
      };
    }

    // Handle CRUD operations
    if (method === 'GET' && endpoint === '/legal-rules') {
      // Return list of legal rules - simplified for development
      return {
        success: true,
        data: this.generateMockLegalRules()
      };
    }

    if (method === 'POST' && endpoint === '/legal-rules') {
      // Create new rule
      return {
        success: true,
        data: {
          id: 'rule_' + Date.now(),
          ...data,
          createdAt: new Date().toISOString(),
          updatedAt: new Date().toISOString()
        }
      };
    }

    if (method === 'PUT' && endpoint.includes('/legal-rules/')) {
      // Update existing rule
      return {
        success: true,
        data: {
          id: endpoint.split('/').pop(),
          ...data,
          updatedAt: new Date().toISOString()
        }
      };
    }

    if (method === 'DELETE' && endpoint.includes('/legal-rules/')) {
      // Delete rule
      return {
        success: true,
        message: 'Legal rule deleted successfully'
      };
    }

    // Default fallback
    return {
      success: true,
      data: {mockResponse: true, endpoint, method}
    };
  }

  /**
   * Generate mock legal rules data
   */
  generateMockLegalRules() {
    const categories = ['DOCUMENT_REQUIREMENTS', 'ELIGIBILITY_CRITERIA', 'VALIDITY_PERIODS', 'FINANCIAL_REQUIREMENTS', 'PROCESSING_RULES', 'COMPLIANCE_RULES'];
    const severities = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFO'];
    const countries = ['US', 'CA', 'UK', 'AU', 'DE', 'FR', 'ES', 'IT'];
    const visaTypes = ['TOURIST_VISA', 'BUSINESS_VISA', 'WORK_PERMIT', 'STUDENT_VISA', 'FAMILY_REUNION'];

    const rules = [];

    for (let i = 1; i <= 12; i++) {
      const rule = {
        id: `rule_${String(i).padStart(3, '0')}`,
        ruleTitle: `Legal Rule ${i}: ${this.getRuleTitleExample(i)}`,
        ruleDescription: `Detailed description for legal rule ${i} explaining the specific requirements and conditions that must be met.`,
        category: categories[Math.floor(Math.random() * categories.length)],
        severity: severities[Math.floor(Math.random() * severities.length)],
        applicableCountries: [countries[Math.floor(Math.random() * countries.length)]],
        applicableVisaTypes: [visaTypes[Math.floor(Math.random() * visaTypes.length)]],
        validationCondition: {
          field_path: `document.${['passport', 'visa', 'certificate'][Math.floor(Math.random() * 3)]}.expiryDate`,
          condition: 'must_be_valid_for_months',
          value: Math.floor(Math.random() * 12) + 1
        },
        sourceAuthority: ['Immigration Department', 'Consulate General', 'Embassy', 'Border Control'][Math.floor(Math.random() * 4)],
        effectiveDate: '2024-01-01',
        expirationDate: Math.random() > 0.7 ? '2025-12-31' : null,
        isActive: Math.random() > 0.1,
        priorityWeight: Math.floor(Math.random() * 200) + 50,
        tags: ['validation', 'requirement', 'compliance'].slice(0, Math.floor(Math.random() * 3) + 1),
        createdAt: new Date(Date.now() - Math.random() * 365 * 24 * 60 * 60 * 1000).toISOString(),
        updatedAt: new Date(Date.now() - Math.random() * 30 * 24 * 60 * 60 * 1000).toISOString()
      };

      rules.push(rule);
    }

    return rules;
  }

  /**
   * Get example rule titles
   */
  getRuleTitleExample(index) {
    const examples = [
      'Passport Validity Requirement',
      'Minimum Age Verification',
      'Financial Proof Submission',
      'Medical Certificate Validity',
      'Background Check Completion',
      'Visa Fee Payment Confirmation',
      'Document Translation Requirements',
      'Sponsor Declaration Validation',
      'Employment Letter Verification',
      'Educational Credential Assessment',
      'Travel Insurance Coverage',
      'Biometric Data Collection'
    ];

    return examples[index % examples.length];
  }

  /**
   * Get mock response for case profile endpoints
   * @param {string} endpoint - API endpoint
   * @param {string} method - HTTP method
   * @param {*} data - Request data
   * @returns {Object} Mock response
   */
  getCaseProfileMockResponse(endpoint, method, data) {
    // Mock case profile schema
    const mockProfileSchema = {
      id: 'schema_skilled_worker_v1',
      name: 'Skilled Worker Visa Schema',
      visaType: 'SKILLED_WORKER',
      version: '1.0',
      jsonSchema: {
        type: 'object',
        properties: {
          personalDetails: {
            type: 'object',
            properties: {
              firstName: {type: 'string', title: 'First Name'},
              lastName: {type: 'string', title: 'Last Name'},
              dateOfBirth: {type: 'string', format: 'date', title: 'Date of Birth'},
              nationality: {type: 'string', title: 'Nationality'}
            },
            required: ['firstName', 'lastName', 'dateOfBirth']
          },
          contactDetails: {
            type: 'object',
            properties: {
              email: {type: 'string', format: 'email', title: 'Email Address'},
              phone: {type: 'string', title: 'Phone Number'},
              address: {type: 'string', title: 'Address'}
            }
          }
        },
        required: ['personalDetails']
      },
      dummyData: {
        personalDetails: {
          firstName: 'John',
          lastName: 'Smith',
          dateOfBirth: '1985-06-15',
          nationality: 'British'
        },
        contactDetails: {
          email: 'john.smith@example.com',
          phone: '+44 20 1234 5678',
          address: '123 Main Street, London, UK'
        }
      }
    };

    // Mock profile data
    const mockProfileData = {
      personalDetails: {
        firstName: 'Ahmed',
        lastName: 'Hassan',
        dateOfBirth: '1990-03-20',
        nationality: 'Egyptian'
      },
      contactDetails: {
        email: 'ahmed.hassan@email.com',
        phone: '+44 7700 123456'
      }
    };

    // Handle different endpoints
    if (endpoint.includes('/schema')) {
      return mockProfileSchema;
    }

    if (endpoint.includes('/data')) {
      return {
        caseId: endpoint.match(/cases\/([^\/]+)/)?.[1] || 'mock-case-id',
        profileId: 'profile_001',
        profileData: mockProfileData,
        dummyDataFields: ['contactDetails.address'],
        completionPercentage: 75,
        fieldsPopulated: 6,
        status: 'ACTIVE'
      };
    }

    if (endpoint.includes('/summary')) {
      return {
        caseId: endpoint.match(/cases\/([^\/]+)/)?.[1] || 'mock-case-id',
        totalFields: 8,
        populatedFields: 6,
        emptyFields: 2,
        completionPercentage: 75,
        lastUpdated: new Date().toISOString()
      };
    }

    if (endpoint.includes('/empty-fields')) {
      return [
        {
          fieldPath: 'contactDetails.address',
          displayName: 'Address',
          category: 'Contact Details',
          fieldType: 'string',
          required: false
        },
        {
          fieldPath: 'contactDetails.postcode',
          displayName: 'Postcode',
          category: 'Contact Details',
          fieldType: 'string',
          required: true
        }
      ];
    }

    if (endpoint.includes('/apply-dummy-data')) {
      return {
        message: 'Dummy data applied successfully',
        caseId: endpoint.match(/cases\/([^\/]+)/)?.[1] || 'mock-case-id',
        profileId: 'profile_001',
        completionPercentage: 85,
        fieldsPopulated: 7,
        isDummyData: true
      };
    }

    // Default response for profile operations
    return {
      success: true,
      message: 'Profile operation completed',
      caseId: endpoint.match(/cases\/([^\/]+)/)?.[1] || 'mock-case-id'
    };
  }

  /**
   * Get mock response for template endpoints
   * @param {string} endpoint - API endpoint
   * @param {string} method - HTTP method
   * @param {*} data - Request data
   * @returns {Object} Mock response
   */
  getTemplateMockResponse(endpoint, method, data) {
    const mockTemplates = [
      {
        id: 'tpl_001',
        name: 'Passport OCR Processing',
        description: 'Extract data from passport images',
        category: 'OCR_PROCESSING',
        status: 'ACTIVE',
        content: 'Extract information from passport: {{image_url}}',
        tags: ['ocr', 'passport'],
        createdAt: '2024-01-15T10:30:00Z'
      },
      {
        id: 'tpl_002',
        name: 'Visa Data Cleaning',
        description: 'Clean and standardize visa data',
        category: 'DATA_CLEANING',
        status: 'ACTIVE',
        content: 'Clean visa data: {{raw_data}}',
        tags: ['cleaning', 'visa'],
        createdAt: '2024-01-10T14:20:00Z'
      }
    ];

    if (method === 'GET') {
      return {
        content: mockTemplates,
        totalPages: 1,
        totalElements: mockTemplates.length,
        size: 12,
        number: 0
      };
    }

    if (method === 'POST') {
      return {
        ...data,
        id: 'tpl_' + Date.now(),
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString()
      };
    }

    return {success: true, message: 'Template operation completed'};
  }

  /**
   * Add request interceptor
   * @param {Function} interceptor - Interceptor function
   */
  addRequestInterceptor(interceptor) {
    this.requestInterceptors.push(interceptor);
  }

  /**
   * Add response interceptor
   * @param {Function} interceptor - Interceptor function
   */
  addResponseInterceptor(interceptor) {
    this.responseInterceptors.push(interceptor);
  }

  /**
   * Add error interceptor
   * @param {Function} interceptor - Interceptor function
   */
  addErrorInterceptor(interceptor) {
    this.errorInterceptors.push(interceptor);
  }

  /**
   * Apply request interceptors
   * @param {Object} config - Request configuration
   * @returns {Promise<Object>} Processed configuration
   */
  async applyRequestInterceptors(config) {
    let processedConfig = {...config};

    for (const interceptor of this.requestInterceptors) {
      try {
        processedConfig = await interceptor(processedConfig);
      } catch (error) {
        console.error('❌ Request interceptor error:', error);
      }
    }

    return processedConfig;
  }

  /**
   * Apply response interceptors
   * @param {*} response - Response data
   * @param {Object} config - Request configuration
   * @returns {Promise<*>} Processed response
   */
  async applyResponseInterceptors(response, config) {
    let processedResponse = response;

    for (const interceptor of this.responseInterceptors) {
      try {
        processedResponse = await interceptor(processedResponse, config);
      } catch (error) {
        console.error('❌ Response interceptor error:', error);
      }
    }

    return processedResponse;
  }

  /**
   * Apply error interceptors
   * @param {Error} error - Request error
   * @param {Object} config - Request configuration
   * @returns {Promise<Error>} Processed error
   */
  async applyErrorInterceptors(error, config) {
    let processedError = error;

    for (const interceptor of this.errorInterceptors) {
      try {
        processedError = await interceptor(processedError, config);
      } catch (interceptorError) {
        console.error('❌ Error interceptor error:', interceptorError);
      }
    }

    return processedError;
  }

  /**
   * Record request metrics
   * @param {string} requestId - Request ID
   * @param {string} method - HTTP method
   * @param {string} endpoint - API endpoint
   * @param {number} duration - Request duration in ms
   * @param {boolean} success - Request success status
   */
  recordMetrics(requestId, method, endpoint, duration, success) {
    const metric = {
      requestId,
      method,
      endpoint,
      duration,
      success,
      timestamp: Date.now()
    };

    this.requestMetrics.set(requestId, metric);

    // Keep only last 100 metrics
    if (this.requestMetrics.size > 100) {
      const firstKey = this.requestMetrics.keys().next().value;
      this.requestMetrics.delete(firstKey);
    }
  }

  /**
   * Get performance metrics
   * @returns {Object} Performance summary
   */
  getMetrics() {
    const metrics = Array.from(this.requestMetrics.values());
    const successfulRequests = metrics.filter(m => m.success);
    const failedRequests = metrics.filter(m => !m.success);

    return {
      total: metrics.length,
      successful: successfulRequests.length,
      failed: failedRequests.length,
      successRate: metrics.length > 0 ? (successfulRequests.length / metrics.length * 100).toFixed(2) : 0,
      averageDuration: successfulRequests.length > 0 ?
          Math.round(successfulRequests.reduce((sum, m) => sum + m.duration, 0) / successfulRequests.length) : 0,
      lastRequest: metrics.length > 0 ? metrics[metrics.length - 1] : null
    };
  }

  /**
   * Clear metrics
   */
  clearMetrics() {
    this.requestMetrics.clear();
  }

  /**
   * Sleep utility for delays
   * @param {number} ms - Milliseconds to sleep
   * @returns {Promise<void>}
   */
  sleep(ms) {
    return new Promise(resolve => setTimeout(resolve, ms));
  }

  // Convenience methods for common HTTP verbs

  async get(endpoint, options = {}) {
    return this.request('GET', endpoint, null, options);
  }

  async post(endpoint, data, options = {}) {
    return this.request('POST', endpoint, data, options);
  }

  async put(endpoint, data, options = {}) {
    return this.request('PUT', endpoint, data, options);
  }

  async patch(endpoint, data, options = {}) {
    return this.request('PATCH', endpoint, data, options);
  }

  async delete(endpoint, options = {}) {
    return this.request('DELETE', endpoint, null, options);
  }

  // --- Prompt Management ---

  async executePrompt(data) {
    return this.post('/prompts/execute', data, {moduleId: 'prompts'});
  }

  async executePromptWithFiles(formData) {
    // Note: data is FormData, no JSON stringify
    return this.post('/prompts/execute-multipart', formData, {moduleId: 'prompts'});
  }

  async getTemplates(params = {}) {
    const query = new URLSearchParams(params).toString();
    return this.get(`/prompts/templates?${query}`, {moduleId: 'prompts'});
  }

  async getTemplate(id) {
    return this.get(`/prompts/templates/${id}`, {moduleId: 'prompts'});
  }

  async createTemplate(data) {
    return this.post('/prompts/templates', data, {moduleId: 'prompts'});
  }

  async updateTemplate(id, data) {
    return this.put(`/prompts/templates/${id}`, data, {moduleId: 'prompts'});
  }

  async deleteTemplate(id) {
    return this.delete(`/prompts/templates/${id}`, {moduleId: 'prompts'});
  }

  // --- Schema Management ---

  async getSchemas(params = {}) {
    const query = new URLSearchParams(params).toString();
    return this.get(`/profile-schemas?${query}`, {moduleId: 'schemas'});
  }

  async getActiveSchemas() {
    return this.get('/profile-schemas/active', {moduleId: 'schemas'});
  }

  async getSchema(id) {
    return this.get(`/profile-schemas/${id}`, {moduleId: 'schemas'});
  }

  async createSchema(data) {
    return this.post('/profile-schemas', data, {moduleId: 'schemas'});
  }

  async updateSchema(id, data) {
    return this.put(`/profile-schemas/${id}`, data, {moduleId: 'schemas'});
  }

  async deleteSchema(id) {
    return this.delete(`/profile-schemas/${id}`, {moduleId: 'schemas'});
  }

  async getSchemasByVisaType(visaType) {
    return this.get(`/profile-schemas/visa-type/${visaType}`, {moduleId: 'schemas'});
  }

  async getActiveSchemaByVisaType(visaType) {
    return this.get(`/profile-schemas/visa-type/${visaType}/active`, {moduleId: 'schemas'});
  }

  async setSchemaActive(id, active) {
    return this.patch(`/profile-schemas/${id}/active?active=${active}`, null, {moduleId: 'schemas'});
  }

  async generateSchemaFromTemplate(data) {
    return this.post('/profile-schemas/generate-from-template', data, {moduleId: 'schemas'});
  }

  async getVisaTypes() {
    return this.get('/profile-schemas/visa-types', {moduleId: 'schemas'});
  }

  // --- Case Profile Management (Example Endpoints) ---

  async getCaseProfileSchema(caseId) {
    return this.get(`/cases/${caseId}/profile/schema`, {moduleId: 'case-profile'});
  }

  async getCaseProfileData(caseId) {
    return this.get(`/cases/${caseId}/profile`, {moduleId: 'case-profile'});
  }

  async updateCaseProfileField(caseId, fieldPath, value) {
    const payload = {value};
    return this.patch(`/cases/${caseId}/profile/fields/${fieldPath}`, payload, {moduleId: 'case-profile'});
  }

  async updateMultipleCaseProfileFields(caseId, fieldUpdates) {
    return this.patch(`/cases/${caseId}/profile/fields`, fieldUpdates, {moduleId: 'case-profile'});
  }

  async applyCaseDummyData(caseId) {
    return this.post(`/cases/${caseId}/profile/apply-dummy-data`, null, {moduleId: 'case-profile'});
  }

  async applyCaseFieldDummyData(caseId, fieldPath) {
    return this.post(`/cases/${caseId}/profile/fields/${fieldPath}/apply-dummy-data`, null, {moduleId: 'case-profile'});
  }

  async getCaseProfileSummary(caseId) {
    return this.get(`/cases/${caseId}/profile/summary`, {moduleId: 'case-profile'});
  }

  async getCaseEmptyFields(caseId) {
    return this.get(`/cases/${caseId}/profile/empty-fields`, {moduleId: 'case-profile'});
  }

  async getCaseFieldSchema(caseId, fieldPath) {
    return this.get(`/cases/${caseId}/profile/fields/${fieldPath}/schema`, {moduleId: 'case-profile'});
  }

  async getCaseDummyDataStatus(caseId) {
    return this.get(`/cases/${caseId}/profile/dummy-data-status`, {moduleId: 'case-profile'});
  }

  async generateMissingFieldsEmail(caseId) {
    return this.post(`/cases/${caseId}/profile/generate-missing-fields-email`, null, {moduleId: 'case-profile'});
  }
}

/**
 * Custom API Error class
 */
class ApiError extends Error {
  constructor(message, status, url, method) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.url = url;
    this.method = method;
    this.timestamp = Date.now();
  }
}

// Export for ES6 modules
if (typeof module !== 'undefined' && module.exports) {
  module.exports = {ApiService, ApiError};
}

// Global assignment for legacy compatibility
window.ApiService = ApiService;
window.ApiError = ApiError; 
