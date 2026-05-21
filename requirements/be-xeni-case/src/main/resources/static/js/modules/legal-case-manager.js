/**
 * Legal Case Manager Module
 * Handles document upload, case management, and AI conversation
 */
class LegalCaseManager {
  constructor(options) {
    this.container = options.container;
    this.apiService = options.apiService;
    this.notificationService = options.notificationService;
    this.currentCaseId = null;
    this.eventSource = null;
    this.files = [];

    // DOM references
    this.elements = {};
  }

  async init() {
    console.log('Initializing Legal Case Manager...');
    this.initializeElements();
    this.attachEventListeners();
    await this.loadCases();
  }

  initializeElements() {
    // Case selection
    this.elements.caseSelect = document.getElementById('caseSelect');
    this.elements.createCaseBtn = document.getElementById('createCaseBtn');
    this.elements.caseInfo = document.getElementById('caseInfo');

    // File upload
    this.elements.uploadDropzone = document.getElementById('uploadDropzone');
    this.elements.fileInput = document.getElementById('fileInput');
    this.elements.fileList = document.getElementById('fileList');
    this.elements.documentDescription = document.getElementById('documentDescription');

    // Actions
    this.elements.clearAllBtn = document.getElementById('clearAllBtn');
    this.elements.uploadBtn = document.getElementById('uploadBtn');

    // Progress & events
    this.elements.progressList = document.getElementById('progressList');
    this.elements.eventLog = document.getElementById('eventLog');

    // Conversation
    this.elements.conversationContainer = document.getElementById('conversationContainer');
    this.elements.conversationInput = document.getElementById('conversationInput');
    this.elements.sendMessageBtn = document.getElementById('sendMessageBtn');
    this.elements.generateImageBtn = document.getElementById('generateImageBtn');

    // Image modal
    this.elements.imageModal = document.getElementById('imageModal');
    this.elements.modalImage = document.getElementById('modalImage');
    this.elements.closeModal = document.querySelector('.close-modal');
  }

  attachEventListeners() {
    // Case selection
    this.elements.caseSelect.addEventListener('change', (e) => this.onCaseSelected(e.target.value));
    this.elements.createCaseBtn.addEventListener('click', () => this.createNewCase());

    // File upload
    this.elements.uploadDropzone.addEventListener('click', () => this.elements.fileInput.click());
    this.elements.uploadDropzone.addEventListener('dragover', (e) => this.onDragOver(e));
    this.elements.uploadDropzone.addEventListener('drop', (e) => this.onDrop(e));
    this.elements.fileInput.addEventListener('change', (e) => this.onFilesSelected(e.target.files));

    // Actions
    this.elements.clearAllBtn.addEventListener('click', () => this.clearAllFiles());
    this.elements.uploadBtn.addEventListener('click', () => this.uploadFiles());

    // Conversation
    this.elements.sendMessageBtn.addEventListener('click', () => this.sendMessage());
    this.elements.conversationInput.addEventListener('keypress', (e) => {
      if (e.key === 'Enter' && !e.shiftKey) {
        e.preventDefault();
        this.sendMessage();
      }
    });
    this.elements.generateImageBtn.addEventListener('click', () => this.generateImage());

    // Image modal
    this.elements.closeModal.addEventListener('click', () => this.closeImageModal());
    this.elements.imageModal.addEventListener('click', (e) => {
      if (e.target === this.elements.imageModal) {
        this.closeImageModal();
      }
    });
  }

  async loadCases() {
    try {
      const response = await fetch('/api/v1/cases');
      const cases = await response.json();

      this.elements.caseSelect.innerHTML = '<option value="">Select a case...</option>';
      cases.content.forEach(caseItem => {
        const option = document.createElement('option');
        option.value = caseItem.id;
        option.textContent = `${caseItem.reference} - ${caseItem.visaType || 'Unknown'}`;
        this.elements.caseSelect.appendChild(option);
      });
    } catch (error) {
      console.error('Failed to load cases:', error);
      this.notificationService.show('Failed to load cases', 'error');
    }
  }

  async onCaseSelected(caseId) {
    if (!caseId) {
      this.currentCaseId = null;
      this.elements.uploadBtn.disabled = true;
      return;
    }

    this.currentCaseId = caseId;
    this.elements.uploadBtn.disabled = false;

    await this.loadCaseInfo(caseId);
    await this.loadConversation(caseId);
    this.connectSSE(caseId);
  }

  async loadCaseInfo(caseId) {
    try {
      const response = await fetch(`/api/v1/cases/${caseId}`);
      const caseData = await response.json();

      this.elements.caseInfo.innerHTML = `
        <div class="info-item">
          <span class="label">Reference:</span>
          <span class="value">${caseData.reference}</span>
        </div>
        <div class="info-item">
          <span class="label">Visa Type:</span>
          <span class="value">${caseData.visaType || 'N/A'}</span>
        </div>
        <div class="info-item">
          <span class="label">Status:</span>
          <span class="value">${caseData.status}</span>
        </div>
        <div class="info-item">
          <span class="label">Created:</span>
          <span class="value">${new Date(caseData.createdAt).toLocaleDateString()}</span>
        </div>
      `;
    } catch (error) {
      console.error('Failed to load case info:', error);
    }
  }

  async loadConversation(caseId) {
    try {
      const response = await fetch(`/cases/${caseId}/conversation?size=50`);
      const data = await response.json();

      this.elements.conversationContainer.innerHTML = '';

      if (data.messages && data.messages.length > 0) {
        data.messages.forEach(message => this.displayMessage(message, false));
      } else {
        this.elements.conversationContainer.innerHTML = '<div class="no-messages">No conversation yet. Start by uploading documents or sending a message.</div>';
      }

      this.scrollToBottom();
    } catch (error) {
      console.error('Failed to load conversation:', error);
      this.notificationService.show('Failed to load conversation', 'error');
    }
  }

  connectSSE(caseId) {
    // Close existing connection
    if (this.eventSource) {
      this.eventSource.close();
    }

    const sseUrl = `/cases/${caseId}/stream`;
    this.eventSource = new EventSource(sseUrl);

    this.eventSource.addEventListener('conversationMessage', (event) => {
      try {
        const message = JSON.parse(event.data);
        this.displayMessage(message, true);
      } catch (error) {
        console.error('Error parsing conversation message:', error);
      }
    });

    this.eventSource.addEventListener('connected', (event) => {
      console.log('SSE connected:', event.data);
    });

    this.eventSource.onerror = (error) => {
      console.error('SSE connection error:', error);
    };
  }

  displayMessage(message, isRealTime = false) {
    const messageEl = document.createElement('div');
    messageEl.className = `conversation-message message-${message.messageType?.toLowerCase() || 'system'}`;

    if (isRealTime) {
      messageEl.classList.add('new-message');
    }

    // Check for images in metadata
    const images = message.metadata?.images || [];
    const imageContent = images.length > 0 ? this.renderImages(images) : '';

    messageEl.innerHTML = `
      <div class="message-header">
        <div class="message-icon">${message.icon || '💬'}</div>
        <div class="message-title">${message.title || 'Message'}</div>
        <div class="message-time">${this.formatTimestamp(message.createdAt)}</div>
      </div>
      <div class="message-content">
        ${this.formatContent(message.content)}
        ${imageContent}
      </div>
      ${this.renderProgress(message.progress)}
      ${this.renderActions(message.actions)}
    `;

    this.elements.conversationContainer.appendChild(messageEl);

    if (isRealTime) {
      this.scrollToBottom();
      setTimeout(() => messageEl.classList.remove('new-message'), 2000);
    }
  }

  renderImages(images) {
    const thumbnails = images.map(img => `
      <div class="image-thumbnail" onclick="window.legalCaseManager.openImageModal('${img.url}')">
        <img src="${img.thumbnailUrl || img.url}" alt="${img.name || 'Image'}" />
        <div class="image-overlay">
          <span>🔍 Click to view</span>
        </div>
      </div>
    `).join('');

    return `<div class="message-images">${thumbnails}</div>`;
  }

  openImageModal(imageUrl) {
    this.elements.modalImage.src = imageUrl;
    this.elements.imageModal.style.display = 'block';
  }

  closeImageModal() {
    this.elements.imageModal.style.display = 'none';
    this.elements.modalImage.src = '';
  }

  formatContent(content) {
    if (!content) return '';
    return content
      .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')
      .replace(/\*(.*?)\*/g, '<em>$1</em>')
      .replace(/\n/g, '<br>');
  }

  formatTimestamp(timestamp) {
    if (!timestamp) return '';
    const date = new Date(timestamp);
    const now = new Date();
    const diffMs = now - date;
    const diffMins = Math.floor(diffMs / 60000);

    if (diffMins < 1) return 'Just now';
    if (diffMins < 60) return `${diffMins}m ago`;
    if (diffMins < 1440) return `${Math.floor(diffMins / 60)}h ago`;

    return date.toLocaleDateString();
  }

  renderProgress(progress) {
    if (progress === null || progress === undefined) return '';
    return `
      <div class="message-progress">
        <div class="progress-bar">
          <div class="progress-fill" style="width: ${progress}%"></div>
        </div>
        <span class="progress-text">${progress}%</span>
      </div>
    `;
  }

  renderActions(actions) {
    if (!actions || actions.length === 0) return '';

    const buttons = actions.map(action => `
      <button class="action-btn btn-${action.style || 'secondary'}"
              onclick="window.legalCaseManager.handleAction('${action.action}', ${JSON.stringify(action.parameters || {}).replace(/"/g, '&quot;')})">
        ${action.label}
      </button>
    `).join('');

    return `<div class="message-actions">${buttons}</div>`;
  }

  handleAction(actionType, parameters) {
    console.log('Action triggered:', actionType, parameters);
    // Implement action handlers
  }

  scrollToBottom() {
    this.elements.conversationContainer.scrollTop = this.elements.conversationContainer.scrollHeight;
  }

  async sendMessage() {
    const content = this.elements.conversationInput.value.trim();
    if (!content || !this.currentCaseId) return;

    try {
      const response = await fetch(`/cases/${this.currentCaseId}/conversation/messages/stream`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({
          message: content,
          messageType: 'USER'
        })
      });

      if (response.ok) {
        this.elements.conversationInput.value = '';
        // Message will be displayed via SSE
      } else {
        throw new Error('Failed to send message');
      }
    } catch (error) {
      console.error('Failed to send message:', error);
      this.notificationService.show('Failed to send message', 'error');
    }
  }

  async generateImage() {
    const prompt = this.elements.conversationInput.value.trim();
    if (!prompt || !this.currentCaseId) {
      this.notificationService.show('Please enter an image description', 'warning');
      return;
    }

    try {
      // Show generating message
      this.displayMessage({
        messageType: 'SYSTEM',
        icon: '🎨',
        title: 'AI Image Generation',
        content: `Generating image: "${prompt}"...`,
        createdAt: new Date().toISOString(),
        progress: 0
      }, true);

      const response = await fetch(`/cases/${this.currentCaseId}/conversation/messages/stream`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({
          message: prompt,
          messageType: 'USER',
          metadata: {
            action: 'GENERATE_IMAGE'
          }
        })
      });

      if (response.ok) {
        this.elements.conversationInput.value = '';
        this.notificationService.show('Image generation started', 'success');
      } else {
        throw new Error('Failed to generate image');
      }
    } catch (error) {
      console.error('Failed to generate image:', error);
      this.notificationService.show('Failed to generate image', 'error');
    }
  }

  // File upload methods
  onDragOver(e) {
    e.preventDefault();
    e.stopPropagation();
    this.elements.uploadDropzone.classList.add('dragover');
  }

  onDrop(e) {
    e.preventDefault();
    e.stopPropagation();
    this.elements.uploadDropzone.classList.remove('dragover');

    const files = Array.from(e.dataTransfer.files);
    this.onFilesSelected(files);
  }

  onFilesSelected(files) {
    this.files = Array.from(files);
    this.renderFileList();
    this.elements.uploadBtn.disabled = this.files.length === 0 || !this.currentCaseId;
  }

  renderFileList() {
    if (this.files.length === 0) {
      this.elements.fileList.style.display = 'none';
      return;
    }

    this.elements.fileList.style.display = 'block';
    this.elements.fileList.innerHTML = this.files.map((file, index) => `
      <div class="file-item">
        <div class="file-info">
          <div class="file-icon">📄</div>
          <div class="file-details">
            <div class="file-name">${file.name}</div>
            <div class="file-meta">${this.formatFileSize(file.size)}</div>
          </div>
        </div>
        <span class="file-status pending">Pending</span>
      </div>
    `).join('');
  }

  formatFileSize(bytes) {
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
  }

  async uploadFiles() {
    if (!this.currentCaseId || this.files.length === 0) return;

    const formData = new FormData();
    this.files.forEach(file => formData.append('files', file));

    const description = this.elements.documentDescription.value.trim();
    if (description) {
      formData.append('description', description);
    }

    try {
      const response = await fetch(`/api/v1/cases/${this.currentCaseId}/documents/upload`, {
        method: 'POST',
        body: formData
      });

      if (response.ok) {
        this.notificationService.show('Files uploaded successfully', 'success');
        this.clearAllFiles();
      } else {
        throw new Error('Upload failed');
      }
    } catch (error) {
      console.error('Failed to upload files:', error);
      this.notificationService.show('Failed to upload files', 'error');
    }
  }

  clearAllFiles() {
    this.files = [];
    this.elements.fileInput.value = '';
    this.elements.documentDescription.value = '';
    this.elements.fileList.style.display = 'none';
    this.elements.uploadBtn.disabled = true;
  }

  async createNewCase() {
    const reference = prompt('Enter case reference:');
    if (!reference) return;

    try {
      const response = await fetch('/api/v1/cases', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({
          reference: reference,
          status: 'DRAFT'
        })
      });

      if (response.ok) {
        const newCase = await response.json();
        this.notificationService.show('Case created successfully', 'success');
        await this.loadCases();
        this.elements.caseSelect.value = newCase.id;
        this.onCaseSelected(newCase.id);
      } else {
        throw new Error('Failed to create case');
      }
    } catch (error) {
      console.error('Failed to create case:', error);
      this.notificationService.show('Failed to create case', 'error');
    }
  }

  destroy() {
    if (this.eventSource) {
      this.eventSource.close();
    }
  }
}

window.LegalCaseManager = LegalCaseManager;
