package tools.jackson.databind.util;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class JSONPObjectTest extends DatabindTestUtil
{
    private final String CALLBACK = "callback";
    private final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Unit tests for checking that JSONP breaking characters U+2028 and U+2029 are escaped when creating a {@link JSONPObject}.
     */
    @Test
    public void testLineSeparatorEscaping() throws IOException {
        String containsU2028 = "This string contains %c char".formatted('\u2028');
        JSONPObject jsonpObject = new JSONPObject(CALLBACK, containsU2028);
        String valueAsString = MAPPER.writeValueAsString(jsonpObject);
        assertFalse(valueAsString.contains("\u2028"));

        String containsU2029 = "This string contains %c char".formatted('\u2029');
        JSONPObject jsonpObject2 = new JSONPObject(CALLBACK, containsU2029);
        String valueAsString2 = MAPPER.writeValueAsString(jsonpObject2);
        assertFalse(valueAsString2.contains("\u2029"));

        String containsU2030 = "This string contains %c char".formatted('\u2030');
        JSONPObject jsonpObject3 = new JSONPObject(CALLBACK, containsU2030);
        String valueAsString3 = MAPPER.writeValueAsString(jsonpObject3);
        assertTrue(valueAsString3.contains("\u2030"));
    }
}
