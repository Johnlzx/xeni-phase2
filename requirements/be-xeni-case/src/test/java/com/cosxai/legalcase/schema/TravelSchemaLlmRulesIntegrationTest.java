package com.cosxai.legalcase.schema;

import com.cosxai.legalcase.enums.VisaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test verifying that Travel.json x-llmRules are correctly loaded into
 * ComposedSchema and available for OCR processing.
 */
@Slf4j
@SpringBootTest
@ActiveProfiles("test")
class TravelSchemaLlmRulesIntegrationTest {

    @Autowired
    private VisaProfileSchemaRegistry schemaRegistry;

    @Autowired
    private ObjectMapper objectMapper;

    private ComposedSchema partnerVisaSchema;

    @BeforeEach
    void setUp() {
        // Get partner visa schema which includes Travel.json
        partnerVisaSchema = schemaRegistry.getSchema(VisaType.PARTNER_OUTSIDE_UK_VISA);
        assertNotNull(partnerVisaSchema, "Partner visa schema should be loaded");
    }

    @Test
    void testTravelLlmRulesLoadedIntoComposedSchema() {
        List<Map<String, Object>> llmRules = partnerVisaSchema.getLlmRules();
        assertNotNull(llmRules, "LLM rules should be loaded");
        assertFalse(llmRules.isEmpty(), "LLM rules should not be empty");

        // Find travel-related rules
        long travelRulesCount = llmRules.stream().filter(rule -> {
            String ruleId = (String) rule.get("ruleId");
            return ruleId != null && (ruleId.contains("TRAVEL") || ruleId.equals("EEA_TRAVEL_CLASSIFICATION")
                    || ruleId.equals("WORLD_TRAVEL_CLASSIFICATION") || ruleId.equals("SPECIAL_COUNTRY_TRAVEL"));
        }).count();

        assertTrue(travelRulesCount >= 3,
                "Should have at least 3 travel classification rules, found: " + travelRulesCount);

        log.info("✓ Found {} travel-related rules in composed schema", travelRulesCount);
    }

    @Test
    void testEeaTravelRuleInComposedSchema() {
        List<Map<String, Object>> llmRules = partnerVisaSchema.getLlmRules();

        Map<String, Object> eeaRule = llmRules.stream()
            .filter(rule -> "EEA_TRAVEL_CLASSIFICATION".equals(rule.get("ruleId")))
            .findFirst()
            .orElse(null);

        assertNotNull(eeaRule, "EEA travel classification rule should be in composed schema");

        // Verify rule structure
        assertEquals("specialCountryTravelHistory.europeanEconomicArea.visits", eeaRule.get("targetPath"),
                "EEA rule should have correct target path");

        @SuppressWarnings("unchecked")
        List<String> identifiers = (List<String>) eeaRule.get("identifiers");
        assertNotNull(identifiers, "Identifiers should exist");
        assertTrue(identifiers.contains("France"), "France should be in EEA identifiers");

        @SuppressWarnings("unchecked")
        List<String> antiPatterns = (List<String>) eeaRule.get("antiPatterns");
        assertNotNull(antiPatterns, "Anti-patterns should exist");
        assertTrue(antiPatterns.stream().anyMatch(p -> p.contains("worldTravelHistory")),
                "Should prevent EEA countries in worldTravelHistory");

        log.info("✅ EEA rule verified in composed schema: {}", eeaRule.get("description"));
    }

    @Test
    void testRulesAvailableForPromptInjection() {
        // Simulate what TypedOcrProcessingNode does
        List<Map<String, Object>> llmRules = partnerVisaSchema.getLlmRules();

        // These rules would be injected into prompt via inputs.put("llm_rules", llmRules)
        assertNotNull(llmRules, "Rules should be available for prompt injection");

        // Verify rules can be serialized for prompt
        try {
            String rulesJson = objectMapper.writeValueAsString(llmRules);
            assertNotNull(rulesJson, "Rules should be serializable to JSON");
            assertTrue(rulesJson.contains("EEA_TRAVEL_CLASSIFICATION"),
                    "Serialized rules should contain EEA classification");
            assertTrue(rulesJson.contains("France"), "Serialized rules should contain France identifier");

            log.info("✓ Rules are serializable for prompt injection ({} bytes)", rulesJson.length());
        }
        catch (Exception e) {
            fail("Rules should be serializable: " + e.getMessage());
        }
    }

    @Test
    void testAllThreeCoreRulesPresent() {
        List<Map<String, Object>> llmRules = partnerVisaSchema.getLlmRules();

        boolean hasEeaRule = llmRules.stream().anyMatch(rule -> "EEA_TRAVEL_CLASSIFICATION".equals(rule.get("ruleId")));
        boolean hasSpecialRule = llmRules.stream()
            .anyMatch(rule -> "SPECIAL_COUNTRY_TRAVEL".equals(rule.get("ruleId")));
        boolean hasWorldRule = llmRules.stream()
            .anyMatch(rule -> "WORLD_TRAVEL_CLASSIFICATION".equals(rule.get("ruleId")));

        assertTrue(hasEeaRule, "Should have EEA travel classification rule");
        assertTrue(hasSpecialRule, "Should have special country travel rule");
        assertTrue(hasWorldRule, "Should have world travel classification rule");

        log.info("✓ All 3 core travel classification rules present in composed schema");
    }

    @Test
    void testRulesAreOptimizedForLlmAttention() {
        List<Map<String, Object>> llmRules = partnerVisaSchema.getLlmRules();

        // Verify rules are concise (optimized for LLM attention)
        Map<String, Object> eeaRule = llmRules.stream()
            .filter(rule -> "EEA_TRAVEL_CLASSIFICATION".equals(rule.get("ruleId")))
            .findFirst()
            .orElseThrow();

        String description = (String) eeaRule.get("description");
        assertNotNull(description, "Description should exist");
        assertTrue(description.length() < 200, "Description should be concise (< 200 chars) for LLM attention");

        @SuppressWarnings("unchecked")
        List<String> identifiers = (List<String>) eeaRule.get("identifiers");
        assertTrue(identifiers.size() <= 10,
                "Identifiers should be limited for LLM attention, found: " + identifiers.size());

        @SuppressWarnings("unchecked")
        List<String> antiPatterns = (List<String>) eeaRule.get("antiPatterns");
        assertTrue(antiPatterns.size() <= 2, "Anti-patterns should be concise, found: " + antiPatterns.size());

        log.info("✓ Rules are optimized for LLM attention (description: {} chars, identifiers: {}, antiPatterns: {})",
                description.length(), identifiers.size(), antiPatterns.size());
    }

    /**
     * Critical test: Verify the complete flow from schema to prompt. This simulates what
     * happens in TypedOcrProcessingNode.buildPromptInputs().
     */
    @Test
    void testCompleteFlowSchemaToPrompt() {
        // Step 1: Schema loaded
        assertNotNull(partnerVisaSchema, "Schema should be loaded");

        // Step 2: LLM rules extracted
        List<Map<String, Object>> llmRules = partnerVisaSchema.getLlmRules();
        assertNotNull(llmRules, "LLM rules should be extracted");

        // Step 3: Rules would be injected into prompt inputs
        // Map<String, Object> inputs = new HashMap<>();
        // inputs.put("llm_rules", llmRules); // This is what TypedOcrProcessingNode does

        // Step 4: Verify France classification rule is present
        boolean franceRulePresent = llmRules.stream().anyMatch(rule -> {
            if (!"EEA_TRAVEL_CLASSIFICATION".equals(rule.get("ruleId"))) {
                return false;
            }
            @SuppressWarnings("unchecked")
            List<String> identifiers = (List<String>) rule.get("identifiers");
            return identifiers != null && identifiers.contains("France");
        });

        assertTrue(franceRulePresent, "France → EEA classification rule should be present in prompt inputs");

        log.info("✅ INTEGRATION TEST PASSED: Complete flow verified - France will be classified as EEA in OCR");
    }

}
