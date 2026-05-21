/**
 * Unified Message Handler for SSE and Conversation API
 * Handles both real-time SSE push and historical conversation messages with the same format
 */
class UnifiedMessageHandler {
  constructor(caseId) {
    this.caseId = caseId;
    this.eventSource = null;
    this.messageContainer = document.getElementById('conversation-container');
  }

  /**
   * Initialize SSE connection with unified message handling
   */
  initializeSSE() {
    const sseUrl = `/cases/${this.caseId}/stream`;
    this.eventSource = new EventSource(sseUrl);

    // ✅ Unified handling - all conversation events use the same format!
    this.eventSource.addEventListener('conversationMessage', (event) => {
      try {
        const conversationMessage = JSON.parse(event.data);
        this.displayMessage(conversationMessage, true); // isRealTime = true
      } catch (error) {
        console.error('Error parsing conversation message:', error);
      }
    });

    // Handle connection events
    this.eventSource.addEventListener('connected', (event) => {
      console.log('SSE connected:', event.data);
    });

    this.eventSource.onerror = (error) => {
      console.error('SSE connection error:', error);
    };
  }

  /**
   * Load historical conversation messages
   */
  async loadConversationHistory() {
    try {
      const response = await fetch(`/api/v1/cases/${this.caseId}/conversation`);
      const data = await response.json();

      // ✅ Same format handling - no conversion needed!
      data.messages.forEach(message => {
        this.displayMessage(message, false); // isRealTime = false
      });
    } catch (error) {
      console.error('Error loading conversation history:', error);
    }
  }

  /**
   * Universal message display method
   * Works for both SSE real-time and historical messages
   */
  displayMessage(conversationMessage, isRealTime = false) {
    const messageElement = document.createElement('div');
    messageElement.className = `conversation-message ${this.getMessageTypeClass(conversationMessage)}`;

    if (isRealTime) {
      messageElement.classList.add('new-message');
    }

    messageElement.innerHTML = `
            <div class="message-header">
                <div class="message-icon">
                    <i class="icon-${conversationMessage.icon || 'info'}"></i>
                </div>
                <div class="message-title">${conversationMessage.title || 'Message'}</div>
                <div class="message-timestamp">${this.formatTimestamp(conversationMessage.timestamp)}</div>
            </div>
            <div class="message-content">
                ${this.formatContent(conversationMessage.content)}
            </div>
            ${this.renderProgress(conversationMessage.progress)}
            ${this.renderActions(conversationMessage.actions)}
            ${this.renderMetadata(conversationMessage.metadata)}
        `;

    // Add status styling
    if (conversationMessage.status) {
      messageElement.classList.add(`status-${conversationMessage.status}`);
    }

    this.messageContainer.appendChild(messageElement);

    // Scroll to new message if it's real-time
    if (isRealTime) {
      messageElement.scrollIntoView({behavior: 'smooth'});

      // Add notification effect
      setTimeout(() => {
        messageElement.classList.remove('new-message');
      }, 2000);
    }
  }

  /**
   * Get CSS class for message type
   */
  getMessageTypeClass(message) {
    // Determine message type from metadata or defaults
    const messageType = message.metadata?.messageType || 'system';
    return `message-type-${messageType.toLowerCase()}`;
  }

  /**
   * Format message content (supports markdown)
   */
  formatContent(content) {
    if (!content) return '';

    // Simple markdown support
    return content
        .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')
        .replace(/\*(.*?)\*/g, '<em>$1</em>')
        .replace(/\n/g, '<br>');
  }

  /**
   * Render progress bar if available
   */
  renderProgress(progress) {
    if (!progress && progress !== 0) return '';

    return `
            <div class="message-progress">
                <div class="progress-bar">
                    <div class="progress-fill" style="width: ${progress}%"></div>
                </div>
                <span class="progress-text">${progress}%</span>
            </div>
        `;
  }

  /**
   * Render action buttons
   */
  renderActions(actions) {
    if (!actions || actions.length === 0) return '';

    const actionButtons = actions.map(action => `
            <button class="action-btn action-${action.style || 'default'}" 
                    onclick="window.messageHandler.handleAction('${action.action}', ${JSON.stringify(action.parameters).replace(/"/g, '&quot;')})">
                ${action.label}
            </button>
        `).join('');

    return `<div class="message-actions">${actionButtons}</div>`;
  }

  /**
   * Render metadata (optional, collapsible)
   */
  renderMetadata(metadata) {
    if (!metadata || Object.keys(metadata).length === 0) return '';

    return `
            <div class="message-metadata" style="display: none;">
                <pre>${JSON.stringify(metadata, null, 2)}</pre>
            </div>
        `;
  }

  /**
   * Handle action button clicks
   */
  handleAction(actionType, parameters) {
    console.log('Action triggered:', actionType, parameters);

    switch (actionType) {
      case 'retry_document_processing':
        this.retryDocumentProcessing(parameters.documentId);
        break;
      case 'view_details':
        this.viewDetails(parameters);
        break;
      case 'dismiss':
        this.dismissMessage(parameters.messageId);
        break;
      default:
        console.warn('Unknown action type:', actionType);
    }
  }

  /**
   * Format timestamp for display
   */
  formatTimestamp(timestamp) {
    if (!timestamp) return '';

    const date = new Date(timestamp);
    const now = new Date();
    const diffMs = now - date;
    const diffMins = Math.floor(diffMs / 60000);

    if (diffMins < 1) return 'Just now';
    if (diffMins < 60) return `${diffMins} minutes ago`;
    if (diffMins < 1440) return `${Math.floor(diffMins / 60)} hours ago`;

    return date.toLocaleDateString() + ' ' + date.toLocaleTimeString();
  }

  /**
   * Close SSE connection
   */
  close() {
    if (this.eventSource) {
      this.eventSource.close();
      this.eventSource = null;
    }
  }
}

// Export for use in other modules
window.UnifiedMessageHandler = UnifiedMessageHandler; 