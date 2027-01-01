package tools.jackson.databind.deser.creators;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests to verify that properties that are not part of a Creator are assigned
 * in the same order in which they appear in the JSON document, and that the
 * last value wins when the same property occurs more than once.
 */
public class PropertyOrder6738Test extends DatabindTestUtil
{
    static class Event {
        public int value;

        @JsonAnySetter
        public Map<String, Integer> extra = new LinkedHashMap<>();

        @JsonCreator
        Event(@JsonProperty("id") int id) { }
    }

    static class Simple {
        public int a;
        public int b;
        public int c;

        @JsonCreator
        Simple(@JsonProperty("id") int id) { }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    // Any-setter (as a field) must receive entries in JSON order
    @Test
    public void anySetterKeepsJsonOrder6738() throws Exception
    {
        Event event = MAPPER.readValue(a2q("{'id':1,'z':1,'a':2,'m':3}"), Event.class);

        assertEquals("[z, a, m]", event.extra.keySet().toString());
        assertEquals(1, event.extra.get("z").intValue());
        assertEquals(2, event.extra.get("a").intValue());
        assertEquals(3, event.extra.get("m").intValue());
    }

    // ... and the last value must win when a property is repeated
    @Test
    public void anySetterLastValueWins6738() throws Exception
    {
        Event event = MAPPER.readValue(a2q("{'id':1,'z':1,'z':3}"), Event.class);

        assertEquals(1, event.extra.size());
        assertEquals(3, event.extra.get("z").intValue());
    }

    // Same for regular properties
    @Test
    public void regularPropertyLastValueWins6738() throws Exception
    {
        Event event = MAPPER.readValue(a2q("{'id':1,'value':1,'value':3}"), Event.class);

        assertEquals(3, event.value);
    }

    // Regular properties are assigned in JSON order, too
    @Test
    public void regularPropertiesKeepJsonOrder6738() throws Exception
    {
        Simple simple = MAPPER.readValue(a2q("{'id':1,'c':3,'a':1,'b':2}"), Simple.class);

        assertEquals(1, simple.a);
        assertEquals(2, simple.b);
        assertEquals(3, simple.c);
    }
}
