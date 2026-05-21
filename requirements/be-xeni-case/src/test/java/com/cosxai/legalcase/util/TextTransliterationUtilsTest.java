package com.cosxai.legalcase.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link TextTransliterationUtils}.
 */
class TextTransliterationUtilsTest {

    @Nested
    @DisplayName("transliterate() - Single String Tests")
    class TransliterateSingleStringTests {

        @Test
        @DisplayName("Should handle null input")
        void shouldHandleNullInput() {
            assertThat(TextTransliterationUtils.transliterate(null)).isNull();
        }

        @Test
        @DisplayName("Should handle empty string")
        void shouldHandleEmptyString() {
            assertThat(TextTransliterationUtils.transliterate("")).isEmpty();
        }

        @Test
        @DisplayName("Should return ASCII string unchanged")
        void shouldReturnAsciiUnchanged() {
            String input = "Hello World 123";
            assertThat(TextTransliterationUtils.transliterate(input)).isEqualTo(input);
        }

        @Test
        @DisplayName("Should transliterate Serbian characters")
        void shouldTransliterateSerbianCharacters() {
            // Serbian/Croatian special characters
            assertThat(TextTransliterationUtils.transliterate("Đinđić")).isEqualTo("Dindic");
            assertThat(TextTransliterationUtils.transliterate("Bulevar Zorana Đinđića 12, Blok 23"))
                .isEqualTo("Bulevar Zorana Dindica 12, Blok 23");
        }

        @Test
        @DisplayName("Should transliterate German umlauts")
        void shouldTransliterateGermanUmlauts() {
            assertThat(TextTransliterationUtils.transliterate("München")).isEqualTo("Munchen");
            assertThat(TextTransliterationUtils.transliterate("Düsseldorf")).isEqualTo("Dusseldorf");
            assertThat(TextTransliterationUtils.transliterate("Größe")).isEqualTo("Grosse");
        }

        @Test
        @DisplayName("Should transliterate Polish characters")
        void shouldTransliteratePolishCharacters() {
            assertThat(TextTransliterationUtils.transliterate("Łódź")).isEqualTo("Lodz");
            assertThat(TextTransliterationUtils.transliterate("Świętokrzyska")).isEqualTo("Swietokrzyska");
            assertThat(TextTransliterationUtils.transliterate("Żółć")).isEqualTo("Zolc");
        }

        @Test
        @DisplayName("Should transliterate French accents")
        void shouldTransliterateFrenchAccents() {
            assertThat(TextTransliterationUtils.transliterate("Café")).isEqualTo("Cafe");
            assertThat(TextTransliterationUtils.transliterate("François")).isEqualTo("Francois");
            assertThat(TextTransliterationUtils.transliterate("Château")).isEqualTo("Chateau");
        }

        @Test
        @DisplayName("Should transliterate Spanish characters")
        void shouldTransliterateSpanishCharacters() {
            assertThat(TextTransliterationUtils.transliterate("España")).isEqualTo("Espana");
            assertThat(TextTransliterationUtils.transliterate("Señor")).isEqualTo("Senor");
        }

        @Test
        @DisplayName("Should transliterate Cyrillic script")
        void shouldTransliterateCyrillicScript() {
            assertThat(TextTransliterationUtils.transliterate("Москва")).isEqualTo("Moskva");
            assertThat(TextTransliterationUtils.transliterate("Санкт-Петербург")).isEqualTo("Sankt-Peterburg");
        }

        @Test
        @DisplayName("Should transliterate Chinese characters to Pinyin")
        void shouldTransliterateChineseCharacters() {
            String result = TextTransliterationUtils.transliterate("北京");
            // ICU4J converts to Pinyin-like representation
            assertThat(result).doesNotContain("北").doesNotContain("京");
            assertThat(result).matches("^[a-zA-Z\\s]+$"); // Should be ASCII only
        }

        @Test
        @DisplayName("Should transliterate Arabic script")
        void shouldTransliterateArabicScript() {
            String result = TextTransliterationUtils.transliterate("القاهرة");
            // Should convert to Latin characters
            assertThat(result).matches("^[a-zA-Z\\s'-]+$");
        }

        @Test
        @DisplayName("Should transliterate Greek characters")
        void shouldTransliterateGreekCharacters() {
            assertThat(TextTransliterationUtils.transliterate("Αθήνα")).isEqualTo("Athena");
        }

        @Test
        @DisplayName("Should preserve numbers and punctuation")
        void shouldPreserveNumbersAndPunctuation() {
            assertThat(TextTransliterationUtils.transliterate("Straße 123, Apt. 4B")).isEqualTo("Strasse 123, Apt. 4B");
        }

    }

    @Nested
    @DisplayName("containsNonAscii() Tests")
    class ContainsNonAsciiTests {

        @Test
        @DisplayName("Should return false for null")
        void shouldReturnFalseForNull() {
            assertThat(TextTransliterationUtils.containsNonAscii(null)).isFalse();
        }

        @Test
        @DisplayName("Should return false for empty string")
        void shouldReturnFalseForEmptyString() {
            assertThat(TextTransliterationUtils.containsNonAscii("")).isFalse();
        }

        @Test
        @DisplayName("Should return false for ASCII-only string")
        void shouldReturnFalseForAsciiOnly() {
            assertThat(TextTransliterationUtils.containsNonAscii("Hello World 123!@#")).isFalse();
        }

        @Test
        @DisplayName("Should return true for non-ASCII characters")
        void shouldReturnTrueForNonAscii() {
            assertThat(TextTransliterationUtils.containsNonAscii("Café")).isTrue();
            assertThat(TextTransliterationUtils.containsNonAscii("Đinđić")).isTrue();
            assertThat(TextTransliterationUtils.containsNonAscii("北京")).isTrue();
        }

    }

    @Nested
    @DisplayName("shouldTransliterate() Tests")
    class ShouldTransliterateTests {

        @Test
        @DisplayName("Should return false for null field name")
        void shouldReturnFalseForNull() {
            assertThat(TextTransliterationUtils.shouldTransliterate(null)).isFalse();
        }

        @Test
        @DisplayName("Should return false for excluded fields")
        void shouldReturnFalseForExcludedFields() {
            assertThat(TextTransliterationUtils.shouldTransliterate("id")).isFalse();
            assertThat(TextTransliterationUtils.shouldTransliterate("uuid")).isFalse();
            assertThat(TextTransliterationUtils.shouldTransliterate("caseId")).isFalse();
            assertThat(TextTransliterationUtils.shouldTransliterate("hash")).isFalse();
        }

        @Test
        @DisplayName("Should return true for name fields")
        void shouldReturnTrueForNameFields() {
            assertThat(TextTransliterationUtils.shouldTransliterate("name")).isTrue();
            assertThat(TextTransliterationUtils.shouldTransliterate("firstName")).isTrue();
            assertThat(TextTransliterationUtils.shouldTransliterate("lastName")).isTrue();
            assertThat(TextTransliterationUtils.shouldTransliterate("givenName")).isTrue();
            assertThat(TextTransliterationUtils.shouldTransliterate("surname")).isTrue();
        }

        @Test
        @DisplayName("Should return true for address fields")
        void shouldReturnTrueForAddressFields() {
            assertThat(TextTransliterationUtils.shouldTransliterate("address")).isTrue();
            assertThat(TextTransliterationUtils.shouldTransliterate("streetAddress")).isTrue();
            assertThat(TextTransliterationUtils.shouldTransliterate("city")).isTrue();
            assertThat(TextTransliterationUtils.shouldTransliterate("town")).isTrue();
        }

    }

    @Nested
    @DisplayName("transliterateMap() Tests")
    class TransliterateMapTests {

        @Test
        @DisplayName("Should handle null map")
        void shouldHandleNullMap() {
            assertThat(TextTransliterationUtils.transliterateMap(null)).isNull();
        }

        @Test
        @DisplayName("Should handle empty map")
        void shouldHandleEmptyMap() {
            Map<String, Object> empty = new HashMap<>();
            assertThat(TextTransliterationUtils.transliterateMap(empty)).isEmpty();
        }

        @Test
        @DisplayName("Should transliterate name fields in map")
        void shouldTransliterateNameFieldsInMap() {
            Map<String, Object> input = new LinkedHashMap<>();
            input.put("firstName", "Đorđe");
            input.put("lastName", "Đinđić");
            input.put("id", "keep-unchanged");

            Map<String, Object> result = TextTransliterationUtils.transliterateMap(input);

            assertThat(result.get("firstName")).isEqualTo("Dorde");
            assertThat(result.get("lastName")).isEqualTo("Dindic");
            assertThat(result.get("id")).isEqualTo("keep-unchanged");
        }

        @Test
        @DisplayName("Should transliterate address fields in map")
        void shouldTransliterateAddressFieldsInMap() {
            Map<String, Object> address = new LinkedHashMap<>();
            address.put("streetAddress", "Bulevar Zorana Đinđića 12");
            address.put("city", "Beograd");

            Map<String, Object> input = new LinkedHashMap<>();
            input.put("address", address);

            Map<String, Object> result = TextTransliterationUtils.transliterateMap(input);

            @SuppressWarnings("unchecked")
            Map<String, Object> resultAddress = (Map<String, Object>) result.get("address");
            assertThat(resultAddress.get("streetAddress")).isEqualTo("Bulevar Zorana Dindica 12");
            assertThat(resultAddress.get("city")).isEqualTo("Beograd");
        }

        @Test
        @DisplayName("Should transliterate nested structures")
        void shouldTransliterateNestedStructures() {
            Map<String, Object> person = new LinkedHashMap<>();
            person.put("givenName", "François");
            person.put("surname", "Müller");

            Map<String, Object> input = new LinkedHashMap<>();
            input.put("personalDetails", person);

            Map<String, Object> result = TextTransliterationUtils.transliterateMap(input);

            @SuppressWarnings("unchecked")
            Map<String, Object> resultPerson = (Map<String, Object>) result.get("personalDetails");
            assertThat(resultPerson.get("givenName")).isEqualTo("Francois");
            assertThat(resultPerson.get("surname")).isEqualTo("Muller");
        }

        @Test
        @DisplayName("Should handle lists in map")
        void shouldHandleListsInMap() {
            List<Map<String, Object>> addresses = new ArrayList<>();

            Map<String, Object> addr1 = new LinkedHashMap<>();
            addr1.put("city", "München");
            addresses.add(addr1);

            Map<String, Object> addr2 = new LinkedHashMap<>();
            addr2.put("city", "Düsseldorf");
            addresses.add(addr2);

            Map<String, Object> input = new LinkedHashMap<>();
            input.put("addresses", addresses);

            Map<String, Object> result = TextTransliterationUtils.transliterateMap(input);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> resultAddresses = (List<Map<String, Object>>) result.get("addresses");
            assertThat(resultAddresses.get(0).get("city")).isEqualTo("Munchen");
            assertThat(resultAddresses.get(1).get("city")).isEqualTo("Dusseldorf");
        }

    }

    @Nested
    @DisplayName("transliterateAllFields() Tests")
    class TransliterateAllFieldsTests {

        @Test
        @DisplayName("Should transliterate all string fields except excluded ones")
        void shouldTransliterateAllFieldsExceptExcluded() {
            Map<String, Object> input = new LinkedHashMap<>();
            input.put("anyField", "Café");
            input.put("randomText", "Größe");
            input.put("id", "keep-this-unchanged");

            Map<String, Object> result = TextTransliterationUtils.transliterateAllFields(input);

            assertThat(result.get("anyField")).isEqualTo("Cafe");
            assertThat(result.get("randomText")).isEqualTo("Grosse");
            assertThat(result.get("id")).isEqualTo("keep-this-unchanged");
        }

        @Test
        @DisplayName("Should preserve non-string values")
        void shouldPreserveNonStringValues() {
            Map<String, Object> input = new LinkedHashMap<>();
            input.put("count", 42);
            input.put("active", true);
            input.put("price", 19.99);

            Map<String, Object> result = TextTransliterationUtils.transliterateAllFields(input);

            assertThat(result.get("count")).isEqualTo(42);
            assertThat(result.get("active")).isEqualTo(true);
            assertThat(result.get("price")).isEqualTo(19.99);
        }

    }

    @Nested
    @DisplayName("Real-world Profile Data Tests")
    class RealWorldProfileDataTests {

        @Test
        @DisplayName("Should handle typical profile consolidation data")
        void shouldHandleTypicalProfileData() {
            // Simulate real profile data from consolidation
            Map<String, Object> personalDetails = new LinkedHashMap<>();
            personalDetails.put("givenName", "Đorđe");
            personalDetails.put("surname", "Đinđić");
            personalDetails.put("placeOfBirth", "Beograd");

            Map<String, Object> currentAddress = new LinkedHashMap<>();
            currentAddress.put("addressLine1", "Bulevar Zorana Đinđića 12");
            currentAddress.put("addressLine2", "Blok 23");
            currentAddress.put("city", "Beograd");
            currentAddress.put("country", "Serbia");
            currentAddress.put("postalCode", "11070");

            Map<String, Object> profile = new LinkedHashMap<>();
            profile.put("personalDetails", personalDetails);
            profile.put("currentAddress", currentAddress);
            profile.put("profileId", "uuid-should-not-change");

            Map<String, Object> result = TextTransliterationUtils.transliterateMap(profile);

            // Verify personal details transliterated
            @SuppressWarnings("unchecked")
            Map<String, Object> resultPersonal = (Map<String, Object>) result.get("personalDetails");
            assertThat(resultPersonal.get("givenName")).isEqualTo("Dorde");
            assertThat(resultPersonal.get("surname")).isEqualTo("Dindic");
            assertThat(resultPersonal.get("placeOfBirth")).isEqualTo("Beograd");

            // Verify address transliterated
            @SuppressWarnings("unchecked")
            Map<String, Object> resultAddress = (Map<String, Object>) result.get("currentAddress");
            assertThat(resultAddress.get("addressLine1")).isEqualTo("Bulevar Zorana Dindica 12");
            assertThat(resultAddress.get("city")).isEqualTo("Beograd");
            assertThat(resultAddress.get("postalCode")).isEqualTo("11070"); // Numbers
                                                                            // unchanged

            // Verify ID fields not changed
            assertThat(result.get("profileId")).isEqualTo("uuid-should-not-change");
        }

    }

}