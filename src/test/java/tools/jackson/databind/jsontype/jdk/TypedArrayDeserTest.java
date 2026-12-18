package tools.jackson.databind.jsontype.jdk;

import java.util.ArrayList;
import java.util.LinkedList;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class TypedArrayDeserTest
    extends DatabindTestUtil
{
    /*
    /**********************************************************
    /* Helper types
    /**********************************************************
     */

    /**
     * Let's claim we need type here too (although we won't
     * really use any sub-classes)
     */
    @SuppressWarnings("serial")
    @JsonTypeInfo(use=JsonTypeInfo.Id.CLASS, include=JsonTypeInfo.As.WRAPPER_ARRAY)
    static class TypedList<T> extends ArrayList<T> { }

    @SuppressWarnings("serial")
    @JsonTypeInfo(use=JsonTypeInfo.Id.CLASS, include=JsonTypeInfo.As.PROPERTY)
    static class TypedListAsProp<T> extends ArrayList<T> { }

    @SuppressWarnings("serial")
    @JsonTypeInfo(use=JsonTypeInfo.Id.CLASS, include=JsonTypeInfo.As.WRAPPER_OBJECT)
    static class TypedListAsWrapper<T> extends LinkedList<T> { }

    // Mix-in to force wrapper for things like primitive arrays
    @JsonTypeInfo(use=JsonTypeInfo.Id.CLASS, include=JsonTypeInfo.As.WRAPPER_OBJECT)
    interface WrapperMixIn { }

    /*
    /**********************************************************
    /* Unit tests, Lists
    /**********************************************************
     */

    @Test
    public void testTypedLists() throws Exception
    {
        ObjectMapper m = newJsonMapper();
        // uses WRAPPER_OBJECT inclusion
        String JSON = "{\""+TypedListAsWrapper.class.getName()+"\":[4,5, 6]}";
        JavaType type = defaultTypeFactory().constructCollectionType(TypedListAsWrapper.class, Integer.class);
        TypedListAsWrapper<Integer> result = m.readValue(JSON, type);
        assertNotNull(result);
        assertEquals(3, result.size());
        assertEquals(Integer.valueOf(4), result.get(0));
        assertEquals(Integer.valueOf(5), result.get(1));
        assertEquals(Integer.valueOf(6), result.get(2));

        // Similar to above, but this time let's request adding type info
        // as property. That would not work (since there's no JSON Object to
        // add property in), so it will basically be same as using WRAPPER_ARRAY
        JSON = "[\""+TypedListAsProp.class.getName()+"\",[true, false]]";
        type = defaultTypeFactory().constructCollectionType(TypedListAsProp.class, Boolean.class);
        TypedListAsProp<Object> propResult = m.readValue(JSON, type);
        assertNotNull(propResult);
        assertEquals(2, propResult.size());
        assertEquals(Boolean.TRUE, propResult.get(0));
        assertEquals(Boolean.FALSE, propResult.get(1));

        // uses OBJECT_ARRAY, works just fine
        JSON = "{\""+TypedListAsWrapper.class.getName()+"\":[1, 3]}";
        type = defaultTypeFactory().constructCollectionType(TypedListAsWrapper.class, Long.class);
        TypedListAsWrapper<Object> longResult = m.readValue(JSON, type);
        assertNotNull(longResult);
        assertEquals(2, longResult.size());
        assertEquals(Long.class, longResult.get(0).getClass());
        assertEquals(Long.valueOf(1), longResult.get(0));
        assertEquals(Long.class, longResult.get(1).getClass());
        assertEquals(Long.valueOf(3), longResult.get(1));
    }

    /*
    /**********************************************************
    /* Unit tests, primitive arrays
    /**********************************************************
     */

    @Test
    public void testLongArray() throws Exception
    {
        // use class name, WRAPPER_OBJECT
        ObjectMapper mapper = jsonMapperBuilder()
                .addMixIn(long[].class, WrapperMixIn.class)
                .build();
        String JSON = "{\""+long[].class.getName()+"\":[5, 6, 7]}";
        long[] value = mapper.readValue(JSON, long[].class);
        assertNotNull(value);
        assertEquals(3, value.length);
        assertArrayEquals(new long[] { 5L, 6L, 7L} , value);
    }
}
