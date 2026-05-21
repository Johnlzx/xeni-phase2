/**
 * Validators - Unified validation utilities
 * Extracted and enhanced from legacy prompt-management.js
 */
class Validators {

  /**
   * Validate JSON string
   * @param {string} jsonString - JSON string to validate
   * @returns {Object} Validation result
   */
  static validateJson(jsonString) {
    if (!jsonString || typeof jsonString !== 'string') {
      return {
        isValid: false,
        error: 'Input must be a non-empty string',
        data: null
      };
    }

    try {
      const data = JSON.parse(jsonString);
      return {
        isValid: true,
        error: null,
        data
      };
    } catch (error) {
      return {
        isValid: false,
        error: `Invalid JSON: ${error.message}`,
        data: null
      };
    }
  }

  /**
   * Validate JSON Schema format
   * @param {Object} schema - JSON Schema object
   * @returns {Object} Validation result
   */
  static validateJsonSchema(schema) {
    if (!schema || typeof schema !== 'object') {
      return {
        isValid: false,
        error: 'Schema must be an object',
        issues: []
      };
    }

    const issues = [];

    // Check required properties
    if (!schema.type && !schema.properties && !schema.items) {
      issues.push('Schema must have a type, properties, or items field');
    }

    // Validate type field
    if (schema.type) {
      const validTypes = ['string', 'number', 'integer', 'boolean', 'array', 'object', 'null'];
      if (!validTypes.includes(schema.type)) {
        issues.push(`Invalid type: ${schema.type}. Must be one of: ${validTypes.join(', ')}`);
      }
    }

    // Validate properties for object type
    if (schema.type === 'object' && schema.properties) {
      if (typeof schema.properties !== 'object') {
        issues.push('Properties field must be an object');
      } else {
        // Recursively validate nested schemas
        Object.entries(schema.properties).forEach(([key, value]) => {
          const nestedValidation = this.validateJsonSchema(value);
          if (!nestedValidation.isValid) {
            issues.push(`Property "${key}": ${nestedValidation.issues.join(', ')}`);
          }
        });
      }
    }

    // Validate items for array type
    if (schema.type === 'array' && schema.items) {
      const itemsValidation = this.validateJsonSchema(schema.items);
      if (!itemsValidation.isValid) {
        issues.push(`Array items: ${itemsValidation.issues.join(', ')}`);
      }
    }

    return {
      isValid: issues.length === 0,
      error: issues.length > 0 ? issues[0] : null,
      issues
    };
  }

  /**
   * Validate file upload
   * @param {File} file - File to validate
   * @param {Object} options - Validation options
   * @returns {Object} Validation result
   */
  static validateFile(file, options = {}) {
    const {
      maxSize = 10 * 1024 * 1024, // 10MB default
      allowedTypes = [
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
      allowedExtensions = ['.pdf', '.doc', '.docx', '.xls', '.xlsx', '.csv', '.png', '.jpg', '.jpeg', '.gif']
    } = options;

    const issues = [];

    // Check if file exists
    if (!file) {
      return {
        isValid: false,
        error: 'No file provided',
        issues: ['No file provided']
      };
    }

    // Check file size
    if (file.size > maxSize) {
      issues.push(`File size (${this.formatFileSize(file.size)}) exceeds maximum allowed size (${this.formatFileSize(maxSize)})`);
    }

    // Check file type
    if (!allowedTypes.includes(file.type)) {
      issues.push(`File type "${file.type}" is not allowed`);
    }

    // Check file extension
    const extension = '.' + file.name.split('.').pop().toLowerCase();
    if (!allowedExtensions.includes(extension)) {
      issues.push(`File extension "${extension}" is not allowed`);
    }

    // Check for empty file
    if (file.size === 0) {
      issues.push('File is empty');
    }

    // Check filename
    if (!file.name || file.name.trim() === '') {
      issues.push('File must have a name');
    }

    return {
      isValid: issues.length === 0,
      error: issues.length > 0 ? issues[0] : null,
      issues,
      fileInfo: {
        name: file.name,
        size: file.size,
        type: file.type,
        extension
      }
    };
  }

  /**
   * Validate form data
   * @param {Object} data - Form data to validate
   * @param {Object} rules - Validation rules
   * @returns {Object} Validation result
   */
  static validateForm(data, rules) {
    const errors = {};
    const warnings = [];

    Object.entries(rules).forEach(([field, rule]) => {
      const value = data[field];
      const fieldErrors = [];

      // Required validation
      if (rule.required && (value === undefined || value === null || value === '')) {
        fieldErrors.push(`${rule.label || field} is required`);
      }

      // Skip other validations if field is empty and not required
      if (!rule.required && (value === undefined || value === null || value === '')) {
        return;
      }

      // Type validation
      if (rule.type && typeof value !== rule.type) {
        fieldErrors.push(`${rule.label || field} must be of type ${rule.type}`);
      }

      // Min length validation
      if (rule.minLength && value.length < rule.minLength) {
        fieldErrors.push(`${rule.label || field} must be at least ${rule.minLength} characters`);
      }

      // Max length validation
      if (rule.maxLength && value.length > rule.maxLength) {
        fieldErrors.push(`${rule.label || field} must not exceed ${rule.maxLength} characters`);
      }

      // Pattern validation
      if (rule.pattern && !rule.pattern.test(value)) {
        fieldErrors.push(`${rule.label || field} format is invalid`);
      }

      // Custom validation
      if (rule.validator && typeof rule.validator === 'function') {
        const customResult = rule.validator(value, data);
        if (customResult !== true) {
          fieldErrors.push(customResult || `${rule.label || field} is invalid`);
        }
      }

      // Enum validation
      if (rule.enum && !rule.enum.includes(value)) {
        fieldErrors.push(`${rule.label || field} must be one of: ${rule.enum.join(', ')}`);
      }

      if (fieldErrors.length > 0) {
        errors[field] = fieldErrors;
      }
    });

    return {
      isValid: Object.keys(errors).length === 0,
      errors,
      warnings,
      hasErrors: Object.keys(errors).length > 0,
      hasWarnings: warnings.length > 0
    };
  }

  /**
   * Validate template content
   * @param {string} content - Template content
   * @returns {Object} Validation result
   */
  static validateTemplate(content) {
    if (!content || typeof content !== 'string') {
      return {
        isValid: false,
        error: 'Template content is required',
        parameters: [],
        issues: ['Template content is required']
      };
    }

    const issues = [];
    const parameters = [];

    // Extract parameters using regex
    const parameterRegex = /\{\{([^}]+)\}\}/g;
    let match;
    const foundParams = new Set();

    while ((match = parameterRegex.exec(content)) !== null) {
      const paramName = match[1].trim();

      if (!paramName) {
        issues.push(`Empty parameter found at position ${match.index}`);
        continue;
      }

      if (foundParams.has(paramName)) {
        // Duplicate parameter (not necessarily an error, but worth noting)
        continue;
      }

      foundParams.add(paramName);
      parameters.push({
        name: paramName,
        position: match.index,
        placeholder: match[0]
      });
    }

    // Check for malformed parameters
    const malformedRegex = /\{[^{]|\}[^}]|\{[^}]*$|^[^{]*\}/g;
    while ((match = malformedRegex.exec(content)) !== null) {
      issues.push(`Malformed parameter syntax at position ${match.index}: "${match[0]}"`);
    }

    // Check template length
    if (content.length < 10) {
      issues.push('Template content is too short');
    }

    if (content.length > 10000) {
      issues.push('Template content is too long (max 10,000 characters)');
    }

    return {
      isValid: issues.length === 0,
      error: issues.length > 0 ? issues[0] : null,
      issues,
      parameters,
      parameterCount: parameters.length,
      stats: {
        characters: content.length,
        words: content.split(/\s+/).filter(word => word.length > 0).length,
        lines: content.split('\n').length
      }
    };
  }

  /**
   * Validate visa type
   * @param {string} visaType - Visa type to validate
   * @returns {Object} Validation result
   */
  static validateVisaType(visaType) {
    const validVisaTypes = [
      'SKILLED_WORKER',
      'STUDENT',
      'FAMILY',
      'BUSINESS',
      'TOURIST',
      'TRANSIT',
      'DIPLOMATIC',
      'OFFICIAL'
    ];

    if (!visaType) {
      return {
        isValid: false,
        error: 'Visa type is required'
      };
    }

    if (!validVisaTypes.includes(visaType)) {
      return {
        isValid: false,
        error: `Invalid visa type. Must be one of: ${validVisaTypes.join(', ')}`
      };
    }

    return {
      isValid: true,
      error: null
    };
  }

  /**
   * Validate API endpoint
   * @param {string} endpoint - API endpoint to validate
   * @returns {Object} Validation result
   */
  static validateApiEndpoint(endpoint) {
    if (!endpoint || typeof endpoint !== 'string') {
      return {
        isValid: false,
        error: 'Endpoint must be a non-empty string'
      };
    }

    // Check if endpoint starts with /
    if (!endpoint.startsWith('/')) {
      return {
        isValid: false,
        error: 'Endpoint must start with /'
      };
    }

    // Check for invalid characters
    const invalidChars = /[<>:"|?*\s]/;
    if (invalidChars.test(endpoint)) {
      return {
        isValid: false,
        error: 'Endpoint contains invalid characters'
      };
    }

    return {
      isValid: true,
      error: null
    };
  }

  /**
   * Validate email address
   * @param {string} email - Email to validate
   * @returns {Object} Validation result
   */
  static validateEmail(email) {
    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

    if (!email) {
      return {
        isValid: false,
        error: 'Email is required'
      };
    }

    if (!emailRegex.test(email)) {
      return {
        isValid: false,
        error: 'Invalid email format'
      };
    }

    return {
      isValid: true,
      error: null
    };
  }

  /**
   * Validate password strength
   * @param {string} password - Password to validate
   * @returns {Object} Validation result
   */
  static validatePassword(password) {
    if (!password) {
      return {
        isValid: false,
        error: 'Password is required',
        strength: 'none'
      };
    }

    const issues = [];
    let score = 0;

    // Length check
    if (password.length < 8) {
      issues.push('Password must be at least 8 characters long');
    } else {
      score += 1;
    }

    // Uppercase check
    if (!/[A-Z]/.test(password)) {
      issues.push('Password must contain at least one uppercase letter');
    } else {
      score += 1;
    }

    // Lowercase check
    if (!/[a-z]/.test(password)) {
      issues.push('Password must contain at least one lowercase letter');
    } else {
      score += 1;
    }

    // Number check
    if (!/\d/.test(password)) {
      issues.push('Password must contain at least one number');
    } else {
      score += 1;
    }

    // Special character check
    if (!/[!@#$%^&*(),.?":{}|<>]/.test(password)) {
      issues.push('Password must contain at least one special character');
    } else {
      score += 1;
    }

    // Determine strength
    let strength;
    if (score === 5) {
      strength = 'strong';
    } else if (score >= 3) {
      strength = 'medium';
    } else {
      strength = 'weak';
    }

    return {
      isValid: issues.length === 0,
      error: issues.length > 0 ? issues[0] : null,
      issues,
      strength,
      score
    };
  }

  /**
   * Format file size for display
   * @param {number} bytes - File size in bytes
   * @returns {string} Formatted file size
   */
  static formatFileSize(bytes) {
    if (bytes === 0) return '0 Bytes';

    const k = 1024;
    const sizes = ['Bytes', 'KB', 'MB', 'GB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));

    return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i];
  }

  /**
   * Sanitize HTML content
   * @param {string} html - HTML content to sanitize
   * @returns {string} Sanitized HTML
   */
  static sanitizeHtml(html) {
    if (!html || typeof html !== 'string') {
      return '';
    }

    // Create a temporary div element
    const temp = document.createElement('div');
    temp.textContent = html;
    return temp.innerHTML;
  }

  /**
   * Validate and sanitize user input
   * @param {string} input - User input to validate
   * @param {Object} options - Validation options
   * @returns {Object} Validation result
   */
  static validateUserInput(input, options = {}) {
    const {
      maxLength = 1000,
      allowHtml = false,
      required = false
    } = options;

    if (required && (!input || input.trim() === '')) {
      return {
        isValid: false,
        error: 'Input is required',
        sanitized: ''
      };
    }

    if (!input) {
      return {
        isValid: true,
        error: null,
        sanitized: ''
      };
    }

    if (input.length > maxLength) {
      return {
        isValid: false,
        error: `Input exceeds maximum length of ${maxLength} characters`,
        sanitized: input.substring(0, maxLength)
      };
    }

    const sanitized = allowHtml ? input : this.sanitizeHtml(input);

    return {
      isValid: true,
      error: null,
      sanitized
    };
  }
}

// Export for ES6 modules
if (typeof module !== 'undefined' && module.exports) {
  module.exports = Validators;
}

// Global assignment for legacy compatibility
window.Validators = Validators; 