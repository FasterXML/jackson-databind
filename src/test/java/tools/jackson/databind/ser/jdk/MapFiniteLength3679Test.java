package tools.jackson.databind.ser.jdk;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.JsonGenerator;
import tools.jackson.core.TokenStreamContext;
import tools.jackson.core.type.TypeReference;
import tools.jackson.core.util.JsonGeneratorDelegate;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.FilterProvider;
import tools.jackson.databind.ser.PropertyFilter;
import tools.jackson.databind.ser.std.SimpleBeanPropertyFilter;
import tools.jackson.databind.ser.std.SimpleFilterProvider;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

class MapFiniteLength3679Test extends DatabindTestUtil
{
    private static final int UNKNOWN_SIZE = -1;

    private record ObjectSize(int declared, int actual) { }

    private static class ObjectWrite {
        final boolean map;
        final int declared;
        final TokenStreamContext context;
        int actual = UNKNOWN_SIZE;

        ObjectWrite(Object value, int declared, TokenStreamContext context) {
            map = value instanceof Map<?, ?>;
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

        private JsonGenerator recordStart(Object value, int size) {
            ObjectWrite write = new ObjectWrite(value, size, streamWriteContext());
            objects.add(write);
            openObjects.push(write);
            return this;
        }

        @Override
        public JsonGenerator writeStartObject(Object value, int size) {
            super.writeStartObject(value, size);
            return recordStart(value, size);
        }

        @Override
        public JsonGenerator writeStartObject(Object value) {
            super.writeStartObject(value);
            return recordStart(value, UNKNOWN_SIZE);
        }

        @Override
        public JsonGenerator writeStartObject() {
            super.writeStartObject();
            return recordStart(null, UNKNOWN_SIZE);
        }

        @Override
        public JsonGenerator writeEndObject() {
            ObjectWrite write = openObjects.peek();
            if ((write != null) && (write.context == streamWriteContext())) {
                // Count completed properties from the underlying generator's context, including
                // properties written with SerializableString names or convenience methods.
                write.actual = write.context.getEntryCount();
                openObjects.pop();
            }
            return super.writeEndObject();
        }

        List<ObjectSize> mapSizes() {
            return objects.stream().filter(write -> write.map)
                    .map(write -> new ObjectSize(write.declared, write.actual)).toList();
        }
    }

    static class EmptyFilteredBean {
        @JsonInclude(content = JsonInclude.Include.NON_NULL)
        @JsonIgnoreProperties("skip")
        @JsonFilter("mapFilter")
        public Map<String, String> values = Collections.emptyMap();
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonTypeName("typed")
    static class TypedValue {
        public int x;

        TypedValue(int x) { this.x = x; }
    }

    static class NullKeySerializer extends ValueSerializer<Object> {
        @Override
        public void serialize(Object value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeName("null-key");
        }
    }

    static class SortedBean {
        @JsonFormat(with = JsonFormat.Feature.WRITE_SORTED_MAP_ENTRIES)
        public Map<String, Integer> values = new LinkedHashMap<>();
    }

    @JsonPropertyOrder({ "ignored", "included" })
    static class KeyFilteredBean {
        @JsonIgnoreProperties("skip")
        public Map<String, Integer> ignored = Map.of("keep", 1, "skip", 2);

        @JsonIncludeProperties("keep")
        public Map<String, Integer> included = ignored;
    }

    @JsonPropertyOrder({ "nonNull", "nonEmpty", "nonDefault", "nonAbsent" })
    static class ValueFilteredBean {
        @JsonInclude(content = JsonInclude.Include.NON_NULL)
        public Map<String, String> nonNull = new LinkedHashMap<>();

        @JsonInclude(content = JsonInclude.Include.NON_EMPTY)
        public Map<String, String> nonEmpty = Map.of("keep", "x", "skip", "");

        @JsonInclude(content = JsonInclude.Include.NON_DEFAULT)
        public Map<String, Integer> nonDefault = Map.of("keep", 1, "skip", 0);

        @JsonInclude(content = JsonInclude.Include.NON_ABSENT)
        public Map<String, Optional<String>> nonAbsent = Map.of(
                "keep", Optional.of("x"), "skip", Optional.empty());

        ValueFilteredBean() {
            nonNull.put("keep", "x");
            nonNull.put("skip", null);
        }
    }

    static class FilteredBean {
        @JsonFilter("mapFilter")
        public Map<String, Integer> values = new LinkedHashMap<>();

        FilteredBean() {
            values.put("keep", 1);
            values.put("skip", 2);
        }
    }

    @SuppressWarnings("serial")
    @JsonSerialize(using = CustomMapSerializer.class)
    static class CustomMap extends LinkedHashMap<String, Integer> { }

    static class CustomMapSerializer extends MapSerializer {
        CustomMapSerializer() {
            super(null, null, UNSPECIFIED_TYPE, UNSPECIFIED_TYPE, false,
                    null, null, null);
        }

        @Override
        public ValueSerializer<?> createContextual(SerializationContext ctxt, BeanProperty property) {
            return this;
        }

        @Override
        public void serializeWithoutTypeInfo(Map<?, ?> value, JsonGenerator gen,
                SerializationContext ctxt) {
            gen.writeNumberProperty("custom", 1);
        }
    }

    @SuppressWarnings("serial")
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.WRAPPER_ARRAY)
    @JsonTypeName("map")
    static class TypedMap extends LinkedHashMap<String, Integer> { }

    static class AnyGetterBean {
        public int regular = 1;

        @JsonAnyGetter
        public Map<String, Integer> entries() {
            return Map.of("extra", 2);
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();
    private final ObjectMapper SORTING_MAPPER = jsonMapperBuilder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .addModule(new SimpleModule().setDefaultNullKeySerializer(new NullKeySerializer()))
            .build();

    @Test
    void emptyMap() {
        assertMapSizes(MAPPER.writer(), Collections.emptyMap(), "{}",
                new ObjectSize(0, 0));
    }

    @Test
    void emptyMapWithFilteringAndSuppression() {
        assertMapSizes(MAPPER.writer(), new EmptyFilteredBean(), """
                {"values":{}}""", new ObjectSize(0, 0));
    }

    @Test
    void dynamicValuesIncludingNull() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("number", 1);
        map.put("string", "x");
        map.put("null", null);
        assertMapSizes(MAPPER.writerFor(new TypeReference<Map<String, Object>>() { }), map, """
                {"number":1,"string":"x","null":null}""", new ObjectSize(3, 3));
    }

    @Test
    void staticallyTypedValues() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("a", "x");
        map.put("b", null);
        assertMapSizes(MAPPER.writerFor(new TypeReference<Map<String, String>>() { }), map, """
                {"a":"x","b":null}""", new ObjectSize(2, 2));
    }

    @Test
    void polymorphicValues() {
        Map<String, TypedValue> map = new LinkedHashMap<>();
        map.put("a", new TypedValue(1));
        map.put("b", null);
        assertMapSizes(MAPPER.writerFor(new TypeReference<Map<String, TypedValue>>() { }), map, """
                {"a":{"@type":"typed","x":1},"b":null}""", new ObjectSize(2, 2));
    }

    @Test
    void sortedEntries() {
        Map<String, Integer> map = new LinkedHashMap<>();
        map.put("b", 2);
        map.put("a", 1);
        assertMapSizes(SORTING_MAPPER.writer(), map, """
                {"a":1,"b":2}""", new ObjectSize(2, 2));
    }

    @Test
    void sortedEntriesWithNullKey() {
        Map<String, Integer> map = new LinkedHashMap<>();
        // The first key must be comparable for sorting to take place.
        map.put("b", 2);
        map.put(null, 0);
        map.put("a", 1);
        assertMapSizes(SORTING_MAPPER.writer(), map, """
                {"null-key":0,"a":1,"b":2}""", new ObjectSize(3, 3));
    }

    @Test
    void sortedEntriesByPropertyAnnotation() {
        SortedBean bean = new SortedBean();
        bean.values.put("b", 2);
        bean.values.put("a", 1);
        assertMapSizes(MAPPER.writer(), bean, """
                {"values":{"a":1,"b":2}}""", new ObjectSize(2, 2));
    }

    @Test
    void sortedSizeUsesEntriesAfterOrdering() {
        // BigDecimal.compareTo() can return 0 for keys that are unequal by equals().
        Map<BigDecimal, String> map = new LinkedHashMap<>();
        map.put(new BigDecimal("1.0"), "first");
        map.put(new BigDecimal("1.00"), "second");
        assertEquals(2, map.size());
        assertMapSizes(SORTING_MAPPER.writer(), map, """
                {"1.0":"second"}""", new ObjectSize(1, 1));
    }

    // Size of concurrent Maps may change before entries are iterated over
    @Test
    void concurrentMapsWithoutSize() {
        assertMapSizes(MAPPER.writer(), new ConcurrentHashMap<>(Map.of("a", 1)), """
                {"a":1}""", new ObjectSize(UNKNOWN_SIZE, 1));
        assertMapSizes(MAPPER.writer(), new ConcurrentSkipListMap<>(Map.of("a", 1, "b", 2)), """
                {"a":1,"b":2}""", new ObjectSize(UNKNOWN_SIZE, 2));
    }

    // but copy made for sorting is stable
    @Test
    void sortedConcurrentMapWithSize() {
        assertMapSizes(SORTING_MAPPER.writer(), new ConcurrentHashMap<>(Map.of("b", 2, "a", 1)), """
                {"a":1,"b":2}""", new ObjectSize(2, 2));
    }

    @Test
    void sortingFailureBeforeObjectStart() {
        StringWriter out = new StringWriter();
        try (GeneratorSpy gen = new GeneratorSpy(SORTING_MAPPER.createGenerator(out))) {
            ObjectWriter writer = SORTING_MAPPER.writer(SerializationFeature.FAIL_ON_ORDER_MAP_BY_INCOMPARABLE_KEY);
            assertThrows(DatabindException.class, () -> writer.writeValue(gen, Map.of(new Object(), 1)));
            assertTrue(gen.objects.isEmpty());
        }
        assertEquals("", out.toString());
    }

    @Test
    void keyInclusionAndExclusion() {
        assertMapSizes(MAPPER.writer(), new KeyFilteredBean(), """
                {"ignored":{"keep":1},"included":{"keep":1}}""",
                new ObjectSize(UNKNOWN_SIZE, 1), new ObjectSize(UNKNOWN_SIZE, 1));
    }

    @Test
    void valueSuppression() {
        assertMapSizes(MAPPER.writer(), new ValueFilteredBean(), """
                {"nonNull":{"keep":"x"},"nonEmpty":{"keep":"x"},"nonDefault":{"keep":1},"nonAbsent":{"keep":"x"}}""",
                new ObjectSize(UNKNOWN_SIZE, 1), new ObjectSize(UNKNOWN_SIZE, 1),
                new ObjectSize(UNKNOWN_SIZE, 1), new ObjectSize(UNKNOWN_SIZE, 1));
    }

    @Test
    void propertyFilter() {
        ObjectWriter writer = MAPPER.writer(new SimpleFilterProvider()
                .addFilter("mapFilter", SimpleBeanPropertyFilter.filterOutAllExcept("keep")));
        assertMapSizes(writer, new FilteredBean(), """
                {"values":{"keep":1}}""", new ObjectSize(UNKNOWN_SIZE, 1));
    }

    @Test
    void sortedPreservesOriginalCurrentValue() {
        List<Object> seenCurrentValues = new ArrayList<>();
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .addModule(new SimpleModule().addSerializer(Integer.class, new ValueSerializer<Integer>() {
                    @Override
                    public void serialize(Integer value, JsonGenerator gen, SerializationContext ctxt) {
                        seenCurrentValues.add(gen.currentValue());
                        gen.writeNumber(value);
                    }
                }))
                .build();
        Map<String, Integer> original = new LinkedHashMap<>();
        original.put("b", 2);
        original.put("a", 1);
        assertMapSizes(mapper.writer(), original, """
                {"a":1,"b":2}""", new ObjectSize(2, 2));
        assertEquals(2, seenCurrentValues.size());
        assertSame(original, seenCurrentValues.get(0));
        assertSame(original, seenCurrentValues.get(1));
    }

    @Test
    void propertyFilterLookupSeesMapAsCurrentValue() {
        FilteredBean bean = new FilteredBean();
        List<Object> seenCurrentValues = new ArrayList<>();
        ObjectWriter writer = MAPPER.writer(new FilterProvider() {
            @Override
            public FilterProvider snapshot() {
                return this;
            }

            @Override
            public PropertyFilter findPropertyFilter(
                    SerializationContext ctxt, Object filterId, Object valueToFilter) {
                seenCurrentValues.add(ctxt.getGenerator().currentValue());
                return SimpleBeanPropertyFilter.filterOutAllExcept("keep");
            }
        });
        assertMapSizes(writer, bean, """
                {"values":{"keep":1}}""", new ObjectSize(UNKNOWN_SIZE, 1));
        assertEquals(1, seenCurrentValues.size());
        assertSame(bean.values, seenCurrentValues.get(0));
    }

    @Test
    void missingPropertyFilter() {
        ObjectWriter writer = MAPPER.writer(new SimpleFilterProvider().setFailOnUnknownId(false));
        assertMapSizes(writer, new FilteredBean(), """
                {"values":{"keep":1,"skip":2}}""", new ObjectSize(UNKNOWN_SIZE, 2));
    }

    @Test
    void customMapSerializer() {
        CustomMap map = new CustomMap();
        assertMapSizes(MAPPER.writer(), map, """
                {"custom":1}""", new ObjectSize(UNKNOWN_SIZE, 1));
        map.put("a", 1);
        map.put("b", 2);
        assertMapSizes(MAPPER.writer(), map, """
                {"custom":1}""", new ObjectSize(UNKNOWN_SIZE, 1));
    }

    @Test
    void mapWithTypeInfo() {
        TypedMap map = new TypedMap();
        map.put("b", 2);
        map.put("a", 1);
        assertMapSizes(SORTING_MAPPER.writerFor(TypedMap.class), map, """
                ["map",{"a":1,"b":2}]""", new ObjectSize(UNKNOWN_SIZE, 2));
    }

    @Test
    void anyGetter() {
        GeneratorSpy gen = serialize(MAPPER.writer(), new AnyGetterBean(), """
                {"regular":1,"extra":2}""");
        assertEquals(1, gen.objects.size());
        assertEquals(UNKNOWN_SIZE, gen.objects.get(0).declared);
        assertEquals(2, gen.objects.get(0).actual);
        assertTrue(gen.mapSizes().isEmpty());
    }

    private void assertMapSizes(ObjectWriter writer, Object value, String expectedJson,
            ObjectSize... expectedSizes) {
        assertEquals(List.of(expectedSizes), serialize(writer, value, expectedJson).mapSizes());
    }

    private GeneratorSpy serialize(ObjectWriter writer, Object value, String expectedJson) {
        StringWriter out = new StringWriter();
        GeneratorSpy gen = new GeneratorSpy(MAPPER.createGenerator(out));
        try (gen) {
            writer.writeValue(gen, value);
            assertTrue(gen.openObjects.isEmpty());
            for (ObjectWrite write : gen.objects) {
                if (write.declared != UNKNOWN_SIZE) {
                    assertEquals(write.declared, write.actual);
                }
            }
        }
        assertEquals(expectedJson, out.toString());
        return gen;
    }
}
