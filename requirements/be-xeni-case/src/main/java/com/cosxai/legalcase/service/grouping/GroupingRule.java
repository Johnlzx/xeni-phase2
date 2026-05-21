package com.cosxai.legalcase.service.grouping;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Strategy interface for fine-grained document grouping rules. Different document types
 * may have different criteria for grouping pages together.
 */
public interface GroupingRule {

    /**
     * Normalize a string for use as a grouping key component. Applies Unicode NFC
     * normalization, converts to uppercase using Locale.ROOT, trims, and collapses
     * consecutive whitespace into a single space. Returns empty string for null/blank
     * input.
     * @param value The raw string value to normalize
     * @return Normalized string suitable for grouping key comparison
     */
    static String normalizeForGrouping(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String nfc = Normalizer.normalize(value, Normalizer.Form.NFC);
        return nfc.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    /**
     * Get the document types this rule applies to.
     */
    Set<DocumentType> getApplicableTypes();

    /**
     * Check if this rule applies to the given document type.
     */
    default boolean appliesTo(DocumentType documentType) {
        return documentType != null && getApplicableTypes().contains(documentType);
    }

    /**
     * Compute a grouping key for the page. Pages with the same key will be grouped
     * together. Return null if the page cannot be grouped (will use default behavior).
     * @param page The page to compute key for
     * @return Grouping key, or null for default behavior
     */
    String computeGroupingKey(DocumentPage page);

    /**
     * Get the comparator for ordering pages within a group. Default: order by
     * detectedDate ascending, then pageIndex.
     */
    default Comparator<DocumentPage> getOrderingComparator() {
        return Comparator
            .comparing((DocumentPage p) -> p.getDetectedDate() != null ? p.getDetectedDate() : "9999-99-99")
            .thenComparing(p -> p.getSourceDocumentId() != null ? p.getSourceDocumentId() : "")
            .thenComparing(p -> p.getPageIndex() != null ? p.getPageIndex() : Integer.MAX_VALUE);
    }

    /**
     * Extract the "Who" component for group naming. This identifies the person or entity
     * the document belongs to.
     * @param page Representative page for the group
     * @return Person/entity name, or null if unknown
     * @deprecated Use role from classificationMetadata instead
     */
    @Deprecated
    default String extractWho(DocumentPage page) {
        return null;
    }

    /**
     * Generate the full group name following the pattern: role_documentType_MMYY
     * @param pages All pages in the group (used to find most recent date)
     * @param documentType The document type for this group
     * @param role The aggregated role (applicant, sponsor, dependant, adviser, or null)
     * @return Full group name like "applicant_bankStatement_0324"
     */
    default String generateGroupName(List<DocumentPage> pages, DocumentType documentType, String role) {
        if (pages == null || pages.isEmpty()) {
            return documentType != null ? documentType.getCamelCaseName() : "document";
        }

        StringBuilder name = new StringBuilder();

        // 1. Role prefix (if present)
        if (role != null && !role.isBlank()) {
            name.append(role);
            name.append("_");
        }

        // 2. DocumentType (camelCase)
        String typeName = documentType != null ? documentType.getCamelCaseName() : "document";
        name.append(typeName);

        // 3. Date suffix (MMYY) - only if dateRequired is true
        if (documentType != null && documentType.isDateRequired()) {
            String mostRecentDate = findMostRecentDate(pages);
            if (mostRecentDate != null) {
                String mmyy = convertToMMYY(mostRecentDate);
                if (mmyy != null) {
                    name.append("_");
                    name.append(mmyy);
                }
            }
        }

        return name.toString();
    }

    /**
     * Generate the full group name (backward compatible overload). Delegates to
     * generateGroupName(pages, documentType, null).
     * @param pages All pages in the group
     * @param documentType The document type for this group
     * @return Full group name
     */
    default String generateGroupName(List<DocumentPage> pages, DocumentType documentType) {
        return generateGroupName(pages, documentType, null);
    }

    /**
     * Find the most recent date from all pages in the group. Looks for dates in
     * YYYY-MM-DD or YYYY-MM format.
     * @param pages List of pages to search
     * @return Most recent date string, or null if none found
     */
    default String findMostRecentDate(List<DocumentPage> pages) {
        return pages.stream()
            .map(DocumentPage::getDetectedDate)
            .filter(date -> date != null && !date.isBlank())
            .max(String::compareTo)
            .orElse(null);
    }

    /**
     * Convert date string to MMYY format. Handles both YYYY-MM-DD and YYYY-MM formats.
     * @param date Date string in YYYY-MM-DD or YYYY-MM format
     * @return MMYY string (e.g., "0324" for March 2024), or null if invalid
     */
    default String convertToMMYY(String date) {
        if (date == null || date.length() < 7) {
            return null;
        }

        try {
            // Extract year (positions 0-3) and month (positions 5-6)
            String year = date.substring(2, 4); // "2024" -> "24"
            String month = date.substring(5, 7); // "2024-03" -> "03"
            return month + year; // "0324"
        }
        catch (Exception e) {
            return null;
        }
    }

    /**
     * @deprecated Use {@link #generateGroupName(List, DocumentType, String)} instead.
     * Kept for backward compatibility.
     */
    @Deprecated
    default String generateGroupNameSuffix(DocumentPage page) {
        return extractWho(page);
    }

}
