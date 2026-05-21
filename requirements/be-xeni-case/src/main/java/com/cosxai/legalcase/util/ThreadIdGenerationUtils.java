package com.cosxai.legalcase.util;

import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalValidationResult;
import com.cosxai.legalcase.enums.LegalRuleCategory;

import java.util.Set;
import java.util.UUID;

/**
 * Utility class for generating thread IDs for document issue groups
 *
 * This class provides a centralized way to generate deterministic thread IDs that
 * uniquely map document groups to sub-conversation threads.
 */
public class ThreadIdGenerationUtils {

    /**
     * Generate unique thread_id for each document group (issueGroup) This ensures that
     * each thread_id uniquely maps to one issueGroup (document-based grouping)
     * @param documentKey The unique key for the document group (e.g., document ID or
     * generated key)
     * @param caseId The case ID for additional uniqueness
     * @return A deterministic UUID-based thread_id for this document group
     */
    public static String generateDocumentThreadId(String documentKey, String caseId) {
        if (documentKey == null || caseId == null) {
            throw new IllegalArgumentException("documentKey and caseId cannot be null");
        }

        // Create a deterministic seed from documentKey and caseId
        String seed = String.format("thread:%s:%s", caseId, documentKey);

        // Generate a deterministic UUID based on the seed
        // This ensures the same document group in the same case always gets the same
        // thread_id
        UUID deterministicUuid = UUID.nameUUIDFromBytes(seed.getBytes());

        return deterministicUuid.toString();
    }

    /**
     * Validate if a thread ID was generated using our algorithm
     * @param threadId The thread ID to validate
     * @param documentKey The document key that should have been used
     * @param caseId The case ID that should have been used
     * @return true if the thread ID matches the expected value
     */
    public static boolean isValidDocumentThreadId(String threadId, String documentKey, String caseId) {
        if (threadId == null || documentKey == null || caseId == null) {
            return false;
        }

        String expectedThreadId = generateDocumentThreadId(documentKey, caseId);
        return threadId.equals(expectedThreadId);
    }

    /**
     * Extract the seed used to generate a thread ID (for debugging purposes)
     * @param documentKey The document key
     * @param caseId The case ID
     * @return The seed string used for UUID generation
     */
    public static String getGenerationSeed(String documentKey, String caseId) {
        return String.format("thread:%s:%s", caseId, documentKey);
    }

    /**
     * Generate a consistent document key for grouping validation results This method
     * ensures that both ValidationMessageBuilder and
     * SubConversationAutoCreationServiceImpl use the same key format for the same
     * validation result
     * @param result The legal validation result to generate key for
     * @return A consistent document key for thread ID generation
     */
    public static String generateDocumentKey(LegalValidationResult result) {
        // Prefer using actual document ID if available
        if (result.getDocument() != null && result.getDocument().getId() != null) {
            return result.getDocument().getId();
        }

        // Fallback for legacy records without document association
        String profileId = result.getProfile() != null ? result.getProfile().getId() : "unknown";
        String docType = extractDocumentTypeFromCategory(result.getCategory());
        return "profile:" + profileId + ":" + docType;
    }

    /**
     * Extract document type from LegalRuleCategory (more accurate than parsing field
     * path)
     * @param category The legal rule category
     * @return The document type name for grouping
     */
    public static String extractDocumentTypeFromCategory(LegalRuleCategory category) {
        if (category == null) {
            return "general";
        }

        // Get associated document types from the category
        Set<DocumentType> associatedTypes = category.getAssociatedDocumentTypes();

        if (associatedTypes.isEmpty()) {
            // Handle cross-document categories like PROFILE_CONFLICTS
            return "profile";
        }

        // For most categories, there's only one associated document type
        // Take the first one if multiple exist
        DocumentType documentType = associatedTypes.iterator().next();
        return documentType.getDisplayName();
    }

    /**
     * Generate deterministic thread ID for email draft threads Ensures same email type in
     * same case always gets the same thread ID
     * @param caseId The case ID
     * @param emailType The email type (e.g., 'follow-up', 'document-request',
     * 'notification')
     * @return A deterministic UUID-based thread ID for this email draft type
     */
    public static String generateEmailDraftThreadId(String caseId, String emailType) {
        if (caseId == null || emailType == null) {
            throw new IllegalArgumentException("caseId and emailType cannot be null");
        }

        // Normalize email type to lowercase and replace spaces with dashes
        String normalizedEmailType = emailType.toLowerCase().trim().replace(" ", "-");

        // Create a deterministic seed for email draft threads
        String seed = String.format("email-draft:%s:%s", caseId, normalizedEmailType);

        // Generate a deterministic UUID based on the seed
        UUID deterministicUuid = UUID.nameUUIDFromBytes(seed.getBytes());

        return deterministicUuid.toString();
    }

    /**
     * Validate if a thread ID was generated for email draft
     * @param threadId The thread ID to validate
     * @param caseId The case ID that should have been used
     * @param emailType The email type that should have been used
     * @return true if the thread ID matches the expected value for email draft
     */
    public static boolean isValidEmailDraftThreadId(String threadId, String caseId, String emailType) {
        if (threadId == null || caseId == null || emailType == null) {
            return false;
        }

        String expectedThreadId = generateEmailDraftThreadId(caseId, emailType);
        return threadId.equals(expectedThreadId);
    }

    /**
     * Check if a thread ID appears to be an email draft thread
     * @param threadId The thread ID to check
     * @return true if the thread ID format suggests it's an email draft thread
     */
    public static boolean looksLikeEmailDraftThread(String threadId) {
        if (threadId == null) {
            return false;
        }

        // This is a heuristic check - we can't be 100% certain without the original seed
        // But we can check if it's a valid UUID format (email draft threads use
        // deterministic UUIDs)
        try {
            UUID.fromString(threadId);
            return true; // All our generated thread IDs are UUIDs
        }
        catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Extract email type from thread ID if possible (for debugging) Note: This is not
     * reliable since we can't reverse a hash, but useful for logging
     * @param caseId The case ID
     * @param threadId The thread ID
     * @param possibleEmailTypes List of possible email types to check
     * @return The email type if found, null otherwise
     */
    public static String extractEmailTypeFromThreadId(String caseId, String threadId,
            java.util.List<String> possibleEmailTypes) {
        if (caseId == null || threadId == null || possibleEmailTypes == null) {
            return null;
        }

        // Try each possible email type to see if it matches
        for (String emailType : possibleEmailTypes) {
            if (isValidEmailDraftThreadId(threadId, caseId, emailType)) {
                return emailType;
            }
        }

        return null;
    }

}