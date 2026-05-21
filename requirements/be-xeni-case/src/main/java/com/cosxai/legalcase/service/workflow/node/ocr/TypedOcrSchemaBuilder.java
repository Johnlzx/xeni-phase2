package com.cosxai.legalcase.service.workflow.node.ocr;

import com.cosxai.legalcase.domain.DocumentType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Builds JSON Schema for typed OCR structured outputs. Creates OpenAI-compatible
 * structured output schemas with proper $ref resolution.
 */
@Slf4j
@Component
public class TypedOcrSchemaBuilder {

    /**
     * Build typed OCR JSON Schema based on document type.
     *
     * Schema includes: - document_quality: Quality assessment of the document -
     * ocr_extraction: Extracted data with confidence metrics - extracted_data: Uses
     * actual schema from combinedTemplateJson (if available) - processing_status:
     * Success/failure status
     *
     * IMPORTANT: The `definitions` from extractedDataSchema are moved to the ROOT level
     * so that $ref resolution works correctly.
     * @param docType The document type being processed
     * @param typedMode Whether using typed extraction (with schema guidance)
     * @param extractedDataSchema The actual schema structure from combinedTemplateJson
     * (nullable)
     * @return JSON Schema compatible with OpenAI Structured Outputs
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> build(DocumentType docType, boolean typedMode, Map<String, Object> extractedDataSchema) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("additionalProperties", false);

        // Extract definitions from extractedDataSchema to move to root level
        Map<String, Object> rootDefinitions = new LinkedHashMap<>();
        Map<String, Object> properties = new LinkedHashMap<>();

        // 1. Document Quality Assessment
        properties.put("document_quality", buildDocumentQualitySchema());

        // 2. OCR Extraction (main data section)
        Map<String, Object> extractedDataSchemaObj = buildExtractedDataSchema(extractedDataSchema, rootDefinitions);
        properties.put("ocr_extraction", buildOcrExtractionSchema(extractedDataSchemaObj));

        // 3. Processing Status
        properties.put("processing_status", buildProcessingStatusSchema());

        schema.put("properties", properties);

        // Add definitions at root level for $ref resolution (matches #/definitions/...
        // format in $ref)
        if (!rootDefinitions.isEmpty()) {
            schema.put("definitions", rootDefinitions);
        }

        // All top-level fields are required
        schema.put("required", Arrays.asList("document_quality", "ocr_extraction", "processing_status"));

        log.debug("Built typed OCR schema for docType={}, typedMode={}, properties={}, rootDefinitions={}", docType,
                typedMode, properties.size(), rootDefinitions.size());

        return schema;
    }

    private Map<String, Object> buildDocumentQualitySchema() {
        Map<String, Object> quality = new LinkedHashMap<>();
        quality.put("type", "object");
        quality.put("additionalProperties", false);
        quality.put("properties",
                Map.of("document_quality",
                        Map.of("type", "string", "enum", Arrays.asList("Excellent", "Good", "Fair", "Poor")),
                        "quality_notes", Map.of("type", "string"), "is_readable", Map.of("type", "boolean")));
        return quality;
    }

    private Map<String, Object> buildOcrExtractionSchema(Map<String, Object> extractedDataSchemaObj) {
        Map<String, Object> extraction = new LinkedHashMap<>();
        extraction.put("type", "object");
        extraction.put("additionalProperties", false);
        extraction.put("properties",
                Map.of("extracted_data", extractedDataSchemaObj, "extraction_confidence", Map.of("type", "string"),
                        "confidence_score", Map.of("type", "number", "minimum", 0.0, "maximum", 1.0), "extraction_mode",
                        Map.of("type", "string", "enum", Arrays.asList("typed", "generic")), "extraction_notes",
                        Map.of("type", "string")));
        return extraction;
    }

    private Map<String, Object> buildProcessingStatusSchema() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("type", "object");
        status.put("additionalProperties", false);
        status.put("properties", Map.of("success", Map.of("type", "boolean"), "error_message", Map.of("type", "string"),
                "processing_notes", Map.of("type", "string")));
        return status;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> buildExtractedDataSchema(Map<String, Object> extractedDataSchema,
            Map<String, Object> rootDefinitions) {
        if (extractedDataSchema == null || extractedDataSchema.isEmpty()) {
            log.debug("Using flexible schema for extracted_data (generic mode)");
            return Map.of("type", "object", "additionalProperties", true);
        }

        // Separate schema keywords from property definitions
        Map<String, Object> dataProperties = new LinkedHashMap<>();
        List<String> requiredFields = new ArrayList<>();

        for (Map.Entry<String, Object> entry : extractedDataSchema.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if ("definitions".equals(key) || "$defs".equals(key)) {
                // Move definitions to root level
                if (value instanceof Map) {
                    rootDefinitions.putAll((Map<String, Object>) value);
                }
            }
            else if ("type".equals(key) || "additionalProperties".equals(key)) {
                // Skip - we'll add them ourselves
            }
            else if ("required".equals(key)) {
                if (value instanceof List) {
                    requiredFields.addAll((List<String>) value);
                }
            }
            else if ("properties".equals(key)) {
                if (value instanceof Map) {
                    dataProperties.putAll((Map<String, Object>) value);
                }
            }
            else {
                // Mount path property (identityDocuments, personalDetails, etc.)
                dataProperties.put(key, value);
            }
        }

        // Build proper JSON Schema structure
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", "object");
        result.put("additionalProperties", false);
        result.put("properties", dataProperties);
        if (!requiredFields.isEmpty()) {
            result.put("required", requiredFields);
        }

        log.debug("Using typed schema for extracted_data with {} properties, {} definitions moved to root",
                dataProperties.size(), rootDefinitions.size());

        return result;
    }

}
