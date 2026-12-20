package tools.jackson.databind.deser.jdk;

import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.*;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.jsontype.TypeDeserializer;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * Tests for {@link MapEntryDeserializer} and its POJOWrapped variant.
 */
public class MapEntryDeserializationTest extends DatabindTestUtil
{
    static class EntryHolder {
        public Map.Entry<String, Integer> entry;
    }

    static class PojoFormatEntryHolder {
        @JsonFormat(shape = JsonFormat.Shape.POJO)
        public Map.Entry<String, Integer> entry;
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    /*
    /**********************************************************
    /* Tests for internal state of POJOWrapped variant
    /**********************************************************
     */

    @Test
    public void pojoWrappedWithResolvedKeepsTypeDeserializersApart()
    {
        JavaType type = MAPPER.getTypeFactory().constructType(
                new TypeReference<Map.Entry<String, Integer>>() { });
        TypeDeserializer keyTypeDeser = mock(TypeDeserializer.class);
        TypeDeserializer valueTypeDeser = mock(TypeDeserializer.class);

        MapEntryDeserializer.POJOWrappedDeserializer resolved =
                new MapEntryDeserializer.POJOWrappedDeserializer(type)
                    .withResolved(null, keyTypeDeser, null, valueTypeDeser, null);

        assertSame(keyTypeDeser, resolved._keyTypeDeserializer);
        assertSame(valueTypeDeser, resolved._valueTypeDeserializer);
    }

    /*
    /**********************************************************
    /* Tests for default (natural) format
    /**********************************************************
     */

    @Test
    public void naturalFormat() throws Exception
    {
        assertEquals(_entry("foo", 42), MAPPER.readValue(a2q("{'foo':42}"),
                new TypeReference<Map.Entry<String, Integer>>() { }));
        assertEquals(_entry("key", "value"), MAPPER.readValue(a2q("{'key':'value'}"),
                new TypeReference<Map.Entry<String, String>>() { }));
        assertEquals(_entry(123, "hello"), MAPPER.readValue(a2q("{'123':'hello'}"),
                new TypeReference<Map.Entry<Integer, String>>() { }));
        assertEquals(_entry("key", null), MAPPER.readValue(a2q("{'key':null}"),
                new TypeReference<Map.Entry<String, String>>() { }));

        // As property
        EntryHolder holder = MAPPER.readValue(a2q("{'entry':{'abc':99}}"), EntryHolder.class);
        assertEquals(_entry("abc", 99), holder.entry);

        // List of entries
        assertEquals(List.of(_entry("a", 1), _entry("b", 2), _entry("c", 3)),
                MAPPER.readValue(a2q("[{'a':1},{'b':2},{'c':3}]"),
                        new TypeReference<List<Map.Entry<String, Integer>>>() { }));

        // Complex value types
        Map.Entry<String, StringWrapper> result = MAPPER.readValue(
                a2q("{'key':{'str':'wrapped'}}"),
                new TypeReference<Map.Entry<String, StringWrapper>>() { });
        assertEquals("key", result.getKey());
        assertEquals("wrapped", result.getValue().str);
        assertEquals(_entry("nums", Arrays.asList(1, 2, 3)), MAPPER.readValue(a2q("{'nums':[1,2,3]}"),
                new TypeReference<Map.Entry<String, List<Integer>>>() { }));

        // Round-trip
        Map.Entry<String, Integer> orig = _entry("test", 123);
        assertEquals(orig, MAPPER.readValue(MAPPER.writeValueAsString(orig),
                new TypeReference<Map.Entry<String, Integer>>() { }));
    }

    @Test
    public void naturalFormatFailures() throws Exception
    {
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue(a2q("{}"),
                    new TypeReference<Map.Entry<String, Integer>>() { }),
                "Should not pass with empty object");
        verifyException(e, "Cannot deserialize");

        e = assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue(a2q("{'a':1,'b':2}"),
                    new TypeReference<Map.Entry<String, Integer>>() { }),
                "Should not pass with multiple entries");
        verifyException(e, "more than one entry");
    }

    /*
    /**********************************************************
    /* Tests for POJO-wrapped format
    /**********************************************************
     */

    @Test
    public void pojoWrappedFormat() throws Exception
    {
        assertEquals(_entry("myKey", 55), MAPPER.readValue(
                a2q("{'entry':{'key':'myKey','value':55}}"), PojoFormatEntryHolder.class).entry);
        assertEquals(_entry("k", null), MAPPER.readValue(
                a2q("{'entry':{'key':'k','value':null}}"), PojoFormatEntryHolder.class).entry);
        assertEquals(_entry(null, 10), MAPPER.readValue(
                a2q("{'entry':{'key':null,'value':10}}"), PojoFormatEntryHolder.class).entry);
    }

    private static <K, V> Map.Entry<K, V> _entry(K key, V value) {
        return new AbstractMap.SimpleEntry<>(key, value);
    }
}
