package tools.jackson.databind.node;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link JsonNode#map(java.util.function.Function)} method
 */
public class JsonNodeMapTest extends NodeTestBase
{
    private final ObjectMapper MAPPER = newJsonMapper();

    // // // Tests for JsonNode.map()

    @Test
    public void testMapWithScalars()
    {
        JsonNode node = MAPPER.stringNode("hello");
        // Map to upper-case string, and to string length
        assertEquals("HELLO", node.map(n -> n.asString().toUpperCase()));
        assertEquals(Integer.valueOf(5), node.<Integer>map(n -> n.asString().length()));

        node = MAPPER.readTree("42");
        // Map to doubled value
        assertEquals(Integer.valueOf(84), node.<Integer>map(n -> n.asInt() * 2));
        // Map to String node
        JsonNode result = node.map(n -> MAPPER.stringNode(n.asString()));
        assertTrue(result.isString());
        assertEquals("42", result.stringValue());

        assertEquals("yes",
                MAPPER.booleanNode(true).map(n -> n.asBoolean() ? "yes" : "no"));
        assertEquals("no",
                MAPPER.booleanNode(false).map(n -> n.asBoolean() ? "yes" : "no"));

        // Map null to a default value
        assertEquals("default",
                MAPPER.readTree("null").map(n -> n.isNull() ? "default" : n.asString()));

        // Mapping may also return `null`
        assertNull(MAPPER.stringNode("test").map(n -> null));
    }

    @Test
    public void testMapWithContainersAndMissing()
    {
        // Map to extract a property
        JsonNode node = MAPPER.readTree("{\"name\":\"John\",\"age\":30}");
        assertEquals("John", node.map(n -> n.get("name").asString()));

        assertEquals(Integer.valueOf(5), MAPPER.readTree("[1,2,3,4,5]").<Integer>map(n -> n.size()));

        assertEquals("not found",
                MAPPER.missingNode().map(n -> n.isMissingNode() ? "not found" : n.asString()));

        // Complex transformation
        node = MAPPER.readTree("{\"x\":10,\"y\":20}");
        Point point = node.map(n -> new Point(
            n.get("x").asInt(),
            n.get("y").asInt()
        ));
        assertEquals(10, point.x);
        assertEquals(20, point.y);
    }

    // // // Tests for JsonNode.nullAs()

    @Test
    public void testNullAs()
    {
        JsonNode defaultNode = MAPPER.stringNode("default");
        JsonNode stringNode = MAPPER.stringNode("hello");

        assertSame(defaultNode, MAPPER.nullNode().nullAs(defaultNode));
        assertSame(stringNode, stringNode.nullAs(defaultNode));
        // MissingNode is not a null node, so should return itself
        JsonNode missingNode = MAPPER.missingNode();
        assertSame(missingNode, missingNode.nullAs(defaultNode));

        // and with Supplier
        assertSame(defaultNode, MAPPER.nullNode().nullAs(() -> defaultNode));
        boolean[] supplierCalled = {false};
        JsonNode result = stringNode.nullAs(() -> {
            supplierCalled[0] = true;
            return MAPPER.stringNode("supplied");
        });
        assertSame(stringNode, result);
        assertFalse(supplierCalled[0], "Supplier should not be called for non-null node");
    }

    // // // Tests for JsonNode.missingAs()

    @Test
    public void testMissingAs()
    {
        JsonNode defaultNode = MAPPER.stringNode("default");
        JsonNode stringNode = MAPPER.stringNode("hello");

        assertSame(defaultNode, MAPPER.missingNode().missingAs(defaultNode));
        assertSame(stringNode, stringNode.missingAs(defaultNode));
        // NullNode is not a missing node, so should return itself
        JsonNode nullNode = MAPPER.nullNode();
        assertSame(nullNode, nullNode.missingAs(defaultNode));

        // and with Supplier
        assertSame(defaultNode, MAPPER.missingNode().missingAs(() -> defaultNode));
        boolean[] supplierCalled = {false};
        JsonNode result = stringNode.missingAs(() -> {
            supplierCalled[0] = true;
            return MAPPER.stringNode("supplied");
        });
        assertSame(stringNode, result);
        assertFalse(supplierCalled[0], "Supplier should not be called for non-missing node");
    }

    @Test
    public void testNullAsAndMissingAsCombined()
    {
        // Test chaining both methods together
        JsonNode defaultNode = MAPPER.stringNode("default");

        // null.nullAs(...).missingAs(...) -> should return from nullAs
        JsonNode nullNode = MAPPER.nullNode();
        JsonNode result1 = nullNode.nullAs(defaultNode).missingAs(MAPPER.stringNode("other"));
        assertSame(defaultNode, result1);

        // missing.nullAs(...).missingAs(...) -> should return from missingAs
        JsonNode missingNode = MAPPER.missingNode();
        JsonNode result2 = missingNode.nullAs(MAPPER.stringNode("other")).missingAs(defaultNode);
        assertSame(defaultNode, result2);

        // regular.nullAs(...).missingAs(...) -> should return original
        JsonNode regularNode = MAPPER.stringNode("regular");
        JsonNode result3 = regularNode.nullAs(MAPPER.stringNode("a")).missingAs(MAPPER.stringNode("b"));
        assertSame(regularNode, result3);
    }
}
