/**
 * BaseModule - Foundation class for all application modules
 * Provides common functionality like event handling, lifecycle management, and service access
 */
class BaseModule {
  constructor(options = {}) {
    this.moduleId = options.moduleId || this.constructor.name.toLowerCase();
    this.eventBus = options.eventBus || window.eventBus;
    this.apiService = options.apiService || window.apiService;
    this.notificationService = options.notificationService || window.notificationService;
    this.container = options.container;
    this.state = new Map();
    this.eventListeners = new Map();
    this.isInitialized = false;
    this.isDestroyed = false;

    console.log(`📦 BaseModule created: ${this.moduleId}`);
  }

  /**
   * Initialize the module - to be overridden by subclasses
   * @returns {Promise<void>}
   */
  async init() {
    if (this.isInitialized) {
      console.warn(`⚠️ Module ${this.moduleId} already initialized`);
      return;
    }

    try {
      console.log(`🚀 Initializing module: ${this.moduleId}`);

      // Validate dependencies
      this.validateDependencies();

      // Initialize module-specific functionality
      await this.onInit();

      // Mark as initialized
      this.isInitialized = true;

      // Emit initialization event
      this.emit('module:initialized', {moduleId: this.moduleId});

      console.log(`✅ Module initialized: ${this.moduleId}`);
    } catch (error) {
      console.error(`❌ Failed to initialize module ${this.moduleId}:`, error);
      throw error;
    }
  }

  /**
   * Module-specific initialization - to be overridden by subclasses
   * @returns {Promise<void>}
   */
  async onInit() {
    // Override in subclasses
  }

  /**
   * Validate required dependencies
   */
  validateDependencies() {
    const required = ['eventBus', 'apiService', 'notificationService'];
    const missing = required.filter(dep => !this[dep]);

    if (missing.length > 0) {
      throw new Error(`Missing required dependencies for ${this.moduleId}: ${missing.join(', ')}`);
    }
  }

  /**
   * Destroy the module and clean up resources
   */
  destroy() {
    if (this.isDestroyed) {
      console.warn(`⚠️ Module ${this.moduleId} already destroyed`);
      return;
    }

    console.log(`🗑️ Destroying module: ${this.moduleId}`);

    try {
      // Call module-specific cleanup
      this.onDestroy();

      // Remove all event listeners
      this.removeAllListeners();

      // Clear state
      this.state.clear();

      // Emit destruction event
      this.emit('module:destroyed', {moduleId: this.moduleId});

      // Mark as destroyed
      this.isDestroyed = true;
      this.isInitialized = false;

      console.log(`✅ Module destroyed: ${this.moduleId}`);
    } catch (error) {
      console.error(`❌ Error destroying module ${this.moduleId}:`, error);
    }
  }

  /**
   * Module-specific cleanup - to be overridden by subclasses
   */
  onDestroy() {
    // Override in subclasses
  }

  /**
   * Emit an event through the event bus
   * @param {string} eventName - Name of the event
   * @param {*} data - Event data
   */
  emit(eventName, data = null) {
    if (!this.eventBus) {
      console.warn(`⚠️ No event bus available for module ${this.moduleId}`);
      return;
    }

    const eventData = {
      moduleId: this.moduleId,
      timestamp: Date.now(),
      data
    };

    this.eventBus.emit(eventName, eventData);
  }

  /**
   * Subscribe to an event
   * @param {string} eventName - Name of the event
   * @param {Function} callback - Event callback
   * @returns {Function} Unsubscribe function
   */
  on(eventName, callback) {
    if (!this.eventBus) {
      console.warn(`⚠️ No event bus available for module ${this.moduleId}`);
      return () => {
      };
    }

    // Wrap callback to include module context
    const wrappedCallback = (eventData) => {
      try {
        callback(eventData);
      } catch (error) {
        console.error(`❌ Error in event handler for ${eventName} in module ${this.moduleId}:`, error);
      }
    };

    // Store listener for cleanup
    if (!this.eventListeners.has(eventName)) {
      this.eventListeners.set(eventName, []);
    }
    this.eventListeners.get(eventName).push(wrappedCallback);

    // Subscribe to event bus
    const unsubscribe = this.eventBus.on(eventName, wrappedCallback);

    // Return enhanced unsubscribe function
    return () => {
      unsubscribe();
      this.removeListener(eventName, wrappedCallback);
    };
  }

  /**
   * Remove a specific event listener
   * @param {string} eventName - Name of the event
   * @param {Function} callback - Callback to remove
   */
  removeListener(eventName, callback) {
    const listeners = this.eventListeners.get(eventName);
    if (listeners) {
      const index = listeners.indexOf(callback);
      if (index > -1) {
        listeners.splice(index, 1);
      }
    }
  }

  /**
   * Remove all event listeners
   */
  removeAllListeners() {
    this.eventListeners.clear();
  }

  /**
   * Get module state
   * @param {string} key - State key
   * @returns {*} State value
   */
  getState(key) {
    return this.state.get(key);
  }

  /**
   * Set module state
   * @param {string} key - State key
   * @param {*} value - State value
   */
  setState(key, value) {
    const oldValue = this.state.get(key);
    this.state.set(key, value);

    // Emit state change event
    this.emit('state:changed', {
      key,
      oldValue,
      newValue: value
    });
  }

  /**
   * Clear module state
   */
  clearState() {
    this.state.clear();
    this.emit('state:cleared');
  }

  /**
   * Show notification using the notification service
   * @param {string} message - Notification message
   * @param {string} type - Notification type (info, success, warning, error)
   * @param {Object} options - Additional options
   */
  showNotification(message, type = 'info', options = {}) {
    if (this.notificationService) {
      this.notificationService.show(message, type, {
        moduleId: this.moduleId,
        ...options
      });
    } else {
      console.log(`📢 [${this.moduleId}] ${type.toUpperCase()}: ${message}`);
    }
  }

  /**
   * Make an API request using the API service
   * @param {string} method - HTTP method
   * @param {string} endpoint - API endpoint
   * @param {Object} data - Request data
   * @param {Object} options - Request options
   * @returns {Promise<*>} API response
   */
  async apiRequest(method, endpoint, data = null, options = {}) {
    if (!this.apiService) {
      throw new Error(`No API service available for module ${this.moduleId}`);
    }

    try {
      const response = await this.apiService.request(method, endpoint, data, {
        moduleId: this.moduleId,
        ...options
      });

      return response;
    } catch (error) {
      console.error(`❌ API request failed in module ${this.moduleId}:`, error);
      throw error;
    }
  }

  /**
   * Get DOM element within module container
   * @param {string} selector - CSS selector
   * @returns {Element|null} DOM element
   */
  querySelector(selector) {
    if (this.container) {
      return this.container.querySelector(selector);
    }
    return document.querySelector(selector);
  }

  /**
   * Get all DOM elements within module container
   * @param {string} selector - CSS selector
   * @returns {NodeList} DOM elements
   */
  querySelectorAll(selector) {
    if (this.container) {
      return this.container.querySelectorAll(selector);
    }
    return document.querySelectorAll(selector);
  }

  /**
   * Bind event listener to element within module container
   * @param {string} selector - CSS selector
   * @param {string} event - Event name
   * @param {Function} handler - Event handler
   * @returns {Function} Unbind function
   */
  bindEvent(selector, event, handler) {
    const element = this.querySelector(selector);
    if (element) {
      element.addEventListener(event, handler);
      return () => element.removeEventListener(event, handler);
    }
    console.warn(`⚠️ Element not found: ${selector} in module ${this.moduleId}`);
    return () => {
    };
  }

  /**
   * Bind event listener to all matching elements within module container
   * @param {string} selector - CSS selector
   * @param {string} event - Event name
   * @param {Function} handler - Event handler
   * @returns {Function} Unbind function
   */
  bindMultipleEvents(selector, event, handler) {
    const elements = this.querySelectorAll(selector);
    if (elements.length > 0) {
      elements.forEach(element => {
        element.addEventListener(event, handler);
      });
      console.log(`✅ Bound ${event} event to ${elements.length} elements matching ${selector}`);
      return () => {
        elements.forEach(element => {
          element.removeEventListener(event, handler);
        });
      };
    }
    console.warn(`⚠️ No elements found: ${selector} in module ${this.moduleId}`);
    return () => {
    };
  }

  /**
   * Check if module is in a valid state
   * @returns {boolean} True if module is initialized and not destroyed
   */
  isReady() {
    return this.isInitialized && !this.isDestroyed;
  }

  /**
   * Get module information
   * @returns {Object} Module information
   */
  getInfo() {
    return {
      moduleId: this.moduleId,
      isInitialized: this.isInitialized,
      isDestroyed: this.isDestroyed,
      stateSize: this.state.size,
      listenerCount: Array.from(this.eventListeners.values()).reduce((total, listeners) => total + listeners.length, 0)
    };
  }
}

// Export for ES6 modules
if (typeof module !== 'undefined' && module.exports) {
  module.exports = BaseModule;
}

// Global assignment for legacy compatibility
window.BaseModule = BaseModule; 