package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.nio.file.Paths;
import java.util.Map;

public class TestExtractDefaults {

    public static void main(String[] args) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        File schemaFile = Paths.get("src", "main", "resources", "schemas/visaForms/Naturalisation.json").toFile();
        JsonNode rootSchema = mapper.readTree(schemaFile);

        Map<String, Object> dummyData = SchemaDocTypeResolver.extractDefaultValues(rootSchema);

        // Print as JSON
        String jsonString = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(dummyData);
        System.out.println("Extracted defaults:");
        System.out.println(jsonString);

        // Check specific sections
        System.out.println("\n=== Checking specific sections ===");
        System.out.println("Has referees: " + dummyData.containsKey("referees"));
        if (dummyData.containsKey("referees")) {
            Map<String, Object> referees = (Map<String, Object>) dummyData.get("referees");
            System.out.println("Has firstReferee: " + referees.containsKey("firstReferee"));
            if (referees.containsKey("firstReferee")) {
                Map<String, Object> firstRef = (Map<String, Object>) referees.get("firstReferee");
                System.out.println("firstReferee keys: " + firstRef.keySet());
            }
        }

        System.out.println("\nHas parentsDetails: " + dummyData.containsKey("parentsDetails"));
        if (dummyData.containsKey("parentsDetails")) {
            Map<String, Object> parents = (Map<String, Object>) dummyData.get("parentsDetails");
            System.out.println("Has mother: " + parents.containsKey("mother"));
            System.out.println("Has father: " + parents.containsKey("father"));
        }
    }

}