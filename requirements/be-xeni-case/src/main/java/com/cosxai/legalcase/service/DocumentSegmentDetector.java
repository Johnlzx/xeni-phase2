package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.dto.preclassify.PageClassificationResult;
import com.cosxai.legalcase.dto.preclassify.PageSegment;
import com.cosxai.legalcase.dto.preclassify.PersonIdentity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service for detecting document segments from page-level classification results. Groups
 * consecutive same-type pages into segments for assignment to DocumentGroups.
 *
 * Segment boundary rules: - Document type change triggers new segment -
 * isDocumentBoundary=true triggers new segment - Person identity change for IDENTITY
 * category documents triggers new segment - OTHER pages are never merged (each becomes
 * its own segment)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentSegmentDetector {

    /**
     * Detect segments from page classification results. Groups consecutive pages with the
     * same document type.
     * @param sourceDocumentId Source document ID
     * @param pageResults Ordered list of page classification results
     * @return List of detected segments
     */
    public List<PageSegment> detectSegments(String sourceDocumentId, List<PageClassificationResult> pageResults) {
        if (pageResults == null || pageResults.isEmpty()) {
            return List.of();
        }

        log.info("Detecting segments for document {}: {} pages", sourceDocumentId, pageResults.size());

        // Sort by page index
        List<PageClassificationResult> sortedResults = pageResults.stream()
            .sorted((a, b) -> Integer.compare(a.getPageIndex(), b.getPageIndex()))
            .toList();

        List<PageSegment> segments = new ArrayList<>();
        List<PageClassificationResult> currentSegmentPages = new ArrayList<>();
        DocumentType currentType = null;
        PersonIdentity currentPersonIdentity = null;

        for (PageClassificationResult result : sortedResults) {
            boolean shouldStartNewSegment = shouldStartNewSegment(result, currentType, currentPersonIdentity);

            if (shouldStartNewSegment && !currentSegmentPages.isEmpty()) {
                // Finalize current segment
                segments.add(createSegment(sourceDocumentId, currentSegmentPages));
                currentSegmentPages = new ArrayList<>();
            }

            currentSegmentPages.add(result);
            currentType = result.getDocumentType();

            // Track person identity for IDENTITY category documents
            if (isIdentityCategory(result.getDocumentType()) && result.getPersonIdentity() != null) {
                currentPersonIdentity = result.getPersonIdentity();
            }
            else if (!isIdentityCategory(result.getDocumentType())) {
                // Reset person identity when leaving IDENTITY category
                currentPersonIdentity = null;
            }
        }

        // Finalize last segment
        if (!currentSegmentPages.isEmpty()) {
            segments.add(createSegment(sourceDocumentId, currentSegmentPages));
        }

        log.info("Detected {} segments for document {}", segments.size(), sourceDocumentId);
        return segments;
    }

    /**
     * Determine if a new segment should start at this page.
     * @param result The current page classification result
     * @param currentType The document type of the current segment
     * @param currentPersonIdentity The person identity of the current segment (for
     * IDENTITY documents)
     * @return true if a new segment should start at this page
     */
    private boolean shouldStartNewSegment(PageClassificationResult result, DocumentType currentType,
            PersonIdentity currentPersonIdentity) {
        // First page always starts a segment
        if (currentType == null) {
            return true;
        }

        // Explicit document boundary always starts new segment
        if (result.isDocumentBoundary()) {
            log.debug("Page {} is marked as document boundary", result.getPageIndex());
            return true;
        }

        // Document type change starts new segment
        if (result.getDocumentType() != currentType) {
            log.debug("Document type change at page {}: {} -> {}", result.getPageIndex(), currentType,
                    result.getDocumentType());
            return true;
        }

        // OTHER pages are never merged (each becomes own segment)
        if (result.getDocumentType() == DocumentType.ADDITIONAL_DOCUMENT) {
            log.debug("Page {} is OTHER type, creating separate segment", result.getPageIndex());
            return true;
        }

        // Person identity change for IDENTITY category documents
        // This ensures different persons' identity documents are grouped separately
        if (isIdentityCategory(result.getDocumentType())) {
            PersonIdentity newPersonIdentity = result.getPersonIdentity();

            if (currentPersonIdentity != null && newPersonIdentity != null && currentPersonIdentity.isValid()
                    && newPersonIdentity.isValid()) {
                if (!currentPersonIdentity.isSamePerson(newPersonIdentity)) {
                    log.info("Person identity change at page {}: {} -> {}", result.getPageIndex(),
                            currentPersonIdentity.getPersonName(), newPersonIdentity.getPersonName());
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Check if a document type belongs to the IDENTITY category.
     */
    private boolean isIdentityCategory(DocumentType docType) {
        if (docType == null) {
            return false;
        }
        return docType.getCategory() == DocumentType.DocumentCategory.IDENTITY;
    }

    /**
     * Create a segment from a list of page results.
     */
    private PageSegment createSegment(String sourceDocumentId, List<PageClassificationResult> pages) {
        if (pages.isEmpty()) {
            throw new IllegalArgumentException("Cannot create segment from empty page list");
        }

        List<String> pageIds = pages.stream().map(PageClassificationResult::getPageId).collect(Collectors.toList());

        List<Integer> pageIndices = pages.stream()
            .map(PageClassificationResult::getPageIndex)
            .collect(Collectors.toList());

        DocumentType documentType = pages.get(0).getDocumentType();

        double averageConfidence = pages.stream()
            .mapToDouble(PageClassificationResult::getConfidence)
            .average()
            .orElse(0.0);

        // Combine reasoning from all pages
        String reasoning = pages.stream()
            .map(PageClassificationResult::getReasoning)
            .filter(r -> r != null && !r.isBlank())
            .distinct()
            .collect(Collectors.joining("; "));

        // Use earliest detected date
        String detectedDate = pages.stream()
            .map(PageClassificationResult::getDetectedDate)
            .filter(d -> d != null && !d.isBlank())
            .sorted()
            .findFirst()
            .orElse(null);

        return PageSegment.builder()
            .sourceDocumentId(sourceDocumentId)
            .pageIds(pageIds)
            .pageIndices(pageIndices)
            .documentType(documentType)
            .averageConfidence(averageConfidence)
            .reasoning(reasoning)
            .detectedDate(detectedDate)
            .build();
    }

    /**
     * Merge adjacent segments of the same type. Useful for consolidating segments that
     * were split by low-confidence pages.
     * @param segments List of segments to merge
     * @param confidenceThreshold Minimum confidence to consider for merging
     * @return Merged segments
     */
    public List<PageSegment> mergeAdjacentSegments(List<PageSegment> segments, double confidenceThreshold) {
        if (segments == null || segments.size() <= 1) {
            return segments != null ? segments : List.of();
        }

        log.info("Attempting to merge {} segments with confidence threshold {}", segments.size(), confidenceThreshold);

        List<PageSegment> mergedSegments = new ArrayList<>();
        PageSegment currentMerged = segments.get(0);

        for (int i = 1; i < segments.size(); i++) {
            PageSegment next = segments.get(i);

            boolean canMerge = canMergeSegments(currentMerged, next, confidenceThreshold);

            if (canMerge) {
                currentMerged = mergeTwo(currentMerged, next);
                log.debug("Merged segment {} into current (type: {})", i, currentMerged.getDocumentType());
            }
            else {
                mergedSegments.add(currentMerged);
                currentMerged = next;
            }
        }

        mergedSegments.add(currentMerged);

        log.info("Merged {} segments into {} segments", segments.size(), mergedSegments.size());
        return mergedSegments;
    }

    /**
     * Check if two segments can be merged.
     */
    private boolean canMergeSegments(PageSegment a, PageSegment b, double confidenceThreshold) {
        // Must be same source document
        if (!a.getSourceDocumentId().equals(b.getSourceDocumentId())) {
            return false;
        }

        // Must be same document type
        if (a.getDocumentType() != b.getDocumentType()) {
            return false;
        }

        // Never merge OTHER segments
        if (a.getDocumentType() == DocumentType.ADDITIONAL_DOCUMENT) {
            return false;
        }

        // Both must have sufficient confidence
        if (a.getAverageConfidence() < confidenceThreshold || b.getAverageConfidence() < confidenceThreshold) {
            return false;
        }

        // Must be adjacent (no gap in page indices)
        int aEnd = a.getEndPageIndex();
        int bStart = b.getStartPageIndex();
        if (bStart != aEnd + 1) {
            return false;
        }

        return true;
    }

    /**
     * Merge two segments into one.
     */
    private PageSegment mergeTwo(PageSegment a, PageSegment b) {
        List<String> mergedPageIds = new ArrayList<>(a.getPageIds());
        mergedPageIds.addAll(b.getPageIds());

        List<Integer> mergedPageIndices = new ArrayList<>(a.getPageIndices());
        mergedPageIndices.addAll(b.getPageIndices());

        double mergedConfidence = (a.getAverageConfidence() * a.getPageCount()
                + b.getAverageConfidence() * b.getPageCount()) / (a.getPageCount() + b.getPageCount());

        String mergedReasoning = combineReasoning(a.getReasoning(), b.getReasoning());

        // Use earlier date
        String detectedDate = a.getDetectedDate() != null ? a.getDetectedDate() : b.getDetectedDate();
        if (a.getDetectedDate() != null && b.getDetectedDate() != null) {
            detectedDate = a.getDetectedDate().compareTo(b.getDetectedDate()) <= 0 ? a.getDetectedDate()
                    : b.getDetectedDate();
        }

        return PageSegment.builder()
            .sourceDocumentId(a.getSourceDocumentId())
            .pageIds(mergedPageIds)
            .pageIndices(mergedPageIndices)
            .documentType(a.getDocumentType())
            .averageConfidence(mergedConfidence)
            .reasoning(mergedReasoning)
            .detectedDate(detectedDate)
            .build();
    }

    private String combineReasoning(String a, String b) {
        if (a == null || a.isBlank())
            return b;
        if (b == null || b.isBlank())
            return a;
        if (a.equals(b))
            return a;
        return a + "; " + b;
    }

}
