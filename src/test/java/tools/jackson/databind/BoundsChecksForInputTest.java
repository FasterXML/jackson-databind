package tools.jackson.databind;

import java.lang.reflect.Array;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.core.exc.StreamReadException;

import static org.junit.jupiter.api.Assertions.fail;

import static tools.jackson.databind.testutil.DatabindTestUtil.newJsonMapper;
import static tools.jackson.databind.testutil.DatabindTestUtil.verifyException;

// Tests for verifying [databind#3572]
public class BoundsChecksForInputTest
{
    interface ArrayBackedCreation<T> {
        void call(T data, int offset, int len) throws Exception;
    }

    private final ObjectMapper MAPPER = newJsonMapper();
    private final ObjectReader OBJ_READER = MAPPER.reader();

    @Test
    public void testBoundsWithByteArrayInput() throws Exception {
        final JavaType TYPE = MAPPER.constructType(String.class);
        List<ArrayBackedCreation<byte[]>> creators = List.of(
                (data,offset,len)->MAPPER.createParser(data, offset, len),
                (data,offset,len)->OBJ_READER.createParser(data, offset, len),
                (data,offset,len)->MAPPER.readTree(data, offset, len),
                (data,offset,len)->MAPPER.readValue(data, offset, len, Object.class),
                (data,offset,len)->OBJ_READER.readValue(data, offset, len),
                (data,offset,len)->MAPPER.readValue(data, offset, len, TYPE));
        for (ArrayBackedCreation<byte[]> creator : creators) {
            _testBounds(creator, new byte[10], "byte[]");
        }
    }

    @Test
    public void testBoundsWithCharArrayInput() throws Exception {
        List<ArrayBackedCreation<char[]>> creators = List.of(
                (data,offset,len)->MAPPER.createParser(data, offset, len),
                (data,offset,len)->OBJ_READER.createParser(data, offset, len));
        for (ArrayBackedCreation<char[]> creator : creators) {
            _testBounds(creator, new char[10], "char[]");
        }
    }

    private <T> void _testBounds(ArrayBackedCreation<T> creator, T data, String desc)
        throws Exception
    {
        _testBounds(creator, data, -1, 1, desc);
        _testBounds(creator, data, 4, -1, desc);
        _testBounds(creator, data, 4, -6, desc);
        _testBounds(creator, data, 9, 5, desc);
        // and the integer overflow, too
        _testBounds(creator, data, Integer.MAX_VALUE, 4, desc);
        _testBounds(creator, data, Integer.MAX_VALUE, Integer.MAX_VALUE, desc);
        // and null checks too
        _testBounds(creator, null, 0, 3, desc);
    }

    private <T> void _testBounds(ArrayBackedCreation<T> creator,
            T data, int offset, int len, String desc) throws Exception
    {
        try {
            creator.call(data, offset, len);
            fail("Should not pass");
        } catch (IllegalArgumentException e) {
            // If it gets to TokenStreamFactory we'll have:
            // verifyException(e, "Invalid `byte[]` argument: `null`");
            // But ObjectMapper/ObjectReader use different exception
            verifyException(e, "argument \"");
            verifyException(e, "is null");
        } catch (StreamReadException e) {
            verifyException(e, "Invalid 'offset'");
            verifyException(e, "'len'");
            verifyException(e, "arguments for `"+desc+"` of length "+Array.getLength(data));
        }
    }
}
