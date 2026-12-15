package com.fasterxml.jackson.databind.util;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.core.io.SerializedString;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonSerializable;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class RawValueTest extends DatabindTestUtil
{
    static class TypedHolder {
        @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS)
        public Object value;
        public int after = 1;

        TypedHolder(Object v) { value = v; }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void testEquality()
    {
        RawValue raw1 = new RawValue("foo");
        RawValue raw1b = new RawValue("foo");
        RawValue raw2 = new RawValue("bar");

        assertTrue(raw1.equals(raw1));
        assertTrue(raw1.equals(raw1b));

        assertFalse(raw1.equals(raw2));
        assertFalse(raw1.equals(null));

        assertFalse(new RawValue((JsonSerializable) null).equals(raw1));

        assertNotNull(raw1.toString());
    }

    // [databind#6648]: `RawValue` with a `String` value wrote nothing under polymorphic typing
    @Test
    public void testSerializeWithTypeStringValue() throws Exception
    {
        _verifyTyped(new RawValue("123"));
    }

    @Test
    public void testSerializeWithTypeSerializableStringValue() throws Exception
    {
        _verifyTyped(new RawValue(new SerializedString("123")));
    }

    private void _verifyTyped(RawValue raw) throws Exception
    {
        String json = MAPPER.writeValueAsString(new TypedHolder(raw));
        JsonNode tree = MAPPER.readTree(json);
        assertEquals(123, tree.path("value").intValue(), json);
        assertEquals(1, tree.path("after").intValue(), json);
    }
}
