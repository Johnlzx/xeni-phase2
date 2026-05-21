package com.cosxai.legalcase.service.workflow.node.ocr;

import com.cosxai.core.common.exception.ResourceNotFoundException;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import com.cosxai.legalcase.schema.ComposedSchema;
import com.cosxai.legalcase.schema.VisaProfileSchemaRegistry;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.util.SchemaDocTypeResolver;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Resolves schema templates for typed OCR extraction. Handles three-tier resolution
 * strategy: 1. PRIMARY: x-docTypes annotation resolution 2. SECONDARY: matchedSchemas
 * from classification (x-llmHint based) 3. FALLBACK: Complete schema
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OcrSchemaResolver {

    private final LegalCaseRepository legalCaseRepository;

    private final VisaProfileSchemaRegistry schemaRegistry;

    private final ObjectMapper objectMapper;

    /**
     * Schema resolution result holder.
     */
    public record SchemaResolutionResult(boolean typedMode, Map<String, Object> extractedDataSchema,
            Map<String, Object> fullJsonSchema, VisaType visaType, List<Map<String, Object>> llmRules) {
        public static SchemaResolutionResult empty() {
            return new SchemaResolutionResult(false, null, null, null, List.of());
        }
    }

    /**
     * Resolve schema structure for structured output. Legacy method - uses document-level
     * matched schemas from context.
     */
    public SchemaResolutionResult resolveSchemaTemplate(DocumentContext context, DocumentType docType) {
        // Use document-level matched schemas (for workflows without page-level
        // classification)
        List<com.cosxai.legalcase.schema.SchemaMatchResult> matchedSchemas = context.hasMatchedSchemas()
                ? context.getMatchedSchemas() : List.of();
        return resolveSchemaTemplate(context.getCaseId(), docType, matchedSchemas);
    }

    /**
     * Resolve schema structure for structured output with segment-level matched schemas.
     * @param caseId Case ID for visa type lookup
     * @param docType Document type for context logging
     * @param matchedSchemas Segment-level matched schemas from classification
     * @return Schema resolution result with appropriate template
     */
    public SchemaResolutionResult resolveSchemaTemplate(String caseId, DocumentType docType,
            List<com.cosxai.legalcase.schema.SchemaMatchResult> matchedSchemas) {
        try {
            LegalCase legalCase = legalCaseRepository.findById(caseId)
                .orElseThrow(() -> new ResourceNotFoundException("Legal case", "id", caseId));

            VisaType visaType = legalCase.getVisaType() == null ? VisaType.NATURALISATION : legalCase.getVisaType();
            ComposedSchema schema = schemaRegistry.getSchema(visaType);
            if (schema == null) {
                throw new ResourceNotFoundException("Profile schema", "visaType", visaType.toString());
            }

            Map<String, Object> fullJsonSchema = schema.getJsonSchema();
            List<Map<String, Object>> llmRules = schema.getLlmRules();

            if (fullJsonSchema == null || fullJsonSchema.isEmpty()) {
                log.warn("Schema has empty jsonSchema for docType={}", docType);
                return new SchemaResolutionResult(false, null, null, legalCase.getVisaType(), llmRules);
            }

            JsonNode root = objectMapper.valueToTree(fullJsonSchema);

            // PRIMARY: Use matchedSchemas from segment classification
            if (matchedSchemas != null && !matchedSchemas.isEmpty()) {
                List<String> matchedMountPaths = resolveMatchedSchemasToMountPaths(matchedSchemas, root, visaType);
                if (!matchedMountPaths.isEmpty()) {
                    Map<String, Object> combinedTemplate = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(root,
                            matchedMountPaths, Set.of("default"), true);
                    if (!combinedTemplate.isEmpty()) {
                        log.info("Segment matchedSchemas resolution for docType={}, mountPaths={} (visaType={})",
                                docType, matchedMountPaths.size(), legalCase.getVisaType());
                        return new SchemaResolutionResult(true, combinedTemplate, fullJsonSchema,
                                legalCase.getVisaType(), llmRules);
                    }
                }
            }

            // FALLBACK: Complete schema - use pre-computed flattened schema if available
            log.info("Using complete schema for docType={} (visaType={}, no matchedSchemas)", docType,
                    legalCase.getVisaType());
            Map<String, Object> fullTemplate = schema.hasFlattenedSchema() ? schema.getFlattenedSchemaForLlm()
                    : SchemaDocTypeResolver.buildCombinedTemplateWithRefs(root, true);
            if (!fullTemplate.isEmpty()) {
                log.info(
                        "Using complete schema template for docType={} (visaType={}, {} top-level properties, preComputed={})",
                        docType, legalCase.getVisaType(), fullTemplate.size(), schema.hasFlattenedSchema());
                return new SchemaResolutionResult(false, fullTemplate, fullJsonSchema, legalCase.getVisaType(),
                        llmRules);
            }

            log.error("All resolution strategies failed for docType={}", docType);
            return new SchemaResolutionResult(false, null, fullJsonSchema, legalCase.getVisaType(), llmRules);

        }
        catch (Exception e) {
            log.error("Failed to resolve schema template for docType={}: {}", docType, e.getMessage());
            return SchemaResolutionResult.empty();
        }
    }

    /**
     * Resolve schema structure using mount paths directly (e.g., molecule keys from a
     * checklist section). Bypasses the SchemaMatchResult → definitions → mount paths
     * resolution since molecule keys are already mount paths in the composed schema.
     * @param caseId Case ID for visa type lookup
     * @param docType Document type for context logging
     * @param mountPaths Top-level property keys to include (e.g., ["personalDetails",
     * "identityDocuments"])
     * @return Schema resolution result scoped to the specified mount paths
     */
    public SchemaResolutionResult resolveSchemaForMountPaths(String caseId, DocumentType docType,
            List<String> mountPaths) {
        try {
            LegalCase legalCase = legalCaseRepository.findById(caseId)
                .orElseThrow(() -> new ResourceNotFoundException("Legal case", "id", caseId));

            VisaType visaType = legalCase.getVisaType() == null ? VisaType.NATURALISATION : legalCase.getVisaType();
            ComposedSchema schema = schemaRegistry.getSchema(visaType);
            if (schema == null) {
                throw new ResourceNotFoundException("Profile schema", "visaType", visaType.toString());
            }

            Map<String, Object> fullJsonSchema = schema.getJsonSchema();
            List<Map<String, Object>> llmRules = schema.getLlmRules();

            if (fullJsonSchema == null || fullJsonSchema.isEmpty()) {
                log.warn("Schema has empty jsonSchema for section-targeted docType={}", docType);
                return new SchemaResolutionResult(false, null, null, legalCase.getVisaType(), llmRules);
            }

            JsonNode root = objectMapper.valueToTree(fullJsonSchema);

            Map<String, Object> combinedTemplate = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(root, mountPaths,
                    Set.of("default"), true);
            if (!combinedTemplate.isEmpty()) {
                log.info("Section-targeted schema resolution for docType={}, mountPaths={} (visaType={})", docType,
                        mountPaths, legalCase.getVisaType());
                return new SchemaResolutionResult(true, combinedTemplate, fullJsonSchema, legalCase.getVisaType(),
                        llmRules);
            }

            log.warn(
                    "Section-targeted resolution produced empty template for mountPaths={}, falling back to full schema",
                    mountPaths);
            Map<String, Object> fullTemplate = schema.hasFlattenedSchema() ? schema.getFlattenedSchemaForLlm()
                    : SchemaDocTypeResolver.buildCombinedTemplateWithRefs(root, true);
            return new SchemaResolutionResult(false, fullTemplate, fullJsonSchema, legalCase.getVisaType(), llmRules);
        }
        catch (Exception e) {
            log.error("Failed to resolve section-targeted schema for docType={}: {}", docType, e.getMessage());
            return SchemaResolutionResult.empty();
        }
    }

    /**
     * Resolve matched schemas to mount paths in the current visa schema.
     */
    private List<String> resolveMatchedSchemasToMountPaths(
            List<com.cosxai.legalcase.schema.SchemaMatchResult> matchedSchemas, JsonNode root, VisaType visaType) {
        List<String> mountPaths = new ArrayList<>();

        ComposedSchema composedSchema = schemaRegistry.getSchema(visaType);
        if (composedSchema == null) {
            log.warn("No composed schema found for visaType={}", visaType);
            return mountPaths;
        }

        for (var match : matchedSchemas) {
            String schemaId = match.schemaId(); // Full schema ID: "molecules/Base",
                                                // "common/Common"
            String schemaName = schemaId.contains("/") ? schemaId.substring(schemaId.lastIndexOf('/') + 1) : schemaId;

            // Use full schemaId to lookup definitions (matches new sourceToDefinitionsMap
            // key format)
            Set<String> definitionsFromSource = composedSchema.getDefinitionsFromSource(schemaId);

            if (!definitionsFromSource.isEmpty()) {
                List<String> paths = findMountPathsForDefinitions(root, definitionsFromSource);
                if (!paths.isEmpty()) {
                    mountPaths.addAll(paths);
                    log.debug("Resolved matched schema {} to mount paths: {} (via definitions: {})", schemaId, paths,
                            definitionsFromSource);
                }
                else {
                    log.debug("No mount paths found for matched schema {} definitions: {}", schemaId,
                            definitionsFromSource);
                }
            }
            else {
                List<String> paths = findMountPathsForSchemaFile(root, schemaName);
                if (!paths.isEmpty()) {
                    mountPaths.addAll(paths);
                    log.debug("Resolved matched schema {} to mount paths (fallback): {}", schemaId, paths);
                }
                else {
                    log.debug("No mount paths found for matched schema {} (schemaName={})", schemaId, schemaName);
                }
            }
        }

        return mountPaths.stream().distinct().toList();
    }

    /**
     * Find mount paths that reference any of the given definitions.
     */
    private List<String> findMountPathsForDefinitions(JsonNode root, Set<String> definitionNames) {
        List<String> paths = new ArrayList<>();
        JsonNode properties = root.get("properties");
        if (properties == null || !properties.isObject()) {
            return paths;
        }
        collectMountPathsForDefinitions(root, "", properties, definitionNames, paths);
        return paths;
    }

    private void collectMountPathsForDefinitions(JsonNode root, String basePath, JsonNode propsNode,
            Set<String> definitionNames, List<String> paths) {
        Iterator<String> fieldNames = propsNode.fieldNames();
        while (fieldNames.hasNext()) {
            String fieldName = fieldNames.next();
            JsonNode node = propsNode.get(fieldName);
            String currentPath = basePath.isEmpty() ? fieldName : basePath + "." + fieldName;

            if (node.has("$ref")) {
                String refVal = node.get("$ref").asText();
                if (matchesAnyDefinition(refVal, definitionNames)) {
                    paths.add(currentPath);
                }
            }

            if (node.has("allOf") && node.get("allOf").isArray()) {
                for (JsonNode part : node.get("allOf")) {
                    if (part.has("$ref")) {
                        String refVal = part.get("$ref").asText();
                        if (matchesAnyDefinition(refVal, definitionNames)) {
                            paths.add(currentPath);
                        }
                    }
                }
            }

            if (node.has("properties") && node.get("properties").isObject()) {
                collectMountPathsForDefinitions(root, currentPath, node.get("properties"), definitionNames, paths);
            }

            if (node.has("items")) {
                JsonNode items = node.get("items");
                String arrayPath = currentPath + "[0]";
                if (items.has("$ref")) {
                    String refVal = items.get("$ref").asText();
                    if (matchesAnyDefinition(refVal, definitionNames)) {
                        paths.add(arrayPath);
                    }
                }
                if (items.has("allOf") && items.get("allOf").isArray()) {
                    for (JsonNode part : items.get("allOf")) {
                        if (part.has("$ref")) {
                            String refVal = part.get("$ref").asText();
                            if (matchesAnyDefinition(refVal, definitionNames)) {
                                paths.add(arrayPath);
                            }
                        }
                    }
                }
                if (items.has("properties") && items.get("properties").isObject()) {
                    collectMountPathsForDefinitions(root, arrayPath, items.get("properties"), definitionNames, paths);
                }
            }
        }
    }

    private boolean matchesAnyDefinition(String refValue, Set<String> definitionNames) {
        if (refValue == null || !refValue.startsWith("#/definitions/")) {
            return false;
        }
        String refDefName = refValue.substring("#/definitions/".length());
        return definitionNames.contains(refDefName);
    }

    /**
     * Find mount paths referencing a schema file.
     */
    private List<String> findMountPathsForSchemaFile(JsonNode root, String schemaFileName) {
        List<String> paths = new ArrayList<>();
        JsonNode properties = root.get("properties");
        if (properties == null || !properties.isObject()) {
            return paths;
        }

        String definitionName = schemaFileName;

        collectMountPathsForSchema(root, "", properties, schemaFileName, definitionName, paths);
        return paths;
    }

    private void collectMountPathsForSchema(JsonNode root, String basePath, JsonNode propsNode, String schemaFileName,
            String definitionName, List<String> paths) {
        Iterator<String> fieldNames = propsNode.fieldNames();
        while (fieldNames.hasNext()) {
            String fieldName = fieldNames.next();
            JsonNode node = propsNode.get(fieldName);
            String currentPath = basePath.isEmpty() ? fieldName : basePath + "." + fieldName;

            if (node.has("$ref")) {
                String refVal = node.get("$ref").asText();
                if (matchesSchemaRef(refVal, schemaFileName, definitionName)) {
                    paths.add(currentPath);
                }
            }

            if (node.has("allOf") && node.get("allOf").isArray()) {
                for (JsonNode part : node.get("allOf")) {
                    if (part.has("$ref")) {
                        String refVal = part.get("$ref").asText();
                        if (matchesSchemaRef(refVal, schemaFileName, definitionName)) {
                            paths.add(currentPath);
                        }
                    }
                }
            }

            if (node.has("properties") && node.get("properties").isObject()) {
                collectMountPathsForSchema(root, currentPath, node.get("properties"), schemaFileName, definitionName,
                        paths);
            }

            if (node.has("items")) {
                JsonNode items = node.get("items");
                String arrayPath = currentPath + "[0]";
                if (items.has("$ref")) {
                    String refVal = items.get("$ref").asText();
                    if (matchesSchemaRef(refVal, schemaFileName, definitionName)) {
                        paths.add(arrayPath);
                    }
                }
                if (items.has("properties") && items.get("properties").isObject()) {
                    collectMountPathsForSchema(root, arrayPath, items.get("properties"), schemaFileName, definitionName,
                            paths);
                }
            }

            if (node.has("$ref")) {
                String refVal = node.get("$ref").asText();
                if (refVal.startsWith("#/definitions/") && !matchesSchemaRef(refVal, schemaFileName, definitionName)) {
                    JsonNode target = root.at(refVal.substring(1));
                    if (target != null && target.isObject() && target.has("properties")) {
                        collectMountPathsForSchema(root, currentPath, target.get("properties"), schemaFileName,
                                definitionName, paths);
                    }
                }
            }
        }
    }

    private boolean matchesSchemaRef(String refValue, String schemaFileName, String definitionName) {
        if (refValue == null || refValue.isEmpty()) {
            return false;
        }

        if (refValue.contains(schemaFileName + ".json")) {
            return true;
        }

        if (refValue.startsWith("#/definitions/")) {
            String refDefName = refValue.substring("#/definitions/".length());
            if (refDefName.equals(definitionName)) {
                return true;
            }
            if (refDefName.startsWith(definitionName) && refDefName.length() > definitionName.length()
                    && Character.isUpperCase(refDefName.charAt(definitionName.length()))) {
                return true;
            }
        }

        return false;
    }

}
