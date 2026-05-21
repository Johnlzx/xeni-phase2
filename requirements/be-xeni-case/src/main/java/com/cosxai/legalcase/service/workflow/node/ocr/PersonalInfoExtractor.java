package com.cosxai.legalcase.service.workflow.node.ocr;

import com.cosxai.legalcase.util.CountryCodeUtils;
import com.cosxai.legalcase.util.DataCleaningUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Extracts personal information (name, nationality) from nested map structures. Used for
 * deriving client info from passport OCR data.
 */
@Slf4j
@Component
public class PersonalInfoExtractor {

    private static final String[] GIVEN_NAME_KEYS = { "givenNamesOnPassport", "given_names_on_passport", "givenNames",
            "givenName", "given_name", "firstName", "first_name" };

    private static final String[] SURNAME_KEYS = { "surnameOnPassport", "surname_on_passport", "surname", "familyName",
            "family_name", "lastName", "last_name" };

    private static final String[] FULL_NAME_KEYS = { "fullNameAsOnPassport", "full_name_as_on_passport",
            "fullNameOnPassport", "full_name_on_passport", "fullName", "full_name", "name", "applicant_name" };

    private static final String[] NATIONALITY_KEYS = { "nationality" };

    private static final String[] COUNTRY_OF_NATIONALITY_KEYS = { "countryOfNationality" };

    private static final String[] CITIZENSHIP_KEYS = { "citizenship", "citizenshipCountry", "citizenship_country" };

    private static final String[] ISSUING_COUNTRY_CODE_KEYS = { "issuingCountryCode" };

    private static final String[] ISSUING_COUNTRY_KEYS = { "issuingCountry" };

    /**
     * Derive full name from extracted passport data.
     * <p>
     * The returned name is normalized to Title Case format for consistency, regardless of
     * the source (VIZ OCR may return mixed case, MRZ returns UPPERCASE).
     */
    public String deriveFullName(Map<String, Object> map) {
        // 1) Prefer explicit "as on passport" fields from VIZ OCR
        String givenOnPassport = deriveStringByKeys(map, GIVEN_NAME_KEYS);
        String surnameOnPassport = deriveStringByKeys(map, SURNAME_KEYS);
        if (nonBlank(givenOnPassport).length() > 0 || nonBlank(surnameOnPassport).length() > 0) {
            String full = (nonBlank(givenOnPassport) + " " + nonBlank(surnameOnPassport)).trim();
            if (!full.isEmpty())
                return DataCleaningUtils.toTitleCase(normalizeWhitespace(full));
        }

        // 2) Single-field full name variants
        String fullField = deriveStringByKeys(map, FULL_NAME_KEYS);
        if (fullField != null && !fullField.isBlank()) {
            return DataCleaningUtils.toTitleCase(normalizeWhitespace(fullField));
        }

        // 3) MRZ fallback (MRZ returns UPPERCASE, needs Title Case conversion)
        String[] mrzName = parseMrzName(map);
        if (mrzName != null) {
            String mrzGiven = nonBlank(mrzName[1]);
            String mrzSurname = nonBlank(mrzName[0]);
            String full = (mrzGiven + " " + mrzSurname).trim();
            if (!full.isEmpty())
                return DataCleaningUtils.toTitleCase(normalizeWhitespace(full));
        }

        // 4) Generic given/family fallback
        String given = deriveStringByKeys(map, new String[] { "givenName", "given_name", "firstName", "first_name" });
        String family = deriveStringByKeys(map,
                new String[] { "familyName", "family_name", "lastName", "last_name", "surname" });
        if ((given != null && !given.isBlank()) || (family != null && !family.isBlank())) {
            return DataCleaningUtils
                .toTitleCase(normalizeWhitespace((nonBlank(given) + " " + nonBlank(family)).trim()));
        }

        return null;
    }

    /**
     * Derive nationality in demonym form (e.g., "Chinese", "British").
     */
    public String deriveNationality(Map<String, Object> map) {
        // 1) Prefer nationality field (demonym form)
        String nat = deriveStringByKeys(map, NATIONALITY_KEYS);
        if (nat != null && !nat.isBlank()) {
            return toNationalityDemonym(nat);
        }

        // 2) Try countryOfNationality and convert to demonym
        nat = deriveStringByKeys(map, COUNTRY_OF_NATIONALITY_KEYS);
        if (nat != null && !nat.isBlank()) {
            return toNationalityDemonym(nat);
        }

        // 3) Common variants
        nat = deriveStringByKeys(map, CITIZENSHIP_KEYS);
        if (nat != null && !nat.isBlank()) {
            return toNationalityDemonym(nat);
        }

        // 4) MRZ code fallback
        String mrzNat = parseMrzNationality(map);
        if (mrzNat != null && !mrzNat.isBlank()) {
            String demonym = CountryCodeUtils.alpha3ToDemonym(mrzNat);
            if (demonym != null) {
                return demonym;
            }
        }

        // 5) Issuing country code fallback
        nat = deriveStringByKeys(map, ISSUING_COUNTRY_CODE_KEYS);
        if (nat != null && !nat.isBlank()) {
            String demonym = CountryCodeUtils.alpha3ToDemonym(nat.trim().toUpperCase(Locale.ROOT));
            if (demonym != null) {
                return demonym;
            }
        }

        // 6) Issuing country name fallback
        nat = deriveStringByKeys(map, ISSUING_COUNTRY_KEYS);
        if (nat != null && !nat.isBlank()) {
            return toNationalityDemonym(nat);
        }

        return null;
    }

    private String toNationalityDemonym(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();

        if (CountryCodeUtils.isAlpha3Code(trimmed)) {
            String demonym = CountryCodeUtils.alpha3ToDemonym(trimmed.toUpperCase(Locale.ROOT));
            if (demonym != null) {
                return demonym;
            }
        }

        return CountryCodeUtils.toDemonym(trimmed);
    }

    @SuppressWarnings("unchecked")
    private String parseMrzNationality(Map<String, Object> map) {
        if (map == null)
            return null;
        Object mrzObj = findCaseInsensitive(map, "mrz");
        if (!(mrzObj instanceof Map<?, ?> mrz))
            return null;

        Object l2 = findCaseInsensitive(mrz, "line2");
        String line2 = (l2 instanceof String) ? (String) l2 : null;
        if (line2 == null)
            return null;

        String raw = line2.trim().toUpperCase(Locale.ROOT);
        // TD3: nationality at index 10..12 (0-based, length>=13)
        if (raw.length() >= 13) {
            String code = raw.substring(10, 13).replace('<', ' ').trim();
            if (!code.isEmpty())
                return code;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private String[] parseMrzName(Map<String, Object> map) {
        if (map == null)
            return null;
        Object mrzObj = findCaseInsensitive(map, "mrz");
        if (!(mrzObj instanceof Map<?, ?> mrz))
            return null;

        Object l1 = findCaseInsensitive(mrz, "line1");
        String line1 = (l1 instanceof String) ? (String) l1 : null;
        if (line1 == null || line1.isBlank())
            return null;

        String raw = line1.trim().toUpperCase(Locale.ROOT);
        int sep = raw.indexOf("<<");
        if (sep < 0)
            return null;

        // TD3 passport name section starts after 5 chars: P< + issuing country (3)
        int start = Math.min(5, raw.length());
        if (start >= sep)
            start = 0;

        String surnameToken = raw.substring(start, sep);
        String givenSection = raw.substring(Math.min(sep + 2, raw.length()));

        String surname = normalizeWhitespace(surnameToken.replace('<', ' '));
        String given = normalizeWhitespace(givenSection.replace('<', ' '));

        if ((surname != null && !surname.isBlank()) || (given != null && !given.isBlank())) {
            return new String[] { surname, given };
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private String deriveStringByKeys(Object obj, String[] keys) {
        if (obj == null)
            return null;

        if (obj instanceof Map<?, ?> m) {
            for (String k : keys) {
                Object val = findCaseInsensitive(m, k);
                if (val instanceof String s && !s.isBlank()) {
                    return normalizeWhitespace(s);
                }
            }
            for (Object v : m.values()) {
                String r = deriveStringByKeys(v, keys);
                if (r != null && !r.isBlank())
                    return r;
            }
        }
        else if (obj instanceof List<?> list) {
            for (Object v : list) {
                String r = deriveStringByKeys(v, keys);
                if (r != null && !r.isBlank())
                    return r;
            }
        }
        return null;
    }

    private Object findCaseInsensitive(Map<?, ?> m, String key) {
        for (Map.Entry<?, ?> e : m.entrySet()) {
            if (e.getKey() instanceof String s && s.equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }

    private String nonBlank(String s) {
        return s != null ? s.trim() : "";
    }

    private String normalizeWhitespace(String s) {
        return s == null ? null : s.trim().replaceAll("\\s+", " ");
    }

}
