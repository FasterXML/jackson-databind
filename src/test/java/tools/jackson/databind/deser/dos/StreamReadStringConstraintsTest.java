package tools.jackson.databind.deser.dos;

import org.junit.jupiter.api.Test;

import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.newJsonMapper;

/**
 * Tests for <a href="https://github.com/FasterXML/jackson-core/issues/863">databind#863</a>"
 */
public class StreamReadStringConstraintsTest
{
    final static class StringWrapper
    {
        String string;

        StringWrapper() { }

        StringWrapper(String string) { this.string = string; }

        void setString(String string) {
            this.string = string;
        }
    }

    /*
    /**********************************************************************
    /* Test methods
    /**********************************************************************
     */

    // Use low limit instead of default (100M chars) to keep tests fast
    private final static int MAX_STRING_LEN = 100_000;

    private final static int TOO_LONG_STRING_VALUE = MAX_STRING_LEN + 100;

    private final ObjectMapper MAPPER = mapperWithMaxStringLength(MAX_STRING_LEN);

    private static ObjectMapper mapperWithMaxStringLength(int maxLen) {
        JsonFactory jsonFactory = JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder().maxStringLength(maxLen).build())
                .build();
        return JsonMapper.builder(jsonFactory).build();
    }

    @Test
    public void defaultMaxStringLength() throws Exception
    {
        assertEquals(StreamReadConstraints.DEFAULT_MAX_STRING_LEN,
                newJsonMapper().tokenStreamFactory().streamReadConstraints().getMaxStringLength());
    }

    @Test
    public void testBigString() throws Exception
    {
        try {
            MAPPER.readValue(generateJson("string", TOO_LONG_STRING_VALUE), StringWrapper.class);
            fail("expected DatabindException");
        } catch (StreamConstraintsException e) {
            final String message = e.getMessage();
            // this test fails when the TextBuffer is being resized, so we don't yet know just how big the string is
            // so best not to assert that the String length value in the message is the full value
            assertTrue(message.startsWith("String value length"), "unexpected exception message: " + message);
            assertTrue(message.contains("exceeds the maximum allowed ("), "unexpected exception message: " + message);
        }
    }

    @Test
    public void testUnlimitedString() throws Exception
    {
        final int len = TOO_LONG_STRING_VALUE;
        StringWrapper sw = mapperWithMaxStringLength(Integer.MAX_VALUE)
                .readValue(generateJson("string", len), StringWrapper.class);
        assertEquals(len, sw.string.length());
    }


    private String generateJson(final String fieldName, final int len) {
        return "{\"" + fieldName + "\": \"" + "a".repeat(len) + "\"}";
    }
}
