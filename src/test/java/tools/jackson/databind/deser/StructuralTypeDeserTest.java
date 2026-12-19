package tools.jackson.databind.deser;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.exc.InvalidDefinitionException;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.*;

/**
 * Tests for deserialization of structural/complex object patterns:
 * inner classes, object-or-array delegation, and cyclic references.
 */
public class StructuralTypeDeserTest
{
    /*
    /**********************************************************************
    /* Helper classes for inner class tests
    /**********************************************************************
     */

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

    /*
    /**********************************************************************
    /* Helper classes for object-or-array delegation tests
    /**********************************************************************
     */

    public static class SomeObject {
        public String someField;
    }

    public static class ArrayOrObject {
        final List<SomeObject> objects;
        final SomeObject object;

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public ArrayOrObject(List<SomeObject> objects) {
            this.objects = objects;
            this.object = null;
        }

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public ArrayOrObject(SomeObject object) {
            this.objects = null;
            this.object = object;
        }
    }

    /*
    /**********************************************************************
    /* Helper classes for cyclic type tests
    /**********************************************************************
     */

    static class CyclicBean
    {
        CyclicBean _next;
        String _name;

        public CyclicBean() { }

        public void setNext(CyclicBean b) { _next = b; }
        public void setName(String n) { _name = n; }

    }

    static class LinkA {
        public LinkB next;
    }

    static class LinkB {
        protected LinkA a;

        public void setA(LinkA a) { this.a = a; }
        public LinkA getA() { return a; }
    }

    static class GenericLink<T> {
        public GenericLink<T> next;
    }

    static class StringLink extends GenericLink<String> {
    }

    @JsonPropertyOrder({ "id", "parent" })
    static class Selfie405 {
        public int id;

        @JsonIgnoreProperties({ "parent" })
        public Selfie405 parent;

        public Selfie405(int id) { this.id = id; }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    /*
    /**********************************************************
    /* Test methods, object-or-array delegation
    /**********************************************************
     */

    @Test
    public void testObjectCase() throws Exception {
        ArrayOrObject arrayOrObject = MAPPER.readValue("{}", ArrayOrObject.class);
        assertNull(arrayOrObject.objects, "expected objects field to be null");
        assertNotNull(arrayOrObject.object, "expected object field not to be null");
    }

    @Test
    public void testEmptyArrayCase() throws Exception {
        ArrayOrObject arrayOrObject = MAPPER.readValue("[]", ArrayOrObject.class);
        assertNotNull(arrayOrObject.objects, "expected objects field not to be null");
        assertTrue(arrayOrObject.objects.isEmpty(), "expected objects field to be an empty list");
        assertNull(arrayOrObject.object, "expected object field to be null");
    }

    @Test
    public void testNotEmptyArrayCase() throws Exception {
        ArrayOrObject arrayOrObject = MAPPER.readValue("[{}, {}]", ArrayOrObject.class);
        assertNotNull(arrayOrObject.objects, "expected objects field not to be null");
        assertEquals(2, arrayOrObject.objects.size(), "expected objects field to have size 2");
        assertNull(arrayOrObject.object, "expected object field to be null");
    }

    /*
    /**********************************************************
    /* Test methods, cyclic types
    /**********************************************************
     */

    @Test
    public void testLinked() throws Exception
    {
        CyclicBean first = MAPPER.readValue
            ("{\"name\":\"first\", \"next\": { "
             +" \"name\":\"last\", \"next\" : null }}",
             CyclicBean.class);

        assertNotNull(first);
        assertEquals("first", first._name);
        CyclicBean last = first._next;
        assertNotNull(last);
        assertEquals("last", last._name);
        assertNull(last._next);
    }

    @Test
    public void testLinkedGeneric() throws Exception
    {
        StringLink link = MAPPER.readValue("{\"next\":null}", StringLink.class);
        assertNotNull(link);
        assertNull(link.next);
    }

    @Test
    public void testCycleWith2Classes() throws Exception
    {
        LinkA a = MAPPER.readValue("{\"next\":{\"a\":null}}", LinkA.class);
        assertNotNull(a.next);
        LinkB b = a.next;
        assertNull(b.a);
    }

    // [Issue#405]: Should be possible to ignore cyclic ref
    @Test
    public void testIgnoredCycle() throws Exception
    {
        Selfie405 self1 = new Selfie405(1);
        self1.parent = self1;

        // First: exception with default settings:
        assertTrue(MAPPER.isEnabled(SerializationFeature.FAIL_ON_SELF_REFERENCES));
        try {
            MAPPER.writeValueAsString(self1);
            fail("Should fail with direct self-ref");
        } catch (InvalidDefinitionException e) {
            verifyException(e, "Direct self-reference");
        }

        ObjectWriter w = MAPPER.writer()
                .without(SerializationFeature.FAIL_ON_SELF_REFERENCES);
        String json = w.writeValueAsString(self1);
        assertNotNull(json);
        assertEquals(a2q("{'id':1,'parent':{'id':1}}"), json);
    }

    /*
    /**********************************************************************
    /* Test methods, inner classes
    /**********************************************************************
     */

    @Test
    public void testSimpleNonStaticInner() throws Exception
    {
        // Let's actually verify by first serializing, then deserializing back
        Dog input = new Dog("Smurf", true);
        String json = MAPPER.writeValueAsString(input);
        Dog output = MAPPER.readValue(json, Dog.class);
        assertEquals("Smurf", output.name);
        assertNotNull(output.brain);
        assertTrue(output.brain.isThinking);
        // and verify correct binding...
        assertEquals("Smurf", output.brain.parentName());
        output.name = "Foo";
        assertEquals("Foo", output.brain.parentName());

        // also, null handling
        input.brain = null;

        output = MAPPER.readValue(MAPPER.writeValueAsString(input), Dog.class);
        assertNull(output.brain);
    }

    // [databind#6543]: regular Object values still work, with following properties
    @Test
    public void nonStaticInnerFromObject6543() throws Exception
    {
        _verifyInner(_readOuter(MAPPER, """
                {"x":7}"""), 7);
        _verifyInner(_readOuter(MAPPER, "{}"), 0);
    }

    // [databind#6543]: non-Object values must fail, not be silently skipped
    // (scalars) or leave parser out of sync, failing for wrong type (Arrays)
    @Test
    public void nonStaticInnerFromScalarOrArray6543() throws Exception
    {
        for (String value : new String[] { "123", q("abc"), "true" }) {
            _verifyFailure(MAPPER, value, "Cannot construct instance of");
        }
        for (String value : new String[] { "[1,2]", "[]", "[{}]" }) {
            _verifyFailure(MAPPER, value, "from Array value");
        }
    }

    // [databind#6543]: "as-array" inner classes worked before fix, must still do
    @Test
    public void nonStaticInnerAsArray6543() throws Exception
    {
        OuterAsArray6543 result = MAPPER.readValue("""
                {"inner":[5,6],"tail":42}
                """, OuterAsArray6543.class);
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
        _verifyInner(_readOuter(asEmpty, q("")), 0);
        _verifyInner(_readOuter(asEmpty, q("  ")), 0);

        ObjectMapper asNull = jsonMapperBuilder()
                .withCoercionConfigDefaults(cfg -> cfg
                        .setCoercion(CoercionInputShape.EmptyString, CoercionAction.AsNull))
                .build();
        Outer6543 result = _readOuter(asNull, q(""));
        assertNull(result.inner);
        assertEquals(42, result.tail);

        _verifyFailure(MAPPER, q(""), "empty String");
    }

    private Outer6543 _readOuter(ObjectMapper mapper, String innerJson) {
        return mapper.readValue("""
                {"inner":%s,"tail":42}
                """.formatted(innerJson), Outer6543.class);
    }

    private void _verifyInner(Outer6543 result, int expX) {
        assertNotNull(result.inner);
        assertEquals(expX, result.inner.x);
        assertEquals(42, result.tail);
    }

    private void _verifyFailure(ObjectMapper mapper, String innerJson, String expMsg) {
        DatabindException e = assertThrows(DatabindException.class,
                () -> _readOuter(mapper, innerJson), "Should fail for: " + innerJson);
        verifyException(e, "Outer6543$Inner");
        verifyException(e, expMsg);
        assertEquals(1, e.getPath().size());
        assertEquals("inner", e.getPath().get(0).getPropertyName());
    }
}
