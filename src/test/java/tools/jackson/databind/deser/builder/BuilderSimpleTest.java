package tools.jackson.databind.deser.builder;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.Version;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.introspect.NopAnnotationIntrospector;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.*;

public class BuilderSimpleTest
{
    // // Simple 2-property value class, builder with standard naming

    @JsonDeserialize(builder=SimpleBuilderXY.class)
    static class ValueClassXY
    {
        final int _x, _y;

        protected ValueClassXY(int x, int y) {
            _x = x+1;
            _y = y+1;
        }
    }

    static class ValueClassXYWrapper {
        @JsonIgnoreProperties(ignoreUnknown = true, value = {"abc", "def" })
        public ValueClassXY xy;
    }
    
    static class SimpleBuilderXY
    {
        public int x, y;

        public SimpleBuilderXY withX(int x0) {
    		    this.x = x0;
    		    return this;
        }

        public SimpleBuilderXY withY(int y0) {
    		    this.y = y0;
    		    return this;
        }

        public ValueClassXY build() {
    		    return new ValueClassXY(x, y);
        }
    }

    // // 3-property value, with more varied builder

    @JsonDeserialize(builder=BuildABC.class)
    static class ValueClassABC
    {
        final int a, b, c;

        protected ValueClassABC(int a, int b, int c) {
            this.a = a;
            this.b = b;
            this.c = c;
        }
    }

    @JsonIgnoreProperties({ "d" })
    static class BuildABC
    {
        public int a; // to be used as is
        private int b, c;

        @JsonProperty("b")
        public BuildABC assignB(int b0) {
            this.b = b0;
            return this;
        }

        // Also ok NOT to return 'this'
        @JsonSetter("c")
        public void c(int c0) {
            this.c = c0;
        }

        public ValueClassABC build() {
            return new ValueClassABC(a, b, c);
        }
    }

    // // Then Builder that is itself immutable

    @JsonDeserialize(builder=BuildImmutable.class)
    static class ValueImmutable
    {
        final int value;
        protected ValueImmutable(int v) { value = v; }
    }

    static class BuildImmutable {
        private final int value;

        private BuildImmutable() { this(0); }
        private BuildImmutable(int v) {
            value = v;
        }
        public BuildImmutable withValue(int v) {
            return new BuildImmutable(v);
        }
        public ValueImmutable build() {
            return new ValueImmutable(value);
        }
    }
    // And then with custom naming:

    @JsonDeserialize(builder=BuildFoo.class)
    static class ValueFoo
    {
        final int value;
        protected ValueFoo(int v) { value = v; }
    }

    @JsonPOJOBuilder(withPrefix="foo", buildMethodName="construct")
    static class BuildFoo {
        private int value;

        public BuildFoo fooValue(int v) {
            value = v;
            return this;
        }
        public ValueFoo construct() {
            return new ValueFoo(value);
        }
    }

    // for [databind#761]

    @JsonDeserialize(builder=ValueInterfaceBuilder.class)
    interface ValueInterface {
        int getX();
    }

    @JsonDeserialize(builder=ValueInterface2Builder.class)
    interface ValueInterface2 {
        int getX();
    }

    static class ValueInterfaceImpl implements ValueInterface
    {
        final int _x;

        protected ValueInterfaceImpl(int x) {
            _x = x+1;
        }

        @Override
        public int getX() {
            return _x;
        }
    }

    static class ValueInterface2Impl implements ValueInterface2
    {
        final int _x;

        protected ValueInterface2Impl(int x) {
            _x = x+1;
        }

        @Override
        public int getX() {
            return _x;
        }
    }

    static class ValueInterfaceBuilder
    {
        public int x;

        public ValueInterfaceBuilder withX(int x0) {
            this.x = x0;
            return this;
        }

        public ValueInterface build() {
            return new ValueInterfaceImpl(x);
        }
    }

    static class ValueInterface2Builder
    {
        public int x;

        public ValueInterface2Builder withX(int x0) {
            this.x = x0;
            return this;
        }

        // should also be ok: more specific type
        public ValueInterface2Impl build() {
            return new ValueInterface2Impl(x);
        }
    }

    // [databind#777]
    @JsonDeserialize(builder = SelfBuilder777.class)
    @JsonPOJOBuilder(buildMethodName = "", withPrefix = "with")
    static class SelfBuilder777 {
        public int x;

        public SelfBuilder777 withX(int value) {
            x = value;
            return this;
        }
    }

    // [databind#822]
    @JsonPOJOBuilder(buildMethodName = "build", withPrefix = "with")
    static class ValueBuilder822
    {
        public int x;
        private Map<String,Object> stuff = new HashMap<String,Object>();

        // And tweaked slightly for [databind#2415]
        @JsonCreator
        public ValueBuilder822(@JsonProperty("x") int x0) {
            this.x = x0;
        }

        @JsonAnySetter
        public void addStuff(String key, Object value) {
            stuff.put(key, value);
        }

        public ValueClass822 build() {
            return new ValueClass822(x, stuff);
        }
    }

    @JsonDeserialize(builder = ValueBuilder822.class)
    static class ValueClass822 {
        public int x;
        public Map<String,Object> stuff;

        public ValueClass822(int x, Map<String,Object> stuff) {
            this.x = x;
            this.stuff = stuff;
        }
    }

    @JsonPOJOBuilder(buildMethodName = "build", withPrefix = "with")
    static class ValueBuilderAnySetterMapMethod
    {
        public int x;
        private Map<String,Object> stuff;
        private int anySetterCalls;

        public ValueBuilderAnySetterMapMethod withX(int x0) {
            x = x0;
            return this;
        }

        @JsonAnySetter
        public void setStuff(Map<String,Object> stuff) {
            ++anySetterCalls;
            this.stuff = stuff;
        }

        public ValueClassAnySetterMapMethod build() {
            return new ValueClassAnySetterMapMethod(x, stuff, anySetterCalls);
        }
    }

    @JsonDeserialize(builder = ValueBuilderAnySetterMapMethod.class)
    static class ValueClassAnySetterMapMethod {
        public int x;
        public Map<String,Object> stuff;
        public int anySetterCalls;

        public ValueClassAnySetterMapMethod(int x, Map<String,Object> stuff, int anySetterCalls) {
            this.x = x;
            this.stuff = stuff;
            this.anySetterCalls = anySetterCalls;
        }
    }

    @JsonDeserialize(builder = ReplacingBuilder4889.class)
    record ReplacingValue4889(String name, Map<String,Object> other) { }

    @JsonPOJOBuilder
    static class ReplacingBuilder4889 {
        String name;
        Map<String,Object> other;

        public ReplacingBuilder4889 withName(String value) {
            ReplacingBuilder4889 next = new ReplacingBuilder4889();
            next.name = value;
            return next;
        }

        @JsonAnySetter
        public void withProps(Map<String,Object> entries) {
            other = Map.copyOf(entries);
        }

        public ReplacingValue4889 build() {
            return new ReplacingValue4889(name, other);
        }
    }

    @Test
    public void mapMethodSurvivesBuilderReplacement4889() {
        ReplacingValue4889 value = MAPPER.readValue("""
                {"x":1,"name":"a","y":2}
                """, ReplacingValue4889.class);
        assertEquals("a", value.name());
        assertEquals(Map.of("x", 1, "y", 2), value.other());
    }

    @JsonIdentityInfo(generator = ObjectIdGenerators.IntSequenceGenerator.class, property = "@id")
    static class Item4889 {
        public String name;
    }

    @JsonDeserialize(builder = RefBuilder4889.class)
    record RefValue4889(Map<String, Item4889> values) { }

    static class RefBuilder4889 {
        private Map<String, Item4889> values;

        @JsonAnySetter
        public void withValues(Map<String, Item4889> entries) {
            values = entries;
        }

        public RefValue4889 build() {
            return new RefValue4889(values);
        }
    }

    @Test
    public void mapMethodRejectsUnresolvedBuilderReference4889() {
        InvalidDefinitionException failure = assertThrows(InvalidDefinitionException.class,
                () -> MAPPER.readValue("{\"x\":1}", RefValue4889.class));
        assertTrue(failure.getMessage().contains("forward Object Id references"));
    }

    protected static class NopModule1557 extends tools.jackson.databind.JacksonModule
    {
        @Override
        public String getModuleName() {
            return "NopModule";
        }

        @Override
        public Version version() {
            return Version.unknownVersion();
        }

        @Override
        public void setupModule(SetupContext setupContext) {
            // This annotation introspector has no opinion about builders, make sure it doesn't interfere
            setupContext.insertAnnotationIntrospector(new NopAnnotationIntrospector() {
                private static final long serialVersionUID = 1L;
                @Override
                public Version version() {
                    return Version.unknownVersion();
                }
            });
        }
    }

    // (related to) [databind#2354]: should be ok to have private inner class:

    @JsonDeserialize(builder=Value2354.Value2354Builder.class)
    static class Value2354
    {
        private final int value;

        protected Value2354(int v) { value = v; }

        public int value() { return value; }

        @SuppressWarnings("unused")
        private static class Value2354Builder {
            private int value;

            public Value2354Builder withValue(int v) {
                value = v;
                return this;
            }

            // should be ok for this to be private, too, since name is (pre)configured
            private Value2354 build() {
                return new Value2354(value);
            }
        }
    }

    /*
    /**********************************************************
    /* Test methods
    /**********************************************************
     */

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    @Test
    public void testSimple() throws Exception
    {
        Object o = MAPPER.readValue(a2q("{'x':1,'y':2}"), ValueClassXY.class);
        assertInstanceOf(ValueClassXY.class, o);
        ValueClassXY value = (ValueClassXY) o;
        // note: ctor adds one to both values
        assertEquals(value._x, 2);
        assertEquals(value._y, 3);
    }

    @Test
    public void testSimpleWrapper() throws Exception
    {
        ValueClassXYWrapper w = MAPPER
                .readerFor(ValueClassXYWrapper.class)
                .readValue(a2q("{'xy': {'x':1, 'foo':3, 'y':2, 'bar':'abc'}}"));
        // note: ctor adds one to both values
        assertEquals(w.xy._x, 2);
        assertEquals(w.xy._y, 3);
    }

    // related to [databind#1214]
    @Test
    public void testSimpleWithIgnores() throws Exception
    {
        // 'z' is unknown, and would fail by default:
        final String json = a2q("{'x':1,'y':2,'z':4}");
        Object o = null;

        try {
            o = MAPPER.readValue(json, ValueClassXY.class);
            fail("Should not pass");
        } catch (UnrecognizedPropertyException e) {
            assertEquals("z", e.getPropertyName());
            verifyException(e, "Unrecognized property \"z\"");
        }

        // but with config overrides should pass
        ObjectMapper ignorantMapper = jsonMapperBuilder()
                .withConfigOverride(SimpleBuilderXY.class,
                        override -> override.setIgnorals(JsonIgnoreProperties.Value.forIgnoreUnknown(true)))
                .build();
        o = ignorantMapper.readValue(json, ValueClassXY.class);
        assertNotNull(o);
        assertSame(ValueClassXY.class, o.getClass());
        ValueClassXY value = (ValueClassXY) o;
        // note: ctor adds one to both values
        assertEquals(value._x, 2);
        assertEquals(value._y, 3);
    }

    @Test
    public void testMultiAccess() throws Exception
    {
        String json = a2q("{'c':3,'a':2,'b':-9}");
        ValueClassABC value = MAPPER.readValue(json, ValueClassABC.class);
        assertNotNull(value);
        assertEquals(2, value.a);
        assertEquals(-9, value.b);
        assertEquals(3, value.c);

        // also, since we can ignore some properties:
        value = MAPPER.readValue(a2q("{'c':3,'d':5,'b':-9}"), ValueClassABC.class);
        assertNotNull(value);
        assertEquals(0, value.a);
        assertEquals(-9, value.b);
        assertEquals(3, value.c);
    }

    // test for Immutable builder, to ensure return value is used
    @Test
    public void testImmutable() throws Exception
    {
        final String json = "{\"value\":13}";
        ValueImmutable value = MAPPER.readValue(json, ValueImmutable.class);
        assertEquals(13, value.value);
    }

    // test with custom 'with-prefix'
    @Test
    public void testCustomWith() throws Exception
    {
        final String json = "{\"value\":1}";
        ValueFoo value = MAPPER.readValue(json, ValueFoo.class);
        assertEquals(1, value.value);
    }

    // for [databind#761]

    @Test
    public void testBuilderMethodReturnMoreGeneral() throws Exception
    {
        final String json = "{\"x\":1}";
        ValueInterface value = MAPPER.readValue(json, ValueInterface.class);
        assertEquals(2, value.getX());
    }

    @Test
    public void testBuilderMethodReturnMoreSpecific() throws Exception
    {
        final String json = "{\"x\":1}";
        ValueInterface2 value = MAPPER.readValue(json, ValueInterface2.class);
        assertEquals(2, value.getX());
    }

    @Test
    public void testSelfBuilder777() throws Exception
    {
        SelfBuilder777 result = MAPPER.readValue(a2q("{'x':3}"),
                SelfBuilder777.class);
        assertNotNull(result);
        assertEquals(3, result.x);
    }

    @Test
    public void testWithAnySetter822() throws Exception
    {
        final String json = "{\"extra\":3,\"foobar\":[ ],\"x\":1,\"name\":\"bob\"}";
        ValueClass822 value = MAPPER.readValue(json, ValueClass822.class);
        assertEquals(1, value.x);
        assertNotNull(value.stuff);
        assertEquals(3, value.stuff.size());
        assertEquals(Integer.valueOf(3), value.stuff.get("extra"));
        assertEquals("bob", value.stuff.get("name"));
        Object ob = value.stuff.get("foobar");
        assertNotNull(ob);
        assertInstanceOf(List.class, ob);
        assertTrue(((List<?>) ob).isEmpty());
    }

    @Test
    public void withAnySetterMapMethod4889() throws Exception
    {
        ValueClassAnySetterMapMethod value = MAPPER.readValue("""
                {"extra":3,"foobar":[ ],"x":1,"name":"bob"}
                """, ValueClassAnySetterMapMethod.class);
        assertEquals(1, value.x);
        assertEquals(1, value.anySetterCalls);
        assertNotNull(value.stuff);
        assertEquals(3, value.stuff.size());
        assertEquals(Integer.valueOf(3), value.stuff.get("extra"));
        assertEquals("bob", value.stuff.get("name"));
        Object ob = value.stuff.get("foobar");
        assertNotNull(ob);
        assertInstanceOf(List.class, ob);
        assertTrue(((List<?>) ob).isEmpty());
    }

    @Test
    public void testPOJOConfigResolution1557() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .addModule(new NopModule1557())
                .build();
        ValueFoo value = mapper.readValue("{\"value\":1}", ValueFoo.class);
        assertEquals(1, value.value);
    }

    // related to [databind#2354] (ensure private inner builder classes are ok)
    @Test
    public void testPrivateInnerBuilder() throws Exception
    {
        String json = a2q("{'value':13}");
        Value2354 result = MAPPER.readValue(json, Value2354.class);
        assertEquals(13, result.value());
    }
}
