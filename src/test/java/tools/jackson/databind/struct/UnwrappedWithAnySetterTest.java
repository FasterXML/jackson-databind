package tools.jackson.databind.struct;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.type.TypeReference;

import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.util.StdConverter;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test for [databind#1811]: {@code @JsonUnwrapped} and {@code @JsonAnySetter}
 * should not cause unwrapped properties to be deserialized twice (once into
 * the unwrapped POJO and again into the any-setter map).
 */
public class UnwrappedWithAnySetterTest extends DatabindTestUtil
{
    static class Outer {
        public Long id;

        @JsonUnwrapped
        public Inner inner;

        private Map<String, Object> extra = new HashMap<>();

        @JsonAnyGetter
        public Map<String, Object> getExtra() {
            return extra;
        }

        @JsonAnySetter
        public void set(String key, Object value) {
            extra.put(key, value);
        }
    }

    static class Inner {
        public String name;
    }

    // [databind#6689]
    static class AnyInner {
        Map<String, Object> props = new LinkedHashMap<>();

        @JsonAnyGetter
        public Map<String, Object> props() { return props; }

        @JsonAnySetter
        public void set(String key, Object value) { props.put(key, value); }
    }

    static class PrefixOuter<T> {
        @JsonUnwrapped(prefix = "a-")
        public T inner;
    }

    static class PrefixOuterWithAny<T> extends PrefixOuter<T> {
        Map<String, Object> own = new LinkedHashMap<>();

        @JsonAnySetter
        public void setOwn(String key, Object value) { own.put(key, value); }
    }

    static class SuffixOuter {
        @JsonUnwrapped(suffix = "-z")
        public AnyInner inner;
    }

    static class TwoInners {
        @JsonUnwrapped(prefix = "a-")
        public AnyInner a;

        @JsonUnwrapped(prefix = "b-")
        public AnyInner b;
    }

    static class AnyFieldInner {
        @JsonAnySetter
        public Map<String, Object> props;
    }

    static class NodeFieldInner {
        @JsonAnySetter
        public ObjectNode props;
    }

    record CreatorInner(String id, @JsonAnySetter Map<String, Object> props) { }

    static class CreatorAndMethodInner extends AnyInner {
        final String id;

        @JsonCreator
        CreatorAndMethodInner(@JsonProperty("id") String id) { this.id = id; }
    }

    @JsonDeserialize(builder = BuilderInner.Builder.class)
    record BuilderInner(Map<String, Object> props) {
        @JsonPOJOBuilder(withPrefix = "")
        static class Builder {
            Map<String, Object> props = new LinkedHashMap<>();

            @JsonAnySetter
            public void any(String key, Object value) { props.put(key, value); }

            public BuilderInner build() { return new BuilderInner(props); }
        }
    }

    @JsonDeserialize(builder = OuterWithBuilder.Builder.class)
    record OuterWithBuilder(AliasInner inner, Map<String, Object> own) {
        @JsonPOJOBuilder(withPrefix = "")
        static class Builder {
            @JsonUnwrapped(prefix = "a-")
            public AliasInner inner;

            Map<String, Object> own = new LinkedHashMap<>();

            @JsonAnySetter
            public void any(String key, Object value) { own.put(key, value); }

            public OuterWithBuilder build() { return new OuterWithBuilder(inner, own); }
        }
    }

    static class AliasInner extends AnyInner {
        @JsonAlias("nick")
        public String nickname;
    }

    @JsonIgnoreProperties("secret")
    static class IgnoringInner extends AnyInner { }

    @JsonIncludeProperties({ "ok" })
    static class IncludingInner extends AnyInner { }

    @SuppressWarnings("serial")
    static class AnyException extends RuntimeException {
        @JsonAnySetter
        public Map<String, Object> props = new LinkedHashMap<>();

        public AnyException() { }
        public AnyException(String msg) { super(msg); }
    }

    static class IdentityConverter extends StdConverter<AnyInner, AnyInner> {
        @Override
        public AnyInner convert(AnyInner value) { return value; }
    }

    static class ConvertingOuterWithAny {
        @JsonUnwrapped(prefix = "a-")
        @JsonDeserialize(converter = IdentityConverter.class)
        public AnyInner inner;

        @JsonAnySetter
        public Map<String, Object> own = new LinkedHashMap<>();
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes(@JsonSubTypes.Type(value = PolyInnerImpl.class, name = "impl"))
    static class PolyInner extends AnyInner { }

    static class PolyInnerImpl extends PolyInner {
        public int x;
    }

    record CreatorOuterWithAny(@JsonUnwrapped(prefix = "a-") AnyInner inner,
            @JsonAnySetter Map<String, Object> own) { }

    // Any-setter is not a Creator parameter, unlike with above
    static class CreatorOuterWithAnyField {
        final AnyInner inner;

        @JsonAnySetter
        public Map<String, Object> own = new LinkedHashMap<>();

        // Mode needed: single-parameter Creator would be Delegating otherwise
        @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
        CreatorOuterWithAnyField(@JsonUnwrapped(prefix = "a-") AnyInner inner) {
            this.inner = inner;
        }
    }

    record CreatorOuter(@JsonUnwrapped(prefix = "a-") AnyInner inner) { }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonSubTypes(@JsonSubTypes.Type(value = ExtValue.class, name = "v"))
    interface ExtBase { }

    static class ExtValue implements ExtBase {
        public int x;
    }

    static class ExternalIdInner extends AnyInner {
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY,
                property = "kind")
        public ExtBase value;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    // [databind#1811]
    @Test
    public void testUnwrappedWithAnySetter() throws Exception
    {
        String json = "{\"id\":1,\"name\":\"aaa\",\"age\":12}";
        Outer outer = MAPPER.readValue(json, Outer.class);

        // "id" goes to Outer.id
        assertEquals(Long.valueOf(1), outer.id);

        // "name" should ONLY go to the unwrapped Inner, not also to the any-setter map
        assertNotNull(outer.inner);
        assertEquals("aaa", outer.inner.name);

        // "age" is truly unknown, so it should go to the any-setter map
        assertEquals(12, outer.extra.get("age"));

        // Key assertion: "name" must NOT appear in the any-setter map
        // This was the bug in [databind#1811]: "name" was deserialized twice
        assertFalse(outer.extra.containsKey("name"),
                "Property 'name' handled by @JsonUnwrapped should not also appear in @JsonAnySetter map, but extra=" + outer.extra);
        assertEquals(1, outer.extra.size(), "Only 'age' should be in extra map, but got: " + outer.extra);
    }

    /*
    /**********************************************************************
    /* Test methods, prefix/suffix with any-setter of unwrapped bean [databind#6689]
    /**********************************************************************
     */

    @Test
    void anySetterPrefixRoundTrip() throws Exception
    {
        // Only names of the unwrapped bean itself change; key may contain prefix too
        final String json = """
                {"a-age":64,"a-a-x":1,"a-sub":{"a-y":2}}""";
        PrefixOuter<AnyInner> result = MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals(Map.of("age", 64, "a-x", 1, "sub", Map.of("a-y", 2)), result.inner.props);
        assertEquals(json, MAPPER.writeValueAsString(result));
    }

    @Test
    void anySetterSuffix() throws Exception
    {
        SuffixOuter result = MAPPER.readValue("""
                {"age-z":64,"other":1}""", SuffixOuter.class);
        assertEquals(Map.of("age", 64), result.inner.props);
    }

    @Test
    void anySettersOfSiblings() throws Exception
    {
        TwoInners result = MAPPER.readValue("""
                {"a-p":1,"b-q":2}""", TwoInners.class);
        assertEquals(Map.of("p", 1), result.a.props);
        assertEquals(Map.of("q", 2), result.b.props);
    }

    @Test
    void anySetterNestedPrefixes() throws Exception
    {
        PrefixOuter<TwoInners> result = MAPPER.readValue("""
                {"a-b-age":64}""", new TypeReference<>() { });
        assertEquals(Map.of(), result.inner.a.props);
        assertEquals(Map.of("age", 64), result.inner.b.props);
    }

    // Same type with prefix, and as root value: must not affect each other
    @Test
    void anySetterWithAndWithoutPrefix() throws Exception
    {
        ObjectMapper mapper = newJsonMapper();
        assertEquals(Map.of("a-x", 1),
                mapper.readValue("{\"a-x\":1}", AnyInner.class).props);
        PrefixOuter<AnyInner> result = mapper.readValue("{\"a-x\":1}", new TypeReference<>() { });
        assertEquals(Map.of("x", 1), result.inner.props);
        assertEquals(Map.of("a-x", 1),
                mapper.readValue("{\"a-x\":1}", AnyInner.class).props);
    }

    private final static String PREFIX_AND_OTHER_JSON = """
            {"a-p":1,"zzz":2}""";

    @Test
    void anySetterOfEnclosingGetsOthers() throws Exception
    {
        PrefixOuterWithAny<AnyInner> result = MAPPER.readValue(PREFIX_AND_OTHER_JSON, new TypeReference<>() { });
        assertEquals(Map.of("p", 1), result.inner.props);
        assertEquals(Map.of("zzz", 2), result.own);

        PrefixOuterWithAny<Optional<AnyInner>> opt = MAPPER.readValue(PREFIX_AND_OTHER_JSON, new TypeReference<>() { });
        assertEquals(Map.of("p", 1), opt.inner.get().props);
        assertEquals(Map.of("zzz", 2), opt.own);

        ConvertingOuterWithAny conv = MAPPER.readValue(PREFIX_AND_OTHER_JSON, ConvertingOuterWithAny.class);
        assertEquals(Map.of("p", 1), conv.inner.props);
        assertEquals(Map.of("zzz", 2), conv.own);
    }

    @Test
    void anySetterVariants() throws Exception
    {
        PrefixOuterWithAny<AnyFieldInner> field = MAPPER.readValue(PREFIX_AND_OTHER_JSON, new TypeReference<>() { });
        assertEquals(Map.of("p", 1), field.inner.props);
        assertEquals(Map.of("zzz", 2), field.own);

        PrefixOuterWithAny<NodeFieldInner> node = MAPPER.readValue(PREFIX_AND_OTHER_JSON, new TypeReference<>() { });
        assertEquals("""
                {"p":1}""", node.inner.props.toString());
        assertEquals(Map.of("zzz", 2), node.own);

        PrefixOuterWithAny<BuilderInner> builder = MAPPER.readValue(PREFIX_AND_OTHER_JSON, new TypeReference<>() { });
        assertEquals(Map.of("p", 1), builder.inner.props());
        assertEquals(Map.of("zzz", 2), builder.own);

        PrefixOuterWithAny<AnyException> exc = MAPPER.readValue(PREFIX_AND_OTHER_JSON, new TypeReference<>() { });
        assertEquals(Map.of("p", 1), exc.inner.props);
        assertEquals(Map.of("zzz", 2), exc.own);
    }

    @Test
    void anySetterWithCreator() throws Exception
    {
        final String json = """
                {"a-p":1,"a-id":"i","zzz":2}""";
        PrefixOuterWithAny<CreatorInner> result = MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals(new CreatorInner("i", Map.of("p", 1)), result.inner);
        assertEquals(Map.of("zzz", 2), result.own);

        PrefixOuterWithAny<CreatorAndMethodInner> result2 = MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals("i", result2.inner.id);
        assertEquals(Map.of("p", 1), result2.inner.props);
        assertEquals(Map.of("zzz", 2), result2.own);
    }

    // Aliases have no prefix, but still belong to the unwrapped bean
    @Test
    void aliasWithPrefixedAnySetter() throws Exception
    {
        final String json = """
                {"nick":"Ace","a-p":1,"zzz":2}""";
        PrefixOuter<AliasInner> noAny = MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals("Ace", noAny.inner.nickname);
        assertEquals(Map.of("p", 1), noAny.inner.props);

        PrefixOuterWithAny<AliasInner> result = MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals("Ace", result.inner.nickname);
        assertEquals(Map.of("p", 1), result.inner.props);
        assertEquals(Map.of("zzz", 2), result.own);

        OuterWithBuilder built = MAPPER.readValue(json, OuterWithBuilder.class);
        assertEquals("Ace", built.inner().nickname);
        assertEquals(Map.of("p", 1), built.inner().props);
        assertEquals(Map.of("zzz", 2), built.own());
    }

    @Test
    void ignoralsWithPrefixedAnySetter() throws Exception
    {
        final String json = """
                {"a-ok":1,"a-secret":2}""";
        for (ObjectMapper mapper : new ObjectMapper[] { MAPPER,
                jsonMapperBuilder().enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES).build() }) {
            PrefixOuter<IgnoringInner> ign = mapper.readValue(json, new TypeReference<>() { });
            assertEquals(Map.of("ok", 1), ign.inner.props);
            PrefixOuter<IncludingInner> incl = mapper.readValue(json, new TypeReference<>() { });
            assertEquals(Map.of("ok", 1), incl.inner.props);
        }
    }

    // Prefix is not (yet) applied to polymorphic values: nothing must get lost
    @Test
    void polymorphicWithPrefixUnchanged() throws Exception
    {
        PrefixOuterWithAny<PolyInner> result = MAPPER.readValue("""
                {"kind":"impl","x":3,"a-p":1,"zzz":2}""", new TypeReference<>() { });
        assertEquals(3, assertInstanceOf(PolyInnerImpl.class, result.inner).x);
        assertEquals(Map.of("a-p", 1, "zzz", 2), result.inner.props);
        assertEquals(Map.of(), result.own);
    }

    @Test
    void anySetterOfEnclosingAsCreatorParameter() throws Exception
    {
        assertCreatorOuter(PREFIX_AND_OTHER_JSON, Map.of("p", 1), Map.of("zzz", 2));
        assertCreatorOuter("""
                {"zzz":2,"a-p":1,"yyy":[3]}""", Map.of("p", 1), Map.of("zzz", 2, "yyy", List.of(3)));
        assertCreatorOuter("""
                {"a-p":1}""", Map.of("p", 1), Map.of());

        CreatorOuterWithAnyField field = MAPPER.readValue(PREFIX_AND_OTHER_JSON, CreatorOuterWithAnyField.class);
        assertEquals(Map.of("p", 1), field.inner.props);
        assertEquals(Map.of("zzz", 2), field.own);
    }

    private void assertCreatorOuter(String json, Map<String, Object> expInner,
            Map<String, Object> expOwn) throws Exception
    {
        CreatorOuterWithAny result = MAPPER.readValue(json, CreatorOuterWithAny.class);
        assertEquals(expInner, result.inner().props);
        assertEquals(expOwn, result.own());
    }

    // Names without prefix are unknown, if enclosing bean has no any-setter
    @Test
    void unknownWithPrefixedAnySetter() throws Exception
    {
        ObjectReader failing = MAPPER.reader()
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        ObjectReader lenient = MAPPER.reader()
                .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        final TypeReference<PrefixOuter<AnyInner>> type = new TypeReference<>() { };

        UnrecognizedPropertyException e = assertThrows(UnrecognizedPropertyException.class,
                () -> failing.forType(type).readValue(PREFIX_AND_OTHER_JSON));
        assertEquals("zzz", e.getPropertyName());
        e = assertThrows(UnrecognizedPropertyException.class,
                () -> failing.forType(CreatorOuter.class).readValue(PREFIX_AND_OTHER_JSON));
        assertEquals("zzz", e.getPropertyName());

        PrefixOuter<AnyInner> result = lenient.forType(type).readValue(PREFIX_AND_OTHER_JSON);
        assertEquals(Map.of("p", 1), result.inner.props);
        CreatorOuter result2 = lenient.forType(CreatorOuter.class).readValue(PREFIX_AND_OTHER_JSON);
        assertEquals(Map.of("p", 1), result2.inner().props);
    }

    // Properties with external type id have no prefix, but belong to the unwrapped bean
    @Test
    void externalTypeIdWithPrefixedAnySetter() throws Exception
    {
        final String json = """
                {"kind":"v","value":{"x":3},"a-p":1}""";
        PrefixOuter<ExternalIdInner> noAny = MAPPER.readerFor(new TypeReference<PrefixOuter<ExternalIdInner>>() { })
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .readValue(json);
        assertEquals(3, assertInstanceOf(ExtValue.class, noAny.inner.value).x);
        assertEquals(Map.of("p", 1), noAny.inner.props);

        PrefixOuterWithAny<ExternalIdInner> result = MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals(3, assertInstanceOf(ExtValue.class, result.inner.value).x);
        assertEquals(Map.of("p", 1), result.inner.props);
        assertEquals(Map.of(), result.own);
    }

    // Same for standard properties of `Throwable`
    @Test
    void throwableWithPrefixedAnySetter() throws Exception
    {
        final String json = """
                {"message":"m","localizedMessage":"m","suppressed":[],"a-p":1}""";
        PrefixOuter<AnyException> noAny = MAPPER.readerFor(new TypeReference<PrefixOuter<AnyException>>() { })
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .readValue(json);
        assertEquals("m", noAny.inner.getMessage());
        assertEquals(Map.of("p", 1), noAny.inner.props);

        PrefixOuterWithAny<AnyException> result = MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals("m", result.inner.getMessage());
        assertEquals(Map.of("p", 1), result.inner.props);
        assertEquals(Map.of(), result.own);
    }
}
