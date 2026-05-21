package com.cosxai.legalcase.util.expression;

import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Handles len() expressions that calculate array lengths.
 *
 * <p>
 * Supported patterns:
 * <ul>
 * <li>len(visits) - simple field name</li>
 * <li>len(australia.visits) - nested field path with dot notation</li>
 * </ul>
 *
 * <p>
 * Returns the length of the array field, or 0 if the field is not found or not an array.
 */
@Slf4j
public class LenExpressionHandler implements ExpressionHandler {

    private static final Pattern LEN_PATTERN = Pattern.compile("len\\s*\\(\\s*([\\w.]+)\\s*\\)");

    @Override
    public boolean canHandle(String expression) {
        if (expression == null || expression.isBlank()) {
            return false;
        }
        return LEN_PATTERN.matcher(expression.trim()).matches();
    }

    @Override
    public Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData) {
        Matcher matcher = LEN_PATTERN.matcher(expression.trim());
        if (!matcher.matches()) {
            log.debug("Expression '{}' does not match len() pattern", expression);
            return null;
        }

        String fieldPath = matcher.group(1);
        int length = DataAccessHelper.getArrayLength(fieldPath, currentData, rootData);

        log.debug("Evaluated len({}): {}", fieldPath, length);
        return length;
    }

    @Override
    public String getDescription() {
        return "Calculates array length: len(fieldPath)";
    }

}
