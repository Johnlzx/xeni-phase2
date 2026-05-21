/**
 * Authentication Service
 * Handles user authentication, session management, and workspace context
 * Based on fe-legal-dashboard authentication implementation
 */
class AuthService {
  constructor(config = {}) {
    this.apiBaseUrl = config.apiBaseUrl || '';
    this.authHost = config.authHost || window.location.origin;
    this.workspaceIdKey = 'workspaceId';
    this.user = null;
    this.isAuthenticated = false;
    this.isLoading = false;

    console.log('🔐 AuthService initialized', {
      apiBaseUrl: this.apiBaseUrl,
      authHost: this.authHost
    });
  }

  /**
   * Initialize authentication - check current user session
   * @returns {Promise<Object|null>} Current user info or null if not authenticated
   */
  async init() {
    try {
      this.isLoading = true;
      const userInfo = await this.getCurrentUser();
      this.user = userInfo;
      this.isAuthenticated = !!userInfo;
      return userInfo;
    } catch (error) {
      console.error('❌ Auth initialization failed:', error);
      this.user = null;
      this.isAuthenticated = false;

      // If unauthorized, redirect to login
      if (error.status === 401) {
        await this.redirectToLogin();
      }

      throw error;
    } finally {
      this.isLoading = false;
    }
  }

  /**
   * Get current user information from Gateway
   * @returns {Promise<Object>} User information
   */
  async getCurrentUser() {
    try {
      // Call gateway's user info endpoint (not legalcase service)
      const response = await fetch('/api/users/me', {
        method: 'GET',
        headers: {
          'Accept': 'application/json',
          'Content-Type': 'application/json'
        },
        credentials: 'include' // Include cookies for authentication
      });

      if (!response.ok) {
        if (response.status === 401) {
          throw new AuthError('Unauthorized', 401);
        }
        throw new AuthError(`Failed to fetch user info: ${response.statusText}`, response.status);
      }

      const userInfo = await response.json();
      console.log('✅ User authenticated:', userInfo.email || userInfo.username);

      return userInfo;
    } catch (error) {
      console.error('❌ Failed to fetch user info:', error);
      throw error;
    }
  }

  /**
   * Logout user and redirect to login page
   * @returns {Promise<void>}
   */
  async logout() {
    try {
      console.log('🚪 Logging out user...');

      // Call gateway logout endpoint directly (no /api/legalcase prefix)
      await fetch('/logout', {
        method: 'POST',
        headers: {
          'Accept': 'application/json',
          'Content-Type': 'application/json'
        },
        credentials: 'include'
      });

      // Clear local state
      this.clearWorkspaceId();
      this.user = null;
      this.isAuthenticated = false;

      console.log('✅ Logout successful');

      // Redirect to login
      await this.redirectToLogin();

    } catch (error) {
      console.error('❌ Logout failed:', error);

      // Even if logout fails, clear local state and redirect
      this.clearWorkspaceId();
      this.user = null;
      this.isAuthenticated = false;
      await this.redirectToLogin();
    }
  }

  /**
   * Redirect to authentication server login page
   * @returns {Promise<void>}
   */
  async redirectToLogin() {
    const currentUrl = window.location.href;
    const loginUrl = `${this.authHost}/login?redirect_uri=${encodeURIComponent(currentUrl)}`;

    console.log('🔄 Redirecting to login:', loginUrl);

    // Clear workspace ID before redirecting
    this.clearWorkspaceId();

    // Redirect to login page
    window.location.replace(loginUrl);
  }

  /**
   * Get workspace ID from local storage
   * @returns {string|null} Workspace ID
   */
  getWorkspaceId() {
    try {
      const value = localStorage.getItem(this.workspaceIdKey);
      return value || null;
    } catch (error) {
      console.error('❌ Failed to get workspace ID:', error);
      return null;
    }
  }

  /**
   * Set workspace ID in local storage
   * @param {string} workspaceId - Workspace ID
   */
  setWorkspaceId(workspaceId) {
    try {
      if (workspaceId) {
        localStorage.setItem(this.workspaceIdKey, workspaceId);
        console.log('✅ Workspace ID set:', workspaceId);
      }
    } catch (error) {
      console.error('❌ Failed to set workspace ID:', error);
    }
  }

  /**
   * Clear workspace ID from local storage
   */
  clearWorkspaceId() {
    try {
      localStorage.removeItem(this.workspaceIdKey);
      console.log('🗑️ Workspace ID cleared');
    } catch (error) {
      console.error('❌ Failed to clear workspace ID:', error);
    }
  }

  /**
   * Get current user info
   * @returns {Object|null} Current user or null
   */
  getUser() {
    return this.user;
  }

  /**
   * Check if user is authenticated
   * @returns {boolean} Authentication status
   */
  isUserAuthenticated() {
    return this.isAuthenticated;
  }

  /**
   * Check if authentication is in progress
   * @returns {boolean} Loading status
   */
  isAuthLoading() {
    return this.isLoading;
  }

  /**
   * Add workspace ID to request headers
   * @param {Object} headers - Existing headers
   * @returns {Object} Headers with workspace ID
   */
  addWorkspaceHeader(headers = {}) {
    const workspaceId = this.getWorkspaceId();
    if (workspaceId) {
      return {
        ...headers,
        'X-Workspace-Id': workspaceId
      };
    }
    return headers;
  }

  /**
   * Handle authentication errors
   * @param {Error} error - Error object
   */
  handleAuthError(error) {
    if (error.status === 401) {
      console.warn('⚠️ Unauthorized access - redirecting to login');
      this.redirectToLogin();
    } else if (error.status === 403) {
      console.warn('⚠️ Forbidden access');
      // Could show a forbidden page or message
    }
  }
}

/**
 * Custom Authentication Error class
 */
class AuthError extends Error {
  constructor(message, status) {
    super(message);
    this.name = 'AuthError';
    this.status = status;
    this.timestamp = Date.now();
  }
}

// Export for ES6 modules
if (typeof module !== 'undefined' && module.exports) {
  module.exports = { AuthService, AuthError };
}

// Global assignment for legacy compatibility
window.AuthService = AuthService;
window.AuthError = AuthError;
