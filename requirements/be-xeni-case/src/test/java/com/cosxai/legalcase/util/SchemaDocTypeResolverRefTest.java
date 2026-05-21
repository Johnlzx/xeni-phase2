package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test class to verify $ref preservation in schema building Note: This test uses a simple
 * inline schema to avoid external reference complications
 */
@Slf4j
class SchemaDocTypeResolverRefTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Create a simple test schema with internal references only
     */
    private JsonNode createTestSchema() {
        ObjectNode schema = objectMapper.createObjectNode();

        // Root properties
        ObjectNode properties = objectMapper.createObjectNode();

        // personalInfo property with $ref
        ObjectNode personalInfo = objectMapper.createObjectNode();
        personalInfo.put("$ref", "#/definitions/PersonInfo");
        properties.set("personalInfo", personalInfo);

        // contactDetails property with $ref
        ObjectNode contactDetails = objectMapper.createObjectNode();
        contactDetails.put("$ref", "#/definitions/ContactDetails");
        properties.set("contactDetails", contactDetails);

        schema.set("properties", properties);

        // Definitions section
        ObjectNode definitions = objectMapper.createObjectNode();

        // PersonInfo definition (references Name)
        ObjectNode personInfo = objectMapper.createObjectNode();
        personInfo.put("type", "object");
        ObjectNode personProps = objectMapper.createObjectNode();

        ObjectNode nameRef = objectMapper.createObjectNode();
        nameRef.put("$ref", "#/definitions/Name");
        personProps.set("name", nameRef);

        ObjectNode age = objectMapper.createObjectNode();
        age.put("type", "integer");
        age.put("default", 30);
        personProps.set("age", age);

        personInfo.set("properties", personProps);
        definitions.set("PersonInfo", personInfo);

        // Name definition
        ObjectNode name = objectMapper.createObjectNode();
        name.put("type", "object");
        ObjectNode nameProps = objectMapper.createObjectNode();

        ObjectNode firstName = objectMapper.createObjectNode();
        firstName.put("type", "string");
        firstName.put("default", "John");
        nameProps.set("firstName", firstName);

        ObjectNode lastName = objectMapper.createObjectNode();
        lastName.put("type", "string");
        lastName.put("default", "Doe");
        nameProps.set("lastName", lastName);

        name.set("properties", nameProps);
        definitions.set("Name", name);

        // ContactDetails definition
        ObjectNode contactDetails2 = objectMapper.createObjectNode();
        contactDetails2.put("type", "object");
        ObjectNode contactProps = objectMapper.createObjectNode();

        ObjectNode email = objectMapper.createObjectNode();
        email.put("type", "string");
        email.put("default", "test@example.com");
        contactProps.set("email", email);

        contactDetails2.set("properties", contactProps);
        definitions.set("ContactDetails", contactDetails2);

        schema.set("definitions", definitions);

        return schema;
    }

    @Test
    void testRefPreservation() throws Exception {
        // Create test schema
        JsonNode schema = createTestSchema();

        // Verify schema structure is correct (has $ref)
        JsonNode personalInfoNode = schema.get("properties").get("personalInfo");
        log.info("\n=== TEST SCHEMA PROPERTIES ===");
        log.info("personalInfo from schema.properties: {}",
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(personalInfoNode));

        assertThat(personalInfoNode.has("$ref")).as("Schema should have $ref").isTrue();
        assertThat(personalInfoNode.get("$ref").asText()).isEqualTo("#/definitions/PersonInfo");

        // Test with mount paths
        List<String> paths = List.of("personalInfo", "contactDetails");

        // Old method (expands all references) - use a fresh copy to avoid mutation
        Map<String, Object> expanded = SchemaDocTypeResolver.buildCombinedTemplate(createTestSchema(), paths);

        // New method (preserves references) - use a fresh copy
        Map<String, Object> preserved = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(createTestSchema(), paths);

        // Convert to JSON strings for comparison
        String expandedJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(expanded);
        String preservedJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(preserved);

        // Log the results
        log.info("Expanded schema size: {} characters", expandedJson.length());
        log.info("Preserved schema size: {} characters", preservedJson.length());
        log.info("Size reduction: {}%", (1 - (double) preservedJson.length() / expandedJson.length()) * 100);

        log.info("\n=== EXPANDED SCHEMA ===\n{}", expandedJson);
        log.info("\n=== PRESERVED SCHEMA ===\n{}", preservedJson);

        // Verify preserved schema has $ref
        assertThat(preserved).containsKey("personalInfo");
        @SuppressWarnings("unchecked")
        Map<String, Object> personalInfo = (Map<String, Object>) preserved.get("personalInfo");
        assertThat(personalInfo).containsKey("$ref");
        assertThat(personalInfo.get("$ref")).isEqualTo("#/definitions/PersonInfo");

        // Verify definitions section exists
        assertThat(preserved).containsKey("definitions");
        @SuppressWarnings("unchecked")
        Map<String, Object> definitions = (Map<String, Object>) preserved.get("definitions");

        // Verify definitions contain PersonInfo and ContactDetails
        assertThat(definitions).containsKey("PersonInfo");
        assertThat(definitions).containsKey("ContactDetails");

        // Verify nested reference (Name) is also included
        assertThat(definitions).containsKey("Name");

        // Note: Preserved schema may be larger than expanded because:
        // 1. It includes the definitions section
        // 2. It preserves default values and other metadata
        // 3. Size benefit comes when definitions are reused multiple times
        log.info("Expanded schema size: {} characters", expandedJson.length());
        log.info("Preserved schema size: {} characters", preservedJson.length());

        log.info("✅ $ref preservation test passed!");
        log.info("Definitions included: {}", definitions.keySet());
    }

    @Test
    void testSinglePathWithNestedRefs() throws Exception {
        // Create test schema
        JsonNode schema = createTestSchema();

        // Test with single path that has nested references
        List<String> paths = List.of("personalInfo");

        Map<String, Object> preserved = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(schema, paths);

        // Verify definitions
        assertThat(preserved).containsKey("definitions");
        @SuppressWarnings("unchecked")
        Map<String, Object> definitions = (Map<String, Object>) preserved.get("definitions");

        // PersonInfo references Name, both should be included
        assertThat(definitions).containsKey("PersonInfo");
        assertThat(definitions).containsKey("Name");

        // ContactDetails should NOT be included (not referenced)
        assertThat(definitions).doesNotContainKey("ContactDetails");

        log.info("✅ Nested reference collection test passed!");
        log.info("Collected {} definitions from 1 mount path: {}", definitions.size(), definitions.keySet());
    }

    @Test
    void testBuildEntireSchemaWithRefs() throws Exception {
        // Create test schema
        JsonNode schema = createTestSchema();

        // Test building entire schema with refs (no mount paths specified)
        Map<String, Object> result = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(schema);

        // Should include all top-level properties
        assertThat(result).containsKeys("personalInfo", "contactDetails", "definitions");

        // Verify $ref are preserved
        @SuppressWarnings("unchecked")
        Map<String, Object> personalInfo = (Map<String, Object>) result.get("personalInfo");
        assertThat(personalInfo).containsKey("$ref");
        assertThat(personalInfo.get("$ref")).isEqualTo("#/definitions/PersonInfo");

        @SuppressWarnings("unchecked")
        Map<String, Object> contactDetails = (Map<String, Object>) result.get("contactDetails");
        assertThat(contactDetails).containsKey("$ref");
        assertThat(contactDetails.get("$ref")).isEqualTo("#/definitions/ContactDetails");

        // Verify all definitions are included
        @SuppressWarnings("unchecked")
        Map<String, Object> definitions = (Map<String, Object>) result.get("definitions");
        assertThat(definitions).containsKeys("PersonInfo", "ContactDetails", "Name");

        log.info("✅ Entire schema with refs test passed!");
        log.info("Included all top-level properties and their definitions");
    }

    @Test
    void testOnlyUsedDefinitionsIncluded() throws Exception {
        // Create test schema
        JsonNode schema = createTestSchema();

        // Test with only contactDetails path
        List<String> paths = List.of("contactDetails");

        Map<String, Object> preserved = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(schema, paths);

        assertThat(preserved).containsKey("definitions");
        @SuppressWarnings("unchecked")
        Map<String, Object> definitions = (Map<String, Object>) preserved.get("definitions");

        // Only ContactDetails should be included
        assertThat(definitions).containsKey("ContactDetails");

        // PersonInfo and Name should NOT be included
        assertThat(definitions).doesNotContainKey("PersonInfo");
        assertThat(definitions).doesNotContainKey("Name");

        log.info("✅ Selective definition inclusion test passed!");
        log.info("Only included: {}", definitions.keySet());
    }

    /**
     * Create a test schema with allOf inheritance (similar to
     * PreviousAddressWithDuration)
     */
    private JsonNode createAllOfTestSchema() {
        ObjectNode schema = objectMapper.createObjectNode();

        // Root properties
        ObjectNode properties = objectMapper.createObjectNode();

        // previousAddresses array property
        ObjectNode previousAddresses = objectMapper.createObjectNode();
        previousAddresses.put("type", "array");
        ObjectNode items = objectMapper.createObjectNode();
        items.put("$ref", "#/definitions/PreviousAddressWithDuration");
        previousAddresses.set("items", items);
        properties.set("previousAddresses", previousAddresses);

        schema.set("properties", properties);

        // Definitions section
        ObjectNode definitions = objectMapper.createObjectNode();

        // InternationalAddress definition (base class)
        ObjectNode internationalAddress = objectMapper.createObjectNode();
        internationalAddress.put("type", "object");
        internationalAddress.put("description", "International Address");
        internationalAddress.putArray("required").add("townOrCity").add("country");
        ObjectNode intlProps = objectMapper.createObjectNode();
        intlProps.set("addressLine1",
                objectMapper.createObjectNode().put("type", "string").put("description", "Address Line 1"));
        intlProps.set("addressLine2",
                objectMapper.createObjectNode()
                    .put("type", "string")
                    .put("description", "Address Line 2 - do NOT include postal code"));
        intlProps.set("townOrCity",
                objectMapper.createObjectNode().put("type", "string").put("description", "Town or City name only"));
        intlProps.set("postCode",
                objectMapper.createObjectNode()
                    .put("type", "string")
                    .put("description", "Postal/ZIP Code - MUST extract separately"));
        intlProps.set("country", objectMapper.createObjectNode().put("type", "string").put("description", "Country"));
        internationalAddress.set("properties", intlProps);
        definitions.set("InternationalAddress", internationalAddress);

        // PreviousAddressWithDuration definition (uses allOf to extend
        // InternationalAddress)
        ObjectNode previousAddressWithDuration = objectMapper.createObjectNode();
        com.fasterxml.jackson.databind.node.ArrayNode allOfArray = previousAddressWithDuration.putArray("allOf");

        // First allOf element - reference to InternationalAddress
        ObjectNode refElement = objectMapper.createObjectNode();
        refElement.put("$ref", "#/definitions/InternationalAddress");
        allOfArray.add(refElement);

        // Second allOf element - extension with additional properties
        ObjectNode extensionElement = objectMapper.createObjectNode();
        extensionElement.put("type", "object");
        extensionElement.put("description", "Previous Address with Duration");
        extensionElement.putArray("required").add("startDate");

        ObjectNode durationProps = objectMapper.createObjectNode();
        durationProps.set("startDate",
                objectMapper.createObjectNode().put("type", "string").put("description", "Start date (DD-MM-YYYY)"));
        durationProps.set("endDate",
                objectMapper.createObjectNode().put("type", "string").put("description", "End date (DD-MM-YYYY)"));
        extensionElement.set("properties", durationProps);
        allOfArray.add(extensionElement);

        definitions.set("PreviousAddressWithDuration", previousAddressWithDuration);

        schema.set("definitions", definitions);

        return schema;
    }

    @Test
    void testFlattenAllOfPreservesNestedStructure() throws Exception {
        JsonNode schema = createAllOfTestSchema();

        // Test without flattening - should preserve allOf structure
        Map<String, Object> nonFlattened = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(schema,
                List.of("previousAddresses"), java.util.Set.of("default"), false);

        @SuppressWarnings("unchecked")
        Map<String, Object> nonFlattenedDefs = (Map<String, Object>) nonFlattened.get("definitions");

        // Both definitions should exist when not flattening
        assertThat(nonFlattenedDefs).containsKey("PreviousAddressWithDuration");
        assertThat(nonFlattenedDefs).containsKey("InternationalAddress");

        // PreviousAddressWithDuration should still have allOf
        @SuppressWarnings("unchecked")
        Map<String, Object> nonFlattenedPrevAddr = (Map<String, Object>) nonFlattenedDefs
            .get("PreviousAddressWithDuration");
        assertThat(nonFlattenedPrevAddr).containsKey("allOf");

        log.info("✅ Non-flattened schema preserves allOf structure");
    }

    @Test
    void testFlattenAllOfMergesProperties() throws Exception {
        JsonNode schema = createAllOfTestSchema();

        // Test with flattening - should merge allOf into flat properties
        Map<String, Object> flattened = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(schema,
                List.of("previousAddresses"), java.util.Set.of("default"), true);

        String flattenedJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(flattened);
        log.info("\n=== FLATTENED SCHEMA ===\n{}", flattenedJson);

        @SuppressWarnings("unchecked")
        Map<String, Object> flattenedDefs = (Map<String, Object>) flattened.get("definitions");

        // PreviousAddressWithDuration should exist
        assertThat(flattenedDefs).containsKey("PreviousAddressWithDuration");

        // InternationalAddress should NOT exist when flattening (merged into
        // PreviousAddressWithDuration)
        assertThat(flattenedDefs).doesNotContainKey("InternationalAddress");

        // PreviousAddressWithDuration should NOT have allOf anymore
        @SuppressWarnings("unchecked")
        Map<String, Object> flattenedPrevAddr = (Map<String, Object>) flattenedDefs.get("PreviousAddressWithDuration");
        assertThat(flattenedPrevAddr).doesNotContainKey("allOf");

        // PreviousAddressWithDuration should have merged properties
        assertThat(flattenedPrevAddr).containsKey("properties");
        @SuppressWarnings("unchecked")
        Map<String, Object> props = (Map<String, Object>) flattenedPrevAddr.get("properties");

        // Should contain properties from both InternationalAddress and the extension
        assertThat(props).containsKeys("addressLine1", "addressLine2", "townOrCity", "postCode", "country");
        assertThat(props).containsKeys("startDate", "endDate");

        // Verify postCode has the correct description (important for LLM understanding)
        @SuppressWarnings("unchecked")
        Map<String, Object> postCode = (Map<String, Object>) props.get("postCode");
        assertThat(postCode.get("description").toString()).contains("MUST extract separately");

        log.info("✅ Flattened schema merges allOf properties correctly");
        log.info("Merged properties: {}", props.keySet());
    }

    /**
     * Create a test schema with property-level allOf (like startDate with $ref +
     * description override)
     */
    private JsonNode createPropertyAllOfTestSchema() {
        ObjectNode schema = objectMapper.createObjectNode();

        // Root properties
        ObjectNode properties = objectMapper.createObjectNode();

        // previousAddresses array property
        ObjectNode previousAddresses = objectMapper.createObjectNode();
        previousAddresses.put("type", "array");
        ObjectNode items = objectMapper.createObjectNode();
        items.put("$ref", "#/definitions/PreviousAddressWithDuration");
        previousAddresses.set("items", items);
        properties.set("previousAddresses", previousAddresses);

        schema.set("properties", properties);

        // Definitions section
        ObjectNode definitions = objectMapper.createObjectNode();

        // DateField definition (base type for dates)
        ObjectNode dateField = objectMapper.createObjectNode();
        dateField.put("type", "string");
        dateField.put("description", "Date in DD-MM-YYYY format");
        dateField.put("pattern", "^\\d{1,2}-\\d{1,2}-\\d{4}$");
        definitions.set("DateField", dateField);

        // InternationalAddress definition (base class)
        ObjectNode internationalAddress = objectMapper.createObjectNode();
        internationalAddress.put("type", "object");
        internationalAddress.put("description", "International Address");
        ObjectNode intlProps = objectMapper.createObjectNode();
        intlProps.set("townOrCity",
                objectMapper.createObjectNode().put("type", "string").put("description", "Town or City"));
        intlProps.set("postCode",
                objectMapper.createObjectNode()
                    .put("type", "string")
                    .put("description", "Postal/ZIP Code - MUST extract separately"));
        intlProps.set("country", objectMapper.createObjectNode().put("type", "string").put("description", "Country"));
        internationalAddress.set("properties", intlProps);
        definitions.set("InternationalAddress", internationalAddress);

        // PreviousAddressWithDuration - uses allOf to extend InternationalAddress
        // AND uses property-level allOf for startDate/endDate
        ObjectNode previousAddressWithDuration = objectMapper.createObjectNode();
        com.fasterxml.jackson.databind.node.ArrayNode allOfArray = previousAddressWithDuration.putArray("allOf");

        // First allOf element - reference to InternationalAddress
        ObjectNode refElement = objectMapper.createObjectNode();
        refElement.put("$ref", "#/definitions/InternationalAddress");
        allOfArray.add(refElement);

        // Second allOf element - extension with date properties using property-level
        // allOf
        ObjectNode extensionElement = objectMapper.createObjectNode();
        extensionElement.put("type", "object");
        extensionElement.put("description", "Previous Address with Duration");

        ObjectNode durationProps = objectMapper.createObjectNode();

        // startDate with property-level allOf (ref + description override)
        ObjectNode startDate = objectMapper.createObjectNode();
        com.fasterxml.jackson.databind.node.ArrayNode startDateAllOf = startDate.putArray("allOf");
        startDateAllOf.addObject().put("$ref", "#/definitions/DateField");
        startDateAllOf.addObject().put("description", "Date you lived there from (DD-MM-YYYY)");
        durationProps.set("startDate", startDate);

        // endDate with property-level allOf (ref + description override)
        ObjectNode endDate = objectMapper.createObjectNode();
        com.fasterxml.jackson.databind.node.ArrayNode endDateAllOf = endDate.putArray("allOf");
        endDateAllOf.addObject().put("$ref", "#/definitions/DateField");
        endDateAllOf.addObject().put("description", "Date you lived there to (DD-MM-YYYY)");
        durationProps.set("endDate", endDate);

        extensionElement.set("properties", durationProps);
        allOfArray.add(extensionElement);

        definitions.set("PreviousAddressWithDuration", previousAddressWithDuration);

        schema.set("definitions", definitions);

        return schema;
    }

    @Test
    void testFlattenPropertyLevelAllOf() throws Exception {
        JsonNode schema = createPropertyAllOfTestSchema();

        // Test with flattening
        Map<String, Object> flattened = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(schema,
                List.of("previousAddresses"), java.util.Set.of("default"), true);

        String flattenedJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(flattened);
        log.info("\n=== FLATTENED SCHEMA WITH PROPERTY-LEVEL ALLOF ===\n{}", flattenedJson);

        @SuppressWarnings("unchecked")
        Map<String, Object> flattenedDefs = (Map<String, Object>) flattened.get("definitions");

        @SuppressWarnings("unchecked")
        Map<String, Object> flattenedPrevAddr = (Map<String, Object>) flattenedDefs.get("PreviousAddressWithDuration");

        // Should NOT have allOf anymore
        assertThat(flattenedPrevAddr).doesNotContainKey("allOf");

        @SuppressWarnings("unchecked")
        Map<String, Object> props = (Map<String, Object>) flattenedPrevAddr.get("properties");

        // startDate should be flattened - no allOf, has merged properties
        @SuppressWarnings("unchecked")
        Map<String, Object> startDate = (Map<String, Object>) props.get("startDate");
        assertThat(startDate).doesNotContainKey("allOf");
        assertThat(startDate).containsKey("type");
        assertThat(startDate.get("type")).isEqualTo("string");
        // Description should be the override, not the base
        assertThat(startDate.get("description").toString()).contains("Date you lived there from");

        // endDate should also be flattened
        @SuppressWarnings("unchecked")
        Map<String, Object> endDate = (Map<String, Object>) props.get("endDate");
        assertThat(endDate).doesNotContainKey("allOf");
        assertThat(endDate).containsKey("type");
        assertThat(endDate.get("description").toString()).contains("Date you lived there to");

        // DateField should NOT be in definitions (merged into properties)
        assertThat(flattenedDefs).doesNotContainKey("DateField");
        // InternationalAddress should also NOT be in definitions (merged into
        // PreviousAddressWithDuration)
        assertThat(flattenedDefs).doesNotContainKey("InternationalAddress");

        log.info("✅ Property-level allOf flattened correctly");
        log.info("startDate: {}", startDate);
        log.info("endDate: {}", endDate);
    }

    @Test
    void testFlattenAllOfStructureIsSimplified() throws Exception {
        JsonNode schema = createAllOfTestSchema();

        Map<String, Object> flattened = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(schema,
                List.of("previousAddresses"), java.util.Set.of("default"), true);

        @SuppressWarnings("unchecked")
        Map<String, Object> flattenedDefs = (Map<String, Object>) flattened.get("definitions");

        @SuppressWarnings("unchecked")
        Map<String, Object> flattenedPrevAddr = (Map<String, Object>) flattenedDefs.get("PreviousAddressWithDuration");

        // After flattening, the structure should be simplified:
        // - No allOf
        // - All properties merged into a single properties object
        // - Note: required fields may be stripped by
        // StructuredOutputSchemaAdapter.compressSchema
        assertThat(flattenedPrevAddr).doesNotContainKey("allOf");
        assertThat(flattenedPrevAddr).containsKey("properties");

        // Verify the structure is flat and contains all expected properties
        @SuppressWarnings("unchecked")
        Map<String, Object> props = (Map<String, Object>) flattenedPrevAddr.get("properties");
        assertThat(props.keySet()).containsExactlyInAnyOrder("addressLine1", "addressLine2", "townOrCity", "postCode",
                "country", "startDate", "endDate");

        log.info("✅ Flattened schema has simplified structure with all properties merged");
    }

    @Test
    void buildCombinedTemplateWithRefsStripsConditionalNoise() {
        ObjectNode schema = objectMapper.createObjectNode();
        ObjectNode properties = objectMapper.createObjectNode();
        schema.set("properties", properties);

        ObjectNode document = objectMapper.createObjectNode();
        document.put("type", "object");
        document.putArray("required").add("code");
        ObjectNode documentIf = objectMapper.createObjectNode();
        documentIf.putObject("properties").putObject("code").put("const", "A");
        document.set("if", documentIf);
        document.set("then", objectMapper.createObjectNode().putArray("required").add("issuer"));

        ObjectNode documentProps = objectMapper.createObjectNode();
        documentProps.set("code", objectMapper.createObjectNode().put("type", "string").put("minLength", 1));
        ObjectNode issuerRef = objectMapper.createObjectNode();
        issuerRef.put("$ref", "#/definitions/Issuer");
        documentProps.set("issuer", issuerRef);
        document.set("properties", documentProps);
        properties.set("document", document);

        ObjectNode definitions = objectMapper.createObjectNode();
        ObjectNode issuer = objectMapper.createObjectNode();
        issuer.put("type", "object");
        issuer.putArray("required").add("name");
        issuer.set("if", objectMapper.createObjectNode().putObject("properties").putObject("name").put("const", "X"));
        ObjectNode issuerProps = objectMapper.createObjectNode();
        issuerProps.set("name", objectMapper.createObjectNode().put("type", "string").put("maxLength", 5));
        issuer.set("properties", issuerProps);
        definitions.set("Issuer", issuer);
        schema.set("definitions", definitions);

        Map<String, Object> compressed = SchemaDocTypeResolver.buildCombinedTemplateWithRefs(schema,
                List.of("document"));

        @SuppressWarnings("unchecked")
        Map<String, Object> documentMap = (Map<String, Object>) compressed.get("document");
        assertThat(documentMap).doesNotContainKeys("required", "if", "then");

        @SuppressWarnings("unchecked")
        Map<String, Object> codeMap = (Map<String, Object>) ((Map<String, Object>) documentMap.get("properties"))
            .get("code");
        assertThat(codeMap).doesNotContainKeys("minLength", "maxLength");

        @SuppressWarnings("unchecked")
        Map<String, Object> defs = (Map<String, Object>) compressed.get("definitions");
        @SuppressWarnings("unchecked")
        Map<String, Object> issuerDef = (Map<String, Object>) defs.get("Issuer");
        assertThat(issuerDef).doesNotContainKeys("required", "if", "then");
        assertThat(issuerDef).doesNotContainKey("allOf");

        @SuppressWarnings("unchecked")
        Map<String, Object> issuerName = (Map<String, Object>) ((Map<String, Object>) issuerDef.get("properties"))
            .get("name");
        assertThat(issuerName).doesNotContainKeys("maxLength", "minLength");
    }

}
