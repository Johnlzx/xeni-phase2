package com.cosxai.legalcase.util;

import lombok.extern.slf4j.Slf4j;

import java.util.Locale;
import java.util.Map;

/**
 * Utility class for extracting and deriving passport-related data.
 *
 * Provides methods to derive: - Country of nationality (country name format per UK PCGN
 * list) - Nationality (demonym format per UK CH_Nationality_List) - Country of birth -
 * Sex
 *
 * Uses MrzUtils for MRZ parsing and CountryCodeUtils for code conversions.
 */
@Slf4j
public final class PassportDataExtractor {

    private PassportDataExtractor() {
        // Utility class
    }

    /**
     * Derive country of nationality from passport data. Uses UK PCGN short-form country
     * names (e.g., "China" NOT "People's Republic of China"). UK passports use special
     * nationality type format (GBR -> British Citizen).
     * @param extracted Full extracted data map
     * @param passport Passport data map
     * @return Country of nationality in UK PCGN short-form, or null if not derivable
     */
    public static String deriveCountryOfNationality(Map<String, Object> extracted, Map<String, Object> passport) {
        // Try 1: Look for existing countryOfNationality field and normalize it
        String existing = findStringByKeys(extracted, "countryOfNationality");
        if (existing != null && !CountryCodeUtils.isAlpha3Code(existing)) {
            // Normalize to UK PCGN short-form (e.g., "People's Republic of China" ->
            // "China")
            String normalized = CountryCodeUtils.normalizeToUkPcgnShortForm(existing);
            if (normalized != null) {
                log.debug("Normalized countryOfNationality: '{}' -> '{}'", existing, normalized);
                return normalized;
            }
            return existing;
        }

        // Try 2: From MRZ nationality code
        String mrzNationality = MrzUtils.parseNationalityCodeFromExtracted(extracted);
        if (mrzNationality != null) {
            String result = CountryCodeUtils.alpha3ToUkVisaNationality(mrzNationality);
            if (result != null) {
                log.debug("Derived countryOfNationality from MRZ: {} -> {}", mrzNationality, result);
                return result;
            }
        }

        // Try 3: From passport issuingCountryCode
        if (passport != null) {
            String issuingCountryCode = JsonParsingUtils.getStringValue(passport, "issuingCountryCode");
            if (issuingCountryCode != null) {
                String result = CountryCodeUtils.alpha3ToUkVisaNationality(issuingCountryCode);
                if (result != null) {
                    log.debug("Derived countryOfNationality from issuingCountryCode: {} -> {}", issuingCountryCode,
                            result);
                    return result;
                }
            }
        }

        return null;
    }

    /**
     * Derive nationality in demonym/adjective form per UK CH_Nationality_List. Uses
     * demonym format (e.g., CHN -> Chinese, GBR -> British, USA -> American).
     * @param extracted Full extracted data map
     * @param passport Passport data map
     * @return Nationality in demonym form, or null if not derivable
     */
    public static String deriveNationality(Map<String, Object> extracted, Map<String, Object> passport) {
        // Try 1: From MRZ nationality code
        String mrzNationality = MrzUtils.parseNationalityCodeFromExtracted(extracted);
        if (mrzNationality != null) {
            String demonym = CountryCodeUtils.alpha3ToDemonym(mrzNationality);
            if (demonym != null) {
                log.debug("Derived nationality (demonym) from MRZ: {} -> {}", mrzNationality, demonym);
                return demonym;
            }
        }

        // Try 2: From passport issuingCountryCode
        if (passport != null) {
            String issuingCountryCode = JsonParsingUtils.getStringValue(passport, "issuingCountryCode");
            if (issuingCountryCode != null) {
                String demonym = CountryCodeUtils.alpha3ToDemonym(issuingCountryCode);
                if (demonym != null) {
                    log.debug("Derived nationality (demonym) from issuingCountryCode: {} -> {}", issuingCountryCode,
                            demonym);
                    return demonym;
                }
            }
        }

        return null;
    }

    /**
     * Derive country of birth from passport data. Uses full country name format (e.g.,
     * CHN -> China, GBR -> United Kingdom).
     * @param extracted Full extracted data map
     * @param passport Passport data map
     * @return Country of birth, or null if not derivable
     */
    public static String deriveCountryOfBirth(Map<String, Object> extracted, Map<String, Object> passport) {
        // Try 1: From MRZ nationality code (assume birth country matches nationality)
        String mrzNationality = MrzUtils.parseNationalityCodeFromExtracted(extracted);
        if (mrzNationality != null) {
            String countryName = CountryCodeUtils.alpha3ToCountryName(mrzNationality);
            if (countryName != null) {
                log.debug("Derived countryOfBirth from MRZ nationality: {} -> {}", mrzNationality, countryName);
                return countryName;
            }
        }

        // Try 2: From passport issuingCountry
        if (passport != null) {
            String issuingCountry = JsonParsingUtils.getStringValue(passport, "issuingCountry");
            String issuingCountryCode = JsonParsingUtils.getStringValue(passport, "issuingCountryCode");

            if (issuingCountry != null && !issuingCountry.isBlank()) {
                // Check if issuingCountryCode matches MRZ nationality
                if (issuingCountryCode != null && issuingCountryCode.equalsIgnoreCase(mrzNationality)) {
                    log.debug("Derived countryOfBirth from issuingCountry (matches nationality): {}", issuingCountry);
                    return CountryCodeUtils.normalizeNationality(issuingCountry);
                }
            }

            // Try issuingCountryCode conversion
            if (issuingCountryCode != null) {
                String countryName = CountryCodeUtils.alpha3ToCountryName(issuingCountryCode);
                if (countryName != null
                        && (mrzNationality == null || issuingCountryCode.equalsIgnoreCase(mrzNationality))) {
                    log.debug("Derived countryOfBirth from issuingCountryCode: {} -> {}", issuingCountryCode,
                            countryName);
                    return countryName;
                }
            }
        }

        // Try 3: Look for nationality fields in extracted data
        String nationality = findStringByKeys(extracted, "countryOfNationality", "nationality");
        if (nationality != null) {
            String normalized = CountryCodeUtils.normalizeNationality(nationality);
            log.debug("Derived countryOfBirth from nationality field: {}", normalized);
            return normalized;
        }

        return null;
    }

    /**
     * Derive sex from MRZ data.
     * @param mrzData MRZ data map containing line1 and line2
     * @return "Male", "Female", or null
     */
    public static String deriveSex(Map<String, Object> mrzData) {
        return MrzUtils.parseSex(mrzData);
    }

    /**
     * Derive date of birth from MRZ data.
     * @param mrzData MRZ data map
     * @return Date in DD-MM-YYYY format, or null
     */
    public static String deriveDateOfBirth(Map<String, Object> mrzData) {
        return MrzUtils.parseDateOfBirth(mrzData);
    }

    /**
     * Derive name from MRZ data.
     * @param extractedData Extracted data map containing MRZ
     * @return String array [surname, givenNames], or null
     */
    public static String[] deriveName(Map<String, Object> extractedData) {
        return MrzUtils.parseName(extractedData);
    }

    // === Private helper methods ===

    /**
     * Find first non-blank string value by trying multiple keys.
     */
    @SuppressWarnings("unchecked")
    private static String findStringByKeys(Map<String, Object> data, String... keys) {
        if (data == null) {
            return null;
        }

        for (String key : keys) {
            String value = findStringRecursive(data, key);
            if (value != null && !value.isBlank()) {
                return normalizeWhitespace(value);
            }
        }

        return null;
    }

    @SuppressWarnings("unchecked")
    private static String findStringRecursive(Object obj, String key) {
        if (obj == null) {
            return null;
        }

        if (obj instanceof Map<?, ?> map) {
            // Try direct match
            Object value = findCaseInsensitive(map, key);
            if (value instanceof String s && !s.isBlank()) {
                return s;
            }

            // Recurse into nested maps
            for (Object v : map.values()) {
                String result = findStringRecursive(v, key);
                if (result != null && !result.isBlank()) {
                    return result;
                }
            }
        }

        return null;
    }

    private static Object findCaseInsensitive(Map<?, ?> map, String key) {
        if (map == null || key == null) {
            return null;
        }
        Object value = map.get(key);
        if (value != null) {
            return value;
        }
        String lowerKey = key.toLowerCase(Locale.ROOT);
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() instanceof String k && k.toLowerCase(Locale.ROOT).equals(lowerKey)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String normalizeWhitespace(String s) {
        if (s == null) {
            return null;
        }
        return s.replaceAll("\\s+", " ").trim();
    }

}
