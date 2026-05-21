package com.cosxai.legalcase.util;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ProfileConsolidationCompletenessValidatorTest {

    @Test
    void validate_detectsMissingTemplatePaths() {
        Map<String, Object> template = Map.of("personalDetails", Map.of("givenName", "Hugh", "familyName", "Carnegie"));

        Map<String, Object> consolidatedMissing = Map.of("personalDetails", Map.of("givenName", "Hugh"));

        ProfileConsolidationCompletenessValidator.ValidationResult result = ProfileConsolidationCompletenessValidator
            .validate(template, List.of(), consolidatedMissing);

        assertFalse(result.isComplete());
        assertTrue(result.missingTemplatePaths().contains("personalDetails.familyName"));
    }

    @Test
    void validate_detectsMissingNewSections() {
        Map<String, Object> template = Map.of("personalDetails", Map.of("givenName", "Hugh"));

        List<Map<String, Object>> extractedSources = List.of(Map.of("document_type", "OTHER", "extracted_data",
                Map.of("contactInformation", Map.of("primaryEmail", Map.of("emailAddress", "x@y.com")))));

        Map<String, Object> consolidatedMissingSection = Map.of("personalDetails", Map.of("givenName", "Hugh"));

        ProfileConsolidationCompletenessValidator.ValidationResult result = ProfileConsolidationCompletenessValidator
            .validate(template, extractedSources, consolidatedMissingSection);

        assertFalse(result.isComplete());
        assertEquals(List.of("contactInformation"), result.missingNewSections());
    }

}
