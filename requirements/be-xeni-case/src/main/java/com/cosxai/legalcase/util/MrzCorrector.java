package com.cosxai.legalcase.util;

import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * MRZ (Machine Readable Zone) correction utility for travel documents.
 *
 * Supports all ICAO 9303 standard formats used worldwide: - TD1 (ID Cards): 3 lines × 30
 * characters (used by national ID cards, some residence permits) - TD2 (ID Cards
 * variant): 2 lines × 36 characters (used by some older passports, visas) - TD3
 * (Passports): 2 lines × 44 characters (standard passport format globally)
 *
 * Handles common LLM OCR errors including: - Incorrect number of '<' filler characters -
 * Mixed-up similar characters (0/O, 1/I/L, 8/B, 5/S) - Missing or extra characters -
 * Invalid check digits - Various Unicode filler character representations
 *
 * TD3 (Passport) Format: Line 1: P<ISSUING_COUNTRY<SURNAME<<GIVEN_NAMES<<<<<<<<<<<<<<
 * Line 2:
 * PASSPORT_NO[CHK]NATIONALITY[DOB][CHK][SEX][EXPIRY][CHK][PERSONAL_NO][CHK][OVERALL_CHK]
 *
 * TD2 Format: Line 1: I<ISSUING_COUNTRY<SURNAME<<GIVEN_NAMES<<<<<<<< Line 2:
 * DOCUMENT_NO[CHK]NATIONALITY[DOB][CHK][SEX][EXPIRY][CHK][OPTIONAL][OVERALL_CHK]
 *
 * TD1 Format: Line 1: I<ISSUING_COUNTRY<DOCUMENT_NO<<<<<<<<<<<<<<< Line 2:
 * [DOB][CHK][SEX][EXPIRY][CHK]NATIONALITY[OPTIONAL][CHK] Line 3:
 * SURNAME<<GIVEN_NAMES<<<<<<<<<<<<<<<<<<<<<<
 *
 * References: - ICAO Doc 9303 Part 3 (TD1), Part 4 (TD2), Part 5 (TD3) - ISO 3166-1
 * alpha-3 country codes
 */
@Slf4j
public final class MrzCorrector {

    private MrzCorrector() {
        // Utility class
    }

    /**
     * MRZ format types per ICAO 9303 standard.
     */
    public enum MrzFormat {

        TD1(30, 3), // ID cards: 3 lines × 30 chars
        TD2(36, 2), // Some passports/visas: 2 lines × 36 chars
        TD3(44, 2); // Standard passports: 2 lines × 44 chars

        private final int lineLength;

        private final int lineCount;

        MrzFormat(int lineLength, int lineCount) {
            this.lineLength = lineLength;
            this.lineCount = lineCount;
        }

        public int getLineLength() {
            return lineLength;
        }

        public int getLineCount() {
            return lineCount;
        }

    }

    // Format constants
    public static final int TD1_LINE_LENGTH = 30;

    public static final int TD2_LINE_LENGTH = 36;

    public static final int TD3_LINE_LENGTH = 44;

    public static final int TD1_LINES = 3;

    public static final int TD2_LINES = 2;

    public static final int TD3_LINES = 2;

    // Character mappings for common OCR errors
    private static final Map<Character, Character> LETTER_ZONE_CORRECTIONS = Map.of('0', 'O', // Zero
                                                                                              // to
                                                                                              // letter
                                                                                              // O
            '1', 'I', // One to letter I
            '8', 'B', // Eight to letter B
            '5', 'S' // Five to letter S
    );

    private static final Map<Character, Character> DIGIT_ZONE_CORRECTIONS = Map.of('O', '0', // Letter
                                                                                             // O
                                                                                             // to
                                                                                             // zero
            'o', '0', // Lowercase o to zero
            'I', '1', // Letter I to one
            'l', '1', // Lowercase L to one
            'L', '1', // Uppercase L to one
            'B', '8', // Letter B to eight
            'S', '5', // Letter S to five
            'Z', '2', // Letter Z to two
            'G', '6' // Letter G to six
    );

    // MRZ check digit weights (7-3-1 pattern)
    private static final int[] CHECK_DIGIT_WEIGHTS = { 7, 3, 1 };

    // Regex patterns for validation - relaxed to handle global passport variations
    private static final Pattern TD3_LINE1_PATTERN = Pattern.compile("^P[A-Z<][A-Z]{3}[A-Z<]{39}$");

    private static final Pattern TD3_LINE2_PATTERN = Pattern
        .compile("^[A-Z0-9<]{9}[0-9][A-Z]{3}[0-9]{6}[0-9][MF<X][0-9]{6}[0-9][A-Z0-9<]{14}[0-9][0-9]$");

    // TD2 patterns
    private static final Pattern TD2_LINE1_PATTERN = Pattern.compile("^[ACIPR][A-Z<][A-Z]{3}[A-Z<]{31}$");

    // TD1 patterns
    private static final Pattern TD1_LINE1_PATTERN = Pattern.compile("^[ACIPR][A-Z<][A-Z]{3}[A-Z0-9<]{24}$");

    /**
     * Result of MRZ correction operation.
     */
    public record CorrectionResult(String line1, String line2, String line3, // For TD1
                                                                             // format (3
                                                                             // lines)
            MrzFormat format, boolean corrected, boolean valid, List<String> corrections, double confidence) {
        public static CorrectionResult unchanged(String line1, String line2, String line3, MrzFormat format,
                boolean valid) {
            return new CorrectionResult(line1, line2, line3, format, false, valid, List.of(), valid ? 1.0 : 0.5);
        }

        public static CorrectionResult corrected(String line1, String line2, String line3, MrzFormat format,
                boolean valid, List<String> corrections, double confidence) {
            return new CorrectionResult(line1, line2, line3, format, true, valid, corrections, confidence);
        }

        // Convenience constructor for TD2/TD3 (2-line formats)
        public static CorrectionResult unchanged(String line1, String line2, MrzFormat format, boolean valid) {
            return unchanged(line1, line2, null, format, valid);
        }

        public static CorrectionResult corrected(String line1, String line2, MrzFormat format, boolean valid,
                List<String> corrections, double confidence) {
            return corrected(line1, line2, null, format, valid, corrections, confidence);
        }
    }

    /**
     * Detect MRZ format based on line lengths and content patterns.
     * @param line1 First line of MRZ
     * @param line2 Second line of MRZ (may be null for incomplete data)
     * @param line3 Third line of MRZ (only for TD1, may be null)
     * @return Detected MRZ format, defaults to TD3 for passports
     */
    public static MrzFormat detectFormat(String line1, String line2, String line3) {
        // Clean inputs for detection
        String clean1 = line1 != null ? cleanMrzInput(line1) : "";
        String clean2 = line2 != null ? cleanMrzInput(line2) : "";
        String clean3 = line3 != null ? cleanMrzInput(line3) : "";

        // TD1 detection: 3 lines present OR line lengths around 30
        if (!clean3.isEmpty()
                || (clean1.length() >= 28 && clean1.length() <= 32 && clean2.length() >= 28 && clean2.length() <= 32)) {
            return MrzFormat.TD1;
        }

        // TD3 detection: Line 1 starts with 'P' (passport) and lengths around 44
        if (clean1.startsWith("P") && clean1.length() >= 40) {
            return MrzFormat.TD3;
        }

        // TD2 detection: Line lengths around 36 OR first char is I/A/C (ID card types)
        if (clean1.length() >= 34 && clean1.length() <= 38) {
            return MrzFormat.TD2;
        }

        // Check document type character for further detection
        if (!clean1.isEmpty()) {
            char docType = clean1.charAt(0);
            // P = Passport (TD3), I/A/C = ID/Travel Document (could be TD1 or TD2)
            if (docType == 'P') {
                return MrzFormat.TD3;
            }
        }

        // Default to TD3 for passport processing context
        return MrzFormat.TD3;
    }

    /**
     * Correct MRZ data extracted by LLM. Supports TD1, TD2, and TD3 formats automatically
     * detected from input.
     * @param mrzData Map containing "line1", "line2" keys, and optionally "line3" for TD1
     * @return Corrected MRZ data map with correction metadata
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> correctMrzData(Map<String, Object> mrzData) {
        if (mrzData == null) {
            return null;
        }

        String line1 = getStringValue(mrzData, "line1");
        String line2 = getStringValue(mrzData, "line2");
        String line3 = getStringValue(mrzData, "line3"); // TD1 only

        if (line1 == null && line2 == null) {
            log.debug("No MRZ lines found in data");
            return mrzData;
        }

        // Detect format and correct accordingly
        MrzFormat format = detectFormat(line1, line2, line3);
        CorrectionResult result = correctMrzLinesForFormat(line1, line2, line3, format);

        // Build corrected MRZ data
        Map<String, Object> corrected = new HashMap<>(mrzData);
        if (result.line1() != null) {
            corrected.put("line1", result.line1());
        }
        if (result.line2() != null) {
            corrected.put("line2", result.line2());
        }
        if (result.line3() != null) {
            corrected.put("line3", result.line3());
        }

        // Add correction metadata
        if (result.corrected()) {
            log.info("MRZ corrected ({} format) with {} changes, confidence: {}", result.format(),
                    result.corrections().size(), result.confidence());
        }

        return corrected;
    }

    /**
     * Correct MRZ lines for a specific format.
     * @param line1 First MRZ line
     * @param line2 Second MRZ line
     * @param line3 Third MRZ line (TD1 only, null for TD2/TD3)
     * @param format The MRZ format to use for correction
     * @return Correction result
     */
    public static CorrectionResult correctMrzLinesForFormat(String line1, String line2, String line3,
            MrzFormat format) {
        return switch (format) {
            case TD1 -> correctTd1Lines(line1, line2, line3);
            case TD2 -> correctTd2Lines(line1, line2);
            case TD3 -> correctMrzLines(line1, line2);
        };
    }

    /**
     * Correct MRZ lines for TD3 passport format.
     * @param rawLine1 Raw MRZ line 1 (may have incorrect filler count)
     * @param rawLine2 Raw MRZ line 2 (may have incorrect filler count)
     * @return Correction result with corrected lines and metadata
     */
    public static CorrectionResult correctMrzLines(String rawLine1, String rawLine2) {
        List<String> corrections = new ArrayList<>();
        boolean anyChanged = false;

        // Step 1: Clean and normalize input
        String line1 = cleanMrzInput(rawLine1);
        String line2 = cleanMrzInput(rawLine2);

        if (!line1.equals(rawLine1) && rawLine1 != null) {
            corrections.add("Line1: normalized characters");
            anyChanged = true;
        }
        if (!line2.equals(rawLine2) && rawLine2 != null) {
            corrections.add("Line2: normalized characters");
            anyChanged = true;
        }

        // Step 2: Correct line lengths
        // For line1 (name line), padding at end is fine
        String correctedLine1 = correctLineLength(line1, TD3_LINE_LENGTH, true, "Line1", corrections);
        // For line2, use smart correction that handles personal number region
        String correctedLine2 = correctTd3Line2Length(line2, corrections);

        if (!correctedLine1.equals(line1)) {
            anyChanged = true;
        }
        if (!correctedLine2.equals(line2)) {
            anyChanged = true;
        }

        // Step 3: Apply context-aware character corrections
        String contextCorrectedLine1 = correctLine1Characters(correctedLine1, corrections);
        String contextCorrectedLine2 = correctTd3Line2Characters(correctedLine2, corrections);

        if (!contextCorrectedLine1.equals(correctedLine1)) {
            anyChanged = true;
        }
        if (!contextCorrectedLine2.equals(correctedLine2)) {
            anyChanged = true;
        }

        // Step 4: Validate and potentially fix check digits
        String finalLine2 = validateAndFixTd3CheckDigits(contextCorrectedLine2, corrections);
        if (!finalLine2.equals(contextCorrectedLine2)) {
            anyChanged = true;
        }

        // Step 5: Final validation
        boolean valid = validateTd3Format(contextCorrectedLine1, finalLine2);

        // Calculate confidence based on corrections made
        double confidence = calculateConfidence(corrections, valid);

        if (anyChanged) {
            log.debug("TD3 MRZ correction applied: {} changes, valid={}, confidence={}", corrections.size(), valid,
                    confidence);
            return CorrectionResult.corrected(contextCorrectedLine1, finalLine2, MrzFormat.TD3, valid, corrections,
                    confidence);
        }

        return CorrectionResult.unchanged(line1, line2, MrzFormat.TD3, valid);
    }

    /**
     * Correct MRZ lines for TD2 format (2 lines × 36 characters). Used by some older
     * passports, visas, and travel documents.
     *
     * TD2 Line 2 positions (0-based): - 0-8: Document number - 9: Check digit - 10-12:
     * Nationality - 13-18: Date of birth (YYMMDD) - 19: Check digit - 20: Sex - 21-26:
     * Expiry date (YYMMDD) - 27: Check digit - 28-34: Optional data - 35: Overall check
     * digit
     */
    public static CorrectionResult correctTd2Lines(String rawLine1, String rawLine2) {
        List<String> corrections = new ArrayList<>();
        boolean anyChanged = false;

        String line1 = cleanMrzInput(rawLine1);
        String line2 = cleanMrzInput(rawLine2);

        if (!line1.equals(rawLine1) && rawLine1 != null) {
            corrections.add("Line1: normalized characters");
            anyChanged = true;
        }
        if (!line2.equals(rawLine2) && rawLine2 != null) {
            corrections.add("Line2: normalized characters");
            anyChanged = true;
        }

        // Correct lengths to TD2 standard
        String correctedLine1 = correctLineLength(line1, TD2_LINE_LENGTH, true, "Line1", corrections);
        String correctedLine2 = correctLineLength(line2, TD2_LINE_LENGTH, false, "Line2", corrections);

        if (!correctedLine1.equals(line1))
            anyChanged = true;
        if (!correctedLine2.equals(line2))
            anyChanged = true;

        // Apply TD2-specific character corrections
        String contextCorrectedLine1 = correctLine1Characters(correctedLine1, corrections);
        String contextCorrectedLine2 = correctTd2Line2Characters(correctedLine2, corrections);

        if (!contextCorrectedLine1.equals(correctedLine1))
            anyChanged = true;
        if (!contextCorrectedLine2.equals(correctedLine2))
            anyChanged = true;

        // Validate and fix TD2 check digits
        String finalLine2 = validateAndFixTd2CheckDigits(contextCorrectedLine2, corrections);
        if (!finalLine2.equals(contextCorrectedLine2))
            anyChanged = true;

        boolean valid = validateTd2Format(contextCorrectedLine1, finalLine2);
        double confidence = calculateConfidence(corrections, valid);

        if (anyChanged) {
            log.debug("TD2 MRZ correction applied: {} changes, valid={}, confidence={}", corrections.size(), valid,
                    confidence);
            return CorrectionResult.corrected(contextCorrectedLine1, finalLine2, MrzFormat.TD2, valid, corrections,
                    confidence);
        }

        return CorrectionResult.unchanged(line1, line2, MrzFormat.TD2, valid);
    }

    /**
     * Correct MRZ lines for TD1 format (3 lines × 30 characters). Used by national ID
     * cards and residence permits.
     *
     * TD1 Line 2 positions (0-based): - 0-5: Date of birth (YYMMDD) - 6: Check digit - 7:
     * Sex - 8-13: Expiry date (YYMMDD) - 14: Check digit - 15-17: Nationality - 18-28:
     * Optional data - 29: Overall check digit
     */
    public static CorrectionResult correctTd1Lines(String rawLine1, String rawLine2, String rawLine3) {
        List<String> corrections = new ArrayList<>();
        boolean anyChanged = false;

        String line1 = cleanMrzInput(rawLine1);
        String line2 = cleanMrzInput(rawLine2);
        String line3 = cleanMrzInput(rawLine3);

        if (!line1.equals(rawLine1) && rawLine1 != null) {
            corrections.add("Line1: normalized characters");
            anyChanged = true;
        }
        if (!line2.equals(rawLine2) && rawLine2 != null) {
            corrections.add("Line2: normalized characters");
            anyChanged = true;
        }
        if (!line3.equals(rawLine3) && rawLine3 != null) {
            corrections.add("Line3: normalized characters");
            anyChanged = true;
        }

        // Correct lengths to TD1 standard
        String correctedLine1 = correctLineLength(line1, TD1_LINE_LENGTH, false, "Line1", corrections);
        String correctedLine2 = correctLineLength(line2, TD1_LINE_LENGTH, false, "Line2", corrections);
        String correctedLine3 = correctLineLength(line3, TD1_LINE_LENGTH, true, "Line3", corrections);

        if (!correctedLine1.equals(line1))
            anyChanged = true;
        if (!correctedLine2.equals(line2))
            anyChanged = true;
        if (!correctedLine3.equals(line3))
            anyChanged = true;

        // Apply TD1-specific character corrections
        String contextCorrectedLine1 = correctTd1Line1Characters(correctedLine1, corrections);
        String contextCorrectedLine2 = correctTd1Line2Characters(correctedLine2, corrections);
        String contextCorrectedLine3 = correctLine1Characters(correctedLine3, corrections); // Name
                                                                                            // line,
                                                                                            // letter
                                                                                            // zone

        if (!contextCorrectedLine1.equals(correctedLine1))
            anyChanged = true;
        if (!contextCorrectedLine2.equals(correctedLine2))
            anyChanged = true;
        if (!contextCorrectedLine3.equals(correctedLine3))
            anyChanged = true;

        // Validate and fix TD1 check digits
        String finalLine2 = validateAndFixTd1CheckDigits(contextCorrectedLine1, contextCorrectedLine2, corrections);
        if (!finalLine2.equals(contextCorrectedLine2))
            anyChanged = true;

        boolean valid = validateTd1Format(contextCorrectedLine1, finalLine2, contextCorrectedLine3);
        double confidence = calculateConfidence(corrections, valid);

        if (anyChanged) {
            log.debug("TD1 MRZ correction applied: {} changes, valid={}, confidence={}", corrections.size(), valid,
                    confidence);
            return CorrectionResult.corrected(contextCorrectedLine1, finalLine2, contextCorrectedLine3, MrzFormat.TD1,
                    valid, corrections, confidence);
        }

        return CorrectionResult.unchanged(line1, line2, line3, MrzFormat.TD1, valid);
    }

    /**
     * Clean and normalize MRZ input. - Convert to uppercase - Remove whitespace -
     * Normalize various filler character representations to '<'
     */
    private static String cleanMrzInput(String input) {
        if (input == null) {
            return "";
        }

        return input.toUpperCase(Locale.ROOT)
            .replaceAll("\\s+", "") // Remove all whitespace
            .replaceAll("[<＜‹«〈❮‹〈]", "<") // Normalize filler characters
            .replaceAll("[\\u00AB\\u2039\\u276E]", "<") // More filler variants
            .replaceAll("[^A-Z0-9<]", ""); // Remove invalid characters
    }

    /**
     * Smart length correction for TD3 Line 2.
     *
     * TD3 Line 2 structure (44 chars): - Positions 0-8: Passport number (9 chars) -
     * Position 9: Passport number check digit - Positions 10-12: Nationality (3 chars) -
     * Positions 13-18: Date of birth YYMMDD (6 chars) - Position 19: DOB check digit -
     * Position 20: Sex (M/F/X) - Positions 21-26: Expiry date YYMMDD (6 chars) - Position
     * 27: Expiry check digit - Positions 28-41: Personal number (14 chars, can contain
     * fillers) - Position 42: Personal number check digit - Position 43: Overall check
     * digit
     *
     * When line is SHORT: Insert fillers in personal number region (28-41), not at end
     * When line is LONG: Remove excess fillers from personal number region
     * @param line The raw line 2 to correct
     * @param corrections List to record corrections
     * @return Corrected line with exact 44 character length
     */
    private static String correctTd3Line2Length(String line, List<String> corrections) {
        if (line == null || line.isEmpty()) {
            return "<".repeat(TD3_LINE_LENGTH);
        }

        int currentLength = line.length();

        if (currentLength == TD3_LINE_LENGTH) {
            return line;
        }

        // The structured data section is positions 0-27 (28 chars)
        // Personal number is positions 28-41 (14 chars)
        // Check digits at 42 and 43 (2 chars)
        final int DATA_SECTION_END = 28; // Personal number starts here
        final int PERSONAL_NUMBER_LENGTH = 14;
        final int CHECK_DIGIT_POSITIONS = 2;

        if (currentLength < TD3_LINE_LENGTH) {
            // Line is SHORT - need to insert characters
            int missing = TD3_LINE_LENGTH - currentLength;

            if (currentLength >= DATA_SECTION_END + CHECK_DIGIT_POSITIONS) {
                // We have enough to identify structure: insert fillers in personal number
                // region
                // Strategy: Insert fillers after any existing content in personal number
                // area
                // but before the last 2 characters (check digits)

                String dataSection = line.substring(0, DATA_SECTION_END);
                String remaining = line.substring(DATA_SECTION_END);

                // The remaining part should be: personal number + 2 check digits
                // If remaining is shorter than expected, we need to figure out where to
                // insert

                if (remaining.length() >= 2) {
                    // Last 2 chars are check digits
                    String checkDigits = remaining.substring(remaining.length() - 2);
                    String personalContent = remaining.substring(0, remaining.length() - 2);

                    // Insert fillers to make personal number section exactly 14 chars
                    int personalContentLength = personalContent.length();
                    int fillersNeeded = PERSONAL_NUMBER_LENGTH - personalContentLength;

                    if (fillersNeeded > 0) {
                        // Find a good insertion point - after existing content but before
                        // trailing fillers
                        int insertPoint = findFillerInsertionPoint(personalContent);
                        String newPersonalNumber = personalContent.substring(0, insertPoint) + "<".repeat(fillersNeeded)
                                + personalContent.substring(insertPoint);

                        String result = dataSection + newPersonalNumber + checkDigits;

                        // Verify length is correct
                        if (result.length() == TD3_LINE_LENGTH) {
                            corrections.add(String.format("Line2: inserted %d filler(s) in personal number region",
                                    fillersNeeded));
                            log.debug("TD3 Line2 length correction: inserted {} fillers at position {}", fillersNeeded,
                                    DATA_SECTION_END + insertPoint);
                            return result;
                        }
                    }
                }
            }

            // Fallback: simple padding at end (for very malformed input)
            String padded = line + "<".repeat(missing);
            corrections.add(String.format("Line2: padded from %d to %d chars", currentLength, TD3_LINE_LENGTH));
            return padded;

        }
        else {
            // Line is LONG - need to remove characters
            int excess = currentLength - TD3_LINE_LENGTH;

            if (currentLength >= DATA_SECTION_END + PERSONAL_NUMBER_LENGTH + CHECK_DIGIT_POSITIONS) {
                // Try to remove excess fillers from personal number region
                String dataSection = line.substring(0, DATA_SECTION_END);
                String personalSection = line.substring(DATA_SECTION_END, currentLength - CHECK_DIGIT_POSITIONS);
                String checkDigits = line.substring(currentLength - CHECK_DIGIT_POSITIONS);

                // Count fillers in personal section
                int fillerCount = countFillers(personalSection);

                if (fillerCount >= excess) {
                    // We can remove excess by reducing fillers
                    String reducedPersonal = removeExcessFillers(personalSection, excess, PERSONAL_NUMBER_LENGTH);
                    String result = dataSection + reducedPersonal + checkDigits;

                    if (result.length() == TD3_LINE_LENGTH) {
                        corrections.add(String.format("Line2: removed %d excess filler(s) from personal number region",
                                excess));
                        return result;
                    }
                }
            }

            // Fallback: simple truncation
            String truncated = line.substring(0, TD3_LINE_LENGTH);
            corrections.add(String.format("Line2: truncated from %d to %d chars", currentLength, TD3_LINE_LENGTH));
            return truncated;
        }
    }

    /**
     * Find the best position to insert filler characters in a string. In OCR scenarios,
     * consecutive '<' characters typically get lost, so we should insert into existing
     * consecutive '<' sequences rather than between alphanumeric characters.
     *
     * Strategy: 1. Find the longest consecutive sequence of '<' characters 2. Insert at
     * the end of that sequence 3. If no '<' sequence exists, insert after the last
     * non-filler character
     */
    private static int findFillerInsertionPoint(String s) {
        if (s == null || s.isEmpty()) {
            return 0;
        }

        // Find the longest consecutive '<' sequence
        int longestStart = -1;
        int longestLength = 0;
        int currentStart = -1;
        int currentLength = 0;

        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '<') {
                if (currentStart == -1) {
                    currentStart = i;
                    currentLength = 1;
                }
                else {
                    currentLength++;
                }
            }
            else {
                if (currentLength > longestLength) {
                    longestStart = currentStart;
                    longestLength = currentLength;
                }
                currentStart = -1;
                currentLength = 0;
            }
        }

        // Check if the last sequence is the longest
        if (currentLength > longestLength) {
            longestStart = currentStart;
            longestLength = currentLength;
        }

        // If we found a consecutive '<' sequence, insert at its end
        if (longestLength > 0) {
            return longestStart + longestLength;
        }

        // Fallback: insert after the last non-filler character
        for (int i = s.length() - 1; i >= 0; i--) {
            if (s.charAt(i) != '<') {
                return i + 1;
            }
        }
        return 0; // All fillers or empty, insert at beginning
    }

    /**
     * Count filler characters in a string.
     */
    private static int countFillers(String s) {
        int count = 0;
        for (char c : s.toCharArray()) {
            if (c == '<')
                count++;
        }
        return count;
    }

    /**
     * Remove excess filler characters from a string, targeting a specific length. Removes
     * fillers from the middle/end of the string, preserving content.
     */
    private static String removeExcessFillers(String s, int excessToRemove, int targetLength) {
        StringBuilder result = new StringBuilder();
        int fillersRemoved = 0;
        int contentChars = 0;

        // First, count non-filler content
        for (char c : s.toCharArray()) {
            if (c != '<')
                contentChars++;
        }

        // Calculate how many fillers we need to keep
        int fillersToKeep = targetLength - contentChars;
        int fillersKept = 0;

        // Build result, keeping content and limited fillers
        for (char c : s.toCharArray()) {
            if (c == '<') {
                if (fillersKept < fillersToKeep) {
                    result.append(c);
                    fillersKept++;
                }
                else {
                    fillersRemoved++;
                }
            }
            else {
                result.append(c);
            }
        }

        // Pad with remaining fillers if needed
        while (result.length() < targetLength) {
            result.append('<');
        }

        return result.toString();
    }

    /**
     * Generic line length correction for any MRZ format.
     * @param line The line to correct
     * @param targetLength The target length (30 for TD1, 36 for TD2, 44 for TD3)
     * @param isNameLine Whether this is a name-containing line (allows intelligent
     * truncation)
     * @param lineLabel Label for logging (e.g., "Line1", "Line2")
     * @param corrections List to record corrections
     * @return Corrected line with exact target length
     */
    private static String correctLineLength(String line, int targetLength, boolean isNameLine, String lineLabel,
            List<String> corrections) {
        if (line == null || line.isEmpty()) {
            return "<".repeat(targetLength);
        }

        int currentLength = line.length();

        if (currentLength == targetLength) {
            return line;
        }

        if (currentLength < targetLength) {
            // Pad with filler characters at the end
            String padded = line + "<".repeat(targetLength - currentLength);
            corrections.add(String.format("%s: padded from %d to %d chars", lineLabel, currentLength, targetLength));
            return padded;
        }

        // Line too long - intelligent truncation
        if (isNameLine) {
            // For name lines, find the content end and remove extra fillers
            int contentEnd = findLastNonFillerIndex(line);

            if (contentEnd < targetLength - 1) {
                // Content fits, just truncate extra fillers
                String truncated = line.substring(0, contentEnd + 1) + "<".repeat(targetLength - contentEnd - 1);
                corrections.add(String.format("%s: truncated from %d to %d chars (removed extra fillers)", lineLabel,
                        currentLength, targetLength));
                return truncated;
            }
        }

        // Content doesn't fit or not a name line - direct truncation
        String truncated = line.substring(0, targetLength);
        corrections.add(String.format("%s: truncated from %d to %d chars", lineLabel, currentLength, targetLength));
        return truncated;
    }

    /**
     * Apply context-aware character corrections to Line 1. Line 1 is mostly letters
     * except for filler characters.
     */
    private static String correctLine1Characters(String line1, List<String> corrections) {
        if (line1 == null || line1.length() != TD3_LINE_LENGTH) {
            return line1;
        }

        StringBuilder corrected = new StringBuilder();
        boolean hasCorrections = false;

        for (int i = 0; i < line1.length(); i++) {
            char c = line1.charAt(i);

            // Filler characters are valid
            if (c == '<') {
                corrected.append(c);
                continue;
            }

            // Position 0-1: Document type (letters only)
            // Position 2-4: Issuing country (letters only)
            // Position 5+: Name section (letters and fillers only)
            if (Character.isDigit(c) && LETTER_ZONE_CORRECTIONS.containsKey(c)) {
                char replacement = LETTER_ZONE_CORRECTIONS.get(c);
                corrected.append(replacement);
                if (!hasCorrections) {
                    corrections.add("Line1: corrected digit(s) in letter zone");
                    hasCorrections = true;
                }
            }
            else {
                corrected.append(c);
            }
        }

        return corrected.toString();
    }

    /**
     * Apply context-aware character corrections to TD3 Line 2. Line 2 has mixed letter
     * and digit zones.
     */
    private static String correctTd3Line2Characters(String line2, List<String> corrections) {
        if (line2 == null || line2.length() != TD3_LINE_LENGTH) {
            return line2;
        }

        StringBuilder corrected = new StringBuilder();
        boolean hasLetterCorrections = false;
        boolean hasDigitCorrections = false;

        for (int i = 0; i < line2.length(); i++) {
            char c = line2.charAt(i);
            boolean isDigitZone = isTd3Line2DigitZone(i);
            boolean isLetterZone = isTd3Line2LetterZone(i);

            if (c == '<') {
                corrected.append(c);
                continue;
            }

            if (isDigitZone && Character.isLetter(c)) {
                Character replacement = DIGIT_ZONE_CORRECTIONS.get(c);
                if (replacement != null) {
                    corrected.append(replacement);
                    if (!hasDigitCorrections) {
                        corrections.add("Line2: corrected letter(s) in digit zone");
                        hasDigitCorrections = true;
                    }
                }
                else {
                    corrected.append(c);
                }
            }
            else if (isLetterZone && Character.isDigit(c)) {
                Character replacement = LETTER_ZONE_CORRECTIONS.get(c);
                if (replacement != null) {
                    corrected.append(replacement);
                    if (!hasLetterCorrections) {
                        corrections.add("Line2: corrected digit(s) in letter zone");
                        hasLetterCorrections = true;
                    }
                }
                else {
                    corrected.append(c);
                }
            }
            else {
                corrected.append(c);
            }
        }

        return corrected.toString();
    }

    /**
     * Apply context-aware character corrections to TD2 Line 2.
     */
    private static String correctTd2Line2Characters(String line2, List<String> corrections) {
        if (line2 == null || line2.length() != TD2_LINE_LENGTH) {
            return line2;
        }

        StringBuilder corrected = new StringBuilder();
        boolean hasCorrections = false;

        for (int i = 0; i < line2.length(); i++) {
            char c = line2.charAt(i);
            boolean isDigitZone = isTd2Line2DigitZone(i);
            boolean isLetterZone = isTd2Line2LetterZone(i);

            if (c == '<') {
                corrected.append(c);
                continue;
            }

            if (isDigitZone && Character.isLetter(c)) {
                Character replacement = DIGIT_ZONE_CORRECTIONS.get(c);
                corrected.append(replacement != null ? replacement : c);
                hasCorrections = replacement != null;
            }
            else if (isLetterZone && Character.isDigit(c)) {
                Character replacement = LETTER_ZONE_CORRECTIONS.get(c);
                corrected.append(replacement != null ? replacement : c);
                hasCorrections = replacement != null;
            }
            else {
                corrected.append(c);
            }
        }

        if (hasCorrections) {
            corrections.add("Line2: corrected character(s) in wrong zone");
        }

        return corrected.toString();
    }

    /**
     * Apply context-aware character corrections to TD1 Line 1. TD1 Line 1 has document
     * number which can contain digits.
     */
    private static String correctTd1Line1Characters(String line1, List<String> corrections) {
        // TD1 Line 1 positions 5-14 contain document number (alphanumeric)
        // Most characters are letters or fillers, but document number can have digits
        return correctLine1Characters(line1, corrections); // Same as name line for now
    }

    /**
     * Apply context-aware character corrections to TD1 Line 2.
     */
    private static String correctTd1Line2Characters(String line2, List<String> corrections) {
        if (line2 == null || line2.length() != TD1_LINE_LENGTH) {
            return line2;
        }

        StringBuilder corrected = new StringBuilder();
        boolean hasCorrections = false;

        for (int i = 0; i < line2.length(); i++) {
            char c = line2.charAt(i);
            boolean isDigitZone = isTd1Line2DigitZone(i);
            boolean isLetterZone = isTd1Line2LetterZone(i);

            if (c == '<') {
                corrected.append(c);
                continue;
            }

            if (isDigitZone && Character.isLetter(c)) {
                Character replacement = DIGIT_ZONE_CORRECTIONS.get(c);
                corrected.append(replacement != null ? replacement : c);
                hasCorrections = replacement != null;
            }
            else if (isLetterZone && Character.isDigit(c)) {
                Character replacement = LETTER_ZONE_CORRECTIONS.get(c);
                corrected.append(replacement != null ? replacement : c);
                hasCorrections = replacement != null;
            }
            else {
                corrected.append(c);
            }
        }

        if (hasCorrections) {
            corrections.add("Line2: corrected character(s) in wrong zone");
        }

        return corrected.toString();
    }

    // ====== TD3 Zone Detection ======

    /**
     * TD3 Line 2 digit zones: - 9: Check digit (passport number) - 13-18: Date of birth
     * (YYMMDD) - 19: Check digit (DOB) - 21-26: Expiry date (YYMMDD) - 27: Check digit
     * (expiry) - 42: Check digit (personal number) - 43: Overall check digit
     */
    private static boolean isTd3Line2DigitZone(int position) {
        return position == 9 || (position >= 13 && position <= 19) || (position >= 21 && position <= 27)
                || position == 42 || position == 43;
    }

    /**
     * TD3 Line 2 letter zones: - 10-12: Nationality (ISO alpha-3) - 20: Sex (M/F/X)
     */
    private static boolean isTd3Line2LetterZone(int position) {
        return (position >= 10 && position <= 12) || position == 20;
    }

    // ====== TD2 Zone Detection ======

    /**
     * TD2 Line 2 digit zones: - 9: Check digit (document number) - 13-18: Date of birth
     * (YYMMDD) - 19: Check digit (DOB) - 21-26: Expiry date (YYMMDD) - 27: Check digit
     * (expiry) - 35: Overall check digit
     */
    private static boolean isTd2Line2DigitZone(int position) {
        return position == 9 || (position >= 13 && position <= 19) || (position >= 21 && position <= 27)
                || position == 35;
    }

    /**
     * TD2 Line 2 letter zones: - 10-12: Nationality (ISO alpha-3) - 20: Sex (M/F/X)
     */
    private static boolean isTd2Line2LetterZone(int position) {
        return (position >= 10 && position <= 12) || position == 20;
    }

    // ====== TD1 Zone Detection ======

    /**
     * TD1 Line 2 digit zones: - 0-5: Date of birth (YYMMDD) - 6: Check digit (DOB) -
     * 8-13: Expiry date (YYMMDD) - 14: Check digit (expiry) - 29: Overall check digit
     */
    private static boolean isTd1Line2DigitZone(int position) {
        return (position >= 0 && position <= 6) || (position >= 8 && position <= 14) || position == 29;
    }

    /**
     * TD1 Line 2 letter zones: - 7: Sex (M/F/X) - 15-17: Nationality (ISO alpha-3)
     */
    private static boolean isTd1Line2LetterZone(int position) {
        return position == 7 || (position >= 15 && position <= 17);
    }

    // ====== Check Digit Validation Methods ======

    /**
     * Validate TD3 check digits and report OCR errors.
     *
     * IMPORTANT: Check digits are used to DETECT OCR errors, not mask them. If check
     * digits don't validate, it indicates the OCR data is incorrect. We DO NOT
     * recalculate check digits blindly as that would hide OCR errors.
     *
     * We only recalculate check digits for positions where we have high confidence the
     * data is correct (e.g., passport number, DOB, expiry - which have strict formats).
     * For the personal number section (which may have been corrupted by filler
     * insertion), we preserve the original check digits and log a warning.
     */
    private static String validateAndFixTd3CheckDigits(String line2, List<String> corrections) {
        if (line2 == null || line2.length() != TD3_LINE_LENGTH) {
            return line2;
        }

        StringBuilder result = new StringBuilder(line2);
        List<String> validationErrors = new ArrayList<>();
        boolean hasCheckDigitFixes = false;

        // Position 9: Check digit for passport number (positions 0-8)
        // High confidence - passport numbers have strict format
        if (!validateCheckDigit(line2.substring(0, 9), line2.charAt(9))) {
            char expected = calculateCheckDigit(line2.substring(0, 9));
            validationErrors.add(String.format("passport[pos 9]: expected %c, got %c", expected, line2.charAt(9)));
            result.setCharAt(9, expected);
            hasCheckDigitFixes = true;
        }

        // Position 19: Check digit for DOB (positions 13-18)
        // High confidence - DOB has strict YYMMDD format
        if (!validateCheckDigit(line2.substring(13, 19), line2.charAt(19))) {
            char expected = calculateCheckDigit(line2.substring(13, 19));
            validationErrors.add(String.format("DOB[pos 19]: expected %c, got %c", expected, line2.charAt(19)));
            result.setCharAt(19, expected);
            hasCheckDigitFixes = true;
        }

        // Position 27: Check digit for expiry (positions 21-26)
        // High confidence - expiry has strict YYMMDD format
        if (!validateCheckDigit(line2.substring(21, 27), line2.charAt(27))) {
            char expected = calculateCheckDigit(line2.substring(21, 27));
            validationErrors.add(String.format("expiry[pos 27]: expected %c, got %c", expected, line2.charAt(27)));
            result.setCharAt(27, expected);
            hasCheckDigitFixes = true;
        }

        // Position 42: Check digit for personal number (positions 28-41)
        // LOW confidence - personal number may have OCR errors
        // DO NOT recalculate - preserve original to avoid masking OCR errors
        char personalCheckDigit = line2.charAt(42);
        char expectedPersonalCheck = calculateCheckDigit(line2.substring(28, 42));
        if (personalCheckDigit != expectedPersonalCheck) {
            validationErrors.add(String.format("personal[pos 42]: expected %c, got %c (POSSIBLE OCR ERROR - PRESERVED)",
                    expectedPersonalCheck, personalCheckDigit));
            log.warn(
                    "Personal number check digit mismatch - POSSIBLE OCR ERROR in MRZ data. "
                            + "Personal number: {}, check digit: {} (expected {}). "
                            + "Original check digit PRESERVED to avoid masking OCR error.",
                    line2.substring(28, 42), personalCheckDigit, expectedPersonalCheck);
            // DO NOT recalculate - preserve original check digit
            // This allows downstream validation to detect the OCR error
        }

        // Position 43: Overall check digit (composite of positions 0-9, 13-19, 21-27,
        // 28-42)
        // If personal number check digit failed, DON'T recalculate overall either
        // (recalculating would mask the OCR error)
        char overallCheckDigit = line2.charAt(43);
        String compositeData = line2.substring(0, 10) + line2.substring(13, 20) + line2.substring(21, 28)
                + result.substring(28, 43);
        char overallExpected = calculateCheckDigit(compositeData);
        if (overallCheckDigit != overallExpected) {
            if (personalCheckDigit != expectedPersonalCheck) {
                // Personal number has OCR error - don't recalculate overall, preserve
                // original
                validationErrors
                    .add(String.format("overall[pos 43]: expected %c, got %c (PRESERVED due to personal number error)",
                            overallExpected, overallCheckDigit));
                log.warn("Overall check digit mismatch - preserving original {} due to personal number OCR error",
                        overallCheckDigit);
            }
            else {
                // Personal number is OK, safe to fix overall check digit
                validationErrors.add(String.format("overall[pos 43]: expected %c, got %c (CORRECTED)", overallExpected,
                        overallCheckDigit));
                result.setCharAt(43, overallExpected);
                hasCheckDigitFixes = true;
            }
        }

        if (!validationErrors.isEmpty()) {
            log.debug("MRZ check digit validation errors: {}", validationErrors);
            corrections.add("Line2: corrected check digit(s) - " + validationErrors.size() + " error(s)");
        }

        return result.toString();
    }

    /**
     * Validate and fix TD2 check digits in Line 2.
     */
    private static String validateAndFixTd2CheckDigits(String line2, List<String> corrections) {
        if (line2 == null || line2.length() != TD2_LINE_LENGTH) {
            return line2;
        }

        StringBuilder result = new StringBuilder(line2);
        boolean hasCheckDigitFixes = false;

        // Position 9: Check digit for document number (positions 0-8)
        if (!validateCheckDigit(line2.substring(0, 9), line2.charAt(9))) {
            result.setCharAt(9, calculateCheckDigit(line2.substring(0, 9)));
            hasCheckDigitFixes = true;
        }

        // Position 19: Check digit for DOB (positions 13-18)
        if (!validateCheckDigit(line2.substring(13, 19), line2.charAt(19))) {
            result.setCharAt(19, calculateCheckDigit(line2.substring(13, 19)));
            hasCheckDigitFixes = true;
        }

        // Position 27: Check digit for expiry (positions 21-26)
        if (!validateCheckDigit(line2.substring(21, 27), line2.charAt(27))) {
            result.setCharAt(27, calculateCheckDigit(line2.substring(21, 27)));
            hasCheckDigitFixes = true;
        }

        if (hasCheckDigitFixes) {
            corrections.add("Line2: corrected check digit(s)");
        }

        return result.toString();
    }

    /**
     * Validate and fix TD1 check digits. TD1 has check digits in different positions than
     * TD2/TD3.
     */
    private static String validateAndFixTd1CheckDigits(String line1, String line2, List<String> corrections) {
        if (line2 == null || line2.length() != TD1_LINE_LENGTH) {
            return line2;
        }

        StringBuilder result = new StringBuilder(line2);
        boolean hasCheckDigitFixes = false;

        // Position 6: Check digit for DOB (positions 0-5)
        if (!validateCheckDigit(line2.substring(0, 6), line2.charAt(6))) {
            result.setCharAt(6, calculateCheckDigit(line2.substring(0, 6)));
            hasCheckDigitFixes = true;
        }

        // Position 14: Check digit for expiry (positions 8-13)
        if (!validateCheckDigit(line2.substring(8, 14), line2.charAt(14))) {
            result.setCharAt(14, calculateCheckDigit(line2.substring(8, 14)));
            hasCheckDigitFixes = true;
        }

        if (hasCheckDigitFixes) {
            corrections.add("Line2: corrected check digit(s)");
        }

        return result.toString();
    }

    /**
     * Calculate MRZ check digit using 7-3-1 weighting.
     */
    public static char calculateCheckDigit(String data) {
        int sum = 0;

        for (int i = 0; i < data.length(); i++) {
            int value = getMrzCharValue(data.charAt(i));
            sum += value * CHECK_DIGIT_WEIGHTS[i % 3];
        }

        return Character.forDigit(sum % 10, 10);
    }

    /**
     * Validate a check digit against its data.
     */
    public static boolean validateCheckDigit(String data, char checkDigit) {
        return calculateCheckDigit(data) == checkDigit;
    }

    /**
     * Get numeric value of MRZ character for check digit calculation. - Digits 0-9: face
     * value - Letters A-Z: 10-35 - Filler '<': 0
     */
    private static int getMrzCharValue(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'A' && c <= 'Z') {
            return c - 'A' + 10;
        }
        if (c == '<') {
            return 0;
        }
        // Unknown character - treat as 0
        return 0;
    }

    /**
     * Validate TD3 (passport) MRZ format.
     */
    public static boolean validateTd3Format(String line1, String line2) {
        if (line1 == null || line2 == null) {
            return false;
        }

        if (line1.length() != TD3_LINE_LENGTH || line2.length() != TD3_LINE_LENGTH) {
            return false;
        }

        // Line 1 should start with P (passport) and have << separator
        if (!line1.startsWith("P") || !line1.contains("<<")) {
            return false;
        }

        // Line 2 position 20: Sex (M, F, X, or <)
        char sex = line2.charAt(20);
        if (sex != 'M' && sex != 'F' && sex != 'X' && sex != '<') {
            return false;
        }

        return true;
    }

    /**
     * Validate TD2 MRZ format.
     */
    public static boolean validateTd2Format(String line1, String line2) {
        if (line1 == null || line2 == null) {
            return false;
        }

        if (line1.length() != TD2_LINE_LENGTH || line2.length() != TD2_LINE_LENGTH) {
            return false;
        }

        // Line 1 should have << separator for name
        if (!line1.contains("<<")) {
            return false;
        }

        // Line 2 position 20: Sex (M, F, X, or <)
        char sex = line2.charAt(20);
        if (sex != 'M' && sex != 'F' && sex != 'X' && sex != '<') {
            return false;
        }

        return true;
    }

    /**
     * Validate TD1 (ID card) MRZ format.
     */
    public static boolean validateTd1Format(String line1, String line2, String line3) {
        if (line1 == null || line2 == null || line3 == null) {
            return false;
        }

        if (line1.length() != TD1_LINE_LENGTH || line2.length() != TD1_LINE_LENGTH
                || line3.length() != TD1_LINE_LENGTH) {
            return false;
        }

        // Line 3 should have << separator for name
        if (!line3.contains("<<")) {
            return false;
        }

        // Line 2 position 7: Sex (M, F, X, or <)
        char sex = line2.charAt(7);
        if (sex != 'M' && sex != 'F' && sex != 'X' && sex != '<') {
            return false;
        }

        return true;
    }

    /**
     * Generic MRZ format validation (for backward compatibility).
     * @deprecated Use format-specific validation methods instead.
     */
    @Deprecated
    public static boolean validateMrzFormat(String line1, String line2) {
        return validateTd3Format(line1, line2);
    }

    /**
     * Find the index of the last non-filler character.
     */
    private static int findLastNonFillerIndex(String s) {
        for (int i = s.length() - 1; i >= 0; i--) {
            if (s.charAt(i) != '<') {
                return i;
            }
        }
        return -1;
    }

    /**
     * Calculate confidence score based on corrections made.
     */
    private static double calculateConfidence(List<String> corrections, boolean valid) {
        if (!valid) {
            return 0.3;
        }

        if (corrections.isEmpty()) {
            return 1.0;
        }

        // Each correction reduces confidence slightly
        double penalty = corrections.size() * 0.1;
        return Math.max(0.5, 1.0 - penalty);
    }

    /**
     * Get string value from map with case-insensitive key lookup.
     */
    private static String getStringValue(Map<String, Object> map, String key) {
        if (map == null || key == null) {
            return null;
        }

        // Try exact match
        Object value = map.get(key);
        if (value instanceof String s) {
            return s;
        }

        // Try case-insensitive
        String lowerKey = key.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (entry.getKey().toLowerCase(Locale.ROOT).equals(lowerKey)) {
                if (entry.getValue() instanceof String s) {
                    return s;
                }
            }
        }

        return null;
    }

    /**
     * Parse passport number from corrected MRZ Line 2.
     * @param line2 Corrected MRZ line 2
     * @return Passport number (positions 0-8, fillers removed)
     */
    public static String parsePassportNumber(String line2) {
        if (line2 == null || line2.length() < 9) {
            return null;
        }
        return line2.substring(0, 9).replace("<", "").trim();
    }

    /**
     * Parse nationality code from corrected MRZ Line 2.
     * @param line2 Corrected MRZ line 2
     * @return ISO 3166-1 alpha-3 nationality code (positions 10-12)
     */
    public static String parseNationality(String line2) {
        if (line2 == null || line2.length() < 13) {
            return null;
        }
        return line2.substring(10, 13).replace("<", "").trim();
    }

    /**
     * Parse date of birth from corrected MRZ Line 2.
     * @param line2 Corrected MRZ line 2
     * @return Date in YYMMDD format (positions 13-18)
     */
    public static String parseDateOfBirth(String line2) {
        if (line2 == null || line2.length() < 19) {
            return null;
        }
        return line2.substring(13, 19);
    }

    /**
     * Parse expiry date from corrected MRZ Line 2.
     * @param line2 Corrected MRZ line 2
     * @return Date in YYMMDD format (positions 21-26)
     */
    public static String parseExpiryDate(String line2) {
        if (line2 == null || line2.length() < 27) {
            return null;
        }
        return line2.substring(21, 27);
    }

    /**
     * Parse sex from corrected MRZ Line 2.
     * @param line2 Corrected MRZ line 2
     * @return "Male", "Female", or null
     */
    public static String parseSex(String line2) {
        if (line2 == null || line2.length() < 21) {
            return null;
        }
        return switch (line2.charAt(20)) {
            case 'M' -> "Male";
            case 'F' -> "Female";
            default -> null;
        };
    }

    /**
     * Parse names from corrected MRZ Line 1.
     * @param line1 Corrected MRZ line 1
     * @return Array [surname, givenNames], or null
     */
    public static String[] parseNames(String line1) {
        if (line1 == null || line1.length() < TD3_LINE_LENGTH) {
            return null;
        }

        // Find the << separator between surname and given names
        int doubleSep = line1.indexOf("<<");
        if (doubleSep < 5) { // Minimum: P<XXX<<
            return null;
        }

        // Surname starts at position 5 (after P<XXX)
        String surnameSection = line1.substring(5, doubleSep);
        String givenSection = line1.substring(doubleSep + 2);

        // Convert single < to space, trim trailing fillers
        String surname = surnameSection.replace('<', ' ').trim();
        String given = givenSection.replace('<', ' ').trim();

        if (surname.isEmpty() && given.isEmpty()) {
            return null;
        }

        return new String[] { surname, given };
    }

}