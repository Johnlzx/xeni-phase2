/**
 * Application Configuration
 * Central configuration for the Legal Case Management application
 */
window.AppConfig = {
  // Application metadata
  app: {
    name: 'Legal Case Management',
    version: '1.0.0',
    description: 'AI-powered legal case processing and management system'
  },

  // API Configuration
  api: {
    // Base URL for UI routing (SPA navigation) - through Spring Gateway
    baseUrl: '/api/legalcase/ui',

    // Base URL for API calls - through Spring Gateway
    apiBaseUrl: '/api/legalcase',

    // API endpoints - relative to apiBaseUrl
    endpoints: {
      cases: '/cases',
      profiles: '/api/profiles',
      profileSchemas: '/profile-schemas',
      prompts: '/prompts',
      documents: '/cases',
      events: '/api/cases'
    },

    // Request configuration
    timeout: 30000,
    retryAttempts: 3,
    retryDelay: 1000
  },

  // UI Configuration
  ui: {
    // Theme settings
    theme: {
      primaryColor: '#667eea',
      secondaryColor: '#764ba2',
      accentColor: '#f093fb',
      darkMode: false
    },

    // Animation settings
    animations: {
      duration: 300,
      easing: 'ease-out',
      enableTransitions: true
    },

    // Pagination defaults
    pagination: {
      defaultPageSize: 20,
      maxPageSize: 100,
      showSizeOptions: [10, 20, 50, 100]
    },

    // File upload settings
    fileUpload: {
      maxSize: 10 * 1024 * 1024, // 10MB
      allowedTypes: [
        'application/pdf',
        'image/jpeg',
        'image/png',
        'image/gif',
        'text/plain',
        'application/msword',
        'application/vnd.openxmlformats-officedocument.wordprocessingml.document'
      ],
      maxFiles: 10
    },

    notifications: {
      position: 'top-right',
      duration: 5000
    }
  },

  // Feature flags
  features: {
    enableDebugMode: false,
    enablePerformanceMonitoring: true,
    enableOfflineMode: false,
    enablePushNotifications: false,
    enableAdvancedSearch: true,
    enableBulkOperations: true,
    enableRealTimeUpdates: true,
    fileUpload: true,
    batchProcessing: true,
    exportFeatures: true
  },

  // Development settings
  development: {
    enableLogging: true,
    logLevel: 'info', // 'debug', 'info', 'warn', 'error'
    enableMockData: false,
    apiDelay: 0, // Simulated API delay in ms
    debug: {
      enabled: false,
      showPerformanceMetrics: false
    }
  },

  // Module-specific settings
  modules: {
    promptManager: {
      autoSaveInterval: 30000, // 30 seconds
      maxHistoryItems: 50,
      enableTemplateSharing: true,
      defaultModel: 'gpt-4'
    },

    schemaManager: {
      autoValidation: true,
      enableVersioning: true,
      maxSchemaSize: 1024 * 1024, // 1MB
      supportedFormats: ['json', 'yaml']
    },

    caseManager: {
      autoRefreshInterval: 60000, // 1 minute
      enableNotifications: true,
      defaultView: 'list'
    }
  },

  // Security settings
  security: {
    enableCSRF: true,
    sessionTimeout: 30 * 60 * 1000, // 30 minutes
    enableSecureHeaders: true
  },

  // Performance settings
  performance: {
    enableCaching: true,
    cacheTimeout: 5 * 60 * 1000, // 5 minutes
    enableCompression: true,
    lazyLoadingThreshold: 100
  }
};

// Freeze configuration to prevent accidental modification
Object.freeze(AppConfig);

// Export for use in other modules
if (typeof module !== 'undefined' && module.exports) {
  module.exports = AppConfig;
} else {
  window.AppConfig = AppConfig;
} 