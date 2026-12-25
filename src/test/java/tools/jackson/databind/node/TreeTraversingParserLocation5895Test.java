package tools.jackson.databind.node;

import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.core.*;
import tools.jackson.core.util.JacksonFeatureSet;
import tools.jackson.core.util.JsonParserDelegate;
import tools.jackson.databind.*;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.deser.jackson.JsonNodeDeserializer;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

class TreeTraversingParserLocation5895Test extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = newJsonMapper();
    private final ObjectMapper TRACKING = jsonMapperBuilder()
            .enable(JsonNodeFeature.TRACK_TOKEN_LOCATIONS)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private static final String JSON = """
            {
              "a": true,
              "b": true,
              "nested": {
                "array": [null, null, 0, 0, {}, []],
                "text": "hello"
              }
            }
            """;

    static class Target {
        public int number;
    }

    static class NestedTarget {
        public Target nested;
    }

    @Test
    void disabledByDefault() {
        assertFalse(JsonNodeFeature.TRACK_TOKEN_LOCATIONS.enabledByDefault());
        JsonNode root = MAPPER.readTree(JSON);
        assertEquals(ObjectNode.class, root.getClass());
        assertEquals(ArrayNode.class, root.path("nested").path("array").getClass());
        assertNoLocations(root);
    }

    @Test
    void tracksEveryTokenAndKeepsScalarSingletons() {
        JsonNode root = TRACKING.readTree(JSON);
        assertSame(BooleanNode.TRUE, root.get("a"));
        assertSame(BooleanNode.TRUE, root.get("b"));
        JsonNode array = root.path("nested").path("array");
        assertSame(NullNode.getInstance(), array.get(0));
        assertSame(NullNode.getInstance(), array.get(1));
        assertSame(IntNode.valueOf(0), array.get(2));
        assertSame(array.get(2), array.get(3));

        assertLocationsMatch(JSON, root);
        assertLocationsMatch(JSON, root.deepCopy());

        try (JsonParser p = TRACKING.treeAsTokens(root.get("nested"))) {
            next(p, JsonToken.START_OBJECT, 4, 13);
            next(p, JsonToken.PROPERTY_NAME, 5, 5);
            next(p, JsonToken.START_ARRAY, 5, 14);
            next(p, JsonToken.VALUE_NULL, 5, 15);
            next(p, JsonToken.VALUE_NULL, 5, 21);
            next(p, JsonToken.VALUE_NUMBER_INT, 5, 27);
            next(p, JsonToken.VALUE_NUMBER_INT, 5, 30);
            next(p, JsonToken.START_OBJECT, 5, 33);
            next(p, JsonToken.END_OBJECT, 5, 34);
            next(p, JsonToken.START_ARRAY, 5, 37);
            next(p, JsonToken.END_ARRAY, 5, 38);
            next(p, JsonToken.END_ARRAY, 5, 39);
            next(p, JsonToken.PROPERTY_NAME, 6, 5);
            next(p, JsonToken.VALUE_STRING, 6, 13);
            next(p, JsonToken.END_OBJECT, 7, 3);
            assertNull(p.nextToken());
            assertNA(p);
        }
    }

    @Test
    void treeToValueReportsOriginalLocations() {
        JsonNode root = TRACKING.readTree("""
                {
                  "number": "oops"
                }
                """);
        InvalidFormatException invalid = assertThrows(InvalidFormatException.class,
                () -> TRACKING.treeToValue(root, Target.class));
        assertLocation(invalid.getLocation(), 2, 13);

        JsonNode nested = TRACKING.readTree("""
                {
                  "nested": {
                    "number": []
                  }
                }
                """);
        MismatchedInputException mismatch = assertThrows(MismatchedInputException.class,
                () -> TRACKING.treeToValue(nested, NestedTarget.class));
        assertLocation(mismatch.getLocation(), 3, 15);
        mismatch = assertThrows(MismatchedInputException.class,
                () -> TRACKING.treeToValue(nested.get("nested"), Target.class));
        assertLocation(mismatch.getLocation(), 3, 15);

        JsonNode unknown = TRACKING.readTree("""
                {
                  "unknown": true
                }
                """);
        UnrecognizedPropertyException property = assertThrows(UnrecognizedPropertyException.class,
                () -> TRACKING.treeToValue(unknown, Target.class));
        assertLocation(property.getLocation(), 2, 14);
    }

    @Test
    void skipChildrenAndClose() {
        try (JsonParser p = TRACKING.treeAsTokens(TRACKING.readTree(JSON))) {
            assertNA(p);
            next(p, JsonToken.START_OBJECT, 1, 1);
            p.skipChildren();
            assertToken(JsonToken.END_OBJECT, p.currentToken());
            assertLocation(p.currentTokenLocation(), 8, 1);
            assertEquals(p.currentTokenLocation(), p.currentLocation());
            assertNull(p.nextToken());
            assertNA(p);
        }
        try (JsonParser p = TRACKING.treeAsTokens(TRACKING.readTree(JSON).get("nested"))) {
            next(p, JsonToken.START_OBJECT, 4, 13);
            next(p, JsonToken.PROPERTY_NAME, 5, 5);
            next(p, JsonToken.START_ARRAY, 5, 14);
            p.skipChildren();
            assertToken(JsonToken.END_ARRAY, p.currentToken());
            assertLocation(p.currentTokenLocation(), 5, 39);
            next(p, JsonToken.PROPERTY_NAME, 6, 5);
            p.close();
            assertNA(p);
        }
    }

    @Test
    void objectMutationsAndCopy() {
        ObjectNode root = (ObjectNode) TRACKING.readTree(JSON).deepCopy();
        root.remove("a");
        root.replace("b", BooleanNode.TRUE);
        root.put("new", 3);
        try (JsonParser p = root.traverse(ObjectReadContext.empty())) {
            next(p, JsonToken.START_OBJECT, 1, 1);
            nextNA(p, JsonToken.PROPERTY_NAME);
            nextNA(p, JsonToken.VALUE_TRUE);
            next(p, JsonToken.PROPERTY_NAME, 4, 3);
            next(p, JsonToken.START_OBJECT, 4, 13);
            p.skipChildren();
            assertToken(JsonToken.END_OBJECT, p.currentToken());
            assertLocation(p.currentTokenLocation(), 7, 3);
            nextNA(p, JsonToken.PROPERTY_NAME);
            nextNA(p, JsonToken.VALUE_NUMBER_INT);
            next(p, JsonToken.END_OBJECT, 8, 1);
        }
        root.remove(List.of("b", "nested"));
        assertEquals(1, root.size());
        root.removeAll();
        root.put("a", true);
        try (JsonParser p = root.traverse(ObjectReadContext.empty())) {
            next(p, JsonToken.START_OBJECT, 1, 1);
            nextNA(p, JsonToken.PROPERTY_NAME);
            nextNA(p, JsonToken.VALUE_TRUE);
        }
    }

    @Test
    void arrayMutationsAndCopy() {
        ArrayNode array = (ArrayNode) TRACKING.readTree("[0, 0, 0]").deepCopy();
        array.insert(1, IntNode.valueOf(0));
        array.remove(0);
        array.set(2, IntNode.valueOf(0));
        try (JsonParser p = array.traverse(ObjectReadContext.empty())) {
            next(p, JsonToken.START_ARRAY, 1, 1);
            nextNA(p, JsonToken.VALUE_NUMBER_INT);
            next(p, JsonToken.VALUE_NUMBER_INT, 1, 5);
            nextNA(p, JsonToken.VALUE_NUMBER_INT);
            next(p, JsonToken.END_ARRAY, 1, 9);
        }
        array.removeAll().add(0);
        try (JsonParser p = array.traverse(ObjectReadContext.empty())) {
            next(p, JsonToken.START_ARRAY, 1, 1);
            nextNA(p, JsonToken.VALUE_NUMBER_INT);
            next(p, JsonToken.END_ARRAY, 1, 9);
        }
    }

    @Test
    void typedReadsAndUpdates() {
        ObjectNode object = TRACKING.readValue("{\"a\":true}", ObjectNode.class);
        ArrayNode array = TRACKING.readValue("[null]", ArrayNode.class);
        assertLocationsMatch("{\"a\":true}", object);
        assertLocationsMatch("[null]", array);
        assertSame(object, TRACKING.readerForUpdating(object).readValue("""
                {
                  "a": false,
                  "b": [0]
                }
                """));
        assertLocationsMatch("""
                {
                  "a": false,
                  "b": [0]
                }
                """, object);
        assertSame(array, TRACKING.readerForUpdating(array).readValue("""
                [
                  null
                ]
                """));
        try (JsonParser p = array.traverse(ObjectReadContext.empty())) {
            next(p, JsonToken.START_ARRAY, 1, 1);
            next(p, JsonToken.VALUE_NULL, 1, 2);
            next(p, JsonToken.VALUE_NULL, 2, 3);
            next(p, JsonToken.END_ARRAY, 3, 1);
        }
        assertSame(object, TRACKING.readerForUpdating(object).readValue("{\"b\":[1]}"));
        assertEquals(2, object.get("b").size());
    }

    @Test
    void updatesOrdinaryContainersAndMergesLocatedChildren() {
        ObjectNode plain = MAPPER.createObjectNode();
        assertSame(plain, TRACKING.readerForUpdating(plain).readValue("""
                {
                  "a": {"b": true}
                }
                """));
        assertEquals(ObjectNode.class, plain.getClass());
        try (JsonParser p = TRACKING.treeAsTokens(plain)) {
            nextNA(p, JsonToken.START_OBJECT);
            nextNA(p, JsonToken.PROPERTY_NAME);
            next(p, JsonToken.START_OBJECT, 2, 8);
            next(p, JsonToken.PROPERTY_NAME, 2, 9);
            next(p, JsonToken.VALUE_TRUE, 2, 14);
            next(p, JsonToken.END_OBJECT, 2, 18);
            nextNA(p, JsonToken.END_OBJECT);
        }
        JsonNode child = plain.get("a");
        assertSame(plain, TRACKING.readerForUpdating(plain).readValue("""
                {
                  "a": {
                    "c": false
                  }
                }
                """));
        assertSame(child, plain.get("a"));
        try (JsonParser p = TRACKING.treeAsTokens(child)) {
            next(p, JsonToken.START_OBJECT, 2, 8);
            next(p, JsonToken.PROPERTY_NAME, 2, 9);
            next(p, JsonToken.VALUE_TRUE, 2, 14);
            next(p, JsonToken.PROPERTY_NAME, 3, 5);
            next(p, JsonToken.VALUE_FALSE, 3, 10);
            next(p, JsonToken.END_OBJECT, 4, 3);
        }
        ArrayNode array = MAPPER.createArrayNode();
        assertSame(array, TRACKING.readerForUpdating(array).readValue("[0]"));
        assertEquals(ArrayNode.class, array.getClass());
        assertNoLocations(array);
    }

    @Test
    void explicitLocatedTypesWithTrackingDisabled() {
        assertNoLocations(MAPPER.readValue("{}", LocatedObjectNode.class));
        assertNoLocations(MAPPER.readValue("[]", LocatedArrayNode.class));

        // A contextual copy must retain the explicitly requested node type.
        ObjectMapper noMerge = jsonMapperBuilder().defaultMergeable(false).build();
        assertInstanceOf(LocatedObjectNode.class, noMerge.readValue("{}", LocatedObjectNode.class));
        assertInstanceOf(LocatedArrayNode.class, noMerge.readValue("[]", LocatedArrayNode.class));

        LocatedObjectNode object = MAPPER.readValue("{}", LocatedObjectNode.class);
        LocatedArrayNode array = MAPPER.readValue("[]", LocatedArrayNode.class);
        assertSame(object, MAPPER.readerForUpdating(object).readValue("{\"a\":1}"));
        assertSame(array, MAPPER.readerForUpdating(array).readValue("[1]"));
        assertNoLocations(object);
        assertNoLocations(array);

        try (JsonParser p = MAPPER.createParser("{\"a\":1}")) {
            assertToken(JsonToken.START_OBJECT, p.nextToken());
            assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
            LocatedObjectNode partial = MAPPER.readValue(p, LocatedObjectNode.class);
            assertEquals(1, partial.get("a").intValue());
            assertNoLocations(partial);
        }
        try (JsonParser p = MAPPER.createParser("{}")) {
            assertToken(JsonToken.START_OBJECT, p.nextToken());
            assertToken(JsonToken.END_OBJECT, p.nextToken());
            DeserializationContext ctxt = MAPPER._deserializationContext().assignParser(p);
            JsonNode empty = (JsonNode) ctxt.findRootValueDeserializer(
                    ctxt.constructType(LocatedObjectNode.class)).deserialize(p, ctxt);
            assertInstanceOf(LocatedObjectNode.class, empty);
            assertNoLocations(empty);
        }
    }

    @Test
    void explicitLocatedTypesWithCustomFactory() {
        ObjectMapper custom = jsonMapperBuilder()
                .enable(JsonNodeFeature.TRACK_TOKEN_LOCATIONS)
                .nodeFactory(new JsonNodeFactory() { })
                .build();
        LocatedObjectNode object = custom.readValue("{\"a\":{}}", LocatedObjectNode.class);
        LocatedArrayNode array = custom.readValue("[[]]", LocatedArrayNode.class);
        assertEquals(ObjectNode.class, object.get("a").getClass());
        assertEquals(ArrayNode.class, array.get(0).getClass());
        assertNoLocations(object);
        assertNoLocations(array);
        assertLocationsMatch("{\"a\":1}", TRACKING.readValue("{\"a\":1}", LocatedObjectNode.class));
        assertLocationsMatch("[1]", TRACKING.readValue("[1]", LocatedArrayNode.class));
    }

    @Test
    void readsStartingAtPropertyOrEndObject() {
        try (JsonParser p = TRACKING.createParser("""
                {
                  "a": [true]
                }
                """)) {
            assertToken(JsonToken.START_OBJECT, p.nextToken());
            assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
            ObjectNode object = TRACKING.readValue(p, ObjectNode.class);
            try (JsonParser tree = object.traverse(ObjectReadContext.empty())) {
                nextNA(tree, JsonToken.START_OBJECT);
                next(tree, JsonToken.PROPERTY_NAME, 2, 3);
                next(tree, JsonToken.START_ARRAY, 2, 8);
                next(tree, JsonToken.VALUE_TRUE, 2, 9);
                next(tree, JsonToken.END_ARRAY, 2, 13);
                next(tree, JsonToken.END_OBJECT, 3, 1);
            }
        }
        try (JsonParser p = TRACKING.createParser("{}")) {
            p.nextToken();
            p.nextToken();
            // Root-level readValue handles END_OBJECT itself. Exercise the
            // deserializer directly, as when a caller already consumed START_OBJECT.
            DeserializationContext ctxt = TRACKING._deserializationContext().assignParser(p);
            ObjectNode object = (ObjectNode) ctxt.findRootValueDeserializer(
                    ctxt.constructType(ObjectNode.class)).deserialize(p, ctxt);
            try (JsonParser tree = object.traverse(ObjectReadContext.empty())) {
                nextNA(tree, JsonToken.START_OBJECT);
                next(tree, JsonToken.END_OBJECT, 1, 2);
            }
        }
    }

    @Test
    void skipNullProperties() {
        JsonNode root = TRACKING.reader()
                .without(JsonNodeFeature.READ_NULL_PROPERTIES)
                .readTree("""
                        {
                          "skip": null,
                          "keep": [null]
                        }
                        """);
        assertFalse(root.has("skip"));
        try (JsonParser p = root.traverse(ObjectReadContext.empty())) {
            next(p, JsonToken.START_OBJECT, 1, 1);
            next(p, JsonToken.PROPERTY_NAME, 3, 3);
            next(p, JsonToken.START_ARRAY, 3, 11);
            next(p, JsonToken.VALUE_NULL, 3, 12);
            next(p, JsonToken.END_ARRAY, 3, 16);
            next(p, JsonToken.END_OBJECT, 4, 1);
        }
    }

    @Test
    void equalityAndHashCode() {
        JsonNode plain = MAPPER.readTree(JSON);
        JsonNode located = TRACKING.readTree(JSON);
        assertEquals(plain, located);
        assertEquals(located, plain);
        assertEquals(plain.hashCode(), located.hashCode());
        JsonNode plainArray = plain.path("nested").path("array");
        JsonNode locatedArray = located.path("nested").path("array");
        assertEquals(plainArray, locatedArray);
        assertEquals(locatedArray, plainArray);
        assertEquals(plainArray.hashCode(), locatedArray.hashCode());
    }

    @Test
    void customFactoryAndRootScalars() {
        ObjectMapper custom = jsonMapperBuilder()
                .enable(JsonNodeFeature.TRACK_TOKEN_LOCATIONS)
                .nodeFactory(new JsonNodeFactory() { })
                .build();
        JsonNode root = custom.readTree(JSON);
        assertEquals(ObjectNode.class, root.getClass());
        assertEquals(ArrayNode.class, root.path("nested").path("array").getClass());
        assertNoLocations(root);
        assertNoLocations(TRACKING.readTree("true"));
    }

    @Test
    void duplicateProperties() {
        String json = """
                {
                  "a": true,
                  "a": true,
                  "a": null
                }
                """;
        JsonNode root = TRACKING.readTree(json);
        try (JsonParser p = TRACKING.treeAsTokens(root)) {
            next(p, JsonToken.START_OBJECT, 1, 1);
            next(p, JsonToken.PROPERTY_NAME, 4, 3);
            next(p, JsonToken.VALUE_NULL, 4, 8);
            next(p, JsonToken.END_OBJECT, 5, 1);
        }

        // Emulate formats such as XML, which aggregate duplicate properties.
        try (JsonParser source = new JsonParserDelegate(TRACKING.createParser(json)) {
            @Override
            public JacksonFeatureSet<StreamReadCapability> streamReadCapabilities() {
                return super.streamReadCapabilities().with(StreamReadCapability.DUPLICATE_PROPERTIES);
            }
        }) {
            root = TRACKING.readTree(source);
        }
        try (JsonParser p = TRACKING.treeAsTokens(root.get("a"))) {
            nextNA(p, JsonToken.START_ARRAY);
            next(p, JsonToken.VALUE_TRUE, 2, 8);
            next(p, JsonToken.VALUE_TRUE, 3, 8);
            next(p, JsonToken.VALUE_NULL, 4, 8);
            nextNA(p, JsonToken.END_ARRAY);
        }
    }

    @Test
    void customDuplicateHandlerCanRejectDuplicates() {
        JsonNodeDeserializer deserializer = new JsonNodeDeserializer() {
            @Override
            protected void _handleDuplicateProperty(JsonParser p, DeserializationContext ctxt,
                    JsonNodeFactory nodeFactory, String propName, ObjectNode objectNode,
                    JsonNode oldValue, JsonNode newValue) {
                ctxt.reportInputMismatch(JsonNode.class, "Rejected duplicate '%s'", propName);
            }
        };
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(JsonNodeFeature.TRACK_TOKEN_LOCATIONS)
                .addModule(new SimpleModule().addDeserializer(JsonNode.class, deserializer))
                .build();
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> mapper.readTree("{\"a\":1,\"a\":2}"));
        assertTrue(e.getMessage().contains("Rejected duplicate 'a'"));
    }

    @Test
    void customDuplicateHandlerCanKeepOldArray() {
        JsonNodeDeserializer deserializer = new JsonNodeDeserializer() {
            @Override
            protected void _handleDuplicateProperty(JsonParser p, DeserializationContext ctxt,
                    JsonNodeFactory nodeFactory, String propName, ObjectNode objectNode,
                    JsonNode oldValue, JsonNode newValue) {
                objectNode.replace(propName, oldValue);
            }
        };
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(JsonNodeFeature.TRACK_TOKEN_LOCATIONS)
                .addModule(new SimpleModule().addDeserializer(JsonNode.class, deserializer))
                .build();
        try (JsonParser source = new JsonParserDelegate(mapper.createParser("{\"a\":[0],\"a\":1}")) {
            @Override
            public JacksonFeatureSet<StreamReadCapability> streamReadCapabilities() {
                return super.streamReadCapabilities().with(StreamReadCapability.DUPLICATE_PROPERTIES);
            }
        }) {
            JsonNode root = mapper.readTree(source);
            assertEquals(1, root.get("a").size());
            try (JsonParser p = mapper.treeAsTokens(root.get("a"))) {
                next(p, JsonToken.START_ARRAY, 1, 6);
                next(p, JsonToken.VALUE_NUMBER_INT, 1, 7);
                next(p, JsonToken.END_ARRAY, 1, 8);
            }
        }
    }

    @Test
    void missingAndNullLocationsAreSafe() {
        LocatedObjectNode object = TRACKING.readValue("{\"a\":1}", LocatedObjectNode.class);
        object.setStartLocation(null);
        object.setEndLocation(null);
        object.setPropertyLocations("a", null, null);
        object.setPropertyLocations("missing", null, null);
        assertNoLocations(object);

        LocatedArrayNode array = TRACKING.readValue("[1]", LocatedArrayNode.class);
        array.setStartLocation(null);
        array.setEndLocation(null);
        array.setElementLocation(0, null);
        array.setElementLocation(-1, null);
        array.setElementLocation(1, null);
        assertSame(TokenStreamLocation.NA, array.elementLocation(1));
        assertNoLocations(array);

        NodeCursor root = new NodeCursor.RootCursor(object, null);
        assertToken(JsonToken.START_OBJECT, root.nextToken());
        assertSame(TokenStreamLocation.NA, root.tokenLocation(JsonToken.START_OBJECT));
    }

    @Test
    void collectionViewMutations() {
        ObjectNode object = TRACKING.readValue("{\"a\":0,\"b\":0,\"c\":0}", ObjectNode.class);
        Iterator<Map.Entry<String, JsonNode>> entries = object.properties().iterator();
        entries.next();
        entries.remove();
        entries.next().setValue(IntNode.valueOf(0));
        try (JsonParser p = TRACKING.treeAsTokens(object)) {
            next(p, JsonToken.START_OBJECT, 1, 1);
            nextNA(p, JsonToken.PROPERTY_NAME);
            nextNA(p, JsonToken.VALUE_NUMBER_INT);
            next(p, JsonToken.PROPERTY_NAME, 1, 14);
            next(p, JsonToken.VALUE_NUMBER_INT, 1, 18);
        }

        ArrayNode array = TRACKING.readValue("[0,0,0]", ArrayNode.class);
        Iterator<JsonNode> values = array.values().iterator();
        values.next();
        values.remove();
        try (JsonParser p = TRACKING.treeAsTokens(array)) {
            next(p, JsonToken.START_ARRAY, 1, 1);
            next(p, JsonToken.VALUE_NUMBER_INT, 1, 4);
            next(p, JsonToken.VALUE_NUMBER_INT, 1, 6);
        }
    }

    @Test
    void jdkSerialization() throws Exception {
        JsonNode root = TRACKING.readTree(JSON);
        JsonNode restored = jdkDeserialize(jdkSerialize(root));
        assertEquals(root, restored);
        assertEquals(ObjectNode.class, restored.getClass());
        assertNoLocations(restored);
    }

    private void assertLocationsMatch(String json, JsonNode node) {
        try (JsonParser source = MAPPER.createParser(json); JsonParser tree = node.traverse(ObjectReadContext.empty())) {
            JsonToken token;
            while ((token = source.nextToken()) != null) {
                assertToken(token, tree.nextToken());
                TokenStreamLocation expected = source.currentTokenLocation();
                assertLocation(tree.currentTokenLocation(), expected.getLineNr(), expected.getColumnNr());
                assertEquals(tree.currentTokenLocation(), tree.currentLocation());
            }
            assertNull(tree.nextToken());
            assertNA(tree);
        }
    }

    private void assertNoLocations(JsonNode node) {
        try (JsonParser p = node.traverse(ObjectReadContext.empty())) {
            assertNA(p);
            while (p.nextToken() != null) {
                assertNA(p);
            }
            assertNA(p);
        }
    }

    private void next(JsonParser p, JsonToken token, int line, int column) {
        assertToken(token, p.nextToken());
        assertLocation(p.currentTokenLocation(), line, column);
        assertEquals(p.currentTokenLocation(), p.currentLocation());
    }

    private void nextNA(JsonParser p, JsonToken token) {
        assertToken(token, p.nextToken());
        assertNA(p);
    }

    private static void assertNA(JsonParser p) {
        assertSame(TokenStreamLocation.NA, p.currentTokenLocation());
        assertSame(TokenStreamLocation.NA, p.currentLocation());
    }

    private static void assertLocation(TokenStreamLocation location, int line, int column) {
        assertEquals(line, location.getLineNr());
        assertEquals(column, location.getColumnNr());
    }
}
