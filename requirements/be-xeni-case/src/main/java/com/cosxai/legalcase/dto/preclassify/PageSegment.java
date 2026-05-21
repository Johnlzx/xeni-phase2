package com.cosxai.legalcase.dto.preclassify;

import com.cosxai.legalcase.domain.DocumentType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a contiguous segment of pages with the same document type. Used for grouping
 * consecutive same-type pages before assigning to DocumentGroups.
 *
 * For example, a 10-page PDF containing: - Pages 0-1: Passport - Pages 2-5: Bank
 * statements - Pages 6-9: Passport (different person)
 *
 * Would produce 3 PageSegments.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageSegment {

    /**
     * Source document ID containing these pages
     */
    private String sourceDocumentId;

    /**
     * Ordered list of page IDs in this segment
     */
    private List<String> pageIds;

    /**
     * Ordered list of page indices (0-based) in this segment
     */
    private List<Integer> pageIndices;

    /**
     * Detected document type for this segment
     */
    private DocumentType documentType;

    /**
     * Average classification confidence across all pages in segment
     */
    private double averageConfidence;

    /**
     * Combined reasoning for this segment
     */
    private String reasoning;

    /**
     * Detected date range for ordering (earliest date in segment)
     */
    private String detectedDate;

    /**
     * Get the number of pages in this segment.
     */
    public int getPageCount() {
        return pageIds != null ? pageIds.size() : 0;
    }

    /**
     * Get the first page index in this segment.
     */
    public int getStartPageIndex() {
        return pageIndices != null && !pageIndices.isEmpty() ? pageIndices.get(0) : -1;
    }

    /**
     * Get the last page index in this segment.
     */
    public int getEndPageIndex() {
        return pageIndices != null && !pageIndices.isEmpty() ? pageIndices.get(pageIndices.size() - 1) : -1;
    }

    /**
     * Check if this segment has high confidence (average >= 0.7).
     */
    public boolean isHighConfidence() {
        return averageConfidence >= 0.7;
    }

    /**
     * Check if this segment represents unclassified content.
     */
    public boolean isUnclassified() {
        return documentType == DocumentType.ADDITIONAL_DOCUMENT && averageConfidence < 0.5;
    }

}
