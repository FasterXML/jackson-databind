package tools.jackson.databind.ser.jdk;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.*;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.SimpleBeanPropertyFilter;
import tools.jackson.databind.ser.std.SimpleFilterProvider;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

// [databind#6682]: `null`-keyed entry must get same handling as other entries with
// `ORDER_MAP_ENTRIES_BY_KEYS`
public class MapSerializationSortedNullKeyTest extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonTypeName("A")
    static class TypedValue {
        public int x;

        TypedValue(int x) { this.x = x; }
    }

    static class TypedBean {
        public Map<String, TypedValue> values;

        TypedBean(Map<String, TypedValue> values) { this.values = values; }
    }

    static class FilteredBean {
        @JsonFilter("f")
        public Map<String, Integer> values;

        FilteredBean(Map<String, Integer> values) { this.values = values; }
    }

    static class IncludedBean {
        @JsonIncludeProperties({ "a" })
        public Map<String, Integer> values;

        IncludedBean(Map<String, Integer> values) { this.values = values; }
    }

    @JsonFilter("f")
    static class FilteredAnyBean {
        private final Map<String, Integer> _values;

        FilteredAnyBean(Map<String, Integer> values) { _values = values; }

        @JsonAnyGetter
        public Map<String, Integer> any() { return _values; }
    }

    static class NullKeySerializer extends ValueSerializer<Object> {
        @Override
        public void serialize(Object value, JsonGenerator g, SerializationContext ctxt) {
            g.writeName("");
        }
    }

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .addModule(new SimpleModule()
                    .setDefaultNullKeySerializer(new NullKeySerializer()))
            .build();

    @Test
    public void testPolymorphicValueWithHashMap() throws Exception {
        _testPolymorphicValue(_map(new TypedValue(2), new TypedValue(0), new TypedValue(1)));
    }

    @Test
    public void testPolymorphicValueWithNonHashMap() throws Exception {
        _testPolymorphicValue(Collections.unmodifiableMap(
                _map(new TypedValue(2), new TypedValue(0), new TypedValue(1))));
    }

    @Test
    public void testFilterWithHashMap() throws Exception {
        _testFilter(_map(2, 0, 1));
    }

    @Test
    public void testFilterWithNonHashMap() throws Exception {
        _testFilter(Collections.unmodifiableMap(_map(2, 0, 1)));
    }

    @Test
    public void testIncludePropertiesWithHashMap() throws Exception {
        _testIncludeProperties(_map(2, 0, 1));
    }

    @Test
    public void testIncludePropertiesWithNonHashMap() throws Exception {
        _testIncludeProperties(Collections.unmodifiableMap(_map(2, 0, 1)));
    }

    @Test
    public void testFilteredAnyGetterWithHashMap() throws Exception {
        _testFilteredAnyGetter(_map(2, 0, 1));
    }

    @Test
    public void testFilteredAnyGetterWithNonHashMap() throws Exception {
        _testFilteredAnyGetter(Collections.unmodifiableMap(_map(2, 0, 1)));
    }

    private void _testPolymorphicValue(Map<String, TypedValue> map) throws Exception
    {
        assertEquals(a2q("{'values':{'':{'@type':'A','x':0},"
                +"'a':{'@type':'A','x':1},'b':{'@type':'A','x':2}}}"),
                MAPPER.writeValueAsString(new TypedBean(map)));
    }

    private void _testFilter(Map<String, Integer> map) throws Exception
    {
        ObjectWriter w = MAPPER.writer(new SimpleFilterProvider()
                .addFilter("f", SimpleBeanPropertyFilter.filterOutAllExcept("a")));
        assertEquals(a2q("{'values':{'a':1}}"),
                w.writeValueAsString(new FilteredBean(map)));
    }

    // Entries of filtered any-getter are sorted separately from regular Maps
    private void _testFilteredAnyGetter(Map<String, Integer> map) throws Exception
    {
        ObjectWriter w = MAPPER.writer(new SimpleFilterProvider()
                .addFilter("f", SimpleBeanPropertyFilter.filterOutAllExcept("a")));
        assertEquals(a2q("{'a':1}"), w.writeValueAsString(new FilteredAnyBean(map)));
    }

    private void _testIncludeProperties(Map<String, Integer> map) throws Exception
    {
        assertEquals(a2q("{'values':{'a':1}}"),
                MAPPER.writeValueAsString(new IncludedBean(map)));
    }

    // NOTE: sorting is skipped if the first key is `null`, so must not be first
    static <T> Map<String, T> _map(T b, T nullKeyed, T a)
    {
        Map<String, T> map = new LinkedHashMap<>();
        map.put("b", b);
        map.put(null, nullKeyed);
        map.put("a", a);
        return map;
    }
}
