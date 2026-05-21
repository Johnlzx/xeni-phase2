package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.nio.file.Paths;
import java.util.Map;

public class TestRequiredDefaults {

    public static void main(String[] args) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        File schemaFile = Paths.get("src", "main", "resources", "schemas/visaForms/Naturalisation.json").toFile();
        JsonNode rootSchema = mapper.readTree(schemaFile);

        System.out.println("=== Testing extractRequiredDefaults ===");
        Map<String, Object> requiredDefaults = SchemaDocTypeResolver.extractRequiredDefaults(rootSchema);

        System.out.println("Has parentsDetails: " + requiredDefaults.containsKey("parentsDetails"));
        System.out.println("Keys in required defaults: " + requiredDefaults.keySet());

        if (requiredDefaults.containsKey("parentsDetails")) {
            System.out.println("parentsDetails: " + mapper.writeValueAsString(requiredDefaults.get("parentsDetails")));
        }

        System.out.println("\n=== Testing extractDefaultValues ===");
        Map<String, Object> allDefaults = SchemaDocTypeResolver.extractDefaultValues(rootSchema);
        System.out.println("Has parentsDetails: " + allDefaults.containsKey("parentsDetails"));
        if (allDefaults.containsKey("parentsDetails")) {
            System.out.println("parentsDetails: " + mapper.writeValueAsString(allDefaults.get("parentsDetails")));
        }
    }

}