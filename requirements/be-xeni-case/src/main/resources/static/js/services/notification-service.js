/**
 * Notification Service
 * Unified notification and messaging system
 */
class NotificationService {
  constructor() {
    this.container = null;
    this.notifications = new Map();
    this.defaultOptions = {
      duration: 5000,
      position: 'top-right',
      closable: true,
      animation: 'slide'
    };
    this.init();
  }

  init() {
    this.createContainer();
    this.setupStyles();
  }

  createContainer() {
    // Remove existing container if any
    const existing = document.getElementById('notification-container');
    if (existing) {
      existing.remove();
    }

    this.container = document.createElement('div');
    this.container.id = 'notification-container';
    this.container.className = 'notification-container';
    document.body.appendChild(this.container);
  }

  setupStyles() {
    if (document.getElementById('notification-styles')) {
      return;
    }

    const styles = document.createElement('style');
    styles.id = 'notification-styles';
    styles.textContent = `
            .notification-container {
                position: fixed;
                top: 20px;
                right: 20px;
                z-index: 10000;
                pointer-events: none;
            }

            .notification {
                pointer-events: all;
                background: white;
                border-radius: 8px;
                box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
                margin-bottom: 12px;
                overflow: hidden;
                position: relative;
                transform: translateX(100%);
                transition: all 0.3s ease;
                min-width: 300px;
                max-width: 400px;
            }

            .notification.show {
                transform: translateX(0);
            }

            .notification.hide {
                transform: translateX(100%);
                opacity: 0;
            }

            .notification-header {
                padding: 16px 20px 12px;
                display: flex;
                align-items: flex-start;
                gap: 12px;
            }

            .notification-icon {
                font-size: 20px;
                line-height: 1;
                margin-top: 2px;
            }

            .notification-content {
                flex: 1;
                min-width: 0;
            }

            .notification-title {
                font-weight: 600;
                font-size: 14px;
                margin: 0 0 4px 0;
                color: #1f2937;
            }

            .notification-message {
                font-size: 14px;
                line-height: 1.4;
                margin: 0;
                color: #6b7280;
            }

            .notification-close {
                background: none;
                border: none;
                cursor: pointer;
                padding: 4px;
                margin: -4px -8px -4px 8px;
                border-radius: 4px;
                color: #9ca3af;
                font-size: 16px;
                line-height: 1;
                transition: all 0.2s ease;
            }

            .notification-close:hover {
                background: #f3f4f6;
                color: #6b7280;
            }

            .notification-progress {
                position: absolute;
                bottom: 0;
                left: 0;
                height: 3px;
                background: rgba(0, 0, 0, 0.1);
                transform-origin: left;
                transition: transform linear;
            }

            /* Type-specific styles */
            .notification.type-success {
                border-left: 4px solid #059669;
            }
            .notification.type-success .notification-icon {
                color: #059669;
            }
            .notification.type-success .notification-progress {
                background: #059669;
            }

            .notification.type-error {
                border-left: 4px solid #dc2626;
            }
            .notification.type-error .notification-icon {
                color: #dc2626;
            }
            .notification.type-error .notification-progress {
                background: #dc2626;
            }

            .notification.type-warning {
                border-left: 4px solid #d97706;
            }
            .notification.type-warning .notification-icon {
                color: #d97706;
            }
            .notification.type-warning .notification-progress {
                background: #d97706;
            }

            .notification.type-info {
                border-left: 4px solid #2563eb;
            }
            .notification.type-info .notification-icon {
                color: #2563eb;
            }
            .notification.type-info .notification-progress {
                background: #2563eb;
            }

            @media (max-width: 480px) {
                .notification-container {
                    top: 10px;
                    right: 10px;
                    left: 10px;
                }
                
                .notification {
                    min-width: auto;
                    max-width: none;
                }
            }
        `;
    document.head.appendChild(styles);
  }

  show(message, type = 'info', options = {}) {
    const config = {...this.defaultOptions, ...options};
    const id = this.generateId();

    const notification = this.createNotification(id, message, type, config);
    this.container.appendChild(notification);
    this.notifications.set(id, {element: notification, config});

    // Trigger animation
    requestAnimationFrame(() => {
      notification.classList.add('show');
    });

    // Auto-close if duration is set
    if (config.duration > 0) {
      this.scheduleAutoClose(id, config.duration);
    }

    return id;
  }

  createNotification(id, message, type, config) {
    const notification = document.createElement('div');
    notification.className = `notification type-${type}`;
    notification.setAttribute('data-notification-id', id);

    const icon = this.getIcon(type);
    const title = config.title || this.getDefaultTitle(type);

    notification.innerHTML = `
            <div class="notification-header">
                <div class="notification-icon">${icon}</div>
                <div class="notification-content">
                    ${title ? `<div class="notification-title">${this.escapeHtml(title)}</div>` : ''}
                    <div class="notification-message">${this.escapeHtml(message)}</div>
                </div>
                ${config.closable ? '<button class="notification-close" type="button">&times;</button>' : ''}
            </div>
            ${config.duration > 0 ? '<div class="notification-progress"></div>' : ''}
        `;

    // Bind close event
    if (config.closable) {
      const closeBtn = notification.querySelector('.notification-close');
      closeBtn.addEventListener('click', () => this.close(id));
    }

    return notification;
  }

  getIcon(type) {
    const icons = {
      success: '✅',
      error: '❌',
      warning: '⚠️',
      info: 'ℹ️'
    };
    return icons[type] || icons.info;
  }

  getDefaultTitle(type) {
    const titles = {
      success: 'Success',
      error: 'Error',
      warning: 'Warning',
      info: 'Information'
    };
    return titles[type] || titles.info;
  }

  scheduleAutoClose(id, duration) {
    const notification = this.notifications.get(id);
    if (!notification) return;

    const progressBar = notification.element.querySelector('.notification-progress');
    if (progressBar) {
      progressBar.style.transition = `transform ${duration}ms linear`;
      progressBar.style.transform = 'scaleX(0)';
    }

    setTimeout(() => {
      this.close(id);
    }, duration);
  }

  close(id) {
    const notification = this.notifications.get(id);
    if (!notification) return;

    notification.element.classList.add('hide');

    setTimeout(() => {
      if (notification.element.parentNode) {
        notification.element.parentNode.removeChild(notification.element);
      }
      this.notifications.delete(id);
    }, 300);
  }

  closeAll() {
    this.notifications.forEach((_, id) => {
      this.close(id);
    });
  }

  update(id, message, options = {}) {
    const notification = this.notifications.get(id);
    if (!notification) return;

    const messageElement = notification.element.querySelector('.notification-message');
    if (messageElement) {
      messageElement.textContent = message;
    }

    if (options.title) {
      const titleElement = notification.element.querySelector('.notification-title');
      if (titleElement) {
        titleElement.textContent = options.title;
      }
    }
  }

  generateId() {
    return 'notification-' + Date.now() + '-' + Math.random().toString(36).substr(2, 9);
  }

  escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
  }

  // Convenient methods
  success(message, options = {}) {
    return this.show(message, 'success', options);
  }

  error(message, options = {}) {
    return this.show(message, 'error', {duration: 0, ...options});
  }

  warning(message, options = {}) {
    return this.show(message, 'warning', options);
  }

  info(message, options = {}) {
    return this.show(message, 'info', options);
  }

  // Progress notification
  progress(message, options = {}) {
    return this.show(message, 'info', {
      duration: 0,
      closable: false,
      ...options
    });
  }
}

// Export for use in other modules
if (typeof module !== 'undefined' && module.exports) {
  module.exports = NotificationService;
} else {
  window.NotificationService = NotificationService;
} 