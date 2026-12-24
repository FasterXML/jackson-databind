package tools.jackson.databind.struct;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.type.TypeReference;

import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;
import tools.jackson.databind.deser.ValueDeserializerModifier;
import tools.jackson.databind.deser.std.DelegatingDeserializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.util.StdConverter;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for combining {@code @JsonUnwrapped} and {@code @JsonAnySetter}: unwrapped
 * properties should not be deserialized twice, once into the unwrapped POJO and again
 * into the any-setter map ([databind#1811]); and prefix/suffix must be removed from
 * any-setter keys of the unwrapped bean ([databind#6689]).
 *<p>
 * Known gaps (polymorphic values, reading of nested unwrapped values) are covered by
 * {@code UnwrappedPolymorphicPrefix6689Test} and {@code UnwrappedNestedPrefix6689Test}
 * under {@code tofix}.
 */
public class UnwrappedWithAnySetterTest extends DatabindTestUtil
{
    // [databind#1811]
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

    static class AnyBean {
        protected Map<String, Object> extra = new LinkedHashMap<>();

        @JsonAnyGetter
        public Map<String, Object> getExtra() { return extra; }

        @JsonAnySetter
        public void setExtra(String key, Object value) { extra.put(key, value); }
    }

    @JsonPropertyOrder({ "name" })
    static class PrefixOuter {
        public String name = "aaa";

        @JsonUnwrapped(prefix = "a-")
        public AnyBean inner = new AnyBean();
    }

    @JsonPropertyOrder({ "name" })
    static class SuffixOuter {
        public String name = "aaa";

        @JsonUnwrapped(suffix = "-z")
        public AnyBean inner = new AnyBean();
    }

    @JsonPropertyOrder({ "name" })
    static class PrefixAndSuffixOuter {
        public String name = "aaa";

        @JsonUnwrapped(prefix = "a-", suffix = "-z")
        public AnyBean inner = new AnyBean();
    }

    @JsonPropertyOrder({ "name" })
    static class NoPrefixOuter {
        public String name = "aaa";

        @JsonUnwrapped
        public AnyBean inner = new AnyBean();
    }

    static class OuterWithoutAnySetter<T> {
        @JsonUnwrapped(prefix = "a-")
        public T inner;
    }

    static class OuterWithOwnAnySetter<T> {
        @JsonUnwrapped(prefix = "a-")
        public T inner;

        @JsonAnySetter
        public Map<String, Object> outerExtra = new LinkedHashMap<>();
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    private final ObjectMapper STRICT_MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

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
    /* Test methods: prefix/suffix round-tripping
    /**********************************************************************
     */

    @Test
    public void prefixRoundTrip() throws Exception
    {
        PrefixOuter input = new PrefixOuter();
        input.inner.setExtra("age", 64);

        String json = MAPPER.writeValueAsString(input);
        assertEquals("""
                {"name":"aaa","a-age":64}""", json);

        PrefixOuter result = MAPPER.readValue(json, PrefixOuter.class);
        assertEquals("aaa", result.name);
        assertEquals(Map.of("age", 64), result.inner.extra);
    }

    @Test
    public void suffixRoundTrip() throws Exception
    {
        SuffixOuter input = new SuffixOuter();
        input.inner.setExtra("age", 64);

        String json = MAPPER.writeValueAsString(input);
        assertEquals("""
                {"name":"aaa","age-z":64}""", json);

        SuffixOuter result = MAPPER.readValue(json, SuffixOuter.class);
        assertEquals(Map.of("age", 64), result.inner.extra);
    }

    @Test
    public void prefixAndSuffixRoundTrip() throws Exception
    {
        PrefixAndSuffixOuter input = new PrefixAndSuffixOuter();
        input.inner.setExtra("age", 64);

        String json = MAPPER.writeValueAsString(input);
        assertEquals("""
                {"name":"aaa","a-age-z":64}""", json);

        PrefixAndSuffixOuter result = MAPPER.readValue(json, PrefixAndSuffixOuter.class);
        assertEquals(Map.of("age", 64), result.inner.extra);
    }

    // Key that already starts with the prefix: transform is applied blindly on write,
    // and (symmetrically) reversed exactly once on read
    @Test
    public void keyAlreadyContainingPrefixRoundTrips() throws Exception
    {
        PrefixOuter input = new PrefixOuter();
        input.inner.setExtra("a-age", 64);

        String json = MAPPER.writeValueAsString(input);
        assertEquals("""
                {"name":"aaa","a-a-age":64}""", json);

        PrefixOuter result = MAPPER.readValue(json, PrefixOuter.class);
        assertEquals(Map.of("a-age", 64), result.inner.extra);
    }

    /*
    /**********************************************************************
    /* Test methods: alternate any-setter shapes
    /**********************************************************************
     */

    static class FieldAnyBean {
        @JsonAnySetter
        public Map<String, Object> extra = new LinkedHashMap<>();
    }

    @Test
    public void anySetterOnField() throws Exception
    {
        OuterWithoutAnySetter<FieldAnyBean> result = MAPPER.readValue("""
                {"a-age":64}""", new TypeReference<>() { });
        assertEquals(Map.of("age", 64), result.inner.extra);
    }

    static class NodeAnySetterBean {
        @JsonAnySetter
        public ObjectNode extra;
    }

    @Test
    public void objectNodeAnySetterOnField() throws Exception
    {
        OuterWithOwnAnySetter<NodeAnySetterBean> result = MAPPER.readValue("""
                {"a-age":64,"a-sub":{"a-x":1},"zz":3}""", new TypeReference<>() { });
        assertEquals("""
                {"age":64,"sub":{"a-x":1}}""", result.inner.extra.toString());
        assertEquals(Map.of("zz", 3), result.outerExtra);
    }

    record CreatorParamAnyBean(String id, @JsonAnySetter Map<String, Object> extra) { }

    @Test
    public void anySetterOnCreatorParameter() throws Exception
    {
        OuterWithOwnAnySetter<CreatorParamAnyBean> result = MAPPER.readValue("""
                {"a-age":64,"a-id":"i1","zz":3}""", new TypeReference<>() { });
        assertEquals("i1", result.inner.id());
        assertEquals(Map.of("age", 64), result.inner.extra());
        assertEquals(Map.of("zz", 3), result.outerExtra);
    }

    /*
    /**********************************************************************
    /* Test methods: interaction with other databind features
    /**********************************************************************
     */

    static class CreatorAnyBean {
        public final String id;
        public Map<String, Object> extra = new LinkedHashMap<>();

        @JsonCreator
        public CreatorAnyBean(@JsonProperty("id") String id) { this.id = id; }

        @JsonAnyGetter
        public Map<String, Object> getExtra() { return extra; }

        @JsonAnySetter
        public void setExtra(String key, Object value) { extra.put(key, value); }
    }

    // Property-based creator on the unwrapped bean: any-setter keys go through
    // a different code path (`_deserializeUsingPropertyBased`)
    @Test
    public void creatorBackedInnerWithAnySetter() throws Exception
    {
        OuterWithoutAnySetter<CreatorAnyBean> result = MAPPER.readValue("""
                {"a-id":"i1","a-age":64}""", new TypeReference<>() { });
        assertEquals("i1", result.inner.id);
        assertEquals(Map.of("age", 64), result.inner.extra);
    }

    @JsonIdentityInfo(generator = ObjectIdGenerators.IntSequenceGenerator.class, property = "@id")
    static class ObjectIdOuter {
        public String name;

        @JsonUnwrapped(prefix = "a-")
        public AnyBean inner;
    }

    @Test
    public void objectIdOuterWithPrefixedAnySetter() throws Exception
    {
        ObjectIdOuter result = MAPPER.readValue("""
                {"@id":1,"name":"n","a-age":64}""", ObjectIdOuter.class);
        assertEquals(Map.of("age", 64), result.inner.extra);
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
    @JsonSubTypes({ @JsonSubTypes.Type(value = PolySubOuter.class, name = "sub") })
    @JsonPropertyOrder({ "name", "v" })
    static abstract class PolyBaseOuter {
        public String name;

        @JsonUnwrapped(prefix = "a-")
        public AnyBean inner;
    }

    static class PolySubOuter extends PolyBaseOuter {
        public int v;
    }

    @Test
    public void polymorphicOuterWithPrefixedAny() throws Exception
    {
        PolyBaseOuter result = MAPPER.readValue("""
                {"type":"sub","name":"n","v":3,"a-age":64}""", PolyBaseOuter.class);
        assertEquals(Map.of("age", 64), result.inner.extra);

        assertEquals("""
                {"type":"sub","name":"n","v":3,"a-age":64}""",
                MAPPER.writeValueAsString(result));
    }

    /*
    /**********************************************************************
    /* Test methods: deserializer caching
    /**********************************************************************
     */

    @JsonPropertyOrder({ "name" })
    static class OtherPrefixOuter {
        public String name = "aaa";

        @JsonUnwrapped(prefix = "b-")
        public AnyBean inner = new AnyBean();
    }

    // Same unwrapped type used with different prefixes (and standalone) must not
    // share/poison cached deserializers
    @Test
    public void sameInnerTypeWithDifferentPrefixes() throws Exception
    {
        assertEquals(Map.of("age", 64),
                MAPPER.readValue("""
                        {"name":"aaa","a-age":64}""", PrefixOuter.class).inner.extra);
        assertEquals(Map.of("age", 64),
                MAPPER.readValue("""
                        {"name":"aaa","b-age":64}""", OtherPrefixOuter.class).inner.extra);
        assertEquals(Map.of("age", 64),
                MAPPER.readValue("""
                        {"name":"aaa","age":64}""", NoPrefixOuter.class).inner.extra);
        // Standalone (non-unwrapped) use of the same type must be untouched
        assertEquals(Map.of("a-age", 64),
                MAPPER.readValue("""
                        {"a-age":64}""", AnyBean.class).extra);
    }

    @JsonPropertyOrder({ "name" })
    static class TwoUnwrappedOuter {
        public String name = "x";

        @JsonUnwrapped(prefix = "a-")
        public AnyBean a = new AnyBean();

        @JsonUnwrapped(prefix = "b-")
        public AnyBean b = new AnyBean();
    }

    // Two unwrapped beans of same type, each with its own prefix: each any-setter must
    // only get names with that prefix
    @Test
    public void twoPrefixedUnwrappedBeansRoundTrip() throws Exception
    {
        TwoUnwrappedOuter input = new TwoUnwrappedOuter();
        input.a.setExtra("p", 1);
        input.b.setExtra("q", 2);

        String json = MAPPER.writeValueAsString(input);
        assertEquals("""
                {"name":"x","a-p":1,"b-q":2}""", json);

        TwoUnwrappedOuter result = MAPPER.readValue(json, TwoUnwrappedOuter.class);
        assertEquals(Map.of("p", 1), result.a.extra);
        assertEquals(Map.of("q", 2), result.b.extra);
    }

    /*
    /**********************************************************************
    /* Test methods: builder-based unwrapped bean, any-setter of outer bean
    /**********************************************************************
     */

    @JsonDeserialize(builder = BuilderAnyBean.Builder.class)
    static class BuilderAnyBean {
        public final String id;
        public final Map<String, Object> extra;

        BuilderAnyBean(String id, Map<String, Object> extra) {
            this.id = id;
            this.extra = extra;
        }

        @JsonPOJOBuilder(withPrefix = "")
        static class Builder {
            String id;
            Map<String, Object> extra = new LinkedHashMap<>();

            public Builder id(String id) {
                this.id = id;
                return this;
            }

            @JsonAnySetter
            public void any(String key, Object value) { extra.put(key, value); }

            public BuilderAnyBean build() { return new BuilderAnyBean(id, extra); }
        }
    }

    // Builder-based unwrapped bean: `BuilderBasedDeserializer` has to retain the
    // `NameTransformer` too, so that the prefix is stripped off any-setter keys
    @Test
    public void builderBasedInnerStripsPrefix() throws Exception
    {
        OuterWithoutAnySetter<BuilderAnyBean> result = MAPPER.readValue("""
                {"a-id":"i1","a-age":64}""", new TypeReference<>() { });
        assertEquals("i1", result.inner.id);
        assertEquals(Map.of("age", 64), result.inner.extra);
    }

    // A property matching no unwrapped bean's prefix falls back to the *outer* bean's
    // any-setter. An unwrapped bean with an any-setter otherwise claims every unknown
    // property (`UnwrappedPropertyHandler`), which would starve the outer one.
    @Test
    public void nonMatchingNameFallsBackToOuterAnySetter() throws Exception
    {
        OuterWithOwnAnySetter<AnyBean> result = MAPPER.readValue("""
                {"a-age":64,"zz":3}""", new TypeReference<>() { });
        assertEquals(Map.of("age", 64), result.inner.extra);
        assertEquals(Map.of("zz", 3), result.outerExtra);
    }

    // With prefix it is possible to tell whether there is any content for unwrapped
    // bean, even if it has any-setter
    @Test
    public void nullForEmptyUnwrappedWithPrefixedAnySetter() throws Exception
    {
        ObjectReader r = MAPPER.readerFor(new TypeReference<OuterWithOwnAnySetter<AnyBean>>() { })
                .with(DeserializationFeature.USE_NULL_FOR_EMPTY_UNWRAPPED);
        OuterWithOwnAnySetter<AnyBean> result = r.readValue("""
                {"zz":3}""");
        assertNull(result.inner);
        assertEquals(Map.of("zz", 3), result.outerExtra);

        result = r.readValue("""
                {"a-age":64}""");
        assertEquals(Map.of("age", 64), result.inner.extra);
    }

    // Same, but with unwrapped value within reference type
    @Test
    public void nonMatchingNameFallsBackToOuterAnySetterWithOptional() throws Exception
    {
        OuterWithOwnAnySetter<Optional<AnyBean>> result = MAPPER.readValue("""
                {"a-age":64,"zz":3}""", new TypeReference<>() { });
        assertEquals(Map.of("age", 64), result.inner.get().extra);
        assertEquals(Map.of("zz", 3), result.outerExtra);
    }

    static class DelegatingAnyBeanDeserializer extends DelegatingDeserializer
    {
        public DelegatingAnyBeanDeserializer(ValueDeserializer<?> d) { super(d); }

        @Override
        protected ValueDeserializer<?> newDelegatingInstance(ValueDeserializer<?> d) {
            return new DelegatingAnyBeanDeserializer(d);
        }
    }

    // Same, but with delegating deserializer
    @Test
    public void nonMatchingNameFallsBackToOuterAnySetterWithDelegating() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .addModule(new SimpleModule().setDeserializerModifier(new ValueDeserializerModifier() {
                    @Override
                    public ValueDeserializer<?> modifyDeserializer(DeserializationConfig config,
                            BeanDescription.Supplier beanDescRef, ValueDeserializer<?> deser) {
                        Class<?> raw = beanDescRef.getBeanClass();
                        return (raw == AnyBean.class)
                                ? new DelegatingAnyBeanDeserializer(deser) : deser;
                    }
                }))
                .build();
        OuterWithOwnAnySetter<AnyBean> result = mapper.readValue("""
                {"a-age":64,"zz":3}""", new TypeReference<>() { });
        assertEquals(Map.of("age", 64), result.inner.extra);
        assertEquals(Map.of("zz", 3), result.outerExtra);
    }

    @SuppressWarnings("serial")
    static class AnyException extends RuntimeException {
        @JsonAnySetter
        public Map<String, Object> extra = new LinkedHashMap<>();
    }

    // Same, but with `Throwable` (which has its own deserializer)
    @Test
    public void nonMatchingNameFallsBackToOuterAnySetterWithThrowable() throws Exception
    {
        OuterWithOwnAnySetter<AnyException> result = MAPPER.readValue("""
                {"a-age":64,"zz":3}""", new TypeReference<>() { });
        assertEquals(Map.of("age", 64), result.inner.extra);
        assertEquals(Map.of("zz", 3), result.outerExtra);
    }

    @JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator.class, property = "id")
    static class IdBean {
        public int id;
    }

    static class IdAnyBean {
        @JsonAnySetter
        public Map<String, IdBean> extra = new LinkedHashMap<>();
    }

    // Forward reference is added once resolved: key must not have prefix either
    @Test
    public void forwardReferenceInPrefixedAnySetter() throws Exception
    {
        OuterWithoutAnySetter<IdAnyBean> result = MAPPER.readValue("""
                {"a-first":7,"a-second":{"id":7}}""", new TypeReference<>() { });
        assertEquals(Set.of("first", "second"), result.inner.extra.keySet());
        assertSame(result.inner.extra.get("second"), result.inner.extra.get("first"));
    }

    static class AliasAnyBean {
        @JsonAlias("nick")
        public String nickname;

        @JsonAnySetter
        public Map<String, Object> extra = new LinkedHashMap<>();
    }

    static class PlainMid {
        public String mid;

        @JsonUnwrapped
        public AliasAnyBean inner;
    }

    static class PlainOuter {
        @JsonUnwrapped
        public PlainMid mid;
    }

    // But without prefix it is not possible to tell: regardless of nesting
    @Test
    public void noNullForEmptyUnwrappedWithNestedAnySetter() throws Exception
    {
        PlainOuter result = MAPPER.readerFor(PlainOuter.class)
                .with(DeserializationFeature.USE_NULL_FOR_EMPTY_UNWRAPPED)
                .readValue("""
                        {"mid":"m"}""");
        assertEquals("m", result.mid.mid);
        assertNotNull(result.mid.inner);
    }

    // Aliases do not get prefix, so they need to be routed to the unwrapped bean
    // separately from names its any-setter accepts
    @Test
    public void aliasOfPrefixedBeanWithAnySetter() throws Exception
    {
        OuterWithOwnAnySetter<AliasAnyBean> result = STRICT_MAPPER.readValue("""
                {"nick":"Ace","a-age":64,"zz":3}""", new TypeReference<>() { });
        assertEquals("Ace", result.inner.nickname);
        assertEquals(Map.of("age", 64), result.inner.extra);
        assertEquals(Map.of("zz", 3), result.outerExtra);

        // and must not be considered unknown either
        OuterWithoutAnySetter<AliasAnyBean> result2 = STRICT_MAPPER.readValue("""
                {"nick":"Ace"}""", new TypeReference<>() { });
        assertEquals("Ace", result2.inner.nickname);
    }

    /*
    /**********************************************************************
    /* Test methods: names without prefix that unwrapped bean still expects
    /**********************************************************************
     */

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes(@JsonSubTypes.Type(value = Fish.class, name = "fish"))
    static class Swimmer {
        @JsonAnySetter
        public Map<String, Object> extra = new LinkedHashMap<>();
    }

    static class Fish extends Swimmer {
        public int fins;
    }

    // Prefix is not (yet) applied to subtypes: need to get properties without it
    @Test
    public void polymorphicSubtypeProperties() throws Exception
    {
        final String json = """
                {"kind":"fish","fins":2}""";
        OuterWithoutAnySetter<Swimmer> result = STRICT_MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals(2, ((Fish) result.inner).fins);

        OuterWithOwnAnySetter<Swimmer> result2 = STRICT_MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals(2, ((Fish) result2.inner).fins);
    }

    static class AliasMid extends AnyBean {
        @JsonUnwrapped(prefix = "b-")
        public AliasAnyBean nested;
    }

    @Test
    public void aliasOfNestedBeanWithAnySetter() throws Exception
    {
        final String json = """
                {"nick":"Ace","a-b-age":64}""";
        OuterWithoutAnySetter<AliasMid> result = STRICT_MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals("Ace", result.inner.nested.nickname);
        assertEquals(Map.of("age", 64), result.inner.nested.extra);

        OuterWithOwnAnySetter<AliasMid> result2 = STRICT_MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals("Ace", result2.inner.nested.nickname);
    }

    @SuppressWarnings("serial")
    static class MessageException extends RuntimeException {
        @JsonAnySetter
        public Map<String, Object> extra = new LinkedHashMap<>();

        public MessageException(String msg) { super(msg); }
    }

    @Test
    public void messageOfThrowableWithAnySetter() throws Exception
    {
        final String json = """
                {"message":"boom","a-age":64}""";
        OuterWithoutAnySetter<MessageException> result = STRICT_MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals("boom", result.inner.getMessage());
        assertEquals(Map.of("age", 64), result.inner.extra);

        OuterWithOwnAnySetter<MessageException> result2 = STRICT_MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals("boom", result2.inner.getMessage());
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "@type")
    @JsonSubTypes({ @JsonSubTypes.Type(value = Dog.class, name = "dog") })
    static abstract class Animal {
        public String name = "rex";
    }

    static class Dog extends Animal { }

    static class ExternalIdAnyBean extends AnyBean {
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY,
                property = "petType")
        @JsonSubTypes(@JsonSubTypes.Type(value = Dog.class, name = "dog"))
        public Object pet;
    }

    @Test
    public void externalTypeIdWithAnySetter() throws Exception
    {
        final String json = """
                {"petType":"dog","pet":{"name":"rex"},"a-age":64}""";
        OuterWithoutAnySetter<ExternalIdAnyBean> result = STRICT_MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals(Dog.class, result.inner.pet.getClass());
        assertEquals(Map.of("age", 64), result.inner.extra);

        OuterWithOwnAnySetter<ExternalIdAnyBean> result2 = STRICT_MAPPER.readValue(json, new TypeReference<>() { });
        assertEquals(Dog.class, result2.inner.pet.getClass());
    }

    static class AnyBeanConverter extends StdConverter<AnyBean, AnyBean> {
        @Override
        public AnyBean convert(AnyBean value) { return value; }
    }

    static class ConvertingOuterWithOwnAnySetter {
        @JsonUnwrapped(prefix = "a-")
        @JsonDeserialize(converter = AnyBeanConverter.class)
        public AnyBean inner;

        @JsonAnySetter
        public Map<String, Object> outerExtra = new LinkedHashMap<>();
    }

    @Test
    public void nonMatchingNameFallsBackToOuterAnySetterWithConverter() throws Exception
    {
        ConvertingOuterWithOwnAnySetter result = MAPPER.readValue("""
                {"a-age":64,"zz":3}""", ConvertingOuterWithOwnAnySetter.class);
        assertEquals(Map.of("age", 64), result.inner.extra);
        assertEquals(Map.of("zz", 3), result.outerExtra);
    }

    static class AliasAnyBeanConverter extends StdConverter<AliasAnyBean, AliasAnyBean> {
        @Override
        public AliasAnyBean convert(AliasAnyBean value) { return value; }
    }

    static class ConvertingAliasOuterWithOwnAnySetter {
        @JsonUnwrapped(prefix = "a-")
        @JsonDeserialize(converter = AliasAnyBeanConverter.class)
        public AliasAnyBean inner;

        @JsonAnySetter
        public Map<String, Object> outerExtra = new LinkedHashMap<>();
    }

    // Aliases do not get prefix: need to be passed to converted value too
    @Test
    public void aliasOfPrefixedBeanWithAnySetterAndConverter() throws Exception
    {
        ConvertingAliasOuterWithOwnAnySetter result = MAPPER.readValue("""
                {"nick":"Ace","a-age":64,"zz":3}""", ConvertingAliasOuterWithOwnAnySetter.class);
        assertEquals("Ace", result.inner.nickname);
        assertEquals(Map.of("age", 64), result.inner.extra);
        assertEquals(Map.of("zz", 3), result.outerExtra);
    }

    @JsonIgnoreProperties("secret")
    static class IgnoringAnyBean extends AnyBean {
        public int id;

        @JsonIgnore
        public int hidden;
    }

    @JsonIncludeProperties({ "id", "ok" })
    static class IncludingAnyBean extends AnyBean {
        public int id;
    }

    // Names to ignore/include are without prefix, same as keys
    @Test
    public void ignoredNamesNotPassedToPrefixedAnySetter() throws Exception
    {
        OuterWithoutAnySetter<IgnoringAnyBean> result = MAPPER.readValue("""
                {"a-id":1,"a-secret":2,"a-hidden":3,"a-ok":4}""", new TypeReference<>() { });
        assertEquals(1, result.inner.id);
        assertEquals(Map.of("ok", 4), result.inner.extra);

        OuterWithoutAnySetter<IncludingAnyBean> result2 = MAPPER.readValue("""
                {"a-id":1,"a-secret":2,"a-ok":4}""", new TypeReference<>() { });
        assertEquals(1, result2.inner.id);
        assertEquals(Map.of("ok", 4), result2.inner.extra);
    }

    // Same, but with names matched case-insensitively
    @Test
    public void ignoredNamesNotPassedToPrefixedAnySetterCaseInsensitive() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
                .build();
        OuterWithoutAnySetter<IgnoringAnyBean> result = mapper.readValue("""
                {"a-id":1,"a-SECRET":2,"a-Hidden":3,"a-ok":4}""", new TypeReference<>() { });
        assertEquals(1, result.inner.id);
        assertEquals(Map.of("ok", 4), result.inner.extra);

        OuterWithoutAnySetter<IncludingAnyBean> result2 = mapper.readValue("""
                {"a-id":1,"a-secret":2,"a-OK":4}""", new TypeReference<>() { });
        assertEquals(1, result2.inner.id);
        assertEquals(Map.of("OK", 4), result2.inner.extra);
    }
}
