package com.cosxai.legalcase.schema;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test travel history classification rules defined in Travel.json x-llmRules. Validates
 * that countries like France are correctly classified as EEA, not worldTravelHistory.
 */
@Slf4j
class TravelHistoryClassificationTest {

    private ObjectMapper objectMapper;

    private JsonNode travelSchema;

    private List<Map<String, Object>> llmRules;

    @BeforeEach
    void setUp() throws IOException {
        objectMapper = new ObjectMapper();
        String schemaPath = "src/main/resources/schemas/molecules/Travel.json";
        String content = Files.readString(Path.of(schemaPath));
        travelSchema = objectMapper.readTree(content);

        // Extract x-llmRules
        if (travelSchema.has("x-llmRules") && travelSchema.get("x-llmRules").isArray()) {
            llmRules = objectMapper.convertValue(travelSchema.get("x-llmRules"),
                    objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));
        }
    }

    @Test
    void testLlmRulesExist() {
        assertNotNull(llmRules, "x-llmRules should exist in Travel.json");
        assertFalse(llmRules.isEmpty(), "x-llmRules should not be empty");
        log.info("Found {} x-llmRules in Travel.json", llmRules.size());
    }

    @Test
    void testEeaTravelClassificationRule() {
        // Find the EEA classification rule
        Map<String, Object> eeaRule = llmRules.stream()
            .filter(rule -> "EEA_TRAVEL_CLASSIFICATION".equals(rule.get("ruleId")))
            .findFirst()
            .orElse(null);

        assertNotNull(eeaRule, "EEA_TRAVEL_CLASSIFICATION rule should exist");

        // Verify target path
        assertEquals("specialCountryTravelHistory.europeanEconomicArea.visits", eeaRule.get("targetPath"),
                "EEA travel should target europeanEconomicArea.visits");

        // Verify France is in identifiers
        @SuppressWarnings("unchecked")
        List<String> identifiers = (List<String>) eeaRule.get("identifiers");
        assertNotNull(identifiers, "Identifiers should exist");
        assertTrue(identifiers.contains("France"), "France should be in EEA identifiers");
        assertTrue(identifiers.contains("Germany"), "Germany should be in EEA identifiers");
        assertTrue(identifiers.contains("Italy"), "Italy should be in EEA identifiers");
        assertTrue(identifiers.contains("Spain"), "Spain should be in EEA identifiers");

        // Verify anti-patterns
        @SuppressWarnings("unchecked")
        List<String> antiPatterns = (List<String>) eeaRule.get("antiPatterns");
        assertNotNull(antiPatterns, "Anti-patterns should exist");
        assertTrue(antiPatterns.stream().anyMatch(p -> p.contains("worldTravelHistory")),
                "Should have anti-pattern preventing EEA in worldTravelHistory");

        log.info("✓ EEA classification rule verified: France → europeanEconomicArea");
    }

    @Test
    void testWorldTravelClassificationRule() {
        // Find the World travel classification rule
        Map<String, Object> worldRule = llmRules.stream()
            .filter(rule -> "WORLD_TRAVEL_CLASSIFICATION".equals(rule.get("ruleId")))
            .findFirst()
            .orElse(null);

        assertNotNull(worldRule, "WORLD_TRAVEL_CLASSIFICATION rule should exist");

        // Verify target path
        assertEquals("worldTravelHistory.visits", worldRule.get("targetPath"),
                "World travel should target worldTravelHistory.visits");

        // Verify description mentions exclusions
        String description = (String) worldRule.get("description");
        assertNotNull(description, "Description should exist");
        assertTrue(description.contains("EXCLUDE"), "Description should mention exclusions");
        assertTrue(description.toLowerCase().contains("eea"), "Description should mention EEA exclusion");

        // Verify identifiers contain correct countries (Japan, China, etc., NOT France)
        @SuppressWarnings("unchecked")
        List<String> identifiers = (List<String>) worldRule.get("identifiers");
        assertNotNull(identifiers, "Identifiers should exist");
        assertTrue(identifiers.contains("Japan"), "Japan should be in world travel identifiers");
        assertTrue(identifiers.contains("China"), "China should be in world travel identifiers");
        assertFalse(identifiers.contains("France"), "France should NOT be in world travel identifiers");

        log.info("✓ World travel classification rule verified: Japan/China → worldTravelHistory");
    }

    @Test
    void testSpecialCountryTravelRule() {
        // Find the special country classification rule
        Map<String, Object> specialRule = llmRules.stream()
            .filter(rule -> "SPECIAL_COUNTRY_TRAVEL".equals(rule.get("ruleId")))
            .findFirst()
            .orElse(null);

        assertNotNull(specialRule, "SPECIAL_COUNTRY_TRAVEL rule should exist");

        // Verify identifiers
        @SuppressWarnings("unchecked")
        List<String> identifiers = (List<String>) specialRule.get("identifiers");
        assertNotNull(identifiers, "Identifiers should exist");
        assertTrue(identifiers.contains("Australia"), "Australia should be in special country identifiers");
        assertTrue(identifiers.contains("Canada"), "Canada should be in special country identifiers");
        assertTrue(identifiers.contains("USA") || identifiers.contains("United States"),
                "USA should be in special country identifiers");
        assertTrue(identifiers.contains("Switzerland"), "Switzerland should be in special country identifiers");

        log.info("✓ Special country classification rule verified");
    }

    @Test
    void testSchemaDescriptionsUpdated() {
        // Verify that schema descriptions have been enhanced
        JsonNode definitions = travelSchema.get("definitions");
        assertNotNull(definitions, "Definitions should exist");

        // Check WorldTravelHistoryRecord description
        JsonNode worldRecord = definitions.get("WorldTravelHistoryRecord");
        assertNotNull(worldRecord, "WorldTravelHistoryRecord should exist");

        JsonNode worldRecordDescription = worldRecord.get("allOf").get(1).get("description");
        assertNotNull(worldRecordDescription, "WorldTravelHistoryRecord should have description");
        String description = worldRecordDescription.asText();
        assertTrue(description.contains("EXCLUDE"), "Description should mention exclusions");
        assertTrue(description.contains("France") || description.contains("EEA"),
                "Description should mention France or EEA countries");

        log.info("✓ Schema descriptions verified: WorldTravelHistoryRecord excludes EEA");
    }

    @Test
    void testRuleConsistency() {
        // Verify that all three main classification rules exist
        long eeaCount = llmRules.stream()
            .filter(rule -> "EEA_TRAVEL_CLASSIFICATION".equals(rule.get("ruleId")))
            .count();
        long specialCount = llmRules.stream()
            .filter(rule -> "SPECIAL_COUNTRY_TRAVEL".equals(rule.get("ruleId")))
            .count();
        long worldCount = llmRules.stream()
            .filter(rule -> "WORLD_TRAVEL_CLASSIFICATION".equals(rule.get("ruleId")))
            .count();

        assertEquals(1, eeaCount, "Should have exactly 1 EEA rule");
        assertEquals(1, specialCount, "Should have exactly 1 special country rule");
        assertEquals(1, worldCount, "Should have exactly 1 world travel rule");

        log.info("✓ Rule consistency verified: 3 core classification rules present");
    }

    /**
     * Integration test: verify the complete classification logic. France should go to
     * europeanEconomicArea, NOT worldTravelHistory.
     */
    @Test
    void testFranceTravelClassification() {
        // Find EEA rule
        Map<String, Object> eeaRule = llmRules.stream()
            .filter(rule -> "EEA_TRAVEL_CLASSIFICATION".equals(rule.get("ruleId")))
            .findFirst()
            .orElseThrow();

        // Simulate classification
        String country = "France";
        @SuppressWarnings("unchecked")
        List<String> identifiers = (List<String>) eeaRule.get("identifiers");

        boolean matchesEea = identifiers.stream().anyMatch(id -> id.equalsIgnoreCase(country));

        assertTrue(matchesEea, "France should match EEA identifiers");

        String targetPath = (String) eeaRule.get("targetPath");
        assertTrue(targetPath.contains("europeanEconomicArea"),
                "France travel should be classified to europeanEconomicArea");
        assertFalse(targetPath.contains("worldTravelHistory"),
                "France travel should NOT be classified to worldTravelHistory");

        log.info("✅ CRITICAL TEST PASSED: France → specialCountryTravelHistory.europeanEconomicArea.visits");
    }

}
