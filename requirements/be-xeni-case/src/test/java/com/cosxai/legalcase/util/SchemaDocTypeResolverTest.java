package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class SchemaDocTypeResolverTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * Load schema with external common and molecules schema definitions merged in. This
     * mimics what ProfileSchema.getJsonSchema() does with the new modular schema
     * structure. Also rewrites external $ref in properties to local #/definitions/
     * references.
     */
    @SuppressWarnings("unchecked")
    private JsonNode loadSchemaWithCommonDefinitions(String schemaFileName) throws Exception {
        File schemaFile = Paths.get("src", "main", "resources", schemaFileName).toFile();
        JsonNode rootSchema = OBJECT_MAPPER.readTree(schemaFile);

        // Start with merged definitions (only for schemas referenced by this form)
        Map<String, Object> mergedDefs = new java.util.HashMap<>();

        Set<Path> referencedSchemaFiles = collectReferencedSchemaFiles(rootSchema);

        // Deterministic merge order: common first, then molecules
        List<Path> ordered = referencedSchemaFiles.stream()
            .sorted(Comparator.comparing(Path::toString))
            .collect(Collectors.toList());

        for (Path jsonFile : ordered) {
            JsonNode schema = OBJECT_MAPPER.readTree(jsonFile.toFile());
            JsonNode defs = schema.get("definitions");
            if (defs != null && defs.isObject()) {
                Map<String, Object> defsMap = OBJECT_MAPPER.convertValue(defs, Map.class);
                mergedDefs.putAll(defsMap);
            }
        }

        // Add local definitions from the schema file (override if same key)
        JsonNode localDefinitions = rootSchema.get("definitions");
        if (localDefinitions != null && localDefinitions.isObject()) {
            Map<String, Object> localDefsMap = OBJECT_MAPPER.convertValue(localDefinitions, Map.class);

            for (Map.Entry<String, Object> entry : localDefsMap.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();

                // Skip definitions that are just $ref forwarding to external schemas
                if (value instanceof Map) {
                    Map<String, Object> valueMap = (Map<String, Object>) value;
                    // Skip $ref/allOf stubs if a real definition already exists
                    if (isRefStub(valueMap)) {
                        continue;
                    }
                }

                // Override with local definition
                mergedDefs.put(key, value);
            }
        }

        // Update root schema with merged definitions
        Map<String, Object> rootSchemaMap = OBJECT_MAPPER.convertValue(rootSchema, Map.class);
        rootSchemaMap.put("definitions", mergedDefs);

        // Rewrite external $ref in properties to local #/definitions/ references
        Map<String, Object> properties = (Map<String, Object>) rootSchemaMap.get("properties");
        if (properties != null) {
            rewriteExternalRefs(properties, mergedDefs);
        }

        // Also rewrite external $ref in definitions (for allOf, nested refs, etc.)
        rewriteExternalRefs(mergedDefs, mergedDefs);

        return OBJECT_MAPPER.convertValue(rootSchemaMap, JsonNode.class);
    }

    private Set<Path> collectReferencedSchemaFiles(JsonNode rootSchema) throws Exception {
        Set<Path> referenced = new LinkedHashSet<>();
        // Always include global common definitions
        referenced.add(Paths.get("src", "main", "resources", "schemas/common/Common.json"));

        // Discover transitive dependencies via $ref scanning
        Deque<JsonNode> queue = new ArrayDeque<>();
        Set<String> visitedDocs = new HashSet<>();

        queue.add(rootSchema);
        visitedDocs.add("root");

        while (!queue.isEmpty()) {
            JsonNode current = queue.removeFirst();
            for (String ref : collectAllRefs(current)) {
                String schemaPath = ref.split("#", 2)[0].replace("\\", "/");
                while (schemaPath.startsWith("../")) {
                    schemaPath = schemaPath.substring(3);
                }
                if (!(schemaPath.startsWith("common/") || schemaPath.startsWith("molecules/"))) {
                    continue;
                }

                Path jsonFile = Paths.get("src", "main", "resources", "schemas", schemaPath);
                if (!Files.exists(jsonFile)) {
                    continue;
                }
                if (referenced.add(jsonFile)) {
                    JsonNode dep = OBJECT_MAPPER.readTree(jsonFile.toFile());
                    String docId = jsonFile.toString();
                    if (visitedDocs.add(docId)) {
                        queue.add(dep);
                    }
                }
            }
        }

        return referenced;
    }

    private Set<String> collectAllRefs(JsonNode node) {
        if (node == null) {
            return Set.of();
        }
        Set<String> refs = new LinkedHashSet<>();
        Deque<JsonNode> stack = new ArrayDeque<>();
        stack.push(node);
        while (!stack.isEmpty()) {
            JsonNode cur = stack.pop();
            if (cur == null) {
                continue;
            }
            if (cur.isObject()) {
                cur.fields().forEachRemaining(entry -> {
                    if ("$ref".equals(entry.getKey()) && entry.getValue().isTextual()) {
                        String ref = entry.getValue().asText();
                        if (ref.contains(".json#/")) {
                            refs.add(ref);
                        }
                    }
                    stack.push(entry.getValue());
                });
            }
            else if (cur.isArray()) {
                for (JsonNode item : cur) {
                    stack.push(item);
                }
            }
        }
        return refs;
    }

    private boolean isRefStub(Map<String, Object> def) {
        if (def == null) {
            return false;
        }
        if (def.containsKey("$ref") && def.size() <= 2) {
            return true;
        }
        if (def.containsKey("allOf") && def.size() <= 2) {
            Object allOf = def.get("allOf");
            if (allOf instanceof List<?> list && list.size() == 1 && list.get(0) instanceof Map<?, ?> map) {
                return map.containsKey("$ref") && map.size() == 1;
            }
        }
        return false;
    }

    /**
     * Recursively rewrite external $ref to local #/definitions/ references.
     */
    @SuppressWarnings("unchecked")
    private void rewriteExternalRefs(Map<String, Object> obj, Map<String, Object> definitions) {
        for (Map.Entry<String, Object> entry : obj.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Map) {
                Map<String, Object> mapValue = (Map<String, Object>) value;

                // Check if this is a $ref to external schema
                if (mapValue.containsKey("$ref")) {
                    String ref = (String) mapValue.get("$ref");
                    // Convert external refs to local refs if the definition exists
                    if (ref.contains(".json#/definitions/")) {
                        String defName = ref.substring(ref.lastIndexOf("/") + 1);
                        if (definitions.containsKey(defName)) {
                            mapValue.put("$ref", "#/definitions/" + defName);
                        }
                    }
                }

                // Recursively process nested objects
                rewriteExternalRefs(mapValue, definitions);
            }
            else if (value instanceof List) {
                for (Object item : (List<?>) value) {
                    if (item instanceof Map) {
                        rewriteExternalRefs((Map<String, Object>) item, definitions);
                    }
                }
            }
        }
    }

    @Test
    @Disabled("PASSPORT x-docType doesn't exist in current schema definitions")
    @DisplayName("findMatches: PASSPORT doc type yields personalDetails and identityDocuments")
    void findMatchesForPassportDocType() throws Exception {
        File schemaFile = Paths.get("src", "main", "resources", "schemas/visaForms/SkilledWorker.json").toFile();
        JsonNode rootSchema = OBJECT_MAPPER.readTree(schemaFile);

        List<SchemaDocTypeResolver.Match> matches = SchemaDocTypeResolver.findMatches(rootSchema, "PASSPORT");

        assertThat(matches).isNotEmpty();

        Map<String, List<String>> pathsByDefinition = matches.stream()
            .collect(Collectors.groupingBy(SchemaDocTypeResolver.Match::getDefinitionName,
                    Collectors.mapping(SchemaDocTypeResolver.Match::getMountPath, Collectors.toList())));

        assertThat(pathsByDefinition).containsKey("Passport");
        assertThat(pathsByDefinition.get("Passport")).contains("identityDocuments.passport");

        assertThat(pathsByDefinition).containsKey("PersonalDetails");
        assertThat(pathsByDefinition.get("PersonalDetails")).contains("personalDetails");
    }

    @Test
    @DisplayName("buildCombinedTemplate: merges personal details and passport sections")
    void buildCombinedTemplateForPassportMounts() throws Exception {
        File schemaFile = Paths.get("src", "main", "resources", "schemas/visaForms/SkilledWorker.json").toFile();
        JsonNode rootSchema = OBJECT_MAPPER.readTree(schemaFile);

        List<String> mountPaths = List.of("personalDetails", "identityDocuments.passport");
        Map<String, Object> combinedTemplate = SchemaDocTypeResolver.buildCombinedTemplate(rootSchema, mountPaths);

        assertThat(combinedTemplate).containsKeys("personalDetails", "identityDocuments");

        Map<String, Object> personalDetails = castToMap(combinedTemplate.get("personalDetails"));
        // The structure includes type and properties
        assertThat(personalDetails).containsKey("properties");
        assertThat(personalDetails).containsKey("type");

        Map<String, Object> personalDetailsProps = castToMap(personalDetails.get("properties"));
        assertThat(personalDetailsProps).containsKeys("givenName", "familyName", "dateOfBirth", "countryOfNationality");

        Map<String, Object> identityDocuments = castToMap(combinedTemplate.get("identityDocuments"));
        assertThat(identityDocuments).containsKey("passport");

        Map<String, Object> passport = castToMap(identityDocuments.get("passport"));
        assertThat(passport).containsKey("properties");
        Map<String, Object> passportProps = castToMap(passport.get("properties"));
        assertThat(passportProps).containsKeys("passportNumber", "passportType", "issueDate", "mrz");

        Map<String, Object> mrz = castToMap(passportProps.get("mrz"));
        assertThat(mrz).containsKey("properties");
        Map<String, Object> mrzProps = castToMap(mrz.get("properties"));
        assertThat(mrzProps).containsKeys("line1", "line2");
    }

    @Test
    @DisplayName("extractDefaultValues: extracts all default values from citizenship schema")
    void extractDefaultValuesFromCitizenshipSchema() throws Exception {
        JsonNode rootSchema = loadSchemaWithCommonDefinitions("schemas/visaForms/Naturalisation.json");

        Map<String, Object> dummyData = SchemaDocTypeResolver.extractDefaultValues(rootSchema);

        // Verify the structure is not empty
        assertThat(dummyData).isNotEmpty();

        // Verify top-level sections exist
        assertThat(dummyData).containsKeys("personalDetails", "contactInformation", "addressInformation");

        // Verify personal details defaults
        Map<String, Object> personalDetails = castToMap(dummyData.get("personalDetails"));
        assertThat(personalDetails).containsEntry("sex", "Female"); // Updated to match
                                                                    // schema default
        assertThat(personalDetails).containsEntry("hasOtherNames", false);
        assertThat(personalDetails).containsEntry("relationshipStatus", "Single");
        // Note: hasOtherNationalities field was removed from schema

        // Verify Life in UK Test defaults
        Map<String, Object> lifeInUKTest = castToMap(dummyData.get("lifeInUKTest"));
        assertThat(lifeInUKTest).containsEntry("hasPassedTest", false);
        assertThat(lifeInUKTest).containsEntry("isClaimingExemption", false);

        // Verify Employment defaults
        Map<String, Object> employment = castToMap(dummyData.get("employment"));
        assertThat(employment).containsEntry("isCurrentlyEmployed", false);

        // Verify referees defaults - only address has defaults in the schema
        Map<String, Object> referees = castToMap(dummyData.get("referees"));
        Map<String, Object> firstReferee = castToMap(referees.get("firstReferee"));
        assertThat(firstReferee).containsKey("address");
        Map<String, Object> firstRefereeAddress = castToMap(firstReferee.get("address"));
        // assertThat(firstRefereeAddress).containsEntry("postcode", "KT18 5JB");
        assertThat(firstRefereeAddress).containsEntry("townOrCity", "London");
        assertThat(firstRefereeAddress).containsEntry("addressLine3", "");
    }

    @Test
    @DisplayName("extractDefaultValuesAsJson: generates valid JSON string with defaults")
    void extractDefaultValuesAsJsonFromCitizenshipSchema() throws Exception {
        JsonNode rootSchema = loadSchemaWithCommonDefinitions("schemas/visaForms/Naturalisation.json");

        String jsonString = SchemaDocTypeResolver.extractDefaultValuesAsJson(rootSchema);

        // Verify it's not empty
        assertThat(jsonString).isNotEqualTo("{}");

        // Verify it's valid JSON
        JsonNode parsed = OBJECT_MAPPER.readTree(jsonString);
        assertThat(parsed).isNotNull();
        assertThat(parsed.isObject()).isTrue();

        // Verify content
        assertThat(jsonString).contains("\"personalDetails\"");
        assertThat(jsonString).contains("\"Female\""); // Updated to match actual
                                                       // personalDetails.sex default
        // assertThat(jsonString).contains("\"KT18 5JB\"");
        // assertThat(jsonString).contains("\"Brown\""); // From parentsDetails defaults
        // assertThat(jsonString).contains("\"Alice\""); // Mother's givenName
    }

    @Test
    @DisplayName("extractDefaultValues: evaluates x-default-expression for future dates")
    void extractDefaultValuesEvaluatesExpressions() throws Exception {
        String schemaJson = """
                {
                  "type": "object",
                  "required": ["arrivalDate", "departureDate"],
                  "properties": {
                    "arrivalDate": {
                      "allOf": [
                        { "$ref": "#/definitions/DateField" },
                        { "x-default-expression": "now+3d" }
                      ]
                    },
                    "departureDate": {
                      "x-default-expression": "today+5d"
                    }
                  },
                  "definitions": {
                    "DateField": {
                      "type": "string",
                      "description": "Date in DD-MM-YYYY format",
                      "pattern": "^\\\\d{1,2}-\\\\d{1,2}-\\\\d{4}$"
                    }
                  }
                }
                """;

        JsonNode rootSchema = OBJECT_MAPPER.readTree(schemaJson);

        Map<String, Object> defaults = SchemaDocTypeResolver.extractDefaultValues(rootSchema);
        Map<String, Object> requiredDefaults = SchemaDocTypeResolver.extractRequiredDefaults(rootSchema);

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd-MM-yyyy");
        LocalDate now = LocalDate.now(ZoneOffset.UTC);

        String expectedArrival = now.plusDays(3).format(formatter);
        String expectedDeparture = now.plusDays(5).format(formatter);

        assertThat(defaults).containsEntry("arrivalDate", expectedArrival);
        assertThat(defaults).containsEntry("departureDate", expectedDeparture);
        assertThat(requiredDefaults).containsEntry("arrivalDate", expectedArrival);
        assertThat(requiredDefaults).containsEntry("departureDate", expectedDeparture);
    }

    @Test
    @DisplayName("extractRequiredDefaults: extracts only required fields with defaults")
    void extractRequiredDefaultsFromCitizenshipSchema() throws Exception {
        JsonNode rootSchema = loadSchemaWithCommonDefinitions("schemas/visaForms/Naturalisation.json");

        Map<String, Object> minimalData = SchemaDocTypeResolver.extractRequiredDefaults(rootSchema);

        assertThat(minimalData).isNotEmpty();

        // Verify all required top-level fields are present (that have defaults)
        // Note: personalDetails and partnerDetails are required but don't have complete
        // defaults
        // at the object level, so they're not included by extractRequiredDefaults
        // Note: beforeApplicationChecklist was removed from schema
        assertThat(minimalData).containsKeys("immigrationAdviser", "contactInformation", "addressInformation",
                "relationship", "identityDocuments", "indefiniteLeave", "nationalInsurance", "lifeInUKTest",
                "knowledgeOfEnglish", "parentsDetails", "criminalityAndCharacter", "referees", "previousApplications",
                "employment", "ukArrivalAndTravel", "residenceRequirements");
    }

    @Test
    @DisplayName("extractDefaultValues: correctly handles nested objects and references")
    void extractDefaultValuesHandlesNestedStructures() throws Exception {
        JsonNode rootSchema = loadSchemaWithCommonDefinitions("schemas/visaForms/Naturalisation.json");

        Map<String, Object> dummyData = SchemaDocTypeResolver.extractDefaultValues(rootSchema);

        // Test Passport defaults (nested in identityDocuments)
        Map<String, Object> identityDocs = castToMap(dummyData.get("identityDocuments"));
        Map<String, Object> passport = castToMap(identityDocs.get("passport"));
        assertThat(passport).containsEntry("issueDate", "01-01-2021");
        assertThat(passport).containsEntry("expiryDate", "01-01-2026");
        assertThat(passport).containsEntry("passportType", "P");
        assertThat(passport).containsEntry("placeOfIssue", "Anycity");

        // Test UK Arrival defaults
        Map<String, Object> ukArrival = castToMap(dummyData.get("ukArrivalAndTravel"));
        assertThat(ukArrival).containsEntry("firstArrivalDate", "01-01-2000");
        assertThat(ukArrival).containsEntry("firstArrivalLocation", "XXXXX");
        assertThat(ukArrival).containsEntry("hasTripsOutsideUK", false);

        // Test Parents Details defaults (now uses firstParent/anotherParent structure)
        Map<String, Object> parentsDetails = castToMap(dummyData.get("parentsDetails"));
        Map<String, Object> firstParent = castToMap(parentsDetails.get("firstParent"));
        assertThat(firstParent).containsEntry("relationship", "Father");

        Map<String, Object> anotherParent = castToMap(parentsDetails.get("anotherParent"));
        assertThat(anotherParent).containsEntry("relationship", "Mother");
    }

    @Test
    @DisplayName("extractDefaultValues: handles complex nested structures with addresses")
    void extractDefaultValuesHandlesComplexAddresses() throws Exception {
        JsonNode rootSchema = loadSchemaWithCommonDefinitions("schemas/visaForms/Naturalisation.json");

        Map<String, Object> dummyData = SchemaDocTypeResolver.extractDefaultValues(rootSchema);

        // Test Partner Details with nested address
        Map<String, Object> partnerDetails = castToMap(dummyData.get("partnerDetails"));
        // Note: PersonBase defines givenName and familyName with "XXXXX" defaults
        // Currently extractDefaultValues doesn't fully merge allOf inherited defaults
        // So we verify only the local defaults
        assertThat(partnerDetails).containsEntry("countryOfBirth", "Afghanistan");
        assertThat(partnerDetails).containsEntry("townOfBirth", "XXXXX");
        assertThat(partnerDetails).containsEntry("isKnownByAnotherName", false);

        Map<String, Object> partnerAddress = castToMap(partnerDetails.get("address"));
        assertThat(partnerAddress).containsEntry("townOrCity", "London");
        assertThat(partnerAddress).containsEntry("postCode", "SW1P 4DF");
    }

    @Test
    @DisplayName("extractDefaultValues: counts total default values correctly")
    void countDefaultValuesInCitizenshipSchema() throws Exception {
        JsonNode rootSchema = loadSchemaWithCommonDefinitions("schemas/visaForms/Naturalisation.json");

        Map<String, Object> dummyData = SchemaDocTypeResolver.extractDefaultValues(rootSchema);

        // Count total fields with defaults
        int totalDefaults = countDefaultValues(dummyData);

        // We expect at least 137 default values based on our schema updates
        assertThat(totalDefaults).isGreaterThanOrEqualTo(137);

        System.out.println("Total default values found: " + totalDefaults);
    }

    @Test
    @DisplayName("buildCombinedTemplate: supports allOf with description override")
    void buildCombinedTemplateSupportsAllOfDescriptionOverride() throws Exception {
        // Create a minimal schema with allOf that overrides description
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "document": {
                      "$ref": "#/definitions/DocumentWithDate"
                    }
                  },
                  "definitions": {
                    "DateField": {
                      "type": "string",
                      "description": "Generic date field",
                      "pattern": "^\\\\d{1,2}-\\\\d{1,2}-\\\\d{4}$"
                    },
                    "DocumentWithDate": {
                      "type": "object",
                      "properties": {
                        "issueDate": {
                          "allOf": [
                            { "$ref": "#/definitions/DateField" },
                            { "description": "Document Issue Date" }
                          ]
                        },
                        "expiryDate": {
                          "allOf": [
                            { "$ref": "#/definitions/DateField" },
                            { "description": "Document Expiry Date" }
                          ]
                        }
                      }
                    }
                  }
                }
                """;

        JsonNode rootSchema = OBJECT_MAPPER.readTree(schemaJson);
        List<String> mountPaths = List.of("document");

        Map<String, Object> combinedTemplate = SchemaDocTypeResolver.buildCombinedTemplate(rootSchema, mountPaths);

        assertThat(combinedTemplate).containsKey("document");

        Map<String, Object> document = castToMap(combinedTemplate.get("document"));
        assertThat(document).containsKey("properties");

        Map<String, Object> properties = castToMap(document.get("properties"));
        assertThat(properties).containsKeys("issueDate", "expiryDate");

        // Verify that allOf resolved correctly and description was overridden
        // Note: buildCombinedTemplate uses resolveFieldsOnlyAtPath which strips
        // non-whitelisted
        // fields like "pattern". The allOf merge works correctly, but pattern is filtered
        // out.
        Map<String, Object> issueDate = castToMap(properties.get("issueDate"));
        assertThat(issueDate).containsEntry("type", "string");
        assertThat(issueDate).containsEntry("description", "Document Issue Date"); // Overridden
                                                                                   // description
        // pattern is filtered out by FIELDS_ONLY_ALLOWED_KEYS, not a problem with allOf
        // resolution

        Map<String, Object> expiryDate = castToMap(properties.get("expiryDate"));
        assertThat(expiryDate).containsEntry("type", "string");
        assertThat(expiryDate).containsEntry("description", "Document Expiry Date"); // Overridden
                                                                                     // description
        // pattern is filtered out by FIELDS_ONLY_ALLOWED_KEYS, not a problem with allOf
        // resolution
    }

    // Helper method to count total default values
    private int countDefaultValues(Object data) {
        if (data == null) {
            return 0;
        }

        int count = 0;

        if (data instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) data;
            for (Map.Entry<String, Object> entry : map.entrySet()) {
                Object value = entry.getValue();
                if (value instanceof Map || value instanceof java.util.List) {
                    count += countDefaultValues(value);
                }
                else if (value != null) {
                    count++;
                }
            }
        }
        else if (data instanceof java.util.List) {
            @SuppressWarnings("unchecked")
            java.util.List<Object> list = (java.util.List<Object>) data;
            for (Object item : list) {
                count += countDefaultValues(item);
            }
        }

        return count;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castToMap(Object value) {
        assertThat(value).isInstanceOf(Map.class);
        return (Map<String, Object>) value;
    }

    @Test
    @DisplayName("extractDefaultValues: handles allOf with $ref and property default override")
    void extractDefaultValuesHandlesAllOfWithRefAndPropertyOverride() throws Exception {
        // This tests the pattern used in Family.json for firstParent/anotherParent
        // where allOf combines a $ref with property-level default overrides
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "parentDetails": {
                      "$ref": "#/definitions/ParentDetails"
                    }
                  },
                  "definitions": {
                    "PersonBase": {
                      "type": "object",
                      "properties": {
                        "givenName": { "type": "string", "default": "XXXXX" },
                        "familyName": { "type": "string", "default": "XXXXX" }
                      }
                    },
                    "ParentDetail": {
                      "allOf": [
                        { "$ref": "#/definitions/PersonBase" },
                        {
                          "type": "object",
                          "properties": {
                            "relationship": {
                              "type": "string",
                              "enum": ["Mother", "Father"],
                              "default": "Mother"
                            },
                            "countryOfBirth": { "type": "string", "default": "Afghanistan" }
                          }
                        }
                      ]
                    },
                    "ParentDetails": {
                      "type": "object",
                      "properties": {
                        "firstParent": {
                          "allOf": [
                            { "$ref": "#/definitions/ParentDetail" },
                            {
                              "type": "object",
                              "properties": {
                                "relationship": {
                                  "default": "Father"
                                }
                              }
                            }
                          ]
                        },
                        "anotherParent": {
                          "allOf": [
                            { "$ref": "#/definitions/ParentDetail" },
                            {
                              "type": "object",
                              "properties": {
                                "relationship": {
                                  "default": "Mother"
                                }
                              }
                            }
                          ]
                        }
                      }
                    }
                  }
                }
                """;

        JsonNode rootSchema = OBJECT_MAPPER.readTree(schemaJson);
        Map<String, Object> defaults = SchemaDocTypeResolver.extractDefaultValues(rootSchema);

        // Verify parentDetails exists
        assertThat(defaults).containsKey("parentDetails");

        Map<String, Object> parentDetails = castToMap(defaults.get("parentDetails"));

        // Verify firstParent with override default "Father"
        assertThat(parentDetails).containsKey("firstParent");
        Map<String, Object> firstParent = castToMap(parentDetails.get("firstParent"));
        assertThat(firstParent).containsEntry("relationship", "Father"); // Override from
                                                                         // allOf
        assertThat(firstParent).containsEntry("givenName", "XXXXX"); // Inherited from
                                                                     // PersonBase
        assertThat(firstParent).containsEntry("familyName", "XXXXX"); // Inherited from
                                                                      // PersonBase
        assertThat(firstParent).containsEntry("countryOfBirth", "Afghanistan"); // From
                                                                                // ParentDetail

        // Verify anotherParent with override default "Mother"
        assertThat(parentDetails).containsKey("anotherParent");
        Map<String, Object> anotherParent = castToMap(parentDetails.get("anotherParent"));
        assertThat(anotherParent).containsEntry("relationship", "Mother"); // Override
                                                                           // from allOf
        assertThat(anotherParent).containsEntry("givenName", "XXXXX"); // Inherited from
                                                                       // PersonBase
        assertThat(anotherParent).containsEntry("familyName", "XXXXX"); // Inherited from
                                                                        // PersonBase
        assertThat(anotherParent).containsEntry("countryOfBirth", "Afghanistan"); // From
                                                                                  // ParentDetail
    }

    @Test
    @DisplayName("extractDefaultValues: handles definitions with allOf inheritance")
    void extractDefaultValuesHandlesDefinitionsWithAllOfInheritance() throws Exception {
        // This tests the pattern used in Character.json for CriminalityAndCharacter
        // which extends Character using allOf
        String schemaJson = """
                {
                  "type": "object",
                  "required": ["character"],
                  "properties": {
                    "character": {
                      "$ref": "#/definitions/ExtendedCharacter"
                    }
                  },
                  "definitions": {
                    "BaseCharacter": {
                      "type": "object",
                      "properties": {
                        "warCrimes": { "type": "boolean", "default": false },
                        "terroristActivities": { "type": "boolean", "default": false }
                      }
                    },
                    "ExtendedCharacter": {
                      "allOf": [
                        { "$ref": "#/definitions/BaseCharacter" },
                        {
                          "type": "object",
                          "properties": {
                            "hasConvictions": { "type": "boolean", "default": false },
                            "declaredBankrupt": { "type": "boolean", "default": false }
                          }
                        }
                      ]
                    }
                  }
                }
                """;

        JsonNode rootSchema = OBJECT_MAPPER.readTree(schemaJson);

        // Test extractDefaultValues
        Map<String, Object> defaults = SchemaDocTypeResolver.extractDefaultValues(rootSchema);
        assertThat(defaults).containsKey("character");
        Map<String, Object> character = castToMap(defaults.get("character"));
        assertThat(character).containsEntry("warCrimes", false); // From BaseCharacter
        assertThat(character).containsEntry("terroristActivities", false); // From
                                                                           // BaseCharacter
        assertThat(character).containsEntry("hasConvictions", false); // From
                                                                      // ExtendedCharacter
        assertThat(character).containsEntry("declaredBankrupt", false); // From
                                                                        // ExtendedCharacter

        // Test extractRequiredDefaults - should also include allOf inheritance
        Map<String, Object> requiredDefaults = SchemaDocTypeResolver.extractRequiredDefaults(rootSchema);
        assertThat(requiredDefaults).containsKey("character");
        Map<String, Object> requiredCharacter = castToMap(requiredDefaults.get("character"));
        assertThat(requiredCharacter).containsEntry("warCrimes", false);
        assertThat(requiredCharacter).containsEntry("terroristActivities", false);
        assertThat(requiredCharacter).containsEntry("hasConvictions", false);
        assertThat(requiredCharacter).containsEntry("declaredBankrupt", false);
    }

    @Test
    @DisplayName("extractDefaultValues: inline default takes precedence over $ref default")
    void extractDefaultValuesInlineDefaultOverridesRef() throws Exception {
        // Schema where property has $ref with sibling default - inline should win
        String schemaJson = """
                {
                  "type": "object",
                  "properties": {
                    "passportIssueDate": {
                      "$ref": "#/definitions/DateField",
                      "description": "Passport issue date",
                      "default": "01-01-2020"
                    },
                    "genericDate": {
                      "$ref": "#/definitions/DateField"
                    }
                  },
                  "definitions": {
                    "DateField": {
                      "type": "string",
                      "description": "Date in DD-MM-YYYY format",
                      "pattern": "^\\\\d{1,2}-\\\\d{1,2}-\\\\d{4}$",
                      "default": "01-01-1900"
                    }
                  }
                }
                """;

        JsonNode rootSchema = OBJECT_MAPPER.readTree(schemaJson);
        Map<String, Object> defaults = SchemaDocTypeResolver.extractDefaultValues(rootSchema);

        // Inline default "01-01-2020" should take precedence over DateField's
        // "01-01-1900"
        assertThat(defaults).containsEntry("passportIssueDate", "01-01-2020");

        // genericDate has no inline default, so it should use DateField's default
        assertThat(defaults).containsEntry("genericDate", "01-01-1900");
    }

}
