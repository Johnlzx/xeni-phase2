package com.cosxai.legalcase.util.expression;

import lombok.extern.slf4j.Slf4j;

import java.util.Collection;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Handles exists() expressions that check if a field exists and has a non-empty value.
 *
 * <p>
 * Supported patterns:
 * <ul>
 * <li>exists(additionalIncome) - simple field name</li>
 * <li>exists(financialInfo.savings) - nested field path with dot notation</li>
 * </ul>
 *
 * <p>
 * Returns true if the field exists and has a non-empty value:
 * <ul>
 * <li>For Map: not null and not empty</li>
 * <li>For Collection: not null and not empty</li>
 * <li>For String: not null and not blank</li>
 * <li>For other types: not null</li>
 * </ul>
 *
 * <p>
 * Use case: Automatically set boolean flags based on whether related data exists.
 * Example: hasOtherIncome should be true when additionalIncome data is provided.
 */
@Slf4j
public class ExistsExpressionHandler implements ExpressionHandler {

    private static final Pattern EXISTS_PATTERN = Pattern.compile("exists\\s*\\(\\s*([\\w.]+)\\s*\\)");

    @Override
    public boolean canHandle(String expression) {
        if (expression == null || expression.isBlank()) {
            return false;
        }
        return EXISTS_PATTERN.matcher(expression.trim()).matches();
    }

    @Override
    public Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData) {
        Matcher matcher = EXISTS_PATTERN.matcher(expression.trim());
        if (!matcher.matches()) {
            log.debug("Expression '{}' does not match exists() pattern", expression);
            return null;
        }

        String fieldPath = matcher.group(1);
        Object value = DataAccessHelper.getNestedValue(fieldPath, currentData, rootData);
        boolean exists = hasNonEmptyValue(value);

        log.debug("Evaluated exists({}): {} (value type: {})", fieldPath, exists,
                value != null ? value.getClass().getSimpleName() : "null");
        return exists;
    }

    /**
     * Check if a value is considered "existing" (non-null and non-empty).
     * @param value the value to check
     * @return true if the value is considered existing
     */
    @SuppressWarnings("rawtypes")
    private boolean hasNonEmptyValue(Object value) {
        if (value == null) {
            return false;
        }

        // Map: check if not empty
        if (value instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) value;
            if (map.isEmpty()) {
                return false;
            }
            // Also check if all values in the map are empty/null
            // This handles cases where a map exists but all its values are null or empty
            return hasAnyMeaningfulValue(map);
        }

        // Collection: check if not empty
        if (value instanceof Collection) {
            return !((Collection) value).isEmpty();
        }

        // String: check if not blank
        if (value instanceof String) {
            return !((String) value).isBlank();
        }

        // For other types (numbers, booleans, etc.), non-null means it exists
        return true;
    }

    /**
     * Check if a map has any meaningful (non-null, non-empty) values. This prevents
     * considering a map with all null/empty values as "existing".
     * @param map the map to check
     * @return true if at least one value is meaningful
     */
    @SuppressWarnings("rawtypes")
    private boolean hasAnyMeaningfulValue(Map<?, ?> map) {
        for (Object value : map.values()) {
            if (value == null) {
                continue;
            }

            if (value instanceof String) {
                if (!((String) value).isBlank()) {
                    return true;
                }
            }
            else if (value instanceof Map) {
                if (!((Map) value).isEmpty() && hasAnyMeaningfulValue((Map<?, ?>) value)) {
                    return true;
                }
            }
            else if (value instanceof Collection) {
                if (!((Collection) value).isEmpty()) {
                    return true;
                }
            }
            else {
                // Numbers, booleans, etc. are always meaningful
                return true;
            }
        }
        return false;
    }

    @Override
    public String getDescription() {
        return "Checks if a field exists and has a non-empty value: exists(fieldPath)";
    }

}