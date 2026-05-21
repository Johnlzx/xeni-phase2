package com.cosxai.legalcase.util.expression;

import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * Handles arithmetic expressions with addition operator.
 *
 * <p>
 * Supported patterns:
 * <ul>
 * <li>len(a) + len(b) - addition of two expressions</li>
 * <li>len(a.visits) + len(b.visits) + len(c.visits) - multiple additions</li>
 * </ul>
 *
 * <p>
 * Only supports integer results. Each term is evaluated separately and summed.
 */
@Slf4j
public class ArithmeticExpressionHandler implements ExpressionHandler {

    private final ExpressionEvaluator evaluator;

    /**
     * Constructor that requires an evaluator for nested expressions.
     * @param evaluator the evaluator to use for evaluating terms
     */
    public ArithmeticExpressionHandler(ExpressionEvaluator evaluator) {
        this.evaluator = evaluator;
    }

    @Override
    public boolean canHandle(String expression) {
        if (expression == null || expression.isBlank()) {
            return false;
        }
        // Only handle expressions with + operator
        return expression.contains("+");
    }

    @Override
    public Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData) {
        String[] terms = expression.split("\\+");
        int sum = 0;

        for (String term : terms) {
            String trimmedTerm = term.trim();
            Object termResult = evaluator.evaluate(trimmedTerm, currentData, rootData);

            if (!(termResult instanceof Integer)) {
                log.debug("Term '{}' in arithmetic expression did not evaluate to integer, got: {}", trimmedTerm,
                        termResult != null ? termResult.getClass().getSimpleName() : "null");
                return null;
            }

            sum += (Integer) termResult;
        }

        log.debug("Evaluated arithmetic expression '{}': {}", expression, sum);
        return sum;
    }

    @Override
    public String getDescription() {
        return "Evaluates arithmetic expressions with + operator: expr1 + expr2 + ...";
    }

}
