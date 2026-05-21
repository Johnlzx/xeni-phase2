package com.cosxai.legalcase.service;

import com.cosxai.legalcase.client.storage.CachingStorageService;
import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.CloudFileResponse;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.dto.preclassify.PageClassificationResult;
import com.cosxai.legalcase.dto.preclassify.PersonIdentity;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

/**
 * Service for page-level document classification. Classifies each page independently to
 * support multi-type PDF splitting.
 *
 * Key features: - Batch processing (10 pages per LLM call) - Full 150 DPI images for
 * maximum accuracy - Document boundary detection - Per-page confidence and reasoning
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PageLevelClassificationService {

    @Value("${app.classification.page-level.batch-size:10}")
    private int batchSize;

    @Value("${app.prompt.templates.page-classifier:Page-Level Document Classifier}")
    private String pageClassifierPromptName;

    /**
     * When true, uses temporal URLs instead of base64 for LLM image attachments. This
     * reduces memory consumption by ~97% (from ~440MB to ~10MB per batch). Default: true
     * for memory optimization.
     */
    @Value("${app.classification.page-level.use-temporal-urls:true}")
    private boolean useTemporalUrls;

    /**
     * Token expiration time for temporal URLs in seconds. Default: 1 hour (3600 seconds).
     */
    @Value("${app.classification.page-level.temporal-url-expiration:3600}")
    private int temporalUrlExpiration;

    private final DocumentPageRepository documentPageRepository;

    private final CaseDocumentRepository caseDocumentRepository;

    private final StorageFileDownloader storageFileDownloader;

    private final StorageClient storageClient;

    private final CachingStorageService cachingStorageService;

    private final PromptExecutionService promptExecutionService;

    private final ProfileService profileService;

    private final ObjectMapper objectMapper;

    /**
     * Classify all pages for a document.
     * @param documentId Source document ID
     * @param visaType Visa type for context
     * @param progressCallback Callback for progress updates (currentBatch, totalBatches)
     * @return List of classification results for each page
     */
    @Transactional
    public List<PageClassificationResult> classifyPages(String documentId, VisaType visaType,
            BiConsumer<Integer, Integer> progressCallback) {

        log.info("Starting page-level classification for document: {}", documentId);

        List<DocumentPage> pages = documentPageRepository.findBySourceDocumentId(documentId);
        if (pages.isEmpty()) {
            log.warn("No pages found for document: {}", documentId);
            return List.of();
        }

        // Get case context and caseId from document
        Map<String, Object> caseContext = buildCaseContext(documentId);
        String caseId = extractCaseIdFromDocument(documentId);

        log.info("Classifying {} pages in batches of {}", pages.size(), batchSize);

        List<PageClassificationResult> allResults = new ArrayList<>();
        int totalBatches = (int) Math.ceil((double) pages.size() / batchSize);

        for (int batchIndex = 0; batchIndex < totalBatches; batchIndex++) {
            int startIdx = batchIndex * batchSize;
            int endIdx = Math.min(startIdx + batchSize, pages.size());
            List<DocumentPage> batch = pages.subList(startIdx, endIdx);

            log.debug("Processing batch {}/{}: pages {}-{}", batchIndex + 1, totalBatches, startIdx, endIdx - 1);

            try {
                List<PageClassificationResult> batchResults = classifyBatch(batch, visaType, caseContext, caseId);
                allResults.addAll(batchResults);

                // Persist classification results to pages
                persistClassificationResults(batch, batchResults);

                if (progressCallback != null) {
                    progressCallback.accept(batchIndex + 1, totalBatches);
                }
            }
            catch (Exception e) {
                log.error("Failed to classify batch {}: {}", batchIndex + 1, e.getMessage(), e);
                // Add fallback results for failed batch
                for (DocumentPage page : batch) {
                    allResults.add(createFallbackResult(page, e.getMessage()));
                }
            }
        }

        log.info("Page-level classification completed for document {}: {} pages classified", documentId,
                allResults.size());
        return allResults;
    }

    /**
     * Build case context for classification including profile data.
     */
    private Map<String, Object> buildCaseContext(String documentId) {
        Map<String, Object> context = new LinkedHashMap<>();

        try {
            CaseDocument document = caseDocumentRepository.findById(documentId).orElse(null);
            if (document == null || document.getLegalCase() == null) {
                return context;
            }

            LegalCase legalCase = document.getLegalCase();
            String caseId = legalCase.getId();

            // Basic case info
            context.put("clientName", legalCase.getClientName());
            context.put("clientNationality", legalCase.getClientNationality());

            // Get full profile data if available
            profileService.getProfileByCaseId(caseId).ifPresent(profile -> {
                Map<String, Object> profileData = profile.getProfileData();
                if (profileData != null && !profileData.isEmpty()) {
                    context.put("profileData", profileData);
                }
            });

        }
        catch (Exception e) {
            log.warn("Failed to build case context for document {}: {}", documentId, e.getMessage());
        }

        return context;
    }

    /**
     * Extract caseId from a document for referenceId tracking in prompt executions.
     */
    private String extractCaseIdFromDocument(String documentId) {
        try {
            return caseDocumentRepository.findById(documentId)
                .map(CaseDocument::getLegalCase)
                .map(LegalCase::getId)
                .orElse(null);
        }
        catch (Exception e) {
            log.warn("Failed to extract caseId from document {}: {}", documentId, e.getMessage());
            return null;
        }
    }

    /**
     * Classify a batch of pages via LLM.
     * @param pages Batch of pages to classify
     * @param visaType Visa type for context
     * @param caseContext Case context including profile data
     * @param caseId Case ID for prompt execution tracking (referenceId)
     * @return Classification results for the batch
     */
    private List<PageClassificationResult> classifyBatch(List<DocumentPage> pages, VisaType visaType,
            Map<String, Object> caseContext, String caseId) throws Exception {
        // Build page attachments
        List<FileAttachmentDTO> attachments = new ArrayList<>();
        List<Map<String, Object>> pageInfoList = new ArrayList<>();

        // Choose between temporal URL vs base64 approach
        if (useTemporalUrls) {
            // Try pre-loaded temporal URLs first (from extraction phase)
            // attachments = buildAttachmentsFromPages(pages, pageInfoList);
            // if (attachments.isEmpty()) {
            // // Fallback: fetch from storage service if no pre-loaded URLs
            // attachments = buildAttachmentsWithTemporalUrls(pages, pageInfoList);
            // }
            attachments = buildAttachmentsWithTemporalUrls(pages, pageInfoList);
        }
        else {
            attachments = buildAttachmentsWithBase64(pages, pageInfoList);
        }

        if (attachments.isEmpty()) {
            throw new IllegalStateException("No valid page images in batch");
        }

        // Build prompt inputs (include caseId for referenceId tracking)
        Map<String, Object> promptInputs = buildPromptInputs(pageInfoList, visaType, caseContext, caseId);
        Map<String, Object> jsonSchema = buildPageClassificationSchema(visaType);

        // Execute LLM call
        PromptExecution execution = promptExecutionService.executePromptWithStructuredOutputs(pageClassifierPromptName,
                promptInputs, jsonSchema, attachments, true);

        if (!execution.isSuccessful() || execution.getContent() == null) {
            log.error("Page classification LLM call failed: {}", execution.getErrorMessage());
            throw new RuntimeException("LLM call failed: " + execution.getErrorMessage());
        }

        // Parse response
        Map<String, Object> llmResponse = objectMapper.readValue(execution.getContent(), Map.class);
        return parseClassificationResponse(llmResponse, pages);
    }

    /**
     * Build attachments using pre-loaded temporal URLs from DocumentPage entities. These
     * URLs are populated during the extraction phase from the initial storage service
     * call, eliminating the need for a separate API call per classification batch.
     *
     * Falls back to empty list if pages don't have pre-loaded URLs, allowing caller to
     * use buildAttachmentsWithTemporalUrls() as fallback.
     */
    private List<FileAttachmentDTO> buildAttachmentsFromPages(List<DocumentPage> pages,
            List<Map<String, Object>> pageInfoList) {

        boolean hasPreloadedUrls = pages.stream()
            .anyMatch(p -> p.getTemporalUrl() != null && !p.getTemporalUrl().isBlank());

        if (!hasPreloadedUrls) {
            return List.of();
        }

        List<FileAttachmentDTO> attachments = new ArrayList<>();

        for (DocumentPage page : pages) {
            String temporalUrl = page.getTemporalUrl();

            if (temporalUrl != null && !temporalUrl.isBlank()) {
                attachments.add(FileAttachmentDTO.builder()
                    .id(page.getId())
                    .name(page.getDisplayLabel())
                    .type("image/png")
                    .url(temporalUrl)
                    .pageIndex(page.getPageIndex())
                    .build());

                Map<String, Object> pageInfo = new HashMap<>();
                pageInfo.put("pageId", page.getId());
                pageInfo.put("pageIndex", page.getPageIndex());
                pageInfo.put("sourceFileName", page.getSourceFileName());
                // Include source relative path for who detection from file path
                if (page.getSourceRelativePath() != null) {
                    pageInfo.put("sourceRelativePath", page.getSourceRelativePath());
                }
                pageInfoList.add(pageInfo);
            }
            else {
                log.warn("Page {} missing pre-loaded temporal URL, skipping", page.getId());
            }
        }

        if (!attachments.isEmpty()) {
            log.info("Built {} attachments from pre-loaded temporal URLs (zero storage API calls)", attachments.size());
        }

        return attachments;
    }

    /**
     * Build attachments using temporal URLs (memory-efficient approach). Uses storage
     * service's temporal token feature to generate secure download URLs. Memory savings:
     * ~97% (from ~440MB to ~10MB per batch of 10 pages).
     */
    private List<FileAttachmentDTO> buildAttachmentsWithTemporalUrls(List<DocumentPage> pages,
            List<Map<String, Object>> pageInfoList) {
        List<FileAttachmentDTO> attachments = new ArrayList<>();

        // Collect all storage IDs for batch temporal URL generation
        List<String> storageIds = pages.stream().map(DocumentPage::getStorageId).filter(Objects::nonNull).toList();

        if (storageIds.isEmpty()) {
            log.warn("No storage IDs found for pages");
            return attachments;
        }

        // Batch fetch temporal URLs from storage service (with caching)
        Map<String, String> temporalUrlsByStorageId = new HashMap<>();
        try {
            Map<String, CloudFileResponse> cached = cachingStorageService.getDocumentDetailsWithCache(storageIds,
                    temporalUrlExpiration);
            for (Map.Entry<String, CloudFileResponse> entry : cached.entrySet()) {
                if (entry.getValue().getTemporalUrl() != null) {
                    temporalUrlsByStorageId.put(entry.getKey(), entry.getValue().getTemporalUrl());
                }
            }
            log.debug("Fetched {} temporal URLs for {} storage IDs (cache-enabled)", temporalUrlsByStorageId.size(),
                    storageIds.size());
        }
        catch (Exception e) {
            log.error("Failed to fetch temporal URLs, falling back to base64: {}", e.getMessage());
            return buildAttachmentsWithBase64(pages, pageInfoList);
        }

        // Build attachments with temporal URLs
        for (DocumentPage page : pages) {
            String temporalUrl = temporalUrlsByStorageId.get(page.getStorageId());

            if (temporalUrl != null) {
                attachments.add(FileAttachmentDTO.builder()
                    .id(page.getId())
                    .name(page.getDisplayLabel())
                    .type("image/png")
                    .url(temporalUrl) // Use URL instead of base64
                    .pageIndex(page.getPageIndex())
                    .build());

                Map<String, Object> pageInfo = new HashMap<>();
                pageInfo.put("pageId", page.getId());
                pageInfo.put("pageIndex", page.getPageIndex());
                pageInfo.put("sourceFileName", page.getSourceFileName());
                // Include source relative path for who detection from file path
                if (page.getSourceRelativePath() != null) {
                    pageInfo.put("sourceRelativePath", page.getSourceRelativePath());
                }
                pageInfoList.add(pageInfo);
            }
            else {
                log.warn("No temporal URL found for page {}, skipping", page.getId());
                pageInfoList.add(Map.of("pageId", page.getId(), "pageIndex", page.getPageIndex(), "error",
                        "No temporal URL available"));
            }
        }

        log.info("Built {} attachments with temporal URLs (memory-efficient mode)", attachments.size());
        return attachments;
    }

    /**
     * Build attachments using base64 encoding (legacy approach). Downloads images and
     * encodes them as base64 strings. Higher memory usage but works without temporal URL
     * support.
     */
    private List<FileAttachmentDTO> buildAttachmentsWithBase64(List<DocumentPage> pages,
            List<Map<String, Object>> pageInfoList) {
        List<FileAttachmentDTO> attachments = new ArrayList<>();

        for (DocumentPage page : pages) {
            try {
                byte[] imageBytes = storageFileDownloader.downloadFileAsBytes(page.getStorageId());
                String base64Content = java.util.Base64.getEncoder().encodeToString(imageBytes);

                attachments.add(FileAttachmentDTO.builder()
                    .id(page.getId())
                    .name(page.getDisplayLabel())
                    .type("image/png")
                    .contentBase64(base64Content)
                    .pageIndex(page.getPageIndex())
                    .build());

                Map<String, Object> pageInfo = new HashMap<>();
                pageInfo.put("pageId", page.getId());
                pageInfo.put("pageIndex", page.getPageIndex());
                pageInfo.put("sourceFileName", page.getSourceFileName());
                // Include source relative path for who detection from file path
                if (page.getSourceRelativePath() != null) {
                    pageInfo.put("sourceRelativePath", page.getSourceRelativePath());
                }
                pageInfoList.add(pageInfo);

            }
            catch (Exception e) {
                log.warn("Failed to load page image {}: {}", page.getId(), e.getMessage());
                pageInfoList.add(Map.of("pageId", page.getId(), "pageIndex", page.getPageIndex(), "error",
                        "Failed to load image"));
            }
        }

        log.info("Built {} attachments with base64 encoding (legacy mode)", attachments.size());
        return attachments;
    }

    /**
     * Build prompt inputs for page classification. Filters available document types based
     * on visa type to guide LLM classification.
     */
    private Map<String, Object> buildPromptInputs(List<Map<String, Object>> pageInfoList, VisaType visaType,
            Map<String, Object> caseContext, String caseId) {
        Map<String, Object> inputs = new HashMap<>();

        // Include caseId for referenceId tracking in prompt_executions
        if (caseId != null) {
            inputs.put("caseId", caseId);
        }

        // Filter document types based on visa type with descriptions to help LLM
        List<Map<String, String>> documentTypeDescriptions = getDocumentTypeDescriptionsForVisa(visaType);

        inputs.put("available_document_types", documentTypeDescriptions);
        inputs.put("visa_type", visaType != null ? visaType.name() : null);
        inputs.put("page_count", pageInfoList.size());
        inputs.put("pages", pageInfoList);
        inputs.put("case_context", caseContext);

        return inputs;
    }

    /**
     * Get document types with descriptions for LLM prompt. Provides name and description
     * to help LLM accurately classify.
     */
    private List<Map<String, String>> getDocumentTypeDescriptionsForVisa(VisaType visaType) {
        return getFilteredDocumentTypes(null).stream()
            .map(dt -> Map.of("name", dt.name(), "description", dt.getDescription()))
            .toList();
    }

    /**
     * Get document type names for JSON schema enum. Returns just the enum names for
     * structured output validation.
     */
    private List<String> getDocumentTypesForVisa(VisaType visaType) {
        return getFilteredDocumentTypes(visaType).stream().map(Enum::name).toList();
    }

    /**
     * Filter document types based on visa type. Filters by categories appropriate for the
     * visa, falls back to all types if null. Excludes ADDITIONAL_DOCUMENT as it's a
     * catch-all that shouldn't guide classification.
     */
    private List<DocumentType> getFilteredDocumentTypes(VisaType visaType) {
        if (visaType == null) {
            // No visa type - return all document types except ADDITIONAL_DOCUMENT
            return Arrays.stream(DocumentType.values()).filter(dt -> dt != DocumentType.ADDITIONAL_DOCUMENT).toList();
        }

        // Get relevant categories for this visa type
        Set<DocumentType.DocumentCategory> relevantCategories = new HashSet<>(
                DocumentType.DocumentCategory.getTemplateCategoriesForVisa(visaType));

        // Always include UNCLASSIFIED for classification flexibility
        relevantCategories.add(DocumentType.DocumentCategory.UNCLASSIFIED);
        relevantCategories.add(DocumentType.DocumentCategory.INTAKE_FORM);

        // Filter document types by relevant categories, excluding ADDITIONAL_DOCUMENT
        return Arrays.stream(DocumentType.values())
            .filter(dt -> dt != DocumentType.ADDITIONAL_DOCUMENT)
            .filter(dt -> relevantCategories.contains(dt.getCategory()))
            .toList();
    }

    /**
     * Build JSON schema for page classification response.
     *
     * NOTE: page_id is required for accurate matching in multi-document batches, where
     * multiple pages can have the same page_index (e.g., page 0 from doc1 and page 0 from
     * doc2).
     */
    private Map<String, Object> buildPageClassificationSchema(VisaType visaType) {
        // TODO: Temporarily use all document types for broader classification coverage
        // Excludes ADDITIONAL_DOCUMENT as it's a catch-all that shouldn't guide
        // classification
        List<String> documentTypes = Arrays.stream(DocumentType.values())
            .filter(dt -> dt != DocumentType.ADDITIONAL_DOCUMENT)
            .map(Enum::name)
            .toList();

        // Person identity schema (for IDENTITY category documents only)
        Map<String, Object> personIdentityProperties = new java.util.LinkedHashMap<>();
        personIdentityProperties.put("person_name",
                Map.of("type", "string", "description", "Full name as shown on identity document (e.g., 'ZHANG XUN')"));
        personIdentityProperties.put("document_number",
                Map.of("type", "string", "description", "Passport or ID number (e.g., 'E12345678')"));
        personIdentityProperties.put("date_of_birth",
                Map.of("type", "string", "description", "Date of birth in DD-MM-YYYY format (e.g., '15-01-1990')"));
        personIdentityProperties.put("nationality",
                Map.of("type", "string", "description", "Country of nationality (e.g., 'China', 'British Citizen')"));

        Map<String, Object> personIdentitySchema = Map.of("type", "object", "properties", personIdentityProperties,
                "additionalProperties", false);

        // Financial metadata schema (for BANK_STATEMENT)
        Map<String, Object> financialMetadataProperties = new java.util.LinkedHashMap<>();
        financialMetadataProperties.put("account_holder_name",
                Map.of("type", "string", "description", "Account holder name(s) as printed on statement"));
        financialMetadataProperties.put("account_number",
                Map.of("type", "string", "description", "Account number (full or partial)"));
        financialMetadataProperties.put("bank_name",
                Map.of("type", "string", "description", "Issuing bank or building society name"));

        Map<String, Object> financialMetadataSchema = Map.of("type", "object", "properties",
                financialMetadataProperties, "additionalProperties", false);

        // Employment metadata schema (for Payslip documents)
        Map<String, Object> employmentMetadataProperties = new java.util.LinkedHashMap<>();
        employmentMetadataProperties.put("employer_name",
                Map.of("type", "string", "description", "Employer/company name shown on payslip"));
        employmentMetadataProperties.put("employee_name",
                Map.of("type", "string", "description", "Employee name shown on payslip"));

        Map<String, Object> employmentMetadataSchema = Map.of("type", "object", "properties",
                employmentMetadataProperties, "additionalProperties", false);

        // Who schema (role of document owner) - optional field, null if uncertain
        Map<String, Object> whoSchema = Map.of("type", "string", "enum",
                List.of("applicant", "sponsor", "dependant", "adviser"), "description",
                "Role of document owner. Only set when there is CLEAR evidence from file path or name match. Set null if uncertain.");

        // Use LinkedHashMap to preserve property order for clearer schema
        Map<String, Object> properties = new java.util.LinkedHashMap<>();
        properties.put("page_id", Map.of("type", "string", "description", "The unique page ID from the input"));
        properties.put("page_index", Map.of("type", "integer"));
        properties.put("document_type", Map.of("type", "string", "enum", documentTypes));
        properties.put("confidence", Map.of("type", "number", "minimum", 0, "maximum", 1));
        properties.put("is_document_boundary", Map.of("type", "boolean"));
        properties.put("detected_date", Map.of("type", "string"));
        properties.put("brief_summary", Map.of("type", "string", "description",
                "Concise description for sorting (max 100 chars, e.g., 'Barclays Statement, Jan 2025, page 1/3')"));
        properties.put("who", whoSchema);
        properties.put("who_reasoning", Map.of("type", "string", "description",
                "Brief explanation for the who decision. Required even when who is null."));
        properties.put("person_identity", personIdentitySchema);
        properties.put("financial_metadata", financialMetadataSchema);
        properties.put("employment_metadata", employmentMetadataSchema);
        properties.put("reasoning", Map.of("type", "string"));

        Map<String, Object> classificationItem = Map.of("type", "object", "properties", properties, "required",
                List.of("page_id", "document_type", "confidence", "is_document_boundary", "brief_summary"),
                "additionalProperties", false);

        return Map.of("type", "object", "properties",
                Map.of("page_classifications", Map.of("type", "array", "items", classificationItem)), "required",
                List.of("page_classifications"), "additionalProperties", false);
    }

    /**
     * Parse LLM response into PageClassificationResult objects.
     *
     * Matching strategy (in priority order): 1. By page_id: Most accurate, requires LLM
     * to echo back the page ID 2. By result order: Assumes LLM returns results in same
     * order as input batch 3. Fallback: Mark unmatched pages as OTHER
     *
     * NOTE: For cross-document batches, page_index is ambiguous (multiple pages can have
     * the same index from different documents), so we DON'T use it for matching.
     */
    @SuppressWarnings("unchecked")
    private List<PageClassificationResult> parseClassificationResponse(Map<String, Object> response,
            List<DocumentPage> pages) {

        List<PageClassificationResult> results = new ArrayList<>();

        // Build page lookup by ID for page_id matching
        Map<String, DocumentPage> pagesById = pages.stream().collect(Collectors.toMap(DocumentPage::getId, p -> p));

        List<Map<String, Object>> classifications = (List<Map<String, Object>>) response
            .getOrDefault("page_classifications", List.of());

        // Track which pages have been matched (for result order matching)
        Set<String> matchedPageIds = new java.util.HashSet<>();

        for (int i = 0; i < classifications.size(); i++) {
            Map<String, Object> classification = classifications.get(i);

            // Strategy 1: Match by page_id (most accurate)
            String pageId = (String) classification.get("page_id");
            DocumentPage page = pageId != null ? pagesById.get(pageId) : null;

            // Strategy 2: Match by result order (assumes LLM returns in same order as
            // input)
            if (page == null && i < pages.size()) {
                page = pages.get(i);
                log.debug("Matched page by result order position {}: pageId={}", i, page.getId());
            }

            if (page == null) {
                log.warn("Could not match classification at index {}", i);
                continue;
            }

            // Avoid duplicate matching
            if (matchedPageIds.contains(page.getId())) {
                log.warn("Page {} already matched, skipping duplicate classification", page.getId());
                continue;
            }
            matchedPageIds.add(page.getId());

            DocumentType documentType = parseDocumentType((String) classification.get("document_type"));
            Double confidence = parseDouble(classification.get("confidence"));
            Boolean isDocumentBoundary = (Boolean) classification.getOrDefault("is_document_boundary", false);
            String detectedDate = (String) classification.get("detected_date");
            String briefSummary = truncateBriefSummary((String) classification.get("brief_summary"));
            String reasoning = truncateReasoning((String) classification.get("reasoning"));

            // Parse who field (role of document owner)
            String who = parseWho((String) classification.get("who"));

            // Parse person identity (only for IDENTITY category documents)
            PersonIdentity personIdentity = parsePersonIdentity(classification.get("person_identity"), documentType);

            // Parse financial metadata (only for bank statement documents)
            Map<String, String> financialMetadata = parseFinancialMetadata(classification.get("financial_metadata"),
                    documentType);

            // Parse employment metadata (only for payslip documents)
            Map<String, String> employmentMetadata = parseEmploymentMetadata(classification.get("employment_metadata"),
                    documentType);

            results.add(PageClassificationResult.builder()
                .pageId(page.getId())
                .pageIndex(page.getPageIndex())
                .documentType(documentType)
                .confidence(confidence != null ? confidence : 0.0)
                .reasoning(reasoning)
                .isDocumentBoundary(Boolean.TRUE.equals(isDocumentBoundary))
                .detectedDate(detectedDate)
                .briefSummary(briefSummary)
                .who(who)
                .personIdentity(personIdentity)
                .financialMetadata(financialMetadata)
                .employmentMetadata(employmentMetadata)
                .build());
        }

        // Fill in any missing pages with OTHER classification
        for (DocumentPage page : pages) {
            if (!matchedPageIds.contains(page.getId())) {
                log.warn("No classification returned for page {}, defaulting to OTHER", page.getId());
                results.add(createFallbackResult(page, "No classification returned from LLM"));
            }
        }

        // Sort by page index
        results.sort(Comparator.comparingInt(PageClassificationResult::getPageIndex));

        return results;
    }

    /**
     * Truncate reasoning string to fit database column (max 500 chars).
     */
    private String truncateReasoning(String reasoning) {
        if (reasoning == null) {
            return null;
        }
        if (reasoning.length() <= 450) {
            return reasoning;
        }
        return reasoning.substring(0, 447) + "...";
    }

    /**
     * Truncate brief summary to fit database column (200 chars).
     */
    private String truncateBriefSummary(String briefSummary) {
        if (briefSummary == null) {
            return null;
        }
        if (briefSummary.length() <= 200) {
            return briefSummary;
        }
        return briefSummary.substring(0, 197) + "...";
    }

    /**
     * Persist classification results to DocumentPage entities. Stores metadata in the
     * JSON classificationMetadata field.
     */
    private void persistClassificationResults(List<DocumentPage> pages, List<PageClassificationResult> results) {
        Map<String, PageClassificationResult> resultByPageId = results.stream()
            .collect(Collectors.toMap(PageClassificationResult::getPageId, r -> r));

        for (DocumentPage page : pages) {
            PageClassificationResult result = resultByPageId.get(page.getId());
            if (result != null) {
                page.setDetectedDocumentType(result.getDocumentType());
                page.setClassificationConfidence(result.getConfidence());
                page.setClassificationReasoning(result.getReasoning());
                page.setIsDocumentBoundary(result.isDocumentBoundary());
                page.setDetectedDate(result.getDetectedDate());
                page.setBriefSummary(result.getBriefSummary());
                page.setPersonIdentity(result.getPersonIdentity());

                // Build and set classification metadata JSON
                Map<String, Object> metadata = buildClassificationMetadata(result);
                if (metadata != null) {
                    page.setClassificationMetadata(metadata);
                }

                documentPageRepository.save(page);
            }
        }
    }

    /**
     * Create a fallback result for pages that failed classification.
     */
    private PageClassificationResult createFallbackResult(DocumentPage page, String reason) {
        String truncatedReason = truncateReasoning("Classification failed: " + reason);
        return PageClassificationResult.builder()
            .pageId(page.getId())
            .pageIndex(page.getPageIndex())
            .documentType(DocumentType.ADDITIONAL_DOCUMENT)
            .confidence(0.0)
            .reasoning(truncatedReason)
            .isDocumentBoundary(false)
            .detectedDate(null)
            .briefSummary(null)
            .build();
    }

    private DocumentType parseDocumentType(String typeStr) {
        if (typeStr == null || typeStr.isBlank()) {
            return DocumentType.ADDITIONAL_DOCUMENT;
        }
        try {
            return DocumentType.valueOf(typeStr.trim().toUpperCase());
        }
        catch (IllegalArgumentException e) {
            log.warn("Unknown document type: {}, defaulting to OTHER", typeStr);
            return DocumentType.ADDITIONAL_DOCUMENT;
        }
    }

    private Double parseDouble(Object value) {
        if (value == null)
            return null;
        if (value instanceof Number)
            return ((Number) value).doubleValue();
        try {
            return Double.parseDouble(value.toString());
        }
        catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseInteger(Object value) {
        if (value == null)
            return null;
        if (value instanceof Number)
            return ((Number) value).intValue();
        try {
            return Integer.parseInt(value.toString());
        }
        catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Parse and validate the 'who' field from LLM response. Valid values: "applicant",
     * "sponsor", "dependant", "adviser", or null.
     * @param who The who value from LLM response
     * @return Normalized who value, or null if invalid
     */
    private String parseWho(String who) {
        if (who == null || who.isBlank()) {
            return null;
        }

        String normalized = who.trim().toLowerCase();

        // Validate against allowed values
        return switch (normalized) {
            case "applicant", "sponsor", "dependant", "adviser" -> normalized;
            // Handle common variations
            case "dependent" -> "dependant"; // American spelling
            case "advisor" -> "adviser"; // American spelling
            default -> {
                log.debug("Unknown 'who' value: {}, treating as null", who);
                yield null;
            }
        };
    }

    /**
     * Parse person identity from LLM response. Only processes identity for IDENTITY
     * category documents.
     * @param personIdentityObj The person_identity object from LLM response
     * @param documentType The classified document type
     * @return PersonIdentity if valid data present for IDENTITY documents, null otherwise
     */
    @SuppressWarnings("unchecked")
    private PersonIdentity parsePersonIdentity(Object personIdentityObj, DocumentType documentType) {
        // Only extract for IDENTITY category documents
        if (documentType == null || documentType.getCategory() != DocumentType.DocumentCategory.IDENTITY) {
            return null;
        }

        if (personIdentityObj == null) {
            return null;
        }

        try {
            Map<String, Object> identity = (Map<String, Object>) personIdentityObj;

            String personName = (String) identity.get("person_name");
            String documentNumber = (String) identity.get("document_number");
            String dateOfBirth = (String) identity.get("date_of_birth");
            String nationality = (String) identity.get("nationality");

            // Only create PersonIdentity if at least document_number or person_name is
            // present
            if ((documentNumber == null || documentNumber.isBlank()) && (personName == null || personName.isBlank())) {
                log.debug("No valid person identity data for IDENTITY document");
                return null;
            }

            PersonIdentity personIdentity = PersonIdentity.builder()
                .personName(personName)
                .documentNumber(documentNumber)
                .dateOfBirth(dateOfBirth)
                .nationality(nationality)
                .build();

            log.debug("Extracted person identity: name={}, docNumber={}", personName, documentNumber);
            return personIdentity;

        }
        catch (Exception e) {
            log.warn("Failed to parse person identity: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Parse financial metadata from LLM response. Only processes metadata for
     * BANK_STATEMENT documents.
     * @param financialMetadataObj The financial_metadata object from LLM response
     * @param documentType The classified document type
     * @return Map of financial metadata if valid data present, null otherwise
     */
    @SuppressWarnings("unchecked")
    private Map<String, String> parseFinancialMetadata(Object financialMetadataObj, DocumentType documentType) {
        // Only extract for bank statement documents
        if (documentType == null || documentType != DocumentType.BANK_STATEMENT) {
            return null;
        }

        if (financialMetadataObj == null) {
            return null;
        }

        try {
            Map<String, Object> metadata = (Map<String, Object>) financialMetadataObj;

            String accountHolderName = (String) metadata.get("account_holder_name");
            String accountNumber = (String) metadata.get("account_number");
            String bankName = (String) metadata.get("bank_name");

            // Only create metadata map if at least account_number is present
            if (accountNumber == null || accountNumber.isBlank()) {
                log.debug("No valid financial metadata for bank statement document");
                return null;
            }

            Map<String, String> result = new java.util.HashMap<>();
            result.put("account_holder_name", accountHolderName);
            result.put("account_number", accountNumber);
            result.put("bank_name", bankName);

            log.debug("Extracted financial metadata: account={}, bank={}", accountNumber, bankName);
            return result;

        }
        catch (Exception e) {
            log.warn("Failed to parse financial metadata: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Parse employment metadata from LLM response. Only processes metadata for Payslip
     * documents.
     * @param employmentMetadataObj The employment_metadata object from LLM response
     * @param documentType The classified document type
     * @return Map of employment metadata if valid data present, null otherwise
     */
    @SuppressWarnings("unchecked")
    private Map<String, String> parseEmploymentMetadata(Object employmentMetadataObj, DocumentType documentType) {
        // Only extract for payslip documents
        if (documentType == null || documentType != DocumentType.PAYSLIP) {
            return null;
        }

        if (employmentMetadataObj == null) {
            return null;
        }

        try {
            Map<String, Object> metadata = (Map<String, Object>) employmentMetadataObj;

            String employerName = (String) metadata.get("employer_name");
            String employeeName = (String) metadata.get("employee_name");

            // Only create metadata map if at least employee_name is present
            if (employeeName == null || employeeName.isBlank()) {
                log.debug("No valid employment metadata for payslip document");
                return null;
            }

            Map<String, String> result = new java.util.HashMap<>();
            result.put("employer_name", employerName);
            result.put("employee_name", employeeName);

            log.debug("Extracted employment metadata: employee={}, employer={}", employeeName, employerName);
            return result;

        }
        catch (Exception e) {
            log.warn("Failed to parse employment metadata: {}", e.getMessage());
            return null;
        }
    }

    // ========== Cross-Document Batch Classification ==========

    /**
     * Classify a batch of pages that can span multiple documents. Used by
     * PreClassifyStreamHandler for cross-document batch processing.
     *
     * NOTE: This method does NOT use @Transactional to avoid holding DB connections
     * during long-running I/O operations (image downloads, LLM calls). Persistence is
     * handled separately via persistResult().
     * @param pages Batch of pages to classify (max 10 recommended)
     * @param visaType Visa type for classification context
     * @return Classification results for each page in the batch
     */
    public List<PageClassificationResult> classifyPageBatch(List<DocumentPage> pages, VisaType visaType) {
        if (pages.isEmpty()) {
            return List.of();
        }

        log.debug("Classifying cross-document batch of {} pages", pages.size());

        // Build case context and extract caseId from first page's document
        String firstDocumentId = pages.getFirst().getSourceDocument().getId();
        Map<String, Object> caseContext = buildCaseContext(firstDocumentId);
        String caseId = extractCaseIdFromDocument(firstDocumentId);

        try {
            return classifyBatch(pages, visaType, caseContext, caseId);
        }
        catch (Exception e) {
            log.error("Cross-document batch classification failed: {}", e.getMessage(), e);
            // Return fallback results for all pages in batch
            return pages.stream().map(page -> createFallbackResult(page, e.getMessage())).toList();
        }
    }

    /**
     * Persist a single classification result to the database. Separated from
     * classification for minimal transaction scope. Stores metadata in both legacy
     * columns (backward compatibility) and JSON field (new approach).
     * @param result Classification result to persist
     */
    @Transactional
    public void persistResult(PageClassificationResult result) {
        documentPageRepository.findById(result.getPageId()).ifPresent(page -> {
            page.setDetectedDocumentType(result.getDocumentType());
            page.setClassificationConfidence(result.getConfidence());
            page.setClassificationReasoning(result.getReasoning());
            page.setIsDocumentBoundary(result.isDocumentBoundary());
            page.setDetectedDate(result.getDetectedDate());
            page.setBriefSummary(result.getBriefSummary());
            page.setPersonIdentity(result.getPersonIdentity());

            // Build classification metadata JSON (new approach)
            Map<String, Object> metadata = buildClassificationMetadata(result);
            page.setClassificationMetadata(metadata);

            // Also set legacy columns for backward compatibility
            if (result.getFinancialMetadata() != null) {
                page.setAccountHolderName(result.getFinancialMetadata().get("account_holder_name"));
                page.setAccountNumber(result.getFinancialMetadata().get("account_number"));
                page.setBankName(result.getFinancialMetadata().get("bank_name"));
            }

            if (result.getEmploymentMetadata() != null) {
                page.setEmployerName(result.getEmploymentMetadata().get("employer_name"));
                page.setEmployeeName(result.getEmploymentMetadata().get("employee_name"));
            }

            documentPageRepository.save(page);
            log.debug("Persisted classification result for page {}: type={}, confidence={}, who={}", page.getId(),
                    result.getDocumentType(), result.getConfidence(), result.getWho());
        });
    }

    /**
     * Build classification metadata JSON from classification result. Contains: who,
     * accountHolderName, accountNumber, bankName, employerName, employeeName.
     */
    private Map<String, Object> buildClassificationMetadata(PageClassificationResult result) {
        Map<String, Object> metadata = new HashMap<>();

        // Add who (role of document owner)
        if (result.getWho() != null) {
            metadata.put("who", result.getWho());
        }

        // Add financial metadata (for bank statements)
        if (result.getFinancialMetadata() != null) {
            String accountHolder = result.getFinancialMetadata().get("account_holder_name");
            String accountNumber = result.getFinancialMetadata().get("account_number");
            String bankName = result.getFinancialMetadata().get("bank_name");

            if (accountHolder != null && !accountHolder.isBlank()) {
                metadata.put("accountHolderName", accountHolder);
            }
            if (accountNumber != null && !accountNumber.isBlank()) {
                metadata.put("accountNumber", accountNumber);
            }
            if (bankName != null && !bankName.isBlank()) {
                metadata.put("bankName", bankName);
            }
        }

        // Add employment metadata (for payslips)
        if (result.getEmploymentMetadata() != null) {
            String employerName = result.getEmploymentMetadata().get("employer_name");
            String employeeName = result.getEmploymentMetadata().get("employee_name");

            if (employerName != null && !employerName.isBlank()) {
                metadata.put("employerName", employerName);
            }
            if (employeeName != null && !employeeName.isBlank()) {
                metadata.put("employeeName", employeeName);
            }
        }

        return metadata.isEmpty() ? null : metadata;
    }

    /**
     * Persist multiple classification results in a single transaction. More efficient for
     * batch operations.
     * @param results List of classification results to persist
     */
    @Transactional
    public void persistResults(List<PageClassificationResult> results) {
        if (results == null || results.isEmpty()) {
            return;
        }

        // Batch fetch all pages in one query instead of N individual queries
        List<String> pageIds = results.stream().map(PageClassificationResult::getPageId).toList();

        List<DocumentPage> pages = documentPageRepository.findAllById(pageIds);
        Map<String, DocumentPage> pagesById = pages.stream().collect(Collectors.toMap(DocumentPage::getId, p -> p));

        Map<String, PageClassificationResult> resultsById = results.stream()
            .collect(Collectors.toMap(PageClassificationResult::getPageId, r -> r, (a, b) -> a));

        // Apply classification results to pages
        List<DocumentPage> updatedPages = new ArrayList<>();
        for (DocumentPage page : pages) {
            PageClassificationResult result = resultsById.get(page.getId());
            if (result != null) {
                page.setDetectedDocumentType(result.getDocumentType());
                page.setClassificationConfidence(result.getConfidence());
                page.setClassificationReasoning(result.getReasoning());
                page.setIsDocumentBoundary(result.isDocumentBoundary());
                page.setDetectedDate(result.getDetectedDate());
                page.setBriefSummary(result.getBriefSummary());
                page.setPersonIdentity(result.getPersonIdentity());

                // Build and set classification metadata JSON (new approach)
                Map<String, Object> metadata = buildClassificationMetadata(result);
                page.setClassificationMetadata(metadata);

                // Also set legacy columns for backward compatibility
                if (result.getFinancialMetadata() != null) {
                    page.setAccountHolderName(result.getFinancialMetadata().get("account_holder_name"));
                    page.setAccountNumber(result.getFinancialMetadata().get("account_number"));
                    page.setBankName(result.getFinancialMetadata().get("bank_name"));
                }

                if (result.getEmploymentMetadata() != null) {
                    page.setEmployerName(result.getEmploymentMetadata().get("employer_name"));
                    page.setEmployeeName(result.getEmploymentMetadata().get("employee_name"));
                }

                updatedPages.add(page);
            }
        }

        // Batch save all updated pages
        documentPageRepository.saveAll(updatedPages);
        log.info("Persisted {} classification results in batch", updatedPages.size());
    }

    /**
     * Persist classification results asynchronously. Returns immediately, persistence
     * happens in background. Use this when you don't need to wait for persistence to
     * complete.
     * @param results List of classification results to persist
     * @param executor Executor for async operation
     * @return CompletableFuture that completes when persistence is done
     */
    public java.util.concurrent.CompletableFuture<Void> persistResultsAsync(List<PageClassificationResult> results,
            java.util.concurrent.Executor executor) {
        return java.util.concurrent.CompletableFuture.runAsync(() -> persistResults(results), executor);
    }

}
