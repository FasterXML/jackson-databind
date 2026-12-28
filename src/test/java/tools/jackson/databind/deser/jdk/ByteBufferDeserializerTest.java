package tools.jackson.databind.deser.jdk;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import tools.jackson.core.Base64Variants;
import tools.jackson.databind.*;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link ByteBufferDeserializer}.
 */
public class ByteBufferDeserializerTest extends DatabindTestUtil
{
    static class ByteBufferBean {
        public ByteBuffer data;
    }

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void rootValueByteBuffers() throws Exception
    {
        // Base64 for "hello" is "aGVsbG8="
        assertArrayEquals("hello".getBytes(StandardCharsets.UTF_8),
                _bytes(MAPPER.readValue(q("aGVsbG8="), ByteBuffer.class)));
        // Base64 for empty byte array is ""
        assertEquals(0, MAPPER.readValue(q(""), ByteBuffer.class).remaining());

        // Round-trips, small and large
        byte[] largeData = new byte[10000];
        for (int i = 0; i < largeData.length; i++) {
            largeData[i] = (byte) (i & 0xFF);
        }
        for (byte[] original : new byte[][] {
                "ByteBuffer round-trip test data".getBytes(StandardCharsets.UTF_8),
                largeData
        }) {
            String json = MAPPER.writeValueAsString(ByteBuffer.wrap(original));
            assertArrayEquals(original, _bytes(MAPPER.readValue(json, ByteBuffer.class)));
        }

        // [databind#239]
        byte[] INPUT = new byte[] { 1, 3, 9, -1, 6 };
        String json = MAPPER.writeValueAsString(INPUT);
        assertArrayEquals(INPUT, _bytes(MAPPER.readValue(json, ByteBuffer.class)));
    }

    // [databind#6725]
    @Test
    public void byteBufferWithBase64Variant() throws Exception
    {
        ByteBuffer result = MAPPER.reader(Base64Variants.MODIFIED_FOR_URL)
                .forType(ByteBuffer.class)
                .readValue(q("-_8"));
        assertEquals(ByteBuffer.wrap(new byte[] { -5, -1 }), result);
    }

    @Test
    public void byteBufferAsProperty() throws Exception
    {
        // Base64 for [1,2,3] is "AQID"
        ByteBufferBean bean = MAPPER.readValue(
                a2q("{'data':'AQID'}"), ByteBufferBean.class);
        assertArrayEquals(new byte[] { 1, 2, 3 }, _bytes(bean.data));

        // and round-trip
        ByteBufferBean input = new ByteBufferBean();
        input.data = ByteBuffer.wrap(new byte[] { 10, 20, 30, 40 });
        String json = MAPPER.writeValueAsString(input);
        ByteBufferBean result = MAPPER.readValue(json, ByteBufferBean.class);
        assertArrayEquals(new byte[] { 10, 20, 30, 40 }, _bytes(result.data));
    }

    private static byte[] _bytes(ByteBuffer bb) {
        assertNotNull(bb);
        byte[] bytes = new byte[bb.remaining()];
        bb.get(bytes);
        assertEquals(0, bb.remaining());
        return bytes;
    }

}
