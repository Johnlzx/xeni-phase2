package com.cosxai.legalcase.util.expression;

import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Handles mapVisitCount() expressions that map integer counts to visit frequency enums.
 *
 * <p>
 * Mapping rules:
 * <ul>
 * <li>0 → "Zero"</li>
 * <li>1 → "Once"</li>
 * <li>2-5 → "2 to 5 times"</li>
 * <li>6+ → "6 or more times"</li>
 * </ul>
 *
 * <p>
 * Example: mapVisitCount(len(visits)) - evaluates the inner expression first, then maps
 * the result.
 */
@Slf4j
public class MapVisitCountExpressionHandler implements ExpressionHandler {

    private static final Pattern MAP_VISIT_COUNT_PATTERN = Pattern.compile("mapVisitCount\\s*\\((.+)\\)");

    private final ExpressionEvaluator evaluator;

    /**
     * Constructor that requires an evaluator for nested expressions.
     * @param evaluator the evaluator to use for inner expressions
     */
    public MapVisitCountExpressionHandler(ExpressionEvaluator evaluator) {
        this.evaluator = evaluator;
    }

    @Override
    public boolean canHandle(String expression) {
        if (expression == null || expression.isBlank()) {
            return false;
        }
        return MAP_VISIT_COUNT_PATTERN.matcher(expression.trim()).matches();
    }

    @Override
    public Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData) {
        Matcher matcher = MAP_VISIT_COUNT_PATTERN.matcher(expression.trim());
        if (!matcher.matches()) {
            log.debug("Expression '{}' does not match mapVisitCount() pattern", expression);
            return null;
        }

        String innerExpression = matcher.group(1).trim();

        // Evaluate the inner expression
        Object countResult = evaluator.evaluate(innerExpression, currentData, rootData);

        if (!(countResult instanceof Integer)) {
            log.debug("mapVisitCount: inner expression '{}' did not return an integer, got: {}", innerExpression,
                    countResult != null ? countResult.getClass().getSimpleName() : "null");
            return null;
        }

        String result = mapCountToEnum((Integer) countResult);
        log.debug("Evaluated mapVisitCount({}): {} → {}", innerExpression, countResult, result);
        return result;
    }

    /**
     * Map an integer count to visit frequency enum value.
     * @param count the visit count
     * @return the corresponding enum string
     */
    private String mapCountToEnum(int count) {
        if (count == 0) {
            return "Zero";
        }
        else if (count == 1) {
            return "Once";
        }
        else if (count <= 5) {
            return "2 to 5 times";
        }
        else {
            return "6 or more times";
        }
    }

    @Override
    public String getDescription() {
        return "Maps integer count to visit frequency enum: mapVisitCount(expression)";
    }

}
