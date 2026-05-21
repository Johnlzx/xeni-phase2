/**
 * DOM and UI Utilities
 * Extracted and enhanced from legacy prompt-management.js
 */
class DOMUtils {
  /**
   * Safely get element by ID with error handling
   * @param {string} id - Element ID
   * @returns {Element|null} DOM element or null
   */
  static getElementById(id) {
    try {
      return document.getElementById(id);
    } catch (error) {
      console.warn(`⚠️ Element not found: #${id}`, error);
      return null;
    }
  }

  /**
   * Safely query selector with error handling
   * @param {string} selector - CSS selector
   * @param {Element} context - Search context (default: document)
   * @returns {Element|null} DOM element or null
   */
  static querySelector(selector, context = document) {
    try {
      return context.querySelector(selector);
    } catch (error) {
      console.warn(`⚠️ Element not found: ${selector}`, error);
      return null;
    }
  }

  /**
   * Safely query all selectors with error handling
   * @param {string} selector - CSS selector
   * @param {Element} context - Search context (default: document)
   * @returns {NodeList} DOM elements
   */
  static querySelectorAll(selector, context = document) {
    try {
      return context.querySelectorAll(selector);
    } catch (error) {
      console.warn(`⚠️ Elements not found: ${selector}`, error);
      return [];
    }
  }

  /**
   * Create element with attributes and content
   * @param {string} tagName - HTML tag name
   * @param {Object} attributes - Element attributes
   * @param {string|Element|Array} content - Element content
   * @returns {Element} Created element
   */
  static createElement(tagName, attributes = {}, content = null) {
    const element = document.createElement(tagName);

    // Set attributes
    Object.entries(attributes).forEach(([key, value]) => {
      if (key === 'className') {
        element.className = value;
      } else if (key === 'innerHTML') {
        element.innerHTML = value;
      } else if (key === 'textContent') {
        element.textContent = value;
      } else {
        element.setAttribute(key, value);
      }
    });

    // Set content
    if (content !== null) {
      if (typeof content === 'string') {
        element.textContent = content;
      } else if (content instanceof Element) {
        element.appendChild(content);
      } else if (Array.isArray(content)) {
        content.forEach(item => {
          if (typeof item === 'string') {
            element.appendChild(document.createTextNode(item));
          } else if (item instanceof Element) {
            element.appendChild(item);
          }
        });
      }
    }

    return element;
  }

  /**
   * Show element with optional animation
   * @param {Element|string} element - Element or selector
   * @param {string} animation - CSS animation class
   */
  static show(element, animation = 'fadeIn') {
    const el = typeof element === 'string' ? this.querySelector(element) : element;
    if (!el) return;

    el.style.display = '';
    if (animation) {
      el.classList.add(animation);
      el.addEventListener('animationend', () => {
        el.classList.remove(animation);
      }, {once: true});
    }
  }

  /**
   * Hide element with optional animation
   * @param {Element|string} element - Element or selector
   * @param {string} animation - CSS animation class
   */
  static hide(element, animation = 'fadeOut') {
    const el = typeof element === 'string' ? this.querySelector(element) : element;
    if (!el) return;

    if (animation) {
      el.classList.add(animation);
      el.addEventListener('animationend', () => {
        el.style.display = 'none';
        el.classList.remove(animation);
      }, {once: true});
    } else {
      el.style.display = 'none';
    }
  }

  /**
   * Toggle element visibility
   * @param {Element|string} element - Element or selector
   * @param {string} showAnimation - Show animation class
   * @param {string} hideAnimation - Hide animation class
   */
  static toggle(element, showAnimation = 'fadeIn', hideAnimation = 'fadeOut') {
    const el = typeof element === 'string' ? this.querySelector(element) : element;
    if (!el) return;

    if (el.style.display === 'none' || !el.style.display) {
      this.show(el, showAnimation);
    } else {
      this.hide(el, hideAnimation);
    }
  }

  /**
   * Animate element with CSS classes
   * @param {Element|string} element - Element or selector
   * @param {string} animationClass - Animation CSS class
   * @param {Function} callback - Callback function
   */
  static animate(element, animationClass, callback = null) {
    const el = typeof element === 'string' ? this.querySelector(element) : element;
    if (!el) return;

    const handleAnimationEnd = () => {
      el.classList.remove(animationClass);
      el.removeEventListener('animationend', handleAnimationEnd);
      if (callback) callback();
    };

    el.addEventListener('animationend', handleAnimationEnd);
    el.classList.add(animationClass);
  }

  /**
   * Smooth scroll to element
   * @param {Element|string} element - Element or selector
   * @param {Object} options - Scroll options
   */
  static scrollTo(element, options = {}) {
    const el = typeof element === 'string' ? this.querySelector(element) : element;
    if (!el) return;

    const defaultOptions = {
      behavior: 'smooth',
      block: 'start',
      inline: 'nearest'
    };

    el.scrollIntoView({...defaultOptions, ...options});
  }

  /**
   * Get element position relative to viewport
   * @param {Element|string} element - Element or selector
   * @returns {Object} Position coordinates
   */
  static getElementPosition(element) {
    const el = typeof element === 'string' ? this.querySelector(element) : element;
    if (!el) return {top: 0, left: 0, width: 0, height: 0};

    const rect = el.getBoundingClientRect();
    return {
      top: rect.top,
      left: rect.left,
      right: rect.right,
      bottom: rect.bottom,
      width: rect.width,
      height: rect.height,
      centerX: rect.left + rect.width / 2,
      centerY: rect.top + rect.height / 2
    };
  }

  /**
   * Check if element is in viewport
   * @param {Element|string} element - Element or selector
   * @param {number} threshold - Visibility threshold (0-1)
   * @returns {boolean} True if element is visible
   */
  static isInViewport(element, threshold = 0) {
    const el = typeof element === 'string' ? this.querySelector(element) : element;
    if (!el) return false;

    const rect = el.getBoundingClientRect();
    const windowHeight = window.innerHeight || document.documentElement.clientHeight;
    const windowWidth = window.innerWidth || document.documentElement.clientWidth;

    const vertInView = (rect.top <= windowHeight) && ((rect.top + rect.height) >= 0);
    const horInView = (rect.left <= windowWidth) && ((rect.left + rect.width) >= 0);

    return vertInView && horInView;
  }

  /**
   * Copy text to clipboard
   * @param {string} text - Text to copy
   * @returns {Promise<boolean>} Success status
   */
  static async copyToClipboard(text) {
    try {
      if (navigator.clipboard && window.isSecureContext) {
        await navigator.clipboard.writeText(text);
        return true;
      } else {
        // Fallback for older browsers
        const textArea = document.createElement('textarea');
        textArea.value = text;
        textArea.style.position = 'fixed';
        textArea.style.left = '-999999px';
        textArea.style.top = '-999999px';
        document.body.appendChild(textArea);
        textArea.focus();
        textArea.select();

        const success = document.execCommand('copy');
        document.body.removeChild(textArea);
        return success;
      }
    } catch (error) {
      console.error('❌ Failed to copy to clipboard:', error);
      return false;
    }
  }

  /**
   * Debounce function calls
   * @param {Function} func - Function to debounce
   * @param {number} delay - Debounce delay in milliseconds
   * @returns {Function} Debounced function
   */
  static debounce(func, delay) {
    let timeoutId;
    return function (...args) {
      clearTimeout(timeoutId);
      timeoutId = setTimeout(() => func.apply(this, args), delay);
    };
  }

  /**
   * Throttle function calls
   * @param {Function} func - Function to throttle
   * @param {number} limit - Throttle limit in milliseconds
   * @returns {Function} Throttled function
   */
  static throttle(func, limit) {
    let inThrottle;
    return function (...args) {
      if (!inThrottle) {
        func.apply(this, args);
        inThrottle = true;
        setTimeout(() => inThrottle = false, limit);
      }
    };
  }

  /**
   * Wait for element to appear in DOM
   * @param {string} selector - CSS selector
   * @param {number} timeout - Timeout in milliseconds
   * @returns {Promise<Element>} Promise that resolves with element
   */
  static waitForElement(selector, timeout = 5000) {
    return new Promise((resolve, reject) => {
      const element = this.querySelector(selector);
      if (element) {
        resolve(element);
        return;
      }

      const observer = new MutationObserver(() => {
        const element = this.querySelector(selector);
        if (element) {
          observer.disconnect();
          resolve(element);
        }
      });

      observer.observe(document.body, {
        childList: true,
        subtree: true
      });

      setTimeout(() => {
        observer.disconnect();
        reject(new Error(`Element ${selector} not found within ${timeout}ms`));
      }, timeout);
    });
  }

  /**
   * Format file size for display
   * @param {number} bytes - File size in bytes
   * @returns {string} Formatted file size
   */
  static formatFileSize(bytes) {
    if (bytes === 0) return '0 Bytes';

    const k = 1024;
    const sizes = ['Bytes', 'KB', 'MB', 'GB', 'TB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));

    return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i];
  }

  /**
   * Format date for display
   * @param {string|Date} date - Date to format
   * @param {Object} options - Formatting options
   * @returns {string} Formatted date
   */
  static formatDate(date, options = {}) {
    if (!date) return '';

    const dateObj = typeof date === 'string' ? new Date(date) : date;
    if (isNaN(dateObj.getTime())) return 'Invalid Date';

    const defaultOptions = {
      year: 'numeric',
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    };

    return dateObj.toLocaleDateString('en-US', {...defaultOptions, ...options});
  }

  /**
   * Escape HTML to prevent XSS
   * @param {string} text - Text to escape
   * @returns {string} Escaped text
   */
  static escapeHtml(text) {
    if (typeof text !== 'string') return '';

    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
  }

  /**
   * Get form data as object
   * @param {Element|string} form - Form element or selector
   * @returns {Object} Form data
   */
  static getFormData(form) {
    const formEl = typeof form === 'string' ? this.querySelector(form) : form;
    if (!formEl) return {};

    const formData = new FormData(formEl);
    const data = {};

    for (let [key, value] of formData.entries()) {
      if (data[key]) {
        // Handle multiple values (like checkboxes)
        if (Array.isArray(data[key])) {
          data[key].push(value);
        } else {
          data[key] = [data[key], value];
        }
      } else {
        data[key] = value;
      }
    }

    return data;
  }

  /**
   * Set form data from object
   * @param {Element|string} form - Form element or selector
   * @param {Object} data - Data to populate
   */
  static setFormData(form, data) {
    const formEl = typeof form === 'string' ? this.querySelector(form) : form;
    if (!formEl || !data) return;

    Object.entries(data).forEach(([key, value]) => {
      const field = formEl.querySelector(`[name="${key}"]`);
      if (field) {
        if (field.type === 'checkbox' || field.type === 'radio') {
          field.checked = !!value;
        } else {
          field.value = value;
        }
      }
    });
  }

  /**
   * Clear form data
   * @param {Element|string} form - Form element or selector
   */
  static clearForm(form) {
    const formEl = typeof form === 'string' ? this.querySelector(form) : form;
    if (!formEl) return;

    const inputs = formEl.querySelectorAll('input, select, textarea');
    inputs.forEach(input => {
      if (input.type === 'checkbox' || input.type === 'radio') {
        input.checked = false;
      } else {
        input.value = '';
      }
    });
  }

  /**
   * Add loading state to element
   * @param {Element|string} element - Element or selector
   * @param {string} text - Loading text
   */
  static setLoadingState(element, text = 'Loading...') {
    const el = typeof element === 'string' ? this.querySelector(element) : element;
    if (!el) return;

    el.disabled = true;
    el.dataset.originalText = el.textContent;
    el.textContent = text;
    el.classList.add('loading');
  }

  /**
   * Remove loading state from element
   * @param {Element|string} element - Element or selector
   */
  static removeLoadingState(element) {
    const el = typeof element === 'string' ? this.querySelector(element) : element;
    if (!el) return;

    el.disabled = false;
    if (el.dataset.originalText) {
      el.textContent = el.dataset.originalText;
      delete el.dataset.originalText;
    }
    el.classList.remove('loading');
  }

  /**
   * Check if element is visible
   * @param {Element|string} element - Element or selector
   * @returns {boolean} True if visible
   */
  static isVisible(element) {
    const el = typeof element === 'string' ? this.querySelector(element) : element;
    if (!el) return false;

    return !!(el.offsetWidth || el.offsetHeight || el.getClientRects().length);
  }

  /**
   * Get all parent elements
   * @param {Element} element - Element
   * @returns {Array<Element>} Parent elements
   */
  static getParents(element) {
    const parents = [];
    let current = element.parentElement;

    while (current) {
      parents.push(current);
      current = current.parentElement;
    }

    return parents;
  }

  /**
   * Check if element matches selector
   * @param {Element} element - Element to check
   * @param {string} selector - CSS selector
   * @returns {boolean} True if matches
   */
  static matches(element, selector) {
    if (!element || !selector) return false;

    return element.matches ? element.matches(selector) :
        element.msMatchesSelector ? element.msMatchesSelector(selector) : false;
  }

  /**
   * Get the closest ancestor that matches selector
   * @param {Element} element - Starting element
   * @param {string} selector - CSS selector
   * @returns {Element|null} Closest matching ancestor
   */
  static closest(element, selector) {
    if (!element || !selector) return null;

    if (element.closest) {
      return element.closest(selector);
    }

    // Fallback for older browsers
    let current = element;
    while (current && current !== document) {
      if (this.matches(current, selector)) {
        return current;
      }
      current = current.parentElement;
    }

    return null;
  }

  /**
   * Sleep/delay utility
   * @param {number} ms - Milliseconds to wait
   * @returns {Promise<void>} Promise that resolves after delay
   */
  static sleep(ms) {
    return new Promise(resolve => setTimeout(resolve, ms));
  }
}

// Export for ES6 modules
if (typeof module !== 'undefined' && module.exports) {
  module.exports = DOMUtils;
}

// Global assignment for legacy compatibility
window.DOMUtils = DOMUtils; 