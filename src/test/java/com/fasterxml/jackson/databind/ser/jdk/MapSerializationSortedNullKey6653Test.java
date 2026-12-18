package com.fasterxml.jackson.databind.ser.jdk;

import java.io.IOException;
import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

// [databind#6653]: `ORDER_MAP_ENTRIES_BY_KEYS` with a `null` key in a non-`HashMap`
public class MapSerializationSortedNullKey6653Test extends DatabindTestUtil
{
    @SuppressWarnings("serial")
    static class NullKeySerializer extends StdSerializer<Object> {
        NullKeySerializer() { super(Object.class); }

        @Override
        public void serialize(Object value, JsonGenerator g, SerializerProvider ctxt)
                throws IOException {
            g.writeFieldName("");
        }
    }

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();
    {
        MAPPER.getSerializerProvider().setNullKeySerializer(new NullKeySerializer());
    }

    // Not a `HashMap` (so `_hasNullKey()` is `false`), with fixed iteration order
    @Test
    public void testNullKeyInNonHashMap() throws Exception
    {
        Map<String, Integer> base = new LinkedHashMap<>();
        base.put("b", 2);
        base.put(null, 0);
        base.put("a", 1);
        _assertSorted(Collections.unmodifiableMap(base), "b");
    }

    // Was already working, as `LinkedHashMap` is a `HashMap`
    @Test
    public void testNullKeyInLinkedHashMap() throws Exception
    {
        Map<String, Integer> map = new LinkedHashMap<>();
        map.put("b", 2);
        map.put(null, 0);
        map.put("a", 1);
        _assertSorted(map, "b");
    }

    private void _assertSorted(Map<String, Integer> map, String firstKey) throws Exception
    {
        // only meaningful if iteration does not start with the `null` key
        assertEquals(firstKey, map.keySet().iterator().next());
        assertEquals(a2q("{'':0,'a':1,'b':2}"), MAPPER.writeValueAsString(map));
    }
}
