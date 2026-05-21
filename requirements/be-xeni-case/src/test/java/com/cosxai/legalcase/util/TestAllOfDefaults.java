package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;

/**
 * Test to verify that extractDefaultValues handles allOf with default values correctly
 */
public class TestAllOfDefaults {

    public static void main(String[] args) throws Exception {
        ObjectMapper mapper = new ObjectMapper();

        // Create a test schema with allOf containing default value
        String schemaJson = """
                {
                  "$schema": "https://json-schema.org/draft/2019-09/schema",
                  "type": "object",
                  "definitions": {
                    "DateField": {
                      "type": "string",
                      "pattern": "^\\\\d{2}-\\\\d{2}-\\\\d{4}$",
                      "description": "Date in DD-MM-YYYY format"
                    },
                    "PersonBase": {
                      "type": "object",
                      "properties": {
                        "givenName": {
                          "type": "string",
                          "default": "John"
                        },
                        "familyName": {
                          "type": "string",
                          "default": "Doe"
                        },
                        "dateOfBirth": {
                          "allOf": [
                            {
                              "$ref": "#/definitions/DateField"
                            },
                            {
                              "default": "01-01-1990"
                            }
                          ]
                        }
                      }
                    }
                  },
                  "properties": {
                    "personalDetails": {
                      "$ref": "#/definitions/PersonBase"
                    }
                  }
                }
                """;

        JsonNode rootSchema = mapper.readTree(schemaJson);

        System.out.println("=== Test: allOf with default value ===");
        System.out.println("Schema structure:");
        System.out.println(mapper.writerWithDefaultPrettyPrinter().writeValueAsString(rootSchema));

        Map<String, Object> dummyData = SchemaDocTypeResolver.extractDefaultValues(rootSchema);

        String jsonString = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(dummyData);
        System.out.println("\n=== Extracted defaults ===");
        System.out.println(jsonString);

        // Verify results
        System.out.println("\n=== Verification ===");
        System.out.println("Has personalDetails: " + dummyData.containsKey("personalDetails"));

        if (dummyData.containsKey("personalDetails")) {
            Map<String, Object> personalDetails = (Map<String, Object>) dummyData.get("personalDetails");
            System.out.println("Has givenName: " + personalDetails.containsKey("givenName"));
            System.out.println("givenName value: " + personalDetails.get("givenName"));

            System.out.println("Has familyName: " + personalDetails.containsKey("familyName"));
            System.out.println("familyName value: " + personalDetails.get("familyName"));

            System.out.println("Has dateOfBirth: " + personalDetails.containsKey("dateOfBirth"));
            System.out.println("dateOfBirth value: " + personalDetails.get("dateOfBirth"));

            // Check if dateOfBirth default was extracted correctly
            if (personalDetails.containsKey("dateOfBirth")) {
                String dateOfBirth = (String) personalDetails.get("dateOfBirth");
                if ("01-01-1990".equals(dateOfBirth)) {
                    System.out.println("\n✓ SUCCESS: dateOfBirth default value from allOf was extracted correctly!");
                }
                else {
                    System.out.println("\n✗ FAILED: Expected '01-01-1990', got '" + dateOfBirth + "'");
                }
            }
            else {
                System.out.println("\n✗ FAILED: dateOfBirth was not extracted");
            }
        }
        else {
            System.out.println("\n✗ FAILED: personalDetails not found in dummy data");
        }
    }

}