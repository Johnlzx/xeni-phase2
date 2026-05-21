package com.cosxai.legalcase.schema;

import com.cosxai.legalcase.enums.VisaType;
import com.cosxai.legalcase.util.SchemaDocTypeResolver;
import com.cosxai.legalcase.util.SchemaExpressionEvaluator;
import com.cosxai.legalcase.util.SchemaValidator;
import com.cosxai.legalcase.util.expression.EvaluationPhase;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Singleton registry for all visa profile schemas. Loads and composes schemas from file
 * system at startup. Provides O(1) access to pre-computed schema data.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VisaProfileSchemaRegistry {

    private final ObjectMapper objectMapper;

    private final SchemaValidator schemaValidator;

    private final ResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();

    /**
     * Pre-computed schemas indexed by visa type.
     */
    private final Map<VisaType, ComposedSchema> schemas = new EnumMap<>(VisaType.class);

    /**
     * Maps source schema file name to its definitions. e.g., "Base" -> {"PersonalDetails"
     * -> {...}, "IdentityDocuments" -> {...}} This preserves each source file's
     * definitions separately, avoiding overwrites.
     */
    private Map<String, Map<String, Object>> sourceToDefinitionsContent;

    /**
     * Pre-computed LLM hints from all sub-schemas (excludes main schemas). Used for
     * schema matching when document type is OTHER or low confidence.
     */
    private List<SchemaHintSummary> llmHintSummaries = new ArrayList<>();

    /**
     * Temporary storage for LLM rules during schema loading. Maps visa type directory to
     * list of rules collected from that visa's schemas.
     */
    private final Map<String, List<Map<String, Object>>> llmRulesCollector = new ConcurrentHashMap<>();

    /**
     * Maps visa type to the set of schema IDs (e.g., "molecules/Base",
     * "partnerOutsideUK/Accommodation") that are actually referenced by that visa's root
     * schema via $ref.
     */
    private final Map<VisaType, Set<String>> referencedSchemasByVisaType = new EnumMap<>(VisaType.class);

    /**
     * Root schema configurations - explicit mapping of visa types to their schema files.
     * All root schemas are located directly in visaForms/ directory. All section schemas
     * are shared from molecules/ directory.
     */
    private static final List<SchemaConfig> SCHEMA_CONFIGS = List.of(
            new SchemaConfig(VisaType.VISITOR_VISA, "Visitor.json"),
            new SchemaConfig(VisaType.NATURALISATION, "Naturalisation.json"),
            new SchemaConfig(VisaType.SKILLED_WORKER, "SkilledWorker.json"),
            new SchemaConfig(VisaType.PARTNER_OUTSIDE_UK_VISA, "PartnerOutsideUK.json"),
            new SchemaConfig(VisaType.PARTNER_IN_UK_VISA, "PartnerOutsideUK.json"));

    private record SchemaConfig(VisaType visaType, String filename) {
        String rootSchemaPattern() {
            return "classpath:schemas/visaForms/" + filename;
        }

        String schemaName() {
            return filename.replace(".json", "");
        }
    }

    @PostConstruct
    public void init() {
        log.info("=== VisaProfileSchemaRegistry Initialization Starting ===");
        long startTime = System.currentTimeMillis();

        try {
            // 1. Load base definitions (common/, molecules/) and collect LLM hints
            loadBaseDefinitions();
            log.info("Loaded definitions from {} source files in common/ and molecules/",
                    sourceToDefinitionsContent.size());

            // 2. Load and compose each visa type schema, collecting more LLM hints
            int loadedCount = 0;
            for (SchemaConfig config : SCHEMA_CONFIGS) {
                try {
                    ComposedSchema schema = loadAndComposeSchema(config);
                    if (schema != null) {
                        schemas.put(config.visaType(), schema);
                        loadedCount++;
                        log.info("✅ Loaded and validated schema for {} (v{}, {} fields)", config.visaType(),
                                schema.getVersion(), schema.getAllFieldPaths().size());
                    }
                }
                catch (Exception e) {
                    log.error("❌ Failed to load schema for {}: {}", config.visaType(), e.getMessage(), e);
                }
            }

            // Make LLM hints immutable
            llmHintSummaries = Collections.unmodifiableList(llmHintSummaries);

            long duration = System.currentTimeMillis() - startTime;
            log.info("=== VisaProfileSchemaRegistry Initialized in {}ms ({} schemas, {} LLM hints) ===", duration,
                    loadedCount, llmHintSummaries.size());

        }
        catch (Exception e) {
            log.error("!!! VisaProfileSchemaRegistry initialization FAILED !!!", e);
            throw new RuntimeException("Failed to initialize schema registry", e);
        }
    }

    // ========== Public API ==========

    /**
     * Get composed schema for a visa type.
     * @param visaType The visa type
     * @return ComposedSchema or null if not found
     */
    public ComposedSchema getSchema(VisaType visaType) {
        return schemas.get(visaType);
    }

    /**
     * Get composed schema for a visa type, throwing exception if not found.
     * @param visaType The visa type
     * @return ComposedSchema
     * @throws IllegalArgumentException if schema not found
     */
    public ComposedSchema getSchemaOrThrow(VisaType visaType) {
        ComposedSchema schema = schemas.get(visaType);
        if (schema == null) {
            throw new IllegalArgumentException("No schema found for visa type: " + visaType);
        }
        return schema;
    }

    /**
     * Check if a schema exists for a visa type.
     */
    public boolean hasSchema(VisaType visaType) {
        return schemas.containsKey(visaType);
    }

    /**
     * Get all available visa types with schemas.
     */
    public Set<VisaType> getAvailableVisaTypes() {
        return Collections.unmodifiableSet(schemas.keySet());
    }

    /**
     * Get all schemas.
     */
    public Collection<ComposedSchema> getAllSchemas() {
        return Collections.unmodifiableCollection(schemas.values());
    }

    /**
     * Get all LLM hint summaries for schema matching. Used when document type is OTHER or
     * classification confidence is low. Only includes sub-schemas (not main visa type
     * schemas) to provide focused matching.
     * @return Immutable list of schema hint summaries
     */
    public List<SchemaHintSummary> getAllLlmHints() {
        return llmHintSummaries;
    }

    /**
     * Get the number of available LLM hints.
     */
    public int getLlmHintCount() {
        return llmHintSummaries.size();
    }

    /**
     * Get LLM hints filtered by visa type. Returns hints only for schemas that are
     * actually referenced by the visa's root schema. This ensures only relevant schemas
     * are included (e.g., excludes UKLocation for partner visa which uses Accommodation
     * instead).
     * @param visaType The visa type to filter hints for
     * @return List of schema hint summaries relevant to the visa type
     */
    public List<SchemaHintSummary> getLlmHintsByVisaType(VisaType visaType) {
        if (visaType == null) {
            return llmHintSummaries;
        }

        // Get the set of schemas referenced by this visa type's root schema
        Set<String> referencedSchemas = referencedSchemasByVisaType.get(visaType);
        if (referencedSchemas == null || referencedSchemas.isEmpty()) {
            log.warn("No referenced schemas found for visa type: {}, returning all hints", visaType);
            return llmHintSummaries;
        }

        // Filter hints: only include schemas that are actually referenced by the root
        // schema
        return llmHintSummaries.stream().filter(hint -> referencedSchemas.contains(hint.schemaId())).toList();
    }

    // ========== Schema Loading ==========

    /**
     * Result holder for composed schema and source-to-definitions mapping.
     */
    private record ComposeSchemaResult(Map<String, Object> schema, Map<String, Set<String>> sourceToDefinitions) {
    }

    private ComposedSchema loadAndComposeSchema(SchemaConfig config) throws IOException {
        // 1. Load root schema
        Resource[] rootResources = resourceResolver.getResources(config.rootSchemaPattern());
        if (rootResources.length == 0) {
            log.warn("Root schema file not found: {}", config.rootSchemaPattern());
            return null;
        }

        Map<String, Object> rootSchema = loadSchemaFile(rootResources[0]);
        String rootSchemaName = config.schemaName();

        // 2. Extract referenced schemas from root schema for LLM hint filtering
        Set<String> referencedSchemas = extractReferencedSchemaIds(rootSchema);
        referencedSchemasByVisaType.put(config.visaType(), referencedSchemas);
        log.debug("Visa type {} references {} schemas: {}", config.visaType(), referencedSchemas.size(),
                referencedSchemas);

        // 3. Compose the complete schema using only definitions from referenced schemas
        ComposeSchemaResult composeResult = composeSchema(rootSchema, rootSchemaName, referencedSchemas);

        // 3.1. Validate composed schema
        SchemaValidator.ValidationResult composedValidation = schemaValidator
            .validateComposedSchema(composeResult.schema(), rootSchemaName, composeResult.sourceToDefinitions());

        if (composedValidation.hasErrors()) {
            String errorMsg = String.format("Composed schema validation failed for %s: \n%s", config.visaType(),
                    composedValidation.getErrorSummary());
            log.error(errorMsg);
            throw new IOException(errorMsg);
        }

        if (composedValidation.hasWarnings()) {
            log.warn("Composed schema validation warnings for {}: \n{}", config.visaType(),
                    composedValidation.getErrorSummary());
        }
        else {
            log.debug("✅ Composed schema validation passed for {}", config.visaType());
        }

        // 4. Extract metadata
        String name = (String) rootSchema.getOrDefault("title", config.schemaName());
        String description = (String) rootSchema.get("description");
        String version = extractVersion(rootSchema);

        // 5. Generate dummy data and apply DUMMY_DATA phase expressions only
        // Only substituteTemplate() runs here to fill in {{sponsorFullName}} etc.
        // Other x-computed expressions (exists, len, etc.) run later during DATA_MERGE
        // phase
        Map<String, Object> dummyData = generateDummyData(composeResult.schema());
        JsonNode schemaNode = objectMapper.valueToTree(composeResult.schema());
        dummyData = SchemaExpressionEvaluator.applyExpressions(dummyData, schemaNode, EvaluationPhase.DUMMY_DATA);

        // 6. Pre-compute flattened schema for LLM structured output
        // This resolves allOf structures, making the schema compatible with OpenAI
        // structured output
        Map<String, Object> flattenedSchema = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(schemaNode, true);
        log.debug("Generated flattened schema for {}: {} definitions", config.visaType(),
                flattenedSchema.containsKey("definitions") ? ((Map<?, ?>) flattenedSchema.get("definitions")).size()
                        : 0);

        // 7. Collect LLM rules (from common + molecules)
        List<Map<String, Object>> llmRules = collectLlmRules();

        return new ComposedSchema(config.visaType(), name, description, version, composeResult.schema(),
                flattenedSchema, dummyData, llmRules, composeResult.sourceToDefinitions());
    }

    /**
     * Collect all LLM rules from common/ and molecules/ directories. Rules are shared
     * across all visa types.
     * @return Combined list of LLM rules
     */
    private List<Map<String, Object>> collectLlmRules() {
        List<Map<String, Object>> allRules = new ArrayList<>();
        Set<String> seenRuleIds = new HashSet<>();

        // Add rules from common/
        List<Map<String, Object>> commonRules = llmRulesCollector.get("common");
        if (commonRules != null) {
            addRulesWithDedup(allRules, commonRules, seenRuleIds);
        }

        // Add rules from molecules/
        List<Map<String, Object>> moleculeRules = llmRulesCollector.get("molecules");
        if (moleculeRules != null) {
            addRulesWithDedup(allRules, moleculeRules, seenRuleIds);
        }

        if (!allRules.isEmpty()) {
            log.debug("Collected {} x-llmRules (common={}, molecules={})", allRules.size(),
                    commonRules != null ? commonRules.size() : 0, moleculeRules != null ? moleculeRules.size() : 0);
        }

        return allRules;
    }

    /**
     * Add rules to the target list, deduplicating by ruleId.
     */
    private void addRulesWithDedup(List<Map<String, Object>> target, List<Map<String, Object>> source,
            Set<String> seenRuleIds) {
        for (Map<String, Object> rule : source) {
            String ruleId = (String) rule.get("ruleId");
            if (ruleId != null && !seenRuleIds.contains(ruleId)) {
                seenRuleIds.add(ruleId);
                target.add(rule);
            }
            else if (ruleId == null) {
                // Rules without ruleId are added as-is (legacy format)
                target.add(rule);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private ComposeSchemaResult composeSchema(Map<String, Object> rootSchema, String rootSchemaName,
            Set<String> referencedSchemas) {
        // Deep copy root schema
        Map<String, Object> composed = deepCopy(rootSchema);

        // Merge definitions: only include definitions from referenced schemas
        // referencedSchemas contains full schema IDs like "molecules/Base",
        // "common/Common"
        Map<String, Object> allDefinitions = new LinkedHashMap<>();
        Map<String, Set<String>> allSourceToDefinitions = new LinkedHashMap<>();

        // 1. Base definitions - only include schemas that are actually referenced
        if (sourceToDefinitionsContent != null) {
            List<String> orderedSchemaIds = referencedSchemas == null ? List.of()
                    : referencedSchemas.stream().sorted().toList();

            for (String schemaId : orderedSchemaIds) {
                Map<String, Object> defs = sourceToDefinitionsContent.get(schemaId);
                if (defs == null) {
                    continue;
                }
                allSourceToDefinitions.put(schemaId, new LinkedHashSet<>(defs.keySet()));
                allDefinitions.putAll(defs);
                log.trace("Including {} definitions from schema {}", defs.size(), schemaId);
            }
        }

        // 2. Root schema definitions (highest priority, but skip $ref stubs)
        if (rootSchema.containsKey("definitions")) {
            Map<String, Object> rootDefs = (Map<String, Object>) rootSchema.get("definitions");
            Set<String> rootDefNames = new LinkedHashSet<>();

            for (Map.Entry<String, Object> entry : rootDefs.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();

                // Skip $ref stubs if we have a full definition
                if (allDefinitions.containsKey(key) && value instanceof Map) {
                    Map<String, Object> valueMap = (Map<String, Object>) value;
                    if (isRefStub(valueMap)) {
                        // This is just a reference stub, keep the full definition
                        log.trace("Skipping $ref stub '{}' from root definitions, keeping existing definition", key);
                        continue;
                    }
                }
                allDefinitions.put(key, value);
                rootDefNames.add(key);
            }

            // Add root schema as a source
            if (!rootDefNames.isEmpty()) {
                allSourceToDefinitions.put(rootSchemaName, rootDefNames);
            }
        }

        composed.put("definitions", allDefinitions);

        // Resolve external references
        resolveExternalReferences(composed, allDefinitions.keySet());

        log.debug("Composed schema with {} definitions from {} source files", allDefinitions.size(),
                allSourceToDefinitions.size());

        return new ComposeSchemaResult(composed, allSourceToDefinitions);
    }

    /**
     * Check if a definition is just a $ref stub (only contains $ref and optionally allOf
     * wrapper). These should not override actual definitions.
     */
    private boolean isRefStub(Map<String, Object> definition) {
        if (definition.containsKey("$ref") && definition.size() <= 2) {
            return true;
        }
        // Check for allOf wrapper with single $ref (e.g., "allOf": [{"$ref": "..."}])
        if (definition.containsKey("allOf") && definition.size() == 1) {
            Object allOf = definition.get("allOf");
            if (allOf instanceof List) {
                List<?> allOfList = (List<?>) allOf;
                if (allOfList.size() == 1 && allOfList.get(0) instanceof Map) {
                    Map<?, ?> firstItem = (Map<?, ?>) allOfList.get(0);
                    return firstItem.containsKey("$ref") && firstItem.size() == 1;
                }
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private void loadBaseDefinitions() throws IOException {
        Map<String, Map<String, Object>> sourceToDefs = new LinkedHashMap<>();
        List<SchemaHintSummary> hints = new ArrayList<>();

        String[] patterns = { "classpath:schemas/common/*.json", "classpath:schemas/molecules/*.json" };

        for (String pattern : patterns) {
            Resource[] resources = resourceResolver.getResources(pattern);
            String directory = pattern.contains("common") ? "common" : "molecules";

            for (Resource resource : resources) {
                try {
                    Map<String, Object> schemaContent = loadSchemaFile(resource);
                    String schemaName = resource.getFilename() != null ? resource.getFilename().replace(".json", "")
                            : "unknown";

                    // Extract definitions from schema - store with full schema ID as key
                    if (schemaContent.containsKey("definitions")) {
                        Map<String, Object> defs = (Map<String, Object>) schemaContent.get("definitions");
                        String schemaId = directory + "/" + schemaName;
                        sourceToDefs.put(schemaId, new LinkedHashMap<>(defs));
                        log.debug("Loaded {} definitions from {} (schemaId: {})", defs.size(), resource.getFilename(),
                                schemaId);
                    }

                    // Extract LLM hint if present
                    extractLlmHint(schemaContent, directory, resource.getFilename(), hints);

                }
                catch (IOException e) {
                    log.warn("Failed to load schema file {}: {}", resource.getFilename(), e.getMessage());
                }
            }
        }

        // Add collected hints to the class-level list
        llmHintSummaries = new ArrayList<>(hints);

        // Store source-to-definitions content mapping
        sourceToDefinitionsContent = sourceToDefs;

        log.info("Loaded definitions from {} source files", sourceToDefs.size());
    }

    /**
     * Extract x-llmHint and x-llmRules from a schema file.
     * @param schema The loaded schema content
     * @param directory The directory name (e.g., "common", "molecules",
     * "partnerOutsideUK")
     * @param filename The schema filename
     * @param hints The list to add the hint summary to
     */
    @SuppressWarnings("unchecked")
    private void extractLlmHint(Map<String, Object> schema, String directory, String filename,
            List<SchemaHintSummary> hints) {
        // Build schema ID: directory/filename (without .json extension)
        String schemaName = filename != null ? filename.replace(".json", "") : "unknown";
        String schemaId = directory + "/" + schemaName;

        // Extract x-llmHint
        Object llmHint = schema.get("x-llmHint");
        if (llmHint != null && !llmHint.toString().isBlank()) {
            // Get title from schema
            String title = (String) schema.getOrDefault("title", schemaName);
            hints.add(new SchemaHintSummary(schemaId, title, llmHint.toString()));
            log.debug("Extracted LLM hint for schema: {}", schemaId);
        }

        // Extract x-llmRules
        Object llmRules = schema.get("x-llmRules");
        if (llmRules != null) {
            List<Map<String, Object>> rules = llmRulesCollector.computeIfAbsent(directory, k -> new ArrayList<>());

            if (llmRules instanceof List) {
                // Array format: [{ ruleId, targetPath, ... }, ...]
                for (Object rule : (List<?>) llmRules) {
                    if (rule instanceof Map) {
                        Map<String, Object> ruleMap = new LinkedHashMap<>((Map<String, Object>) rule);
                        ruleMap.put("_sourceSchema", schemaId);
                        rules.add(ruleMap);
                    }
                }
                log.debug("Extracted {} x-llmRules from schema: {}", ((List<?>) llmRules).size(), schemaId);
            }
            else if (llmRules instanceof Map) {
                // Object format (legacy): { fieldName: { ... }, ... }
                Map<String, Object> ruleMap = new LinkedHashMap<>((Map<String, Object>) llmRules);
                ruleMap.put("_sourceSchema", schemaId);
                rules.add(ruleMap);
                log.debug("Extracted x-llmRules object from schema: {}", schemaId);
            }
        }
    }

    private Map<String, Object> loadSchemaFile(Resource resource) throws IOException {
        try (InputStream is = resource.getInputStream()) {
            Map<String, Object> schema = objectMapper.readValue(is, new TypeReference<>() {
            });

            // Validate schema format
            String schemaName = resource.getFilename() != null ? resource.getFilename().replace(".json", "")
                    : "unknown";
            SchemaValidator.ValidationResult validationResult = schemaValidator.validateSchema(schema, schemaName);

            if (validationResult.hasErrors()) {
                log.error("Schema validation failed for {}: \n{}", schemaName, validationResult.getErrorSummary());
                throw new IOException("Invalid JSON Schema: " + schemaName + "\n" + validationResult.getErrorSummary());
            }

            if (validationResult.hasWarnings()) {
                log.warn("Schema validation warnings for {}: \n{}", schemaName, validationResult.getErrorSummary());
            }

            return schema;
        }
    }

    // ========== Reference Resolution ==========

    @SuppressWarnings("unchecked")
    private void resolveExternalReferences(Object obj, Set<String> availableDefinitions) {
        Set<Object> visited = new HashSet<>();
        resolveExternalReferencesRecursive(obj, availableDefinitions, visited);
    }

    @SuppressWarnings("unchecked")
    private void resolveExternalReferencesRecursive(Object obj, Set<String> availableDefinitions, Set<Object> visited) {
        if (obj == null || visited.contains(obj)) {
            return;
        }

        if (obj instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) obj;
            visited.add(obj);

            if (map.containsKey("$ref")) {
                String ref = (String) map.get("$ref");
                String resolved = resolveReference(ref, availableDefinitions);
                if (!resolved.equals(ref)) {
                    map.put("$ref", resolved);
                }
            }

            for (Object value : map.values()) {
                resolveExternalReferencesRecursive(value, availableDefinitions, visited);
            }
        }
        else if (obj instanceof List) {
            visited.add(obj);
            for (Object item : (List<?>) obj) {
                resolveExternalReferencesRecursive(item, availableDefinitions, visited);
            }
        }
    }

    private String resolveReference(String ref, Set<String> availableDefinitions) {
        if (ref.startsWith("#/")) {
            return ref;
        }

        if (ref.contains("#/definitions/")) {
            String defName = ref.substring(ref.indexOf("#/definitions/") + "#/definitions/".length());
            if (availableDefinitions.contains(defName)) {
                return "#/definitions/" + defName;
            }
        }

        return ref;
    }

    // ========== Utility Methods ==========

    private String extractVersion(Map<String, Object> schema) {
        String id = (String) schema.get("$id");
        if (id == null || id.isEmpty()) {
            return "1.0.0";
        }

        String[] parts = id.split("/");
        if (parts.length > 0) {
            String lastPart = parts[parts.length - 1];
            if (lastPart.startsWith("v") && lastPart.length() > 1) {
                return lastPart.substring(1);
            }
        }

        return "1.0.0";
    }

    private Map<String, Object> generateDummyData(Map<String, Object> schema) {
        try {
            JsonNode rootNode = objectMapper.valueToTree(schema);
            return SchemaDocTypeResolver.extractDefaultValues(rootNode);
        }
        catch (Exception e) {
            log.warn("Failed to generate dummy data: {}", e.getMessage());
            return Map.of();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> deepCopy(Map<String, Object> original) {
        try {
            String json = objectMapper.writeValueAsString(original);
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        }
        catch (Exception e) {
            log.error("Failed to deep copy schema", e);
            return new LinkedHashMap<>(original);
        }
    }

    /**
     * Extract schema IDs referenced by a root schema via $ref, including transitive
     * dependencies. Parses $ref values like
     * "../molecules/Base.json#/definitions/PersonalDetails" and converts them to schema
     * IDs like "molecules/Base". Recursively follows molecule-to-molecule references to
     * capture all dependencies.
     * @param rootSchema The root schema to extract references from
     * @return Set of schema IDs that are referenced (including transitive dependencies)
     */
    private Set<String> extractReferencedSchemaIds(Map<String, Object> rootSchema) {
        Set<String> referencedSchemas = new HashSet<>();
        Set<String> visited = new HashSet<>();

        // Always include common schemas
        referencedSchemas.add("common/Common");

        // Extract direct $ref values from root schema recursively
        Set<String> directRefs = extractAllRefsFromObject(rootSchema);
        for (String ref : directRefs) {
            String schemaId = convertRefToSchemaId(ref);
            if (schemaId != null && !schemaId.startsWith("common/")) {
                referencedSchemas.add(schemaId);
                // Recursively collect transitive dependencies from molecules
                collectTransitiveDependencies(schemaId, referencedSchemas, visited);
            }
        }

        return referencedSchemas;
    }

    /**
     * Recursively collect transitive dependencies from a molecule schema.
     */
    private void collectTransitiveDependencies(String schemaId, Set<String> collected, Set<String> visited) {
        if (visited.contains(schemaId)) {
            return;
        }
        visited.add(schemaId);

        // Load and parse the molecule schema to find its dependencies
        try {
            String pattern = "classpath:schemas/" + schemaId + ".json";
            Resource[] resources = resourceResolver.getResources(pattern);
            if (resources.length > 0) {
                Map<String, Object> moleculeSchema = loadSchemaFile(resources[0]);
                Set<String> refs = extractAllRefsFromObject(moleculeSchema);
                for (String ref : refs) {
                    String depSchemaId = convertRefToSchemaId(ref);
                    if (depSchemaId != null && !depSchemaId.startsWith("common/") && !collected.contains(depSchemaId)) {
                        collected.add(depSchemaId);
                        collectTransitiveDependencies(depSchemaId, collected, visited);
                    }
                }
            }
        }
        catch (IOException e) {
            log.warn("Failed to load molecule schema for transitive dependency resolution: {}", schemaId);
        }
    }

    /**
     * Extract all external $ref values from an object recursively.
     */
    @SuppressWarnings("unchecked")
    private Set<String> extractAllRefsFromObject(Object obj) {
        Set<String> refs = new HashSet<>();
        extractRefsRecursive(obj, refs, new HashSet<>());
        return refs;
    }

    @SuppressWarnings("unchecked")
    private void extractRefsRecursive(Object obj, Set<String> refs, Set<Object> visited) {
        if (obj == null || visited.contains(obj)) {
            return;
        }

        if (obj instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) obj;
            visited.add(obj);

            Object ref = map.get("$ref");
            if (ref instanceof String refStr && !refStr.startsWith("#/")) {
                refs.add(refStr);
            }

            for (Object value : map.values()) {
                extractRefsRecursive(value, refs, visited);
            }
        }
        else if (obj instanceof List) {
            visited.add(obj);
            for (Object item : (List<?>) obj) {
                extractRefsRecursive(item, refs, visited);
            }
        }
    }

    /**
     * Convert a $ref value to a schema ID. All references should be relative paths to
     * molecules/ or common/ directories. Examples: -
     * "../molecules/Base.json#/definitions/X" -> "molecules/Base" -
     * "../common/Common.json#/definitions/X" -> "common/Common"
     * @param ref The $ref value
     * @return Schema ID or null if cannot parse
     */
    private String convertRefToSchemaId(String ref) {
        if (ref == null || ref.isBlank()) {
            return null;
        }

        // Remove the #/definitions/... part
        String filePath = ref.contains("#") ? ref.substring(0, ref.indexOf("#")) : ref;

        if (!filePath.contains("/")) {
            // No path - cannot determine directory
            log.warn("Cannot parse schema reference without path: {}", ref);
            return null;
        }

        // Has path components like "../molecules/Base.json"
        String[] parts = filePath.split("/");
        String filename = parts[parts.length - 1];

        // Find the directory (molecules or common)
        for (int i = parts.length - 2; i >= 0; i--) {
            String part = parts[i];
            if (!part.equals("..") && !part.equals(".") && !part.isEmpty()) {
                return part + "/" + filename.replace(".json", "");
            }
        }

        log.warn("Cannot extract directory from schema reference: {}", ref);
        return null;
    }

}
