package com.cosxai.legalcase.util.expression;

import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Handles calculateDuration() expressions that calculate duration between dates.
 *
 * <p>
 * Supported patterns:
 * <ul>
 * <li>calculateDuration(fieldName, now()) - calculates duration from field to now,
 * returns {years, months}</li>
 * <li>calculateDuration(entryDateField, leaveDateField) - calculates travel duration
 * between two dates, returns {unit, value}</li>
 * </ul>
 *
 * <p>
 * Return formats:
 * <ul>
 * <li>For now() pattern: returns a map with "years" and "months" keys, compatible with
 * YearMonthDuration schema</li>
 * <li>For two-field pattern: returns a map with "unit" and "value" keys, compatible with
 * VisitDuration schema</li>
 * </ul>
 */
@Slf4j
public class CalculateDurationHandler implements ExpressionHandler {

    // Pattern for calculateDuration(fieldName, now())
    private static final Pattern NOW_PATTERN = Pattern
        .compile("calculateDuration\\s*\\(\\s*(\\w+)\\s*,\\s*now\\(\\)\\s*\\)");

    // Pattern for calculateDuration(field1, field2) where field2 is NOT now()
    private static final Pattern TWO_FIELD_PATTERN = Pattern
        .compile("calculateDuration\\s*\\(\\s*(\\w+)\\s*,\\s*(\\w+)\\s*\\)");

    @Override
    public boolean canHandle(String expression) {
        if (expression == null || expression.isBlank()) {
            return false;
        }
        String trimmed = expression.trim();
        return NOW_PATTERN.matcher(trimmed).matches() || TWO_FIELD_PATTERN.matcher(trimmed).matches();
    }

    @Override
    public Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData) {
        String trimmed = expression.trim();

        // Try now() pattern first
        Matcher nowMatcher = NOW_PATTERN.matcher(trimmed);
        if (nowMatcher.matches()) {
            return evaluateToNow(nowMatcher.group(1), currentData, rootData);
        }

        // Try two-field pattern
        Matcher twoFieldMatcher = TWO_FIELD_PATTERN.matcher(trimmed);
        if (twoFieldMatcher.matches()) {
            return evaluateBetweenDates(twoFieldMatcher.group(1), twoFieldMatcher.group(2), currentData, rootData);
        }

        log.debug("Expression '{}' does not match any calculateDuration() pattern", expression);
        return null;
    }

    /**
     * Evaluate duration from a date field to now. Returns {years, months} format.
     */
    private Map<String, Object> evaluateToNow(String sourceField, Map<String, Object> currentData,
            Map<String, Object> rootData) {
        Object dateValue = DataAccessHelper.getFieldValue(sourceField, currentData, rootData);

        if (dateValue == null) {
            log.debug("Source field '{}' not found for duration calculation", sourceField);
            return null;
        }

        String dateString = dateValue.toString();
        Map<String, Object> duration = DateCalculationHelper.calculateDuration(dateString);

        if (duration != null) {
            log.debug("Evaluated calculateDuration({}, now()): {} years, {} months", sourceField, duration.get("years"),
                    duration.get("months"));
        }

        return duration;
    }

    /**
     * Evaluate travel duration between two date fields. Returns {unit, value} format
     * compatible with VisitDuration schema.
     */
    private Map<String, Object> evaluateBetweenDates(String entryDateField, String leaveDateField,
            Map<String, Object> currentData, Map<String, Object> rootData) {
        Object entryDateValue = DataAccessHelper.getFieldValue(entryDateField, currentData, rootData);
        Object leaveDateValue = DataAccessHelper.getFieldValue(leaveDateField, currentData, rootData);

        if (entryDateValue == null || leaveDateValue == null) {
            log.debug("Missing date field(s) for travel duration calculation: {}={}, {}={}", entryDateField,
                    entryDateValue, leaveDateField, leaveDateValue);
            return null;
        }

        String entryDateString = entryDateValue.toString();
        String leaveDateString = leaveDateValue.toString();

        Map<String, Object> duration = DateCalculationHelper.calculateTravelDuration(entryDateString, leaveDateString);

        if (duration != null) {
            log.debug("Evaluated calculateDuration({}, {}): {} {}", entryDateField, leaveDateField,
                    duration.get("value"), duration.get("unit"));
        }

        return duration;
    }

    @Override
    public String getDescription() {
        return "Calculates duration: calculateDuration(field, now()) returns {years,months}, "
                + "calculateDuration(entryDate, leaveDate) returns {unit,value}";
    }

}
