package com.cosxai.legalcase.service;

import com.cosxai.legalcase.config.PreClassifyConfig;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType.DocumentCategory;
import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Service for LLM-based page ordering within document groups.
 *
 * Uses briefSummary from each page to intelligently determine the optimal chronological
 * order, keeping multi-page documents together and sorting by date.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PageOrderingService {

    @Value("${app.prompt.templates.page-ordering:Page Ordering}")
    private String pageOrderingPromptName;

    private final PromptExecutionService promptExecutionService;

    private final PreClassifyConfig preClassifyConfig;

    private final ObjectMapper objectMapper;

    /**
     * Order pages using LLM-based intelligent sorting.
     * @param pages List of pages to order (must have briefSummary populated)
     * @return Ordered list of pages, or original list if ordering fails
     */
    public List<DocumentPage> orderPages(List<DocumentPage> pages) {
        return orderPages(pages, null);
    }

    /**
     * Order pages using LLM-based intelligent sorting.
     * @param pages List of pages to order (must have briefSummary populated)
     * @param category Document category of the group (used to skip LLM for UNCLASSIFIED)
     * @return Ordered list of pages, or original list if ordering fails
     */
    public List<DocumentPage> orderPages(List<DocumentPage> pages, DocumentCategory category) {
        if (pages == null || pages.size() <= 1) {
            return pages;
        }

        // UNCLASSIFIED groups don't need LLM-based ordering - just preserve document
        // order
        if (category == DocumentCategory.UNCLASSIFIED) {
            log.debug("UNCLASSIFIED category, skipping LLM ordering - preserving document-based order");
            return preserveDocumentOrder(pages);
        }

        // Check if date sorting is enabled
        if (!preClassifyConfig.getDateSorting().isEnabled()) {
            log.debug("Date sorting disabled, preserving document-based order");
            return preserveDocumentOrder(pages);
        }

        // Check if any page has a sortable document type
        boolean hasSortableTypes = pages.stream()
            .anyMatch(p -> preClassifyConfig.getDateSorting().isSortableType(p.getDetectedDocumentType()));

        if (!hasSortableTypes) {
            log.debug("No sortable document types found, preserving document-based order");
            return preserveDocumentOrder(pages);
        }

        // Check if we have enough briefSummary data for LLM sorting
        long pagesWithSummary = pages.stream()
            .filter(p -> p.getBriefSummary() != null && !p.getBriefSummary().isBlank())
            .count();

        if (pagesWithSummary < pages.size() / 2) {
            log.warn("Insufficient briefSummary data ({}/{} pages), falling back to date-based sorting",
                    pagesWithSummary, pages.size());
            return fallbackDateSort(pages);
        }

        try {
            return orderPagesWithLLM(pages);
        }
        catch (Exception e) {
            log.error("LLM-based page ordering failed: {}, falling back to date-based sorting", e.getMessage());
            return fallbackDateSort(pages);
        }
    }

    /**
     * Preserve document-based ordering when intelligent sorting is not applicable.
     * Ensures pages from the same source document stay together and are ordered by
     * pageIndex.
     * @param pages List of pages to order
     * @return Pages ordered by sourceDocumentId (stable) then pageIndex
     */
    private List<DocumentPage> preserveDocumentOrder(List<DocumentPage> pages) {
        return pages.stream()
            .sorted(Comparator
                .comparing((DocumentPage p) -> p.getSourceDocumentId() != null ? p.getSourceDocumentId() : "")
                .thenComparing(p -> p.getPageIndex() != null ? p.getPageIndex() : 0))
            .collect(Collectors.toList());
    }

    /**
     * Order pages using LLM. Provides sourceDocumentId and pageIndex to ensure
     * same-document pages stay together.
     */
    private List<DocumentPage> orderPagesWithLLM(List<DocumentPage> pages) throws Exception {
        log.info("Ordering {} pages using LLM", pages.size());

        // Build page info for prompt - include sourceFileName and pageIndex for stable
        // ordering
        List<Map<String, Object>> pageInfoList = pages.stream().map(p -> {
            Map<String, Object> info = new HashMap<>();
            info.put("id", p.getId());
            // Source file name for document grouping
            String sourceFileName = p.getSourceDocument() != null ? p.getSourceDocument().getTitle() : "";
            info.put("sourceFileName", sourceFileName);
            // Page index within source file (0-based)
            info.put("pageIndex", p.getPageIndex() != null ? p.getPageIndex() : 0);
            info.put("detectedDate", p.getDetectedDate() != null ? p.getDetectedDate() : "");
            info.put("briefSummary", p.getBriefSummary() != null ? p.getBriefSummary() : "(no summary)");
            return info;
        }).collect(Collectors.toList());

        // Build prompt inputs
        Map<String, Object> promptInputs = new HashMap<>();
        promptInputs.put("pages", pageInfoList);
        promptInputs.put("page_count", pages.size());

        // Build JSON schema for structured output
        Map<String, Object> jsonSchema = buildOrderingSchema();

        // Execute LLM call (no attachments needed, just text)
        PromptExecution execution = promptExecutionService.executePromptWithStructuredOutputs(pageOrderingPromptName,
                promptInputs, jsonSchema, List.of(), true);

        if (!execution.isSuccessful() || execution.getContent() == null) {
            throw new RuntimeException("LLM ordering failed: " + execution.getErrorMessage());
        }

        // Parse response and ensure same-document pages maintain pageIndex order
        Map<String, Object> llmResponse = objectMapper.readValue(execution.getContent(), Map.class);
        return parseOrderingResponse(llmResponse, pages);
    }

    /**
     * Build JSON schema for page ordering response.
     */
    private Map<String, Object> buildOrderingSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("ordered_page_ids",
                Map.of("type", "array", "items", Map.of("type", "string"), "description", "Page IDs in optimal order"));
        properties.put("reasoning", Map.of("type", "string", "description", "Explanation of the ordering decision"));

        return Map.of("type", "object", "properties", properties, "required", List.of("ordered_page_ids"),
                "additionalProperties", false);
    }

    /**
     * Parse LLM ordering response and return ordered pages. Ensures pages from the same
     * source document maintain pageIndex order.
     */
    @SuppressWarnings("unchecked")
    private List<DocumentPage> parseOrderingResponse(Map<String, Object> response, List<DocumentPage> pages) {
        List<String> orderedIds = (List<String>) response.get("ordered_page_ids");
        String reasoning = (String) response.get("reasoning");

        if (orderedIds == null || orderedIds.isEmpty()) {
            log.warn("LLM returned empty ordering, preserving document order");
            return preserveDocumentOrder(pages);
        }

        log.debug("LLM ordering reasoning: {}", reasoning);

        // Create lookup map
        Map<String, DocumentPage> pageById = pages.stream().collect(Collectors.toMap(DocumentPage::getId, p -> p));

        // Build ordered list based on LLM response
        List<DocumentPage> orderedPages = new ArrayList<>();
        for (String pageId : orderedIds) {
            DocumentPage page = pageById.remove(pageId);
            if (page != null) {
                page.setPageIndex(orderedPages.size());
                orderedPages.add(page);
            }
            else {
                log.warn("LLM returned unknown page ID: {}", pageId);
            }
        }

        // Add any pages not included by LLM at the end
        if (!pageById.isEmpty()) {
            log.warn("LLM missed {} pages, appending at end", pageById.size());
            orderedPages.addAll(pageById.values());
        }

        // Post-process: ensure same-document pages are grouped and sorted by pageIndex
        // This fixes cases where LLM incorrectly interleaves pages from the same document
        List<DocumentPage> finalOrdered = ensureDocumentPageOrder(orderedPages);

        log.info("LLM ordering complete: {} pages reordered", finalOrdered.size());
        return finalOrdered;
    }

    /**
     * Post-process LLM ordering to fix page order within consecutive same-document
     * blocks.
     *
     * Strategy: Trust LLM's document interleaving decisions (e.g., inserting April bill
     * between March and May), but ensure consecutive pages from the same document are
     * sorted by pageIndex.
     *
     * Example: - LLM returns: [Jan(A), Feb(A), Mar(A), Apr(B), May(A)] - This is valid:
     * April bill correctly inserted between March and May - We only fix if LLM returns:
     * [Feb(A), Jan(A), Mar(A), ...] → fix to [Jan(A), Feb(A), Mar(A), ...]
     */
    private List<DocumentPage> ensureDocumentPageOrder(List<DocumentPage> pages) {
        if (pages.size() <= 1) {
            return pages;
        }

        List<DocumentPage> result = new ArrayList<>(pages.size());
        List<DocumentPage> currentBlock = new ArrayList<>();
        String currentDocId = null;

        for (DocumentPage page : pages) {
            String docId = page.getSourceDocumentId() != null ? page.getSourceDocumentId() : "";

            if (currentDocId == null) {
                // First page
                currentDocId = docId;
                currentBlock.add(page);
            }
            else if (docId.equals(currentDocId)) {
                // Same document as previous page - add to current block
                currentBlock.add(page);
            }
            else {
                // Different document - flush current block (sorted by pageIndex) and
                // start new block
                flushBlockSortedByPageIndex(currentBlock, result);
                currentBlock.clear();
                currentDocId = docId;
                currentBlock.add(page);
            }
        }

        // Flush last block
        if (!currentBlock.isEmpty()) {
            flushBlockSortedByPageIndex(currentBlock, result);
        }

        return result;
    }

    /**
     * Add pages from a consecutive block to the result, sorted by pageIndex.
     */
    private void flushBlockSortedByPageIndex(List<DocumentPage> block, List<DocumentPage> result) {
        if (block.size() == 1) {
            result.add(block.get(0));
        }
        else {
            // Sort consecutive same-document pages by pageIndex
            block.sort(Comparator.comparing(p -> p.getPageIndex() != null ? p.getPageIndex() : 0));
            result.addAll(block);
        }
    }

    /**
     * Fallback date-based sorting when LLM is unavailable. Dated pages are sorted
     * chronologically, undated pages preserve document order.
     */
    private List<DocumentPage> fallbackDateSort(List<DocumentPage> pages) {
        log.debug("Using fallback date-based sorting for {} pages", pages.size());

        // Partition into dated and undated pages
        List<DocumentPage> datedPages = new ArrayList<>();
        List<DocumentPage> undatedPages = new ArrayList<>();

        for (DocumentPage page : pages) {
            if (page.getDetectedDate() != null && !page.getDetectedDate().isBlank()) {
                datedPages.add(page);
            }
            else {
                undatedPages.add(page);
            }
        }

        // Sort dated pages by detected date
        datedPages.sort((p1, p2) -> {
            long v1 = com.cosxai.legalcase.util.DetectedDateParser.toSortableValue(p1.getDetectedDate());
            long v2 = com.cosxai.legalcase.util.DetectedDateParser.toSortableValue(p2.getDetectedDate());
            return Long.compare(v1, v2);
        });

        // Sort undated pages by document order (same document pages together, then by
        // pageIndex)
        undatedPages.sort(
                Comparator.comparing((DocumentPage p) -> p.getSourceDocumentId() != null ? p.getSourceDocumentId() : "")
                    .thenComparing(p -> p.getPageIndex() != null ? p.getPageIndex() : 0));

        // Combine: dated first (chronological), then undated (document order)
        List<DocumentPage> result = new ArrayList<>(datedPages.size() + undatedPages.size());
        result.addAll(datedPages);
        result.addAll(undatedPages);

        return result;
    }

}
