package com.cosxai.legalcase.util;

import com.cosxai.legalcase.util.expression.ArithmeticExpressionHandler;
import com.cosxai.legalcase.util.expression.CalculateDurationHandler;
import com.cosxai.legalcase.util.expression.EvaluationPhase;
import com.cosxai.legalcase.util.expression.ExistsExpressionHandler;
import com.cosxai.legalcase.util.expression.ExpressionEvaluator;
import com.cosxai.legalcase.util.expression.ExpressionHandler;
import com.cosxai.legalcase.util.expression.LenExpressionHandler;
import com.cosxai.legalcase.util.expression.MapVisitCountExpressionHandler;
import com.cosxai.legalcase.util.expression.MinDateExpressionHandler;
import com.cosxai.legalcase.util.expression.MultiplicativeExpressionHandler;
import com.cosxai.legalcase.util.expression.TemplateSubstitutionHandler;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

/**
 * Evaluates computed expressions in JSON Schema and applies values to extracted data.
 *
 * <p>
 * This class uses a chain of responsibility pattern with pluggable expression handlers.
 * Each handler is responsible for a specific expression type (e.g., len(),
 * mapVisitCount(), calculateDuration()).
 *
 * <p>
 * <strong>Expression Attribute Naming Conventions:</strong>
 * <ul>
 * <li><code>x-computed</code> - Post-OCR computations (e.g., aggregations,
 * transformations)
 * <ul>
 * <li>Use case: Calculate derived values from LLM OCR results</li>
 * <li>LLM responsibility: Does NOT output these fields</li>
 * <li>Example: <code>{"x-computed": "len(visits)", "readOnly": true}</code></li>
 * <li>Note: Excluded from LLM prompt templates</li>
 * </ul>
 * </li>
 * <li><code>x-default-expression</code> - Environment-dependent default values (e.g.,
 * dates)
 * <ul>
 * <li>Use case: Generate dynamic default values based on current date/time</li>
 * <li>LLM responsibility: Does NOT output these fields (system provides defaults)</li>
 * <li>Example: <code>{"x-default-expression": "now+30d"}</code></li>
 * </ul>
 * </li>
 * </ul>
 *
 * <p>
 * <strong>Supported Expression Functions:</strong>
 * <ul>
 * <li>len(fieldPath) - Returns the length of an array field (supports nested paths like
 * australia.visits)</li>
 * <li>mapVisitCount(expression) - Maps a count to enum values: "Zero", "Once", "2 to 5
 * times", "6 or more times"</li>
 * <li>calculateDuration(fieldName, now()) - Calculates duration from a date field to now
 * (returns {years, months})</li>
 * <li>calculateDuration(entryDateField, leaveDateField) - Calculates travel duration
 * between two dates (returns {unit, value})</li>
 * <li>minDate(arrayField, "dateFieldName") - Finds the earliest date in an array
 * field</li>
 * <li>coalesce(field1, field2, ...) - Returns the first non-empty value from multiple
 * fields</li>
 * <li>Arithmetic expressions with + operator (e.g., len(a.visits) + len(b.visits))</li>
 * </ul>
 *
 * <p>
 * This should be called after OCR extraction to compute derived fields before downstream
 * processing.
 *
 * <p>
 * <strong>Thread Safety:</strong> This class is thread-safe as handlers are stateless.
 *
 * <p>
 * <strong>Extensibility:</strong> To add new expression types, implement
 * {@link ExpressionHandler} and register it in {@link #createDefaultHandlers()}.
 */
@Slf4j
public class SchemaExpressionEvaluator implements ExpressionEvaluator {

    private final List<ExpressionHandler> handlers;

    private final EvaluationPhase currentPhase;

    /**
     * Create evaluator with default expression handlers for DATA_MERGE phase.
     */
    public SchemaExpressionEvaluator() {
        this(EvaluationPhase.DATA_MERGE);
    }

    /**
     * Create evaluator with default expression handlers for a specific phase.
     * @param phase the evaluation phase to filter handlers
     */
    public SchemaExpressionEvaluator(EvaluationPhase phase) {
        this.handlers = createDefaultHandlers();
        this.currentPhase = phase;
    }

    /**
     * Create evaluator with custom expression handlers.
     * @param handlers the custom handlers to use
     */
    public SchemaExpressionEvaluator(List<ExpressionHandler> handlers) {
        this.handlers = new ArrayList<>(handlers);
        this.currentPhase = EvaluationPhase.DATA_MERGE;
    }

    /**
     * Create evaluator with specific handlers excluded.
     * @param phase the evaluation phase to filter handlers
     * @param excludeHandlers handler classes to exclude from evaluation
     */
    public SchemaExpressionEvaluator(EvaluationPhase phase, Set<Class<? extends ExpressionHandler>> excludeHandlers) {
        this.currentPhase = phase;
        List<ExpressionHandler> allHandlers = createDefaultHandlers();
        // Filter out excluded handlers
        this.handlers = allHandlers.stream().filter(h -> !excludeHandlers.contains(h.getClass())).toList();
        log.trace("Created evaluator with {} handlers (excluded: {})", this.handlers.size(),
                excludeHandlers.stream().map(Class::getSimpleName).toList());
    }

    /**
     * Apply x-computed expressions to extracted data based on schema definitions. Uses
     * DATA_MERGE phase by default (for backward compatibility).
     *
     * <p>
     * This is the main entry point for schema expression evaluation. It recursively
     * processes nested data structures and applies expressions where defined.
     * @param extractedData the OCR extracted data (will be modified in place)
     * @param schema the JSON Schema containing x-computed definitions
     * @return the modified extracted data with computed fields
     */
    public static Map<String, Object> applyExpressions(Map<String, Object> extractedData, JsonNode schema) {
        return applyExpressions(extractedData, schema, EvaluationPhase.DATA_MERGE);
    }

    /**
     * Apply x-computed expressions to extracted data based on schema definitions for a
     * specific phase.
     *
     * <p>
     * This allows controlling which expressions are evaluated:
     * <ul>
     * <li>{@link EvaluationPhase#DUMMY_DATA}: Only template substitution (e.g.,
     * {{sponsorFullName}})</li>
     * <li>{@link EvaluationPhase#DATA_MERGE}: Computed fields like exists(), len(),
     * calculateDuration()</li>
     * </ul>
     * @param extractedData the data to process (will be modified in place)
     * @param schema the JSON Schema containing x-computed definitions
     * @param phase the evaluation phase to filter which handlers execute
     * @return the modified extracted data with computed fields
     */
    public static Map<String, Object> applyExpressions(Map<String, Object> extractedData, JsonNode schema,
            EvaluationPhase phase) {
        if (extractedData == null || schema == null) {
            log.trace("applyExpressions: extractedData={}, schema={}, phase={}", extractedData != null, schema != null,
                    phase);
            return extractedData;
        }

        try {
            log.trace("Starting expression evaluation on {} fields with phase {}", extractedData.keySet(), phase);
            SchemaExpressionEvaluator evaluator = new SchemaExpressionEvaluator(phase);
            // Pass extractedData as rootProfileData so expressions can resolve paths like
            // sponsor.name.givenName
            evaluator.processDataWithSchema(extractedData, schema, schema, "", extractedData);
            log.trace("Completed expression evaluation for phase {}", phase);
        }
        catch (Exception e) {
            log.warn("Failed to apply schema expressions: {}", e.getMessage(), e);
        }

        return extractedData;
    }

    /**
     * Apply x-computed expressions with specific handlers excluded.
     *
     * <p>
     * This allows fine-grained control over which handlers execute. Useful when you need
     * most DATA_MERGE handlers but want to skip specific ones (e.g., skip exists() to
     * preserve default boolean values during dummy data creation).
     * @param extractedData the data to process (will be modified in place)
     * @param schema the JSON Schema containing x-computed definitions
     * @param phase the evaluation phase to filter which handlers execute
     * @param excludeHandlers handler classes to exclude from evaluation
     * @return the modified extracted data with computed fields
     */
    @SafeVarargs
    public static Map<String, Object> applyExpressions(Map<String, Object> extractedData, JsonNode schema,
            EvaluationPhase phase, Class<? extends ExpressionHandler>... excludeHandlers) {
        if (extractedData == null || schema == null) {
            return extractedData;
        }

        try {
            Set<Class<? extends ExpressionHandler>> excludeSet = excludeHandlers != null ? Set.of(excludeHandlers)
                    : Set.of();
            log.trace("Starting expression evaluation with phase {}, excluding: {}", phase,
                    excludeSet.stream().map(Class::getSimpleName).toList());

            SchemaExpressionEvaluator evaluator = new SchemaExpressionEvaluator(phase, excludeSet);
            evaluator.processDataWithSchema(extractedData, schema, schema, "", extractedData);
            log.trace("Completed expression evaluation for phase {}", phase);
        }
        catch (Exception e) {
            log.warn("Failed to apply schema expressions: {}", e.getMessage(), e);
        }

        return extractedData;
    }

    /**
     * Evaluate an expression using the chain of handlers. Only handlers matching the
     * current evaluation phase will be considered.
     * @param expression the expression string to evaluate
     * @param currentData the current context data (nested object)
     * @param rootData the root data object (for resolving absolute paths)
     * @return the computed value, or null if no handler can process the expression
     */
    @Override
    public Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData) {
        if (expression == null || expression.isBlank()) {
            return null;
        }

        String trimmed = expression.trim();

        // Try each handler in order, but only if it matches the current phase
        for (ExpressionHandler handler : handlers) {
            if (handler.canHandle(trimmed)) {
                // Check if handler's phase matches current evaluation phase
                EvaluationPhase handlerPhase = handler.getPhase();
                if (!isPhaseMatch(handlerPhase)) {
                    log.trace("Skipping {} for expression '{}': handler phase {} != current phase {}",
                            handler.getClass().getSimpleName(), trimmed, handlerPhase, currentPhase);
                    continue;
                }

                log.trace("Using {} to handle expression: {} (phase: {})", handler.getClass().getSimpleName(), trimmed,
                        currentPhase);
                return handler.evaluate(trimmed, currentData, rootData);
            }
        }

        log.trace("No handler found for expression '{}' in phase {}", trimmed, currentPhase);
        return null;
    }

    /**
     * Check if a handler's phase matches the current evaluation phase.
     * @param handlerPhase the handler's declared phase
     * @return true if the handler should execute in the current phase
     */
    private boolean isPhaseMatch(EvaluationPhase handlerPhase) {
        // BOTH matches any phase
        if (handlerPhase == EvaluationPhase.BOTH) {
            return true;
        }
        // Direct match
        return handlerPhase == currentPhase;
    }

    /**
     * Create the default chain of expression handlers.
     *
     * <p>
     * Handler order matters:
     * <ol>
     * <li>MapVisitCountExpressionHandler - handles mapVisitCount() which may contain
     * nested expressions</li>
     * <li>TemplateSubstitutionHandler - handles template variable substitution</li>
     * <li>ArithmeticExpressionHandler - handles expressions with + operator</li>
     * <li>MultiplicativeExpressionHandler - handles fieldPath.amount * n or / n for
     * income calculations</li>
     * <li>MinDateExpressionHandler - handles minDate() to find earliest date in an
     * array</li>
     * <li>CoalesceExpressionHandler - handles coalesce() to return first non-empty
     * value</li>
     * <li>LenExpressionHandler - handles len() for array length</li>
     * <li>ExistsExpressionHandler - handles exists() for checking field presence</li>
     * <li>CalculateDurationHandler - handles calculateDuration() with two patterns:
     * calculateDuration(field, now()) and calculateDuration(entryDate, leaveDate)</li>
     * </ol>
     * @return list of handlers in evaluation order
     */
    private List<ExpressionHandler> createDefaultHandlers() {
        List<ExpressionHandler> handlerList = new ArrayList<>();

        // Order is important! Specific patterns should come before generic ones
        // TemplateSubstitutionHandler must come before ArithmeticExpressionHandler
        // because it contains + operators for string concatenation
        // MinDateExpressionHandler and CoalesceExpressionHandler should come before
        // LenExpressionHandler to allow nested expressions like coalesce(field,
        // minDate(...))
        handlerList.add(new MapVisitCountExpressionHandler(this));
        handlerList.add(new TemplateSubstitutionHandler());
        handlerList.add(new ArithmeticExpressionHandler(this));
        handlerList.add(new MultiplicativeExpressionHandler());
        handlerList.add(new MinDateExpressionHandler());
        handlerList.add(new LenExpressionHandler());
        handlerList.add(new ExistsExpressionHandler());
        handlerList.add(new CalculateDurationHandler());

        log.trace("Registered {} expression handlers: {}", handlerList.size(),
                handlerList.stream().map(h -> h.getClass().getSimpleName()).toList());

        return handlerList;
    }

    /**
     * Process extracted data by finding matching schema definitions and applying
     * expressions. This handles nested structures like
     * addressInformation.residenceAddress.
     * @param data the current data object being processed
     * @param currentSchema the JSON schema for the current data
     * @param rootSchema the root JSON schema (for resolving $ref)
     * @param currentPath the current path (for logging)
     * @param rootProfileData the original root profile data (for resolving absolute paths
     * in expressions)
     */
    @SuppressWarnings("unchecked")
    private void processDataWithSchema(Map<String, Object> data, JsonNode currentSchema, JsonNode rootSchema,
            String currentPath, Map<String, Object> rootProfileData) {
        if (data == null || rootSchema == null) {
            return;
        }

        // First, apply expressions to the current level data
        // This ensures that root-level x-compute fields are processed
        if (currentSchema != null) {
            applyExpressionsToObject(data, currentSchema, rootSchema, currentPath, rootProfileData);
        }

        // Get properties from current schema (resolve if needed)
        JsonNode properties = null;
        if (currentSchema != null) {
            JsonNode resolved = resolveSchema(currentSchema, rootSchema);
            properties = resolved != null ? resolved.get("properties") : null;
            log.trace("processDataWithSchema: path='{}', currentSchema has properties: {}", currentPath,
                    properties != null);
        }

        JsonNode definitions = rootSchema.get("definitions");

        for (Map.Entry<String, Object> entry : new ArrayList<>(data.entrySet())) {
            String fieldName = entry.getKey();
            Object fieldValue = entry.getValue();
            String fieldPath = currentPath.isEmpty() ? fieldName : currentPath + "." + fieldName;

            // Handle arrays - process each element
            if (fieldValue instanceof List) {
                List<?> listValue = (List<?>) fieldValue;
                JsonNode fieldSchema = null;

                // Get the array schema from properties
                if (properties != null && properties.has(fieldName)) {
                    JsonNode arraySchema = resolveSchema(properties.get(fieldName), rootSchema);
                    if (arraySchema != null && arraySchema.has("items")) {
                        fieldSchema = resolveSchema(arraySchema.get("items"), rootSchema);
                        log.trace("Found items schema for array field '{}'", fieldName);
                    }
                }

                // Process each array element
                for (int i = 0; i < listValue.size(); i++) {
                    Object element = listValue.get(i);
                    if (element instanceof Map) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> elementData = (Map<String, Object>) element;
                        String elementPath = fieldPath + "[" + i + "]";

                        if (fieldSchema != null) {
                            // Apply expressions to this array element
                            applyExpressionsToObject(elementData, fieldSchema, rootSchema, elementPath,
                                    rootProfileData);
                        }

                        // Recurse into the element
                        processDataWithSchema(elementData, fieldSchema, rootSchema, elementPath, rootProfileData);
                    }
                }
                continue;
            }

            if (!(fieldValue instanceof Map)) {
                continue; // Only process nested objects
            }

            Map<String, Object> nestedData = (Map<String, Object>) fieldValue;
            JsonNode fieldSchema = null;

            // Strategy 1: Look up in current schema's properties (handles nested refs)
            if (properties != null && properties.has(fieldName)) {
                fieldSchema = resolveSchema(properties.get(fieldName), rootSchema);
                log.trace("Strategy 1: Found field '{}' in properties, resolved schema has allOf: {}", fieldName,
                        fieldSchema != null && fieldSchema.has("allOf"));
            }

            // Strategy 2: Look up in definitions by matching field name patterns
            if (fieldSchema == null && definitions != null) {
                // Try common naming conventions: fieldName -> FieldNameDetail, FieldName,
                // etc.
                String[] possibleDefNames = { capitalizeFirst(fieldName), capitalizeFirst(fieldName) + "Detail",
                        fieldName + "Detail", fieldName };

                for (String defName : possibleDefNames) {
                    if (definitions.has(defName)) {
                        fieldSchema = resolveSchema(definitions.get(defName), rootSchema);
                        log.trace("Strategy 2: Matched field '{}' to definition '{}'", fieldName, defName);
                        break;
                    }
                }
            }

            if (fieldSchema != null) {
                // Apply expressions to this nested object
                applyExpressionsToObject(nestedData, fieldSchema, rootSchema, fieldPath, rootProfileData);
            }

            // Always recurse into nested data with the resolved schema
            processDataWithSchema(nestedData, fieldSchema, rootSchema, fieldPath, rootProfileData);
        }
    }

    /**
     * Apply x-default-expression to a single object based on its schema. Handles allOf
     * structures by processing all items.
     *
     * <p>
     * Expression types and their behavior:
     * <ul>
     * <li><code>x-computed</code> - Always recalculated (overwrites existing values)</li>
     * <li><code>x-compute</code> - Object format with priority support:
     * <ul>
     * <li><code>priority: "ocr-first"</code> - Only fills in if target field is empty
     * (preserves OCR values)</li>
     * <li><code>priority: "always"</code> - Always recalculates (default)</li>
     * </ul>
     * </li>
     * <li><code>x-default-expression</code> - Only fills in missing values</li>
     * </ul>
     * @param data the current data object being processed
     * @param schema the JSON schema for the current data
     * @param rootSchema the root JSON schema (for resolving $ref)
     * @param currentPath the current path (for logging)
     * @param rootProfileData the original root profile data (for resolving absolute paths
     * in expressions)
     */
    @SuppressWarnings("unchecked")
    private void applyExpressionsToObject(Map<String, Object> data, JsonNode schema, JsonNode rootSchema,
            String currentPath, Map<String, Object> rootProfileData) {
        if (data == null || schema == null) {
            return;
        }

        // Collect all properties from schema (including from allOf items)
        List<JsonNode> allProperties = collectAllProperties(schema, rootSchema);
        log.trace("applyExpressionsToObject: path='{}', collected {} property sets from schema", currentPath,
                allProperties.size());

        for (JsonNode properties : allProperties) {
            if (properties == null) {
                continue;
            }

            Iterator<Map.Entry<String, JsonNode>> fields = properties.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String fieldName = entry.getKey();
                JsonNode fieldSchema = entry.getValue();

                // Check for x-default-expression (including in allOf and $ref within
                // field schema)
                String expression = extractExpression(fieldSchema, rootSchema);

                String fieldPath = currentPath.isEmpty() ? fieldName : currentPath + "." + fieldName;

                if (expression != null) {
                    log.trace("Found expression '{}' for field '{}'", expression, fieldPath);

                    // Check if this is a x-computed field (should always be recalculated)
                    // vs x-default-expression (only fills in missing values)
                    boolean isComputedField = hasXComputedAttribute(fieldSchema, rootSchema);

                    // Check for x-compute object format with priority support
                    XComputeMetadata xComputeMetadata = extractXComputeMetadata(fieldSchema, rootSchema);

                    if (xComputeMetadata != null) {
                        // x-compute object format - check priority
                        applyXComputeExpression(data, fieldName, fieldPath, expression, xComputeMetadata,
                                rootProfileData);
                    }
                    else if (isComputedField) {
                        // x-computed fields are always recalculated - they are derived
                        // values
                        // that depend on other fields (like array lengths) and should not
                        // be
                        // set by LLM output
                        // Use rootProfileData for resolving absolute paths (e.g.,
                        // sponsor.name.givenName)
                        Object computedValue = evaluate(expression, data, rootProfileData);
                        if (computedValue != null) {
                            Object previousValue = data.get(fieldName);
                            data.put(fieldName, computedValue);
                            if (previousValue != null && !previousValue.equals(computedValue)) {
                                log.info("Recalculated x-computed field '{}': {} -> {} (expression: '{}')", fieldPath,
                                        previousValue, computedValue, expression);
                            }
                            else {
                                log.trace("Computed field '{}' using expression '{}': {}", fieldPath, expression,
                                        computedValue);
                            }
                        }
                        else {
                            log.trace("Expression evaluation returned null for field '{}'", fieldPath);
                        }
                    }
                    else if (!data.containsKey(fieldName) || data.get(fieldName) == null) {
                        // x-default-expression: only fills in missing values
                        // Use rootProfileData for resolving absolute paths (e.g.,
                        // sponsor.name.givenName)
                        Object computedValue = evaluate(expression, data, rootProfileData);
                        if (computedValue != null) {
                            data.put(fieldName, computedValue);
                            log.info("Computed field '{}' using expression '{}': {}", fieldPath, expression,
                                    computedValue);
                        }
                        else {
                            log.trace("Expression evaluation returned null for field '{}'", fieldPath);
                        }
                    }
                    else {
                        log.trace("Field '{}' already has value '{}', skipping x-default-expression", fieldPath,
                                data.get(fieldName));
                    }
                }
            }
        }
    }

    /**
     * Apply x-compute expression with priority and source field awareness.
     *
     * <p>
     * For income calculations, the computed value is wrapped in a CurrencyAmount object
     * using the currency from the source field.
     * @param data the current data object
     * @param fieldName the target field name
     * @param fieldPath the full path for logging
     * @param expression the formula expression
     * @param metadata x-compute metadata with priority and source info
     * @param rootProfileData the root profile data for path resolution
     */
    @SuppressWarnings("unchecked")
    private void applyXComputeExpression(Map<String, Object> data, String fieldName, String fieldPath,
            String expression, XComputeMetadata metadata, Map<String, Object> rootProfileData) {
        Object existingValue = data.get(fieldName);

        // Check if OCR-first priority should skip this computation
        if (metadata.isOcrFirst() && existingValue != null) {
            // For CurrencyAmount objects, check if amount is non-null
            if (existingValue instanceof Map) {
                Map<String, Object> existingMap = (Map<String, Object>) existingValue;
                Object existingAmount = existingMap.get("amount");
                if (existingAmount != null) {
                    log.trace("x-compute field '{}' already has OCR value (amount={}), skipping (priority=ocr-first)",
                            fieldPath, existingAmount);
                    return;
                }
            }
            else {
                log.trace("x-compute field '{}' already has OCR value '{}', skipping (priority=ocr-first)", fieldPath,
                        existingValue);
                return;
            }
        }

        // Check if source field exists (required for computation)
        String sourceField = metadata.from();
        if (sourceField != null) {
            Object sourceValue = data.get(sourceField);
            if (sourceValue == null) {
                log.trace("x-compute source field '{}' not found for target '{}', skipping computation", sourceField,
                        fieldPath);
                return;
            }

            // For CurrencyAmount source, check if amount exists
            if (sourceValue instanceof Map) {
                Map<String, Object> sourceMap = (Map<String, Object>) sourceValue;
                if (sourceMap.get("amount") == null) {
                    log.trace("x-compute source field '{}.amount' is null for target '{}', skipping computation",
                            sourceField, fieldPath);
                    return;
                }
            }
        }

        // Evaluate the expression
        Object computedValue = evaluate(expression, data, rootProfileData);

        if (computedValue == null) {
            log.trace("x-compute expression '{}' returned null for field '{}'", expression, fieldPath);
            return;
        }

        // For CurrencyAmount fields, wrap the computed amount with currency from source
        Object finalValue = computedValue;
        if (metadata.from() != null && data.get(metadata.from()) instanceof Map) {
            Map<String, Object> sourceMap = (Map<String, Object>) data.get(metadata.from());
            String currency = (String) sourceMap.getOrDefault("currency", "GBP");

            // Create CurrencyAmount object
            Map<String, Object> currencyAmount = new LinkedHashMap<>();
            currencyAmount.put("currency", currency);
            currencyAmount.put("amount", computedValue);
            finalValue = currencyAmount;

            log.info("x-compute field '{}': computed {} from {} (currency={}, priority={})", fieldPath, computedValue,
                    metadata.from(), currency, metadata.priority());
        }
        else {
            log.info("x-compute field '{}': computed {} using '{}' (priority={})", fieldPath, computedValue, expression,
                    metadata.priority());
        }

        data.put(fieldName, finalValue);
    }

    /**
     * Collect all "properties" nodes from a schema, including from allOf items.
     */
    private List<JsonNode> collectAllProperties(JsonNode schema, JsonNode rootSchema) {
        List<JsonNode> result = new ArrayList<>();

        if (schema == null) {
            return result;
        }

        // Direct properties
        JsonNode properties = schema.get("properties");
        if (properties != null) {
            result.add(properties);
        }

        // Check allOf
        JsonNode allOf = schema.get("allOf");
        if (allOf != null && allOf.isArray()) {
            for (JsonNode item : allOf) {
                // Resolve $ref first
                JsonNode resolved = resolveSchema(item, rootSchema);
                if (resolved != null) {
                    result.addAll(collectAllProperties(resolved, rootSchema));
                }
            }
        }

        return result;
    }

    /**
     * Resolve a schema node, following $ref only. For allOf structures, return the schema
     * as-is and let collectAllProperties handle it.
     */
    private JsonNode resolveSchema(JsonNode schema, JsonNode rootSchema) {
        return resolveSchema(schema, rootSchema, new HashSet<>());
    }

    /**
     * Resolve a schema node with cycle detection.
     */
    private JsonNode resolveSchema(JsonNode schema, JsonNode rootSchema, Set<String> visitedRefs) {
        if (schema == null) {
            return null;
        }

        // Handle $ref - resolve the reference
        JsonNode ref = schema.get("$ref");
        if (ref != null && ref.isTextual()) {
            String refPath = ref.asText();
            if (refPath.startsWith("#/")) {
                // Check for circular reference
                if (visitedRefs.contains(refPath)) {
                    log.trace("Circular reference detected: {}, stopping resolution", refPath);
                    return schema;
                }
                visitedRefs.add(refPath);

                JsonNode resolved = rootSchema.at(refPath.substring(1));
                if (resolved != null && !resolved.isMissingNode()) {
                    return resolveSchema(resolved, rootSchema, visitedRefs);
                }
            }
        }

        // For allOf structures, return the schema as-is
        // The collectAllProperties function will properly traverse allOf items
        return schema;
    }

    /**
     * Capitalize first character of a string.
     */
    private String capitalizeFirst(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        return str.substring(0, 1).toUpperCase() + str.substring(1);
    }

    /**
     * Extract expression from a field schema (handles allOf and $ref).
     *
     * <p>
     * Supports naming conventions:
     * <ul>
     * <li><code>x-computed</code> - Post-OCR computations (string expression,
     * recommended)</li>
     * <li><code>x-compute</code> - Object format with formula, priority, and source field
     * info</li>
     * <li><code>x-default-expression</code> - Default value expressions</li>
     * </ul>
     */
    private String extractExpression(JsonNode fieldSchema, JsonNode rootSchema) {
        return extractExpression(fieldSchema, rootSchema, new HashSet<>());
    }

    /**
     * Extract expression from a field schema with cycle detection.
     */
    private String extractExpression(JsonNode fieldSchema, JsonNode rootSchema, Set<String> visitedRefs) {
        if (fieldSchema == null) {
            return null;
        }

        // Priority 1: x-computed (post-OCR processing, recommended - string format)
        JsonNode computed = fieldSchema.get("x-computed");
        if (computed != null && computed.isTextual()) {
            return computed.asText();
        }

        // Priority 2: x-compute (object format with formula)
        JsonNode xCompute = fieldSchema.get("x-computed");
        if (xCompute != null && xCompute.isObject()) {
            JsonNode formula = xCompute.get("formula");
            if (formula != null && formula.isTextual()) {
                return formula.asText();
            }
        }

        // Priority 3: x-default-expression (default values)
        JsonNode defaultExpr = fieldSchema.get("x-default-expression");
        if (defaultExpr != null && defaultExpr.isTextual()) {
            return defaultExpr.asText();
        }

        // Priority 4: Resolve $ref and check the referenced schema (with cycle detection)
        if (rootSchema != null) {
            JsonNode ref = fieldSchema.get("$ref");
            if (ref != null && ref.isTextual()) {
                String refPath = ref.asText();
                // Avoid circular references
                if (!visitedRefs.contains(refPath) && refPath.startsWith("#/")) {
                    visitedRefs.add(refPath);
                    JsonNode resolved = rootSchema.at(refPath.substring(1));
                    if (resolved != null && !resolved.isMissingNode()) {
                        String expr = extractExpression(resolved, rootSchema, visitedRefs);
                        if (expr != null) {
                            return expr;
                        }
                    }
                }
            }
        }

        // Check in allOf
        JsonNode allOf = fieldSchema.get("allOf");
        if (allOf != null && allOf.isArray()) {
            for (JsonNode item : allOf) {
                String expr = extractExpression(item, rootSchema, visitedRefs);
                if (expr != null) {
                    return expr;
                }
            }
        }

        return null;
    }

    /**
     * Extract x-compute metadata from a field schema. Returns null if no x-compute object
     * is found.
     * @param fieldSchema the field schema to check
     * @param rootSchema the root schema for $ref resolution
     * @return XComputeMetadata with priority and source field info, or null
     */
    private XComputeMetadata extractXComputeMetadata(JsonNode fieldSchema, JsonNode rootSchema) {
        return extractXComputeMetadata(fieldSchema, rootSchema, new HashSet<>());
    }

    /**
     * Extract x-compute metadata with cycle detection.
     */
    private XComputeMetadata extractXComputeMetadata(JsonNode fieldSchema, JsonNode rootSchema,
            Set<String> visitedRefs) {
        if (fieldSchema == null) {
            return null;
        }

        // Direct x-compute object
        JsonNode xCompute = fieldSchema.get("x-computed");
        if (xCompute != null && xCompute.isObject()) {
            String formula = xCompute.has("formula") ? xCompute.get("formula").asText() : null;
            String from = xCompute.has("from") ? xCompute.get("from").asText() : null;
            String priority = xCompute.has("priority") ? xCompute.get("priority").asText() : "always";
            return new XComputeMetadata(formula, from, priority);
        }

        // Check $ref (with cycle detection)
        if (rootSchema != null) {
            JsonNode ref = fieldSchema.get("$ref");
            if (ref != null && ref.isTextual()) {
                String refPath = ref.asText();
                if (!visitedRefs.contains(refPath) && refPath.startsWith("#/")) {
                    visitedRefs.add(refPath);
                    JsonNode resolved = rootSchema.at(refPath.substring(1));
                    if (resolved != null && !resolved.isMissingNode()) {
                        XComputeMetadata metadata = extractXComputeMetadata(resolved, rootSchema, visitedRefs);
                        if (metadata != null) {
                            return metadata;
                        }
                    }
                }
            }
        }

        // Check in allOf
        JsonNode allOf = fieldSchema.get("allOf");
        if (allOf != null && allOf.isArray()) {
            for (JsonNode item : allOf) {
                XComputeMetadata metadata = extractXComputeMetadata(item, rootSchema, visitedRefs);
                if (metadata != null) {
                    return metadata;
                }
            }
        }

        return null;
    }

    /**
     * Metadata container for x-compute object format.
     */
    private record XComputeMetadata(String formula, String from, String priority) {
        /**
         * Check if this x-compute should respect existing OCR values. "ocr-first"
         * priority means OCR-extracted values take precedence.
         */
        boolean isOcrFirst() {
            return "ocr-first".equalsIgnoreCase(priority);
        }
    }

    /**
     * Check if a field schema has the x-computed attribute.
     *
     * <p>
     * x-computed fields are derived values that should always be recalculated, regardless
     * of whether they already have a value. This is different from x-default-expression
     * which only fills in missing values.
     * @param fieldSchema the field schema to check
     * @param rootSchema the root schema for $ref resolution
     * @return true if the field has x-computed attribute
     */
    private boolean hasXComputedAttribute(JsonNode fieldSchema, JsonNode rootSchema) {
        return hasXComputedAttribute(fieldSchema, rootSchema, new HashSet<>());
    }

    /**
     * Check if a field schema has the x-computed attribute with cycle detection.
     */
    private boolean hasXComputedAttribute(JsonNode fieldSchema, JsonNode rootSchema, Set<String> visitedRefs) {
        if (fieldSchema == null) {
            return false;
        }

        // Direct x-computed attribute
        JsonNode computed = fieldSchema.get("x-computed");
        if (computed != null && computed.isTextual()) {
            return true;
        }

        // Check $ref (with cycle detection)
        if (rootSchema != null) {
            JsonNode ref = fieldSchema.get("$ref");
            if (ref != null && ref.isTextual()) {
                String refPath = ref.asText();
                // Avoid circular references
                if (!visitedRefs.contains(refPath) && refPath.startsWith("#/")) {
                    visitedRefs.add(refPath);
                    JsonNode resolved = rootSchema.at(refPath.substring(1));
                    if (resolved != null && !resolved.isMissingNode()) {
                        if (hasXComputedAttribute(resolved, rootSchema, visitedRefs)) {
                            return true;
                        }
                    }
                }
            }
        }

        // Check in allOf
        JsonNode allOf = fieldSchema.get("allOf");
        if (allOf != null && allOf.isArray()) {
            for (JsonNode item : allOf) {
                if (hasXComputedAttribute(item, rootSchema, visitedRefs)) {
                    return true;
                }
            }
        }

        return false;
    }

}
