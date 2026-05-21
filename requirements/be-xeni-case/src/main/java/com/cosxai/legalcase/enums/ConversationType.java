package com.cosxai.legalcase.enums;

/**
 * Conversation types for categorizing different conversation contexts
 */
public enum ConversationType {

    GENERAL, // General case conversation (default)
    EMAIL, // Email draft conversations
    PROCESSING, // Document processing conversations
    SUMMARY, // Document processing conversations done
    ISSUE, // Document validation issue
    AUTO_FILLING, // Start auto-fill
    DOCUMENT_REVIEW // Pre-classification document review (shows "View documents" link)

}
