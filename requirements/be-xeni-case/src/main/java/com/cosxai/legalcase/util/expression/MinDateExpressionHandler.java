package com.cosxai.legalcase.util.expression;

import com.cosxai.legalcase.util.expression.DateCalculationHelper;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Handles minDate() expressions that find the earliest date in an array.
 *
 * <p>
 * Supported patterns:
 * <ul>
 * <li>minDate(trips, "returnDate") - finds earliest returnDate in trips array</li>
 * <li>minDate(visits, "entryDate") - finds earliest entryDate in visits array</li>
 * </ul>
 *
 * <p>
 * Date formats supported:
 * <ul>
 * <li>DD-MM-YYYY (e.g., "09-01-2020")</li>
 * <li>DD/MM/YYYY (e.g., "09/01/2020")</li>
 * <li>YYYY-MM-DD (e.g., "2020-01-09")</li>
 * </ul>
 *
 * <p>
 * Returns the earliest date found in DD-MM-YYYY format, or null if array is empty or no
 * valid dates found.
 *
 * <p>
 * Use case: Infer firstArrivalDate from travel history when not explicitly provided.
 * Example: minDate(trips, "returnDate") finds the earliest return date, which represents
 * the first time the applicant arrived in the UK.
 */
@Slf4j
public class MinDateExpressionHandler implements ExpressionHandler {

    // Match: minDate(arrayField, "dateFieldName") or minDate(arrayField, 'dateFieldName')
    private static final Pattern MIN_DATE_PATTERN = Pattern
        .compile("minDate\\s*\\(\\s*([\\w.]+)\\s*,\\s*[\"']([\\w.]+)[\"']\\s*\\)", Pattern.CASE_INSENSITIVE);

    @Override
    public boolean canHandle(String expression) {
        if (expression == null || expression.isBlank()) {
            return false;
        }
        return MIN_DATE_PATTERN.matcher(expression.trim()).matches();
    }

    @Override
    public Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData) {
        Matcher matcher = MIN_DATE_PATTERN.matcher(expression.trim());
        if (!matcher.matches()) {
            log.debug("Expression '{}' does not match minDate() pattern", expression);
            return null;
        }

        String arrayPath = matcher.group(1);
        String dateFieldName = matcher.group(2);

        log.debug("Evaluating minDate({}, \"{}\")", arrayPath, dateFieldName);

        // Get the array from data
        Object arrayValue = DataAccessHelper.getNestedValue(arrayPath, currentData, rootData);

        if (!(arrayValue instanceof List)) {
            log.debug("minDate: field '{}' is not an array (type: {})", arrayPath,
                    arrayValue != null ? arrayValue.getClass().getSimpleName() : "null");
            return null;
        }

        @SuppressWarnings("unchecked")
        List<Object> array = (List<Object>) arrayValue;

        if (array.isEmpty()) {
            log.debug("minDate: array '{}' is empty", arrayPath);
            return null;
        }

        // Find the minimum date
        LocalDate minDate = null;
        String minDateString = null;

        for (Object item : array) {
            if (!(item instanceof Map)) {
                continue;
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> itemMap = (Map<String, Object>) item;
            Object dateValue = itemMap.get(dateFieldName);

            if (!(dateValue instanceof String)) {
                continue;
            }

            String dateString = (String) dateValue;
            LocalDate parsedDate = DateCalculationHelper.parseToLocalDate(dateString);

            if (parsedDate == null) {
                log.debug("minDate: could not parse date '{}' from field '{}'", dateString, dateFieldName);
                continue;
            }

            if (minDate == null || parsedDate.isBefore(minDate)) {
                minDate = parsedDate;
                minDateString = dateString;
            }
        }

        if (minDate == null) {
            log.debug("minDate: no valid dates found in array '{}'", arrayPath);
            return null;
        }

        // Convert back to DD-MM-YYYY format
        String resultDate = formatToStandardFormat(minDate);
        log.debug("minDate({}, \"{}\"): found earliest date {} (original format: {})", arrayPath, dateFieldName,
                resultDate, minDateString);

        return resultDate;
    }

    /**
     * Format LocalDate to DD-MM-YYYY format.
     */
    private String formatToStandardFormat(LocalDate date) {
        return String.format("%02d-%02d-%04d", date.getDayOfMonth(), date.getMonthValue(), date.getYear());
    }

    @Override
    public String getDescription() {
        return "Finds the earliest date in an array: minDate(arrayField, \"dateFieldName\")";
    }

}
