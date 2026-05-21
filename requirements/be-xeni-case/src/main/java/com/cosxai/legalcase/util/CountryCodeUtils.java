package com.cosxai.legalcase.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.io.InputStream;
import java.util.*;

/**
 * Utility class for ISO 3166-1 country code conversions.
 *
 * Provides: - Alpha-3 code to country name conversion (using Java Locale) - Alpha-3 code
 * to nationality demonym/adjective (using external JSON data)
 *
 * UK visa forms use adjective form (e.g., "British", "Chinese") not country names.
 * Source:
 * https://www.gov.uk/csv-preview/5a81f5fce5274a2e87dc068d/CH_Nationality_List_20171130_v1.csv
 */
@Slf4j
public final class CountryCodeUtils {

    private static final String DEMONYMS_FILE = "/data/country-demonyms.json";

    // Alpha-3 to Alpha-2 mapping (built from Java Locale)
    private static final Map<String, String> ALPHA3_TO_ALPHA2 = new HashMap<>();

    // Alpha-3 to Country Name mapping (built from Java Locale)
    private static final Map<String, String> ALPHA3_TO_COUNTRY = new HashMap<>();

    // Alpha-3 to Demonym/Adjective mapping (loaded from JSON)
    private static final Map<String, String> ALPHA3_TO_DEMONYM = new HashMap<>();

    // Country name variations to Alpha-3 mapping (for reverse lookup)
    private static final Map<String, String> COUNTRY_TO_ALPHA3 = new HashMap<>();

    // UK GOV.UK visa form nationality overrides
    // Some countries use special format different from standard country names
    // Source: https://www.gov.uk/government/publications/country-names
    private static final Map<String, String> UK_VISA_NATIONALITY_OVERRIDES;

    // Special nationality codes used in UK visa forms
    // These are not ISO 3166-1 but used by UK Home Office (loaded from JSON)
    private static final Map<String, String> SPECIAL_NATIONALITY_CODES = new HashMap<>();

    // Official state titles to UK PCGN short-form country names
    // Source: https://www.gov.uk/government/publications/country-names (PCGN list)
    private static final Map<String, String> OFFICIAL_TITLE_TO_SHORT_FORM = new HashMap<>();

    // British nationality sub-types demonyms
    // Source: https://www.gov.uk/types-of-british-nationality
    private static final Map<String, String> BRITISH_NATIONALITY_DEMONYMS;

    static {
        // UK visa nationality overrides (country of nationality field)
        Map<String, String> overrides = new HashMap<>();
        overrides.put("GBR", "British Citizen");
        // British Overseas Territories codes
        overrides.put("GBD", "British Overseas Territories Citizen");
        overrides.put("GBN", "British National (Overseas)");
        overrides.put("GBO", "British Overseas Citizen");
        overrides.put("GBS", "British Subject");
        overrides.put("GBP", "British Protected Person");
        UK_VISA_NATIONALITY_OVERRIDES = Collections.unmodifiableMap(overrides);

        // British nationality demonyms (for nationality field in adjective form)
        // All British sub-types map to "British"
        Map<String, String> britishDemonyms = new HashMap<>();
        britishDemonyms.put("GBR", "British");
        britishDemonyms.put("GBD", "British");
        britishDemonyms.put("GBN", "British");
        britishDemonyms.put("GBO", "British");
        britishDemonyms.put("GBS", "British");
        britishDemonyms.put("GBP", "British");
        BRITISH_NATIONALITY_DEMONYMS = Collections.unmodifiableMap(britishDemonyms);

        // Initialize country data and load demonyms from JSON
        initializeFromLocale();
        loadDemonymsFromJson();
        initializeOfficialTitleMappings();
    }

    private CountryCodeUtils() {
        // Utility class
    }

    /**
     * Initialize country mappings from Java Locale. This provides 250+ countries
     * automatically.
     */
    private static void initializeFromLocale() {
        for (String alpha2 : Locale.getISOCountries()) {
            try {
                Locale locale = Locale.of("", alpha2);
                String alpha3 = locale.getISO3Country();
                String countryName = locale.getDisplayCountry(Locale.ENGLISH);

                if (alpha3 != null && !alpha3.isBlank() && countryName != null && !countryName.isBlank()) {
                    ALPHA3_TO_ALPHA2.put(alpha3, alpha2);
                    ALPHA3_TO_COUNTRY.put(alpha3, countryName);

                    // Build reverse lookup (case-insensitive)
                    COUNTRY_TO_ALPHA3.put(countryName.toLowerCase(Locale.ROOT), alpha3);
                }
            }
            catch (Exception e) {
                // Skip invalid entries
            }
        }

        // Add common variations and special territories
        addCountryVariation("USA", "United States of America", "US", "America");
        addCountryVariation("GBR", "Britain", "UK", "Great Britain", "England");
        addCountryVariation("CHN", "PRC", "Mainland China");
        addCountryVariation("TWN", "Republic of China", "ROC");
        addCountryVariation("KOR", "Korea", "Republic of Korea", "ROK");
        addCountryVariation("PRK", "DPRK", "Democratic People's Republic of Korea");
        addCountryVariation("RUS", "Russian Federation");
        addCountryVariation("ARE", "UAE", "Emirates");
        addCountryVariation("SAU", "KSA", "Saudi");
        addCountryVariation("NLD", "Holland");
        addCountryVariation("CZE", "Czechia");
        addCountryVariation("CIV", "Ivory Coast", "Cote d'Ivoire");
        addCountryVariation("COD", "DRC", "Congo-Kinshasa", "DR Congo");
        addCountryVariation("COG", "Congo-Brazzaville", "Republic of the Congo");
        addCountryVariation("PSE", "Palestine");
        addCountryVariation("HKG", "Hong Kong SAR");
        addCountryVariation("MAC", "Macao SAR", "Macau");

        log.debug("Initialized {} countries from Java Locale", ALPHA3_TO_COUNTRY.size());
    }

    /**
     * Initialize official state title to UK PCGN short-form mappings. Source: UK PCGN
     * (Permanent Committee on Geographical Names) list
     * https://www.gov.uk/government/publications/country-names
     */
    private static void initializeOfficialTitleMappings() {
        // Common official state titles that differ from short-form
        // Format: "Official State Title" -> "UK PCGN Short-Form"
        OFFICIAL_TITLE_TO_SHORT_FORM.put("people's republic of china", "China");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("united states of america", "United States");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("democratic people's republic of korea", "North Korea");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of korea", "South Korea");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("russian federation", "Russia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("united kingdom of great britain and northern ireland", "United Kingdom");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("federal republic of germany", "Germany");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("french republic", "France");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("italian republic", "Italy");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of spain", "Spain");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of india", "India");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("islamic republic of pakistan", "Pakistan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("people's republic of bangladesh", "Bangladesh");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("federal republic of nigeria", "Nigeria");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of the philippines", "Philippines");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("socialist republic of viet nam", "Vietnam");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("socialist republic of vietnam", "Vietnam");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of thailand", "Thailand");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of indonesia", "Indonesia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("united mexican states", "Mexico");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("federative republic of brazil", "Brazil");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("argentine republic", "Argentina");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("commonwealth of australia", "Australia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of south africa", "South Africa");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("arab republic of egypt", "Egypt");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of türkiye", "Turkey");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of turkiye", "Turkey");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("islamic republic of iran", "Iran");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of iraq", "Iraq");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of saudi arabia", "Saudi Arabia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("state of israel", "Israel");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("hellenic republic", "Greece");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of the netherlands", "Netherlands");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of belgium", "Belgium");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("swiss confederation", "Switzerland");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of poland", "Poland");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("czech republic", "Czechia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of austria", "Austria");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("portuguese republic", "Portugal");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of sweden", "Sweden");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of norway", "Norway");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of denmark", "Denmark");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of finland", "Finland");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("democratic republic of the congo", "Congo (Democratic Republic)");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of the congo", "Congo");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("united republic of tanzania", "Tanzania");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of kenya", "Kenya");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("democratic socialist republic of sri lanka", "Sri Lanka");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of singapore", "Singapore");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("state of qatar", "Qatar");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("state of kuwait", "Kuwait");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("hashemite kingdom of jordan", "Jordan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("lebanese republic", "Lebanon");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("syrian arab republic", "Syria");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of yemen", "Yemen");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("sultanate of oman", "Oman");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("state of libya", "Libya");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of tunisia", "Tunisia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of morocco", "Morocco");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("people's democratic republic of algeria", "Algeria");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of the sudan", "Sudan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("federal democratic republic of ethiopia", "Ethiopia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of uganda", "Uganda");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of ghana", "Ghana");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of côte d'ivoire", "Ivory Coast");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of cote d'ivoire", "Ivory Coast");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of cameroon", "Cameroon");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of zimbabwe", "Zimbabwe");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of zambia", "Zambia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of malawi", "Malawi");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of mozambique", "Mozambique");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of namibia", "Namibia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of botswana", "Botswana");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of eswatini", "Eswatini");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of mauritius", "Mauritius");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of seychelles", "Seychelles");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of rwanda", "Rwanda");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of burundi", "Burundi");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of mali", "Mali");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of senegal", "Senegal");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of guinea", "Guinea");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of liberia", "Liberia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of sierra leone", "Sierra Leone");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of the gambia", "Gambia, The");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("islamic republic of mauritania", "Mauritania");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("islamic republic of afghanistan", "Afghanistan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of kazakhstan", "Kazakhstan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of uzbekistan", "Uzbekistan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of tajikistan", "Tajikistan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kyrgyz republic", "Kyrgyzstan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of azerbaijan", "Azerbaijan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of armenia", "Armenia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of belarus", "Belarus");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of moldova", "Moldova");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of lithuania", "Lithuania");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of latvia", "Latvia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of estonia", "Estonia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of croatia", "Croatia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of slovenia", "Slovenia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of serbia", "Serbia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of north macedonia", "North Macedonia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of albania", "Albania");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of kosovo", "Kosovo");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of bulgaria", "Bulgaria");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of cyprus", "Cyprus");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of malta", "Malta");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("grand duchy of luxembourg", "Luxembourg");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("principality of liechtenstein", "Liechtenstein");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("principality of monaco", "Monaco");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("principality of andorra", "Andorra");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of san marino", "San Marino");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("vatican city state", "Vatican City");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of ireland", "Ireland");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of cambodia", "Cambodia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("lao people's democratic republic", "Laos");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("union of myanmar", "Myanmar (Burma)");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of the union of myanmar", "Myanmar (Burma)");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("democratic republic of timor-leste", "East Timor");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("brunei darussalam", "Brunei");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of fiji", "Fiji");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("independent state of papua new guinea", "Papua New Guinea");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of chile", "Chile");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of colombia", "Colombia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of peru", "Peru");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("bolivarian republic of venezuela", "Venezuela");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of ecuador", "Ecuador");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("plurinational state of bolivia", "Bolivia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("oriental republic of uruguay", "Uruguay");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of paraguay", "Paraguay");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("co-operative republic of guyana", "Guyana");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of suriname", "Suriname");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of panama", "Panama");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of costa rica", "Costa Rica");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of nicaragua", "Nicaragua");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of honduras", "Honduras");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of el salvador", "El Salvador");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of guatemala", "Guatemala");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of cuba", "Cuba");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of haiti", "Haiti");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("commonwealth of the bahamas", "Bahamas, The");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of trinidad and tobago", "Trinidad and Tobago");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("federation of saint christopher and nevis", "St Kitts and Nevis");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("commonwealth of dominica", "Dominica");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("state of eritrea", "Eritrea");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("federal republic of somalia", "Somalia");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of south sudan", "South Sudan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of djibouti", "Djibouti");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("union of the comoros", "Comoros");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of equatorial guinea", "Equatorial Guinea");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("gabonese republic", "Gabon");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of chad", "Chad");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of niger", "Niger");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("togolese republic", "Togo");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of benin", "Benin");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of cabo verde", "Cape Verde");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of guinea-bissau", "Guinea-Bissau");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("democratic republic of sao tome and principe", "Sao Tome and Principe");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of angola", "Angola");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of lesotho", "Lesotho");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("state of palestine", "Palestine");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of bahrain", "Bahrain");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of bhutan", "Bhutan");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("kingdom of tonga", "Tonga");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("independent state of samoa", "Samoa");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of nauru", "Nauru");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of kiribati", "Kiribati");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of vanuatu", "Vanuatu");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of the marshall islands", "Marshall Islands");
        OFFICIAL_TITLE_TO_SHORT_FORM.put("republic of palau", "Palau");

        log.debug("Initialized {} official title to short-form mappings", OFFICIAL_TITLE_TO_SHORT_FORM.size());
    }

    /**
     * Add country name variations for reverse lookup.
     */
    private static void addCountryVariation(String alpha3, String... variations) {
        for (String variation : variations) {
            COUNTRY_TO_ALPHA3.put(variation.toLowerCase(Locale.ROOT), alpha3);
        }
    }

    /**
     * Load demonym and special code mappings from external JSON file. This allows easy
     * maintenance without code changes.
     */
    private static void loadDemonymsFromJson() {
        try (InputStream is = CountryCodeUtils.class.getResourceAsStream(DEMONYMS_FILE)) {
            if (is == null) {
                log.warn("Demonyms file not found: {}, using fallback", DEMONYMS_FILE);
                loadFallbackDemonyms();
                return;
            }

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(is);

            // Load demonyms
            JsonNode demonyms = root.get("demonyms");
            if (demonyms != null && demonyms.isObject()) {
                Map<String, String> loaded = mapper.convertValue(demonyms, new TypeReference<Map<String, String>>() {
                });
                ALPHA3_TO_DEMONYM.putAll(loaded);
                log.info("Loaded {} demonyms from {}", ALPHA3_TO_DEMONYM.size(), DEMONYMS_FILE);
            }

            // Load special nationality codes (Stateless, Refugee, etc.)
            JsonNode special = root.get("special");
            if (special != null && special.isObject()) {
                special.fieldNames().forEachRemaining(field -> {
                    if (!field.startsWith("$")) { // Skip $comment fields
                        JsonNode value = special.get(field);
                        if (value != null && value.isTextual()) {
                            SPECIAL_NATIONALITY_CODES.put(field, value.asText());
                        }
                    }
                });
                log.info("Loaded {} special nationality codes", SPECIAL_NATIONALITY_CODES.size());
            }
        }
        catch (Exception e) {
            log.warn("Failed to load demonyms from JSON: {}, using fallback", e.getMessage());
            loadFallbackDemonyms();
        }
    }

    /**
     * Fallback demonyms for critical countries (in case JSON loading fails).
     */
    private static void loadFallbackDemonyms() {
        // UK visa top source countries per CH_Nationality_List
        ALPHA3_TO_DEMONYM.put("GBR", "British");
        ALPHA3_TO_DEMONYM.put("CHN", "Chinese");
        ALPHA3_TO_DEMONYM.put("IND", "Indian");
        ALPHA3_TO_DEMONYM.put("PAK", "Pakistani");
        ALPHA3_TO_DEMONYM.put("BGD", "Bangladeshi");
        ALPHA3_TO_DEMONYM.put("NGA", "Nigerian");
        ALPHA3_TO_DEMONYM.put("USA", "American");
        ALPHA3_TO_DEMONYM.put("PHL", "Filipino");
        ALPHA3_TO_DEMONYM.put("IRN", "Iranian");
        ALPHA3_TO_DEMONYM.put("IRQ", "Iraqi");
        ALPHA3_TO_DEMONYM.put("XKX", "Kosovan");
        log.debug("Loaded {} fallback demonyms", ALPHA3_TO_DEMONYM.size());

        // Special nationality codes
        SPECIAL_NATIONALITY_CODES.put("XXA", "Stateless");
        SPECIAL_NATIONALITY_CODES.put("XXB", "Refugee");
        SPECIAL_NATIONALITY_CODES.put("XXX", "Unspecified");
        log.debug("Loaded {} fallback special codes", SPECIAL_NATIONALITY_CODES.size());
    }

    /**
     * Convert ISO 3166-1 alpha-3 code to full country name.
     * @param alpha3Code The 3-letter country code (e.g., "GBR", "USA")
     * @return Full country name, or null if code is unknown
     */
    public static String alpha3ToCountryName(String alpha3Code) {
        if (alpha3Code == null || alpha3Code.isBlank()) {
            return null;
        }
        String normalized = alpha3Code.trim().toUpperCase(Locale.ROOT).replace("<", "");
        return ALPHA3_TO_COUNTRY.get(normalized);
    }

    /**
     * Convert ISO 3166-1 alpha-3 code to UK GOV.UK visa form nationality format. This
     * handles special cases like "British Citizen" for GBR, British territories, and
     * special statuses (Stateless, Refugee, Kosovo).
     * @param alpha3Code The 3-letter country code (e.g., "GBR", "CHN", "XXA")
     * @return Nationality in UK visa form format, or null if unknown
     */
    public static String alpha3ToUkVisaNationality(String alpha3Code) {
        if (alpha3Code == null || alpha3Code.isBlank()) {
            return null;
        }
        String normalized = alpha3Code.trim().toUpperCase(Locale.ROOT).replace("<", "");

        // Check UK visa form overrides first (e.g., GBR -> "British Citizen")
        String override = UK_VISA_NATIONALITY_OVERRIDES.get(normalized);
        if (override != null) {
            return override;
        }

        // Check special nationality codes (Stateless, Refugee, Kosovo)
        String special = SPECIAL_NATIONALITY_CODES.get(normalized);
        if (special != null) {
            return special;
        }

        // Fall back to standard country name
        return ALPHA3_TO_COUNTRY.get(normalized);
    }

    /**
     * Convert ISO 3166-1 alpha-3 code to nationality demonym (adjective form). UK visa
     * forms use this format (e.g., "British" not "United Kingdom"). Handles British
     * sub-types (GBD, GBN, etc.) and special codes (XXA, XKX).
     * @param alpha3Code The 3-letter country code (e.g., "GBR", "CHN", "GBN")
     * @return Nationality adjective (e.g., "British", "Chinese"), or null if unknown
     */
    public static String alpha3ToDemonym(String alpha3Code) {
        if (alpha3Code == null || alpha3Code.isBlank()) {
            return null;
        }
        String normalized = alpha3Code.trim().toUpperCase(Locale.ROOT).replace("<", "");

        // Check British nationality sub-types first
        String britishDemonym = BRITISH_NATIONALITY_DEMONYMS.get(normalized);
        if (britishDemonym != null) {
            return britishDemonym;
        }

        // Check special codes (Stateless, Refugee, Kosovo)
        String special = SPECIAL_NATIONALITY_CODES.get(normalized);
        if (special != null) {
            // For special cases, demonym = the special status itself
            return special;
        }

        return ALPHA3_TO_DEMONYM.get(normalized);
    }

    /**
     * Convert country name or code to nationality demonym. Handles various input formats:
     * alpha-3 code, country name, or existing demonym.
     * @param input Country code, name, or demonym
     * @return Nationality adjective, or original input if conversion fails
     */
    public static String toDemonym(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }

        String trimmed = input.trim();

        // If it looks like an alpha-3 code
        if (isAlpha3Code(trimmed)) {
            String demonym = alpha3ToDemonym(trimmed);
            if (demonym != null) {
                return demonym;
            }
        }

        // Try to find alpha-3 from country name
        String alpha3 = COUNTRY_TO_ALPHA3.get(trimmed.toLowerCase(Locale.ROOT));
        if (alpha3 != null) {
            String demonym = alpha3ToDemonym(alpha3);
            if (demonym != null) {
                return demonym;
            }
        }

        // Check if input is already a demonym
        if (ALPHA3_TO_DEMONYM.containsValue(trimmed)) {
            return trimmed;
        }

        // Return original (might already be correct format)
        return trimmed;
    }

    /**
     * Convert country name to alpha-3 code.
     * @param countryName Country name (case-insensitive)
     * @return Alpha-3 code, or null if not found
     */
    public static String countryNameToAlpha3(String countryName) {
        if (countryName == null || countryName.isBlank()) {
            return null;
        }
        return COUNTRY_TO_ALPHA3.get(countryName.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Check if a string looks like a country code (3 uppercase letters).
     * @param value The string to check
     * @return true if it matches alpha-3 format
     */
    public static boolean isAlpha3Code(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String trimmed = value.trim().toUpperCase(Locale.ROOT);
        return trimmed.length() == 3 && trimmed.matches("^[A-Z]{3}$");
    }

    /**
     * Normalize nationality string - convert code to demonym if needed. This is the
     * primary method for UK visa form compatibility.
     * @param nationality Raw nationality value (could be code, country name, or demonym)
     * @return Normalized nationality in adjective form for UK visa forms
     */
    public static String normalizeNationality(String nationality) {
        if (nationality == null || nationality.isBlank()) {
            return null;
        }
        return toDemonym(nationality);
    }

    /**
     * Normalize country name to UK PCGN short-form. Converts official state titles to
     * short-form (e.g., "People's Republic of China" -> "China"). This is the primary
     * method for countryOfNationality field normalization.
     * @param countryName Raw country name (could be official state title, short-form, or
     * alpha-3 code)
     * @return UK PCGN short-form country name, or original input if no conversion needed
     */
    public static String normalizeToUkPcgnShortForm(String countryName) {
        if (countryName == null || countryName.isBlank()) {
            return null;
        }

        String trimmed = countryName.trim();

        // First check if it's an alpha-3 code
        if (isAlpha3Code(trimmed)) {
            // For UK codes, use visa nationality format (e.g., GBR -> "British Citizen")
            String normalized = trimmed.toUpperCase(Locale.ROOT);
            if (UK_VISA_NATIONALITY_OVERRIDES.containsKey(normalized)) {
                return UK_VISA_NATIONALITY_OVERRIDES.get(normalized);
            }
            // For other codes, convert to country name
            String country = ALPHA3_TO_COUNTRY.get(normalized);
            if (country != null) {
                return country;
            }
        }

        // Check if it's an official state title that needs conversion
        String lowerCase = trimmed.toLowerCase(Locale.ROOT);
        String shortForm = OFFICIAL_TITLE_TO_SHORT_FORM.get(lowerCase);
        if (shortForm != null) {
            log.debug("Normalized '{}' to UK PCGN short-form '{}'", trimmed, shortForm);
            return shortForm;
        }

        // Check if the country name maps to an alpha-3 code (might be a variant name)
        String alpha3 = COUNTRY_TO_ALPHA3.get(lowerCase);
        if (alpha3 != null) {
            // Return the standard country name for this alpha-3 code
            String standardName = ALPHA3_TO_COUNTRY.get(alpha3);
            if (standardName != null && !standardName.equalsIgnoreCase(trimmed)) {
                log.debug("Normalized variant '{}' to standard name '{}'", trimmed, standardName);
                return standardName;
            }
        }

        // Return as-is if already in correct format or unknown
        return trimmed;
    }

    /**
     * Get all supported alpha-3 country codes.
     * @return Unmodifiable set of alpha-3 codes
     */
    public static Set<String> getSupportedCountryCodes() {
        return Collections.unmodifiableSet(ALPHA3_TO_COUNTRY.keySet());
    }

    /**
     * Get all supported demonyms.
     * @return Unmodifiable collection of demonyms
     */
    public static Collection<String> getSupportedDemonyms() {
        return Collections.unmodifiableCollection(ALPHA3_TO_DEMONYM.values());
    }

}
