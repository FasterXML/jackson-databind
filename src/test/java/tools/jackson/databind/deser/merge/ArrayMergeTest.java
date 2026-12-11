package tools.jackson.databind.deser.merge;

import java.util.Date;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonMerge;
import com.fasterxml.jackson.annotation.OptBoolean;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.*;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.*;

public class ArrayMergeTest
{
    static class MergedX<T>
    {
        @JsonMerge(OptBoolean.TRUE)
        public T value;

        public MergedX(T v) { value = v; }
        protected MergedX() { }
    }

    // [databind#4121]
    static class Merged4121
    {
        @JsonMerge(OptBoolean.TRUE)
        public Date[] value;
    }

    /*
    /********************************************************
    /* Test methods
    /********************************************************
     */

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            // 26-Oct-2016, tatu: Make sure we'll report merge problems by default
            .disable(MapperFeature.IGNORE_MERGE_FOR_UNMERGEABLE)
            .build();

    @Test
    public void testObjectArrayMerging() throws Exception
    {
        MergedX<Object[]> input = new MergedX<Object[]>(new Object[] {
                "foo"
        });
        final JavaType type = MAPPER.getTypeFactory().constructType(new TypeReference<MergedX<Object[]>>() {});
        MergedX<Object[]> result = MAPPER.readerFor(type)
                .withValueToUpdate(input)
                .readValue(a2q("{'value':['bar']}"));
        assertSame(input, result);
        assertEquals(2, result.value.length);
        assertEquals("foo", result.value[0]);
        assertEquals("bar", result.value[1]);

        // and with one trick
        result = MAPPER.readerFor(type)
                .with(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
                .withValueToUpdate(input)
                .readValue(a2q("{'value':'zap'}"));
        assertSame(input, result);
        assertEquals(3, result.value.length);
        assertEquals("foo", result.value[0]);
        assertEquals("bar", result.value[1]);
        assertEquals("zap", result.value[2]);
    }

    // [databind#4121]
    @Test
    public void testComponentTypeArrayMerging() throws Exception
    {
        Merged4121 input = new Merged4121();
        input.value = new Date[] {new Date(1000L)};
        Merged4121 result = MAPPER.readerFor(Merged4121.class)
                .withValueToUpdate(input)
                .readValue(a2q("{'value':[2000]}"));
        assertSame(input, result);
        assertEquals(2, result.value.length);
        assertEquals(1000L, result.value[0].getTime());
        assertEquals(2000L, result.value[1].getTime());

        // and with one trick
        result = MAPPER.readerFor(Merged4121.class)
                .with(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
                .withValueToUpdate(input)
                .readValue(a2q("{'value':3000}"));
        assertSame(input, result);
        assertEquals(3, result.value.length);
        assertEquals(1000L, result.value[0].getTime());
        assertEquals(2000L, result.value[1].getTime());
        assertEquals(3000L, result.value[2].getTime());
    }

    @Test
    public void testStringArrayMerging() throws Exception
    {
        assertArrayEquals(new String[] { "foo", "bar" },
                _merge(new TypeReference<MergedX<String[]>>() {}, new String[] { "foo" },
                        "{'value':['bar']}"));
    }

    @Test
    public void primitiveArrayMerging() throws Exception
    {
        assertArrayEquals(new boolean[] { true, false, true },
                _merge(new TypeReference<MergedX<boolean[]>>() {}, new boolean[] { true, false },
                        "{'value':[true]}"));
        assertArrayEquals(new byte[] { 1, 2, 4, 6, 0 },
                _merge(MAPPER.readerFor(new TypeReference<MergedX<byte[]>>() {})
                        .without(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES),
                        new byte[] { 1, 2 }, "{'value':[4, 6.0, null]}"));
        assertArrayEquals(new short[] { 1, 2, 4, 6 },
                _merge(new TypeReference<MergedX<short[]>>() {}, new short[] { 1, 2 },
                        "{'value':[4, 6]}"));
        assertArrayEquals(new char[] { 'a', 'b', 'c' },
                _merge(new TypeReference<MergedX<char[]>>() {}, new char[] { 'a', 'b' },
                        "{'value':['c']}"));
        // also some variation
        assertArrayEquals(new char[] { 'c' },
                _merge(new TypeReference<MergedX<char[]>>() {}, new char[] { },
                        "{'value':['c']}"));
        assertArrayEquals(new int[] { 1, 2, 4, 6 },
                _merge(new TypeReference<MergedX<int[]>>() {}, new int[] { 1, 2 },
                        "{'value':[4, 6]}"));
        assertArrayEquals(new int[] { 3, 4, 6 },
                _merge(new TypeReference<MergedX<int[]>>() {}, new int[] { 3, 4, 6 },
                        "{'value':[ ]}"));
        assertArrayEquals(new long[] { 1, 2, 4, 6 },
                _merge(new TypeReference<MergedX<long[]>>() {}, new long[] { 1, 2 },
                        "{'value':[4, 6]}"));
    }

    private <T> T _merge(TypeReference<MergedX<T>> type, T initial, String json) throws Exception
    {
        return _merge(MAPPER.readerFor(type), initial, json);
    }

    private <T> T _merge(ObjectReader r, T initial, String json) throws Exception
    {
        MergedX<T> input = new MergedX<T>(initial);
        MergedX<T> result = r.withValueToUpdate(input).readValue(a2q(json));
        assertSame(input, result);
        return result.value;
    }
}
