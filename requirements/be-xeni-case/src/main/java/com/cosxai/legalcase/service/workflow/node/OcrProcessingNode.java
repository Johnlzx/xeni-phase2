package com.cosxai.legalcase.service.workflow.node;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.domain.*;
import com.cosxai.legalcase.domain.prompt.PromptExecution;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.service.prompt.PromptExecutionService;
import com.cosxai.legalcase.service.workflow.ProgressReporter;
import com.cosxai.legalcase.util.HashUtils;
import com.cosxai.legalcase.util.JsonParsingUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.cosxai.legalcase.service.stream.ConversationConstants.ERROR_TYPE_SYSTEM;

/**
 * Simplified comprehensive OCR processing node using AbstractWorkflowNode templates
 * Reduced from ~666 lines to ~450 lines while maintaining full functionality Combines
 * document type classification, OCR extraction and profile consolidation
 *
 * IMPORTANT: Restored missing CaseDocument update logic that was lost in refactoring.
 * Updates database with: - DocumentType (document classification result) - metadataJson
 * (pure OCR extracted data only, no processing metadata)
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.document.processing.consolidated", havingValue = "true", matchIfMissing = false)
public class OcrProcessingNode extends AbstractWorkflowNode {

    private final PromptExecutionService promptExecutionService;

    private final LegalCaseRepository legalCaseRepository;

    private final ObjectMapper objectMapper;

    @Value("${app.prompt.templates.document-comprehensive-processor:Document OCR Processor}")
    private String comprehensivePromptName;

    @Override
    public void process(DocumentContext context) {
        // Use complete management template with automatic status and event handling
        processWithCompleteManagement(context,
                ProcessingConfiguration.builder()
                    .startStatus(CaseDocument.DocumentStatus.OCR_PROCESSING)
                    .successStatus(CaseDocument.DocumentStatus.OCR_COMPLETED)
                    .failureStatus(CaseDocument.DocumentStatus.OCR_FAILED)
                    .eventType("OCR_PROCESSING")
                    .build());
    }

    @Override
    protected void doProcess(DocumentContext context) {
        // Validate and get required entities
        if (!validatePrerequisites(context)) {
            return;
        }

        LegalCase legalCase = legalCaseRepository.findById(context.getCaseId())
            .orElseThrow(() -> new ResourceNotFoundException("Legal case", "id", context.getCaseId()));

        // Store entities for event publishing
        setMetadata(context, "legal_case", legalCase);

        // Execute comprehensive processing
        executeOCRProcessing(context, legalCase);
    }

    @Override
    public boolean canHandle(DocumentContext context) {
        // Check document status - should be ready for ocr
        if (context.getDocumentId() != null) {
            CaseDocument.DocumentStatus currentStatus = getCurrentDocumentStatus(context.getDocumentId());
            boolean statusReady = (currentStatus == CaseDocument.DocumentStatus.SUBMITTED
                    || currentStatus == CaseDocument.DocumentStatus.OCR_FAILED);

            if (!statusReady) {
                log.debug("OcrProcessingNode cannot handle - current status: {}", currentStatus);
                return false;
            }
        }

        return context.hasProcessedAttachments() && !context.hasErrors() && context.getCaseId() != null;
    }

    @Override
    public int getOrder() {
        return 3; // Run after preprocessing (1) and classification (2)
    }

    /**
     * Validate prerequisites - simplified validation
     */
    private boolean validatePrerequisites(DocumentContext context) {
        if (!context.hasProcessedAttachments()) {
            context.addError(new ProcessingError("OCR_PROCESSING_ERROR", "No processed attachments available"));
            return false;
        }

        if (context.getCaseId() == null) {
            context.addError(new ProcessingError("OCR_PROCESSING_ERROR", "Case ID is required"));
            return false;
        }

        return true;
    }

    /**
     * Execute comprehensive processing - unified flow
     */
    private void executeOCRProcessing(DocumentContext context, LegalCase legalCase) {
        long startTime = System.currentTimeMillis();

        try {
            // Report progress: Starting OCR processing - consistent with
            // OcrProcessingStartedEvent
            String documentName = context.getUploadedFile() != null ? context.getUploadedFile().getOriginalFilename()
                    : "Unknown Document";
            if (shouldBypassOcr(context)) {
                log.info("Text import detected, bypassing OCR for document: {}", context.getDocumentId());
                handleBypassedOcr(context);
                return;
            }

            // Build prompt inputs
            Map<String, Object> promptInputs = buildPromptInputs(context, legalCase);

            // Report progress: Executing AI prompt
            com.cosxai.legalcase.service.workflow.ProgressReporter.reportGenericProgress(context, "ai_analysis",
                    "started", "Executing AI document analysis", "AI_ANALYSIS_STARTED", null);

            // Execute prompt
            PromptExecution execution = promptExecutionService.executePrompt(comprehensivePromptName, promptInputs,
                    null, context.getProcessedAttachments());

            if (execution.isSuccessful() && execution.getContent() != null) {
                // Report progress: Processing results
                com.cosxai.legalcase.service.workflow.ProgressReporter.reportGenericProgress(context,
                        "result_processing", "started", "Processing OCR analysis results", "RESULT_PROCESSING_STARTED",
                        null);

                processSuccessfulResult(context, execution.getContent(), context.getProfileId());

                // Report success completion - consistent with OcrProcessingCompletedEvent
                long processingDuration = System.currentTimeMillis() - startTime;
                com.cosxai.legalcase.service.workflow.ProgressReporter.reportOcrCompleted(context, documentName, true,
                        null, processingDuration, null);
            }
            else {
                String errorMsg = "Comprehensive processing failed: " + execution.getErrorMessage();
                context.addError(new ProcessingError("OCR_PROCESSING_ERROR", errorMsg));

                // Report error via progress callback - consistent with
                // OcrProcessingCompletedEvent
                long processingDuration = System.currentTimeMillis() - startTime;
                com.cosxai.legalcase.service.workflow.ProgressReporter.reportOcrCompleted(context, documentName, false,
                        errorMsg, processingDuration, ERROR_TYPE_SYSTEM);
            }

        }
        catch (Exception e) {
            log.error("Error during comprehensive OCR processing for case: {}", context.getCaseId(), e);
            context.addError(
                    new ProcessingError("OCR_PROCESSING_ERROR", "Comprehensive processing failed: " + e.getMessage()));

            // Report error via progress callback - consistent with
            // OcrProcessingCompletedEvent
            String documentName = context.getUploadedFile() != null ? context.getUploadedFile().getOriginalFilename()
                    : "Unknown Document";
            long processingDuration = System.currentTimeMillis() - startTime;
            String errorMsg = "OCR processing failed: " + e.getMessage();
            ProgressReporter.reportOcrCompleted(context, documentName, false, errorMsg, processingDuration,
                    ERROR_TYPE_SYSTEM);
        }
    }

    /**
     * Build prompt inputs - consolidated input preparation
     */
    private Map<String, Object> buildPromptInputs(DocumentContext context, LegalCase legalCase) {
        Map<String, Object> inputs = new HashMap<>();

        // Add attachments data
        List<FileAttachmentDTO> attachments = context.getProcessedAttachments();
        inputs.put("attachments", attachments.stream().map(this::convertAttachmentForPrompt).toList());

        // Add case information
        inputs.put("caseId", context.getCaseId());
        inputs.put("documentId", context.getDocumentId());
        inputs.put("case_title", legalCase.getTitle());
        inputs.put("visa_type", legalCase.getVisaType().getDisplayName());

        // Add workflow type
        WorkflowType workflowType = context.getWorkflowType();
        inputs.put("workflow_type", workflowType != null ? workflowType.name() : "PROFILE_COLLECTION");

        Map<String, Object> metadata = context.getMetadata();
        if (metadata != null && !metadata.isEmpty()) {
            if (Boolean.TRUE.equals(metadata.get("email_import"))) {
                inputs.put("source_type", "email");
                Object emailMetadata = metadata.get("email_metadata");
                if (emailMetadata instanceof Map<?, ?> map) {
                    inputs.put("email_metadata", map);
                }
            }
            inputs.put("processing_metadata", metadata);
        }

        return inputs;
    }

    private boolean shouldBypassOcr(DocumentContext context) {
        Map<String, Object> metadata = context.getMetadata();
        if (metadata == null) {
            return false;
        }
        return Boolean.TRUE.equals(metadata.get("ocr_preparsed"))
                || Boolean.TRUE.equals(metadata.get("document_preparsed"));
    }

    private void handleBypassedOcr(DocumentContext context) {
        setMetadata(context, "ocr_bypass", "ocr_preparsed");

        if (context.getDocumentType() == null) {
            context.setDocumentType(DocumentType.ADDITIONAL_DOCUMENT);
        }

        if (context.getExtractionConfidence() == null) {
            context.setExtractionConfidence("100%");
        }
        if (context.getClassificationConfidence() == null) {
            context.setClassificationConfidence("100%");
        }

        Map<String, Object> response = new HashMap<>();
        response.put("source", "ocr_preparsed");
        response.put("extracted_data", new HashMap<>(context.getExtractedData()));
        setMetadata(context, "ocr_response", response);

        updateCaseDocumentWithOcrResults(context);
        updateBatchProcessingStatus(context);
    }

    /**
     * Convert attachment for prompt processing - exclude Base64 content from persistence
     * Base64 content is passed directly to AI service but not stored in inputParameters
     */
    private Map<String, Object> convertAttachmentForPrompt(FileAttachmentDTO attachment) {
        Map<String, Object> attachmentData = new HashMap<>();
        attachmentData.put("name", attachment.getName());
        attachmentData.put("type", attachment.getType());
        attachmentData.put("size", attachment.getSize());
        // Generate content hash for caching/identification purposes only
        if (attachment.getContentBase64() != null) {
            attachmentData.put("contentHash", HashUtils.generateContentHash(attachment.getContentBase64()));
        }
        // Note: contentBase64 is intentionally excluded from inputParameters to prevent
        // database bloat
        // The actual content is passed separately to the AI service via the attachments
        // parameter
        return attachmentData;
    }

    /**
     * Process successful result - simplified response handling
     */
    @SuppressWarnings("unchecked")
    private void processSuccessfulResult(DocumentContext context, String result, String profileId) {
        try {
            Map<String, Object> response = objectMapper.readValue(result, Map.class);

            // Process each section of the response
            processDocumentClassification(context, response);
            processOcrExtraction(context, response);
            processValidationSummary(context, response);

            // Check overall processing status
            Map<String, Object> processingStatus = (Map<String, Object>) response.get("processing_status");
            if (processingStatus != null) {
                Boolean success = (Boolean) processingStatus.get("success");
                if (Boolean.FALSE.equals(success)) {
                    String errorMsg = (String) processingStatus.getOrDefault("error_message", "Processing failed");
                    context.addError(new ProcessingError("OCR_PROCESSING_ERROR", errorMsg));
                }
            }

            // Store complete response for event publishing
            setMetadata(context, "ocr_response", response);

            // Update CaseDocument with OCR results
            updateCaseDocumentWithOcrResults(context);

            // Update batch context if this is part of batch processing
            updateBatchProcessingStatus(context);

        }
        catch (Exception e) {
            log.error("Failed to process successful OCR result: {}", e.getMessage(), e);
            context.addError(new ProcessingError("OCR_PROCESSING_ERROR",
                    "Failed to parse processing results: " + e.getMessage()));
        }
    }

    /**
     * Process document classification - simplified
     */
    @SuppressWarnings("unchecked")
    private void processDocumentClassification(DocumentContext context, Map<String, Object> response) {
        Map<String, Object> classification = (Map<String, Object>) response.get("document_classification");
        if (classification != null) {
            String documentType = JsonParsingUtils.getStringValue(classification, "document_type");
            String confidence = JsonParsingUtils.getStringValue(classification, "classification_confidence");

            processIf(documentType, type -> {
                try {
                    DocumentType docType = DocumentType.valueOf(type.toUpperCase());
                    context.setDocumentType(docType);
                    context.setClassificationConfidence(confidence);
                    log.info("Document classified as: {} (confidence: {})", docType, confidence);
                }
                catch (IllegalArgumentException e) {
                    log.warn("Unknown document type: {}", type);
                }
            });
        }
    }

    /**
     * Process OCR extraction - simplified
     */
    @SuppressWarnings("unchecked")
    private void processOcrExtraction(DocumentContext context, Map<String, Object> response) {
        Map<String, Object> ocrData = (Map<String, Object>) response.get("ocr_extraction");
        if (ocrData != null) {
            Map<String, Object> extractedData = (Map<String, Object>) ocrData.get("extracted_data");
            String extractionConfidence = JsonParsingUtils.getStringValue(ocrData, "extraction_confidence");

            if (extractedData != null) {
                // Clean and set extracted data
                Map<String, Object> cleanedData = JsonParsingUtils.cleanEmptyValues(extractedData);
                context.setExtractedData(cleanedData);
                context.setExtractionConfidence(extractionConfidence);
                log.info("OCR extraction completed with {} fields (confidence: {})", cleanedData.size(),
                        extractionConfidence);
            }
        }
    }

    /**
     * Process validation summary - simplified validation tracking
     */
    @SuppressWarnings("unchecked")
    private void processValidationSummary(DocumentContext context, Map<String, Object> response) {
        Map<String, Object> validation = (Map<String, Object>) response.get("validation_summary");
        if (validation != null) {
            setMetadata(context, "validation_summary", validation);
            log.debug("Validation summary processed");
        }
    }

    /**
     * Parse completion percentage from confidence string
     */
    private Integer parseCompletionPercentage(String confidenceStr) {
        try {
            if (confidenceStr != null && confidenceStr.contains("%")) {
                String percentStr = confidenceStr.replaceAll("[^0-9.]", "");
                return new BigDecimal(percentStr).intValue();
            }
            return null;
        }
        catch (Exception e) {
            log.warn("Failed to parse completion percentage from: {}", confidenceStr);
            return null;
        }
    }

    /**
     * Update CaseDocument with OCR extracted data only Stores pure OCR extraction results
     * in metadataJson without any processing metadata This was missing in previous
     * refactoring and is essential for data persistence
     */
    private void updateCaseDocumentWithOcrResults(DocumentContext context) {
        if (context.getDocumentId() == null) {
            log.warn("No document ID available for updating CaseDocument with OCR extracted data");
            return;
        }

        try {
            caseDocumentRepository.findById(context.getDocumentId()).ifPresent(document -> {
                boolean updated = false;

                // Update document type if available
                if (context.getDocumentType() != null) {
                    document.setDocumentType(context.getDocumentType());
                    updated = true;
                    log.debug("Updated document type to: {} for document: {}", context.getDocumentType(),
                            document.getId());
                }

                // Update metadata with OCR extracted data only
                Map<String, Object> metadata = new HashMap<>();

                // Only store OCR extraction results - the raw extracted data
                if (context.getExtractedData() != null && !context.getExtractedData().isEmpty()) {
                    // Store the extracted data directly as the metadata
                    metadata = new HashMap<>(context.getExtractedData());
                    updated = true;
                }

                // Convert metadata back to JSON and save
                if (updated) {
                    try {
                        document.setMetadataJson(objectMapper.writeValueAsString(metadata));
                        caseDocumentRepository.save(document);

                        log.info(
                                "Successfully updated CaseDocument {} with OCR extracted data: type={}, extracted_fields={}",
                                document.getId(), context.getDocumentType(), metadata.size());

                    }
                    catch (Exception e) {
                        log.error("Failed to serialize OCR extracted data for document {}: {}", document.getId(),
                                e.getMessage());
                        context.addError(new ProcessingError("OCR_METADATA_UPDATE_ERROR",
                                "Failed to update document with OCR extracted data: " + e.getMessage()));
                    }
                }
            });

        }
        catch (Exception e) {
            log.error("Failed to update CaseDocument with OCR extracted data for document {}: {}",
                    context.getDocumentId(), e.getMessage(), e);
            context.addError(new ProcessingError("CASE_DOCUMENT_UPDATE_ERROR",
                    "Failed to update document with OCR extracted data: " + e.getMessage()));
        }
    }

    /**
     * Update batch processing status if this is part of batch processing This ensures
     * batch context stays synchronized with individual document progress
     */
    private void updateBatchProcessingStatus(DocumentContext context) {
        if (!context.isBatchProcessing()) {
            return; // Not in batch mode, nothing to update
        }

        try {
            // Update the batch context with this document's OCR completion
            String documentId = context.getDocumentId();
            String batchId = context.getBatchId();

            if (documentId != null && batchId != null) {
                boolean ocrCompleted = context.getDocumentType() != null && context.getExtractedData() != null
                        && !context.getExtractedData().isEmpty();

                // Update batch status in DocumentContext itself
                context.updateDocumentOcrStatus(documentId, ocrCompleted, context.getDocumentType(),
                        context.getExtractedData());

                log.debug("Updated batch processing status for document {} in batch {}: OCR completed = {}", documentId,
                        batchId, ocrCompleted);
            }

        }
        catch (Exception e) {
            log.warn("Failed to update batch processing status: {}", e.getMessage());
            // Don't fail the entire processing for batch status update issues
        }
    }

}
