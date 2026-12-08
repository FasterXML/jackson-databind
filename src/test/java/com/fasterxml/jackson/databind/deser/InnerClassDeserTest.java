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

    // [databind#6543]: regular Object values still work, with following properties
    @Test
    public void nonStaticInnerFromObject6543() throws Exception
    {
        _verifyInner(_readOuter(MAPPER, "{'x':7}"), 7);
        _verifyInner(_readOuter(MAPPER, "{}"), 0);
    }

    // [databind#6543]: non-Object values must fail, not be silently skipped
    // (scalars) or leave parser out of sync, dropping following properties (Arrays)
    @Test
    public void nonStaticInnerFromScalarOrArray6543() throws Exception
    {
        for (String value : new String[] { "123", "'abc'", "true" }) {
            _verifyFailure(MAPPER, value, "Cannot construct instance of");
        }
        for (String value : new String[] { "[1,2]", "[]", "[{'tail':9}]" }) {
            _verifyFailure(MAPPER, value, "from Array value");
        }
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

    // [databind#6543]: empty String must follow coercion config; "as empty"
    // (default for XML) must still construct instance using enclosing bean
    @Test
    public void nonStaticInnerFromEmptyString6543() throws Exception
    {
        ObjectMapper asEmpty = jsonMapperBuilder()
                .withCoercionConfigDefaults(cfg -> cfg
                        .setCoercion(CoercionInputShape.EmptyString, CoercionAction.AsEmpty)
                        .setAcceptBlankAsEmpty(true))
                .build();
        _verifyInner(_readOuter(asEmpty, "''"), 0);
        _verifyInner(_readOuter(asEmpty, "'  '"), 0);

        ObjectMapper asNull = jsonMapperBuilder()
                .withCoercionConfigDefaults(cfg -> cfg
                        .setCoercion(CoercionInputShape.EmptyString, CoercionAction.AsNull))
                .build();
        Outer6543 result = _readOuter(asNull, "''");
        assertNull(result.inner);
        assertEquals(42, result.tail);

        _verifyFailure(MAPPER, "''", "empty String");
    }

    private Outer6543 _readOuter(ObjectMapper mapper, String innerJson) throws Exception {
        return mapper.readValue(a2q("{'inner':" + innerJson + ",'tail':42}"), Outer6543.class);
    }

    private void _verifyInner(Outer6543 result, int expX) {
        assertNotNull(result.inner);
        assertEquals(expX, result.inner.x);
        assertEquals(42, result.tail);
    }

    private void _verifyFailure(ObjectMapper mapper, String innerJson, String expMsg) {
        JsonMappingException e = assertThrows(JsonMappingException.class,
                () -> _readOuter(mapper, innerJson), "Should fail for: " + innerJson);
        verifyException(e, "Outer6543$Inner");
        verifyException(e, expMsg);
        assertEquals(1, e.getPath().size());
        assertEquals("inner", e.getPath().get(0).getFieldName());
    }
}
