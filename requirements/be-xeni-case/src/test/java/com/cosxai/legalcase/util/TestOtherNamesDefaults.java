package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

public class TestOtherNamesDefaults {

    public static void main(String[] args) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        File schemaFile = Paths.get("src", "main", "resources", "schemas/visaForms/Naturalisation.json").toFile();
        JsonNode rootSchema = mapper.readTree(schemaFile);

        Map<String, Object> dummyData = SchemaDocTypeResolver.extractDefaultValues(rootSchema);

        // Check personalDetails
        if (dummyData.containsKey("personalDetails")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> personalDetails = (Map<String, Object>) dummyData.get("personalDetails");

            System.out.println("=== personalDetails.otherNames ===");
            if (personalDetails.containsKey("otherNames")) {
                Object otherNames = personalDetails.get("otherNames");
                System.out.println("otherNames type: " + otherNames.getClass().getSimpleName());
                System.out.println("otherNames value: " + mapper.writeValueAsString(otherNames));

                if (otherNames instanceof List) {
                    @SuppressWarnings("unchecked")
                    List<Object> list = (List<Object>) otherNames;
                    System.out.println("otherNames size: " + list.size());
                    if (!list.isEmpty()) {
                        System.out.println("First item: " + mapper.writeValueAsString(list.get(0)));
                    }
                }
            }
            else {
                System.out.println("otherNames NOT FOUND in personalDetails");
            }

            System.out.println("\n=== personalDetails.otherNationalities ===");
            if (personalDetails.containsKey("otherNationalities")) {
                Object otherNationalities = personalDetails.get("otherNationalities");
                System.out.println("otherNationalities type: " + otherNationalities.getClass().getSimpleName());
                System.out.println("otherNationalities value: " + mapper.writeValueAsString(otherNationalities));
            }
            else {
                System.out.println("otherNationalities NOT FOUND in personalDetails");
            }
        }
    }

}