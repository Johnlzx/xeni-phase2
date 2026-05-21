package com.cosxai.legalcase.util.expression;

import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Utility class for date parsing and duration calculations.
 *
 * Supports multiple date formats and provides methods to calculate durations from dates
 * to now.
 */
@Slf4j
public final class DateCalculationHelper {

    private DateCalculationHelper() {
        // Utility class, prevent instantiation
    }

    // Supported date formats for parsing (order matters - more specific first)
    private static final List<DateTimeFormatter> MONTH_YEAR_FORMATTERS = List.of(DateTimeFormatter.ofPattern("MM-yyyy"),
            DateTimeFormatter.ofPattern("M-yyyy"), DateTimeFormatter.ofPattern("MM/yyyy"),
            DateTimeFormatter.ofPattern("M/yyyy"), DateTimeFormatter.ofPattern("yyyy-MM"),
            DateTimeFormatter.ofPattern("yyyy/MM"));

    private static final List<DateTimeFormatter> FULL_DATE_FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("dd-MM-yyyy"), DateTimeFormatter.ofPattern("d-MM-yyyy"),
            DateTimeFormatter.ofPattern("d-M-yyyy"), DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("d/MM/yyyy"), DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"), DateTimeFormatter.ofPattern("yyyy/MM/dd"));

    /**
     * Parse various date formats to YearMonth.
     * @param dateString the date string to parse
     * @return the parsed YearMonth, or null if parsing fails
     */
    public static YearMonth parseToYearMonth(String dateString) {
        if (dateString == null || dateString.isBlank()) {
            return null;
        }

        String normalized = dateString.trim();

        // Try month-year formats first (e.g., "09/2019", "09-2019")
        for (DateTimeFormatter formatter : MONTH_YEAR_FORMATTERS) {
            try {
                return YearMonth.parse(normalized, formatter);
            }
            catch (DateTimeParseException e) {
                // Try next format
            }
        }

        // Try full date formats (e.g., "01/09/2019", "01-09-2019")
        for (DateTimeFormatter formatter : FULL_DATE_FORMATTERS) {
            try {
                LocalDate date = LocalDate.parse(normalized, formatter);
                return YearMonth.from(date);
            }
            catch (DateTimeParseException e) {
                // Try next format
            }
        }

        log.debug("Could not parse date string '{}' with any supported format", dateString);
        return null;
    }

    /**
     * Calculate duration from a date field to now, returning years and months.
     * @param dateString the date string
     * @return a map with "years" and "months" keys, or null if parsing fails
     */
    public static Map<String, Object> calculateDuration(String dateString) {
        YearMonth startDate = parseToYearMonth(dateString);

        if (startDate == null) {
            log.debug("Could not parse date '{}'", dateString);
            return null;
        }

        YearMonth now = YearMonth.now();

        // Calculate difference
        long totalMonths = ChronoUnit.MONTHS.between(startDate, now);
        if (totalMonths < 0) {
            totalMonths = 0; // Future date, return 0 duration
        }

        int years = (int) (totalMonths / 12);
        int months = (int) (totalMonths % 12);

        Map<String, Object> duration = new LinkedHashMap<>();
        duration.put("years", years);
        duration.put("months", months);

        log.debug("Calculated duration from '{}': {} years, {} months", dateString, years, months);
        return duration;
    }

    /**
     * Parse a date string to LocalDate using full date formats.
     * @param dateString the date string to parse
     * @return the parsed LocalDate, or null if parsing fails
     */
    public static LocalDate parseToLocalDate(String dateString) {
        if (dateString == null || dateString.isBlank()) {
            return null;
        }

        String normalized = dateString.trim();

        for (DateTimeFormatter formatter : FULL_DATE_FORMATTERS) {
            try {
                return LocalDate.parse(normalized, formatter);
            }
            catch (DateTimeParseException e) {
                // Try next format
            }
        }

        log.debug("Could not parse date string '{}' with any supported format", dateString);
        return null;
    }

    /**
     * Calculate travel duration between two dates, returning VisitDuration format.
     *
     * <p>
     * Returns a map with "unit" and "value" keys compatible with VisitDuration schema:
     * <ul>
     * <li>If duration &lt;= 31 days: returns unit="Days" with exact day count</li>
     * <li>If duration &gt; 31 and &lt;= 90 days: returns unit="Weeks" with rounded week
     * count</li>
     * <li>If duration &gt; 90 days: returns unit="Months" with rounded month count</li>
     * </ul>
     * @param entryDateString the entry date string
     * @param leaveDateString the leave date string
     * @return a map with "unit" and "value" keys, or null if parsing fails
     */
    public static Map<String, Object> calculateTravelDuration(String entryDateString, String leaveDateString) {
        LocalDate entryDate = parseToLocalDate(entryDateString);
        LocalDate leaveDate = parseToLocalDate(leaveDateString);

        if (entryDate == null || leaveDate == null) {
            log.debug("Could not parse dates: entryDate='{}', leaveDate='{}'", entryDateString, leaveDateString);
            return null;
        }

        // Calculate days between dates (inclusive of both dates)
        long daysBetween = ChronoUnit.DAYS.between(entryDate, leaveDate) + 1;

        if (daysBetween < 1) {
            log.warn("Invalid date range: entryDate='{}' is after leaveDate='{}'", entryDateString, leaveDateString);
            daysBetween = 1; // Minimum 1 day
        }

        Map<String, Object> duration = new LinkedHashMap<>();

        if (daysBetween <= 31) {
            // Use days for short trips
            duration.put("unit", "Days");
            duration.put("value", (int) daysBetween);
        }
        else if (daysBetween <= 90) {
            // Use weeks for medium trips (round to nearest week)
            int weeks = (int) Math.round(daysBetween / 7.0);
            duration.put("unit", "Weeks");
            duration.put("value", Math.max(1, weeks));
        }
        else {
            // Use months for long trips (round to nearest month)
            int months = (int) Math.round(daysBetween / 30.0);
            duration.put("unit", "Months");
            duration.put("value", Math.max(1, months));
        }

        log.debug("Calculated travel duration from '{}' to '{}': {} {} ({} days total)", entryDateString,
                leaveDateString, duration.get("value"), duration.get("unit"), daysBetween);

        return duration;
    }

}
