package com.cosxai.legalcase.util.expression;

import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Handles multiplicative expressions for income calculations.
 *
 * <p>
 * Supported patterns:
 * <ul>
 * <li>fieldPath.amount * 12 - multiplication (e.g., monthly to yearly)</li>
 * <li>fieldPath.amount / 12 - division (e.g., yearly to monthly)</li>
 * </ul>
 *
 * <p>
 * This handler is designed to work with CurrencyAmount objects that have a nested
 * "amount" property. It returns a Number that can be used to construct a new
 * CurrencyAmount object.
 *
 * <p>
 * Used by x-compute for bidirectional income calculations where OCR may provide either
 * monthly or yearly income values.
 */
@Slf4j
public class MultiplicativeExpressionHandler implements ExpressionHandler {

    // Pattern: fieldPath.amount * number OR fieldPath.amount / number
    private static final Pattern MULTIPLICATIVE_PATTERN = Pattern
        .compile("^([a-zA-Z_][a-zA-Z0-9_.]*)\\.amount\\s*([*/])\\s*(\\d+(?:\\.\\d+)?)$");

    @Override
    public boolean canHandle(String expression) {
        if (expression == null || expression.isBlank()) {
            return false;
        }
        return MULTIPLICATIVE_PATTERN.matcher(expression.trim()).matches();
    }

    @Override
    public Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData) {
        if (expression == null || expression.isBlank()) {
            return null;
        }

        Matcher matcher = MULTIPLICATIVE_PATTERN.matcher(expression.trim());
        if (!matcher.matches()) {
            log.debug("Expression '{}' does not match multiplicative pattern", expression);
            return null;
        }

        String fieldPath = matcher.group(1);
        String operator = matcher.group(2);
        String operandStr = matcher.group(3);

        try {
            // Get the source field value (e.g., yearlyEarnings or monthlyEarnings)
            Object sourceValue = DataAccessHelper.getNestedValue(fieldPath, currentData, rootData);

            if (sourceValue == null) {
                log.debug("Source field '{}' not found for multiplicative expression", fieldPath);
                return null;
            }

            // Extract the amount from the source object
            Number amount = extractAmount(sourceValue, fieldPath);
            if (amount == null) {
                return null;
            }

            BigDecimal amountDecimal = new BigDecimal(amount.toString());
            BigDecimal operand = new BigDecimal(operandStr);
            BigDecimal result;

            if ("*".equals(operator)) {
                result = amountDecimal.multiply(operand);
                log.debug("Evaluated '{}': {} * {} = {}", expression, amountDecimal, operand, result);
            }
            else {
                // Division
                if (operand.compareTo(BigDecimal.ZERO) == 0) {
                    log.warn("Division by zero in expression '{}'", expression);
                    return null;
                }
                result = amountDecimal.divide(operand, 2, RoundingMode.HALF_UP);
                log.debug("Evaluated '{}': {} / {} = {}", expression, amountDecimal, operand, result);
            }

            // Return as appropriate Number type
            if (result.scale() <= 0 || result.stripTrailingZeros().scale() <= 0) {
                return result.longValue();
            }
            return result.doubleValue();

        }
        catch (NumberFormatException e) {
            log.warn("Failed to parse number in expression '{}': {}", expression, e.getMessage());
            return null;
        }
    }

    /**
     * Extract the amount value from a source object. Handles both Map (from JSON) and
     * direct Number values.
     */
    @SuppressWarnings("unchecked")
    private Number extractAmount(Object sourceValue, String fieldPath) {
        if (sourceValue instanceof Number) {
            return (Number) sourceValue;
        }

        if (sourceValue instanceof Map) {
            Map<String, Object> sourceMap = (Map<String, Object>) sourceValue;
            Object amountValue = sourceMap.get("amount");

            if (amountValue instanceof Number) {
                return (Number) amountValue;
            }

            if (amountValue instanceof String) {
                try {
                    return new BigDecimal((String) amountValue);
                }
                catch (NumberFormatException e) {
                    log.warn("Cannot parse amount string '{}' from field '{}'", amountValue, fieldPath);
                    return null;
                }
            }

            log.debug("Field '{}' has no valid 'amount' property, got: {}", fieldPath,
                    amountValue != null ? amountValue.getClass().getSimpleName() : "null");
            return null;
        }

        log.debug("Source value for '{}' is not a Map or Number: {}", fieldPath,
                sourceValue.getClass().getSimpleName());
        return null;
    }

    @Override
    public EvaluationPhase getPhase() {
        return EvaluationPhase.DATA_MERGE;
    }

    @Override
    public String getDescription() {
        return "Evaluates multiplicative expressions: fieldPath.amount * n or fieldPath.amount / n";
    }

}
