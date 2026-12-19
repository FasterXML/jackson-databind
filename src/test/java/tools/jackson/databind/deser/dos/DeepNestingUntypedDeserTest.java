package tools.jackson.databind.deser.dos;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.core.StreamReadConstraints;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import static tools.jackson.databind.deser.dos.DeepNestingTestUtil.*;

// For [databind#2816] / [databind#3473]
public class DeepNestingUntypedDeserTest
{
    // 28-Mar-2021, tatu: Currently 3000 fails for untyped/Object,
    //     4000 for untyped/Array
    // 31-May-2022, tatu: But no more! Can handle much much larger
    //   nesting levels, bounded by memory usage not stack. Tested with
    //   1 million (!) nesting levels, but to keep tests fast use 100k
    private final static int TOO_DEEP_NESTING = StreamReadConstraints.DEFAULT_MAX_DEPTH * 100;

    private final ObjectMapper MAPPER = unconstrainedReadMapper();

    @Test
    public void testFormerlyTooDeepUntyped() throws Exception
    {
        final String doc = nestedArrayDoc(TOO_DEEP_NESTING);
        Object ob = MAPPER.readValue(doc, Object.class);
        assertInstanceOf(List.class, ob);

        // ... but also work with Java array
        ob = MAPPER.readerFor(Object.class)
                .with(DeserializationFeature.USE_JAVA_ARRAY_FOR_JSON_ARRAY)
                .readValue(doc);
        assertInstanceOf(Object[].class, ob);

        ob = MAPPER.readValue(nestedObjectDoc(TOO_DEEP_NESTING), Object.class);
        assertInstanceOf(Map.class, ob);
    }
}
