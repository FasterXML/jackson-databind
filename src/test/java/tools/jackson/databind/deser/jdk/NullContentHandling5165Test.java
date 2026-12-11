package tools.jackson.databind.deser.jdk;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

import tools.jackson.core.JsonParser;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.exc.InvalidNullException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// For [databind#5139] and [databind#5165]:
// Tests for null content handling across Collection, Map, Object array,
// String array, and String collection deserializers.
public class NullContentHandling5165Test
    extends DatabindTestUtil
{
    // Custom deserializer that converts empty strings to null
    static class EmptyStringToNullDeserializer extends StdDeserializer<String> {
        public EmptyStringToNullDeserializer() {
            super(String.class);
        }

        @Override
        public String deserialize(JsonParser p, DeserializationContext ctxt) {
            String value = p.getValueAsString();
            if (value != null && value.isEmpty()) {
                return null;
            }
            return value;
        }
    }

    // [databind#5139]
    static class CollectionDst {
        private List<Integer> list;

        public List<Integer> getList() {
            return list;
        }

        public void setList(List<Integer> list) {
            this.list = list;
        }
    }

    // [databind#5165]
    static class MapDst {
        private Map<String, Integer> map;

        public Map<String, Integer> getMap() {
            return map;
        }

        public void setMap(Map<String, Integer> map) {
            this.map = map;
        }
    }

    // [databind#5165]
    static class ObjectArrayDst {
        public Integer[] array;
    }

    // [databind#5165]
    static class StringArrayDst {
        public String[] array;
    }

    // [databind#5165]
    static class StringCollectionDst {
        public List<String> list;
    }

    private static ObjectMapper mapperWith(Nulls contentNulls, boolean customStringDeser) {
        JsonMapper.Builder b = JsonMapper.builder()
                .changeDefaultNullHandling(n -> JsonSetter.Value.forContentNulls(contentNulls));
        if (customStringDeser) {
            b = b.addModule(new SimpleModule()
                    .addDeserializer(String.class, new EmptyStringToNullDeserializer()));
        }
        return b.build();
    }

    /*
    /**********************************************************************
    /* Test methods, [databind#5139], [databind#5165]
    /**********************************************************************
     */

    @Test
    public void nullsFail() {
        final ObjectMapper mapper = mapperWith(Nulls.FAIL, false);

        // Collection [databind#5139]
        assertThrows(InvalidNullException.class,
                () -> mapper.readValue("{\"list\":[\"\"]}", new TypeReference<CollectionDst>(){}));
        // Map
        assertThrows(InvalidNullException.class,
                () -> mapper.readValue("{\"map\":{\"key\":\"\"}}", new TypeReference<MapDst>(){}));
        // Object array
        // NOTE! Relies on default coercion of "" into `null` for `Integer`s...
        assertThrows(InvalidNullException.class,
                () -> mapper.readValue("{\"array\":[\"\"]}", ObjectArrayDst.class));

        final ObjectMapper customMapper = mapperWith(Nulls.FAIL, true);
        // String array
        assertThrows(InvalidNullException.class,
                () -> customMapper.readValue("{\"array\":[\"\"]}", StringArrayDst.class));
        // String collection
        assertThrows(InvalidNullException.class,
                () -> customMapper.readValue("{\"list\":[\"\"]}", StringCollectionDst.class));
    }

    @Test
    public void nullsSkip() throws Exception {
        final ObjectMapper mapper = mapperWith(Nulls.SKIP, false);

        // Collection [databind#5139]
        CollectionDst dst = mapper.readValue("{\"list\":[\"\"]}", new TypeReference<CollectionDst>() {});
        assertTrue(dst.getList().isEmpty());
        // Map
        MapDst mapDst = mapper.readValue("{\"map\":{\"key\":\"\"}}", new TypeReference<MapDst>() {});
        assertTrue(mapDst.getMap().isEmpty());
        // Object array
        ObjectArrayDst arrayDst = mapper.readValue("{\"array\":[\"\"]}", ObjectArrayDst.class);
        // NOTE! Relies on default coercion of "" into `null` for `Integer`s...
        assertEquals(0, arrayDst.array.length, "Null values should be skipped");

        final ObjectMapper customMapper = mapperWith(Nulls.SKIP, true);
        // String array
        StringArrayDst stringArrayDst = customMapper.readValue("{\"array\":[\"\"]}", StringArrayDst.class);
        assertEquals(0, stringArrayDst.array.length, "Null values should be skipped");
        // String collection
        StringCollectionDst stringListDst = customMapper.readValue("{\"list\":[\"\"]}",
                StringCollectionDst.class);
        assertTrue(stringListDst.list.isEmpty(), "Null values should be skipped");
    }

    @Test
    public void nullsVanillaStringArray() {
        ObjectMapper mapper = sharedMapper();
        String[] arr = mapper.readValue("[ ]", String[].class);
        assertEquals(0, arr.length);

        arr = mapper.readValue("[null ]", String[].class);
        assertEquals(1, arr.length);
        assertNull(arr[0]);

        arr = mapper.readValue("[ \"abc\", null ]", String[].class);
        assertEquals(2, arr.length);
        assertEquals("abc", arr[0]);
        assertNull(arr[1]);
    }
}
