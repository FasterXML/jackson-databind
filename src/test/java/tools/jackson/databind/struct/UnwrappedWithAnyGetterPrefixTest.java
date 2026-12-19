package tools.jackson.databind.struct;

import java.io.StringWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.JsonGenerator;
import tools.jackson.core.type.TypeReference;
import tools.jackson.core.util.JsonGeneratorDelegate;

import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.deser.ValueDeserializerModifier;
import tools.jackson.databind.deser.std.DelegatingDeserializer;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.ser.std.SimpleBeanPropertyFilter;
import tools.jackson.databind.ser.std.SimpleFilterProvider;
import tools.jackson.databind.ser.std.StdSerializer;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.util.StdConverter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Coverage for combining {@code @JsonUnwrapped(prefix/suffix)} with
 * {@code @JsonAnyGetter} / {@code @JsonAnySetter} on the unwrapped bean:
 * the name transformation must be applied to any-getter keys on write,
 * and reversed for any-setter keys on read.
 *<p>
 * Known gaps (polymorphic values, reading of nested unwrapped values) are covered by
 * {@code UnwrappedPolymorphicPrefix6689Test} and {@code UnwrappedNestedPrefix6689Test}
 * under {@code tofix}.
 */
public class UnwrappedWithAnyGetterPrefixTest extends DatabindTestUtil
{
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

    // Base type for outer beans that only differ by type of the unwrapped bean
    @JsonPropertyOrder({ "name" })
    static abstract class PrefixedOuter<T> {
        public String name = "aaa";

        @JsonUnwrapped(prefix = "a-")
        public T inner;

        protected PrefixedOuter(T inner) { this.inner = inner; }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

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

    // Plain `@JsonUnwrapped` (NOP transformer) must be left exactly as before
    @Test
    public void noPrefixIsUnchanged() throws Exception
    {
        NoPrefixOuter input = new NoPrefixOuter();
        input.inner.setExtra("age", 64);

        String json = MAPPER.writeValueAsString(input);
        assertEquals("""
                {"name":"aaa","age":64}""", json);

        NoPrefixOuter result = MAPPER.readValue(json, NoPrefixOuter.class);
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

    @Test
    public void emptyAnyGetterMapWritesNothing() throws Exception
    {
        assertEquals("""
                {"name":"aaa"}""", MAPPER.writeValueAsString(new PrefixOuter()));
    }

    /*
    /**********************************************************************
    /* Test methods: transform must not leak into nested values
    /**********************************************************************
     */

    // The prefix applies to the any-getter's own keys only; keys of nested Objects
    // (here: a `Map`-valued entry, and one inside an Array) must be left alone
    @Test
    public void mapValuedEntryDoesNotPrefixNestedKeys() throws Exception
    {
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("x", 1);
        nested.put("y", 2);

        PrefixOuter input = new PrefixOuter();
        input.inner.setExtra("obj", nested);
        input.inner.setExtra("arr", List.of(nested));

        assertEquals("""
                {"name":"aaa","a-obj":{"x":1,"y":2},"a-arr":[{"x":1,"y":2}]}""",
                MAPPER.writeValueAsString(input));
    }

    // Same as above, but with a POJO-valued entry
    @Test
    public void pojoValuedEntryDoesNotPrefixNestedProperties() throws Exception
    {
        PrefixOuter input = new PrefixOuter();
        input.inner.setExtra("pt", new Point(1, 2));

        assertEquals("""
                {"name":"aaa","a-pt":{"x":1,"y":2}}""",
                MAPPER.writeValueAsString(input));
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "@type")
    @JsonSubTypes({ @JsonSubTypes.Type(value = Dog.class, name = "dog") })
    static abstract class Animal {
        public String name = "rex";
    }

    static class Dog extends Animal { }

    static class PolyValueOuter extends PrefixedOuter<PolyValueBean> {
        PolyValueOuter() { super(new PolyValueBean()); }
    }

    static class PolyValueBean {
        public Map<String, Animal> extra = new LinkedHashMap<>();

        @JsonAnyGetter
        public Map<String, Animal> getExtra() { return extra; }
    }

    // Type ids written for values are property names too, and must not be prefixed
    @Test
    public void polymorphicValueTypeIdIsNotPrefixed() throws Exception
    {
        PolyValueOuter input = new PolyValueOuter();
        input.inner.extra.put("pet", new Dog());

        assertEquals("""
                {"name":"aaa","a-pet":{"@type":"dog","name":"rex"}}""",
                MAPPER.writeValueAsString(input));
    }

    /*
    /**********************************************************************
    /* Test methods: alternate any-getter/any-setter shapes
    /**********************************************************************
     */

    static class FieldAnyOuter extends PrefixedOuter<FieldAnyBean> {
        FieldAnyOuter() { super(new FieldAnyBean()); }
    }

    static class FieldAnyBean {
        @JsonAnyGetter
        @JsonAnySetter
        public Map<String, Object> extra = new LinkedHashMap<>();
    }

    @Test
    public void anyGetterAndSetterOnField() throws Exception
    {
        FieldAnyOuter input = new FieldAnyOuter();
        input.inner.extra.put("age", 64);

        String json = MAPPER.writeValueAsString(input);
        assertEquals("""
                {"name":"aaa","a-age":64}""", json);

        FieldAnyOuter result = MAPPER.readValue(json, FieldAnyOuter.class);
        assertEquals(Map.of("age", 64), result.inner.extra);
    }

    static class NodeAnyOuter extends PrefixedOuter<NodeAnyBean> {
        NodeAnyOuter() { super(new NodeAnyBean()); }
    }

    static class NodeAnyBean {
        public ObjectNode node;

        @JsonAnyGetter
        public ObjectNode getNode() { return node; }
    }

    // [databind#3604] `ObjectNode`-valued any-getter: top-level keys get the prefix,
    // but keys _inside_ the values must not
    @Test
    public void objectNodeAnyGetterWithPrefix() throws Exception
    {
        NodeAnyOuter input = new NodeAnyOuter();
        input.inner.node = MAPPER.createObjectNode();
        input.inner.node.put("age", 64);
        input.inner.node.putObject("sub").put("x", 1);

        assertEquals("""
                {"name":"aaa","a-age":64,"a-sub":{"x":1}}""",
                MAPPER.writeValueAsString(input));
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

    static class IgnoringNodeAnyOuter extends PrefixedOuter<IgnoringNodeAnyBean> {
        IgnoringNodeAnyOuter() { super(new IgnoringNodeAnyBean()); }
    }

    static class IgnoringNodeAnyBean {
        public ObjectNode node;

        @JsonAnyGetter
        @JsonIgnoreProperties({ "secret" })
        public ObjectNode getNode() { return node; }
    }

    // [databind#6256] `@JsonIgnoreProperties` on `ObjectNode` any-getter still
    // applies (to un-prefixed entry names) when prefix is added
    @Test
    public void objectNodeAnyGetterWithPrefixHonorsIgnorals() throws Exception
    {
        IgnoringNodeAnyOuter input = new IgnoringNodeAnyOuter();
        input.inner.node = MAPPER.createObjectNode();
        input.inner.node.put("age", 64);
        input.inner.node.put("secret", "x");

        assertEquals("""
                {"name":"aaa","a-age":64}""",
                MAPPER.writeValueAsString(input));
    }

    static class FilteredNodeAnyOuter extends PrefixedOuter<FilteredNodeAnyBean> {
        FilteredNodeAnyOuter() { super(new FilteredNodeAnyBean()); }
    }

    @JsonFilter("nodeFilter")
    static class FilteredNodeAnyBean {
        public ObjectNode node;

        @JsonAnyGetter
        public ObjectNode getNode() { return node; }
    }

    // [databind#6136] `@JsonFilter` sees (un-prefixed) `ObjectNode` any-getter
    // entries, and those it keeps get the prefix
    @Test
    public void objectNodeAnyGetterWithPrefixHonorsFilter() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .filterProvider(new SimpleFilterProvider()
                        .addFilter("nodeFilter", SimpleBeanPropertyFilter.serializeAllExcept("secret")))
                .build();
        FilteredNodeAnyOuter input = new FilteredNodeAnyOuter();
        input.inner.node = mapper.createObjectNode();
        input.inner.node.put("age", 64);
        input.inner.node.put("secret", "x");
        input.inner.node.putObject("sub").put("secret", 1);

        assertEquals("""
                {"name":"aaa","a-age":64,"a-sub":{"secret":1}}""",
                mapper.writeValueAsString(input));
    }

    enum Color { RED, BLUE }

    static class EnumKeyOuter extends PrefixedOuter<EnumKeyBean> {
        EnumKeyOuter() { super(new EnumKeyBean()); }
    }

    static class EnumKeyBean {
        public Map<Color, Object> extra = new LinkedHashMap<>();

        @JsonAnyGetter
        public Map<Color, Object> getExtra() { return extra; }
    }

    @Test
    public void enumKeyedAnyGetterWithPrefix() throws Exception
    {
        EnumKeyOuter input = new EnumKeyOuter();
        input.inner.extra.put(Color.RED, 1);

        assertEquals("""
                {"name":"aaa","a-RED":1}""", MAPPER.writeValueAsString(input));
    }

    static class CustomAnyMapSerializer extends StdSerializer<Map<String, Object>>
    {
        public CustomAnyMapSerializer() { super(Map.class, false); }

        @Override
        public void serialize(Map<String, Object> value, JsonGenerator g, SerializationContext ctxt) {
            for (Map.Entry<String, Object> entry : value.entrySet()) {
                g.writeName(entry.getKey());
                g.writeString(String.valueOf(entry.getValue()));
            }
        }
    }

    static class CustomSerOuter extends PrefixedOuter<CustomSerBean> {
        CustomSerOuter() { super(new CustomSerBean()); }
    }

    static class CustomSerBean {
        public Map<String, Object> extra = new LinkedHashMap<>();

        @JsonAnyGetter
        @JsonSerialize(using = CustomAnyMapSerializer.class)
        public Map<String, Object> getExtra() { return extra; }
    }

    // Any-getter with an explicit (non-`MapSerializer`) serializer must still get keys transformed
    @Test
    public void customAnyGetterSerializerWithPrefix() throws Exception
    {
        CustomSerOuter input = new CustomSerOuter();
        input.inner.extra.put("age", 64);

        assertEquals("""
                {"name":"aaa","a-age":"64"}""", MAPPER.writeValueAsString(input));
    }

    /*
    /**********************************************************************
    /* Test methods: interaction with other databind features
    /**********************************************************************
     */

    static class NonNullAnyBean {
        public int age = 64;

        public Map<String, Object> extra = new LinkedHashMap<>();

        @JsonInclude(content = JsonInclude.Include.NON_NULL)
        @JsonAnyGetter
        public Map<String, Object> getExtra() { return extra; }
    }

    static class NonNullAnyOuter extends PrefixedOuter<NonNullAnyBean> {
        NonNullAnyOuter() { super(new NonNullAnyBean()); }
    }

    // Content inclusion of the any-getter must not be dropped when prefix is applied
    @Test
    public void contentInclusionHonoredWithPrefix() throws Exception
    {
        NonNullAnyOuter input = new NonNullAnyOuter();
        input.inner.extra.put("nickname", "Ace");
        input.inner.extra.put("nullVal", null);

        assertEquals("""
                {"name":"aaa","a-age":64,"a-nickname":"Ace"}""", MAPPER.writeValueAsString(input));
    }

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

    static class CreatorOuter {
        public String name;

        @JsonUnwrapped(prefix = "a-")
        public CreatorAnyBean inner;
    }

    // Property-based creator on the unwrapped bean: any-setter keys go through
    // a different code path (`_deserializeUsingPropertyBased`)
    @Test
    public void creatorBackedInnerWithAnySetter() throws Exception
    {
        CreatorOuter result = MAPPER.readValue("""
                {"name":"x","a-id":"i1","a-age":64}""", CreatorOuter.class);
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

    @JsonPropertyOrder({ "mid" })
    static class NestedMid {
        public String mid = "m";

        @JsonUnwrapped(prefix = "b-")
        public AnyBean inner = new AnyBean();
    }

    @JsonPropertyOrder({ "name" })
    static class NestedOuter {
        public String name = "aaa";

        @JsonUnwrapped(prefix = "a-")
        public NestedMid mid = new NestedMid();
    }

    // Nested `@JsonUnwrapped` prefixes chain on the write side
    @Test
    public void nestedPrefixesChainOnSerialization() throws Exception
    {
        NestedOuter input = new NestedOuter();
        input.mid.inner.setExtra("age", 64);

        assertEquals("""
                {"name":"aaa","a-mid":"m","a-b-age":64}""",
                MAPPER.writeValueAsString(input));
    }

    /*
    /**********************************************************************
    /* Test methods: handler caching
    /**********************************************************************
     */

    @JsonPropertyOrder({ "name" })
    static class OtherPrefixOuter {
        public String name = "aaa";

        @JsonUnwrapped(prefix = "b-")
        public AnyBean inner = new AnyBean();
    }

    // Same unwrapped type used with different prefixes (and standalone) must not
    // share/poison cached (de)serializers
    @Test
    public void sameInnerTypeWithDifferentPrefixes() throws Exception
    {
        PrefixOuter a = new PrefixOuter();
        a.inner.setExtra("age", 64);
        OtherPrefixOuter b = new OtherPrefixOuter();
        b.inner.setExtra("age", 64);
        NoPrefixOuter plain = new NoPrefixOuter();
        plain.inner.setExtra("age", 64);

        assertEquals("""
                {"name":"aaa","a-age":64}""", MAPPER.writeValueAsString(a));
        assertEquals("""
                {"name":"aaa","b-age":64}""", MAPPER.writeValueAsString(b));
        assertEquals("""
                {"name":"aaa","age":64}""", MAPPER.writeValueAsString(plain));
        // and again, to make sure the first result was not cached with the wrong transformer
        assertEquals("""
                {"name":"aaa","a-age":64}""", MAPPER.writeValueAsString(a));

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

    // Two unwrapped beans of same type, each with its own prefix: name of any-getter
    // accessor (same for both) must not be considered a conflict; and each any-setter
    // must only get names with its own prefix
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

    @JsonPropertyOrder({ "extra" })
    static class OuterWithSameNameAsAnyGetter {
        public int extra = 1;

        @JsonUnwrapped
        public AnyBean inner = new AnyBean();
    }

    // Name of any-getter accessor is not included in output so no conflict with
    // regular property of the enclosing bean either
    @Test
    public void anyGetterAccessorNameDoesNotConflictWithOuterProperty() throws Exception
    {
        OuterWithSameNameAsAnyGetter input = new OuterWithSameNameAsAnyGetter();
        input.inner.setExtra("age", 64);

        assertEquals("""
                {"extra":1,"age":64}""", MAPPER.writeValueAsString(input));
    }

    /*
    /**********************************************************************
    /* Test methods: numeric map keys
    /**********************************************************************
     */

    static class IntKeyOuter extends PrefixedOuter<IntKeyBean> {
        IntKeyOuter() { super(new IntKeyBean()); }
    }

    static class IntKeyBean {
        public Map<Integer, Object> extra = new LinkedHashMap<>();

        @JsonAnyGetter
        public Map<Integer, Object> getExtra() { return extra; }
    }

    // `Integer`/`Long` keys are written via `JsonGenerator.writePropertyId(long)`,
    // which needs transforming just like `String`/`Enum` keys do
    @Test
    public void intKeyedAnyGetterAppliesPrefix() throws Exception
    {
        IntKeyOuter input = new IntKeyOuter();
        input.inner.extra.put(3, "x");

        assertEquals("""
                {"name":"aaa","a-3":"x"}""", MAPPER.writeValueAsString(input));
    }

    /*
    /**********************************************************************
    /* Test methods: custom key serializers, generator passed to value serializers
    /**********************************************************************
     */

    static class UpperCaseKeySerializer extends StdSerializer<String>
    {
        public UpperCaseKeySerializer() { super(String.class); }

        @Override
        public void serialize(String value, JsonGenerator g, SerializationContext ctxt) {
            g.writeName(value.toUpperCase(Locale.ROOT));
        }
    }

    static class CustomKeyOuter extends PrefixedOuter<CustomKeyBean> {
        CustomKeyOuter() { super(new CustomKeyBean()); }
    }

    static class CustomKeyBean {
        public Map<String, Object> extra = new LinkedHashMap<>();

        @JsonAnyGetter
        @JsonSerialize(keyUsing = UpperCaseKeySerializer.class)
        public Map<String, Object> getExtra() { return extra; }
    }

    @Test
    public void customKeySerializerWithPrefix() throws Exception
    {
        CustomKeyOuter input = new CustomKeyOuter();
        input.inner.extra.put("age", 64);

        assertEquals("""
                {"name":"aaa","a-AGE":64}""", MAPPER.writeValueAsString(input));
    }

    static class NullKeySerializer extends StdSerializer<Object>
    {
        public NullKeySerializer() { super(Object.class); }

        @Override
        public void serialize(Object value, JsonGenerator g, SerializationContext ctxt) {
            g.writeName("NULL");
        }
    }

    // Serializer for `null` keys is separate from the regular key serializer
    @Test
    public void nullKeyWithPrefix() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .addModule(new SimpleModule().setDefaultNullKeySerializer(new NullKeySerializer()))
                .build();
        PrefixOuter input = new PrefixOuter();
        input.inner.setExtra(null, 1);

        assertEquals("""
                {"name":"aaa","a-NULL":1}""", mapper.writeValueAsString(input));
    }

    // Value that keeps track of the generator it was written with
    @JsonSerialize(using = GeneratorCaptorSerializer.class)
    static class GeneratorCaptor {
        JsonGenerator gen;
    }

    static class GeneratorCaptorSerializer extends StdSerializer<GeneratorCaptor>
    {
        public GeneratorCaptorSerializer() { super(GeneratorCaptor.class); }

        @Override
        public void serialize(GeneratorCaptor value, JsonGenerator g, SerializationContext ctxt) {
            value.gen = g;
            g.writeString("x");
        }

        @Override
        public void serializeWithType(GeneratorCaptor value, JsonGenerator g,
                SerializationContext ctxt, TypeSerializer typeSer) {
            serialize(value, g, ctxt);
        }
    }

    static class StaticValueBean {
        public Map<String, GeneratorCaptor> extra = new LinkedHashMap<>();

        @JsonAnyGetter
        @JsonSerialize(typing = JsonSerialize.Typing.STATIC)
        public Map<String, GeneratorCaptor> getExtra() { return extra; }
    }

    static class TypedValueBean {
        public Map<String, Object> extra = new LinkedHashMap<>();

        @JsonAnyGetter
        @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS)
        public Map<String, Object> getExtra() { return extra; }
    }

    @JsonFilter("anyFilter")
    static class FilteredAnyBean extends AnyBean { }

    static class AnyOuter<T> extends PrefixedOuter<T> {
        AnyOuter(T inner) { super(inner); }
    }

    // Only keys are to be written using a wrapper: value serializers must get the actual
    // generator, as they may need format-specific functionality (like XML attributes)
    @Test
    public void valuesWrittenWithOriginalGenerator() throws Exception
    {
        GeneratorCaptor value = new GeneratorCaptor();

        AnyBean plain = new AnyBean();
        plain.setExtra("v", value);
        _verifyOriginalGenerator(plain, value);

        NonNullAnyBean nonNull = new NonNullAnyBean();
        nonNull.extra.put("v", value);
        _verifyOriginalGenerator(nonNull, value);

        StaticValueBean staticValue = new StaticValueBean();
        staticValue.extra.put("v", value);
        _verifyOriginalGenerator(staticValue, value);

        TypedValueBean typed = new TypedValueBean();
        typed.extra.put("v", value);
        _verifyOriginalGenerator(typed, value);

        FilteredAnyBean filtered = new FilteredAnyBean();
        filtered.setExtra("v", value);
        _verifyOriginalGenerator(filtered, value);

        NodeAnyBean node = new NodeAnyBean();
        node.node = MAPPER.createObjectNode().putPOJO("v", value);
        _verifyOriginalGenerator(node, value);

        FilteredNodeAnyBean filteredNode = new FilteredNodeAnyBean();
        filteredNode.node = MAPPER.createObjectNode().putPOJO("v", value);
        _verifyOriginalGenerator(filteredNode, value);
    }

    private void _verifyOriginalGenerator(Object inner, GeneratorCaptor value) throws Exception
    {
        ObjectWriter w = MAPPER.writer(new SimpleFilterProvider()
                .setDefaultFilter(SimpleBeanPropertyFilter.serializeAll()));
        StringWriter sw = new StringWriter();
        value.gen = null;
        try (JsonGenerator g = w.createGenerator(sw)) {
            w.writeValue(g, new AnyOuter<>(inner));
            assertSame(g, value.gen, () -> "Wrong generator for "+inner.getClass());
        }
        // and verify prefix was added too
        assertEquals("x", MAPPER.readTree(sw.toString()).path("a-v").asString(),
                () -> "Wrong output for "+inner.getClass()+": "+sw);
    }

    /*
    /**********************************************************************
    /* Test methods: builder-based unwrapped bean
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

    static class BuilderOuter {
        public String name;

        @JsonUnwrapped(prefix = "a-")
        public BuilderAnyBean inner;
    }

    // Builder-based unwrapped bean: `BuilderBasedDeserializer` has to retain the
    // `NameTransformer` too, so that the prefix is stripped off any-setter keys
    @Test
    public void builderBasedInnerStripsPrefix() throws Exception
    {
        BuilderOuter result = MAPPER.readValue("""
                {"name":"x","a-id":"i1","a-age":64}""", BuilderOuter.class);
        assertEquals("i1", result.inner.id);
        assertEquals(Map.of("age", 64), result.inner.extra);
    }

    static class OuterWithOwnAnySetter<T> {
        @JsonUnwrapped(prefix = "a-")
        public T inner;

        @JsonAnySetter
        public Map<String, Object> outerExtra = new LinkedHashMap<>();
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

    static class IdOuter {
        @JsonUnwrapped(prefix = "a-")
        public IdAnyBean inner;
    }

    // Forward reference is added once resolved: key must not have prefix either
    @Test
    public void forwardReferenceInPrefixedAnySetter() throws Exception
    {
        IdOuter result = MAPPER.readValue("""
                {"a-first":7,"a-second":{"id":7}}""", IdOuter.class);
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

    static class OuterWithoutAnySetter<T> {
        @JsonUnwrapped(prefix = "a-")
        public T inner;
    }

    // Aliases do not get prefix, so they need to be routed to the unwrapped bean
    // separately from names its any-setter accepts
    @Test
    public void aliasOfPrefixedBeanWithAnySetter() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
        OuterWithOwnAnySetter<AliasAnyBean> result = mapper.readValue("""
                {"nick":"Ace","a-age":64,"zz":3}""", new TypeReference<>() { });
        assertEquals("Ace", result.inner.nickname);
        assertEquals(Map.of("age", 64), result.inner.extra);
        assertEquals(Map.of("zz", 3), result.outerExtra);

        // and must not be considered unknown either
        OuterWithoutAnySetter<AliasAnyBean> result2 = mapper.readValue("""
                {"nick":"Ace"}""", new TypeReference<>() { });
        assertEquals("Ace", result2.inner.nickname);
    }

    /*
    /**********************************************************************
    /* Test methods: names without prefix that unwrapped bean still expects
    /**********************************************************************
     */

    private final ObjectMapper STRICT_MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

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

    /*
    /**********************************************************************
    /* Test methods: other any-getter handling
    /**********************************************************************
     */

    @JsonPropertyOrder({ "name", "mid" })
    record RecursiveOuter(String name, RecursiveMid mid, @JsonAnyGetter Map<String, Object> extra) { }

    record RecursiveMid(@JsonUnwrapped(prefix = "a-") RecursiveOuter outer) { }

    // Any-getter may get renamed before it is resolved, depending on which type
    // is serialized first
    @Test
    public void recursiveTypesWithPrefixedAnyGetter() throws Exception
    {
        RecursiveMid mid = new RecursiveMid(new RecursiveOuter("in", null, Map.of("k", 1)));
        RecursiveOuter outer = new RecursiveOuter("out", mid, Map.of("z", 2));
        final String midJson = """
                {"a-name":"in","a-mid":null,"a-k":1}""";
        final String outerJson = """
                {"name":"out","mid":{"a-name":"in","a-mid":null,"a-k":1},"z":2}""";

        ObjectMapper mapper = newJsonMapper();
        assertEquals(outerJson, mapper.writeValueAsString(outer));
        assertEquals(midJson, mapper.writeValueAsString(mid));

        mapper = newJsonMapper();
        assertEquals(midJson, mapper.writeValueAsString(mid));
        assertEquals(outerJson, mapper.writeValueAsString(outer));
    }

    @JsonFilter("nodeFilter")
    static class FilteredMapAnyBean extends AnyBean { }

    static class FilteredMapAnyOuter extends PrefixedOuter<FilteredMapAnyBean> {
        FilteredMapAnyOuter() { super(new FilteredMapAnyBean()); }
    }

    // Formats that cannot omit properties (like CSV) need to get name with prefix
    @Test
    public void omittedEntriesUsePrefix() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .filterProvider(new SimpleFilterProvider()
                        .addFilter("nodeFilter", SimpleBeanPropertyFilter.serializeAllExcept("secret")))
                .build();

        FilteredMapAnyOuter input = new FilteredMapAnyOuter();
        input.inner.setExtra("secret", "x");
        assertEquals(List.of("a-secret"), _omittedNames(mapper, input));

        FilteredNodeAnyOuter nodeInput = new FilteredNodeAnyOuter();
        nodeInput.inner.node = mapper.createObjectNode().put("secret", "x");
        assertEquals(List.of("a-secret"), _omittedNames(mapper, nodeInput));
    }

    private List<String> _omittedNames(ObjectMapper mapper, Object value) throws Exception
    {
        final List<String> omitted = new ArrayList<>();
        try (JsonGenerator g = new JsonGeneratorDelegate(mapper.createGenerator(new StringWriter()), false) {
            @Override
            public boolean canOmitProperties() { return false; }

            @Override
            public JsonGenerator writeOmittedProperty(String name) {
                omitted.add(name);
                return this;
            }
        }) {
            mapper.writeValue(g, value);
        }
        return omitted;
    }
}
