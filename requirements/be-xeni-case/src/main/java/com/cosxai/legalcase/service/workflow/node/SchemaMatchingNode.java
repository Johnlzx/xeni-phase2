package com.cosxai.legalcase.service.workflow.node;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.ProcessingError;
import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.schema.SchemaHintSummary;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.cosxai.legalcase.util.HashUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Schema matching node for document processing workflow.
 *
 * Matches document pages against visa profile schemas to determine which schema sections
 * are relevant for OCR extraction. Requires documentType to be pre-set in context (from
 * pre-classification stage).
 *
 * This node runs after preprocessing and before OCR to route pages to appropriate
 * schema-based extraction.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SchemaMatchingNode extends AbstractWorkflowNode {

    private final PromptExecutionService promptExecutionService;

    private final ObjectMapper objectMapper;

    private final LegalCaseRepository legalCaseRepository;

    private final VisaProfileSchemaRegistry schemaRegistry;

    @Value("${app.prompt.templates.schema-matcher:Schema Router}")
    private String schemaMatcherPromptName;

    @Value("${app.schema-matching.retry.max-attempts:3}")
    private int maxRetryAttempts;

    @Value("${app.schema-matching.retry.delay-ms:1000}")
    private long retryDelayMs;

    @Value("${app.schema-matching.max-images-per-batch:50}")
    private int maxImagesPerBatch;

    @Override
    public void process(DocumentContext context) {
        processWithCompleteManagement(context, ProcessingConfiguration.builder().build());
    }

    @Override
    protected void doProcess(DocumentContext context) {
        if (!validatePrerequisites(context)) {
            return;
        }

        try {
            int pageCount = context.getProcessedAttachments().size();

            log.info("Starting schema matching for case {}, documentType: {}, pages: {}", context.getCaseId(),
                    context.getDocumentType(), pageCount);

            doSchemaMatching(context, pageCount);

            setCompletionMetadata(context, true, "schema_matching");
        }
        catch (Exception e) {
            log.error("Schema matching error for case {}: {}", context.getCaseId(), e.getMessage(), e);
            context.addError(new ProcessingError("SCHEMA_MATCHING_ERROR", e.getMessage()));
        }
    }

    /**
     * Execute schema matching with retry and batching support. Matches document pages
     * against schema hints to identify relevant schema sections. Automatically batches
     * requests when page count exceeds maxImagesPerBatch limit.
     */
    private void doSchemaMatching(DocumentContext context, int pageCount) throws Exception {
        List<FileAttachmentDTO> allAttachments = context.getProcessedAttachments();

        // Check if batching is needed (Azure OpenAI limit is 50 images per request)
        if (allAttachments.size() > maxImagesPerBatch) {
            log.info("Document has {} pages, exceeds batch limit of {}. Using batched processing.",
                    allAttachments.size(), maxImagesPerBatch);
            doSchemaMatchingBatched(context, pageCount, allAttachments);
            return;
        }

        // Single batch processing
        doSchemaMatchingSingleBatch(context, pageCount, allAttachments);
    }

    /**
     * Process schema matching in batches when document exceeds image limit.
     */
    private void doSchemaMatchingBatched(DocumentContext context, int totalPageCount,
            List<FileAttachmentDTO> allAttachments) throws Exception {

        List<List<FileAttachmentDTO>> batches = partitionList(allAttachments, maxImagesPerBatch);
        log.info("Split {} pages into {} batches for schema matching", totalPageCount, batches.size());

        List<Map<String, Object>> allPageClassifications = new java.util.ArrayList<>();
        String inferredDocType = null;
        int pageOffset = 0;

        for (int batchIdx = 0; batchIdx < batches.size(); batchIdx++) {
            List<FileAttachmentDTO> batch = batches.get(batchIdx);
            int batchSize = batch.size();

            log.info("Processing batch {}/{} with {} pages (offset: {})", batchIdx + 1, batches.size(), batchSize,
                    pageOffset);

            Map<String, Object> batchResult = executeSingleBatch(context, batchSize, batch, pageOffset);

            if (batchResult == null) {
                log.warn("Batch {}/{} returned null result, continuing with other batches", batchIdx + 1,
                        batches.size());
                pageOffset += batchSize;
                continue;
            }

            // Extract document type from first successful batch
            if (inferredDocType == null) {
                inferredDocType = (String) batchResult.get("document_type");
            }

            // Collect page classifications with adjusted page indices
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> pageClassifications = (List<Map<String, Object>>) batchResult
                .get("page_classifications");

            if (pageClassifications != null) {
                for (Map<String, Object> pc : pageClassifications) {
                    Map<String, Object> adjusted = new HashMap<>(pc);
                    int originalIndex = ((Number) pc.get("page_index")).intValue();
                    adjusted.put("page_index", originalIndex + pageOffset);
                    allPageClassifications.add(adjusted);
                }
            }

            pageOffset += batchSize;
        }

        // Set inferred document type
        if (inferredDocType != null && !inferredDocType.isBlank()) {
            try {
                DocumentType inferredType = DocumentType.valueOf(inferredDocType);
                context.setDocumentType(inferredType);
                context.setDocumentCategory(inferredType.getCategory());
                log.info("Set inferred document type from batched schema matching: {} (category: {})", inferredType,
                        inferredType.getCategory());
            }
            catch (IllegalArgumentException e) {
                log.warn("Invalid document type from LLM: {}", inferredDocType);
            }
        }

        // Build merged result
        Map<String, Object> mergedResult = new HashMap<>();
        mergedResult.put("document_type", inferredDocType);
        mergedResult.put("total_pages", totalPageCount);
        mergedResult.put("page_classifications", allPageClassifications);

        PageClassificationParser.ParseResult parseResult = PageClassificationParser.parsePageLevelResponse(mergedResult,
                totalPageCount);

        context.setDocumentSegments(parseResult.segments());
        log.info("Batched schema matching completed: {} segments from {} pages across {} batches",
                parseResult.segments().size(), totalPageCount, batches.size());

        boolean hasSchemaMatches = parseResult.matchedSchemas() != null && !parseResult.matchedSchemas().isEmpty();

        if (hasSchemaMatches) {
            context.setMatchedSchemas(parseResult.matchedSchemas());
        }
        else {
            log.warn("No schema matches found for case {} after batched processing", context.getCaseId());
        }

        setMetadata(context, "schema_matching_result", mergedResult);
        setMetadata(context, "segment_count", parseResult.segments().size());
        setMetadata(context, "schema_matching_mode", "batched");
        setMetadata(context, "batch_count", batches.size());
        setMetadata(context, "schema_matches_empty", !hasSchemaMatches);
    }

    /**
     * Execute schema matching for a single batch of attachments. Returns the raw result
     * map or null if all retries failed.
     */
    private Map<String, Object> executeSingleBatch(DocumentContext context, int batchPageCount,
            List<FileAttachmentDTO> attachments, int pageOffset) throws InterruptedException {

        Map<String, Object> params = buildPromptInputsForBatch(context, batchPageCount, attachments, pageOffset);
        Map<String, Object> responseSchema = buildResponseSchema(batchPageCount);

        Exception lastException = null;

        for (int attempt = 1; attempt <= maxRetryAttempts; attempt++) {
            boolean skipCache = attempt > 1;

            try {
                if (attempt > 1) {
                    log.info("Schema matching batch retry attempt {}/{} for case {} (pageOffset={}, skipCache={})",
                            attempt, maxRetryAttempts, context.getCaseId(), pageOffset, skipCache);
                    Thread.sleep(retryDelayMs);
                }

                PromptExecution exec = promptExecutionService.executePromptWithStructuredOutputs(
                        schemaMatcherPromptName, params, responseSchema, attachments, true);

                if (!exec.isSuccessful() || exec.getContent() == null) {
                    String msg = "Schema matching batch execution failed: " + exec.getErrorMessage();
                    log.warn("Batch attempt {}/{}: {}", attempt, maxRetryAttempts, msg);
                    lastException = new RuntimeException(msg);
                    continue;
                }

                @SuppressWarnings("unchecked")
                Map<String, Object> result = objectMapper.readValue(exec.getContent(), Map.class);
                return result;

            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            }
            catch (Exception e) {
                log.warn("Schema matching batch attempt {}/{} failed for case {}: {}", attempt, maxRetryAttempts,
                        context.getCaseId(), e.getMessage());
                lastException = e;
            }
        }

        log.error("Schema matching batch failed after {} attempts (pageOffset={}): {}", maxRetryAttempts, pageOffset,
                lastException != null ? lastException.getMessage() : "Unknown error");
        return null;
    }

    /**
     * Process schema matching for a single batch (non-batched path).
     */
    private void doSchemaMatchingSingleBatch(DocumentContext context, int pageCount,
            List<FileAttachmentDTO> attachments) throws Exception {

        Map<String, Object> params = buildPromptInputs(context, pageCount);
        Map<String, Object> responseSchema = buildResponseSchema(pageCount);

        Exception lastException = null;

        for (int attempt = 1; attempt <= maxRetryAttempts; attempt++) {
            try {
                if (attempt > 1) {
                    log.info("Schema matching retry attempt {}/{} for case {})", attempt, maxRetryAttempts,
                            context.getCaseId());
                    Thread.sleep(retryDelayMs);
                }

                PromptExecution exec = promptExecutionService.executePromptWithStructuredOutputs(
                        schemaMatcherPromptName, params, responseSchema, attachments, true);

                if (!exec.isSuccessful() || exec.getContent() == null) {
                    String msg = "Schema matching execution failed: " + exec.getErrorMessage();
                    log.warn("Attempt {}/{}: {}", attempt, maxRetryAttempts, msg);
                    lastException = new RuntimeException(msg);
                    continue;
                }

                @SuppressWarnings("unchecked")
                Map<String, Object> result = objectMapper.readValue(exec.getContent(), Map.class);

                // Extract and set inferred document type from LLM response
                String inferredTypeName = (String) result.get("document_type");
                if (inferredTypeName != null && !inferredTypeName.isBlank()) {
                    try {
                        DocumentType inferredType = DocumentType.valueOf(inferredTypeName);
                        context.setDocumentType(inferredType);
                        context.setDocumentCategory(inferredType.getCategory());
                        log.info("Set inferred document type from schema matching: {} (category: {})", inferredType,
                                inferredType.getCategory());
                    }
                    catch (IllegalArgumentException e) {
                        log.warn("Invalid document type from LLM: {}", inferredTypeName);
                    }
                }

                PageClassificationParser.ParseResult parseResult = PageClassificationParser
                    .parsePageLevelResponse(result, pageCount);

                context.setDocumentSegments(parseResult.segments());
                log.info("Schema matching completed: {} segments from {} pages", parseResult.segments().size(),
                        pageCount);

                boolean hasSchemaMatches = parseResult.matchedSchemas() != null
                        && !parseResult.matchedSchemas().isEmpty();

                if (!hasSchemaMatches && attempt < maxRetryAttempts) {
                    log.warn("Attempt {}/{}: No schema matches found, will retry", attempt, maxRetryAttempts);
                    lastException = new RuntimeException("Empty schema matches");
                    continue;
                }

                if (hasSchemaMatches) {
                    context.setMatchedSchemas(parseResult.matchedSchemas());
                }
                else {
                    log.warn("No schema matches found for case {} after {} attempts - accepting empty result",
                            context.getCaseId(), attempt);
                }

                setMetadata(context, "schema_matching_result", result);
                setMetadata(context, "segment_count", parseResult.segments().size());
                setMetadata(context, "schema_matching_attempts", attempt);
                setMetadata(context, "schema_matches_empty", !hasSchemaMatches);

                return;

            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            }
            catch (Exception e) {
                log.warn("Schema matching attempt {}/{} failed for case {}: {}", attempt, maxRetryAttempts,
                        context.getCaseId(), e.getMessage());
                lastException = e;
            }
        }

        String msg = String.format("Schema matching failed after %d attempts: %s", maxRetryAttempts,
                lastException != null ? lastException.getMessage() : "Unknown error");
        context.addError(new ProcessingError("SCHEMA_MATCHING_ERROR", msg));
        log.error(msg, lastException);
    }

    /**
     * Partition a list into sublists of specified size.
     */
    private <T> List<List<T>> partitionList(List<T> list, int size) {
        List<List<T>> partitions = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i += size) {
            partitions.add(list.subList(i, Math.min(i + size, list.size())));
        }
        return partitions;
    }

    /**
     * Build prompt inputs for a specific batch of attachments.
     */
    private Map<String, Object> buildPromptInputsForBatch(DocumentContext context, int batchPageCount,
            List<FileAttachmentDTO> batchAttachments, int pageOffset) {

        Map<String, Object> inputs = new HashMap<>();
        inputs.put("caseId", context.getCaseId());
        inputs.put("groupId", context.getGroupId());
        inputs.put("total_pages", batchPageCount);
        inputs.put("page_offset", pageOffset);

        inputs.put("attachments", batchAttachments.stream().map(this::convertAttachmentForPrompt).toList());

        inputs.put("filename_hint",
                context.getUploadedFile() != null ? context.getUploadedFile().getOriginalFilename() : null);
        inputs.put("metadata", context.getMetadata());

        // Schema hints for matching
        VisaType visaType = getVisaTypeForCase(context.getCaseId());
        List<SchemaHintSummary> relevantHints = schemaRegistry.getLlmHintsByVisaType(visaType);
        List<Map<String, String>> schemaHints = relevantHints.stream()
            .map(hint -> Map.of("schemaId", hint.schemaId(), "title", hint.title(), "hint", hint.hint()))
            .toList();
        inputs.put("schema_hints", schemaHints);

        // Provide possible document types for type inference
        DocumentType.DocumentCategory category = context.getDocumentCategory();
        if (category != null) {
            List<String> possibleTypes = DocumentType.getDocumentsByCategory(category)
                .stream()
                .map(Enum::name)
                .toList();
            inputs.put("possible_document_types", possibleTypes);
        }

        return inputs;
    }

    @Override
    public boolean canHandle(DocumentContext context) {
        // Skip if already has errors
        if (context.hasErrors()) {
            return false;
        }

        // Require processed attachments
        if (!context.hasProcessedAttachments()) {
            log.debug("Skipping schema matching: no processed attachments");
            return false;
        }

        // Require either documentType or category to be set
        if (context.getDocumentType() == null && context.getDocumentCategory() == null) {
            log.debug("Skipping schema matching: neither documentType nor category set");
            return false;
        }

        // Skip if schema matches already exist
        if (context.getMatchedSchemas() != null && !context.getMatchedSchemas().isEmpty()) {
            log.debug("Skipping schema matching: matchedSchemas already set");
            return false;
        }

        log.info("Schema matching enabled for documentType: {}, category: {}", context.getDocumentType(),
                context.getDocumentCategory());
        return true;
    }

    @Override
    public int getOrder() {
        return 2; // After PreprocessingNode (1), before OCR (3)
    }

    private boolean validatePrerequisites(DocumentContext context) {
        if (!context.hasProcessedAttachments()) {
            context.addError(new ProcessingError("SCHEMA_MATCHING_ERROR", "No processed attachments available"));
            return false;
        }
        if (context.getDocumentType() == null && context.getDocumentCategory() == null) {
            context.addError(new ProcessingError("SCHEMA_MATCHING_ERROR",
                    "Either DocumentType or DocumentCategory must be set before schema matching"));
            return false;
        }
        return true;
    }

    private Map<String, Object> buildPromptInputs(DocumentContext context, int pageCount) {
        Map<String, Object> inputs = new HashMap<>();
        inputs.put("caseId", context.getCaseId());
        inputs.put("groupId", context.getGroupId());
        inputs.put("total_pages", pageCount);

        List<FileAttachmentDTO> attachments = context.getProcessedAttachments();
        inputs.put("attachments", attachments.stream().map(this::convertAttachmentForPrompt).toList());

        inputs.put("filename_hint",
                context.getUploadedFile() != null ? context.getUploadedFile().getOriginalFilename() : null);
        inputs.put("metadata", context.getMetadata());

        // Schema hints for matching - LLM matches based on content, not pre-determined
        // type
        VisaType visaType = getVisaTypeForCase(context.getCaseId());
        List<SchemaHintSummary> relevantHints = schemaRegistry.getLlmHintsByVisaType(visaType);
        List<Map<String, String>> schemaHints = relevantHints.stream()
            .map(hint -> Map.of("schemaId", hint.schemaId(), "title", hint.title(), "hint", hint.hint()))
            .toList();
        inputs.put("schema_hints", schemaHints);

        // Provide possible document types for type inference (based on category if
        // available)
        DocumentType.DocumentCategory category = context.getDocumentCategory();
        if (category != null) {
            List<String> possibleTypes = DocumentType.getDocumentsByCategory(category)
                .stream()
                .map(Enum::name)
                .toList();
            inputs.put("possible_document_types", possibleTypes);
        }

        return inputs;
    }

    /**
     * Build JSON Schema for schema matching structured output.
     */
    private Map<String, Object> buildResponseSchema(int pageCount) {
        Map<String, Object> schemaMatchItem = Map.of("type", "object", "properties",
                Map.of("schema_id", Map.of("type", "string", "description", "Schema identifier"), "confidence",
                        Map.of("type", "number", "minimum", 0, "maximum", 1), "reason",
                        Map.of("type", "string", "description", "Why this schema matches")),
                "required", List.of("schema_id", "confidence"), "additionalProperties", false);

        Map<String, Object> pageClassificationItem = Map.of("type", "object", "properties",
                Map.of("page_index", Map.of("type", "integer", "minimum", 0, "description", "0-based page index"),
                        "matched_schemas",
                        Map.of("type", "array", "items", schemaMatchItem, "description",
                                "Schemas that match this page content")),
                "required", List.of("page_index", "matched_schemas"), "additionalProperties", false);

        List<String> documentTypes = java.util.Arrays.stream(DocumentType.values()).map(Enum::name).toList();

        return Map.of("type", "object", "properties",
                Map.of("document_type",
                        Map.of("type", "string", "enum", documentTypes, "description",
                                "Confirmed document type (should match input)"),
                        "total_pages", Map.of("type", "integer", "description", "Total pages in document"),
                        "page_classifications",
                        Map.of("type", "array", "items", pageClassificationItem, "description",
                                "Per-page schema matching details")),
                "required", List.of("document_type", "page_classifications"), "additionalProperties", false);
    }

    private VisaType getVisaTypeForCase(String caseId) {
        if (caseId == null) {
            return null;
        }
        return legalCaseRepository.findById(caseId).map(legalCase -> legalCase.getVisaType()).orElse(null);
    }

    private Map<String, Object> convertAttachmentForPrompt(FileAttachmentDTO attachment) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", attachment.getName());
        m.put("type", attachment.getType());
        m.put("size", attachment.getSize());
        if (attachment.getContentBase64() != null) {
            m.put("contentHash", HashUtils.generateContentHash(attachment.getContentBase64()));
        }
        return m;
    }

}
