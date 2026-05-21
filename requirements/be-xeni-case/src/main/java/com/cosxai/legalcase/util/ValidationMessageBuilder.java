package com.cosxai.legalcase.util;

import com.cosxai.legalcase.domain.LegalValidationResult;
import com.cosxai.legalcase.dto.ConversationMessageDto;
import com.cosxai.legalcase.enums.ValidationSeverity;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Utility class for building validation-related conversation messages Converts
 * LegalValidationResult entities to ConversationMessage format
 */
@Slf4j
public class ValidationMessageBuilder {

    /**
     * Check if issue can be ignored (reuse logic from ValidationIssueService)
     */
    private static boolean isIgnorable(LegalValidationResult result) {
        // Already ignored issues cannot be ignored again
        if (result.isIgnored()) {
            return false;
        }

        // Already resolved issues don't need to be ignored
        if (Boolean.TRUE.equals(result.getIsResolved())) {
            return false;
        }

        return true;
    }

    /**
     * Generate a unique key for grouping validation results by document
     */

    /**
     * Build a single DocumentValidationGroup from grouped validation results
     */
    public static ConversationMessageDto.DocumentValidationGroup buildDocumentValidationGroup(String documentKey,
            List<LegalValidationResult> groupResults, String caseId) {

        if (groupResults.isEmpty()) {
            return null;
        }

        // Extract document information from the first result
        LegalValidationResult firstResult = groupResults.get(0);
        String profileId = firstResult.getProfile() != null ? firstResult.getProfile().getId() : "unknown";

        // Determine document info - prefer actual document if available
        String documentType;
        String documentId;

        if (firstResult.getDocument() != null) {
            // Use actual document information
            documentType = firstResult.getDocument().getDocumentType().getDisplayName();
            documentId = firstResult.getDocument().getId();
        }
        else {
            // Fallback to category-based logic for legacy records
            documentType = ThreadIdGenerationUtils.extractDocumentTypeFromCategory(firstResult.getCategory());
            documentId = profileId + "_" + documentType;
        }

        // Generate thread_id for this document group using the unified utility
        String threadId = ThreadIdGenerationUtils.generateDocumentThreadId(documentKey, caseId);

        // Generate description summary from issues
        String description = generateIssuesSummary(groupResults);

        // Build batch actions for this document group
        List<ConversationMessageDto.ConversationAction> batchActions = buildDocumentGroupBatchActions(groupResults,
                caseId, documentId, threadId);

        ConversationMessageDto.ValidationIssue aggregateIssue = ConversationMessageDto.ValidationIssue.builder()
            .id(threadId)
            .fieldPath(firstResult.getDocument() != null ? firstResult.getDocument().getTitle() : documentKey)
            .message(description)
            .actions(Collections.emptyList())
            .build();

        return ConversationMessageDto.DocumentValidationGroup.builder()
            .documentId(documentId)
            .documentName(firstResult.getDocument() != null ? firstResult.getDocument().getTitle() : documentKey)
            .documentType(documentType)
            .profileId(profileId)
            .threadId(threadId)
            .description(description)
            .issues(List.of(aggregateIssue))
            .collapsible(true)
            .actions(batchActions)
            .build();
    }

    /**
     * Build batch actions available for a document validation group Only supports
     * IGNORE_ISSUE and UPLOAD_DOCUMENTS operations Validates that at least one issue is
     * unresolved/unignored before showing actions
     */
    private static List<ConversationMessageDto.ConversationAction> buildDocumentGroupBatchActions(
            List<LegalValidationResult> groupResults, String caseId, String documentId, String threadId) {

        List<ConversationMessageDto.ConversationAction> actions = new ArrayList<>();

        if (groupResults == null || groupResults.isEmpty()) {
            return actions;
        }

        // Validate: at least one issue must be unresolved and unignored
        long unresolvedAndUnignoredCount = groupResults.stream()
            .filter(r -> !Boolean.TRUE.equals(r.getIsResolved()))
            .filter(r -> !r.isIgnored())
            .count();

        // Only show actions if there are unresolved/unignored issues
        if (unresolvedAndUnignoredCount == 0) {
            return actions; // Return empty list if all issues are resolved or ignored
        }

        // Collect unresolved and unignored issue IDs for batch operations
        List<String> unresolvedIssueIds = groupResults.stream()
            .filter(r -> !Boolean.TRUE.equals(r.getIsResolved()))
            .filter(ValidationMessageBuilder::isIgnorable)
            .filter(r -> !r.isIgnored())
            .map(LegalValidationResult::getId)
            .collect(Collectors.toList());

        // IGNORE_ISSUE action - ignore all unresolved issues in this document group
        if (!unresolvedIssueIds.isEmpty()) {
            actions.add(ConversationMessageDto.ConversationAction.builder()
                .label("Proceed anyway")
                .action("IGNORE_ISSUE")
                .build());
        }

        // UPLOAD_DOCUMENTS action - request document upload for this document group
        actions.add(ConversationMessageDto.ConversationAction.builder()
            .label("Upload correct document")
            .action("UPLOAD_DOCUMENTS")
            .build());

        return actions;
    }

    /**
     * Generate a summary description from issue messages
     */
    public static String generateIssuesSummary(List<LegalValidationResult> issues) {
        if (issues == null || issues.isEmpty()) {
            return "No validation issues found.";
        }

        // Count issues by severity
        long criticalCount = issues.stream().filter(i -> i.getSeverity() == ValidationSeverity.CRITICAL).count();
        long warningCount = issues.stream().filter(i -> i.getSeverity() == ValidationSeverity.WARNING).count();
        long infoCount = issues.stream().filter(i -> i.getSeverity() == ValidationSeverity.INFO).count();

        // Count resolved/ignored issues
        long resolvedCount = issues.stream()
            .filter(i -> Boolean.TRUE.equals(i.getIsResolved()) || i.isIgnored())
            .count();

        StringBuilder summary = new StringBuilder();

        // Add severity summary
        if (criticalCount > 0) {
            summary.append(criticalCount).append(" critical issue").append(criticalCount > 1 ? "s" : "");
            if (warningCount > 0 || infoCount > 0) {
                summary.append(", ");
            }
        }
        if (warningCount > 0) {
            summary.append(warningCount).append(" warning").append(warningCount > 1 ? "s" : "");
            if (infoCount > 0) {
                summary.append(", ");
            }
        }
        if (infoCount > 0) {
            summary.append(infoCount).append(" info issue").append(infoCount > 1 ? "s" : "");
        }

        // Add resolution status
        if (resolvedCount > 0) {
            summary.append(" (").append(resolvedCount).append(" resolved)");
        }

        // Add key issue topics (extract from first few critical issues)
        List<String> keyTopics = issues.stream()
            .filter(i -> i.getSeverity() == ValidationSeverity.CRITICAL)
            .limit(2)
            .map(ValidationMessageBuilder::extractKeyTopic)
            .filter(topic -> topic != null && !topic.isEmpty())
            .collect(Collectors.toList());

        if (!keyTopics.isEmpty()) {
            summary.append(" - ").append(String.join(", ", keyTopics));
        }

        return summary.toString();
    }

    /**
     * Extract key topic from issue message
     */
    private static String extractKeyTopic(LegalValidationResult issue) {
        String message = issue.getMessage();
        if (message == null || message.isEmpty()) {
            return null;
        }

        // Extract first sentence or key phrase
        String[] sentences = message.split("\\.|\\n");
        if (sentences.length > 0) {
            String firstSentence = sentences[0].trim();
            // Limit length and clean up
            if (firstSentence.length() > 60) {
                firstSentence = firstSentence.substring(0, 57) + "...";
            }
            return firstSentence;
        }

        return null;
    }

}
