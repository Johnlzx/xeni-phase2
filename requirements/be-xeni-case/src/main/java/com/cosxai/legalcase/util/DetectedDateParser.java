package com.cosxai.legalcase.util;

import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Utility for parsing detected dates from LLM classification results.
 *
 * Handles multiple date formats that may appear in document analysis: - ISO formats:
 * "2025-01-15", "2025-01" - UK formats: "15/01/2025", "01/2025" - Natural language:
 * "January 2025", "Jan 2025", "15 January 2025"
 *
 * Returns a normalized YearMonth for consistent comparison and sorting.
 */
@Slf4j
public final class DetectedDateParser {

    private DetectedDateParser() {
        // Utility class
    }

    // Natural language month patterns (case-insensitive)
    private static final DateTimeFormatter MONTH_YEAR_NATURAL = new DateTimeFormatterBuilder().parseCaseInsensitive()
        .appendPattern("MMMM yyyy")
        .toFormatter(Locale.ENGLISH);

    private static final DateTimeFormatter MONTH_YEAR_NATURAL_SHORT = new DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("MMM yyyy")
        .toFormatter(Locale.ENGLISH);

    private static final DateTimeFormatter DAY_MONTH_YEAR_NATURAL = new DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("d MMMM yyyy")
        .toFormatter(Locale.ENGLISH);

    private static final DateTimeFormatter DAY_MONTH_YEAR_NATURAL_SHORT = new DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("d MMM yyyy")
        .toFormatter(Locale.ENGLISH);

    // ISO and numeric patterns
    private static final List<DateTimeFormatter> YEAR_MONTH_FORMATTERS = List.of(DateTimeFormatter.ofPattern("yyyy-MM"), // ISO:
                                                                                                                         // 2025-01
            DateTimeFormatter.ofPattern("yyyy/MM"), // 2025/01
            DateTimeFormatter.ofPattern("MM-yyyy"), // UK: 01-2025
            DateTimeFormatter.ofPattern("MM/yyyy"), // UK: 01/2025
            DateTimeFormatter.ofPattern("M/yyyy"), // 1/2025
            DateTimeFormatter.ofPattern("M-yyyy") // 1-2025
    );

    private static final List<DateTimeFormatter> FULL_DATE_FORMATTERS = List.of(DateTimeFormatter.ISO_LOCAL_DATE, // 2025-01-15
            DateTimeFormatter.ofPattern("dd/MM/yyyy"), // UK: 15/01/2025
            DateTimeFormatter.ofPattern("d/MM/yyyy"), // 5/01/2025
            DateTimeFormatter.ofPattern("dd-MM-yyyy"), // 15-01-2025
            DateTimeFormatter.ofPattern("d-MM-yyyy"), // 5-01-2025
            DateTimeFormatter.ofPattern("yyyy/MM/dd") // 2025/01/15
    );

    /**
     * Parse a detected date string to YearMonth for comparison/sorting.
     * @param dateString Raw date string from LLM classification (e.g., "2025-01",
     * "January 2025")
     * @return Optional containing YearMonth if parsing succeeds, empty otherwise
     */
    public static Optional<YearMonth> parseToYearMonth(String dateString) {
        if (dateString == null || dateString.isBlank()) {
            return Optional.empty();
        }

        String normalized = dateString.trim();

        // Try natural language formats first (most likely from LLM)
        Optional<YearMonth> result = tryParseNaturalLanguage(normalized);
        if (result.isPresent()) {
            return result;
        }

        // Try year-month formats
        result = tryParseYearMonth(normalized);
        if (result.isPresent()) {
            return result;
        }

        // Try full date formats
        result = tryParseFullDate(normalized);
        if (result.isPresent()) {
            return result;
        }

        log.debug("Could not parse detected date: '{}'", dateString);
        return Optional.empty();
    }

    private static Optional<YearMonth> tryParseNaturalLanguage(String dateString) {
        // Try "January 2025" format
        try {
            return Optional.of(YearMonth.parse(dateString, MONTH_YEAR_NATURAL));
        }
        catch (DateTimeParseException ignored) {
        }

        // Try "Jan 2025" format
        try {
            return Optional.of(YearMonth.parse(dateString, MONTH_YEAR_NATURAL_SHORT));
        }
        catch (DateTimeParseException ignored) {
        }

        // Try "15 January 2025" format
        try {
            LocalDate date = LocalDate.parse(dateString, DAY_MONTH_YEAR_NATURAL);
            return Optional.of(YearMonth.from(date));
        }
        catch (DateTimeParseException ignored) {
        }

        // Try "15 Jan 2025" format
        try {
            LocalDate date = LocalDate.parse(dateString, DAY_MONTH_YEAR_NATURAL_SHORT);
            return Optional.of(YearMonth.from(date));
        }
        catch (DateTimeParseException ignored) {
        }

        return Optional.empty();
    }

    private static Optional<YearMonth> tryParseYearMonth(String dateString) {
        for (DateTimeFormatter formatter : YEAR_MONTH_FORMATTERS) {
            try {
                return Optional.of(YearMonth.parse(dateString, formatter));
            }
            catch (DateTimeParseException ignored) {
            }
        }
        return Optional.empty();
    }

    private static Optional<YearMonth> tryParseFullDate(String dateString) {
        for (DateTimeFormatter formatter : FULL_DATE_FORMATTERS) {
            try {
                LocalDate date = LocalDate.parse(dateString, formatter);
                return Optional.of(YearMonth.from(date));
            }
            catch (DateTimeParseException ignored) {
            }
        }
        return Optional.empty();
    }

    /**
     * Create a comparator key from a detected date string. Returns a sortable long value
     * (YYYYMM format) or Long.MAX_VALUE if unparseable.
     *
     * This is useful for sorting where unparseable dates should go to the end.
     * @param dateString Raw date string
     * @return Sortable long value (e.g., 202501 for January 2025)
     */
    public static long toSortableValue(String dateString) {
        return parseToYearMonth(dateString).map(ym -> ym.getYear() * 100L + ym.getMonthValue()).orElse(Long.MAX_VALUE);
    }

}
