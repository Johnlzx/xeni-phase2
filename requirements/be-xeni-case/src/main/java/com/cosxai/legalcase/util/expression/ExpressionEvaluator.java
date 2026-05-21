package com.cosxai.legalcase.util.expression;

import java.util.Map;

/**
 * Interface for evaluating x-default-expression strings.
 *
 * Allows handlers to delegate evaluation of nested expressions.
 */
public interface ExpressionEvaluator {

    /**
     * Evaluate an expression and return the computed value.
     * @param expression the expression string to evaluate
     * @param currentData the current context data (nested object)
     * @param rootData the root data object (for resolving absolute paths)
     * @return the computed value, or null if evaluation fails
     */
    Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData);

}
