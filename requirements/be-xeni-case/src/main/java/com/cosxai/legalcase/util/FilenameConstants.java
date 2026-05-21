package com.cosxai.legalcase.util;

/**
 * Constants for filename validation used across DTOs and services.
 */
public final class FilenameConstants {

    private FilenameConstants() {
        // Utility class
    }

    /**
     * Maximum allowed filename length.
     */
    public static final int MAX_FILENAME_LENGTH = 255;

    /**
     * Regex pattern string for merged document filenames (used in @Pattern annotations).
     * Allows alphanumeric characters with single separators (space, _ or -) and must end
     * with .pdf (case-insensitive).
     */
    public static final String MERGED_FILENAME_REGEX = "(?i)^[a-z0-9](?:[a-z0-9]|[ _-](?=[a-z0-9]))*\\.pdf$";

    /**
     * Validation error message for invalid merged document filenames.
     */
    public static final String MERGED_FILENAME_MESSAGE = "Filename must end with .pdf (case-insensitive), "
            + "use letters/numbers with single separators (space, _ or -), "
            + "contain no extra dots, and not start or end with a separator";

}
