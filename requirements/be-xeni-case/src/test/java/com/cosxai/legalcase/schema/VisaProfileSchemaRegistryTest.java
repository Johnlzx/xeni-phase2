package com.cosxai.legalcase.schema;

import com.cosxai.legalcase.enums.VisaType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test for VisaProfileSchemaRegistry initialization and schema validation.
 */
@SpringBootTest
@ActiveProfiles("test")
class VisaProfileSchemaRegistryTest {

    @Autowired
    private VisaProfileSchemaRegistry schemaRegistry;

    @Test
    void shouldLoadAndValidateAllSchemas() {
        // Verify all schemas are loaded and validated successfully
        assertThat(schemaRegistry.getAvailableVisaTypes()).isNotEmpty()
            .containsAll(java.util.Set.of(VisaType.VISITOR_VISA, VisaType.NATURALISATION, VisaType.SKILLED_WORKER,
                    VisaType.PARTNER_OUTSIDE_UK_VISA));
    }

    @Test
    void shouldValidateVisitorVisaSchema() {
        ComposedSchema schema = schemaRegistry.getSchema(VisaType.VISITOR_VISA);
        assertThat(schema).isNotNull();
        assertThat(schema.getVisaType()).isEqualTo(VisaType.VISITOR_VISA);
        assertThat(schema.getJsonSchema()).isNotNull();
        assertThat(schema.getJsonSchema()).containsKey("definitions");
    }

    @Test
    void shouldValidateNaturalisationSchema() {
        ComposedSchema schema = schemaRegistry.getSchema(VisaType.NATURALISATION);
        assertThat(schema).isNotNull();
        assertThat(schema.getVisaType()).isEqualTo(VisaType.NATURALISATION);
        assertThat(schema.getJsonSchema()).isNotNull();
        assertThat(schema.getJsonSchema()).containsKey("definitions");
    }

    @Test
    void shouldValidateSkilledWorkerSchema() {
        ComposedSchema schema = schemaRegistry.getSchema(VisaType.SKILLED_WORKER);
        assertThat(schema).isNotNull();
        assertThat(schema.getVisaType()).isEqualTo(VisaType.SKILLED_WORKER);
        assertThat(schema.getJsonSchema()).isNotNull();
        assertThat(schema.getJsonSchema()).containsKey("definitions");
    }

    @Test
    void shouldValidatePartnerOutsideUKSchema() {
        ComposedSchema schema = schemaRegistry.getSchema(VisaType.PARTNER_OUTSIDE_UK_VISA);
        assertThat(schema).isNotNull();
        assertThat(schema.getVisaType()).isEqualTo(VisaType.PARTNER_OUTSIDE_UK_VISA);
        assertThat(schema.getJsonSchema()).isNotNull();
        assertThat(schema.getJsonSchema()).containsKey("definitions");
    }

    @Test
    void shouldHaveLlmHints() {
        assertThat(schemaRegistry.getLlmHintCount()).isGreaterThan(0);
        assertThat(schemaRegistry.getAllLlmHints()).isNotEmpty();
    }

    @Test
    void shouldFilterLlmHintsByVisaType() {
        var visitorHints = schemaRegistry.getLlmHintsByVisaType(VisaType.VISITOR_VISA);
        assertThat(visitorHints).isNotEmpty();

        var naturalisationHints = schemaRegistry.getLlmHintsByVisaType(VisaType.NATURALISATION);
        assertThat(naturalisationHints).isNotEmpty();
    }

    @Test
    void shouldValidateSchemaStructure() {
        // Test that all schemas have required properties after composition
        for (VisaType visaType : schemaRegistry.getAvailableVisaTypes()) {
            ComposedSchema schema = schemaRegistry.getSchema(visaType);
            assertThat(schema).isNotNull();

            // Verify schema has definitions
            assertThat(schema.getJsonSchema()).as("Schema for %s should have definitions", visaType)
                .containsKey("definitions");

            // Verify schema has field paths
            assertThat(schema.getAllFieldPaths()).as("Schema for %s should have field paths", visaType).isNotEmpty();

            // Verify schema has version
            assertThat(schema.getVersion()).as("Schema for %s should have version", visaType).isNotBlank();
        }
    }

}
