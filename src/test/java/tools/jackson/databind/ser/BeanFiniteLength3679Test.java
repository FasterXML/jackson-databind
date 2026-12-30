package tools.jackson.databind.ser;

import java.io.StringWriter;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.JsonGenerator;
import tools.jackson.core.TokenStreamContext;
import tools.jackson.core.util.JsonGeneratorDelegate;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonAppend;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.ser.bean.BeanSerializerBase;
import tools.jackson.databind.ser.std.SimpleBeanPropertyFilter;
import tools.jackson.databind.ser.std.SimpleFilterProvider;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

class BeanFiniteLength3679Test extends DatabindTestUtil
{
    private static final int UNKNOWN_SIZE = -1;

    private record ObjectSize(int declared, int actual) { }

    private static class ObjectWrite {
        final int declared;
        final TokenStreamContext context;
        int actual = UNKNOWN_SIZE;

        ObjectWrite(int declared, TokenStreamContext context) {
            this.declared = declared;
            this.context = context;
        }
    }

    private static class GeneratorSpy extends JsonGeneratorDelegate {
        final List<ObjectWrite> objects = new ArrayList<>();
        final Deque<ObjectWrite> openObjects = new ArrayDeque<>();

        GeneratorSpy(JsonGenerator delegate) {
            super(delegate);
        }

        private JsonGenerator recordStart(int size) {
            ObjectWrite write = new ObjectWrite(size, streamWriteContext());
            objects.add(write);
            openObjects.push(write);
            return this;
        }

        @Override
        public JsonGenerator writeStartObject(Object value, int size) {
            super.writeStartObject(value, size);
            return recordStart(size);
        }

        @Override
        public JsonGenerator writeStartObject(Object value) {
            super.writeStartObject(value);
            return recordStart(UNKNOWN_SIZE);
        }

        @Override
        public JsonGenerator writeStartObject() {
            super.writeStartObject();
            return recordStart(UNKNOWN_SIZE);
        }

        @Override
        public JsonGenerator writeEndObject() {
            ObjectWrite write = openObjects.peek();
            if ((write != null) && (write.context == streamWriteContext())) {
                // Count all completed properties, including convenience-method writes.
                write.actual = write.context.getEntryCount();
                openObjects.pop();
            }
            return super.writeEndObject();
        }
    }

    static class EmptyBean { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    static class EmptyNonNullBean { }

    static class Bean1 { public int a = 1; }
    static class Bean2 extends Bean1 { public String b; }
    static class Bean3 extends Bean2 { public int c = 3; }
    static class Bean4 extends Bean3 { public int d = 4; }
    static class Bean5 extends Bean4 { public int e = 5; }
    static class Bean6 extends Bean5 { public int f = 6; }
    static class Bean7 extends Bean6 { public String g; }

    record Record1(int a) { }
    record Record2(int a, String b) { }
    record Record3(int a, String b, int c) { }
    record Record4(int a, String b, int c, int d) { }
    record Record5(int a, String b, int c, int d, int e) { }
    record Record6(int a, String b, int c, int d, int e, int f) { }

    @JsonTypeName("child")
    static class Child { public int x = 1; }

    static class NestedBean {
        public Child plain = new Child();
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY)
        public Child property = new Child();
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.WRAPPER_OBJECT)
        public Child wrapper = new Child();
    }

    static class PublicView { }
    static class OtherView { }

    static class ViewedBean {
        @JsonView(PublicView.class)
        public int a = 1;
        @JsonView(OtherView.class)
        public int b = 2;
    }

    static class ApplyViewBean {
        @JsonApplyView(PublicView.class)
        public ViewedBean child = new ViewedBean();
    }

    static class PrunedBean {
        @JsonIgnoreProperties("b")
        public Bean3 ignored = new Bean3();
        @JsonIncludeProperties({"a", "g"})
        public Bean7 included = new Bean7();
    }

    static class DynamicBean {
        public int a = 1;
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public String optional;
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY,
                property = "type")
        public Child typed = new Child();
    }

    static class LargeDynamicBean extends Bean6 {
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public String optional;
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY,
                property = "type")
        public Child typed = new Child();
    }

    static class PrunedDynamicBean {
        @JsonIgnoreProperties({"optional", "typed"})
        public DynamicBean ignored = new DynamicBean();
        @JsonIncludeProperties({"a", "c"})
        public LargeDynamicBean included = new LargeDynamicBean();
    }

    static class SelfReferenceBean {
        public SelfReferenceBean self = this;
    }

    static class CustomNullSerializer extends ValueSerializer<Object> {
        @Override
        public void serialize(Object value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeString("missing");
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    static class CustomNullBean {
        @JsonSerialize(nullsUsing = CustomNullSerializer.class)
        public String value;
    }

    // The same single potentially filtered property is exercised with both serializer variants.
    static class SmallValueBean {
        public String value = "";
    }

    static class LargeValueBean extends SmallValueBean {
        public int a, b, c, d, e, f;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    static class NonNullClass { }
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    static class NonEmptyClass { }
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    static class NonDefaultClass { }
    @JsonInclude(JsonInclude.Include.NON_ABSENT)
    static class NonAbsentClass { }
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = SkipFilter.class)
    static class CustomClass { }

    static class NonNullProperty {
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public String value;
    }
    static class NonEmptyProperty {
        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        public String value;
    }
    static class NonDefaultProperty {
        @JsonInclude(JsonInclude.Include.NON_DEFAULT)
        public String value;
    }
    static class NonAbsentProperty {
        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        public String value;
    }
    static class CustomProperty {
        @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = SkipFilter.class)
        public String value;
    }

    static class SkipFilter {
        @Override
        public boolean equals(Object other) {
            return "skip".equals(other);
        }
    }

    static class AbsentReferenceBean {
        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        public AtomicReference<String> value = new AtomicReference<>();
    }

    static class ExternalTypeBean {
        public int a = 1;
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY,
                property = "type")
        public Child value = new Child();
    }

    static class LargeExternalTypeBean extends Bean6 {
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY,
                property = "type")
        public Child value = new Child();
    }

    static class MapAnyGetterBean {
        public int a = 1;
        @JsonAnyGetter
        public Map<String, Integer> extra() {
            return Map.of("b", 2, "c", 3);
        }
    }

    static class NodeAnyGetterBean {
        public int a = 1;
        @JsonAnyGetter
        public ObjectNode extra;
    }

    static class UnwrappedBean {
        public int a = 1;
        @JsonUnwrapped
        public Child child = new Child();
    }

    @JsonAppend(attrs = @JsonAppend.Attr(value = "extra", include = JsonInclude.Include.ALWAYS))
    static class AppendedBean { public int a = 1; }

    @JsonFilter("beanFilter")
    static class FilteredBean extends Bean1 {
        public int b = 2;
    }

    @JsonIdentityInfo(generator = ObjectIdGenerators.IntSequenceGenerator.class, property = "id")
    static class IdentityBean extends Bean1 { }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY)
    @JsonTypeName("typed")
    static class TypedBean extends Bean1 { }

    static class CustomBeanSerializer extends BeanSerializer {
        CustomBeanSerializer(BeanSerializer src) {
            super(src);
        }

        @Override
        protected void _serializePropertiesNoView(Object bean, JsonGenerator gen,
                SerializationContext ctxt, BeanPropertyWriter[] props) {
            super._serializePropertiesNoView(bean, gen, ctxt, props);
            gen.writeNumberProperty("extra", 8);
        }
    }

    // Custom serializer that opts in to passing of property count
    static class OptInBeanSerializer extends BeanSerializer {
        OptInBeanSerializer(BeanSerializer src) {
            super(src);
        }

        OptInBeanSerializer(BeanSerializer src, Set<String> toIgnore, Set<String> toInclude) {
            super(src, toIgnore, toInclude);
        }

        @Override
        protected boolean _writesExactlyProps() {
            return true;
        }

        @Override
        protected BeanSerializerBase withByNameInclusion(Set<String> toIgnore,
                Set<String> toInclude) {
            return new OptInBeanSerializer(this, toIgnore, toInclude);
        }
    }

    static class CustomUnrolledBeanSerializer extends UnrolledBeanSerializer {
        CustomUnrolledBeanSerializer(UnrolledBeanSerializer src) {
            super(src, Set.of(), null);
        }

        @Override
        public void resolve(SerializationContext provider) {
            super.resolve(provider);
            _props[1] = new BeanPropertyWriter(_props[1]) {
                @Override
                public void serializeAsProperty(Object bean, JsonGenerator g,
                        SerializationContext ctxt) {
                    // Omit property dynamically after resolve().
                }
            };
            _prop6 = _props[1];
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    void emptyBeans() {
        assertSizes(MAPPER.writer().without(SerializationFeature.FAIL_ON_EMPTY_BEANS),
                new EmptyBean(), "{}", new ObjectSize(0, 0));
        assertSizes(MAPPER.writer(), new EmptyNonNullBean(), "{}", new ObjectSize(0, 0));
    }

    @Test
    void unrolledBeans() {
        assertSizes(MAPPER.writer(), new Bean1(), """
                {"a":1}""", new ObjectSize(1, 1));
        assertSizes(MAPPER.writer(), new Bean2(), """
                {"a":1,"b":null}""", new ObjectSize(2, 2));
        assertSizes(MAPPER.writer(), new Bean3(), """
                {"a":1,"b":null,"c":3}""", new ObjectSize(3, 3));
        assertSizes(MAPPER.writer(), new Bean4(), """
                {"a":1,"b":null,"c":3,"d":4}""", new ObjectSize(4, 4));
        assertSizes(MAPPER.writer(), new Bean5(), """
                {"a":1,"b":null,"c":3,"d":4,"e":5}""", new ObjectSize(5, 5));
        assertSizes(MAPPER.writer(), new Bean6(), """
                {"a":1,"b":null,"c":3,"d":4,"e":5,"f":6}""", new ObjectSize(6, 6));
    }

    @Test
    void unrolledRecords() {
        assertSizes(MAPPER.writer(), new Record1(1), """
                {"a":1}""", new ObjectSize(1, 1));
        assertSizes(MAPPER.writer(), new Record2(1, null), """
                {"a":1,"b":null}""", new ObjectSize(2, 2));
        assertSizes(MAPPER.writer(), new Record3(1, null, 3), """
                {"a":1,"b":null,"c":3}""", new ObjectSize(3, 3));
        assertSizes(MAPPER.writer(), new Record4(1, null, 3, 4), """
                {"a":1,"b":null,"c":3,"d":4}""", new ObjectSize(4, 4));
        assertSizes(MAPPER.writer(), new Record5(1, null, 3, 4, 5), """
                {"a":1,"b":null,"c":3,"d":4,"e":5}""", new ObjectSize(5, 5));
        assertSizes(MAPPER.writer(), new Record6(1, null, 3, 4, 5, 6), """
                {"a":1,"b":null,"c":3,"d":4,"e":5,"f":6}""", new ObjectSize(6, 6));
    }

    @Test
    void regularBean() {
        assertSizes(MAPPER.writer(), new Bean7(), """
                {"a":1,"b":null,"c":3,"d":4,"e":5,"f":6,"g":null}""", new ObjectSize(7, 7));
    }

    @Test
    void nestedAndPolymorphicProperties() {
        assertSizes(MAPPER.writer(), new NestedBean(), """
                {"plain":{"x":1},"property":{"@type":"child","x":1},"wrapper":{"child":{"x":1}}}""",
                new ObjectSize(3, 3), new ObjectSize(1, 1), new ObjectSize(UNKNOWN_SIZE, 2),
                new ObjectSize(UNKNOWN_SIZE, 1), new ObjectSize(UNKNOWN_SIZE, 1));
    }

    @Test
    void inactiveAndActiveView() {
        assertSizes(MAPPER.writer(), new ViewedBean(), """
                {"a":1,"b":2}""", new ObjectSize(2, 2));
        assertSizes(MAPPER.writerWithView(PublicView.class), new ViewedBean(), """
                {"a":1}""", new ObjectSize(UNKNOWN_SIZE, 1));
    }

    @Test
    void applyView() {
        assertSizes(MAPPER.writer(), new ApplyViewBean(), """
                {"child":{"a":1}}""", new ObjectSize(1, 1), new ObjectSize(UNKNOWN_SIZE, 1));
    }

    @Test
    void propertyInclusionAndExclusion() {
        assertSizes(MAPPER.writer(), new PrunedBean(), """
                {"ignored":{"a":1,"c":3},"included":{"a":1,"g":null}}""",
                new ObjectSize(2, 2), new ObjectSize(2, 2), new ObjectSize(2, 2));
    }

    @Test
    void pruningRestoresFixedCount() {
        assertSizes(MAPPER.writer(), new PrunedDynamicBean(), """
                {"ignored":{"a":1},"included":{"a":1,"c":3}}""",
                new ObjectSize(2, 2), new ObjectSize(1, 1), new ObjectSize(2, 2));
    }

    @Test
    void selfReferenceAsNull() {
        ObjectWriter writer = MAPPER.writer().without(SerializationFeature.FAIL_ON_SELF_REFERENCES)
                .with(SerializationFeature.WRITE_SELF_REFERENCES_AS_NULL);
        assertSizes(writer, new SelfReferenceBean(), """
                {"self":null}""", new ObjectSize(1, 1));
    }

    @Test
    void explicitNullSerializer() {
        assertSizes(MAPPER.writer(), new CustomNullBean(), """
                {"value":"missing"}""", new ObjectSize(1, 1));
    }

    @Test
    void nonNullInclusion() {
        assertInclusion(JsonInclude.Include.NON_NULL, NonNullClass.class, NonNullProperty.class, null);
    }

    @Test
    void nonEmptyInclusion() {
        assertInclusion(JsonInclude.Include.NON_EMPTY, NonEmptyClass.class, NonEmptyProperty.class, "");
    }

    @Test
    void nonDefaultInclusion() {
        assertInclusion(JsonInclude.Include.NON_DEFAULT, NonDefaultClass.class, NonDefaultProperty.class, "");
    }

    @Test
    void nonAbsentInclusion() {
        assertInclusion(JsonInclude.Include.NON_ABSENT, NonAbsentClass.class, NonAbsentProperty.class, null);
        AbsentReferenceBean bean = new AbsentReferenceBean();
        assertSizes(MAPPER.writer(), bean, "{}", new ObjectSize(UNKNOWN_SIZE, 0));
        bean.value.set("keep");
        assertSizes(MAPPER.writer(), bean, """
                {"value":"keep"}""", new ObjectSize(UNKNOWN_SIZE, 1));
    }

    @Test
    void customInclusion() {
        assertInclusion(JsonInclude.Include.CUSTOM, CustomClass.class, CustomProperty.class, "skip");
    }

    @Test
    void externalTypeId() {
        ExternalTypeBean bean = new ExternalTypeBean();
        assertSizes(MAPPER.writer(), bean, """
                {"a":1,"value":{"x":1},"type":"child"}""",
                new ObjectSize(UNKNOWN_SIZE, 3), new ObjectSize(UNKNOWN_SIZE, 1));
        bean.value = null;
        assertSizes(MAPPER.writer(), bean, """
                {"a":1,"value":null}""", new ObjectSize(UNKNOWN_SIZE, 2));

        LargeExternalTypeBean large = new LargeExternalTypeBean();
        assertSizes(MAPPER.writer(), large, """
                {"a":1,"b":null,"c":3,"d":4,"e":5,"f":6,"value":{"x":1},"type":"child"}""",
                new ObjectSize(UNKNOWN_SIZE, 8), new ObjectSize(UNKNOWN_SIZE, 1));
        large.value = null;
        assertSizes(MAPPER.writer(), large, """
                {"a":1,"b":null,"c":3,"d":4,"e":5,"f":6,"value":null}""",
                new ObjectSize(UNKNOWN_SIZE, 7));
    }

    @Test
    void anyGetters() {
        MapAnyGetterBean mapBean = new MapAnyGetterBean();
        // A single entry would not distinguish a dynamic writer from an ordinary property.
        ObjectMapper mapper = jsonMapperBuilder().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();
        assertSizes(mapper.writer(), mapBean, """
                {"a":1,"b":2,"c":3}""", new ObjectSize(UNKNOWN_SIZE, 3));
        NodeAnyGetterBean nodeBean = new NodeAnyGetterBean();
        nodeBean.extra = MAPPER.createObjectNode().put("b", 2).put("c", 3);
        assertSizes(MAPPER.writer(), nodeBean, """
                {"a":1,"b":2,"c":3}""", new ObjectSize(UNKNOWN_SIZE, 3));
    }

    @Test
    void unwrappedProperty() {
        assertSizes(MAPPER.writer(), new UnwrappedBean(), """
                {"a":1,"x":1}""", new ObjectSize(UNKNOWN_SIZE, 2));
    }

    @Test
    void appendedProperty() {
        assertSizes(MAPPER.writer(), new AppendedBean(), """
                {"a":1,"extra":null}""", new ObjectSize(UNKNOWN_SIZE, 2));
        assertSizes(MAPPER.writer().withAttribute("extra", 2), new AppendedBean(), """
                {"a":1,"extra":2}""", new ObjectSize(UNKNOWN_SIZE, 2));
    }

    @Test
    void propertyFilter() {
        ObjectWriter writer = MAPPER.writer(new SimpleFilterProvider()
                .addFilter("beanFilter", SimpleBeanPropertyFilter.filterOutAllExcept("a")));
        assertSizes(writer, new FilteredBean(), """
                {"a":1}""", new ObjectSize(UNKNOWN_SIZE, 1));
    }

    @Test
    void missingPropertyFilter() {
        ObjectWriter writer = MAPPER.writer(new SimpleFilterProvider().setFailOnUnknownId(false));
        assertSizes(writer, new FilteredBean(), """
                {"a":1,"b":2}""", new ObjectSize(UNKNOWN_SIZE, 2));
    }

    @Test
    void objectIdentity() {
        assertSizes(MAPPER.writer(), new IdentityBean(), """
                {"id":1,"a":1}""", new ObjectSize(UNKNOWN_SIZE, 2));
    }

    @Test
    void classTypeInfo() {
        assertSizes(MAPPER.writer(), new TypedBean(), """
                {"@type":"typed","a":1}""", new ObjectSize(UNKNOWN_SIZE, 2));
    }

    @Test
    void customBeanSerializer() {
        ObjectMapper mapper = mapperReplacing(Bean7.class,
                ser -> new CustomBeanSerializer((BeanSerializer) ser));
        assertSizes(mapper.writer(), new Bean7(), """
                {"a":1,"b":null,"c":3,"d":4,"e":5,"f":6,"g":null,"extra":8}""",
                new ObjectSize(UNKNOWN_SIZE, 8));
    }

    @Test
    void customUnrolledBeanSerializer() {
        ObjectMapper mapper = mapperReplacing(Bean2.class,
                ser -> new CustomUnrolledBeanSerializer((UnrolledBeanSerializer) ser));
        assertSizes(mapper.writer(), new Bean2(), """
                {"a":1}""", new ObjectSize(UNKNOWN_SIZE, 1));
    }

    @Test
    void optInBeanSerializer() {
        ObjectMapper mapper = mapperReplacing(Bean7.class,
                ser -> new OptInBeanSerializer((BeanSerializer) ser));
        assertSizes(mapper.writer(), new Bean7(), """
                {"a":1,"b":null,"c":3,"d":4,"e":5,"f":6,"g":null}""", new ObjectSize(7, 7));
        // and retained by contextual copies
        assertSizes(mapper.writer(), new PrunedBean(), """
                {"ignored":{"a":1,"c":3},"included":{"a":1,"g":null}}""",
                new ObjectSize(2, 2), new ObjectSize(2, 2), new ObjectSize(2, 2));
    }

    // Opting in must not bypass checks of individual properties
    @Test
    void optInBeanSerializerWithDynamicProperties() {
        ObjectMapper mapper = mapperReplacing(LargeDynamicBean.class,
                ser -> new OptInBeanSerializer((BeanSerializer) ser));
        assertSizes(mapper.writer(), new LargeDynamicBean(), """
                {"a":1,"b":null,"c":3,"d":4,"e":5,"f":6,"typed":{"x":1},"type":"child"}""",
                new ObjectSize(UNKNOWN_SIZE, 8), new ObjectSize(UNKNOWN_SIZE, 1));
    }

    private static ObjectMapper mapperReplacing(Class<?> beanClass,
            UnaryOperator<ValueSerializer<?>> replacer) {
        return jsonMapperBuilder()
                .addModule(new SimpleModule().setSerializerModifier(new ValueSerializerModifier() {
                    @Override
                    public ValueSerializer<?> modifySerializer(SerializationConfig config,
                            BeanDescription.Supplier beanDesc, ValueSerializer<?> serializer) {
                        return (beanDesc.getBeanClass() == beanClass)
                                ? replacer.apply(serializer) : serializer;
                    }
                })).build();
    }

    private void assertInclusion(JsonInclude.Include inclusion, Class<?> classMixIn,
            Class<?> propertyMixIn, String suppressedValue) {
        JsonInclude.Value defaults = JsonInclude.Value.construct(inclusion, JsonInclude.Include.USE_DEFAULTS,
                (inclusion == JsonInclude.Include.CUSTOM) ? SkipFilter.class : null, null);
        ObjectMapper classMapper = jsonMapperBuilder()
                .addMixIn(SmallValueBean.class, classMixIn).build();
        ObjectMapper propertyMapper = jsonMapperBuilder()
                .addMixIn(SmallValueBean.class, propertyMixIn).build();
        ObjectMapper defaultMapper = jsonMapperBuilder()
                .changeDefaultPropertyInclusion(incl -> defaults).build();
        for (ObjectMapper mapper : List.of(classMapper, propertyMapper, defaultMapper)) {
            SmallValueBean small = new SmallValueBean();
            small.value = suppressedValue;
            assertSizes(mapper.writer(), small, "{}", new ObjectSize(UNKNOWN_SIZE, 0));
            small.value = "keep";
            assertSizes(mapper.writer(), small, """
                    {"value":"keep"}""", new ObjectSize(UNKNOWN_SIZE, 1));

            LargeValueBean large = new LargeValueBean();
            large.a = 1;
            large.b = 2;
            large.c = 3;
            large.d = 4;
            large.e = 5;
            large.f = 6;
            large.value = suppressedValue;
            assertSizes(mapper.writer(), large, """
                    {"a":1,"b":2,"c":3,"d":4,"e":5,"f":6}""", new ObjectSize(UNKNOWN_SIZE, 6));
            large.value = "keep";
            assertSizes(mapper.writer(), large, """
                    {"a":1,"b":2,"c":3,"d":4,"e":5,"f":6,"value":"keep"}""",
                    new ObjectSize(UNKNOWN_SIZE, 7));
        }
    }

    private void assertSizes(ObjectWriter writer, Object value, String expectedJson,
            ObjectSize... expectedSizes) {
        StringWriter out = new StringWriter();
        try (GeneratorSpy gen = new GeneratorSpy(MAPPER.createGenerator(out))) {
            writer.writeValue(gen, value);
            assertTrue(gen.openObjects.isEmpty());
            for (ObjectWrite write : gen.objects) {
                if (write.declared != UNKNOWN_SIZE) {
                    assertEquals(write.declared, write.actual);
                }
            }
            assertEquals(List.of(expectedSizes), gen.objects.stream()
                    .map(write -> new ObjectSize(write.declared, write.actual)).toList());
        }
        assertEquals(expectedJson, out.toString());
    }
}
