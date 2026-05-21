package com.cosxai.legalcase.util.expression;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for TemplateSubstitutionHandler.
 *
 * <p>
 * Tests the substituteTemplate expression which replaces {{placeholder}} values in array
 * elements with actual data from the profile.
 */
class TemplateSubstitutionHandlerTest {

    private TemplateSubstitutionHandler handler;

    private Map<String, Object> testData;

    @BeforeEach
    void setUp() {
        handler = new TemplateSubstitutionHandler();

        // Build test profile data with sponsor information
        testData = new LinkedHashMap<>();
        Map<String, Object> sponsor = new LinkedHashMap<>();
        Map<String, Object> name = new LinkedHashMap<>();
        name.put("givenName", "John");
        name.put("familyName", "Smith");
        sponsor.put("name", name);
        testData.put("sponsor", sponsor);

        // Add income type selection with template values
        testData.put("selectedIncomeTypes",
                Arrays.asList("{{sponsorFullName}}'s employment", "Non-employment income", "Cash Savings"));
    }

    @Nested
    @DisplayName("canHandle tests")
    class CanHandleTests {

        @Test
        @DisplayName("should return true for valid substituteTemplate expression")
        void canHandle_validExpression_returnsTrue() {
            assertThat(handler.canHandle(
                    "substituteTemplate(selectedIncomeTypes, sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName)"))
                .isTrue();
        }

        @Test
        @DisplayName("should return true for expression with minimal whitespace")
        void canHandle_minimalWhitespace_returnsTrue() {
            assertThat(handler.canHandle("substituteTemplate(field,var=path)")).isTrue();
        }

        @Test
        @DisplayName("should return false for len expression")
        void canHandle_lenExpression_returnsFalse() {
            assertThat(handler.canHandle("len(visits)")).isFalse();
        }

        @Test
        @DisplayName("should return false for null expression")
        void canHandle_null_returnsFalse() {
            assertThat(handler.canHandle(null)).isFalse();
        }

        @Test
        @DisplayName("should return false for blank expression")
        void canHandle_blank_returnsFalse() {
            assertThat(handler.canHandle("   ")).isFalse();
        }

        @Test
        @DisplayName("should return false for mapVisitCount expression")
        void canHandle_mapVisitCount_returnsFalse() {
            assertThat(handler.canHandle("mapVisitCount(len(visits))")).isFalse();
        }

    }

    @Nested
    @DisplayName("evaluate tests")
    class EvaluateTests {

        @Test
        @DisplayName("should substitute template with sponsor full name")
        void evaluate_substitutesTemplateCorrectly() {
            String expression = "substituteTemplate(selectedIncomeTypes, sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName)";

            @SuppressWarnings("unchecked")
            List<String> result = (List<String>) handler.evaluate(expression, testData, testData);

            assertThat(result).containsExactly("John Smith's employment", "Non-employment income", "Cash Savings");
        }

        @Test
        @DisplayName("should substitute all template occurrences in array")
        void evaluate_substitutesAllTemplates() {
            testData.put("selectedIncomeTypes", Arrays.asList("{{sponsorFullName}}'s employment",
                    "{{sponsorFullName}}'s self-employment", "Non-employment income"));

            String expression = "substituteTemplate(selectedIncomeTypes, sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName)";

            @SuppressWarnings("unchecked")
            List<String> result = (List<String>) handler.evaluate(expression, testData, testData);

            assertThat(result).containsExactly("John Smith's employment", "John Smith's self-employment",
                    "Non-employment income");
        }

        @Test
        @DisplayName("should preserve values without templates")
        void evaluate_preservesValuesWithoutTemplates() {
            String expression = "substituteTemplate(selectedIncomeTypes, sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName)";

            @SuppressWarnings("unchecked")
            List<String> result = (List<String>) handler.evaluate(expression, testData, testData);

            // Non-template values should be unchanged
            assertThat(result).contains("Non-employment income", "Cash Savings");
        }

        @Test
        @DisplayName("should return null for missing field")
        void evaluate_missingField_returnsNull() {
            String expression = "substituteTemplate(nonExistentField, sponsorFullName=sponsor.name.givenName)";

            Object result = handler.evaluate(expression, testData, testData);

            assertThat(result).isNull();
        }

        @Test
        @DisplayName("should substitute template in string field")
        void evaluate_stringField_substitutesTemplate() {
            testData.put("applicantSelection", "{{sponsorFullName}}");
            String expression = "substituteTemplate(applicantSelection, sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName)";

            Object result = handler.evaluate(expression, testData, testData);

            assertThat(result).isEqualTo("John Smith");
        }

        @Test
        @DisplayName("should return null for non-array and non-string field")
        void evaluate_nonArrayNonStringField_returnsNull() {
            testData.put("notSupported", 12345);
            String expression = "substituteTemplate(notSupported, sponsorFullName=sponsor.name.givenName)";

            Object result = handler.evaluate(expression, testData, testData);

            assertThat(result).isNull();
        }

        @Test
        @DisplayName("should handle missing sponsor name gracefully")
        void evaluate_missingSponsorName_substitutesEmpty() {
            // Remove sponsor data
            testData.remove("sponsor");
            String expression = "substituteTemplate(selectedIncomeTypes, sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName)";

            @SuppressWarnings("unchecked")
            List<String> result = (List<String>) handler.evaluate(expression, testData, testData);

            // Should still process but with empty substitution (space literal from
            // expression is preserved)
            assertThat(result.get(0)).isEqualTo(" 's employment");
        }

        @Test
        @DisplayName("should handle partial sponsor name")
        void evaluate_partialSponsorName_concatenates() {
            // Remove family name
            @SuppressWarnings("unchecked")
            Map<String, Object> sponsor = (Map<String, Object>) testData.get("sponsor");
            @SuppressWarnings("unchecked")
            Map<String, Object> name = (Map<String, Object>) sponsor.get("name");
            name.remove("familyName");

            String expression = "substituteTemplate(selectedIncomeTypes, sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName)";

            @SuppressWarnings("unchecked")
            List<String> result = (List<String>) handler.evaluate(expression, testData, testData);

            // Should have "John " (with trailing space from literal) followed by empty
            // string
            assertThat(result.get(0)).isEqualTo("John 's employment");
        }

        @Test
        @DisplayName("should substitute multiple template variables")
        void evaluate_multipleTemplateVariables_substitutesAll() {
            // Add applicant data
            Map<String, Object> personalDetails = new LinkedHashMap<>();
            personalDetails.put("givenName", "Jane");
            personalDetails.put("familyName", "Doe");
            testData.put("personalDetails", personalDetails);

            // Add applicant selection with multiple template variables
            testData.put("applicantSelection", Arrays.asList("{{sponsorFullName}}", "{{applicantFullName}}",
                    "{{sponsorFullName}} and {{applicantFullName}} jointly"));

            String expression = "substituteTemplate(applicantSelection, sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName, applicantFullName=personalDetails.givenName+' '+personalDetails.familyName)";

            @SuppressWarnings("unchecked")
            List<String> result = (List<String>) handler.evaluate(expression, testData, testData);

            assertThat(result).containsExactly("John Smith", "Jane Doe", "John Smith and Jane Doe jointly");
        }

        @Test
        @DisplayName("should handle multiple template variables with single path")
        void evaluate_multipleSimpleVariables_substitutesAll() {
            testData.put("selection", Arrays.asList("{{firstName}} {{lastName}}"));

            String expression = "substituteTemplate(selection, firstName=sponsor.name.givenName, lastName=sponsor.name.familyName)";

            @SuppressWarnings("unchecked")
            List<String> result = (List<String>) handler.evaluate(expression, testData, testData);

            assertThat(result).containsExactly("John Smith");
        }

    }

    @Nested
    @DisplayName("getDescription tests")
    class GetDescriptionTests {

        @Test
        @DisplayName("should return meaningful description")
        void getDescription_returnsMeaningfulDescription() {
            String description = handler.getDescription();

            assertThat(description).contains("substituteTemplate");
            assertThat(description).contains("template");
        }

    }

}
