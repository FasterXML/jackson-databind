package com.fasterxml.jackson.databind.deser;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class InnerClassDeserTest extends DatabindTestUtil
{
    static class Dog
    {
      public String name;
      public Brain brain;

      public Dog() { }
      protected Dog(String n, boolean thinking) {
          name = n;
          brain = new Brain();
          brain.isThinking = thinking;
      }

      // note: non-static
      public class Brain {
          @JsonProperty("brainiac")
          public boolean isThinking;

          public String parentName() { return name; }
      }
    }

    // [databind#6543]
    static class Outer6543
    {
        public Inner inner;
        public int tail;

        // note: non-static
        public class Inner {
            public int x;
        }
    }

    // [databind#6543]
    static class OuterAsArray6543
    {
        public Inner inner;
        public int tail;

        // note: non-static
        @JsonFormat(shape = JsonFormat.Shape.ARRAY)
        @JsonPropertyOrder({ "x", "y" })
        public class Inner {
            public int x, y;
        }
    }

    // [databind#6543]
    static class Wrapper6543
    {
        public Outer6543 first;
        public int after;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    /*
    /**********************************************************
    /* Tests
    /**********************************************************
     */

    @Test
    public void testSimpleNonStaticInner() throws Exception
    {
        // Let's actually verify by first serializing, then deserializing back
        ObjectMapper mapper = new ObjectMapper();
        Dog input = new Dog("Smurf", true);
        String json = mapper.writeValueAsString(input);
        Dog output = mapper.readValue(json, Dog.class);
        assertEquals("Smurf", output.name);
        assertNotNull(output.brain);
        assertTrue(output.brain.isThinking);
        // and verify correct binding...
        assertEquals("Smurf", output.brain.parentName());
        output.name = "Foo";
        assertEquals("Foo", output.brain.parentName());

        // also, null handling
        input.brain = null;

        output = mapper.readValue(mapper.writeValueAsString(input), Dog.class);
        assertNull(output.brain);
    }

    // [databind#6543]: non-Object values must not be silently skipped,
    // nor leave parser out of sync
    @Test
    public void nonStaticInnerFromScalar6543() throws Exception
    {
        for (String value : new String[] { "123", "'abc'", "true" }) {
            try {
                MAPPER.readValue(a2q("{'inner':" + value + ",'tail':42}"), Outer6543.class);
                fail("Should not pass for value: " + value);
            } catch (JsonMappingException e) {
                verifyException(e, "Cannot construct instance of");
                verifyException(e, "Outer6543$Inner");
                _verifyPath6543(e);
            }
        }
    }

    // [databind#6543]
    @Test
    public void nonStaticInnerFromArray6543() throws Exception
    {
        for (String value : new String[] { "[1,2]", "[]", "[{'tail':9}]" }) {
            try {
                MAPPER.readValue(a2q("{'inner':" + value + ",'tail':42}"), Outer6543.class);
                fail("Should not pass for value: " + value);
            } catch (JsonMappingException e) {
                verifyException(e, "Cannot deserialize value of type");
                verifyException(e, "Outer6543$Inner");
                verifyException(e, "from Array value");
                _verifyPath6543(e);
            }
        }
        // and same when nested: used to silently drop properties of enclosing value(s)
        try {
            MAPPER.readValue(a2q("{'first':{'inner':[1,2],'tail':42},'after':8}"),
                    Wrapper6543.class);
            fail("Should not pass");
        } catch (JsonMappingException e) {
            verifyException(e, "Outer6543$Inner");
            verifyException(e, "from Array value");
        }
    }

    // [databind#6543]: regular Object values still work, with following properties
    @Test
    public void nonStaticInnerFromObject6543() throws Exception
    {
        Outer6543 result = MAPPER.readValue(a2q("{'inner':{'x':7},'tail':42}"), Outer6543.class);
        assertNotNull(result.inner);
        assertEquals(7, result.inner.x);
        assertEquals(42, result.tail);

        result = MAPPER.readValue(a2q("{'inner':{},'tail':42}"), Outer6543.class);
        assertNotNull(result.inner);
        assertEquals(0, result.inner.x);
        assertEquals(42, result.tail);
    }

    // [databind#6543]: "as-array" inner classes worked before fix, must still do
    @Test
    public void nonStaticInnerAsArray6543() throws Exception
    {
        OuterAsArray6543 result = MAPPER.readValue(a2q("{'inner':[5,6],'tail':42}"),
                OuterAsArray6543.class);
        assertNotNull(result.inner);
        assertEquals(5, result.inner.x);
        assertEquals(6, result.inner.y);
        assertEquals(42, result.tail);
    }

    // [databind#6543]: empty/blank String coerced "as empty" (default for XML)
    // must still construct inner instance using enclosing bean
    @Test
    public void nonStaticInnerFromEmptyStringAsEmpty6543() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .withCoercionConfigDefaults(cfg -> cfg
                        .setCoercion(CoercionInputShape.EmptyString, CoercionAction.AsEmpty)
                        .setAcceptBlankAsEmpty(true))
                .build();
        for (String value : new String[] { "''", "'  '" }) {
            Outer6543 result = mapper.readValue(a2q("{'inner':" + value + ",'tail':42}"),
                    Outer6543.class);
            assertNotNull(result.inner, "Should get empty instance for: " + value);
            assertEquals(0, result.inner.x);
            assertEquals(42, result.tail);
        }
    }

    // [databind#6543]: empty String with "as null" coercion, or no coercion (fail)
    @Test
    public void nonStaticInnerFromEmptyStringOther6543() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .withCoercionConfigDefaults(cfg -> cfg
                        .setCoercion(CoercionInputShape.EmptyString, CoercionAction.AsNull))
                .build();
        Outer6543 result = mapper.readValue(a2q("{'inner':'','tail':42}"), Outer6543.class);
        assertNull(result.inner);
        assertEquals(42, result.tail);

        try {
            MAPPER.readValue(a2q("{'inner':'','tail':42}"), Outer6543.class);
            fail("Should not pass");
        } catch (JsonMappingException e) {
            verifyException(e, "Outer6543$Inner");
            _verifyPath6543(e);
        }
    }

    private void _verifyPath6543(JsonMappingException e) {
        assertEquals(1, e.getPath().size());
        assertEquals("inner", e.getPath().get(0).getFieldName());
    }
}
