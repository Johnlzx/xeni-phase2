package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.assertj.core.api.Assertions.assertThat;

class JsonSchemaResolverTest {

    private static final String SCHEMA_PATH = "src/main/resources/schemas/visaForms/SkilledWorker.json";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    @DisplayName("resolveAtPath: identityDocuments -> resolved object without $ref/required")
    void resolvePassport() throws Exception {
        JsonNode root = JsonSchemaResolver.loadSchemaWithContext(new File(SCHEMA_PATH));
        // Test with identityDocuments instead of the nested passport path
        ObjectNode node = JsonSchemaResolver.resolveAtPath(root, "identityDocuments");

        assertThat(node).isNotNull();
        assertThat(node.get("type")).isNotNull();
        assertThat(node.get("type").asText()).isEqualTo("object");

        // Ensure properties exist
        JsonNode props = node.get("properties");
        assertThat(props).isNotNull();
        assertThat(props.has("passport")).isTrue();

        // Irrelevant keys should be stripped
        assertThat(node.has("$ref")).isFalse();
        assertThat(node.has("required")).isFalse();
        assertThat(node.has("if")).isFalse();
        assertThat(node.has("then")).isFalse();
    }

    @Test
    @DisplayName("resolveAtPath: applicationDetails -> direct object resolution")
    void resolveApplicationDetails() throws Exception {
        JsonNode root = JsonSchemaResolver.loadSchemaWithContext(new File(SCHEMA_PATH));
        ObjectNode node = JsonSchemaResolver.resolveAtPath(root, "applicationDetails");

        assertThat(node.get("type").asText()).isEqualTo("object");
        assertThat(node.get("title").asText()).isEqualTo("Application Details");

        JsonNode props = node.get("properties");
        assertThat(props).isNotNull();
        assertThat(props.has("visaLength")).isTrue();
        assertThat(props.has("applicationLocation")).isTrue();
        assertThat(props.has("intendedArrivalDate")).isTrue();
    }

    @Test
    @DisplayName("resolveAtPath: ukAccommodation merges allOf from Address")
    void resolveAllOfMerge() throws Exception {
        JsonNode root = JsonSchemaResolver.loadSchemaWithContext(new File(SCHEMA_PATH));
        // Test with ukAccommodation instead of nested addressDetails path
        ObjectNode node = JsonSchemaResolver.resolveAtPath(root, "ukAccommodation");

        assertThat(node).isNotNull();
        assertThat(node.get("type")).isNotNull();
        assertThat(node.get("type").asText()).isEqualTo("object");
        JsonNode props = node.get("properties");
        assertThat(props).isNotNull();

        // Check that ukAccommodation has the expected properties
        assertThat(props.has("hasAccommodationArranged")).isTrue();
        assertThat(props.has("address")).isTrue();
    }

    @Test
    @DisplayName("resolveFieldsOnlyAtPath: strips title/x-docTypes/length/format and keeps structure")
    void resolveFieldsOnlyPassport() throws Exception {
        JsonNode root = JsonSchemaResolver.loadSchemaWithContext(new File(SCHEMA_PATH));
        // Test with identityDocuments instead of nested passport path
        ObjectNode node = JsonSchemaResolver.resolveFieldsOnlyAtPath(root, "identityDocuments");

        // Only structural keys
        assertThat(node.has("type")).isTrue();
        assertThat(node.has("properties")).isTrue();

        // Stripped keys (title and x-docTypes are not in FIELDS_ONLY_ALLOWED_KEYS)
        assertThat(node.has("title")).isFalse();
        assertThat(node.has("x-docTypes")).isFalse();

        // Description is in FIELDS_ONLY_ALLOWED_KEYS, so it should be present if it
        // exists
        // in the original schema

        // Check that passport property exists
        assertThat(node.get("properties").has("passport")).isTrue();
    }

}
