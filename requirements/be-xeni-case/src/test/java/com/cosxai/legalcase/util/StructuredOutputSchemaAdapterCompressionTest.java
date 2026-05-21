package com.cosxai.legalcase.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StructuredOutputSchemaAdapterCompressionTest {

    @Test
    void compressSchemaRemovesConditionalAndValidationNoise() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("required", List.of("document"));

        Map<String, Object> properties = new LinkedHashMap<>();
        schema.put("properties", properties);

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("type", "object");
        document.put("required", List.of("number"));
        document.put("description", "Document information");
        document.put("if", Map.of("properties", Map.of("number", Map.of("const", "A"))));
        document.put("then", Map.of("required", List.of("issuer")));

        Map<String, Object> documentProps = new LinkedHashMap<>();
        Map<String, Object> number = new LinkedHashMap<>();
        number.put("type", "string");
        number.put("minLength", 2);
        documentProps.put("number", number);
        List<Object> emptyAllOf = new ArrayList<>();
        emptyAllOf.add(new LinkedHashMap<>()); // should be removed
        documentProps.put("allOfNoise", Map.of("allOf", emptyAllOf));

        Map<String, Object> issuerRef = new LinkedHashMap<>();
        issuerRef.put("$ref", "#/definitions/Issuer");
        documentProps.put("issuer", issuerRef);

        document.put("properties", documentProps);
        properties.put("document", document);

        Map<String, Object> definitions = new LinkedHashMap<>();
        Map<String, Object> issuer = new LinkedHashMap<>();
        issuer.put("type", "object");
        issuer.put("required", List.of("name"));
        issuer.put("if", Map.of("properties", Map.of("name", Map.of("const", "X"))));
        issuer.put("allOf", List.of()); // empty should be removed
        Map<String, Object> issuerProps = new LinkedHashMap<>();
        issuerProps.put("name", new LinkedHashMap<>(Map.of("type", "string", "maxLength", 10)));
        issuer.put("properties", issuerProps);
        definitions.put("Issuer", issuer);
        schema.put("definitions", definitions);

        Map<String, Object> compressed = StructuredOutputSchemaAdapter.compressSchema(schema);

        assertThat(compressed).doesNotContainKeys("required", "if", "then", "description");

        @SuppressWarnings("unchecked")
        Map<String, Object> compressedDocument = (Map<String, Object>) ((Map<String, Object>) compressed
            .get("properties")).get("document");
        assertThat(compressedDocument).doesNotContainKeys("required", "if", "then");
        assertThat(compressedDocument).containsEntry("description", "Document information");
        assertThat(compressedDocument).doesNotContainKey("allOf");

        @SuppressWarnings("unchecked")
        Map<String, Object> compressedNumber = (Map<String, Object>) ((Map<String, Object>) compressedDocument
            .get("properties")).get("number");
        assertThat(compressedNumber).doesNotContainKeys("minLength", "maxLength", "pattern", "format", "default");

        @SuppressWarnings("unchecked")
        Map<String, Object> allOfNoise = (Map<String, Object>) ((Map<String, Object>) compressedDocument
            .get("properties")).get("allOfNoise");
        assertThat(allOfNoise).doesNotContainKey("allOf");

        @SuppressWarnings("unchecked")
        Map<String, Object> compressedDefinitions = (Map<String, Object>) compressed.get("definitions");
        @SuppressWarnings("unchecked")
        Map<String, Object> compressedIssuer = (Map<String, Object>) compressedDefinitions.get("Issuer");
        assertThat(compressedIssuer).doesNotContainKeys("required", "if", "then");
        assertThat(compressedIssuer).doesNotContainKey("allOf");

        @SuppressWarnings("unchecked")
        Map<String, Object> compressedName = (Map<String, Object>) ((Map<String, Object>) compressedIssuer
            .get("properties")).get("name");
        assertThat(compressedName).doesNotContainKeys("maxLength", "minLength");
    }

}
