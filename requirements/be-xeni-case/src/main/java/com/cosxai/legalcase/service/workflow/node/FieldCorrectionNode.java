package com.cosxai.legalcase.service.workflow.node;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.domain.CaseDocument;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.IssueResolutionContext;
import com.cosxai.legalcase.enums.ResolutionMethod;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Simplified field correction node using AbstractWorkflowNode templates Reduced from ~296
 * lines to ~150 lines while maintaining full functionality
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FieldCorrectionNode extends AbstractWorkflowNode {

    private final ObjectMapper objectMapper;

    @Override
    public void process(DocumentContext context) {
        if (!(context instanceof IssueResolutionContext issueContext)) {
            log.warn("FieldCorrectionNode received non-IssueResolutionContext: {}", context.getClass());
            return;
        }

        if (!issueContext.isFieldCorrection()) {
            log.debug("Skipping field correction - resolution method is: {}", issueContext.getResolutionMethod());
            return;
        }

        // Use the complete management template
        processWithCompleteManagement(context, ProcessingConfiguration.builder().eventType("FIELD_CORRECTION").build());
    }

    @Override
    protected void doProcess(DocumentContext context) {
        IssueResolutionContext issueContext = (IssueResolutionContext) context;

        log.info("Starting field correction for document: {} with {} corrections", issueContext.getTargetDocumentId(),
                issueContext.getFieldCorrections().size());

        // Load and process target document
        CaseDocument targetDocument = loadTargetDocument(issueContext);
        applyFieldCorrections(issueContext, targetDocument);
        caseDocumentRepository.save(targetDocument);

        // Update context with success metadata
        setMetadata(context,
                Map.of("field_correction_completed", true, "corrected_fields",
                        issueContext.getFieldCorrections().keySet(), "correction_timestamp",
                        LocalDateTime.now().toString(), "target_document", targetDocument));

        log.info("Field correction completed successfully for document: {}", targetDocument.getId());
    }

    @Override
    public boolean canHandle(DocumentContext context) {
        if (!(context instanceof IssueResolutionContext issueContext)) {
            return false;
        }

        return issueContext.getResolutionMethod() == ResolutionMethod.FIELD_CORRECTION
                && issueContext.hasTargetDocument() && !issueContext.getFieldCorrections().isEmpty()
                && !context.hasErrors();
    }

    @Override
    public int getOrder() {
        return 1; // Run early in issue resolution workflow
    }

    /**
     * Load target document - simplified with error handling
     */
    private CaseDocument loadTargetDocument(IssueResolutionContext context) {
        String documentId = context.getTargetDocumentId();
        CaseDocument document = caseDocumentRepository.findById(documentId)
            .orElseThrow(() -> new ResourceNotFoundException("CaseDocument", "id", documentId));

        context.setTargetDocument(document);
        return document;
    }

    /**
     * Apply field corrections - simplified and robust
     */
    private void applyFieldCorrections(IssueResolutionContext context, CaseDocument document) {
        try {
            Map<String, Object> extractedData = parseDocumentMetadata(document);

            // Apply corrections using utility method
            for (Map.Entry<String, Object> correction : context.getFieldCorrections().entrySet()) {
                String fieldPath = correction.getKey();
                Object newValue = correction.getValue();
                log.info("Applying field correction: {} -> {}", fieldPath, newValue);
                applyFieldCorrection(extractedData, fieldPath, newValue);
            }

            // Update document metadata
            String updatedMetadataJson = objectMapper.writeValueAsString(extractedData);
            document.setMetadataJson(updatedMetadataJson);

            log.info("Applied {} field corrections to document: {}", context.getFieldCorrections().size(),
                    document.getId());

        }
        catch (Exception e) {
            throw new RuntimeException("Failed to apply field corrections to document metadata", e);
        }
    }

    /**
     * Parse document metadata - simplified with safe fallback
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> parseDocumentMetadata(CaseDocument document) {
        try {
            if (document.getMetadataJson() == null || document.getMetadataJson().trim().isEmpty()) {
                return new HashMap<>();
            }
            return objectMapper.readValue(document.getMetadataJson(), new TypeReference<Map<String, Object>>() {
            });
        }
        catch (Exception e) {
            log.warn("Failed to parse document metadata, starting with empty map: {}", e.getMessage());
            return new HashMap<>();
        }
    }

    /**
     * Apply single field correction - supports nested paths
     */
    @SuppressWarnings("unchecked")
    private void applyFieldCorrection(Map<String, Object> extractedData, String fieldPath, Object newValue) {
        String[] pathParts = fieldPath.split("\\.");
        Map<String, Object> current = extractedData;

        // Navigate to parent of target field
        for (int i = 0; i < pathParts.length - 1; i++) {
            String part = pathParts[i];
            Object next = current.get(part);

            if (next instanceof Map) {
                current = (Map<String, Object>) next;
            }
            else {
                // Create missing intermediate objects
                Map<String, Object> newMap = new HashMap<>();
                current.put(part, newMap);
                current = newMap;
            }
        }

        // Set final field value
        String finalField = pathParts[pathParts.length - 1];
        Object oldValue = current.get(finalField);
        current.put(finalField, newValue);

        log.debug("Field correction applied: {} = {} -> {}", fieldPath, oldValue, newValue);
    }

}
