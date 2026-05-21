package com.cosxai.legalcase.enums;

/**
 * Simplified conversation message type classification Focus only on identifying
 * validation-related messages
 */
public enum ConversationMessageType {

    // Validation-related messages that need enhancement
    VALIDATION_SUMMARY, ISSUE_RESOLUTION, PROFILE_CONSOLIDATION,

    // Other messages (no enhancement needed)
    GENERAL_MESSAGE;

    /**
     * Check if this message type supports validation data enhancement
     */
    public boolean supportsValidationEnhancement() {
        return this == VALIDATION_SUMMARY || this == ISSUE_RESOLUTION || this == PROFILE_CONSOLIDATION;
    }

    /**
     * Determine message type from message content (simplified detection)
     */
    public static ConversationMessageType inferFromMessage(String title, String content,
            java.util.Map<String, Object> metadata) {
        // Check metadata first
        if (metadata != null) {
            if (metadata.containsKey("validation_executed") || metadata.containsKey("validation_summary")) {
                return VALIDATION_SUMMARY;
            }
            if (metadata.containsKey("issue_resolved") || metadata.containsKey("conflict_resolved")) {
                return ISSUE_RESOLUTION;
            }
            if (metadata.containsKey("consolidation_complete")) {
                return PROFILE_CONSOLIDATION;
            }
        }

        // Check title patterns
        if (title != null) {
            String lowerTitle = title.toLowerCase();

            if (lowerTitle.contains("validation") || lowerTitle.contains("issues")) {
                return VALIDATION_SUMMARY;
            }
            if (lowerTitle.contains("resolved") || lowerTitle.contains("conflict")) {
                return ISSUE_RESOLUTION;
            }
            if (lowerTitle.contains("consolidation") || lowerTitle.contains("profile")
                    || lowerTitle.contains("summary")) {
                return PROFILE_CONSOLIDATION;
            }
        }

        return GENERAL_MESSAGE; // Default for all other messages
    }

}