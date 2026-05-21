/**
 * Dashboard Manager Module
 * Handles dashboard metrics, real-time updates, and user interactions
 */
class DashboardManager extends BaseModule {
  constructor(options = {}) {
    super('DashboardManager', options);

    this.apiService = options.apiService;
    this.notificationService = options.notificationService;
    this.eventBus = options.eventBus;

    // Dashboard state
    this.metrics = {};
    this.refreshInterval = null;
    this.refreshRate = 30000; // 30 seconds
    this.isLoading = false;

    // Period configuration
    this.currentPeriod = 'Last 7 days'; // Default period
    this.availablePeriods = [
      {label: 'Last 24 hours', value: '1', unit: 'days'},
      {label: 'Last 3 days', value: '3', unit: 'days'},
      {label: 'Last 7 days', value: '7', unit: 'days'},
      {label: 'Last 30 days', value: '30', unit: 'days'},
      {label: 'Last 90 days', value: '90', unit: 'days'}
    ];

    // DOM elements
    this.elements = {};

    // Auto-refresh settings
    this.autoRefresh = true;
  }

  async init() {
    try {
      console.log('🔄 Initializing Dashboard Manager...');

      // Initialize DOM elements
      this.initializeDOMElements();

      // Set up event listeners
      this.setupEventListeners();

      // Load initial dashboard data
      await this.loadDashboardData();

      // Start auto-refresh if enabled
      if (this.autoRefresh) {
        this.startAutoRefresh();
      }

      this.isInitialized = true;
      console.log('✅ Dashboard Manager initialized successfully');

      return Promise.resolve();
    } catch (error) {
      console.error('❌ Dashboard Manager initialization failed:', error);
      this.handleError('Failed to initialize dashboard', error);
      return Promise.reject(error);
    }
  }

  initializeDOMElements() {
    // Metrics elements
    this.elements = {
      // Metric values
      totalExecutions: document.getElementById('totalExecutions'),
      successRate: document.getElementById('successRate'),
      avgDuration: document.getElementById('avgDuration'),
      totalTokens: document.getElementById('totalTokens'),
      tokensSavedFromCache: document.getElementById('tokensSavedFromCache'),
      cacheHitRate: document.getElementById('cacheHitRate'),

      // UI elements
      refreshButton: document.getElementById('refreshDashboard'),
      periodSelector: document.getElementById('periodSelector'),

      // Dashboard container
      dashboardHome: document.querySelector('.dashboard-home')
    };

    // Create period selector if it doesn't exist
    this.createPeriodSelector();

    console.log('📋 Dashboard DOM elements initialized');
  }

  createPeriodSelector() {
    // Find dashboard actions container
    const dashboardActions = document.querySelector('.dashboard-actions');
    if (!dashboardActions) {
      console.warn('⚠️ Dashboard actions container not found');
      return;
    }

    // Check if period selector already exists
    if (document.getElementById('periodSelector')) {
      return;
    }

    // Create period selector
    const periodSelectorHTML = `
            <select id="periodSelector" class="dashboard-period-selector">
                ${this.availablePeriods.map(period =>
        `<option value="${period.value}" ${period.label === this.currentPeriod ? 'selected' : ''}>${period.label}</option>`
    ).join('')}
            </select>
        `;

    // Insert before refresh button
    const refreshButton = dashboardActions.querySelector('#refreshDashboard');
    if (refreshButton) {
      refreshButton.insertAdjacentHTML('beforebegin', periodSelectorHTML);
      this.elements.periodSelector = document.getElementById('periodSelector');
    }
  }

  setupEventListeners() {
    // Refresh button
    if (this.elements.refreshButton) {
      this.elements.refreshButton.addEventListener('click', () => {
        this.refreshDashboard();
      });
    }

    // Period selector
    if (this.elements.periodSelector) {
      this.elements.periodSelector.addEventListener('change', (e) => {
        this.handlePeriodChange(e.target.value);
      });
    }

    // Action cards click handling
    const actionCards = document.querySelectorAll('.action-card-simple[data-action]');
    actionCards.forEach(card => {
      card.addEventListener('click', () => {
        const action = card.dataset.action;
        this.handleActionClick(action);
      });
    });

    // Visibility change - pause/resume auto-refresh
    document.addEventListener('visibilitychange', () => {
      if (document.hidden) {
        this.pauseAutoRefresh();
      } else {
        this.resumeAutoRefresh();
      }
    });

    console.log('👂 Dashboard event listeners set up');
  }

  async loadDashboardData(period = null) {
    if (this.isLoading) return;

    try {
      this.setLoadingState(true);
      console.log('📊 Loading dashboard metrics...', {period: period || this.currentPeriod});

      // Get current period days for API call
      const periodDays = this.getPeriodDays(period || this.currentPeriod);

      // Build API endpoint with period parameter
      const endpoint = `/prompts/dashboard-metrics?days=${periodDays}`;

      // Fetch dashboard metrics from API with correct path
      const response = await this.apiService.get(endpoint);

      console.log('📊 API Response:', response);

      // API returns data directly, not wrapped in data field
      if (response && typeof response === 'object' && response.totalExecutions !== undefined) {
        // Use the response directly as it contains the metrics
        this.metrics = response;
        this.updateDashboardUI(this.metrics);
               
        // Load additional data
        await this.loadAdditionalMetrics();

        console.log('✅ Dashboard data loaded successfully:', this.metrics);

        if (this.notificationService) {
          this.notificationService.show(`Dashboard refreshed (${this.currentPeriod})`, 'success', 2000);
        }
      } else {
        // Handle case where API returns successfully but with no data
        console.warn('⚠️ API returned empty or invalid data, using default values. Response:', response);
        this.metrics = this.getDefaultMetrics();
        this.updateDashboardUI(this.metrics);

        if (this.notificationService) {
          this.notificationService.show('No execution data yet - showing default values', 'info', 3000);
        }
      }

    } catch (error) {
      console.error('❌ Failed to load dashboard data:', error);
      console.warn('📊 Using default metrics due to API error');

      // Use default metrics instead of showing error
      this.metrics = this.getDefaultMetrics();
      this.updateDashboardUI(this.metrics);

      if (this.notificationService) {
        this.notificationService.show('Using default values - no execution history found', 'warning', 4000);
      }
    } finally {
      this.setLoadingState(false);
    }
  }

  async loadAdditionalMetrics() {
    try {
      // Load template count
      const templatesResponse = await this.apiService.get('/prompts/templates?size=1&page=0');
      if (templatesResponse?.data?.totalElements !== undefined) {
        this.updateElement('promptTemplatesCount', `${templatesResponse.data.totalElements} templates`);
      }

      // Calculate execution change percentage (mock for now)
      const changePercent = this.calculateExecutionChange();
      this.updateExecutionChange(changePercent);

    } catch (error) {
      console.warn('⚠️ Failed to load additional metrics:', error);
    }
  }

  handlePeriodChange(selectedDays) {
    // Find the period label from value
    const selectedPeriod = this.availablePeriods.find(p => p.value === selectedDays);
    if (selectedPeriod) {
      this.currentPeriod = selectedPeriod.label;
      console.log('📅 Period changed to:', this.currentPeriod);

      // Reload dashboard data with new period
      this.loadDashboardData(this.currentPeriod);

      if (this.notificationService) {
        this.notificationService.show(`Period changed to ${this.currentPeriod}`, 'info', 2000);
      }
    }
  }

  getPeriodDays(periodLabel) {
    const period = this.availablePeriods.find(p => p.label === periodLabel);
    return period ? period.value : '7'; // Default to 7 days
  }

  updateDashboardUI(metrics) {
    // Update metric values
    this.updateElement('totalExecutions', this.formatNumber(metrics.totalExecutions || 0));
    this.updateElement('successRate', (metrics.successRate || 0).toFixed(1));
    this.updateElement('avgDuration', Math.round(metrics.avgDuration || 0));
    this.updateElement('totalTokens', this.formatNumber(metrics.totalTokens || 0));
    this.updateElement('tokensSavedFromCache', this.formatNumber(metrics.tokensSavedFromCache || 0));
    this.updateElement('cacheHitRate', (metrics.cacheHitRate || 0).toFixed(1) + '%');

    console.log('🎨 Dashboard UI updated with new metrics including token usage and cache hit rate');
  }

  updateElement(elementId, value) {
    const element = this.elements[elementId];
    if (element) {
      // Add animation class
      element.classList.add('updating');

      setTimeout(() => {
        element.textContent = value;
        element.classList.remove('updating');
        element.classList.add('updated');

        setTimeout(() => {
          element.classList.remove('updated');
        }, 300);
      }, 100);
    }
  }

  updateSuccessRateBar(percentage) {
    if (this.elements.progressFill) {
      this.elements.progressFill.style.width = `${Math.min(percentage, 100)}%`;

      // Color coding based on success rate
      const fill = this.elements.progressFill;
      fill.classList.remove('success', 'warning', 'error');

      if (percentage >= 90) {
        fill.classList.add('success');
      } else if (percentage >= 70) {
        fill.classList.add('warning');
      } else {
        fill.classList.add('error');
      }
    }
  }

  updateExecutionChange(changePercent) {
    const element = this.elements.executionChange;
    if (element) {
      const isPositive = changePercent >= 0;
      const icon = isPositive ? '↗️' : '↘️';
      const sign = isPositive ? '+' : '';

      element.textContent = `${icon} ${sign}${changePercent.toFixed(1)}%`;
      element.classList.remove('positive', 'negative');
      element.classList.add(isPositive ? 'positive' : 'negative');
    }
  }

  updateSystemStatus(status) {
    if (this.elements.systemStatus) {
      this.elements.systemStatus.textContent = status;
      this.elements.systemStatus.className = `status-${status.toLowerCase()}`;
    }
  }

  setLoadingState(loading) {
    this.isLoading = loading;

    if (this.elements.dashboardHome) {
      this.elements.dashboardHome.classList.toggle('dashboard-loading', loading);
    }

    if (this.elements.refreshButton) {
      this.elements.refreshButton.disabled = loading;
      this.elements.refreshButton.textContent = loading ? '🔄 Loading...' : '🔄 Refresh';
    }

    // Add loading animation to metric numbers
    Object.keys(this.elements).forEach(key => {
      if (key.includes('totalExecutions') || key.includes('successRate') ||
          key.includes('avgDuration') || key.includes('totalTokens') || key.includes('tokensSavedFromCache')) {
        const element = this.elements[key];
        if (element) {
          element.classList.toggle('loading', loading);
        }
      }
    });
  }

  async refreshDashboard() {
    console.log('🔄 Manual dashboard refresh triggered');
    await this.loadDashboardData();
  }

  startAutoRefresh() {
    if (this.refreshInterval) {
      clearInterval(this.refreshInterval);
    }

    this.refreshInterval = setInterval(() => {
      if (!document.hidden && !this.isLoading) {
        this.loadDashboardData();
      }
    }, this.refreshRate);

    console.log(`⏰ Auto-refresh started (${this.refreshRate / 1000}s interval)`);
  }

  pauseAutoRefresh() {
    if (this.refreshInterval) {
      clearInterval(this.refreshInterval);
      this.refreshInterval = null;
      console.log('⏸️ Auto-refresh paused');
    }
  }

  resumeAutoRefresh() {
    if (this.autoRefresh && !this.refreshInterval) {
      this.startAutoRefresh();
      console.log('▶️ Auto-refresh resumed');
    }
  }

  stopAutoRefresh() {
    this.pauseAutoRefresh();
    this.autoRefresh = false;
    console.log('⏹️ Auto-refresh stopped');
  }

  handleActionClick(action) {
    console.log(`🎯 Action clicked: ${action}`);

    switch (action) {
      case 'execute':
        // Navigate to prompts with execute focus
        if (window.app) {
          window.app.router.navigate('/prompts');
        }
        break;
      case 'create':
        // Navigate to prompts with create focus
        if (window.app) {
          window.app.router.navigate('/prompts');
        }
        break;
      default:
        console.warn('Unknown action:', action);
    }
  }

  handleError(message, error) {
    console.error(`❌ Dashboard Error: ${message}`, error);

    if (this.notificationService) {
      this.notificationService.show(message, 'error');
    }

    // Emit error event
    if (this.eventBus) {
      this.eventBus.emit('dashboard:error', {message, error});
    }
  }

  // Default metrics for when no data is available
  getDefaultMetrics() {
    return {
      totalExecutions: 0,
      successRate: 0.0,
      avgDuration: 0,
      totalTokens: 0,
      tokensSavedFromCache: 0,
      weeklyExecutions: 0,
      dailyExecutions: 0,
      cacheHitRate: 0.0,
      period: 'No data available'
    };
  }

  // Utility methods
  formatNumber(num) {
    if (typeof num !== 'number') return '-';

    if (num >= 1000000) {
      return (num / 1000000).toFixed(1) + 'M';
    } else if (num >= 1000) {
      return (num / 1000).toFixed(1) + 'K';
    }
    return num.toLocaleString();
  }

  formatCurrency(amount) {
    if (typeof amount !== 'number') return '$0.00';
    return new Intl.NumberFormat('en-US', {
      style: 'currency',
      currency: 'USD',
      minimumFractionDigits: 2
    }).format(amount);
  }

  calculateExecutionChange() {
    // Mock calculation - in real app, compare with previous period
    const weeklyExecutions = this.metrics.weeklyExecutions || 0;
    const dailyExecutions = this.metrics.dailyExecutions || 0;

    // Simple estimation based on daily vs weekly average
    const weeklyAverage = weeklyExecutions / 7;
    const changePercent = weeklyAverage > 0 ? ((dailyExecutions - weeklyAverage) / weeklyAverage) * 100 : 0;

    return Math.max(-100, Math.min(100, changePercent)); // Clamp between -100% and +100%
  }

  // Public API methods
  getMetrics() {
    return {...this.metrics};
  }

  setRefreshRate(seconds) {
    this.refreshRate = seconds * 1000;
    if (this.refreshInterval) {
      this.stopAutoRefresh();
      this.startAutoRefresh();
    }
    console.log(`⏰ Refresh rate updated to ${seconds}s`);
  }

  toggleAutoRefresh() {
    this.autoRefresh = !this.autoRefresh;
    if (this.autoRefresh) {
      this.startAutoRefresh();
    } else {
      this.stopAutoRefresh();
    }
    return this.autoRefresh;
  }

  // Cleanup
  destroy() {
    this.stopAutoRefresh();

    // Remove event listeners
    if (this.elements.refreshButton) {
      this.elements.refreshButton.removeEventListener('click', this.refreshDashboard);
    }

    console.log('🗑️ Dashboard Manager destroyed');
  }

  // Module info
  getInfo() {
    return {
      ...super.getInfo(),
      metrics: this.metrics,
      autoRefresh: this.autoRefresh,
      refreshRate: this.refreshRate,
      isLoading: this.isLoading
    };
  }
}

// Export for module usage
if (typeof module !== 'undefined' && module.exports) {
  module.exports = DashboardManager;
} else {
  window.DashboardManager = DashboardManager;
} 
