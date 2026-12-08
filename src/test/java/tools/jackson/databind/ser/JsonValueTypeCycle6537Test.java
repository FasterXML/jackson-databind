package tools.jackson.databind.ser;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.*;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.jackson.JsonValueSerializer;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6537]: type-level cycle through `@JsonValue` accessor (via final
// types, or with static typing) must not cause `StackOverflowError` when
// contextualizing serializers
public class JsonValueTypeCycle6537Test extends DatabindTestUtil
{
    record DirectNode(@JsonValue DirectNode next) {}

    record OptionalNode(@JsonValue Optional<OptionalNode> next) {}

    record Holder(OptionalNode node) {}

    record MutualA(@JsonValue Optional<MutualB> b) {}
    record MutualB(@JsonValue Optional<MutualA> a) {}

    record ListNode(@JsonValue List<ListNode> children) {}

    record MapNode(@JsonValue Map<String, MapNode> children) {}

    record ArrayNode(@JsonValue ArrayNode[] children) {}

    record AtomicRefNode(@JsonValue AtomicReference<AtomicRefNode> next) {}

    static class NonFinalOptionalNode {
        private final Optional<NonFinalOptionalNode> next;

        NonFinalOptionalNode(NonFinalOptionalNode next) {
            this.next = Optional.ofNullable(next);
        }

        @JsonValue
        public Optional<NonFinalOptionalNode> next() { return next; }
    }

    // Cycle through `@JsonValue` and regular Bean property (worked before fix),
    // with sub-type to verify static typing
    @JsonPropertyOrder({ "a", "b", "child" })
    static class Inner {
        public int a = 1;
        public Wrapper child;

        Inner(Wrapper child) { this.child = child; }
    }

    static class SubInner extends Inner {
        public int b = 2;

        SubInner(Wrapper child) { super(child); }
    }

    record Wrapper(@JsonValue Inner inner) {}

    // Cycle through Bean property, with accessor annotation that changes shape
    // of the value: must apply at all levels
    @JsonPropertyOrder({ "a", "child" })
    static final class ShapedInner {
        public int a = 1;
        public ShapedWrapper child;

        ShapedInner(ShapedWrapper child) { this.child = child; }
    }

    record ShapedWrapper(@JsonValue @JsonFormat(shape = JsonFormat.Shape.ARRAY) ShapedInner inner) {}

    // Cycle through Bean property, with polymorphic type information for
    // `@JsonValue` type
    @JsonPropertyOrder({ "a", "child" })
    static final class TypedInner {
        public int a = 1;
        public TypedWrapper child;

        TypedInner(TypedWrapper child) { this.child = child; }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY)
    @JsonTypeName("Wrapper")
    static class TypedWrapper {
        private final TypedInner inner;

        TypedWrapper(TypedInner inner) { this.inner = inner; }

        @JsonValue
        public TypedInner inner() { return inner; }
    }

    record NonEmptyHolder(@JsonInclude(JsonInclude.Include.NON_EMPTY) DirectNode direct,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) OptionalNode optional) {}

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.WRAPPER_ARRAY)
    @JsonTypeName("N")
    record TypedListNode(@JsonValue List<TypedListNode> children) {}

    // Cycle through Bean property, with ignorals on accessor
    @JsonPropertyOrder({ "a", "child" })
    static final class IgnoringInner {
        public int a = 1;
        public IgnoringWrapper child;

        IgnoringInner(IgnoringWrapper child) { this.child = child; }
    }

    record IgnoringWrapper(@JsonValue @JsonIgnoreProperties("a") IgnoringInner inner) {}

    // Sub-class that does not override `withCyclicValueType()`
    static class CustomJsonValueSerializer extends JsonValueSerializer {
        final AtomicInteger calls;

        CustomJsonValueSerializer(JsonValueSerializer src, AtomicInteger calls) {
            super(src, null, null, null, true);
            this.calls = calls;
        }

        CustomJsonValueSerializer(CustomJsonValueSerializer src, BeanProperty property,
                TypeSerializer vts, ValueSerializer<?> ser, boolean forceTypeInfo,
                boolean emptyCheckDisabled) {
            super(src, property, vts, ser, forceTypeInfo, emptyCheckDisabled);
            calls = src.calls;
        }

        CustomJsonValueSerializer(CustomJsonValueSerializer src, boolean cyclicValueType) {
            super(src, src._keySerializer, cyclicValueType);
            calls = src.calls;
        }

        @Override
        public JsonValueSerializer withResolved(BeanProperty property,
                TypeSerializer vts, ValueSerializer<?> ser, boolean forceTypeInfo) {
            return new CustomJsonValueSerializer(this, property, vts, ser, forceTypeInfo,
                    _emptyCheckDisabled);
        }

        @Override
        public JsonValueSerializer withEmptyCheckDisabled(boolean state) {
            return new CustomJsonValueSerializer(this, _property, _valueTypeSerializer,
                    _valueSerializer, _forceTypeInformation, state);
        }

        @Override
        public void serialize(Object bean, JsonGenerator gen, SerializationContext ctxt) {
            calls.incrementAndGet();
            super.serialize(bean, gen, ctxt);
        }
    }

    // and one that does
    static class OverridingJsonValueSerializer extends CustomJsonValueSerializer {
        OverridingJsonValueSerializer(JsonValueSerializer src, AtomicInteger calls) {
            super(src, calls);
        }

        OverridingJsonValueSerializer(CustomJsonValueSerializer src, BeanProperty property,
                TypeSerializer vts, ValueSerializer<?> ser, boolean forceTypeInfo,
                boolean emptyCheckDisabled) {
            super(src, property, vts, ser, forceTypeInfo, emptyCheckDisabled);
        }

        OverridingJsonValueSerializer(CustomJsonValueSerializer src, boolean cyclicValueType) {
            super(src, cyclicValueType);
        }

        @Override
        public JsonValueSerializer withResolved(BeanProperty property,
                TypeSerializer vts, ValueSerializer<?> ser, boolean forceTypeInfo) {
            return new OverridingJsonValueSerializer(this, property, vts, ser, forceTypeInfo,
                    _emptyCheckDisabled);
        }

        @Override
        public JsonValueSerializer withEmptyCheckDisabled(boolean state) {
            return new OverridingJsonValueSerializer(this, _property, _valueTypeSerializer,
                    _valueSerializer, _forceTypeInformation, state);
        }

        @Override
        public JsonValueSerializer withCyclicValueType() {
            return _cyclicValueType ? this : new OverridingJsonValueSerializer(this, true);
        }
    }

    // and sub-class of that one, which does not
    static class LeafJsonValueSerializer extends OverridingJsonValueSerializer {
        LeafJsonValueSerializer(JsonValueSerializer src, AtomicInteger calls) {
            super(src, calls);
        }

        LeafJsonValueSerializer(CustomJsonValueSerializer src, BeanProperty property,
                TypeSerializer vts, ValueSerializer<?> ser, boolean forceTypeInfo,
                boolean emptyCheckDisabled) {
            super(src, property, vts, ser, forceTypeInfo, emptyCheckDisabled);
        }

        @Override
        public JsonValueSerializer withResolved(BeanProperty property,
                TypeSerializer vts, ValueSerializer<?> ser, boolean forceTypeInfo) {
            return new LeafJsonValueSerializer(this, property, vts, ser, forceTypeInfo,
                    _emptyCheckDisabled);
        }

        @Override
        public JsonValueSerializer withEmptyCheckDisabled(boolean state) {
            return new LeafJsonValueSerializer(this, _property, _valueTypeSerializer,
                    _valueSerializer, _forceTypeInformation, state);
        }
    }

    record Leaf(int x) {}

    // Non-cyclic case for comparison
    record AnyValue(@JsonValue Optional<Object> value) {}

    private final ObjectMapper DEFAULT_MAPPER = newJsonMapper();

    private final ObjectMapper STATIC_MAPPER = _staticMapper();

    // Types with cycles through final types: fail regardless of static typing

    @Test
    public void directCycle() throws Exception {
        for (ObjectMapper mapper : _mappers()) {
            assertEquals("null", mapper.writeValueAsString(new DirectNode(null)));
            assertEquals("null", mapper.writeValueAsString(
                    new DirectNode(new DirectNode(new DirectNode(null)))));
        }
    }

    @Test
    public void optionalCycle() throws Exception {
        for (ObjectMapper mapper : _mappers()) {
            assertEquals("null", mapper.writeValueAsString(new OptionalNode(Optional.empty())));
            assertEquals("null", mapper.writeValueAsString(
                    new OptionalNode(Optional.of(new OptionalNode(Optional.of(
                            new OptionalNode(Optional.empty())))))));
        }
    }

    @Test
    public void optionalCycleAsProperty() throws Exception {
        for (ObjectMapper mapper : _mappers()) {
            assertEquals("""
                    {"node":null}""", mapper.writeValueAsString(
                    new Holder(new OptionalNode(Optional.empty()))));
            assertEquals("""
                    {"node":null}""", mapper.writeValueAsString(
                    new Holder(new OptionalNode(Optional.of(new OptionalNode(Optional.empty()))))));
        }
    }

    @Test
    public void mutualCycle() throws Exception {
        for (ObjectMapper mapper : _mappers()) {
            assertEquals("null", mapper.writeValueAsString(new MutualA(Optional.empty())));
            assertEquals("null", mapper.writeValueAsString(
                    new MutualA(Optional.of(new MutualB(Optional.of(
                            new MutualA(Optional.empty())))))));
        }
    }

    // Types with cycles through non-final types: failed only with static typing

    @Test
    public void listCycle() throws Exception {
        for (ObjectMapper mapper : _mappers()) {
            assertEquals("[]", mapper.writeValueAsString(new ListNode(List.of())));
            assertEquals("[[[],[[]]]]", mapper.writeValueAsString(
                    new ListNode(List.of(new ListNode(List.of(
                            new ListNode(List.of()),
                            new ListNode(List.of(new ListNode(List.of())))))))));
        }
    }

    @Test
    public void mapCycle() throws Exception {
        for (ObjectMapper mapper : _mappers()) {
            assertEquals("{}", mapper.writeValueAsString(new MapNode(Map.of())));
            assertEquals("""
                    {"a":{"b":{}}}""",
                    mapper.writeValueAsString(new MapNode(Map.of("a",
                            new MapNode(Map.of("b", new MapNode(Map.of())))))));
        }
    }

    @Test
    public void arrayCycle() throws Exception {
        for (ObjectMapper mapper : _mappers()) {
            assertEquals("[]", mapper.writeValueAsString(new ArrayNode(new ArrayNode[0])));
            assertEquals("[[[]]]", mapper.writeValueAsString(new ArrayNode(new ArrayNode[] {
                    new ArrayNode(new ArrayNode[] { new ArrayNode(new ArrayNode[0]) })
            })));
        }
    }

    @Test
    public void atomicReferenceCycle() throws Exception {
        for (ObjectMapper mapper : _mappers()) {
            assertEquals("null", mapper.writeValueAsString(new AtomicRefNode(null)));
            assertEquals("null", mapper.writeValueAsString(
                    new AtomicRefNode(new AtomicReference<>(new AtomicRefNode(null)))));
        }
    }

    @Test
    public void nonFinalOptionalCycle() throws Exception {
        for (ObjectMapper mapper : _mappers()) {
            assertEquals("null", mapper.writeValueAsString(new NonFinalOptionalNode(null)));
            assertEquals("null", mapper.writeValueAsString(
                    new NonFinalOptionalNode(new NonFinalOptionalNode(null))));
        }
    }

    // Cycle via Bean property: static typing must still use declared type,
    // regardless of which type gets serialized first

    @Test
    public void beanPropertyCycleDynamicTyping() throws Exception {
        final String exp = """
                {"a":1,"b":2,"child":{"a":1,"b":2,"child":null}}""";
        assertEquals(exp, newJsonMapper().writeValueAsString(_wrapper()));
        assertEquals(exp, newJsonMapper().writeValueAsString(_wrapper().inner()));
    }

    @Test
    public void beanPropertyCycleStaticTypingWrapperFirst() throws Exception {
        ObjectMapper mapper = _staticMapper();
        assertEquals("""
                {"a":1,"child":{"a":1,"child":null}}""",
                mapper.writeValueAsString(_wrapper()));
        assertEquals("""
                {"a":1,"child":{"a":1,"child":null}}""",
                mapper.writerFor(Inner.class).writeValueAsString(_wrapper().inner()));
    }

    @Test
    public void beanPropertyCycleStaticTypingBeanFirst() throws Exception {
        ObjectMapper mapper = _staticMapper();
        assertEquals("""
                {"a":1,"child":{"a":1,"child":null}}""",
                mapper.writerFor(Inner.class).writeValueAsString(_wrapper().inner()));
        assertEquals("""
                {"a":1,"child":{"a":1,"child":null}}""",
                mapper.writeValueAsString(_wrapper()));
    }

    private Wrapper _wrapper() {
        return new Wrapper(new SubInner(new Wrapper(new SubInner(null))));
    }

    // Cycle via Bean property: accessor's `@JsonFormat(shape)` must apply at all
    // levels, regardless of which type gets serialized first

    @Test
    public void beanPropertyCycleShapeWrapperFirst() throws Exception {
        for (ObjectMapper mapper : List.of(newJsonMapper(), _staticMapper())) {
            assertEquals("[1,[1,null]]", mapper.writeValueAsString(_shapedWrapper()));
            assertEquals("""
                    {"a":1,"child":[1,null]}""",
                    mapper.writeValueAsString(new ShapedInner(_shapedWrapper().inner().child)));
        }
    }

    @Test
    public void beanPropertyCycleShapeBeanFirst() throws Exception {
        for (ObjectMapper mapper : List.of(newJsonMapper(), _staticMapper())) {
            assertEquals("""
                    {"a":1,"child":[1,null]}""",
                    mapper.writeValueAsString(new ShapedInner(_shapedWrapper().inner().child)));
            assertEquals("[1,[1,null]]", mapper.writeValueAsString(_shapedWrapper()));
        }
    }

    private ShapedWrapper _shapedWrapper() {
        return new ShapedWrapper(new ShapedInner(new ShapedWrapper(new ShapedInner(null))));
    }

    // Cycle via Bean property: type information must be written the same way
    // regardless of which type gets serialized first

    @Test
    public void beanPropertyCycleTypeInfoWrapperFirst() throws Exception {
        for (ObjectMapper mapper : List.of(newJsonMapper(), _staticMapper())) {
            assertEquals("""
                    {"@type":"Wrapper","a":1,"child":{"@type":"Wrapper","a":1,"child":null}}""",
                    mapper.writeValueAsString(_typedWrapper()));
            assertEquals("""
                    {"a":1,"child":{"@type":"Wrapper","a":1,"child":null}}""",
                    mapper.writeValueAsString(new TypedInner(_typedWrapper().inner().child)));
        }
    }

    @Test
    public void beanPropertyCycleTypeInfoBeanFirst() throws Exception {
        for (ObjectMapper mapper : List.of(newJsonMapper(), _staticMapper())) {
            assertEquals("""
                    {"a":1,"child":{"@type":"Wrapper","a":1,"child":null}}""",
                    mapper.writeValueAsString(new TypedInner(_typedWrapper().inner().child)));
            assertEquals("""
                    {"@type":"Wrapper","a":1,"child":{"@type":"Wrapper","a":1,"child":null}}""",
                    mapper.writeValueAsString(_typedWrapper()));
        }
    }

    private TypedWrapper _typedWrapper() {
        return new TypedWrapper(new TypedInner(new TypedWrapper(new TypedInner(null))));
    }

    // Self-cycles, with nested value serialized first (on new mapper)

    @Test
    public void selfCyclesNestedValueFirst() throws Exception {
        for (ObjectMapper mapper : List.of(newJsonMapper(), _staticMapper())) {
            assertEquals("null", mapper.writeValueAsString(
                    new DirectNode(new DirectNode(new DirectNode(null)))));
            assertEquals("null", mapper.writeValueAsString(new DirectNode(null)));

            assertEquals("null", mapper.writeValueAsString(
                    new OptionalNode(Optional.of(new OptionalNode(Optional.of(
                            new OptionalNode(Optional.empty())))))));
            assertEquals("null", mapper.writeValueAsString(new OptionalNode(Optional.empty())));

            assertEquals("null", mapper.writeValueAsString(
                    new MutualB(Optional.of(new MutualA(Optional.of(
                            new MutualB(Optional.empty())))))));
            assertEquals("null", mapper.writeValueAsString(new MutualA(Optional.empty())));

            assertEquals("[[[],[[]]]]", mapper.writeValueAsString(
                    new ListNode(List.of(new ListNode(List.of(
                            new ListNode(List.of()),
                            new ListNode(List.of(new ListNode(List.of())))))))));
            assertEquals("[]", mapper.writeValueAsString(new ListNode(List.of())));

            assertEquals("""
                    {"a":{"b":{}}}""",
                    mapper.writeValueAsString(new MapNode(Map.of("a",
                            new MapNode(Map.of("b", new MapNode(Map.of())))))));
            assertEquals("{}", mapper.writeValueAsString(new MapNode(Map.of())));
        }
    }

    // Other access paths for lazily resolved value serializer

    @Test
    public void isEmptyWithCycle() throws Exception {
        for (ObjectMapper mapper : List.of(newJsonMapper(), _staticMapper())) {
            // chain of `DirectNode`s always ends up with `null`, so is empty;
            // whereas present `Optional` is not
            assertEquals("""
                    {"optional":null}""",
                    mapper.writeValueAsString(new NonEmptyHolder(
                            new DirectNode(new DirectNode(new DirectNode(new DirectNode(null)))),
                            new OptionalNode(Optional.of(new OptionalNode(Optional.empty()))))));
            assertEquals("{}", mapper.writeValueAsString(new NonEmptyHolder(
                    new DirectNode(null),
                    new OptionalNode(Optional.empty()))));
        }
    }

    @Test
    public void typeInfoWithSelfCycle() throws Exception {
        for (ObjectMapper mapper : List.of(newJsonMapper(), _staticMapper())) {
            assertEquals("""
                    ["N",[["N",[["N",[]]]],["N",[]]]]""",
                    mapper.writeValueAsString(new TypedListNode(List.of(
                            new TypedListNode(List.of(new TypedListNode(List.of()))),
                            new TypedListNode(List.of())))));
            assertEquals("""
                    ["N",[]]""",
                    mapper.writeValueAsString(new TypedListNode(List.of())));
        }
    }

    @Test
    public void ignoralsWithBeanPropertyCycle() throws Exception {
        final IgnoringWrapper wrapper = new IgnoringWrapper(new IgnoringInner(
                new IgnoringWrapper(new IgnoringInner(null))));
        final String expWrapper = """
                {"child":{"child":null}}""";
        final String expInner = """
                {"a":1,"child":{"child":null}}""";
        for (ObjectMapper mapper : List.of(newJsonMapper(), _staticMapper())) {
            assertEquals(expWrapper, mapper.writeValueAsString(wrapper));
            assertEquals(expInner, mapper.writeValueAsString(wrapper.inner()));
        }
        for (ObjectMapper mapper : List.of(newJsonMapper(), _staticMapper())) {
            assertEquals(expInner, mapper.writeValueAsString(wrapper.inner()));
            assertEquals(expWrapper, mapper.writeValueAsString(wrapper));
        }
    }

    // Sub-classes of `JsonValueSerializer` must override `withCyclicValueType()`

    @Test
    public void subClassWithoutOverrideFails() throws Exception {
        final AtomicInteger calls = new AtomicInteger();
        ObjectMapper mapper = _subClassMapper(
                jvs -> new CustomJsonValueSerializer(jvs, calls));
        InvalidDefinitionException e = assertThrows(InvalidDefinitionException.class,
                () -> mapper.writeValueAsString(_wrapper()));
        verifyException(e, "CustomJsonValueSerializer");
        verifyException(e, "must override method 'withCyclicValueType'");
    }

    // override by intermediate class is not enough
    @Test
    public void subClassWithInheritedOverrideFails() throws Exception {
        final AtomicInteger calls = new AtomicInteger();
        ObjectMapper mapper = _subClassMapper(
                jvs -> new LeafJsonValueSerializer(jvs, calls));
        InvalidDefinitionException e = assertThrows(InvalidDefinitionException.class,
                () -> mapper.writeValueAsString(_wrapper()));
        verifyException(e, "LeafJsonValueSerializer");
        verifyException(e, "must override method 'withCyclicValueType'");
    }

    @Test
    public void subClassWithOverrideRetained() throws Exception {
        final AtomicInteger calls = new AtomicInteger();
        ObjectMapper mapper = _subClassMapper(
                jvs -> new OverridingJsonValueSerializer(jvs, calls));
        assertEquals("""
                {"a":1,"child":{"a":1,"child":null}}""",
                mapper.writeValueAsString(_wrapper()));
        // both root and nested `Wrapper`
        assertEquals(2, calls.get());
    }

    private ObjectMapper _subClassMapper(
            UnaryOperator<JsonValueSerializer> subClasser) {
        return jsonMapperBuilder()
                .enable(MapperFeature.USE_STATIC_TYPING)
                .addModule(new SimpleModule().setSerializerModifier(new ValueSerializerModifier() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public ValueSerializer<?> modifySerializer(SerializationConfig config,
                            BeanDescription.Supplier beanDesc, ValueSerializer<?> serializer) {
                        if (serializer instanceof JsonValueSerializer jvs) {
                            return subClasser.apply(jvs);
                        }
                        return serializer;
                    }
                }))
                .build();
    }

    // And no change for non-cyclic case

    @Test
    public void nonCyclic() throws Exception {
        for (ObjectMapper mapper : _mappers()) {
            assertEquals("""
                    {"x":3}""",
                    mapper.writeValueAsString(new AnyValue(Optional.of(new Leaf(3)))));
        }
    }

    private ObjectMapper _staticMapper() {
        return jsonMapperBuilder()
                .enable(MapperFeature.USE_STATIC_TYPING)
                .build();
    }

    private List<ObjectMapper> _mappers() {
        return List.of(DEFAULT_MAPPER, STATIC_MAPPER);
    }
}
