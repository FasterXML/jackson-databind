package tools.jackson.databind.ser.filter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.*;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test for type-based ignoral, both via annotations (<code>JsonIgnoreType</code>)
 * and "config overrides" (2.8 and above).
 */
public class IgnoredTypesTest extends DatabindTestUtil
{
    @JsonIgnoreType
    class IgnoredType { // note: non-static, can't be deserialized
        public IgnoredType(IgnoredType src) { }
    }

    @JsonIgnoreType(false)
    static class NonIgnoredType
    {
        public int value = 13;
        public IgnoredType ignored;
    }

    // // And test for mix-in annotations

    @JsonIgnoreType
    static class Person {
        public String name;
        public Person() { }
        public Person(String name) {
            this.name = name;
        }
    }

    static class PersonWrapper {
        public int value = 1;
        public Person person = new Person("Foo");
    }

    @JsonIgnoreType
    static abstract class PersonMixin {
    }

    static class Wrapper {
        public int value = 3;
        public Wrapped wrapped = new Wrapped(7);
    }

    static class Wrapped {
        public int x;

        // make default ctor fail
        public Wrapped() { throw new RuntimeException("Should not be called"); }
        public Wrapped(int x0) { x = x0; }
    }

    // [databind#2893]
    @JsonIgnoreType
    interface IgnoreMe { }

    static class ChildOfIgnorable implements IgnoreMe {
        public int value = 42;
    }

    static class ContainsIgnorable {
        public ChildOfIgnorable ign = new ChildOfIgnorable();

        public int x = 13;
    }

    // Ignored type as Creator property
    @JsonIgnoreType
    static class Credentials {
        public String role;
    }

    static class CreatorWithIgnoredType {
        final String name;
        final Credentials creds;

        @JsonCreator
        CreatorWithIgnoredType(@JsonProperty("name") String name,
                @JsonProperty("creds") Credentials creds) {
            this.name = name;
            this.creds = creds;
        }
    }

    record RecordWithIgnoredType(String name, Credentials creds) { }

    record RecordWithOverriddenType(String name, Wrapped wrapped) { }

    // [databind#6361]
    record RecordWithAliasAndAnySetter(String name,
            @JsonAlias("cr") Credentials creds,
            @JsonAnySetter Map<String, Object> any) { }

    static class FieldsWithAliasAndAnySetter {
        public String name;
        @JsonAlias("cr")
        public Credentials creds;
        @JsonAnySetter
        public Map<String, Object> any = new LinkedHashMap<>();
    }

    // Alias of ignored property same as name of another property
    record RecordWithOverlappingAlias(@JsonAlias("name") Credentials creds, String name) { }

    record RecordWithInjectedIgnoredType(String name,
            @JacksonInject(value = "creds", useInput = OptBoolean.TRUE) Credentials creds) { }

    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    @JsonPropertyOrder({ "creds", "name" })
    record ArrayRecordWithIgnoredType(Credentials creds, String name) { }

    record RecordWithRequiredIgnoredType(String name,
            @JsonProperty(required = true) Credentials creds) { }

    @JsonIgnoreProperties("id")
    record RecordWithRequiredIgnoredName(String name,
            @JsonProperty(required = true) String id) { }

    record RecordWithRequiredReadOnly(String name,
            @JsonProperty(required = true, access = JsonProperty.Access.READ_ONLY) String id) { }

    /*
    /**********************************************************
    /* Unit tests
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void testIgnoredType() throws Exception
    {
        // First: should be ok in general, even though couldn't build deserializer (due to non-static inner class):
        NonIgnoredType bean = MAPPER.readValue("{\"value\":13}", NonIgnoredType.class);
        assertNotNull(bean);
        assertEquals(13, bean.value);

        // And also ok to see something with that value; will just get ignored
        bean = MAPPER.readValue("{ \"ignored\":[1,2,{}], \"value\":9 }", NonIgnoredType.class);
        assertNotNull(bean);
        assertEquals(9, bean.value);
    }

    @Test
    public void testSingleWithMixins() throws Exception {
        SimpleModule module = new SimpleModule();
        module.setMixInAnnotation(Person.class, PersonMixin.class);
        ObjectMapper mapper = jsonMapperBuilder()
                .addModule(module)
                .build();
        PersonWrapper input = new PersonWrapper();
        String json = mapper.writeValueAsString(input);
        assertEquals("{\"value\":1}", json);
    }

    @Test
    public void testListWithMixins() throws Exception {
        SimpleModule module = new SimpleModule();
        module.setMixInAnnotation(Person.class, PersonMixin.class);
        ObjectMapper mapper = jsonMapperBuilder()
                .addModule(module)
                .build();
        List<Person> persons = new ArrayList<Person>();
        persons.add(new Person("Bob"));
        String json = mapper.writeValueAsString(persons);
        assertEquals("[{\"name\":\"Bob\"}]", json);
    }

    @Test
    public void testIgnoreUsingConfigOverride() throws Exception
    {
        final ObjectMapper mapper = jsonMapperBuilder()
                .withConfigOverride(Wrapped.class,
                        o -> o.setIsIgnoredType(true))
                .build();

        // serialize , first
        String json = mapper.writeValueAsString(new Wrapper());
        assertEquals(a2q("{'value':3}"), json);

        // then deserialize
        Wrapper result = mapper.readValue(a2q("{'value':5,'wrapped':false}"),
                Wrapper.class);
        assertEquals(5, result.value);
    }

    @Test
    public void ignoredTypeAsCreatorProperty() throws Exception
    {
        CreatorWithIgnoredType result = MAPPER.readValue("""
                {"name":"bob","creds":{"role":"admin"}}
                """, CreatorWithIgnoredType.class);
        assertEquals("bob", result.name);
        assertNull(result.creds);
    }

    @Test
    public void ignoredTypeAsRecordComponent() throws Exception
    {
        // serialization drops the component...
        assertEquals("""
                {"name":"bob"}""",
                MAPPER.writeValueAsString(new RecordWithIgnoredType("bob", new Credentials())));

        // ... and so must deserialization
        RecordWithIgnoredType result = MAPPER.readValue("""
                {"name":"bob","creds":{"role":"admin"}}
                """, RecordWithIgnoredType.class);
        assertEquals("bob", result.name());
        assertNull(result.creds());
    }

    // Ignored-type Creator properties are never bound, so must not count as missing
    @Test
    public void ignoredTypeAsCreatorPropertyWithFailOnMissing() throws Exception
    {
        final ObjectReader r = MAPPER.readerFor(RecordWithIgnoredType.class)
                .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES);
        RecordWithIgnoredType result = r.readValue("""
                {"name":"bob","creds":{"role":"admin"}}
                """);
        assertEquals("bob", result.name());
        assertNull(result.creds());

        result = r.readValue("""
                {"name":"bob"}
                """);
        assertEquals("bob", result.name());
        assertNull(result.creds());

        CreatorWithIgnoredType pojo = MAPPER.readerFor(CreatorWithIgnoredType.class)
                .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
                .readValue("""
                {"name":"bob","creds":{"role":"admin"}}
                """);
        assertEquals("bob", pojo.name);
        assertNull(pojo.creds);
    }

    @Test
    public void ignoredTypeAsRecordComponentViaConfigOverride() throws Exception
    {
        final ObjectMapper mapper = jsonMapperBuilder()
                .withConfigOverride(Wrapped.class,
                        o -> o.setIsIgnoredType(true))
                .build();
        RecordWithOverriddenType result = mapper.readValue("""
                {"name":"bob","wrapped":{"x":1}}
                """, RecordWithOverriddenType.class);
        assertEquals("bob", result.name());
        assertNull(result.wrapped());
    }

    // [databind#6361]: alias of ignored property must be ignored too
    @Test
    public void ignoredTypeAliasNotPassedToAnySetter() throws Exception
    {
        final String json = """
                {"name":"bob","cr":{"role":"admin"},"other":1}
                """;
        RecordWithAliasAndAnySetter rec = MAPPER.readValue(json,
                RecordWithAliasAndAnySetter.class);
        assertEquals("bob", rec.name());
        assertNull(rec.creds());
        assertEquals(Map.of("other", 1), rec.any());

        FieldsWithAliasAndAnySetter pojo = MAPPER.readValue(json,
                FieldsWithAliasAndAnySetter.class);
        assertEquals("bob", pojo.name);
        assertNull(pojo.creds);
        assertEquals(Map.of("other", 1), pojo.any);
    }

    // [databind#6361]: but actual name of another property has precedence over alias
    @Test
    public void ignoredTypeAliasSameAsOtherProperty() throws Exception
    {
        RecordWithOverlappingAlias result = MAPPER.readValue("""
                {"name":"bob","creds":{"role":"admin"}}
                """, RecordWithOverlappingAlias.class);
        assertEquals("bob", result.name());
        assertNull(result.creds());
    }

    // [databind#6361]: injected value still used, input ignored even with "useInput"
    @Test
    public void ignoredTypeAsCreatorPropertyWithInjection() throws Exception
    {
        final Credentials injected = new Credentials();
        RecordWithInjectedIgnoredType result = MAPPER
                .readerFor(RecordWithInjectedIgnoredType.class)
                .with(new InjectableValues.Std().addValue("creds", injected))
                .readValue("""
                {"name":"bob","creds":{"role":"admin"}}
                """);
        assertEquals("bob", result.name());
        assertSame(injected, result.creds());
    }

    // [databind#6361]: read side must expect same elements as write side produces
    @Test
    public void ignoredTypeAsCreatorPropertyWithArrayShape() throws Exception
    {
        String json = MAPPER.writeValueAsString(
                new ArrayRecordWithIgnoredType(new Credentials(), "bob"));
        assertEquals("[\"bob\"]", json);
        ArrayRecordWithIgnoredType result = MAPPER.readValue(json,
                ArrayRecordWithIgnoredType.class);
        assertEquals("bob", result.name());
        assertNull(result.creds());
    }

    // [databind#6361]: ignored Creator properties cannot be "missing", whether ignored
    // by type, by name (on class) or by access
    @Test
    public void ignoredCreatorPropertyNotRequired() throws Exception
    {
        _verifyIgnoredNotRequired("creds", RecordWithRequiredIgnoredType.class);
        _verifyIgnoredNotRequired("id", RecordWithRequiredIgnoredName.class);
        _verifyIgnoredNotRequired("id", RecordWithRequiredReadOnly.class);
    }

    private void _verifyIgnoredNotRequired(String ignoredName, Class<?> type) throws Exception
    {
        final ObjectReader r = MAPPER.readerFor(type)
                .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES);
        final Object expected = MAPPER.readerFor(type)
                .without(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
                .readValue("{\"name\":\"bob\"}");
        assertTrue(expected.toString().contains("name=bob"), expected.toString());
        assertTrue(expected.toString().contains(ignoredName + "=null"), expected.toString());
        assertEquals(expected, r.readValue("{\"name\":\"bob\"}"));
        assertEquals(expected, r.readValue(
                "{\"name\":\"bob\",\"" + ignoredName + "\":\"x\"}"));
    }

    // [databind#2893]
    @Test
    public void testIgnoreTypeViaInterface() throws Exception
    {
        assertEquals(a2q("{'x':13}"), MAPPER.writeValueAsString(new ContainsIgnorable()));
    }
}
