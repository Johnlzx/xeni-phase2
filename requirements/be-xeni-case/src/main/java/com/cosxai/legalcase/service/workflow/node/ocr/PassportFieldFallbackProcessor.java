package com.cosxai.legalcase.service.workflow.node.ocr;

import com.cosxai.legalcase.util.DataCleaningUtils;
import com.cosxai.legalcase.util.JsonParsingUtils;
import com.cosxai.legalcase.util.MrzUtils;
import com.cosxai.legalcase.util.UkHomeOfficeDataLoader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Processes passport OCR data to ensure critical fields are populated. Applies fallback
 * extraction logic using MRZ data and field derivation.
 *
 * Critical fields for case creation: - personalDetails.countryOfBirth -
 * personalDetails.placeOfBirth - identityDocuments.passport.issueDate -
 * identityDocuments.passport.expiryDate - personalDetails.dateOfBirth
 */
@Slf4j
@Component
public class PassportFieldFallbackProcessor {

    /**
     * Ensure critical passport fields are populated using fallback extraction logic.
     *
     * Processing steps: 1. Apply MRZ correction (fix '<' filler character count, validate
     * check digits) 2. Derive missing fields from corrected MRZ data
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> ensureCriticalFields(Map<String, Object> extracted) {
        if (extracted == null) {
            return extracted;
        }

        // Step 1: Apply MRZ correction to fix LLM OCR errors
        Map<String, Object> result = MrzUtils.correctMrzInExtractedData(extracted);
        if (result == null) {
            result = new HashMap<>(extracted);
        }

        // Get or create personalDetails section
        Map<String, Object> personalDetails = getOrCreateNestedMap(result, "personalDetails");

        // Get or create identityDocuments section (must be mutable)
        Map<String, Object> identityDocs = getOrCreateNestedMap(result, "identityDocuments");

        // Get or create passport section (must be mutable)
        Map<String, Object> passport = getOrCreateNestedMap(identityDocs, "passport");

        // Get or create MRZ data for fallback (must be mutable for potential updates)
        Map<String, Object> mrz = JsonParsingUtils.castToMap(passport.get("mrz"));
        if (mrz == null) {
            mrz = new HashMap<>();
        }

        // Apply all fallbacks
        applyCountryOfBirthFallback(personalDetails, extracted);
        applyPlaceOfBirthFallback(personalDetails);
        applyPassportDateFallbacks(passport, mrz);
        applyDateOfBirthFallback(personalDetails, mrz);
        applySexFallback(personalDetails, mrz);
        applyNationalityFallbacks(personalDetails, extracted);
        applyNameFallbacks(personalDetails, extracted);

        // Update the result maps (all maps are now mutable)
        result.put("personalDetails", personalDetails);
        identityDocs.put("passport", passport);
        result.put("identityDocuments", identityDocs);

        return result;
    }

    private void applyCountryOfBirthFallback(Map<String, Object> personalDetails, Map<String, Object> extracted) {
        if (!hasNonBlankValue(personalDetails, "countryOfBirth")) {
            // Get OCR extracted value
            String ocrCountryOfBirth = JsonParsingUtils.getStringValue(personalDetails, "countryOfBirth");

            // Get fallback country code (prefer issuingCountryCode over MRZ)
            String fallbackCode = getCountryCodeForFallback(extracted);

            // Strict matching using UK Home Office data
            String normalized = UkHomeOfficeDataLoader.normalizeCountryOfBirth(ocrCountryOfBirth, fallbackCode);
            if (normalized != null) {
                personalDetails.put("countryOfBirth", normalized);
                log.info("Applied fallback for countryOfBirth: {} (ocr='{}', fallback='{}')", normalized,
                        ocrCountryOfBirth, fallbackCode);
            }
        }
        else {
            // Validate and normalize existing value
            String existing = JsonParsingUtils.getStringValue(personalDetails, "countryOfBirth");
            String fallbackCode = getCountryCodeForFallback(extracted);
            String normalized = UkHomeOfficeDataLoader.normalizeCountryOfBirth(existing, fallbackCode);
            if (normalized != null && !normalized.equals(existing)) {
                personalDetails.put("countryOfBirth", normalized);
                log.info("Normalized countryOfBirth: '{}' -> '{}'", existing, normalized);
            }
        }
    }

    private void applyPlaceOfBirthFallback(Map<String, Object> personalDetails) {
        String placeOfBirth = JsonParsingUtils.getStringValue(personalDetails, "placeOfBirth");

        // Handle comma-separated format: "City, Country"
        if (placeOfBirth != null && placeOfBirth.contains(",")) {
            String[] parts = placeOfBirth.split(",", 2);
            String city = parts[0].trim();
            String country = parts.length > 1 ? parts[1].trim() : null;

            personalDetails.put("placeOfBirth", city);
            log.info("Split placeOfBirth: city='{}', country='{}'", city, country);

            if (!hasNonBlankValue(personalDetails, "countryOfBirth") && country != null && !country.isBlank()) {
                // Strict matching using UK Home Office data
                String normalized = UkHomeOfficeDataLoader.normalizeCountryOfBirth(country, null);
                if (normalized != null) {
                    personalDetails.put("countryOfBirth", normalized);
                    log.info("Applied fallback for countryOfBirth from placeOfBirth split: {} -> {}", country,
                            normalized);
                }
            }
        }

        // Fallback: If placeOfBirth is empty but countryOfBirth has value, use
        // countryOfBirth
        if (!hasNonBlankValue(personalDetails, "placeOfBirth") && hasNonBlankValue(personalDetails, "countryOfBirth")) {
            String countryOfBirth = JsonParsingUtils.getStringValue(personalDetails, "countryOfBirth");
            personalDetails.put("placeOfBirth", countryOfBirth);
            log.info("Applied fallback for placeOfBirth from countryOfBirth: {}", countryOfBirth);
        }
    }

    private void applyPassportDateFallbacks(Map<String, Object> passport, Map<String, Object> mrz) {
        if (!hasNonBlankValue(passport, "issueDate")) {
            String issueDateFromMrz = MrzUtils.parseDate(mrz, "issue");
            if (issueDateFromMrz != null) {
                passport.put("issueDate", issueDateFromMrz);
                log.info("Applied fallback for passport.issueDate from MRZ: {}", issueDateFromMrz);
            }
        }

        if (!hasNonBlankValue(passport, "expiryDate")) {
            String expiryDate = MrzUtils.parseExpiryDate(mrz);
            if (expiryDate != null) {
                passport.put("expiryDate", expiryDate);
                log.info("Applied fallback for passport.expiryDate from MRZ: {}", expiryDate);
            }
        }
    }

    private void applyDateOfBirthFallback(Map<String, Object> personalDetails, Map<String, Object> mrz) {
        if (!hasNonBlankValue(personalDetails, "dateOfBirth")) {
            String dob = MrzUtils.parseDateOfBirth(mrz);
            if (dob != null) {
                personalDetails.put("dateOfBirth", dob);
                log.info("Applied fallback for dateOfBirth from MRZ: {}", dob);
            }
        }
    }

    private void applySexFallback(Map<String, Object> personalDetails, Map<String, Object> mrz) {
        if (!hasNonBlankValue(personalDetails, "sex")) {
            String sex = MrzUtils.parseSex(mrz);
            if (sex != null) {
                personalDetails.put("sex", sex);
                log.info("Applied fallback for sex from MRZ: {}", sex);
            }
        }
    }

    private void applyNationalityFallbacks(Map<String, Object> personalDetails, Map<String, Object> extracted) {
        // countryOfNationality - strict matching using UK Home Office nationality list
        if (!hasNonBlankValue(personalDetails, "countryOfNationality")) {
            // Get OCR extracted value
            String ocrCountryOfNationality = JsonParsingUtils.getStringValue(personalDetails, "countryOfNationality");

            // Get fallback country code (prefer issuingCountryCode over MRZ)
            String fallbackCode = getCountryCodeForFallback(extracted);

            // Strict matching using UK Home Office data
            String normalized = UkHomeOfficeDataLoader.normalizeCountryOfNationality(ocrCountryOfNationality,
                    fallbackCode);
            if (normalized != null) {
                personalDetails.put("countryOfNationality", normalized);
                log.info("Applied fallback for countryOfNationality: {} (ocr='{}', fallback='{}')", normalized,
                        ocrCountryOfNationality, fallbackCode);
            }
        }
        else {
            // Validate and normalize existing value
            String existing = JsonParsingUtils.getStringValue(personalDetails, "countryOfNationality");
            String fallbackCode = getCountryCodeForFallback(extracted);
            String normalized = UkHomeOfficeDataLoader.normalizeCountryOfNationality(existing, fallbackCode);
            if (normalized != null && !normalized.equals(existing)) {
                personalDetails.put("countryOfNationality", normalized);
                log.info("Normalized countryOfNationality: '{}' -> '{}'", existing, normalized);
            }
        }

        // nationality - kept for backward compatibility, uses same UK Home Office data
        if (!hasNonBlankValue(personalDetails, "nationality")) {
            // For now, use the same value as countryOfNationality
            // This can be customized if demonym form is needed
            String countryOfNationality = JsonParsingUtils.getStringValue(personalDetails, "countryOfNationality");
            if (countryOfNationality != null) {
                personalDetails.put("nationality", countryOfNationality);
                log.info("Applied fallback for nationality from countryOfNationality: {}", countryOfNationality);
            }
        }
    }

    private void applyNameFallbacks(Map<String, Object> personalDetails, Map<String, Object> extracted) {
        if (!hasNonBlankValue(personalDetails, "givenName") || !hasNonBlankValue(personalDetails, "familyName")) {
            String[] names = MrzUtils.parseName(extracted);
            if (names != null) {
                // MRZ returns UPPERCASE names, convert to Title Case for consistency
                if (!hasNonBlankValue(personalDetails, "familyName") && names[0] != null && !names[0].isBlank()) {
                    String familyName = DataCleaningUtils.toTitleCase(names[0]);
                    personalDetails.put("familyName", familyName);
                    log.info("Applied fallback for familyName from MRZ: {} (original: {})", familyName, names[0]);
                }
                if (!hasNonBlankValue(personalDetails, "givenName") && names[1] != null && !names[1].isBlank()) {
                    String givenName = DataCleaningUtils.toTitleCase(names[1]);
                    personalDetails.put("givenName", givenName);
                    log.info("Applied fallback for givenName from MRZ: {} (original: {})", givenName, names[1]);
                }
            }
        }
    }

    /**
     * Get country code for fallback, preferring issuingCountryCode over MRZ. MRZ
     * nationality code extraction is less reliable due to OCR errors, so we prefer the
     * passport issuingCountryCode field which is typically more accurate.
     *
     * Priority: 1. identityDocuments.passport.issuingCountryCode (most reliable) 2. MRZ
     * nationality code (fallback, may have OCR errors like "RL9" instead of "IRL")
     * @param extracted The full extracted data map
     * @return Country code (e.g., "IRL", "CHN"), or null if not found
     */
    private String getCountryCodeForFallback(Map<String, Object> extracted) {
        if (extracted == null) {
            return null;
        }

        // Priority 1: Try passport.issuingCountryCode (more reliable than MRZ)
        Object identityDocs = extracted.get("identityDocuments");
        if (identityDocs instanceof Map<?, ?> idDocsMap) {
            Object passport = idDocsMap.get("passport");
            if (passport instanceof Map<?, ?> passportMap) {
                Object codeObj = passportMap.get("issuingCountryCode");
                if (codeObj instanceof String issuingCountryCode && !issuingCountryCode.isBlank()) {
                    log.debug("Using issuingCountryCode for fallback: {}", issuingCountryCode);
                    return issuingCountryCode.trim().toUpperCase();
                }
            }
        }

        // Priority 2: Try MRZ nationality code (less reliable, may have OCR errors)
        String mrzCode = MrzUtils.parseNationalityCodeFromExtracted(extracted);
        if (mrzCode != null && !mrzCode.isBlank()) {
            log.debug("Using MRZ nationality code for fallback: {}", mrzCode);
            return mrzCode;
        }

        return null;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getOrCreateNestedMap(Map<String, Object> parent, String key) {
        Object existing = parent.get(key);
        if (existing instanceof Map) {
            return new HashMap<>((Map<String, Object>) existing);
        }
        return new HashMap<>();
    }

    private boolean hasNonBlankValue(Map<String, Object> map, String key) {
        if (map == null) {
            return false;
        }
        Object value = map.get(key);
        if (value instanceof String s) {
            return !s.isBlank();
        }
        return value != null;
    }

}
