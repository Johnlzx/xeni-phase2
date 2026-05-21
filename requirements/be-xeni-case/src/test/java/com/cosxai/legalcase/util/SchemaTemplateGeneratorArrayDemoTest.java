package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SchemaTemplateGeneratorArrayDemoTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void testArrayWithDemoData_ukVisits() throws IOException {
        // Create a schema similar to ukVisits in the actual profile schema
        String schemaJson = """
                {
                    "type": "object",
                    "properties": {
                        "ukVisits": {
                            "type": "array",
                            "items": {
                                "$ref": "#/definitions/UKVisit"
                            }
                        }
                    },
                    "definitions": {
                        "UKVisit": {
                            "type": "object",
                            "properties": {
                                "arrivalDate": {
                                    "type": "string",
                                    "format": "date"
                                },
                                "departureDate": {
                                    "type": "string",
                                    "format": "date"
                                },
                                "purpose": {
                                    "type": "string"
                                },
                                "visaType": {
                                    "type": "string"
                                },
                                "wasRefusedEntry": {
                                    "type": "boolean"
                                }
                            }
                        }
                    }
                }
                """;

        Map<String, Object> schema = objectMapper.readValue(schemaJson, Map.class);
        Map<String, Object> template = SchemaTemplateGenerator.generateTemplateFromSchema(schema);

        // Print the generated template for demonstration
        String jsonOutput = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(template);
        System.out.println("Generated Template with Demo Data:");
        System.out.println(jsonOutput);

        // Verify the structure
        assertTrue(template.containsKey("ukVisits"));
        Object ukVisitsObj = template.get("ukVisits");
        assertInstanceOf(List.class, ukVisitsObj);

        List<?> ukVisits = (List<?>) ukVisitsObj;
        assertFalse(ukVisits.isEmpty(), "ukVisits should contain demo data, not be empty");
        assertEquals(1, ukVisits.size(), "Should have exactly one demo item");

        // Verify the demo object structure
        Object firstVisit = ukVisits.get(0);
        assertInstanceOf(Map.class, firstVisit);

        Map<?, ?> visitMap = (Map<?, ?>) firstVisit;
        assertEquals(5, visitMap.size(), "Should have all 5 fields");
        assertTrue(visitMap.containsKey("arrivalDate"));
        assertTrue(visitMap.containsKey("departureDate"));
        assertTrue(visitMap.containsKey("purpose"));
        assertTrue(visitMap.containsKey("visaType"));
        assertTrue(visitMap.containsKey("wasRefusedEntry"));

        // Verify field types
        assertEquals("", visitMap.get("arrivalDate"), "Date fields should be empty strings");
        assertEquals("", visitMap.get("departureDate"), "Date fields should be empty strings");
        assertEquals("", visitMap.get("purpose"), "String fields should be empty strings");
        assertEquals("", visitMap.get("visaType"), "String fields should be empty strings");
        assertEquals("#boolean type", visitMap.get("wasRefusedEntry"), "Boolean fields should have marker");
    }

    @Test
    void testComplexNestedArrays() throws IOException {
        // Test with a complex nested structure
        String schemaJson = """
                {
                    "type": "object",
                    "properties": {
                        "companies": {
                            "type": "array",
                            "items": {
                                "$ref": "#/definitions/Company"
                            }
                        }
                    },
                    "definitions": {
                        "Company": {
                            "type": "object",
                            "properties": {
                                "name": {
                                    "type": "string"
                                },
                                "employees": {
                                    "type": "array",
                                    "items": {
                                        "$ref": "#/definitions/Employee"
                                    }
                                },
                                "revenue": {
                                    "type": "number"
                                }
                            }
                        },
                        "Employee": {
                            "type": "object",
                            "properties": {
                                "name": {
                                    "type": "string"
                                },
                                "role": {
                                    "type": "string"
                                },
                                "skills": {
                                    "type": "array",
                                    "items": {
                                        "type": "string"
                                    }
                                }
                            }
                        }
                    }
                }
                """;

        Map<String, Object> schema = objectMapper.readValue(schemaJson, Map.class);
        Map<String, Object> template = SchemaTemplateGenerator.generateTemplateFromSchema(schema);

        // Print the generated template
        String jsonOutput = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(template);
        System.out.println("\nComplex Nested Template with Demo Data:");
        System.out.println(jsonOutput);

        // Verify companies array has demo data
        List<?> companies = (List<?>) template.get("companies");
        assertNotNull(companies);
        assertEquals(1, companies.size(), "Should have one demo company");

        // Verify company structure
        Map<?, ?> company = (Map<?, ?>) companies.get(0);
        assertEquals("", company.get("name"));
        assertEquals("#number type", company.get("revenue"));

        // Verify nested employees array also has demo data
        List<?> employees = (List<?>) company.get("employees");
        assertNotNull(employees);
        assertEquals(1, employees.size(), "Should have one demo employee");

        // Verify employee structure
        Map<?, ?> employee = (Map<?, ?>) employees.get(0);
        assertEquals("", employee.get("name"));
        assertEquals("", employee.get("role"));

        // Verify deeply nested skills array
        List<?> skills = (List<?>) employee.get("skills");
        assertNotNull(skills);
        assertEquals(1, skills.size(), "Should have one demo skill");
        assertEquals("", skills.get(0), "Skill should be an empty string");
    }

    @Test
    void testCompareOldVsNewBehavior() throws IOException {
        String schemaJson = """
                {
                    "type": "object",
                    "properties": {
                        "data": {
                            "type": "array",
                            "items": {
                                "type": "object",
                                "properties": {
                                    "id": {"type": "number"},
                                    "value": {"type": "string"}
                                }
                            }
                        }
                    }
                }
                """;

        Map<String, Object> schema = objectMapper.readValue(schemaJson, Map.class);
        Map<String, Object> template = SchemaTemplateGenerator.generateTemplateFromSchema(schema);

        System.out.println("\nComparison - New Behavior:");
        System.out.println("Before: \"data\": []");

        String jsonOutput = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(template);
        System.out.println("After: " + jsonOutput);

        List<?> data = (List<?>) template.get("data");
        assertNotNull(data);
        assertEquals(1, data.size(), "Should now contain one demo item instead of empty array");

        Map<?, ?> item = (Map<?, ?>) data.get(0);
        assertEquals("#number type", item.get("id"));
        assertEquals("", item.get("value"));
    }

}