package tools.jackson.databind.ser.jdk;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonFilter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonIncludeProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.SimpleBeanPropertyFilter;
import tools.jackson.databind.ser.std.SimpleFilterProvider;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapKeyInclusion6282Test extends DatabindTestUtil
{
    enum Key {
        A,
        @JsonProperty("custom-b")
        B
    }

    static class FilteredMaps {
        @JsonIgnoreProperties("custom-b")
        public Map<Key, String> omittedEnum = Map.of(Key.A, "a", Key.B, "b");

        @JsonIncludeProperties("custom-b")
        public Map<Key, String> includedEnum = Map.of(Key.A, "a", Key.B, "b");

        @JsonIgnoreProperties("2")
        @JsonInclude(content = JsonInclude.Include.NON_NULL)
        public Map<Integer, String> integers = new LinkedHashMap<>();

        FilteredMaps() {
            integers.put(1, "a");
            integers.put(2, "b");
            integers.put(3, null);
        }
    }

    static class CustomKeys {
        @JsonSerialize(keyUsing = PrefixedKeySerializer.class)
        @JsonIncludeProperties("key-7")
        public Map<Integer, String> entries = Map.of(7, "keep", 9, "drop");
    }

    static class PrefixedKeySerializer extends ValueSerializer<Integer> {
        @Override
        public void serialize(Integer value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeName("key-" + value);
        }
    }

    static class PropertyFilteredMaps {
        @JsonFilter("entries")
        @JsonIncludeProperties("1")
        public Map<Integer, String> included = entriesWithNull();

        @JsonFilter("entries")
        @JsonIgnoreProperties("2")
        public Map<Integer, String> omitted = entriesWithNull();
    }

    @JsonFilter("entries")
    static class FilteredAnyKeys {
        @JsonAnyGetter
        @JsonIncludeProperties("1")
        public Map<Integer, String> extra = entriesWithNull();
    }

    @JsonTypeName("sample")
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    static class TypedValue {
        public int number = 1;
    }

    static class TypedMap {
        @JsonIgnoreProperties("2")
        public Map<Integer, TypedValue> entries = new LinkedHashMap<>();

        TypedMap() {
            entries.put(1, new TypedValue());
            entries.put(2, new TypedValue());
            entries.put(null, new TypedValue());
        }
    }

    static class NullKeySerializer extends ValueSerializer<Object> {
        @Override
        public void serialize(Object key, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeName("missing");
        }
    }

    static class EmptyKeySerializer extends ValueSerializer<Integer> {
        @Override
        public void serialize(Integer key, JsonGenerator gen, SerializationContext ctxt) { }
    }

    static class InvalidKeyMap {
        @JsonSerialize(keyUsing = EmptyKeySerializer.class)
        @JsonIgnoreProperties("two")
        public Map<Integer, String> entries = Map.of(1, "a");
    }

    private static Map<Integer, String> entriesWithNull() {
        Map<Integer, String> entries = new LinkedHashMap<>();
        entries.put(1, "a");
        entries.put(2, "b");
        entries.put(null, "null key");
        return entries;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    void filtersEnumsAndIntegersBySerializedName() {
        assertEquals(MAPPER.readTree(a2q("""
                {
                  'omittedEnum': {'A':'a'},
                  'includedEnum': {'custom-b':'b'},
                  'integers': {'1':'a'}
                }
                """)), MAPPER.valueToTree(new FilteredMaps()));
    }

    @Test
    void filtersNamesWrittenByCustomKeySerializers() {
        assertEquals(MAPPER.readTree(a2q("{'entries':{'key-7':'keep'}}")),
                MAPPER.valueToTree(new CustomKeys()));
    }

    @Test
    void combinesPropertyFiltersWithNameAndNullKeyFiltering() {
        ObjectMapper mapper = jsonMapperBuilder()
                .filterProvider(new SimpleFilterProvider()
                        .addFilter("entries", SimpleBeanPropertyFilter.serializeAll()))
                .addModule(new SimpleModule().setDefaultNullKeySerializer(new NullKeySerializer()))
                .build();
        assertEquals(mapper.readTree(a2q("""
                {'included':{'1':'a'},'omitted':{'1':'a','missing':'null key'}}
                """)), mapper.valueToTree(new PropertyFilteredMaps()));
        assertEquals(mapper.readTree(a2q("{'1':'a'}")),
                mapper.valueToTree(new FilteredAnyKeys()));
    }

    @Test
    void filtersKeysWithPolymorphicValues() {
        ObjectMapper mapper = jsonMapperBuilder()
                .addModule(new SimpleModule().setDefaultNullKeySerializer(new NullKeySerializer()))
                .build();
        assertEquals(mapper.readTree(a2q("""
                {'entries':{'1':{'type':'sample','number':1},'missing':{'type':'sample','number':1}}}
                """)), mapper.valueToTree(new TypedMap()));
    }

    @Test
    void reportsKeySerializersThatEmitNoName() {
        InvalidDefinitionException error = assertThrows(InvalidDefinitionException.class,
                () -> MAPPER.writeValueAsString(new InvalidKeyMap()));
        assertTrue(error.getMessage().contains("Map key serializer did not write a property name"));
    }
}
