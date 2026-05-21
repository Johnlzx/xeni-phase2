/**
 * Application Main Controller
 * Manages module loading, initialization and routing
 */
class Application {
  constructor() {
    this.modules = new Map();
    this.eventBus = new EventBus();
    // Robust config loading
    this.config = (typeof AppConfig !== 'undefined' ? AppConfig : (window.AppConfig || {}));
    if (!this.config.api) {
      throw new Error('AppConfig.api is not defined. Please ensure app-config.js is loaded before app.js.');
    }
    this.router = new Router(this.config.api && this.config.api.baseUrl ? this.config.api.baseUrl : '');
    this.isInitialized = false;
  }

  async init() {
    if (this.isInitialized) {
      console.warn('Application already initialized');
      return;
    }

    console.log('🚀 Initializing Application...');

    try {
      // Initialize core services
      await this.initializeServices();

      // Load and initialize modules
      await this.loadModules();

      // Setup routing
      this.setupRouting();

      // Bind global events
      this.bindGlobalEvents();

      this.isInitialized = true;
      console.log('✅ Application initialized successfully');

      // Emit initialization complete event
      this.eventBus.emit('app:initialized');

    } catch (error) {
      console.error('❌ Application initialization failed:', error);
      throw error;
    }
  }

  async initializeServices() {
    // Initialize API service with proper configuration
    window.apiService = new ApiService(this.config.api || {
      apiBaseUrl: this.config.api?.apiBaseUrl || '/api/legalcase',
      developmentMode: true,   // Enable development mode with mock data
      mockEnabled: true        // Enable mock data for development
    });

    // Add 401 error interceptor for automatic login redirect
    window.apiService.addErrorInterceptor((error, config) => {
      if (error.status === 401) {
        console.warn('🔐 401 Unauthorized detected, redirecting to login...');

        // Clear any stored authentication data
        this.clearAuthenticationData();

        // Show notification
        if (window.notificationService) {
          window.notificationService.error('Session expired. Please log in again.', 5000);
        }

        // Redirect to login page
        this.redirectToLogin();
      }

      return error; // Return original error for further processing
    });

    // Initialize notification service
    window.notificationService = new NotificationService();

    console.log('✅ Core services initialized');
  }

  async loadModules() {
    const moduleConfigs = [
      {name: 'promptManager', path: 'js/modules/prompt-manager.js', class: 'PromptManagerModule'},
      {name: 'schemaWorkspace', path: 'js/modules/schema-workspace.js', class: 'SchemaWorkspace'}
    ];

    for (const config of moduleConfigs) {
      try {
        await this.loadModule(config);
      } catch (error) {
        console.error(`Failed to load module ${config.name}:`, error);
      }
    }
  }

  async loadModule(config) {
    // In a real implementation, you would use dynamic imports
    // For now, we'll simulate module loading
    console.log(`Loading module: ${config.name}`);

    // Store module config for later initialization
    this.modules.set(config.name, {
      ...config,
      loaded: true,
      instance: null
    });
  }

  initializeModule(moduleName, container = null) {
    const moduleConfig = this.modules.get(moduleName);
    if (!moduleConfig) {
      throw new Error(`Module ${moduleName} not found`);
    }

    if (moduleConfig.instance) {
      return moduleConfig.instance;
    }

    // Initialize module instance
    const ModuleClass = window[moduleConfig.class];
    if (!ModuleClass) {
      throw new Error(`Module class ${moduleConfig.class} not found`);
    }

    moduleConfig.instance = new ModuleClass({
      eventBus: this.eventBus,
      apiService: window.apiService,
      notificationService: window.notificationService,
      container
    });

    console.log(`✅ Module ${moduleName} initialized`);
    return moduleConfig.instance;
  }

  setupRouting() {
    this.router.addRoute('/', () => this.showHome());
    this.router.addRoute('/home', () => this.showHome());
    this.router.addRoute('/prompts', () => this.showPromptManager());
    this.router.addRoute('/schemas', () => this.showSchemaWorkspace());
    this.router.addRoute('/legal-rules', () => this.showLegalRuleManager());

    this.router.init();
  }

  bindGlobalEvents() {
    // Global keyboard shortcuts
    document.addEventListener('keydown', this.handleGlobalKeyboard.bind(this));

    // Window events
    window.addEventListener('beforeunload', this.cleanup.bind(this));
  }

  handleGlobalKeyboard(event) {
    if (event.ctrlKey || event.metaKey) {
      switch (event.key) {
        case '1':
          event.preventDefault();
          this.router.navigate('/prompts');
          break;
        case '2':
          event.preventDefault();
          this.router.navigate('/schemas');
          break;
        case '3':
          event.preventDefault();
          this.router.navigate('/legal-rules');
          break;
      }
    }
  }

  showHome() {
    // Hide all module interfaces
    this.hideAllModuleInterfaces();

    // Show the main content (welcome screen)
    const mainContent = document.getElementById('main-content');
    if (mainContent) {
      mainContent.style.display = 'block';
    }

    // Update navigation state
    this.updateNavigationState('/home');

    // Initialize dashboard if not already done
    if (!window.dashboardManager) {
      try {
        window.dashboardManager = new DashboardManager({
          eventBus: this.eventBus,
          apiService: window.apiService,
          notificationService: window.notificationService
        });

        window.dashboardManager.init().then(() => {
          console.log('✅ Dashboard Manager initialized');
        }).catch(error => {
          console.error('❌ Dashboard Manager initialization failed:', error);
        });
      } catch (error) {
        console.error('❌ Failed to initialize Dashboard Manager:', error);
      }
    } else if (window.dashboardManager && window.dashboardManager.isInitialized) {
      // Refresh dashboard data
      window.dashboardManager.loadDashboardData();
      console.log('✅ Dashboard Manager refreshed');
    }
  }

  showPromptManager() {
    // Hide all module interfaces
    this.hideAllModuleInterfaces();

    // Show the prompt workspace
    const promptWorkspace = document.getElementById('prompt-workspace');
    if (promptWorkspace) {
      promptWorkspace.style.display = 'block';
    }

    // Update navigation state
    this.updateNavigationState('/prompts');

    // Initialize Prompt Manager if not already done
    if (!window.promptManager) {
      try {
        const promptContainer = document.getElementById('prompt-workspace');
        if (promptContainer && typeof PromptManagerModule !== 'undefined') {
          window.promptManager = new PromptManagerModule({
            container: promptContainer,
            eventBus: this.eventBus,
            apiService: window.apiService,
            notificationService: window.notificationService
          });

          window.promptManager.init().then(() => {
            console.log('✅ Prompt Manager initialized');
          }).catch(error => {
            console.error('❌ Prompt Manager initialization failed:', error);
          });
        } else {
          console.error('❌ Prompt workspace container not found or PromptManagerModule not available');
        }
      } catch (error) {
        console.error('❌ Failed to initialize Prompt Manager:', error);
      }
    } else if (window.promptManager && window.promptManager.isInitialized) {
      console.log('✅ Prompt Manager is ready');
    } else if (window.promptManager && !window.promptManager.isInitialized) {
      console.log('⏳ Prompt Manager is initializing...');
    }
  }

  showSchemaWorkspace() {
    // Hide all module interfaces
    this.hideAllModuleInterfaces();

    // Show the schema workspace
    const schemaWorkspace = document.getElementById('schema-workspace');
    if (schemaWorkspace) {
      schemaWorkspace.style.display = 'block';
    }

    // Update navigation state
    this.updateNavigationState('/schemas');

    // Schema manager should already be initialized during app startup
    if (window.schemaManager && window.schemaManager.isInitialized) {
      console.log('✅ Schema Manager is ready');
    } else if (window.schemaManager && !window.schemaManager.isInitialized) {
      console.log('⏳ Schema Manager is initializing...');
    } else {
      console.warn('⚠️ Schema Manager not available');
    }
  }

  showLegalRuleManager() {
    // Hide all module interfaces
    this.hideAllModuleInterfaces();

    // Show the legal rules workspace
    const legalRulesWorkspace = document.getElementById('legal-rule-workspace');
    if (legalRulesWorkspace) {
      legalRulesWorkspace.style.display = 'block';
    }

    // Update navigation state
    this.updateNavigationState('/legal-rules');

    // Legal rules manager should already be initialized during app startup
    if (window.legalRuleManager && window.legalRuleManager.isInitialized) {
      console.log('✅ Legal Rules Manager is ready, loading data...');
      // Load initial data when showing the manager
      window.legalRuleManager.loadInitialData();
    } else if (window.legalRuleManager && !window.legalRuleManager.isInitialized) {
      console.log('⏳ Legal Rules Manager is initializing...');
      // Wait for initialization then load data
      setTimeout(() => {
        if (window.legalRuleManager?.isInitialized) {
          window.legalRuleManager.loadInitialData();
        }
      }, 100);
    } else {
      console.warn('⚠️ Legal Rules Manager not available');
    }
  }

  hideAllModuleInterfaces() {
    // Hide main content (welcome screen)
    const mainContent = document.getElementById('main-content');
    if (mainContent) {
      mainContent.style.display = 'none';
    }

    // Hide schema workspace
    const schemaWorkspace = document.getElementById('schema-workspace');
    if (schemaWorkspace) {
      schemaWorkspace.style.display = 'none';
    }

    // Hide prompt workspace
    const promptWorkspace = document.getElementById('prompt-workspace');
    if (promptWorkspace) {
      promptWorkspace.style.display = 'none';
    }

    // Hide legal rule workspace
    const legalRuleWorkspace = document.getElementById('legal-rule-workspace');
    if (legalRuleWorkspace) {
      legalRuleWorkspace.style.display = 'none';
    }

    // Hide any other module interfaces
    const moduleInterfaces = document.querySelectorAll('.module-interface');
    moduleInterfaces.forEach(moduleInterface => {
      moduleInterface.style.display = 'none';
    });
  }

  showSystemStatus() {
    // Show system status modal or navigate to a status page
    if (window.notificationService) {
      window.notificationService.show('System Status: All services operational', 'success');
    }
    console.log('System Status requested');

    // You can expand this to show a detailed system status modal
    // For now, we'll just show a notification
  }

  updateNavigationState(currentRoute) {
    // Prepend basePath for navigation button matching
    const basePath = this.router.basePath;
    const navButtons = document.querySelectorAll('.nav-btn');
    navButtons.forEach(btn => {
      btn.classList.remove('active');
      let btnRoute = btn.dataset.route;
      if (basePath && btnRoute && !btnRoute.startsWith(basePath)) {
        btnRoute = basePath + (btnRoute.startsWith('/') ? btnRoute : '/' + btnRoute);
      }
      if (btnRoute === basePath + currentRoute) {
        btn.classList.add('active');
      }
    });

    // Update breadcrumb
    const breadcrumb = document.getElementById('breadcrumb');
    if (breadcrumb) {
      let breadcrumbHTML = '<span class="breadcrumb-item" data-route="/home" style="cursor: pointer;">Home</span>';

      if (currentRoute === '/prompts') {
        breadcrumbHTML += ' <span class="breadcrumb-separator">></span> <span class="breadcrumb-item active">Prompt Management</span>';
      } else if (currentRoute === '/schemas') {
        breadcrumbHTML += ' <span class="breadcrumb-separator">></span> <span class="breadcrumb-item active">Schema Workspace</span>';
      } else if (currentRoute === '/legal-rules') {
        breadcrumbHTML += ' <span class="breadcrumb-separator">></span> <span class="breadcrumb-item active">Legal Rules</span>';
      }

      breadcrumb.innerHTML = breadcrumbHTML;

      // Re-bind breadcrumb navigation
      const breadcrumbItems = breadcrumb.querySelectorAll('.breadcrumb-item[data-route]');
      breadcrumbItems.forEach(item => {
        item.addEventListener('click', () => {
          const route = item.dataset.route;
          if (route) {
            this.router.navigate(route);
          }
        });
      });
    }
  }

  initializeSchemaWorkspaceTabs(container) {
    const tabBtns = container.querySelectorAll('.tab-btn');
    const panels = container.querySelectorAll('.workspace-panel');

    tabBtns.forEach(btn => {
      btn.addEventListener('click', () => {
        // Remove active from all tabs and panels
        tabBtns.forEach(t => t.classList.remove('active'));
        panels.forEach(p => p.classList.remove('active'));

        // Add active to clicked tab and corresponding panel
        btn.classList.add('active');
        const targetPanel = container.querySelector(`[data-panel="${btn.dataset.tab}"]`);
        if (targetPanel) {
          targetPanel.classList.add('active');
        }
      });
    });
  }

  cleanup() {
    // Clean up modules
    this.modules.forEach(module => {
      if (module.instance && typeof module.instance.cleanup === 'function') {
        module.instance.cleanup();
      }
    });

    console.log('🧹 Application cleanup completed');
  }

  /**
   * Clear stored authentication data
   */
  clearAuthenticationData() {
    try {
      // Clear common authentication storage keys
      const authKeys = [
        'token', 'accessToken', 'refreshToken', 'authToken',
        'jwt', 'sessionId', 'userId', 'userInfo', 'user'
      ];

      authKeys.forEach(key => {
        localStorage.removeItem(key);
        sessionStorage.removeItem(key);
      });

      // Clear any authentication cookies (if using document.cookie)
      // Note: HttpOnly cookies cannot be cleared from JavaScript
      document.cookie.split(";").forEach(cookie => {
        const eqPos = cookie.indexOf("=");
        const name = eqPos > -1 ? cookie.substr(0, eqPos).trim() : cookie.trim();
        if (authKeys.some(authKey => name.toLowerCase().includes(authKey.toLowerCase()))) {
          document.cookie = `${name}=;expires=Thu, 01 Jan 1970 00:00:00 UTC;path=/;`;
        }
      });

      console.log('🗑️ Authentication data cleared');
    } catch (error) {
      console.error('❌ Error clearing authentication data:', error);
    }
  }

  /**
   * Redirect to login page
   */
  redirectToLogin() {
    try {
      // Save current location for redirect after login
      const currentPath = window.location.pathname + window.location.search;
      sessionStorage.setItem('redirectAfterLogin', currentPath);

      // Determine login URL with redirect_uri parameter
      const currentUrl = window.location.href;
      const loginUrl = `/login?redirect_uri=${encodeURIComponent(currentUrl)}`;

      console.log(`🔀 Redirecting to login: ${loginUrl}`);

      // Perform redirect
      if (typeof window !== 'undefined') {
        // Use replace to avoid back button issues
        window.location.replace(loginUrl);
      }
    } catch (error) {
      console.error('❌ Error redirecting to login:', error);

      // Fallback: try to reload the page
      try {
        window.location.reload();
      } catch (reloadError) {
        console.error('❌ Error reloading page:', reloadError);
      }
    }
  }
}

/**
 * Simple Event Bus for module communication
 */
class EventBus {
  constructor() {
    this.events = new Map();
  }

  on(event, callback) {
    if (!this.events.has(event)) {
      this.events.set(event, []);
    }
    this.events.get(event).push(callback);
  }

  off(event, callback) {
    if (!this.events.has(event)) return;

    const callbacks = this.events.get(event);
    const index = callbacks.indexOf(callback);
    if (index > -1) {
      callbacks.splice(index, 1);
    }
  }

  emit(event, data = null) {
    if (!this.events.has(event)) return;

    this.events.get(event).forEach(callback => {
      try {
        callback(data);
      } catch (error) {
        console.error(`Error in event handler for ${event}:`, error);
      }
    });
  }
}

/**
 * Simple Router for client-side navigation
 */
class Router {
  constructor(basePath = '') {
    // Ensure basePath starts with '/' and does not end with '/'
    this.basePath = basePath ? ('/' + basePath.replace(/^\/+|\/+$/g, '')) : '';
    this.routes = new Map();
    this.currentRoute = null;
  }

  addRoute(path, handler) {
    // Register route with basePath
    const fullPath = this.basePath + (path.startsWith('/') ? path : '/' + path);
    this.routes.set(fullPath, handler);
  }

  init() {
    window.addEventListener('popstate', this.handlePopState.bind(this));
    this.handleRoute();
  }

  navigate(path) {
    // Always navigate with basePath
    const fullPath = this.basePath + (path.startsWith('/') ? path : '/' + path);
    history.pushState(null, null, fullPath);
    this.handleRoute();
  }

  handlePopState() {
    this.handleRoute();
  }

  handleRoute() {
    // Remove basePath from current location for matching
    let path = window.location.pathname;
    if (this.basePath && path.startsWith(this.basePath)) {
      path = path.slice(this.basePath.length) || '/';
    }
    const fullPath = this.basePath + (path.startsWith('/') ? path : '/' + path);
    const handler = this.routes.get(fullPath) || this.routes.get(this.basePath + '/');
    if (handler) {
      this.currentRoute = fullPath;
      handler();
    }
  }
}

// Initialize application when DOM is ready
if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', () => {
    window.app = new Application();
    window.app.init();
  });
} else {
  window.app = new Application();
  window.app.init();
} 