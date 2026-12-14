package tools.jackson.databind.node;

import org.junit.jupiter.api.Test;

import tools.jackson.core.JsonPointer;
import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for JsonPointer-based removal functionality ([databind#1981]).
 */
public class JsonPointerRemoval1981Test extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void testRemoveExisting() throws Exception
    {
        // simple property
        assertEquals(2, _remove("{'a':1,'b':2,'c':3}", "/b", "{'a':1,'c':3}").asInt());
        // nested property
        assertEquals(13, _remove("{'a':{'b':{'c':13,'d':14},'e':15},'f':16}", "/a/b/c",
                "{'a':{'b':{'d':14},'e':15},'f':16}").asInt());
        // array element
        assertEquals(20, _remove("[10,20,30,40]", "/1", "[10,30,40]").asInt());
        // element from nested array
        assertEquals(3, _remove("{'array':[1,2,3,4,5]}", "/array/2", "{'array':[1,2,4,5]}").asInt());
        // mixed nested structure
        assertEquals(234, _remove("{'Image':{'Width':800,'Height':600,'IDs':[116,943,234,38793]}}",
                "/Image/IDs/2", "{'Image':{'Width':800,'Height':600,'IDs':[116,943,38793]}}").asInt());

        // property with slash (escaped as ~1) and tilde (escaped as ~0)
        ObjectNode root = (ObjectNode) MAPPER.readTree(a2q("{'a/b':1,'c~d':2,'normal':3}"));
        assertEquals(1, root.remove(JsonPointer.compile("/a~1b")).asInt());
        assertFalse(root.has("a/b"));
        assertEquals(2, root.remove(JsonPointer.compile("/c~0d")).asInt());
        assertFalse(root.has("c~d"));
        assertEquals(MAPPER.readTree(a2q("{'normal':3}")), root);

        // entire Object
        JsonNode removed = _remove("{'outer':{'inner':{'deep':42}}}", "/outer/inner", "{'outer':{}}");
        assertTrue(removed.isObject());
        assertEquals(42, removed.path("deep").asInt());

        // entire Array
        removed = _remove("{'data':{'values':[1,2,3,4,5]}}", "/data/values", "{'data':{}}");
        assertTrue(removed.isArray());
        assertEquals(5, removed.size());

        // null-valued property
        assertTrue(_remove("{'nullProp':null,'normalProp':42}", "/nullProp",
                "{'normalProp':42}").isNull());

        // property with empty String key (pointer is "/")
        assertEquals("empty key", _remove("{'':'empty key','normal':'normal key'}", "/",
                "{'normal':'normal key'}").asString());

        // first and last Array elements
        ArrayNode array = (ArrayNode) MAPPER.readTree(a2q("['first','middle','last']"));
        assertEquals("first", array.remove(JsonPointer.compile("/0")).asString());
        assertEquals(MAPPER.readTree(a2q("['middle','last']")), array);
        // (last element now at index 1)
        assertEquals("last", array.remove(JsonPointer.compile("/1")).asString());
        assertEquals(MAPPER.readTree(a2q("['middle']")), array);

        // multiple properties in sequence
        root = (ObjectNode) MAPPER.readTree(a2q("{'a':1,'b':2,'c':3,'d':4}"));
        assertNotNull(root.remove(JsonPointer.compile("/a")));
        assertNotNull(root.remove(JsonPointer.compile("/c")));
        assertNotNull(root.remove(JsonPointer.compile("/d")));
        assertEquals(MAPPER.readTree(a2q("{'b':2}")), root);
    }

    // Removal of non-existing nodes returns `MissingNode`, leaves structure unchanged
    @Test
    public void testRemoveNonExisting() throws Exception
    {
        // non-existent property, and array element from Object
        _removeMissing("{'a':1}", "/nonexistent");
        _removeMissing("{'a':1}", "/0");
        // out-of-bounds index, and property (that arrays can't have) from Array
        _removeMissing("[1,2]", "/10");
        _removeMissing("[1,2]", "/a");
        // non-existent nested path
        _removeMissing("{'a':{'b':1}}", "/a/x/y");
        // empty pointer: can't remove root from itself
        _removeMissing("{'a':1}", "");
        // from a value node (not a container)
        _removeMissing("{'a':{'b':123}}", "/a/b/c");
        // from empty containers
        _removeMissing("{}", "/anything");
        _removeMissing("[]", "/0");
    }

    // Removes node at `ptr` from `doc`, verifies resulting structure, returns removed node
    private JsonNode _remove(String doc, String ptr, String expDoc) throws Exception
    {
        ContainerNode<?> root = (ContainerNode<?>) MAPPER.readTree(a2q(doc));
        JsonNode removed = root.remove(JsonPointer.compile(ptr));
        assertNotNull(removed, ptr);
        assertEquals(MAPPER.readTree(a2q(expDoc)), root, "Removing '"+ptr+"' from: "+doc);
        return removed;
    }

    private void _removeMissing(String doc, String ptr) throws Exception
    {
        JsonNode removed = _remove(doc, ptr, doc);
        assertTrue(removed.isMissingNode(), "Removing '"+ptr+"' from: "+doc+"; got: "+removed);
    }
}
