package com.cosxai.legalcase.util.expression;

import java.util.Map;

/**
 * Strategy interface for handling different types of x-computed and x-default-expression
 * calculations.
 *
 * <p>
 * Each implementation handles a specific expression pattern (e.g., len(),
 * mapVisitCount(), calculateDuration()). Implementations should be stateless and
 * thread-safe.
 *
 * <p>
 * Example expressions:
 * <ul>
 * <li>len(visits) - calculates array length</li>
 * <li>mapVisitCount(len(visits)) - maps count to enum</li>
 * <li>calculateDuration(startDate, now()) - calculates time duration</li>
 * <li>substituteTemplate(arrayField, var=path) - substitutes template variables</li>
 * </ul>
 *
 * <p>
 * <b>Evaluation Phases:</b> Each handler specifies when it should execute via
 * {@link #getPhase()}. This controls whether the expression runs during dummy data
 * generation or after data merge.
 *
 * @see EvaluationPhase
 */
public interface ExpressionHandler {

    /**
     * Check if this handler can process the given expression.
     * @param expression the expression string to evaluate
     * @return true if this handler can process the expression, false otherwise
     */
    boolean canHandle(String expression);

    /**
     * Evaluate the expression and return the computed value.
     * @param expression the expression string to evaluate
     * @param currentData the current context data (nested object)
     * @param rootData the root data object (for resolving absolute paths)
     * @return the computed value, or null if evaluation fails
     */
    Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData);

    /**
     * Get the evaluation phase when this handler should execute.
     *
     * <p>
     * Default is {@link EvaluationPhase#DATA_MERGE} as most computed expressions should
     * run after merging real data with dummy data.
     * @return the evaluation phase for this handler
     */
    default EvaluationPhase getPhase() {
        return EvaluationPhase.DATA_MERGE;
    }

    /**
     * Get a human-readable description of what this handler does.
     * @return description of the handler's functionality
     */
    default String getDescription() {
        return this.getClass().getSimpleName();
    }

}
