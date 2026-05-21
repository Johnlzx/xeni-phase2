package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.io.InputStream;
import java.util.*;

/**
 * Utility class for loading and accessing UK Home Office official country and nationality
 * data.
 *
 * Provides strict mapping for: - Country of birth codes (from uk-countries.json) -
 * Nationality codes (from uk-nationalities.json)
 *
 * Data source: UK Home Office immigration application forms
 */
@Slf4j
public final class UkHomeOfficeDataLoader {

    private static final String COUNTRIES_FILE = "/data/uk-countries.json";

    private static final String NATIONALITIES_FILE = "/data/uk-nationalities.json";

    // Country code to country name mapping (for countryOfBirth field)
    private static final Map<String, String> COUNTRY_CODE_TO_NAME = new HashMap<>();

    // Country name to country code mapping (for reverse lookup)
    private static final Map<String, String> COUNTRY_NAME_TO_CODE = new HashMap<>();

    // Nationality code to nationality name mapping (for countryOfNationality field)
    private static final Map<String, String> NATIONALITY_CODE_TO_NAME = new HashMap<>();

    // Nationality name to nationality code mapping (for reverse lookup)
    private static final Map<String, String> NATIONALITY_NAME_TO_CODE = new HashMap<>();

    static {
        loadCountriesData();
        loadNationalitiesData();
    }

    private UkHomeOfficeDataLoader() {
        // Utility class
    }

    /**
     * Load countries data from uk-countries.json
     */
    private static void loadCountriesData() {
        try (InputStream is = UkHomeOfficeDataLoader.class.getResourceAsStream(COUNTRIES_FILE)) {
            if (is == null) {
                log.error("Countries data file not found: {}", COUNTRIES_FILE);
                return;
            }

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(is);
            JsonNode countries = root.get("countries");

            if (countries != null && countries.isObject()) {
                countries.fields().forEachRemaining(entry -> {
                    String code = entry.getKey();
                    String name = entry.getValue().asText();
                    COUNTRY_CODE_TO_NAME.put(code, name);
                    COUNTRY_NAME_TO_CODE.put(name.toLowerCase(Locale.ROOT), code);
                });
                log.info("Loaded {} countries from {}", COUNTRY_CODE_TO_NAME.size(), COUNTRIES_FILE);
            }
        }
        catch (Exception e) {
            log.error("Failed to load countries data from {}: {}", COUNTRIES_FILE, e.getMessage(), e);
        }
    }

    /**
     * Load nationalities data from uk-nationalities.json
     */
    private static void loadNationalitiesData() {
        try (InputStream is = UkHomeOfficeDataLoader.class.getResourceAsStream(NATIONALITIES_FILE)) {
            if (is == null) {
                log.error("Nationalities data file not found: {}", NATIONALITIES_FILE);
                return;
            }

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(is);
            JsonNode nationalities = root.get("nationalities");

            if (nationalities != null && nationalities.isObject()) {
                nationalities.fields().forEachRemaining(entry -> {
                    String code = entry.getKey();
                    String name = entry.getValue().asText();
                    NATIONALITY_CODE_TO_NAME.put(code, name);
                    NATIONALITY_NAME_TO_CODE.put(name.toLowerCase(Locale.ROOT), code);
                });
                log.info("Loaded {} nationalities from {}", NATIONALITY_CODE_TO_NAME.size(), NATIONALITIES_FILE);
            }
        }
        catch (Exception e) {
            log.error("Failed to load nationalities data from {}: {}", NATIONALITIES_FILE, e.getMessage(), e);
        }
    }

    /**
     * Convert country code to country name (for countryOfBirth). Performs strict matching
     * against UK Home Office country list.
     * @param countryCode 3-letter country code (e.g., "CHN", "GBR")
     * @return Country name, or null if not found
     */
    public static String countryCodeToName(String countryCode) {
        if (countryCode == null || countryCode.isBlank()) {
            return null;
        }
        String normalized = countryCode.trim().toUpperCase(Locale.ROOT);
        return COUNTRY_CODE_TO_NAME.get(normalized);
    }

    /**
     * Convert country name to country code (for countryOfBirth). Performs strict matching
     * against UK Home Office country list.
     * @param countryName Country name (case-insensitive)
     * @return Country code, or null if not found
     */
    public static String countryNameToCode(String countryName) {
        if (countryName == null || countryName.isBlank()) {
            return null;
        }
        String normalized = countryName.trim().toLowerCase(Locale.ROOT);
        return COUNTRY_NAME_TO_CODE.get(normalized);
    }

    /**
     * Convert nationality code to nationality name (for countryOfNationality). Performs
     * strict matching against UK Home Office nationality list.
     * @param nationalityCode 3-letter nationality code (e.g., "CHN", "GBR")
     * @return Nationality name, or null if not found
     */
    public static String nationalityCodeToName(String nationalityCode) {
        if (nationalityCode == null || nationalityCode.isBlank()) {
            return null;
        }
        String normalized = nationalityCode.trim().toUpperCase(Locale.ROOT);
        return NATIONALITY_CODE_TO_NAME.get(normalized);
    }

    /**
     * Convert nationality name to nationality code (for countryOfNationality). Performs
     * strict matching against UK Home Office nationality list.
     * @param nationalityName Nationality name (case-insensitive)
     * @return Nationality code, or null if not found
     */
    public static String nationalityNameToCode(String nationalityName) {
        if (nationalityName == null || nationalityName.isBlank()) {
            return null;
        }
        String normalized = nationalityName.trim().toLowerCase(Locale.ROOT);
        return NATIONALITY_NAME_TO_CODE.get(normalized);
    }

    /**
     * Normalize country of birth value. First tries strict matching against UK Home
     * Office country list. If OCR text doesn't match, uses MRZ country code as fallback.
     * @param ocrText OCR extracted text value
     * @param mrzCode MRZ country code (fallback)
     * @return Normalized country name, or null if neither matches
     */
    public static String normalizeCountryOfBirth(String ocrText, String mrzCode) {
        // Try 1: Strict match against OCR text (might be country name or code)
        if (ocrText != null && !ocrText.isBlank()) {
            String trimmed = ocrText.trim();

            // Check if it's a country code
            if (isAlpha3Code(trimmed)) {
                String name = countryCodeToName(trimmed);
                if (name != null) {
                    log.debug("Matched countryOfBirth from OCR code: {} -> {}", trimmed, name);
                    return name;
                }
            }

            // Check if it's a country name
            String code = countryNameToCode(trimmed);
            if (code != null) {
                String name = COUNTRY_CODE_TO_NAME.get(code);
                log.debug("Matched countryOfBirth from OCR name: {} -> {}", trimmed, name);
                return name;
            }
        }

        // Try 2: Fallback to MRZ country code
        if (mrzCode != null && !mrzCode.isBlank()) {
            String name = countryCodeToName(mrzCode);
            if (name != null) {
                log.debug("Matched countryOfBirth from MRZ code: {} -> {}", mrzCode, name);
                return name;
            }
        }

        log.warn("Could not normalize countryOfBirth: ocrText='{}', mrzCode='{}'", ocrText, mrzCode);
        return null;
    }

    /**
     * Normalize country of nationality value. First tries strict matching against UK Home
     * Office nationality list. If OCR text doesn't match, uses MRZ nationality code as
     * fallback.
     * @param ocrText OCR extracted text value
     * @param mrzCode MRZ nationality code (fallback)
     * @return Normalized nationality name, or null if neither matches
     */
    public static String normalizeCountryOfNationality(String ocrText, String mrzCode) {
        // Try 1: Strict match against OCR text (might be nationality name or code)
        if (ocrText != null && !ocrText.isBlank()) {
            String trimmed = ocrText.trim();

            // Check if it's a nationality code
            if (isAlpha3Code(trimmed)) {
                String name = nationalityCodeToName(trimmed);
                if (name != null) {
                    log.debug("Matched countryOfNationality from OCR code: {} -> {}", trimmed, name);
                    return name;
                }
            }

            // Check if it's a nationality name
            String code = nationalityNameToCode(trimmed);
            if (code != null) {
                String name = NATIONALITY_CODE_TO_NAME.get(code);
                log.debug("Matched countryOfNationality from OCR name: {} -> {}", trimmed, name);
                return name;
            }
        }

        // Try 2: Fallback to MRZ nationality code
        if (mrzCode != null && !mrzCode.isBlank()) {
            String name = nationalityCodeToName(mrzCode);
            if (name != null) {
                log.debug("Matched countryOfNationality from MRZ code: {} -> {}", mrzCode, name);
                return name;
            }
        }

        log.warn("Could not normalize countryOfNationality: ocrText='{}', mrzCode='{}'", ocrText, mrzCode);
        return null;
    }

    /**
     * Check if a string looks like a 3-letter code.
     */
    private static boolean isAlpha3Code(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String trimmed = value.trim().toUpperCase(Locale.ROOT);
        return trimmed.length() == 3 && trimmed.matches("^[A-Z]{3}$");
    }

    /**
     * Get all supported country codes.
     */
    public static Set<String> getSupportedCountryCodes() {
        return Collections.unmodifiableSet(COUNTRY_CODE_TO_NAME.keySet());
    }

    /**
     * Get all supported nationality codes.
     */
    public static Set<String> getSupportedNationalityCodes() {
        return Collections.unmodifiableSet(NATIONALITY_CODE_TO_NAME.keySet());
    }

}
