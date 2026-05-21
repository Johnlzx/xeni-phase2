package com.cosxai.legalcase.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test class to verify that SchemaDocTypeResolver.extractDefaultValues correctly handles
 * array default values
 */
public class SchemaDocTypeResolverArrayDefaultsTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Test
    void testArrayWithPropertyLevelDefault() {
        // Test case: Array property with default value at property level
        ObjectNode schema = OBJECT_MAPPER.createObjectNode();
        ObjectNode properties = OBJECT_MAPPER.createObjectNode();

        // Create array property with default value
        ObjectNode arrayProp = OBJECT_MAPPER.createObjectNode();
        arrayProp.put("type", "array");
        ArrayNode defaultArray = OBJECT_MAPPER.createArrayNode();
        defaultArray.add("value1");
        defaultArray.add("value2");
        arrayProp.set("default", defaultArray);

        properties.set("tags", arrayProp);
        schema.set("properties", properties);

        Map<String, Object> result = SchemaDocTypeResolver.extractDefaultValues(schema);

        assertNotNull(result);
        assertTrue(result.containsKey("tags"));
        assertTrue(result.get("tags") instanceof List);

        @SuppressWarnings("unchecked")
        List<String> tags = (List<String>) result.get("tags");
        assertEquals(2, tags.size());
        assertEquals("value1", tags.get(0));
        assertEquals("value2", tags.get(1));
    }

    @Test
    void testArrayWithItemsDefault() {
        // Test case: Array with default value at items level
        ObjectNode schema = OBJECT_MAPPER.createObjectNode();
        ObjectNode properties = OBJECT_MAPPER.createObjectNode();

        ObjectNode arrayProp = OBJECT_MAPPER.createObjectNode();
        arrayProp.put("type", "array");
        ObjectNode items = OBJECT_MAPPER.createObjectNode();
        items.put("type", "string");
        items.put("default", "defaultValue");
        arrayProp.set("items", items);

        properties.set("items", arrayProp);
        schema.set("properties", properties);

        Map<String, Object> result = SchemaDocTypeResolver.extractDefaultValues(schema);

        assertNotNull(result);
        assertTrue(result.containsKey("items"));
        assertTrue(result.get("items") instanceof List);

        @SuppressWarnings("unchecked")
        List<String> itemsList = (List<String>) result.get("items");
        assertEquals(1, itemsList.size());
        assertEquals("defaultValue", itemsList.get(0));
    }

    @Test
    void testArrayWithObjectItemsContainingDefaults() {
        // Test case: Array with object items that have default values in their properties
        ObjectNode schema = OBJECT_MAPPER.createObjectNode();
        ObjectNode properties = OBJECT_MAPPER.createObjectNode();

        ObjectNode arrayProp = OBJECT_MAPPER.createObjectNode();
        arrayProp.put("type", "array");

        ObjectNode items = OBJECT_MAPPER.createObjectNode();
        items.put("type", "object");

        ObjectNode itemProperties = OBJECT_MAPPER.createObjectNode();
        ObjectNode nameProp = OBJECT_MAPPER.createObjectNode();
        nameProp.put("type", "string");
        nameProp.put("default", "John Doe");
        itemProperties.set("name", nameProp);

        ObjectNode ageProp = OBJECT_MAPPER.createObjectNode();
        ageProp.put("type", "integer");
        ageProp.put("default", 30);
        itemProperties.set("age", ageProp);

        items.set("properties", itemProperties);
        arrayProp.set("items", items);

        properties.set("users", arrayProp);
        schema.set("properties", properties);

        Map<String, Object> result = SchemaDocTypeResolver.extractDefaultValues(schema);

        assertNotNull(result);
        assertTrue(result.containsKey("users"));
        assertTrue(result.get("users") instanceof List);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> users = (List<Map<String, Object>>) result.get("users");
        assertEquals(1, users.size());

        Map<String, Object> firstUser = users.get(0);
        assertEquals("John Doe", firstUser.get("name"));
        assertEquals(30, firstUser.get("age"));
    }

    @Test
    void testArrayWithEnumItemsDefault() {
        // Test case: Array with enum items (should use first enum value as default)
        ObjectNode schema = OBJECT_MAPPER.createObjectNode();
        ObjectNode properties = OBJECT_MAPPER.createObjectNode();

        ObjectNode arrayProp = OBJECT_MAPPER.createObjectNode();
        arrayProp.put("type", "array");

        ObjectNode items = OBJECT_MAPPER.createObjectNode();
        items.put("type", "string");
        ArrayNode enumValues = OBJECT_MAPPER.createArrayNode();
        enumValues.add("ACTIVE");
        enumValues.add("INACTIVE");
        enumValues.add("PENDING");
        items.set("enum", enumValues);

        arrayProp.set("items", items);
        properties.set("statuses", arrayProp);
        schema.set("properties", properties);

        Map<String, Object> result = SchemaDocTypeResolver.extractDefaultValues(schema);

        assertNotNull(result);
        assertTrue(result.containsKey("statuses"));
        assertTrue(result.get("statuses") instanceof List);

        @SuppressWarnings("unchecked")
        List<String> statuses = (List<String>) result.get("statuses");
        assertEquals(1, statuses.size());
        assertEquals("ACTIVE", statuses.get(0)); // Should use first enum value
    }

    @Test
    void testEmptyArrayDefault() {
        // Test case: Array with empty array as default value
        ObjectNode schema = OBJECT_MAPPER.createObjectNode();
        ObjectNode properties = OBJECT_MAPPER.createObjectNode();

        ObjectNode arrayProp = OBJECT_MAPPER.createObjectNode();
        arrayProp.put("type", "array");
        ArrayNode emptyDefault = OBJECT_MAPPER.createArrayNode();
        arrayProp.set("default", emptyDefault);

        properties.set("emptyList", arrayProp);
        schema.set("properties", properties);

        Map<String, Object> result = SchemaDocTypeResolver.extractDefaultValues(schema);

        assertNotNull(result);
        assertTrue(result.containsKey("emptyList"));
        assertTrue(result.get("emptyList") instanceof List);

        @SuppressWarnings("unchecked")
        List<Object> emptyList = (List<Object>) result.get("emptyList");
        assertEquals(0, emptyList.size());
    }

    @Test
    void testArrayWithRefItems() {
        // Test case: Array with $ref items
        ObjectNode schema = OBJECT_MAPPER.createObjectNode();

        // Define a Person definition
        ObjectNode definitions = OBJECT_MAPPER.createObjectNode();
        ObjectNode personDef = OBJECT_MAPPER.createObjectNode();
        personDef.put("type", "object");

        ObjectNode personProps = OBJECT_MAPPER.createObjectNode();
        ObjectNode firstNameProp = OBJECT_MAPPER.createObjectNode();
        firstNameProp.put("type", "string");
        firstNameProp.put("default", "Jane");
        personProps.set("firstName", firstNameProp);

        ObjectNode lastNameProp = OBJECT_MAPPER.createObjectNode();
        lastNameProp.put("type", "string");
        lastNameProp.put("default", "Smith");
        personProps.set("lastName", lastNameProp);

        personDef.set("properties", personProps);
        definitions.set("Person", personDef);
        schema.set("definitions", definitions);

        // Create array property referencing Person
        ObjectNode properties = OBJECT_MAPPER.createObjectNode();
        ObjectNode arrayProp = OBJECT_MAPPER.createObjectNode();
        arrayProp.put("type", "array");

        ObjectNode items = OBJECT_MAPPER.createObjectNode();
        items.put("$ref", "#/definitions/Person");
        arrayProp.set("items", items);

        properties.set("people", arrayProp);
        schema.set("properties", properties);

        Map<String, Object> result = SchemaDocTypeResolver.extractDefaultValues(schema);

        assertNotNull(result);
        assertTrue(result.containsKey("people"));
        assertTrue(result.get("people") instanceof List);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> people = (List<Map<String, Object>>) result.get("people");
        assertEquals(1, people.size());

        Map<String, Object> firstPerson = people.get(0);
        assertEquals("Jane", firstPerson.get("firstName"));
        assertEquals("Smith", firstPerson.get("lastName"));
    }

    @Test
    void testEmptyArrayDefaultWithItemsHavingDefaults() {
        // Test case: Array with empty default [] but items reference a definition with
        // defaults
        // This should generate one item with defaults from the referenced definition
        ObjectNode schema = OBJECT_MAPPER.createObjectNode();

        // Define a Person definition with defaults
        ObjectNode definitions = OBJECT_MAPPER.createObjectNode();
        ObjectNode personDef = OBJECT_MAPPER.createObjectNode();
        personDef.put("type", "object");

        ObjectNode personProps = OBJECT_MAPPER.createObjectNode();
        ObjectNode nameProp = OBJECT_MAPPER.createObjectNode();
        nameProp.put("type", "string");
        nameProp.put("default", "John");
        personProps.set("name", nameProp);

        ObjectNode ageProp = OBJECT_MAPPER.createObjectNode();
        ageProp.put("type", "integer");
        ageProp.put("default", 25);
        personProps.set("age", ageProp);

        personDef.set("properties", personProps);
        definitions.set("Person", personDef);
        schema.set("definitions", definitions);

        // Create array property with empty default but referencing Person
        ObjectNode properties = OBJECT_MAPPER.createObjectNode();
        ObjectNode arrayProp = OBJECT_MAPPER.createObjectNode();
        arrayProp.put("type", "array");
        ArrayNode emptyDefault = OBJECT_MAPPER.createArrayNode(); // Empty array
        arrayProp.set("default", emptyDefault);

        ObjectNode items = OBJECT_MAPPER.createObjectNode();
        items.put("$ref", "#/definitions/Person");
        arrayProp.set("items", items);

        properties.set("people", arrayProp);
        schema.set("properties", properties);

        Map<String, Object> result = SchemaDocTypeResolver.extractDefaultValues(schema);

        assertNotNull(result);
        assertTrue(result.containsKey("people"));
        assertTrue(result.get("people") instanceof List);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> people = (List<Map<String, Object>>) result.get("people");
        // Should generate one item with defaults from Person definition
        assertEquals(1, people.size());

        Map<String, Object> firstPerson = people.get(0);
        assertEquals("John", firstPerson.get("name"));
        assertEquals(25, firstPerson.get("age"));
    }

    @Test
    void testTupleValidationArray() {
        // Test case: Tuple validation with items as an array of schemas
        ObjectNode schema = OBJECT_MAPPER.createObjectNode();
        ObjectNode properties = OBJECT_MAPPER.createObjectNode();

        ObjectNode arrayProp = OBJECT_MAPPER.createObjectNode();
        arrayProp.put("type", "array");

        // Create items as array (tuple validation)
        ArrayNode itemsArray = OBJECT_MAPPER.createArrayNode();

        // First item schema: string with default
        ObjectNode firstItemSchema = OBJECT_MAPPER.createObjectNode();
        firstItemSchema.put("type", "string");
        firstItemSchema.put("default", "first");
        itemsArray.add(firstItemSchema);

        // Second item schema: number with default
        ObjectNode secondItemSchema = OBJECT_MAPPER.createObjectNode();
        secondItemSchema.put("type", "number");
        secondItemSchema.put("default", 42);
        itemsArray.add(secondItemSchema);

        // Third item schema: boolean with default
        ObjectNode thirdItemSchema = OBJECT_MAPPER.createObjectNode();
        thirdItemSchema.put("type", "boolean");
        thirdItemSchema.put("default", true);
        itemsArray.add(thirdItemSchema);

        arrayProp.set("items", itemsArray);
        properties.set("tuple", arrayProp);
        schema.set("properties", properties);

        Map<String, Object> result = SchemaDocTypeResolver.extractDefaultValues(schema);

        assertNotNull(result);
        assertTrue(result.containsKey("tuple"));
        assertTrue(result.get("tuple") instanceof List);

        @SuppressWarnings("unchecked")
        List<Object> tuple = (List<Object>) result.get("tuple");
        assertEquals(3, tuple.size());
        assertEquals("first", tuple.get(0));
        assertEquals(42, tuple.get(1));
        assertEquals(true, tuple.get(2));
    }

}