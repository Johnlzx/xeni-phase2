package com.cosxai.legalcase.util;

import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Utility class for parsing Machine Readable Zone (MRZ) data from travel documents.
 *
 * Supports TD3 format (passport): - Line 1: Document type, issuing country, name
 * (surname<<given names) - Line 2: Passport number, nationality, DOB, sex, expiry date,
 * personal number, check digits
 *
 * TD3 Line 2 positions (0-based): - 0-8: Passport number - 9: Check digit - 10-12:
 * Nationality (ISO 3166-1 alpha-3) - 13-18: Date of birth (YYMMDD) - 19: Check digit -
 * 20: Sex (M/F/<) - 21-26: Expiry date (YYMMDD) - 27: Check digit - 28-41: Personal
 * number - 42: Check digit - 43: Overall check digit
 */
@Slf4j
public final class MrzUtils {

    private MrzUtils() {
        // Utility class
    }

    /**
     * Extract nationality code (ISO 3166-1 alpha-3) from MRZ data. TD3 Line 2 positions
     * 10-12.
     * @param mrzData Map containing MRZ data with "line1" and "line2" keys
     * @return Alpha-3 nationality code (e.g., "CHN", "GBR"), or null if not found
     */
    public static String parseNationalityCode(Map<String, Object> mrzData) {
        String line2 = getLine2(mrzData);
        if (line2 == null || line2.length() < 13) {
            return null;
        }

        String code = line2.substring(10, 13).replace('<', ' ').trim().toUpperCase(Locale.ROOT);
        return code.isEmpty() ? null : code;
    }

    /**
     * Extract nationality code from extracted data map that may contain nested MRZ.
     * Checks both direct "mrz" key and nested "identityDocuments.passport.mrz" path.
     * @param extractedData Map that may contain "mrz" key with MRZ data
     * @return Alpha-3 nationality code, or null if not found
     */
    public static String parseNationalityCodeFromExtracted(Map<String, Object> extractedData) {
        Map<String, Object> mrzData = findMrzData(extractedData);
        if (mrzData == null) {
            return null;
        }

        String line2 = getStringValue(mrzData, "line2");
        if (line2 == null || line2.length() < 13) {
            return null;
        }

        String raw = line2.trim().toUpperCase(Locale.ROOT);
        String code = raw.substring(10, 13).replace('<', ' ').trim();
        return code.isEmpty() ? null : code;
    }

    /**
     * Extract sex from MRZ Line 2 position 20.
     * @param mrzData Map containing MRZ data
     * @return "Male", "Female", or null
     */
    public static String parseSex(Map<String, Object> mrzData) {
        String line2 = getLine2(mrzData);
        if (line2 == null || line2.length() < 21) {
            return null;
        }

        char sexCode = line2.charAt(20);
        return switch (sexCode) {
            case 'M' -> "Male";
            case 'F' -> "Female";
            default -> null;
        };
    }

    /**
     * Extract date of birth from MRZ (positions 13-18 of Line 2).
     * @param mrzData Map containing MRZ data
     * @return Date in DD-MM-YYYY format, or null
     */
    public static String parseDateOfBirth(Map<String, Object> mrzData) {
        return parseDate(mrzData, 13, 19);
    }

    /**
     * Extract expiry date from MRZ (positions 21-26 of Line 2).
     * @param mrzData Map containing MRZ data
     * @return Date in DD-MM-YYYY format, or null
     */
    public static String parseExpiryDate(Map<String, Object> mrzData) {
        return parseDate(mrzData, 21, 27);
    }

    /**
     * Extract date from MRZ by type.
     * @param mrzData Map containing MRZ data
     * @param dateType "dob" for date of birth, "expiry" for expiry date
     * @return Date in DD-MM-YYYY format, or null
     */
    public static String parseDate(Map<String, Object> mrzData, String dateType) {
        return switch (dateType) {
            case "dob" -> parseDateOfBirth(mrzData);
            case "expiry" -> parseExpiryDate(mrzData);
            case "issue" -> null; // Issue date not in standard TD3 MRZ
            default -> null;
        };
    }

    /**
     * Extract name (surname and given names) from MRZ Line 1. Checks both direct "mrz"
     * key and nested "identityDocuments.passport.mrz" path.
     * @param extractedData Map that may contain "mrz" key with MRZ data
     * @return String array [surname, givenNames], or null if not found
     */
    public static String[] parseName(Map<String, Object> extractedData) {
        Map<String, Object> mrzData = findMrzData(extractedData);
        if (mrzData == null) {
            return null;
        }

        String line1 = getStringValue(mrzData, "line1");
        if (line1 == null || line1.isBlank()) {
            return null;
        }

        String raw = line1.trim().toUpperCase(Locale.ROOT);
        int sep = raw.indexOf("<<");
        if (sep < 0) {
            return null;
        }

        // TD3 passport name section starts after 5 chars: P< + issuing country (3)
        int start = Math.min(5, raw.length());
        if (start >= sep) {
            start = 0; // Be defensive if format is non-standard
        }

        String surnameToken = raw.substring(start, sep);
        String givenSection = raw.substring(Math.min(sep + 2, raw.length()));

        String surname = normalizeWhitespace(surnameToken.replace('<', ' '));
        String given = normalizeWhitespace(givenSection.replace('<', ' '));

        if ((surname != null && !surname.isBlank()) || (given != null && !given.isBlank())) {
            return new String[] { surname, given };
        }
        return null;
    }

    // === Private helper methods ===

    /**
     * Find MRZ data from extracted data map. Checks both direct "mrz" key and nested
     * "identityDocuments.passport.mrz" path.
     * @param extractedData Map that may contain MRZ data
     * @return MRZ data map, or null if not found
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> findMrzData(Map<String, Object> extractedData) {
        if (extractedData == null) {
            return null;
        }

        // Try 1: Direct "mrz" key
        Object directMrz = findCaseInsensitive(extractedData, "mrz");
        if (directMrz instanceof Map) {
            return (Map<String, Object>) directMrz;
        }

        // Try 2: identityDocuments.passport.mrz path
        Object identityDocs = extractedData.get("identityDocuments");
        if (identityDocs instanceof Map) {
            Object passport = ((Map<?, ?>) identityDocs).get("passport");
            if (passport instanceof Map) {
                Object passportMrz = findCaseInsensitive((Map<?, ?>) passport, "mrz");
                if (passportMrz instanceof Map) {
                    return (Map<String, Object>) passportMrz;
                }
            }
        }

        return null;
    }

    private static String parseDate(Map<String, Object> mrzData, int startPos, int requiredLength) {
        String line2 = getLine2(mrzData);
        if (line2 == null || line2.length() < requiredLength) {
            return null;
        }

        String yymmdd = line2.substring(startPos, startPos + 6);
        return convertMrzDateToStandard(yymmdd);
    }

    /**
     * Convert MRZ date format (YYMMDD) to standard format (DD-MM-YYYY).
     */
    private static String convertMrzDateToStandard(String yymmdd) {
        if (yymmdd == null || yymmdd.length() != 6) {
            return null;
        }

        try {
            // Remove any filler characters
            String cleaned = yymmdd.replace("<", "0").replaceAll("\\D", "");
            if (cleaned.length() != 6) {
                return null;
            }

            int yy = Integer.parseInt(cleaned.substring(0, 2));
            String mm = cleaned.substring(2, 4);
            String dd = cleaned.substring(4, 6);

            // Determine century: YY > 50 means 19xx, else 20xx
            int year = yy > 50 ? 1900 + yy : 2000 + yy;

            return String.format("%s-%s-%d", dd, mm, year);
        }
        catch (NumberFormatException e) {
            log.debug("Failed to parse MRZ date '{}': {}", yymmdd, e.getMessage());
            return null;
        }
    }

    private static String getLine2(Map<String, Object> mrzData) {
        if (mrzData == null) {
            return null;
        }
        String line2 = getStringValue(mrzData, "line2");
        return (line2 != null) ? line2.trim().toUpperCase(Locale.ROOT) : null;
    }

    private static String getStringValue(Map<?, ?> map, String key) {
        Object value = findCaseInsensitive(map, key);
        return (value instanceof String s) ? s : null;
    }

    private static Object findCaseInsensitive(Map<?, ?> map, String key) {
        if (map == null || key == null) {
            return null;
        }
        // Try exact match first
        Object value = map.get(key);
        if (value != null) {
            return value;
        }
        // Try case-insensitive match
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

    /**
     * Extract and correct MRZ data from nested passport structure. Looks for MRZ in
     * common locations: - Direct "mrz" key - identityDocuments.passport.mrz
     * @param extracted The extracted data map that may contain MRZ
     * @return Corrected extracted data with MRZ corrections applied
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> correctMrzInExtractedData(Map<String, Object> extracted) {
        if (extracted == null) {
            return null;
        }

        Map<String, Object> result = new HashMap<>(extracted);

        // Try direct MRZ
        Object directMrz = findCaseInsensitive(result, "mrz");
        if (directMrz instanceof Map) {
            Map<String, Object> correctedMrz = MrzCorrector.correctMrzData((Map<String, Object>) directMrz);
            if (correctedMrz != null && Boolean.TRUE.equals(correctedMrz.get("_mrz_corrected"))) {
                result.put("mrz", correctedMrz);
                log.info("Applied MRZ correction to direct mrz field");
            }
        }

        // Try identityDocuments.passport.mrz path
        Object identityDocs = result.get("identityDocuments");
        if (identityDocs instanceof Map) {
            Map<String, Object> idDocsMap = new HashMap<>((Map<String, Object>) identityDocs);
            Object passport = idDocsMap.get("passport");

            if (passport instanceof Map) {
                Map<String, Object> passportMap = new HashMap<>((Map<String, Object>) passport);
                Object passportMrz = findCaseInsensitive(passportMap, "mrz");

                if (passportMrz instanceof Map) {
                    Map<String, Object> correctedMrz = MrzCorrector.correctMrzData((Map<String, Object>) passportMrz);
                    if (correctedMrz != null && Boolean.TRUE.equals(correctedMrz.get("_mrz_corrected"))) {
                        passportMap.put("mrz", correctedMrz);
                        idDocsMap.put("passport", passportMap);
                        result.put("identityDocuments", idDocsMap);
                        log.info("Applied MRZ correction to identityDocuments.passport.mrz");
                    }
                }
            }
        }

        return result;
    }

}
