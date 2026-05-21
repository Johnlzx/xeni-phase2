package com.cosxai.legalcase.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test JSON Schema file validation.
 */
@SpringBootTest
class SchemaValidatorTest {

    @Autowired
    private SchemaValidator schemaValidator;

    @Autowired
    private ObjectMapper objectMapper;

    private final ResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();

    @Test
    void shouldValidateAllCommonSchemas() throws IOException {
        validateSchemasInDirectory("classpath:schemas/common/*.json", "common");
    }

    @Test
    void shouldValidateAllMoleculeSchemas() throws IOException {
        validateSchemasInDirectory("classpath:schemas/molecules/*.json", "molecules");
    }

    @Test
    void shouldValidateAllVisaFormSchemas() throws IOException {
        validateSchemasInDirectory("classpath:schemas/visaForms/*.json", "visaForms");
    }

    private void validateSchemasInDirectory(String pattern, String directory) throws IOException {
        Resource[] resources = resourceResolver.getResources(pattern);

        assertThat(resources).as("Should find schemas in " + directory).isNotEmpty();

        int validCount = 0;
        int warningCount = 0;

        for (Resource resource : resources) {
            String filename = resource.getFilename();
            if (filename == null)
                continue;

            Map<String, Object> schema = loadSchemaFile(resource);
            String schemaName = filename.replace(".json", "");

            SchemaValidator.ValidationResult result = schemaValidator.validateSchema(schema, schemaName);

            System.out.println("\n=== Validating " + directory + "/" + filename + " ===");

            if (result.valid()) {
                System.out.println("✅ VALID");
                validCount++;
            }
            else {
                System.out.println("❌ INVALID:");
                System.out.println(result.getErrorSummary());
            }

            if (result.hasWarnings()) {
                System.out.println("⚠️  WARNINGS:");
                result.warnings().forEach(w -> System.out.println("  - " + w));
                warningCount++;
            }

            // Assert that schema is valid (no errors)
            assertThat(result.valid()).as("Schema %s/%s should be valid", directory, filename).isTrue();
        }

        System.out.println("\n=== Summary for " + directory + " ===");
        System.out.println("Valid schemas: " + validCount + "/" + resources.length);
        System.out.println("Schemas with warnings: " + warningCount);
    }

    private Map<String, Object> loadSchemaFile(Resource resource) throws IOException {
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, new TypeReference<>() {
            });
        }
    }

}
