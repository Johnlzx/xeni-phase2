package com.cosxai.legalcase.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for MrzCorrector utility class. Tests all ICAO 9303 MRZ formats: - TD1 (ID
 * Cards): 3 lines × 30 characters - TD2 (Some passports/visas): 2 lines × 36 characters -
 * TD3 (Standard passports): 2 lines × 44 characters
 *
 * Covers: - Filler character '<' count normalization - Character corrections in
 * letter/digit zones - Check digit validation and correction - Length normalization -
 * Format auto-detection
 */
class MrzCorrectorTest {

    // ===== TD3 Format: 2 lines × 44 characters (standard passports) =====
    // Line 1: P + < + COUNTRY(3) + SURNAME + << + GIVEN_NAMES + fillers = 44 chars
    // Line 2: PASSPORT(9) + CHK(1) + NAT(3) + DOB(6) + CHK(1) + SEX(1) + EXP(6) + CHK(1)
    // + PERSONAL(14) + CHK(1) + OVERALL(1) = 44
    private static final String VALID_TD3_LINE1 = "P<GBRSMITH<<JOHN<WILLIAM<<<<<<<<<<<<<<<<<<<"; // 43
                                                                                                 // +
                                                                                                 // 1
                                                                                                 // =
                                                                                                 // 44

    private static final String VALID_TD3_LINE2 = "1234567890GBR8501011M250101123456789012345<8"; // 44
                                                                                                  // chars

    // ===== TD2 Format: 2 lines × 36 characters (some visas/travel docs) =====
    private static final String VALID_TD2_LINE1 = "I<UTOERIKSSON<<ANNA<MARIA<<<<<<<<<"; // 35
                                                                                        // +
                                                                                        // 1
                                                                                        // =
                                                                                        // 36

    private static final String VALID_TD2_LINE2 = "D231458907UTO7408122F1204159<<<<<<"; // 34
                                                                                        // +
                                                                                        // 2
                                                                                        // =
                                                                                        // 36

    // ===== TD1 Format: 3 lines × 30 characters (ID cards) =====
    private static final String VALID_TD1_LINE1 = "I<UTOD23145890<<<<<<<<<<<<<<"; // 28 +
                                                                                  // 2 =
                                                                                  // 30

    private static final String VALID_TD1_LINE2 = "7408122F1204159UTO<<<<<<<<<<"; // 28 +
                                                                                  // 2 =
                                                                                  // 30

    private static final String VALID_TD1_LINE3 = "ERIKSSON<<ANNA<MARIA<<<<<<<<"; // 28 +
                                                                                  // 2 =
                                                                                  // 30

    // Backward compatibility aliases
    private static final String VALID_LINE1 = VALID_TD3_LINE1;

    private static final String VALID_LINE2 = VALID_TD3_LINE2;

    @Nested
    @DisplayName("Line Length Correction Tests")
    class LineLengthTests {

        @Test
        @DisplayName("Should pad short line1 with filler characters")
        void shouldPadShortLine1() {
            String shortLine1 = "P<GBRSMITH<<JOHN"; // Only 16 chars

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(shortLine1, VALID_LINE2);

            assertEquals(44, result.line1().length());
            assertTrue(result.line1().startsWith("P<GBRSMITH<<JOHN"));
            assertTrue(result.line1().endsWith("<<<<<<<<<<<<<<<<<<<<<<<<<<<<"));
            assertTrue(result.corrected());
        }

        @Test
        @DisplayName("Should truncate long line1 by removing extra fillers")
        void shouldTruncateLongLine1() {
            String longLine1 = "P<GBRSMITH<<JOHN<WILLIAM<<<<<<<<<<<<<<<<<<<<<<<<<<<<<"; // 53
                                                                                        // chars

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(longLine1, VALID_LINE2);

            assertEquals(44, result.line1().length());
            assertTrue(result.corrected());
        }

        @Test
        @DisplayName("Should pad short line2")
        void shouldPadShortLine2() {
            String shortLine2 = "1234567897GBR8501011M250101"; // Only 27 chars

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(VALID_LINE1, shortLine2);

            assertEquals(44, result.line2().length());
            assertTrue(result.corrected());
        }

        @Test
        @DisplayName("Should not modify correct length lines")
        void shouldNotModifyCorrectLengthLines() {
            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(VALID_LINE1, VALID_LINE2);

            assertEquals(44, result.line1().length());
            assertEquals(44, result.line2().length());
        }

    }

    @Nested
    @DisplayName("Character Correction Tests")
    class CharacterCorrectionTests {

        @Test
        @DisplayName("Should correct digit in letter zone of line1")
        void shouldCorrectDigitInLine1() {
            // Replace 'O' with '0' in name (should be corrected back to 'O')
            String line1WithDigit = "P<GBR0SMITH<<J0HN<<<<<<<<<<<<<<<<<<<<<<<<<";

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1WithDigit, VALID_LINE2);

            // '0' should be corrected to 'O' in the name section
            assertTrue(result.line1().contains("OSMITH"));
            assertTrue(result.line1().contains("JOHN"));
        }

        @Test
        @DisplayName("Should correct letter in digit zone of line2")
        void shouldCorrectLetterInDigitZone() {
            // Put letter 'O' at position 13 (start of DOB - digit zone)
            // DOB positions 13-18 are YYMMDD (digits only)
            String line1 = padTo44("P<GBRSMITH<<JOHN");
            String line2WithLetter = padTo44("1234567897GBRO501011M250101"); // 'O' at
                                                                             // position
                                                                             // 13 (DOB)

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1, line2WithLetter);

            // 'O' at position 13 should be corrected to '0'
            assertEquals('0', result.line2().charAt(13));
            assertTrue(result.corrected());
        }

        private String padTo44(String s) {
            if (s.length() >= 44)
                return s.substring(0, 44);
            return s + "<".repeat(44 - s.length());
        }

        @Test
        @DisplayName("Should normalize various filler character representations")
        void shouldNormalizeFillerCharacters() {
            // Using different filler character variants
            String line1WithVariants = "P<GBRSMITH＜＜JOHN‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹‹";

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1WithVariants, VALID_LINE2);

            // All variants should be normalized to '<'
            assertFalse(result.line1().contains("＜"));
            assertFalse(result.line1().contains("‹"));
            assertTrue(result.line1().contains("<<"));
        }

    }

    @Nested
    @DisplayName("Check Digit Tests")
    class CheckDigitTests {

        @Test
        @DisplayName("Should calculate correct check digit")
        void shouldCalculateCorrectCheckDigit() {
            // Test check digit calculation using 7-3-1 weighting
            // "123456789": 1*7 + 2*3 + 3*1 + 4*7 + 5*3 + 6*1 + 7*7 + 8*3 + 9*1
            // = 7 + 6 + 3 + 28 + 15 + 6 + 49 + 24 + 9 = 147
            // 147 % 10 = 7
            char checkDigit = MrzCorrector.calculateCheckDigit("123456789");
            assertEquals('7', checkDigit);
        }

        @Test
        @DisplayName("Should validate correct check digit")
        void shouldValidateCorrectCheckDigit() {
            // "123456789" has check digit 7
            assertTrue(MrzCorrector.validateCheckDigit("123456789", '7'));
            assertFalse(MrzCorrector.validateCheckDigit("123456789", '8'));
        }

        @Test
        @DisplayName("Should handle filler characters in check digit calculation")
        void shouldHandleFillerInCheckDigit() {
            // Filler '<' has value 0
            char checkDigit1 = MrzCorrector.calculateCheckDigit("<<<<<<");
            assertEquals('0', checkDigit1); // All zeros sum to 0

            // "AB<<<<": A=10, B=11, rest are 0
            // Weights: 7, 3, 1, 7, 3, 1
            // Sum: 10*7 + 11*3 + 0*1 + 0*7 + 0*3 + 0*1 = 70 + 33 = 103
            // 103 % 10 = 3
            char checkDigit2 = MrzCorrector.calculateCheckDigit("AB<<<<");
            assertEquals('3', checkDigit2);
        }

    }

    @Nested
    @DisplayName("MRZ Data Map Correction Tests")
    class MrzDataMapTests {

        @Test
        @DisplayName("Should correct MRZ data from map")
        void shouldCorrectMrzDataFromMap() {
            Map<String, Object> mrzData = new HashMap<>();
            mrzData.put("line1", "P<GBRSMITH<<JOHN<<<<<<<<<<<<<<<"); // Too short
            mrzData.put("line2", VALID_LINE2);

            Map<String, Object> result = MrzCorrector.correctMrzData(mrzData);

            assertNotNull(result);
            String correctedLine1 = (String) result.get("line1");
            assertEquals(44, correctedLine1.length());
        }

        @Test
        @DisplayName("Should correct short line1 in data map")
        void shouldCorrectShortLine1InDataMap() {
            Map<String, Object> mrzData = new HashMap<>();
            mrzData.put("line1", "P<GBRSMITH<<JOHN"); // Short
            mrzData.put("line2", VALID_LINE2);

            Map<String, Object> result = MrzCorrector.correctMrzData(mrzData);

            assertNotNull(result);
            String correctedLine1 = (String) result.get("line1");
            assertEquals(44, correctedLine1.length());
            assertTrue(correctedLine1.startsWith("P<GBRSMITH<<JOHN"));
        }

        @Test
        @DisplayName("Should handle null MRZ data")
        void shouldHandleNullMrzData() {
            Map<String, Object> result = MrzCorrector.correctMrzData(null);
            assertNull(result);
        }

        @Test
        @DisplayName("Should handle empty MRZ data")
        void shouldHandleEmptyMrzData() {
            Map<String, Object> mrzData = new HashMap<>();

            Map<String, Object> result = MrzCorrector.correctMrzData(mrzData);

            assertNotNull(result);
        }

    }

    @Nested
    @DisplayName("Field Parsing Tests")
    class FieldParsingTests {

        @Test
        @DisplayName("Should parse passport number from line2")
        void shouldParsePassportNumber() {
            String passportNo = MrzCorrector.parsePassportNumber(VALID_LINE2);
            assertEquals("123456789", passportNo);
        }

        @Test
        @DisplayName("Should parse nationality from line2")
        void shouldParseNationality() {
            String nationality = MrzCorrector.parseNationality(VALID_LINE2);
            assertEquals("GBR", nationality);
        }

        @Test
        @DisplayName("Should parse sex from line2")
        void shouldParseSex() {
            String sex = MrzCorrector.parseSex(VALID_LINE2);
            assertEquals("Male", sex);

            String line2Female = VALID_LINE2.substring(0, 20) + "F" + VALID_LINE2.substring(21);
            assertEquals("Female", MrzCorrector.parseSex(line2Female));
        }

        @Test
        @DisplayName("Should parse names from line1")
        void shouldParseNames() {
            // Create a valid 44-char line with proper name format
            String line1 = "P<GBRSMITH<<JOHN<WILLIAM<<<<<<<<<<<<<<<<<<<"; // 43 chars + 1
            // Pad to exactly 44 if needed
            while (line1.length() < 44)
                line1 += "<";

            String[] names = MrzCorrector.parseNames(line1);

            assertNotNull(names, "Names should not be null for line: " + line1 + " (length: " + line1.length() + ")");
            assertEquals(2, names.length);
            assertEquals("SMITH", names[0]); // Surname
            assertTrue(names[1].contains("JOHN")); // Given names
        }

        @Test
        @DisplayName("Should handle line1 with no double separator")
        void shouldHandleNoDoubleSeparator() {
            String[] names = MrzCorrector.parseNames("P<GBRSMITHJOHNWILLIAM<<<<<<<<<<<<<<<<<<<<<<");
            assertNull(names); // No << separator
        }

    }

    @Nested
    @DisplayName("Validation Tests")
    class ValidationTests {

        @Test
        @DisplayName("Should validate correct TD3 MRZ format")
        void shouldValidateCorrectFormat() {
            // Create valid 44-char lines
            String line1 = padTo44("P<GBRSMITH<<JOHN<WILLIAM");
            String line2 = padTo44("1234567890GBR8501011M2501011234567890123456");
            assertTrue(MrzCorrector.validateTd3Format(line1, line2));
        }

        @Test
        @DisplayName("Should reject invalid line length")
        void shouldRejectInvalidLength() {
            assertFalse(MrzCorrector.validateTd3Format("P<GBR", padTo44("123")));
            assertFalse(MrzCorrector.validateTd3Format(padTo44("P<GBR"), "123"));
        }

        @Test
        @DisplayName("Should reject line1 not starting with P")
        void shouldRejectNonPassportLine1() {
            String invalidLine1 = padTo44("X<GBRSMITH<<JOHN");
            String validLine2 = padTo44("1234567890GBR8501011M250101");
            assertFalse(MrzCorrector.validateTd3Format(invalidLine1, validLine2));
        }

        @Test
        @DisplayName("Should accept X as valid sex indicator (non-binary)")
        void shouldAcceptNonBinarySex() {
            String line1 = padTo44("P<GBRSMITH<<ALEX");
            String line2 = padTo44("1234567890GBR8501011X250101"); // X at position 20
            assertTrue(MrzCorrector.validateTd3Format(line1, line2));
        }

        @Test
        @DisplayName("Should reject invalid sex indicator")
        void shouldRejectInvalidSex() {
            String line1 = padTo44("P<GBRSMITH<<JOHN");
            // Put 'Z' at position 20 (sex field)
            String line2 = "1234567890GBR8501011Z250101" + "<".repeat(17); // Z at
                                                                           // position 20
            assertFalse(MrzCorrector.validateTd3Format(line1, line2));
        }

        // Helper to pad string to 44 chars
        private String padTo44(String s) {
            if (s.length() >= 44)
                return s.substring(0, 44);
            return s + "<".repeat(44 - s.length());
        }

    }

    @Nested
    @DisplayName("Integration Tests")
    class IntegrationTests {

        @Test
        @DisplayName("Should correct real-world LLM OCR error: wrong filler count")
        void shouldCorrectWrongFillerCount() {
            // Simulating LLM output with wrong number of '<' fillers
            String llmLine1 = "P<CHNZHANG<<XIAOMING<<<<<<<<<<<<"; // Only 32 chars,
                                                                  // missing 12 fillers
            String llmLine2 = "E123456780CHN9001012M3001015<<<<<<<<<<<<<<<<<0"; // 46
                                                                                // chars,
                                                                                // 2 extra

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(llmLine1, llmLine2);

            assertEquals(44, result.line1().length());
            assertEquals(44, result.line2().length());
            assertTrue(result.corrected());
            assertTrue(result.corrections()
                .stream()
                .anyMatch(c -> c.contains("padded") || c.contains("truncated") || c.contains("inserted")
                        || c.contains("removed")));
        }

        @Test
        @DisplayName("Should correct Chinese passport MRZ with missing character in personal number region")
        void shouldCorrectChinesePassportMissingCharacter() {
            // Real-world case: LLM output has 43 chars instead of 44
            // LLM incorrectly added extra '<' and lost digits at the end
            // LLM output: E729620864CHN8810193M2608293NFMFKNFC<<<<A74 (43 chars)
            // Correct: E729620864CHN8810193M2608293NFMFKNFC<<<A948 (44 chars)
            String llmLine1 = "POCHNZHANG<<XUN<<<<<<<<<<<<<<<<<<<<<<<<<<<<<";
            String llmLine2 = "E729620864CHN8810193M2608293NFMFKNFC<<<<A74"; // 43 chars -
                                                                             // WRONG

            assertEquals(43, llmLine2.length(), "Test setup: LLM line2 should be 43 chars");

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(llmLine1, llmLine2);

            // Line 2 should be corrected to 44 chars
            assertEquals(44, result.line2().length(), "Corrected line2 should be 44 chars");
            assertTrue(result.corrected(), "Should be marked as corrected");

            // The structured data section (0-27) should be preserved
            assertEquals("E729620864CHN8810193M2608293", result.line2().substring(0, 28),
                    "Data section (passport, nationality, DOB, sex, expiry) should be preserved");

            // The last 2 characters should be the original check digits (A7 or corrected)
            // NOT '<' characters from padding at the end
            String lastTwo = result.line2().substring(42, 44);
            assertFalse(lastTwo.contains("<"),
                    "Last 2 positions (check digits) should not be filler characters. Got: " + lastTwo);

            // Personal number region should have fillers inserted
            String personalNumber = result.line2().substring(28, 42);
            assertEquals(14, personalNumber.length(), "Personal number region should be 14 chars");
            assertTrue(
                    result.corrections()
                        .stream()
                        .anyMatch(c -> c.contains("inserted") && c.contains("personal number")),
                    "Should indicate filler insertion in personal number region");

            System.out.println("Original (43 chars): " + llmLine2);
            System.out.println("Corrected (44 chars): " + result.line2());
            System.out.println("Corrections: " + result.corrections());
        }

        @Test
        @DisplayName("Should insert filler in consecutive '<' sequence, not between alphanumeric chars")
        void shouldInsertFillerInConsecutiveSequence() {
            // Bug fix test: OCR typically loses consecutive '<' characters
            // Input has 43 chars (missing 1), the fix should add '<' to the '<<<'
            // sequence
            // NOT between 'A9' and '48'
            String line1 = "P<CHNZHANG<<XUN<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<";
            String line2 = "E729620864CHN8810193M2608293NFMFKNFC<<<A948"; // 43 chars

            assertEquals(43, line2.length(), "Test setup: line2 should be 43 chars");

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1, line2);

            assertEquals(44, result.line2().length(), "Corrected line2 should be 44 chars");

            // The fix should extend '<<<' to '<<<<', not insert between A9 and 48
            // Expected: E729620864CHN8810193M2608293NFMFKNFC<<<<A948
            // Wrong: E729620864CHN8810193M2608293NFMFKNFC<<<A9<48
            String personalNumber = result.line2().substring(28, 42);
            assertTrue(personalNumber.contains("<<<<"),
                    "Should have 4 consecutive '<' after extending the sequence. Got: " + personalNumber);
            assertTrue(personalNumber.endsWith("A9"),
                    "Personal number should end with 'A9' (alphanumeric preserved). Got: " + personalNumber);

            // Check digits should be '48', not '<48' or '9<48'
            String checkDigits = result.line2().substring(42, 44);
            assertEquals("48", checkDigits, "Check digits should be '48'. Got: " + checkDigits);

            System.out.println("Original (43 chars): " + line2);
            System.out.println("Corrected (44 chars): " + result.line2());
            System.out.println("Personal number region: " + personalNumber);
        }

        @Test
        @DisplayName("Should handle TD3 line2 with extra fillers in personal number region")
        void shouldHandleExtraFillersInPersonalNumber() {
            // Line2 with 45 chars (1 extra filler in personal number region)
            String line1 = "P<CHNZHANG<<XUN<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<";
            String line2 = "E729620864CHN8810193M2608293NFMFKNFC<<<<<A948"; // 45 chars (5
                                                                            // fillers
                                                                            // instead of
                                                                            // 3)

            assertEquals(45, line2.length(), "Test setup: line2 should be 45 chars");

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1, line2);

            assertEquals(44, result.line2().length(), "Corrected line2 should be 44 chars");
            assertTrue(result.corrected());

            // Check digits should be preserved at the end
            String lastTwo = result.line2().substring(42, 44);
            assertEquals("48", lastTwo, "Check digits should be preserved");

            System.out.println("Original (45 chars): " + line2);
            System.out.println("Corrected (44 chars): " + result.line2());
        }

        @Test
        @DisplayName("Should correct real-world LLM OCR error: O/0 confusion")
        void shouldCorrectOZeroConfusion() {
            // LLM confused 'O' with '0' in nationality code
            String line2WithConfusion = "1234567897GB08501011M2501011234567890123456<<4";
            // ^ should be 'R' but let's test digit in letter zone

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(VALID_LINE1, line2WithConfusion);

            // The '0' in nationality position should be corrected to 'O'
            String nationality = result.line2().substring(10, 13);
            assertEquals("GBO", nationality); // 0 -> O correction
        }

        @Test
        @DisplayName("Should handle multiple simultaneous errors")
        void shouldHandleMultipleErrors() {
            // Multiple issues: short length, character confusion, variant fillers
            String badLine1 = "P<GBR0SMITH＜＜JOHN"; // Short, digit in name, variant filler
            String badLine2 = "I234567890CHN9OOI0I2M"; // Letters in digit zones

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(badLine1, badLine2);

            assertEquals(44, result.line1().length());
            assertEquals(44, result.line2().length());
            assertTrue(result.corrected());
            assertTrue(result.corrections().size() >= 2);
        }

    }

    @Nested
    @DisplayName("Format Detection Tests")
    class FormatDetectionTests {

        @Test
        @DisplayName("Should detect TD3 passport format")
        void shouldDetectTd3Format() {
            // Create 44-char lines
            String line1 = padToLength("P<GBRSMITH<<JOHN", 44);
            String line2 = padToLength("1234567890GBR8501011M250101", 44);
            MrzCorrector.MrzFormat format = MrzCorrector.detectFormat(line1, line2, null);
            assertEquals(MrzCorrector.MrzFormat.TD3, format);
        }

        @Test
        @DisplayName("Should detect TD2 format by line length")
        void shouldDetectTd2Format() {
            // Create 36-char lines (TD2 standard)
            String line1 = padToLength("I<UTOERIKSSON<<ANNA", 36);
            String line2 = padToLength("D231458907UTO7408122F", 36);
            MrzCorrector.MrzFormat format = MrzCorrector.detectFormat(line1, line2, null);
            assertEquals(MrzCorrector.MrzFormat.TD2, format);
        }

        @Test
        @DisplayName("Should detect TD1 format when line3 is present")
        void shouldDetectTd1FormatWithLine3() {
            // Create 30-char lines (TD1 standard)
            String line1 = padToLength("I<UTOD23145890", 30);
            String line2 = padToLength("7408122F1204159UTO", 30);
            String line3 = padToLength("ERIKSSON<<ANNA", 30);
            MrzCorrector.MrzFormat format = MrzCorrector.detectFormat(line1, line2, line3);
            assertEquals(MrzCorrector.MrzFormat.TD1, format);
        }

        @Test
        @DisplayName("Should default to TD3 for ambiguous passport-like input")
        void shouldDefaultToTd3ForAmbiguousInput() {
            // Short input that starts with P
            MrzCorrector.MrzFormat format = MrzCorrector.detectFormat("P<GBRTEST", "1234", null);
            assertEquals(MrzCorrector.MrzFormat.TD3, format);
        }

        private String padToLength(String s, int len) {
            if (s.length() >= len)
                return s.substring(0, len);
            return s + "<".repeat(len - s.length());
        }

    }

    @Nested
    @DisplayName("TD2 Format Tests")
    class Td2FormatTests {

        @Test
        @DisplayName("Should correct TD2 line lengths")
        void shouldCorrectTd2LineLengths() {
            String shortLine1 = "I<UTOERIKSSON<<ANNA"; // Too short
            String shortLine2 = "D231458907UTO7408122F"; // Too short

            MrzCorrector.CorrectionResult result = MrzCorrector.correctTd2Lines(shortLine1, shortLine2);

            assertEquals(36, result.line1().length());
            assertEquals(36, result.line2().length());
            assertEquals(MrzCorrector.MrzFormat.TD2, result.format());
            assertTrue(result.corrected());
        }

        @Test
        @DisplayName("Should validate TD2 format")
        void shouldValidateTd2Format() {
            // Create proper 36-char TD2 lines
            String line1 = padToLength("I<UTOERIKSSON<<ANNA<MARIA", 36);
            String line2 = padToLength("D231458907UTO7408122F1204159", 36);
            assertTrue(MrzCorrector.validateTd2Format(line1, line2));
        }

        private String padToLength(String s, int len) {
            if (s.length() >= len)
                return s.substring(0, len);
            return s + "<".repeat(len - s.length());
        }

    }

    @Nested
    @DisplayName("TD1 Format Tests")
    class Td1FormatTests {

        @Test
        @DisplayName("Should correct TD1 line lengths")
        void shouldCorrectTd1LineLengths() {
            String shortLine1 = "I<UTOD231458907"; // Too short
            String shortLine2 = "7408122F1204159UTO"; // Too short
            String shortLine3 = "ERIKSSON<<ANNA"; // Too short

            MrzCorrector.CorrectionResult result = MrzCorrector.correctTd1Lines(shortLine1, shortLine2, shortLine3);

            assertEquals(30, result.line1().length());
            assertEquals(30, result.line2().length());
            assertEquals(30, result.line3().length());
            assertEquals(MrzCorrector.MrzFormat.TD1, result.format());
            assertTrue(result.corrected());
        }

        @Test
        @DisplayName("Should validate TD1 format")
        void shouldValidateTd1Format() {
            // Create proper 30-char TD1 lines
            String line1 = padToLength("I<UTOD23145890", 30);
            String line2 = padToLength("7408122F1204159UTO", 30); // Sex at position 7
            String line3 = padToLength("ERIKSSON<<ANNA<MARIA", 30); // Name with <<
            assertTrue(MrzCorrector.validateTd1Format(line1, line2, line3));
        }

        @Test
        @DisplayName("Should handle TD1 with all three lines")
        void shouldHandleTd1ThreeLines() {
            Map<String, Object> mrzData = new HashMap<>();
            mrzData.put("line1", padToLength("I<UTOD23145890", 30));
            mrzData.put("line2", padToLength("7408122F1204159UTO", 30));
            mrzData.put("line3", padToLength("ERIKSSON<<ANNA", 30));

            Map<String, Object> result = MrzCorrector.correctMrzData(mrzData);

            assertNotNull(result);
            assertNotNull(result.get("line3"));
            assertEquals(30, ((String) result.get("line1")).length());
            assertEquals(30, ((String) result.get("line2")).length());
            assertEquals(30, ((String) result.get("line3")).length());
        }

        private String padToLength(String s, int len) {
            if (s.length() >= len)
                return s.substring(0, len);
            return s + "<".repeat(len - s.length());
        }

    }

    @Nested
    @DisplayName("Global Passport Compatibility Tests")
    class GlobalPassportTests {

        @Test
        @DisplayName("Should handle Chinese passport (CHN)")
        void shouldHandleChinesePassport() {
            String line1 = "P<CHNZHANG<<XIAOMING<<<<<<<<<<<<<<<<<<<<<<<<";
            String line2 = "E123456780CHN9001012M3001015<<<<<<<<<<<<<<00";

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1, line2);

            assertEquals(44, result.line1().length());
            assertEquals(44, result.line2().length());
            assertEquals(MrzCorrector.MrzFormat.TD3, result.format());
            assertTrue(result.line2().contains("CHN")); // Nationality preserved
        }

        @Test
        @DisplayName("Should handle US passport (USA)")
        void shouldHandleUsPassport() {
            String line1 = "P<USASMITH<<JOHN<WILLIAM<<<<<<<<<<<<<<<<<<<<";
            String line2 = "5201234560USA8501011M2501011234567890123456<<8";

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1, line2);

            assertEquals(44, result.line1().length());
            assertEquals(44, result.line2().length());
            assertTrue(result.line2().contains("USA"));
        }

        @Test
        @DisplayName("Should handle Indian passport (IND)")
        void shouldHandleIndianPassport() {
            String line1 = "P<INDKUMAR<<RAJESH<<<<<<<<<<<<<<<<<<<<<<<<<<";
            String line2 = "J12345678<IND8501011M2501011234567890123456<<6";

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1, line2);

            assertEquals(44, result.line1().length());
            assertEquals(44, result.line2().length());
            assertTrue(result.line2().contains("IND"));
        }

        @Test
        @DisplayName("Should handle German passport (DEU)")
        void shouldHandleGermanPassport() {
            String line1 = "P<DEUMUELLER<<HANS<PETER<<<<<<<<<<<<<<<<<<<";
            String line2 = "C01234567<DEU8501011M2501011234567890123456<<2";

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1, line2);

            assertEquals(44, result.line1().length());
            assertEquals(44, result.line2().length());
            assertTrue(result.line2().contains("DEU"));
        }

        @Test
        @DisplayName("Should handle Japanese passport (JPN)")
        void shouldHandleJapanesePassport() {
            String line1 = "P<JPNTANAKA<<TARO<<<<<<<<<<<<<<<<<<<<<<<<<<<";
            String line2 = "TZ12345678JPN8501011M2501011234567890123456<<0";

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1, line2);

            assertEquals(44, result.line1().length());
            assertEquals(44, result.line2().length());
            assertTrue(result.line2().contains("JPN"));
        }

        @Test
        @DisplayName("Should handle passport with X sex indicator (non-binary)")
        void shouldHandleNonBinarySex() {
            String line1 = "P<GBRSMITH<<ALEX<<<<<<<<<<<<<<<<<<<<<<<<<<<<";
            String line2 = "1234567897GBR8501011X2501011234567890123456<<4";

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1, line2);

            assertTrue(result.valid());
            assertEquals('X', result.line2().charAt(20));
        }

        @Test
        @DisplayName("Should handle passports with special characters in name (normalized)")
        void shouldHandleSpecialCharacterNames() {
            // Note: MRZ uses transliteration, special chars become standard letters
            String line1 = "P<FRADU<PONT<<MARIE<HELENE<<<<<<<<<<<<<<<<<";
            String line2 = "12FR345670FRA8501012F2501011234567890123456<<0";

            MrzCorrector.CorrectionResult result = MrzCorrector.correctMrzLines(line1, line2);

            assertEquals(44, result.line1().length());
            assertEquals(44, result.line2().length());
        }

    }

    @Nested
    @DisplayName("Multi-Format Data Map Tests")
    class MultiFormatDataMapTests {

        @Test
        @DisplayName("Should auto-detect and correct TD3 from data map")
        void shouldAutoDetectTd3() {
            Map<String, Object> mrzData = new HashMap<>();
            mrzData.put("line1", "P<GBRSMITH<<JOHN<<<<<<<<<<<<<<<"); // Short TD3
            mrzData.put("line2", VALID_TD3_LINE2);

            Map<String, Object> result = MrzCorrector.correctMrzData(mrzData);

            assertNotNull(result);
            assertEquals(44, ((String) result.get("line1")).length());
            assertEquals(44, ((String) result.get("line2")).length());
        }

        @Test
        @DisplayName("Should auto-detect and correct TD1 from data map")
        void shouldAutoDetectTd1() {
            Map<String, Object> mrzData = new HashMap<>();
            mrzData.put("line1", VALID_TD1_LINE1);
            mrzData.put("line2", VALID_TD1_LINE2);
            mrzData.put("line3", VALID_TD1_LINE3);

            Map<String, Object> result = MrzCorrector.correctMrzData(mrzData);

            assertNotNull(result);
            assertEquals(30, ((String) result.get("line1")).length());
            assertEquals(30, ((String) result.get("line2")).length());
            assertEquals(30, ((String) result.get("line3")).length());
        }

        @Test
        @DisplayName("Should correct very short lines by padding")
        void shouldCorrectVeryShortLinesByPadding() {
            Map<String, Object> mrzData = new HashMap<>();
            mrzData.put("line1", "P<GBR"); // Very short, needs padding
            mrzData.put("line2", "123");

            Map<String, Object> result = MrzCorrector.correctMrzData(mrzData);

            assertNotNull(result);
            // Short lines should be padded to standard length (44 for TD3)
            assertEquals(44, ((String) result.get("line1")).length());
            assertEquals(44, ((String) result.get("line2")).length());
        }

    }

}
