package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Schema-driven post-processing filter for OCR extracted data.
 *
 * Reads x-filter declarations from JSON Schema and applies filtering rules to extracted
 * data arrays. This provides a declarative, non-hardcoded approach to data validation and
 * filtering.
 *
 * Supported x-filter rules: - DATE_WITHIN_YEARS: Filter items where date field is within
 * N years from now - DATE_AFTER: Filter items where date field is after specified
 * date/expression - DATE_BEFORE: Filter items where date field is before specified
 * date/expression - NOT_EMPTY: Filter items where specified field is not empty -
 * REGEX_MATCH: Filter items where field matches regex pattern - NUMERIC_GREATER_THAN:
 * Filter items where numeric field is greater than threshold - NOT_EQUALS: Filter items
 * where field does not equal specified value (case-insensitive)
 *
 * Example schema usage: <pre>
 * "visits": {
 *   "type": "array",
 *   "x-filter": {
 *     "arrayField": "visitDate",
 *     "rule": "DATE_WITHIN_YEARS",
 *     "params": { "years": 10 },
 *     "action": "REMOVE_ITEM"
 *   }
 * }
 * </pre>
 */
@Slf4j
public class SchemaFilterProcessor {

    private static final String X_FILTER = "x-filter";

    private static final DateTimeFormatter DD_MM_YYYY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private static final DateTimeFormatter D_MM_YYYY = DateTimeFormatter.ofPattern("d-MM-yyyy");

    private static final DateTimeFormatter MM_YYYY = DateTimeFormatter.ofPattern("MM-yyyy");

    private static final DateTimeFormatter MM_SPACE_YYYY = DateTimeFormatter.ofPattern("MM yyyy");

    /**
     * Apply all x-filter rules from schema to the extracted data. Recursively traverses
     * the schema and data, applying filters where declared.
     * @param data The extracted data map (mutable, will be modified in place)
     * @param schema The JSON Schema node containing x-filter declarations
     * @return The filtered data map
     */
    public static Map<String, Object> applyFilters(Map<String, Object> data, JsonNode schema) {
        if (data == null || schema == null) {
            return data;
        }

        try {
            processNode(data, schema, "");
            log.debug("Schema filter processing completed");
        }
        catch (Exception e) {
            log.warn("Error during schema filter processing: {}", e.getMessage());
        }

        return data;
    }

    /**
     * Recursively process schema nodes and apply filters.
     */
    @SuppressWarnings("unchecked")
    private static void processNode(Object data, JsonNode schema, String path) {
        if (data == null || schema == null) {
            return;
        }

        // Handle object type
        if (data instanceof Map) {
            Map<String, Object> mapData = (Map<String, Object>) data;
            JsonNode properties = resolveProperties(schema);

            if (properties != null && properties.isObject()) {
                Iterator<String> fieldNames = properties.fieldNames();
                while (fieldNames.hasNext()) {
                    String fieldName = fieldNames.next();
                    JsonNode fieldSchema = properties.get(fieldName);
                    Object fieldData = mapData.get(fieldName);

                    if (fieldData != null && fieldSchema != null) {
                        String fieldPath = path.isEmpty() ? fieldName : path + "." + fieldName;

                        // Check for x-filter on array fields
                        if (fieldData instanceof List && hasFilter(fieldSchema)) {
                            List<?> filteredList = applyArrayFilter((List<?>) fieldData, fieldSchema, fieldPath);
                            mapData.put(fieldName, filteredList);
                        }

                        // Recurse into nested structures
                        processNode(fieldData, fieldSchema, fieldPath);
                    }
                }
            }
        }
        // Handle array type - process each item
        else if (data instanceof List) {
            List<?> listData = (List<?>) data;
            JsonNode itemsSchema = schema.get("items");

            if (itemsSchema != null) {
                for (int i = 0; i < listData.size(); i++) {
                    Object item = listData.get(i);
                    String itemPath = path + "[" + i + "]";
                    processNode(item, itemsSchema, itemPath);
                }
            }
        }
    }

    /**
     * Resolve properties from schema, handling $ref and allOf.
     */
    private static JsonNode resolveProperties(JsonNode schema) {
        if (schema == null) {
            return null;
        }

        // Direct properties
        if (schema.has("properties")) {
            return schema.get("properties");
        }

        // Check allOf for properties
        if (schema.has("allOf")) {
            for (JsonNode part : schema.get("allOf")) {
                JsonNode props = resolveProperties(part);
                if (props != null) {
                    return props;
                }
            }
        }

        return null;
    }

    /**
     * Check if schema node has x-filter declaration.
     */
    private static boolean hasFilter(JsonNode schema) {
        return schema != null && schema.has(X_FILTER);
    }

    /**
     * Apply filter to an array based on x-filter declaration. Supports both single filter
     * object and array of filters (AND logic).
     */
    @SuppressWarnings("unchecked")
    private static List<?> applyArrayFilter(List<?> data, JsonNode schema, String path) {
        JsonNode filterNode = schema.get(X_FILTER);
        if (filterNode == null) {
            return data;
        }

        // Support both single filter and array of filters
        List<JsonNode> filters = new ArrayList<>();
        if (filterNode.isArray()) {
            filterNode.forEach(filters::add);
        }
        else if (filterNode.isObject()) {
            filters.add(filterNode);
        }
        else {
            return data;
        }

        List<Object> result = new ArrayList<>();
        int removedCount = 0;

        for (Object item : data) {
            if (!(item instanceof Map)) {
                result.add(item);
                continue;
            }

            Map<String, Object> mapItem = (Map<String, Object>) item;

            // Item must pass ALL filters (AND logic)
            boolean shouldKeep = true;
            for (JsonNode filter : filters) {
                String arrayField = getTextValue(filter, "arrayField");
                String rule = getTextValue(filter, "rule");
                JsonNode params = filter.get("params");

                if (rule == null) {
                    log.warn("x-filter at {} missing 'rule' field", path);
                    continue;
                }

                Object fieldValue = arrayField != null ? getNestedValue(mapItem, arrayField) : null;

                if (!evaluateRule(rule, fieldValue, params, mapItem)) {
                    shouldKeep = false;
                    log.debug("x-filter removed item at {}: rule={}, field={}, value={}", path, rule, arrayField,
                            fieldValue);
                    break; // Fail fast on first filter failure
                }
            }

            if (shouldKeep) {
                result.add(item);
            }
            else {
                removedCount++;
            }
        }

        if (removedCount > 0) {
            log.info("x-filter at {} removed {} items ({} filters applied)", path, removedCount, filters.size());
        }

        return result;
    }

    /**
     * Evaluate a filter rule against a value.
     */
    private static boolean evaluateRule(String rule, Object value, JsonNode params, Map<String, Object> item) {
        return switch (rule.toUpperCase()) {
            case "DATE_WITHIN_YEARS" -> evaluateDateWithinYears(value, params);
            case "DATE_AFTER" -> evaluateDateAfter(value, params);
            case "DATE_BEFORE" -> evaluateDateBefore(value, params);
            case "NOT_EMPTY" -> evaluateNotEmpty(value);
            case "REGEX_MATCH" -> evaluateRegexMatch(value, params);
            case "NUMERIC_GREATER_THAN" -> evaluateNumericGreaterThan(value, params);
            case "NOT_EQUALS" -> evaluateNotEquals(value, params);
            default -> {
                log.warn("Unknown filter rule: {}", rule);
                yield true; // Keep item if rule unknown
            }
        };
    }

    /**
     * DATE_WITHIN_YEARS: Check if date is within N years from now. Supports formats:
     * DD-MM-YYYY, MM-YYYY, MM YYYY
     */
    private static boolean evaluateDateWithinYears(Object value, JsonNode params) {
        if (value == null || params == null) {
            return true;
        }

        int years = params.has("years") ? params.get("years").asInt(10) : 10;
        LocalDate cutoffDate = LocalDate.now().minusYears(years);

        LocalDate dateValue = parseDate(value);
        if (dateValue == null) {
            log.debug("Could not parse date value: {}", value);
            return true; // Keep if cannot parse
        }

        return !dateValue.isBefore(cutoffDate);
    }

    /**
     * DATE_AFTER: Check if date is after specified date or expression.
     */
    private static boolean evaluateDateAfter(Object value, JsonNode params) {
        if (value == null || params == null) {
            return true;
        }

        LocalDate targetDate = resolveTargetDate(params);
        if (targetDate == null) {
            return true;
        }

        LocalDate dateValue = parseDate(value);
        if (dateValue == null) {
            return true;
        }

        return dateValue.isAfter(targetDate);
    }

    /**
     * DATE_BEFORE: Check if date is before specified date or expression.
     */
    private static boolean evaluateDateBefore(Object value, JsonNode params) {
        if (value == null || params == null) {
            return true;
        }

        LocalDate targetDate = resolveTargetDate(params);
        if (targetDate == null) {
            return true;
        }

        LocalDate dateValue = parseDate(value);
        if (dateValue == null) {
            return true;
        }

        return dateValue.isBefore(targetDate);
    }

    /**
     * NOT_EMPTY: Check if value is not null/empty/blank.
     */
    private static boolean evaluateNotEmpty(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof String s) {
            return !s.isBlank();
        }
        if (value instanceof Collection<?> c) {
            return !c.isEmpty();
        }
        if (value instanceof Map<?, ?> m) {
            return !m.isEmpty();
        }
        return true;
    }

    /**
     * REGEX_MATCH: Check if string value matches pattern.
     */
    private static boolean evaluateRegexMatch(Object value, JsonNode params) {
        if (value == null || params == null) {
            return true;
        }

        String pattern = getTextValue(params, "pattern");
        if (pattern == null) {
            return true;
        }

        String stringValue = value.toString();
        try {
            return Pattern.matches(pattern, stringValue);
        }
        catch (Exception e) {
            log.warn("Invalid regex pattern: {}", pattern);
            return true;
        }
    }

    /**
     * NUMERIC_GREATER_THAN: Check if numeric value is greater than threshold. Supports
     * Integer, Long, Double, Float, String representations.
     */
    private static boolean evaluateNumericGreaterThan(Object value, JsonNode params) {
        if (value == null || params == null) {
            return true; // Keep if no value or params
        }

        if (!params.has("value")) {
            log.warn("NUMERIC_GREATER_THAN missing 'value' parameter");
            return true;
        }

        double threshold = params.get("value").asDouble();

        try {
            double numericValue;
            if (value instanceof Number) {
                numericValue = ((Number) value).doubleValue();
            }
            else {
                numericValue = Double.parseDouble(value.toString());
            }

            return numericValue > threshold;
        }
        catch (NumberFormatException e) {
            log.debug("Could not parse numeric value: {}", value);
            return true; // Keep if cannot parse
        }
    }

    /**
     * NOT_EQUALS: Check if value does not equal specified value (case-insensitive for
     * strings). Can also match against multiple values if provided as array.
     */
    private static boolean evaluateNotEquals(Object value, JsonNode params) {
        if (value == null || params == null) {
            return true;
        }

        // Support both single value and array of values
        if (params.has("value")) {
            JsonNode targetNode = params.get("value");
            if (targetNode.isArray()) {
                // Check against multiple values
                for (JsonNode item : targetNode) {
                    if (valuesEqual(value, item)) {
                        return false; // Exclude if matches any
                    }
                }
                return true;
            }
            else {
                // Single value comparison
                return !valuesEqual(value, targetNode);
            }
        }

        return true;
    }

    /**
     * Helper method to compare values (case-insensitive for strings).
     */
    private static boolean valuesEqual(Object value, JsonNode targetNode) {
        if (value == null) {
            return targetNode.isNull();
        }

        String valueStr = value.toString().trim();
        String targetStr = targetNode.asText().trim();

        return valueStr.equalsIgnoreCase(targetStr);
    }

    /**
     * Resolve target date from params (either static date or expression).
     */
    private static LocalDate resolveTargetDate(JsonNode params) {
        // Try static date first
        String dateStr = getTextValue(params, "date");
        if (dateStr != null) {
            return parseDate(dateStr);
        }

        // Try expression (e.g., "now-10y", "now+1m")
        String expression = getTextValue(params, "expression");
        if (expression != null) {
            return evaluateDateExpression(expression);
        }

        return null;
    }

    /**
     * Evaluate date expression like "now-10y", "now+1m", "now-30d".
     */
    private static LocalDate evaluateDateExpression(String expression) {
        if (expression == null || !expression.startsWith("now")) {
            return null;
        }

        LocalDate now = LocalDate.now();
        if ("now".equals(expression)) {
            return now;
        }

        try {
            String remainder = expression.substring(3).trim();
            if (remainder.isEmpty()) {
                return now;
            }

            char op = remainder.charAt(0);
            String numAndUnit = remainder.substring(1);
            int num = Integer.parseInt(numAndUnit.substring(0, numAndUnit.length() - 1));
            char unit = numAndUnit.charAt(numAndUnit.length() - 1);

            return switch (unit) {
                case 'y', 'Y' -> op == '+' ? now.plusYears(num) : now.minusYears(num);
                case 'm', 'M' -> op == '+' ? now.plusMonths(num) : now.minusMonths(num);
                case 'd', 'D' -> op == '+' ? now.plusDays(num) : now.minusDays(num);
                default -> now;
            };
        }
        catch (Exception e) {
            log.warn("Failed to parse date expression: {}", expression);
            return null;
        }
    }

    /**
     * Parse various date formats to LocalDate.
     */
    private static LocalDate parseDate(Object value) {
        if (value == null) {
            return null;
        }

        String dateStr = value.toString().trim();
        if (dateStr.isBlank()) {
            return null;
        }

        // Try DD-MM-YYYY
        try {
            return LocalDate.parse(dateStr, DD_MM_YYYY);
        }
        catch (DateTimeParseException ignored) {
        }

        // Try D-MM-YYYY (single digit day)
        try {
            return LocalDate.parse(dateStr, D_MM_YYYY);
        }
        catch (DateTimeParseException ignored) {
        }

        // Try MM-YYYY (month-year only, assume first day)
        try {
            YearMonth ym = YearMonth.parse(dateStr, MM_YYYY);
            return ym.atDay(1);
        }
        catch (DateTimeParseException ignored) {
        }

        // Try MM YYYY (space separated)
        try {
            YearMonth ym = YearMonth.parse(dateStr, MM_SPACE_YYYY);
            return ym.atDay(1);
        }
        catch (DateTimeParseException ignored) {
        }

        // Try flexible parsing: extract month and year
        try {
            String[] parts = dateStr.split("[\\s\\-/]");
            if (parts.length >= 2) {
                int month = Integer.parseInt(parts[0].trim());
                int year = Integer.parseInt(parts[1].trim());
                if (year < 100) {
                    year += year > 50 ? 1900 : 2000;
                }
                return LocalDate.of(year, month, 1);
            }
        }
        catch (Exception ignored) {
        }

        log.debug("Could not parse date: {}", dateStr);
        return null;
    }

    /**
     * Get nested value from map using dot notation.
     */
    @SuppressWarnings("unchecked")
    private static Object getNestedValue(Map<String, Object> map, String path) {
        if (map == null || path == null || path.isBlank()) {
            return null;
        }

        String[] parts = path.split("\\.");
        Object current = map;

        for (String part : parts) {
            if (current instanceof Map) {
                current = ((Map<String, Object>) current).get(part);
            }
            else {
                return null;
            }
        }

        return current;
    }

    /**
     * Safely get text value from JsonNode.
     */
    private static String getTextValue(JsonNode node, String field) {
        if (node == null || !node.has(field)) {
            return null;
        }
        JsonNode fieldNode = node.get(field);
        return fieldNode.isTextual() ? fieldNode.asText() : null;
    }

}
